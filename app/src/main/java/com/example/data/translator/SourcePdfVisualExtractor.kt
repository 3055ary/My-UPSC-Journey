package com.example.data.translator

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Path
import android.graphics.PointF
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.contentstream.PDFGraphicsStreamEngine
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImage
import java.io.File
import java.io.IOException
import java.util.IdentityHashMap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Extracts images that are actually painted on a PDF page, rather than every image in the
 * page's resource dictionary (which often contains unused images). The graphics engine also
 * supplies the CTM, so normalized bounds survive rotation and nested form XObjects.
 */
internal object SourcePdfVisualExtractor {

    fun extract(
        context: Context,
        document: PDDocument,
        pageNumber: Int,
        recordId: String
    ): List<TranslatedVisualAsset> {
        // PDFBox-Android loads its glyph/encoding resources through the app AssetManager.
        // Initialize here as well as in DocumentTranslatorService so direct callers and tests
        // cannot fail with ExceptionInInitializerError before any PDF assertion runs.
        PDFBoxResourceLoader.init(context.applicationContext)
        val page = document.getPage(pageNumber - 1)
        val targetDir = File(context.filesDir, "translated_assets/$recordId").apply { mkdirs() }
        val collector = ImageCollector(page, targetDir, pageNumber)
        collector.processPage(page)
        return collector.assets
    }

    private class ImageCollector(
        private val page: PDPage,
        private val targetDir: File,
        private val pageNumber: Int
    ) : PDFGraphicsStreamEngine(page) {
        val assets = mutableListOf<TranslatedVisualAsset>()
        private val savedImages = IdentityHashMap<PDImage, String>()
        private val occurrenceKeys = mutableSetOf<String>()

        override fun drawImage(pdImage: PDImage) {
            if (pdImage.isEmpty || pdImage.width <= 0 || pdImage.height <= 0) return
            val ctm = getGraphicsState().currentTransformationMatrix
            val points = listOf(
                ctm.transformPoint(0f, 0f),
                ctm.transformPoint(1f, 0f),
                ctm.transformPoint(0f, 1f),
                ctm.transformPoint(1f, 1f)
            )
            val minX = points.minOf { it.x }
            val maxX = points.maxOf { it.x }
            val minY = points.minOf { it.y }
            val maxY = points.maxOf { it.y }
            val crop = page.cropBox
            val pageWidth = crop.width.coerceAtLeast(1f)
            val pageHeight = crop.height.coerceAtLeast(1f)
            val left = (minX - crop.lowerLeftX) / pageWidth
            val top = (crop.upperRightY - maxY) / pageHeight
            val width = (maxX - minX) / pageWidth
            val height = (maxY - minY) / pageHeight
            if (width <= 0.002f || height <= 0.002f ||
                left + width < -0.05f || left > 1.05f || top + height < -0.05f || top > 1.05f
            ) return

            val occurrenceKey = "${System.identityHashCode(pdImage)}:$left:$top:$width:$height"
            if (!occurrenceKeys.add(occurrenceKey)) return
            val existingPath = savedImages.get(pdImage)
            val path = existingPath ?: run {
                val created = saveImage(pdImage) ?: return
                savedImages.put(pdImage, created)
                created
            }
            val background = width >= 0.80f && height >= 0.80f &&
                left <= 0.20f && top <= 0.20f && left + width >= 0.80f && top + height >= 0.80f
            val decorative = if (background) false else isBlankDecorativeImage(path)
            assets += TranslatedVisualAsset(
                pageNumber = pageNumber,
                path = path,
                x = left.coerceIn(-0.1f, 1.1f),
                y = top.coerceIn(-0.1f, 1.1f),
                width = width.coerceIn(0.002f, 1.2f),
                height = height.coerceIn(0.002f, 1.2f),
                backgroundCandidate = background,
                decorative = decorative
            )
        }

        private fun saveImage(image: PDImage): String? {
            val suffix = image.suffix?.lowercase().orEmpty()
            val extension = when {
                suffix.contains("jpg") || suffix.contains("jpeg") -> "jpg"
                suffix.contains("png") -> "png"
                else -> "png"
            }
            val output = File(targetDir, "page_${pageNumber}_image_${savedImages.size}.${extension}")
            // DCT images can be copied without decoding a multi-megapixel bitmap. This is
            // important for arbitrary scanned PDFs and for the full-page paper backgrounds.
            if (extension == "jpg") {
                val copied = runCatching {
                    image.createInputStream(listOf("DCTDecode")).use { input ->
                        output.outputStream().use { out -> input.copyTo(out) }
                    }
                    output.length() > 2L && output.inputStream().use { it.read() == 0xFF && it.read() == 0xD8 }
                }.getOrDefault(false)
                if (copied) return output.absolutePath
                runCatching { output.delete() }
            }

            val bitmap = runCatching { image.image }.getOrNull() ?: return null
            return try {
                val format = if (extension == "jpg") Bitmap.CompressFormat.JPEG else Bitmap.CompressFormat.PNG
                val quality = if (extension == "jpg") 92 else 100
                check(output.outputStream().use { bitmap.compress(format, quality, it) })
                output.absolutePath
            } finally {
                // PDImage caches bitmaps. Do not recycle a cached bitmap here; the document's
                // image cache owns its lifecycle and recycling it can corrupt later occurrences.
            }
        }

        private fun isBlankDecorativeImage(path: String): Boolean {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false
            val sample = max(1, max(bounds.outWidth, bounds.outHeight) / 96)
            val bitmap = BitmapFactory.decodeFile(
                path,
                BitmapFactory.Options().apply { inSampleSize = sample }
            ) ?: return false
            var small = bitmap
            return try {
                if (bitmap.width > 64 || bitmap.height > 64) {
                    val scaled = Bitmap.createScaledBitmap(bitmap, 64, 64, true)
                    if (scaled !== bitmap) {
                        small = scaled
                        if (!bitmap.isRecycled) bitmap.recycle()
                    }
                }
                var count = 0
                var sum = 0.0
                var sumSq = 0.0
                var dark = 0
                for (y in 0 until small.height step max(1, small.height / 32)) {
                    for (x in 0 until small.width step max(1, small.width / 32)) {
                        val color = small.getPixel(x, y)
                        // Transparent PDF masks/paper cutouts must be judged on the same white
                        // paper as the exported page, not as black transparent pixels.
                        val alpha = android.graphics.Color.alpha(color)
                        val red = (android.graphics.Color.red(color) * alpha + 255 * (255 - alpha)) / 255
                        val green = (android.graphics.Color.green(color) * alpha + 255 * (255 - alpha)) / 255
                        val blue = (android.graphics.Color.blue(color) * alpha + 255 * (255 - alpha)) / 255
                        val lum = 0.299 * red + 0.587 * green + 0.114 * blue
                        sum += lum
                        sumSq += lum * lum
                        if (lum < 100) dark++
                        count++
                    }
                }
                if (count == 0) return false
                val mean = sum / count
                val variance = (sumSq / count - mean * mean).coerceAtLeast(0.0)
                val standardDeviation = kotlin.math.sqrt(variance)
                // Blank torn-paper/card textures have very little luminance variation. Real
                // maps and diagrams retain edges, labels, and saturated regions.
                standardDeviation < 7.0 && dark.toDouble() / count < 0.20
            } finally {
                if (small !== bitmap && !small.isRecycled) small.recycle()
                if (!bitmap.isRecycled) bitmap.recycle()
            }
        }

        // Path operations are intentionally no-ops: this engine is only an image inventory.
        override fun appendRectangle(p0: PointF, p1: PointF, p2: PointF, p3: PointF) = Unit
        override fun clip(windingRule: Path.FillType) = Unit
        override fun moveTo(x: Float, y: Float) = Unit
        override fun lineTo(x: Float, y: Float) = Unit
        override fun curveTo(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) = Unit
        override fun getCurrentPoint(): PointF = PointF(0f, 0f)
        override fun closePath() = Unit
        override fun endPath() = Unit
        override fun strokePath() = Unit
        override fun fillPath(windingRule: Path.FillType) = Unit
        override fun fillAndStrokePath(windingRule: Path.FillType) = Unit
        override fun shadingFill(shadingName: COSName) = Unit
    }
}

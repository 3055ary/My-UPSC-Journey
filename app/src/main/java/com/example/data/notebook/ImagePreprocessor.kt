package com.example.data.notebook

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Rect
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Image preparation for OCR: rotation, cropping, deskew, contrast,
 * noise smoothing and resolution normalisation. Pure android.graphics so it
 * runs the same on device and in Robolectric tests.
 */
object ImagePreprocessor {

    private const val TARGET_WIDTH_MIN = 1200
    private const val TARGET_WIDTH_MAX = 2400
    private const val MAX_SKEW_DEGREES = 6f
    private const val SKEW_STEP_DEGREES = 0.5f
    private const val MIN_SKEW_TO_APPLY = 1.0f

    /** Rotates by [degrees] (positive = clockwise) on a white canvas. */
    fun rotate(source: Bitmap, degrees: Float): Bitmap {
        if (degrees % 360f == 0f) return source
        val matrix = android.graphics.Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    /** Crops to [rect] (clamped to bounds); returns the source unchanged when invalid. */
    fun crop(source: Bitmap, rect: Rect): Bitmap {
        val left = rect.left.coerceIn(0, source.width - 1)
        val top = rect.top.coerceIn(0, source.height - 1)
        val right = rect.right.coerceIn(left + 1, source.width)
        val bottom = rect.bottom.coerceIn(top + 1, source.height)
        val w = right - left
        val h = bottom - top
        if (w <= 0 || h <= 0) return source
        return Bitmap.createBitmap(source, left, top, w, h)
    }

    /**
     * Full OCR preparation pipeline: resolution normalisation, light noise
     * smoothing, grayscale + contrast boost, then conservative deskew.
     */
    fun prepareForOcr(source: Bitmap, applyDeskew: Boolean = true): Bitmap {
        // Each step returns a new full-size bitmap. The previous intermediate is recycled as soon as
        // it is replaced, so only one page-sized buffer is alive per step (the caller owns [source]).
        var bmp = normalizeResolution(source)
        bmp = replacing(source, bmp) { smooth(it) }
        bmp = replacing(source, bmp) { grayscaleWithContrast(it) }
        if (applyDeskew) {
            val skew = estimateSkewDegrees(bmp)
            if (abs(skew) >= MIN_SKEW_TO_APPLY) {
                bmp = replacing(source, bmp) { rotate(it, skew) }
            }
        }
        return bmp
    }

    /** Runs [transform] on [current]; recycles [current] when it is replaced and is not [source]. */
    private inline fun replacing(source: Bitmap, current: Bitmap, transform: (Bitmap) -> Bitmap): Bitmap {
        val next = transform(current)
        if (next !== current && current !== source && !current.isRecycled) current.recycle()
        return next
    }

    /** Keeps width in [TARGET_WIDTH_MIN, TARGET_WIDTH_MAX] preserving aspect ratio. */
    fun normalizeResolution(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        if (w <= 0 || h <= 0) return source
        val targetWidth = when {
            w < TARGET_WIDTH_MIN -> TARGET_WIDTH_MIN
            w > TARGET_WIDTH_MAX -> TARGET_WIDTH_MAX
            else -> return source
        }
        val targetHeight = (h.toFloat() * targetWidth / w.toFloat()).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, targetWidth, targetHeight, true)
   }

    /** Cheap 3x3 box blur to reduce camera noise (no-op on tiny bitmaps). */
    fun smooth(source: Bitmap): Bitmap {
        if (source.width < 8 || source.height < 8) return source
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)
        val out = IntArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                var r = 0
                var g = 0
                var b = 0
                var n = 0
                for (dy in -1..1) {
                    val yy = y + dy
                    if (yy < 0 || yy >= h) continue
                    for (dx in -1..1) {
                        val xx = x + dx
                        if (xx < 0 || xx >= w) continue
                        val p = pixels[yy * w + xx]
                        r += (p shr 16) and 0xFF
                        g += (p shr 8) and 0xFF
                        b += p and 0xFF
                        n++
                    }
                }
                out[y * w + x] = Color.rgb(r / n, g / n, b / n)
            }
        }
        val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        result.setPixels(out, 0, w, 0, 0, w, h)
        return result
    }

    /** Grayscale + contrast boost, which lifts pencil text off the page. */
    fun grayscaleWithContrast(source: Bitmap): Bitmap {
        val result = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val saturation = ColorMatrix().apply { setSaturation(0f) }
        val contrast = ColorMatrix(
            floatArrayOf(
                1.35f, 0f, 0f, 0f, -20f,
                0f, 1.35f, 0f, 0f, -20f,
                0f, 0f, 1.35f, 0f, -20f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        saturation.postConcat(contrast)
        paint.colorFilter = ColorMatrixColorFilter(saturation)
        canvas.drawBitmap(source, 0f, 0f, paint)
        return result
    }

    /**
     * Estimates skew via projection-profile variance on a small binary copy.
     * Returns degrees (positive = clockwise) or 0 when nothing is conclusive.
     */
    fun estimateSkewDegrees(source: Bitmap): Float {
        val scale = 300f / source.width.toFloat()
        if (scale >= 1f) return 0f
        val smallW = 300
        val smallH = (source.height * scale).roundToInt().coerceAtLeast(1)
        val small = Bitmap.createScaledBitmap(source, smallW, smallH, true)
        val pixels = IntArray(smallW * smallH)
        small.getPixels(pixels, 0, smallW, 0, 0, smallW, smallH)
        if (small != source) small.recycle()

        var sum = 0
        val gray = IntArray(pixels.size)
        for (i in pixels.indices) {
            val p = pixels[i]
            val g = ((p shr 16 and 0xFF) * 299 + (p shr 8 and 0xFF) * 587 + (p and 0xFF) * 114) / 1000
            gray[i] = g
            sum += g
        }
        val mean = sum / gray.size
        val darkPoints = ArrayList<Pair<Float, Float>>(4096)
        for (y in 0 until smallH) {
            for (x in 0 until smallW) {
                if (gray[y * smallW + x] < mean - 18) {
                    darkPoints.add(x.toFloat() to y.toFloat())
                    if (darkPoints.size >= 6000) break
                }
            }
            if (darkPoints.size >= 6000) break
        }
        if (darkPoints.size < 60) return 0f

        var bestAngle = 0f
        var bestScore = Double.NEGATIVE_INFINITY
        var angle = -MAX_SKEW_DEGREES
        while (angle <= MAX_SKEW_DEGREES) {
            val rad = Math.toRadians(angle.toDouble())
            val c = cos(rad).toFloat()
            val s = sin(rad).toFloat()
            val rows = IntArray(smallH + 2)
            for ((px, py) in darkPoints) {
                val ry = (px * s + py * c).roundToInt() + 1
                if (ry in rows.indices) rows[ry]++
            }
            var meanRow = 0.0
            for (v in rows) meanRow += v
            meanRow /= rows.size
            var variance = 0.0
            for (v in rows) {
                val d = v - meanRow
                variance += d * d
            }
            if (variance > bestScore) {
                bestScore = variance
                bestAngle = angle
            }
            angle += SKEW_STEP_DEGREES
        }
        // Projection variance peaks when rows are maximally aligned; the angle
        // that produced the peak is the correction to apply.
        return if (abs(bestAngle) < SKEW_STEP_DEGREES) 0f else -bestAngle
    }

    /** Mean luminance 0..255 — used by tests and diagnostics. */
    fun meanLuminance(source: Bitmap): Int {
        val w = source.width
        val h = source.height
        if (w <= 0 || h <= 0) return 0
        val step = (w * h / 4096).coerceAtLeast(1)
        var sum = 0
        var n = 0
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)
        var i = 0
        while (i < pixels.size) {
            val p = pixels[i]
            sum += ((p shr 16 and 0xFF) * 299 + (p shr 8 and 0xFF) * 587 + (p and 0xFF) * 114) / 1000
            n++
            i += step
        }
        return if (n == 0) 0 else sum / n
    }

    /** Rough dark-pixel ratio 0..1 — sanity helper for thresholding tests. */
    fun darkRatio(source: Bitmap): Double {
        val w = source.width
        val h = source.height
        if (w <= 0 || h <= 0) return 0.0
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)
        var sum = 0
        for (p in pixels) {
            sum += ((p shr 16 and 0xFF) * 299 + (p shr 8 and 0xFF) * 587 + (p and 0xFF) * 114) / 1000
        }
        val mean = sum.toDouble() / pixels.size
        var dark = 0
        for (p in pixels) {
            val g = ((p shr 16 and 0xFF) * 299 + (p shr 8 and 0xFF) * 587 + (p and 0xFF) * 114) / 1000
            if (g < mean) dark++
        }
        return dark.toDouble() / pixels.size
    }
}

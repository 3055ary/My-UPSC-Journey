package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.seed.PyqSeedLoader
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun BundledSources(hash: String, name: String, start: Int) {
    val context = LocalContext.current
    val variants = remember(context) { PyqSeedLoader.sourceVariants(context) }[hash]
    BundledSourceButton(name, start, "મૂળ PDF જુઓ")
    variants?.filterNot { it.name == name && it.page == start }?.forEach { source ->
        BundledSourceButton(source.name, source.page, "બીજો સ્રોત: ${source.name.substringBefore(" 2013")} • ${source.page}")
    }
}

@Composable
private fun BundledSourceButton(name: String, start: Int, label: String) {
    val context = LocalContext.current
    val sources = remember { context.assets.list("sources").orEmpty() }
    if (name !in sources || start < 1) return
    var visible by remember(name, start) { mutableStateOf(false) }
    TextButton(onClick = { visible = true }) { Text(label) }
    if (!visible) return

    var page by remember { mutableIntStateOf(start) }
    var count by remember { mutableIntStateOf(0) }
    var width by remember { mutableIntStateOf(720) }
    val close = { visible = false }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    TextButton({ page-- }, enabled = page > 1) { Text("પાછળ") }
                    Text("$page / $count", Modifier.padding(top = 14.dp))
                    TextButton({ page++ }, enabled = page < count) { Text("આગળ") }
                    TextButton(close) { Text("બંધ") }
                }
                Slider(width.toFloat(), { width = it.toInt() }, Modifier.padding(horizontal = 20.dp), valueRange = 320f..1500f)
                key(name, page) {
                    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
                    var failed by remember { mutableStateOf(false) }
                    val requested = page
                    LaunchedEffect(Unit) {
                        try {
                            val result = withContext(Dispatchers.IO) {
                                // PdfRenderer requires a seekable descriptor, even for compressed assets.
                                val file = File.createTempFile("pyq", ".pdf", context.cacheDir)
                                try {
                                    context.assets.open("sources/$name").use { input ->
                                        file.outputStream().use { input.copyTo(it) }
                                    }
                                    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                                        PdfRenderer(fd).use { pdf ->
                                            pdf.openPage(requested - 1).use { source ->
                                                val image = Bitmap.createBitmap(2000, 2000 * source.height / source.width, Bitmap.Config.ARGB_8888)
                                                image.eraseColor(Color.WHITE)
                                                source.render(image, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                                pdf.pageCount to image
                                            }
                                        }
                                    }
                                } finally {
                                    file.delete()
                                }
                            }
                            count = result.first
                            bitmap = result.second
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            failed = true
                        }
                    }
                    val image = bitmap
                    when {
                        failed -> Text("મૂળ પૃષ્ઠ ખોલી શકાયું નથી.")
                        image == null -> CircularProgressIndicator()
                        else -> Image(image.asImageBitmap(), "$name • $page", Modifier
                            .verticalScroll(rememberScrollState()).horizontalScroll(rememberScrollState())
                            .width(width.dp).aspectRatio(image.width.toFloat() / image.height))
                    }
                }
            }
        }
    }
}

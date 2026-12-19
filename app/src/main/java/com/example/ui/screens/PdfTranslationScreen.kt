package com.example.ui.screens

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.mains.AnswerLanguage
import com.example.data.mains.MainsAiService
import com.example.data.mains.MainsVisionOcrService
import com.example.data.mains.TranslatedPdfExporter
import com.example.ui.components.DarkCard
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfTranslationScreen(aiService: MainsAiService, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var sourceUri by remember { mutableStateOf<Uri?>(null) }
    var sourceName by remember { mutableStateOf("") }
    var translated by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var pageCount by remember { mutableIntStateOf(0) }
    var pendingTitle by remember { mutableStateOf("Gujarati_Translation") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            sourceUri = uri; translated = ""; status = "PDF વાંચી રહ્યા છીએ…"
            scope.launch {
                runCatching { withContext(Dispatchers.IO) { extractPdfText(context, uri) } }
                    .onSuccess { (name, pages, text) ->
                        sourceName = name; pageCount = pages; pendingTitle = name.substringBeforeLast('.').take(48) + "_Gujarati"
                        status = if (text.isBlank()) "આ PDF માં selectable text મળ્યો નથી. સ્કેન કરેલી PDF માટે OCR જરૂરી છે." else "${pages} પાનાંમાંથી ટેક્સ્ટ મળ્યો. હવે અનુવાદ કરો."
                    }.onFailure { status = "PDF વાંચવામાં ભૂલ: ${it.message}" }
            }
        }
    }
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val text = translated
        if (uri != null && text.isNotBlank()) scope.launch {
            busy = true
            TranslatedPdfExporter.export(context, pendingTitle, text, uri)
                .onSuccess { status = "ગુજરાતી PDF સફળતાપૂર્વક સેવ થઈ!" }
                .onFailure { status = "PDF સેવ કરવામાં ભૂલ: ${it.message}" }
            busy = false
        }
    }
    Scaffold(topBar = { TopAppBar(title = { Text("PDF ગુજરાતી અનુવાદ") }, navigationIcon = {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "પાછા") }
    }) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            DarkCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("English PDF → ગુજરાતી PDF", style = MaterialTheme.typography.titleLarge)
                    Text("હેડિંગ, યાદીઓ, વર્ષો અને કોષ્ટકની પંક્તિઓ જાળવી રાખીને અનુવાદ થશે. સ્કેન કરેલી PDF માટે AI OCR fallback પણ છે (એક પ્રયાસમાં વધુમાં વધુ 10 પાનાં).", style = MaterialTheme.typography.bodyMedium)
                    OutlinedButton(onClick = { picker.launch(arrayOf("application/pdf")) }, enabled = !busy) {
                        Icon(Icons.Default.PictureAsPdf, null); Spacer(Modifier.width(8.dp)); Text(if (sourceName.isBlank()) "English PDF પસંદ કરો" else "બીજી PDF પસંદ કરો")
                    }
                    if (sourceName.isNotBlank()) Text("$sourceName • $pageCount પાનાં", style = MaterialTheme.typography.labelMedium)
                    Button(onClick = {
                        val uri = sourceUri ?: return@Button
                        busy = true; translated = ""; status = "PDF ટેક્સ્ટ કાઢી રહ્યા છીએ…"
                        scope.launch {
                            try {
                                val (_, pages, extracted) = withContext(Dispatchers.IO) { extractPdfText(context, uri) }
                                var raw = extracted
                                var ocrTruncated = 0
                                if (raw.isBlank()) {
                                    status = "સ્કેન કરેલી PDF માટે AI OCR ચાલી રહ્યું છે…"
                                    val prepared = MainsVisionOcrService.renderBitmapsFromPdfUri(context, uri).getOrThrow()
                                    try {
                                        raw = aiService.extractHandwrittenText(prepared.bitmaps, AnswerLanguage.EN).getOrThrow().extractedText
                                        ocrTruncated = prepared.truncatedCount
                                        if (ocrTruncated > 0) status = "OCR: પ્રથમ ${prepared.bitmaps.size} પાનાં જ વાંચ્યાં (${ocrTruncated} પાનાં બાકી)."
                                    } finally {
                                        prepared.bitmaps.forEach { if (!it.isRecycled) it.recycle() }
                                    }
                                }
                                require(raw.isNotBlank()) { "PDF માંથી ટેક્સ્ટ મેળવી શકાયો નહીં." }
                                val chunks = splitForTranslation(raw)
                                val out = StringBuilder()
                                chunks.forEachIndexed { i, chunk ->
                                    status = "ગુજરાતીમાં અનુવાદ… ${i + 1}/${chunks.size}"
                                    val result = aiService.translatePdfChunkToGujarati(chunk).getOrThrow()
                                    if (out.isNotEmpty()) out.append("\n\n")
                                    out.append(result)
                                }
                                translated = out.toString()
                                status = if (ocrTruncated > 0) "પ્રથમ ${pages - ocrTruncated} પાનાંનો અનુવાદ તૈયાર છે; ${ocrTruncated} સ્કેન પાનાં બાકી છે. હવે PDF સેવ કરો."
                                else "$pages પાનાંનો અનુવાદ તૈયાર છે. હવે PDF સેવ કરો."
                            } catch (e: Exception) { status = "અનુવાદ નિષ્ફળ: ${e.message}" }
                            finally { busy = false }
                        }
                    }, enabled = sourceUri != null && !busy) { Text("ગુજરાતીમાં અનુવાદ કરો") }
                }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (status.isNotBlank()) Text(status, style = MaterialTheme.typography.bodyMedium)
            if (translated.isNotBlank()) {
                OutlinedButton(onClick = { saver.launch(pendingTitle) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("ગુજરાતી PDF ડાઉનલોડ / સેવ કરો") }
                DarkCard { Text(translated.take(3500) + if (translated.length > 3500) "\n…" else "", Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}

private fun extractPdfText(context: Context, uri: Uri): Triple<String, Int, String> {
    PDFBoxResourceLoader.init(context.applicationContext)
    val name = context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
        if (it.moveToFirst()) it.getString(0) else "Document.pdf"
    } ?: "Document.pdf"
    val doc = context.contentResolver.openInputStream(uri)?.use { PDDocument.load(it) } ?: error("PDF ખૂલી શકી નહીં")
    doc.use {
        val pageTexts = (1..it.numberOfPages).map { pageNo ->
            val stripper = PDFTextStripper().apply { startPage = pageNo; endPage = pageNo }
            "[SOURCE PAGE $pageNo]\n${stripper.getText(it).trim()}"
        }
        return Triple(name, it.numberOfPages, pageTexts.joinToString("\n\n"))
    }
}

private fun splitForTranslation(text: String, limit: Int = 5000): List<String> {
    val result = mutableListOf<String>(); var current = StringBuilder()
    text.lines().forEach { line ->
        if (current.isNotEmpty() && current.length + line.length + 1 > limit) { result += current.toString(); current = StringBuilder() }
        if (line.length > limit) {
            line.chunked(limit).forEach { part ->
                if (current.isNotEmpty()) { result += current.toString(); current = StringBuilder() }
                result += part
            }
        } else { if (current.isNotEmpty()) current.append('\n'); current.append(line) }
    }
    if (current.isNotEmpty()) result += current.toString()
    return result
}

package com.example.data.notebook

import com.example.data.db.NotebookEntity
import com.example.data.db.NotebookPageEntity
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Editable document exports: TXT and a hand-built minimal DOCX (Office
 * Open XML) — no extra dependencies, full Unicode for Gujarati/Hindi/English.
 * Headings, paragraphs and page references are preserved structurally.
 */
object NotebookExports {

    fun buildTxt(notebook: NotebookEntity, pages: List<NotebookPageEntity>): String {
        val sb = StringBuilder()
        sb.appendLine("મારી ચોપડી: ${notebook.title}")
        if (notebook.subject.isNotBlank()) sb.appendLine("વિષય: ${notebook.subject}")
        if (notebook.topic.isNotBlank()) sb.appendLine("વિષય-નોંધ: ${notebook.topic}")
        sb.appendLine("ભાષા: ${OcrLanguages.displayName(notebook.language)}")
        sb.appendLine("=".repeat(40))
        for (page in pages) {
            sb.appendLine()
            sb.appendLine("— પૃષ્ઠ ${page.pageNumber} —")
            sb.appendLine(page.displayText())
        }
        return sb.toString()
    }

    private fun NotebookPageEntity.displayText(): String = correctedText ?: extractedText

    fun buildDocx(notebook: NotebookEntity, pages: List<NotebookPageEntity>): ByteArray {
        val body = StringBuilder()
        body.append(paragraph(notebook.title, "Heading1"))
        if (notebook.subject.isNotBlank()) body.append(paragraph("વિષય: ${notebook.subject}"))
        if (notebook.topic.isNotBlank()) body.append(paragraph("વિષય-નોંધ: ${notebook.topic}"))
        body.append(paragraph("ભાષા: ${OcrLanguages.displayName(notebook.language)}"))

        for (page in pages) {
            body.append(paragraph("પૃષ્ઠ ${page.pageNumber}", "Heading2"))
            val text = page.displayText()
            for (block in text.split(Regex("\n{2,}"))) {
                val trimmed = block.trim()
                if (trimmed.isEmpty()) continue
                for (line in trimmed.lines()) {
                    val lineTrimmed = line.trim()
                    if (lineTrimmed.isEmpty()) continue
                    body.append(paragraph(lineTrimmed))
                }
            }
        }

        val documentXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
            <w:body>$body<w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="1440" w:right="1440" w:bottom="1440" w:left="1440"/></w:sectPr></w:body>
            </w:document>
        """.trimIndent()

        val contentTypes = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
            <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
            <Default Extension="xml" ContentType="application/xml"/>
            <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
            <Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>
            </Types>
        """.trimIndent()

        val rootRels = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
            <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
            </Relationships>
        """.trimIndent()

        val documentRels = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
            <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
            </Relationships>
        """.trimIndent()

        val stylesXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
            <w:docDefaults><w:rPrDefault><w:rPr><w:rFonts w:ascii="Arial" w:hAnsi="Arial" w:cs="Arial"/><w:sz w:val="22"/><w:szCs w:val="22"/></w:rPr></w:rPrDefault></w:docDefaults>
            <w:style w:type="paragraph" w:default="1" w:styleId="Normal"><w:name w:val="Normal"/><w:qFormat/></w:style>
            <w:style w:type="paragraph" w:styleId="Heading1"><w:name w:val="heading 1"/><w:basedOn w:val="Normal"/><w:qFormat/><w:pPr><w:outlineLvl w:val="0"/></w:pPr><w:rPr><w:b/><w:sz w:val="32"/></w:rPr></w:style>
            <w:style w:type="paragraph" w:styleId="Heading2"><w:name w:val="heading 2"/><w:basedOn w:val="Normal"/><w:qFormat/><w:pPr><w:outlineLvl w:val="1"/></w:pPr><w:rPr><w:b/><w:sz w:val="26"/></w:rPr></w:style>
            </w:styles>
        """.trimIndent()

        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            putEntry(zip, "[Content_Types].xml", contentTypes)
            putEntry(zip, "_rels/.rels", rootRels)
            putEntry(zip, "word/_rels/document.xml.rels", documentRels)
            putEntry(zip, "word/styles.xml", stylesXml)
            putEntry(zip, "word/document.xml", documentXml)
        }
        return out.toByteArray()
    }

    private fun putEntry(zip: ZipOutputStream, name: String, content: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun paragraph(text: String, style: String? = null): String {
        val escaped = xmlEscape(text)
        val pPr = if (style != null) "<w:pPr><w:pStyle w:val=\"$style\"/></w:pPr>" else ""
        return "<w:p>$pPr<w:r><w:t xml:space=\"preserve\">$escaped</w:t></w:r></w:p>"
    }

    private fun xmlEscape(value: String): String = buildString(value.length) {
        for (ch in value) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(ch)
            }
        }
    }
}

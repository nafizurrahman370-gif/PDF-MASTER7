package com.example.conversion

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Xml
import com.example.pdf.PdfPasswordRequiredException
import com.example.pdf.PdfProcessor
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.math.max
import kotlin.math.min

/**
 * Genuine on-device OOXML (.docx) <-> PDF conversion engine.
 * - PDF to Word: extracts structured headings, paragraphs, bold/italic styles, page breaks,
 *   and embedded raster images into a standards-compliant ISO/IEC 29500 OOXML .docx archive.
 * - Word to PDF: parses OOXML word/document.xml (paragraphs, headings, runs, bold/italic/sizes,
 *   bullet lists, tables, and embedded media) and renders multi-page paginated PDFs via PDFBox.
 */
object WordPdfConverter {

    private data class StyledLine(
        val text: String,
        val fontSizePt: Float,
        val isBold: Boolean,
        val isItalic: Boolean
    )

    private data class ExtractedPageImage(
        val id: Int,
        val pngBytes: ByteArray,
        val widthPx: Int,
        val heightPx: Int
    )

    private data class ExtractedPdfPage(
        val lines: List<StyledLine>,
        val images: List<ExtractedPageImage>
    )

    private class StructuredPdfLineStripper : PDFTextStripper() {
        val capturedLines = mutableListOf<StyledLine>()

        override fun writeString(text: String?, textPositions: MutableList<TextPosition>?) {
            val cleaned = text?.trim().orEmpty()
            if (cleaned.isEmpty()) return
            val positions = textPositions.orEmpty()
            val avgSize = if (positions.isNotEmpty()) {
                positions.map { max(it.fontSizeInPt, it.fontSize) }
                    .filter { it > 0f }
                    .average()
                    .toFloat()
                    .takeIf { !it.isNaN() && it > 0f } ?: 11f
            } else {
                11f
            }
            val fontName = positions.firstOrNull()?.font?.name.orEmpty()
            val isBold = fontName.contains("Bold", ignoreCase = true) ||
                fontName.contains("Black", ignoreCase = true) ||
                fontName.contains("Heavy", ignoreCase = true)
            val isItalic = fontName.contains("Italic", ignoreCase = true) ||
                fontName.contains("Oblique", ignoreCase = true)

            capturedLines.add(
                StyledLine(
                    text = cleaned,
                    fontSizePt = avgSize,
                    isBold = isBold,
                    isItalic = isItalic
                )
            )
            super.writeString(text, textPositions)
        }
    }

    suspend fun pdfToDocx(
        pdfFile: File,
        outputFile: File,
        includeImages: Boolean = true,
        password: String? = null,
        onProgress: (Float) -> Unit = {}
    ): File = withContext(Dispatchers.IO) {
        val doc = try {
            if (password.isNullOrEmpty()) {
                PDDocument.load(pdfFile, MemoryUsageSetting.setupMixed(24L * 1024L * 1024L))
            } else {
                PDDocument.load(pdfFile, password, MemoryUsageSetting.setupMixed(24L * 1024L * 1024L))
            }
        } catch (e: InvalidPasswordException) {
            throw PdfPasswordRequiredException("This PDF is password-protected. Please enter its password.")
        } catch (e: Exception) {
            throw IOException("Unable to read PDF for Word conversion: ${e.message}", e)
        }

        val extractedPages = mutableListOf<ExtractedPdfPage>()
        var docTitle = pdfFile.nameWithoutExtension
        var docAuthor = "PDF Master"
        var imageCounter = 1

        doc.use { pdDocument ->
            val totalPages = pdDocument.numberOfPages
            if (totalPages == 0) throw IOException("PDF has no pages to convert.")
            pdDocument.documentInformation?.title?.takeIf { it.isNotBlank() }?.let { docTitle = it }
            pdDocument.documentInformation?.author?.takeIf { it.isNotBlank() }?.let { docAuthor = it }

            for (pageIndex in 0 until totalPages) {
                val stripper = StructuredPdfLineStripper().apply {
                    sortByPosition = true
                    startPage = pageIndex + 1
                    endPage = pageIndex + 1
                }
                stripper.getText(pdDocument)

                val pageImages = mutableListOf<ExtractedPageImage>()
                if (includeImages) {
                    val page = pdDocument.getPage(pageIndex)
                    val resources = page.resources
                    val xNames = runCatching { resources?.xObjectNames?.toList().orEmpty() }.getOrDefault(emptyList())
                    for (name in xNames) {
                        val xObj = runCatching { resources?.getXObject(name) }.getOrNull()
                        if (xObj is PDImageXObject) {
                            val bmp = runCatching { xObj.image }.getOrNull() ?: continue
                            try {
                                val baos = ByteArrayOutputStream()
                                bmp.compress(Bitmap.CompressFormat.PNG, 90, baos)
                                pageImages.add(
                                    ExtractedPageImage(
                                        id = imageCounter++,
                                        pngBytes = baos.toByteArray(),
                                        widthPx = bmp.width,
                                        heightPx = bmp.height
                                    )
                                )
                            } finally {
                                bmp.recycle()
                            }
                        }
                    }
                }

                extractedPages.add(
                    ExtractedPdfPage(
                        lines = stripper.capturedLines.toList(),
                        images = pageImages
                    )
                )
                onProgress(0.1f + 0.65f * ((pageIndex + 1).toFloat() / totalPages))
            }
        }

        // Write valid OOXML .docx package
        writeOoxmlDocx(
            outputFile = outputFile,
            title = docTitle,
            author = docAuthor,
            pages = extractedPages
        )
        onProgress(1f)
        outputFile
    }

    private fun writeOoxmlDocx(
        outputFile: File,
        title: String,
        author: String,
        pages: List<ExtractedPdfPage>
    ) {
        val allImages = pages.flatMap { it.images }

        ZipOutputStream(FileOutputStream(outputFile)).use { zip ->
            // 1. [Content_Types].xml
            writeZipEntry(
                zip,
                "[Content_Types].xml",
                buildString {
                    append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
                    append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
                    append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
                    append("""<Default Extension="xml" ContentType="application/xml"/>""")
                    append("""<Default Extension="png" ContentType="image/png"/>""")
                    append("""<Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>""")
                    append("""<Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>""")
                    append("""<Override PartName="/docProps/core.xml" ContentType="application/vnd.openxmlformats-package.core-properties+xml"/>""")
                    append("""</Types>""")
                }
            )

            // 2. _rels/.rels
            writeZipEntry(
                zip,
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/package/2006/relationships/metadata/core-properties" Target="docProps/core.xml"/>
</Relationships>"""
            )

            // 3. word/_rels/document.xml.rels
            writeZipEntry(
                zip,
                "word/_rels/document.xml.rels",
                buildString {
                    append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
                    append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
                    append("""<Relationship Id="rIdStyles" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""")
                    allImages.forEach { img ->
                        append("""<Relationship Id="rIdImg${img.id}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="media/image${img.id}.png"/>""")
                    }
                    append("""</Relationships>""")
                }
            )

            // 4. word/styles.xml
            writeZipEntry(
                zip,
                "word/styles.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:style w:type="paragraph" w:default="1" w:styleId="Normal">
    <w:name w:val="Normal"/>
    <w:rPr><w:rFonts w:ascii="Calibri" w:hAnsi="Calibri"/><w:sz w:val="22"/><w:color w:val="1E293B"/></w:rPr>
    <w:pPr><w:spacing w:after="120" w:line="276" w:lineRule="auto"/></w:pPr>
  </w:style>
  <w:style w:type="paragraph" w:styleId="Heading1">
    <w:name w:val="heading 1"/>
    <w:basedOn w:val="Normal"/>
    <w:rPr><w:b/><w:sz w:val="36"/><w:color w:val="1E3A8A"/></w:rPr>
    <w:pPr><w:spacing w:before="240" w:after="120"/></w:pPr>
  </w:style>
  <w:style w:type="paragraph" w:styleId="Heading2">
    <w:name w:val="heading 2"/>
    <w:basedOn w:val="Normal"/>
    <w:rPr><w:b/><w:sz w:val="28"/><w:color w:val="2563EB"/></w:rPr>
    <w:pPr><w:spacing w:before="180" w:after="80"/></w:pPr>
  </w:style>
</w:styles>"""
            )

            // 5. docProps/core.xml
            writeZipEntry(
                zip,
                "docProps/core.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<cp:coreProperties xmlns:cp="http://schemas.openxmlformats.org/package/2006/metadata/core-properties" xmlns:dc="http://purl.org/dc/elements/1.1/">
  <dc:title>${escapeXml(title)}</dc:title>
  <dc:creator>${escapeXml(author)}</dc:creator>
</cp:coreProperties>"""
            )

            // 6. Media binaries
            allImages.forEach { img ->
                zip.putNextEntry(ZipEntry("word/media/image${img.id}.png"))
                zip.write(img.pngBytes)
                zip.closeEntry()
            }

            // 7. word/document.xml
            val bodyXml = buildString {
                append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
                append(
                    """<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main" """ +
                        """xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" """ +
                        """xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing" """ +
                        """xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" """ +
                        """xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture">"""
                )
                append("<w:body>")

                val allSizes = pages.flatMap { it.lines }.map { it.fontSizePt }.filter { it > 0f }
                val medianBodySize = if (allSizes.isNotEmpty()) {
                    allSizes.sorted()[allSizes.size / 2]
                } else 11f

                var hasAnyContent = false

                pages.forEachIndexed { pageIndex, page ->
                    if (pageIndex > 0) {
                        append("""<w:p><w:r><w:br w:type="page"/></w:r></w:p>""")
                    }

                    page.lines.forEach { line ->
                        hasAnyContent = true
                        val styleId = when {
                            line.fontSizePt >= medianBodySize * 1.45f -> "Heading1"
                            line.fontSizePt >= medianBodySize * 1.2f -> "Heading2"
                            else -> "Normal"
                        }
                        val halfPts = (line.fontSizePt.coerceIn(8f, 36f) * 2f).toInt()
                        append("<w:p>")
                        append("""<w:pPr><w:pStyle w:val="$styleId"/></w:pPr>""")
                        append("<w:r>")
                        append("<w:rPr>")
                        if (line.isBold) append("<w:b/>")
                        if (line.isItalic) append("<w:i/>")
                        append("""<w:sz w:val="$halfPts"/>""")
                        append("</w:rPr>")
                        append("""<w:t xml:space="preserve">${escapeXml(line.text)}</w:t>""")
                        append("</w:r></w:p>")
                    }

                    page.images.forEach { img ->
                        hasAnyContent = true
                        // Fit within 5.5 inches max width (1 inch = 914400 EMU)
                        val maxWidthEmu = (5.5 * 914400).toLong()
                        val rawWidthEmu = img.widthPx.toLong() * 9525L
                        val rawHeightEmu = img.heightPx.toLong() * 9525L
                        val scale = if (rawWidthEmu > maxWidthEmu && rawWidthEmu > 0) {
                            maxWidthEmu.toDouble() / rawWidthEmu.toDouble()
                        } else 1.0
                        val cx = max(91440L, (rawWidthEmu * scale).toLong())
                        val cy = max(91440L, (rawHeightEmu * scale).toLong())

                        append(
                            """<w:p><w:r><w:drawing><wp:inline>""" +
                                """<wp:extent cx="$cx" cy="$cy"/>""" +
                                """<wp:docPr id="${img.id}" name="Image ${img.id}"/>""" +
                                """<a:graphic><a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/picture">""" +
                                """<pic:pic><pic:nvPicPr><pic:cNvPr id="${img.id}" name="image${img.id}.png"/><pic:cNvPicPr/></pic:nvPicPr>""" +
                                """<pic:blipFill><a:blip r:embed="rIdImg${img.id}"/><a:stretch><a:fillRect/></a:stretch></pic:blipFill>""" +
                                """<pic:spPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="$cx" cy="$cy"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></pic:spPr>""" +
                                """</pic:pic></a:graphicData></a:graphic></wp:inline></w:drawing></w:r></w:p>"""
                        )
                    }
                }

                if (!hasAnyContent) {
                    append(
                        """<w:p><w:r><w:t>No selectable text or embedded images were found in this PDF. Scanned image-only PDFs may require OCR for editable text.</w:t></w:r></w:p>"""
                    )
                }

                append("""<w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="1440" w:right="1440" w:bottom="1440" w:left="1440"/></w:sectPr>""")
                append("</w:body></w:document>")
            }

            writeZipEntry(zip, "word/document.xml", bodyXml)
        }
    }

    // ==================== WORD (.docx) -> PDF ====================

    private sealed class DocxElement {
        data class Paragraph(
            val text: String,
            val fontSizePt: Float,
            val isBold: Boolean,
            val isItalic: Boolean,
            val alignment: String,
            val isBullet: Boolean,
            val isHeading: Boolean
        ) : DocxElement()

        data class Table(val rows: List<List<String>>) : DocxElement()
        data class EmbeddedImage(val bytes: ByteArray) : DocxElement()
        data object PageBreak : DocxElement()
    }

    suspend fun docxToPdf(
        docxFile: File,
        outputFile: File,
        pageSize: PdfPageSizeOption = PdfPageSizeOption.A4,
        onProgress: (Float) -> Unit = {}
    ): File = withContext(Dispatchers.IO) {
        var documentXmlBytes: ByteArray? = null
        var relsXmlBytes: ByteArray? = null
        val mediaMap = mutableMapOf<String, ByteArray>()

        ZipInputStream(FileInputStream(docxFile)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val name = entry.name
                if (!entry.isDirectory) {
                    when {
                        name.equals("word/document.xml", ignoreCase = true) -> {
                            documentXmlBytes = zis.readBytes()
                        }
                        name.equals("word/_rels/document.xml.rels", ignoreCase = true) -> {
                            relsXmlBytes = zis.readBytes()
                        }
                        name.startsWith("word/media/", ignoreCase = true) -> {
                            mediaMap[name.removePrefix("word/")] = zis.readBytes()
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val docXml = documentXmlBytes
            ?: throw IOException("Invalid DOCX file: missing word/document.xml.")

        onProgress(0.25f)
        val relTargets = relsXmlBytes?.let { parseRelationships(it) }.orEmpty()
        val elements = parseDocumentXml(docXml, relTargets, mediaMap)
        onProgress(0.55f)

        val rect = pageSize.rectangle ?: PDRectangle.A4
        renderDocxElementsToPdf(elements, outputFile, rect) { p ->
            onProgress(0.55f + 0.45f * p)
        }
        outputFile
    }

    private fun parseRelationships(relsBytes: ByteArray): Map<String, String> {
        val map = mutableMapOf<String, String>()
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(ByteArrayInputStream(relsBytes), "UTF-8")
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name.endsWith("Relationship")) {
                val id = parser.getAttributeValue(null, "Id")
                val target = parser.getAttributeValue(null, "Target")
                if (id != null && target != null) {
                    map[id] = target.trimStart('/')
                }
            }
            event = parser.next()
        }
        return map
    }

    private fun parseDocumentXml(
        xmlBytes: ByteArray,
        relTargets: Map<String, String>,
        mediaMap: Map<String, ByteArray>
    ): List<DocxElement> {
        val elements = mutableListOf<DocxElement>()
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")

        var inParagraph = false
        var inTable = false
        var inTableRow = false
        var inTableCell = false
        var inRunProps = false

        val currentParagraphText = StringBuilder()
        var currentStyle = ""
        var currentAlign = "left"
        var currentIsBullet = false
        var currentBold = false
        var currentItalic = false
        var currentFontSize = 11f
        var sawPageBreakInParagraph = false

        val currentTableRows = mutableListOf<MutableList<String>>()
        var currentRowCells = mutableListOf<String>()
        val currentCellText = StringBuilder()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            val tag = parser.name?.substringAfter(':') ?: ""
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (tag) {
                        "tbl" -> {
                            inTable = true
                            currentTableRows.clear()
                        }
                        "tr" -> if (inTable) {
                            inTableRow = true
                            currentRowCells = mutableListOf()
                        }
                        "tc" -> if (inTableRow) {
                            inTableCell = true
                            currentCellText.setLength(0)
                        }
                        "p" -> if (!inTableCell) {
                            inParagraph = true
                            currentParagraphText.setLength(0)
                            currentStyle = ""
                            currentAlign = "left"
                            currentIsBullet = false
                            currentBold = false
                            currentItalic = false
                            currentFontSize = 11f
                            sawPageBreakInParagraph = false
                        }
                        "pStyle" -> if (inParagraph) {
                            currentStyle = getAttr(parser, "val").orEmpty()
                        }
                        "jc" -> if (inParagraph) {
                            currentAlign = getAttr(parser, "val").orEmpty().lowercase()
                        }
                        "numPr" -> if (inParagraph) {
                            currentIsBullet = true
                        }
                        "rPr" -> inRunProps = true
                        "b" -> if (inRunProps) {
                            val v = getAttr(parser, "val")
                            if (v == null || (v != "0" && v != "false")) currentBold = true
                        }
                        "i" -> if (inRunProps) {
                            val v = getAttr(parser, "val")
                            if (v == null || (v != "0" && v != "false")) currentItalic = true
                        }
                        "sz" -> if (inRunProps) {
                            getAttr(parser, "val")?.toFloatOrNull()?.let { halfPts ->
                                currentFontSize = (halfPts / 2f).coerceIn(8f, 32f)
                            }
                        }
                        "br" -> {
                            val brType = getAttr(parser, "type")
                            if (brType.equals("page", ignoreCase = true)) {
                                sawPageBreakInParagraph = true
                            } else if (inTableCell) {
                                currentCellText.append(' ')
                            } else if (inParagraph) {
                                currentParagraphText.append('\n')
                            }
                        }
                        "tab" -> {
                            if (inTableCell) currentCellText.append(' ')
                            else if (inParagraph) currentParagraphText.append("    ")
                        }
                        "t" -> {
                            val textContent = parser.nextText()
                            if (inTableCell) {
                                currentCellText.append(textContent)
                            } else if (inParagraph) {
                                currentParagraphText.append(textContent)
                            }
                        }
                        "blip" -> {
                            val embedId = getAttr(parser, "embed")
                            val target = embedId?.let { relTargets[it] }
                            val bytes = target?.let { mediaMap[it] ?: mediaMap[it.removePrefix("word/")] }
                            if (bytes != null) {
                                elements.add(DocxElement.EmbeddedImage(bytes))
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (tag) {
                        "rPr" -> inRunProps = false
                        "p" -> if (inParagraph && !inTableCell) {
                            inParagraph = false
                            val isHeading1 = currentStyle.contains("Heading1", ignoreCase = true) ||
                                currentStyle.equals("Title", ignoreCase = true)
                            val isHeading2 = currentStyle.contains("Heading2", ignoreCase = true) ||
                                currentStyle.contains("Subtitle", ignoreCase = true)
                            val isHeading3 = currentStyle.contains("Heading3", ignoreCase = true)

                            val effectiveSize = when {
                                isHeading1 -> max(currentFontSize, 18f)
                                isHeading2 -> max(currentFontSize, 14.5f)
                                isHeading3 -> max(currentFontSize, 12.5f)
                                else -> currentFontSize
                            }
                            val effectiveBold = currentBold || isHeading1 || isHeading2 || isHeading3

                            val text = currentParagraphText.toString().trim()
                            if (text.isNotEmpty()) {
                                elements.add(
                                    DocxElement.Paragraph(
                                        text = text,
                                        fontSizePt = effectiveSize,
                                        isBold = effectiveBold,
                                        isItalic = currentItalic,
                                        alignment = currentAlign,
                                        isBullet = currentIsBullet,
                                        isHeading = isHeading1 || isHeading2 || isHeading3
                                    )
                                )
                            }
                            if (sawPageBreakInParagraph) {
                                elements.add(DocxElement.PageBreak)
                            }
                        } else if (inTableCell && currentCellText.isNotEmpty()) {
                            currentCellText.append(' ')
                        }
                        "tc" -> if (inTableCell) {
                            inTableCell = false
                            currentRowCells.add(currentCellText.toString().trim())
                        }
                        "tr" -> if (inTableRow) {
                            inTableRow = false
                            if (currentRowCells.isNotEmpty()) {
                                currentTableRows.add(currentRowCells)
                            }
                        }
                        "tbl" -> if (inTable) {
                            inTable = false
                            if (currentTableRows.isNotEmpty()) {
                                elements.add(DocxElement.Table(currentTableRows.map { it.toList() }))
                            }
                        }
                    }
                }
            }
            event = parser.next()
        }
        return elements
    }

    private fun getAttr(parser: XmlPullParser, localName: String): String? {
        for (i in 0 until parser.attributeCount) {
            val attrName = parser.getAttributeName(i)
            if (attrName == localName || attrName.endsWith(":$localName")) {
                return parser.getAttributeValue(i)
            }
        }
        return null
    }

    private fun renderDocxElementsToPdf(
        elements: List<DocxElement>,
        outputFile: File,
        pageRect: PDRectangle,
        onProgress: (Float) -> Unit
    ) {
        val marginX = 52f
        val marginTop = 56f
        val marginBottom = 52f
        val contentWidth = pageRect.width - marginX * 2f

        PDDocument().use { document ->
            var currentPage = PDPage(pageRect)
            document.addPage(currentPage)
            var cs = PDPageContentStream(document, currentPage)
            var cursorY = pageRect.height - marginTop

            fun startNewPage() {
                cs.close()
                currentPage = PDPage(pageRect)
                document.addPage(currentPage)
                cs = PDPageContentStream(document, currentPage)
                cursorY = pageRect.height - marginTop
            }

            fun ensureSpace(neededHeight: Float) {
                if (cursorY - neededHeight < marginBottom) {
                    startNewPage()
                }
            }

            if (elements.isEmpty()) {
                cs.beginText()
                cs.setFont(PDType1Font.HELVETICA, 11f)
                cs.newLineAtOffset(marginX, cursorY)
                cs.showText("(Empty Word document)")
                cs.endText()
            } else {
                elements.forEachIndexed { idx, element ->
                    when (element) {
                        is DocxElement.PageBreak -> {
                            startNewPage()
                        }
                        is DocxElement.Paragraph -> {
                            val font = when {
                                element.isBold && element.isItalic -> PDType1Font.HELVETICA_BOLD_OBLIQUE
                                element.isBold -> PDType1Font.HELVETICA_BOLD
                                element.isItalic -> PDType1Font.HELVETICA_OBLIQUE
                                else -> PDType1Font.HELVETICA
                            }
                            val fontSize = element.fontSizePt
                            val leading = fontSize * 1.42f
                            if (element.isHeading) {
                                cursorY -= 6f
                            }
                            val prefix = if (element.isBullet) "*  " else ""
                            val indent = if (element.isBullet) 14f else 0f
                            val rawParagraphs = element.text.split("\n")

                            rawParagraphs.forEachIndexed { lineIdx, rawLine ->
                                val safe = PdfProcessor.sanitizeForWinAnsi(
                                    if (lineIdx == 0) prefix + rawLine else rawLine
                                )
                                val wrappedLines = wrapText(safe, font, fontSize, contentWidth - indent)
                                for (line in wrappedLines) {
                                    ensureSpace(leading)
                                    val lineWidth = font.getStringWidth(line) / 1000f * fontSize
                                    val drawX = when (element.alignment) {
                                        "center" -> marginX + (contentWidth - lineWidth) / 2f
                                        "right" -> marginX + contentWidth - lineWidth
                                        else -> marginX + indent
                                    }
                                    if (element.isHeading) {
                                        cs.setNonStrokingColor(23, 37, 84)
                                    } else {
                                        cs.setNonStrokingColor(20, 28, 42)
                                    }
                                    cs.beginText()
                                    cs.setFont(font, fontSize)
                                    cs.newLineAtOffset(drawX, cursorY)
                                    cs.showText(line)
                                    cs.endText()
                                    cursorY -= leading
                                }
                            }
                            cursorY -= if (element.isHeading) 6f else 5f
                        }
                        is DocxElement.Table -> {
                            val colCount = element.rows.maxOfOrNull { it.size }?.coerceAtLeast(1) ?: 1
                            val colWidth = contentWidth / colCount
                            val cellPad = 5f
                            val font = PDType1Font.HELVETICA
                            val headerFont = PDType1Font.HELVETICA_BOLD
                            val fontSize = 9.5f
                            val lineHeight = 13f

                            element.rows.forEachIndexed { rowIndex, cells ->
                                val rowFont = if (rowIndex == 0) headerFont else font
                                val wrappedCells = (0 until colCount).map { col ->
                                    val txt = PdfProcessor.sanitizeForWinAnsi(cells.getOrElse(col) { "" })
                                    wrapText(txt, rowFont, fontSize, (colWidth - cellPad * 2f).coerceAtLeast(24f))
                                }
                                val maxLines = wrappedCells.maxOfOrNull { max(1, it.size) } ?: 1
                                val rowHeight = maxLines * lineHeight + cellPad * 2f

                                ensureSpace(rowHeight + 4f)

                                val rowTop = cursorY
                                val rowBottom = cursorY - rowHeight

                                // Header fill
                                if (rowIndex == 0) {
                                    cs.setNonStrokingColor(239, 246, 255)
                                    cs.addRect(marginX, rowBottom, contentWidth, rowHeight)
                                    cs.fill()
                                }

                                // Draw cell borders & text
                                cs.setStrokingColor(203, 213, 225)
                                cs.setLineWidth(0.6f)
                                for (col in 0 until colCount) {
                                    val cellX = marginX + col * colWidth
                                    cs.addRect(cellX, rowBottom, colWidth, rowHeight)
                                    cs.stroke()

                                    cs.setNonStrokingColor(15, 23, 42)
                                    var textY = rowTop - cellPad - fontSize
                                    wrappedCells[col].forEach { line ->
                                        cs.beginText()
                                        cs.setFont(rowFont, fontSize)
                                        cs.newLineAtOffset(cellX + cellPad, textY)
                                        cs.showText(line)
                                        cs.endText()
                                        textY -= lineHeight
                                    }
                                }
                                cursorY = rowBottom
                            }
                            cursorY -= 10f
                        }
                        is DocxElement.EmbeddedImage -> {
                            val bmp = BitmapFactory.decodeByteArray(element.bytes, 0, element.bytes.size)
                            if (bmp != null) {
                                try {
                                    val scale = min(
                                        contentWidth / bmp.width.coerceAtLeast(1).toFloat(),
                                        320f / bmp.height.coerceAtLeast(1).toFloat()
                                    ).coerceAtMost(1f)
                                    val drawW = bmp.width * scale
                                    val drawH = bmp.height * scale
                                    ensureSpace(drawH + 12f)
                                    val pdImg = JPEGFactory.createFromImage(document, bmp, 0.85f)
                                    val drawX = marginX + (contentWidth - drawW) / 2f
                                    cs.drawImage(pdImg, drawX, cursorY - drawH, drawW, drawH)
                                    cursorY -= (drawH + 12f)
                                } finally {
                                    bmp.recycle()
                                }
                            }
                        }
                    }
                    onProgress((idx + 1).toFloat() / elements.size)
                }
            }

            cs.close()
            document.save(outputFile)
        }
    }

    private fun wrapText(
        text: String,
        font: PDType1Font,
        fontSize: Float,
        maxWidth: Float
    ): List<String> {
        if (text.isBlank()) return listOf("")
        val words = text.split(Regex("\\s+"))
        val lines = mutableListOf<String>()
        val current = StringBuilder()

        for (word in words) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            val width = font.getStringWidth(candidate) / 1000f * fontSize
            if (width <= maxWidth) {
                current.setLength(0)
                current.append(candidate)
            } else {
                if (current.isNotEmpty()) {
                    lines.add(current.toString())
                    current.setLength(0)
                }
                // Break overly long single tokens cleanly
                if (font.getStringWidth(word) / 1000f * fontSize > maxWidth) {
                    var chunk = ""
                    for (c in word) {
                        val next = chunk + c
                        if (font.getStringWidth(next) / 1000f * fontSize > maxWidth && chunk.isNotEmpty()) {
                            lines.add(chunk)
                            chunk = c.toString()
                        } else {
                            chunk = next
                        }
                    }
                    current.append(chunk)
                } else {
                    current.append(word)
                }
            }
        }
        if (current.isNotEmpty()) {
            lines.add(current.toString())
        }
        return lines
    }

    private fun writeZipEntry(zip: ZipOutputStream, entryName: String, content: String) {
        zip.putNextEntry(ZipEntry(entryName))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun escapeXml(input: String): String {
        val sb = StringBuilder(input.length + 16)
        for (ch in input) {
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&apos;")
                else -> {
                    // Strip invalid XML 1.0 control characters
                    val c = ch.code
                    if (c == 0x9 || c == 0xA || c == 0xD || c in 0x20..0xD7FF || c in 0xE000..0xFFFD) {
                        sb.append(ch)
                    }
                }
            }
        }
        return sb.toString()
    }
}

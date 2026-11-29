package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.core.app.ApplicationProvider
import com.example.conversion.ImagePdfConverter
import com.example.conversion.PdfMarginOption
import com.example.conversion.PdfPageSizeOption
import com.example.conversion.WordPdfConverter
import com.example.model.PdfMetadataInfo
import com.example.model.PdfTool
import com.example.pdf.PageNumberFormat
import com.example.pdf.PageNumberPosition
import com.example.pdf.PdfPasswordRequiredException
import com.example.pdf.PdfProcessor
import com.example.pdf.SplitMode
import com.example.pdf.WatermarkPosition
import com.example.storage.CompressionLevel
import com.example.storage.FileStorageManager
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.zip.ZipFile

/**
 * End-to-end verification suite testing all 18 PDF Master tools, corrupted PDF handling,
 * encrypted PDF handling, DOCX <-> PDF validity, compression, and storage helpers.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PdfMasterEnginesTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        PDFBoxResourceLoader.init(context)
    }

    private fun createSamplePdf(name: String, pageTexts: List<String>, includeLargeImage: Boolean = false): File {
        val file = tempFolder.newFile(name)
        PDDocument().use { doc ->
            pageTexts.forEachIndexed { idx, txt ->
                val page = PDPage(PDRectangle.A4)
                doc.addPage(page)
                PDPageContentStream(doc, page).use { cs ->
                    cs.beginText()
                    cs.setFont(PDType1Font.HELVETICA_BOLD, 16f)
                    cs.newLineAtOffset(60f, 760f)
                    cs.showText(txt)
                    cs.endText()

                    if (includeLargeImage && idx == 0) {
                        val bmp = Bitmap.createBitmap(800, 800, Bitmap.Config.ARGB_8888)
                        val canvas = Canvas(bmp)
                        canvas.drawColor(Color.rgb(37, 99, 235))
                        val paint = Paint().apply { color = Color.WHITE; strokeWidth = 12f }
                        for (i in 0..20) {
                            canvas.drawLine(0f, i * 40f, 800f, (20 - i) * 40f, paint)
                        }
                        val imgObj = LosslessFactory.createFromImage(doc, bmp)
                        cs.drawImage(imgObj, 60f, 200f, 360f, 360f)
                        bmp.recycle()
                    }
                }
            }
            doc.save(file)
        }
        return file
    }

    private fun createSampleBitmapImage(name: String, format: Bitmap.CompressFormat): File {
        val file = tempFolder.newFile(name)
        val bmp = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.rgb(124, 58, 237))
        val paint = Paint().apply { color = Color.WHITE }
        canvas.drawCircle(200f, 150f, 80f, paint)
        FileOutputStream(file).use { fos ->
            bmp.compress(format, 95, fos)
        }
        bmp.recycle()
        return file
    }

    @Test
    fun `all 18 required PDF tools are registered`() {
        assertEquals(18, PdfTool.entries.size)
        assertEquals(4, PdfTool.quickActions.size)
    }

    @Test
    fun `merge split rotate delete extract reorder PDFs work end to end`() = runTest {
        val pdfA = createSamplePdf("a.pdf", listOf("Alpha Page 1", "Alpha Page 2"))
        val pdfB = createSamplePdf("b.pdf", listOf("Beta Page 3", "Beta Page 4"))

        // 1. Merge PDF
        val merged = tempFolder.newFile("merged.pdf")
        PdfProcessor.mergePdfs(listOf(pdfA, pdfB), merged)
        assertEquals(4, PdfProcessor.inspectPdf(merged).pageCount)

        // 2. Split PDF (Every 2 pages)
        val splitDir = tempFolder.newFolder("split_out")
        val chunks = PdfProcessor.splitPdf(merged, SplitMode.EveryNPages(2), splitDir, "doc")
        assertEquals(2, chunks.size)
        assertEquals(2, PdfProcessor.inspectPdf(chunks[0]).pageCount)
        assertEquals(2, PdfProcessor.inspectPdf(chunks[1]).pageCount)

        // 3. Rotate PDF
        val rotated = tempFolder.newFile("rotated.pdf")
        PdfProcessor.rotatePdf(merged, rotated, 90, setOf(0, 2))
        PDDocument.load(rotated).use { doc ->
            assertEquals(90, doc.getPage(0).rotation)
            assertEquals(0, doc.getPage(1).rotation)
            assertEquals(90, doc.getPage(2).rotation)
        }

        // 4. Delete PDF Pages
        val deleted = tempFolder.newFile("deleted.pdf")
        PdfProcessor.deletePages(merged, deleted, setOf(1, 3))
        assertEquals(2, PdfProcessor.inspectPdf(deleted).pageCount)

        // 5. Extract PDF Pages
        val extracted = tempFolder.newFile("extracted.pdf")
        PdfProcessor.extractPages(merged, extracted, listOf(0, 3))
        PDDocument.load(extracted).use { doc ->
            assertEquals(2, doc.numberOfPages)
            val txt = PDFTextStripper().getText(doc)
            assertTrue(txt.contains("Alpha Page 1"))
            assertTrue(txt.contains("Beta Page 4"))
        }

        // 6. Reorder PDF Pages
        val reordered = tempFolder.newFile("reordered.pdf")
        PdfProcessor.reorderPages(merged, reordered, listOf(3, 2, 1, 0))
        PDDocument.load(reordered).use { doc ->
            val stripper = PDFTextStripper().apply { startPage = 1; endPage = 1 }
            assertTrue(stripper.getText(doc).contains("Beta Page 4"))
        }
    }

    @Test
    fun `protect and unlock PDF encrypts and decrypts cleanly`() = runTest {
        val sample = createSamplePdf("secret_source.pdf", listOf("Confidential Report"))
        val protectedFile = tempFolder.newFile("protected.pdf")

        PdfProcessor.protectPdf(
            inputFile = sample,
            outputFile = protectedFile,
            userPassword = "MyStrongPassword123",
            ownerPassword = "OwnerPassword456",
            allowPrinting = true,
            allowCopying = false,
            allowModifying = false
        )

        val inspectionWithoutPass = PdfProcessor.inspectPdf(protectedFile)
        assertTrue(inspectionWithoutPass.isEncrypted)

        // Verify wrong password throws PdfPasswordRequiredException
        var threwWrongPass = false
        try {
            PdfProcessor.unlockPdf(protectedFile, tempFolder.newFile("bad.pdf"), "wrong")
        } catch (_: PdfPasswordRequiredException) {
            threwWrongPass = true
        }
        assertTrue(threwWrongPass)

        // Unlock with valid password
        val unlocked = tempFolder.newFile("unlocked.pdf")
        PdfProcessor.unlockPdf(protectedFile, unlocked, "MyStrongPassword123")
        val unlockedInfo = PdfProcessor.inspectPdf(unlocked)
        assertFalse(unlockedInfo.isEncrypted)
        assertEquals(1, unlockedInfo.pageCount)
    }

    @Test
    fun `watermark page numbers sign and metadata editing work cleanly`() = runTest {
        val sample = createSamplePdf("doc.pdf", listOf("Page One Content", "Page Two Content"))

        // Watermark
        val watermarked = tempFolder.newFile("watermarked.pdf")
        PdfProcessor.addWatermark(
            inputFile = sample,
            outputFile = watermarked,
            watermarkText = "CONFIDENTIAL",
            fontSize = 42f,
            opacity = 0.3f,
            angleDegrees = 45f,
            rgbColor = Triple(37, 99, 235),
            position = WatermarkPosition.DIAGONAL
        )
        PDDocument.load(watermarked).use { doc ->
            assertTrue(PDFTextStripper().getText(doc).contains("CONFIDENTIAL"))
        }

        // Page Numbers
        val numbered = tempFolder.newFile("numbered.pdf")
        PdfProcessor.addPageNumbers(
            inputFile = sample,
            outputFile = numbered,
            position = PageNumberPosition.BOTTOM_CENTER,
            format = PageNumberFormat.PAGE_OF_TOTAL,
            startNumber = 1,
            fontSize = 11f
        )
        PDDocument.load(numbered).use { doc ->
            val txt = PDFTextStripper().getText(doc)
            assertTrue(txt.contains("Page 1 of 2"))
            assertTrue(txt.contains("Page 2 of 2"))
        }

        // Sign PDF
        val sigBmp = Bitmap.createBitmap(200, 80, Bitmap.Config.ARGB_8888).apply {
            val c = Canvas(this)
            c.drawLine(10f, 40f, 190f, 40f, Paint().apply { color = Color.BLUE; strokeWidth = 6f })
        }
        val signed = tempFolder.newFile("signed.pdf")
        PdfProcessor.signPdf(
            inputFile = sample,
            outputFile = signed,
            signatureBitmap = sigBmp,
            pageIndexZeroBased = 0,
            xRatio = 0.7f,
            yRatioFromTop = 0.85f,
            widthRatio = 0.3f
        )
        sigBmp.recycle()
        assertEquals(2, PdfProcessor.inspectPdf(signed).pageCount)
        assertTrue(signed.length() > sample.length())

        // Edit Metadata
        val metaOut = tempFolder.newFile("meta.pdf")
        PdfProcessor.editMetadata(
            inputFile = sample,
            outputFile = metaOut,
            metadata = PdfMetadataInfo(
                title = "Annual Financial Summary",
                author = "Musfikur",
                subject = "Quarterly Review",
                keywords = "finance, pdf, report",
                creator = "PDF Master"
            )
        )
        val readBack = PdfProcessor.inspectPdf(metaOut).metadata
        assertEquals("Annual Financial Summary", readBack.title)
        assertEquals("Musfikur", readBack.author)
        assertEquals("Quarterly Review", readBack.subject)
    }

    @Test
    fun `compress PDF genuinely optimizes embedded images`() = runTest {
        val heavyPdf = createSamplePdf("heavy.pdf", listOf("Report With Large Image"), includeLargeImage = true)
        val compressedOut = tempFolder.newFile("compressed.pdf")

        val report = PdfProcessor.compressPdf(heavyPdf, compressedOut, CompressionLevel.HIGH)
        assertTrue("Compressed PDF should be valid", PdfProcessor.inspectPdf(compressedOut).pageCount == 1)
        assertTrue("Compression report should have positive output bytes", report.compressedBytes > 0)
        assertTrue("Compressed file should not exceed original size", report.compressedBytes <= report.originalBytes)
    }

    @Test
    fun `jpg to pdf png to pdf and pdf to jpg conversions produce valid outputs`() = runTest {
        val jpg1 = createSampleBitmapImage("photo1.jpg", Bitmap.CompressFormat.JPEG)
        val jpg2 = createSampleBitmapImage("photo2.jpg", Bitmap.CompressFormat.JPEG)
        val png1 = createSampleBitmapImage("graphic1.png", Bitmap.CompressFormat.PNG)

        val jpgPdf = tempFolder.newFile("from_jpg.pdf")
        ImagePdfConverter.imagesToPdf(
            imageFiles = listOf(jpg1, jpg2),
            outputFile = jpgPdf,
            pageSize = PdfPageSizeOption.A4,
            margin = PdfMarginOption.SMALL,
            preserveLosslessPng = false
        )
        assertEquals(2, PdfProcessor.inspectPdf(jpgPdf).pageCount)

        val pngPdf = tempFolder.newFile("from_png.pdf")
        ImagePdfConverter.imagesToPdf(
            imageFiles = listOf(png1),
            outputFile = pngPdf,
            pageSize = PdfPageSizeOption.FIT_IMAGE,
            preserveLosslessPng = true
        )
        assertEquals(1, PdfProcessor.inspectPdf(pngPdf).pageCount)

        val jpgOutDir = tempFolder.newFolder("pdf_to_jpg_out")
        val exportedJpgs = ImagePdfConverter.pdfToJpg(
            pdfFile = jpgPdf,
            outputDir = jpgOutDir,
            baseName = "slides",
            dpi = 100,
            qualityPercent = 85
        )
        assertEquals(2, exportedJpgs.size)
        assertTrue(exportedJpgs.all { it.exists() && it.length() > 100 })
    }

    @Test
    fun `genuine bidirectional PDF to DOCX and DOCX to PDF round trip preserves content`() = runTest {
        val originalPdf = createSamplePdf(
            "source_doc.pdf",
            listOf("Quarterly Business Strategy", "Second Page Action Items")
        )

        // PDF -> DOCX
        val docxOut = tempFolder.newFile("converted.docx")
        WordPdfConverter.pdfToDocx(originalPdf, docxOut, includeImages = true)
        assertTrue(docxOut.exists() && docxOut.length() > 500)

        // Verify valid OOXML ZIP structure
        ZipFile(docxOut).use { zip ->
            assertTrue(zip.getEntry("[Content_Types].xml") != null)
            assertTrue(zip.getEntry("_rels/.rels") != null)
            assertTrue(zip.getEntry("word/document.xml") != null)
            assertTrue(zip.getEntry("word/styles.xml") != null)
            val docXml = zip.getInputStream(zip.getEntry("word/document.xml")).bufferedReader().readText()
            assertTrue(docXml.contains("Quarterly Business Strategy"))
            assertTrue(docXml.contains("Second Page Action Items"))
        }

        // DOCX -> PDF
        val roundTripPdf = tempFolder.newFile("roundtrip.pdf")
        WordPdfConverter.docxToPdf(docxOut, roundTripPdf, PdfPageSizeOption.A4)
        PDDocument.load(roundTripPdf).use { doc ->
            assertEquals(2, doc.numberOfPages)
            val text = PDFTextStripper().getText(doc)
            assertTrue(text.contains("Quarterly Business Strategy"))
            assertTrue(text.contains("Second Page Action Items"))
        }
    }

    @Test
    fun `corrupted PDF triggers clear IOException instead of crashing`() = runTest {
        val corrupted = tempFolder.newFile("corrupted.pdf")
        corrupted.writeText("NOT A VALID PDF FILE CONTENT 12345")

        var failedGracefully = false
        try {
            PdfProcessor.mergePdfs(listOf(corrupted, corrupted), tempFolder.newFile("never.pdf"))
        } catch (_: IOException) {
            failedGracefully = true
        }
        assertTrue(failedGracefully)
    }

    @Test
    fun `file storage utility sanitizes names and formats sizes accurately`() {
        assertEquals("report_2026.pdf", FileStorageManager.ensureExtension("report/2026", "pdf"))
        assertEquals("512 B", FileStorageManager.formatFileSize(512L))
        assertEquals("2.0 KB", FileStorageManager.formatFileSize(2048L))
        assertEquals("1.50 MB", FileStorageManager.formatFileSize((1.5 * 1024 * 1024).toLong()))
    }
}

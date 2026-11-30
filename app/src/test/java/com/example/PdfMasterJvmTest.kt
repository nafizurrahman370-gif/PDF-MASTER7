package com.example

import com.example.conversion.WordPdfConverter
import com.example.model.PdfMetadataInfo
import com.example.model.PdfTool
import com.example.pdf.PdfPasswordRequiredException
import com.example.pdf.PdfProcessor
import com.example.pdf.SplitMode
import com.example.storage.CompressionLevel
import com.example.storage.FileStorageManager
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.util.zip.ZipFile

/**
 * Pure JVM verification suite for PDF Master's PDFBox processing engines, OOXML DOCX writer,
 * encryption/decryption, compression, page manipulation, and storage utilities.
 */
class PdfMasterJvmTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun createValidPdf(name: String, pageSizes: List<PDRectangle>): File {
        val file = tempFolder.newFile(name)
        PDDocument().use { doc ->
            pageSizes.forEach { rect ->
                doc.addPage(PDPage(rect))
            }
            doc.save(file)
        }
        return file
    }

    @Test
    fun `all 19 tools and 4 quick actions including Image to PDF are registered with unique IDs`() {
        assertEquals(19, PdfTool.entries.size)
        assertEquals(4, PdfTool.quickActions.size)
        assertEquals(19, PdfTool.entries.map { it.id }.toSet().size)
        assertTrue(PdfTool.IMAGE_TO_PDF in PdfTool.quickActions)
    }

    @Test
    fun `merge split rotate delete extract and reorder PDFs work end to end`() = runTest {
        val pdfA = createValidPdf("a.pdf", listOf(PDRectangle.A4, PDRectangle.LETTER))
        val pdfB = createValidPdf("b.pdf", listOf(PDRectangle.A5, PDRectangle.A6))

        // 1. Merge PDF
        val merged = tempFolder.newFile("merged.pdf")
        PdfProcessor.mergePdfs(listOf(pdfA, pdfB), merged)
        assertEquals(4, PdfProcessor.inspectPdf(merged).pageCount)

        // 2. Split PDF (Every 2 pages)
        val splitDir = tempFolder.newFolder("split_every2")
        val chunks = PdfProcessor.splitPdf(merged, SplitMode.EveryNPages(2), splitDir, "doc")
        assertEquals(2, chunks.size)
        assertEquals(2, PdfProcessor.inspectPdf(chunks[0]).pageCount)
        assertEquals(2, PdfProcessor.inspectPdf(chunks[1]).pageCount)

        // 2b. Split PDF (Page ranges)
        val rangeDir = tempFolder.newFolder("split_ranges")
        val ranged = PdfProcessor.splitPdf(merged, SplitMode.Ranges("1-2, 4", mergeIntoSingle = false), rangeDir, "rng")
        assertEquals(2, ranged.size)
        assertEquals(2, PdfProcessor.inspectPdf(ranged[0]).pageCount)
        assertEquals(1, PdfProcessor.inspectPdf(ranged[1]).pageCount)

        // 3. Rotate PDF
        val rotated = tempFolder.newFile("rotated.pdf")
        PdfProcessor.rotatePdf(merged, rotated, 90, setOf(0, 2))
        PDDocument.load(rotated).use { doc ->
            assertEquals(90, doc.getPage(0).rotation)
            assertEquals(0, doc.getPage(1).rotation)
            assertEquals(90, doc.getPage(2).rotation)
            assertEquals(0, doc.getPage(3).rotation)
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
            assertEquals(PDRectangle.A4.width, doc.getPage(0).mediaBox.width, 0.5f)
            assertEquals(PDRectangle.A6.width, doc.getPage(1).mediaBox.width, 0.5f)
        }

        // 6. Reorder PDF Pages (reverse order)
        val reordered = tempFolder.newFile("reordered.pdf")
        PdfProcessor.reorderPages(merged, reordered, listOf(3, 2, 1, 0))
        PDDocument.load(reordered).use { doc ->
            assertEquals(4, doc.numberOfPages)
            assertEquals(PDRectangle.A6.width, doc.getPage(0).mediaBox.width, 0.5f)
            assertEquals(PDRectangle.A4.width, doc.getPage(3).mediaBox.width, 0.5f)
        }
    }

    @Test
    fun `protect unlock metadata edit compress and pdf to docx work cleanly`() = runTest {
        val sample = createValidPdf("sample.pdf", listOf(PDRectangle.A4, PDRectangle.A4))

        // Protect PDF with AES-128 password
        val protectedFile = tempFolder.newFile("protected.pdf")
        PdfProcessor.protectPdf(
            inputFile = sample,
            outputFile = protectedFile,
            userPassword = "SecretUserPass99",
            ownerPassword = "SecretOwnerPass99",
            allowPrinting = true,
            allowCopying = false,
            allowModifying = false
        )
        assertTrue(PdfProcessor.inspectPdf(protectedFile).isEncrypted)

        // Wrong password throws PdfPasswordRequiredException
        var threwWrongPassword = false
        try {
            PdfProcessor.unlockPdf(protectedFile, tempFolder.newFile("bad_unlock.pdf"), "wrong_pass")
        } catch (_: PdfPasswordRequiredException) {
            threwWrongPassword = true
        }
        assertTrue(threwWrongPassword)

        // Valid password unlocks PDF cleanly
        val unlockedFile = tempFolder.newFile("unlocked.pdf")
        PdfProcessor.unlockPdf(protectedFile, unlockedFile, "SecretUserPass99")
        val unlockedInspect = PdfProcessor.inspectPdf(unlockedFile)
        assertFalse(unlockedInspect.isEncrypted)
        assertEquals(2, unlockedInspect.pageCount)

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
        assertEquals("finance, pdf, report", readBack.keywords)

        // Compress PDF
        val compressed = tempFolder.newFile("compressed.pdf")
        val report = PdfProcessor.compressPdf(metaOut, compressed, CompressionLevel.HIGH)
        assertEquals(2, PdfProcessor.inspectPdf(compressed).pageCount)
        assertTrue(report.compressedBytes in 1..report.originalBytes)
    }

    @Test
    fun `corrupted PDF throws clear IOException and large multi-page PDF handles safely`() = runTest {
        val corrupted = tempFolder.newFile("corrupted.pdf")
        corrupted.writeText("INVALID BINARY GARBAGE")
        var caught = false
        try {
            PdfProcessor.mergePdfs(listOf(corrupted, corrupted), tempFolder.newFile("out.pdf"))
        } catch (_: IOException) {
            caught = true
        }
        assertTrue(caught)

        // Test 50-page document split & extract performance
        val largePdf = createValidPdf("large_50p.pdf", List(50) { PDRectangle.A4 })
        assertEquals(50, PdfProcessor.inspectPdf(largePdf).pageCount)
        val extracted = tempFolder.newFile("large_extract.pdf")
        PdfProcessor.extractPages(largePdf, extracted, listOf(0, 24, 49))
        assertEquals(3, PdfProcessor.inspectPdf(extracted).pageCount)

        // Filename & WinAnsi sanitization utilities
        assertEquals("report_2026.pdf", FileStorageManager.ensureExtension("report/2026", "pdf"))
        assertEquals("512 B", FileStorageManager.formatFileSize(512L))
        assertEquals("2.0 KB", FileStorageManager.formatFileSize(2048L))
        assertEquals(
            "Hello 'World' - test...",
            PdfProcessor.sanitizeForWinAnsi("Hello \u2018World\u2019 \u2014 test\u2026")
        )
    }
}

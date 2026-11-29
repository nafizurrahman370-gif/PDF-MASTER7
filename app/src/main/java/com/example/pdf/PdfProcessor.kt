package com.example.pdf

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.model.PdfMetadataInfo
import com.example.storage.CompressionLevel
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.util.Matrix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.Calendar
import kotlin.math.max
import kotlin.math.min

class PdfPasswordRequiredException(message: String = "This PDF is password-protected.") : IOException(message)

data class PdfInspection(
    val pageCount: Int,
    val isEncrypted: Boolean,
    val metadata: PdfMetadataInfo
)

enum class WatermarkPosition(val label: String) {
    DIAGONAL("Diagonal Center"),
    CENTER("Horizontal Center"),
    TOP_HEADER("Top Banner"),
    BOTTOM_FOOTER("Bottom Banner")
}

enum class PageNumberPosition(val label: String) {
    BOTTOM_CENTER("Bottom Center"),
    BOTTOM_RIGHT("Bottom Right"),
    BOTTOM_LEFT("Bottom Left"),
    TOP_CENTER("Top Center"),
    TOP_RIGHT("Top Right")
}

enum class PageNumberFormat(val label: String) {
    NUMBER_ONLY("1, 2, 3"),
    PAGE_PREFIX("Page 1"),
    NUMBER_OF_TOTAL("1 / N"),
    PAGE_OF_TOTAL("Page 1 of N")
}

sealed class SplitMode {
    data class Ranges(val rangeExpression: String, val mergeIntoSingle: Boolean = false) : SplitMode()
    data class EveryNPages(val pagesPerChunk: Int) : SplitMode()
}

data class CompressionReport(
    val outputFile: File,
    val originalBytes: Long,
    val compressedBytes: Long,
    val imagesOptimized: Int
)

object PdfProcessor {

    private fun memorySetting(): MemoryUsageSetting =
        MemoryUsageSetting.setupMixed(24L * 1024L * 1024L)

    private fun loadDocument(file: File, password: String?): PDDocument {
        return try {
            if (password.isNullOrEmpty()) {
                PDDocument.load(file, memorySetting())
            } else {
                PDDocument.load(file, password, memorySetting())
            }
        } catch (e: InvalidPasswordException) {
            throw PdfPasswordRequiredException(
                if (password.isNullOrEmpty()) {
                    "This PDF is password-protected. Please enter its password."
                } else {
                    "Incorrect password. Please verify the PDF password and try again."
                }
            )
        } catch (e: Exception) {
            throw IOException("Unable to read PDF file. It may be corrupted or unsupported: ${e.message}", e)
        }
    }

    suspend fun inspectPdf(file: File, password: String? = null): PdfInspection =
        withContext(Dispatchers.IO) {
            try {
                loadDocument(file, password).use { doc ->
                    val info = doc.documentInformation
                    PdfInspection(
                        pageCount = doc.numberOfPages,
                        isEncrypted = doc.isEncrypted,
                        metadata = PdfMetadataInfo(
                            title = info?.title.orEmpty(),
                            author = info?.author.orEmpty(),
                            subject = info?.subject.orEmpty(),
                            keywords = info?.keywords.orEmpty(),
                            creator = info?.creator.orEmpty()
                        )
                    )
                }
            } catch (e: PdfPasswordRequiredException) {
                PdfInspection(
                    pageCount = 0,
                    isEncrypted = true,
                    metadata = PdfMetadataInfo()
                )
            }
        }

    suspend fun mergePdfs(
        inputFiles: List<File>,
        outputFile: File,
        onProgress: (Float) -> Unit = {}
    ): File = withContext(Dispatchers.IO) {
        if (inputFiles.size < 2) {
            throw IllegalArgumentException("Please select at least 2 PDF files to merge.")
        }
        onProgress(0.05f)
        // Pre-validate every file so encrypted/corrupted inputs report exact filename
        inputFiles.forEachIndexed { idx, f ->
            loadDocument(f, null).use { doc ->
                if (doc.numberOfPages == 0) {
                    throw IOException("${f.name} has no pages.")
                }
            }
            onProgress(0.05f + 0.35f * ((idx + 1).toFloat() / inputFiles.size))
        }

        val merger = PDFMergerUtility()
        merger.destinationFileName = outputFile.absolutePath
        inputFiles.forEach { merger.addSource(it) }
        onProgress(0.55f)
        merger.mergeDocuments(memorySetting())
        onProgress(1f)
        outputFile
    }

    suspend fun splitPdf(
        inputFile: File,
        mode: SplitMode,
        outputDir: File,
        baseName: String,
        password: String? = null,
        onProgress: (Float) -> Unit = {}
    ): List<File> = withContext(Dispatchers.IO) {
        loadDocument(inputFile, password).use { sourceDoc ->
            val totalPages = sourceDoc.numberOfPages
            if (totalPages == 0) throw IOException("PDF has no pages to split.")

            val pageGroups: List<Pair<String, List<Int>>> = when (mode) {
                is SplitMode.EveryNPages -> {
                    val step = mode.pagesPerChunk.coerceAtLeast(1)
                    val groups = mutableListOf<Pair<String, List<Int>>>()
                    var start = 0
                    var part = 1
                    while (start < totalPages) {
                        val end = min(start + step, totalPages)
                        val indices = (start until end).toList()
                        val label = if (indices.size == 1) "page_${start + 1}" else "part_${part}_p${start + 1}-${end}"
                        groups.add(label to indices)
                        start = end
                        part++
                    }
                    groups
                }
                is SplitMode.Ranges -> {
                    val parsedGroups = parsePageRangeGroups(mode.rangeExpression, totalPages)
                    if (parsedGroups.isEmpty()) {
                        throw IllegalArgumentException(
                            "Enter valid page ranges between 1 and $totalPages (e.g., 1-3, 5)."
                        )
                    }
                    if (mode.mergeIntoSingle) {
                        val combined = parsedGroups.flatten()
                        listOf("split_selection" to combined)
                    } else {
                        parsedGroups.mapIndexed { idx, pages ->
                            val first = pages.first() + 1
                            val last = pages.last() + 1
                            val suffix = if (first == last) "page_$first" else "part${idx + 1}_p${first}-${last}"
                            suffix to pages
                        }
                    }
                }
            }

            if (!outputDir.exists()) outputDir.mkdirs()
            val results = mutableListOf<File>()

            pageGroups.forEachIndexed { index, (suffix, indicesToKeep) ->
                val outFile = File(outputDir, "${baseName}_${suffix}.pdf")
                // Re-open source per chunk and retain selected pages in order to keep resources intact
                loadDocument(inputFile, password).use { workingDoc ->
                    workingDoc.isAllSecurityToBeRemoved = true
                    val selectedPages = indicesToKeep.map { workingDoc.getPage(it) }
                    val originalCount = workingDoc.numberOfPages
                    for (i in originalCount - 1 downTo 0) {
                        workingDoc.removePage(i)
                    }
                    selectedPages.forEach { workingDoc.addPage(it) }
                    workingDoc.save(outFile)
                }
                results.add(outFile)
                onProgress((index + 1).toFloat() / pageGroups.size)
            }
            results
        }
    }

    suspend fun compressPdf(
        inputFile: File,
        outputFile: File,
        level: CompressionLevel,
        password: String? = null,
        onProgress: (Float) -> Unit = {}
    ): CompressionReport = withContext(Dispatchers.IO) {
        val originalSize = inputFile.length()
        var optimizedImages = 0

        loadDocument(inputFile, password).use { doc ->
            doc.isAllSecurityToBeRemoved = true
            // Strip bulky XMP XML metadata if present
            doc.documentCatalog?.metadata = null

            val totalPages = doc.numberOfPages.coerceAtLeast(1)
            val visitedObjects = mutableSetOf<Any>()

            for (pageIndex in 0 until doc.numberOfPages) {
                val page = doc.getPage(pageIndex)
                // Remove optional page thumbnail stream
                page.cosObject.removeItem(COSName.THUMB)

                // Re-compress embedded images in page resources
                optimizedImages += optimizeResources(
                    doc = doc,
                    resources = page.resources,
                    level = level,
                    visitedObjects = visitedObjects
                )

                // Ensure page content streams use FlateDecode compression
                val contentCos = page.cosObject.getDictionaryObject(COSName.CONTENTS)
                if (contentCos is com.tom_roush.pdfbox.cos.COSStream) {
                    if (contentCos.filters == null) {
                        val rawBytes = contentCos.createInputStream().use { it.readBytes() }
                        contentCos.createOutputStream(COSName.FLATE_DECODE).use { out ->
                            out.write(rawBytes)
                        }
                    }
                }

                onProgress(0.1f + 0.8f * ((pageIndex + 1).toFloat() / totalPages))
            }

            doc.save(outputFile)
        }

        // If the original PDF was already ultra-minimal text and our re-save wasn't smaller,
        // keep the smaller version cleanly and report real byte sizes honestly.
        if (outputFile.length() > originalSize && optimizedImages == 0) {
            inputFile.copyTo(outputFile, overwrite = true)
        }

        onProgress(1f)
        CompressionReport(
            outputFile = outputFile,
            originalBytes = originalSize,
            compressedBytes = outputFile.length(),
            imagesOptimized = optimizedImages
        )
    }

    private fun optimizeResources(
        doc: PDDocument,
        resources: PDResources?,
        level: CompressionLevel,
        visitedObjects: MutableSet<Any>
    ): Int {
        if (resources == null) return 0
        var count = 0
        val names = try {
            resources.xObjectNames?.toList().orEmpty()
        } catch (_: Exception) {
            emptyList()
        }

        for (name in names) {
            val xObj = try {
                resources.getXObject(name)
            } catch (_: Exception) {
                null
            } ?: continue

            val key = xObj.cosObject
            if (!visitedObjects.add(key)) continue

            when (xObj) {
                is PDFormXObject -> {
                    count += optimizeResources(doc, xObj.resources, level, visitedObjects)
                }
                is PDImageXObject -> {
                    // Skip soft masks or stencil masks to preserve transparency cleanly
                    if (xObj.isStencil || xObj.softMask != null) continue
                    val origStreamLen = xObj.cosObject.length
                    if (origStreamLen < 8 * 1024) continue // Tiny icon/logo; don't degrade

                    val bitmap = try {
                        xObj.image
                    } catch (_: Exception) {
                        null
                    } ?: continue

                    var scaled: Bitmap? = null
                    try {
                        val maxDim = level.maxImageDimension
                        val w = bitmap.width
                        val h = bitmap.height
                        val needsScale = w > maxDim || h > maxDim
                        val targetBitmap = if (needsScale) {
                            val ratio = min(maxDim.toFloat() / w, maxDim.toFloat() / h)
                            val newW = max(1, (w * ratio).toInt())
                            val newH = max(1, (h * ratio).toInt())
                            scaled = Bitmap.createScaledBitmap(bitmap, newW, newH, true)
                            scaled
                        } else {
                            bitmap
                        }

                        // Test JPEG size first before replacing
                        val baos = ByteArrayOutputStream()
                        val qualityInt = (level.jpegQuality * 100).toInt().coerceIn(25, 92)
                        targetBitmap.compress(Bitmap.CompressFormat.JPEG, qualityInt, baos)
                        val compressedBytes = baos.toByteArray()

                        if (compressedBytes.size < origStreamLen) {
                            val replacement = JPEGFactory.createFromByteArray(doc, compressedBytes)
                            resources.put(name, replacement)
                            count++
                        }
                    } catch (_: Exception) {
                        // Preserve original image if any codec edge case occurs
                    } finally {
                        if (scaled != null && scaled !== bitmap) scaled.recycle()
                        bitmap.recycle()
                    }
                }
            }
        }
        return count
    }

    suspend fun rotatePdf(
        inputFile: File,
        outputFile: File,
        degrees: Int,
        selectedPageIndicesZeroBased: Set<Int>?,
        password: String? = null,
        onProgress: (Float) -> Unit = {}
    ): File = withContext(Dispatchers.IO) {
        val normalizedDeg = ((degrees % 360) + 360) % 360
        loadDocument(inputFile, password).use { doc ->
            doc.isAllSecurityToBeRemoved = true
            val total = doc.numberOfPages
            if (total == 0) throw IOException("PDF has no pages.")
            for (i in 0 until total) {
                if (selectedPageIndicesZeroBased == null || i in selectedPageIndicesZeroBased) {
                    val page = doc.getPage(i)
                    page.rotation = (page.rotation + normalizedDeg) % 360
                }
                onProgress((i + 1).toFloat() / total)
            }
            doc.save(outputFile)
        }
        outputFile
    }

    suspend fun deletePages(
        inputFile: File,
        outputFile: File,
        pagesToDeleteZeroBased: Set<Int>,
        password: String? = null,
        onProgress: (Float) -> Unit = {}
    ): File = withContext(Dispatchers.IO) {
        if (pagesToDeleteZeroBased.isEmpty()) {
            throw IllegalArgumentException("Select at least one page to delete.")
        }
        loadDocument(inputFile, password).use { doc ->
            doc.isAllSecurityToBeRemoved = true
            val total = doc.numberOfPages
            val validDeletions = pagesToDeleteZeroBased.filter { it in 0 until total }.sortedDescending()
            if (validDeletions.isEmpty()) {
                throw IllegalArgumentException("Selected page numbers are out of bounds (1..$total).")
            }
            if (validDeletions.size >= total) {
                throw IllegalArgumentException("Cannot delete all pages. At least 1 page must remain.")
            }
            validDeletions.forEachIndexed { idx, pageIdx ->
                doc.removePage(pageIdx)
                onProgress((idx + 1).toFloat() / validDeletions.size)
            }
            doc.save(outputFile)
        }
        outputFile
    }

    suspend fun extractPages(
        inputFile: File,
        outputFile: File,
        pagesToExtractZeroBased: List<Int>,
        password: String? = null,
        onProgress: (Float) -> Unit = {}
    ): File = withContext(Dispatchers.IO) {
        if (pagesToExtractZeroBased.isEmpty()) {
            throw IllegalArgumentException("Select at least one page to extract.")
        }
        loadDocument(inputFile, password).use { doc ->
            doc.isAllSecurityToBeRemoved = true
            val total = doc.numberOfPages
            val validOrder = pagesToExtractZeroBased.filter { it in 0 until total }
            if (validOrder.isEmpty()) {
                throw IllegalArgumentException("No valid pages selected (document has $total pages).")
            }
            val selectedPages = validOrder.map { doc.getPage(it) }
            onProgress(0.4f)
            for (i in total - 1 downTo 0) {
                doc.removePage(i)
            }
            selectedPages.forEachIndexed { idx, page ->
                doc.addPage(page)
                onProgress(0.4f + 0.55f * ((idx + 1).toFloat() / selectedPages.size))
            }
            doc.save(outputFile)
            onProgress(1f)
        }
        outputFile
    }

    suspend fun reorderPages(
        inputFile: File,
        outputFile: File,
        newOrderZeroBased: List<Int>,
        password: String? = null,
        onProgress: (Float) -> Unit = {}
    ): File = withContext(Dispatchers.IO) {
        loadDocument(inputFile, password).use { doc ->
            doc.isAllSecurityToBeRemoved = true
            val total = doc.numberOfPages
            if (newOrderZeroBased.size != total || newOrderZeroBased.toSet().size != total) {
                throw IllegalArgumentException("Page order must include every page from 1 to $total exactly once.")
            }
            val reorderedPages = newOrderZeroBased.map { doc.getPage(it) }
            onProgress(0.35f)
            for (i in total - 1 downTo 0) {
                doc.removePage(i)
            }
            reorderedPages.forEachIndexed { idx, page ->
                doc.addPage(page)
                onProgress(0.35f + 0.6f * ((idx + 1).toFloat() / total))
            }
            doc.save(outputFile)
            onProgress(1f)
        }
        outputFile
    }

    suspend fun protectPdf(
        inputFile: File,
        outputFile: File,
        userPassword: String,
        ownerPassword: String,
        allowPrinting: Boolean,
        allowCopying: Boolean,
        allowModifying: Boolean,
        existingPassword: String? = null,
        onProgress: (Float) -> Unit = {}
    ): File = withContext(Dispatchers.IO) {
        if (userPassword.isBlank()) {
            throw IllegalArgumentException("Please enter a password to protect this PDF.")
        }
        val effectiveOwner = ownerPassword.ifBlank { userPassword }
        loadDocument(inputFile, existingPassword).use { doc ->
            onProgress(0.35f)
            val ap = AccessPermission().apply {
                setCanPrint(allowPrinting)
                setCanExtractContent(allowCopying)
                setCanModify(allowModifying)
                setCanModifyAnnotations(allowModifying)
                setCanAssembleDocument(allowModifying)
            }
            val policy = StandardProtectionPolicy(effectiveOwner, userPassword, ap).apply {
                encryptionKeyLength = 128
                isPreferAES = true
            }
            doc.protect(policy)
            onProgress(0.75f)
            doc.save(outputFile)
            onProgress(1f)
        }
        outputFile
    }

    suspend fun unlockPdf(
        inputFile: File,
        outputFile: File,
        password: String,
        onProgress: (Float) -> Unit = {}
    ): File = withContext(Dispatchers.IO) {
        if (password.isEmpty()) {
            throw IllegalArgumentException("Please enter the document password to unlock this PDF.")
        }
        loadDocument(inputFile, password).use { doc ->
            onProgress(0.45f)
            if (!doc.isEncrypted) {
                throw IllegalArgumentException("This PDF is not password-protected.")
            }
            doc.isAllSecurityToBeRemoved = true
            onProgress(0.8f)
            doc.save(outputFile)
            onProgress(1f)
        }
        outputFile
    }

    suspend fun addWatermark(
        inputFile: File,
        outputFile: File,
        watermarkText: String,
        fontSize: Float,
        opacity: Float,
        angleDegrees: Float,
        rgbColor: Triple<Int, Int, Int>,
        position: WatermarkPosition,
        password: String? = null,
        onProgress: (Float) -> Unit = {}
    ): File = withContext(Dispatchers.IO) {
        val safeText = sanitizeForWinAnsi(watermarkText).trim()
        if (safeText.isEmpty()) {
            throw IllegalArgumentException("Please enter watermark text.")
        }
        loadDocument(inputFile, password).use { doc ->
            doc.isAllSecurityToBeRemoved = true
            val font = PDType1Font.HELVETICA_BOLD
            val total = doc.numberOfPages.coerceAtLeast(1)

            for (i in 0 until doc.numberOfPages) {
                val page = doc.getPage(i)
                val box = page.cropBox ?: page.mediaBox
                val pageW = box.width
                val pageH = box.height

                val textWidth = font.getStringWidth(safeText) / 1000f * fontSize
                val textHeight = font.fontDescriptor.capHeight / 1000f * fontSize

                PDPageContentStream(
                    doc,
                    page,
                    PDPageContentStream.AppendMode.APPEND,
                    true,
                    true
                ).use { cs ->
                    val gs = PDExtendedGraphicsState().apply {
                        nonStrokingAlphaConstant = opacity.coerceIn(0.08f, 1f)
                    }
                    cs.setGraphicsStateParameters(gs)
                    cs.setNonStrokingColor(
                        rgbColor.first.coerceIn(0, 255),
                        rgbColor.second.coerceIn(0, 255),
                        rgbColor.third.coerceIn(0, 255)
                    )
                    cs.beginText()
                    cs.setFont(font, fontSize)

                    val (cx, cy, effectiveAngle) = when (position) {
                        WatermarkPosition.DIAGONAL -> Triple(
                            box.lowerLeftX + pageW / 2f,
                            box.lowerLeftY + pageH / 2f,
                            angleDegrees
                        )
                        WatermarkPosition.CENTER -> Triple(
                            box.lowerLeftX + pageW / 2f,
                            box.lowerLeftY + pageH / 2f,
                            0f
                        )
                        WatermarkPosition.TOP_HEADER -> Triple(
                            box.lowerLeftX + pageW / 2f,
                            box.upperRightY - max(36f, fontSize * 1.4f),
                            0f
                        )
                        WatermarkPosition.BOTTOM_FOOTER -> Triple(
                            box.lowerLeftX + pageW / 2f,
                            box.lowerLeftY + max(28f, fontSize * 1.1f),
                            0f
                        )
                    }

                    val rad = Math.toRadians(effectiveAngle.toDouble())
                    val cos = kotlin.math.cos(rad).toFloat()
                    val sin = kotlin.math.sin(rad).toFloat()
                    val tx = cx - (textWidth / 2f) * cos + (textHeight / 2f) * sin
                    val ty = cy - (textWidth / 2f) * sin - (textHeight / 2f) * cos

                    val matrix = Matrix.getRotateInstance(rad, tx, ty)
                    cs.setTextMatrix(matrix)
                    cs.showText(safeText)
                    cs.endText()
                }
                onProgress((i + 1).toFloat() / total)
            }
            doc.save(outputFile)
        }
        outputFile
    }

    suspend fun addPageNumbers(
        inputFile: File,
        outputFile: File,
        position: PageNumberPosition,
        format: PageNumberFormat,
        startNumber: Int,
        fontSize: Float,
        marginPt: Float = 26f,
        password: String? = null,
        onProgress: (Float) -> Unit = {}
    ): File = withContext(Dispatchers.IO) {
        loadDocument(inputFile, password).use { doc ->
            doc.isAllSecurityToBeRemoved = true
            val font = PDType1Font.HELVETICA
            val total = doc.numberOfPages
            if (total == 0) throw IOException("PDF has no pages.")

            val finalTotalDisplay = startNumber + total - 1
            for (i in 0 until total) {
                val page = doc.getPage(i)
                val box = page.cropBox ?: page.mediaBox
                val pageNum = startNumber + i

                val label = when (format) {
                    PageNumberFormat.NUMBER_ONLY -> "$pageNum"
                    PageNumberFormat.PAGE_PREFIX -> "Page $pageNum"
                    PageNumberFormat.NUMBER_OF_TOTAL -> "$pageNum / $finalTotalDisplay"
                    PageNumberFormat.PAGE_OF_TOTAL -> "Page $pageNum of $finalTotalDisplay"
                }

                val textWidth = font.getStringWidth(label) / 1000f * fontSize
                val x = when (position) {
                    PageNumberPosition.BOTTOM_LEFT -> box.lowerLeftX + marginPt
                    PageNumberPosition.BOTTOM_CENTER, PageNumberPosition.TOP_CENTER ->
                        box.lowerLeftX + (box.width - textWidth) / 2f
                    PageNumberPosition.BOTTOM_RIGHT, PageNumberPosition.TOP_RIGHT ->
                        box.upperRightX - marginPt - textWidth
                }
                val y = when (position) {
                    PageNumberPosition.BOTTOM_LEFT,
                    PageNumberPosition.BOTTOM_CENTER,
                    PageNumberPosition.BOTTOM_RIGHT -> box.lowerLeftY + marginPt
                    PageNumberPosition.TOP_CENTER,
                    PageNumberPosition.TOP_RIGHT -> box.upperRightY - marginPt - fontSize
                }

                PDPageContentStream(
                    doc,
                    page,
                    PDPageContentStream.AppendMode.APPEND,
                    true,
                    true
                ).use { cs ->
                    cs.setNonStrokingColor(45, 55, 72)
                    cs.beginText()
                    cs.setFont(font, fontSize)
                    cs.newLineAtOffset(x, y)
                    cs.showText(label)
                    cs.endText()
                }
                onProgress((i + 1).toFloat() / total)
            }
            doc.save(outputFile)
        }
        outputFile
    }

    suspend fun signPdf(
        inputFile: File,
        outputFile: File,
        signatureBitmap: Bitmap,
        pageIndexZeroBased: Int,
        xRatio: Float,
        yRatioFromTop: Float,
        widthRatio: Float,
        applyToAllPages: Boolean = false,
        password: String? = null,
        onProgress: (Float) -> Unit = {}
    ): File = withContext(Dispatchers.IO) {
        loadDocument(inputFile, password).use { doc ->
            doc.isAllSecurityToBeRemoved = true
            val total = doc.numberOfPages
            if (total == 0) throw IOException("PDF has no pages.")

            val targetPages = if (applyToAllPages) {
                (0 until total).toList()
            } else {
                listOf(pageIndexZeroBased.coerceIn(0, total - 1))
            }

            val sigImage = LosslessFactory.createFromImage(doc, signatureBitmap)
            val aspect = signatureBitmap.height.toFloat() / signatureBitmap.width.coerceAtLeast(1).toFloat()

            targetPages.forEachIndexed { idx, pIndex ->
                val page = doc.getPage(pIndex)
                val box = page.cropBox ?: page.mediaBox
                val drawWidth = (box.width * widthRatio.coerceIn(0.12f, 0.75f))
                val drawHeight = drawWidth * aspect

                val drawX = (box.lowerLeftX + box.width * xRatio.coerceIn(0f, 1f) - drawWidth / 2f)
                    .coerceIn(box.lowerLeftX + 8f, max(box.lowerLeftX + 8f, box.upperRightX - drawWidth - 8f))
                val drawY = (box.upperRightY - box.height * yRatioFromTop.coerceIn(0f, 1f) - drawHeight / 2f)
                    .coerceIn(box.lowerLeftY + 8f, max(box.lowerLeftY + 8f, box.upperRightY - drawHeight - 8f))

                PDPageContentStream(
                    doc,
                    page,
                    PDPageContentStream.AppendMode.APPEND,
                    true,
                    true
                ).use { cs ->
                    cs.drawImage(sigImage, drawX, drawY, drawWidth, drawHeight)
                }
                onProgress((idx + 1).toFloat() / targetPages.size)
            }
            doc.save(outputFile)
        }
        outputFile
    }

    suspend fun editMetadata(
        inputFile: File,
        outputFile: File,
        metadata: PdfMetadataInfo,
        password: String? = null,
        onProgress: (Float) -> Unit = {}
    ): File = withContext(Dispatchers.IO) {
        loadDocument(inputFile, password).use { doc ->
            doc.isAllSecurityToBeRemoved = true
            onProgress(0.4f)
            val info = doc.documentInformation
            info.title = metadata.title
            info.author = metadata.author
            info.subject = metadata.subject
            info.keywords = metadata.keywords
            info.creator = metadata.creator.ifBlank { "PDF Master for Android" }
            info.modificationDate = Calendar.getInstance()
            doc.documentInformation = info
            onProgress(0.8f)
            doc.save(outputFile)
            onProgress(1f)
        }
        outputFile
    }

    fun parsePageRangeGroups(expression: String, totalPages: Int): List<List<Int>> {
        val groups = mutableListOf<List<Int>>()
        val parts = expression.split(",", ";").map { it.trim() }.filter { it.isNotEmpty() }
        for (part in parts) {
            if (part.contains("-")) {
                val bounds = part.split("-").map { it.trim().toIntOrNull() }
                if (bounds.size == 2 && bounds[0] != null && bounds[1] != null) {
                    val start = bounds[0]!!.coerceIn(1, totalPages)
                    val end = bounds[1]!!.coerceIn(1, totalPages)
                    val range = if (start <= end) (start..end) else (end..start)
                    groups.add(range.map { it - 1 })
                }
            } else {
                val single = part.toIntOrNull()
                if (single != null && single in 1..totalPages) {
                    groups.add(listOf(single - 1))
                }
            }
        }
        return groups
    }

    fun sanitizeForWinAnsi(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                '\u2018', '\u2019' -> sb.append('\'')
                '\u201C', '\u201D' -> sb.append('"')
                '\u2013', '\u2014' -> sb.append('-')
                '\u2026' -> sb.append("...")
                '\u00A0' -> sb.append(' ')
                '\u2022', '\u25CF', '\u25E6' -> sb.append('*')
                '\t' -> sb.append("    ")
                '\r', '\n' -> sb.append(' ')
                else -> {
                    val code = ch.code
                    if (code in 32..126 || code in 160..255) {
                        sb.append(ch)
                    } else if (!Character.isISOControl(ch) && ch != '\uFEFF' && ch != '\u200B') {
                        sb.append('?')
                    }
                }
            }
        }
        return sb.toString()
    }
}

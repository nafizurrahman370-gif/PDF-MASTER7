package com.example.conversion

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import com.example.pdf.PdfPasswordRequiredException
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.rendering.ImageType
import com.tom_roush.pdfbox.rendering.PDFRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlin.math.min

enum class PdfPageSizeOption(val label: String, val rectangle: PDRectangle?) {
    A4("A4 (Standard)", PDRectangle.A4),
    LETTER("US Letter", PDRectangle.LETTER),
    FIT_IMAGE("Fit to Image", null)
}

enum class PdfMarginOption(val label: String, val points: Float) {
    NONE("No Margin", 0f),
    SMALL("Small", 24f),
    STANDARD("Standard", 48f)
}

object ImagePdfConverter {

    private const val MAX_IMAGE_SIDE = 2480

    suspend fun imagesToPdf(
        imageFiles: List<File>,
        outputFile: File,
        pageSize: PdfPageSizeOption = PdfPageSizeOption.A4,
        margin: PdfMarginOption = PdfMarginOption.SMALL,
        autoLandscape: Boolean = true,
        preserveLosslessPng: Boolean = false,
        autoDetectPngLossless: Boolean = false,
        onProgress: (Float) -> Unit = {}
    ): File = withContext(Dispatchers.IO) {
        if (imageFiles.isEmpty()) {
            throw IllegalArgumentException("Please select at least one image.")
        }

        PDDocument().use { document ->
            imageFiles.forEachIndexed { index, file ->
                val bitmap = decodeSafelyWithExif(file)
                    ?: throw IOException("Unable to decode image: ${file.name}")

                try {
                    val imgW = bitmap.width.toFloat()
                    val imgH = bitmap.height.toFloat()

                    val pageRect = when (val baseRect = pageSize.rectangle) {
                        null -> PDRectangle(imgW, imgH)
                        else -> {
                            if (autoLandscape && imgW > imgH) {
                                PDRectangle(baseRect.height, baseRect.width)
                            } else {
                                baseRect
                            }
                        }
                    }

                    val page = PDPage(pageRect)
                    document.addPage(page)

                    val useLossless = preserveLosslessPng ||
                        (autoDetectPngLossless && file.name.endsWith(".png", ignoreCase = true))
                    val pdImage = if (useLossless) {
                        LosslessFactory.createFromImage(document, bitmap)
                    } else {
                        JPEGFactory.createFromImage(document, bitmap, 0.88f)
                    }

                    val effectiveMargin = if (pageSize == PdfPageSizeOption.FIT_IMAGE) 0f else margin.points
                    val availW = (pageRect.width - effectiveMargin * 2f).coerceAtLeast(10f)
                    val availH = (pageRect.height - effectiveMargin * 2f).coerceAtLeast(10f)
                    val scale = min(availW / imgW, availH / imgH)
                    val drawW = imgW * scale
                    val drawH = imgH * scale
                    val x = (pageRect.width - drawW) / 2f
                    val y = (pageRect.height - drawH) / 2f

                    PDPageContentStream(document, page).use { cs ->
                        cs.drawImage(pdImage, x, y, drawW, drawH)
                    }
                } finally {
                    bitmap.recycle()
                }

                onProgress((index + 1).toFloat() / imageFiles.size)
            }

            document.save(outputFile)
        }
        outputFile
    }

    suspend fun pdfToJpg(
        pdfFile: File,
        outputDir: File,
        baseName: String,
        dpi: Int = 150,
        qualityPercent: Int = 90,
        selectedPageIndicesZeroBased: Set<Int>? = null,
        password: String? = null,
        onProgress: (Float) -> Unit = {}
    ): List<File> = withContext(Dispatchers.IO) {
        val doc = try {
            if (password.isNullOrEmpty()) {
                PDDocument.load(pdfFile, MemoryUsageSetting.setupMixed(24L * 1024L * 1024L))
            } else {
                PDDocument.load(pdfFile, password, MemoryUsageSetting.setupMixed(24L * 1024L * 1024L))
            }
        } catch (e: InvalidPasswordException) {
            throw PdfPasswordRequiredException("This PDF is password-protected. Please enter its password.")
        } catch (e: Exception) {
            throw IOException("Unable to open PDF: ${e.message}", e)
        }

        val outputs = mutableListOf<File>()
        if (!outputDir.exists()) outputDir.mkdirs()

        doc.use { document ->
            val total = document.numberOfPages
            if (total == 0) throw IOException("PDF has no pages to convert.")
            val indices = if (selectedPageIndicesZeroBased.isNullOrEmpty()) {
                (0 until total).toList()
            } else {
                selectedPageIndicesZeroBased.filter { it in 0 until total }.sorted()
            }
            if (indices.isEmpty()) throw IllegalArgumentException("No valid pages selected.")

            val renderer = PDFRenderer(document)
            val safeDpi = dpi.coerceIn(72, 300).toFloat()
            val safeQuality = qualityPercent.coerceIn(50, 100)

            indices.forEachIndexed { idx, pageIndex ->
                val rendered = renderer.renderImageWithDPI(pageIndex, safeDpi, ImageType.RGB)
                try {
                    val outFile = File(outputDir, "${baseName}_page_${pageIndex + 1}.jpg")
                    FileOutputStream(outFile).use { fos ->
                        rendered.compress(Bitmap.CompressFormat.JPEG, safeQuality, fos)
                        fos.flush()
                    }
                    outputs.add(outFile)
                } finally {
                    rendered.recycle()
                }
                onProgress((idx + 1).toFloat() / indices.size)
            }
        }
        outputs
    }

    private fun decodeSafelyWithExif(file: File): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, boundsOpts)
        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null

        var sampleSize = 1
        while (boundsOpts.outWidth / sampleSize > MAX_IMAGE_SIDE ||
            boundsOpts.outHeight / sampleSize > MAX_IMAGE_SIDE
        ) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = BitmapFactory.decodeFile(file.absolutePath, decodeOpts) ?: return null

        val orientation = runCatching {
            ExifInterface(file.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val rotationDegrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }

        if (rotationDegrees == 0f) return raw

        val matrix = Matrix().apply { postRotate(rotationDegrees) }
        val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
        if (rotated !== raw) raw.recycle()
        return rotated
    }
}

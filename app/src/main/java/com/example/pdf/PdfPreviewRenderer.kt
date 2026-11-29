package com.example.pdf

import android.graphics.Bitmap
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.rendering.ImageType
import com.tom_roush.pdfbox.rendering.PDFRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object PdfPreviewRenderer {

    suspend fun renderPageThumbnail(
        pdfFile: File,
        pageIndex: Int,
        dpi: Float = 72f,
        password: String? = null
    ): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val doc = if (password.isNullOrEmpty()) {
                PDDocument.load(pdfFile, MemoryUsageSetting.setupMixed(16L * 1024L * 1024L))
            } else {
                PDDocument.load(pdfFile, password, MemoryUsageSetting.setupMixed(16L * 1024L * 1024L))
            }
            doc.use {
                if (pageIndex !in 0 until it.numberOfPages) return@withContext null
                val renderer = PDFRenderer(it)
                renderer.renderImageWithDPI(pageIndex, dpi, ImageType.RGB)
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun renderPageThumbnails(
        pdfFile: File,
        maxPages: Int = 24,
        dpi: Float = 56f,
        password: String? = null
    ): Map<Int, Bitmap> = withContext(Dispatchers.IO) {
        val result = linkedMapOf<Int, Bitmap>()
        try {
            val doc = if (password.isNullOrEmpty()) {
                PDDocument.load(pdfFile, MemoryUsageSetting.setupMixed(16L * 1024L * 1024L))
            } else {
                PDDocument.load(pdfFile, password, MemoryUsageSetting.setupMixed(16L * 1024L * 1024L))
            }
            doc.use {
                val renderer = PDFRenderer(it)
                val count = minOf(it.numberOfPages, maxPages)
                for (i in 0 until count) {
                    runCatching {
                        renderer.renderImageWithDPI(i, dpi, ImageType.RGB)
                    }.getOrNull()?.let { bmp ->
                        result[i] = bmp
                    }
                }
            }
        } catch (_: Exception) {
        }
        result
    }
}

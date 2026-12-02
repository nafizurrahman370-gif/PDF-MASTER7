package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.example.pdf.PdfPasswordRequiredException
import com.example.pdf.PdfProcessor
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.rendering.ImageType
import com.tom_roush.pdfbox.rendering.PDFRenderer
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.io.IOException

enum class AiPdfAction(
    val label: String,
    val subtitle: String,
    val defaultOutputSuffix: String
) {
    SUMMARIZE(
        label = "Summarize",
        subtitle = "Overview, bullets & key items",
        defaultOutputSuffix = "_ai_summary"
    ),
    KEY_POINTS(
        label = "Key Points",
        subtitle = "Action items, dates & critical facts",
        defaultOutputSuffix = "_ai_keypoints"
    ),
    STUDY_NOTES(
        label = "Study Q&A",
        subtitle = "Structured notes & self-check questions",
        defaultOutputSuffix = "_ai_notes"
    ),
    TRANSLATE(
        label = "Translate",
        subtitle = "Translate content into your language",
        defaultOutputSuffix = "_ai_translated"
    )
}

data class AiChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val actionTitle: String? = null
)

data class PdfAiDocumentContext(
    val displayName: String,
    val pageCount: Int,
    val extractedText: String,
    val isScannedVisionFallback: Boolean,
    val pagePreviewBitmaps: List<Bitmap> = emptyList(),
    val truncated: Boolean = false
)

class AiPdfService(private val appContext: Context) {

    companion object {
        private const val TAG = "AiPdfService"
        private const val MODEL_NAME = "gemini-3.8-flash"
        private const val MAX_EXTRACTED_CHARS = 24_000
        private const val MAX_VISION_PAGES = 3
        private const val REQUEST_TIMEOUT_MS = 95_000L

        val supportedLanguages = listOf(
            "English",
            "Bengali",
            "Hindi",
            "Spanish",
            "French",
            "Arabic",
            "German"
        )
    }

    private val remoteClient = RemoteAiPdfClient()

    // Fallback vision model only for scanned image-only PDFs with zero selectable text
    private val visionModel by lazy {
        ensureFirebaseInitialized(appContext)
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                temperature = 0.4f
                maxOutputTokens = 2048
            },
            systemInstruction = content {
                text(RemoteAiPdfClient.DEFAULT_SUMMARY_PROMPT)
            }
        )
    }

    suspend fun extractPdfContext(
        pdfFile: File,
        displayName: String,
        password: String? = null
    ): PdfAiDocumentContext = withContext(Dispatchers.IO) {
        val doc = try {
            if (password.isNullOrEmpty()) {
                PDDocument.load(pdfFile, MemoryUsageSetting.setupMixed(24L * 1024L * 1024L))
            } else {
                PDDocument.load(pdfFile, password, MemoryUsageSetting.setupMixed(24L * 1024L * 1024L))
            }
        } catch (e: InvalidPasswordException) {
            throw PdfPasswordRequiredException("This PDF is password-protected. Please enter its password.")
        } catch (e: Exception) {
            throw IOException("Unable to read PDF document: ${e.message}", e)
        }

        doc.use { document ->
            val totalPages = document.numberOfPages
            if (totalPages == 0) {
                throw IOException("This PDF has no pages.")
            }

            val stripper = PDFTextStripper()
            val builder = StringBuilder()
            var truncated = false

            for (pageNum in 1..totalPages) {
                stripper.startPage = pageNum
                stripper.endPage = pageNum
                val pageText = runCatching { stripper.getText(document).trim() }.getOrDefault("")
                if (pageText.isNotEmpty()) {
                    val section = "[Page $pageNum]\n$pageText\n\n"
                    if (builder.length + section.length > MAX_EXTRACTED_CHARS) {
                        val remaining = (MAX_EXTRACTED_CHARS - builder.length).coerceAtLeast(0)
                        if (remaining > 0) {
                            builder.append(section.take(remaining))
                        }
                        truncated = true
                        break
                    } else {
                        builder.append(section)
                    }
                }
            }

            val finalText = builder.toString().trim()
            if (finalText.length >= 20) {
                PdfAiDocumentContext(
                    displayName = displayName,
                    pageCount = totalPages,
                    extractedText = finalText,
                    isScannedVisionFallback = false,
                    truncated = truncated
                )
            } else {
                // Scanned or image-only PDF: render up to first 3 pages at moderate DPI for vision fallback
                val renderer = PDFRenderer(document)
                val pagesToRender = minOf(totalPages, MAX_VISION_PAGES)
                val bitmaps = mutableListOf<Bitmap>()
                for (i in 0 until pagesToRender) {
                    val raw = renderer.renderImageWithDPI(i, 108f, ImageType.RGB)
                    val scaled = scaleBitmapIfNeeded(raw, maxSide = 1024)
                    if (scaled !== raw) raw.recycle()
                    bitmaps.add(scaled)
                }
                PdfAiDocumentContext(
                    displayName = displayName,
                    pageCount = totalPages,
                    extractedText = finalText,
                    isScannedVisionFallback = true,
                    pagePreviewBitmaps = bitmaps,
                    truncated = totalPages > MAX_VISION_PAGES
                )
            }
        }
    }

    /**
     * Sends direct text or a quick question to the Render OkHttp AI endpoint.
     */
    fun streamDirectText(text: String): Flow<String> = flow {
        val reply = withTimeout(REQUEST_TIMEOUT_MS) {
            remoteClient.askAiAboutPdfSuspend(
                pdfText = text.trim(),
                prompt = RemoteAiPdfClient.DEFAULT_SUMMARY_PROMPT,
                documentName = "Quick AI Input"
            )
        }
        emit(reply)
    }.flowOn(Dispatchers.IO)

    fun streamQuickAction(
        docContext: PdfAiDocumentContext,
        action: AiPdfAction,
        targetLanguage: String = "English"
    ): Flow<String> = flow {
        val taskInstruction = when (action) {
            AiPdfAction.SUMMARIZE -> RemoteAiPdfClient.DEFAULT_SUMMARY_PROMPT
            AiPdfAction.KEY_POINTS ->
                "You are an assistant inside a PDF Master Android app. Extract the most important facts, figures, dates, obligations, and actionable items from this PDF document in a crisp mobile-friendly checklist (maximum 6 bullets)."
            AiPdfAction.STUDY_NOTES ->
                "You are an assistant inside a PDF Master Android app. Create concise study notes from this PDF document: key concepts with short definitions, followed by 5 helpful review questions with brief answers."
            AiPdfAction.TRANSLATE ->
                "You are an assistant inside a PDF Master Android app. Translate the main content and headings of this PDF document naturally and accurately into $targetLanguage. Preserve paragraph structure and key details."
        }

        if (!docContext.isScannedVisionFallback) {
            val formattedPayload = buildTextPayload(
                docContext = docContext,
                conversationContext = null,
                userInstruction = taskInstruction
            )
            val reply = withTimeout(REQUEST_TIMEOUT_MS) {
                remoteClient.askAiAboutPdfSuspend(
                    pdfText = formattedPayload,
                    prompt = taskInstruction,
                    documentName = docContext.displayName
                )
            }
            emit(reply)
        } else {
            // Scanned PDF with no extractable text: try vision fallback if available, else send available text
            val visionResult = runCatching {
                val requestContent = buildVisionContent(
                    docContext = docContext,
                    conversationContext = null,
                    userInstruction = taskInstruction
                )
                withTimeout(60_000L) {
                    val sb = StringBuilder()
                    visionModel.generateContentStream(requestContent).collect { chunk ->
                        val text = chunk.text
                        if (!text.isNullOrEmpty()) {
                            sb.append(text)
                            emit(text)
                        }
                    }
                    sb.toString()
                }
            }
            if (visionResult.isFailure) {
                if (docContext.extractedText.isNotBlank()) {
                    val reply = withTimeout(REQUEST_TIMEOUT_MS) {
                        remoteClient.askAiAboutPdfSuspend(
                            pdfText = docContext.extractedText,
                            prompt = taskInstruction,
                            documentName = docContext.displayName
                        )
                    }
                    emit(reply)
                } else {
                    throw IOException(
                        "This PDF appears to be a scanned image without selectable text. Please select a text-based PDF for AI analysis."
                    )
                }
            }
        }
    }.flowOn(Dispatchers.IO)

    fun streamChatQuestion(
        docContext: PdfAiDocumentContext,
        previousMessages: List<AiChatMessage>,
        question: String
    ): Flow<String> = flow {
        val recentHistory = previousMessages.takeLast(6).joinToString("\n") { msg ->
            val role = if (msg.isUser) "User" else "Assistant"
            "$role: ${msg.text.take(800)}"
        }.takeIf { it.isNotBlank() }

        val cleanQuestion = question.trim()

        if (!docContext.isScannedVisionFallback) {
            val formattedPayload = buildTextPayload(
                docContext = docContext,
                conversationContext = recentHistory,
                userInstruction = cleanQuestion
            )
            val reply = withTimeout(REQUEST_TIMEOUT_MS) {
                remoteClient.askAiAboutPdfSuspend(
                    pdfText = formattedPayload,
                    prompt = cleanQuestion,
                    documentName = docContext.displayName
                )
            }
            emit(reply)
        } else {
            val visionResult = runCatching {
                val requestContent = buildVisionContent(
                    docContext = docContext,
                    conversationContext = recentHistory,
                    userInstruction = cleanQuestion
                )
                withTimeout(60_000L) {
                    visionModel.generateContentStream(requestContent).collect { chunk ->
                        val text = chunk.text
                        if (!text.isNullOrEmpty()) {
                            emit(text)
                        }
                    }
                }
            }
            if (visionResult.isFailure) {
                throw IOException(
                    "This PDF appears to be a scanned image without selectable text. Please select a text-based PDF for AI questions."
                )
            }
        }
    }.flowOn(Dispatchers.IO)

    private fun buildTextPayload(
        docContext: PdfAiDocumentContext,
        conversationContext: String?,
        userInstruction: String
    ): String = buildString {
        appendLine(userInstruction)
        appendLine()
        appendLine("Document Name: ${docContext.displayName}")
        appendLine("Total Pages: ${docContext.pageCount}")
        if (docContext.truncated) {
            appendLine("Note: Only the first portion of this long document is included.")
        }
        appendLine()
        appendLine("--- DOCUMENT TEXT ---")
        appendLine(docContext.extractedText)
        appendLine("--- END DOCUMENT TEXT ---")
        if (!conversationContext.isNullOrBlank()) {
            appendLine()
            appendLine("--- RECENT CONVERSATION ---")
            appendLine(conversationContext)
            appendLine("--- END CONVERSATION ---")
        }
    }

    private fun buildVisionContent(
        docContext: PdfAiDocumentContext,
        conversationContext: String?,
        userInstruction: String
    ) = content {
        val header = buildString {
            appendLine("Document Name: ${docContext.displayName}")
            appendLine("Total Pages: ${docContext.pageCount}")
            appendLine("This PDF is scanned/image-based. Analyze the attached rendered page images carefully.")
            if (!conversationContext.isNullOrBlank()) {
                appendLine()
                appendLine("--- RECENT CONVERSATION ---")
                appendLine(conversationContext)
                appendLine("--- END CONVERSATION ---")
            }
            appendLine()
            append("User Request: ")
            append(userInstruction)
        }

        docContext.pagePreviewBitmaps.forEach { bmp ->
            if (!bmp.isRecycled) {
                image(bmp)
            }
        }
        text(header)
    }

    suspend fun exportAiTextToPdf(
        title: String,
        sourceDocumentName: String,
        bodyText: String,
        outputFile: File
    ): File = withContext(Dispatchers.IO) {
        val cleanTitle = PdfProcessor.sanitizeForWinAnsi(title).ifBlank { "AI Document Report" }
        val cleanSource = PdfProcessor.sanitizeForWinAnsi(sourceDocumentName)
        val rawLines = bodyText.replace("\r\n", "\n").split("\n")

        PDDocument().use { doc ->
            val pageWidth = PDRectangle.A4.width
            val pageHeight = PDRectangle.A4.height
            val margin = 48f
            val usableWidth = pageWidth - margin * 2f

            val titleFont = PDType1Font.HELVETICA_BOLD
            val bodyFont = PDType1Font.HELVETICA
            val bodySize = 11f
            val lineHeight = 16f

            var page = PDPage(PDRectangle.A4)
            doc.addPage(page)
            var cs = PDPageContentStream(doc, page)
            var y = pageHeight - margin

            try {
                // Header block
                cs.beginText()
                cs.setFont(titleFont, 16f)
                cs.newLineAtOffset(margin, y)
                cs.showText(cleanTitle.take(80))
                cs.endText()
                y -= 20f

                cs.beginText()
                cs.setFont(bodyFont, 9.5f)
                cs.newLineAtOffset(margin, y)
                cs.showText("Source: ${cleanSource.take(90)} | Generated by PDF Master AI")
                cs.endText()
                y -= 24f

                for (rawLine in rawLines) {
                    val sanitized = PdfProcessor.sanitizeForWinAnsi(
                        rawLine.replace("**", "").replace("###", "").replace("##", "").replace("#", "")
                    )
                    val wrapped = wrapLine(sanitized, bodyFont, bodySize, usableWidth)
                    if (wrapped.isEmpty()) {
                        y -= lineHeight * 0.7f
                        continue
                    }
                    for (segment in wrapped) {
                        if (y < margin + lineHeight) {
                            cs.close()
                            page = PDPage(PDRectangle.A4)
                            doc.addPage(page)
                            cs = PDPageContentStream(doc, page)
                            y = pageHeight - margin
                        }
                        cs.beginText()
                        cs.setFont(bodyFont, bodySize)
                        cs.newLineAtOffset(margin, y)
                        cs.showText(segment)
                        cs.endText()
                        y -= lineHeight
                    }
                }
            } finally {
                cs.close()
            }

            doc.save(outputFile)
        }
        outputFile
    }

    private fun wrapLine(
        text: String,
        font: PDType1Font,
        fontSize: Float,
        maxWidth: Float
    ): List<String> {
        if (text.isBlank()) return emptyList()
        val words = text.split(" ")
        val lines = mutableListOf<String>()
        var current = StringBuilder()

        for (word in words) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            val width = runCatching { font.getStringWidth(candidate) / 1000f * fontSize }
                .getOrDefault(candidate.length * fontSize * 0.55f)
            if (width <= maxWidth) {
                current = StringBuilder(candidate)
            } else {
                if (current.isNotEmpty()) {
                    lines.add(current.toString())
                }
                current = StringBuilder(word)
            }
        }
        if (current.isNotEmpty()) {
            lines.add(current.toString())
        }
        return lines
    }

    private fun scaleBitmapIfNeeded(bitmap: Bitmap, maxSide: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val longest = maxOf(w, h)
        if (longest <= maxSide) return bitmap
        val ratio = maxSide.toFloat() / longest.toFloat()
        val newW = (w * ratio).toInt().coerceAtLeast(1)
        val newH = (h * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }

    fun formatAiError(error: Throwable): String {
        if (error is CancellationException) throw error
        Log.e(TAG, "AI PDF operation failed", error)
        val msg = error.message.orEmpty()
        return when {
            msg.contains("timeout", ignoreCase = true) || msg.contains("Timed out", ignoreCase = true) ->
                "AI server took too long to respond (Render may be waking up). Please try again."
            msg.contains("Unable to resolve host", ignoreCase = true) || msg.contains("network", ignoreCase = true) ->
                "No internet connection detected. AI PDF Assistant requires an active network connection."
            msg.isNotBlank() -> msg
            else -> "AI assistant encountered an unexpected error. Please try again."
        }
    }
}

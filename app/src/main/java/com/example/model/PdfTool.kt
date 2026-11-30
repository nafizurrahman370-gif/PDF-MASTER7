package com.example.model

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.compose.material.icons.automirrored.rounded.MergeType
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.rounded.BrandingWatermark
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.ui.theme.CatCompressEmerald
import com.example.ui.theme.CatConvertBlue
import com.example.ui.theme.CatEditRose
import com.example.ui.theme.CatOptimizeCyan
import com.example.ui.theme.CatOrganizeViolet
import com.example.ui.theme.CatSecurityIndigo

enum class ToolCategory(val displayName: String) {
    ALL("All"),
    CONVERT("Convert"),
    ORGANIZE("Organize"),
    EDIT_OPTIMIZE("Edit & Optimize"),
    SECURITY("Security & Sign")
}

enum class InputPickerType {
    SINGLE_PDF,
    MULTIPLE_PDF,
    SINGLE_DOCX,
    MULTIPLE_IMAGE,
    MULTIPLE_JPG,
    MULTIPLE_PNG
}

enum class PdfTool(
    val id: String,
    val title: String,
    val shortTitle: String,
    val description: String,
    val category: ToolCategory,
    val icon: ImageVector,
    val accentColor: Color,
    val pickerType: InputPickerType,
    val defaultOutputSuffix: String,
    val outputExtension: String,
    val outputMimeType: String,
    val isQuickAction: Boolean = false
) {
    PDF_TO_WORD(
        id = "pdf_to_word",
        title = "PDF to Word",
        shortTitle = "PDF to Word",
        description = "Extract structured text, headings & images into editable DOCX",
        category = ToolCategory.CONVERT,
        icon = Icons.Rounded.Description,
        accentColor = CatConvertBlue,
        pickerType = InputPickerType.SINGLE_PDF,
        defaultOutputSuffix = "_converted",
        outputExtension = "docx",
        outputMimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        isQuickAction = true
    ),
    WORD_TO_PDF(
        id = "word_to_pdf",
        title = "Word to PDF",
        shortTitle = "Word to PDF",
        description = "Convert DOCX documents with styles, tables & images to PDF",
        category = ToolCategory.CONVERT,
        icon = Icons.Rounded.PictureAsPdf,
        accentColor = CatConvertBlue,
        pickerType = InputPickerType.SINGLE_DOCX,
        defaultOutputSuffix = "_pdf",
        outputExtension = "pdf",
        outputMimeType = "application/pdf"
    ),
    IMAGE_TO_PDF(
        id = "image_to_pdf",
        title = "Image to PDF",
        shortTitle = "Image to PDF",
        description = "Convert JPG, PNG, WebP & gallery photos into a clean PDF",
        category = ToolCategory.CONVERT,
        icon = Icons.Rounded.PhotoLibrary,
        accentColor = CatOptimizeCyan,
        pickerType = InputPickerType.MULTIPLE_IMAGE,
        defaultOutputSuffix = "_images",
        outputExtension = "pdf",
        outputMimeType = "application/pdf",
        isQuickAction = true
    ),
    JPG_TO_PDF(
        id = "jpg_to_pdf",
        title = "JPG to PDF",
        shortTitle = "JPG to PDF",
        description = "Turn one or more JPG photos into a clean PDF document",
        category = ToolCategory.CONVERT,
        icon = Icons.Rounded.Image,
        accentColor = CatOptimizeCyan,
        pickerType = InputPickerType.MULTIPLE_JPG,
        defaultOutputSuffix = "_jpgs",
        outputExtension = "pdf",
        outputMimeType = "application/pdf"
    ),
    PNG_TO_PDF(
        id = "png_to_pdf",
        title = "PNG to PDF",
        shortTitle = "PNG to PDF",
        description = "Combine lossless PNG graphics and screenshots into PDF",
        category = ToolCategory.CONVERT,
        icon = Icons.Rounded.PhotoLibrary,
        accentColor = CatOptimizeCyan,
        pickerType = InputPickerType.MULTIPLE_PNG,
        defaultOutputSuffix = "_pngs",
        outputExtension = "pdf",
        outputMimeType = "application/pdf"
    ),
    PDF_TO_JPG(
        id = "pdf_to_jpg",
        title = "PDF to JPG",
        shortTitle = "PDF to JPG",
        description = "Render PDF pages as crisp high-resolution JPG images",
        category = ToolCategory.CONVERT,
        icon = Icons.Rounded.Image,
        accentColor = CatConvertBlue,
        pickerType = InputPickerType.SINGLE_PDF,
        defaultOutputSuffix = "_pages",
        outputExtension = "jpg",
        outputMimeType = "image/jpeg"
    ),
    MERGE_PDF(
        id = "merge_pdf",
        title = "Merge PDF",
        shortTitle = "Merge PDF",
        description = "Combine multiple PDF files in your preferred order",
        category = ToolCategory.ORGANIZE,
        icon = Icons.AutoMirrored.Rounded.MergeType,
        accentColor = CatOrganizeViolet,
        pickerType = InputPickerType.MULTIPLE_PDF,
        defaultOutputSuffix = "_merged",
        outputExtension = "pdf",
        outputMimeType = "application/pdf",
        isQuickAction = true
    ),
    SPLIT_PDF(
        id = "split_pdf",
        title = "Split PDF",
        shortTitle = "Split PDF",
        description = "Split a PDF by page range or into separate page chunks",
        category = ToolCategory.ORGANIZE,
        icon = Icons.AutoMirrored.Rounded.CallSplit,
        accentColor = CatOrganizeViolet,
        pickerType = InputPickerType.SINGLE_PDF,
        defaultOutputSuffix = "_split",
        outputExtension = "pdf",
        outputMimeType = "application/pdf"
    ),
    COMPRESS_PDF(
        id = "compress_pdf",
        title = "Compress PDF",
        shortTitle = "Compress",
        description = "Optimize embedded images and streams to reduce file size",
        category = ToolCategory.EDIT_OPTIMIZE,
        icon = Icons.Rounded.Compress,
        accentColor = CatCompressEmerald,
        pickerType = InputPickerType.SINGLE_PDF,
        defaultOutputSuffix = "_compressed",
        outputExtension = "pdf",
        outputMimeType = "application/pdf",
        isQuickAction = true
    ),
    ROTATE_PDF(
        id = "rotate_pdf",
        title = "Rotate PDF",
        shortTitle = "Rotate PDF",
        description = "Rotate all pages or selected pages by 90°, 180°, or 270°",
        category = ToolCategory.ORGANIZE,
        icon = Icons.AutoMirrored.Rounded.RotateRight,
        accentColor = CatOrganizeViolet,
        pickerType = InputPickerType.SINGLE_PDF,
        defaultOutputSuffix = "_rotated",
        outputExtension = "pdf",
        outputMimeType = "application/pdf"
    ),
    DELETE_PAGES(
        id = "delete_pages",
        title = "Delete Pages",
        shortTitle = "Delete Pages",
        description = "Remove unwanted pages from your PDF document",
        category = ToolCategory.ORGANIZE,
        icon = Icons.Rounded.DeleteSweep,
        accentColor = CatEditRose,
        pickerType = InputPickerType.SINGLE_PDF,
        defaultOutputSuffix = "_trimmed",
        outputExtension = "pdf",
        outputMimeType = "application/pdf"
    ),
    EXTRACT_PAGES(
        id = "extract_pages",
        title = "Extract Pages",
        shortTitle = "Extract Pages",
        description = "Pull selected pages into a brand new standalone PDF",
        category = ToolCategory.ORGANIZE,
        icon = Icons.Rounded.ContentCut,
        accentColor = CatOrganizeViolet,
        pickerType = InputPickerType.SINGLE_PDF,
        defaultOutputSuffix = "_extracted",
        outputExtension = "pdf",
        outputMimeType = "application/pdf"
    ),
    REORDER_PAGES(
        id = "reorder_pages",
        title = "Reorder Pages",
        shortTitle = "Reorder Pages",
        description = "Rearrange PDF pages in any custom sequence",
        category = ToolCategory.ORGANIZE,
        icon = Icons.Rounded.SwapVert,
        accentColor = CatOrganizeViolet,
        pickerType = InputPickerType.SINGLE_PDF,
        defaultOutputSuffix = "_reordered",
        outputExtension = "pdf",
        outputMimeType = "application/pdf"
    ),
    PROTECT_PDF(
        id = "protect_pdf",
        title = "Protect PDF",
        shortTitle = "Protect PDF",
        description = "Encrypt PDF with AES-128 password and permission controls",
        category = ToolCategory.SECURITY,
        icon = Icons.Rounded.Lock,
        accentColor = CatSecurityIndigo,
        pickerType = InputPickerType.SINGLE_PDF,
        defaultOutputSuffix = "_protected",
        outputExtension = "pdf",
        outputMimeType = "application/pdf"
    ),
    UNLOCK_PDF(
        id = "unlock_pdf",
        title = "Unlock PDF",
        shortTitle = "Unlock PDF",
        description = "Remove password from documents you are authorized to modify",
        category = ToolCategory.SECURITY,
        icon = Icons.Rounded.LockOpen,
        accentColor = CatSecurityIndigo,
        pickerType = InputPickerType.SINGLE_PDF,
        defaultOutputSuffix = "_unlocked",
        outputExtension = "pdf",
        outputMimeType = "application/pdf"
    ),
    ADD_WATERMARK(
        id = "add_watermark",
        title = "Add Watermark",
        shortTitle = "Watermark",
        description = "Stamp diagonal or centered text watermarks with custom opacity",
        category = ToolCategory.EDIT_OPTIMIZE,
        icon = Icons.Rounded.BrandingWatermark,
        accentColor = CatEditRose,
        pickerType = InputPickerType.SINGLE_PDF,
        defaultOutputSuffix = "_watermarked",
        outputExtension = "pdf",
        outputMimeType = "application/pdf"
    ),
    ADD_PAGE_NUMBERS(
        id = "add_page_numbers",
        title = "Add Page Numbers",
        shortTitle = "Page Numbers",
        description = "Insert formatted page numbers in headers or footers",
        category = ToolCategory.EDIT_OPTIMIZE,
        icon = Icons.Rounded.FormatListNumbered,
        accentColor = CatOptimizeCyan,
        pickerType = InputPickerType.SINGLE_PDF,
        defaultOutputSuffix = "_numbered",
        outputExtension = "pdf",
        outputMimeType = "application/pdf"
    ),
    SIGN_PDF(
        id = "sign_pdf",
        title = "Sign PDF",
        shortTitle = "Sign PDF",
        description = "Draw your handwritten signature and stamp it on any page",
        category = ToolCategory.SECURITY,
        icon = Icons.Rounded.Draw,
        accentColor = CatSecurityIndigo,
        pickerType = InputPickerType.SINGLE_PDF,
        defaultOutputSuffix = "_signed",
        outputExtension = "pdf",
        outputMimeType = "application/pdf"
    ),
    EDIT_METADATA(
        id = "edit_metadata",
        title = "Edit Metadata",
        shortTitle = "Edit Metadata",
        description = "View and update PDF title, author, subject, and keywords",
        category = ToolCategory.EDIT_OPTIMIZE,
        icon = Icons.Rounded.Info,
        accentColor = CatConvertBlue,
        pickerType = InputPickerType.SINGLE_PDF,
        defaultOutputSuffix = "_metadata",
        outputExtension = "pdf",
        outputMimeType = "application/pdf"
    );

    companion object {
        fun fromId(id: String?): PdfTool = entries.firstOrNull { it.id == id } ?: MERGE_PDF
        val quickActions: List<PdfTool> = listOf(IMAGE_TO_PDF, MERGE_PDF, COMPRESS_PDF, PDF_TO_WORD)
    }
}

data class SelectedFile(
    val id: String,
    val displayName: String,
    val localFile: java.io.File,
    val sizeBytes: Long,
    val mimeType: String,
    val pageCount: Int = 0,
    val isEncrypted: Boolean = false
)

data class PdfMetadataInfo(
    val title: String = "",
    val author: String = "",
    val subject: String = "",
    val keywords: String = "",
    val creator: String = ""
)

data class ProcessedOutputFile(
    val file: java.io.File,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val savedUriString: String? = null,
    val savedDisplayLocation: String? = null
)

data class ProcessingResult(
    val outputs: List<ProcessedOutputFile>,
    val summaryMessage: String,
    val originalTotalBytes: Long,
    val outputTotalBytes: Long
)

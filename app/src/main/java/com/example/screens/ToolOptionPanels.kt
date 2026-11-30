package com.example.screens

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.components.PdfPagePreviewStrip
import com.example.components.SignatureCanvasPad
import com.example.conversion.PdfMarginOption
import com.example.conversion.PdfPageSizeOption
import com.example.model.PdfTool
import com.example.pdf.PageNumberFormat
import com.example.pdf.PageNumberPosition
import com.example.pdf.WatermarkPosition
import com.example.storage.CompressionLevel
import com.example.viewmodel.ToolOptionsState
import com.example.viewmodel.ToolWorkspaceUiState
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ToolSpecificOptionsSection(
    state: ToolWorkspaceUiState,
    onUpdateOptions: ((ToolOptionsState) -> ToolOptionsState) -> Unit,
    onTogglePageSelection: (Int) -> Unit,
    onMoveReorderPage: (Int, Int) -> Unit,
    onReversePageOrder: () -> Unit,
    onResetPageOrder: () -> Unit,
    onSignatureChanged: (Bitmap?) -> Unit
) {
    val opts = state.options
    val firstPageCount = state.selectedFiles.firstOrNull()?.pageCount ?: 0

    OptionSectionCard(title = "${state.tool.title} Options") {
        when (state.tool) {
            PdfTool.PDF_TO_WORD -> {
                SwitchOptionRow(
                    title = "Include Embedded Images",
                    subtitle = "Extract raster images from PDF pages into the Word document",
                    checked = opts.includeImagesInWord,
                    onCheckedChange = { checked ->
                        onUpdateOptions { it.copy(includeImagesInWord = checked) }
                    }
                )
                Spacer(modifier = Modifier.height(8.dp))
                HonestInfoNote(
                    "Converts selectable text, headings, styles, and embedded images into a standard OOXML (.docx) file locally. Purely scanned image-only PDFs preserve their images, while editable text extraction requires embedded text."
                )
            }

            PdfTool.WORD_TO_PDF -> {
                Text("PDF Page Size", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(PdfPageSizeOption.A4, PdfPageSizeOption.LETTER).forEach { sizeOpt ->
                        FilterChip(
                            selected = opts.pageSize == sizeOpt,
                            onClick = { onUpdateOptions { it.copy(pageSize = sizeOpt) } },
                            label = { Text(sizeOpt.label) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                HonestInfoNote(
                    "Parses paragraphs, headings, bold/italic styles, bullet lists, tables, and embedded images from standard .docx files into a paginated PDF."
                )
            }

            PdfTool.IMAGE_TO_PDF, PdfTool.JPG_TO_PDF, PdfTool.PNG_TO_PDF -> {
                Text("Page Size", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PdfPageSizeOption.entries.forEach { sizeOpt ->
                        FilterChip(
                            selected = opts.pageSize == sizeOpt,
                            onClick = { onUpdateOptions { it.copy(pageSize = sizeOpt) } },
                            label = { Text(sizeOpt.label) }
                        )
                    }
                }
                if (opts.pageSize != PdfPageSizeOption.FIT_IMAGE) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Page Margins", style = MaterialTheme.typography.titleSmall)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PdfMarginOption.entries.forEach { marginOpt ->
                            FilterChip(
                                selected = opts.margin == marginOpt,
                                onClick = { onUpdateOptions { it.copy(margin = marginOpt) } },
                                label = { Text(marginOpt.label) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    SwitchOptionRow(
                        title = "Auto-Orient Landscape Photos",
                        subtitle = "Match wide photos to landscape pages automatically",
                        checked = opts.autoLandscape,
                        onCheckedChange = { checked ->
                            onUpdateOptions { it.copy(autoLandscape = checked) }
                        }
                    )
                }
            }

            PdfTool.PDF_TO_JPG -> {
                Text("Resolution (DPI)", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(100 to "100 DPI (Fast)", 150 to "150 DPI (Standard)", 220 to "220 DPI (Sharp)", 300 to "300 DPI (Print)").forEach { (dpi, label) ->
                        FilterChip(
                            selected = opts.jpgDpi == dpi,
                            onClick = { onUpdateOptions { it.copy(jpgDpi = dpi) } },
                            label = { Text(label) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text("JPEG Quality: ${opts.jpgQuality}%", style = MaterialTheme.typography.titleSmall)
                Slider(
                    value = opts.jpgQuality.toFloat(),
                    onValueChange = { v -> onUpdateOptions { it.copy(jpgQuality = v.roundToInt()) } },
                    valueRange = 60f..100f
                )
                if (firstPageCount > 0) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Optional: select specific pages (leave none selected to export all $firstPageCount pages).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    PdfPagePreviewStrip(
                        pageCount = firstPageCount,
                        thumbnails = state.pageThumbnails,
                        isLoading = state.isLoadingPreviews,
                        selectable = true,
                        selectedPagesZeroBased = opts.selectedPagesZeroBased,
                        onTogglePage = onTogglePageSelection
                    )
                }
            }

            PdfTool.MERGE_PDF -> {
                val totalPages = state.selectedFiles.sumOf { it.pageCount }
                Text(
                    text = "${state.selectedFiles.size} PDF file(s) queued • $totalPages total pages",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Use the up/down arrows on the files above to set your exact merge order, or tap Add More Files to append additional PDFs.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            PdfTool.SPLIT_PDF -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = opts.splitByRange,
                        onClick = { onUpdateOptions { it.copy(splitByRange = true) } },
                        label = { Text("By Page Ranges") }
                    )
                    FilterChip(
                        selected = !opts.splitByRange,
                        onClick = { onUpdateOptions { it.copy(splitByRange = false) } },
                        label = { Text("Every N Pages") }
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                if (opts.splitByRange) {
                    OutlinedTextField(
                        value = opts.splitRangeExpr,
                        onValueChange = { v -> onUpdateOptions { it.copy(splitRangeExpr = v) } },
                        label = { Text("Page Ranges (e.g., 1-2, 4, 5-6)") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("split_range_input")
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    SwitchOptionRow(
                        title = "Merge Ranges into One PDF",
                        subtitle = "Off = create a separate PDF file for each range",
                        checked = opts.splitMergeRanges,
                        onCheckedChange = { checked ->
                            onUpdateOptions { it.copy(splitMergeRanges = checked) }
                        }
                    )
                } else {
                    Text(
                        text = "Pages per output file: ${opts.splitEveryN}",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Slider(
                        value = opts.splitEveryN.toFloat(),
                        onValueChange = { v ->
                            onUpdateOptions { it.copy(splitEveryN = v.roundToInt().coerceAtLeast(1)) }
                        },
                        valueRange = 1f..firstPageCount.coerceAtLeast(2).toFloat(),
                        steps = (firstPageCount - 2).coerceAtLeast(0)
                    )
                }
            }

            PdfTool.COMPRESS_PDF -> {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CompressionLevel.entries.forEach { level ->
                        val selected = opts.compressionLevel == level
                        Surface(
                            onClick = { onUpdateOptions { it.copy(compressionLevel = level) } },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = level.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = level.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            PdfTool.ROTATE_PDF -> {
                Text("Rotation Angle", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(90 to "90° Right", 180 to "180° Flip", 270 to "90° Left").forEach { (deg, label) ->
                        FilterChip(
                            selected = opts.rotateDegrees == deg,
                            onClick = { onUpdateOptions { it.copy(rotateDegrees = deg) } },
                            label = { Text(label) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                SwitchOptionRow(
                    title = "Rotate All Pages",
                    subtitle = "Turn off to choose specific pages below",
                    checked = opts.rotateAllPages,
                    onCheckedChange = { all ->
                        onUpdateOptions { it.copy(rotateAllPages = all) }
                    }
                )
                if (firstPageCount > 0) {
                    Spacer(modifier = Modifier.height(10.dp))
                    PdfPagePreviewStrip(
                        pageCount = firstPageCount,
                        thumbnails = state.pageThumbnails,
                        isLoading = state.isLoadingPreviews,
                        selectable = !opts.rotateAllPages,
                        selectedPagesZeroBased = opts.selectedPagesZeroBased,
                        previewRotationDegrees = opts.rotateDegrees.toFloat(),
                        onTogglePage = onTogglePageSelection
                    )
                }
            }

            PdfTool.DELETE_PAGES -> {
                Text(
                    text = "Tap the pages you want to remove. At least 1 page must remain.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                PdfPagePreviewStrip(
                    pageCount = firstPageCount,
                    thumbnails = state.pageThumbnails,
                    isLoading = state.isLoadingPreviews,
                    selectable = true,
                    selectedPagesZeroBased = opts.selectedPagesZeroBased,
                    selectionBadgeColor = MaterialTheme.colorScheme.error,
                    onTogglePage = onTogglePageSelection
                )
            }

            PdfTool.EXTRACT_PAGES -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Select pages to extract:",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Row {
                        TextButton(
                            onClick = {
                                onUpdateOptions {
                                    it.copy(selectedPagesZeroBased = (0 until firstPageCount).toSet())
                                }
                            }
                        ) { Text("All") }
                        TextButton(
                            onClick = {
                                onUpdateOptions { it.copy(selectedPagesZeroBased = emptySet()) }
                            }
                        ) { Text("Clear") }
                    }
                }
                PdfPagePreviewStrip(
                    pageCount = firstPageCount,
                    thumbnails = state.pageThumbnails,
                    isLoading = state.isLoadingPreviews,
                    selectable = true,
                    selectedPagesZeroBased = opts.selectedPagesZeroBased,
                    selectionBadgeColor = MaterialTheme.colorScheme.primary,
                    onTogglePage = onTogglePageSelection
                )
            }

            PdfTool.REORDER_PAGES -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Arrange New Sequence",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedButton(onClick = onReversePageOrder) {
                            Icon(Icons.Rounded.SwapVert, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Reverse")
                        }
                        TextButton(onClick = onResetPageOrder) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Reset")
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    opts.pageOrderZeroBased.forEachIndexed { posIndex, originalPageIdx ->
                        val thumb = state.pageThumbnails[originalPageIdx]
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(width = 36.dp, height = 46.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color.White)
                                ) {
                                    if (thumb != null && !thumb.isRecycled) {
                                        Image(
                                            bitmap = thumb.asImageBitmap(),
                                            contentDescription = "Page ${originalPageIdx + 1}",
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.PictureAsPdf,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "New Position #${posIndex + 1}",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = "Original Page ${originalPageIdx + 1}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = { onMoveReorderPage(posIndex, -1) },
                                    enabled = posIndex > 0
                                ) {
                                    Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move page up")
                                }
                                IconButton(
                                    onClick = { onMoveReorderPage(posIndex, 1) },
                                    enabled = posIndex < opts.pageOrderZeroBased.lastIndex
                                ) {
                                    Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move page down")
                                }
                            }
                        }
                    }
                }
            }

            PdfTool.PROTECT_PDF -> {
                var showPass by remember { mutableStateOf(false) }
                OutlinedTextField(
                    value = opts.protectUserPassword,
                    onValueChange = { v -> onUpdateOptions { it.copy(protectUserPassword = v) } },
                    label = { Text("Open Password (Required)") },
                    singleLine = true,
                    visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPass = !showPass }) {
                            Icon(
                                imageVector = if (showPass) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = "Toggle password visibility"
                            )
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("protect_user_password")
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = opts.protectOwnerPassword,
                    onValueChange = { v -> onUpdateOptions { it.copy(protectOwnerPassword = v) } },
                    label = { Text("Owner Permissions Password (Optional)") },
                    singleLine = true,
                    visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                CheckboxOptionRow("Allow Printing", opts.allowPrinting) { c ->
                    onUpdateOptions { it.copy(allowPrinting = c) }
                }
                CheckboxOptionRow("Allow Copying Text & Images", opts.allowCopying) { c ->
                    onUpdateOptions { it.copy(allowCopying = c) }
                }
                CheckboxOptionRow("Allow Editing & Annotations", opts.allowModifying) { c ->
                    onUpdateOptions { it.copy(allowModifying = c) }
                }
                Spacer(modifier = Modifier.height(6.dp))
                HonestInfoNote("Uses AES-128 encryption locally. PDF Master never saves or logs your password.")
            }

            PdfTool.UNLOCK_PDF -> {
                var showPass by remember { mutableStateOf(false) }
                OutlinedTextField(
                    value = opts.unlockPassword,
                    onValueChange = { v -> onUpdateOptions { it.copy(unlockPassword = v) } },
                    label = { Text("Current Document Password") },
                    singleLine = true,
                    visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPass = !showPass }) {
                            Icon(
                                imageVector = if (showPass) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = "Toggle password visibility"
                            )
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("unlock_password_input")
                )
                Spacer(modifier = Modifier.height(10.dp))
                CheckboxOptionRow(
                    label = "I confirm I own or am legally authorized to remove password protection from this PDF.",
                    checked = opts.authorizedToModify,
                    onCheckedChange = { checked ->
                        onUpdateOptions { it.copy(authorizedToModify = checked) }
                    },
                    testTag = "unlock_authorized_checkbox"
                )
                Spacer(modifier = Modifier.height(6.dp))
                HonestInfoNote("Unlocking requires the valid document password. Passwords are cleared from memory immediately after unlocking.")
            }

            PdfTool.ADD_WATERMARK -> {
                OutlinedTextField(
                    value = opts.watermarkText,
                    onValueChange = { v -> onUpdateOptions { it.copy(watermarkText = v) } },
                    label = { Text("Watermark Text") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("watermark_text_input")
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text("Placement", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WatermarkPosition.entries.forEach { pos ->
                        FilterChip(
                            selected = opts.watermarkPosition == pos,
                            onClick = { onUpdateOptions { it.copy(watermarkPosition = pos) } },
                            label = { Text(pos.label) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text("Color", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val swatches = listOf(
                        Color(0xFF2563EB) to "Blue",
                        Color(0xFF7C3AED) to "Purple",
                        Color(0xFF475569) to "Slate",
                        Color(0xFFDC2626) to "Red"
                    )
                    swatches.forEachIndexed { idx, (color, _) ->
                        val selected = opts.watermarkColorIndex == idx
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(color)
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.onSurface else Color.LightGray,
                                    shape = CircleShape
                                )
                                .clickable { onUpdateOptions { it.copy(watermarkColorIndex = idx) } }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text("Font Size: ${opts.watermarkFontSize.roundToInt()} pt", style = MaterialTheme.typography.titleSmall)
                Slider(
                    value = opts.watermarkFontSize,
                    onValueChange = { v -> onUpdateOptions { it.copy(watermarkFontSize = v) } },
                    valueRange = 18f..88f
                )
                Text("Opacity: ${(opts.watermarkOpacity * 100).roundToInt()}%", style = MaterialTheme.typography.titleSmall)
                Slider(
                    value = opts.watermarkOpacity,
                    onValueChange = { v -> onUpdateOptions { it.copy(watermarkOpacity = v) } },
                    valueRange = 0.1f..0.9f
                )
                if (opts.watermarkPosition == WatermarkPosition.DIAGONAL) {
                    Text("Rotation Angle: ${opts.watermarkAngle.roundToInt()}°", style = MaterialTheme.typography.titleSmall)
                    Slider(
                        value = opts.watermarkAngle,
                        onValueChange = { v -> onUpdateOptions { it.copy(watermarkAngle = v) } },
                        valueRange = -75f..75f
                    )
                }
            }

            PdfTool.ADD_PAGE_NUMBERS -> {
                Text("Position", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PageNumberPosition.entries.forEach { pos ->
                        FilterChip(
                            selected = opts.pageNumPosition == pos,
                            onClick = { onUpdateOptions { it.copy(pageNumPosition = pos) } },
                            label = { Text(pos.label) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text("Format", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PageNumberFormat.entries.forEach { fmt ->
                        FilterChip(
                            selected = opts.pageNumFormat == fmt,
                            onClick = { onUpdateOptions { it.copy(pageNumFormat = fmt) } },
                            label = { Text(fmt.label) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = opts.pageNumStart.toString(),
                    onValueChange = { v ->
                        val parsed = v.filter { it.isDigit() }.toIntOrNull() ?: 1
                        onUpdateOptions { it.copy(pageNumStart = parsed.coerceIn(1, 9999)) }
                    },
                    label = { Text("Starting Page Number") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text("Font Size: ${opts.pageNumFontSize.roundToInt()} pt", style = MaterialTheme.typography.titleSmall)
                Slider(
                    value = opts.pageNumFontSize,
                    onValueChange = { v -> onUpdateOptions { it.copy(pageNumFontSize = v) } },
                    valueRange = 8f..20f
                )
            }

            PdfTool.SIGN_PDF -> {
                Text("1. Draw Your Signature", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(8.dp))
                SignatureCanvasPad(onSignatureChanged = onSignatureChanged)

                Spacer(modifier = Modifier.height(14.dp))
                Text("2. Choose Page & Position", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(6.dp))
                SwitchOptionRow(
                    title = "Apply Signature to All Pages",
                    subtitle = "Or place on a single target page",
                    checked = opts.signAllPages,
                    onCheckedChange = { all -> onUpdateOptions { it.copy(signAllPages = all) } }
                )
                if (!opts.signAllPages && firstPageCount > 1) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Target Page: ${opts.signPageIndex + 1} of $firstPageCount",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Slider(
                        value = opts.signPageIndex.toFloat(),
                        onValueChange = { v ->
                            onUpdateOptions { it.copy(signPageIndex = v.roundToInt().coerceIn(0, firstPageCount - 1)) }
                        },
                        valueRange = 0f..(firstPageCount - 1).toFloat(),
                        steps = (firstPageCount - 2).coerceAtLeast(0)
                    )
                }

                // Live visual signature placement preview
                val previewThumb = state.pageThumbnails[opts.signPageIndex]
                Spacer(modifier = Modifier.height(8.dp))
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth(0.72f)
                        .aspectRatio(0.72f)
                        .align(Alignment.CenterHorizontally)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                ) {
                    val boxW = constraints.maxWidth.toFloat()
                    val boxH = constraints.maxHeight.toFloat()
                    if (previewThumb != null && !previewThumb.isRecycled) {
                        Image(
                            bitmap = previewThumb.asImageBitmap(),
                            contentDescription = "Page preview for signature placement",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    val sigBmp = opts.signatureBitmap
                    val sigW = (boxW * opts.signWidthRatio).roundToInt().coerceAtLeast(32)
                    val sigH = (sigW * 0.42f).roundToInt().coerceAtLeast(18)
                    val offsetX = (boxW * opts.signXRatio - sigW / 2f).roundToInt()
                        .coerceIn(0, (boxW - sigW).roundToInt().coerceAtLeast(0))
                    val offsetY = (boxH * opts.signYRatio - sigH / 2f).roundToInt()
                        .coerceIn(0, (boxH - sigH).roundToInt().coerceAtLeast(0))

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .offset { IntOffset(offsetX, offsetY) }
                            .size(width = (maxWidth * opts.signWidthRatio), height = (maxWidth * opts.signWidthRatio * 0.42f))
                            .border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f))
                    ) {
                        if (sigBmp != null && !sigBmp.isRecycled) {
                            Image(
                                bitmap = sigBmp.asImageBitmap(),
                                contentDescription = "Signature placement",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Text(
                                text = "Sign here",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text("Horizontal Position", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = opts.signXRatio,
                    onValueChange = { v -> onUpdateOptions { it.copy(signXRatio = v) } },
                    valueRange = 0.15f..0.85f
                )
                Text("Vertical Position", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = opts.signYRatio,
                    onValueChange = { v -> onUpdateOptions { it.copy(signYRatio = v) } },
                    valueRange = 0.10f..0.92f
                )
                Text("Signature Width: ${(opts.signWidthRatio * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = opts.signWidthRatio,
                    onValueChange = { v -> onUpdateOptions { it.copy(signWidthRatio = v) } },
                    valueRange = 0.16f..0.60f
                )
            }

            PdfTool.EDIT_METADATA -> {
                val meta = opts.metadata
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = meta.title,
                        onValueChange = { v -> onUpdateOptions { it.copy(metadata = meta.copy(title = v)) } },
                        label = { Text("Document Title") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("metadata_title_input")
                    )
                    OutlinedTextField(
                        value = meta.author,
                        onValueChange = { v -> onUpdateOptions { it.copy(metadata = meta.copy(author = v)) } },
                        label = { Text("Author") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = meta.subject,
                        onValueChange = { v -> onUpdateOptions { it.copy(metadata = meta.copy(subject = v)) } },
                        label = { Text("Subject") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = meta.keywords,
                        onValueChange = { v -> onUpdateOptions { it.copy(metadata = meta.copy(keywords = v)) } },
                        label = { Text("Keywords (comma separated)") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = meta.creator,
                        onValueChange = { v -> onUpdateOptions { it.copy(metadata = meta.copy(creator = v)) } },
                        label = { Text("Creator Application") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun OptionSectionCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun SwitchOptionRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun CheckboxOptionRow(
    label: String,
    checked: Boolean,
    testTag: String? = null,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun HonestInfoNote(text: String) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(12.dp)
        )
    }
}

package com.example.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ads.AdBannerBar
import com.example.ads.AdMobManager
import com.example.components.ErrorBannerCard
import com.example.components.LocalPrivacyChip
import com.example.components.PdfPagePreviewStrip
import com.example.components.ProcessingProgressCard
import com.example.components.ResultSuccessSection
import com.example.components.SelectedFileCard
import com.example.model.InputPickerType
import com.example.model.PdfTool
import com.example.viewmodel.ToolViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolWorkspaceScreen(
    tool: PdfTool,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onOpenPdfInViewer: (filePath: String, displayName: String) -> Unit,
    onNavigateBack: () -> Unit,
    toolViewModel: ToolViewModel = viewModel()
) {
    val context = LocalContext.current
    val uiState by toolViewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(tool) {
        toolViewModel.initForTool(tool)
    }

    var appendOnNextPick by remember { mutableStateOf(false) }

    val openSingleDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { toolViewModel.onFilesPicked(listOf(it), append = false) }
    }

    val openMultipleDocsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            toolViewModel.onFilesPicked(uris, append = appendOnNextPick)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 30)
    ) { uris ->
        if (uris.isNotEmpty()) {
            toolViewModel.onFilesPicked(uris, append = appendOnNextPick)
        }
    }

    fun launchPrimaryPicker(append: Boolean) {
        appendOnNextPick = append
        when (tool.pickerType) {
            InputPickerType.SINGLE_PDF -> {
                openSingleDocLauncher.launch(arrayOf("application/pdf"))
            }
            InputPickerType.MULTIPLE_PDF -> {
                openMultipleDocsLauncher.launch(arrayOf("application/pdf"))
            }
            InputPickerType.SINGLE_DOCX -> {
                openSingleDocLauncher.launch(
                    arrayOf(
                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                        "application/msword",
                        "*/*"
                    )
                )
            }
            InputPickerType.MULTIPLE_IMAGE,
            InputPickerType.MULTIPLE_JPG,
            InputPickerType.MULTIPLE_PNG -> {
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            }
        }
    }

    fun launchImageSafFallback(append: Boolean) {
        appendOnNextPick = append
        val mimes = when (tool.pickerType) {
            InputPickerType.MULTIPLE_PNG -> arrayOf("image/png")
            InputPickerType.MULTIPLE_JPG -> arrayOf("image/jpeg", "image/jpg")
            else -> arrayOf("image/*")
        }
        openMultipleDocsLauncher.launch(mimes)
    }

    val supportsMultiFile = tool.pickerType in setOf(
        InputPickerType.MULTIPLE_PDF,
        InputPickerType.MULTIPLE_IMAGE,
        InputPickerType.MULTIPLE_JPG,
        InputPickerType.MULTIPLE_PNG
    )
    val isImageTool = tool.pickerType in setOf(
        InputPickerType.MULTIPLE_IMAGE,
        InputPickerType.MULTIPLE_JPG,
        InputPickerType.MULTIPLE_PNG
    )

    // Preview strip is shown automatically on tools that don't already render an interactive strip inside options
    val showStandalonePreviewStrip = tool in setOf(
        PdfTool.PDF_TO_WORD,
        PdfTool.SPLIT_PDF,
        PdfTool.COMPRESS_PDF,
        PdfTool.PROTECT_PDF,
        PdfTool.ADD_WATERMARK,
        PdfTool.ADD_PAGE_NUMBERS,
        PdfTool.EDIT_METADATA
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = tool.title,
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = tool.category.displayName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("tool_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier.testTag("tool_favorite_action")
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                            contentDescription = "Toggle favorite",
                            tint = if (isFavorite) Color(0xFFF59E0B) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        bottomBar = {
            AdBannerBar(modifier = Modifier.navigationBarsPadding())
        }
    ) { innerPadding ->
        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .testTag("tool_workspace_list")
            ) {
                // Tool Identity Banner
                item(key = "tool_banner") {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, tool.accentColor.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(RoundedCornerShape(15.dp))
                                    .background(tool.accentColor.copy(alpha = 0.15f))
                            ) {
                                Icon(
                                    imageVector = tool.icon,
                                    contentDescription = tool.title,
                                    tint = tool.accentColor,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tool.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                LocalPrivacyChip()
                            }
                        }
                    }
                }

                // Error Banner
                uiState.errorMessage?.let { err ->
                    item(key = "error_banner") {
                        ErrorBannerCard(
                            message = err,
                            onDismiss = { toolViewModel.clearError() }
                        )
                    }
                }

                // Info Banner
                uiState.infoBanner?.let { info ->
                    item(key = "info_banner") {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = info,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }

                // File Selection Empty Dropzone or Selected Files List
                if (uiState.selectedFiles.isEmpty()) {
                    item(key = "file_picker_dropzone") {
                        Card(
                            shape = RoundedCornerShape(24.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(28.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(MaterialTheme.colorScheme.primaryContainer)
                                ) {
                                    if (uiState.isLoadingFiles) {
                                        CircularProgressIndicator(modifier = Modifier.size(28.dp))
                                    } else {
                                        Icon(
                                            imageVector = if (isImageTool) Icons.Rounded.PhotoLibrary else Icons.Rounded.UploadFile,
                                            contentDescription = "Select file",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(32.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = when (tool.pickerType) {
                                        InputPickerType.SINGLE_PDF -> "Select a PDF Document"
                                        InputPickerType.MULTIPLE_PDF -> "Select 2 or More PDFs"
                                        InputPickerType.SINGLE_DOCX -> "Select a Word (.docx) Document"
                                        InputPickerType.MULTIPLE_IMAGE -> "Select Images (JPG, PNG, WebP)"
                                        InputPickerType.MULTIPLE_JPG -> "Select JPG / JPEG Photos"
                                        InputPickerType.MULTIPLE_PNG -> "Select PNG Images"
                                    },
                                    style = MaterialTheme.typography.titleLarge,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Files are validated and processed privately on your device.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(18.dp))
                                Button(
                                    onClick = { launchPrimaryPicker(append = false) },
                                    enabled = !uiState.isLoadingFiles,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .testTag("select_file_button")
                                ) {
                                    Icon(
                                        imageVector = if (isImageTool) Icons.Rounded.PhotoLibrary else Icons.Rounded.FolderOpen,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (isImageTool) "Pick from Photos" else if (supportsMultiFile) "Choose PDF Files" else "Choose File"
                                    )
                                }

                                if (isImageTool) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    OutlinedButton(
                                        onClick = { launchImageSafFallback(append = false) },
                                        enabled = !uiState.isLoadingFiles,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("browse_image_files_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.FolderOpen,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Browse Storage Folders")
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Selected files header
                    item(key = "selected_files_header") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Selected File${if (uiState.selectedFiles.size > 1) "s (${uiState.selectedFiles.size})" else ""}",
                                style = MaterialTheme.typography.titleMedium
                            )
                            if (supportsMultiFile) {
                                FilledTonalButton(
                                    onClick = { launchPrimaryPicker(append = true) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("add_more_files_button")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Add More")
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { launchPrimaryPicker(append = false) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("change_file_button")
                                ) {
                                    Text("Change File")
                                }
                            }
                        }
                    }

                    // Selected files list
                    itemsIndexed(uiState.selectedFiles, key = { _, f -> f.id }) { idx, selected ->
                        SelectedFileCard(
                            file = selected,
                            index = idx,
                            totalCount = uiState.selectedFiles.size,
                            canReorder = supportsMultiFile,
                            onMoveUp = { toolViewModel.moveSelectedFile(idx, -1) },
                            onMoveDown = { toolViewModel.moveSelectedFile(idx, 1) },
                            onRemove = { toolViewModel.removeSelectedFile(selected.id) }
                        )
                    }

                    // Password prompt for encrypted input PDF (for non-Unlock tools)
                    if (uiState.needsInputPassword) {
                        item(key = "input_password_prompt") {
                            var passInput by remember { mutableStateOf("") }
                            Card(
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f)),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Rounded.Lock,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Password-Protected PDF",
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "Enter the document password to unlock previews and process this PDF locally.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = passInput,
                                            onValueChange = { passInput = it },
                                            label = { Text("PDF Password") },
                                            singleLine = true,
                                            visualTransformation = PasswordVisualTransformation(),
                                            modifier = Modifier.weight(1f)
                                        )
                                        Button(
                                            onClick = { toolViewModel.unlockInputPreviewWithPassword(passInput) },
                                            enabled = passInput.isNotEmpty()
                                        ) {
                                            Text("Open")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Standalone Preview Strip where appropriate
                    if (showStandalonePreviewStrip && !uiState.needsInputPassword) {
                        val pageCount = uiState.selectedFiles.firstOrNull()?.pageCount ?: 0
                        if (pageCount > 0) {
                            item(key = "standalone_preview") {
                                PdfPagePreviewStrip(
                                    pageCount = pageCount,
                                    thumbnails = uiState.pageThumbnails,
                                    isLoading = uiState.isLoadingPreviews
                                )
                            }
                        }
                    }

                    // Dedicated Tool Options
                    if (!uiState.needsInputPassword && uiState.result == null) {
                        item(key = "tool_options") {
                            ToolSpecificOptionsSection(
                                state = uiState,
                                onUpdateOptions = { toolViewModel.updateOptions(it) },
                                onTogglePageSelection = { toolViewModel.togglePageSelection(it) },
                                onMoveReorderPage = { pos, delta -> toolViewModel.moveReorderPage(pos, delta) },
                                onReversePageOrder = { toolViewModel.reversePageOrder() },
                                onResetPageOrder = { toolViewModel.resetPageOrder() },
                                onSignatureChanged = { toolViewModel.setSignatureBitmap(it) }
                            )
                        }

                        // Output filename rename field
                        item(key = "output_name_field") {
                            OutlinedTextField(
                                value = uiState.outputBaseName,
                                onValueChange = { toolViewModel.updateOutputBaseName(it) },
                                label = { Text("Output File Name") },
                                suffix = { Text(".${tool.outputExtension}") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("output_filename_input")
                            )
                        }

                        // Primary Process Action Button
                        if (!uiState.isProcessing) {
                            item(key = "process_action") {
                                Button(
                                    onClick = { toolViewModel.processSelectedTool() },
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(54.dp)
                                        .testTag("process_tool_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Run ${tool.title}",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                }
                            }
                        }
                    }

                    // Live Progress Indicator
                    if (uiState.isProcessing) {
                        item(key = "progress_card") {
                            ProcessingProgressCard(
                                progress = uiState.progress,
                                label = uiState.progressLabel
                            )
                        }
                    }

                    // Success Result Card (Save to Downloads/PDF Master, Rename, Share, Open)
                    uiState.result?.let { result ->
                        item(key = "result_card") {
                            ResultSuccessSection(
                                result = result,
                                isSaving = uiState.isSavingDownloads,
                                onRenameSingle = { toolViewModel.renameSingleOutput(it) },
                                onSaveAllToDownloads = {
                                    toolViewModel.saveAllOutputsToDownloads()
                                    AdMobManager.showInterstitialIfReady(context)
                                },
                                onShareOutput = { out ->
                                    val shareIntent = toolViewModel.fileStorageManager.createShareIntent(
                                        file = out.file,
                                        mimeType = out.mimeType,
                                        title = out.displayName
                                    )
                                    runCatching { context.startActivity(shareIntent) }.onFailure {
                                        Toast.makeText(context, "No app available to share this file.", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onOpenOutput = { out ->
                                    if (out.mimeType.equals("application/pdf", ignoreCase = true) ||
                                        out.displayName.endsWith(".pdf", ignoreCase = true)
                                    ) {
                                        onOpenPdfInViewer(out.file.absolutePath, out.displayName)
                                    } else {
                                        val openIntent = toolViewModel.fileStorageManager.createOpenIntent(
                                            file = out.file,
                                            mimeType = out.mimeType
                                        )
                                        runCatching { context.startActivity(openIntent) }.onFailure {
                                            Toast.makeText(context, "No viewer installed for ${out.displayName}. Try saving or sharing it.", Toast.LENGTH_LONG).show()
                                        }
                                    }
                                },
                                onStartAnother = { toolViewModel.resetWorkspace() }
                            )
                        }
                    }
                }
            }
        }
    }
}

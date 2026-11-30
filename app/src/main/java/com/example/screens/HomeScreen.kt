package com.example.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.components.LiquidGlassCard
import com.example.components.LiquidGlassCircleButton
import com.example.components.LiquidSpringEntrance
import com.example.components.PdfMasterBrandMark
import com.example.components.PdfSearchBar
import com.example.components.ToolGridCard
import com.example.components.liquidGlassShimmer
import com.example.model.PdfTool
import com.example.storage.FileStorageManager
import com.example.storage.HistoryEntity
import com.example.ui.theme.CobaltPrimary
import com.example.ui.theme.CobaltPrimaryDark
import com.example.ui.theme.ThemePreference
import com.example.ui.theme.VioletSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    searchQuery: String,
    themePreference: ThemePreference,
    favoriteToolIds: Set<String>,
    recentFiles: List<HistoryEntity>,
    onSearchQueryChange: (String) -> Unit,
    onToggleTheme: (Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPdfViewer: () -> Unit,
    onOpenAiAssistant: () -> Unit,
    onOpenAllTools: () -> Unit,
    onOpenHistory: () -> Unit,
    onSelectTool: (PdfTool) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onOpenHistoryFile: (HistoryEntity) -> Unit,
    onShareHistoryFile: (HistoryEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = when (themePreference) {
        ThemePreference.DARK -> true
        ThemePreference.LIGHT -> false
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
    }

    val filteredTools = remember(searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) PdfTool.entries
        else PdfTool.entries.filter {
            it.title.contains(q, ignoreCase = true) ||
                it.description.contains(q, ignoreCase = true) ||
                it.category.displayName.contains(q, ignoreCase = true)
        }
    }

    val favoriteTools = remember(favoriteToolIds) {
        PdfTool.entries.filter { it.id in favoriteToolIds }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val gridColumns = when {
            maxWidth >= 900.dp -> 4
            maxWidth >= 600.dp -> 3
            else -> 2
        }
        val toolRows = remember(filteredTools, gridColumns) {
            filteredTools.chunked(gridColumns)
        }

        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier
                .fillMaxSize()
                .testTag("home_screen_list")
        ) {
            // Top App Header
            item(key = "header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PdfMasterBrandMark()

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LiquidGlassCircleButton(
                            onClick = onOpenAiAssistant,
                            accentTint = VioletSecondary,
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("home_ai_assistant_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = "Open AI PDF Assistant",
                                tint = VioletSecondary,
                                modifier = Modifier.size(21.dp)
                            )
                        }

                        LiquidGlassCircleButton(
                            onClick = onOpenPdfViewer,
                            accentTint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("home_pdf_viewer_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MenuBook,
                                contentDescription = "Open PDF Viewer",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(21.dp)
                            )
                        }

                        LiquidGlassCircleButton(
                            onClick = { onToggleTheme(isDark) },
                            accentTint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("home_theme_toggle")
                        ) {
                            Icon(
                                imageVector = if (isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                contentDescription = if (isDark) "Switch to light theme" else "Switch to dark theme",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(21.dp)
                            )
                        }

                        LiquidGlassCircleButton(
                            onClick = onOpenSettings,
                            accentTint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("home_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = "Open settings",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }
            }

            // Premium Liquid Glass Hero Card
            item(key = "hero") {
                LiquidSpringEntrance(delayMillis = 20) {
                    Card(
                        shape = RoundedCornerShape(28.dp),
                        border = BorderStroke(
                            1.2.dp,
                            Brush.linearGradient(
                                listOf(
                                    Color.White.copy(alpha = 0.65f),
                                    CobaltPrimary.copy(alpha = 0.35f),
                                    VioletSecondary.copy(alpha = 0.55f)
                                )
                            )
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(216.dp)
                                .liquidGlassShimmer(durationMillis = 5200)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_hero_pdf_workspace_1795929878334),
                                contentDescription = "PDF workspace visual",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.linearGradient(
                                            colors = listOf(
                                                CobaltPrimaryDark.copy(alpha = 0.86f),
                                                CobaltPrimary.copy(alpha = 0.74f),
                                                VioletSecondary.copy(alpha = 0.82f)
                                            )
                                        )
                                    )
                            )

                            Column(
                                verticalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(20.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = Color.White.copy(alpha = 0.22f),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.42f))
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.VerifiedUser,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "19 Pro Tools • Reader & AI Assistant",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White
                                        )
                                    }
                                }

                                Column {
                                    Text(
                                        text = stringResource(id = R.string.hero_title),
                                        style = MaterialTheme.typography.headlineLarge,
                                        color = Color.White,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = stringResource(id = R.string.hero_subtitle),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color.White.copy(alpha = 0.92f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Prominent Search Bar
            item(key = "search") {
                PdfSearchBar(
                    query = searchQuery,
                    onQueryChange = onSearchQueryChange
                )
            }

            // Featured AI PDF Assistant & Built-in Reader Launch Cards
            if (searchQuery.isBlank()) {
                item(key = "ai_assistant_card") {
                    LiquidSpringEntrance(delayMillis = 70) {
                        LiquidGlassCard(
                            onClick = onOpenAiAssistant,
                            shape = RoundedCornerShape(22.dp),
                            accentTint = VioletSecondary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlassShimmer(
                                    shimmerColor = VioletSecondary.copy(alpha = 0.45f),
                                    durationMillis = 4800
                                )
                                .testTag("home_open_ai_assistant_card")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 14.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            Brush.linearGradient(
                                                listOf(VioletSecondary, CobaltPrimary)
                                            )
                                        )
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = "AI PDF Assistant",
                                        tint = Color.White,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "AI PDF Assistant",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = VioletSecondary.copy(alpha = 0.16f)
                                        ) {
                                            Text(
                                                text = "AI",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = VioletSecondary,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "Summarize, ask questions, extract notes & translate PDFs",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = "Open AI PDF Assistant",
                                    tint = VioletSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                item(key = "pdf_viewer_card") {
                    LiquidSpringEntrance(delayMillis = 120) {
                        LiquidGlassCard(
                            onClick = onOpenPdfViewer,
                            shape = RoundedCornerShape(22.dp),
                            accentTint = CobaltPrimary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("home_open_pdf_viewer_card")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 14.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            Brush.linearGradient(
                                                listOf(CobaltPrimary, VioletSecondary)
                                            )
                                        )
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MenuBook,
                                        contentDescription = "PDF Viewer",
                                        tint = Color.White,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "PDF Viewer & Reader",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Open and read PDF files directly from device storage",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = "Open PDF Viewer",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Quick Actions (hidden while actively searching)
            if (searchQuery.isBlank()) {
                item(key = "quick_actions") {
                    Column {
                        SectionHeaderRow(
                            title = stringResource(id = R.string.quick_actions),
                            actionLabel = null,
                            onActionClick = null
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        val quickRows = PdfTool.quickActions.chunked(2)
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            quickRows.forEach { rowTools ->
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    rowTools.forEach { tool ->
                                        QuickActionCard(
                                            tool = tool,
                                            onClick = { onSelectTool(tool) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Favorite Tools Strip
            if (searchQuery.isBlank() && favoriteTools.isNotEmpty()) {
                item(key = "favorites") {
                    Column {
                        SectionHeaderRow(
                            title = stringResource(id = R.string.favorite_tools),
                            actionLabel = "${favoriteTools.size} pinned",
                            onActionClick = null
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(favoriteTools, key = { it.id }) { tool ->
                                Surface(
                                    onClick = { onSelectTool(tool) },
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, tool.accentColor.copy(alpha = 0.35f)),
                                    modifier = Modifier.testTag("fav_pill_${tool.id}")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                    ) {
                                        Icon(
                                            imageVector = tool.icon,
                                            contentDescription = null,
                                            tint = tool.accentColor,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = tool.shortTitle,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Icon(
                                            imageVector = Icons.Rounded.Star,
                                            contentDescription = null,
                                            tint = Color(0xFFF59E0B),
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Recently Processed Documents
            if (searchQuery.isBlank() && recentFiles.isNotEmpty()) {
                item(key = "recent_files") {
                    Column {
                        SectionHeaderRow(
                            title = stringResource(id = R.string.recent_files),
                            actionLabel = stringResource(id = R.string.see_all),
                            onActionClick = onOpenHistory
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(recentFiles, key = { it.id }) { item ->
                                RecentDocumentMiniCard(
                                    entry = item,
                                    onOpen = { onOpenHistoryFile(item) },
                                    onShare = { onShareHistoryFile(item) }
                                )
                            }
                        }
                    }
                }
            }

            // All Tools Grid Header
            item(key = "all_tools_header") {
                SectionHeaderRow(
                    title = if (searchQuery.isBlank()) {
                        stringResource(id = R.string.all_tools)
                    } else {
                        "Matching Tools (${filteredTools.size})"
                    },
                    actionLabel = if (searchQuery.isBlank()) "Explore" else null,
                    onActionClick = if (searchQuery.isBlank()) onOpenAllTools else null
                )
            }

            if (filteredTools.isEmpty()) {
                item(key = "no_search_matches") {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Text(
                                text = "No matching tools found",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Try searching for merge, word, compress, rotate, watermark, or sign.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(toolRows, key = { row -> row.joinToString("_") { it.id } }) { rowItems ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        rowItems.forEach { tool ->
                            ToolGridCard(
                                tool = tool,
                                isFavorite = tool.id in favoriteToolIds,
                                onClick = { onSelectTool(tool) },
                                onToggleFavorite = { onToggleFavorite(tool.id) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        repeat(gridColumns - rowItems.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeaderRow(
    title: String,
    actionLabel: String?,
    onActionClick: (() -> Unit)?
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground
        )
        if (actionLabel != null && onActionClick != null) {
            TextButton(onClick = onActionClick) {
                Text(text = actionLabel, style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.width(2.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            }
        } else if (actionLabel != null) {
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun QuickActionCard(
    tool: PdfTool,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    LiquidGlassCard(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        accentTint = tool.accentColor,
        modifier = modifier.testTag("quick_action_${tool.id}")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 14.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                tool.accentColor.copy(alpha = 0.22f),
                                tool.accentColor.copy(alpha = 0.10f)
                            )
                        )
                    )
            ) {
                Icon(
                    imageVector = tool.icon,
                    contentDescription = tool.title,
                    tint = tool.accentColor,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tool.shortTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = tool.category.displayName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun RecentDocumentMiniCard(
    entry: HistoryEntity,
    onOpen: () -> Unit,
    onShare: () -> Unit
) {
    val dateStr = remember(entry.timestampMillis) {
        SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(entry.timestampMillis))
    }
    val icon = when {
        entry.mimeType.contains("pdf", true) -> Icons.Rounded.PictureAsPdf
        entry.mimeType.contains("image", true) -> Icons.Rounded.Image
        else -> Icons.Rounded.Description
    }

    LiquidGlassCard(
        onClick = onOpen,
        shape = RoundedCornerShape(20.dp),
        accentTint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.width(230.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.8f))
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.fileName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${entry.toolTitle} • ${FileStorageManager.formatFileSize(entry.fileSizeBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = dateStr,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                IconButton(
                    onClick = onShare,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = "Share ${entry.fileName}",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

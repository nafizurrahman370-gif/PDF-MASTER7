package com.example.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.components.LocalPrivacyChip
import com.example.components.PdfSearchBar
import com.example.components.ToolGridCard
import com.example.model.PdfTool
import com.example.model.ToolCategory

@Composable
fun ToolsScreen(
    searchQuery: String,
    selectedCategory: ToolCategory,
    favoriteToolIds: Set<String>,
    onSearchQueryChange: (String) -> Unit,
    onSelectCategory: (ToolCategory) -> Unit,
    onSelectTool: (PdfTool) -> Unit,
    onToggleFavorite: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val filteredTools = remember(searchQuery, selectedCategory) {
        val q = searchQuery.trim()
        PdfTool.entries.filter { tool ->
            val catMatch = selectedCategory == ToolCategory.ALL || tool.category == selectedCategory
            val queryMatch = q.isEmpty() ||
                tool.title.contains(q, ignoreCase = true) ||
                tool.description.contains(q, ignoreCase = true) ||
                tool.category.displayName.contains(q, ignoreCase = true)
            catMatch && queryMatch
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val gridColumns = when {
            maxWidth >= 900.dp -> 4
            maxWidth >= 600.dp -> 3
            else -> 2
        }
        val rows = remember(filteredTools, gridColumns) { filteredTools.chunked(gridColumns) }

        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .testTag("tools_screen_list")
        ) {
            item(key = "tools_header") {
                Column {
                    Text(
                        text = "PDF Tools Suite",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "18 native tools for converting, organizing, editing, and securing PDFs.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    LocalPrivacyChip()
                }
            }

            item(key = "tools_search") {
                PdfSearchBar(
                    query = searchQuery,
                    onQueryChange = onSearchQueryChange
                )
            }

            item(key = "category_chips") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ToolCategory.entries, key = { it.name }) { category ->
                        val selected = category == selectedCategory
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectCategory(category) },
                            label = {
                                Text(
                                    text = category.displayName,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.testTag("category_chip_${category.name}")
                        )
                    }
                }
            }

            items(rows, key = { row -> row.joinToString("_") { it.id } }) { rowItems ->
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

package com.example.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Feedback
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.components.LiquidGlassCard
import com.example.components.LiquidSpringEntrance
import com.example.storage.CompressionLevel
import com.example.storage.FileStorageManager
import com.example.storage.UserSettings
import com.example.ui.theme.CobaltPrimary
import com.example.ui.theme.ThemePreference
import com.example.ui.theme.VioletSecondary

private const val DEVELOPER_NAME = "MUSFIKUR07"
private const val INSTAGRAM_HANDLE = "@_musfikur07_"
private const val INSTAGRAM_PROFILE_URL = "https://www.instagram.com/_musfikur07_?evlk=bmdzcHFmcmQxMndm"

@Composable
fun SettingsScreen(
    settings: UserSettings,
    tempCacheSizeBytes: Long,
    onRefreshCacheSize: () -> Unit,
    onSelectTheme: (ThemePreference) -> Unit,
    onSelectDefaultCompression: (CompressionLevel) -> Unit,
    onToggleAutoClean: (Boolean) -> Unit,
    onCleanTempCache: () -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showAboutDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showContactDialog by remember { mutableStateOf(false) }
    var showFeedbackDialog by remember { mutableStateOf(false) }
    var showClearHistoryConfirm by remember { mutableStateOf(false) }
    var feedbackDraft by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        onRefreshCacheSize()
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            title = { Text("About PDF Master") },
            text = {
                Text(
                    "PDF Master is a complete Android PDF utility suite designed for fast, reliable document workflows.\n\n" +
                        "• 19 built-in on-device PDF conversion, editing, signing, and security tools\n" +
                        "• Built-in PDF Viewer & optional AI PDF Assistant (Summarize, Q&A, Study Notes & Translate)\n" +
                        "• Local document engine powered by PDFBox-Android & native OOXML DOCX processing\n\n" +
                        "Developer: $DEVELOPER_NAME\n" +
                        "Instagram: $INSTAGRAM_HANDLE\n" +
                        "Package: ${BuildConfig.APPLICATION_ID}\n" +
                        "Version: ${BuildConfig.VERSION_NAME}"
                )
            },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) { Text("Close") }
            }
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text("Privacy Policy") },
            text = {
                Text(
                    "Your Privacy Comes First:\n\n" +
                        "1. Local PDF Processing: All 19 core PDF tools (conversions, merges, splits, compressions, watermarks, signatures, and password operations) run 100% on your device.\n\n" +
                        "2. Optional Cloud AI Assistant: Only when you explicitly use the AI PDF Assistant, extracted text (or rendered preview pages for scanned PDFs) is sent securely to Google Gemini via Firebase AI Logic to generate summaries, answers, or translations.\n\n" +
                        "3. Zero Password Storage: Passwords entered to protect or unlock PDFs are used strictly in memory during processing and immediately cleared.\n\n" +
                        "4. Minimal Permissions: PDF Master uses Android's Storage Access Framework and Photo Picker without broad storage permissions.\n\n" +
                        "5. Advertising (Google AdMob): PDF Master uses Google AdMob to display non-intrusive ads. Your PDF documents are never shared with ad networks."
                )
            },
            confirmButton = {
                TextButton(onClick = { showPrivacyDialog = false }) { Text("Understood") }
            }
        )
    }

    if (showContactDialog) {
        AlertDialog(
            onDismissRequest = { showContactDialog = false },
            title = { Text("Contact Us") },
            text = {
                Text(
                    "Need assistance with PDF Master or have a feature request?\n\n" +
                        "Developer: $DEVELOPER_NAME\n" +
                        "Instagram: $INSTAGRAM_HANDLE\n" +
                        "Support Email: support@pdfmaster.app"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        openExternalUrl(context, INSTAGRAM_PROFILE_URL, "Unable to open Instagram.")
                        showContactDialog = false
                    }
                ) {
                    Text("Open Instagram")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        val intent = Intent(Intent.ACTION_SENDTO).apply {
                            data = Uri.parse("mailto:support@pdfmaster.app")
                            putExtra(Intent.EXTRA_SUBJECT, "PDF Master Support Inquiry (v${BuildConfig.VERSION_NAME})")
                        }
                        runCatching { context.startActivity(intent) }
                        showContactDialog = false
                    }
                ) {
                    Text("Email Support")
                }
            }
        )
    }

    if (showFeedbackDialog) {
        AlertDialog(
            onDismissRequest = { showFeedbackDialog = false },
            title = { Text("Send Feedback") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Tell us what you love or what we can improve in PDF Master.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = feedbackDraft,
                        onValueChange = { feedbackDraft = it },
                        label = { Text("Your feedback") },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = feedbackDraft.isNotBlank(),
                    onClick = {
                        val intent = Intent(Intent.ACTION_SENDTO).apply {
                            data = Uri.parse("mailto:support@pdfmaster.app")
                            putExtra(Intent.EXTRA_SUBJECT, "PDF Master App Feedback (v${BuildConfig.VERSION_NAME})")
                            putExtra(Intent.EXTRA_TEXT, feedbackDraft.trim())
                        }
                        runCatching { context.startActivity(intent) }
                        feedbackDraft = ""
                        showFeedbackDialog = false
                    }
                ) {
                    Text("Send via Email")
                }
            },
            dismissButton = {
                TextButton(onClick = { showFeedbackDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showClearHistoryConfirm) {
        AlertDialog(
            onDismissRequest = { showClearHistoryConfirm = false },
            title = { Text("Clear All History?") },
            text = {
                Text("This removes all conversion history records inside PDF Master. Files saved to Downloads/PDF Master are preserved.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onClearHistory()
                        showClearHistoryConfirm = false
                    }
                ) {
                    Text("Clear")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearHistoryConfirm = false }) { Text("Cancel") }
            }
        )
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_screen_list")
    ) {
        item(key = "settings_header") {
            Column {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Customize appearance, local storage, and privacy preferences.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Developer & Social Card (MUSFIKUR07 + Instagram)
        item(key = "developer_card") {
            LiquidSpringEntrance(delayMillis = 20) {
                SettingsCardContainer(
                    title = "Developer",
                    icon = Icons.Rounded.Person,
                    accentTint = VioletSecondary
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_developer_profile")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        listOf(CobaltPrimary, VioletSecondary)
                                    )
                                )
                        ) {
                            Text(
                                text = "M",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = stringResource(R.string.developer_name),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.Rounded.Verified,
                                    contentDescription = "Verified Developer",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Text(
                                text = stringResource(R.string.developer_role),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                openExternalUrl(
                                    context = context,
                                    url = INSTAGRAM_PROFILE_URL,
                                    errorMessage = "Unable to open Instagram profile."
                                )
                            }
                            .padding(vertical = 12.dp)
                            .testTag("settings_instagram")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            Color(0xFFF58529),
                                            Color(0xFFDD2A7B),
                                            Color(0xFF8134AF)
                                        )
                                    )
                                )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CameraAlt,
                                contentDescription = "Instagram",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Follow on Instagram",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = INSTAGRAM_HANDLE,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = "Open Instagram link",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // Appearance Section
        item(key = "appearance_card") {
            SettingsCardContainer(title = "Appearance", icon = Icons.Rounded.DarkMode) {
                Text(
                    text = "Theme Mode",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    listOf(
                        ThemePreference.SYSTEM to "System",
                        ThemePreference.LIGHT to "Light",
                        ThemePreference.DARK to "Dark"
                    ).forEach { (pref, label) ->
                        val selected = settings.themePreference == pref
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectTheme(pref) },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("theme_option_${pref.name}")
                        )
                    }
                }
            }
        }

        // Processing Defaults
        item(key = "processing_card") {
            SettingsCardContainer(title = "Processing Defaults", icon = Icons.Rounded.Compress) {
                Text(
                    text = "Default PDF Compression Quality",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    CompressionLevel.entries.forEach { level ->
                        val selected = settings.defaultCompression == level
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectDefaultCompression(level) },
                            label = {
                                Text(
                                    when (level) {
                                        CompressionLevel.LOW -> "Low"
                                        CompressionLevel.MEDIUM -> "Balanced"
                                        CompressionLevel.HIGH -> "Max"
                                    }
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.secondary,
                                selectedLabelColor = MaterialTheme.colorScheme.onSecondary
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Auto-Clean Temporary Files",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Automatically delete stale working copies on launch",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.autoCleanCache,
                        onCheckedChange = onToggleAutoClean,
                        modifier = Modifier.testTag("auto_clean_switch")
                    )
                }
            }
        }

        // Storage & Privacy
        item(key = "storage_card") {
            SettingsCardContainer(title = "Storage & Security", icon = Icons.Rounded.Shield) {
                SettingsActionRow(
                    icon = Icons.Rounded.CleaningServices,
                    title = "Clear Temporary Cache",
                    subtitle = "Currently using ${FileStorageManager.formatFileSize(tempCacheSizeBytes)}",
                    onClick = onCleanTempCache,
                    testTag = "settings_clear_cache"
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SettingsActionRow(
                    icon = Icons.Rounded.DeleteForever,
                    title = "Clear Conversion History",
                    subtitle = "Remove recent & conversion logs from this device",
                    onClick = { showClearHistoryConfirm = true },
                    testTag = "settings_clear_history"
                )
            }
        }

        // About & Legal
        item(key = "about_card") {
            SettingsCardContainer(title = "About & Support", icon = Icons.Rounded.Info) {
                SettingsActionRow(
                    icon = Icons.Rounded.Info,
                    title = "About PDF Master",
                    subtitle = "Version ${BuildConfig.VERSION_NAME} • By $DEVELOPER_NAME",
                    onClick = { showAboutDialog = true },
                    testTag = "settings_about"
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SettingsActionRow(
                    icon = Icons.Rounded.PrivacyTip,
                    title = "Privacy Policy",
                    subtitle = "Local PDF engine • Optional Cloud AI",
                    onClick = { showPrivacyDialog = true },
                    testTag = "settings_privacy"
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SettingsActionRow(
                    icon = Icons.Rounded.Email,
                    title = "Contact Us",
                    subtitle = "$DEVELOPER_NAME • support@pdfmaster.app",
                    onClick = { showContactDialog = true },
                    testTag = "settings_contact"
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SettingsActionRow(
                    icon = Icons.Rounded.Feedback,
                    title = "Send Feedback",
                    subtitle = "Share ideas or report an issue",
                    onClick = { showFeedbackDialog = true },
                    testTag = "settings_feedback"
                )
            }
        }
    }
}

private fun openExternalUrl(context: Context, url: String, errorMessage: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
    runCatching {
        context.startActivity(intent)
    }.onFailure {
        Toast.makeText(context, errorMessage, Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun SettingsCardContainer(
    title: String,
    icon: ImageVector,
    accentTint: Color = MaterialTheme.colorScheme.primary,
    content: @Composable () -> Unit
) {
    LiquidGlassCard(
        shape = RoundedCornerShape(22.dp),
        accentTint = accentTint,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentTint,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = accentTint
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

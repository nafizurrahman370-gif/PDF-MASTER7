package com.example.navigation

import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ads.AdBannerBar
import com.example.components.LiquidGlassAmbientBackground
import com.example.model.PdfTool
import com.example.screens.AiPdfAssistantScreen
import com.example.screens.HistoryScreen
import com.example.screens.HomeScreen
import com.example.screens.PdfViewerScreen
import com.example.screens.SettingsScreen
import com.example.screens.ToolWorkspaceScreen
import com.example.screens.ToolsScreen
import com.example.storage.HistoryEntity
import com.example.ui.theme.VioletSecondary
import com.example.viewmodel.MainViewModel
import java.io.File

object Routes {
    const val HOME = "home"
    const val TOOLS = "tools"
    const val READER = "reader"
    const val HISTORY = "history"
    const val SETTINGS = "settings"
    const val TOOL_WORKSPACE = "tool_workspace/{toolId}"
    const val PDF_VIEWER_FILE = "pdf_viewer_file?path={path}&name={name}"
    const val AI_ASSISTANT = "ai_assistant?path={path}&name={name}"

    fun toolWorkspace(tool: PdfTool): String = "tool_workspace/${tool.id}"

    fun pdfViewerFile(filePath: String, displayName: String): String {
        return "pdf_viewer_file?path=${Uri.encode(filePath)}&name=${Uri.encode(displayName)}"
    }

    fun aiAssistant(filePath: String? = null, displayName: String? = null): String {
        return if (filePath.isNullOrBlank()) {
            "ai_assistant"
        } else {
            "ai_assistant?path=${Uri.encode(filePath)}&name=${Uri.encode(displayName.orEmpty())}"
        }
    }
}

private data class BottomNavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val bottomTabs = listOf(
    BottomNavTab(Routes.HOME, "Home", Icons.Rounded.Home, Icons.Outlined.Home, "nav_tab_home"),
    BottomNavTab(Routes.TOOLS, "Tools", Icons.Rounded.GridView, Icons.Outlined.GridView, "nav_tab_tools"),
    BottomNavTab(Routes.READER, "Reader", Icons.Rounded.MenuBook, Icons.Outlined.MenuBook, "nav_tab_reader"),
    BottomNavTab(Routes.HISTORY, "History", Icons.Rounded.History, Icons.Outlined.History, "nav_tab_history"),
    BottomNavTab(Routes.SETTINGS, "Settings", Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_tab_settings")
)

@Composable
fun PdfMasterApp(mainViewModel: MainViewModel) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by mainViewModel.userSettings.collectAsStateWithLifecycle()
    val recentHistory by mainViewModel.recentHistory.collectAsStateWithLifecycle()
    val allHistory by mainViewModel.allHistory.collectAsStateWithLifecycle()
    val favoriteToolIds by mainViewModel.favoriteToolIds.collectAsStateWithLifecycle()
    val searchQuery by mainViewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedCategory by mainViewModel.selectedCategory.collectAsStateWithLifecycle()
    val tempCacheSize by mainViewModel.tempCacheSizeBytes.collectAsStateWithLifecycle()
    val toastMessage by mainViewModel.toastMessage.collectAsStateWithLifecycle()
    val incomingPdfRequest by mainViewModel.incomingPdfRequest.collectAsStateWithLifecycle()

    LaunchedEffect(toastMessage) {
        toastMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            mainViewModel.consumeToast()
        }
    }

    LaunchedEffect(incomingPdfRequest) {
        incomingPdfRequest?.let { req ->
            navController.navigate(Routes.pdfViewerFile(req.localFilePath, req.displayName)) {
                popUpTo(Routes.HOME) { inclusive = false }
            }
            mainViewModel.consumeIncomingPdfRequest()
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val isTopLevelTab = currentRoute in bottomTabs.map { it.route }

    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun openHistoryEntry(entry: HistoryEntity) {
        val file = File(entry.localFilePath)
        if (!file.exists()) {
            Toast.makeText(context, "Local copy no longer exists.", Toast.LENGTH_SHORT).show()
            return
        }
        if (entry.mimeType.equals("application/pdf", ignoreCase = true) ||
            entry.fileName.endsWith(".pdf", ignoreCase = true)
        ) {
            navController.navigate(Routes.pdfViewerFile(file.absolutePath, entry.fileName))
        } else {
            val intent = mainViewModel.fileStorageManager.createOpenIntent(file, entry.mimeType)
            runCatching { context.startActivity(intent) }.onFailure {
                Toast.makeText(context, "No viewer app found for ${entry.fileName}.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun shareHistoryEntry(entry: HistoryEntity) {
        val file = File(entry.localFilePath)
        if (!file.exists()) {
            Toast.makeText(context, "Local copy no longer exists.", Toast.LENGTH_SHORT).show()
            return
        }
        val intent = mainViewModel.fileStorageManager.createShareIntent(file, entry.mimeType, entry.fileName)
        runCatching { context.startActivity(intent) }.onFailure {
            Toast.makeText(context, "Unable to open share sheet.", Toast.LENGTH_SHORT).show()
        }
    }

    LiquidGlassAmbientBackground(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = Color.Transparent,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    if (isTopLevelTab && !useNavRail) {
                        Column(modifier = Modifier.navigationBarsPadding()) {
                            AdBannerBar()
                            LiquidGlassBottomDock(
                                tabs = bottomTabs,
                                currentRoute = currentRoute,
                                onSelectTab = ::navigateToTab,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    } else if (isTopLevelTab && useNavRail) {
                        AdBannerBar(modifier = Modifier.navigationBarsPadding())
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (isTopLevelTab && useNavRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
                        ) {
                            bottomTabs.forEach { tab ->
                                val selected = currentRoute == tab.route
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateToTab(tab.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
                        }
                    }

                    NavHost(
                        navController = navController,
                        startDestination = Routes.HOME,
                        enterTransition = {
                            fadeIn(animationSpec = tween(220, easing = FastOutSlowInEasing)) +
                                scaleIn(
                                    initialScale = 0.985f,
                                    animationSpec = tween(220, easing = FastOutSlowInEasing)
                                )
                        },
                        exitTransition = {
                            fadeOut(animationSpec = tween(160, easing = FastOutSlowInEasing))
                        },
                        popEnterTransition = {
                            fadeIn(animationSpec = tween(200, easing = FastOutSlowInEasing)) +
                                scaleIn(
                                    initialScale = 0.99f,
                                    animationSpec = tween(200, easing = FastOutSlowInEasing)
                                )
                        },
                        popExitTransition = {
                            fadeOut(animationSpec = tween(150, easing = FastOutSlowInEasing))
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                    composable(Routes.HOME) {
                        HomeScreen(
                            searchQuery = searchQuery,
                            themePreference = settings.themePreference,
                            favoriteToolIds = favoriteToolIds,
                            recentFiles = recentHistory,
                            onSearchQueryChange = { mainViewModel.updateSearchQuery(it) },
                            onToggleTheme = { isDark -> mainViewModel.toggleDarkMode(isDark) },
                            onOpenSettings = { navigateToTab(Routes.SETTINGS) },
                            onOpenPdfViewer = { navigateToTab(Routes.READER) },
                            onOpenAiAssistant = { navController.navigate(Routes.aiAssistant()) },
                            onOpenAllTools = { navigateToTab(Routes.TOOLS) },
                            onOpenHistory = { navigateToTab(Routes.HISTORY) },
                            onSelectTool = { tool -> navController.navigate(Routes.toolWorkspace(tool)) },
                            onToggleFavorite = { mainViewModel.toggleFavorite(it) },
                            onOpenHistoryFile = ::openHistoryEntry,
                            onShareHistoryFile = ::shareHistoryEntry,
                            modifier = Modifier.statusBarsPadding()
                        )
                    }

                    composable(Routes.TOOLS) {
                        ToolsScreen(
                            searchQuery = searchQuery,
                            selectedCategory = selectedCategory,
                            favoriteToolIds = favoriteToolIds,
                            onSearchQueryChange = { mainViewModel.updateSearchQuery(it) },
                            onSelectCategory = { mainViewModel.selectCategory(it) },
                            onSelectTool = { tool -> navController.navigate(Routes.toolWorkspace(tool)) },
                            onOpenAiAssistant = { navController.navigate(Routes.aiAssistant()) },
                            onToggleFavorite = { mainViewModel.toggleFavorite(it) },
                            modifier = Modifier.statusBarsPadding()
                        )
                    }

                    composable(Routes.READER) {
                        PdfViewerScreen(
                            showBackButton = false,
                            onAskAiWithPdf = { path, name ->
                                navController.navigate(Routes.aiAssistant(path, name))
                            }
                        )
                    }

                    composable(Routes.HISTORY) {
                        HistoryScreen(
                            historyItems = allHistory,
                            onOpenFile = ::openHistoryEntry,
                            onShareFile = ::shareHistoryEntry,
                            onSaveToDownloads = { mainViewModel.saveHistoryEntryToDownloads(it) },
                            onDeleteItem = { mainViewModel.deleteHistoryEntry(it) },
                            onClearAll = { mainViewModel.clearAllHistory() },
                            onExploreTools = { navigateToTab(Routes.TOOLS) },
                            modifier = Modifier.statusBarsPadding()
                        )
                    }

                    composable(Routes.SETTINGS) {
                        SettingsScreen(
                            settings = settings,
                            tempCacheSizeBytes = tempCacheSize,
                            onRefreshCacheSize = { mainViewModel.refreshCacheSize() },
                            onSelectTheme = { mainViewModel.setThemePreference(it) },
                            onSelectDefaultCompression = { mainViewModel.setDefaultCompression(it) },
                            onToggleAutoClean = { mainViewModel.setAutoCleanCache(it) },
                            onCleanTempCache = { mainViewModel.cleanTempCache() },
                            onClearHistory = { mainViewModel.clearAllHistory() },
                            modifier = Modifier.statusBarsPadding()
                        )
                    }

                    composable(
                        route = Routes.TOOL_WORKSPACE,
                        arguments = listOf(navArgument("toolId") { type = NavType.StringType })
                    ) { backStackEntry ->
                        val toolId = backStackEntry.arguments?.getString("toolId")
                        val tool = PdfTool.fromId(toolId)
                        ToolWorkspaceScreen(
                            tool = tool,
                            isFavorite = tool.id in favoriteToolIds,
                            onToggleFavorite = { mainViewModel.toggleFavorite(tool.id) },
                            onOpenPdfInViewer = { path, name ->
                                navController.navigate(Routes.pdfViewerFile(path, name))
                            },
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }

                    composable(
                        route = Routes.PDF_VIEWER_FILE,
                        arguments = listOf(
                            navArgument("path") {
                                type = NavType.StringType
                                nullable = true
                                defaultValue = null
                            },
                            navArgument("name") {
                                type = NavType.StringType
                                nullable = true
                                defaultValue = null
                            }
                        )
                    ) { backStackEntry ->
                        val path = backStackEntry.arguments?.getString("path")
                        val name = backStackEntry.arguments?.getString("name")
                        PdfViewerScreen(
                            initialFilePath = path,
                            initialDisplayName = name,
                            showBackButton = true,
                            onNavigateBack = { navController.popBackStack() },
                            onAskAiWithPdf = { filePath, fileName ->
                                navController.navigate(Routes.aiAssistant(filePath, fileName))
                            }
                        )
                    }

                    composable(
                        route = Routes.AI_ASSISTANT,
                        arguments = listOf(
                            navArgument("path") {
                                type = NavType.StringType
                                nullable = true
                                defaultValue = null
                            },
                            navArgument("name") {
                                type = NavType.StringType
                                nullable = true
                                defaultValue = null
                            }
                        )
                    ) { backStackEntry ->
                        val path = backStackEntry.arguments?.getString("path")
                        val name = backStackEntry.arguments?.getString("name")
                        AiPdfAssistantScreen(
                            initialFilePath = path,
                            initialDisplayName = name,
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiquidGlassBottomDock(
    tabs: List<BottomNavTab>,
    currentRoute: String?,
    onSelectTab: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.35f
    val dockShape = RoundedCornerShape(26.dp)
    val baseFill = MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.78f else 0.84f)
    val specularBrush = Brush.linearGradient(
        colors = if (isDark) {
            listOf(
                Color.White.copy(alpha = 0.14f),
                baseFill,
                VioletSecondary.copy(alpha = 0.10f)
            )
        } else {
            listOf(
                Color.White.copy(alpha = 0.94f),
                baseFill,
                MaterialTheme.colorScheme.primary.copy(alpha = 0.06f)
            )
        }
    )
    val rimBrush = Brush.linearGradient(
        colors = if (isDark) {
            listOf(
                Color.White.copy(alpha = 0.34f),
                MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                Color.White.copy(alpha = 0.12f)
            )
        } else {
            listOf(
                Color.White,
                MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                Color.White.copy(alpha = 0.65f)
            )
        }
    )

    Row(
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(dockShape)
            .background(baseFill)
            .background(specularBrush)
            .border(BorderStroke(1.2.dp, rimBrush), dockShape)
            .padding(horizontal = 6.dp, vertical = 6.dp)
    ) {
        tabs.forEach { tab ->
            val selected = currentRoute == tab.route
            val iconScale by animateFloatAsState(
                targetValue = if (selected) 1.12f else 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                ),
                label = "dock_icon_scale_${tab.route}"
            )
            val pillAlpha by animateFloatAsState(
                targetValue = if (selected) 1f else 0f,
                animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                label = "dock_pill_alpha_${tab.route}"
            )
            val interactionSource = remember { MutableInteractionSource() }
            val itemShape = RoundedCornerShape(18.dp)

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .clip(itemShape)
                    .background(
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.18f * pillAlpha),
                                VioletSecondary.copy(alpha = 0.14f * pillAlpha)
                            )
                        )
                    )
                    .border(
                        width = if (selected) 1.dp else 0.dp,
                        color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.28f) else Color.Transparent,
                        shape = itemShape
                    )
                    .clickable(
                        interactionSource = interactionSource,
                        indication = ripple(bounded = true),
                        onClick = { onSelectTab(tab.route) }
                    )
                    .padding(vertical = 6.dp, horizontal = 4.dp)
                    .testTag(tab.testTag)
            ) {
                Icon(
                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                    contentDescription = tab.label,
                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(22.dp)
                        .graphicsLayer {
                            scaleX = iconScale
                            scaleY = iconScale
                        }
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = tab.label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

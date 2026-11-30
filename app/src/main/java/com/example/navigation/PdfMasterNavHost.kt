package com.example.navigation

import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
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
import com.example.model.PdfTool
import com.example.screens.AiPdfAssistantScreen
import com.example.screens.HistoryScreen
import com.example.screens.HomeScreen
import com.example.screens.PdfViewerScreen
import com.example.screens.SettingsScreen
import com.example.screens.ToolWorkspaceScreen
import com.example.screens.ToolsScreen
import com.example.storage.HistoryEntity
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

    LaunchedEffect(toastMessage) {
        toastMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            mainViewModel.consumeToast()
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

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (isTopLevelTab && !useNavRail) {
                    Column {
                        AdBannerBar()
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 2.dp
                        ) {
                            bottomTabs.forEach { tab ->
                                val selected = currentRoute == tab.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateToTab(tab.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = tab.label,
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                    ),
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
                        }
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
                        containerColor = MaterialTheme.colorScheme.surface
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

package com.gbz.pocketscan.ui.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.gbz.pocketscan.ui.screens.cutout.SubjectCutoutScreen
import com.gbz.pocketscan.ui.screens.home.HomeScreen
import com.gbz.pocketscan.ui.screens.idcard.IdCardMergeScreen
import com.gbz.pocketscan.ui.screens.ocr.OcrTextScreen
import com.gbz.pocketscan.ui.screens.settings.SettingsScreen
import com.gbz.pocketscan.ui.screens.tools.ToolsScreen
import com.gbz.pocketscan.ui.screens.vault.VaultScreen
import com.gbz.pocketscan.ui.screens.viewer.DocumentViewerScreen

object Routes {
    const val HOME = "home"
    const val TOOLS = "tools"
    const val VAULT = "vault"
    const val SETTINGS = "settings"
    const val ID_CARD = "idcard"
    const val CUTOUT = "cutout"
    const val DOC_ID = "docId"
    const val VIEWER = "viewer/{$DOC_ID}"
    const val OCR = "ocr/{$DOC_ID}"
    fun viewer(id: Long) = "viewer/$id"
    fun ocr(id: Long) = "ocr/$id"
}

private data class TopLevel(val route: String, val label: String, val selected: ImageVector, val unselected: ImageVector)

private val topLevel = listOf(
    TopLevel(Routes.HOME, "Documents", Icons.Filled.Description, Icons.Outlined.Description),
    TopLevel(Routes.TOOLS, "Tools", Icons.Filled.Build, Icons.Outlined.Build),
    TopLevel(Routes.VAULT, "Vault", Icons.Filled.Lock, Icons.Outlined.Lock),
    TopLevel(Routes.SETTINGS, "Settings", Icons.Filled.Settings, Icons.Outlined.Settings)
)

/** Navigates only while the current destination is resumed, so double taps cannot stack screens. */
private fun NavController.safeNavigate(route: String, builder: androidx.navigation.NavOptionsBuilder.() -> Unit = {}) {
    if (currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED) navigate(route, builder)
}

private fun NavController.safeBack() {
    if (currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED) popBackStack()
}

@Composable
fun AppNavGraph() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination
    val showBar = topLevel.any { item -> destination?.hierarchy?.any { it.route == item.route } == true }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            if (showBar) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    topLevel.forEach { item ->
                        val selected = destination?.hierarchy?.any { it.route == item.route } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(item.route) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(if (selected) item.selected else item.unselected, item.label) },
                            label = { Text(item.label) },
                            colors = NavigationBarItemDefaults.colors(
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
            modifier = Modifier.fillMaxSize().padding(innerPadding).consumeWindowInsets(innerPadding),
            enterTransition = { fadeIn(tween(220)) + scaleIn(tween(220), initialScale = 0.97f) },
            exitTransition = { fadeOut(tween(120)) },
            popEnterTransition = { fadeIn(tween(220)) },
            popExitTransition = { fadeOut(tween(150)) }
        ) {
            composable(Routes.HOME) {
                HomeScreen(
                    onOpenDocument = { navController.safeNavigate(Routes.viewer(it)) },
                    onOpenIdCard = { navController.safeNavigate(Routes.ID_CARD) },
                    onOpenCutout = { navController.safeNavigate(Routes.CUTOUT) }
                )
            }
            composable(Routes.TOOLS) {
                ToolsScreen(
                    onOpenDocument = { navController.safeNavigate(Routes.viewer(it)) },
                    onOpenIdCard = { navController.safeNavigate(Routes.ID_CARD) },
                    onOpenCutout = { navController.safeNavigate(Routes.CUTOUT) }
                )
            }
            composable(Routes.VAULT) {
                VaultScreen(
                    onOpenDocument = { navController.safeNavigate(Routes.viewer(it)) },
                    onOpenOcr = { navController.safeNavigate(Routes.ocr(it)) }
                )
            }
            composable(Routes.SETTINGS) { SettingsScreen() }
            composable(Routes.ID_CARD) {
                IdCardMergeScreen(
                    onBack = { navController.safeBack() },
                    onOpenDocument = { id ->
                        navController.navigate(Routes.viewer(id)) { popUpTo(Routes.ID_CARD) { inclusive = true } }
                    }
                )
            }
            composable(Routes.CUTOUT) { SubjectCutoutScreen(onBack = { navController.safeBack() }) }
            composable(
                Routes.VIEWER,
                arguments = listOf(navArgument(Routes.DOC_ID) { type = NavType.LongType })
            ) { entry ->
                val id = entry.arguments?.getLong(Routes.DOC_ID) ?: return@composable
                DocumentViewerScreen(
                    docId = id,
                    onBack = { navController.safeBack() },
                    onOpenOcr = { navController.safeNavigate(Routes.ocr(it)) }
                )
            }
            composable(
                Routes.OCR,
                arguments = listOf(navArgument(Routes.DOC_ID) { type = NavType.LongType })
            ) { entry ->
                val id = entry.arguments?.getLong(Routes.DOC_ID) ?: return@composable
                OcrTextScreen(docId = id, onBack = { navController.safeBack() })
            }
        }
    }
}

package mx.ipn.upiicsa.recetafacil.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.FamilyRestroom
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import mx.ipn.upiicsa.recetafacil.ui.caregiver.CaregiverScreen
import mx.ipn.upiicsa.recetafacil.ui.history.DetailScreen
import mx.ipn.upiicsa.recetafacil.ui.history.HistoryScreen
import mx.ipn.upiicsa.recetafacil.ui.scan.ScanScreen
import mx.ipn.upiicsa.recetafacil.ui.settings.SettingsScreen
import mx.ipn.upiicsa.recetafacil.ui.today.TodayScreen

object Routes {
    const val TODAY = "today"
    const val HISTORY = "history"
    const val CAREGIVER = "caregiver"
    const val SETTINGS = "settings"
    const val SCAN = "scan"
    const val DETAIL = "detail/{id}"
    fun detail(id: String) = "detail/$id"
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab(Routes.TODAY, "Hoy", Icons.Default.Today),
    Tab(Routes.HISTORY, "Recetas", Icons.AutoMirrored.Filled.ListAlt),
    Tab(Routes.CAREGIVER, "Cuidador", Icons.Default.FamilyRestroom),
    Tab(Routes.SETTINGS, "Ajustes", Icons.Default.Settings),
)

/**
 * Mapa de navegación (sesión iniciada):
 *  Hoy ─┬─ Escanear ─> Revisión ─> (guardar) ─> Detalle de receta
 *       Recetas ─> Detalle de receta
 *       Cuidador
 *       Ajustes
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainNavHost() {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val isTab = tabs.any { it.route == route }

    Scaffold(
        topBar = {
            if (!isTab) {
                TopAppBar(
                    title = { Text(if (route == Routes.SCAN) "Escanear receta" else "Detalle de receta") },
                    navigationIcon = {
                        IconButton(onClick = { nav.popBackStack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Regresar")
                        }
                    },
                )
            }
        },
        bottomBar = {
            if (isTab) {
                NavigationBar {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = route == tab.route,
                            onClick = {
                                nav.navigate(tab.route) {
                                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = null) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            if (route == Routes.TODAY || route == Routes.HISTORY) {
                ExtendedFloatingActionButton(
                    onClick = { nav.navigate(Routes.SCAN) },
                    icon = { Icon(Icons.Default.CameraAlt, contentDescription = null) },
                    text = { Text("Escanear receta") },
                )
            }
        },
    ) { padding ->
        NavHost(nav, startDestination = Routes.TODAY) {
            composable(Routes.TODAY) { TodayScreen(padding) }
            composable(Routes.HISTORY) { HistoryScreen(padding, onOpen = { nav.navigate(Routes.detail(it)) }) }
            composable(Routes.CAREGIVER) { CaregiverScreen(padding) }
            composable(Routes.SETTINGS) { SettingsScreen(padding) }
            composable(Routes.SCAN) {
                ScanScreen(padding, onSaved = { id ->
                    nav.navigate(Routes.detail(id)) { popUpTo(Routes.SCAN) { inclusive = true } }
                })
            }
            composable(
                Routes.DETAIL,
                arguments = listOf(navArgument("id") { type = NavType.StringType }),
            ) { DetailScreen(padding) }
        }
    }
}

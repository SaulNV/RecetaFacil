package mx.ipn.upiicsa.recetafacil

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import mx.ipn.upiicsa.recetafacil.data.prefs.UserSettings
import mx.ipn.upiicsa.recetafacil.ui.auth.LoginScreen
import mx.ipn.upiicsa.recetafacil.ui.components.LocalReadAloud
import mx.ipn.upiicsa.recetafacil.ui.navigation.MainNavHost
import mx.ipn.upiicsa.recetafacil.ui.theme.RecetaFacilTheme

/**
 * Única Activity (single-activity + Compose). No guarda estado propio: todo vive
 * en ViewModels y Room, por eso rotar o minimizar no pierde datos.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as RecetaFacilApp).container

        setContent {
            val settings by container.settings.settings.collectAsStateWithLifecycle(UserSettings())
            val user by container.authRepository.authState
                .collectAsStateWithLifecycle(container.firebase.currentUser)

            RecetaFacilTheme(largeText = settings.largeText, highContrast = settings.highContrast) {
                CompositionLocalProvider(LocalReadAloud provides settings.readAloud) {
                    if (user == null) LoginScreen() else MainNavHost()
                }
            }
        }
    }
}

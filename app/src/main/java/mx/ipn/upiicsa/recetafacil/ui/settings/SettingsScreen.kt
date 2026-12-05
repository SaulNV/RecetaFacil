package mx.ipn.upiicsa.recetafacil.ui.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import mx.ipn.upiicsa.recetafacil.BuildConfig
import mx.ipn.upiicsa.recetafacil.data.prefs.SettingsDataStore
import mx.ipn.upiicsa.recetafacil.data.prefs.UserSettings
import mx.ipn.upiicsa.recetafacil.data.repository.AuthRepository
import mx.ipn.upiicsa.recetafacil.data.sync.SyncScheduler
import mx.ipn.upiicsa.recetafacil.notifications.ReminderScheduler
import mx.ipn.upiicsa.recetafacil.ui.AppViewModelProvider

class SettingsViewModel(
    private val store: SettingsDataStore,
    private val auth: AuthRepository,
    private val reminders: ReminderScheduler,
    val pendingSync: StateFlow<Int>,
    private val sync: SyncScheduler,
) : ViewModel() {
    val settings: StateFlow<UserSettings> = store.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserSettings())

    val account: String get() = auth.displayName

    fun canScheduleExact() = reminders.canScheduleExact()

    fun setLargeText(v: Boolean) { viewModelScope.launch { store.setLargeText(v) } }
    fun setHighContrast(v: Boolean) { viewModelScope.launch { store.setHighContrast(v) } }
    fun setReadAloud(v: Boolean) { viewModelScope.launch { store.setReadAloud(v) } }
    fun setDemoMode(v: Boolean) { viewModelScope.launch { store.setDemoMode(v) } }
    fun syncNow() = sync.requestSync()
    fun signOut() { viewModelScope.launch { auth.signOut() } }
}

@Composable
fun SettingsScreen(
    contentPadding: PaddingValues,
    vm: SettingsViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val pending by vm.pendingSync.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var confirmSignOut by rememberSaveable { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().padding(contentPadding).verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Ajustes", style = MaterialTheme.typography.headlineSmall)

        Text("Accesibilidad", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
        SwitchRow("Letra grande", s.largeText, vm::setLargeText)
        SwitchRow("Alto contraste", s.highContrast, vm::setHighContrast)
        SwitchRow("Lectura en voz alta", s.readAloud, vm::setReadAloud)
        HorizontalDivider()

        Text("Recordatorios", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !vm.canScheduleExact()) {
            Text(
                "Las alarmas exactas están desactivadas: los avisos pueden llegar unos minutos tarde.",
                style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedButton(onClick = {
                context.startActivity(
                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
                )
            }) { Text("Permitir alarmas exactas") }
        } else {
            Text("Alarmas exactas activas.", style = MaterialTheme.typography.bodyMedium)
        }
        SwitchRow("Modo demostración (tiempos cortos)", s.demoMode, vm::setDemoMode)
        HorizontalDivider()

        Text("Sincronización", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
        Text(
            if (pending == 0) "Todo está guardado en la nube."
            else "$pending cambios esperan conexión para subir a la nube.",
            style = MaterialTheme.typography.bodyMedium,
        )
        OutlinedButton(onClick = vm::syncNow) { Text("Sincronizar ahora") }
        HorizontalDivider()

        Text("Cuenta", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
        Text(vm.account, style = MaterialTheme.typography.bodyLarge)
        OutlinedButton(onClick = { confirmSignOut = true }) { Text("Cerrar sesión") }
        Text("Versión ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodySmall)
    }

    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text("¿Cerrar sesión?") },
            text = {
                Text(
                    if (pending > 0) "Tienes $pending cambios que aún no se suben a la nube. Si cierras sesión ahora se perderán. Conéctate a internet y espera a que se sincronicen."
                    else "Se borrarán los datos de este teléfono y se cancelarán los recordatorios. Tu información sigue segura en la nube."
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmSignOut = false; vm.signOut() }) {
                    Text(if (pending > 0) "Cerrar de todos modos" else "Cerrar sesión")
                }
            },
            dismissButton = { TextButton(onClick = { confirmSignOut = false }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null)
    }
}

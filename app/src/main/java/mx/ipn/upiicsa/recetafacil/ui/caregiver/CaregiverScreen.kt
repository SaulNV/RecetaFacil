package mx.ipn.upiicsa.recetafacil.ui.caregiver

import android.app.Application
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import mx.ipn.upiicsa.recetafacil.data.prefs.SettingsDataStore
import mx.ipn.upiicsa.recetafacil.data.prefs.UserSettings
import mx.ipn.upiicsa.recetafacil.data.remote.CaregiverAlert
import mx.ipn.upiicsa.recetafacil.data.repository.AuthRepository
import mx.ipn.upiicsa.recetafacil.data.repository.CaregiverRepository
import mx.ipn.upiicsa.recetafacil.notifications.CaregiverAlertWorker
import mx.ipn.upiicsa.recetafacil.ui.AppViewModelProvider
import mx.ipn.upiicsa.recetafacil.ui.components.OfflineBanner
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalCoroutinesApi::class)
class CaregiverViewModel(
    private val app: Application,
    private val repo: CaregiverRepository,
    private val auth: AuthRepository,
    settingsStore: SettingsDataStore,
    val isOnline: StateFlow<Boolean>,
) : ViewModel() {

    val settings: StateFlow<UserSettings> = settingsStore.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserSettings())

    /** Escucha en tiempo real (snapshot listener) mientras la pantalla está visible. */
    val alerts: StateFlow<List<CaregiverAlert>> = settingsStore.settings
        .map { it.caregiverOfUid }
        .distinctUntilChanged()
        .flatMapLatest { uid -> if (uid == null) flowOf(emptyList()) else repo.observeAlerts(uid) }
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    var codeInput by mutableStateOf("")
        private set
    var message by mutableStateOf<String?>(null)
        private set
    var busy by mutableStateOf(false)
        private set

    fun onCodeChange(v: String) {
        codeInput = v.uppercase().take(6); message = null
    }

    fun generateCode() = launchBusy {
        val uid = auth.currentUid ?: return@launchBusy
        repo.getOrCreateLinkCode(uid, auth.displayName)
            .onFailure { message = "No se pudo generar el código. Revisa tu conexión." }
    }

    fun link() = launchBusy {
        val uid = auth.currentUid ?: return@launchBusy
        if (codeInput.length != 6) {
            message = "El código tiene 6 caracteres"; return@launchBusy
        }
        repo.linkWithCode(codeInput, uid, auth.displayName)
            .onSuccess { name ->
                message = "Ahora cuidas a $name"
                codeInput = ""
                CaregiverAlertWorker.schedule(app)
            }
            .onFailure { e -> message = e.message ?: "No se pudo vincular" }
    }

    fun unlink() = launchBusy {
        repo.unlink()
        CaregiverAlertWorker.cancel(app)
    }

    private fun launchBusy(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try { block() } finally { busy = false }
        }
    }
}

private val fmt = DateTimeFormatter.ofPattern("dd/MM HH:mm")
private fun Long.fmt() = fmt.format(Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()))

@Composable
fun CaregiverScreen(
    contentPadding: PaddingValues,
    vm: CaregiverViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val alerts by vm.alerts.collectAsStateWithLifecycle()
    val online by vm.isOnline.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize().padding(contentPadding)) {
        OfflineBanner(online)
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { Text("Modo cuidador", style = MaterialTheme.typography.headlineSmall) }

            // --- Soy paciente: compartir código ---
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Que un familiar me cuide", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Comparte este código. Si no confirmas una toma, tu familiar recibirá un aviso.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        val code = settings.linkCode
                        if (code != null) {
                            Text(
                                code,
                                style = MaterialTheme.typography.displaySmall,
                                fontFamily = FontFamily.Monospace,
                            )
                        }
                        Button(onClick = vm::generateCode, enabled = online && !vm.busy) {
                            Text(if (code == null) "Generar código" else "Volver a publicar código")
                        }
                    }
                }
            }

            // --- Soy cuidador ---
            item {
                Card(
                    Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Cuidar a alguien", style = MaterialTheme.typography.titleMedium)
                        if (settings.caregiverOfUid == null) {
                            OutlinedTextField(
                                value = vm.codeInput,
                                onValueChange = vm::onCodeChange,
                                label = { Text("Código de 6 caracteres") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Button(onClick = vm::link, enabled = online && !vm.busy) { Text("Vincular") }
                        } else {
                            Text("Cuidas a ${settings.caregiverOfName}", style = MaterialTheme.typography.bodyLarge)
                            OutlinedButton(onClick = vm::unlink, enabled = !vm.busy) { Text("Dejar de cuidar") }
                        }
                        vm.message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                    }
                }
            }

            if (settings.caregiverOfUid != null) {
                item { Text("Avisos recientes", style = MaterialTheme.typography.titleMedium) }
                if (alerts.isEmpty()) {
                    item { Text("Sin tomas omitidas. Todo en orden.", style = MaterialTheme.typography.bodyLarge) }
                }
                items(alerts, key = { it.id }) { a ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text("${a.medicationName} — no confirmado", style = MaterialTheme.typography.titleSmall)
                        Text("Programado para ${a.scheduledAt.fmt()}", style = MaterialTheme.typography.bodyMedium)
                        HorizontalDivider(Modifier.padding(top = 8.dp))
                    }
                }
            }
        }
    }
}

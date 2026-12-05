package mx.ipn.upiicsa.recetafacil.ui.today

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import mx.ipn.upiicsa.recetafacil.data.local.DoseItem
import mx.ipn.upiicsa.recetafacil.data.local.DoseStatus
import mx.ipn.upiicsa.recetafacil.data.repository.AuthRepository
import mx.ipn.upiicsa.recetafacil.data.repository.DoseRepository
import mx.ipn.upiicsa.recetafacil.data.repository.PrescriptionRepository
import mx.ipn.upiicsa.recetafacil.ui.AppViewModelProvider
import mx.ipn.upiicsa.recetafacil.ui.components.LocalReadAloud
import mx.ipn.upiicsa.recetafacil.ui.components.OfflineBanner
import mx.ipn.upiicsa.recetafacil.ui.components.PendingSummary
import mx.ipn.upiicsa.recetafacil.ui.components.SyncBadge
import mx.ipn.upiicsa.recetafacil.ui.components.rememberTts
import mx.ipn.upiicsa.recetafacil.ui.theme.PendingOrange
import mx.ipn.upiicsa.recetafacil.ui.theme.SyncedGreen
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class TodayUiState(
    val doses: List<DoseItem> = emptyList(),
    val isOnline: Boolean = true,
    val pendingSync: Int = 0,
)

class TodayViewModel(
    private val doses: DoseRepository,
    private val prescriptions: PrescriptionRepository,
    private val auth: AuthRepository,
    isOnline: StateFlow<Boolean>,
    pendingSync: StateFlow<Int>,
) : ViewModel() {

    val userName: String get() = auth.displayName

    val state: StateFlow<TodayUiState> = combine(
        doses.observeDay(LocalDate.now()), isOnline, pendingSync
    ) { list, online, pending -> TodayUiState(list, online, pending) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayUiState())

    init {
        // Primer inicio en un teléfono nuevo: trae el historial de la nube.
        auth.currentUid?.let { uid -> viewModelScope.launch { prescriptions.restoreFromCloudIfEmpty(uid) } }
    }

    fun markTaken(id: String) { viewModelScope.launch { doses.markTaken(id) } }
    fun markSkipped(id: String) { viewModelScope.launch { doses.markSkipped(id) } }
}

private val timeFmt = DateTimeFormatter.ofPattern("HH:mm")
private val dateFmt = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", Locale("es", "MX"))

@Composable
fun TodayScreen(
    contentPadding: PaddingValues,
    vm: TodayViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val tts = rememberTts()

    Column(Modifier.fillMaxSize().padding(contentPadding)) {
        OfflineBanner(state.isOnline)
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text("Hola, ${vm.userName}", style = MaterialTheme.typography.headlineSmall)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        LocalDate.now().format(dateFmt).replaceFirstChar { it.uppercase() },
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    PendingSummary(state.pendingSync)
                }
            }
            item { NotificationPermissionCard() }
            if (state.doses.isEmpty()) {
                item {
                    Text(
                        "No tienes tomas programadas hoy. Usa \"Escanear receta\" para agregar un tratamiento.",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(top = 24.dp),
                    )
                }
            }
            items(state.doses, key = { it.id }) { dose ->
                DoseCard(
                    dose = dose,
                    onTaken = { vm.markTaken(dose.id) },
                    onSkip = { vm.markSkipped(dose.id) },
                    onSpeak = {
                        tts.speak(
                            "${dose.medicationName} ${dose.strength.orEmpty()}. " +
                                "${dose.doseText.orEmpty()}. ${dose.instructions}"
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun DoseCard(dose: DoseItem, onTaken: () -> Unit, onSkip: () -> Unit, onSpeak: () -> Unit) {
    val time = timeFmt.format(Instant.ofEpochMilli(dose.scheduledAt).atZone(ZoneId.systemDefault()))
    val (statusText, statusColor) = when (dose.status) {
        DoseStatus.PENDING -> "Pendiente" to MaterialTheme.colorScheme.onSurfaceVariant
        DoseStatus.TAKEN -> "Tomado" to SyncedGreen
        DoseStatus.SKIPPED -> "Omitido" to MaterialTheme.colorScheme.onSurfaceVariant
        DoseStatus.MISSED -> "No confirmado" to PendingOrange
    }
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (dose.status == DoseStatus.PENDING) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceContainerHigh
        ),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(time, style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        listOfNotNull(dose.medicationName, dose.strength).joinToString(" "),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    dose.doseText?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
                }
                if (LocalReadAloud.current) {
                    IconButton(onClick = onSpeak) {
                        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Leer en voz alta")
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    statusText, color = statusColor, style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.semantics { contentDescription = "Estado: $statusText" },
                )
                Spacer(Modifier.weight(1f))
                SyncBadge(dose.syncState)
            }
            if (dose.status == DoseStatus.PENDING) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onTaken, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Check, contentDescription = null)
                        Spacer(Modifier.width(4.dp)); Text("Tomado")
                    }
                    OutlinedButton(onClick = onSkip, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Close, contentDescription = null)
                        Spacer(Modifier.width(4.dp)); Text("Omitir")
                    }
                }
            }
        }
    }
}

/** Android 13+: el permiso de notificaciones se pide en tiempo de ejecución. */
@Composable
private fun NotificationPermissionCard() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    if (granted) return
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.NotificationsActive, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Activa las notificaciones", style = MaterialTheme.typography.titleMedium)
            }
            Text(
                "Sin este permiso no podremos avisarte cuando sea hora de tu medicamento.",
                style = MaterialTheme.typography.bodyMedium,
            )
            AssistChip(
                onClick = { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                label = { Text("Permitir notificaciones") },
            )
        }
    }
}

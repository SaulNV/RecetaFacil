package mx.ipn.upiicsa.recetafacil.ui.history

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.stateIn
import mx.ipn.upiicsa.recetafacil.data.local.MedicationEntity
import mx.ipn.upiicsa.recetafacil.data.local.PrescriptionEntity
import mx.ipn.upiicsa.recetafacil.data.local.PrescriptionSummary
import mx.ipn.upiicsa.recetafacil.data.repository.AuthRepository
import mx.ipn.upiicsa.recetafacil.data.repository.PrescriptionRepository
import mx.ipn.upiicsa.recetafacil.domain.AdherenceCalculator
import mx.ipn.upiicsa.recetafacil.ui.AppViewModelProvider
import mx.ipn.upiicsa.recetafacil.ui.components.LocalReadAloud
import mx.ipn.upiicsa.recetafacil.ui.components.SyncBadge
import mx.ipn.upiicsa.recetafacil.ui.components.rememberTts
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dateFmt = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale("es", "MX"))
private fun Long.formatDate() = dateFmt.format(Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()))

/** Foto local si existe; si no (otro teléfono), la URL de Cloud Storage con caché de Coil. */
private fun photoModel(local: String?, remote: String?): Any? =
    local?.let { File(it) }?.takeIf { it.exists() } ?: remote

// ------------------------- Historial -------------------------
class HistoryViewModel(repo: PrescriptionRepository, auth: AuthRepository) : ViewModel() {
    val items: StateFlow<List<PrescriptionSummary>> =
        (auth.currentUid?.let { repo.observeHistory(it) } ?: emptyFlow())
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}

@Composable
fun HistoryScreen(
    contentPadding: PaddingValues,
    onOpen: (String) -> Unit,
    vm: HistoryViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val items by vm.items.collectAsStateWithLifecycle()
    LazyColumn(
        Modifier.fillMaxSize().padding(contentPadding),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Text("Mis recetas", style = MaterialTheme.typography.headlineSmall) }
        if (items.isEmpty()) {
            item { Text("Aún no hay recetas guardadas.", style = MaterialTheme.typography.bodyLarge) }
        }
        items(items, key = { it.id }) { p ->
            Card(Modifier.fillMaxWidth().clickable { onOpen(p.id) }) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    AsyncImage(
                        model = photoModel(p.localPhotoPath, p.remotePhotoUrl),
                        contentDescription = "Foto de la receta",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(72.dp).clip(RoundedCornerShape(8.dp)),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(p.medicationNames ?: "Sin medicamentos", style = MaterialTheme.typography.titleMedium)
                        Text(p.createdAt.formatDate(), style = MaterialTheme.typography.bodyMedium)
                        val adherence = AdherenceCalculator.percent(p.taken, p.skipped, p.missed)
                        Text(
                            adherence?.let { "Cumplimiento: $it %" } ?: "Sin tomas vencidas aún",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        SyncBadge(p.syncState)
                    }
                }
            }
        }
    }
}

// ------------------------- Detalle -------------------------
class DetailViewModel(handle: SavedStateHandle, repo: PrescriptionRepository) : ViewModel() {
    private val id: String = checkNotNull(handle["id"])
    val prescription: StateFlow<PrescriptionEntity?> = repo.observePrescription(id)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val medications: StateFlow<List<MedicationEntity>> = repo.observeMedications(id)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}

@Composable
fun DetailScreen(
    contentPadding: PaddingValues,
    vm: DetailViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val prescription by vm.prescription.collectAsStateWithLifecycle()
    val medications by vm.medications.collectAsStateWithLifecycle()
    val tts = rememberTts()
    val p = prescription ?: return

    LazyColumn(
        Modifier.fillMaxSize().padding(contentPadding),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("Receta del ${p.createdAt.formatDate()}", style = MaterialTheme.typography.headlineSmall)
            SyncBadge(p.syncState)
        }
        item {
            AsyncImage(
                model = photoModel(p.localPhotoPath, p.remotePhotoUrl),
                contentDescription = "Foto original de la receta",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth().height(320.dp),
            )
        }
        items(medications, key = { it.id }) { m ->
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(listOfNotNull(m.name, m.strength).joinToString(" "), style = MaterialTheme.typography.titleLarge)
                        Text(
                            "${m.doseText ?: "Dosis indicada"} cada ${m.everyHours} h por ${m.durationDays} días",
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text("Termina: ${m.endAt.formatDate()}", style = MaterialTheme.typography.bodyMedium)
                        if (m.instructions.isNotBlank()) Text(m.instructions, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (LocalReadAloud.current) IconButton(onClick = {
                        tts.speak(
                            "${m.name} ${m.strength.orEmpty()}. ${m.doseText.orEmpty()} " +
                                "cada ${m.everyHours} horas, durante ${m.durationDays} días. ${m.instructions}"
                        )
                    }) {
                        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Leer indicaciones de ${m.name}")
                    }
                }
            }
        }
    }
}

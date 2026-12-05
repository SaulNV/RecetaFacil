package mx.ipn.upiicsa.recetafacil.ui.components

import android.content.Context
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import mx.ipn.upiicsa.recetafacil.data.local.SyncState
import mx.ipn.upiicsa.recetafacil.ui.theme.PendingOrange
import mx.ipn.upiicsa.recetafacil.ui.theme.SyncedGreen
import java.util.Locale

/** Banner visible cuando no hay internet: la app sigue funcionando con Room. */
@Composable
fun OfflineBanner(isOnline: Boolean, modifier: Modifier = Modifier) {
    if (isOnline) return
    Row(
        modifier
            .fillMaxWidth()
            .background(PendingOrange)
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.CloudOff, contentDescription = null, tint = Color.White)
        Spacer(Modifier.width(8.dp))
        Text(
            "Sin conexión. Tus cambios se guardan en el teléfono y se sincronizarán después.",
            color = Color.White,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

/** Indicador naranja (pendiente) / verde (sincronizado). */
@Composable
fun SyncBadge(state: SyncState, modifier: Modifier = Modifier) {
    val (color, icon, label) = when (state) {
        SyncState.PENDING -> Triple(PendingOrange, Icons.Default.CloudUpload, "Pendiente")
        SyncState.SYNCED -> Triple(SyncedGreen, Icons.Default.CloudDone, "Sincronizado")
    }
    Row(
        modifier
            .background(color.copy(alpha = 0.12f), RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
        Text(label, color = color, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
fun PendingSummary(pending: Int, modifier: Modifier = Modifier) {
    SyncBadge(if (pending > 0) SyncState.PENDING else SyncState.SYNCED, modifier)
}

/** Preferencia "Lectura en voz alta"; la provee MainActivity desde DataStore. */
val LocalReadAloud = staticCompositionLocalOf { true }

/** Lectura en voz alta (accesibilidad). Se libera al salir de la pantalla. */
class TtsHelper(context: Context) {
    private var ready = false
    private lateinit var tts: TextToSpeech

    init {
        // El callback llega de forma asíncrona, cuando tts ya está asignado.
        tts = TextToSpeech(context.applicationContext) { status ->
            ready = status == TextToSpeech.SUCCESS
            if (ready) tts.language = Locale("es", "MX")
        }
    }

    fun speak(text: String) {
        if (ready) tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "recetafacil")
    }

    fun shutdown() = tts.shutdown()
}

@Composable
fun rememberTts(): TtsHelper {
    val context = LocalContext.current
    val tts = remember { TtsHelper(context) }
    DisposableEffect(Unit) { onDispose { tts.shutdown() } }
    return tts
}

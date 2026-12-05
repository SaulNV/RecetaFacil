package mx.ipn.upiicsa.recetafacil.notifications

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import mx.ipn.upiicsa.recetafacil.RecetaFacilApp
import mx.ipn.upiicsa.recetafacil.data.local.DoseStatus

/** Ejecuta trabajo suspendido fuera del hilo principal sin que el sistema mate el receiver. */
private fun BroadcastReceiver.launchAsync(block: suspend () -> Unit) {
    val pending = goAsync()
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
        try {
            block()
        } catch (e: Exception) {
            Log.e("Receivers", "Error en receiver", e)
        } finally {
            pending.finish()
        }
    }
}

/** Se dispara a la hora de la toma (AlarmManager). */
class DoseAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val doseId = intent.getStringExtra(ReminderScheduler.EXTRA_DOSE_ID) ?: return
        val container = (context.applicationContext as RecetaFacilApp).container
        launchAsync {
            val dose = container.doseRepository.getItem(doseId) ?: return@launchAsync
            if (dose.status != DoseStatus.PENDING) return@launchAsync
            container.notifications.showDoseReminder(dose)
            val settings = container.settings.current()
            MissedDoseWorker.enqueue(context, doseId, settings.missedAfterMinutes)
            Log.d("DoseAlarm", "Recordatorio mostrado: ${dose.medicationName}")
        }
    }

    companion object {
        const val ACTION_DOSE_DUE = "mx.ipn.upiicsa.recetafacil.DOSE_DUE"
    }
}

/** Botones "Tomado / Posponer / Omitir" de la notificación. */
class DoseActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val doseId = intent.getStringExtra(ReminderScheduler.EXTRA_DOSE_ID) ?: return
        val container = (context.applicationContext as RecetaFacilApp).container
        container.notifications.cancelDose(doseId)
        launchAsync {
            val repo = container.doseRepository
            when (intent.action) {
                ACTION_TAKEN -> repo.markTaken(doseId)
                ACTION_SKIP -> repo.markSkipped(doseId)
                ACTION_SNOOZE -> repo.snooze(doseId, container.settings.current().snoozeMinutes)
            }
            if (intent.action != ACTION_SNOOZE) MissedDoseWorker.cancel(context, doseId)
        }
    }

    companion object {
        const val ACTION_TAKEN = "mx.ipn.upiicsa.recetafacil.TAKEN"
        const val ACTION_SNOOZE = "mx.ipn.upiicsa.recetafacil.SNOOZE"
        const val ACTION_SKIP = "mx.ipn.upiicsa.recetafacil.SKIP"
    }
}

/** Las alarmas se borran al reiniciar o actualizar: se reprograman desde Room. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val relevant = intent.action in setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
        )
        if (!relevant) return
        val container = (context.applicationContext as RecetaFacilApp).container
        launchAsync { container.doseRepository.rescheduleAll() }
    }
}

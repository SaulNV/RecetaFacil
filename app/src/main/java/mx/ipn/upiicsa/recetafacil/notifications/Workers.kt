package mx.ipn.upiicsa.recetafacil.notifications

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import mx.ipn.upiicsa.recetafacil.RecetaFacilApp
import java.util.concurrent.TimeUnit

/**
 * Si la toma sigue pendiente X minutos después del recordatorio, se marca como
 * no tomada. La sincronización convierte ese cambio en una alerta para el cuidador.
 * No requiere red: si no hay internet, la alerta espera en la cola.
 */
class MissedDoseWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val doseId = inputData.getString(KEY_DOSE_ID) ?: return Result.failure()
        val container = (applicationContext as RecetaFacilApp).container
        if (container.doseRepository.markMissedIfPending(doseId)) {
            container.notifications.cancelDose(doseId)
        }
        return Result.success()
    }

    companion object {
        private const val KEY_DOSE_ID = "dose_id"
        private fun uniqueName(doseId: String) = "missed-$doseId"

        fun enqueue(context: Context, doseId: String, afterMinutes: Long) {
            val request = OneTimeWorkRequestBuilder<MissedDoseWorker>()
                .setInitialDelay(afterMinutes, TimeUnit.MINUTES)
                .setInputData(workDataOf(KEY_DOSE_ID to doseId))
                .build()
            // REPLACE: si el usuario pospone, el plazo vuelve a contar desde el nuevo aviso.
            WorkManager.getInstance(context)
                .enqueueUniqueWork(uniqueName(doseId), ExistingWorkPolicy.REPLACE, request)
        }

        fun cancel(context: Context, doseId: String) {
            WorkManager.getInstance(context).cancelUniqueWork(uniqueName(doseId))
        }
    }
}

/**
 * En el teléfono del cuidador: revisa cada 15 min (mínimo de WorkManager) si hay
 * alertas nuevas del paciente y las muestra como notificación local.
 * Con la app abierta, la pantalla de cuidador además escucha en tiempo real.
 */
class CaregiverAlertWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as RecetaFacilApp).container
        if (container.firebase.currentUid == null) return Result.success()
        val settings = container.settings.current()
        val patientUid = settings.caregiverOfUid ?: return Result.success()
        return try {
            val alerts = container.caregiverRepository.fetchAlertsSince(patientUid, settings.lastAlertSeenAt)
            alerts.forEach { container.notifications.showCaregiverAlert(settings.caregiverOfName.orEmpty(), it) }
            alerts.maxOfOrNull { it.createdAt }?.let { container.settings.setLastAlertSeen(it) }
            Log.d(TAG, "Alertas nuevas: ${alerts.size}")
            Result.success()
        } catch (e: Exception) {
            Log.w(TAG, "No se pudieron consultar alertas: ${e.message}")
            Result.retry()
        }
    }

    companion object {
        private const val TAG = "CaregiverAlertWorker"
        private const val UNIQUE = "caregiver-alerts"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<CaregiverAlertWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(UNIQUE, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun cancel(context: Context) = WorkManager.getInstance(context).cancelUniqueWork(UNIQUE)
    }
}

package mx.ipn.upiicsa.recetafacil.data.sync

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import mx.ipn.upiicsa.recetafacil.RecetaFacilApp
import mx.ipn.upiicsa.recetafacil.util.ImageCompressor
import java.io.File

/**
 * Despacha la cola de cambios pendientes (syncState = PENDING) hacia Firebase.
 * Orden: foto -> receta -> medicamentos -> tomas (+ alertas de cuidador).
 * Cada registro se marca SYNCED solo si no cambió durante la subida (updatedAt igual).
 */
class SyncWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as RecetaFacilApp).container
        val uid = container.firebase.currentUid ?: return Result.success()
        val db = container.database
        val prescriptionDao = db.prescriptionDao()
        val doseDao = db.doseDao()
        val remote = container.firebase

        return try {
            val prescriptions = prescriptionDao.pendingPrescriptions(uid)
            prescriptions.forEach { p ->
                var url = p.remotePhotoUrl
                val path = p.localPhotoPath
                if (url == null && path != null && File(path).exists()) {
                    val webp = ImageCompressor.toWebp(File(path))
                    Log.d(TAG, "Subiendo foto ${p.id}: ${File(path).length() / 1024} KB -> ${webp.size / 1024} KB (WebP)")
                    url = remote.uploadPrescriptionPhoto(uid, p.id, webp)
                }
                remote.pushPrescription(uid, p, url)
                prescriptionDao.markPrescriptionSynced(p.id, url, p.updatedAt)
            }

            val medications = prescriptionDao.pendingMedications(uid)
            medications.forEach { m ->
                remote.pushMedication(uid, m)
                prescriptionDao.markMedicationSynced(m.id, m.updatedAt)
            }

            val doses = doseDao.pending(uid)
            if (doses.isNotEmpty()) {
                val names = doses.map { it.medicationId }.distinct().associateWith { medId ->
                    doseDao.medicationName(medId) ?: "Medicamento"
                }
                remote.pushDoses(uid, doses, names)
                doses.forEach { doseDao.markSynced(it.id, it.updatedAt) }
            }

            Log.d(
                TAG,
                "Sincronización OK: ${prescriptions.size} recetas, ${medications.size} medicamentos, ${doses.size} tomas"
            )
            Result.success()
        } catch (e: Exception) {
            Log.w(TAG, "Fallo al sincronizar (intento ${runAttemptCount + 1}): ${e.message}")
            if (runAttemptCount < MAX_RETRIES) Result.retry() else Result.failure()
        }
    }

    private companion object {
        const val TAG = "SyncWorker"
        const val MAX_RETRIES = 5
    }
}

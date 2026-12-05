package mx.ipn.upiicsa.recetafacil.data.repository

import android.util.Log
import kotlinx.coroutines.flow.Flow
import mx.ipn.upiicsa.recetafacil.data.local.AppDatabase
import mx.ipn.upiicsa.recetafacil.data.local.DoseEntity
import mx.ipn.upiicsa.recetafacil.data.local.DoseStatus
import mx.ipn.upiicsa.recetafacil.data.local.MedicationEntity
import mx.ipn.upiicsa.recetafacil.data.local.PrescriptionEntity
import mx.ipn.upiicsa.recetafacil.data.local.PrescriptionSummary
import mx.ipn.upiicsa.recetafacil.data.remote.FirebaseDataSource
import mx.ipn.upiicsa.recetafacil.data.sync.SyncScheduler
import mx.ipn.upiicsa.recetafacil.domain.DoseScheduleCalculator
import mx.ipn.upiicsa.recetafacil.domain.MedicationForm
import mx.ipn.upiicsa.recetafacil.notifications.ReminderScheduler
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.UUID

/**
 * Repository (MVVM + Repository). Room es la fuente única de verdad (SSOT):
 * la UI siempre lee de Room; la nube se actualiza en segundo plano (Queue & Sync).
 */
class PrescriptionRepository(
    private val db: AppDatabase,
    private val remote: FirebaseDataSource,
    private val reminders: ReminderScheduler,
    private val sync: SyncScheduler,
    private val zone: ZoneId = ZoneId.systemDefault(),
) {
    private val dao = db.prescriptionDao()

    fun observeHistory(uid: String): Flow<List<PrescriptionSummary>> = dao.observeSummaries(uid)
    fun observePrescription(id: String) = dao.observePrescription(id)
    fun observeMedications(prescriptionId: String) = dao.observeMedications(prescriptionId)

    /**
     * Guarda la receta y sus tomas en Room (funciona en Modo Avión), programa las alarmas
     * y encola la sincronización. Los formularios ya vienen validados.
     */
    suspend fun save(
        uid: String,
        photoPath: String?,
        ocrText: String,
        forms: List<MedicationForm>,
        firstDose: LocalDateTime,
    ): String {
        val now = System.currentTimeMillis()
        val prescriptionId = UUID.randomUUID().toString()
        val prescription = PrescriptionEntity(
            id = prescriptionId,
            ownerUid = uid,
            createdAt = now,
            localPhotoPath = photoPath,
            ocrText = ocrText,
            updatedAt = now,
        )
        val medications = mutableListOf<MedicationEntity>()
        val doses = mutableListOf<DoseEntity>()
        forms.forEach { form ->
            val everyHours = form.everyHours.trim().toInt()
            val days = form.durationDays.trim().toInt()
            val medId = UUID.randomUUID().toString()
            medications += MedicationEntity(
                id = medId,
                prescriptionId = prescriptionId,
                name = form.name.trim(),
                strength = form.strength.trim().ifBlank { null },
                doseText = form.doseText.trim().ifBlank { null },
                everyHours = everyHours,
                durationDays = days,
                startAt = firstDose.toMillis(),
                endAt = DoseScheduleCalculator.endOf(firstDose, days).toMillis(),
                instructions = form.instructions.trim(),
                updatedAt = now,
            )
            DoseScheduleCalculator.calculate(firstDose, everyHours, days).forEach { time ->
                doses += DoseEntity(
                    id = UUID.randomUUID().toString(),
                    medicationId = medId,
                    scheduledAt = time.toMillis(),
                    updatedAt = now,
                )
            }
        }
        dao.insertFull(prescription, medications, doses)
        Log.d(TAG, "Receta $prescriptionId guardada en Room: ${medications.size} medicamentos, ${doses.size} tomas (PENDING)")

        doses.filter { it.scheduledAt > now }.forEach { reminders.schedule(it.id, it.scheduledAt) }
        sync.requestSync()
        return prescriptionId
    }

    /**
     * Si el usuario inicia sesión en un teléfono nuevo, descarga su historial de la nube
     * y reprograma las tomas futuras. Se ejecuta solo si Room está vacío para esa cuenta.
     */
    suspend fun restoreFromCloudIfEmpty(uid: String) {
        if (dao.countFor(uid) > 0) return
        val snapshot = runCatching { remote.fetchAll(uid) }.getOrElse {
            Log.w(TAG, "No se pudo restaurar desde la nube: ${it.message}")
            return
        }
        if (snapshot.prescriptions.isEmpty()) return
        val prescriptionIds = snapshot.prescriptions.map { it.id }.toSet()
        val meds = snapshot.medications.filter { it.prescriptionId in prescriptionIds }
        val medIds = meds.map { it.id }.toSet()
        val doses = snapshot.doses.filter { it.medicationId in medIds }
        snapshot.prescriptions.forEach { dao.upsertPrescription(it) }
        dao.upsertMedications(meds)
        dao.upsertDoses(doses)
        val now = System.currentTimeMillis()
        doses.filter { it.status == DoseStatus.PENDING && it.scheduledAt > now }
            .forEach { reminders.schedule(it.id, it.scheduledAt) }
        Log.d(TAG, "Restauradas ${snapshot.prescriptions.size} recetas desde Firestore")
    }

    private fun LocalDateTime.toMillis() = atZone(zone).toInstant().toEpochMilli()

    private companion object {
        const val TAG = "PrescriptionRepo"
    }
}

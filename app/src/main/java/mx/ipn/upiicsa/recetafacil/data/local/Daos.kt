package mx.ipn.upiicsa.recetafacil.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

private const val ITEM_SELECT = """
    SELECT d.id, d.medicationId, d.scheduledAt, d.status, d.syncState, d.snoozeCount,
           m.name AS medicationName, m.strength, m.doseText, m.instructions
    FROM doses d JOIN medications m ON d.medicationId = m.id
"""

@Dao
abstract class PrescriptionDao {

    /** Guarda receta, medicamentos y tomas en una sola transacción (ACID). */
    @Transaction
    open suspend fun insertFull(
        prescription: PrescriptionEntity,
        medications: List<MedicationEntity>,
        doses: List<DoseEntity>,
    ) {
        insertPrescription(prescription)
        insertMedications(medications)
        insertDoses(doses)
    }

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertPrescription(p: PrescriptionEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertMedications(m: List<MedicationEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertDoses(d: List<DoseEntity>)

    @Upsert
    abstract suspend fun upsertPrescription(p: PrescriptionEntity)

    @Upsert
    abstract suspend fun upsertMedications(m: List<MedicationEntity>)

    @Upsert
    abstract suspend fun upsertDoses(d: List<DoseEntity>)

    @Query(
        """
        SELECT p.id, p.createdAt, p.localPhotoPath, p.remotePhotoUrl, p.syncState,
               (SELECT GROUP_CONCAT(m.name, ', ') FROM medications m WHERE m.prescriptionId = p.id) AS medicationNames,
               (SELECT COUNT(*) FROM doses d JOIN medications m ON d.medicationId = m.id
                 WHERE m.prescriptionId = p.id AND d.status = 'TAKEN') AS taken,
               (SELECT COUNT(*) FROM doses d JOIN medications m ON d.medicationId = m.id
                 WHERE m.prescriptionId = p.id AND d.status = 'SKIPPED') AS skipped,
               (SELECT COUNT(*) FROM doses d JOIN medications m ON d.medicationId = m.id
                 WHERE m.prescriptionId = p.id AND d.status = 'MISSED') AS missed
        FROM prescriptions p
        WHERE p.ownerUid = :uid
        ORDER BY p.createdAt DESC
        """
    )
    abstract fun observeSummaries(uid: String): Flow<List<PrescriptionSummary>>

    @Query("SELECT * FROM prescriptions WHERE id = :id")
    abstract fun observePrescription(id: String): Flow<PrescriptionEntity?>

    @Query("SELECT * FROM medications WHERE prescriptionId = :prescriptionId ORDER BY name")
    abstract fun observeMedications(prescriptionId: String): Flow<List<MedicationEntity>>

    @Query("SELECT COUNT(*) FROM prescriptions WHERE ownerUid = :uid")
    abstract suspend fun countFor(uid: String): Int

    // ---- Cola de sincronización ----
    @Query("SELECT * FROM prescriptions WHERE syncState = 'PENDING' AND ownerUid = :uid")
    abstract suspend fun pendingPrescriptions(uid: String): List<PrescriptionEntity>

    @Query(
        """SELECT m.* FROM medications m JOIN prescriptions p ON m.prescriptionId = p.id
           WHERE m.syncState = 'PENDING' AND p.ownerUid = :uid"""
    )
    abstract suspend fun pendingMedications(uid: String): List<MedicationEntity>

    @Query("UPDATE prescriptions SET syncState = 'SYNCED', remotePhotoUrl = :url WHERE id = :id AND updatedAt = :updatedAt")
    abstract suspend fun markPrescriptionSynced(id: String, url: String?, updatedAt: Long)

    @Query("UPDATE medications SET syncState = 'SYNCED' WHERE id = :id AND updatedAt = :updatedAt")
    abstract suspend fun markMedicationSynced(id: String, updatedAt: Long)

    @Query("SELECT COUNT(*) FROM prescriptions WHERE syncState = 'PENDING'")
    abstract fun observePendingPrescriptionCount(): Flow<Int>
}

@Dao
interface DoseDao {

    @Query("$ITEM_SELECT WHERE d.scheduledAt BETWEEN :from AND :to ORDER BY d.scheduledAt")
    fun observeBetween(from: Long, to: Long): Flow<List<DoseItem>>

    @Query("$ITEM_SELECT WHERE d.id = :id")
    suspend fun getItem(id: String): DoseItem?

    @Query("SELECT * FROM doses WHERE id = :id")
    suspend fun get(id: String): DoseEntity?

    @Query("SELECT * FROM doses WHERE status = 'PENDING' AND scheduledAt > :from")
    suspend fun futurePending(from: Long): List<DoseEntity>

    @Query("SELECT * FROM doses WHERE medicationId IN (SELECT id FROM medications WHERE prescriptionId = :prescriptionId)")
    suspend fun forPrescription(prescriptionId: String): List<DoseEntity>

    @Query("UPDATE doses SET status = :status, actionAt = :at, syncState = 'PENDING', updatedAt = :at WHERE id = :id")
    suspend fun updateStatus(id: String, status: DoseStatus, at: Long)

    @Query("UPDATE doses SET snoozeCount = snoozeCount + 1, syncState = 'PENDING', updatedAt = :at WHERE id = :id")
    suspend fun incrementSnooze(id: String, at: Long)

    @Query(
        """SELECT d.* FROM doses d JOIN medications m ON d.medicationId = m.id
           JOIN prescriptions p ON m.prescriptionId = p.id
           WHERE d.syncState = 'PENDING' AND p.ownerUid = :uid"""
    )
    suspend fun pending(uid: String): List<DoseEntity>

    @Query("UPDATE doses SET syncState = 'SYNCED' WHERE id = :id AND updatedAt = :updatedAt")
    suspend fun markSynced(id: String, updatedAt: Long)

    @Query("SELECT COUNT(*) FROM doses WHERE syncState = 'PENDING'")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT name FROM medications WHERE id = :medicationId")
    suspend fun medicationName(medicationId: String): String?
}

package mx.ipn.upiicsa.recetafacil.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** Estado de sincronización de cada registro (patrón Queue & Sync). */
enum class SyncState { PENDING, SYNCED }

enum class DoseStatus { PENDING, TAKEN, SKIPPED, MISSED }

@Entity(tableName = "prescriptions")
data class PrescriptionEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val createdAt: Long,
    /** Foto original en almacenamiento interno de la app. */
    val localPhotoPath: String?,
    /** URL de Cloud Storage; se llena al sincronizar. */
    val remotePhotoUrl: String? = null,
    val ocrText: String,
    val syncState: SyncState = SyncState.PENDING,
    val updatedAt: Long = createdAt,
)

@Entity(
    tableName = "medications",
    foreignKeys = [
        ForeignKey(
            entity = PrescriptionEntity::class,
            parentColumns = ["id"],
            childColumns = ["prescriptionId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [Index("prescriptionId")],
)
data class MedicationEntity(
    @PrimaryKey val id: String,
    val prescriptionId: String,
    val name: String,
    val strength: String?,
    val doseText: String?,
    val everyHours: Int,
    val durationDays: Int,
    val startAt: Long,
    val endAt: Long,
    val instructions: String,
    val syncState: SyncState = SyncState.PENDING,
    val updatedAt: Long,
)

@Entity(
    tableName = "doses",
    foreignKeys = [
        ForeignKey(
            entity = MedicationEntity::class,
            parentColumns = ["id"],
            childColumns = ["medicationId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [Index("medicationId"), Index("scheduledAt")],
)
data class DoseEntity(
    @PrimaryKey val id: String,
    val medicationId: String,
    val scheduledAt: Long,
    val status: DoseStatus = DoseStatus.PENDING,
    /** Momento en que el usuario confirmó, omitió, o en que se marcó como no tomada. */
    val actionAt: Long? = null,
    val snoozeCount: Int = 0,
    val syncState: SyncState = SyncState.PENDING,
    val updatedAt: Long,
)

/** Proyección para la UI y las notificaciones: toma + datos de su medicamento. */
data class DoseItem(
    val id: String,
    val medicationId: String,
    val scheduledAt: Long,
    val status: DoseStatus,
    val syncState: SyncState,
    val snoozeCount: Int,
    val medicationName: String,
    val strength: String?,
    val doseText: String?,
    val instructions: String,
)

/** Resumen de una receta para el historial. */
data class PrescriptionSummary(
    val id: String,
    val createdAt: Long,
    val localPhotoPath: String?,
    val remotePhotoUrl: String?,
    val syncState: SyncState,
    val medicationNames: String?,
    val taken: Int,
    val skipped: Int,
    val missed: Int,
)

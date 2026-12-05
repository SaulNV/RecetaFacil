package mx.ipn.upiicsa.recetafacil.data.repository

import android.util.Log
import kotlinx.coroutines.flow.Flow
import mx.ipn.upiicsa.recetafacil.data.local.AppDatabase
import mx.ipn.upiicsa.recetafacil.data.local.DoseItem
import mx.ipn.upiicsa.recetafacil.data.local.DoseStatus
import mx.ipn.upiicsa.recetafacil.data.sync.SyncScheduler
import mx.ipn.upiicsa.recetafacil.notifications.ReminderScheduler
import java.time.LocalDate
import java.time.ZoneId

class DoseRepository(
    db: AppDatabase,
    private val reminders: ReminderScheduler,
    private val sync: SyncScheduler,
    private val zone: ZoneId = ZoneId.systemDefault(),
) {
    private val dao = db.doseDao()

    fun observeDay(date: LocalDate): Flow<List<DoseItem>> {
        val from = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val to = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1
        return dao.observeBetween(from, to)
    }

    suspend fun getItem(id: String): DoseItem? = dao.getItem(id)

    suspend fun markTaken(id: String) = setStatus(id, DoseStatus.TAKEN)
    suspend fun markSkipped(id: String) = setStatus(id, DoseStatus.SKIPPED)

    private suspend fun setStatus(id: String, status: DoseStatus) {
        dao.updateStatus(id, status, System.currentTimeMillis())
        reminders.cancel(id)
        Log.d(TAG, "Toma $id -> $status (syncState=PENDING)")
        sync.requestSync()
    }

    /** Pospone el recordatorio sin cambiar la hora original de la toma. */
    suspend fun snooze(id: String, minutes: Int) {
        val now = System.currentTimeMillis()
        dao.incrementSnooze(id, now)
        reminders.schedule(id, now + minutes * 60_000L)
        sync.requestSync()
    }

    /** Devuelve true si la toma seguía pendiente y se marcó como no tomada. */
    suspend fun markMissedIfPending(id: String): Boolean {
        val dose = dao.get(id) ?: return false
        if (dose.status != DoseStatus.PENDING) return false
        dao.updateStatus(id, DoseStatus.MISSED, System.currentTimeMillis())
        Log.d(TAG, "Toma $id marcada MISSED; se generará alerta al cuidador al sincronizar")
        sync.requestSync()
        return true
    }

    /** Tras reiniciar el teléfono o actualizar la app, las alarmas se pierden: se reprograman. */
    suspend fun rescheduleAll() {
        val now = System.currentTimeMillis()
        val pending = dao.futurePending(now)
        pending.forEach { reminders.schedule(it.id, it.scheduledAt) }
        Log.d(TAG, "Reprogramadas ${pending.size} alarmas")
    }

    private companion object {
        const val TAG = "DoseRepo"
    }
}

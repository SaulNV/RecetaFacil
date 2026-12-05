package mx.ipn.upiicsa.recetafacil.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

/**
 * Programa una alarma del sistema por cada toma. AlarmManager despierta al teléfono
 * aunque la app esté cerrada y en modo Doze (setExactAndAllowWhileIdle).
 */
class ReminderScheduler(private val context: Context) {

    private val alarmManager = context.getSystemService(AlarmManager::class.java)

    /** En Android 12+ el usuario puede negar las alarmas exactas; entonces usamos inexactas. */
    fun canScheduleExact(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()

    fun schedule(doseId: String, triggerAtMillis: Long) {
        val pi = pendingIntent(doseId)
        if (canScheduleExact()) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
        }
    }

    fun cancel(doseId: String) {
        alarmManager.cancel(pendingIntent(doseId))
    }

    private fun pendingIntent(doseId: String): PendingIntent {
        val intent = Intent(context, DoseAlarmReceiver::class.java).apply {
            action = DoseAlarmReceiver.ACTION_DOSE_DUE
            putExtra(EXTRA_DOSE_ID, doseId)
        }
        return PendingIntent.getBroadcast(
            context,
            doseId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        const val EXTRA_DOSE_ID = "dose_id"
    }
}

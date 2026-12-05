package mx.ipn.upiicsa.recetafacil.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import mx.ipn.upiicsa.recetafacil.MainActivity
import mx.ipn.upiicsa.recetafacil.R
import mx.ipn.upiicsa.recetafacil.data.local.DoseItem
import mx.ipn.upiicsa.recetafacil.data.remote.CaregiverAlert
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Canales separados por tipo de evento (Tema 3.2): el usuario puede silenciar
 * las alertas de cuidador sin perder los recordatorios de sus propias tomas.
 */
class NotificationHelper(private val context: Context) {

    private val manager = NotificationManagerCompat.from(context)
    private val timeFormat = DateTimeFormatter.ofPattern("HH:mm")

    fun createChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_DOSES, "Recordatorios de tomas", NotificationManager.IMPORTANCE_HIGH)
                .apply { description = "Avisa cuando es hora de tomar un medicamento" }
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_CAREGIVER, "Alertas de cuidador", NotificationManager.IMPORTANCE_HIGH)
                .apply { description = "Avisa si la persona que cuidas no confirmó una toma" }
        )
    }

    private fun canNotify(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    fun showDoseReminder(dose: DoseItem) {
        if (!canNotify()) return
        val title = listOfNotNull(dose.medicationName, dose.strength).joinToString(" ")
        val body = buildString {
            append(dose.doseText ?: "Es hora de tu medicamento")
            append(" · ")
            append(timeFormat.format(Instant.ofEpochMilli(dose.scheduledAt).atZone(ZoneId.systemDefault())))
        }
        val code = dose.id.hashCode()
        val notification = NotificationCompat.Builder(context, CHANNEL_DOSES)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$body\n${dose.instructions}"))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openAppIntent())
            .setAutoCancel(false)
            .setOngoing(true) // no se descarta por accidente: hay que elegir una acción
            .addAction(0, "Tomado", actionIntent(DoseActionReceiver.ACTION_TAKEN, dose.id))
            .addAction(0, "Posponer", actionIntent(DoseActionReceiver.ACTION_SNOOZE, dose.id))
            .addAction(0, "Omitir", actionIntent(DoseActionReceiver.ACTION_SKIP, dose.id))
            .build()
        @Suppress("MissingPermission")
        manager.notify(code, notification)
    }

    fun showCaregiverAlert(patientName: String, alert: CaregiverAlert) {
        if (!canNotify()) return
        val time = timeFormat.format(Instant.ofEpochMilli(alert.scheduledAt).atZone(ZoneId.systemDefault()))
        val notification = NotificationCompat.Builder(context, CHANNEL_CAREGIVER)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("$patientName no confirmó una toma")
            .setContentText("${alert.medicationName} de las $time")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openAppIntent())
            .setAutoCancel(true)
            .build()
        @Suppress("MissingPermission")
        manager.notify(alert.id.hashCode() + 1, notification)
    }

    fun cancelDose(doseId: String) = manager.cancel(doseId.hashCode())

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        context, 0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun actionIntent(action: String, doseId: String): PendingIntent {
        val intent = Intent(context, DoseActionReceiver::class.java).apply {
            this.action = action
            putExtra(ReminderScheduler.EXTRA_DOSE_ID, doseId)
        }
        // requestCode distinto por acción y toma para que los PendingIntent no se pisen.
        return PendingIntent.getBroadcast(
            context, (action + doseId).hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        const val CHANNEL_DOSES = "doses"
        const val CHANNEL_CAREGIVER = "caregiver"
    }
}

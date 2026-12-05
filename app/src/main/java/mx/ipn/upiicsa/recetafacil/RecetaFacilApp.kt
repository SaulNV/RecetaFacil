package mx.ipn.upiicsa.recetafacil

import android.app.Application
import kotlinx.coroutines.launch
import mx.ipn.upiicsa.recetafacil.di.AppContainer
import mx.ipn.upiicsa.recetafacil.notifications.CaregiverAlertWorker

class RecetaFacilApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.notifications.createChannels()
        container.syncScheduler.schedulePeriodic()
        container.applicationScope.launch {
            // Idempotente: asegura que ninguna toma futura se quede sin alarma.
            container.doseRepository.rescheduleAll()
            if (container.settings.current().caregiverOfUid != null) {
                CaregiverAlertWorker.schedule(this@RecetaFacilApp)
            }
        }
    }
}

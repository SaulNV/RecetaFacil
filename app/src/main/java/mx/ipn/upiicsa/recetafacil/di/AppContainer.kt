package mx.ipn.upiicsa.recetafacil.di

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import mx.ipn.upiicsa.recetafacil.data.local.AppDatabase
import mx.ipn.upiicsa.recetafacil.data.prefs.SettingsDataStore
import mx.ipn.upiicsa.recetafacil.data.remote.FirebaseDataSource
import mx.ipn.upiicsa.recetafacil.data.repository.AuthRepository
import mx.ipn.upiicsa.recetafacil.data.repository.CaregiverRepository
import mx.ipn.upiicsa.recetafacil.data.repository.DoseRepository
import mx.ipn.upiicsa.recetafacil.data.repository.PrescriptionRepository
import mx.ipn.upiicsa.recetafacil.data.sync.ConnectivityObserver
import mx.ipn.upiicsa.recetafacil.data.sync.SyncScheduler
import mx.ipn.upiicsa.recetafacil.notifications.NotificationHelper
import mx.ipn.upiicsa.recetafacil.notifications.ReminderScheduler
import mx.ipn.upiicsa.recetafacil.ocr.OcrService
import mx.ipn.upiicsa.recetafacil.util.PhotoStore

/**
 * Inyección de dependencias manual: un solo lugar crea cada objeto y los
 * ViewModels los reciben por constructor (fácil de explicar y de probar).
 * Se usa applicationContext para no retener Activities (evita memory leaks, Unidad I).
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val database: AppDatabase by lazy { AppDatabase.build(appContext) }
    val settings = SettingsDataStore(appContext)
    val firebase: FirebaseDataSource by lazy { FirebaseDataSource() }
    val notifications = NotificationHelper(appContext)
    val reminders = ReminderScheduler(appContext)
    val syncScheduler = SyncScheduler(appContext)
    val connectivity = ConnectivityObserver(appContext)
    val ocr: OcrService by lazy { OcrService(appContext) }
    val photoStore = PhotoStore(appContext)

    val authRepository by lazy { AuthRepository(firebase, database, settings, reminders) }
    val prescriptionRepository by lazy { PrescriptionRepository(database, firebase, reminders, syncScheduler) }
    val doseRepository by lazy { DoseRepository(database, reminders, syncScheduler) }
    val caregiverRepository by lazy { CaregiverRepository(firebase, settings) }

    val isOnline: StateFlow<Boolean> by lazy {
        connectivity.isOnline.stateIn(applicationScope, SharingStarted.Eagerly, connectivity.isOnlineNow())
    }

    /** Número de registros en la cola de sincronización (indicador naranja/verde). */
    val pendingSyncCount: StateFlow<Int> by lazy {
        combine(
            database.prescriptionDao().observePendingPrescriptionCount(),
            database.doseDao().observePendingCount(),
        ) { p, d -> p + d }
            .stateIn(applicationScope, SharingStarted.WhileSubscribed(5_000), 0)
    }
}

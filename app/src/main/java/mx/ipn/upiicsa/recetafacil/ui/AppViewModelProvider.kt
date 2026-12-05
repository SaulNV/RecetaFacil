package mx.ipn.upiicsa.recetafacil.ui

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import mx.ipn.upiicsa.recetafacil.RecetaFacilApp
import mx.ipn.upiicsa.recetafacil.ui.auth.LoginViewModel
import mx.ipn.upiicsa.recetafacil.ui.caregiver.CaregiverViewModel
import mx.ipn.upiicsa.recetafacil.ui.history.DetailViewModel
import mx.ipn.upiicsa.recetafacil.ui.history.HistoryViewModel
import mx.ipn.upiicsa.recetafacil.ui.scan.ScanViewModel
import mx.ipn.upiicsa.recetafacil.ui.settings.SettingsViewModel
import mx.ipn.upiicsa.recetafacil.ui.today.TodayViewModel

/** Fábrica única: cada ViewModel recibe sus dependencias del AppContainer. */
object AppViewModelProvider {
    val Factory = viewModelFactory {
        initializer { LoginViewModel(app().container.authRepository) }
        initializer {
            val c = app().container
            TodayViewModel(c.doseRepository, c.prescriptionRepository, c.authRepository, c.isOnline, c.pendingSyncCount)
        }
        initializer {
            val c = app().container
            ScanViewModel(createSavedStateHandle(), c.ocr, c.photoStore, c.prescriptionRepository, c.authRepository)
        }
        initializer {
            val c = app().container
            HistoryViewModel(c.prescriptionRepository, c.authRepository)
        }
        initializer {
            DetailViewModel(createSavedStateHandle(), app().container.prescriptionRepository)
        }
        initializer {
            val c = app().container
            CaregiverViewModel(app(), c.caregiverRepository, c.authRepository, c.settings, c.isOnline)
        }
        initializer {
            val c = app().container
            SettingsViewModel(c.settings, c.authRepository, c.reminders, c.pendingSyncCount, c.syncScheduler)
        }
    }
}

fun CreationExtras.app(): RecetaFacilApp =
    this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as RecetaFacilApp

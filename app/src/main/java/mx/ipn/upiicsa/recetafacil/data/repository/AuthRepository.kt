package mx.ipn.upiicsa.recetafacil.data.repository

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import mx.ipn.upiicsa.recetafacil.data.local.AppDatabase
import mx.ipn.upiicsa.recetafacil.data.prefs.SettingsDataStore
import mx.ipn.upiicsa.recetafacil.data.remote.FirebaseDataSource
import mx.ipn.upiicsa.recetafacil.notifications.ReminderScheduler

class AuthRepository(
    private val remote: FirebaseDataSource,
    private val db: AppDatabase,
    private val settings: SettingsDataStore,
    private val reminders: ReminderScheduler,
) {
    /** Firebase Auth conserva la sesión en disco: la app abre sin red tras el primer login. */
    val authState: Flow<FirebaseUser?> = remote.authState()
    val currentUid: String? get() = remote.currentUid
    val displayName: String get() = remote.currentUser?.displayName ?: remote.currentUser?.email.orEmpty()

    suspend fun signIn(email: String, password: String): Result<Unit> =
        runCatching { remote.signIn(email.trim(), password) }.mapError()

    suspend fun register(name: String, email: String, password: String): Result<Unit> =
        runCatching { remote.register(name.trim(), email.trim(), password) }.mapError()

    /** Cierra sesión cancelando alarmas y borrando datos locales de la cuenta. */
    suspend fun signOut() {
        db.doseDao().futurePending(0L).forEach { reminders.cancel(it.id) }
        withContext(Dispatchers.IO) { db.clearAllTables() } // bloqueante: nunca en el hilo principal
        settings.clearAccountData()
        remote.signOut()
    }

    private fun Result<Unit>.mapError(): Result<Unit> = recoverCatching { e ->
        throw IllegalStateException(
            when (e) {
                is FirebaseNetworkException -> "Sin conexión. Necesitas internet para iniciar sesión la primera vez."
                is FirebaseAuthWeakPasswordException -> "La contraseña debe tener al menos 6 caracteres."
                is FirebaseAuthUserCollisionException -> "Ya existe una cuenta con ese correo."
                is FirebaseAuthInvalidUserException,
                is FirebaseAuthInvalidCredentialsException -> "Correo o contraseña incorrectos."
                else -> e.message ?: "Ocurrió un error, intenta de nuevo."
            }
        )
    }
}

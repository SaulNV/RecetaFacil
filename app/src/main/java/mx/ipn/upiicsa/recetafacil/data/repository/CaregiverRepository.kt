package mx.ipn.upiicsa.recetafacil.data.repository

import kotlinx.coroutines.flow.Flow
import mx.ipn.upiicsa.recetafacil.data.prefs.SettingsDataStore
import mx.ipn.upiicsa.recetafacil.data.remote.CaregiverAlert
import mx.ipn.upiicsa.recetafacil.data.remote.FirebaseDataSource
import java.security.SecureRandom

class CaregiverRepository(
    private val remote: FirebaseDataSource,
    private val settings: SettingsDataStore,
) {
    private val random = SecureRandom()

    /** Paciente: genera (una vez) y publica su código de vinculación. Requiere red. */
    suspend fun getOrCreateLinkCode(uid: String, patientName: String): Result<String> = runCatching {
        val existing = settings.current().linkCode
        val code = existing ?: (1..6).map { ALPHABET[random.nextInt(ALPHABET.length)] }.joinToString("")
        remote.publishLinkCode(uid, patientName, code)
        if (existing == null) settings.setLinkCode(code)
        code
    }

    /** Cuidador: se vincula con el código que le comparte el paciente. */
    suspend fun linkWithCode(code: String, caregiverUid: String, caregiverName: String): Result<String> =
        runCatching {
            val (patientUid, patientName) =
                remote.linkAsCaregiver(code.trim().uppercase(), caregiverUid, caregiverName)
            settings.setCaregiverOf(patientUid, patientName)
            // Las alertas anteriores al vínculo no se notifican.
            settings.setLastAlertSeen(System.currentTimeMillis())
            patientName
        }

    suspend fun unlink() = settings.setCaregiverOf(null, null)

    fun observeAlerts(patientUid: String): Flow<List<CaregiverAlert>> = remote.observeAlerts(patientUid)

    suspend fun fetchAlertsSince(patientUid: String, since: Long) = remote.fetchAlertsSince(patientUid, since)

    private companion object {
        // Sin 0/O ni 1/I para que el adulto mayor lo dicte sin confusión.
        const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    }
}

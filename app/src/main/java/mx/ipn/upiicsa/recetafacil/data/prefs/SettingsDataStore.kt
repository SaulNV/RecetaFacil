package mx.ipn.upiicsa.recetafacil.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

data class UserSettings(
    val largeText: Boolean = false,
    val highContrast: Boolean = false,
    val readAloud: Boolean = true,
    /** UID del paciente que este dispositivo cuida (modo cuidador). */
    val caregiverOfUid: String? = null,
    val caregiverOfName: String? = null,
    val lastAlertSeenAt: Long = 0L,
    val linkCode: String? = null,
    /** Modo demostración: tiempos cortos para el pitch (posponer 1 min, no tomada a los 2 min). */
    val demoMode: Boolean = false,
) {
    val snoozeMinutes: Int get() = if (demoMode) 1 else 10
    val missedAfterMinutes: Long get() = if (demoMode) 2 else 30
}

/** Preferencias clave-valor (Unidad 4.1.1): accesibilidad y vínculo de cuidador. */
class SettingsDataStore(private val context: Context) {

    private object Keys {
        val LARGE_TEXT = booleanPreferencesKey("large_text")
        val HIGH_CONTRAST = booleanPreferencesKey("high_contrast")
        val READ_ALOUD = booleanPreferencesKey("read_aloud")
        val CAREGIVER_OF_UID = stringPreferencesKey("caregiver_of_uid")
        val CAREGIVER_OF_NAME = stringPreferencesKey("caregiver_of_name")
        val LAST_ALERT_SEEN = longPreferencesKey("last_alert_seen")
        val LINK_CODE = stringPreferencesKey("link_code")
        val DEMO_MODE = booleanPreferencesKey("demo_mode")
    }

    val settings: Flow<UserSettings> = context.dataStore.data.map { p ->
        UserSettings(
            largeText = p[Keys.LARGE_TEXT] ?: false,
            highContrast = p[Keys.HIGH_CONTRAST] ?: false,
            readAloud = p[Keys.READ_ALOUD] ?: true,
            caregiverOfUid = p[Keys.CAREGIVER_OF_UID],
            caregiverOfName = p[Keys.CAREGIVER_OF_NAME],
            lastAlertSeenAt = p[Keys.LAST_ALERT_SEEN] ?: 0L,
            linkCode = p[Keys.LINK_CODE],
            demoMode = p[Keys.DEMO_MODE] ?: false,
        )
    }

    suspend fun current(): UserSettings = settings.first()

    suspend fun setLargeText(v: Boolean) = context.dataStore.edit { it[Keys.LARGE_TEXT] = v }
    suspend fun setHighContrast(v: Boolean) = context.dataStore.edit { it[Keys.HIGH_CONTRAST] = v }
    suspend fun setReadAloud(v: Boolean) = context.dataStore.edit { it[Keys.READ_ALOUD] = v }
    suspend fun setDemoMode(v: Boolean) = context.dataStore.edit { it[Keys.DEMO_MODE] = v }
    suspend fun setLinkCode(code: String) = context.dataStore.edit { it[Keys.LINK_CODE] = code }
    suspend fun setLastAlertSeen(at: Long) = context.dataStore.edit { it[Keys.LAST_ALERT_SEEN] = at }

    suspend fun setCaregiverOf(uid: String?, name: String?) = context.dataStore.edit {
        if (uid == null) {
            it.remove(Keys.CAREGIVER_OF_UID); it.remove(Keys.CAREGIVER_OF_NAME)
        } else {
            it[Keys.CAREGIVER_OF_UID] = uid
            it[Keys.CAREGIVER_OF_NAME] = name.orEmpty()
        }
    }

    /** Al cerrar sesión se limpian los datos ligados a la cuenta, no los de accesibilidad. */
    suspend fun clearAccountData() = context.dataStore.edit {
        it.remove(Keys.CAREGIVER_OF_UID); it.remove(Keys.CAREGIVER_OF_NAME)
        it.remove(Keys.LAST_ALERT_SEEN); it.remove(Keys.LINK_CODE)
    }
}

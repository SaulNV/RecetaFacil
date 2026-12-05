package mx.ipn.upiicsa.recetafacil.data.remote

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import mx.ipn.upiicsa.recetafacil.data.local.DoseEntity
import mx.ipn.upiicsa.recetafacil.data.local.DoseStatus
import mx.ipn.upiicsa.recetafacil.data.local.MedicationEntity
import mx.ipn.upiicsa.recetafacil.data.local.PrescriptionEntity
import mx.ipn.upiicsa.recetafacil.data.local.SyncState

data class CaregiverAlert(
    val id: String,
    val medicationName: String,
    val scheduledAt: Long,
    val createdAt: Long,
)

data class RemoteSnapshot(
    val prescriptions: List<PrescriptionEntity>,
    val medications: List<MedicationEntity>,
    val doses: List<DoseEntity>,
)

/**
 * Único punto de contacto con Firebase. Esquema NoSQL:
 *
 *  users/{uid}                              perfil
 *  users/{uid}/prescriptions/{id}           receta (photoUrl apunta a Storage)
 *  users/{uid}/medications/{id}
 *  users/{uid}/doses/{id}                   historial de cumplimiento
 *  users/{uid}/alerts/{doseId}              tomas no confirmadas (las lee el cuidador)
 *  users/{uid}/caregivers/{caregiverUid}    cuidadores vinculados
 *  links/{code}                             código de vinculación -> patientUid
 *
 *  Storage: users/{uid}/prescriptions/{id}.webp
 *
 *  Se usan Map<String, Any?> en lugar de toObject() para no depender de reflexión con R8.
 */
class FirebaseDataSource(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val storage: FirebaseStorage = FirebaseStorage.getInstance(),
) {
    val currentUser: FirebaseUser? get() = auth.currentUser
    val currentUid: String? get() = auth.currentUser?.uid

    fun authState(): Flow<FirebaseUser?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { trySend(it.currentUser) }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    // ---------------- Autenticación ----------------
    suspend fun signIn(email: String, password: String) {
        auth.signInWithEmailAndPassword(email, password).await()
    }

    suspend fun register(name: String, email: String, password: String) {
        val result = auth.createUserWithEmailAndPassword(email, password).await()
        val user = result.user ?: error("No se pudo crear la cuenta")
        user.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(name).build()).await()
        db.collection("users").document(user.uid).set(
            mapOf(
                "displayName" to name,
                "email" to email,
                "createdAt" to FieldValue.serverTimestamp(),
            ),
            SetOptions.merge(),
        ).await()
    }

    fun signOut() = auth.signOut()

    // ---------------- Multimedia ----------------
    /** Sube la foto ya comprimida a WebP y devuelve la URL de descarga. */
    suspend fun uploadPrescriptionPhoto(uid: String, prescriptionId: String, webp: ByteArray): String {
        val ref = storage.reference.child("users/$uid/prescriptions/$prescriptionId.webp")
        val metadata = StorageMetadata.Builder().setContentType("image/webp").build()
        ref.putBytes(webp, metadata).await()
        return ref.downloadUrl.await().toString()
    }

    // ---------------- Escritura (sincronización) ----------------
    private fun userDoc(uid: String) = db.collection("users").document(uid)

    suspend fun pushPrescription(uid: String, p: PrescriptionEntity, photoUrl: String?) {
        userDoc(uid).collection("prescriptions").document(p.id).set(
            mapOf(
                "createdAt" to p.createdAt,
                "photoUrl" to photoUrl,
                "ocrText" to p.ocrText,
                "updatedAt" to p.updatedAt,
            ),
            SetOptions.merge(),
        ).await()
    }

    suspend fun pushMedication(uid: String, m: MedicationEntity) {
        userDoc(uid).collection("medications").document(m.id).set(
            mapOf(
                "prescriptionId" to m.prescriptionId,
                "name" to m.name,
                "strength" to m.strength,
                "doseText" to m.doseText,
                "everyHours" to m.everyHours,
                "durationDays" to m.durationDays,
                "startAt" to m.startAt,
                "endAt" to m.endAt,
                "instructions" to m.instructions,
                "updatedAt" to m.updatedAt,
            ),
            SetOptions.merge(),
        ).await()
    }

    /**
     * Sube tomas en lotes (WriteBatch, máx. 500 operaciones). Si una toma quedó como
     * MISSED, en el mismo lote se crea la alerta para el cuidador (id = id de la toma,
     * así reintentar no duplica alertas).
     */
    suspend fun pushDoses(uid: String, doses: List<DoseEntity>, medicationNames: Map<String, String>) {
        doses.chunked(200).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { d ->
                batch.set(
                    userDoc(uid).collection("doses").document(d.id),
                    mapOf(
                        "medicationId" to d.medicationId,
                        "scheduledAt" to d.scheduledAt,
                        "status" to d.status.name,
                        "actionAt" to d.actionAt,
                        "snoozeCount" to d.snoozeCount,
                        "updatedAt" to d.updatedAt,
                    ),
                    SetOptions.merge(),
                )
                if (d.status == DoseStatus.MISSED) {
                    batch.set(
                        userDoc(uid).collection("alerts").document(d.id),
                        mapOf(
                            "type" to "MISSED",
                            "medicationName" to (medicationNames[d.medicationId] ?: "Medicamento"),
                            "scheduledAt" to d.scheduledAt,
                            "createdAtMillis" to (d.actionAt ?: d.updatedAt),
                            "createdAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                }
            }
            batch.commit().await()
        }
    }

    // ---------------- Lectura (restaurar en otro dispositivo) ----------------
    suspend fun fetchAll(uid: String): RemoteSnapshot {
        val user = userDoc(uid)
        val prescriptions = user.collection("prescriptions").get().await().documents.map { d ->
            PrescriptionEntity(
                id = d.id,
                ownerUid = uid,
                createdAt = d.getLong("createdAt") ?: 0L,
                localPhotoPath = null,
                remotePhotoUrl = d.getString("photoUrl"),
                ocrText = d.getString("ocrText").orEmpty(),
                syncState = SyncState.SYNCED,
                updatedAt = d.getLong("updatedAt") ?: 0L,
            )
        }
        val medications = user.collection("medications").get().await().documents.map { d ->
            MedicationEntity(
                id = d.id,
                prescriptionId = d.getString("prescriptionId").orEmpty(),
                name = d.getString("name").orEmpty(),
                strength = d.getString("strength"),
                doseText = d.getString("doseText"),
                everyHours = (d.getLong("everyHours") ?: 24L).toInt(),
                durationDays = (d.getLong("durationDays") ?: 1L).toInt(),
                startAt = d.getLong("startAt") ?: 0L,
                endAt = d.getLong("endAt") ?: 0L,
                instructions = d.getString("instructions").orEmpty(),
                syncState = SyncState.SYNCED,
                updatedAt = d.getLong("updatedAt") ?: 0L,
            )
        }
        val doses = user.collection("doses").get().await().documents.map { d ->
            DoseEntity(
                id = d.id,
                medicationId = d.getString("medicationId").orEmpty(),
                scheduledAt = d.getLong("scheduledAt") ?: 0L,
                status = runCatching { DoseStatus.valueOf(d.getString("status").orEmpty()) }
                    .getOrDefault(DoseStatus.PENDING),
                actionAt = d.getLong("actionAt"),
                snoozeCount = (d.getLong("snoozeCount") ?: 0L).toInt(),
                syncState = SyncState.SYNCED,
                updatedAt = d.getLong("updatedAt") ?: 0L,
            )
        }
        return RemoteSnapshot(prescriptions, medications, doses)
    }

    // ---------------- Modo cuidador ----------------
    suspend fun publishLinkCode(uid: String, patientName: String, code: String) {
        db.collection("links").document(code).set(
            mapOf(
                "patientUid" to uid,
                "patientName" to patientName,
                "createdAt" to FieldValue.serverTimestamp(),
            )
        ).await()
    }

    /** Devuelve (patientUid, patientName). Lanza excepción si el código no existe. */
    suspend fun linkAsCaregiver(code: String, caregiverUid: String, caregiverName: String): Pair<String, String> {
        val link = db.collection("links").document(code).get().await()
        if (!link.exists()) throw IllegalArgumentException("El código no existe")
        val patientUid = link.getString("patientUid") ?: throw IllegalStateException("Código inválido")
        if (patientUid == caregiverUid) throw IllegalArgumentException("No puedes ser cuidador de tu propia cuenta")
        userDoc(patientUid).collection("caregivers").document(caregiverUid).set(
            mapOf(
                "code" to code,
                "caregiverName" to caregiverName,
                "linkedAt" to FieldValue.serverTimestamp(),
            )
        ).await()
        return patientUid to link.getString("patientName").orEmpty()
    }

    fun observeAlerts(patientUid: String): Flow<List<CaregiverAlert>> = callbackFlow {
        val registration = userDoc(patientUid).collection("alerts")
            .orderBy("createdAtMillis", Query.Direction.DESCENDING)
            .limit(50)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    close(error); return@addSnapshotListener
                }
                trySend(snap?.documents.orEmpty().map { it.toAlert() })
            }
        awaitClose { registration.remove() }
    }

    suspend fun fetchAlertsSince(patientUid: String, since: Long): List<CaregiverAlert> =
        userDoc(patientUid).collection("alerts")
            .whereGreaterThan("createdAtMillis", since)
            .get().await()
            .documents.map { it.toAlert() }

    private fun com.google.firebase.firestore.DocumentSnapshot.toAlert() = CaregiverAlert(
        id = id,
        medicationName = getString("medicationName").orEmpty(),
        scheduledAt = getLong("scheduledAt") ?: 0L,
        createdAt = getLong("createdAtMillis") ?: 0L,
    )
}

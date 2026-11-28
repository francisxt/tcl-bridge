package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class CloudBridgeRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(expectedUserId: String? = null): String {
        val uid = auth.currentUser?.uid
        check(!uid.isNullOrBlank()) {
            "Debes iniciar sesión con Google antes de usar el puente en la nube."
        }
        if (expectedUserId != null) {
            check(uid == expectedUserId) {
                "La sesión de usuario cambió; se canceló la operación para proteger tus datos."
            }
        }
        return uid
    }

    fun observeCommands(userId: String): Flow<List<CloudTvCommand>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/tv_commands"
        emitAll(
            db.collection("users")
                .document(uid)
                .collection("tv_commands")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(30)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudTvCommand::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeDevices(userId: String): Flow<List<CloudTvDevice>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/tv_devices"
        emitAll(
            db.collection("users")
                .document(uid)
                .collection("tv_devices")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudTvDevice::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun enqueueCommand(
        userId: String,
        phrase: String,
        actionCode: String? = null,
        query: String? = null,
        source: String = "remote_app"
    ): Result<String> {
        var docPath = "users/$userId/tv_commands"
        return try {
            val uid = requireUserId(userId)
            val cleanPhrase = phrase.trim().take(200)
            require(cleanPhrase.isNotBlank()) { "La frase del comando no puede estar vacía." }
            val cleanAction = actionCode?.trim()?.take(40)?.ifBlank { null }
            val cleanQuery = query?.trim()?.take(120)?.ifBlank { null }
            val safeSource = if (source in ALLOWED_SOURCES) source else "remote_app"

            val docRef = db.collection("users")
                .document(uid)
                .collection("tv_commands")
                .document()
            docPath = docRef.path

            val payload = mapOf(
                "userId" to uid,
                "phrase" to cleanPhrase,
                "actionCode" to cleanAction,
                "query" to cleanQuery,
                "source" to safeSource,
                "status" to CloudCommandStatus.PENDING.value,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun markCommandCompleted(
        userId: String,
        commandId: String,
        status: CloudCommandStatus,
        resultMessage: String?
    ): Result<Unit> {
        val docPath = "users/$userId/tv_commands/$commandId"
        return try {
            val uid = requireUserId(userId)
            require(commandId.isNotBlank()) { "El ID del comando no puede estar vacío." }
            require(status != CloudCommandStatus.PENDING) {
                "El estado final del comando no puede ser PENDING."
            }

            val cleanResult = resultMessage?.trim()?.take(300)?.ifBlank { null }
            val updates = mapOf(
                "status" to status.value,
                "resultMessage" to cleanResult,
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            db.collection("users")
                .document(uid)
                .collection("tv_commands")
                .document(commandId)
                .update(updates)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCommands(userId: String, commandIds: List<String>): Result<Unit> {
        val basePath = "users/$userId/tv_commands"
        return try {
            val uid = requireUserId(userId)
            if (commandIds.isEmpty()) return Result.success(Unit)

            val batch = db.batch()
            val collection = db.collection("users").document(uid).collection("tv_commands")
            commandIds.filter { it.isNotBlank() }.take(50).forEach { id ->
                batch.delete(collection.document(id))
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, basePath)
            Result.failure(e)
        }
    }

    suspend fun upsertDeviceStatus(
        userId: String,
        deviceId: String,
        deviceName: String,
        role: DeviceRole,
        online: Boolean
    ): Result<Unit> {
        val sanitizedId = sanitizeDeviceId(deviceId)
        val docPath = "users/$userId/tv_devices/$sanitizedId"
        return try {
            val uid = requireUserId(userId)
            val cleanName = deviceName.trim().take(80).ifBlank { "Dispositivo TCL" }
            val docRef = db.collection("users")
                .document(uid)
                .collection("tv_devices")
                .document(sanitizedId)

            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "deviceName" to cleanName,
                        "deviceRole" to role.value,
                        "online" to online,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "deviceName" to cleanName,
                        "deviceRole" to role.value,
                        "online" to online,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    /**
     * Heartbeat del televisor: solo toca `online` y `updatedAt` (lo que permiten las reglas
     * de Firestore para un update). El teléfono considera al TV desconectado si `updatedAt`
     * tiene más de [CloudTvDevice.HEARTBEAT_STALE_MS].
     * Devuelve failure si el documento aún no existe (el llamador hace upsert).
     */
    suspend fun touchDevice(userId: String, deviceId: String): Result<Unit> {
        val sanitizedId = sanitizeDeviceId(deviceId)
        return try {
            val uid = requireUserId(userId)
            db.collection("users")
                .document(uid)
                .collection("tv_devices")
                .document(sanitizedId)
                .update(
                    mapOf(
                        "online" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Publica la lista de apps abribles del TV para que el control remoto las muestre. */
    suspend fun updateInstalledApps(
        userId: String,
        deviceId: String,
        apps: List<TvInstalledApp>
    ): Result<Unit> {
        val sanitizedId = sanitizeDeviceId(deviceId)
        return try {
            val uid = requireUserId(userId)
            val payload = apps.take(MAX_INSTALLED_APPS).map {
                mapOf("packageName" to it.packageName.take(150), "label" to it.label.take(60))
            }
            db.collection("users")
                .document(uid)
                .collection("tv_devices")
                .document(sanitizedId)
                .update(
                    mapOf(
                        "installedApps" to payload,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Guarda el token FCM del TV para que la Cloud Function pueda despertarlo con un push.
     * Requiere que el documento del dispositivo ya exista (lo crea el heartbeat).
     */
    suspend fun updateFcmToken(userId: String, deviceId: String, token: String): Result<Unit> {
        val sanitizedId = sanitizeDeviceId(deviceId)
        return try {
            val uid = requireUserId(userId)
            db.collection("users")
                .document(uid)
                .collection("tv_devices")
                .document(sanitizedId)
                .update(
                    mapOf(
                        "fcmToken" to token,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun sanitizeDeviceId(raw: String): String {
        val cleaned = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(64)
        return cleaned.ifBlank { "tcl_device_default" }
    }

    companion object {
        /** Debe coincidir con el límite de firestore.rules. */
        const val MAX_INSTALLED_APPS = 200
        private val ALLOWED_SOURCES = setOf(
            "alexa_cloud",
            "remote_app",
            "voice_simulator",
            "local_http"
        )
    }
}

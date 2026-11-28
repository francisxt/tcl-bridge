package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class CloudCommandStatus(val value: String) {
    PENDING("PENDING"),
    EXECUTED("EXECUTED"),
    NOT_INSTALLED("NOT_INSTALLED"),
    FAILED("FAILED");

    companion object {
        fun fromRaw(raw: String?): CloudCommandStatus {
            return entries.firstOrNull { it.value == raw } ?: FAILED
        }
    }
}

enum class DeviceRole(val value: String, val labelEs: String) {
    TV_RECEIVER("TV_RECEIVER", "Televisor TCL (Receptor)"),
    REMOTE_CONTROLLER("REMOTE_CONTROLLER", "Control Remoto (Emisor)");

    companion object {
        fun fromRaw(raw: String?): DeviceRole {
            return entries.firstOrNull { it.value == raw } ?: TV_RECEIVER
        }
    }
}

@Keep
@IgnoreExtraProperties
data class CloudTvCommand(
    @DocumentId val id: String = "",
    val userId: String = "",
    val phrase: String = "",
    val actionCode: String? = null,
    val query: String? = null,
    val source: String = "remote_app",
    val status: String = CloudCommandStatus.PENDING.value,
    val resultMessage: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedStatus(): CloudCommandStatus = CloudCommandStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class CloudTvDevice(
    @DocumentId val id: String = "",
    val userId: String = "",
    val deviceName: String = "",
    val deviceRole: String = DeviceRole.TV_RECEIVER.value,
    val online: Boolean = false,
    /** Apps abribles instaladas en el TV (las publica el propio TV). */
    val installedApps: List<TvInstalledApp> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedRole(): DeviceRole = DeviceRole.fromRaw(deviceRole)

    /**
     * true si el dispositivo está marcado online Y envió heartbeat recientemente.
     * Si TCL/Android mata la app del TV, `online` queda en true pero `updatedAt` envejece.
     */
    fun isAlive(nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (!online) return false
        val lastSeen = updatedAt?.toDate()?.time ?: return false
        return nowMillis - lastSeen < HEARTBEAT_STALE_MS
    }

    companion object {
        /** El TV envía heartbeat cada 60 s; se da margen para 2 latidos perdidos + red. */
        const val HEARTBEAT_INTERVAL_MS = 60_000L
        const val HEARTBEAT_STALE_MS = 150_000L
    }
}

/** App instalada en el TV que se puede abrir desde el control remoto. */
@Keep
@IgnoreExtraProperties
data class TvInstalledApp(
    val packageName: String = "",
    val label: String = ""
)

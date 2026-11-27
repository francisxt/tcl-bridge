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
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedRole(): DeviceRole = DeviceRole.fromRaw(deviceRole)
}

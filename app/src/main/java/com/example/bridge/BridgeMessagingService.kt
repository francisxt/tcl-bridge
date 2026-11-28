package com.example.bridge

import android.util.Log
import com.example.data.BridgeSettingsRepository
import com.example.data.CloudBridgeRepository
import com.example.data.DeviceRole
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Recibe el push que envía la Cloud Function `wakeTvOnCommand` cuando se crea un comando.
 *
 * Google Play services (que TCL nunca cierra) entrega el mensaje y Android levanta el
 * proceso de la app aunque TGuard lo haya matado. Aquí solo hay que arrancar el puente:
 * al conectarse a Firestore procesa todos los comandos PENDING.
 */
class BridgeMessagingService : FirebaseMessagingService() {

    override fun onMessageReceived(message: RemoteMessage) {
        if (message.data[KEY_TYPE] != TYPE_COMMAND) return
        Log.i(TAG, "Push de comando recibido (${message.data[KEY_COMMAND_ID]})")
        BridgeAutoStart.startIfConfigured(this)
    }

    override fun onNewToken(token: String) {
        val uid = Firebase.auth.currentUser?.uid ?: return
        val appContext = applicationContext
        scope.launch {
            val settings = BridgeSettingsRepository(appContext).ensureInitialized(DeviceRole.TV_RECEIVER)
            val role = DeviceRole.fromRaw(settings.preferredRole)
            if (role != DeviceRole.TV_RECEIVER) return@launch
            val db = FirebaseFirestore.getInstance(appContext.getString(R.string.firestore_database_id))
            CloudBridgeRepository(db).updateFcmToken(uid, settings.deviceId, token)
                .onFailure { Log.w(TAG, "No se pudo guardar el token FCM nuevo", it) }
        }
    }

    companion object {
        private const val TAG = "BridgeFcm"
        private const val KEY_TYPE = "type"
        private const val KEY_COMMAND_ID = "commandId"
        private const val TYPE_COMMAND = "tv_command"
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}

package com.example.bridge

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.data.BridgeSettingsRepository
import com.example.data.DeviceRole
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Arranca el puente sin que el usuario abra la app: al encender el TV, al actualizar la app
 * o cuando Android vuelve a enlazar el servicio de accesibilidad tras un kill.
 * Solo lo hace si hay sesión iniciada y este dispositivo está configurado como televisor.
 */
object BridgeAutoStart {
    private const val TAG = "BridgeAutoStart"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun startIfConfigured(context: Context, onDone: () -> Unit = {}) {
        val appContext = context.applicationContext
        scope.launch {
            try {
                if (Firebase.auth.currentUser == null) {
                    Log.i(TAG, "Sin sesión iniciada: no se arranca el puente")
                    BridgeWakeup.cancel(appContext)
                    return@launch
                }
                val settings = BridgeSettingsRepository(appContext).settingsFlow.first()
                val role = if (settings.preferredRole.isBlank()) {
                    DeviceRole.TV_RECEIVER
                } else {
                    DeviceRole.fromRaw(settings.preferredRole)
                }
                if (role != DeviceRole.TV_RECEIVER) {
                    Log.i(TAG, "Dispositivo configurado como control remoto: no se arranca el puente")
                    BridgeWakeup.cancel(appContext)
                    return@launch
                }
                // Mantener la cadena del despertador aunque el puente ya esté corriendo.
                BridgeWakeup.schedule(appContext)
                if (BridgeServiceController.runtimeState.value.isServiceRunning) return@launch
                Log.i(TAG, "Arrancando puente automáticamente")
                BridgeServiceController.start(appContext, startLocalHttp = true)
            } catch (e: Exception) {
                Log.w(TAG, "No se pudo arrancar el puente automáticamente", e)
            } finally {
                onDone()
            }
        }
    }
}

/** Arranca el puente al encender el TV y después de cada actualización de la app. */
class BridgeBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            "android.intent.action.QUICKBOOT_POWERON" -> {
                val pending = goAsync()
                BridgeAutoStart.startIfConfigured(context) { pending.finish() }
            }
        }
    }
}

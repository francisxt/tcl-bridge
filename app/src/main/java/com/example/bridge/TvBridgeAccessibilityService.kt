package com.example.bridge

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.text.TextUtils
import android.util.Log
import android.view.accessibility.AccessibilityEvent

/**
 * Servicio de accesibilidad del puente.
 *
 * Mientras esté habilitado por el usuario (Ajustes > Accesibilidad), Android lo mantiene
 * enlazado por el sistema. Eso exime a la app de las restricciones de "abrir actividades
 * desde segundo plano" (Android 10+), por lo que los comandos de Alexa pueden abrir
 * YouTube/Netflix aunque TCL Voice Bridge no esté en primer plano. Además permite
 * acciones globales como ir a Inicio o Atrás.
 */
class TvBridgeAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        Log.i(TAG, "Accessibility service connected")
        // Android vuelve a enlazar este servicio tras un kill o al encender el TV:
        // aprovechamos para levantar también el puente de Alexa.
        BridgeAutoStart.startIfConfigured(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        Log.i(TAG, "Accessibility service unbound")
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    companion object {
        private const val TAG = "TvBridgeA11y"

        @Volatile
        var instance: TvBridgeAccessibilityService? = null
            private set

        /** true si el servicio está conectado ahora mismo (el sistema lo enlazó). */
        val isConnected: Boolean
            get() = instance != null

        /** true si el usuario lo habilitó en Ajustes > Accesibilidad. */
        fun isEnabledInSettings(context: Context): Boolean {
            val expected = ComponentName(context, TvBridgeAccessibilityService::class.java)
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return isConnected
            val splitter = TextUtils.SimpleStringSplitter(':').apply { setString(enabled) }
            for (component in splitter) {
                if (ComponentName.unflattenFromString(component) == expected) return true
            }
            return isConnected
        }

        fun performGlobal(action: Int): Boolean =
            instance?.performGlobalAction(action) ?: false
    }
}

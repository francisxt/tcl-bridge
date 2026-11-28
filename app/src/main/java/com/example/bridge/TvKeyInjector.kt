package com.example.bridge

import android.accessibilityservice.AccessibilityService
import android.os.Build
import android.view.KeyEvent

/**
 * Teclas que la app del TV puede ejecutar por sí misma cuando llegan por Firebase
 * (p. ej. "atrás" dicho a Alexa), usando el servicio de accesibilidad:
 *  - Atrás e Inicio: siempre.
 *  - Flechas y OK: solo en Android 13+ (GLOBAL_ACTION_DPAD_*).
 *
 * En Android 11 las flechas, OK y encendido se envían desde el teléfono por el control
 * directo (servicio Android TV Remote del TV, ver com.example.atvremote.AtvRemote),
 * sin necesidad de depuración.
 */
object TvKeyInjector {

    /** Devuelve true si la tecla se envió. */
    fun send(keyCode: Int): Boolean {
        val globalAction = when (keyCode) {
            KeyEvent.KEYCODE_BACK -> AccessibilityService.GLOBAL_ACTION_BACK
            KeyEvent.KEYCODE_HOME -> AccessibilityService.GLOBAL_ACTION_HOME
            else -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                when (keyCode) {
                    KeyEvent.KEYCODE_DPAD_UP -> AccessibilityService.GLOBAL_ACTION_DPAD_UP
                    KeyEvent.KEYCODE_DPAD_DOWN -> AccessibilityService.GLOBAL_ACTION_DPAD_DOWN
                    KeyEvent.KEYCODE_DPAD_LEFT -> AccessibilityService.GLOBAL_ACTION_DPAD_LEFT
                    KeyEvent.KEYCODE_DPAD_RIGHT -> AccessibilityService.GLOBAL_ACTION_DPAD_RIGHT
                    KeyEvent.KEYCODE_DPAD_CENTER -> AccessibilityService.GLOBAL_ACTION_DPAD_CENTER
                    else -> null
                }
            } else {
                null
            }
        } ?: return false
        return TvBridgeAccessibilityService.performGlobal(globalAction)
    }
}

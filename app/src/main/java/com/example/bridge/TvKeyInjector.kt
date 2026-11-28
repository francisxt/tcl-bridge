package com.example.bridge

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.os.Build
import android.util.Log
import android.view.KeyEvent
import dadb.AdbKeyPair
import dadb.Dadb
import java.io.File
import java.util.concurrent.Executors

/**
 * Envía teclas del control (flechas, OK, Atrás, apagar) al app que esté en primer plano en el TV.
 *
 * Android no permite a una app normal inyectar teclas en otras apps. Estrategias, en orden:
 *  1. Servicio de accesibilidad: Atrás siempre; flechas y OK solo en Android 13+
 *     (GLOBAL_ACTION_DPAD_*).
 *  2. Depuración de red del propio TV (adb en 127.0.0.1:5555) con `input keyevent`.
 *     La primera vez el TV muestra "¿Permitir depuración?": hay que aceptar con
 *     "Permitir siempre". Requiere tener activada la depuración de red/USB.
 */
object TvKeyInjector {
    private const val TAG = "TvKeyInjector"
    private const val ADB_HOST = "127.0.0.1"
    private const val ADB_PORT = 5555
    private const val ADB_TIMEOUT_MS = 8_000

    /** Un solo hilo: las teclas se envían en orden y nunca en el hilo principal. */
    private val adbExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "tv-key-injector").apply { isDaemon = true }
    }

    @Volatile
    private var dadb: Dadb? = null

    /** Último error de ADB, para explicarlo en el historial del siguiente comando. */
    @Volatile
    var lastAdbError: String? = null
        private set

    /**
     * Intenta enviar la tecla. Devuelve un texto que describe cómo se envió, o null si
     * quedó encolada para ADB (el resultado real se registra en el log).
     */
    fun send(context: Context, keyCode: Int): String? {
        sendViaAccessibility(keyCode)?.let { return it }
        val appContext = context.applicationContext
        adbExecutor.execute { sendViaAdb(appContext, keyCode) }
        return null
    }

    private fun sendViaAccessibility(keyCode: Int): String? {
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
        } ?: return null
        return if (TvBridgeAccessibilityService.performGlobal(globalAction)) "accesibilidad" else null
    }

    private fun sendViaAdb(context: Context, keyCode: Int) {
        // Reintenta una vez con conexión nueva por si la anterior se cerró (p. ej. tras un kill).
        repeat(2) { attempt ->
            try {
                val connection = connection(context)
                val response = connection.shell("input keyevent $keyCode")
                if (response.exitCode == 0) {
                    lastAdbError = null
                    return
                }
                lastAdbError = "input keyevent falló (${response.exitCode}): ${response.allOutput.take(120)}"
                Log.w(TAG, lastAdbError!!)
                return
            } catch (e: Exception) {
                closeConnection()
                lastAdbError = if (attempt == 0) null else describe(e)
                if (attempt == 1) Log.w(TAG, "No se pudo enviar la tecla $keyCode por ADB", e)
            }
        }
    }

    @Synchronized
    private fun connection(context: Context): Dadb {
        dadb?.let { return it }
        val keyPair = loadOrCreateKeyPair(context)
        return Dadb.create(
            host = ADB_HOST,
            port = ADB_PORT,
            keyPair = keyPair,
            connectTimeout = ADB_TIMEOUT_MS,
            // Margen para que el usuario acepte "¿Permitir depuración?" la primera vez.
            socketTimeout = 30_000
        ).also { dadb = it }
    }

    @Synchronized
    private fun closeConnection() {
        try {
            dadb?.close()
        } catch (_: Exception) {
        }
        dadb = null
    }

    private fun loadOrCreateKeyPair(context: Context): AdbKeyPair {
        val dir = File(context.filesDir, "adb")
        val privateKey = File(dir, "adbkey")
        val publicKey = File(dir, "adbkey.pub")
        if (!privateKey.exists() || !publicKey.exists()) {
            AdbKeyPair.generate(privateKey, publicKey)
        }
        return AdbKeyPair.read(privateKey, publicKey)
    }

    private fun describe(e: Exception): String {
        val msg = e.message.orEmpty()
        return when {
            msg.contains("refused", ignoreCase = true) ->
                "La depuración de red del TV está desactivada (Opciones de desarrollador)."
            e is java.net.SocketTimeoutException ->
                "Acepta \"¿Permitir depuración?\" en el TV con \"Permitir siempre\"."
            else -> "Error de ADB: ${e.javaClass.simpleName} ${msg.take(80)}"
        }
    }
}

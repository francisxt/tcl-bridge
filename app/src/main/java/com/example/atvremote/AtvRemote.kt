package com.example.atvremote

import android.content.Context
import android.os.Build
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.IOException
import java.io.OutputStream
import java.net.InetSocketAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import javax.net.ssl.SSLSocket

/** Estado del control directo (teléfono → servicio Android TV Remote del TV). */
data class AtvRemoteState(
    val pairedHost: String? = null,
    val connection: Connection = Connection.DISCONNECTED,
    /** null = desconocido; el TV lo informa al conectar (remote_start). */
    val tvIsOn: Boolean? = null,
    val lastError: String? = null
) {
    enum class Connection { DISCONNECTED, CONNECTING, CONNECTED }

    val isPaired: Boolean get() = pairedHost != null
}

/**
 * Cliente del protocolo Android TV Remote v2 (el mismo que usan la app Google TV y Unimote).
 * El teléfono habla directo con el TV por Wi‑Fi: no necesita depuración ni la app del TV abierta.
 *
 * Puerto 6466, TLS con el certificado vinculado en [AtvPairingSession].
 */
object AtvRemote {
    private const val TAG = "AtvRemote"
    const val REMOTE_PORT = 6466
    private const val PREFS = "atv_remote"
    private const val KEY_HOST = "paired_host"

    // Mensaje RemoteMessage
    private const val F_CONFIGURE = 1
    private const val F_SET_ACTIVE = 2
    private const val F_ERROR = 3
    private const val F_PING_REQUEST = 8
    private const val F_PING_RESPONSE = 9
    private const val F_KEY_INJECT = 10
    private const val F_START = 40
    private const val DIRECTION_SHORT = 3L

    // Funciones pedidas: PING | KEY | POWER | VOLUME | APP_LINK
    private const val FEATURES = 1L or 2L or 32L or 64L or 512L

    private val _state = MutableStateFlow(AtvRemoteState())
    val state: StateFlow<AtvRemoteState> = _state.asStateFlow()

    private lateinit var appContext: Context
    private val lock = Any()
    private var socket: SSLSocket? = null
    private var output: OutputStream? = null
    private var activeFeatures = FEATURES
    @Volatile private var ready = CountDownLatch(1)

    fun init(context: Context) {
        if (::appContext.isInitialized) return
        appContext = context.applicationContext
        val host = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_HOST, null)
        _state.update { it.copy(pairedHost = host) }
    }

    /** Guarda el TV tras una vinculación correcta. */
    fun onPaired(host: String) {
        appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_HOST, host).apply()
        disconnect()
        _state.update { it.copy(pairedHost = host, lastError = null) }
    }

    /** Olvida el TV (habrá que volver a vincular). */
    fun forget() {
        disconnect()
        appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_HOST).apply()
        _state.value = AtvRemoteState()
    }

    /**
     * Envía una tecla (KeyEvent.KEYCODE_*). Bloqueante: llamar desde un hilo de fondo.
     * Conecta si hace falta. Lanza [IOException] con un mensaje legible si falla.
     */
    fun sendKey(keyCode: Int) {
        val payload = ProtoWriter()
            .message(F_KEY_INJECT) {
                varint(1, keyCode.toLong())
                varint(2, DIRECTION_SHORT)
            }
            .toByteArray()
        // Un reintento con conexión nueva por si la anterior se había cortado.
        try {
            write(ensureConnected(), payload)
        } catch (e: IOException) {
            disconnect()
            write(ensureConnected(), payload)
        }
    }

    fun disconnect() {
        synchronized(lock) {
            try {
                socket?.close()
            } catch (_: Exception) {
            }
            socket = null
            output = null
        }
        _state.update { it.copy(connection = AtvRemoteState.Connection.DISCONNECTED) }
    }

    private fun ensureConnected(): OutputStream {
        synchronized(lock) {
            output?.let { if (socket?.isClosed == false) return it }
        }
        val host = _state.value.pairedHost ?: throw IOException("Primero vincula el control con tu TV")
        _state.update { it.copy(connection = AtvRemoteState.Connection.CONNECTING) }
        val certificate = RemoteCertificate.loadOrCreate(appContext)
        val newSocket = certificate.sslContext().socketFactory.createSocket() as SSLSocket
        try {
            newSocket.connect(InetSocketAddress(host, REMOTE_PORT), 5_000)
            newSocket.soTimeout = 0 // el lector espera pings indefinidamente
            newSocket.startHandshake()
        } catch (e: Exception) {
            try {
                newSocket.close()
            } catch (_: Exception) {
            }
            val message = if (e is SSLException) {
                "El TV rechazó la conexión: vuelve a vincular el control"
            } else {
                "No se pudo conectar con el TV ($host). ¿Está encendido y en la misma Wi‑Fi?"
            }
            _state.update { it.copy(connection = AtvRemoteState.Connection.DISCONNECTED, lastError = message) }
            throw IOException(message, e)
        }
        val latch = CountDownLatch(1)
        synchronized(lock) {
            socket = newSocket
            output = newSocket.outputStream
            ready = latch
        }
        Thread({ readLoop(newSocket) }, "atv-remote-reader").apply { isDaemon = true }.start()
        // Esperar el saludo (configure/set_active) antes de mandar teclas.
        if (!latch.await(5, TimeUnit.SECONDS)) {
            disconnect()
            val message = "El TV no respondió. Si cambiaste de TV o lo restableciste, vuelve a vincular."
            _state.update { it.copy(lastError = message) }
            throw IOException(message)
        }
        _state.update { it.copy(connection = AtvRemoteState.Connection.CONNECTED, lastError = null) }
        return synchronized(lock) { output } ?: throw IOException("Conexión cerrada")
    }

    private fun write(out: OutputStream, payload: ByteArray) {
        synchronized(lock) { ProtoFraming.write(out, payload) }
    }

    private fun readLoop(s: SSLSocket) {
        try {
            val input = s.inputStream
            while (!s.isClosed) {
                val msg = ProtoMessage.parse(ProtoFraming.read(input))
                handle(msg)
            }
        } catch (e: Exception) {
            if (socket === s) Log.i(TAG, "Conexión con el TV cerrada: ${e.message}")
        } finally {
            synchronized(lock) {
                if (socket === s) {
                    socket = null
                    output = null
                }
            }
            if (_state.value.connection != AtvRemoteState.Connection.DISCONNECTED) {
                _state.update { it.copy(connection = AtvRemoteState.Connection.DISCONNECTED) }
            }
        }
    }

    private fun handle(msg: ProtoMessage) {
        val out = synchronized(lock) { output } ?: return
        when {
            msg.has(F_CONFIGURE) -> {
                val serverFeatures = msg.message(F_CONFIGURE)?.varint(1) ?: FEATURES
                activeFeatures = FEATURES and serverFeatures
                write(out, ProtoWriter().message(F_CONFIGURE) {
                    varint(1, activeFeatures)
                    message(2) {
                        string(1, Build.MODEL ?: "Android")
                        string(2, Build.MANUFACTURER ?: "Android")
                        varint(3, 1)
                        string(4, "1")
                        string(5, "atvremote")
                        string(6, "1.0.0")
                    }
                }.toByteArray())
            }
            msg.has(F_SET_ACTIVE) -> {
                write(out, ProtoWriter().message(F_SET_ACTIVE) { varint(1, activeFeatures) }.toByteArray())
                ready.countDown()
            }
            msg.has(F_PING_REQUEST) -> {
                val value = msg.message(F_PING_REQUEST)?.varint(1) ?: 0L
                write(out, ProtoWriter().message(F_PING_RESPONSE) { varint(1, value) }.toByteArray())
            }
            msg.has(F_START) -> {
                val started = (msg.message(F_START)?.varint(1) ?: 0L) != 0L
                _state.update { it.copy(tvIsOn = started) }
                ready.countDown()
            }
            msg.has(F_ERROR) -> Log.w(TAG, "El TV informó un error del control remoto")
        }
    }
}

package com.example.atvremote

import android.content.Context
import java.io.Closeable
import java.io.IOException
import java.math.BigInteger
import java.net.InetSocketAddress
import java.security.MessageDigest
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPublicKey
import javax.net.ssl.SSLSocket

/**
 * Vinculación con el servicio Android TV Remote del televisor (puerto 6467, protocolo "polo").
 *
 * 1. [start]: se conecta y negocia; el TV muestra un código hexadecimal de 6 caracteres.
 * 2. [finish]: con ese código se calcula el secreto (SHA-256 de ambos certificados + código).
 * Después el TV confía en el certificado del teléfono para el puerto 6466 (control).
 *
 * Métodos bloqueantes: llamar fuera del hilo principal.
 */
class AtvPairingSession private constructor(
    private val socket: SSLSocket,
    private val certificate: RemoteCertificate
) : Closeable {

    /** Envía el código mostrado en el TV. Lanza [IOException] con un mensaje legible si falla. */
    fun finish(rawCode: String) {
        val code = rawCode.trim().uppercase()
        if (!CODE_REGEX.matches(code)) throw IOException("El código debe tener 6 caracteres (0-9, A-F)")

        val server = socket.session.peerCertificates.firstOrNull() as? X509Certificate
            ?: throw IOException("El TV no envió su certificado")
        val serverKey = server.publicKey as? RSAPublicKey
            ?: throw IOException("Certificado del TV no compatible")
        val clientKey = certificate.publicKey

        val digest = MessageDigest.getInstance("SHA-256").run {
            update(clientKey.modulus.unsignedBytes())
            update(clientKey.publicExponent.unsignedBytes())
            update(serverKey.modulus.unsignedBytes())
            update(serverKey.publicExponent.unsignedBytes())
            update(hexToBytes(code.substring(2)))
            digest()
        }
        // El primer byte del hash debe coincidir con los 2 primeros caracteres del código.
        if ((digest[0].toInt() and 0xFF) != code.substring(0, 2).toInt(16)) {
            throw IOException("Código incorrecto, revisa lo que muestra el TV")
        }
        send { message(FIELD_SECRET) { bytes(1, digest) } }
        val reply = receive()
        if (!reply.has(FIELD_SECRET_ACK)) throw IOException("El TV no confirmó la vinculación")
    }

    override fun close() {
        try {
            socket.close()
        } catch (_: Exception) {
        }
    }

    private fun send(body: ProtoWriter.() -> Unit) {
        val msg = ProtoWriter()
            .varint(1, PROTOCOL_VERSION)
            .varint(2, STATUS_OK)
            .apply(body)
            .toByteArray()
        ProtoFraming.write(socket.outputStream, msg)
    }

    private fun receive(): ProtoMessage {
        val msg = ProtoMessage.parse(ProtoFraming.read(socket.inputStream))
        when (val status = msg.varint(2) ?: STATUS_OK) {
            STATUS_OK -> Unit
            STATUS_BAD_SECRET -> throw IOException("Código incorrecto, inténtalo de nuevo")
            else -> throw IOException("El TV rechazó la vinculación (estado $status)")
        }
        return msg
    }

    companion object {
        const val PAIRING_PORT = 6467
        private const val PROTOCOL_VERSION = 2L
        private const val STATUS_OK = 200L
        private const val STATUS_BAD_SECRET = 402L
        private const val FIELD_PAIRING_REQUEST = 10
        private const val FIELD_PAIRING_REQUEST_ACK = 11
        private const val FIELD_OPTIONS = 20
        private const val FIELD_CONFIGURATION = 30
        private const val FIELD_CONFIGURATION_ACK = 31
        private const val FIELD_SECRET = 40
        private const val FIELD_SECRET_ACK = 41
        private const val ENCODING_HEXADECIMAL = 3L
        private const val ROLE_INPUT = 1L
        private const val SYMBOL_LENGTH = 6L
        private val CODE_REGEX = Regex("^[0-9A-F]{6}$")

        /** Conecta y pide la vinculación. Al volver, el TV ya está mostrando el código. */
        fun start(context: Context, host: String, clientName: String): AtvPairingSession {
            val certificate = RemoteCertificate.loadOrCreate(context)
            val socket = certificate.sslContext().socketFactory.createSocket() as SSLSocket
            try {
                socket.connect(InetSocketAddress(host, PAIRING_PORT), 6_000)
                socket.soTimeout = 120_000 // tiempo para que el usuario escriba el código
                socket.startHandshake()
            } catch (e: Exception) {
                socket.close()
                throw IOException("No se pudo conectar con el TV en $host (¿misma red Wi‑Fi?)", e)
            }
            val session = AtvPairingSession(socket, certificate)
            try {
                session.send {
                    message(FIELD_PAIRING_REQUEST) {
                        string(1, "atvremote")
                        string(2, clientName)
                    }
                }
                session.expect(FIELD_PAIRING_REQUEST_ACK)
                session.send {
                    message(FIELD_OPTIONS) {
                        message(1) { varint(1, ENCODING_HEXADECIMAL); varint(2, SYMBOL_LENGTH) }
                        varint(3, ROLE_INPUT)
                    }
                }
                session.expect(FIELD_OPTIONS)
                session.send {
                    message(FIELD_CONFIGURATION) {
                        message(1) { varint(1, ENCODING_HEXADECIMAL); varint(2, SYMBOL_LENGTH) }
                        varint(2, ROLE_INPUT)
                    }
                }
                session.expect(FIELD_CONFIGURATION_ACK)
            } catch (e: Exception) {
                session.close()
                throw if (e is IOException) e else IOException("Error al vincular: ${e.message}", e)
            }
            return session
        }

        private fun AtvPairingSession.expect(field: Int) {
            val msg = receive()
            if (!msg.has(field)) throw IOException("Respuesta inesperada del TV durante la vinculación")
        }

        private fun BigInteger.unsignedBytes(): ByteArray {
            val bytes = toByteArray()
            return if (bytes.size > 1 && bytes[0] == 0.toByte()) bytes.copyOfRange(1, bytes.size) else bytes
        }

        private fun hexToBytes(hex: String): ByteArray =
            ByteArray(hex.length / 2) { i -> hex.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
    }
}

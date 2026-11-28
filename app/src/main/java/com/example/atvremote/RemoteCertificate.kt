package com.example.atvremote

import android.content.Context
import java.io.ByteArrayOutputStream
import java.io.File
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPublicKey
import java.security.spec.PKCS8EncodedKeySpec
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * Identidad TLS del teléfono ante el servicio Android TV Remote del televisor.
 * El TV recuerda este certificado al vincular; se guarda en filesDir para no tener
 * que volver a vincular.
 */
internal class RemoteCertificate private constructor(
    val privateKey: PrivateKey,
    val certificate: X509Certificate
) {
    val publicKey: RSAPublicKey get() = certificate.publicKey as RSAPublicKey

    /** SSLContext con este certificado de cliente. Confía en el certificado autofirmado del TV. */
    fun sslContext(): SSLContext {
        val keyStore = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
            load(null, null)
            setKeyEntry("atvremote", privateKey, KEY_PASSWORD, arrayOf(certificate))
        }
        val kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply {
            init(keyStore, KEY_PASSWORD)
        }
        return SSLContext.getInstance("TLS").apply {
            init(kmf.keyManagers, arrayOf<TrustManager>(TrustTvCertificate), SecureRandom())
        }
    }

    companion object {
        private val KEY_PASSWORD = CharArray(0)

        fun loadOrCreate(context: Context): RemoteCertificate {
            val dir = File(context.filesDir, "atvremote").apply { mkdirs() }
            val keyFile = File(dir, "client.key")
            val certFile = File(dir, "client.crt")
            if (keyFile.exists() && certFile.exists()) {
                try {
                    val key = KeyFactory.getInstance("RSA")
                        .generatePrivate(PKCS8EncodedKeySpec(keyFile.readBytes()))
                    val cert = CertificateFactory.getInstance("X.509")
                        .generateCertificate(certFile.inputStream()) as X509Certificate
                    return RemoteCertificate(key, cert)
                } catch (_: Exception) {
                    // Archivos dañados: se regeneran (habrá que volver a vincular).
                }
            }
            val keyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.genKeyPair()
            val der = SelfSignedCertificate.build(keyPair.public.encoded, keyPair.private, "atvremote")
            val cert = CertificateFactory.getInstance("X.509")
                .generateCertificate(der.inputStream()) as X509Certificate
            keyFile.writeBytes(keyPair.private.encoded)
            certFile.writeBytes(der)
            return RemoteCertificate(keyPair.private, cert)
        }

        fun delete(context: Context) {
            File(context.filesDir, "atvremote").deleteRecursively()
        }
    }
}

/** El TV usa un certificado autofirmado; la seguridad la da la vinculación con código. */
private object TrustTvCertificate : X509TrustManager {
    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
}

/** Certificado X.509 v3 autofirmado (SHA256withRSA) codificado a mano en DER. */
private object SelfSignedCertificate {
    private val SHA256_WITH_RSA_OID = byteArrayOf(0x2A, 0x86.toByte(), 0x48, 0x86.toByte(), 0xF7.toByte(), 0x0D, 0x01, 0x01, 0x0B)
    private val COMMON_NAME_OID = byteArrayOf(0x55, 0x04, 0x03)

    fun build(subjectPublicKeyInfo: ByteArray, privateKey: PrivateKey, commonName: String): ByteArray {
        val algorithm = seq(tlv(0x06, SHA256_WITH_RSA_OID), byteArrayOf(0x05, 0x00))
        val name = seq(set(seq(tlv(0x06, COMMON_NAME_OID), tlv(0x0C, commonName.toByteArray(Charsets.UTF_8)))))
        val now = System.currentTimeMillis()
        val validity = seq(
            utcTime(Date(now - 24L * 3600 * 1000)),
            utcTime(Date(now + 20L * 365 * 24 * 3600 * 1000)) // 20 años (UTCTime vale hasta 2049)
        )
        val serial = BigInteger(64, SecureRandom()).abs().add(BigInteger.ONE)
        val tbs = seq(
            tlv(0xA0, tlv(0x02, byteArrayOf(0x02))), // [0] versión v3
            tlv(0x02, serial.toByteArray()),
            algorithm,
            name,
            validity,
            name,
            subjectPublicKeyInfo
        )
        val signature = Signature.getInstance("SHA256withRSA").run {
            initSign(privateKey)
            update(tbs)
            sign()
        }
        return seq(tbs, algorithm, tlv(0x03, byteArrayOf(0x00) + signature))
    }

    private fun utcTime(date: Date): ByteArray {
        val fmt = SimpleDateFormat("yyMMddHHmmss'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        return tlv(0x17, fmt.format(date).toByteArray(Charsets.US_ASCII))
    }

    private fun seq(vararg parts: ByteArray) = tlv(0x30, concat(parts))
    private fun set(vararg parts: ByteArray) = tlv(0x31, concat(parts))

    private fun concat(parts: Array<out ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        parts.forEach { out.write(it) }
        return out.toByteArray()
    }

    private fun tlv(tag: Int, value: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(tag)
        val len = value.size
        when {
            len < 0x80 -> out.write(len)
            len <= 0xFF -> { out.write(0x81); out.write(len) }
            len <= 0xFFFF -> { out.write(0x82); out.write(len shr 8); out.write(len and 0xFF) }
            else -> { out.write(0x83); out.write(len shr 16); out.write((len shr 8) and 0xFF); out.write(len and 0xFF) }
        }
        out.write(value)
        return out.toByteArray()
    }
}

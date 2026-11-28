package com.example.atvremote

import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream

/**
 * Codificador/decodificador protobuf mínimo para el protocolo Android TV Remote v2
 * (solo varints y campos length-delimited, que es todo lo que usan estos mensajes).
 */
internal class ProtoWriter {
    private val out = ByteArrayOutputStream()

    fun varint(field: Int, value: Long): ProtoWriter {
        writeRawVarint((field.toLong() shl 3) or 0L)
        writeRawVarint(value)
        return this
    }

    fun bytes(field: Int, value: ByteArray): ProtoWriter {
        writeRawVarint((field.toLong() shl 3) or 2L)
        writeRawVarint(value.size.toLong())
        out.write(value)
        return this
    }

    fun string(field: Int, value: String): ProtoWriter = bytes(field, value.toByteArray(Charsets.UTF_8))

    fun message(field: Int, build: ProtoWriter.() -> Unit): ProtoWriter =
        bytes(field, ProtoWriter().apply(build).toByteArray())

    fun toByteArray(): ByteArray = out.toByteArray()

    private fun writeRawVarint(value: Long) {
        var v = value
        while (true) {
            if (v and 0x7FL.inv() == 0L) {
                out.write(v.toInt())
                return
            }
            out.write(((v and 0x7F) or 0x80).toInt())
            v = v ushr 7
        }
    }
}

/** Campos de un mensaje: número de campo → lista de valores (Long para varint, ByteArray para bytes). */
internal class ProtoMessage(private val fields: Map<Int, List<Any>>) {
    fun has(field: Int): Boolean = fields.containsKey(field)
    fun varint(field: Int): Long? = fields[field]?.firstOrNull() as? Long
    fun bytes(field: Int): ByteArray? = fields[field]?.firstOrNull() as? ByteArray
    fun message(field: Int): ProtoMessage? = bytes(field)?.let { parse(it) }

    companion object {
        fun parse(data: ByteArray): ProtoMessage {
            val result = mutableMapOf<Int, MutableList<Any>>()
            var pos = 0
            fun readVarint(): Long {
                var shift = 0
                var value = 0L
                while (true) {
                    if (pos >= data.size) throw EOFException("varint truncado")
                    val b = data[pos++].toInt() and 0xFF
                    value = value or ((b and 0x7F).toLong() shl shift)
                    if (b and 0x80 == 0) return value
                    shift += 7
                }
            }
            while (pos < data.size) {
                val key = readVarint()
                val field = (key ushr 3).toInt()
                when ((key and 7).toInt()) {
                    0 -> result.getOrPut(field) { mutableListOf() }.add(readVarint())
                    2 -> {
                        val len = readVarint().toInt()
                        if (len < 0 || pos + len > data.size) throw EOFException("campo truncado")
                        result.getOrPut(field) { mutableListOf() }.add(data.copyOfRange(pos, pos + len))
                        pos += len
                    }
                    1 -> pos += 8 // fixed64 (no se usa, se ignora)
                    5 -> pos += 4 // fixed32 (no se usa, se ignora)
                    else -> throw IllegalStateException("wire type no soportado")
                }
            }
            return ProtoMessage(result)
        }
    }
}

/** Los mensajes van precedidos por su longitud como varint. */
internal object ProtoFraming {
    fun write(out: OutputStream, message: ByteArray) {
        var v = message.size.toLong()
        val header = ByteArrayOutputStream()
        while (true) {
            if (v and 0x7FL.inv() == 0L) {
                header.write(v.toInt()); break
            }
            header.write(((v and 0x7F) or 0x80).toInt())
            v = v ushr 7
        }
        out.write(header.toByteArray() + message)
        out.flush()
    }

    fun read(input: InputStream): ByteArray {
        var shift = 0
        var length = 0L
        while (true) {
            val b = input.read()
            if (b < 0) throw EOFException("conexión cerrada")
            length = length or ((b and 0x7F).toLong() shl shift)
            if (b and 0x80 == 0) break
            shift += 7
        }
        if (length > 1_000_000) throw IllegalStateException("mensaje demasiado grande")
        val buf = ByteArray(length.toInt())
        var read = 0
        while (read < buf.size) {
            val n = input.read(buf, read, buf.size - read)
            if (n < 0) throw EOFException("conexión cerrada")
            read += n
        }
        return buf
    }
}

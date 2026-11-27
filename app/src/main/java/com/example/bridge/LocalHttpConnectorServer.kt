package com.example.bridge

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.URL
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

class LocalHttpConnectorServer(
    private val scope: CoroutineScope,
    private val tokenProvider: () -> String,
    private val allowQueryTokenProvider: () -> Boolean,
    private val onCommandReceived: suspend (
        source: String,
        actionCode: String?,
        phrase: String?,
        query: String?
    ) -> CommandExecutionResult,
    private val onUnauthorizedAttempt: (source: String, detail: String) -> Unit
) {

    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null

    @Volatile
    var activePort: Int = -1
        private set

    fun start(port: Int): Result<Int> {
        stop()
        return try {
            val socket = ServerSocket(port).apply {
                reuseAddress = true
            }
            serverSocket = socket
            activePort = port

            acceptJob = scope.launch(Dispatchers.IO) {
                while (isActive && !socket.isClosed) {
                    try {
                        val client = socket.accept()
                        launch(Dispatchers.IO) {
                            handleClient(client)
                        }
                    } catch (_: SocketException) {
                        break
                    } catch (_: IOException) {
                        if (socket.isClosed) break
                    }
                }
            }
            Result.success(port)
        } catch (e: IOException) {
            activePort = -1
            Result.failure(e)
        }
    }

    fun stop() {
        acceptJob?.cancel()
        acceptJob = null
        try {
            serverSocket?.close()
        } catch (_: IOException) {
            // Ignore close errors
        }
        serverSocket = null
        activePort = -1
    }

    private suspend fun handleClient(socket: Socket) {
        val remoteIp = socket.inetAddress?.hostAddress ?: "desconocido"
        socket.use { client ->
            client.soTimeout = SOCKET_TIMEOUT_MS
            val input = BufferedInputStream(client.getInputStream())
            val output = BufferedOutputStream(client.getOutputStream())

            val request = parseHttpRequest(input) ?: run {
                writeJsonResponse(output, 400, "Bad Request", jsonError("Solicitud HTTP inválida"))
                return
            }

            if (request.path == "/health" && request.method == "GET") {
                val payload = JSONObject()
                    .put("status", "ok")
                    .put("service", "TCL Voice Bridge")
                    .put("port", activePort)
                    .toString()
                writeJsonResponse(output, 200, "OK", payload)
                return
            }

            if (request.path != "/api/command") {
                writeJsonResponse(output, 404, "Not Found", jsonError("Ruta no encontrada. Usa /api/command o /health"))
                return
            }

            if (request.method != "POST" && request.method != "GET") {
                writeJsonResponse(output, 405, "Method Not Allowed", jsonError("Usa GET o POST en /api/command"))
                return
            }

            val expectedToken = tokenProvider()
            val providedToken = extractToken(request, allowQueryTokenProvider())
            if (!isTokenValid(expectedToken, providedToken)) {
                onUnauthorizedAttempt("HTTP $remoteIp", "Token faltante o inválido")
                writeJsonResponse(
                    output,
                    401,
                    "Unauthorized",
                    jsonError("Token de autorización inválido. Envía Authorization: Bearer <token>")
                )
                return
            }

            val (actionCode, phrase, query) = extractCommandParams(request)
            if (actionCode.isNullOrBlank() && phrase.isNullOrBlank()) {
                writeJsonResponse(
                    output,
                    400,
                    "Bad Request",
                    jsonError("Falta 'action' o 'phrase' en la petición")
                )
                return
            }

            val result = onCommandReceived("HTTP $remoteIp", actionCode, phrase, query)
            val responseJson = JSONObject()
                .put("ok", result.success)
                .put("status", result.status.name.lowercase())
                .put("action", result.action?.code ?: JSONObject.NULL)
                .put("message", result.message)
                .toString()

            val httpCode = when (result.status) {
                CommandLogStatus.SUCCESS -> 200
                CommandLogStatus.NOT_INSTALLED -> 422
                CommandLogStatus.UNAUTHORIZED -> 401
                CommandLogStatus.ERROR -> 400
            }
            val reason = when (httpCode) {
                200 -> "OK"
                422 -> "Unprocessable Entity"
                401 -> "Unauthorized"
                else -> "Bad Request"
            }
            writeJsonResponse(output, httpCode, reason, responseJson)
        }
    }

    private fun extractToken(request: ParsedHttpRequest, allowQueryToken: Boolean): String? {
        val authHeader = request.headers["authorization"]
        if (!authHeader.isNullOrBlank() && authHeader.startsWith("Bearer ", ignoreCase = true)) {
            return authHeader.substring(7).trim()
        }
        val bridgeHeader = request.headers["x-bridge-token"]
        if (!bridgeHeader.isNullOrBlank()) {
            return bridgeHeader.trim()
        }
        if (allowQueryToken) {
            return request.queryParams["token"]?.trim()
        }
        return null
    }

    private fun isTokenValid(expected: String, provided: String?): Boolean {
        if (expected.isBlank() || provided.isNullOrBlank()) return false
        val expectedBytes = expected.toByteArray(StandardCharsets.UTF_8)
        val providedBytes = provided.toByteArray(StandardCharsets.UTF_8)
        return MessageDigest.isEqual(expectedBytes, providedBytes)
    }

    private fun extractCommandParams(request: ParsedHttpRequest): Triple<String?, String?, String?> {
        var action = request.queryParams["action"]
        var phrase = request.queryParams["phrase"]
        var query = request.queryParams["query"]

        if (request.body.isNotBlank()) {
            try {
                val json = JSONObject(request.body)
                if (action.isNullOrBlank() && json.has("action") && !json.isNull("action")) {
                    action = json.optString("action").takeIf { it.isNotBlank() }
                }
                if (phrase.isNullOrBlank() && json.has("phrase") && !json.isNull("phrase")) {
                    phrase = json.optString("phrase").takeIf { it.isNotBlank() }
                }
                if (query.isNullOrBlank() && json.has("query") && !json.isNull("query")) {
                    query = json.optString("query").takeIf { it.isNotBlank() }
                }
            } catch (_: Exception) {
                // Ignore malformed JSON; query params may still apply
            }
        }
        return Triple(action, phrase, query)
    }

    private fun parseHttpRequest(input: BufferedInputStream): ParsedHttpRequest? {
        val headerBytes = ByteArrayOutputStream()
        var matched = 0
        val delimiter = byteArrayOf('\r'.code.toByte(), '\n'.code.toByte(), '\r'.code.toByte(), '\n'.code.toByte())
        while (headerBytes.size() < MAX_HEADER_BYTES) {
            val b = input.read()
            if (b == -1) break
            headerBytes.write(b)
            if (b.toByte() == delimiter[matched]) {
                matched++
                if (matched == delimiter.size) break
            } else {
                matched = if (b.toByte() == delimiter[0]) 1 else 0
            }
        }

        val headerText = headerBytes.toString(StandardCharsets.UTF_8.name())
        val lines = headerText.split("\r\n").filter { it.isNotEmpty() }
        if (lines.isEmpty()) return null

        val requestLineParts = lines.first().split(" ")
        if (requestLineParts.size < 2) return null

        val method = requestLineParts[0].uppercase()
        val fullTarget = requestLineParts[1]
        val questionIdx = fullTarget.indexOf('?')
        val path = if (questionIdx >= 0) fullTarget.substring(0, questionIdx) else fullTarget
        val rawQuery = if (questionIdx >= 0) fullTarget.substring(questionIdx + 1) else ""
        val queryParams = parseQueryString(rawQuery)

        val headers = mutableMapOf<String, String>()
        for (i in 1 until lines.size) {
            val colonIdx = lines[i].indexOf(':')
            if (colonIdx > 0) {
                val key = lines[i].substring(0, colonIdx).trim().lowercase()
                val value = lines[i].substring(colonIdx + 1).trim()
                headers[key] = value
            }
        }

        val contentLength = headers["content-length"]?.toIntOrNull()?.coerceIn(0, MAX_BODY_BYTES) ?: 0
        val body = if (contentLength > 0) {
            val buffer = ByteArray(contentLength)
            var totalRead = 0
            while (totalRead < contentLength) {
                val read = input.read(buffer, totalRead, contentLength - totalRead)
                if (read == -1) break
                totalRead += read
            }
            String(buffer, 0, totalRead, StandardCharsets.UTF_8)
        } else {
            ""
        }

        return ParsedHttpRequest(
            method = method,
            path = path,
            queryParams = queryParams,
            headers = headers,
            body = body
        )
    }

    private fun parseQueryString(rawQuery: String): Map<String, String> {
        if (rawQuery.isBlank()) return emptyMap()
        val map = mutableMapOf<String, String>()
        rawQuery.split("&").forEach { pair ->
            if (pair.isNotBlank()) {
                val eqIdx = pair.indexOf('=')
                if (eqIdx > 0) {
                    val key = urlDecode(pair.substring(0, eqIdx)).lowercase()
                    val value = urlDecode(pair.substring(eqIdx + 1))
                    map[key] = value
                }
            }
        }
        return map
    }

    private fun urlDecode(value: String): String {
        return try {
            URLDecoder.decode(value, StandardCharsets.UTF_8.name())
        } catch (_: Exception) {
            value
        }
    }

    private fun writeJsonResponse(
        output: BufferedOutputStream,
        statusCode: Int,
        reason: String,
        jsonBody: String
    ) {
        val bodyBytes = jsonBody.toByteArray(StandardCharsets.UTF_8)
        val headers = buildString {
            append("HTTP/1.1 $statusCode $reason\r\n")
            append("Content-Type: application/json; charset=utf-8\r\n")
            append("Content-Length: ${bodyBytes.size}\r\n")
            append("X-Content-Type-Options: nosniff\r\n")
            append("Cache-Control: no-store\r\n")
            append("Connection: close\r\n\r\n")
        }
        try {
            output.write(headers.toByteArray(StandardCharsets.UTF_8))
            output.write(bodyBytes)
            output.flush()
        } catch (_: IOException) {
            // Client disconnected early
        }
    }

    private fun jsonError(message: String): String {
        return JSONObject()
            .put("ok", false)
            .put("error", message)
            .toString()
    }

    private data class ParsedHttpRequest(
        val method: String,
        val path: String,
        val queryParams: Map<String, String>,
        val headers: Map<String, String>,
        val body: String
    )

    companion object {
        private const val SOCKET_TIMEOUT_MS = 5000
        private const val MAX_HEADER_BYTES = 4096
        private const val MAX_BODY_BYTES = 4096

        fun getLocalIpv4Address(): String {
            return try {
                val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                val preferred = interfaces
                    .filter { it.isUp && !it.isLoopback && !it.isVirtual }
                    .flatMap { it.inetAddresses.toList() }
                    .filterIsInstance<Inet4Address>()
                    .firstOrNull { !it.isLoopbackAddress && !it.isLinkLocalAddress }
                preferred?.hostAddress ?: "127.0.0.1"
            } catch (_: Exception) {
                "127.0.0.1"
            }
        }

        suspend fun sendLoopbackCommand(
            port: Int,
            token: String,
            actionCode: String? = null,
            phrase: String? = null,
            query: String? = null
        ): Result<String> = withContext(Dispatchers.IO) {
            try {
                val url = URL("http://127.0.0.1:$port/api/command")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 3000
                    readTimeout = 4000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    setRequestProperty("Authorization", "Bearer $token")
                }

                val payload = JSONObject().apply {
                    if (!actionCode.isNullOrBlank()) put("action", actionCode)
                    if (!phrase.isNullOrBlank()) put("phrase", phrase)
                    if (!query.isNullOrBlank()) put("query", query)
                }.toString()

                conn.outputStream.use { os ->
                    os.write(payload.toByteArray(StandardCharsets.UTF_8))
                }

                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val responseText = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
                conn.disconnect()

                val parsedMessage = try {
                    val obj = JSONObject(responseText)
                    obj.optString("message").ifBlank { obj.optString("error", "HTTP $code") }
                } catch (_: Exception) {
                    "HTTP $code"
                }

                if (code in 200..299) {
                    Result.success(parsedMessage)
                } else {
                    Result.failure(IllegalStateException(parsedMessage))
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }
}

package com.example.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class AppRelease(
    val tag: String,
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val apkSizeBytes: Long,
    val notes: String
)

sealed interface UpdateCheckResult {
    data class Available(val release: AppRelease) : UpdateCheckResult
    data object UpToDate : UpdateCheckResult
    data class Failed(val message: String) : UpdateCheckResult
}

/**
 * Busca el último GitHub Release de [BuildConfig.UPDATE_REPO], descarga el APK y
 * lanza el instalador del sistema.
 *
 * Convención (la genera el workflow build-apk.yml): tag `v1.0.<versionCode>` con un
 * asset `.apk`. El repo debe ser público: la app no lleva ningún token.
 */
class AppUpdateManager(private val context: Context) {

    val currentVersionCode: Int = BuildConfig.VERSION_CODE
    val currentVersionName: String = BuildConfig.VERSION_NAME

    suspend fun checkForUpdate(): UpdateCheckResult = withContext(Dispatchers.IO) {
        val url = URL("https://api.github.com/repos/${BuildConfig.UPDATE_REPO}/releases/latest")
        val connection = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", USER_AGENT)
        }
        try {
            when (val code = connection.responseCode) {
                HttpURLConnection.HTTP_OK -> Unit
                HttpURLConnection.HTTP_NOT_FOUND -> return@withContext UpdateCheckResult.Failed(
                    "No se encontró ningún Release en ${BuildConfig.UPDATE_REPO} (¿el repositorio es privado o aún no hay releases?)"
                )
                HttpURLConnection.HTTP_FORBIDDEN, 429 -> return@withContext UpdateCheckResult.Failed(
                    "GitHub limitó las consultas temporalmente. Intenta de nuevo en unos minutos."
                )
                else -> return@withContext UpdateCheckResult.Failed("GitHub respondió HTTP $code")
            }
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val release = parseRelease(JSONObject(body))
                ?: return@withContext UpdateCheckResult.Failed(
                    "El último Release no tiene un APK o su tag no sigue el formato v1.0.<número>"
                )
            if (release.versionCode > currentVersionCode) {
                UpdateCheckResult.Available(release)
            } else {
                UpdateCheckResult.UpToDate
            }
        } catch (e: IOException) {
            UpdateCheckResult.Failed("Sin conexión con GitHub: ${e.message ?: e.javaClass.simpleName}")
        } catch (e: Exception) {
            UpdateCheckResult.Failed("Respuesta inválida de GitHub: ${e.message ?: e.javaClass.simpleName}")
        } finally {
            connection.disconnect()
        }
    }

    /** Descarga el APK a cache/updates y devuelve el archivo. [onProgress] recibe 0f..1f. */
    suspend fun download(release: AppRelease, onProgress: (Float) -> Unit): File =
        withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() } // limpia descargas anteriores
            val target = File(dir, "tcl-voice-bridge-${release.versionCode}.apk")
            val partial = File(dir, target.name + ".part")

            // HttpURLConnection sigue la redirección https -> https de GitHub al CDN.
            val connection = (URL(release.apkUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/octet-stream")
            }
            try {
                if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                    throw IOException("La descarga respondió HTTP ${connection.responseCode}")
                }
                val total = connection.contentLengthLong.takeIf { it > 0 } ?: release.apkSizeBytes
                connection.inputStream.use { input ->
                    partial.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var downloaded = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (total > 0) onProgress((downloaded.toFloat() / total).coerceIn(0f, 1f))
                        }
                    }
                }
                if (!partial.renameTo(target)) throw IOException("No se pudo guardar el APK")
                onProgress(1f)
                target
            } finally {
                connection.disconnect()
                partial.delete()
            }
        }

    /** Android 8+: el usuario debe permitir "Instalar apps desconocidas" para esta app. */
    fun canInstallPackages(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.packageManager.canRequestPackageInstalls()

    /** Abre el ajuste para permitir instalar apps desconocidas desde esta app. */
    fun openInstallPermissionSettings() {
        val intents = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                add(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}")
                    )
                )
            }
            // Algunos Google TV no tienen la pantalla anterior; se cae a Seguridad / Ajustes.
            add(Intent(Settings.ACTION_SECURITY_SETTINGS))
            add(Intent(Settings.ACTION_SETTINGS))
        }
        for (intent in intents) {
            try {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (_: Exception) {
                // probar el siguiente
            }
        }
    }

    /** Lanza el instalador del sistema; el usuario confirma "Actualizar". */
    fun launchInstaller(apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, APK_MIME)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    private fun parseRelease(json: JSONObject): AppRelease? {
        if (json.optBoolean("draft") || json.optBoolean("prerelease")) return null
        val tag = json.optString("tag_name")
        val versionCode = TAG_VERSION_REGEX.find(tag)?.groupValues?.get(1)?.toIntOrNull() ?: return null
        val assets = json.optJSONArray("assets") ?: return null
        for (i in 0 until assets.length()) {
            val asset = assets.getJSONObject(i)
            val name = asset.optString("name")
            if (name.endsWith(".apk", ignoreCase = true)) {
                return AppRelease(
                    tag = tag,
                    versionCode = versionCode,
                    versionName = tag.removePrefix("v"),
                    apkUrl = asset.getString("browser_download_url"),
                    apkSizeBytes = asset.optLong("size"),
                    notes = json.optString("body")
                )
            }
        }
        return null
    }

    companion object {
        private const val TIMEOUT_MS = 20_000
        private const val USER_AGENT = "TCL-Voice-Bridge-Updater"
        private const val APK_MIME = "application/vnd.android.package-archive"

        /** El número final del tag es el versionCode: v1.0.42 -> 42 */
        private val TAG_VERSION_REGEX = Regex("""(\d+)$""")
    }
}

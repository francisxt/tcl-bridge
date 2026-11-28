package com.example.bridge

import android.accessibilityservice.AccessibilityService
import android.app.UiModeManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.media.AudioManager
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import com.example.data.TvInstalledApp

class TvActionExecutor(private val context: Context) {

    private val packageManager: PackageManager = context.packageManager
    private val audioManager: AudioManager? =
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    fun isAndroidTvDevice(): Boolean {
        val uiModeManager = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
        return uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
            packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
    }

    fun checkInstalledApps(): List<AppAvailability> {
        return TvAction.entries
            .filter { it.isAppLaunch }
            .map { action ->
                if (action == TvAction.OPEN_SETTINGS) {
                    AppAvailability(
                        action = action,
                        isInstalled = true,
                        resolvedPackage = "android.settings",
                        hasWebFallback = false
                    )
                } else {
                    val pkg = findInstalledPackage(action.candidatePackages)
                    AppAvailability(
                        action = action,
                        isInstalled = pkg != null,
                        resolvedPackage = pkg,
                        hasWebFallback = action.webFallbackUrl != null
                    )
                }
            }
    }

    fun execute(command: ParsedCommand): CommandExecutionResult {
        command.action.keyCode?.let { return sendRemoteKey(command.action, it) }
        return when (command.action) {
            TvAction.OPEN_YOUTUBE,
            TvAction.OPEN_NETFLIX,
            TvAction.OPEN_PRIME_VIDEO,
            TvAction.OPEN_DISNEY,
            TvAction.OPEN_SPOTIFY,
            TvAction.OPEN_TWITCH -> launchStreamingApp(command.action)

            TvAction.SEARCH_YOUTUBE -> searchOnYouTube(command.query)
            TvAction.SEARCH_SPOTIFY -> searchInApp(
                action = TvAction.SEARCH_SPOTIFY,
                openAction = TvAction.OPEN_SPOTIFY,
                query = command.query,
                appName = "Spotify",
                // Spotify TV acepta open.spotify.com/search (verificado en el TV) y el esquema spotify:
                uriTemplates = listOf("https://open.spotify.com/search/%s", "spotify:search:%s")
            )
            TvAction.SEARCH_NETFLIX -> searchInApp(
                action = TvAction.SEARCH_NETFLIX,
                openAction = TvAction.OPEN_NETFLIX,
                query = command.query,
                appName = "Netflix",
                // Netflix TV solo acepta el esquema nflx:// para búsquedas (https://…/search no).
                uriTemplates = listOf("nflx://www.netflix.com/search?q=%s")
            )
            TvAction.OPEN_SETTINGS -> openSystemSettings()
            TvAction.VOLUME_UP -> adjustVolume(AudioManager.ADJUST_RAISE, "Volumen subido")
            TvAction.VOLUME_DOWN -> adjustVolume(AudioManager.ADJUST_LOWER, "Volumen bajado")
            TvAction.VOLUME_MUTE -> adjustVolume(AudioManager.ADJUST_TOGGLE_MUTE, "Silencio alternado")
            TvAction.MEDIA_PLAY_PAUSE -> dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, "Play / Pausa enviado")
            TvAction.MEDIA_NEXT -> dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT, "Siguiente elemento enviado")
            TvAction.MEDIA_PREVIOUS -> dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS, "Elemento anterior enviado")
            TvAction.GO_HOME -> goToHomeScreen()
            TvAction.OPEN_BRIDGE_APP -> bringBridgeAppToFront()
            TvAction.OPEN_APP -> openInstalledApp(command.query)
            // Se resuelven arriba por keyCode.
            TvAction.NAV_UP, TvAction.NAV_DOWN, TvAction.NAV_LEFT, TvAction.NAV_RIGHT,
            TvAction.NAV_SELECT, TvAction.NAV_BACK, TvAction.POWER_OFF ->
                sendRemoteKey(command.action, command.action.keyCode ?: KeyEvent.KEYCODE_UNKNOWN)
        }
    }

    private fun launchStreamingApp(action: TvAction): CommandExecutionResult {
        for (pkg in action.candidatePackages) {
            val intent = resolveLaunchIntent(pkg)
            if (intent != null) {
                return startActivitySafely(
                    intent = intent,
                    action = action,
                    successMessage = "${action.displayName} abierto correctamente ($pkg)"
                )
            }
        }

        val fallbackUrl = action.webFallbackUrl
        if (fallbackUrl != null) {
            val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(fallbackUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val result = startActivitySafely(
                intent = webIntent,
                action = action,
                successMessage = "${action.displayName} abierto en navegador web"
            )
            if (result.success) return result
        }

        return CommandExecutionResult(
            success = false,
            status = CommandLogStatus.NOT_INSTALLED,
            message = "${action.displayName} no está instalada en este dispositivo",
            action = action
        )
    }

    /**
     * Busca en una app de streaming por deep link. Prueba cada plantilla en orden
     * (con %s = texto codificado) dirigida al paquete instalado; si ninguna funciona,
     * al menos abre la app.
     */
    private fun searchInApp(
        action: TvAction,
        openAction: TvAction,
        query: String?,
        appName: String,
        uriTemplates: List<String>
    ): CommandExecutionResult {
        val cleanQuery = SpanishVoiceParser.sanitizeQuery(query)
            ?: return launchStreamingApp(openAction)
        val pkg = findInstalledPackage(action.candidatePackages)
            ?: return CommandExecutionResult(
                success = false,
                status = CommandLogStatus.NOT_INSTALLED,
                message = "$appName no está instalada en este dispositivo",
                action = action,
                query = cleanQuery
            )
        val encoded = Uri.encode(cleanQuery)
        for (template in uriTemplates) {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(template.format(encoded))).apply {
                setPackage(pkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            if (intent.resolveActivity(packageManager) == null) continue
            val result = startActivitySafely(
                intent = intent,
                action = action,
                successMessage = "Buscando \"$cleanQuery\" en $appName",
                query = cleanQuery
            )
            if (result.success) return result
        }
        // Sin deep link compatible: abrir la app para que al menos quede en pantalla.
        val opened = launchStreamingApp(openAction)
        return opened.copy(
            message = "$appName abierto, pero no acepta búsquedas directas: busca \"$cleanQuery\" manualmente",
            action = action,
            query = cleanQuery
        )
    }

    private fun searchOnYouTube(query: String?): CommandExecutionResult {
        val cleanQuery = SpanishVoiceParser.sanitizeQuery(query)
        if (cleanQuery.isNullOrBlank()) {
            return launchStreamingApp(TvAction.OPEN_YOUTUBE)
        }

        val encoded = Uri.encode(cleanQuery)
        val youtubeUri = Uri.parse("https://www.youtube.com/results?search_query=$encoded")
        val installedYoutube = findInstalledPackage(TvAction.SEARCH_YOUTUBE.candidatePackages)

        val intent = Intent(Intent.ACTION_VIEW, youtubeUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (installedYoutube != null) {
                setPackage(installedYoutube)
            }
        }

        val primaryResult = startActivitySafely(
            intent = intent,
            action = TvAction.SEARCH_YOUTUBE,
            successMessage = "Buscando \"$cleanQuery\" en YouTube",
            query = cleanQuery
        )
        if (primaryResult.success) return primaryResult

        // Fallback without explicit package targeting
        val genericIntent = Intent(Intent.ACTION_VIEW, youtubeUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return startActivitySafely(
            intent = genericIntent,
            action = TvAction.SEARCH_YOUTUBE,
            successMessage = "Buscando \"$cleanQuery\" en YouTube (web)",
            query = cleanQuery
        )
    }

    private fun openSystemSettings(): CommandExecutionResult {
        val intent = Intent(Settings.ACTION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return startActivitySafely(
            intent = intent,
            action = TvAction.OPEN_SETTINGS,
            successMessage = "Ajustes del televisor abiertos"
        )
    }

    /** Flechas, OK, Atrás y apagado recibidos por Firebase: ver [TvKeyInjector]. */
    private fun sendRemoteKey(action: TvAction, keyCode: Int): CommandExecutionResult {
        return if (TvKeyInjector.send(keyCode)) {
            CommandExecutionResult(
                success = true,
                status = CommandLogStatus.SUCCESS,
                message = "${action.displayName} enviado",
                action = action
            )
        } else {
            CommandExecutionResult(
                success = false,
                status = CommandLogStatus.ERROR,
                message = "${action.displayName}: usa el control directo del teléfono (vincúlalo en el modo control remoto)",
                action = action
            )
        }
    }

    /** Abre una app instalada por nombre de paquete (enviado desde el control remoto). */
    private fun openInstalledApp(packageName: String?): CommandExecutionResult {
        val pkg = packageName?.trim().orEmpty()
        if (!PACKAGE_NAME_REGEX.matches(pkg)) {
            return CommandExecutionResult(
                success = false,
                status = CommandLogStatus.ERROR,
                message = "Nombre de app inválido",
                action = TvAction.OPEN_APP
            )
        }
        val intent = resolveLaunchIntent(pkg)
            ?: return CommandExecutionResult(
                success = false,
                status = CommandLogStatus.NOT_INSTALLED,
                message = "La app $pkg no está instalada en el TV",
                action = TvAction.OPEN_APP,
                query = pkg
            )
        val label = try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            pkg
        }
        return startActivitySafely(
            intent = intent,
            action = TvAction.OPEN_APP,
            successMessage = "$label abierto correctamente",
            query = pkg
        )
    }

    /** Lista las apps que se pueden abrir en el TV (para el control remoto del teléfono). */
    fun listLaunchableApps(): List<TvInstalledApp> {
        val categories = listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)
        val byPackage = linkedMapOf<String, TvInstalledApp>()
        for (category in categories) {
            val query = Intent(Intent.ACTION_MAIN).addCategory(category)
            val activities = try {
                packageManager.queryIntentActivities(query, 0)
            } catch (_: Exception) {
                emptyList()
            }
            for (info in activities) {
                val pkg = info.activityInfo?.packageName ?: continue
                if (pkg == context.packageName || byPackage.containsKey(pkg)) continue
                val label = info.loadLabel(packageManager)?.toString()?.trim().orEmpty().ifBlank { pkg }
                byPackage[pkg] = TvInstalledApp(packageName = pkg, label = label.take(60))
            }
        }
        return byPackage.values.sortedBy { it.label.lowercase() }
    }

    /** Trae TCL Voice Bridge al frente en el TV (reutiliza la tarea si ya existe). */
    private fun bringBridgeAppToFront(): CommandExecutionResult {
        val intent = resolveLaunchIntent(context.packageName)
            ?: return CommandExecutionResult(
                success = false,
                status = CommandLogStatus.ERROR,
                message = "No se encontró la pantalla principal de TCL Voice Bridge",
                action = TvAction.OPEN_BRIDGE_APP
            )
        return startActivitySafely(
            intent = intent,
            action = TvAction.OPEN_BRIDGE_APP,
            successMessage = "TCL Voice Bridge abierto en el TV"
        )
    }

    private fun goToHomeScreen(): CommandExecutionResult {
        if (TvBridgeAccessibilityService.performGlobal(AccessibilityService.GLOBAL_ACTION_HOME)) {
            return CommandExecutionResult(
                success = true,
                status = CommandLogStatus.SUCCESS,
                message = "Pantalla principal del TV abierta",
                action = TvAction.GO_HOME
            )
        }
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return startActivitySafely(
            intent = intent,
            action = TvAction.GO_HOME,
            successMessage = "Pantalla principal del TV abierta"
        )
    }

    private fun adjustVolume(direction: Int, successMessage: String): CommandExecutionResult {
        val manager = audioManager
            ?: return CommandExecutionResult(
                success = false,
                status = CommandLogStatus.ERROR,
                message = "Control de audio no disponible en este dispositivo"
            )
        return try {
            manager.adjustStreamVolume(
                AudioManager.STREAM_MUSIC,
                direction,
                AudioManager.FLAG_SHOW_UI
            )
            val current = manager.getStreamVolume(AudioManager.STREAM_MUSIC)
            val max = manager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            CommandExecutionResult(
                success = true,
                status = CommandLogStatus.SUCCESS,
                message = "$successMessage ($current/$max)"
            )
        } catch (e: SecurityException) {
            CommandExecutionResult(
                success = false,
                status = CommandLogStatus.ERROR,
                message = "No se pudo ajustar el volumen (modo No Molestar activo)"
            )
        }
    }

    private fun dispatchMediaKey(keyCode: Int, successMessage: String): CommandExecutionResult {
        val manager = audioManager
            ?: return CommandExecutionResult(
                success = false,
                status = CommandLogStatus.ERROR,
                message = "Control multimedia no disponible"
            )
        return try {
            val eventTime = SystemClock.uptimeMillis()
            val downEvent = KeyEvent(eventTime, eventTime, KeyEvent.ACTION_DOWN, keyCode, 0)
            val upEvent = KeyEvent(eventTime, eventTime, KeyEvent.ACTION_UP, keyCode, 0)
            manager.dispatchMediaKeyEvent(downEvent)
            manager.dispatchMediaKeyEvent(upEvent)
            CommandExecutionResult(
                success = true,
                status = CommandLogStatus.SUCCESS,
                message = successMessage
            )
        } catch (e: Exception) {
            CommandExecutionResult(
                success = false,
                status = CommandLogStatus.ERROR,
                message = "No se pudo enviar evento multimedia"
            )
        }
    }

    private fun findInstalledPackage(candidates: List<String>): String? {
        return candidates.firstOrNull { pkg -> resolveLaunchIntent(pkg) != null }
    }

    private fun resolveLaunchIntent(packageName: String): Intent? {
        val leanbackIntent = packageManager.getLeanbackLaunchIntentForPackage(packageName)
        val launchIntent = leanbackIntent ?: packageManager.getLaunchIntentForPackage(packageName)
        return launchIntent?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        }
    }

    private fun startActivitySafely(
        intent: Intent,
        action: TvAction,
        successMessage: String,
        query: String? = null
    ): CommandExecutionResult {
        // Si el servicio de accesibilidad está conectado, se lanza desde su contexto:
        // el sistema lo tiene enlazado y Android permite abrir actividades desde segundo plano.
        val launcher: Context = TvBridgeAccessibilityService.instance ?: context
        return try {
            launcher.startActivity(intent)
            CommandExecutionResult(
                success = true,
                status = CommandLogStatus.SUCCESS,
                message = successMessage,
                action = action,
                query = query
            )
        } catch (_: ActivityNotFoundException) {
            CommandExecutionResult(
                success = false,
                status = CommandLogStatus.NOT_INSTALLED,
                message = "No se encontró ninguna app compatible para ${action.displayName}",
                action = action,
                query = query
            )
        } catch (_: SecurityException) {
            CommandExecutionResult(
                success = false,
                status = CommandLogStatus.ERROR,
                message = "El sistema bloqueó la apertura de ${action.displayName}",
                action = action,
                query = query
            )
        }
    }

    companion object {
        private val PACKAGE_NAME_REGEX = Regex("""^[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z0-9_]+)+$""")
    }
}

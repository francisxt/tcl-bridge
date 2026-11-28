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
        return when (command.action) {
            TvAction.OPEN_YOUTUBE,
            TvAction.OPEN_NETFLIX,
            TvAction.OPEN_PRIME_VIDEO,
            TvAction.OPEN_DISNEY,
            TvAction.OPEN_SPOTIFY,
            TvAction.OPEN_TWITCH -> launchStreamingApp(command.action)

            TvAction.SEARCH_YOUTUBE -> searchOnYouTube(command.query)
            TvAction.OPEN_SETTINGS -> openSystemSettings()
            TvAction.VOLUME_UP -> adjustVolume(AudioManager.ADJUST_RAISE, "Volumen subido")
            TvAction.VOLUME_DOWN -> adjustVolume(AudioManager.ADJUST_LOWER, "Volumen bajado")
            TvAction.VOLUME_MUTE -> adjustVolume(AudioManager.ADJUST_TOGGLE_MUTE, "Silencio alternado")
            TvAction.MEDIA_PLAY_PAUSE -> dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, "Play / Pausa enviado")
            TvAction.MEDIA_NEXT -> dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT, "Siguiente elemento enviado")
            TvAction.MEDIA_PREVIOUS -> dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS, "Elemento anterior enviado")
            TvAction.GO_HOME -> goToHomeScreen()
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
}

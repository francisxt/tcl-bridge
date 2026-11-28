package com.example.bridge

import android.view.KeyEvent

enum class TvAction(
    val code: String,
    val displayName: String,
    val subtitle: String,
    val samplePhrase: String,
    val isAppLaunch: Boolean,
    val candidatePackages: List<String> = emptyList(),
    val webFallbackUrl: String? = null,
    /** Tecla del control que se envía al TV (navegación / apagado). */
    val keyCode: Int? = null
) {
    OPEN_YOUTUBE(
        code = "open_youtube",
        displayName = "YouTube",
        subtitle = "Abre YouTube TV o YouTube",
        samplePhrase = "Abre YouTube",
        isAppLaunch = true,
        candidatePackages = listOf(
            "com.google.android.youtube.tv",
            "com.google.android.youtube"
        ),
        webFallbackUrl = "https://www.youtube.com"
    ),
    SEARCH_YOUTUBE(
        code = "search_youtube",
        displayName = "Buscar en YouTube",
        subtitle = "Busca un video o música",
        samplePhrase = "Busca música relajante en YouTube",
        isAppLaunch = false,
        candidatePackages = listOf(
            "com.google.android.youtube.tv",
            "com.google.android.youtube"
        ),
        webFallbackUrl = "https://www.youtube.com/results?search_query="
    ),
    SEARCH_SPOTIFY(
        code = "search_spotify",
        displayName = "Buscar en Spotify",
        subtitle = "Busca una canción, artista o álbum",
        samplePhrase = "Busca Bad Bunny en Spotify",
        isAppLaunch = false,
        candidatePackages = listOf(
            "com.spotify.tv.android",
            "com.spotify.music"
        )
    ),
    SEARCH_NETFLIX(
        code = "search_netflix",
        displayName = "Buscar en Netflix",
        subtitle = "Busca una película o serie",
        samplePhrase = "Busca Stranger Things en Netflix",
        isAppLaunch = false,
        candidatePackages = listOf(
            "com.netflix.ninja",
            "com.netflix.mediaclient"
        )
    ),
    OPEN_NETFLIX(
        code = "open_netflix",
        displayName = "Netflix",
        subtitle = "Abre Netflix en el TV",
        samplePhrase = "Abre Netflix",
        isAppLaunch = true,
        candidatePackages = listOf(
            "com.netflix.ninja",
            "com.netflix.mediaclient"
        )
    ),
    OPEN_PRIME_VIDEO(
        code = "open_prime_video",
        displayName = "Prime Video",
        subtitle = "Abre Amazon Prime Video",
        samplePhrase = "Pon Prime Video",
        isAppLaunch = true,
        candidatePackages = listOf(
            "com.amazon.amazonvideo.livingroom",
            "com.amazon.avod.thirdpartyclient"
        )
    ),
    OPEN_DISNEY(
        code = "open_disney",
        displayName = "Disney+",
        subtitle = "Abre Disney+ en el TV",
        samplePhrase = "Abre Disney Plus",
        isAppLaunch = true,
        candidatePackages = listOf("com.disney.disneyplus")
    ),
    OPEN_SPOTIFY(
        code = "open_spotify",
        displayName = "Spotify",
        subtitle = "Abre Spotify TV o música",
        samplePhrase = "Pon Spotify",
        isAppLaunch = true,
        candidatePackages = listOf(
            "com.spotify.tv.android",
            "com.spotify.music"
        )
    ),
    OPEN_TWITCH(
        code = "open_twitch",
        displayName = "Twitch",
        subtitle = "Abre transmisiones en vivo",
        samplePhrase = "Abre Twitch",
        isAppLaunch = true,
        candidatePackages = listOf("tv.twitch.android.app")
    ),
    OPEN_SETTINGS(
        code = "open_settings",
        displayName = "Ajustes TV",
        subtitle = "Configuración del televisor",
        samplePhrase = "Abre ajustes",
        isAppLaunch = true
    ),
    VOLUME_UP(
        code = "volume_up",
        displayName = "Subir volumen",
        subtitle = "Aumenta el audio multimedia",
        samplePhrase = "Sube el volumen",
        isAppLaunch = false
    ),
    VOLUME_DOWN(
        code = "volume_down",
        displayName = "Bajar volumen",
        subtitle = "Reduce el audio multimedia",
        samplePhrase = "Baja el volumen",
        isAppLaunch = false
    ),
    VOLUME_MUTE(
        code = "volume_mute",
        displayName = "Silenciar",
        subtitle = "Activa o quita silencio",
        samplePhrase = "Silencia el televisor",
        isAppLaunch = false
    ),
    MEDIA_PLAY_PAUSE(
        code = "media_play_pause",
        displayName = "Play / Pausa",
        subtitle = "Reproduce o pausa el contenido",
        samplePhrase = "Pausa",
        isAppLaunch = false
    ),
    MEDIA_NEXT(
        code = "media_next",
        displayName = "Siguiente",
        subtitle = "Avanza al siguiente elemento",
        samplePhrase = "Siguiente video",
        isAppLaunch = false
    ),
    MEDIA_PREVIOUS(
        code = "media_previous",
        displayName = "Anterior",
        subtitle = "Regresa al elemento anterior",
        samplePhrase = "Video anterior",
        isAppLaunch = false
    ),
    GO_HOME(
        code = "go_home",
        displayName = "Inicio TV",
        subtitle = "Vuelve a la pantalla principal",
        samplePhrase = "Ve al inicio",
        isAppLaunch = false
    ),
    OPEN_BRIDGE_APP(
        code = "open_bridge_app",
        displayName = "TCL Voice Bridge",
        subtitle = "Trae la app del puente al frente en el TV",
        samplePhrase = "Abre el puente",
        isAppLaunch = false
    ),
    /** Abre cualquier app instalada; el paquete viaja en `query`. */
    OPEN_APP(
        code = "open_app",
        displayName = "Abrir app",
        subtitle = "Abre una app instalada en el TV",
        samplePhrase = "Abre la app",
        isAppLaunch = false
    ),
    NAV_UP(
        code = "nav_up",
        displayName = "Arriba",
        subtitle = "Flecha arriba del control",
        samplePhrase = "Arriba",
        isAppLaunch = false,
        keyCode = KeyEvent.KEYCODE_DPAD_UP
    ),
    NAV_DOWN(
        code = "nav_down",
        displayName = "Abajo",
        subtitle = "Flecha abajo del control",
        samplePhrase = "Abajo",
        isAppLaunch = false,
        keyCode = KeyEvent.KEYCODE_DPAD_DOWN
    ),
    NAV_LEFT(
        code = "nav_left",
        displayName = "Izquierda",
        subtitle = "Flecha izquierda del control",
        samplePhrase = "Izquierda",
        isAppLaunch = false,
        keyCode = KeyEvent.KEYCODE_DPAD_LEFT
    ),
    NAV_RIGHT(
        code = "nav_right",
        displayName = "Derecha",
        subtitle = "Flecha derecha del control",
        samplePhrase = "Derecha",
        isAppLaunch = false,
        keyCode = KeyEvent.KEYCODE_DPAD_RIGHT
    ),
    NAV_SELECT(
        code = "nav_select",
        displayName = "OK",
        subtitle = "Botón central / aceptar",
        samplePhrase = "Aceptar",
        isAppLaunch = false,
        keyCode = KeyEvent.KEYCODE_DPAD_CENTER
    ),
    NAV_BACK(
        code = "nav_back",
        displayName = "Atrás",
        subtitle = "Regresa a la pantalla anterior",
        samplePhrase = "Atrás",
        isAppLaunch = false,
        keyCode = KeyEvent.KEYCODE_BACK
    ),
    POWER_OFF(
        code = "power_off",
        displayName = "Apagar TV",
        subtitle = "Pone el televisor en reposo",
        samplePhrase = "Apaga el televisor",
        isAppLaunch = false,
        keyCode = KeyEvent.KEYCODE_SLEEP
    );

    /** Acciones de búsqueda: llevan el texto a buscar en `query`. */
    val isSearch: Boolean
        get() = this == SEARCH_YOUTUBE || this == SEARCH_SPOTIFY || this == SEARCH_NETFLIX

    companion object {
        fun fromCode(rawCode: String?): TvAction? {
            if (rawCode.isNullOrBlank()) return null
            val normalized = rawCode.trim().lowercase()
            return entries.firstOrNull { it.code == normalized }
        }
    }
}

data class ParsedCommand(
    val action: TvAction,
    val query: String? = null,
    val rawInput: String
)

enum class CommandLogStatus {
    SUCCESS,
    NOT_INSTALLED,
    UNAUTHORIZED,
    ERROR
}

data class CommandExecutionResult(
    val success: Boolean,
    val status: CommandLogStatus,
    val message: String,
    val action: TvAction? = null,
    val query: String? = null
)

data class CommandLogEntry(
    val id: Long,
    val timestampMillis: Long,
    val source: String,
    val phraseOrCode: String,
    val actionName: String,
    val status: CommandLogStatus,
    val detail: String,
    val latencyMs: Long
)

data class AppAvailability(
    val action: TvAction,
    val isInstalled: Boolean,
    val resolvedPackage: String?,
    val hasWebFallback: Boolean
)

sealed interface ServerStatus {
    data object Stopped : ServerStatus
    data class Running(val ipAddress: String, val port: Int) : ServerStatus
    data class Error(val message: String) : ServerStatus
}

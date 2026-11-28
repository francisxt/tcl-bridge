package com.example.bridge

import java.text.Normalizer

object SpanishVoiceParser {

    private const val MAX_INPUT_LENGTH = 200
    private const val MAX_QUERY_LENGTH = 120

    /** "busca/pon/reproduce X en youtube|spotify|netflix" */
    private val searchInAppRegex = Regex(
        pattern = "(?:busca|buscar|buscame|pon|ponme|reproduce|reproducir|escucha|escuchar|mira|ver|search|play)" +
            "\\s+(.+?)\\s+(?:en|on)\\s+(youtube|you tube|spotify|netflix)\\b",
        option = RegexOption.IGNORE_CASE
    )

    /** "spotify busca X", "youtube pon X" */
    private val appPrefixSearchRegex = Regex(
        pattern = "(youtube|you tube|spotify|netflix)\\s+(?:busca|buscar|search|pon|reproduce)\\s+(.+)",
        option = RegexOption.IGNORE_CASE
    )

    /** Quita muletillas al inicio: "la cancion X" → "X", "la pelicula de X" → "X". */
    private val leadingFillerRegex = Regex(
        "^(?:(?:la|el|una|un|las|los)\\s+)?(?:cancion|canciones|tema|musica|pelicula|peliculas|serie|series|" +
            "video|videos|documental|programa)(?:\\s+(?:de|del|llamada|llamado))?\\s+"
    )

    fun parse(actionCode: String?, phrase: String?, query: String? = null): ParsedCommand? {
        val sanitizedQuery = sanitizeQuery(query)

        // 1. Explicit allowlisted action code takes priority
        val explicitAction = TvAction.fromCode(actionCode)
        if (explicitAction != null) {
            return ParsedCommand(
                action = explicitAction,
                query = if (explicitAction.isSearch || explicitAction == TvAction.OPEN_APP) {
                    sanitizedQuery
                } else {
                    null
                },
                rawInput = actionCode.orEmpty().trim().take(MAX_INPUT_LENGTH)
            )
        }

        // 2. Natural Spanish / English voice phrase parsing
        val rawPhrase = phrase?.trim()?.take(MAX_INPUT_LENGTH)
        if (rawPhrase.isNullOrBlank()) return null

        val normalized = normalizeText(rawPhrase)

        // Búsquedas en apps primero (p. ej. "busca la canción despacito en spotify")
        val inApp = searchInAppRegex.find(normalized)?.let { it.groupValues[1] to it.groupValues[2] }
            ?: appPrefixSearchRegex.find(normalized)?.let { it.groupValues[2] to it.groupValues[1] }
        if (inApp != null) {
            val (rawQuery, app) = inApp
            val extractedQuery = sanitizeQuery(rawQuery.replace(leadingFillerRegex, ""))
            if (!extractedQuery.isNullOrBlank()) {
                return ParsedCommand(
                    action = searchActionFor(app),
                    query = extractedQuery,
                    rawInput = rawPhrase
                )
            }
        }

        val action = when {
            containsAny(normalized, "puente", "voice bridge", "tcl bridge") -> TvAction.OPEN_BRIDGE_APP
            containsAny(normalized, "youtube", "you tube") -> {
                if (!sanitizedQuery.isNullOrBlank()) TvAction.SEARCH_YOUTUBE else TvAction.OPEN_YOUTUBE
            }
            containsAny(normalized, "netflix") -> {
                if (!sanitizedQuery.isNullOrBlank()) TvAction.SEARCH_NETFLIX else TvAction.OPEN_NETFLIX
            }
            containsAny(normalized, "prime video", "amazon prime", "prime") -> TvAction.OPEN_PRIME_VIDEO
            containsAny(normalized, "disney", "disney plus", "disney+") -> TvAction.OPEN_DISNEY
            containsAny(normalized, "spotify") -> {
                if (!sanitizedQuery.isNullOrBlank()) TvAction.SEARCH_SPOTIFY else TvAction.OPEN_SPOTIFY
            }
            containsAny(normalized, "twitch") -> TvAction.OPEN_TWITCH
            containsAny(normalized, "ajuste", "configuracion", "settings") -> TvAction.OPEN_SETTINGS
            containsAny(normalized, "sube", "subir", "mas volumen", "aumenta", "volume up") -> TvAction.VOLUME_UP
            containsAny(normalized, "baja", "bajar", "menos volumen", "reduce", "volume down") -> TvAction.VOLUME_DOWN
            containsAny(normalized, "silencia", "silenciar", "silencio", "mute", "calla", "sonido") -> TvAction.VOLUME_MUTE
            containsAny(normalized, "siguiente", "adelanta", "proxima", "next") -> TvAction.MEDIA_NEXT
            containsAny(normalized, "apaga", "apagar", "apagado", "power off", "turn off") -> TvAction.POWER_OFF
            containsAny(normalized, "anterior", "previa", "previous") -> TvAction.MEDIA_PREVIOUS
            containsAny(normalized, "pausa", "pausar", "reproduce", "reproducir", "reanuda", "play", "pause") -> TvAction.MEDIA_PLAY_PAUSE
            containsAny(normalized, "inicio", "pantalla principal", "menu principal", "home") -> TvAction.GO_HOME
            containsAny(normalized, "atras", "regresa", "volver", "vuelve") -> TvAction.NAV_BACK
            containsAny(normalized, "arriba") -> TvAction.NAV_UP
            containsAny(normalized, "abajo") -> TvAction.NAV_DOWN
            containsAny(normalized, "izquierda") -> TvAction.NAV_LEFT
            containsAny(normalized, "derecha") -> TvAction.NAV_RIGHT
            normalized in setOf("ok", "okay", "aceptar", "acepta", "enter", "entrar", "selecciona", "seleccionar") ->
                TvAction.NAV_SELECT
            else -> null
        } ?: return null

        return ParsedCommand(
            action = action,
            query = if (action.isSearch) sanitizedQuery else null,
            rawInput = rawPhrase
        )
    }

    private fun searchActionFor(app: String): TvAction = when (app) {
        "spotify" -> TvAction.SEARCH_SPOTIFY
        "netflix" -> TvAction.SEARCH_NETFLIX
        else -> TvAction.SEARCH_YOUTUBE
    }

    fun sanitizeQuery(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw
            .replace(Regex("[\\p{Cntrl}]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(MAX_QUERY_LENGTH)
        return cleaned.ifBlank { null }
    }

    private fun normalizeText(input: String): String {
        val decomposed = Normalizer.normalize(input.lowercase(), Normalizer.Form.NFD)
        return decomposed
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .replace(Regex("[^a-z0-9+\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun containsAny(text: String, vararg needles: String): Boolean {
        return needles.any { text.contains(it) }
    }
}

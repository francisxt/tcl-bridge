package com.example.bridge

import java.text.Normalizer

object SpanishVoiceParser {

    private const val MAX_INPUT_LENGTH = 200
    private const val MAX_QUERY_LENGTH = 120

    private val searchYoutubeRegex = Regex(
        pattern = "(?:busca|buscar|pon|reproduce|search|play)\\s+(.+?)\\s+(?:en|on)\\s+youtube",
        option = RegexOption.IGNORE_CASE
    )

    private val youtubePrefixSearchRegex = Regex(
        pattern = "youtube\\s+(?:busca|buscar|search)\\s+(.+)",
        option = RegexOption.IGNORE_CASE
    )

    fun parse(actionCode: String?, phrase: String?, query: String? = null): ParsedCommand? {
        val sanitizedQuery = sanitizeQuery(query)

        // 1. Explicit allowlisted action code takes priority
        val explicitAction = TvAction.fromCode(actionCode)
        if (explicitAction != null) {
            return ParsedCommand(
                action = explicitAction,
                query = if (explicitAction == TvAction.SEARCH_YOUTUBE || explicitAction == TvAction.OPEN_APP) {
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

        // Check YouTube search patterns first (e.g., "busca música relajante en youtube")
        val searchMatch = searchYoutubeRegex.find(normalized)
            ?: youtubePrefixSearchRegex.find(normalized)
        if (searchMatch != null) {
            val extractedQuery = sanitizeQuery(searchMatch.groupValues.getOrNull(1))
            if (!extractedQuery.isNullOrBlank()) {
                return ParsedCommand(
                    action = TvAction.SEARCH_YOUTUBE,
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
            containsAny(normalized, "netflix") -> TvAction.OPEN_NETFLIX
            containsAny(normalized, "prime video", "amazon prime", "prime") -> TvAction.OPEN_PRIME_VIDEO
            containsAny(normalized, "disney", "disney plus", "disney+") -> TvAction.OPEN_DISNEY
            containsAny(normalized, "spotify") -> TvAction.OPEN_SPOTIFY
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
            query = if (action == TvAction.SEARCH_YOUTUBE) sanitizedQuery else null,
            rawInput = rawPhrase
        )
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

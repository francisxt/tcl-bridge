package com.example.ui.screens

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AlexaCyanContainer
import com.example.ui.theme.AlexaCyan
import com.example.ui.tv.TvPillShape
import com.example.ui.tv.tvFocusHighlight
import java.util.Locale

/**
 * Abre el dictado por voz del sistema (Google) en español y devuelve el texto reconocido.
 * No requiere permiso de micrófono: la pantalla de dictado del sistema se encarga.
 */
@Composable
fun rememberVoiceDictation(onRecognized: (String) -> Unit): () -> Unit {
    val context = LocalContext.current
    val currentOnRecognized by rememberUpdatedState(onRecognized)

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val text = result.data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
            ?.trim()
        if (!text.isNullOrBlank()) currentOnRecognized(text)
    }

    return {
        val language = Locale.getDefault().takeIf { it.language == "es" }?.toLanguageTag() ?: "es-419"
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Di el comando para tu TV")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        try {
            launcher.launch(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(
                context,
                "Este dispositivo no tiene dictado por voz (instala o activa la app de Google)",
                Toast.LENGTH_LONG
            ).show()
        }
    }
}

/** Botón de micrófono: dicta y envía el comando al TV en un solo paso. */
@Composable
fun VoiceDictationButton(
    enabled: Boolean,
    onRecognized: (String) -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 54.dp
) {
    val startDictation = rememberVoiceDictation(onRecognized)
    FilledTonalIconButton(
        onClick = startDictation,
        enabled = enabled,
        modifier = modifier
            .tvFocusHighlight(TvPillShape)
            .size(size)
            .testTag("voice_dictation_button"),
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = AlexaCyanContainer,
            contentColor = AlexaCyan
        )
    ) {
        Icon(imageVector = Icons.Rounded.Mic, contentDescription = "Dictar comando por voz")
    }
}

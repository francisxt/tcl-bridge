package com.example.ui.tv

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/** Color del anillo de foco: blanco puro, máximo contraste sobre el tema oscuro. */
val TvFocusRingColor = Color(0xFFFFFFFF)

/** Halo suave alrededor del elemento enfocado (cian translúcido). */
private val TvFocusGlowColor = Color(0x5522D3EE)

/** Forma "píldora" de los botones Material 3. */
val TvPillShape: Shape = RoundedCornerShape(percent = 50)

/**
 * Resalta claramente el elemento que tiene el foco del control remoto (D-pad):
 * borde blanco grueso, halo cian y un pequeño zoom.
 *
 * Debe ir ANTES (más afuera) del `clickable`/`clip` del elemento, p. ej.:
 * `Modifier.tvFocusHighlight(shape).clip(shape).clickable { ... }`
 * o como primer modificador del `modifier` de un Button/Switch/IconButton.
 */
fun Modifier.tvFocusHighlight(
    shape: Shape = RoundedCornerShape(16.dp),
    focusedScale: Float = 1.05f
): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) focusedScale else 1f,
        label = "tvFocusScale"
    )
    val ringWidth by animateDpAsState(
        targetValue = if (focused) 3.dp else 0.dp,
        label = "tvFocusRing"
    )

    this
        .onFocusChanged { focused = it.hasFocus }
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .drawBehind {
            if (focused) {
                val outline = shape.createOutline(size, layoutDirection, this)
                drawOutline(outline = outline, color = TvFocusGlowColor)
            }
        }
        .then(
            if (ringWidth > 0.dp) Modifier.border(ringWidth, TvFocusRingColor, shape) else Modifier
        )
}

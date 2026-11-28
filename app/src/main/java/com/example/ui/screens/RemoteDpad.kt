package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.atvremote.AtvRemote
import com.example.bridge.TvAction
import com.example.ui.theme.AlexaCyan
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.TclCoral

private val KeyShape = RoundedCornerShape(18.dp)
private val KeyHeight = 58.dp
private val PanelShape = RoundedCornerShape(24.dp)

/**
 * Navegación del control remoto con el mismo estilo que el resto de botones
 * (cuadrados con bordes redondeados): a la izquierda Apagar y Atrás; a la derecha
 * la cruceta (flechas + OK).
 */
@Composable
fun RemoteDpad(
    onAction: (TvAction) -> Unit,
    modifier: Modifier = Modifier
) {
    var confirmPowerOff by rememberSaveable { mutableStateOf(false) }
    // Con el control directo el TV informa si está encendido: si está en reposo, el botón enciende.
    val remoteState by AtvRemote.state.collectAsState()
    val tvInStandby = remoteState.isPaired && remoteState.tvIsOn == false

    // Dos paneles de la misma altura: izquierda (Apagar / Atrás) y derecha (cruceta).
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        RemotePanel(
            modifier = Modifier
                .width(104.dp)
                .fillMaxHeight()
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                RemoteSquareKey(
                    icon = Icons.Rounded.PowerSettingsNew,
                    label = if (tvInStandby) "Encender" else "Apagar",
                    accent = if (tvInStandby) SignalEmerald else TclCoral,
                    tag = "remote_power_off",
                    onClick = {
                        if (tvInStandby) {
                            onAction(TvAction.POWER_OFF)
                        } else {
                            confirmPowerOff = true
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
                // Separador como el de Vol + / Vol −
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                RemoteSquareKey(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    label = "Atrás",
                    accent = AlexaCyan,
                    tag = "remote_nav_back",
                    onClick = { onAction(TvAction.NAV_BACK) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            }
        }

        RemotePanel(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .testTag("remote_dpad")
        ) {
            // Cruceta: 3 filas (arriba / izquierda-OK-derecha / abajo)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Spacer(modifier = Modifier.weight(1f))
                    RemoteSquareKey(
                        icon = Icons.Rounded.KeyboardArrowUp,
                        label = null,
                        contentDescription = "Arriba",
                        tag = "remote_nav_up",
                        onClick = { onAction(TvAction.NAV_UP) },
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RemoteSquareKey(
                        icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        label = null,
                        contentDescription = "Izquierda",
                        tag = "remote_nav_left",
                        onClick = { onAction(TvAction.NAV_LEFT) },
                        modifier = Modifier.weight(1f)
                    )
                    RemoteSquareKey(
                        icon = null,
                        label = "OK",
                        accent = AlexaCyan,
                        filled = true,
                        tag = "remote_nav_ok",
                        onClick = { onAction(TvAction.NAV_SELECT) },
                        modifier = Modifier.weight(1f)
                    )
                    RemoteSquareKey(
                        icon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        label = null,
                        contentDescription = "Derecha",
                        tag = "remote_nav_right",
                        onClick = { onAction(TvAction.NAV_RIGHT) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Spacer(modifier = Modifier.weight(1f))
                    RemoteSquareKey(
                        icon = Icons.Rounded.KeyboardArrowDown,
                        label = null,
                        contentDescription = "Abajo",
                        tag = "remote_nav_down",
                        onClick = { onAction(TvAction.NAV_DOWN) },
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }

    if (confirmPowerOff) {
        AlertDialog(
            onDismissRequest = { confirmPowerOff = false },
            icon = { Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null, tint = TclCoral) },
            title = { Text("¿Apagar el televisor?") },
            text = {
                Text("El TV quedará en reposo. Podrás encenderlo de nuevo con este mismo botón o con el control físico.")
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmPowerOff = false
                    onAction(TvAction.POWER_OFF)
                }) { Text("Apagar", color = TclCoral) }
            },
            dismissButton = {
                TextButton(onClick = { confirmPowerOff = false }) { Text("Cancelar") }
            }
        )
    }
}

/** Rectángulo contenedor: mismo estilo que el panel de Vol + / Vol −. */
@Composable
private fun RemotePanel(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        color = ObsidianBackground.copy(alpha = 0.72f),
        shape = PanelShape,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.8f)),
        modifier = modifier
    ) {
        Box(modifier = Modifier.padding(4.dp)) { content() }
    }
}

/**
 * Tecla sin borde ni fondo (como Vol + / Vol −): solo su icono y, opcionalmente, su texto.
 * Al tocarla se ve el efecto ripple dentro de un área redondeada.
 */
@Composable
private fun RemoteSquareKey(
    icon: ImageVector?,
    label: String?,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.onSurface,
    /** true = cuadrado gris de fondo (solo el botón OK). */
    filled: Boolean = false,
    contentDescription: String? = label
) {
    Box(
        modifier = modifier
            .heightIn(min = KeyHeight)
            .clip(KeyShape)
            .then(if (filled) Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh) else Modifier)
            .clickable(onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = accent,
                    modifier = Modifier.size(if (label == null) 34.dp else 28.dp)
                )
            }
            if (label != null) {
                Text(
                    text = label,
                    style = if (icon == null) MaterialTheme.typography.titleLarge else MaterialTheme.typography.labelMedium,
                    fontWeight = if (icon == null) FontWeight.Bold else FontWeight.SemiBold,
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

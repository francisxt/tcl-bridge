package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.bridge.TvAction
import com.example.ui.theme.AlexaCyan
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.TclCoral

/**
 * Cruceta del control remoto: flechas + OK en el centro, Atrás a la izquierda
 * y Apagar a la derecha (con confirmación).
 */
@Composable
fun RemoteDpad(
    onAction: (TvAction) -> Unit,
    modifier: Modifier = Modifier
) {
    var confirmPowerOff by rememberSaveable { mutableStateOf(false) }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        SideKey(
            icon = Icons.AutoMirrored.Rounded.ArrowBack,
            label = "Atrás",
            tint = MaterialTheme.colorScheme.onSurface,
            tag = "remote_nav_back",
            onClick = { onAction(TvAction.NAV_BACK) }
        )

        // Cruceta circular
        Box(
            modifier = Modifier
                .size(196.dp)
                .clip(CircleShape)
                .background(ObsidianBackground.copy(alpha = 0.72f))
                .border(1.dp, AlexaCyan.copy(alpha = 0.35f), CircleShape)
                .testTag("remote_dpad"),
            contentAlignment = Alignment.Center
        ) {
            ArrowKey(Icons.Rounded.KeyboardArrowUp, "Arriba", Alignment.TopCenter, "remote_nav_up") {
                onAction(TvAction.NAV_UP)
            }
            ArrowKey(Icons.Rounded.KeyboardArrowDown, "Abajo", Alignment.BottomCenter, "remote_nav_down") {
                onAction(TvAction.NAV_DOWN)
            }
            ArrowKey(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Izquierda", Alignment.CenterStart, "remote_nav_left") {
                onAction(TvAction.NAV_LEFT)
            }
            ArrowKey(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Derecha", Alignment.CenterEnd, "remote_nav_right") {
                onAction(TvAction.NAV_RIGHT)
            }
            // OK central
            Surface(
                shape = CircleShape,
                color = AlexaCyan,
                modifier = Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .clickable { onAction(TvAction.NAV_SELECT) }
                    .testTag("remote_nav_ok")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "OK",
                        color = ObsidianBackground,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        SideKey(
            icon = Icons.Rounded.PowerSettingsNew,
            label = "Apagar",
            tint = TclCoral,
            tag = "remote_power_off",
            onClick = { confirmPowerOff = true }
        )
    }

    if (confirmPowerOff) {
        AlertDialog(
            onDismissRequest = { confirmPowerOff = false },
            icon = { Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null, tint = TclCoral) },
            title = { Text("¿Apagar el televisor?") },
            text = {
                Text("El TV quedará en reposo. Para volver a encenderlo usa el control físico o el botón de encendido del TV.")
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

@Composable
private fun androidx.compose.foundation.layout.BoxScope.ArrowKey(
    icon: ImageVector,
    label: String,
    alignment: Alignment,
    tag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .align(alignment)
            .size(64.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(36.dp)
        )
    }
}

@Composable
private fun SideKey(
    icon: ImageVector,
    label: String,
    tint: Color,
    tag: String,
    onClick: () -> Unit,
    size: Dp = 56.dp
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            shape = CircleShape,
            color = ObsidianBackground.copy(alpha = 0.72f),
            border = BorderStroke(1.dp, tint.copy(alpha = 0.55f)),
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .clickable(onClick = onClick)
                .testTag(tag)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(26.dp))
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

package com.vanguard.launcher.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val PRESET_SWATCHES = listOf(
    0xE6121318L,
    0xEB1A1C23L,
    0xCC1C1E26L,
    0xD9000000L,
    0xE61E2430L,
    0xE6261C26L,
    0xE6162622L,
    0xE62B2118L,
    0xE6F4F6FAL,
    0xD9FFFFFFL,
    0x99121318L,
    0x40121318L
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorPickerDialog(
    title: String,
    initialArgb: Long,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    val initColor = Color(initialArgb.toInt())
    var alpha by remember { mutableFloatStateOf(initColor.alpha) }
    var red by remember { mutableFloatStateOf(initColor.red) }
    var green by remember { mutableFloatStateOf(initColor.green) }
    var blue by remember { mutableFloatStateOf(initColor.blue) }

    val currentColor = Color(red = red, green = green, blue = blue, alpha = alpha)
    val currentArgb: Long = (
        ((alpha * 255f).toInt().coerceIn(0, 255).toLong() shl 24) or
            ((red * 255f).toInt().coerceIn(0, 255).toLong() shl 16) or
            ((green * 255f).toInt().coerceIn(0, 255).toLong() shl 8) or
            (blue * 255f).toInt().coerceIn(0, 255).toLong()
        ) and 0xFFFFFFFFL

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF333845))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .background(currentColor),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "#${currentArgb.toString(16).uppercase().padStart(8, '0')}",
                            style = MaterialTheme.typography.labelLarge,
                            color = if ((red * 0.299f + green * 0.587f + blue * 0.114f) > 0.55f && alpha > 0.4f) {
                                Color.Black
                            } else {
                                Color.White
                            }
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PRESET_SWATCHES.forEach { swatch ->
                        val c = Color(swatch.toInt())
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(c)
                                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                .clickable {
                                    alpha = c.alpha
                                    red = c.red
                                    green = c.green
                                    blue = c.blue
                                }
                        )
                    }
                }

                ChannelSlider("Opacity", alpha) { alpha = it }
                ChannelSlider("Red", red) { red = it }
                ChannelSlider("Green", green) { green = it }
                ChannelSlider("Blue", blue) { blue = it }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(currentArgb) }) {
                Text("Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun ChannelSlider(label: String, value: Float, onChange: (Float) -> Unit) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium)
            Text("${(value * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
        }
        Spacer(modifier = Modifier.height(2.dp))
        Slider(value = value, onValueChange = onChange)
    }
}

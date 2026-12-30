package com.noxora.chess.ui

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.noxora.chess.OverlayUiKit
import com.noxora.chess.R
import java.util.Locale

private val QUICK_COLORS = listOf(
    0xFFFF2D55.toInt(), // Blossom Red-Pink
    0xFFFF6B9D.toInt(), // Sakura Pink
    0xFFEF4444.toInt(), // Crimson
    0xFFF97316.toInt(), // Coral Orange
    0xFFEAB308.toInt(), // Gold
    0xFF22C55E.toInt(), // Mint Green
    0xFF06B6D4.toInt(), // Cyan Ice
    0xFF3B82F6.toInt(), // Electric Blue
    0xFF6366F1.toInt(), // Indigo
    0xFFA855F7.toInt()  // Orchid Purple
)

@Composable
fun CustomColorPicker(
    initialColorArgb: Int,
    onColorChanged: (Int) -> Unit,
    onDone: (() -> Unit)? = null
) {
    val initHsv = remember {
        FloatArray(3).also { AndroidColor.colorToHSV(initialColorArgb or 0xFF000000.toInt(), it) }
    }
    var hue by remember { mutableFloatStateOf(initHsv[0]) }
    var sat by remember { mutableFloatStateOf(initHsv[1].coerceIn(0.15f, 1f)) }
    var value by remember { mutableFloatStateOf(initHsv[2].coerceIn(0.35f, 1f)) }
    var hexText by remember {
        mutableStateOf(String.format(Locale.US, "#%06X", initialColorArgb and 0xFFFFFF))
    }
    var hexError by remember { mutableStateOf(false) }

    val currentArgb = AndroidColor.HSVToColor(floatArrayOf(hue, sat, value))
    val currentColor = Color(currentArgb)
    val rainbowBrush = remember {
        Brush.horizontalGradient(
            listOf(
                Color.Red,
                Color.Yellow,
                Color.Green,
                Color.Cyan,
                Color.Blue,
                Color.Magenta,
                Color.Red
            )
        )
    }

    fun emit(h: Float, s: Float, v: Float) {
        val nh = h.coerceIn(0f, 360f)
        val ns = s.coerceIn(0.15f, 1f)
        val nv = v.coerceIn(0.35f, 1f)
        hue = nh
        sat = ns
        value = nv
        val argb = AndroidColor.HSVToColor(floatArrayOf(nh, ns, nv))
        hexText = String.format(Locale.US, "#%06X", argb and 0xFFFFFF)
        hexError = false
        onColorChanged(argb)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Preview banner
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = currentColor.copy(alpha = 0.16f),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, currentColor.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(currentColor)
                        .border(2.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f), CircleShape)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.theme_custom_title),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = String.format(Locale.US, "#%06X", currentArgb and 0xFFFFFF),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Quick preset circles
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QUICK_COLORS.forEachIndexed { idx, argb ->
                val isMatch = (argb and 0xFFFFFF) == (currentArgb and 0xFFFFFF)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color(argb))
                        .then(
                            if (isMatch) {
                                Modifier.border(2.5.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                            } else {
                                Modifier
                            }
                        )
                        .clickable {
                            OverlayUiKit.sound()
                            val hsv = FloatArray(3)
                            AndroidColor.colorToHSV(argb, hsv)
                            emit(hsv[0], hsv[1], hsv[2])
                        }
                        .testTag("custom_quick_color_$idx")
                ) {
                    if (isMatch) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        // Hue slider with rainbow bar
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = stringResource(R.string.theme_hue) + " (${hue.toInt()}°)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(rainbowBrush)
            )
            Slider(
                value = hue,
                onValueChange = { emit(it, sat, value) },
                valueRange = 0f..360f,
                colors = SliderDefaults.colors(thumbColor = currentColor, activeTrackColor = Color.Transparent, inactiveTrackColor = Color.Transparent),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("custom_color_hue_slider")
            )
        }

        // Saturation slider
        Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
            Text(
                text = stringResource(R.string.theme_saturation) + " (${(sat * 100).toInt()}%)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Slider(
                value = sat,
                onValueChange = { emit(hue, it, value) },
                valueRange = 0.15f..1f,
                colors = SliderDefaults.colors(thumbColor = currentColor, activeTrackColor = currentColor),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("custom_color_sat_slider")
            )
        }

        // Brightness slider
        Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
            Text(
                text = stringResource(R.string.theme_brightness) + " (${(value * 100).toInt()}%)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Slider(
                value = value,
                onValueChange = { emit(hue, sat, it) },
                valueRange = 0.35f..1f,
                colors = SliderDefaults.colors(thumbColor = currentColor, activeTrackColor = currentColor),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("custom_color_val_slider")
            )
        }

        // Hex input + Done button
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedTextField(
                value = hexText,
                onValueChange = { raw ->
                    val cleaned = raw.uppercase(Locale.US).take(7)
                    hexText = cleaned
                    val body = cleaned.removePrefix("#")
                    if (body.length == 6 && body.all { it in "0123456789ABCDEF" }) {
                        val parsed = (body.toLong(16) or 0xFF000000L).toInt()
                        val hsv = FloatArray(3)
                        AndroidColor.colorToHSV(parsed, hsv)
                        hue = hsv[0]
                        sat = hsv[1].coerceIn(0.15f, 1f)
                        value = hsv[2].coerceIn(0.35f, 1f)
                        hexError = false
                        onColorChanged(parsed)
                    } else {
                        hexError = true
                    }
                },
                label = { Text(stringResource(R.string.theme_hex_label)) },
                singleLine = true,
                isError = hexError,
                modifier = Modifier
                    .weight(1f)
                    .testTag("custom_color_hex_input")
            )
            if (onDone != null) {
                Button(
                    onClick = {
                        OverlayUiKit.sound()
                        onDone()
                    },
                    modifier = Modifier
                        .height(52.dp)
                        .testTag("custom_color_apply_button")
                ) {
                    Text(stringResource(R.string.theme_apply))
                }
            }
        }
    }
}

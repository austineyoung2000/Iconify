package com.drdisagree.reconify.features.home.notification.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.drdisagree.reconify.R
import androidx.compose.ui.window.Dialog
import com.drdisagree.reconify.data.models.NotificationPreview
import com.drdisagree.reconify.helpers.fromHexSafe
import com.github.skydoves.colorpicker.compose.BrightnessSlider
import com.github.skydoves.colorpicker.compose.HsvColorPicker
import com.github.skydoves.colorpicker.compose.rememberColorPickerController
import com.materialkolor.ktx.toHex

@Composable
fun NeonNotificationCard(notification: NotificationPreview, isSelected: Boolean, initial: String,
                         onClick: () -> Unit, onApply: (String) -> Unit, onDisable: () -> Unit) {
    val values = remember(notification.id) { initial.split('|') }
    var primary by rememberSaveable(notification.id) { mutableStateOf(values.getOrNull(0) ?: "#FF2196F3") }
    var secondary by rememberSaveable(notification.id) { mutableStateOf(values.getOrNull(1) ?: "#FF9C27B0") }
    var intensity by rememberSaveable(notification.id) { mutableFloatStateOf(values.getOrNull(2)?.toFloatOrNull()?.coerceIn(0f,100f) ?: 60f) }
    var transparency by rememberSaveable(notification.id) { mutableFloatStateOf(values.getOrNull(3)?.toFloatOrNull()?.coerceIn(0f,100f) ?: 20f) }
    var choosing by rememberSaveable(notification.id) { mutableIntStateOf(0) }
    NotificationCard(notification, isSelected, onClick,
        onActionClick = { onApply("$primary|$secondary|${intensity.toInt()}|${transparency.toInt()}") },
        onDisable = onDisable,
        extraContent = {
            Spacer(Modifier.height(12.dp))
            ColorChoice("Glow color", primary, { primary = "#FF2196F3" }) { choosing = 1 }
            if (notification.id == "22") ColorChoice("Second glow color", secondary, { secondary = "#FF9C27B0" }) { choosing = 2 }
            Text("Glow intensity: ${intensity.toInt()}%", style = MaterialTheme.typography.bodyMedium)
            Slider(value = intensity, onValueChange = { intensity = it }, valueRange = 0f..100f)
            Text("Background transparency: ${transparency.toInt()}%", style = MaterialTheme.typography.bodyMedium)
            Slider(value = transparency, onValueChange = { transparency = it }, valueRange = 0f..100f)
        })
    if (choosing != 0) {
        val current = if (choosing == 1) primary else secondary
        var draft by remember(choosing) { mutableStateOf(current) }
        val controller = rememberColorPickerController()
        Dialog(onDismissRequest = { choosing = 0 }) {
            Surface(shape = MaterialTheme.shapes.large, tonalElevation = 6.dp) {
                Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Choose glow color", style = MaterialTheme.typography.titleLarge)
                    HsvColorPicker(modifier = Modifier.padding(vertical = 16.dp).size(220.dp), controller = controller,
                        initialColor = Color.fromHexSafe(current) ?: Color.Blue,
                        onColorChanged = { draft = it.color.toHex() })
                    BrightnessSlider(modifier = Modifier.fillMaxWidth().height(28.dp), controller = controller)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { choosing = 0 }) { Text("Cancel") }
                        TextButton(onClick = { if (choosing == 1) primary = draft else secondary = draft; choosing = 0 }) { Text("Done") }
                    }
                }
            }
        }
    }
}

@Composable
private fun ColorChoice(label: String, color: String, onReset: () -> Unit, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onClick, modifier = Modifier.weight(1f)) {
            Text(label, modifier = Modifier.weight(1f))
            Box(Modifier.size(28.dp).background(Color.fromHexSafe(color) ?: Color.Blue, CircleShape))
        }
        IconButton(onClick = onReset) {
            Icon(painterResource(R.drawable.ic_reset), contentDescription = stringResource(R.string.btn_reset), modifier = Modifier.size(20.dp))
        }
    }
}

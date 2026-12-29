package com.example.ui.screens

import android.view.KeyEvent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Hardware
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.ButtonAction
import com.example.data.local.PalmaButtonSettings
import com.example.data.local.TapZonePreset
import com.example.reader.HardwareKeyController
import com.example.reader.KeyPressGesture
import com.example.ui.components.EInkCard
import com.example.ui.theme.LocalInkwellColors

private data class ActionPickerTarget(
    val title: String,
    val current: ButtonAction,
    val onSelect: (ButtonAction) -> Unit
)

@Composable
fun ButtonsScreen(
    settings: PalmaButtonSettings,
    hardwareKeyController: HardwareKeyController,
    activeProfileName: String? = null,
    onUpdateButtons: ((PalmaButtonSettings) -> PalmaButtonSettings) -> Unit
) {
    val inkColors = LocalInkwellColors.current
    val isCapturing by hardwareKeyController.isCapturingKey.collectAsStateWithLifecycle()
    val recentLogs by hardwareKeyController.recentKeyLogs.collectAsStateWithLifecycle()
    var pickerTarget by remember { mutableStateOf<ActionPickerTarget?>(null) }

    LaunchedEffect(Unit) {
        hardwareKeyController.capturedKeyCode.collect { keyCode ->
            onUpdateButtons { it.copy(smartButtonKeyCode = keyCode, smartButtonEnabled = true) }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Text(
                text = if (!activeProfileName.isNullOrBlank()) {
                    "BOOX PALMA 2 PRO • ${activeProfileName.uppercase()}"
                } else {
                    "BOOX PALMA 2 PRO HARDWARE"
                },
                style = MaterialTheme.typography.labelSmall,
                color = inkColors.accentRibbon
            )
            Text(
                text = "Physical Buttons",
                style = MaterialTheme.typography.headlineMedium
            )
        }

        HorizontalDivider(color = inkColors.borderSubtle)

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // Palma 2 Pro Schematic Card
            item {
                PalmaHardwareOverviewCard(settings = settings)
            }

            // Volume Rocker Mapping
            item {
                EInkCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Volume Rocker Page Turns", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Intercept Volume Up/Down inside the reader without triggering system volume HUD",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = settings.volumeButtonsEnabled,
                                onCheckedChange = { v -> onUpdateButtons { it.copy(volumeButtonsEnabled = v) } },
                                modifier = Modifier.testTag("buttons_volume_switch")
                            )
                        }

                        if (settings.volumeButtonsEnabled) {
                            Spacer(Modifier.height(10.dp))
                            HorizontalDivider(color = inkColors.borderSubtle)
                            Spacer(Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.SwapVert, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Column {
                                        Text("Invert Volume Buttons", style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            "Volume Up advances forward (one-handed grip)",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Switch(
                                    checked = settings.invertVolumeButtons,
                                    onCheckedChange = { v -> onUpdateButtons { it.copy(invertVolumeButtons = v) } },
                                    modifier = Modifier.testTag("buttons_invert_volume_switch")
                                )
                            }

                            Spacer(Modifier.height(8.dp))
                            MappingRow(
                                label = "Volume Up • Short Press",
                                value = settings.volumeUpAction.label,
                                onClick = {
                                    pickerTarget = ActionPickerTarget("Volume Up (Short)", settings.volumeUpAction) { a ->
                                        onUpdateButtons { it.copy(volumeUpAction = a) }
                                    }
                                }
                            )
                            MappingRow(
                                label = "Volume Down • Short Press",
                                value = settings.volumeDownAction.label,
                                onClick = {
                                    pickerTarget = ActionPickerTarget("Volume Down (Short)", settings.volumeDownAction) { a ->
                                        onUpdateButtons { it.copy(volumeDownAction = a) }
                                    }
                                }
                            )
                            MappingRow(
                                label = "Volume Up • Long Press",
                                value = settings.volumeUpLongAction.label,
                                onClick = {
                                    pickerTarget = ActionPickerTarget("Volume Up (Long)", settings.volumeUpLongAction) { a ->
                                        onUpdateButtons { it.copy(volumeUpLongAction = a) }
                                    }
                                }
                            )
                            MappingRow(
                                label = "Volume Down • Long Press",
                                value = settings.volumeDownLongAction.label,
                                onClick = {
                                    pickerTarget = ActionPickerTarget("Volume Down (Long)", settings.volumeDownLongAction) { a ->
                                        onUpdateButtons { it.copy(volumeDownLongAction = a) }
                                    }
                                }
                            )
                        }
                    }
                }
            }

            // Left Smart Button (Multi-Gesture + Raw OEM Key Capture!)
            item {
                EInkCard(strongBorder = true, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Palma Left Smart Button", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Bound Key: ${HardwareKeyController.readableKeyName(settings.smartButtonKeyCode)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = inkColors.accentRibbon
                                )
                            }
                            Switch(
                                checked = settings.smartButtonEnabled,
                                onCheckedChange = { v -> onUpdateButtons { it.copy(smartButtonEnabled = v) } },
                                modifier = Modifier.testTag("buttons_smart_switch")
                            )
                        }

                        if (settings.smartButtonEnabled) {
                            Spacer(Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = { hardwareKeyController.startKeyCapture() },
                                shape = MaterialTheme.shapes.small,
                                border = BorderStroke(1.5.dp, inkColors.borderStrong),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("buttons_capture_smart_key")
                            ) {
                                Icon(Icons.Default.RadioButtonChecked, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Capture Physical Smart Button KeyCode")
                            }

                            Spacer(Modifier.height(10.dp))
                            MappingRow(
                                label = "Smart Button • Short Press",
                                value = settings.smartButtonShortAction.label,
                                onClick = {
                                    pickerTarget = ActionPickerTarget("Smart Button (Short)", settings.smartButtonShortAction) { a ->
                                        onUpdateButtons { it.copy(smartButtonShortAction = a) }
                                    }
                                }
                            )
                            MappingRow(
                                label = "Smart Button • Double Press",
                                value = settings.smartButtonDoubleAction.label,
                                onClick = {
                                    pickerTarget = ActionPickerTarget("Smart Button (Double)", settings.smartButtonDoubleAction) { a ->
                                        onUpdateButtons { it.copy(smartButtonDoubleAction = a) }
                                    }
                                }
                            )
                            MappingRow(
                                label = "Smart Button • Long Press",
                                value = settings.smartButtonLongAction.label,
                                onClick = {
                                    pickerTarget = ActionPickerTarget("Smart Button (Long)", settings.smartButtonLongAction) { a ->
                                        onUpdateButtons { it.copy(smartButtonLongAction = a) }
                                    }
                                }
                            )
                        }
                    }
                }
            }

            // Tap Zones + Bluetooth Page Turner
            item {
                EInkCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.TouchApp, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Touchscreen Tap Zones", style = MaterialTheme.typography.titleMedium)
                        }
                        TapZonePreset.entries.forEach { preset ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(4.dp))
                                    .clickable { onUpdateButtons { it.copy(tapZonePreset = preset) } }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = settings.tapZonePreset == preset,
                                    onClick = { onUpdateButtons { it.copy(tapZonePreset = preset) } }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(preset.label, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        preset.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = inkColors.borderSubtle)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Bluetooth, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text("Bluetooth Page Turner / D-Pad", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "Map PageUp, PageDown, D-Pad & Spacebar clicks",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(
                                checked = settings.bluetoothTurnerEnabled,
                                onCheckedChange = { v -> onUpdateButtons { it.copy(bluetoothTurnerEnabled = v) } }
                            )
                        }
                    }
                }
            }

            // Live KeyEvent Monitor & Simulator
            item {
                EInkCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Hardware, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Live Hardware Key Monitor", style = MaterialTheme.typography.titleMedium)
                            }
                            if (recentLogs.isNotEmpty()) {
                                TextButton(onClick = hardwareKeyController::clearLogs) {
                                    Text("CLEAR")
                                }
                            }
                        }
                        Text(
                            "Press any physical button on your Palma 2 Pro or tap a test trigger below to verify mapped actions.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { hardwareKeyController.simulateKeyPress(KeyEvent.KEYCODE_VOLUME_UP, KeyPressGesture.SHORT) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("test_vol_up_btn"),
                                contentPadding = PaddingValues(horizontal = 6.dp)
                            ) {
                                Text("Vol +", style = MaterialTheme.typography.labelMedium)
                            }
                            OutlinedButton(
                                onClick = { hardwareKeyController.simulateKeyPress(KeyEvent.KEYCODE_VOLUME_DOWN, KeyPressGesture.SHORT) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("test_vol_down_btn"),
                                contentPadding = PaddingValues(horizontal = 6.dp)
                            ) {
                                Text("Vol -", style = MaterialTheme.typography.labelMedium)
                            }
                            OutlinedButton(
                                onClick = { hardwareKeyController.simulateKeyPress(settings.smartButtonKeyCode, KeyPressGesture.SHORT) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("test_smart_btn"),
                                contentPadding = PaddingValues(horizontal = 6.dp)
                            ) {
                                Text("Smart", style = MaterialTheme.typography.labelMedium)
                            }
                        }

                        if (recentLogs.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, inkColors.borderSubtle, RoundedCornerShape(4.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(4.dp))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                recentLogs.take(5).forEach { log ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "${log.keyName} • ${log.gesture.label}",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                        Text(
                                            text = "→ ${log.mappedAction?.shortLabel ?: "Unbound"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = inkColors.accentRibbon
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Interactive Hardware Key Capture Dialog
    if (isCapturing) {
        AlertDialog(
            onDismissRequest = { hardwareKeyController.cancelKeyCapture() },
            title = { Text("Listening for Palma Button…") },
            text = {
                Text(
                    "Press your Boox Palma 2 Pro's physical Left Smart Button (or any external hardware key) once to bind its Android KeyCode automatically.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(onClick = { hardwareKeyController.cancelKeyCapture() }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Action Picker Dialog
    pickerTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { pickerTarget = null },
            title = { Text(target.title) },
            text = {
                LazyColumn {
                    items(ButtonAction.entries.size) { idx ->
                        val action = ButtonAction.entries[idx]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    target.onSelect(action)
                                    pickerTarget = null
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = target.current == action,
                                onClick = {
                                    target.onSelect(action)
                                    pickerTarget = null
                                }
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(action.label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { pickerTarget = null }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun PalmaHardwareOverviewCard(settings: PalmaButtonSettings) {
    val inkColors = LocalInkwellColors.current
    val effectiveUp = if (settings.invertVolumeButtons) settings.volumeDownAction else settings.volumeUpAction
    val effectiveDown = if (settings.invertVolumeButtons) settings.volumeUpAction else settings.volumeDownAction

    EInkCard(
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("LEFT EDGE", style = MaterialTheme.typography.labelSmall, color = inkColors.accentRibbon)
                Text(
                    text = "Smart Key",
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = "1x ${settings.smartButtonShortAction.shortLabel}\n2x ${settings.smartButtonDoubleAction.shortLabel}\nHold ${settings.smartButtonLongAction.shortLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Minimalist Boox Palma 2 Pro silhouette
            Box(
                modifier = Modifier
                    .width(56.dp)
                    .height(102.dp)
                    .border(2.dp, inkColors.borderStrong, RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "PALMA\n2 PRO",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("RIGHT EDGE", style = MaterialTheme.typography.labelSmall, color = inkColors.accentRibbon)
                Text("Volume Rocker", style = MaterialTheme.typography.titleSmall)
                Text(
                    text = "Up: ${effectiveUp.shortLabel}\nDown: ${effectiveDown.shortLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun MappingRow(
    label: String,
    value: String,
    onClick: () -> Unit
) {
    val inkColors = LocalInkwellColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .clickable(onClick = onClick),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                color = inkColors.accentRibbon
            )
            Icon(
                Icons.Default.ChevronRight,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

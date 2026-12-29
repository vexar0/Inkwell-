package com.example.reader

import android.view.KeyEvent
import com.example.data.local.ButtonAction
import com.example.data.local.PalmaButtonSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class KeyPressGesture(val label: String) {
    SHORT("Short Press"),
    DOUBLE("Double Press"),
    LONG("Long Press")
}

data class HardwareKeyEventLog(
    val keyCode: Int,
    val keyName: String,
    val gesture: KeyPressGesture,
    val mappedAction: ButtonAction?,
    val timestamp: Long = System.currentTimeMillis()
)

data class DispatchedReaderAction(
    val action: ButtonAction,
    val sourceKeyName: String,
    val gesture: KeyPressGesture
)

/**
 * Intercepts physical hardware button events from MainActivity.dispatchKeyEvent()
 * specifically tailored for the Boox Palma 2 Pro (Volume Up/Down rocker, Left Smart Button
 * with short/double/long press detection, and Bluetooth page turners / D-Pad).
 */
class HardwareKeyController(private val scope: CoroutineScope) {

    @Volatile
    var isReaderActive: Boolean = false

    @Volatile
    var currentSettings: PalmaButtonSettings = PalmaButtonSettings()

    private val _isCapturingKey = MutableStateFlow(false)
    val isCapturingKey: StateFlow<Boolean> = _isCapturingKey.asStateFlow()

    private val _capturedKeyCode = MutableSharedFlow<Int>(extraBufferCapacity = 4)
    val capturedKeyCode: SharedFlow<Int> = _capturedKeyCode.asSharedFlow()

    private val _readerActions = MutableSharedFlow<DispatchedReaderAction>(extraBufferCapacity = 16)
    val readerActions: SharedFlow<DispatchedReaderAction> = _readerActions.asSharedFlow()

    private val _recentKeyLogs = MutableStateFlow<List<HardwareKeyEventLog>>(emptyList())
    val recentKeyLogs: StateFlow<List<HardwareKeyEventLog>> = _recentKeyLogs.asStateFlow()

    // Long-press and double-press tracking
    private val keyDownTimestamps = mutableMapOf<Int, Long>()
    private val longPressTriggered = mutableSetOf<Int>()
    private var pendingSmartShortJob: Job? = null
    private var lastSmartUpTime = 0L

    private val longPressThresholdMs = 480L
    private val doublePressWindowMs = 280L

    fun startKeyCapture() {
        _isCapturingKey.value = true
    }

    fun cancelKeyCapture() {
        _isCapturingKey.value = false
    }

    fun clearLogs() {
        _recentKeyLogs.value = emptyList()
    }

    /**
     * Called directly from MainActivity.dispatchKeyEvent(event).
     * Returns true when Inkwell consumes the physical button event (suppressing OS volume HUD).
     */
    fun onDispatchKeyEvent(event: KeyEvent): Boolean {
        val keyCode = event.keyCode

        // Never hijack Back / Home / Power keys
        if (keyCode == KeyEvent.KEYCODE_BACK ||
            keyCode == KeyEvent.KEYCODE_HOME ||
            keyCode == KeyEvent.KEYCODE_POWER
        ) {
            return false
        }

        // 1. Interactive Key Capture Mode in Buttons Screen
        if (_isCapturingKey.value) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                _isCapturingKey.value = false
                _capturedKeyCode.tryEmit(keyCode)
                appendLog(keyCode, KeyPressGesture.SHORT, null)
            }
            return true
        }

        val settings = currentSettings
        val isVolumeKey = keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN
        val isSmartKey = settings.smartButtonEnabled && keyCode == settings.smartButtonKeyCode
        val isBluetoothTurnerKey = settings.bluetoothTurnerEnabled && keyCode in setOf(
            KeyEvent.KEYCODE_PAGE_UP,
            KeyEvent.KEYCODE_PAGE_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_SPACE
        )

        val shouldHandle = (isVolumeKey && settings.volumeButtonsEnabled) || isSmartKey || isBluetoothTurnerKey
        if (!shouldHandle) {
            // Still record unrecognized hardware keys on ACTION_DOWN for the Buttons diagnostics monitor
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 && !isReaderActive) {
                appendLog(keyCode, KeyPressGesture.SHORT, null)
            }
            return false
        }

        // Only consume volume keys when reading (or log them when testing on Buttons screen)
        if (!isReaderActive) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                val previewAction = resolveAction(keyCode, KeyPressGesture.SHORT, settings)
                appendLog(keyCode, KeyPressGesture.SHORT, previewAction)
            }
            // Don't block normal volume adjustment outside reader unless it's the dedicated Smart Button
            return isSmartKey
        }

        return when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                if (event.repeatCount == 0) {
                    keyDownTimestamps[keyCode] = event.eventTime
                    longPressTriggered.remove(keyCode)
                } else if (!longPressTriggered.contains(keyCode)) {
                    val downAt = keyDownTimestamps[keyCode] ?: event.eventTime
                    if (event.eventTime - downAt >= longPressThresholdMs) {
                        longPressTriggered.add(keyCode)
                        emitResolved(keyCode, KeyPressGesture.LONG, settings)
                    }
                }
                true
            }
            KeyEvent.ACTION_UP -> {
                val wasLong = longPressTriggered.remove(keyCode)
                val downAt = keyDownTimestamps.remove(keyCode) ?: event.eventTime
                val heldDuration = event.eventTime - downAt

                if (!wasLong) {
                    if (heldDuration >= longPressThresholdMs) {
                        emitResolved(keyCode, KeyPressGesture.LONG, settings)
                    } else if (isSmartKey && settings.smartButtonDoubleAction != ButtonAction.NONE) {
                        val now = System.currentTimeMillis()
                        if (now - lastSmartUpTime <= doublePressWindowMs && pendingSmartShortJob != null) {
                            pendingSmartShortJob?.cancel()
                            pendingSmartShortJob = null
                            lastSmartUpTime = 0L
                            emitResolved(keyCode, KeyPressGesture.DOUBLE, settings)
                        } else {
                            lastSmartUpTime = now
                            pendingSmartShortJob?.cancel()
                            pendingSmartShortJob = scope.launch {
                                delay(doublePressWindowMs)
                                pendingSmartShortJob = null
                                emitResolved(keyCode, KeyPressGesture.SHORT, currentSettings)
                            }
                        }
                    } else {
                        emitResolved(keyCode, KeyPressGesture.SHORT, settings)
                    }
                }
                true
            }
            else -> true
        }
    }

    /**
     * Allows simulating a physical button press from the on-screen Palma Tester.
     */
    fun simulateKeyPress(keyCode: Int, gesture: KeyPressGesture) {
        val action = resolveAction(keyCode, gesture, currentSettings)
        appendLog(keyCode, gesture, action)
        if (isReaderActive && action != null && action != ButtonAction.NONE) {
            _readerActions.tryEmit(
                DispatchedReaderAction(
                    action = action,
                    sourceKeyName = readableKeyName(keyCode),
                    gesture = gesture
                )
            )
        }
    }

    private fun emitResolved(keyCode: Int, gesture: KeyPressGesture, settings: PalmaButtonSettings) {
        val action = resolveAction(keyCode, gesture, settings)
        appendLog(keyCode, gesture, action)
        if (action != null && action != ButtonAction.NONE) {
            _readerActions.tryEmit(
                DispatchedReaderAction(
                    action = action,
                    sourceKeyName = readableKeyName(keyCode),
                    gesture = gesture
                )
            )
        }
    }

    fun resolveAction(
        keyCode: Int,
        gesture: KeyPressGesture,
        settings: PalmaButtonSettings
    ): ButtonAction? {
        return when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> {
                if (!settings.volumeButtonsEnabled) return null
                when (gesture) {
                    KeyPressGesture.LONG ->
                        if (settings.invertVolumeButtons) settings.volumeDownLongAction else settings.volumeUpLongAction
                    else ->
                        if (settings.invertVolumeButtons) settings.volumeDownAction else settings.volumeUpAction
                }
            }
            KeyEvent.KEYCODE_VOLUME_DOWN -> {
                if (!settings.volumeButtonsEnabled) return null
                when (gesture) {
                    KeyPressGesture.LONG ->
                        if (settings.invertVolumeButtons) settings.volumeUpLongAction else settings.volumeDownLongAction
                    else ->
                        if (settings.invertVolumeButtons) settings.volumeUpAction else settings.volumeDownAction
                }
            }
            settings.smartButtonKeyCode -> {
                if (!settings.smartButtonEnabled) return null
                when (gesture) {
                    KeyPressGesture.SHORT -> settings.smartButtonShortAction
                    KeyPressGesture.DOUBLE -> settings.smartButtonDoubleAction
                    KeyPressGesture.LONG -> settings.smartButtonLongAction
                }
            }
            KeyEvent.KEYCODE_PAGE_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_SPACE ->
                if (settings.bluetoothTurnerEnabled) ButtonAction.NEXT_PAGE else null
            KeyEvent.KEYCODE_PAGE_UP, KeyEvent.KEYCODE_DPAD_LEFT ->
                if (settings.bluetoothTurnerEnabled) ButtonAction.PREV_PAGE else null
            else -> null
        }
    }

    private fun appendLog(keyCode: Int, gesture: KeyPressGesture, action: ButtonAction?) {
        val entry = HardwareKeyEventLog(
            keyCode = keyCode,
            keyName = readableKeyName(keyCode),
            gesture = gesture,
            mappedAction = action
        )
        _recentKeyLogs.value = (listOf(entry) + _recentKeyLogs.value).take(12)
    }

    companion object {
        fun readableKeyName(keyCode: Int): String {
            return when (keyCode) {
                KeyEvent.KEYCODE_VOLUME_UP -> "VOLUME_UP ($keyCode)"
                KeyEvent.KEYCODE_VOLUME_DOWN -> "VOLUME_DOWN ($keyCode)"
                KeyEvent.KEYCODE_F1 -> "SMART_KEY / F1 ($keyCode)"
                KeyEvent.KEYCODE_PAGE_UP -> "PAGE_UP ($keyCode)"
                KeyEvent.KEYCODE_PAGE_DOWN -> "PAGE_DOWN ($keyCode)"
                else -> "${KeyEvent.keyCodeToString(keyCode).removePrefix("KEYCODE_")} ($keyCode)"
            }
        }
    }
}

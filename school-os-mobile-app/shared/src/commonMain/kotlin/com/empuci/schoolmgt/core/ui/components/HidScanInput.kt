package com.empuci.schoolmgt.core.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.empuci.schoolmgt.core.scanning.ScanCoordinator
import com.empuci.schoolmgt.core.scanning.ScanEvent
import com.empuci.schoolmgt.core.scanning.ScanInputSource
import com.empuci.schoolmgt.core.scanning.ScanSuffix
import kotlinx.coroutines.delay
import kotlin.time.Clock

private const val HID_IDLE_TIMEOUT_MS = 750L
private const val HID_MAXIMUM_PAYLOAD_LENGTH = 2048

@Composable
fun HidScanInput(
    label: String,
    coordinator: ScanCoordinator? = null,
    onEvents: (List<ScanEvent>) -> Unit,
    modifier: Modifier = Modifier,
    suffix: ScanSuffix = ScanSuffix.ENTER,
    enabled: Boolean = true,
    idleTimeoutMs: Long = HID_IDLE_TIMEOUT_MS,
) {
    val latestOnEvents by rememberUpdatedState(onEvents)
    val activeCoordinator = remember(coordinator, suffix, idleTimeoutMs) {
        coordinator ?: ScanCoordinator(suffix = suffix, idleTimeoutMs = idleTimeoutMs)
    }
    require(activeCoordinator.suffix == suffix && activeCoordinator.idleTimeoutMs == idleTimeoutMs) {
        "HID input settings must match the shared ScanCoordinator"
    }
    val focusRequester = remember(activeCoordinator) { FocusRequester() }
    var value by remember(activeCoordinator) { mutableStateOf("") }
    var focused by remember(activeCoordinator) { mutableStateOf(false) }

    fun feed(text: String) {
        val events = activeCoordinator.feedText(text, ScanInputSource.UNKNOWN, Clock.System.now().toEpochMilliseconds())
        if (events.isNotEmpty()) latestOnEvents(events)
        if (events.any { it !is ScanEvent.Accepted && it !is ScanEvent.Duplicate }) value = ""
    }

    LaunchedEffect(value, suffix, idleTimeoutMs, activeCoordinator) {
        if (value.isBlank() || suffix != ScanSuffix.NONE) return@LaunchedEffect
        delay(idleTimeoutMs)
        val event = activeCoordinator.expire(Clock.System.now().toEpochMilliseconds())
        if (event != null) latestOnEvents(listOf(event))
        value = ""
    }

    DisposableEffect(activeCoordinator, coordinator) {
        onDispose {
            if (coordinator == null) activeCoordinator.dispose()
            else activeCoordinator.cancelPartial()?.let { latestOnEvents(listOf(it)) }
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            "USB/Bluetooth HID keyboard input is accepted only in this focused field. Source is advisory.",
            modifier = Modifier.padding(bottom = 6.dp),
        )
        OutlinedTextField(
            value = value,
            onValueChange = { next ->
                if (!enabled || activeCoordinator.requiresRearm) {
                    value = ""
                } else if (next.startsWith(value)) {
                    val delta = next.drop(value.length)
                    value = next.take(HID_MAXIMUM_PAYLOAD_LENGTH)
                    if (delta.isNotEmpty()) feed(delta)
                } else {
                    activeCoordinator.cancelPartial()?.let { latestOnEvents(listOf(it)) }
                    value = ""
                }
            },
            label = { Text(label) },
            supportingText = {
                Text(
                    if (activeCoordinator.requiresRearm) "Resume scanner input to retry."
                    else if (suffix == ScanSuffix.NONE) "A scan completes after ${idleTimeoutMs} ms of idle input."
                    else "Configured suffix: ${suffix.name.lowercase()}.",
                )
            },
            singleLine = true,
            enabled = enabled,
            readOnly = activeCoordinator.requiresRearm,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester)
                .onFocusChanged {
                    focused = it.isFocused
                    if (!it.isFocused && value.isNotEmpty()) {
                        activeCoordinator.cancelPartial()?.let { event -> latestOnEvents(listOf(event)) }
                        value = ""
                    }
                }
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown || value.isEmpty()) return@onPreviewKeyEvent false
                    when (event.key) {
                        Key.Enter -> {
                            feed("\r")
                            value = ""
                            true
                        }
                        Key.Tab -> {
                            feed("\t")
                            value = ""
                            true
                        }
                        else -> false
                    }
                },
        )
        Text(if (focused) "Scanner field focused." else "Focus the scan field before scanning.")
        if (activeCoordinator.requiresRearm) {
            Button(
                onClick = {
                    activeCoordinator.rearm()
                    value = ""
                    focusRequester.requestFocus()
                },
                enabled = enabled,
                modifier = Modifier.padding(top = 8.dp),
            ) {
                Text("Resume scanner input")
            }
        } else {
            Button(
                onClick = { focusRequester.requestFocus() },
                enabled = enabled,
                modifier = Modifier.padding(top = 8.dp),
            ) {
                Text("Focus scanner input")
            }
        }
    }
}

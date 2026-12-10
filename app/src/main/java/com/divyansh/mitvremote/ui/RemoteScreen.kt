package com.divyansh.mitvremote.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import com.divyansh.mitvremote.network.ConnectionState
import com.divyansh.mitvremote.network.RemoteKey
import com.divyansh.mitvremote.ui.theme.MiTVRemoteTheme

@Composable
fun RemoteScreen(
    connectionState: ConnectionState,
    savedHost: String,
    pendingCommands: Int,
    lastError: String?,
    feedbackMessage: String?,
    isErrorFeedback: Boolean,
    onReconnect: () -> Unit,
    onSaveHost: (String) -> Unit,
    onSendKey: (RemoteKey) -> Unit,
    onSendKeyDown: (RemoteKey, Int) -> Unit,
    onSendKeyUp: (RemoteKey) -> Unit,
    onSendText: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isConnected = connectionState is ConnectionState.Connected
    val controlsEnabled = isConnected
    var showIpDialog by rememberSaveable { mutableStateOf(false) }
    var ipDraft by rememberSaveable { mutableStateOf(savedHost) }
    var textFieldValue by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(""))
    }
    val haptic = LocalHapticFeedback.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when (connectionState) {
                        is ConnectionState.Connecting -> "Connecting…"
                        is ConnectionState.Connected -> "Connected to ${connectionState.host}"
                        is ConnectionState.Disconnected -> "Disconnected"
                        is ConnectionState.Failed -> "Disconnected / Failed"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (connectionState is ConnectionState.Failed) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
                if (pendingCommands > 0) {
                    Text(
                        text = "Queued: $pendingCommands",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (!isConnected && connectionState !is ConnectionState.Connecting) {
                TextButton(onClick = onReconnect) { Text("Reconnect") }
            }
            IconButton(onClick = {
                ipDraft = savedHost
                showIpDialog = true
            }) {
                Icon(RemoteIcons.Edit, contentDescription = "Edit IP")
            }
        }

        if (showIpDialog) {
            AlertDialog(
                onDismissRequest = { showIpDialog = false },
                title = { Text("TV IP address") },
                text = {
                    OutlinedTextField(
                        value = ipDraft,
                        onValueChange = { ipDraft = it },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Done,
                        ),
                    )
                },
                confirmButton = {
                    TextButton(
                        enabled = ipDraft.isNotBlank(),
                        onClick = {
                            showIpDialog = false
                            onSaveHost(ipDraft.trim())
                        },
                    ) { Text("Save") }
                },
                dismissButton = {
                    TextButton(onClick = { showIpDialog = false }) { Text("Cancel") }
                },
            )
        }

        if (!lastError.isNullOrBlank()) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = lastError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RemoteIconControl(
                    icon = RemoteIcons.Power,
                    contentDescription = "Power off",
                    enabled = controlsEnabled,
                    onClick = { onSendKey(RemoteKey.POWER) },
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                )

                RemoteIconControl(
                    icon = RemoteIcons.Mute,
                    contentDescription = "Mute",
                    enabled = controlsEnabled,
                    onClick = { onSendKey(RemoteKey.MUTE) },
                )

                RemoteIconControl(
                    icon = RemoteIcons.VolumeDown,
                    contentDescription = "Volume down",
                    enabled = controlsEnabled,
                    onClick = { onSendKey(RemoteKey.VOLUME_DOWN) },
                    repeatKey = RemoteKey.VOLUME_DOWN,
                    onSendKeyDown = onSendKeyDown,
                    onSendKeyUp = onSendKeyUp,
                )

                RemoteIconControl(
                    icon = RemoteIcons.VolumeUp,
                    contentDescription = "Volume up",
                    enabled = controlsEnabled,
                    onClick = { onSendKey(RemoteKey.VOLUME_UP) },
                    repeatKey = RemoteKey.VOLUME_UP,
                    onSendKeyDown = onSendKeyDown,
                    onSendKeyUp = onSendKeyUp,
                )
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(36.dp),
        ) {
            DPadSection(
                enabled = controlsEnabled,
                onSendKey = onSendKey,
                onSendKeyDown = onSendKeyDown,
                onSendKeyUp = onSendKeyUp,
                modifier = Modifier.padding(18.dp),
            )
        }

        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RemoteIconControl(
                    icon = RemoteIcons.Back,
                    contentDescription = "Back",
                    enabled = controlsEnabled,
                    onClick = { onSendKey(RemoteKey.BACK) },
                )

                RemoteIconControl(
                    icon = RemoteIcons.Home,
                    contentDescription = "Android TV Home",
                    enabled = controlsEnabled,
                    onClick = { onSendKey(RemoteKey.HOME) },
                )

                RemoteIconControl(
                    icon = RemoteIcons.PatchWallApps,
                    contentDescription = "Xiaomi PatchWall",
                    enabled = controlsEnabled,
                    onClick = { onSendKey(RemoteKey.PATCHWALL) },
                )
            }
        }

        OutlinedTextField(
            value = textFieldValue,
            onValueChange = { newValue ->
                val oldText = textFieldValue.text
                textFieldValue = newValue.copy(selection = TextRange(newValue.text.length))
                if (!isConnected || oldText == newValue.text) return@OutlinedTextField
                val diff = computeTextDiff(oldText, newValue.text)
                repeat(diff.deletedCount) { onSendKey(RemoteKey.BACKSPACE) }
                if (diff.insertedText.isNotEmpty()) onSendText(diff.insertedText)
            },
            label = { Text("Live TV Keyboard") },
            singleLine = true,
            enabled = isConnected,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Text,
                imeAction = ImeAction.Done,
                autoCorrectEnabled = false,
            ),
            keyboardActions = KeyboardActions(
                onDone = { if (isConnected) onSendKey(RemoteKey.ENTER) },
                onSend = { if (isConnected) onSendKey(RemoteKey.ENTER) },
            ),
            trailingIcon = {
                IconButton(onClick = { textFieldValue = TextFieldValue("") }) {
                    Icon(RemoteIcons.Clear, contentDescription = "Clear")
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )

        if (!feedbackMessage.isNullOrBlank()) {
            Text(
                text = feedbackMessage,
                style = MaterialTheme.typography.bodySmall,
                color = if (isErrorFeedback) MaterialTheme.colorScheme.error else
                    MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private data class TextDiff(val deletedCount: Int, val insertedText: String)

private fun computeTextDiff(oldText: String, newText: String): TextDiff {
    val minLength = minOf(oldText.length, newText.length)
    var prefixLength = 0
    while (prefixLength < minLength && oldText[prefixLength] == newText[prefixLength]) {
        prefixLength++
    }
    var suffixLength = 0
    while (
        suffixLength < minLength - prefixLength &&
        oldText[oldText.length - 1 - suffixLength] == newText[newText.length - 1 - suffixLength]
    ) {
        suffixLength++
    }
    return TextDiff(
        deletedCount = oldText.length - prefixLength - suffixLength,
        insertedText = newText.substring(prefixLength, newText.length - suffixLength),
    )
}

@Composable
private fun DPadSection(
    enabled: Boolean,
    onSendKey: (RemoteKey) -> Unit,
    onSendKeyDown: (RemoteKey, Int) -> Unit,
    onSendKeyUp: (RemoteKey) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RemoteIconControl(
            icon = RemoteIcons.ArrowUp,
            contentDescription = "Up",
            enabled = enabled,
            onClick = { onSendKey(RemoteKey.UP) },
            repeatKey = RemoteKey.UP,
            onSendKeyDown = onSendKeyDown,
            onSendKeyUp = onSendKeyUp,
            buttonSize = 60.dp,
            iconSize = 30.dp,
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RemoteIconControl(
                icon = RemoteIcons.ArrowLeft,
                contentDescription = "Left",
                enabled = enabled,
                onClick = { onSendKey(RemoteKey.LEFT) },
                repeatKey = RemoteKey.LEFT,
                onSendKeyDown = onSendKeyDown,
                onSendKeyUp = onSendKeyUp,
                buttonSize = 60.dp,
                iconSize = 30.dp,
            )

            Button(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onSendKey(RemoteKey.CENTER)
                },
                enabled = enabled,
                shape = CircleShape,
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.size(80.dp),
            ) {
                Text(
                    text = "OK",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }

            RemoteIconControl(
                icon = RemoteIcons.ArrowRight,
                contentDescription = "Right",
                enabled = enabled,
                onClick = { onSendKey(RemoteKey.RIGHT) },
                repeatKey = RemoteKey.RIGHT,
                onSendKeyDown = onSendKeyDown,
                onSendKeyUp = onSendKeyUp,
                buttonSize = 60.dp,
                iconSize = 30.dp,
            )
        }

        RemoteIconControl(
            icon = RemoteIcons.ArrowDown,
            contentDescription = "Down",
            enabled = enabled,
            onClick = { onSendKey(RemoteKey.DOWN) },
            repeatKey = RemoteKey.DOWN,
            onSendKeyDown = onSendKeyDown,
            onSendKeyUp = onSendKeyUp,
            buttonSize = 60.dp,
            iconSize = 30.dp,
        )
    }
}

@Composable
private fun RemoteIconControl(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
    repeatKey: RemoteKey? = null,
    onSendKeyDown: (RemoteKey, Int) -> Unit = { _, _ -> },
    onSendKeyUp: (RemoteKey) -> Unit = {},
    modifier: Modifier = Modifier,
    buttonSize: Dp = 56.dp,
    iconSize: Dp = 24.dp,
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer,
) {
    val haptic = LocalHapticFeedback.current
    if (repeatKey != null) {
        val repeatScope = rememberCoroutineScope()
        Box(
            modifier = modifier
                .size(buttonSize)
                .clip(CircleShape)
                .background(containerColor)
                .clearAndSetSemantics {
                    this.contentDescription = contentDescription
                    role = Role.Button
                    if (!enabled) disabled()
                }
                .pointerInput(enabled, repeatKey) {
                    if (enabled) {
                        detectTapGestures(
                            onPress = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onSendKeyDown(repeatKey, 0)
                                val repeatJob: Job = repeatScope.launch {
                                    delay(300)
                                    var repeatCount = 1
                                    while (isActive) {
                                        onSendKeyDown(repeatKey, repeatCount++)
                                        delay(100)
                                    }
                                }
                                try {
                                    tryAwaitRelease()
                                } finally {
                                    repeatJob.cancel()
                                    onSendKeyUp(repeatKey)
                                }
                            },
                        )
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(iconSize),
                tint = contentColor,
            )
        }
    } else {
        FilledTonalIconButton(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onClick()
            },
            enabled = enabled,
            shape = CircleShape,
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = containerColor,
                contentColor = contentColor,
            ),
            modifier = Modifier.size(buttonSize),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

private object RemoteIcons {
    val Edit: ImageVector by lazy {
        materialVector("Edit") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(3f, 17.25f)
                verticalLineTo(21f)
                horizontalLineTo(6.75f)
                lineTo(17.81f, 9.94f)
                lineTo(14.06f, 6.19f)
                lineTo(3f, 17.25f)
                close()
                moveTo(20.71f, 7.04f)
                curveTo(21.1f, 6.65f, 21.1f, 6.02f, 20.71f, 5.63f)
                lineTo(18.37f, 3.29f)
                curveTo(17.98f, 2.9f, 17.35f, 2.9f, 16.96f, 3.29f)
                lineTo(15.13f, 5.12f)
                lineTo(18.88f, 8.87f)
                lineTo(20.71f, 7.04f)
                close()
            }
        }
    }

    val Clear: ImageVector by lazy {
        materialVector("Clear") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(6.4f, 5f)
                lineTo(5f, 6.4f)
                lineTo(10.6f, 12f)
                lineTo(5f, 17.6f)
                lineTo(6.4f, 19f)
                lineTo(12f, 13.4f)
                lineTo(17.6f, 19f)
                lineTo(19f, 17.6f)
                lineTo(13.4f, 12f)
                lineTo(19f, 6.4f)
                lineTo(17.6f, 5f)
                lineTo(12f, 10.6f)
                close()
            }
        }
    }

    val Power: ImageVector by lazy {
        materialVector("Power") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(13f, 3f)
                horizontalLineTo(11f)
                verticalLineTo(13f)
                horizontalLineTo(13f)
                close()
                moveTo(17.83f, 5.17f)
                lineTo(16.41f, 6.59f)
                curveTo(17.99f, 7.86f, 19f, 9.81f, 19f, 12f)
                curveTo(19f, 15.87f, 15.87f, 19f, 12f, 19f)
                reflectiveCurveTo(5f, 15.87f, 5f, 12f)
                curveTo(5f, 9.81f, 6.01f, 7.86f, 7.58f, 6.58f)
                lineTo(6.17f, 5.17f)
                curveTo(4.23f, 6.82f, 3f, 9.26f, 3f, 12f)
                curveTo(3f, 16.97f, 7.03f, 21f, 12f, 21f)
                reflectiveCurveTo(21f, 16.97f, 21f, 12f)
                curveTo(21f, 9.26f, 19.77f, 6.82f, 17.83f, 5.17f)
                close()
            }
        }
    }

    val Mute: ImageVector by lazy {
        materialVector("Mute") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(16.5f, 12f)
                curveTo(16.5f, 10.23f, 15.48f, 8.71f, 14f, 7.97f)
                verticalLineTo(10.18f)
                lineTo(16.45f, 12.63f)
                curveTo(16.48f, 12.43f, 16.5f, 12.22f, 16.5f, 12f)
                close()
                moveTo(19f, 12f)
                curveTo(19f, 12.94f, 18.8f, 13.82f, 18.46f, 14.64f)
                lineTo(19.97f, 16.15f)
                curveTo(20.63f, 14.91f, 21f, 13.5f, 21f, 12f)
                curveTo(21f, 7.72f, 18.01f, 4.14f, 14f, 3.23f)
                verticalLineTo(5.29f)
                curveTo(16.89f, 6.15f, 19f, 8.83f, 19f, 12f)
                close()
                moveTo(4.27f, 3f)
                lineTo(3f, 4.27f)
                lineTo(7.73f, 9f)
                horizontalLineTo(3f)
                verticalLineTo(15f)
                horizontalLineTo(7f)
                lineTo(12f, 20f)
                verticalLineTo(13.27f)
                lineTo(16.25f, 17.52f)
                curveTo(15.58f, 18.04f, 14.83f, 18.45f, 14f, 18.7f)
                verticalLineTo(20.76f)
                curveTo(15.38f, 20.45f, 16.63f, 19.81f, 17.69f, 18.95f)
                lineTo(19.73f, 21f)
                lineTo(21f, 19.73f)
                lineTo(12f, 10.73f)
                lineTo(4.27f, 3f)
                close()
                moveTo(12f, 4f)
                lineTo(9.91f, 6.09f)
                lineTo(12f, 8.18f)
                verticalLineTo(4f)
                close()
            }
        }
    }

    val VolumeDown: ImageVector by lazy {
        materialVector("VolumeDown") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(18.5f, 12f)
                curveTo(18.5f, 10.23f, 17.48f, 8.71f, 16f, 7.97f)
                verticalLineTo(16.02f)
                curveTo(17.48f, 15.29f, 18.5f, 13.77f, 18.5f, 12f)
                close()
                moveTo(5f, 9f)
                verticalLineTo(15f)
                horizontalLineTo(9f)
                lineTo(14f, 20f)
                verticalLineTo(4f)
                lineTo(9f, 9f)
                horizontalLineTo(5f)
                close()
            }
        }
    }

    val VolumeUp: ImageVector by lazy {
        materialVector("VolumeUp") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(3f, 9f)
                verticalLineTo(15f)
                horizontalLineTo(7f)
                lineTo(12f, 20f)
                verticalLineTo(4f)
                lineTo(7f, 9f)
                horizontalLineTo(3f)
                close()
                moveTo(16.5f, 12f)
                curveTo(16.5f, 10.23f, 15.48f, 8.71f, 14f, 7.97f)
                verticalLineTo(16.02f)
                curveTo(15.48f, 15.29f, 16.5f, 13.77f, 16.5f, 12f)
                close()
                moveTo(14f, 3.23f)
                verticalLineTo(5.29f)
                curveTo(16.89f, 6.15f, 19f, 8.83f, 19f, 12f)
                reflectiveCurveTo(16.89f, 17.85f, 14f, 18.71f)
                verticalLineTo(20.77f)
                curveTo(18.01f, 19.86f, 21f, 16.28f, 21f, 12f)
                reflectiveCurveTo(18.01f, 4.14f, 14f, 3.23f)
                close()
            }
        }
    }

    val PatchWallApps: ImageVector by lazy {
        materialVector("PatchWallApps") {
            path(
                fill = SolidColor(Color.Black),
                pathFillType = PathFillType.NonZero,
            ) {
                moveTo(4f, 8f)
                horizontalLineTo(8f)
                verticalLineTo(4f)
                horizontalLineTo(4f)
                close()
                moveTo(10f, 20f)
                horizontalLineTo(14f)
                verticalLineTo(16f)
                horizontalLineTo(10f)
                close()
                moveTo(4f, 20f)
                horizontalLineTo(8f)
                verticalLineTo(16f)
                horizontalLineTo(4f)
                close()
                moveTo(4f, 14f)
                horizontalLineTo(8f)
                verticalLineTo(10f)
                horizontalLineTo(4f)
                close()
                moveTo(10f, 14f)
                horizontalLineTo(14f)
                verticalLineTo(10f)
                horizontalLineTo(10f)
                close()
                moveTo(16f, 4f)
                verticalLineTo(8f)
                horizontalLineTo(20f)
                verticalLineTo(4f)
                close()
                moveTo(10f, 8f)
                horizontalLineTo(14f)
                verticalLineTo(4f)
                horizontalLineTo(10f)
                close()
                moveTo(16f, 14f)
                horizontalLineTo(20f)
                verticalLineTo(10f)
                horizontalLineTo(16f)
                close()
                moveTo(16f, 20f)
                horizontalLineTo(20f)
                verticalLineTo(16f)
                horizontalLineTo(16f)
                close()
            }
        }
    }

    val ArrowUp: ImageVector by lazy {
        materialVector("ArrowUp") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(7.41f, 15.41f)
                lineTo(12f, 10.83f)
                lineTo(16.59f, 15.41f)
                lineTo(18f, 14f)
                lineTo(12f, 8f)
                lineTo(6f, 14f)
                close()
            }
        }
    }

    val ArrowDown: ImageVector by lazy {
        materialVector("ArrowDown") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(7.41f, 8.59f)
                lineTo(12f, 13.17f)
                lineTo(16.59f, 8.59f)
                lineTo(18f, 10f)
                lineTo(12f, 16f)
                lineTo(6f, 10f)
                close()
            }
        }
    }

    val ArrowLeft: ImageVector by lazy {
        materialVector("ArrowLeft") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(15.41f, 16.59f)
                lineTo(10.83f, 12f)
                lineTo(15.41f, 7.41f)
                lineTo(14f, 6f)
                lineTo(8f, 12f)
                lineTo(14f, 18f)
                close()
            }
        }
    }

    val ArrowRight: ImageVector by lazy {
        materialVector("ArrowRight") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(8.59f, 16.59f)
                lineTo(13.17f, 12f)
                lineTo(8.59f, 7.41f)
                lineTo(10f, 6f)
                lineTo(16f, 12f)
                lineTo(10f, 18f)
                close()
            }
        }
    }

    val Back: ImageVector by lazy {
        materialVector("Back") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(20f, 11f)
                horizontalLineTo(7.83f)
                lineTo(13.42f, 5.41f)
                lineTo(12f, 4f)
                lineTo(4f, 12f)
                lineTo(12f, 20f)
                lineTo(13.41f, 18.59f)
                lineTo(7.83f, 13f)
                horizontalLineTo(20f)
                close()
            }
        }
    }

    val Home: ImageVector by lazy {
        materialVector("Home") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(10f, 20f)
                verticalLineTo(14f)
                horizontalLineTo(14f)
                verticalLineTo(20f)
                horizontalLineTo(19f)
                verticalLineTo(12f)
                horizontalLineTo(22f)
                lineTo(12f, 3f)
                lineTo(2f, 12f)
                horizontalLineTo(5f)
                verticalLineTo(20f)
                close()
            }
        }
    }

    private fun materialVector(
        name: String,
        block: ImageVector.Builder.() -> Unit,
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply(block).build()
}

@Composable
internal fun ConnectionBanner(
    connectionState: ConnectionState,
    onGoToConnect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (connectionState) {
        is ConnectionState.Connected -> {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                ),
                modifier = modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Connected to ${connectionState.host}:${connectionState.port}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }
        }

        is ConnectionState.Connecting -> {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                ),
                modifier = modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "Connecting to TV…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }

        is ConnectionState.Disconnected -> {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ),
                modifier = modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Not connected to TV",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = onGoToConnect,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    ) {
                        Text("Connect")
                    }
                }
            }
        }

        is ConnectionState.Failed -> {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                ),
                modifier = modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Connection failed",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Text(
                            text = connectionState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                    OutlinedButton(
                        onClick = onGoToConnect,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    ) {
                        Text("Connect")
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun RemoteScreenPreview() {
    MiTVRemoteTheme {
        RemoteScreen(
            connectionState = ConnectionState.Connected("192.168.1.100", 6091),
            savedHost = "192.168.1.100",
            pendingCommands = 0,
            lastError = null,
            feedbackMessage = null,
            isErrorFeedback = false,
            onReconnect = {},
            onSaveHost = {},
            onSendKey = {},
            onSendKeyDown = { _, _ -> },
            onSendKeyUp = {},
            onSendText = {},
        )
    }
}

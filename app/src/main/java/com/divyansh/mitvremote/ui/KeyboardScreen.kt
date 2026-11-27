package com.divyansh.mitvremote.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.divyansh.mitvremote.network.ConnectionState
import com.divyansh.mitvremote.network.RemoteKey
import com.divyansh.mitvremote.ui.theme.MiTVRemoteTheme

internal data class TextDiff(
    val deletedCount: Int,
    val insertedText: String,
)

internal fun computeTextDiff(oldText: String, newText: String): TextDiff {
    val minLength = minOf(oldText.length, newText.length)
    var prefixLength = 0
    while (prefixLength < minLength && oldText[prefixLength] == newText[prefixLength]) {
        prefixLength++
    }

    var suffixLength = 0
    while (
        suffixLength < (minLength - prefixLength) &&
        oldText[oldText.length - 1 - suffixLength] == newText[newText.length - 1 - suffixLength]
    ) {
        suffixLength++
    }

    val deletedCount = oldText.length - prefixLength - suffixLength
    val insertedText = newText.substring(prefixLength, newText.length - suffixLength)
    return TextDiff(deletedCount = deletedCount, insertedText = insertedText)
}

@Composable
fun KeyboardScreen(
    connectionState: ConnectionState,
    isSending: Boolean,
    feedbackMessage: String?,
    isErrorFeedback: Boolean,
    onSendText: (String) -> Unit,
    onSendKey: (RemoteKey) -> Unit,
    onGoToConnect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var textFieldValue by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(""))
    }
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    val isConnected = connectionState is ConnectionState.Connected

    LaunchedEffect(isConnected) {
        if (isConnected) {
            withFrameNanos { }
            focusRequester.requestFocus()
            keyboardController?.show()
        } else {
            textFieldValue = TextFieldValue("")
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ConnectionBanner(
            connectionState = connectionState,
            onGoToConnect = onGoToConnect,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "TV Keyboard",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )

            if (isSending) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                    )
                    Text(
                        text = "Sending…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        OutlinedTextField(
            value = textFieldValue,
            onValueChange = { newValue ->
                val previousText = textFieldValue.text
                textFieldValue = newValue

                if (!isConnected || previousText == newValue.text) {
                    return@OutlinedTextField
                }

                val diff = computeTextDiff(previousText, newValue.text)
                repeat(diff.deletedCount) {
                    onSendKey(RemoteKey.BACKSPACE)
                }
                if (diff.insertedText.isNotEmpty()) {
                    onSendText(diff.insertedText)
                }
            },
            label = { Text("Live TV input") },
            placeholder = {
                Text(
                    if (isConnected) {
                        "Type with your keyboard…"
                    } else {
                        "Connect to your TV to type"
                    },
                )
            },
            singleLine = true,
            enabled = isConnected,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Text,
                imeAction = ImeAction.Done,
                autoCorrectEnabled = false,
            ),
            keyboardActions = KeyboardActions(
                onDone = {
                    if (isConnected) onSendKey(RemoteKey.ENTER)
                },
                onSend = {
                    if (isConnected) onSendKey(RemoteKey.ENTER)
                },
                onGo = {
                    if (isConnected) onSendKey(RemoteKey.ENTER)
                },
                onSearch = {
                    if (isConnected) onSendKey(RemoteKey.ENTER)
                },
            ),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester)
                .onPreviewKeyEvent { keyEvent ->
                    if (!isConnected || keyEvent.type != KeyEventType.KeyDown) {
                        return@onPreviewKeyEvent false
                    }
                    when (keyEvent.key) {
                        Key.Enter, Key.NumPadEnter -> {
                            onSendKey(RemoteKey.ENTER)
                            true
                        }
                        Key.Backspace -> {
                            val selection = textFieldValue.selection
                            val atStart = selection.collapsed && selection.start == 0
                            if (textFieldValue.text.isEmpty() || atStart) {
                                onSendKey(RemoteKey.BACKSPACE)
                                true
                            } else {
                                false
                            }
                        }
                        else -> false
                    }
                },
        )

        if (!feedbackMessage.isNullOrBlank()) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (isErrorFeedback) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = feedbackMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isErrorFeedback) {
                        MaterialTheme.colorScheme.onErrorContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(12.dp),
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun KeyboardScreenPreview() {
    MiTVRemoteTheme {
        KeyboardScreen(
            connectionState = ConnectionState.Connected("192.168.1.100", 6091),
            isSending = false,
            feedbackMessage = null,
            isErrorFeedback = false,
            onSendText = {},
            onSendKey = {},
            onGoToConnect = {},
        )
    }
}

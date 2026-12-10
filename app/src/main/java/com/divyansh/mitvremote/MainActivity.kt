package com.divyansh.mitvremote

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.divyansh.mitvremote.network.ConnectionState
import com.divyansh.mitvremote.network.MiLinkConnection
import com.divyansh.mitvremote.network.RemoteKey
import com.divyansh.mitvremote.ui.RemoteScreen
import com.divyansh.mitvremote.ui.theme.MiTVRemoteTheme
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

private sealed interface OutgoingCommand {
    data class Key(
        val key: RemoteKey,
        val action: KeyAction = KeyAction.TAP,
        val repeatCount: Int = 0,
    ) : OutgoingCommand
    data class Text(val text: String) : OutgoingCommand
}

private enum class KeyAction { TAP, DOWN, UP }

class MainActivity : ComponentActivity() {
    private val miLinkConnection = MiLinkConnection()
    private val preferences by lazy {
        getSharedPreferences(PREFERENCES_NAME, MODE_PRIVATE)
    }
    private val autoConnectObserver = LifecycleEventObserver { _, event ->
        if (event == Lifecycle.Event.ON_START) connectIfNeeded()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        lifecycle.addObserver(autoConnectObserver)
        setContent {
            MiTVRemoteTheme {
                MiTvRemoteApp(
                    connection = miLinkConnection,
                    initialHost = loadLastHost(),
                    onSaveHost = ::saveLastHost,
                )
            }
        }
    }

    override fun onDestroy() {
        lifecycle.removeObserver(autoConnectObserver)
        miLinkConnection.close()
        super.onDestroy()
    }

    private fun connectIfNeeded() {
        val state = miLinkConnection.state.value
        if (state !is ConnectionState.Connected && state !is ConnectionState.Connecting) {
            miLinkConnection.connect(loadLastHost(), BuildConfig.TV_PORT)
        }
    }

    private fun loadLastHost(): String =
        preferences.getString(PREFERENCE_LAST_HOST, BuildConfig.TV_IP) ?: BuildConfig.TV_IP

    private fun saveLastHost(host: String) {
        preferences.edit().putString(PREFERENCE_LAST_HOST, host).apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "mitv_remote"
        const val PREFERENCE_LAST_HOST = "last_connected_host"
    }
}

@Composable
private fun MiTvRemoteApp(
    connection: MiLinkConnection,
    initialHost: String,
    onSaveHost: (String) -> Unit,
) {
    val connectionState by connection.state.collectAsState()
    var savedHost by rememberSaveable { mutableStateOf(initialHost) }
    val pendingCountFlow = remember { MutableStateFlow(0) }
    val pendingCommands by pendingCountFlow.collectAsState()
    var remoteError by rememberSaveable { mutableStateOf<String?>(null) }
    var keyboardFeedback by rememberSaveable { mutableStateOf<String?>(null) }
    var keyboardFeedbackIsError by rememberSaveable { mutableStateOf(false) }
    val commandChannel = remember { Channel<OutgoingCommand>(Channel.UNLIMITED) }

    LaunchedEffect(Unit) {
        val state = connection.state.value
        if (state !is ConnectionState.Connected && state !is ConnectionState.Connecting) {
            connection.connect(savedHost, BuildConfig.TV_PORT)
        }
    }

    LaunchedEffect(connectionState) {
        if (connectionState is ConnectionState.Connected) {
            val host = (connectionState as ConnectionState.Connected).host
            savedHost = host
            onSaveHost(host)
        } else {
            val dropped = drainCommandChannel(commandChannel)
            if (dropped > 0) {
                pendingCountFlow.update { (it - dropped).coerceAtLeast(0) }
            }
        }
    }

    LaunchedEffect(connection) {
        for (command in commandChannel) {
            try {
                when (command) {
                    is OutgoingCommand.Key -> {
                        remoteError = null
                        val result = when (command.action) {
                            KeyAction.TAP -> connection.sendRemoteKey(command.key)
                            KeyAction.DOWN -> connection.sendKeyDown(
                                command.key.keyCode,
                                repeatCount = command.repeatCount,
                            )
                            KeyAction.UP -> connection.sendKeyUp(command.key.keyCode)
                        }
                        result.onFailure { error ->
                            val message = error.localizedMessage ?: "Failed to send ${command.key.name}."
                            remoteError = message
                            keyboardFeedback = message
                            keyboardFeedbackIsError = true
                            dropQueuedCommands(commandChannel, pendingCountFlow)
                        }
                    }

                    is OutgoingCommand.Text -> {
                        connection.sendText(command.text).onSuccess { summary ->
                            val skipped = summary.skippedCharacters.distinct()
                            keyboardFeedback = if (skipped.isEmpty()) {
                                null
                            } else {
                                "Skipped unsupported: ${skipped.joinToString(" ") { "'$it'" }}"
                            }
                            keyboardFeedbackIsError = false
                        }.onFailure { error ->
                            keyboardFeedback = error.localizedMessage ?: "Failed to send text."
                            keyboardFeedbackIsError = true
                            dropQueuedCommands(commandChannel, pendingCountFlow)
                        }
                    }

                }
            } finally {
                pendingCountFlow.update { (it - 1).coerceAtLeast(0) }
            }
        }
    }

    fun enqueueCommand(command: OutgoingCommand) {
        if (connectionState !is ConnectionState.Connected) return
        if (commandChannel.trySend(command).isSuccess) {
            pendingCountFlow.update { it + 1 }
        }
    }

    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
        RemoteScreen(
            connectionState = connectionState,
            savedHost = savedHost,
            pendingCommands = pendingCommands,
            lastError = if (connectionState is ConnectionState.Connected) remoteError else null,
            feedbackMessage = keyboardFeedback,
            isErrorFeedback = keyboardFeedbackIsError,
            onReconnect = { connection.connect(savedHost, BuildConfig.TV_PORT) },
            onSaveHost = { host ->
                savedHost = host
                onSaveHost(host)
                connection.disconnect()
                connection.connect(host, BuildConfig.TV_PORT)
            },
            onSendKey = { key -> enqueueCommand(OutgoingCommand.Key(key)) },
            onSendKeyDown = { key, repeatCount ->
                enqueueCommand(OutgoingCommand.Key(key, KeyAction.DOWN, repeatCount))
            },
            onSendKeyUp = { key -> enqueueCommand(OutgoingCommand.Key(key, KeyAction.UP)) },
            onSendText = { text -> enqueueCommand(OutgoingCommand.Text(text)) },
            modifier = Modifier.padding(innerPadding),
        )
    }
}

private fun dropQueuedCommands(
    channel: Channel<OutgoingCommand>,
    pendingCount: MutableStateFlow<Int>,
) {
    val dropped = drainCommandChannel(channel)
    if (dropped > 0) {
        pendingCount.update { (it - dropped).coerceAtLeast(0) }
    }
}

private fun drainCommandChannel(channel: Channel<OutgoingCommand>): Int {
    var dropped = 0
    while (channel.tryReceive().isSuccess) dropped++
    return dropped
}
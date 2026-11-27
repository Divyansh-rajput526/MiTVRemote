package com.divyansh.mitvremote

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.divyansh.mitvremote.network.ConnectionState
import com.divyansh.mitvremote.network.MiLinkConnection
import com.divyansh.mitvremote.network.RemoteKey
import com.divyansh.mitvremote.ui.ConnectionScreen
import com.divyansh.mitvremote.ui.KeyboardScreen
import com.divyansh.mitvremote.ui.RemoteScreen
import com.divyansh.mitvremote.ui.theme.MiTVRemoteTheme
import kotlinx.coroutines.channels.Channel

private enum class AppTab(val label: String, val badge: String) {
    CONNECT("Connect", "Wi-Fi"),
    REMOTE("Remote", "D-Pad"),
    KEYBOARD("Keyboard", "ABC"),
}

private sealed interface OutgoingCommand {
    data class Key(val key: RemoteKey) : OutgoingCommand
    data class Text(val text: String) : OutgoingCommand
}

class MainActivity : ComponentActivity() {
    private val miLinkConnection = MiLinkConnection()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MiTVRemoteTheme {
                MiTvRemoteApp(connection = miLinkConnection)
            }
        }
    }

    override fun onDestroy() {
        miLinkConnection.close()
        super.onDestroy()
    }
}

@Composable
private fun MiTvRemoteApp(connection: MiLinkConnection) {
    val connectionState by connection.state.collectAsState()

    var selectedTab by rememberSaveable { mutableStateOf(AppTab.CONNECT) }
    var pendingCommands by remember { mutableIntStateOf(0) }
    val isSending = pendingCommands > 0
    var remoteError by rememberSaveable { mutableStateOf<String?>(null) }
    var keyboardFeedback by rememberSaveable { mutableStateOf<String?>(null) }
    var keyboardFeedbackIsError by rememberSaveable { mutableStateOf(false) }

    val commandChannel = remember { Channel<OutgoingCommand>(Channel.UNLIMITED) }

    LaunchedEffect(connectionState) {
        if (connectionState !is ConnectionState.Connected) {
            val dropped = drainCommandChannel(commandChannel)
            if (dropped > 0) {
                pendingCommands = (pendingCommands - dropped).coerceAtLeast(0)
            }
        }
    }

    LaunchedEffect(connection) {
        for (command in commandChannel) {
            try {
                when (command) {
                    is OutgoingCommand.Key -> {
                        remoteError = null
                        val result = connection.sendRemoteKey(command.key)
                        result.onFailure { error ->
                            val message = error.localizedMessage ?: "Failed to send ${command.key.name}."
                            remoteError = message
                            keyboardFeedback = message
                            keyboardFeedbackIsError = true
                            val dropped = drainCommandChannel(commandChannel)
                            if (dropped > 0) {
                                pendingCommands = (pendingCommands - dropped).coerceAtLeast(1)
                            }
                        }
                    }

                    is OutgoingCommand.Text -> {
                        val result = connection.sendText(command.text)
                        result.onSuccess { summary ->
                            val skipped = summary.skippedCharacters.distinct()
                            if (skipped.isEmpty()) {
                                keyboardFeedback = null
                                keyboardFeedbackIsError = false
                            } else {
                                val skippedList = skipped.joinToString(" ") { "'$it'" }
                                keyboardFeedback = "Skipped unsupported: $skippedList"
                                keyboardFeedbackIsError = false
                            }
                        }.onFailure { error ->
                            keyboardFeedback = error.localizedMessage ?: "Failed to send text."
                            keyboardFeedbackIsError = true
                            val dropped = drainCommandChannel(commandChannel)
                            if (dropped > 0) {
                                pendingCommands = (pendingCommands - dropped).coerceAtLeast(1)
                            }
                        }
                    }
                }
            } finally {
                pendingCommands = (pendingCommands - 1).coerceAtLeast(0)
            }
        }
    }

    fun enqueueCommand(command: OutgoingCommand) {
        if (connectionState !is ConnectionState.Connected) return
        if (commandChannel.trySend(command).isSuccess) {
            pendingCommands++
        }
    }

    fun dispatchRemoteKey(key: RemoteKey) {
        if (isSending) return
        enqueueCommand(OutgoingCommand.Key(key))
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            NavigationBar {
                AppTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        icon = { Text(tab.badge) },
                        label = { Text(tab.label) },
                    )
                }
            }
        },
    ) { innerPadding ->
        val contentModifier = Modifier.padding(innerPadding)
        when (selectedTab) {
            AppTab.CONNECT -> ConnectionScreen(
                connectionState = connectionState,
                onConnect = { host ->
                    remoteError = null
                    keyboardFeedback = null
                    keyboardFeedbackIsError = false
                    connection.connect(host, BuildConfig.TV_PORT)
                },
                onDisconnect = {
                    remoteError = null
                    keyboardFeedback = null
                    keyboardFeedbackIsError = false
                    connection.disconnect()
                },
                modifier = contentModifier,
            )

            AppTab.REMOTE -> RemoteScreen(
                connectionState = connectionState,
                isSending = isSending,
                lastError = if (connectionState is ConnectionState.Connected) remoteError else null,
                onSendKey = ::dispatchRemoteKey,
                onGoToConnect = { selectedTab = AppTab.CONNECT },
                modifier = contentModifier,
            )

            AppTab.KEYBOARD -> KeyboardScreen(
                connectionState = connectionState,
                isSending = isSending,
                feedbackMessage = keyboardFeedback,
                isErrorFeedback = keyboardFeedbackIsError,
                onSendText = { text -> enqueueCommand(OutgoingCommand.Text(text)) },
                onSendKey = { key -> enqueueCommand(OutgoingCommand.Key(key)) },
                onGoToConnect = { selectedTab = AppTab.CONNECT },
                modifier = contentModifier,
            )
        }
    }
}

private fun drainCommandChannel(channel: Channel<OutgoingCommand>): Int {
    var dropped = 0
    while (channel.tryReceive().isSuccess) {
        dropped++
    }
    return dropped
}

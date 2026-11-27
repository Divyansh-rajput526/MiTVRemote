package com.divyansh.mitvremote.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.divyansh.mitvremote.BuildConfig
import com.divyansh.mitvremote.network.ConnectionState
import com.divyansh.mitvremote.ui.theme.MiTVRemoteTheme

@Composable
fun ConnectionScreen(
    connectionState: ConnectionState,
    onConnect: (String) -> Unit,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var ipAddress by rememberSaveable { mutableStateOf(BuildConfig.TV_IP) }
    val focusManager = LocalFocusManager.current

    val isConnecting = connectionState is ConnectionState.Connecting
    val isConnected = connectionState is ConnectionState.Connected
    val canEditIp = !isConnecting && !isConnected
    val canConnect = canEditIp && ipAddress.isNotBlank()

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "Mi TV Remote",
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = "Xiaomi MiLink • Port ${BuildConfig.TV_PORT}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(modifier = Modifier.height(28.dp))

        StatusCard(
            connectionState = connectionState,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(modifier = Modifier.height(24.dp))

        OutlinedTextField(
            value = ipAddress,
            onValueChange = { ipAddress = it },
            label = { Text("TV IP Address") },
            placeholder = { Text("e.g. 192.168.1.100") },
            singleLine = true,
            enabled = canEditIp,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(
                onDone = {
                    focusManager.clearFocus()
                    if (canConnect) {
                        onConnect(ipAddress)
                    }
                },
            ),
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(modifier = Modifier.height(20.dp))

        if (isConnected) {
            OutlinedButton(
                onClick = onDisconnect,
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                Text(
                    text = "Disconnect",
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        } else {
            Button(
                onClick = {
                    focusManager.clearFocus()
                    onConnect(ipAddress)
                },
                enabled = canConnect,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                if (isConnecting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Text(
                        text = "Connect",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusCard(
    connectionState: ConnectionState,
    modifier: Modifier = Modifier,
) {
    val (statusLabel, detailText, indicatorColor, containerColor) = when (connectionState) {
        is ConnectionState.Disconnected -> StatusVisuals(
            label = "Disconnected",
            detail = "Enter your TV's local IP address and tap Connect.",
            indicatorColor = MaterialTheme.colorScheme.outline,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        )
        is ConnectionState.Connecting -> StatusVisuals(
            label = "Connecting",
            detail = "Opening TCP connection to ${connectionState.host}:${connectionState.port}…",
            indicatorColor = MaterialTheme.colorScheme.primary,
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
        )
        is ConnectionState.Connected -> StatusVisuals(
            label = "Connected",
            detail = "Connected to ${connectionState.host}:${connectionState.port}",
            indicatorColor = Color(0xFF2E7D32),
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
        )
        is ConnectionState.Failed -> StatusVisuals(
            label = "Connection failed",
            detail = connectionState.message,
            indicatorColor = MaterialTheme.colorScheme.error,
            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
        )
    }

    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = containerColor),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (connectionState is ConnectionState.Connecting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = indicatorColor,
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(indicatorColor),
                    )
                }

                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            AnimatedVisibility(visible = detailText.isNotBlank()) {
                Text(
                    text = detailText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (connectionState is ConnectionState.Failed) {
                        MaterialTheme.colorScheme.onErrorContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

private data class StatusVisuals(
    val label: String,
    val detail: String,
    val indicatorColor: Color,
    val containerColor: Color,
)

@Preview(showBackground = true)
@Composable
private fun ConnectionScreenDisconnectedPreview() {
    MiTVRemoteTheme {
        ConnectionScreen(
            connectionState = ConnectionState.Disconnected,
            onConnect = {},
            onDisconnect = {},
        )
    }
}

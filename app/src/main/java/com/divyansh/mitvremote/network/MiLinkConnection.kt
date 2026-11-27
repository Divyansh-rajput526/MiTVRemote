package com.divyansh.mitvremote.network

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.ConnectException
import java.net.InetSocketAddress
import java.net.NoRouteToHostException
import java.net.Socket
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * Represents the lifecycle state of a TCP connection to the Xiaomi TV.
 */
sealed interface ConnectionState {
    data object Disconnected : ConnectionState

    data class Connecting(
        val host: String,
        val port: Int,
    ) : ConnectionState

    data class Connected(
        val host: String,
        val port: Int,
    ) : ConnectionState

    data class Failed(
        val message: String,
    ) : ConnectionState
}

/**
 * Result of sending a text string to the TV.
 */
data class SendTextResult(
    val sentCount: Int,
    val skippedCharacters: List<Char>,
)

/**
 * Manages a persistent TCP socket connection and serialized MiLink key commands.
 */
class MiLinkConnection(
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : Closeable {

    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val stateLock = Any()
    private val commandMutex = Mutex()

    private val _state = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val state: StateFlow<ConnectionState> = _state.asStateFlow()

    private var socket: Socket? = null
    private var inputStream: InputStream? = null
    private var outputStream: OutputStream? = null
    private var connectJob: Job? = null
    private var nextEventId: Long = initialEventId()

    /**
     * Initiates a TCP connection to [host] on [port] off the main thread.
     *
     * Calls while already connecting or connected are ignored to prevent concurrent attempts.
     */
    fun connect(host: String, port: Int = DEFAULT_PORT) {
        val trimmedHost = host.trim()
        if (trimmedHost.isEmpty()) {
            _state.value = ConnectionState.Failed("Please enter the TV IP address.")
            return
        }

        synchronized(stateLock) {
            when (_state.value) {
                is ConnectionState.Connecting,
                is ConnectionState.Connected -> return
                is ConnectionState.Disconnected,
                is ConnectionState.Failed -> Unit
            }
            _state.value = ConnectionState.Connecting(trimmedHost, port)
        }

        val job = scope.launch {
            var newSocket: Socket? = null
            try {
                newSocket = Socket().apply {
                    tcpNoDelay = true
                    keepAlive = true
                }

                synchronized(stateLock) {
                    if (_state.value !is ConnectionState.Connecting) {
                        closeQuietly(newSocket, null, null)
                        return@launch
                    }
                    socket = newSocket
                }

                newSocket.connect(InetSocketAddress(trimmedHost, port), CONNECT_TIMEOUT_MS)
                newSocket.soTimeout = READ_TIMEOUT_MS

                val inStream = newSocket.getInputStream()
                val outStream = newSocket.getOutputStream()

                synchronized(stateLock) {
                    if (_state.value !is ConnectionState.Connecting || socket !== newSocket) {
                        closeQuietly(newSocket, inStream, outStream)
                        return@launch
                    }
                    inputStream = inStream
                    outputStream = outStream
                    nextEventId = initialEventId()
                    _state.value = ConnectionState.Connected(trimmedHost, port)
                }
            } catch (e: Exception) {
                closeQuietly(newSocket, null, null)
                synchronized(stateLock) {
                    if (socket === newSocket) {
                        socket = null
                        inputStream = null
                        outputStream = null
                    }
                    if (_state.value is ConnectionState.Connecting) {
                        _state.value = ConnectionState.Failed(formatConnectError(e, trimmedHost, port))
                    }
                }
            }
        }

        synchronized(stateLock) {
            connectJob = job
        }
    }

    /**
     * Sends a single remote key press (ACTION_DOWN + ACK, then ACTION_UP + ACK).
     */
    suspend fun sendRemoteKey(key: RemoteKey): Result<Unit> =
        sendKey(keyCode = key.keyCode, metaState = 0)

    /**
     * Sends a key press with [keyCode] and [metaState] over the persistent socket.
     */
    suspend fun sendKey(keyCode: Int, metaState: Int = 0): Result<Unit> = withContext(ioDispatcher) {
        commandMutex.withLock {
            runCatching {
                val activeConnection = requireActiveConnection()
                sendKeyPressLocked(activeConnection, keyCode, metaState)
            }
        }
    }

    /**
     * Sends each supported character in [text] sequentially over the persistent socket.
     * Characters without a verified MiLink mapping are skipped and reported in [SendTextResult].
     */
    suspend fun sendText(text: String): Result<SendTextResult> = withContext(ioDispatcher) {
        commandMutex.withLock {
            runCatching {
                val activeConnection = requireActiveConnection()
                var sentCount = 0
                val skipped = mutableListOf<Char>()

                for (ch in text) {
                    val spec = MiLinkKeyMap.mapCharacter(ch)
                    if (spec == null) {
                        skipped.add(ch)
                        continue
                    }
                    sendKeyPressLocked(activeConnection, spec.keyCode, spec.metaState)
                    sentCount++
                    delay(50)
                }

                SendTextResult(sentCount = sentCount, skippedCharacters = skipped)
            }
        }
    }

    /**
     * Explicitly closes the active connection (or cancels an in-progress attempt)
     * and resets the state to [ConnectionState.Disconnected].
     */
    fun disconnect() {
        val activeSocket: Socket?
        val activeIn: InputStream?
        val activeOut: OutputStream?
        val activeJob: Job?

        synchronized(stateLock) {
            activeSocket = socket
            activeIn = inputStream
            activeOut = outputStream
            activeJob = connectJob

            socket = null
            inputStream = null
            outputStream = null
            connectJob = null
            _state.value = ConnectionState.Disconnected
        }

        activeJob?.cancel()
        scope.launch {
            closeQuietly(activeSocket, activeIn, activeOut)
        }
    }

    /**
     * Releases all socket resources and cancels internal coroutines.
     * Call when the owning component (e.g. Activity) is destroyed.
     */
    override fun close() {
        val activeSocket: Socket?
        val activeIn: InputStream?
        val activeOut: OutputStream?

        synchronized(stateLock) {
            activeSocket = socket
            activeIn = inputStream
            activeOut = outputStream

            socket = null
            inputStream = null
            outputStream = null
            connectJob?.cancel()
            connectJob = null
            _state.value = ConnectionState.Disconnected
        }

        scope.cancel()
        closeQuietly(activeSocket, activeIn, activeOut)
    }

    private data class ActiveConnection(
        val socket: Socket,
        val inputStream: InputStream,
        val outputStream: OutputStream,
    )

    private fun requireActiveConnection(): ActiveConnection {
        synchronized(stateLock) {
            val currentSocket = socket
            val inStream = inputStream
            val outStream = outputStream
            if (_state.value !is ConnectionState.Connected ||
                currentSocket == null ||
                inStream == null ||
                outStream == null
            ) {
                throw IllegalStateException("Not connected to TV.")
            }
            return ActiveConnection(currentSocket, inStream, outStream)
        }
    }

    private fun sendKeyPressLocked(
        connection: ActiveConnection,
        keyCode: Int,
        metaState: Int,
    ) {
        try {
            val downEventId = allocateEventId()
            val downFrame = MiLinkProtocol.encodeKeyFrame(
                eventId = downEventId,
                action = MiLinkProtocol.ACTION_DOWN,
                keyCode = keyCode,
                metaState = metaState,
            )
            connection.outputStream.write(downFrame)
            connection.outputStream.flush()
            awaitAck(connection.inputStream, downEventId)

            val upEventId = allocateEventId()
            val upFrame = MiLinkProtocol.encodeKeyFrame(
                eventId = upEventId,
                action = MiLinkProtocol.ACTION_UP,
                keyCode = keyCode,
                metaState = metaState,
            )
            connection.outputStream.write(upFrame)
            connection.outputStream.flush()
            awaitAck(connection.inputStream, upEventId)
        } catch (e: Exception) {
            handleCommandFailure(connection.socket, e)
            throw e
        }
    }

    private fun awaitAck(inStream: InputStream, expectedEventId: Long) {
        while (true) {
            val frame = MiLinkProtocol.readFrame(inStream)
            when (frame.frameType) {
                MiLinkProtocol.FRAME_TYPE_HEARTBEAT -> continue
                MiLinkProtocol.FRAME_TYPE_KEY -> {
                    val response = MiLinkProtocol.parseType4Response(frame.payload) ?: continue
                    if (response.commandCode == MiLinkProtocol.COMMAND_ACK &&
                        response.eventId == expectedEventId
                    ) {
                        return
                    }
                }
                else -> continue
            }
        }
    }

    private fun allocateEventId(): Long {
        val current = nextEventId
        nextEventId = (current + 1L) and 0xFFFF_FFFFL
        return current
    }

    private fun initialEventId(): Long = (System.currentTimeMillis() / 1000L) % 100_000L

    private fun handleCommandFailure(failedSocket: Socket, error: Exception) {
        val activeSocket: Socket?
        val activeIn: InputStream?
        val activeOut: OutputStream?
        val message = formatCommandError(error)

        synchronized(stateLock) {
            if (socket !== failedSocket) {
                return
            }

            activeSocket = socket
            activeIn = inputStream
            activeOut = outputStream

            socket = null
            inputStream = null
            outputStream = null
            if (_state.value is ConnectionState.Connected) {
                _state.value = ConnectionState.Failed(message)
            }
        }

        closeQuietly(activeSocket, activeIn, activeOut)
    }

    private fun closeQuietly(
        targetSocket: Socket?,
        inStream: InputStream?,
        outStream: OutputStream?,
    ) {
        try {
            inStream?.close()
        } catch (_: IOException) {
        }
        try {
            outStream?.close()
        } catch (_: IOException) {
        }
        try {
            targetSocket?.close()
        } catch (_: IOException) {
        }
    }

    private fun formatConnectError(
        error: Exception,
        host: String,
        port: Int,
    ): String = when (error) {
        is SocketTimeoutException ->
            "Connection timed out after ${CONNECT_TIMEOUT_MS / 1000}s while reaching $host:$port. " +
                "Verify the TV is powered on and on the same Wi-Fi network."
        is UnknownHostException ->
            "Invalid or unreachable host: $host."
        is NoRouteToHostException ->
            "No route to $host. Check that your phone and TV are on the same Wi-Fi network."
        is ConnectException ->
            "Connection refused by $host:$port. If you recently disconnected, wait 10–15 seconds and retry."
        is SecurityException ->
            "Network permission denied (${error.localizedMessage ?: "security error"})."
        is SocketException ->
            "Socket error: ${error.localizedMessage ?: error.javaClass.simpleName}."
        else ->
            error.localizedMessage ?: "Failed to connect to $host:$port."
    }

    private fun formatCommandError(error: Exception): String = when (error) {
        is SocketTimeoutException ->
            "Timed out waiting for TV acknowledgement (${READ_TIMEOUT_MS / 1000}s). Connection closed."
        is EOFException ->
            "TV closed the connection."
        is SocketException ->
            "Connection lost: ${error.localizedMessage ?: error.javaClass.simpleName}."
        else ->
            error.localizedMessage ?: "Command failed and connection was closed."
    }

    companion object {
        const val DEFAULT_PORT = 6091
        const val CONNECT_TIMEOUT_MS = 5_000
        const val READ_TIMEOUT_MS = 15_000
    }
}

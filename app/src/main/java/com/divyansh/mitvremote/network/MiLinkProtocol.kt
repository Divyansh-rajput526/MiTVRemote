package com.divyansh.mitvremote.network

import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Low-level MiLink TCP frame encoder/decoder.
 *
 * Frame layout:
 * - Frame type: 1 byte
 * - Payload length: 2-byte unsigned big-endian integer
 * - Payload: [payloadLength] bytes
 */
internal object MiLinkProtocol {
    const val FRAME_TYPE_HEARTBEAT = 2
    const val FRAME_TYPE_KEY = 4

    const val COMMAND_SEND_KEY = 1
    const val COMMAND_ACK = 2

    const val ACTION_DOWN = 0
    const val ACTION_UP = 1

    private const val HEADER_SIZE = 3
    private const val TLV_DATA_SIZE = 58
    private const val TYPE4_PAYLOAD_SIZE = 1 + 4 + 2 + TLV_DATA_SIZE

    private const val TAG_META_STATE: Byte = 1
    private const val TAG_ACTION: Byte = 2
    private const val TAG_KEY_CODE: Byte = 3
    private const val TAG_SCAN_CODE: Byte = 4
    private const val TAG_REPEAT_COUNT: Byte = 5
    private const val TAG_FLAGS: Byte = 6
    private const val TAG_DOWN_TIME: Byte = 7
    private const val TAG_EVENT_TIME: Byte = 8
    private const val TAG_DEVICE_ID: Byte = 10
    private const val TAG_SOURCE: Byte = 11

    private const val DEFAULT_DEVICE_ID = -1
    private const val DEFAULT_SOURCE = 0x101

    /**
     * Encodes a Type 4 key event frame with big-endian fields and TLV data.
     */
    fun encodeKeyFrame(
        eventId: Long,
        action: Int,
        keyCode: Int,
        metaState: Int,
        repeatCount: Int = 0,
    ): ByteArray {
        val buffer = ByteBuffer.allocate(HEADER_SIZE + TYPE4_PAYLOAD_SIZE)
            .order(ByteOrder.BIG_ENDIAN)

        // Frame header
        buffer.put(FRAME_TYPE_KEY.toByte())
        buffer.putShort(TYPE4_PAYLOAD_SIZE.toShort())

        // Type 4 payload header
        buffer.put(COMMAND_SEND_KEY.toByte())
        buffer.putInt((eventId and 0xFFFF_FFFFL).toInt())
        buffer.putShort(TLV_DATA_SIZE.toShort())

        // TLV entries (1-byte tag + raw big-endian value, no per-TLV length field)
        buffer.put(TAG_META_STATE).putInt(metaState)
        buffer.put(TAG_ACTION).putInt(action)
        buffer.put(TAG_KEY_CODE).putInt(keyCode)
        buffer.put(TAG_SCAN_CODE).putInt(0)
        buffer.put(TAG_REPEAT_COUNT).putInt(repeatCount)
        buffer.put(TAG_FLAGS).putInt(0)
        buffer.put(TAG_DOWN_TIME).putLong(0L)
        buffer.put(TAG_EVENT_TIME).putLong(0L)
        buffer.put(TAG_DEVICE_ID).putInt(DEFAULT_DEVICE_ID)
        buffer.put(TAG_SOURCE).putInt(DEFAULT_SOURCE)

        return buffer.array()
    }

    fun encodeHeartbeatFrame(): ByteArray = byteArrayOf(
        FRAME_TYPE_HEARTBEAT.toByte(),
        0,
        0,
    )

    /**
     * Reads one complete MiLink TCP frame from [input], handling partial TCP reads.
     *
     * @throws EOFException if the remote peer closes the stream mid-frame or before the header.
     */
    fun readFrame(input: InputStream): MiLinkFrame {
        val header = readExactly(input, HEADER_SIZE)
        val frameType = header[0].toInt() and 0xFF
        val payloadLength = ((header[1].toInt() and 0xFF) shl 8) or (header[2].toInt() and 0xFF)
        val payload = if (payloadLength == 0) {
            ByteArray(0)
        } else {
            readExactly(input, payloadLength)
        }
        return MiLinkFrame(frameType = frameType, payload = payload)
    }

    /**
     * Parses a Type 4 response payload if it contains at least 7 bytes
     * (command code + 32-bit event ID + 16-bit data length).
     */
    fun parseType4Response(payload: ByteArray): Type4Response? {
        if (payload.size < 7) return null
        val commandCode = payload[0].toInt() and 0xFF
        val eventId = ((payload[1].toLong() and 0xFFL) shl 24) or
            ((payload[2].toLong() and 0xFFL) shl 16) or
            ((payload[3].toLong() and 0xFFL) shl 8) or
            (payload[4].toLong() and 0xFFL)
        return Type4Response(commandCode = commandCode, eventId = eventId)
    }

    private fun readExactly(input: InputStream, length: Int): ByteArray {
        if (length <= 0) return ByteArray(0)
        val result = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val read = input.read(result, offset, length - offset)
            if (read == -1) {
                throw EOFException("Connection closed by TV while reading frame")
            }
            if (read == 0) {
                throw IOException("Unexpected zero-byte read from socket stream")
            }
            offset += read
        }
        return result
    }
}

internal data class MiLinkFrame(
    val frameType: Int,
    val payload: ByteArray,
)

internal data class Type4Response(
    val commandCode: Int,
    val eventId: Long,
)

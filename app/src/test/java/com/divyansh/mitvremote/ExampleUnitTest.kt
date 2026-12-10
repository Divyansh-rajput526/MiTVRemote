package com.divyansh.mitvremote

import org.junit.Test

import org.junit.Assert.*

/**
 * Example local unit test, which will execute on the development machine (host).
 *
 * See [testing documentation](http://d.android.com/tools/testing).
 */
class ExampleUnitTest {
    @Test
    fun addition_isCorrect() {
        assertEquals(4, 2 + 2)
    }

    @Test
    fun keyFrameEncodesRepeatCount() {
        val frame = com.divyansh.mitvremote.network.MiLinkProtocol.encodeKeyFrame(
            eventId = 1,
            action = com.divyansh.mitvremote.network.MiLinkProtocol.ACTION_DOWN,
            keyCode = 24,
            metaState = 0,
            repeatCount = 4,
        )

        val repeatCount = java.nio.ByteBuffer.wrap(frame)
            .order(java.nio.ByteOrder.BIG_ENDIAN)
            .getInt(31)
        assertEquals(4, repeatCount)
    }

    @Test
    fun mapsCommonUrlAndSearchCharacters() {
        val mappings = mapOf(
            '/' to com.divyansh.mitvremote.network.KeyEventSpec(76, 0),
            '?' to com.divyansh.mitvremote.network.KeyEventSpec(76, 0x41),
            '@' to com.divyansh.mitvremote.network.KeyEventSpec(77, 0),
            '=' to com.divyansh.mitvremote.network.KeyEventSpec(70, 0),
            '<' to com.divyansh.mitvremote.network.KeyEventSpec(55, 0x41),
            '>' to com.divyansh.mitvremote.network.KeyEventSpec(56, 0x41),
            '^' to com.divyansh.mitvremote.network.KeyEventSpec(13, 0x41),
        )

        mappings.forEach { (character, expected) ->
            assertEquals(expected, com.divyansh.mitvremote.network.MiLinkKeyMap.mapCharacter(character))
        }
    }
}
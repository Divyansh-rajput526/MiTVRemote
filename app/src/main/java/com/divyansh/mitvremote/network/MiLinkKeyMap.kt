package com.divyansh.mitvremote.network

/**
 * Keycode and metaState pair for a MiLink key event.
 */
data class KeyEventSpec(
    val keyCode: Int,
    val metaState: Int = 0,
)

/**
 * Verified remote-control Android keycodes for Xiaomi MiLink.
 */
enum class RemoteKey(val keyCode: Int) {
    UP(19),
    DOWN(20),
    LEFT(21),
    RIGHT(22),
    CENTER(23),
    BACK(4),
    HOME(3),
    PATCHWALL(192),
    VOLUME_UP(24),
    VOLUME_DOWN(25),
    MUTE(164),
    POWER(26),
    SPACE(62),
    ENTER(66),
    BACKSPACE(67),
}

/**
 * Verified character-to-key-event mapping ported from the Python MiLink prototype.
 */
object MiLinkKeyMap {
    /** META_SHIFT_ON | META_SHIFT_LEFT_ON */
    const val META_SHIFT = 0x41

    private val punctuationMap: Map<Char, KeyEventSpec> = mapOf(
        '.' to KeyEventSpec(56, 0),
        ',' to KeyEventSpec(55, 0),
        '/' to KeyEventSpec(76, 0),
        '?' to KeyEventSpec(76, META_SHIFT),
        '@' to KeyEventSpec(77, 0),
        '=' to KeyEventSpec(70, 0),
        '<' to KeyEventSpec(55, META_SHIFT),
        '>' to KeyEventSpec(56, META_SHIFT),
        '^' to KeyEventSpec(13, META_SHIFT),
        '-' to KeyEventSpec(69, 0),
        '_' to KeyEventSpec(69, META_SHIFT),
        '\'' to KeyEventSpec(75, 0),
        '"' to KeyEventSpec(75, META_SHIFT),
        '[' to KeyEventSpec(71, 0),
        ']' to KeyEventSpec(72, 0),
        ';' to KeyEventSpec(74, 0),
        ':' to KeyEventSpec(74, META_SHIFT),
        '!' to KeyEventSpec(8, META_SHIFT),
        '#' to KeyEventSpec(10, META_SHIFT),
        '$' to KeyEventSpec(11, META_SHIFT),
        '%' to KeyEventSpec(12, META_SHIFT),
        '&' to KeyEventSpec(14, META_SHIFT),
        '*' to KeyEventSpec(15, META_SHIFT),
        '+' to KeyEventSpec(70, META_SHIFT),
        '(' to KeyEventSpec(16, META_SHIFT),
        ')' to KeyEventSpec(7, META_SHIFT),
        '{' to KeyEventSpec(71, META_SHIFT),
        '}' to KeyEventSpec(72, META_SHIFT),
        '~' to KeyEventSpec(68, META_SHIFT),
        '`' to KeyEventSpec(68, 0),
        '\\' to KeyEventSpec(73, 0),
        '|' to KeyEventSpec(73, META_SHIFT),
    )

    /**
     * Maps a supported character to its verified Android keycode and metaState,
     * or returns null if the character has no verified mapping.
     */
    fun mapCharacter(ch: Char): KeyEventSpec? = when (ch) {
        in 'a'..'z' -> KeyEventSpec(keyCode = 29 + (ch - 'a'), metaState = 0)
        in 'A'..'Z' -> KeyEventSpec(keyCode = 29 + (ch - 'A'), metaState = META_SHIFT)
        in '0'..'9' -> KeyEventSpec(keyCode = 7 + (ch - '0'), metaState = 0)
        ' ' -> KeyEventSpec(keyCode = RemoteKey.SPACE.keyCode, metaState = 0)
        '\n' -> KeyEventSpec(keyCode = RemoteKey.ENTER.keyCode, metaState = 0)
        else -> punctuationMap[ch]
    }
}

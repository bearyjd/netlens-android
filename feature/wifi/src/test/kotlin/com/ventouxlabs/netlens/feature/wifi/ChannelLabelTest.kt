package com.ventouxlabs.netlens.feature.wifi

import com.ventouxlabs.netlens.feature.wifi.ui.channelLabel
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ChannelLabelTest {

    @Test
    fun `flattens before cutting to length`() {
        assertEquals("two rows", channelLabel("two\nrows"))
        assertEquals("admingnp", channelLabel("admin\u202Egnp"))
        assertEquals("abcdefghij", channelLabel("\u200Babcdefghij"))
        assertEquals("abcdefghi\u2026", channelLabel("abcdefghijk"))
    }

    @Test
    fun `cuts between code points, not through a surrogate pair`() {
        val emoji = "\uD83D\uDE00"
        assertEquals("12345678$emoji\u2026", channelLabel("12345678${emoji}xx"))
        assertEquals(emoji.repeat(9) + "\u2026", channelLabel(emoji.repeat(11)))
        assertEquals(emoji.repeat(10), channelLabel(emoji.repeat(10)))
    }

    @Test
    fun `hidden and invisible names are a question mark`() {
        assertEquals("?", channelLabel(""))
        assertEquals("?", channelLabel("\u200B"))
    }
}

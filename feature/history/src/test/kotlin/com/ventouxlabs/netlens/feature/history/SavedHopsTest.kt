package com.ventouxlabs.netlens.feature.history

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SavedHopsTest {

    @Test
    fun `reads the objects Traceroute saves, including a hop that did not answer`() {
        val json = """[{"hop":"1","ip":"192.168.1.1","rtt":"1.5"},{"hop":"3","ip":"*","rtt":""}]"""

        assertEquals(
            listOf(SavedHop("1", "192.168.1.1", "%.1f".format(1.5f)), SavedHop("3", "*", null)),
            savedHops(json),
        )
    }

    @Test
    fun `a saved value cannot add a line`() {
        val hop = savedHops("""[{"hop":"1","ip":"a\nb","rtt":""}]""").single()

        assertEquals(false, hop.address.contains('\n'))
    }

    @Test
    fun `text that is not a saved hop list gives no rows`() {
        assertEquals(emptyList<SavedHop>(), savedHops("not json"))
        assertEquals(emptyList<SavedHop>(), savedHops("""{"hop":"1"}"""))
    }
}

package com.ventouxlabs.netlens.core.network

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LocalNetworkAccessTest {

    private val implicit = listOf("android.permission.INTERNET", "android.permission.ACCESS_LOCAL_NETWORK")

    private fun denied(sdkInt: Int, requested: List<String>, granted: Boolean) =
        isLocalNetworkDenied(sdkInt, { requested }, { granted })

    @Test
    fun `Android 17 without the grant is denied`() {
        assertTrue(denied(37, implicit, granted = false))
        assertTrue(denied(38, implicit, granted = false))
    }

    @Test
    fun `Android 17 with the grant is not denied`() {
        assertFalse(denied(37, implicit, granted = true))
    }

    @Test
    fun `a package without the implicit entry cannot be called denied`() {
        assertFalse(denied(37, listOf("android.permission.INTERNET"), granted = false))
        assertFalse(denied(37, emptyList(), granted = false))
    }

    @Test
    fun `below Android 17 nothing is denied and nothing is looked up`() {
        assertFalse(isLocalNetworkDenied(36, { error("looked up") }, { error("looked up") }))
    }
}

package com.ventouxlabs.netlens.core.ui

import org.junit.Test
import org.junit.Assert.assertEquals

class PermissionGateTest {
    @Test
    fun grantedWinsOverEverythingElse() {
        for (asked in listOf(false, true)) for (rationale in listOf(false, true)) {
            assertEquals(PermissionStatus.GRANTED, permissionStatus(true, asked, rationale))
        }
    }

    @Test
    fun neverAskedIsRequestableEvenThoughAndroidReportsNoRationale() {
        assertEquals(PermissionStatus.REQUESTABLE, permissionStatus(false, requestedBefore = false, showRationale = false))
    }

    @Test
    fun deniedOnceIsStillRequestable() {
        assertEquals(PermissionStatus.REQUESTABLE, permissionStatus(false, requestedBefore = true, showRationale = true))
    }

    @Test
    fun askedAndNoRationaleMeansBlocked() {
        assertEquals(PermissionStatus.BLOCKED, permissionStatus(false, requestedBefore = true, showRationale = false))
    }

    @Test
    fun rationaleWithoutAnEarlierRequestIsRequestable() {
        assertEquals(PermissionStatus.REQUESTABLE, permissionStatus(false, requestedBefore = false, showRationale = true))
    }
}

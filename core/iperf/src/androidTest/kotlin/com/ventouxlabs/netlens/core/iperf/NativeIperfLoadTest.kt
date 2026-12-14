package com.ventouxlabs.netlens.core.iperf

import org.junit.Assert.assertTrue
import org.junit.Test

/** Runs on a device or emulator. The 16 KB page-size workflow checks the page size before running it. */
class NativeIperfLoadTest {
    @Test
    fun libraryLoadsAndAnswersAJniCall() {
        // Loaded directly first: NativeIperf.isAvailable swallows the linker's error message.
        System.loadLibrary("netlensiperf")
        assertTrue(NativeIperf.isAvailable)
        assertTrue(NativeIperf.openFds() > 0)
    }
}

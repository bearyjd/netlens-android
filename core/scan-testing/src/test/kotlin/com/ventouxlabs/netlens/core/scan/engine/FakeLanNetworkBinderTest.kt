package com.ventouxlabs.netlens.core.scan.engine

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** The fake must share a binding between overlapping blocks the way the real binder does. */
@OptIn(ExperimentalCoroutinesApi::class)
class FakeLanNetworkBinderTest {

    private val binder = FakeLanNetworkBinder()

    @Test
    fun `the binding outlasts a block that ends while another is still running`() = runTest {
        val first = CompletableDeferred<Unit>()
        val second = CompletableDeferred<Unit>()
        launch(UnconfinedTestDispatcher(testScheduler)) { binder.withLanNetwork { first.await() } }
        launch(UnconfinedTestDispatcher(testScheduler)) { binder.withLanNetwork { second.await() } }

        first.complete(Unit)
        assertTrue(binder.isBound)

        second.complete(Unit)
        assertFalse(binder.isBound)
    }

    @Test
    fun `an unbound block ending leaves another block's binding in place`() = runTest {
        val unbound = CompletableDeferred<Unit>()
        val bound = CompletableDeferred<Unit>()
        binder.lanNetworkAvailable = false
        launch(UnconfinedTestDispatcher(testScheduler)) { binder.withLanNetwork { unbound.await() } }
        binder.lanNetworkAvailable = true
        launch(UnconfinedTestDispatcher(testScheduler)) { binder.withLanNetwork { bound.await() } }

        unbound.complete(Unit)

        assertTrue(binder.isBound)
        bound.complete(Unit)
        assertFalse(binder.isBound)
    }
}

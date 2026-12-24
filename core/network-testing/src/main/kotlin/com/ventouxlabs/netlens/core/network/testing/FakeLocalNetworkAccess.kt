package com.ventouxlabs.netlens.core.network.testing

import com.ventouxlabs.netlens.core.network.LocalNetworkAccess

/** Access is allowed until a test sets [denied], which it may do while a run is in flight. */
class FakeLocalNetworkAccess(var denied: Boolean = false) : LocalNetworkAccess {
    override fun isDenied(): Boolean = denied
}

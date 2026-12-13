package com.ventouxlabs.netlens.core.iperf

/**
 * JNI entry points into the patched libiperf. Call [run] on a worker thread and [cancel] from any
 * other thread. Only one run may be active at a time because the native bridge keeps one session.
 */
internal object NativeIperf {
    init {
        System.loadLibrary("netlensiperf")
    }

    /** Blocks until the test ends. Returns `rc|cancelled|errno|errstr|hookCalls|bindFailures|swept` then a newline and iperf's JSON. */
    @JvmStatic
    external fun run(
        host: String,
        port: Int,
        seconds: Int,
        reverse: Boolean,
        netHandle: Long,
        connectTimeoutMs: Int,
    ): String

    @JvmStatic
    external fun cancel()

    @JvmStatic
    external fun openFds(): Int
}

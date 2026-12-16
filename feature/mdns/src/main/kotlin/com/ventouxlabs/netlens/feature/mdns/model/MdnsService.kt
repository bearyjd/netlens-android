package com.ventouxlabs.netlens.feature.mdns.model

data class MdnsService(
    val serviceName: String,
    val serviceType: String,
    val host: String? = null,
    val port: Int = 0,
    val attributes: Map<String, String> = emptyMap(),
    /**
     * Identity as advertised. Kept by `copy`, so two names that only differ in invisible
     * characters stay two rows, with two list keys, after they are flattened for display.
     */
    val id: String = "$serviceName::$serviceType",
)

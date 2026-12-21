package com.ventouxlabs.netlens.navigation

import com.ventouxlabs.netlens.core.network.HostName

/** Only an in-app action can enqueue a run. No URI, saved state or restored screen can supply one. */
internal class RunRequests<T : Any> {
    private var pending: Triple<T, String, String>? = null

    fun offer(entry: T, route: String, host: String, fromHistory: Boolean, options: String? = null) {
        pending = null
        if (!HostName.canRun(host)) return
        val settings = when (route) {
            "ping", "traceroute" -> ""
            "dns", "tls" -> if (fromHistory) options?.takeIf { it.length in 1..128 } ?: return else return
            else -> return
        }
        pending = Triple(entry, host, settings)
    }

    fun offerShare(entry: T, request: ShareRun) {
        pending = Triple(entry, request.host, request.options)
    }

    fun take(entry: T, host: String): String? {
        val request = pending ?: return null
        if (request.first !== entry) return null
        pending = null
        return request.third.takeIf { request.second == host }
    }
}

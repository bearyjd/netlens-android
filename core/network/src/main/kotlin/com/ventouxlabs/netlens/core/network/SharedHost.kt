package com.ventouxlabs.netlens.core.network

import java.net.URI
import java.net.URISyntaxException

/** Only the destination survives parsing. Never retain a shared URL's path, query or fragment. */
data class SharedHost(val host: String, val port: Int? = null) {
    companion object {
        const val MAX_LENGTH = 4096

        fun parse(input: CharSequence?): SharedHost? {
            if (input == null || input.length !in 1..MAX_LENGTH) return null
            val text = input.toString().trim()
            if (DisplayText.flatten(text) != text || '\\' in text) return null
            if ("://" !in text) return bare(text)?.let { SharedHost(it) }

            val uri = try {
                URI(text)
            } catch (_: URISyntaxException) {
                return null
            }
            if (!uri.scheme.equals("http", true) && !uri.scheme.equals("https", true)) return null
            // Work from the encoded authority. Never decode an escape into a separator or
            // silently strip user info, a zone ID or a malformed port.
            val authority = uri.rawAuthority ?: return null
            if ('@' in authority || '%' in authority) return null
            val portIndex = authority.indexOf(':', authority.lastIndexOf(']') + 1)
            val name = if (portIndex == -1) authority else authority.substring(0, portIndex)
            val host = bare(name) ?: return null
            if (':' in host && !name.startsWith('[')) return null
            val port = if (portIndex == -1) null else {
                val digits = authority.substring(portIndex + 1)
                if (digits.length !in 1..5 || digits.any { it !in '0'..'9' }) return null
                digits.toInt().takeIf { it in 1..65535 } ?: return null
            }
            return SharedHost(host, port)
        }

        private fun bare(text: String): String? {
            if (text.length > 256 || '%' in text || text.any { it.isWhitespace() }) return null
            val host = HostName.sanitize(text) ?: return null
            if (host != text && (':' !in host || text != "[$host]")) return null
            return host.takeIf(HostName::canRun)
        }
    }
}

package com.ventouxlabs.netlens.feature.traceroute.engine

import java.net.InetAddress

private val IPV4_LITERAL = Regex("""(?:(?:25[0-5]|2[0-4]\d|1?\d?\d)\.){3}(?:25[0-5]|2[0-4]\d|1?\d?\d)""")

// At least one colon, so InetAddress only parses the text and never treats it as a name to resolve.
private val IPV6_CHARACTERS = Regex("""[0-9a-fA-F.]*:[0-9a-fA-F:.]*""")

/** The address [text] spells out, or null for anything else. Never does a DNS lookup. */
internal fun parseIpLiteral(text: String): InetAddress? {
    if (!IPV4_LITERAL.matches(text) && !IPV6_CHARACTERS.matches(text)) return null
    return try {
        InetAddress.getByName(text)
    } catch (_: Exception) {
        null
    }
}

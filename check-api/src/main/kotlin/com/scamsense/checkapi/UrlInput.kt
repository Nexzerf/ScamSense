package com.scamsense.checkapi

import com.google.common.net.InternetDomainName
import com.scamsense.core.engine.UrlAnalyzer
import java.net.IDN
import java.net.URI
import java.text.Normalizer

/**
 * One link, as typed in the website's link box, taken apart without opening it.
 *
 * Policy for input without a scheme ("example.org/path"): it is read as an https link, and the
 * report says the scheme was assumed. Anything that is not exactly one http(s) link is refused
 * with a reason, never cut down to its first link.
 */
data class ParsedLink(
    /** What the visitor typed, trimmed. Shown back as text, never as a link to open. */
    val input: String,
    val scheme: String,
    val schemeAssumed: Boolean,
    /** Host in ASCII (Punycode where needed), lower case, no trailing dot. */
    val asciiHost: String,
    /** Host as people read it (Unicode). */
    val displayHost: String,
    val port: Int?,
    val hasUserInfo: Boolean,
    /** Path, query and fragment exactly as typed (not decoded). */
    val rest: String,
    val ipLiteral: Boolean,
    /** The domain someone registered, by the Public Suffix List (private suffixes included). */
    val registrableDomain: String?,
    /** The public suffix is a hosting platform's (e.g. github.io): anyone can publish under it. */
    val sharedPlatform: String?,
)

sealed interface LinkInput {
    data class Ok(val link: ParsedLink) : LinkInput
    /** [code]: empty, too_long, not_a_link, multiple_links, unsupported_scheme, invalid_host. */
    data class Refused(val code: String) : LinkInput
}

object UrlInput {
    const val MAX_CHARS = 2_048
    private val SCHEME = Regex("^([A-Za-z][A-Za-z0-9+\\-]*):")

    fun parse(raw: String): LinkInput {
        val input = raw.trim()
        if (input.isEmpty()) return LinkInput.Refused("empty")
        if (input.length > MAX_CHARS) return LinkInput.Refused("too_long")
        if (input.any { it.isWhitespace() }) {
            return LinkInput.Refused(if (UrlAnalyzer.extract(input).size >= 2) "multiple_links" else "not_a_link")
        }
        // A scheme other than http(s) (javascript:, data:, intent:, mailto:, file:) is never a web link.
        // "example.org:8443/x" has a dot before the colon, so it is a host and port, not a scheme.
        // "localhost:8080" is a host and port too: a scheme is never followed by a digit.
        val schemeMatch = SCHEME.find(input)?.takeIf { m -> input.getOrNull(m.value.length)?.isDigit() != true }
        val explicit = schemeMatch != null && input.startsWith(schemeMatch.value + "//")
        if (schemeMatch != null && !explicit) {
            val name = schemeMatch.groupValues[1].lowercase()
            if (name in setOf("http", "https")) return LinkInput.Refused("not_a_link")
            if ('.' !in name) return LinkInput.Refused("unsupported_scheme")
        }
        val scheme = if (explicit) schemeMatch!!.groupValues[1].lowercase() else "https"
        if (scheme != "http" && scheme != "https") return LinkInput.Refused("unsupported_scheme")
        val afterScheme = if (explicit) input.substring(schemeMatch!!.value.length + 2) else input

        val authorityEnd = afterScheme.indexOfFirst { it == '/' || it == '?' || it == '#' || it == '\\' }
            .let { if (it < 0) afterScheme.length else it }
        var authority = afterScheme.substring(0, authorityEnd)
        val rest = afterScheme.substring(authorityEnd)
        if ('\\' in rest.substringBefore('?')) return LinkInput.Refused("invalid_host")
        val hasUserInfo = '@' in authority
        if (hasUserInfo) {
            if (!explicit) return LinkInput.Refused("not_a_link") // "name@example.org" is an e-mail address
            authority = authority.substringAfterLast('@')
        }
        var port: Int? = null
        val hostPart = if (authority.startsWith("[")) {
            val end = authority.indexOf(']')
            if (end < 0) return LinkInput.Refused("invalid_host")
            val after = authority.substring(end + 1)
            if (after.isNotEmpty()) {
                if (!after.startsWith(":")) return LinkInput.Refused("invalid_host")
                port = after.drop(1).toIntOrNull() ?: return LinkInput.Refused("invalid_host")
            }
            authority.substring(0, end + 1)
        } else {
            val colon = authority.lastIndexOf(':')
            if (colon >= 0) {
                port = authority.substring(colon + 1).toIntOrNull() ?: return LinkInput.Refused("invalid_host")
                authority.substring(0, colon)
            } else authority
        }
        if (port != null && port !in 1..65535) return LinkInput.Refused("invalid_host")
        if (hostPart.isEmpty()) return LinkInput.Refused("invalid_host")
        // Percent-escapes in a host are a way to hide it; browsers decode them, so refuse rather than guess.
        if ('%' in hostPart) return LinkInput.Refused("invalid_host")

        val ipv6 = hostPart.startsWith("[")
        val normalized = if (ipv6) hostPart.lowercase() else Normalizer.normalize(hostPart, Normalizer.Form.NFKC).lowercase().trimEnd('.')
        val ipv4ish = !ipv6 && isIpLike(normalized)
        val ascii = if (ipv6 || ipv4ish) normalized else {
            runCatching { IDN.toASCII(normalized, IDN.USE_STD3_ASCII_RULES) }.getOrNull()?.lowercase()
                ?: return LinkInput.Refused("invalid_host")
        }
        if (!ipv6 && !ipv4ish && (ascii.isEmpty() || '.' !in ascii || ascii.split('.').any { it.isEmpty() })) {
            return LinkInput.Refused("invalid_host")
        }
        // The whole link must still be a valid URI once the host is in ASCII.
        val asciiUrl = "$scheme://$ascii${port?.let { ":$it" } ?: ""}$rest"
        if (runCatching { URI(asciiUrl) }.isFailure) return LinkInput.Refused("invalid_host")

        val display = if (ipv6 || ipv4ish) ascii else runCatching { IDN.toUnicode(ascii) }.getOrDefault(ascii)
        var registrable: String? = null
        var shared: String? = null
        if (!ipv6 && !ipv4ish && InternetDomainName.isValid(ascii)) {
            val d = InternetDomainName.from(ascii)
            if (d.isUnderPublicSuffix) registrable = d.topPrivateDomain().toString()
            val ps = d.publicSuffix()
            val rs = d.registrySuffix()
            if (ps != null && rs != null && ps != rs) shared = ps.toString()
        }
        return LinkInput.Ok(ParsedLink(input, scheme, !explicit, ascii, display, port, hasUserInfo, rest, ipv6 || ipv4ish, registrable, shared))
    }

    /**
     * Dotted IPv4 and the forms browsers also accept for an address: one number ("3232235777"),
     * hex ("0x7f.1") or octal parts. A host made of such parts is an address, not a name.
     */
    fun isIpLike(host: String): Boolean {
        val parts = host.split('.')
        if (parts.isEmpty() || parts.size > 4) return false
        return parts.all { p -> p.isNotEmpty() && (p.all { it.isDigit() } || (p.startsWith("0x") && p.length > 2 && p.drop(2).all { it.isDigit() || it in 'a'..'f' })) }
    }
}

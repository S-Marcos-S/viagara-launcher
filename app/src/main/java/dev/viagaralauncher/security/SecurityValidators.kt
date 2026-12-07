// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.security

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Shared security validation helpers for privileged command boundaries,
 * network requests, file path segments, and bounded stream reading.
 */
object SecurityValidators {

    private val PACKAGE_NAME_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+$")
    private val SAFE_SEGMENT_REGEX = Regex("^[A-Za-z0-9._-]+$")

    /**
     * Validates an Android package name (stripping any ":process" suffix) before use
     * in root shell commands or filesystem paths.
     */
    fun sanitizePackageName(rawPackageName: String): String? {
        val base = rawPackageName.trim().substringBefore(":")
        if (base.isEmpty() || base.length > 256) return null
        return if (PACKAGE_NAME_REGEX.matches(base)) base else null
    }

    /**
     * Validates a single relative filename or identifier segment so it cannot traverse
     * directories (rejects '/', '\\', '..', NUL, or blank strings).
     */
    fun sanitizePathSegment(rawSegment: String): String? {
        val trimmed = rawSegment.trim()
        if (trimmed.isEmpty() || trimmed == "." || trimmed == "..") return null
        if (trimmed.contains('/') || trimmed.contains('\\') || trimmed.contains('\u0000')) return null
        if (trimmed.contains("..")) return null
        return if (SAFE_SEGMENT_REGEX.matches(trimmed)) trimmed else null
    }

    /**
     * Ensures [urlString] uses HTTPS and returns the parsed [URL].
     */
    fun requireHttpsUrl(urlString: String): URL {
        val url = URL(urlString.trim())
        if (!url.protocol.equals("https", ignoreCase = true)) {
            throw SecurityException("Only HTTPS URLs are permitted (got ${url.protocol})")
        }
        return url
    }

    /**
     * Opens an HTTPS [HttpURLConnection], manually following up to [maxRedirects] 3xx
     * redirects while verifying that every hop remains HTTPS.
     */
    fun openHttpsWithRedirects(
        urlString: String,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
        headers: Map<String, String> = emptyMap(),
        maxRedirects: Int = 6,
    ): HttpURLConnection {
        var currentUrl = urlString.trim()
        var redirects = 0
        while (redirects < maxRedirects) {
            val url = requireHttpsUrl(currentUrl)
            val connection = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                instanceFollowRedirects = false
                for ((k, v) in headers) {
                    setRequestProperty(k, v)
                }
            }
            val code = connection.responseCode
            if (code in 300..399) {
                val location = connection.getHeaderField("Location")
                connection.disconnect()
                if (!location.isNullOrBlank()) {
                    currentUrl = URL(url, location).toString()
                    redirects++
                    continue
                }
            }
            return connection
        }
        throw IllegalStateException("Too many HTTP redirects")
    }

    /**
     * Reads [input] into memory up to [maxBytes], throwing [IllegalArgumentException]
     * if the stream exceeds the cap.
     */
    fun readStreamBounded(input: InputStream, maxBytes: Long): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            total += read
            if (total > maxBytes) {
                throw IllegalArgumentException("Input exceeds maximum allowed size ($maxBytes bytes)")
            }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }
}

// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.security

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayInputStream

class SecurityValidatorsTest {

    @Test
    fun sanitizePackageNameAcceptsValidAndroidPackagesAndStripsProcessSuffix() {
        assertEquals("dev.viagaralauncher", SecurityValidators.sanitizePackageName("dev.viagaralauncher"))
        assertEquals("com.mss.thebigcalendar", SecurityValidators.sanitizePackageName("com.mss.thebigcalendar:remote"))
        assertEquals("org.example_1.app_v2", SecurityValidators.sanitizePackageName("org.example_1.app_v2"))
    }

    @Test
    fun sanitizePackageNameRejectsShellInjectionAndMalformedInputs() {
        assertNull(SecurityValidators.sanitizePackageName("com.example; rm -rf /"))
        assertNull(SecurityValidators.sanitizePackageName("com.example\$(id)"))
        assertNull(SecurityValidators.sanitizePackageName("../etc/passwd"))
        assertNull(SecurityValidators.sanitizePackageName("singleword"))
        assertNull(SecurityValidators.sanitizePackageName("com.example..bad"))
        assertNull(SecurityValidators.sanitizePackageName(""))
    }

    @Test
    fun sanitizePathSegmentRejectsTraversalCharacters() {
        assertEquals("modern_clock_1", SecurityValidators.sanitizePathSegment("modern_clock_1"))
        assertEquals("Roboto-Regular.ttf", SecurityValidators.sanitizePathSegment("Roboto-Regular.ttf"))
        assertNull(SecurityValidators.sanitizePathSegment("../secret.json"))
        assertNull(SecurityValidators.sanitizePathSegment("dir/file.json"))
        assertNull(SecurityValidators.sanitizePathSegment("dir\\file.json"))
        assertNull(SecurityValidators.sanitizePathSegment(".."))
        assertNull(SecurityValidators.sanitizePathSegment(""))
    }

    @Test
    fun requireHttpsUrlAcceptsHttpsAndRejectsHttp() {
        val valid = SecurityValidators.requireHttpsUrl("https://api.github.com/repos/S-Marcos-S/viagara-launcher/releases")
        assertEquals("https", valid.protocol)
    }

    @Test(expected = SecurityException::class)
    fun requireHttpsUrlThrowsOnCleartextHttp() {
        SecurityValidators.requireHttpsUrl("http://example.com/update.apk")
    }

    @Test
    fun readStreamBoundedReadsWithinLimit() {
        val payload = "hello-viagara".toByteArray(Charsets.UTF_8)
        val result = SecurityValidators.readStreamBounded(ByteArrayInputStream(payload), 64L)
        assertArrayEquals(payload, result)
    }

    @Test(expected = IllegalArgumentException::class)
    fun readStreamBoundedRejectsOversizedStreams() {
        val payload = ByteArray(100) { 0x42 }
        SecurityValidators.readStreamBounded(ByteArrayInputStream(payload), 32L)
    }
}

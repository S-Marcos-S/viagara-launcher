// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.telemetry

import android.content.Context

/**
 * No-op telemetry implementation for the F-Droid flavor.
 * No analytics, crash reporting SDKs, or tracking network calls are included.
 */
object TelemetryManager {
    fun applyConsent(context: Context, enabled: Boolean) = Unit

    fun trackEvent(eventName: String, properties: Map<String, Any>? = null) = Unit

    fun reportError(throwable: Throwable, area: String? = null) = Unit
}

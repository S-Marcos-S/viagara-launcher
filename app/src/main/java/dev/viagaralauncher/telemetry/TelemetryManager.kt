// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.telemetry

import android.content.Context
import android.util.Log
import com.aptabase.Aptabase
import com.aptabase.InitOptions
import dev.viagaralauncher.BuildConfig
import io.sentry.Sentry
import io.sentry.SentryLevel
import io.sentry.android.core.SentryAndroid

/**
 * Open-source, opt-in analytics and crash/error monitoring coordinator.
 *
 * Uses Aptabase for anonymized active-user/event counts and Sentry Android SDK
 * (compatible with GlitchTip and self-hosted Sentry) for crash/error logs.
 * Disabled by default; nothing is initialized or sent until the user opts in.
 */
object TelemetryManager {
    private const val TAG = "TelemetryManager"

    @Volatile
    private var consentEnabled: Boolean = false

    @Volatile
    private var aptabaseInitialized: Boolean = false

    @Volatile
    private var sentryInitialized: Boolean = false

    @Volatile
    private var sessionOpenTracked: Boolean = false

    fun applyConsent(context: Context, enabled: Boolean) {
        val appContext = context.applicationContext
        consentEnabled = enabled
        if (!enabled) {
            sessionOpenTracked = false
            shutdownSentry()
            return
        }

        ensureAptabaseInitialized(appContext)
        ensureSentryInitialized(appContext)
        if (!sessionOpenTracked) {
            sessionOpenTracked = true
            trackEvent(
                "app_opened",
                mapOf(
                    "channel" to if (BuildConfig.IS_BETA_BUILD) "beta" else "stable",
                    "version" to BuildConfig.VERSION_NAME,
                ),
            )
        }
    }

    fun trackEvent(eventName: String, properties: Map<String, Any>? = null) {
        if (!consentEnabled || !aptabaseInitialized) return
        runCatching {
            if (properties.isNullOrEmpty()) {
                Aptabase.instance.trackEvent(eventName)
            } else {
                Aptabase.instance.trackEvent(eventName, properties)
            }
        }.onFailure { e ->
            Log.w(TAG, "Aptabase trackEvent failed: ${e.message}")
        }
    }

    fun reportError(throwable: Throwable, area: String? = null) {
        if (!consentEnabled) return
        if (sentryInitialized) {
            runCatching {
                Sentry.withScope { scope ->
                    if (!area.isNullOrBlank()) {
                        scope.setTag("area", area)
                    }
                    scope.level = SentryLevel.ERROR
                    Sentry.captureException(throwable)
                }
            }.onFailure { e ->
                Log.w(TAG, "Sentry captureException failed: ${e.message}")
            }
        }
        if (aptabaseInitialized) {
            trackEvent(
                "handled_error",
                mapOf(
                    "area" to (area ?: "general"),
                    "exception" to throwable.javaClass.simpleName,
                ),
            )
        }
    }

    private fun ensureAptabaseInitialized(appContext: Context) {
        if (aptabaseInitialized) return
        val appKey = BuildConfig.APTABASE_APP_KEY.trim()
        if (appKey.isEmpty()) return

        synchronized(this) {
            if (aptabaseInitialized) return
            runCatching {
                val host = BuildConfig.APTABASE_HOST.trim()
                if (host.isNotEmpty()) {
                    Aptabase.instance.initialize(
                        appContext,
                        appKey,
                        InitOptions(host = host),
                    )
                } else {
                    Aptabase.instance.initialize(appContext, appKey)
                }
                aptabaseInitialized = true
            }.onFailure { e ->
                Log.w(TAG, "Failed to initialize Aptabase: ${e.message}")
            }
        }
    }

    private fun ensureSentryInitialized(appContext: Context) {
        if (sentryInitialized) return
        val dsn = BuildConfig.SENTRY_DSN.trim()
        if (dsn.isEmpty()) return

        synchronized(this) {
            if (sentryInitialized) return
            runCatching {
                SentryAndroid.init(appContext) { options ->
                    options.dsn = dsn
                    options.release = "${BuildConfig.APPLICATION_ID}@${BuildConfig.VERSION_NAME}+${BuildConfig.VERSION_CODE}"
                    options.environment = if (BuildConfig.IS_BETA_BUILD) "beta" else "production"
                    options.setEnableAutoSessionTracking(true)
                    options.setSendDefaultPii(false)
                    options.setAttachScreenshot(false)
                    options.setAttachViewHierarchy(false)
                }
                sentryInitialized = true
            }.onFailure { e ->
                Log.w(TAG, "Failed to initialize GlitchTip/Sentry SDK: ${e.message}")
            }
        }
    }

    private fun shutdownSentry() {
        if (!sentryInitialized) return
        synchronized(this) {
            if (!sentryInitialized) return
            runCatching {
                Sentry.close()
            }.onFailure { e ->
                Log.w(TAG, "Failed to close Sentry SDK: ${e.message}")
            }
            sentryInitialized = false
        }
    }
}

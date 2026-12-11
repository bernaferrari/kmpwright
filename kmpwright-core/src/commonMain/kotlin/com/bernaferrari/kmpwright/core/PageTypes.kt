package com.bernaferrari.kmpwright.core

import kotlin.coroutines.cancellation.CancellationException

/** Document lifecycle states. */
public enum class LoadState {
    DOMContentLoaded,
    Load,
    NetworkIdle
}

/**
 * Outcome of a navigation.
 *
 * @property url the final URL (after redirects).
 * @property status the HTTP status of the final response (200 for local documents such as `setContent`,
 *   0 when the navigation failed).
 * @property ok like Playwright's `response.ok()`: the navigation committed and [status] is in 200..299.
 *   A 404 or 500 page is a committed navigation with `ok == false` and no [error].
 * @property error why the navigation failed (network error, policy, timeout); null when a document was committed.
 */
public data class NavigationResult(
    val url: String,
    val status: Int,
    val ok: Boolean,
    val error: String? = null
)

/** Whether a document was committed (any HTTP status), as opposed to a failed or refused navigation. */
internal val NavigationResult.committed: Boolean get() = error == null && (ok || status > 0)

/** [NavigationResult] for a committed document with [status] (`ok` follows Playwright: 200..299). */
internal fun committedNavigation(url: String, status: Int): NavigationResult = NavigationResult(url, status, status in 200..299)

/**
 * Result of [Page.evaluate]. [value] is the string itself for strings and JSON for every other value
 * (`"null"` for null/undefined). [type] is the JavaScript `typeof` (`"null"` for null, `"array"` for arrays).
 */
public data class JsResult(
    val value: String,
    val type: String
)

/** A viewport size in CSS pixels. */
public data class ViewportSize(
    val width: Int,
    val height: Int
)

/** A geolocation override for [Page.setGeolocation]. */
public data class Geolocation(
    val latitude: Double,
    val longitude: Double,
    val accuracy: Double = 0.0
)

/** HTTP authentication credentials for [Page.setHTTPCredentials]. */
public data class HttpCredentials(
    val username: String,
    val password: String
) {
    /** Never prints the password. */
    override fun toString(): String = "HttpCredentials(username=$username, password=***)"
}

/**
 * Network throttling for [Page.emulateNetworkConditions]. [latencyMs] is the added round-trip time;
 * throughputs are in bytes per second (0 = unthrottled).
 */
public data class NetworkConditions(
    val offline: Boolean = false,
    val latencyMs: Long = 0,
    val downloadThroughput: Long = 0,
    val uploadThroughput: Long = 0
) {
    /** Common presets. */
    public companion object {
        /** 750 kbit/s down, 250 kbit/s up, 100 ms latency. */
        public val Slow3G: NetworkConditions = NetworkConditions(latencyMs = 100, downloadThroughput = 750_000 / 8, uploadThroughput = 250_000 / 8)

        /** 1.6 Mbit/s down, 750 kbit/s up, 56 ms latency. */
        public val Fast3G: NetworkConditions = NetworkConditions(latencyMs = 56, downloadThroughput = 1_600_000 / 8, uploadThroughput = 750_000 / 8)

        /** Every request fails. */
        public val Offline: NetworkConditions = NetworkConditions(offline = true)
    }
}

/** Directions for [Page.scroll]. */
public enum class ScrollDirection {
    Up,
    Down,
    Left,
    Right
}

/** Runtime metrics of a document. */
public data class PageMetrics(
    val documents: Int? = null,
    val frames: Int? = null,
    val jsHeapUsedSize: Long? = null,
    val jsHeapTotalSize: Long? = null,
    val resources: Int? = null,
    val networkIdle: Boolean = true
)

/** A service worker registration. */
public class ServiceWorker(
    public val url: String,
    public val state: String,
    public val scriptUrl: String,
    private val unregisterAction: suspend () -> Boolean
) {
    /** Unregisters the worker; true on success. */
    @Throws(KmpwrightException::class, IllegalArgumentException::class, IllegalStateException::class, CancellationException::class)
    public suspend fun unregister(): Boolean = unregisterAction()
}

/** Values for `prefers-color-scheme`. */
public enum class ColorScheme {
    Light,
    Dark,
    NoPreference
}

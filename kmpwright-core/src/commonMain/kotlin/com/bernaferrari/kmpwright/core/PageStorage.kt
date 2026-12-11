package com.bernaferrari.kmpwright.core

import kotlin.coroutines.cancellation.CancellationException

/** `localStorage` or `sessionStorage` of the page's current origin. */
public interface WebStorage {
    /** The value stored under [key], or null. */
    @Throws(KmpwrightException::class, IllegalArgumentException::class, IllegalStateException::class, CancellationException::class)
    public suspend fun get(key: String): String?

    /** Stores [value] under [key]. */
    @Throws(KmpwrightException::class, IllegalArgumentException::class, IllegalStateException::class, CancellationException::class)
    public suspend fun set(key: String, value: String)

    /** Removes [key]. */
    @Throws(KmpwrightException::class, IllegalArgumentException::class, IllegalStateException::class, CancellationException::class)
    public suspend fun remove(key: String)

    /** Removes every entry. */
    @Throws(KmpwrightException::class, IllegalArgumentException::class, IllegalStateException::class, CancellationException::class)
    public suspend fun clear()

    /** Every entry. */
    @Throws(KmpwrightException::class, IllegalArgumentException::class, IllegalStateException::class, CancellationException::class)
    public suspend fun entries(): Map<String, String>
}

/** The clipboard as seen by the page (`navigator.clipboard`). */
public interface Clipboard {
    /** The clipboard text, or null when the page may not read it. */
    @Throws(KmpwrightException::class, IllegalArgumentException::class, IllegalStateException::class, CancellationException::class)
    public suspend fun readText(): String?

    /** Replaces the clipboard text. */
    @Throws(KmpwrightException::class, IllegalArgumentException::class, IllegalStateException::class, CancellationException::class)
    public suspend fun writeText(text: String)
}

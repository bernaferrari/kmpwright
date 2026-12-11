package com.bernaferrari.kmpwright.core

import kotlinx.atomicfu.atomic
import kotlinx.collections.immutable.PersistentList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** Mutable sinks behind the read-only [PageEvents] view. Emission never suspends; slow collectors lose the oldest events. */
internal class PageEventSinks : PageEvents {
    private fun <T> sink(capacity: Int) = MutableSharedFlow<T>(extraBufferCapacity = capacity, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val consoleSink = sink<ConsoleMessage>(256)
    val navigationSink = sink<NavigationEvent>(64)
    val loadStateSink = sink<LoadState>(16)
    val dialogSink = sink<DialogEvent>(16)
    val requestSink = sink<Request>(256)
    val responseSink = sink<Response>(256)
    val downloadSink = sink<Download>(32)
    val fileChooserSink = sink<FileChooser>(16)
    val pageErrorSink = sink<PageError>(64)
    override val console: SharedFlow<ConsoleMessage> = consoleSink.asSharedFlow()
    override val navigation: SharedFlow<NavigationEvent> = navigationSink.asSharedFlow()
    override val loadState: SharedFlow<LoadState> = loadStateSink.asSharedFlow()
    override val dialog: SharedFlow<DialogEvent> = dialogSink.asSharedFlow()
    override val request: SharedFlow<Request> = requestSink.asSharedFlow()
    override val response: SharedFlow<Response> = responseSink.asSharedFlow()
    override val download: SharedFlow<Download> = downloadSink.asSharedFlow()
    override val fileChooser: SharedFlow<FileChooser> = fileChooserSink.asSharedFlow()
    override val pageError: SharedFlow<PageError> = pageErrorSink.asSharedFlow()

    // Console messages and page errors: bounded histories that survive navigations. Each entry
    // carries the main-frame document generation it was reported in (PageMessageFilter.SinceNavigation).
    private val consoleHistory = PageMessageHistory<ConsoleMessage>(BasePage.MAX_CONSOLE_MESSAGES)
    private val pageErrorHistory = PageMessageHistory<PageError>(BasePage.MAX_CONSOLE_MESSAGES)
    private val documentGeneration = atomic(0L)

    fun consoleMessages(filter: PageMessageFilter): List<ConsoleMessage> =
        consoleHistory.read(filter, documentGeneration.value)

    fun pageErrors(filter: PageMessageFilter): List<String> =
        pageErrorHistory.read(filter, documentGeneration.value).map { it.text }

    fun clearConsoleMessages() = consoleHistory.clear()

    fun clearPageErrors() = pageErrorHistory.clear()

    /**
     * Called by platform layers to report a console message. The message is emitted to
     * [PageEvents.console] and kept in a bounded history (the last [BasePage.MAX_CONSOLE_MESSAGES]) for [consoleMessages].
     */
    fun reportConsoleMessage(message: ConsoleMessage) {
        consoleHistory.add(message, documentGeneration.value)
        consoleSink.tryEmit(message)
    }

    /** Uncaught exception or unhandled rejection: [PageEvents.pageError] and [pageErrors]. */
    fun reportPageError(error: PageError) {
        pageErrorHistory.add(error, documentGeneration.value)
        pageErrorSink.tryEmit(error)
    }

    /** A new main-frame document committed: starts the [PageMessageFilter.SinceNavigation] window. */
    fun markDocumentCommitted() {
        documentGeneration.incrementAndGet()
    }
}

/** Lock-free bounded history; entries are tagged with the document generation they arrived in. */
private class PageMessageHistory<T>(private val capacity: Int) {
    private class Entry<T>(val value: T, val generation: Long)
    private val entries = atomic<PersistentList<Entry<T>>>(persistentListOf())

    fun add(value: T, generation: Long) {
        while (true) {
            val before = entries.value
            val trimmed = if (before.size >= capacity) before.removingAt(0) else before
            if (entries.compareAndSet(before, trimmed.adding(Entry(value, generation)))) return
        }
    }

    fun read(filter: PageMessageFilter, currentGeneration: Long): List<T> = entries.value
        .filter { filter == PageMessageFilter.All || it.generation == currentGeneration }
        .map { it.value }

    fun clear() { entries.value = persistentListOf() }
}

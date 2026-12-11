package com.bernaferrari.kmpwright.core

import kotlinx.coroutines.flow.SharedFlow
import kotlin.coroutines.cancellation.CancellationException

/** A registration returned by [Page.onDialog]. */
public interface DialogHandler {
    /** Removes the dialog handler. */
    public fun close()
}

/**
 * A download started by the page, like Playwright's `Download`.
 *
 * @property url the downloaded resource.
 * @property suggestedFilename the file name proposed by the server or the `download` attribute.
 */
public class Download internal constructor(
    public val url: String,
    public val suggestedFilename: String,
    private val pathProvider: suspend () -> String?,
    private val copy: suspend (from: String, to: String) -> Unit
) {
    /** Waits for the download to finish and returns the saved file, or null when it was not saved to disk. */
    @Throws(KmpwrightException::class, IllegalArgumentException::class, IllegalStateException::class, CancellationException::class)
    public suspend fun path(): String? = pathProvider()

    /** Waits for the download to finish and copies it to [path]. */
    @Throws(KmpwrightException::class, IllegalArgumentException::class, IllegalStateException::class, CancellationException::class)
    public suspend fun saveAs(path: String) {
        val source = path() ?: throw KmpwrightException("Download of $url was not saved to disk; set a download path first")
        copy(source, path)
    }

    override fun toString(): String = "Download(url=$url, suggestedFilename=$suggestedFilename)"
}

/**
 * A native file chooser opened by the page, like Playwright's `FileChooser`.
 *
 * @property isMultiple whether the input accepts several files.
 */
public class FileChooser internal constructor(
    internal val handle: String,
    public val isMultiple: Boolean,
    private val apply: suspend (FileChooser, List<String>) -> Unit
) {
    /** Selects [files]; an empty list cancels the selection. */
    @Throws(KmpwrightException::class, IllegalArgumentException::class, IllegalStateException::class, CancellationException::class)
    public suspend fun setFiles(files: List<String>): Unit = apply(this, files)

    override fun toString(): String = "FileChooser(isMultiple=$isMultiple)"
}

/**
 * Hot, non-replaying event streams, the Kotlin form of Playwright's `page.on(...)`. Subscribe *before*
 * triggering the action you want to observe, or use the action-scoped helpers such as
 * `page.waitForNavigation { click(...) }`.
 */
public interface PageEvents {
    /** Console messages. */
    public val console: SharedFlow<ConsoleMessage>

    /** Committed navigations. */
    public val navigation: SharedFlow<NavigationEvent>

    /** Lifecycle states reached by the document. */
    public val loadState: SharedFlow<LoadState>

    /**
     * JavaScript dialogs that reach automation. Collecting this flow does not register a listener:
     * on Android a dialog is only emitted while a [Page.onDialog] handler or a `waitForDialog` is
     * active (otherwise the host WebChromeClient receives it).
     */
    public val dialog: SharedFlow<DialogEvent>

    /** Requests issued by the page. */
    public val request: SharedFlow<Request>

    /** Responses received; a failed request is reported with status 0 and the error as [Response.statusText]. */
    public val response: SharedFlow<Response>

    /** Downloads started by the page. */
    public val download: SharedFlow<Download>

    /** File choosers opened by the page. */
    public val fileChooser: SharedFlow<FileChooser>

    /** Uncaught exceptions and unhandled promise rejections (Playwright's `pageerror`). */
    public val pageError: SharedFlow<PageError>
}

/** Which stored messages [Page.consoleMessages] and [Page.pageErrors] return. */
public enum class PageMessageFilter {
    /** Only messages after the last committed main-frame navigation (Playwright's default). */
    SinceNavigation,

    /** Every stored message, across navigations. */
    All
}

/**
 * An uncaught exception or unhandled promise rejection. [name] is empty for thrown non-Error values.
 * [location] is where it was thrown when the backend reports it.
 */
public data class PageError(
    val name: String,
    val message: String,
    val stack: String? = null,
    val location: SourceLocation? = null
) {
    /** `"Name: message"`, or just the message when there is no name. */
    val text: String get() = if (name.isEmpty()) message else "$name: $message"
}

/**
 * A console message. [type] is one of Playwright's `ConsoleMessage.type()` values: `log`, `debug`,
 * `info`, `error`, `warning`, `dir`, `dirxml`, `table`, `trace`, `clear`, `startGroup`,
 * `startGroupCollapsed`, `endGroup`, `assert`, `profile`, `profileEnd`, `count`, `timeEnd`.
 */
public data class ConsoleMessage(
    val type: String,
    val text: String,
    val location: SourceLocation?
)

/** Where a console message was logged. */
public data class SourceLocation(
    val url: String,
    val lineNumber: Int,
    val columnNumber: Int
)

/** A committed navigation. */
public data class NavigationEvent(
    val url: String,
    val status: Int,
    val navigationType: NavigationType
)

/** Whether a navigation loaded a new document. */
public enum class NavigationType {
    SameDocument,
    NewDocument
}

/** A JavaScript dialog. */
public data class DialogEvent(
    val type: DialogType,
    val message: String,
    val defaultPrompt: String? = null
)

/** JavaScript dialog kinds. */
public enum class DialogType {
    Alert,
    Confirm,
    Prompt,
    /** A `beforeunload` confirmation; [DialogResponse.Accept] leaves the page, Dismiss stays. */
    BeforeUnload
}

/** How a dialog is answered (Playwright `dialog.accept()` / `dialog.dismiss()`). */
public sealed class DialogResponse {
    /** Accepts the dialog. */
    public data object Accept : DialogResponse()

    /** Dismisses the dialog. */
    public data object Dismiss : DialogResponse()

    /** Accepts a prompt with [text]. */
    public data class Text(val text: String) : DialogResponse()
}

/** Download handling for [Page.setDownloadBehavior]. */
public enum class DownloadBehavior {
    SaveToDownloadPath,
    Deny,
    Allow
}

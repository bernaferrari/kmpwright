package com.bernaferrari.kmpwright.core

import kotlin.coroutines.cancellation.CancellationException

/** Chrome trace recording (CDP only). */
public interface Tracing {
    /**
     * Starts recording a trace of the comma-separated trace event [categories], optionally with
     * [screenshots]; when [path] is set the trace is also written there when stopped.
     */
    @Throws(KmpwrightException::class, IllegalArgumentException::class, IllegalStateException::class, CancellationException::class)
    public suspend fun start(
        categories: String = "blink,devtools.timeline,v8,benchmark",
        screenshots: Boolean = false,
        path: String? = null
    )

    /** Stops recording and returns the trace JSON, or null when no trace was active. */
    @Throws(KmpwrightException::class, IllegalArgumentException::class, IllegalStateException::class, CancellationException::class)
    public suspend fun stop(): ByteArray?
}

/** V8 CPU profiling (CDP only). */
public interface Profiler {
    /** Starts the CPU profiler. */
    @Throws(KmpwrightException::class, IllegalArgumentException::class, IllegalStateException::class, CancellationException::class)
    public suspend fun start()

    /** Stops the profiler and returns the profile JSON, or null when it was not running. */
    @Throws(KmpwrightException::class, IllegalArgumentException::class, IllegalStateException::class, CancellationException::class)
    public suspend fun stop(): String?
}

/** Video recording of the page (agent-browser `record`; CDP only, encoding requires ffmpeg). */
public interface Video {
    /**
     * Starts recording the page to [path], a video file whose extension picks the container (for example
     * `.mp4` or `.webm`); an existing file is only replaced with [overwrite].
     *
     * [fps] is 1..60, [quality] the JPEG quality of captured frames (0..100) and [maxWidth]/[maxHeight]
     * (2..4096) bound the frame size. [cursor] draws the pointer. With [contactSheetPath] (a `.png`) a
     * contact sheet of up to [maxContactSheetFrames] (1..100) frames that differ by more than
     * [contactSheetThreshold] (0..1) is written on stop. [ffmpegExecutable] encodes the video.
     * @throws IllegalArgumentException when a value is out of range.
     */
    @Throws(KmpwrightException::class, IllegalArgumentException::class, IllegalStateException::class, CancellationException::class)
    public suspend fun start(
        path: String,
        fps: Int = 30,
        quality: Int = 85,
        maxWidth: Int = 1920,
        maxHeight: Int = 1080,
        cursor: Boolean = true,
        contactSheetPath: String? = null,
        contactSheetThreshold: Double = 0.05,
        maxContactSheetFrames: Int = 100,
        overwrite: Boolean = false,
        ffmpegExecutable: String = "ffmpeg"
    )

    /** Stops recording and returns the written file. */
    @Throws(KmpwrightException::class, IllegalArgumentException::class, IllegalStateException::class, CancellationException::class)
    public suspend fun stop(): RecordingResult
}

/** Image formats for [Page.screenshot] and [Locator.screenshot]. */
public enum class ScreenshotFormat {
    Png,
    Jpeg,
    Webp
}

/**
 * A captured image. [annotations] lists the refs drawn by `page.screenshot(annotate = true)`.
 */
public data class ScreenshotResult(
    val bytes: ByteArray,
    val width: Int,
    val height: Int,
    val annotations: List<Annotation> = emptyList(),
    /** True only when the caller explicitly requested a bounded partial document capture. */
    val truncated: Boolean = false
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ScreenshotResult) return false
        return bytes.contentEquals(other.bytes) && width == other.width && height == other.height && annotations == other.annotations && truncated == other.truncated
    }

    override fun hashCode(): Int {
        var result = bytes.contentHashCode()
        result = 31 * result + width
        result = 31 * result + height
        result = 31 * result + annotations.hashCode()
        result = 31 * result + truncated.hashCode()
        return result
    }
}

/** A snapshot ref drawn on an annotated screenshot; [box] is in viewport CSS pixels. */
public data class Annotation(
    val ref: String,
    val role: String,
    val name: String,
    val box: Rectangle
)

/** A rectangle in CSS pixels. */
public data class Rectangle(
    val x: Double,
    val y: Double,
    val width: Double,
    val height: Double
)

/** PDF page margins as CSS lengths (`in`, `cm`, `mm`, `px`, `pt`); zero by default, like Playwright. */
public data class PdfMargin(
    val top: String = "0",
    val bottom: String = "0",
    val left: String = "0",
    val right: String = "0"
)

/** Paper formats for [Page.pdf]. */
public enum class PdfFormat {
    Letter,
    Legal,
    Tabloid,
    Ledger,
    A0,
    A1,
    A2,
    A3,
    A4,
    A5,
    A6,
    /** WKWebView's unpaginated content canvas; physical print layout options are unavailable. */
    Content
}

/** A rendered PDF. */
public data class PdfResult(
    val bytes: ByteArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PdfResult) return false
        return bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int = bytes.contentHashCode()
}

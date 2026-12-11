package com.bernaferrari.kmpwright.core

import kotlinx.serialization.json.Json

/**
 * Same-origin frames execute selector helpers against the frame document. `>>` in [selector] separates
 * nested frames (`"#outer >> #inner"`). With [scopeSteps] (a `Locator.frameLocator` call) the first
 * frame is looked up inside that locator's elements.
 */
internal class BaseFrameLocator(
    private val controller: WebViewLocatorController,
    private val selector: String,
    private val config: KmpwrightConfig,
    private val scopeSteps: String? = null
) : FrameLocator {

    internal var policyChecker: (suspend (ActionType) -> Unit)? = null
    internal var lifetime: kotlinx.coroutines.Deferred<Unit>? = null

    private fun frameSetupJs(): String {
        val selectors = splitSelectorChain(selector).filter(String::isNotEmpty)
        return buildString {
            append("var frame = null; var frameDocument = document; var frameWindow = window;\n")
            selectors.forEachIndexed { index, frameSelector ->
                if (index == 0 && scopeSteps != null) {
                    // Scoped lookup: resolve the owner with the page runtime inside the parent locator.
                    append("var __H = ${PageHelpers.runtimeExpression};\n")
                    append("if (!__H) { ${PageHelpers.installScript()}; __H = ${PageHelpers.runtimeExpression}; }\n")
                    append("if (!__H) return '__kmpwright_frame_error__:KMPwright page runtime is unavailable';\n")
                    append("var frameMatches = __H.resolveAll(${scopeSteps.removeSuffix("]")}${if (scopeSteps == "[]") "" else ","}${jsStringLiteral(frameSelector)}]);\n")
                } else {
                    append("var frameMatches = frameDocument.querySelectorAll(${jsStringLiteral(frameSelector)});\n")
                }
                append("if (${config.strictSelectors} && frameMatches.length > 1) return '__kmpwright_frame_error__:Strict frame selector matched multiple elements';\n")
                append("frame = frameMatches[0] || null;\n")
                append("if (!frame) return '__kmpwright_frame_error__:Frame not found';\n")
                append("frameDocument = frame.contentDocument; frameWindow = frame.contentWindow;\n")
                append("if (!frameDocument) return '__kmpwright_frame_error__:Cross-origin frames require a backend frame session';\n")
            }
        }
    }

    private fun scopedScript(script: String): String = """
        (function() {
            ${frameSetupJs()}
            return (function(window, document) { return $script; })(frameWindow, frameDocument);
        })()
    """.trimIndent()

    private fun checkedResult(raw: String?): String? {
        val result = controller.normalizeJavaScriptResult(raw)
        if (result?.startsWith("__kmpwright_frame_error__:") == true) {
            throw KmpwrightException("$selector: ${result.substringAfter(':')}")
        }
        return result
    }

    private val frameController = object : WebViewLocatorController, WebViewCaptureController by controller {
        override val supportsPromiseEvaluation get() = controller.supportsPromiseEvaluation
        override fun normalizeJavaScriptResult(raw: String?): String? = raw
        override fun evaluateJavaScript(script: String, callback: (String?) -> Unit) {
            controller.evaluateJavaScript(scopedScript(script), callback)
        }
        override suspend fun evaluateJavaScriptAsync(script: String): String? =
            checkedResult(controller.evaluateJavaScriptAsync(scopedScript(script)))
        override fun injectJavaScript(script: String, callback: ((String?) -> Unit)?) {
            controller.evaluateJavaScript(scopedScript(script)) { callback?.invoke(it) }
        }
    }

    override fun locator(selector: String): Locator = createLocator(selector, null)

    private fun createLocator(selector: String, options: FilterOptions?): Locator =
        object : BaseLocator(frameController, selector, config, options) {
            init { policyChecker = this@BaseFrameLocator.policyChecker; lifetime = this@BaseFrameLocator.lifetime }
            override fun createLocator(newSelector: String, options: FilterOptions?): Locator =
                this@BaseFrameLocator.createLocator(newSelector, options)
            override suspend fun evaluateJavaScriptAsync(script: String): String? =
                frameController.evaluateJavaScriptAsync(script)
        }

    override fun frameLocator(selector: String): FrameLocator =
        BaseFrameLocator(controller, listOf(this.selector, selector).filter(String::isNotEmpty).joinToString(" >> "), config, scopeSteps)
            .also { it.policyChecker = policyChecker; it.lifetime = lifetime }

    private suspend fun inspectFrame(body: String): String? = checkedResult(controller.evaluateJavaScriptAsync("""
        (function() { ${frameSetupJs()} $body })()
    """.trimIndent()))

    override suspend fun name(): String? = inspectFrame("return frame ? frame.getAttribute('name') || frame.id || null : null;")
    override suspend fun url(): String? = inspectFrame("return frame ? frameDocument.location.href : document.location.href;")
    override suspend fun boundingBox(): Rectangle? {
        if (!config.allowDomExtraction) throw KmpwrightException("DOM extraction is disabled by KmpwrightConfig.allowDomExtraction")
        val value = inspectFrame("if (!frame) return null; var r = frame.getBoundingClientRect(); return JSON.stringify({x:r.x,y:r.y,width:r.width,height:r.height});") ?: return null
        val box = Json.decodeFromString<BaseLocator.BoundingBoxJson>(value)
        return Rectangle(box.x, box.y, box.width, box.height)
    }
}

package com.bernaferrari.kmpwright.core

internal class PageClipboard(private val evaluate: suspend (String) -> JsResult) : Clipboard {
    /** Reads the clipboard; returns null when the page is not allowed to read it. */
    override suspend fun readText(): String? {
        val result = evaluate("""
            (async function() {
                try { return await navigator.clipboard.readText(); }
                catch (e) { return null; }
            })()
        """.trimIndent())
        return result.value.takeUnless { result.type == "null" || result.type == "undefined" }
    }

    override suspend fun writeText(text: String) {
        val result = evaluate("""
            (async function() {
                var text = ${jsStringLiteral(text)};
                try { await navigator.clipboard.writeText(text); return true; }
                catch (e) {
                    var ta = document.createElement('textarea');
                    ta.value = text;
                    ta.style.position = 'fixed';
                    ta.style.opacity = '0';
                    (document.body || document.documentElement).appendChild(ta);
                    ta.select();
                    var ok = false;
                    try { ok = document.execCommand('copy'); } finally { ta.remove(); }
                    return ok;
                }
            })()
        """.trimIndent())
        if (result.type == "boolean" && result.value == "false") throw KmpwrightException("The page could not write to the clipboard")
    }
}

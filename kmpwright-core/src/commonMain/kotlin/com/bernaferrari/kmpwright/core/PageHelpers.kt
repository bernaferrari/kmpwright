package com.bernaferrari.kmpwright.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * The in-page automation runtime (selector engine, actionability checks, synthetic input and the
 * snapshot ref registry).
 *
 * Threat model: the automated page may be hostile. The runtime therefore
 * - lives in a closure and is published under a random, per-process property name defined with
 *   `Object.defineProperty` as non-writable, non-enumerable and non-configurable, so a page can
 *   neither replace it nor pre-empt a well-known global name;
 * - captures the DOM primitives it depends on when it is installed;
 * - keeps the snapshot ref registry private; mutating it requires [seal], a secret that only ever
 *   appears in scripts evaluated by KMPwright and is compared inside the frozen runtime;
 * - never trusts a pre-existing global: a slot that exists but is not a sealed runtime of the
 *   expected version is reported as tampering.
 *
 * Residual risk: after installation a page can discover the property name (for example through
 * `Object.getOwnPropertyNames(window)`) and read — but not modify — the runtime. A page that
 * learned the name could pre-define it in a *later* document before KMPwright installs there; the
 * install script detects that the slot is not a sealed runtime and fails loudly instead of using it.
 */
internal object PageHelpers {
    const val VERSION = 6
    private fun hex(size: Int) = secureRandomBytes(size).joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }

    /** Random global slot name of the runtime in every document automated by this process. */
    val key: String = "__kmpwright_rt_" + hex(9)

    /** Secret required for privileged runtime operations (ref registry writes). */
    val seal: String = hex(16)

    const val MISSING = "__kmpwright_helpers_missing__"
    const val TAMPERED = "__kmpwright_helpers_tampered__"

    /** JS expression that evaluates to the runtime or `null`. */
    val runtimeExpression: String get() = "(function(){var h=window[${jsStringLiteral(key)}];return h&&h.version===$VERSION&&h.sealed===true?h:null;})()"

    /**
     * Wraps [body] (a function body that may use `H`, the runtime) into a self-contained script whose
     * result is always a JSON envelope `{"__kw":1,...}`: `v` holds the value, `e` an error message,
     * and `missing`/`tampered` report runtime state.
     */
    fun envelope(body: String): String = """
        (function(){
          var H = window[${jsStringLiteral(key)}];
          if (!H || H.version !== $VERSION || H.sealed !== true) return H ? '{"__kw":1,"tampered":1}' : '{"__kw":1,"missing":1}';
          try {
            var __v = (function(){ $body
            })();
            return H.enc({__kw:1, v: __v === undefined ? null : __v});
          } catch (e) {
            return H.enc({__kw:1, e: String((e && e.message) || e).slice(0, 2000)});
          }
        })()
    """.trimIndent()

    sealed class Outcome {
        data class Value(val value: JsonElement) : Outcome()
        data class Error(val message: String) : Outcome()
        data object Missing : Outcome()
        data object Tampered : Outcome()
    }

    /**
     * Decodes an [envelope] result. Bridges that cannot report values (or test doubles) return
     * plain strings; those are treated as the value itself so custom controllers keep working.
     */
    fun decode(raw: String?): Outcome {
        if (raw == null) return Outcome.Value(JsonNull)
        val trimmed = raw.trim()
        if (trimmed.startsWith("{\"__kw\"")) {
            val obj = runCatching { Json.parseToJsonElement(trimmed).jsonObject }.getOrNull()
            if (obj != null && obj.containsKey("__kw")) {
                return when {
                    obj.containsKey("missing") -> Outcome.Missing
                    obj.containsKey("tampered") -> Outcome.Tampered
                    obj.containsKey("e") -> Outcome.Error(obj["e"]?.jsonPrimitive?.content ?: "Unknown page error")
                    else -> Outcome.Value(obj["v"] ?: JsonNull)
                }
            }
        }
        if (trimmed == MISSING) return Outcome.Missing
        if (trimmed == TAMPERED) return Outcome.Tampered
        return Outcome.Value(JsonPrimitive(raw))
    }

    /** Converts a decoded value back into the legacy string representation used by locator APIs. */
    fun valueAsString(value: JsonElement): String? = when (value) {
        JsonNull -> null
        is JsonPrimitive -> value.content
        else -> value.toString()
    }

    fun asObject(value: JsonElement): JsonObject? = value as? JsonObject
        ?: (value as? JsonPrimitive)?.takeIf { it.isString && it.content.startsWith("{") }
            ?.let { runCatching { Json.parseToJsonElement(it.content).jsonObject }.getOrNull() }

    /** Script that installs the runtime in the current document (idempotent). */
    fun installScript(): String =
        "($PAGE_RUNTIME_JS)(${jsStringLiteral(key)},${jsStringLiteral(seal)},$VERSION,'$TAMPERED',$NATIVE_VALUE_SETTER_JS)"
}

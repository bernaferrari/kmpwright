package com.bernaferrari.kmpwright.core

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Keep the human-readable spelling for diagnostics and third-party ElementFinder implementations. */
internal data class FinderQuery(val display: String, val step: String)

internal fun ElementFinder.find(query: FinderQuery): Locator =
    locator(query.display).also { result ->
        (result as? BaseLocator)?.useFinderStep(this as? BaseLocator, query.step)
    }

/** The browser receives data, never a selector reconstructed from untrusted text. */
private fun textStep(engine: String, text: String?, regex: Regex?, exact: Boolean) = buildJsonObject {
    put("engine", engine)
    if (regex != null) {
        put("pattern", regex.pattern)
        put("flags", regexFlags(regex))
    } else if (text != null) {
        put("literal", text)
        put("exact", exact)
    }
}

internal object GetBy {
    fun role(
        role: String,
        name: String?,
        nameRegex: Regex?,
        exact: Boolean,
        checked: Boolean?,
        disabled: Boolean?,
        expanded: Boolean?,
        selected: Boolean?,
        pressed: Boolean?,
        level: Int?,
        includeHidden: Boolean?
    ): FinderQuery {
        val attributes = buildString {
            checked?.let { append("[checked=").append(it).append(']') }
            disabled?.let { append("[disabled=").append(it).append(']') }
            expanded?.let { append("[expanded=").append(it).append(']') }
            selected?.let { append("[selected=").append(it).append(']') }
            pressed?.let { append("[pressed=").append(it).append(']') }
            level?.let { append("[level=").append(it).append(']') }
            includeHidden?.let { append("[include-hidden=").append(it).append(']') }
        }
        val display = buildString {
            append("role=").append(role)
            when {
                nameRegex != null -> append("[name=").append(jsRegexLiteral(nameRegex)).append(']')
                name != null -> append("[name=").append(quoteSelectorValue(name)).append(if (exact) " s" else "").append(']')
            }
            append(attributes)
        }
        val step = buildJsonObject {
            put("engine", "role")
            put("role", role + attributes)
            if (name != null || nameRegex != null) put("name", textStep("name", name, nameRegex, exact))
        }
        return FinderQuery(display, step.toString())
    }

    fun text(engine: String, text: String, exact: Boolean): FinderQuery = FinderQuery(
        if (exact && engine != "testid") "$engine=${quoteSelectorValue(text)}" else "$engine=$text",
        textStep(engine, text, null, exact).toString()
    )

    fun text(engine: String, regex: Regex): FinderQuery =
        FinderQuery("$engine=${jsRegexLiteral(regex)}", textStep(engine, null, regex, false).toString())
}

/** Renders a Kotlin [Regex] as a JavaScript regular-expression literal (`/source/flags`). */
internal fun jsRegexLiteral(regex: Regex): String {
    val source = buildString {
        var escaped = false
        for (char in regex.pattern) {
            if (char == '/' && !escaped) append('\\')
            append(char)
            escaped = char == '\\' && !escaped
        }
    }
    return "/$source/${regexFlags(regex)}"
}

private fun regexFlags(regex: Regex): String = buildString {
    if (RegexOption.IGNORE_CASE in regex.options) append('i')
    if (RegexOption.MULTILINE in regex.options) append('m')
    if (regex.options.any { it.name == "DOT_MATCHES_ALL" }) append('s')
}

/** Quotes a value for selector engines that accept `"..."` (backslash-escaping quotes and backslashes). */
internal fun quoteSelectorValue(value: String): String =
    "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

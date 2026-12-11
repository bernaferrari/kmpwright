package com.bernaferrari.kmpwright.core

/**
 * Parses element reference strings into canonical `@eN` form.
 *
 * Accepts formats: `@e1`, `e1`, `ref=e1`, `ref=@e5`.
 * Returns null for invalid inputs.
 */
internal fun parseRef(input: String): String? {
    val value = input.trim().removePrefix("ref=").trim().removePrefix("@")
    return if (value.matches(Regex("e[0-9]+"))) "@$value" else null
}

/** Split raw selector chains only between steps, preserving quoted CSS and matcher values. */
internal fun splitSelectorChain(selector: String): List<String> {
    if (">>" !in selector) return listOf(selector)
    val parts = mutableListOf<String>()
    var start = 0
    var delimiter: Char? = null
    var index = 0
    while (index < selector.length) {
        val ch = selector[index]
        when {
            ch == '\\' -> index++
            delimiter != null -> if (ch == delimiter) delimiter = null
            ch == '"' || ch == '\'' -> {
                // An apostrophe in unquoted text (e.g. Don't) is not a delimiter.
                if (index == start || selector[index - 1] in "=:[( ") delimiter = ch
            }
            ch == '/' && selector.getOrNull(index - 1) == '=' &&
                selector.substring(start, index).trimStart().substringBefore('=') in
                    setOf("text", "label", "placeholder", "title", "alt", "testid", "role") -> delimiter = ch
            ch == '>' && selector.getOrNull(index + 1) == '>' -> {
                selector.substring(start, index).trim().takeIf { it.isNotEmpty() }?.let(parts::add)
                start = index + 2
                index++
            }
        }
        index++
    }
    selector.substring(start).trim().takeIf { it.isNotEmpty() }?.let(parts::add)
    return parts
}

/** Snapshot refs are canonicalized only in raw selector steps. */
internal fun selectorStepsOf(selector: String): List<String> =
    splitSelectorChain(selector).map { jsStringLiteral(parseRef(it)?.let { ref -> "ref=$ref" } ?: it) }

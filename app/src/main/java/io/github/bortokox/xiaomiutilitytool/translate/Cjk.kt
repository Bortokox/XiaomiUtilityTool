package io.github.bortokox.xiaomiutilitytool.translate

/** Helpers for finding Chinese text and translating it without breaking format strings. */
object Cjk {
    /** Han ideographs (incl. extension A and compatibility) — what Chinese UI text is made of. */
    private val han = Regex("[\\u3400-\\u4DBF\\u4E00-\\u9FFF\\uF900-\\uFAFF]")

    fun has(s: CharSequence?): Boolean = s != null && han.containsMatchIn(s)

    /**
     * Pieces that must survive translation unchanged: format specifiers (%s, %1$d, %.1f, %%),
     * {0}-style and ${name} placeholders, HTML/XML tags, entities, escapes, line breaks.
     */
    private val protectedToken = Regex(
        "%(\\d+\\$)?[-#+ 0,(]*\\d*(\\.\\d+)?[a-zA-Z%]" +
            "|\\{\\d*\\}|\\$\\{[^}]*\\}|<[^>]{1,200}>|&[a-zA-Z#0-9]{1,10};|\\\\[nt'\"@?]|[\\r\\n\\t]+"
    )

    /**
     * Splits [s] into protected tokens and free text, translates only the free-text pieces that
     * contain Chinese, and joins everything back. Returns null when nothing needed translating.
     */
    inline fun translate(s: String, tr: (String) -> String?): String? {
        if (!has(s)) return null
        val out = StringBuilder()
        var changed = false
        for ((piece, free) in split(s)) {
            if (free && has(piece)) {
                // Keep the surrounding whitespace; translators tend to trim it.
                val lead = piece.takeWhile { it.isWhitespace() }
                val trail = piece.takeLastWhile { it.isWhitespace() }
                val core = piece.trim()
                val t = tr(core)?.trim()
                if (!t.isNullOrEmpty() && t != core) {
                    out.append(lead).append(t).append(trail); changed = true
                    continue
                }
            }
            out.append(piece)
        }
        return if (changed) out.toString() else null
    }

    /** (piece, isFreeText) */
    fun split(s: String): List<Pair<String, Boolean>> {
        val parts = ArrayList<Pair<String, Boolean>>()
        var pos = 0
        for (m in protectedToken.findAll(s)) {
            if (m.range.first > pos) parts += s.substring(pos, m.range.first) to true
            parts += m.value to false
            pos = m.range.last + 1
        }
        if (pos < s.length) parts += s.substring(pos) to true
        return parts
    }

    /** All free-text pieces of [s] that contain Chinese, trimmed — what has to go to the translator. */
    fun pieces(s: String): List<String> =
        if (!has(s)) emptyList() else split(s).filter { it.second && has(it.first) }.map { it.first.trim() }
}

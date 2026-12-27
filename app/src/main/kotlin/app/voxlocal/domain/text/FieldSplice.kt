package app.voxlocal.domain.text

/**
 * Replaces the selected range with [insertion]. A missing selection appends.
 * The caller supplies the field text and does not keep it.
 */
fun spliceAtSelection(current: String, selectionStart: Int, selectionEnd: Int, insertion: String): String {
    if (insertion.isEmpty()) return current
    val length = current.length
    val rawStart = if (selectionStart < 0) length else selectionStart
    val rawEnd = if (selectionEnd < 0) rawStart else selectionEnd
    val start = rawStart.coerceIn(0, length)
    val end = rawEnd.coerceIn(start, length)
    return current.substring(0, start) + insertion + current.substring(end)
}

/**
 * An empty field reports its hint as text. That hint is not content.
 * Real text that is exactly the hint is treated as empty as well.
 */
fun textWithoutHint(reported: String, hint: String?, showingHint: Boolean): String {
    if (showingHint) return ""
    if (!hint.isNullOrEmpty() && reported == hint) return ""
    return reported
}

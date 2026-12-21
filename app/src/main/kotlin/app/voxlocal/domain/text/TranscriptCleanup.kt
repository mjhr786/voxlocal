package app.voxlocal.domain.text

/**
 * Trims, collapses whitespace, and optionally appends one trailing space.
 * It does not rewrite grammar or translate.
 */
fun cleanup(raw: String, trailingSpace: Boolean): String {
    val collapsed = raw.trim().replace(Regex("\\s+"), " ")
    if (collapsed.isEmpty()) return ""
    return if (trailingSpace) "$collapsed " else collapsed
}

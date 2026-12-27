package app.voxlocal.domain.model

/**
 * File size shown on screen. Decimal units, rounded to one decimal place.
 * A trailing .0 is omitted. Anything that rounds below 1 KB stays in bytes.
 */
fun formatStorageSize(bytes: Long): String {
    if (bytes <= 0L) return "0 bytes"
    val gigabytes = tenths(bytes, GIGABYTE)
    if (gigabytes >= 10L) return render(gigabytes, "GB")
    val megabytes = tenths(bytes, MEGABYTE)
    if (megabytes >= 10L) return render(megabytes, "MB")
    val kilobytes = tenths(bytes, KILOBYTE)
    if (kilobytes >= 10L) return render(kilobytes, "KB")
    return if (bytes == 1L) "1 byte" else "$bytes bytes"
}

private fun tenths(bytes: Long, scale: Long): Long {
    val whole = bytes / scale
    val remainder = bytes % scale
    val rounded = (remainder * 10L + scale / 2L) / scale
    return whole * 10L + rounded
}

private fun render(tenths: Long, unit: String): String {
    val whole = tenths / 10L
    val fraction = tenths % 10L
    return if (fraction == 0L) "$whole $unit" else "$whole.$fraction $unit"
}

private const val KILOBYTE = 1_000L
private const val MEGABYTE = 1_000_000L
private const val GIGABYTE = 1_000_000_000L

package com.cartune.player.cast

data class ByteRange(
    val start: Long,
    val end: Long
) {
    val length: Long get() = (end - start) + 1L
}

sealed class RangeParseResult {
    data object None : RangeParseResult()
    data class Valid(val range: ByteRange) : RangeParseResult()
    data object Unsatisfiable : RangeParseResult()
}

object HttpRangeParser {

    fun parse(rangeHeader: String?, contentLength: Long): RangeParseResult {
        if (rangeHeader.isNullOrBlank()) return RangeParseResult.None
        if (contentLength <= 0L) return RangeParseResult.Unsatisfiable

        val trimmed = rangeHeader.trim()
        if (!trimmed.startsWith("bytes=", ignoreCase = true)) {
            return RangeParseResult.Unsatisfiable
        }

        val spec = trimmed.substring(6).substringBefore(',').trim()
        val dashIdx = spec.indexOf('-')
        if (dashIdx < 0) return RangeParseResult.Unsatisfiable

        val startPart = spec.substring(0, dashIdx).trim()
        val endPart = spec.substring(dashIdx + 1).trim()

        return if (startPart.isEmpty()) {
            // Suffix-byte-range-spec: bytes=-<suffixLength>
            val suffixLen = endPart.toLongOrNull() ?: return RangeParseResult.Unsatisfiable
            if (suffixLen <= 0L) return RangeParseResult.Unsatisfiable
            val start = (contentLength - suffixLen).coerceAtLeast(0L)
            RangeParseResult.Valid(ByteRange(start = start, end = contentLength - 1L))
        } else {
            val start = startPart.toLongOrNull() ?: return RangeParseResult.Unsatisfiable
            if (start < 0L || start >= contentLength) return RangeParseResult.Unsatisfiable
            val end = if (endPart.isEmpty()) {
                contentLength - 1L
            } else {
                val parsedEnd = endPart.toLongOrNull() ?: return RangeParseResult.Unsatisfiable
                if (parsedEnd < start) return RangeParseResult.Unsatisfiable
                parsedEnd.coerceAtMost(contentLength - 1L)
            }
            RangeParseResult.Valid(ByteRange(start = start, end = end))
        }
    }
}

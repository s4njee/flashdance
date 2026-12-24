package dev.flashdance.io

private const val MARK = '\uFEFF'
private const val BYTE = 0xff

/**
 * The text of a file whose encoding nobody tells: UTF-8, UTF-16 when it says so at its start (Excel's
 * "Unicode text"), and otherwise the Western European one of older programs.
 */
internal fun decode(content: ByteArray): String {
    val starts = content.take(2).map { it.toInt() and BYTE }
    return when (starts) {
        listOf(0xff, 0xfe) -> utf16(content, low = 0, high = 1)
        listOf(0xfe, 0xff) -> utf16(content, low = 1, high = 0)
        else ->
            try {
                content.decodeToString(throwOnInvalidSequence = true)
            } catch (_: CharacterCodingException) {
                content.map { western(it.toInt() and BYTE) }.joinToString("")
            }
    }.trimStart(MARK)
}

private fun utf16(
    content: ByteArray,
    low: Int,
    high: Int,
): String =
    CharArray(content.size / 2) { n ->
        val at = n * 2
        (((content[at + high].toInt() and BYTE) shl Byte.SIZE_BITS) or (content[at + low].toInt() and BYTE))
            .toChar()
    }.concatToString()

private const val WINDOWS = 0x80

/** Windows-1252, which is Latin-1 but for these 32. */
private const val WINDOWS_ONLY = "€\u0081‚ƒ„…†‡ˆ‰Š‹Œ\u008dŽ\u008f\u0090‘’“”•–—˜™š›œ\u009džŸ"

private fun western(code: Int): Char = WINDOWS_ONLY.getOrNull(code - WINDOWS) ?: code.toChar()

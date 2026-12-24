package dev.flashdance.io

private const val SEVEN = 7
private const val LOW_SEVEN = 0x7fL
private const val MORE = 0x80
private const val LONGEST = 10
private const val KIND_BITS = 3
private const val KIND = 7L

/** The outermost fields of a message, as far as it can be read. Of a repeated one the last counts. */
internal class Protobuf(
    private val content: ByteArray,
) {
    private val numbers = HashMap<Int, Long>()
    private val parts = HashMap<Int, MutableList<IntRange>>()
    private var at = 0

    init {
        var goes = true
        while (goes && at < content.size) goes = field()
    }

    fun number(field: Int): Long = numbers[field] ?: 0

    fun text(field: Int): String =
        parts[field]
            ?.last()
            ?.let {
                content.decodeToString(it.first, it.last + 1)
            }.orEmpty()

    /** Each message of a repeated field. */
    fun messages(field: Int): Sequence<Protobuf> =
        parts[field].orEmpty().asSequence().map { Protobuf(content.sliceArray(it)) }

    private fun field(): Boolean {
        val key = varint() ?: return false
        val field = (key ushr KIND_BITS).toInt()
        when ((key and KIND).toInt()) {
            0 -> numbers[field] = varint() ?: return false
            1 -> at += Long.SIZE_BYTES
            2 -> {
                val length = varint() ?: return false
                if (length < 0 || length > content.size - at) return false
                parts.getOrPut(field) { mutableListOf() } += at..<at + length.toInt()
                at += length.toInt()
            }
            5 -> at += Int.SIZE_BYTES
            else -> return false
        }
        return true
    }

    private fun varint(): Long? {
        var value = 0L
        repeat(LONGEST) { n ->
            val byte = content.getOrNull(at++)?.toInt() ?: return null
            value = value or ((byte.toLong() and LOW_SEVEN) shl SEVEN * n)
            if (byte and MORE == 0) return value
        }
        return null
    }
}

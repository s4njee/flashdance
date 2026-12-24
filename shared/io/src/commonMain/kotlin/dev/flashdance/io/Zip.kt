package dev.flashdance.io

import kotlinx.coroutines.CancellationException
import okio.Buffer
import okio.BufferedSink
import okio.FileSystem
import okio.Path
import okio.Source
import okio.buffer
import okio.use

// The zip's last record: its mark, its length without a comment, and where in it the list's place is.
private const val END_MARK = 0x06054b50
private const val END_LENGTH = 22
private const val LIST_LENGTH_AT = 12
private const val LIST_AT = 16
private const val LONGEST_COMMENT = 0xffff
private const val UINT = 0xffffffffL

/** How long the list of files is. What the zip itself says of that need not be true. */
internal fun directoryBytes(
    files: FileSystem,
    file: Path,
): Long =
    files.openReadOnly(file).use { handle ->
        val size = handle.size()
        val length = minOf(size, END_LENGTH.toLong() + LONGEST_COMMENT).toInt()
        val tail = ByteArray(length)
        handle.source(size - length).buffer().use { it.readFully(tail) }

        fun number(at: Int) =
            (0..3).fold(0L) { all, n ->
                all or
                    ((tail[at + n].toLong() and 0xff) shl 8 * n)
            }
        val end =
            (length - END_LENGTH downTo 0).find { number(it) == END_MARK.toLong() }
                ?: throw BadPackage(BadPackage.Reason.UNREADABLE)
        val list = number(end + LIST_AT)
        // A zip of more than four gigabytes says its place elsewhere. This is the length it gives here.
        if (list == UINT) number(end + LIST_LENGTH_AT) else size - length + end - list
    }

/** What goes wrong in here is the package's fault. */
internal inline fun <T> reading(block: () -> T): T =
    try {
        block()
    } catch (e: BadPackage) {
        throw e
    } catch (e: CancellationException) {
        throw e
    } catch (
        @Suppress("TooGenericExceptionCaught") e: Exception,
    ) {
        throw BadPackage(BadPackage.Reason.UNREADABLE, e)
    }

/** The number zips have to notice damage by. */
internal class Crc {
    private var state = -1
    val value: Int get() = state.inv()

    fun add(
        content: ByteArray,
        length: Int = content.size,
    ) {
        var now = state
        for (n in 0 until length) {
            now =
                TABLE[(now xor content[n].toInt()) and BYTE] xor (now ushr Byte.SIZE_BITS)
        }
        state = now
    }

    private companion object {
        const val BYTE = 0xff
        const val POLYNOMIAL = -0x12477ce0
        val TABLE =
            IntArray(BYTE + 1) { n ->
                (0 until Byte.SIZE_BITS).fold(n) { c, _ ->
                    if (c and 1 !=
                        0
                    ) {
                        (c ushr 1) xor POLYNOMIAL
                    } else {
                        c ushr 1
                    }
                }
            }
    }
}

/**
 * Writes a zip whose files are as they are: what goes in is packed already. It may have more than 65,535
 * files and more than four gigabytes, which any program of the last twenty years can read.
 */
internal class ZipWriter(
    private val to: BufferedSink,
) {
    private val list = Buffer()
    private var at = 0L
    private var count = 0L

    fun add(
        name: String,
        content: ByteArray,
    ) = add(name, content.size.toLong(), Crc().apply { add(content) }.value, Buffer().write(content))

    /** [content] must have [size] bytes, fewer than four gigabytes. */
    fun add(
        name: String,
        size: Long,
        crc: Int,
        content: Source,
    ) {
        require(size < UINT) { "Too large" }
        val path = name.encodeToByteArray()

        fun Buffer.common(more: Int) {
            writeShortLe(VERSION).writeShortLe(0).writeShortLe(0).writeIntLe(NO_DATE)
            writeIntLe(crc).writeIntLe(size.toInt()).writeIntLe(size.toInt())
            writeShortLe(path.size).writeShortLe(more)
        }
        val head = Buffer().writeIntLe(FILE_MARK).apply { common(0) }.write(path)
        val isFar = at >= UINT
        list.writeIntLe(ENTRY_MARK).writeShortLe(VERSION).apply { common(if (isFar) FAR_LENGTH else 0) }
        list
            .writeShortLe(0)
            .writeShortLe(0)
            .writeShortLe(0)
            .writeIntLe(0)
        list.writeIntLe(if (isFar) -1 else at.toInt()).write(path)
        if (isFar) list.writeShortLe(1).writeShortLe(Long.SIZE_BYTES).writeLongLe(at)
        at += head.size + size
        count++
        to.writeAll(head)
        check(to.writeAll(content) == size) { "Not as long as it was said to be" }
    }

    fun finish() {
        val length = list.size
        to.writeAll(list)
        if (count >= USHORT || at >= UINT) {
            to.writeIntLe(LARGE_END_MARK).writeLongLe(LARGE_END_LENGTH)
            to
                .writeShortLe(VERSION)
                .writeShortLe(VERSION)
                .writeIntLe(0)
                .writeIntLe(0)
            to
                .writeLongLe(count)
                .writeLongLe(count)
                .writeLongLe(length)
                .writeLongLe(at)
            to
                .writeIntLe(LOCATOR_MARK)
                .writeIntLe(0)
                .writeLongLe(at + length)
                .writeIntLe(1)
        }
        val shown = minOf(count, USHORT).toInt()
        to
            .writeIntLe(END_MARK)
            .writeShortLe(0)
            .writeShortLe(0)
            .writeShortLe(shown)
            .writeShortLe(shown)
        to.writeIntLe(minOf(length, UINT).toInt()).writeIntLe(minOf(at, UINT).toInt()).writeShortLe(0)
    }

    private companion object {
        const val VERSION = 45
        const val FILE_MARK = 0x04034b50
        const val ENTRY_MARK = 0x02014b50
        const val LARGE_END_MARK = 0x06064b50
        const val LOCATOR_MARK = 0x07064b50
        const val LARGE_END_LENGTH = 44L
        const val FAR_LENGTH = 12
        const val USHORT = 0xffffL

        /** 1980-01-01, the first there is. The same collection gives the same file. */
        const val NO_DATE = 0x210000
    }
}

package dev.flashdance.desktop

import java.io.File
import java.io.IOException
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.channels.Channels
import java.nio.channels.FileChannel
import java.nio.channels.OverlappingFileLockException
import java.nio.channels.ServerSocketChannel
import java.nio.channels.SocketChannel
import java.nio.file.StandardOpenOption
import kotlin.concurrent.thread

/**
 * Makes sure that one Flashdance at a time uses a data folder: the collection has a single writer. A second
 * copy asks the first to come forward, and ends. The system frees the lock however the first one ends.
 *
 * Android and iOS never run an app twice, so this is only here.
 */
class OnlyCopy private constructor(
    private val lock: FileChannel?,
    private val calls: ServerSocketChannel?,
) : AutoCloseable {
    override fun close() {
        calls?.close()
        lock?.close()
    }

    companion object {
        /**
         * Null when another copy is using [folder]; it has then been called with [words]. [onCalled] runs,
         * on a thread of its own, each time another copy calls this one.
         */
        fun claim(
            folder: File,
            words: String,
            onCalled: (String) -> Unit,
        ): OnlyCopy? {
            val address = UnixDomainSocketAddress.of(folder.toPath().resolve("flashdance.sock"))
            val lock =
                try {
                    folder.mkdirs()
                    lock(folder) ?: return null.also { call(address, words) }
                } catch (_: IOException) {
                    // The folder cannot be written, so there is nothing to protect. Opening the collection
                    // will say what is wrong.
                    return OnlyCopy(null, null)
                }
            return OnlyCopy(lock, listen(address, onCalled))
        }

        /**
         * Keeps Recto, as this app was called, from opening its collection in [folder] until the result is
         * closed. Null when it is open.
         */
        fun holdFormer(folder: File): AutoCloseable? =
            try {
                lock(folder, "recto.lock", StandardOpenOption.WRITE)
            } catch (_: IOException) {
                // Recto has never run there, or cannot write there and so changes nothing.
                AutoCloseable { }
            }

        private fun lock(
            folder: File,
            name: String = "flashdance.lock",
            vararg options: StandardOpenOption =
                arrayOf(StandardOpenOption.CREATE, StandardOpenOption.WRITE),
        ): FileChannel? {
            val channel = FileChannel.open(folder.toPath().resolve(name), *options)
            val held =
                try {
                    channel.tryLock() != null
                } catch (_: OverlappingFileLockException) {
                    false
                }
            if (!held) channel.close()
            return channel.takeIf { held }
        }

        /**
         * Without a socket Flashdance still runs; a second copy then ends without bringing this one forward.
         */
        private fun listen(
            address: UnixDomainSocketAddress,
            onCalled: (String) -> Unit,
        ): ServerSocketChannel? {
            val calls =
                try {
                    // Left by a copy that was killed; the lock says that it is gone.
                    address.path.toFile().delete()
                    ServerSocketChannel.open(StandardProtocolFamily.UNIX).bind(address)
                } catch (_: IOException) {
                    return null
                } catch (_: UnsupportedOperationException) {
                    return null
                }
            thread(isDaemon = true, name = "other copies") {
                try {
                    while (true) {
                        onCalled(calls.accept().use(::hear))
                    }
                } catch (_: IOException) {
                    // Closed: Flashdance is ending.
                }
            }
            return calls
        }

        private const val LONGEST = 16_384

        /** One that ends in the middle of a word has called all the same. */
        private fun hear(caller: SocketChannel): String =
            try {
                Channels.newInputStream(caller).readNBytes(LONGEST).decodeToString()
            } catch (_: IOException) {
                ""
            }

        private fun call(
            address: UnixDomainSocketAddress,
            words: String,
        ) {
            try {
                SocketChannel.open(address).use { it.write(ByteBuffer.wrap(words.encodeToByteArray())) }
            } catch (_: IOException) {
                // It is just starting or ending. This copy ends either way.
            } catch (_: UnsupportedOperationException) {
                // No such sockets here.
            }
        }
    }
}

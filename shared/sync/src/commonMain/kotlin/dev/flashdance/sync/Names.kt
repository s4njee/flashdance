package dev.flashdance.sync

import okio.ByteString.Companion.toByteString

/** Where each file is. Devices of every version have to agree on it. */
internal class Names(
    collection: String,
) {
    val folder = "$ROOT$collection/"
    val format = "$folder$FORMAT"
    val devices = "${folder}devices/"
    val changes = "${folder}changes/"
    val snapshots = "${folder}snapshots/"
    val media = "${folder}media/"

    fun batch(batch: Batch) = "$changes${batch.device}/${batch.number.padded(BATCH_DIGITS)}$PACKED"

    fun batch(name: String): Batch? = numbered(name, changes, PACKED)

    private fun numbered(
        name: String,
        folder: String,
        ending: String,
    ): Batch? {
        val (device, number) =
            name
                .takeIf { it.startsWith(folder) && it.endsWith(ending) }
                ?.removePrefix(folder)
                ?.removeSuffix(ending)
                ?.split('/')
                ?.takeIf { it.size == 2 }
                ?: return null
        return Batch(device.toLongOrNull() ?: return null, number.toIntOrNull() ?: return null)
    }

    /** Files are never modified, so what a device says of itself has a number, and the highest holds. */
    fun device(
        device: Long,
        edition: Int,
    ) = "$devices$device/${edition.padded(BATCH_DIGITS)}$PLAIN"

    fun device(name: String): Batch? = numbered(name, devices, PLAIN)

    /** Their names are in the order they were made. */
    fun snapshot(
        time: Long,
        device: Long,
    ) = "$snapshots${time.toString().padStart(STAMP_DIGITS, '0')}-$device$PACKED"

    /** Says what is in a snapshot. It is written after it, so a snapshot that has one is whole. */
    fun contents(snapshot: String) = snapshot.removeSuffix(PACKED) + PLAIN

    fun snapshotOf(contents: String) = contents.removeSuffix(PLAIN) + PACKED

    /**
     * Says which pictures and sounds are in the pack beside it, and is written after that. Its name is the
     * hash of what it says, so a name never comes to mean something else, also after the pack was deleted:
     * devices remember what is in each.
     */
    fun listOfPack(content: ByteArray) = "$media${content.toByteString().sha256().hex()}$PLAIN"

    /** The files themselves, many in one. */
    fun packOf(list: String) = list.removeSuffix(PLAIN) + MEDIA

    fun listOf(pack: String) = pack.removeSuffix(MEDIA) + PLAIN

    companion object {
        const val MEDIA = ".rcm"

        /** From when the app was called Recto. Another name would part its devices from the newer ones. */
        const val ROOT = "recto/"
        const val PLAIN = ".json"
        const val PACKED = ".rcz"
        private const val FORMAT = "format.json"
        private const val BATCH_DIGITS = 8
        private const val STAMP_DIGITS = 19

        private fun Int.padded(digits: Int) = toString().padStart(digits, '0')

        /** The collection whose format file has this [name]. */
        fun collection(name: String): String? =
            name
                .takeIf { it.startsWith(ROOT) && it.endsWith("/$FORMAT") }
                ?.removePrefix(ROOT)
                ?.removeSuffix("/$FORMAT")
                ?.takeIf { it.isNotEmpty() && '/' !in it }
    }
}

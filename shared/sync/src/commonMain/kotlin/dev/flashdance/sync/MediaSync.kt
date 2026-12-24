package dev.flashdance.sync

import dev.flashdance.core.Clock
import dev.flashdance.core.Media
import dev.flashdance.core.MediaId
import dev.flashdance.core.Stamp
import dev.flashdance.core.SyncedStorage
import dev.flashdance.data.MediaFiles
import kotlinx.serialization.Serializable
import okio.Buffer
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/** What is still to go to the synced copy, and to come from it. */
data class MediaWaiting(
    val filesToSend: Int = 0,
    val bytesToSend: Long = 0,
    val filesToFetch: Int = 0,
    val bytesToFetch: Long = 0,
) {
    val isNone: Boolean get() = filesToSend == 0 && filesToFetch == 0
}

data class MediaLimits(
    /** Files are packed until a pack is this large. A larger file has a pack of its own. */
    val pack: Int = 4 shl 20,
    /** A pack that nobody needs is kept for this long: a deleted note may come back. */
    val unusedKept: Duration = 30.days,
    val tidyEvery: Duration = 1.days,
)

/**
 * Brings the files of pictures and sounds to every device: the plan's section 3.8. The notes themselves come
 * through [SyncEngine], and first. Like that, it may be stopped at any point.
 *
 * Everything rests on one rule: whoever has a file that notes use and that is in no pack sends it. So nothing
 * is lost when a pack is deleted, by mistake or because it was of little use, while a device still has its
 * files.
 */
class MediaSync(
    private val local: SyncedStorage,
    private val files: MediaFiles,
    private val storage: SyncStorage,
    private val clock: Clock,
    private val limits: MediaLimits = MediaLimits(),
) {
    /** What stands beside each pack and says what is in it, one file after another. */
    @Serializable
    private class Contents(
        val files: List<Packed>,
    )

    @Serializable
    private class Packed(
        val id: String,
        val bytes: Int,
    )

    /** What this device remembers of the packs there are, so that it need not ask again. */
    @Serializable
    private class Known(
        val packs: Map<String, Contents> = emptyMap(),
        /** Packs made here, and when: a listing may not show them yet. */
        val made: Map<String, Long> = emptyMap(),
        /** Since when packs have been of little use. */
        val idle: Map<String, Long> = emptyMap(),
        val tidied: Long = 0,
        /** Packs with no list, from attempts that broke off. */
        val broken: Set<String> = emptySet(),
    )

    private class Moment(
        val media: List<Media>,
        val known: Known,
    )

    private suspend fun remember(known: Known) =
        local.sync { if (isOn()) putFact(PACKS, json.encodeToString(known)) }

    /**
     * Sends and fetches one pack after another for as long as [goesOn] says so, and [tells] what is left
     * before each. Gives what is left in the end; what no device has sent yet does not count.
     */
    suspend fun pass(
        collection: String,
        goesOn: suspend () -> Boolean = { true },
        tells: (MediaWaiting) -> Unit = {},
    ): MediaWaiting {
        val start = moment(local)
        if (start.media.isEmpty() && start.known.packs.isEmpty()) return MediaWaiting()
        val names = Names(collection)
        var known = look(names, start.known)
        while (true) {
            val held =
                known.packs.values
                    .flatMap { pack -> pack.files.map { it.id } }
                    .toHashSet()
            val (here, away) = start.media.partition(files::has)
            val toSend = here.filter { it.id.value !in held }
            val toFetch = away.filter { it.id.value in held }
            val waiting =
                MediaWaiting(
                    toSend.size,
                    toSend.sumOf { it.bytes.toLong() },
                    toFetch.size,
                    toFetch.sumOf { it.bytes.toLong() },
                )
            tells(waiting)
            if (waiting.isNone || !goesOn()) {
                if (waiting.isNone) tidy(names, known)
                return waiting
            }
            known =
                if (toFetch.isNotEmpty()) {
                    fetch(names, known, toFetch)
                } else {
                    send(names, known, toSend) ?: return waiting
                }
        }
    }

    /** Asks for the packs that there are, and reads what is in those that are new. */
    private suspend fun look(
        names: Names,
        known: Known,
    ): Known {
        val all = storage.list(names.media)
        val listed = all.filter { it.endsWith(Names.PLAIN) }.toSet()
        val since = (clock.now() - LISTED_AFTER).toEpochMilliseconds()
        val broken =
            all
                .filter {
                    it.endsWith(
                        Names.MEDIA,
                    )
                }.map(names::listOf)
                .filter { it !in listed }
                .toSet()
        val made = known.made.filterValues { it >= since }
        val packs = HashMap(known.packs.filterKeys { it in listed || it in made })
        listed.filter { it !in packs }.forEach { name -> read(names, name)?.let { packs[name] = it } }
        val now =
            Known(packs, made, known.idle.filterKeys { it in packs || it in broken }, known.tidied, broken)
        if (packs.keys != known.packs.keys) remember(now)
        return now
    }

    /**
     * Null when it cannot be used. One that is damaged goes, or whoever sends the files anew finds it there.
     */
    private suspend fun read(
        names: Names,
        name: String,
    ): Contents? {
        val list = storage.get(name) ?: return null
        if (names.listOfPack(list) != name) {
            storage.delete(name)
            return null
        }
        return try {
            json.decodeFromString<Contents>(list.decodeToString()).takeIf { contents ->
                contents.files.all { it.bytes >= 0 && MediaId.isId(it.id) }
            }
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    // --- sending

    /** Packs as many of [files] as fit. Null when none of them can be read any more. */
    private suspend fun send(
        names: Names,
        known: Known,
        files: List<Media>,
    ): Known? {
        val content = Buffer()
        val packed = mutableListOf<Packed>()
        for (file in files) {
            if (packed.isNotEmpty() && content.size + file.bytes > limits.pack) break
            val bytes = this.files.read(file) ?: continue
            packed += Packed(file.id.value, bytes.size)
            content.write(bytes)
        }
        if (packed.isEmpty()) return null
        val contents = Contents(packed)
        val list = json.encodeToString(contents).encodeToByteArray()
        val name = names.listOfPack(list)
        // One of the same name is the same, left by an attempt that broke off or by another device.
        storage.put(names.packOf(name), content.readByteArray())
        storage.put(name, list)
        return Known(
            known.packs + (name to contents),
            known.made + (name to clock.now().toEpochMilliseconds()),
            known.idle,
            known.tidied,
            known.broken - name,
        ).also { remember(it) }
    }

    // --- fetching

    /** Fetches the pack with the most of what is wanted. */
    private suspend fun fetch(
        names: Names,
        known: Known,
        wanted: List<Media>,
    ): Known {
        val ids = wanted.map { it.id.value }.toSet()
        val (name, contents) =
            known.packs.maxBy { (_, pack) ->
                pack.files.filter { it.id in ids }.sumOf { it.bytes.toLong() + 1 }
            }
        val pack = storage.get(names.packOf(name))
        var isWhole = pack != null && pack.size.toLong() == contents.files.sumOf { it.bytes.toLong() }
        if (pack != null && isWhole) {
            var at = 0
            contents.files.forEach { file ->
                if (file.id in ids && !files.put(MediaId(file.id), pack.copyOfRange(at, at + file.bytes))) {
                    isWhole = false
                }
                at += file.bytes
            }
        }
        if (isWhole) return known
        // Whoever has these files sends them anew once this one is gone.
        remove(names, name)
        return known.without(setOf(name)).also { remember(it) }
    }

    /** What says that it is whole goes first. */
    private suspend fun remove(
        names: Names,
        name: String,
    ) {
        storage.delete(name)
        storage.delete(names.packOf(name))
    }

    private fun Known.without(gone: Set<String>) =
        Known(packs - gone, made - gone, idle - gone, tidied, broken - gone)

    // --- tidying up

    /**
     * Deletes packs that have long been of little use. What little a pack still had that notes use must be
     * here: the next pass sends it anew, together with others.
     */
    private suspend fun tidy(
        names: Names,
        known: Known,
    ) {
        val now = clock.now()
        if ((now - Instant.fromEpochMilliseconds(known.tidied)).absoluteValue < limits.tidyEvery) return
        val used =
            local
                .look { media(deletedSince = Stamp.at(now - limits.unusedKept, 0)) }
                .associateBy { it.id.value }
        val taken = HashSet<String>()
        val idle = HashMap<String, Long>()
        known.packs.keys.sorted().forEach { name ->
            val all = known.packs.getValue(name).files
            // Two devices may have sent the same file. Then the first pack counts, in the same order
            // everywhere.
            val useful = all.filter { it.id in used && taken.add(it.id) }
            val isOfUse = useful.sumOf { it.bytes.toLong() } * 2 >= all.sumOf { it.bytes.toLong() }
            if (useful.isEmpty() || !isOfUse) {
                useful.forEach { taken -= it.id }
                if (useful.all { files.has(used.getValue(it.id)) }) {
                    idle[name] = known.idle[name] ?: now.toEpochMilliseconds()
                }
            }
        }
        known.broken.forEach { idle[it] = known.idle[it] ?: now.toEpochMilliseconds() }
        val before = (now - limits.unusedKept).toEpochMilliseconds()
        val gone = idle.filterValues { it <= before }.keys
        gone.forEach { remove(names, it) }
        val kept = Known(known.packs, known.made, idle, now.toEpochMilliseconds(), known.broken).without(gone)
        remember(kept)
    }

    companion object {
        private suspend fun moment(local: SyncedStorage) =
            local.look {
                Moment(media(), fact(PACKS)?.let { json.decodeFromString<Known>(it) } ?: Known())
            }

        /** There is a file here that is in no pack this device knows of. Asks nobody. */
        suspend fun isBehind(
            local: SyncedStorage,
            files: MediaFiles,
        ): Boolean {
            val moment = moment(local)
            val held =
                moment.known.packs.values
                    .flatMap { pack -> pack.files.map { it.id } }
                    .toHashSet()
            return moment.media.any { it.id.value !in held && files.has(it) }
        }

        /** A fact. Its name is in people's files. */
        private const val PACKS = "packs"

        /** By then every listing shows what was put there. */
        private val LISTED_AFTER = 1.hours
    }
}

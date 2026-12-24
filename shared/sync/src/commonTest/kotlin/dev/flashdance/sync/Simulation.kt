package dev.flashdance.sync

import dev.flashdance.core.Change
import dev.flashdance.core.Clock
import dev.flashdance.core.Command
import dev.flashdance.core.Editor
import dev.flashdance.core.MEDIA_FILES
import dev.flashdance.core.Media
import dev.flashdance.core.MediaId
import dev.flashdance.core.MemoryRows
import dev.flashdance.core.MemoryStorage
import dev.flashdance.core.Pile
import dev.flashdance.core.Refused
import dev.flashdance.core.Sm2
import dev.flashdance.core.Stamp
import dev.flashdance.core.flags
import dev.flashdance.core.mediaFile
import dev.flashdance.core.randomCommand
import dev.flashdance.core.run
import dev.flashdance.core.view
import dev.flashdance.data.MediaFiles
import dev.flashdance.data.MediaStore
import dev.flashdance.data.UnusedMedia
import kotlinx.datetime.TimeZone
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.uuid.Uuid

/** Two to five devices that change one collection and sync in any order, with every accident there is. */
class Simulation(
    private val seed: Long,
) {
    private val random = Random(seed)
    private val storage = TestStorage(random, reliable = false)
    private var now = Instant.parse("2026-12-21T12:00:00Z")
    private var ids = seed shl SEED_BITS
    private var deviceIds = 0L
    private var collection: String? = null

    /** Everything done on any device that has to be on all of them in the end. */
    private val certain = HashSet<Change>()

    /** Files that a device had, and removed after they were unused for long. */
    private val agedOut = HashSet<MediaId>()

    /** One of those was wanted again after all. The one way a file may be missing. */
    var hasLostOld = false
        private set

    /** Done, and lost with its device's files before it was known to have arrived. */
    private val perhaps = HashSet<Change>()

    private fun newId() = Uuid.fromLongs(seed, ++ids)

    /** What a backup of a device's files holds. */
    private class Files(
        val rows: MemoryRows,
        val unpacked: Set<Change>,
    )

    private inner class Device(
        name: String,
    ) {
        /** Its clock is wrong by this much. */
        val skew = random.nextLong(-1.hours.inWholeMilliseconds, 1.hours.inWholeMilliseconds).milliseconds
        var error = Duration.ZERO
        val clock =
            object : Clock {
                override fun now() = this@Simulation.now + skew + error

                override fun zone(): TimeZone = TimeZone.UTC
            }
        val local = MemoryStorage(++deviceIds)
        val media = MemoryMedia()
        val mediaSync =
            MediaSync(
                local,
                media,
                storage,
                clock,
                MediaLimits(pack = random.nextInt(1, 200), tidyEvery = Duration.ZERO),
            )
        val editor = Editor(clock, ::newId) { Sm2(it) }
        val engine =
            SyncEngine(
                local = local,
                storage = storage,
                clock = clock,
                face = { DeviceFace(name, "Test") },
                backUp = {},
                newId = ::newId,
                newDevice = { ++deviceIds },
                limits =
                    SyncLimits(
                        changesInBatch = random.nextInt(1, 12),
                        batchesWithoutSnapshot = random.nextInt(2, 12),
                        batchesToCatchUp = random.nextInt(0, 6),
                        tidyEvery = Duration.ZERO,
                        describeEvery = Duration.ZERO,
                    ),
            )
        var isJoined = false
        private val undos = mutableListOf<Command>()

        /** Changed here since the last batch was made. */
        private var unpacked = emptySet<Change>()
        private var backup: Files? = null

        /** What restores took the place of. Flashdance keeps those among the backups. */
        private val replaced = mutableListOf<MemoryRows>()

        suspend fun act() {
            val before = local.rows
            val undo = undos.lastOrNull()?.takeIf { random.nextInt(5) == 0 }
            if (undo != null) undos.removeAt(undos.lastIndex)
            val command = undo ?: before.randomCommand(random)
            val done =
                try {
                    local.run(editor, command)
                } catch (_: Refused) {
                    // Another device has deleted what it was about.
                    return
                }
            if (undo == null) done.undo?.let(undos::add)
            (local.rows.media() - before.media()).forEach { used ->
                // An import writes the files before the notes. What came back by an undo is there already.
                if (undo == null) media.put(used.id, filesByName.getValue(used.id))
            }
            val made = local.rows.changes() - before.changes()
            certain += made
            unpacked = unpacked + made
        }

        suspend fun sync() {
            try {
                if (!isJoined) {
                    val found = engine.look()
                    // Two that find nothing would begin two collections; see SyncEngine.look.
                    if (found == null && collection != null) return
                    collection = engine.start(found)
                    isJoined = true
                }
                engine.pass(collection!!)
                mediaSync.pass(collection!!, goesOn = { random.nextInt(8) != 0 })
            } catch (_: StorageTrouble) {
                // The next pass goes on from what is on the disk.
            }
            if (local.rows.sync.isOn &&
                local.rows.sync.unsent
                    .isEmpty()
            ) {
                packed()
            }
        }

        /** To the end, with a storage that works. */
        suspend fun syncMedia() = mediaSync.pass(collection!!)

        /** At a start, when there is nothing to undo any more: see CollectionFiles.cleanMedia. */
        fun cleanMedia() {
            undos.clear()
            val since = Stamp.at(clock.now() - 30.days, 0)
            val inBackups = (replaced + listOfNotNull(backup?.rows)).flatMap { it.media() }
            agedOut += media.clean((local.rows.media(since) + inBackups).map { it.id }.toSet(), clock.now())
        }

        /** Of several changes to one row, only the last was sent. */
        private fun packed() {
            val last = unpacked.groupBy { it.key }.values.map { made -> made.maxBy { it.stamp } }
            val before = unpacked - last.toSet()
            perhaps += before
            certain -= before
            unpacked = emptySet()
        }

        private suspend fun unsent(files: Files): Set<Change> =
            files.unpacked +
                files.rows.sync.held
                    .filter { it.first == Pile.OUTGOING }
                    .flatMap { ChangeFile.read(it.second.content) }

        private suspend fun replaceFiles(new: Files) {
            replaced += local.rows
            val lost = unsent(files()) - unsent(new)
            perhaps += lost
            certain -= lost
            local.restore(new.rows.copy(clock = new.rows.clock.copy(device = ++deviceIds)))
            unpacked = new.unpacked
            undos.clear()
        }

        fun files() = Files(local.rows, unpacked)

        fun backUp() {
            if (isJoined) backup = files()
        }

        suspend fun restore() {
            backup?.let { replaceFiles(it) }
        }

        /** This device's files, copied over those of another: see CollectionFiles. */
        suspend fun copyTo(other: Device) {
            if (isJoined && other.isJoined && other !== this) {
                other.replaceFiles(files())
                other.media.addAll(media)
            }
        }

        fun crash() = undos.clear()
    }

    private val devices = List(random.nextInt(2, 6)) { Device("Device $it") }

    /** Null when all is well, else what went wrong. */
    suspend fun run(): String? {
        repeat(random.nextInt(20, 160)) { step() }
        // Everyone gets a good connection for long enough, and what was from the future no longer is.
        storage.reliable = true
        storage.failsAfter = null
        devices.forEach { it.error = Duration.ZERO }
        now += LATER
        repeat(if (devices.all { it.isJoined }) 2 else JOINING) { devices.forEach { it.sync() } }
        return problem() ?: mediaProblem()
    }

    /** Tidying up may take a pack away once more, so this gets a round of its own. */
    private suspend fun mediaProblem(): String? {
        repeat(3) {
            devices.forEach { it.syncMedia() }
            // A device goes by what it sent for an hour, also when another has deleted that.
            now += 2.hours
        }
        devices.forEachIndexed { n, device ->
            val left = device.syncMedia()
            if (!left.isNone) return "device $n still has media to move: $left"
            val missing =
                device.local.rows
                    .media()
                    .filter { !device.media.has(it) }
            // Unused for a month where it was, while a device that never got it still had the older note.
            missing.find { it.id !in agedOut }?.let { return "device $n has no ${it.id}" }
            if (missing.isNotEmpty()) hasLostOld = true
        }
        return null
    }

    private suspend fun step() {
        now += random.nextLong(0, 15.minutes.inWholeMilliseconds).milliseconds
        val device = devices.random(random)
        when (random.nextInt(80)) {
            in 0..19 -> device.sync()
            20 -> device.backUp()
            21 -> device.restore()
            22 -> if (random.nextBoolean()) device.crash() else device.cleanMedia()
            23 -> device.copyTo(devices.random(random))
            24 -> now += random.nextInt(1, 60).days
            25 -> device.error = listOf(Duration.ZERO, 3.days, (-3).days, 90.seconds).random(random)
            26 -> storage.failsAfter = random.nextInt(0, 12)
            in 27..32 -> storage.failsAfter = null
            33 ->
                try {
                    if (device.isJoined) device.engine.remove(random.nextLong(1, deviceIds + 1))
                } catch (_: StorageTrouble) {
                    // Nothing was promised.
                }
            else -> device.act()
        }
        if (random.nextInt(6) == 0) device.error = Duration.ZERO
    }

    private fun problem(): String? {
        val rows = devices.map { it.local.rows }
        val all = rows.map { it.changes() }
        all.forEachIndexed { n, changes ->
            val different = (all.first() - changes) + (changes - all.first())
            if (different.isNotEmpty()) return "device $n disagrees with 0: ${different.first()}"
        }
        if (rows.map { it.view() }.toSet().size > 1) return "devices show different things"
        if (rows.any {
                it.sync.held.isNotEmpty() || it.sync.unsent.isNotEmpty()
            }
        ) {
            return "something is unsent"
        }
        val present = all.first().associateBy { it.key }
        val perhapsByKey = perhaps.groupBy { it.key }
        certain.groupBy { it.key }.forEach { (key, made) ->
            val latest = made.maxBy { it.stamp }
            val there = present[key] ?: return "missing: $latest"
            val isExpected =
                there == latest ||
                    perhapsByKey[key].orEmpty().any { it == there && it.stamp > latest.stamp }
            if (!isExpected) return "$there instead of $latest"
        }
        val known = (certain + perhaps).map { it.key }.toSet()
        present.keys.find { it !in known }?.let { return "nobody made $it" }
        return null
    }

    companion object {
        private const val SEED_BITS = 20

        /** Not every device had joined: the first has to begin, and the others to find it. */
        private const val JOINING = 4
        private val LATER = 8.days
    }
}

private val filesByName = (0..<MEDIA_FILES).associate { mediaFile(it) }

private fun MemoryRows.media(deletedSince: Stamp? = null): List<Media> =
    notes.values
        .filter { !it.deleted || deletedSince != null && it.changed >= deletedSince }
        .flatMap { it.content.media }
        .distinctBy { it.id }

class MemoryMedia : MediaFiles {
    private val files = HashMap<MediaId, ByteArray>()

    override fun has(media: Media) = files[media.id]?.size == media.bytes

    override fun read(media: Media) = files[media.id]

    override fun put(
        id: MediaId,
        content: ByteArray,
    ): Boolean = (MediaStore.idOf(content) == id).also { if (it) files[id] = content }

    fun addAll(other: MemoryMedia) = files.putAll(other.files)

    private var unused = UnusedMedia()

    fun clean(
        used: Set<MediaId>,
        now: Instant,
    ): Set<MediaId> {
        unused = unused.look(files.keys, used, now)
        return unused.gone(now).also { files -= it }
    }
}

/** Which row it is about. */
val Change.key: Any
    get() =
        when (this) {
            is Change.OfDeck -> deck.id
            is Change.OfNote -> note.id
            is Change.OfFlags -> card
            is Change.OfReview -> review.id
            is Change.OfSetting -> setting.key
        }

/** Everything that syncs, also what is deleted. */
fun MemoryRows.changes(): Set<Change> =
    buildSet {
        decks.values.mapTo(this, Change::OfDeck)
        notes.values.mapTo(this, Change::OfNote)
        cards.values.mapNotNullTo(this) { it.flags() }
        reviews.values.mapTo(this, Change::OfReview)
        settings.values.mapTo(this, Change::OfSetting)
    }

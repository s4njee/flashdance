package dev.flashdance.spike.sync

import kotlin.random.Random

/** What a device keeps on disk; a backup is a copy of it. */
private class Disk(
    val collection: Collection,
    /** Changed here and not yet in a batch. */
    val unsent: List<Change>,
    /** Batches whose content is fixed and that may or may not have arrived. */
    val outbox: Map<Int, List<Change>>,
    val nextBatch: Int,
    val applied: Set<String>,
    val newest: Map<Int, Int>,
    val clock: Stamp,
)

class Device(
    private var id: Int,
    private val skewMs: Long,
    private val rules: Rules,
    private val storage: Storage,
    private val random: Random,
    private val world: World,
) {
    var collection = Collection(rules)
        private set
    private var unsent = mutableListOf<Change>()
    private var outbox = sortedMapOf<Int, List<Change>>()
    private var nextBatch = 0
    private var applied = mutableSetOf<String>()
    private var newest = mutableMapOf<Int, Int>()
    private var clock = Stamp(0, 0, id)
    private var backup: Disk? = null
    private val undoable = ArrayDeque<() -> Unit>()

    // --- the clock

    private fun now(): Stamp {
        val wall = world.ms + skewMs
        clock = if (wall > clock.ms) Stamp(wall, 0, id) else Stamp(clock.ms, clock.counter + 1, id)
        return clock
    }

    private fun observe(stamp: Stamp) {
        if (stamp.ms > clock.ms || (stamp.ms == clock.ms && stamp.counter > clock.counter)) {
            clock = Stamp(stamp.ms, stamp.counter, id)
        }
    }

    // --- what a person does

    private fun change(change: Change) {
        collection.apply(change)
        unsent += change
    }

    fun act() {
        val notes =
            collection.notes.values
                .filter { !it.deleted }
                .sortedBy { it.id }
        val decks = collection.liveDecks().sorted()
        when (random.nextInt(16)) {
            0 ->
                change(
                    Change.Deck(
                        world.newId("d"),
                        decks.randomOrNull(random)?.takeIf {
                            random.nextBoolean()
                        },
                        false,
                        now(),
                    ),
                )
            1 -> decks.randomOrNull(random)?.let { moveDeck(it, decks.random(random)) }
            2 -> decks.randomOrNull(random)?.let(::deleteDeck)
            3, 4, 5 ->
                decks
                    .randomOrNull(
                        random,
                    )?.let { change(Change.Note(world.newId("n"), it, 0, 1, false, now())) }
            6, 7 ->
                notes.randomOrNull(random)?.let {
                    change(it.copy(text = random.nextInt(1000), gaps = random.nextInt(1, 4), stamp = now()))
                }
            8 -> notes.randomOrNull(random)?.let(::deleteNote)
            9 ->
                notes
                    .randomOrNull(
                        random,
                    )?.let { change(Change.Flags(card(it), random.nextBoolean(), now())) }
            10 -> undoable.removeLastOrNull()?.invoke()
            else -> notes.randomOrNull(random)?.let(::review)
        }
        if (undoable.size > 5) undoable.removeFirst()
    }

    private fun moveDeck(
        deck: String,
        parent: String,
    ) = change(Change.Deck(deck, parent.takeIf { it != deck }, false, now()))

    private fun deleteDeck(deck: String) {
        collection.notes.values
            .filter {
                it.deck == deck && !it.deleted
            }.forEach { change(it.copy(deleted = true, stamp = now())) }
        collection.decks[deck]?.let { change(it.copy(deleted = true, stamp = now())) }
    }

    private fun deleteNote(note: Change.Note) {
        change(note.copy(deleted = true, stamp = now()))
        undoable += { change(note.copy(stamp = now())) }
    }

    private val localCards = HashMap<String, String>()

    /** Without [Rules.cardIsNoteAndPlace] each device makes its own id for a card it is first to need. */
    private fun card(note: Change.Note): String {
        val place = "${note.id}/${random.nextInt(note.gaps)}"
        return if (rules.cardIsNoteAndPlace) place else localCards.getOrPut(place) { "$place@$id" }
    }

    private fun review(note: Change.Note) {
        val card = card(note)
        val before = collection.interval(card)
        val after = before * 2 + 1
        val at = now()
        val review = Change.Review(world.newId("r"), card, at, after, false, at)
        change(review)
        if (!rules.scheduleFromLog) change(Change.Schedule(card, after, at))
        world.given += review.id
        undoable += {
            change(review.copy(undone = true, stamp = now()))
            if (!rules.scheduleFromLog) change(Change.Schedule(card, before, now()))
            world.given -= review.id
            world.undone += review.id
        }
    }

    // --- sync

    fun sync() {
        try {
            upload()
            download()
        } catch (_: StorageFailure) {
            // The next sync carries on from what is on disk.
        }
    }

    private fun upload() {
        if (rules.outbox) {
            if (unsent.isNotEmpty()) {
                outbox[nextBatch++] = unsent.toList()
                unsent = mutableListOf()
            }
            outbox.keys.toList().forEach { n ->
                storage.put(name(id, n), outbox.getValue(n))
                applied += name(id, n)
                outbox -= n
            }
        } else if (unsent.isNotEmpty()) {
            // The batch is made of whatever is unsent now, so a retry may differ from what arrived.
            storage.put(name(id, nextBatch), unsent.toList())
            applied += name(id, nextBatch)
            nextBatch++
            unsent = mutableListOf()
        }
    }

    private fun download() {
        storage.list("changes/").shuffled(random).forEach { file ->
            val (device, n) = file.removePrefix("changes/").split("/").map(String::toInt)
            if (device == id) return@forEach
            val known = if (rules.rememberEachBatch) file in applied else n <= (newest[device] ?: -1)
            if (known) return@forEach
            storage.get(file)?.forEach {
                observe(it.stamp)
                collection.apply(it)
            }
            applied += file
            newest[device] = maxOf(newest[device] ?: -1, n)
        }
    }

    private fun name(
        device: Int,
        n: Int,
    ) = "changes/$device/${n.toString().padStart(6, '0')}"

    // --- accidents

    fun backUp() {
        backup =
            Disk(
                collection.copy(),
                unsent.toList(),
                outbox.toMap(),
                nextBatch,
                applied.toSet(),
                newest.toMap(),
                clock,
            )
    }

    /** The person puts back an old copy; what was done since is still in storage and comes back by sync. */
    fun restore() {
        val disk = backup ?: return
        // Not yet uploaded since the backup: truly gone, on any design.
        val lost =
            (unsent + outbox.values.flatten()).toSet() - disk.unsent.toSet() -
                disk.outbox.values
                    .flatten()
                    .toSet()
        lost.filterIsInstance<Change.Review>().forEach { world.given -= it.id }
        world.forgotten += lost.filterIsInstance<Change.Review>().map { it.id }
        collection = disk.collection.copy()
        unsent = disk.unsent.toMutableList()
        outbox = disk.outbox.toSortedMap()
        nextBatch = disk.nextBatch
        applied = disk.applied.toMutableSet()
        newest = disk.newest.toMutableMap()
        clock = disk.clock
        undoable.clear()
        if (rules.newIdAfterRestore) {
            // Its own old batches are now another device's, to be read back like any other.
            unsent = (outbox.values.flatten() + unsent).toMutableList()
            outbox.clear()
            id = world.newDevice()
            nextBatch = 0
            clock = clock.copy(device = id)
        }
    }

    fun crash() {
        // Memory is lost; everything above is on disk, so only the undo stack goes.
        undoable.clear()
    }
}

class World(
    private var devices: Int,
) {
    var ms = 1_000_000L
    private var ids = 0
    val given = HashSet<String>()
    val undone = HashSet<String>()
    val forgotten = HashSet<String>()

    fun newId(kind: String) = kind + ids++

    fun newDevice() = devices++
}

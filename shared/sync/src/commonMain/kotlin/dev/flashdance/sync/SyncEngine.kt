package dev.flashdance.sync

import dev.flashdance.core.Change
import dev.flashdance.core.Clock
import dev.flashdance.core.Held
import dev.flashdance.core.Merger
import dev.flashdance.core.Pile
import dev.flashdance.core.Stamp
import dev.flashdance.core.SyncStore
import dev.flashdance.core.SyncedStorage
import kotlinx.serialization.Serializable
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlin.uuid.Uuid

/** How this device shows itself to the person's others. */
@Serializable
data class DeviceFace(
    val name: String,
    /** "Android", "iOS" or the desktop's system. */
    val platform: String,
)

/** One of the devices that share the collection. */
data class SyncDevice(
    val id: Long,
    val face: DeviceFace,
    /** When it last said something of itself, at most a minute before it last synced. */
    val seen: Instant,
    val isThis: Boolean,
)

/** A collection that is already where the person wants to sync. */
data class Found(
    val collection: String,
    /** About how many cards it has; null when no device has said so. */
    val cards: Int?,
    val devices: List<SyncDevice>,
)

/** What becomes of the cards on both sides when a device joins. */
enum class Joining { MERGE, TAKE_SYNCED, REPLACE_SYNCED }

/** The synced copy is not there any more: it was deleted, or replaced by that of another device. */
internal class SyncedCopyGone : Exception("The synced collection is gone")

data class SyncLimits(
    val changesInBatch: Int = 10_000,
    /** With more batches than this outside any snapshot, one is due. */
    val batchesWithoutSnapshot: Int = 100,
    /** To catch up with more batches than this, a snapshot is less to fetch. */
    val batchesToCatchUp: Int = 20,
    val tidyEvery: Duration = 1.days,
    /** A device that syncs says so again after this long, or the others would show it as long gone. */
    val describeEvery: Duration = 1.minutes,
    /** Batches are not kept for a device that was away for longer. */
    val absent: Duration = 90.days,
)

/**
 * Brings the collection on this device and the one in [storage] together: the plan's section 3.7. It may
 * be stopped at any point, and the next [pass] goes on from there. Only one thing at a time may be asked of
 * it.
 */
class SyncEngine(
    private val local: SyncedStorage,
    private val storage: SyncStorage,
    private val clock: Clock,
    private val face: () -> DeviceFace,
    /** Copies the collection as it is on this device. */
    private val backUp: suspend () -> Unit,
    private val newId: () -> Uuid = Uuid::generateV7,
    private val newDevice: () -> Long = { Random.nextLong(1, Long.MAX_VALUE) },
    private val limits: SyncLimits = SyncLimits(),
) {
    @Serializable
    private class Format(
        val format: Int,
    )

    /** What a device says of itself in its file. */
    @Serializable
    private class Described(
        val face: DeviceFace,
        /** Milliseconds since 1970. */
        val seen: Long,
        val cards: Int = 0,
        val applied: Applied,
    )

    /** What a snapshot holds. */
    @Serializable
    private class Contents(
        val applied: Applied,
    )

    private class Snapshot(
        val name: String,
        val applied: Applied,
    )

    // --- setting up

    /** What is in the storage already. Null when nothing is. */
    suspend fun look(): Found? {
        val all = storage.list(Names.ROOT)
        val collection = oldest(all) ?: return null
        val names = Names(collection)
        checkFormat(names)
        val described = described(names, all)
        val me = local.look { clock().device }
        return Found(
            collection,
            described.values.maxByOrNull { it.seen }?.cards,
            described.map { (id, it) -> it.device(id, me) }.sortedByDescending { it.seen },
        )
    }

    /** Two devices may both have found nothing and begun. Then the one whose id was made first stays. */
    private fun oldest(files: List<String>) = files.mapNotNull(Names::collection).minOrNull()

    /** How many cards there are on this device, or null when there is nothing worth asking about. */
    suspend fun cardsHere(): Int? = local.look { if (isEmpty()) null else size() }

    /**
     * Gets the collection ready to share, with what was [found] or as a new one; the next [pass] does the
     * rest. Gives the id under which it is shared from now on.
     */
    suspend fun start(
        found: Found?,
        joining: Joining = Joining.MERGE,
    ): String {
        if (cardsHere() != null) backUp()
        if (found == null || joining == Joining.REPLACE_SYNCED) {
            val id = newId().toString()
            local.sync {
                begin(id)
                putFact(FOUNDING, YES)
                // Not before the new one is there.
                found?.let { putFact(REPLACES, it.collection) }
                sendEverything()
            }
            return id
        }
        if (joining == Joining.TAKE_SYNCED) takeFrom(found) else join(found.collection)
        return found.collection
    }

    private suspend fun join(collection: String) =
        local.sync {
            begin(collection)
            sendEverything()
        }

    /** The cards here go only once those that take their place have all arrived. */
    private suspend fun takeFrom(found: Found) {
        val names = Names(found.collection)
        val snapshot = snapshots(names, emptyList()).maxByOrNull { it.name }
        val whole = snapshot?.let { storage.get(names.snapshotOf(it.name)) }
        val covered = if (whole == null) Applied() else snapshot.applied
        val batches =
            storage
                .list(names.changes)
                .mapNotNull { names.batch(it) }
                .filter { it !in covered }
                .mapNotNull { batch -> storage.get(names.batch(batch))?.let { batch to it } }
        val files = listOfNotNull(whole) + batches.map { it.second }
        local.sync {
            begin(found.collection)
            clear()
            files.forEach { file -> ChangeFile.read(file) { take(it) } }
            putApplied(batches.fold(covered) { applied, (batch) -> applied + batch })
        }
    }

    /** As a device nobody knows yet: this one may have been here before, and its numbers are used. */
    private suspend fun SyncStore.begin(collection: String) {
        turn(true)
        putDevice(newDevice())
        putCollectionId(collection)
    }

    private suspend fun SyncStore.sendEverything() {
        var waiting = mutableListOf<Change>()
        everything { some ->
            some.forEach {
                waiting += it
                if (waiting.size == limits.changesInBatch) {
                    hold(Pile.OUTGOING, ChangeFile.of(waiting))
                    waiting = mutableListOf()
                }
            }
        }
        if (waiting.isNotEmpty()) hold(Pile.OUTGOING, ChangeFile.of(waiting))
    }

    /** Leaves the synced copy to the other devices. The cards here stay. */
    suspend fun stop() {
        val (collection, device) = local.look { collectionId() to clock().device }
        local.sync { turn(false) }
        remove(collection, device)
    }

    /** Forgets a device that will not come back. If it does, it says so and is there again. */
    suspend fun remove(device: Long) = remove(local.look { collectionId() }, device)

    private suspend fun remove(
        collection: String,
        device: Long,
    ) {
        val names = Names(collection)
        storage
            .list(
                names.devices,
            ).filter { names.device(it)?.device == device }
            .forEach { storage.delete(it) }
    }

    suspend fun devices(): List<SyncDevice> {
        val (collection, me) = local.look { collectionId() to clock().device }
        val names = Names(collection)
        return described(names, storage.list(names.devices))
            .map { (id, it) -> it.device(id, me) }
            .sortedWith(compareByDescending<SyncDevice> { it.isThis }.thenByDescending { it.seen })
    }

    private fun Described.device(
        id: Long,
        me: Long,
    ) = SyncDevice(id, face, Instant.fromEpochMilliseconds(seen), id == me)

    // --- one pass

    /**
     * Sends what was changed here and fetches what was changed elsewhere. [collection] is the one that was
     * agreed on; a backup from before that, once restored, joins it again.
     *
     * @return whether everything there could be read.
     */
    suspend fun pass(collection: String): Boolean {
        val isJoined = local.look { isOn() && collectionId() == collection }
        if (!isJoined) {
            if (cardsHere() != null) backUp()
            join(collection)
        }
        val names = Names(collection)
        open(names)
        takeRipe()
        catchUp(names)
        send(names)
        val listed = fetchAll(names)
        describe(names)
        tidy(names, listed.batches)
        finishReplacing()
        return listed.isWhole
    }

    private suspend fun checkFormat(names: Names) {
        val format = storage.get(names.format) ?: throw SyncedCopyGone()
        if (json.decodeFromString<Format>(format.decodeToString()).format > ChangeFile.FORMAT) {
            throw NewerFormat()
        }
    }

    /** Makes the synced copy if that is this device's to do, and else sees that it is there. */
    private suspend fun open(names: Names) {
        if (local.look { fact(FOUNDING) } != YES) return checkFormat(names)
        storage.put(names.format, json.encodeToString(Format(ChangeFile.FORMAT)).encodeToByteArray())
        local.sync { putFact(FOUNDING, "") }
    }

    private suspend fun finishReplacing() {
        val old = local.look { fact(REPLACES) }?.takeIf { it.isNotEmpty() } ?: return
        // The format goes first: devices that still use it then know that it is gone.
        val names = Names(old)
        storage.delete(names.format)
        storage.list(names.folder).forEach { storage.delete(it) }
        local.sync { putFact(REPLACES, "") }
    }

    // --- sending

    private class Outgoing(
        val held: Held,
        val batch: Batch,
    )

    private suspend fun send(names: Names) {
        pack()
        while (true) {
            val next =
                local.look {
                    val me = clock().device
                    held(Pile.OUTGOING)?.let { Outgoing(it, Batch(me, applied().next(me))) }
                } ?: return
            val name = names.batch(next.batch)
            if (storage.put(name, next.held.content) || arrivedBefore(name, next.held.content)) {
                local.sync {
                    drop(next.held)
                    putApplied(applied() + next.batch)
                }
            } else {
                becomeAnotherDevice()
            }
        }
    }

    /** What is in a batch is settled here, before it is first sent, so every attempt sends the same. */
    private suspend fun pack() {
        while (true) {
            val isMore =
                local.sync {
                    val changes = mutableListOf<Change>()
                    while (changes.size < limits.changesInBatch) {
                        val some = takeUnsent(limits.changesInBatch - changes.size)
                        if (some.isEmpty()) break
                        changes += some
                    }
                    if (changes.isNotEmpty()) hold(Pile.OUTGOING, ChangeFile.of(changes))
                    changes.size >= limits.changesInBatch
                }
            if (!isMore) return
        }
    }

    /**
     * The name was taken: by this very batch, whose first attempt seemed to fail, or by another install
     * that shares this one's id.
     */
    private suspend fun arrivedBefore(
        name: String,
        content: ByteArray,
    ): Boolean {
        val there = storage.get(name) ?: throw StorageTrouble(Trouble.OFFLINE)
        if (there.contentEquals(content)) return true
        val isWhole =
            try {
                ChangeFile.read(there)
                true
            } catch (_: DamagedFile) {
                false
            }
        if (isWhole) return false
        // An upload that broke off, on a server that keeps the part it got.
        storage.delete(name)
        if (!storage.put(name, content)) throw StorageTrouble(Trouble.OFFLINE)
        return true
    }

    /** What the other install has sent is then read like that of any device. */
    private suspend fun becomeAnotherDevice() = local.sync { putDevice(newDevice()) }

    // --- fetching

    private suspend fun SyncStore.applied(): Applied =
        fact(APPLIED)?.let { json.decodeFromString<Applied>(it) } ?: Applied()

    private suspend fun SyncStore.putApplied(applied: Applied) =
        putFact(APPLIED, json.encodeToString(applied))

    /** Applies [changes], except those from too far in the future, which wait here until they are not. */
    private suspend fun SyncStore.take(changes: List<Change>) {
        val latest = Stamp.at(clock.now() + FUTURE, Long.MAX_VALUE)
        val (now, later) = changes.partition { it.stamp <= latest }
        Merger(this).apply(now)
        if (later.isNotEmpty()) hold(Pile.WAITING, ChangeFile.of(later))
    }

    private suspend fun takeRipe() {
        val latest = Stamp.at(clock.now() + FUTURE, Long.MAX_VALUE)
        var after = 0L
        while (true) {
            val held = local.look { held(Pile.WAITING, after) } ?: return
            after = held.number
            val changes = ChangeFile.read(held.content)
            if (changes.none { it.stamp <= latest }) continue
            local.sync {
                drop(held)
                take(changes)
            }
        }
    }

    /**
     * Merges a snapshot when it holds batches that are no longer there one by one, or so many that fetching
     * it is less work. A device that is new, or was away for long, begins with it.
     */
    private suspend fun catchUp(names: Names) {
        val done =
            local
                .look { fact(COVERED) }
                .orEmpty()
                .split('\n')
                .toSet()
        val open = snapshots(names, done).sortedByDescending { it.name }
        if (open.isEmpty()) return
        val listed = storage.list(names.changes).mapNotNull { names.batch(it) }.toSet()
        open.forEach { snapshot ->
            val (applied, me) = local.look { applied() to clock().device }
            val missing = snapshot.applied - applied
            // Another install has gone on under this id. Sending under it would go unnoticed.
            if (missing.any { it.device == me }) becomeAnotherDevice()
            if (missing.isEmpty()) return@forEach
            if (missing.size <= limits.batchesToCatchUp && listed.containsAll(missing)) return@forEach
            val content = storage.get(names.snapshotOf(snapshot.name)) ?: return@forEach
            if (cardsHere() != null) backUp()
            local.sync {
                ChangeFile.read(content) { take(it) }
                putApplied(applied() + snapshot.applied)
            }
        }
        local.sync {
            val applied = applied()
            val covered = open.filter { (it.applied - applied).isEmpty() }.map { it.name }
            putFact(COVERED, (done + covered).filter { it.isNotEmpty() }.joinToString("\n"))
        }
    }

    /** The whole ones, apart from those in [except]. */
    private suspend fun snapshots(
        names: Names,
        except: Collection<String>,
    ): List<Snapshot> =
        storage
            .list(names.snapshots)
            .filter { it.endsWith(Names.PLAIN) && it !in except }
            .mapNotNull { name -> read<Contents>(name)?.let { Snapshot(name, it.applied) } }

    /** Null when it is not there, or cut short: the next pass may see it whole. */
    private suspend inline fun <reified T> read(name: String): T? =
        storage.get(name)?.let {
            try {
                json.decodeFromString<T>(it.decodeToString())
            } catch (_: IllegalArgumentException) {
                null
            }
        }

    private class Listed(
        val batches: List<Batch>,
        val isWhole: Boolean,
    )

    private suspend fun fetchAll(names: Names): Listed {
        val listed = storage.list(names.changes).mapNotNull { names.batch(it) }
        val (applied, me) = local.look { applied() to clock().device }
        val new = listed.filter { it !in applied }
        // All of this device's own have been sent and noted by now.
        if (new.any { it.device == me }) becomeAnotherDevice()
        var isWhole = true
        new.sortedBy { it.number }.forEach { batch ->
            // Gone since it was listed: then a snapshot holds it, and the next pass finds that.
            val content = storage.get(names.batch(batch)) ?: return@forEach
            try {
                local.sync {
                    ChangeFile.read(content) { take(it) }
                    putApplied(applied() + batch)
                }
            } catch (_: DamagedFile) {
                isWhole = false
            }
        }
        return Listed(listed, isWhole)
    }

    // --- telling the others, and tidying up

    @Serializable
    private class Edition(
        val device: Long,
        val number: Int,
        val at: Long,
        val face: DeviceFace,
        val cards: Int = -1,
    )

    private suspend fun describe(names: Names) {
        val now = clock.now()
        val face = face()
        val (applied, me, cards) = local.look { Triple(applied(), clock().device, size()) }
        val last =
            local
                .look { fact(EDITION) }
                ?.let { json.decodeFromString<Edition>(it) }
                ?.takeIf { it.device == me }
        val since = last?.let { now - Instant.fromEpochMilliseconds(it.at) }
        val isCurrent =
            since != null &&
                last.face == face &&
                // Whoever joins is told how many there are before choosing what becomes of them.
                last.cards == cards &&
                since.absoluteValue < limits.describeEvery
        if (isCurrent) return
        val seen = now.toEpochMilliseconds()
        val content = json.encodeToString(Described(face, seen, cards, applied)).encodeToByteArray()
        var number = (last?.number ?: 0) + 1
        // A number is taken when an attempt arrived that seemed to fail.
        while (!storage.put(names.device(me, number), content)) number++
        // This happens often, so nothing is listed for it. The older ones go before the number is noted:
        // whatever stops this, the next time starts from the same number and meets all that were left.
        for (old in (last?.number ?: 1)..<number) storage.delete(names.device(me, old))
        local.sync { putFact(EDITION, json.encodeToString(Edition(me, number, seen, face, cards))) }
    }

    private suspend fun described(
        names: Names,
        files: List<String>,
    ): Map<Long, Described> =
        files
            .mapNotNull { name -> names.device(name)?.let { it to name } }
            .groupBy { (edition) -> edition.device }
            .mapNotNull { (device, editions) ->
                val newest = editions.maxBy { (edition) -> edition.number }.second
                read<Described>(newest)?.let { device to it }
            }.toMap()

    /**
     * Writes a snapshot when many batches are in none, and removes batches that are in one and that every
     * device has. Whoever still misses a removed batch finds it in the snapshot, so nothing depends on the
     * list of devices being right.
     */
    private suspend fun tidy(
        names: Names,
        batches: List<Batch>,
    ) {
        if (batches.size < limits.batchesWithoutSnapshot) return
        val last = local.look { fact(TIDIED) }?.toLongOrNull()?.let(Instant::fromEpochMilliseconds)
        if (last != null && (clock.now() - last).absoluteValue < limits.tidyEvery) return
        val snapshots = snapshots(names, emptyList())
        if (batches.count { batch -> snapshots.none { batch in it.applied } } >=
            limits.batchesWithoutSnapshot
        ) {
            writeSnapshot(names)
        } else {
            val since = (clock.now() - limits.absent).toEpochMilliseconds()
            val devices = described(names, storage.list(names.devices)).values.filter { it.seen >= since }
            val applied = devices.map { it.applied } + local.look { applied() }
            batches
                .filter { batch -> snapshots.any { batch in it.applied } && applied.all { batch in it } }
                .forEach { storage.delete(names.batch(it)) }
            removeSnapshots(names, snapshots.sortedByDescending { it.name })
        }
        local.sync { putFact(TIDIED, clock.now().toEpochMilliseconds().toString()) }
    }

    private suspend fun writeSnapshot(names: Names) {
        var applied = Applied()
        var stamp = Stamp(0, 0)
        val content =
            local.look {
                applied = applied()
                stamp = clock()
                ChangeFile.write { add ->
                    everything { add(it) }
                    var waiting = held(Pile.WAITING)
                    while (waiting != null) {
                        add(ChangeFile.read(waiting.content))
                        waiting = held(Pile.WAITING, waiting.number)
                    }
                }
            }
        val name = names.snapshot(Stamp.at(clock.now(), 0).time, stamp.device)
        storage.put(name, content)
        // Batches will be removed on the strength of it, so it is looked at once more.
        if (storage.get(name)?.contentEquals(content) != true) return
        storage.put(names.contents(name), json.encodeToString(Contents(applied)).encodeToByteArray())
    }

    /** Keeps the newest, and every other that holds a batch no newer one does. */
    private suspend fun removeSnapshots(
        names: Names,
        newestFirst: List<Snapshot>,
    ) {
        val kept = mutableListOf<Snapshot>()
        newestFirst.forEach { snapshot ->
            if (kept.any { (snapshot.applied - it.applied).isEmpty() }) {
                // What says that it is whole goes first.
                storage.delete(snapshot.name)
                storage.delete(names.snapshotOf(snapshot.name))
            } else {
                kept += snapshot
            }
        }
    }

    private companion object {
        const val YES = "yes"

        // Facts. Their names are in people's files.
        const val APPLIED = "applied"
        const val FOUNDING = "founding"
        const val REPLACES = "replaces"
        const val COVERED = "covered"
        const val EDITION = "edition"
        const val TIDIED = "tidied"

        /** Changes from further ahead than this wait: some device's clock is wrong. */
        val FUTURE = 1.days
    }
}

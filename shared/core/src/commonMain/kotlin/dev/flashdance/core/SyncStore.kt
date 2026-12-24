package dev.flashdance.core

/** A collection, and what sync keeps beside it on this device, in one transaction. */
interface SyncStore : CollectionStore {
    /** Names the collection; every device that shares it has the same. */
    suspend fun collectionId(): String

    suspend fun putCollectionId(id: String)

    /** Every device needs its own, or two would give one stamp to different changes. */
    suspend fun putDevice(device: Long)

    /** While it is on, the store remembers which rows were changed here and not yet taken. */
    suspend fun isOn(): Boolean

    /** Forgets all that sync kept, and begins to remember changes, or stops. */
    suspend fun turn(on: Boolean)

    /** Something was changed here, or is packed, that has not been sent. */
    suspend fun isBehind(): Boolean

    /** Up to [most] rows changed here, as they are now. They then no longer count as untaken. */
    suspend fun takeUnsent(most: Int): List<Change>

    /** All rows, some at a time, and in the same order wherever the rows are the same. */
    suspend fun everything(each: suspend (List<Change>) -> Unit)

    /**
     * The pictures and sounds of all notes that are there, each file once, and of those that were deleted
     * [deletedSince] or later, which may yet come back.
     */
    suspend fun media(deletedSince: Stamp? = null): List<Media>

    /** How many cards a person would see. */
    suspend fun size(): Int

    /** There is not even a deck. */
    suspend fun isEmpty(): Boolean

    /** Removes every row that syncs. */
    suspend fun clear()

    /** Something sync has to remember, by a name of its own. */
    suspend fun fact(name: String): String?

    suspend fun putFact(
        name: String,
        value: String,
    )

    /** The first in [pile] after the one numbered [after]. */
    suspend fun held(
        pile: Pile,
        after: Long = 0,
    ): Held?

    suspend fun hold(
        pile: Pile,
        content: ByteArray,
    )

    suspend fun drop(held: Held)
}

enum class Pile {
    /** Batches whose content is settled and that may or may not have arrived. */
    OUTGOING,

    /** Changes from too far in the future to be applied yet. */
    WAITING,
}

class Held(
    val number: Long,
    val content: ByteArray,
)

/** Something that holds a collection which can be synced. */
interface SyncedStorage {
    /** Runs [block] as one transaction. When it throws, nothing it did is kept. */
    suspend fun <T> sync(block: suspend SyncStore.() -> T): T

    /** Looks at one moment of the collection, which others may go on changing. [block] changes nothing. */
    suspend fun <T> look(block: suspend SyncStore.() -> T): T
}

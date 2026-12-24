package dev.flashdance.spike.sync

/** A hybrid logical clock reading. Devices may disagree about the time; stamps still order one way. */
data class Stamp(
    val ms: Long,
    val counter: Int,
    val device: Int,
) : Comparable<Stamp> {
    override fun compareTo(other: Stamp) =
        compareValuesBy(this, other, Stamp::ms, Stamp::counter, Stamp::device)
}

/** Which of the rules are on. Every one off is a design that was considered and loses something. */
data class Rules(
    /** A card's schedule is that of its latest live review, not a separately merged value. */
    val scheduleFromLog: Boolean = true,
    /** A card is identified by its note and place, not by an id made where it was first seen. */
    val cardIsNoteAndPlace: Boolean = true,
    /** A batch's content is fixed on disk before it is uploaded, so a retry sends the same thing. */
    val outbox: Boolean = true,
    /** What was applied is remembered per batch; not as "everything up to the newest seen". */
    val rememberEachBatch: Boolean = true,
    /** Restoring a backup makes the device a new one. */
    val newIdAfterRestore: Boolean = true,
    /** Applying a batch keeps the later stamp; off means the last to arrive wins. */
    val laterStampWins: Boolean = true,
)

/** One stamped change, the unit a batch carries. */
sealed interface Change {
    val stamp: Stamp

    data class Deck(
        val id: String,
        val parent: String?,
        val deleted: Boolean,
        override val stamp: Stamp,
    ) : Change

    data class Note(
        val id: String,
        val deck: String,
        val text: Int,
        val gaps: Int,
        val deleted: Boolean,
        override val stamp: Stamp,
    ) : Change

    data class Flags(
        val card: String,
        val suspended: Boolean,
        override val stamp: Stamp,
    ) : Change

    /** Only merged on its own when [Rules.scheduleFromLog] is off. */
    data class Schedule(
        val card: String,
        val interval: Int,
        override val stamp: Stamp,
    ) : Change

    data class Review(
        val id: String,
        val card: String,
        val at: Stamp,
        val intervalAfter: Int,
        val undone: Boolean,
        override val stamp: Stamp,
    ) : Change
}

/** A collection: the merge of a set of changes. */
class Collection(
    private val rules: Rules,
) {
    val decks = HashMap<String, Change.Deck>()
    val notes = HashMap<String, Change.Note>()
    val flags = HashMap<String, Change.Flags>()
    val schedules = HashMap<String, Change.Schedule>()
    val reviews = HashMap<String, Change.Review>()

    fun apply(change: Change) {
        when (change) {
            is Change.Deck -> decks.merge(change.id, change)
            is Change.Note -> notes.merge(change.id, change)
            is Change.Flags -> flags.merge(change.card, change)
            is Change.Schedule -> schedules.merge(change.card, change)
            is Change.Review -> reviews.merge(change.id, change)
        }
    }

    private fun <T : Change> HashMap<String, T>.merge(
        key: String,
        change: T,
    ) {
        val present = this[key]
        if (present == null || !rules.laterStampWins || change.stamp > present.stamp) this[key] = change
    }

    fun changes(): List<Change> =
        decks.values + notes.values + flags.values + schedules.values + reviews.values

    fun interval(card: String): Int =
        if (rules.scheduleFromLog) {
            reviews.values
                .filter { it.card == card && !it.undone }
                .maxByOrNull { it.at }
                ?.intervalAfter ?: 0
        } else {
            schedules[card]?.interval ?: 0
        }

    /** A deck that holds live notes is live, whatever was deleted elsewhere; its parent likewise. */
    fun liveDecks(): Set<String> {
        val used =
            notes.values
                .filter { !it.deleted }
                .map { it.deck }
                .toSet()
        val live =
            decks.values
                .filter { !it.deleted || it.id in used }
                .map { it.id }
                .toMutableSet()
        live.toList().forEach { id -> parentOf(id)?.let(live::add) }
        return live
    }

    /** Decks nest one level: a parent that is itself inside another deck does not count as one. */
    fun parentOf(deck: String): String? =
        decks[deck]?.parent?.takeIf {
            it != deck &&
                decks[it]?.parent == null
        }

    /** What the person sees. Two devices agree when these are equal. */
    fun view(): Map<String, Any?> =
        buildMap {
            liveDecks().forEach { put("deck $it", parentOf(it)) }
            notes.values.filter { !it.deleted }.forEach {
                put(
                    "note ${it.id}",
                    listOf(it.deck, it.text, it.gaps),
                )
            }
            flags.values.forEach { put("flags ${it.card}", it.suspended) }
            (reviews.values.map { it.card } + schedules.keys).toSet().forEach {
                put(
                    "interval $it",
                    interval(it),
                )
            }
            reviews.values.filter { !it.undone }.forEach { put("review ${it.id}", it.intervalAfter) }
        }

    fun copy() = Collection(rules).also { other -> changes().forEach(other::apply) }
}

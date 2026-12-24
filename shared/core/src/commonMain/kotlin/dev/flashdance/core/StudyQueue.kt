package dev.flashdance.core

import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Instant

/** What a queue needs to know about a card. */
data class QueuedCard(
    val id: CardId,
    val deck: DeckId,
    /** For a learning card, when it comes back. */
    val dueAt: Instant? = null,
)

/** What a study session shows next. */
sealed interface Turn {
    data class Show(
        val card: CardId,
    ) : Turn

    /** Only learning cards are left, and none may be shown before [until]. */
    data class Wait(
        val until: Instant,
    ) : Turn

    data object Done : Turn
}

/**
 * What is left of a study session: learning cards when they are due, then reviews, then new cards. It
 * is a value that can be made again from the collection at any moment.
 */
data class StudyQueue(
    /** By time due. */
    val learning: List<QueuedCard>,
    /** Longest overdue first. */
    val reviews: List<QueuedCard>,
    val new: List<QueuedCard>,
    /** Cards that have left the queue by being answered in this session. */
    val done: Int = 0,
    /** Comes next whatever else is due: the card on screen, or the one an undo brought back. */
    val pinned: CardId? = null,
) {
    val counts: DeckCounts get() = DeckCounts(new.size, learning.size, reviews.size)

    val left: Int get() = counts.total

    /** Out of a hundred. */
    val progress: Int
        get() = if (done + left == 0) FULL else (done.toDouble() / (done + left) * FULL).roundToInt()

    operator fun contains(card: CardId): Boolean = all().any { it.id == card }

    private fun all() = learning + reviews + new

    fun next(
        now: Instant,
        learnAhead: Duration,
    ): Turn {
        if (pinned != null && pinned in this) return Turn.Show(pinned)
        val soonest = learning.firstOrNull()
        val due = soonest?.dueAt
        return when {
            soonest != null && (due == null || due <= now) -> Turn.Show(soonest.id)
            reviews.isNotEmpty() -> Turn.Show(reviews.first().id)
            new.isNotEmpty() -> Turn.Show(new.first().id)
            soonest == null || due == null -> Turn.Done
            due <= now + learnAhead -> Turn.Show(soonest.id)
            else -> Turn.Wait(due - learnAhead)
        }
    }

    /** After an answer that led to [after]: a learning card comes back at its time, if that is today. */
    fun answered(
        card: CardId,
        after: CardState,
        dayEnds: Instant,
    ): StudyQueue {
        val entry = all().find { it.id == card } ?: return this
        val rest = without(card)
        val dueAt = after.dueAt
        return if (after.phase == CardPhase.LEARNING && dueAt != null && dueAt < dayEnds) {
            rest.copy(learning = (rest.learning + entry.copy(dueAt = dueAt)).sortedWith(LEARNING_ORDER))
        } else {
            rest.copy(done = done + 1)
        }
    }

    /** Without a card that was suspended or deleted. */
    fun without(card: CardId): StudyQueue =
        copy(
            learning = learning.filter { it.id != card },
            reviews = reviews.filter { it.id != card },
            new = new.filter { it.id != card },
            pinned = pinned.takeIf { it != card },
        )

    companion object {
        private const val FULL = 100
        private val LEARNING_ORDER = compareBy<QueuedCard> { it.dueAt }.thenBy { it.id }

        /** [reviews] and [new] come in the order they are to be studied, longer than today allows. */
        fun of(
            learning: List<QueuedCard>,
            reviews: List<QueuedCard>,
            new: List<QueuedCard>,
            limits: DailyLimits,
        ) = StudyQueue(
            learning.sortedWith(LEARNING_ORDER),
            limits.allowed(reviews, new = false) { it.deck },
            limits.allowed(new, new = true) { it.deck },
        )
    }
}

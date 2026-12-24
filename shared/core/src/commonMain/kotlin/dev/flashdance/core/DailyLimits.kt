package dev.flashdance.core

/** How many cards of each kind there are, or are left, in one deck. */
data class DeckCounts(
    val new: Int = 0,
    val learning: Int = 0,
    val review: Int = 0,
) {
    val total: Int get() = new + learning + review

    operator fun plus(other: DeckCounts) =
        DeckCounts(new + other.new, learning + other.learning, review + other.review)
}

/**
 * How many new cards and reviews today still allows. Each deck has its own allowance: its own option,
 * else its parent's, else the collection's. A top-level deck that sets a limit also caps the total of
 * the decks inside it. Learning cards are never held back.
 */
class DailyLimits(
    private val tree: DeckTree,
    private val settings: StudySettings,
    /** Answers given today, by the deck the card is in now and what the card was before. */
    private val answered: Map<DeckId, DeckCounts>,
) {
    /** What is still allowed for the cards in [deck] itself. Never negative. */
    fun left(deck: DeckId): DeckCounts {
        val own = tree[deck]?.options ?: DeckOptions()
        val parent = tree.parentOf(deck)?.let { tree[it]?.options } ?: DeckOptions()
        val done = answered[deck] ?: DeckCounts()
        return DeckCounts(
            new = remaining(own.newPerDay ?: parent.newPerDay ?: settings.newPerDay, done.new),
            review =
                remaining(
                    own.reviewsPerDay ?: parent.reviewsPerDay ?: settings.reviewsPerDay,
                    done.review,
                ),
        )
    }

    /** What the top-level deck [deck] still allows for itself and the decks inside it together. */
    private fun familyLeft(deck: DeckId): DeckCounts {
        val options = tree[deck]?.options ?: DeckOptions()
        val done = tree.family(deck).fold(DeckCounts()) { sum, id -> sum + (answered[id] ?: DeckCounts()) }
        return DeckCounts(
            new = options.newPerDay?.let { remaining(it, done.new) } ?: Int.MAX_VALUE,
            review = options.reviewsPerDay?.let { remaining(it, done.review) } ?: Int.MAX_VALUE,
        )
    }

    private fun remaining(
        limit: Int,
        done: Int,
    ) = maxOf(0, limit - done)

    /**
     * What each deck of the list shows, from the cards [waiting] in each: its own and those inside it,
     * as many as would come if it were studied now.
     */
    fun counts(waiting: Map<DeckId, DeckCounts>): Map<DeckId, DeckCounts> =
        tree.ordered.associate { deck ->
            val top = tree.parentOf(deck.id) ?: deck.id
            val sum =
                tree.family(deck.id).fold(DeckCounts()) { sum, id ->
                    val here = waiting[id] ?: DeckCounts()
                    val left = left(id)
                    sum +
                        DeckCounts(
                            minOf(here.new, left.new),
                            here.learning,
                            minOf(here.review, left.review),
                        )
                }
            val cap = familyLeft(top)
            deck.id to DeckCounts(minOf(sum.new, cap.new), sum.learning, minOf(sum.review, cap.review))
        }

    /** What "Study all" would bring. */
    fun total(waiting: Map<DeckId, DeckCounts>): DeckCounts {
        val counts = counts(waiting)
        return tree.ordered
            .filter { tree.parentOf(it.id) == null }
            .fold(DeckCounts()) { sum, deck -> sum + counts.getValue(deck.id) }
    }

    /** The first of [cards] that today still allows, in their order. All are new, or all are reviews. */
    fun <T> allowed(
        cards: List<T>,
        new: Boolean,
        deckOf: (T) -> DeckId,
    ): List<T> {
        fun DeckCounts.kind() = if (new) this.new else review
        val decks = HashMap<DeckId, Int>()
        val families = HashMap<DeckId, Int>()
        return cards.filter { card ->
            val deck = deckOf(card)
            val top = tree.parentOf(deck) ?: deck
            val here = decks.getOrPut(deck) { left(deck).kind() }
            val family = families.getOrPut(top) { familyLeft(top).kind() }
            (here > 0 && family > 0).also {
                if (it) {
                    decks[deck] = here - 1
                    families[top] = family - 1
                }
            }
        }
    }
}

package dev.flashdance.core

/**
 * The live decks, one level deep, in the order they are listed. Two rules keep merged collections
 * whole: a deck that still holds cards is live although another device deleted it, and a parent that
 * is itself inside a deck does not count as one, so no loop can form.
 */
class DeckTree(
    rows: Collection<Deck>,
    /** Decks that hold live cards. */
    inUse: Set<DeckId>,
) {
    private val byId = rows.associateBy { it.id }
    private val live: Set<DeckId> =
        buildSet {
            rows.filter { !it.deleted || it.id in inUse }.forEach { add(it.id) }
            toList().forEach { id -> parentIn(byId, id)?.let(::add) }
        }

    /** Each top-level deck followed by those inside it. */
    val ordered: List<Deck>

    private val children: Map<DeckId, List<Deck>>

    init {
        val order = compareBy<Deck> { it.position }.thenBy { it.id.value }
        val decks = live.map(byId::getValue).sortedWith(order)
        children = decks.filter { parentOf(it.id) != null }.groupBy { parentOf(it.id)!! }
        ordered =
            decks.filter { parentOf(it.id) == null }.flatMap { listOf(it) + children[it.id].orEmpty() }
    }

    operator fun get(id: DeckId): Deck? = byId[id]?.takeIf { it.id in live }

    /** The deck this one is shown inside, if any. */
    fun parentOf(id: DeckId): DeckId? = parentIn(byId, id)

    fun childrenOf(id: DeckId): List<Deck> = children[id].orEmpty()

    /** The deck and those inside it. */
    fun family(id: DeckId): List<DeckId> = listOf(id) + childrenOf(id).map { it.id }

    /** The decks a study session covers. */
    fun covered(scope: StudyScope): List<DeckId> =
        when (scope) {
            StudyScope.All -> ordered.map { it.id }
            is StudyScope.One -> if (get(scope.deck) == null) emptyList() else family(scope.deck)
        }

    private companion object {
        fun parentIn(
            decks: Map<DeckId, Deck>,
            id: DeckId,
        ): DeckId? =
            decks[id]?.parent?.takeIf { parent ->
                parent != id && decks[parent].let { it != null && it.parent == null }
            }
    }
}

/** What "Study" was pressed on. */
sealed interface StudyScope {
    data object All : StudyScope

    data class One(
        val deck: DeckId,
    ) : StudyScope
}

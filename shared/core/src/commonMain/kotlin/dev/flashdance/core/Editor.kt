package dev.flashdance.core

import kotlin.uuid.Uuid

/** Carries out commands: every rule about what a change touches is here. */
class Editor(
    private val clock: Clock,
    private val newId: () -> Uuid = Uuid::generateV7,
    private val scheduler: (StudySettings) -> Scheduler = { Sm2(it) },
) {
    /**
     * Runs [command] inside a transaction of [store].
     *
     * @throws Refused when it cannot be done; the transaction must then be dropped.
     */
    suspend fun run(
        store: CollectionStore,
        command: Command,
    ): Done {
        if (command is Command.Several) return several(store, command.commands)
        if (command is Command.Import) return several(store, command.commands)
        val stamp = store.clock().next(clock.now())
        store.putClock(stamp)
        return Change(store, stamp).run(command)
    }

    private suspend fun several(
        store: CollectionStore,
        commands: List<Command>,
    ): Done {
        val done = commands.map { run(store, it) }
        val undo = done.mapNotNull { it.undo }.reversed()
        return Done(
            undo = if (undo.isEmpty()) null else Command.Several(undo),
            cards = done.flatMap { it.cards }.distinct(),
        )
    }

    /** One command, all of whose rows carry one stamp. */
    private inner class Change(
        private val store: CollectionStore,
        private val stamp: Stamp,
    ) {
        private val rows = Rows(store)

        suspend fun run(command: Command): Done =
            when (command) {
                is Command.Answer -> answer(command)
                is Command.AddNote -> addNote(command.content)
                is Command.EditNote -> editNote(command)
                is Command.MoveNotes -> moveNotes(command)
                is Command.SetTags -> setTags(command)
                is Command.AddTag -> addTag(command)
                is Command.DeleteCards -> deleteCards(command.cards)
                is Command.SetSuspended -> setSuspended(command)
                is Command.SetSchedules -> setSchedules(command.schedules)
                is Command.CreateDeck -> createDeck(command)
                is Command.RenameDeck -> renameDeck(command)
                is Command.MoveDeck -> moveDeck(command)
                is Command.SetDeckOptions -> setDeckOptions(command)
                is Command.DeleteDeck -> deleteDeck(command.deck)
                is Command.ChangeSettings -> changeSettings(command.settings)
                is Command.SetUndone -> setUndone(command)
                is Command.SetNotesDeleted -> setNotesDeleted(command)
                is Command.SetCardsRemoved -> setCardsRemoved(command)
                is Command.SetDecksDeleted -> setDecksDeleted(command)
                is Command.PutSettings -> putSettings(command.rows)
                is Command.Several, is Command.Import -> error("run by Editor itself")
            }

        // --- studying

        private suspend fun answer(command: Command.Answer): Done {
            val card = liveCard(command.card)
            val settings = settings()
            val at = settings.days.moment(clock)
            val after = scheduler(settings).next(card.state, command.grade, at, card.id.seed)
            val review = review(card, command.grade, after, command.tookMs, at)
            rows.put(review)
            return Done(Command.SetUndone(listOf(review.id), true), listOf(card.id), review)
        }

        private suspend fun setSchedules(schedules: Map<CardId, CardState>): Done {
            val at = settings().days.moment(clock)
            val reviews =
                schedules.map { (id, state) -> review(liveCard(id), null, state, 0, at) }
            reviews.forEach { rows.put(it) }
            return Done(
                Command.SetUndone(reviews.map { it.id }, true).takeIf { reviews.isNotEmpty() },
                schedules.keys.toList(),
            )
        }

        private fun review(
            card: Card,
            grade: Grade?,
            after: CardState,
            tookMs: Int,
            at: StudyMoment,
        ) = Review(
            id = ReviewId(newId()),
            card = card.id,
            grade = grade,
            phaseBefore = card.state.phase,
            intervalBefore = card.state.intervalDays,
            after = after,
            tookMs = maxOf(0, tookMs),
            day = at.day,
            undone = false,
            answered = stamp,
            changed = stamp,
        )

        private suspend fun setUndone(command: Command.SetUndone): Done {
            val changed =
                command.reviews.mapNotNull { store.review(it) }.filter { it.undone != command.undone }
            if (command.reviews.isNotEmpty() && changed.isEmpty()) throw Refused(Refusal.GONE)
            changed.forEach { rows.put(it.copy(undone = command.undone, changed = stamp)) }
            return Done(
                Command.SetUndone(changed.map { it.id }, !command.undone),
                changed.map { it.card },
            )
        }

        private suspend fun setSuspended(command: Command.SetSuspended): Done {
            store.expect(command.cards.map { it.note })
            val changed =
                command.cards.map { liveCard(it) }.filter { it.suspended != command.suspended }
            changed.forEach { store.putCard(it.copy(suspended = command.suspended, flagsChanged = stamp)) }
            val ids = changed.map { it.id }
            return Done(Command.SetSuspended(ids, !command.suspended).takeIf { ids.isNotEmpty() }, ids)
        }

        // --- notes

        private suspend fun addNote(content: NoteContent): Done {
            val note = Note(NoteId(newId()), complete(content), deleted = false, changed = stamp)
            liveDeck(content.deck)
            rows.put(note)
            return Done(Command.SetNotesDeleted(listOf(note.id), true), rows.liveCards(note.id))
        }

        private suspend fun editNote(command: Command.EditNote): Done {
            val old = liveNote(command.note)
            val content = complete(command.content)
            if (content.deck != old.content.deck) liveDeck(content.deck)
            if (content == old.content) return Done(null, rows.liveCards(old.id))
            rows.put(old.copy(content = content, changed = stamp))
            // A note whose only remaining place was deleted by hand gets that card back.
            val returned =
                if (rows.liveCards(old.id).isEmpty()) {
                    store.cardsOf(old.id).filter { it.removed && it.id.ord in content.places }
                } else {
                    emptyList()
                }
            returned.forEach { rows.put(it.copy(removed = false, flagsChanged = stamp), old.id) }
            val undo = Command.EditNote(old.id, old.content)
            return Done(
                if (returned.isEmpty()) {
                    undo
                } else {
                    Command.Several(listOf(undo, Command.SetCardsRemoved(returned.map { it.id }, true)))
                },
                rows.liveCards(old.id),
            )
        }

        private suspend fun moveNotes(command: Command.MoveNotes): Done {
            liveDeck(command.deck)
            store.expect(command.notes)
            val moved = command.notes.map { liveNote(it) }.filter { it.content.deck != command.deck }
            moved.forEach {
                rows.put(it.copy(content = it.content.copy(deck = command.deck), changed = stamp))
            }
            val back =
                moved
                    .groupBy { it.content.deck }
                    .map { (deck, notes) -> Command.MoveNotes(notes.map { it.id }, deck) }
            return Done(
                Command.Several(back).takeIf { back.isNotEmpty() },
                moved.flatMap { rows.liveCards(it.id) },
            )
        }

        private suspend fun setTags(command: Command.SetTags): Done {
            store.expect(command.tags.keys.toList())
            val changed =
                command.tags
                    .map { (id, tags) -> liveNote(id) to Tags.normalise(tags) }
                    .filter { (note, tags) -> note.content.tags != tags }
            changed.forEach { (note, tags) ->
                rows.put(note.copy(content = note.content.copy(tags = tags), changed = stamp))
            }
            return Done(
                Command
                    .SetTags(changed.associate { (note) -> note.id to note.content.tags })
                    .takeIf { changed.isNotEmpty() },
                changed.flatMap { (note) -> rows.liveCards(note.id) },
            )
        }

        private suspend fun addTag(command: Command.AddTag): Done {
            if (Tags.split(command.tag).isEmpty()) throw Refused(Refusal.INCOMPLETE)
            store.expect(command.notes)
            val tags = command.notes.associateWith { Tags.add(liveNote(it).content.tags, command.tag) }
            return setTags(Command.SetTags(tags))
        }

        private suspend fun deleteCards(cards: List<CardId>): Done {
            val notes = mutableListOf<NoteId>()
            val removed = mutableListOf<CardId>()
            store.expect(cards.map { it.note })
            cards.distinct().groupBy { it.note }.forEach { (note, ids) ->
                val live = rows.liveCards(note)
                if (!live.containsAll(ids)) throw Refused(Refusal.GONE)
                if (live.size == ids.size) notes += note else removed += ids
            }
            notes.forEach { rows.put(liveNote(it).copy(deleted = true, changed = stamp)) }
            setRemoved(removed, true)
            val undo =
                listOfNotNull(
                    Command.SetNotesDeleted(notes, false).takeIf { notes.isNotEmpty() },
                    Command.SetCardsRemoved(removed, false).takeIf { removed.isNotEmpty() },
                )
            return Done(Command.Several(undo).takeIf { undo.isNotEmpty() }, cards.distinct())
        }

        private suspend fun setNotesDeleted(command: Command.SetNotesDeleted): Done {
            store.expect(command.notes)
            val changed =
                command.notes.mapNotNull { id ->
                    val note = store.note(id)?.takeIf { it.deleted != command.deleted }
                    note?.let { rows.put(it.copy(deleted = command.deleted, changed = stamp)) }
                    note?.id
                }
            if (command.notes.isNotEmpty() && changed.isEmpty()) throw Refused(Refusal.GONE)
            return Done(Command.SetNotesDeleted(changed, !command.deleted))
        }

        private suspend fun setCardsRemoved(command: Command.SetCardsRemoved): Done {
            store.expect(command.cards.map { it.note })
            setRemoved(command.cards, command.removed)
            return Done(Command.SetCardsRemoved(command.cards, !command.removed), command.cards)
        }

        private suspend fun setRemoved(
            cards: List<CardId>,
            removed: Boolean,
        ) = cards.forEach { id ->
            val card = store.cardsOf(id.note).find { it.id == id } ?: throw Refused(Refusal.GONE)
            rows.put(card.copy(removed = removed, flagsChanged = stamp), id.note)
        }

        private fun complete(content: NoteContent): NoteContent =
            content.tidied().also { if (!it.isComplete) throw Refused(Refusal.INCOMPLETE) }

        private suspend fun liveNote(id: NoteId): Note =
            store.note(id)?.takeIf { !it.deleted } ?: throw Refused(Refusal.GONE)

        private suspend fun liveCard(id: CardId): Card =
            store.cardsOf(id.note).find { it.id == id && it.live } ?: throw Refused(Refusal.GONE)

        // --- decks

        private suspend fun createDeck(command: Command.CreateDeck): Done {
            val decks = store.decks()
            command.parent?.let { topLevel(decks, it) }
            val deck =
                Deck(
                    id = command.id ?: DeckId(newId()),
                    parent = command.parent,
                    name = named(command.name),
                    position = (decks.maxOfOrNull { it.position } ?: -1) + 1,
                    options = DeckOptions(),
                    deleted = false,
                    changed = stamp,
                )
            store.putDeck(deck)
            return Done(Command.SetDecksDeleted(listOf(deck.id), true), deck = deck.id)
        }

        private suspend fun renameDeck(command: Command.RenameDeck): Done {
            val deck = liveDeck(command.deck)
            return change(deck, deck.copy(name = named(command.name)), command.copy(name = deck.name))
        }

        private suspend fun moveDeck(command: Command.MoveDeck): Done {
            val deck = liveDeck(command.deck)
            val decks = store.decks()
            command.parent?.let { parent ->
                topLevel(decks, parent)
                val holdsDecks = decks.any { it.parent == deck.id && !it.deleted }
                if (parent == deck.id || holdsDecks) throw Refused(Refusal.TOO_DEEP)
            }
            return change(deck, deck.copy(parent = command.parent), command.copy(parent = deck.parent))
        }

        private suspend fun setDeckOptions(command: Command.SetDeckOptions): Done {
            val limits = listOfNotNull(command.options.newPerDay, command.options.reviewsPerDay)
            if (limits.any { it !in StudySettings.LIMITS }) throw Refused(Refusal.OUT_OF_RANGE)
            val deck = liveDeck(command.deck)
            return change(deck, deck.copy(options = command.options), command.copy(options = deck.options))
        }

        /** What stays the same is not written, or it would win over another device's real change. */
        private suspend fun change(
            old: Deck,
            new: Deck,
            undo: Command,
        ): Done {
            if (new == old) return Done(null)
            store.putDeck(new.copy(changed = stamp))
            return Done(undo)
        }

        private suspend fun deleteDeck(id: DeckId): Done {
            liveDeck(id)
            val family = store.decks().filter { it.id == id || it.parent == id }
            val notes = family.flatMap { store.notesIn(it.id) }
            store.expect(notes)
            val cards = notes.flatMap { rows.liveCards(it) }
            notes.forEach { rows.put(liveNote(it).copy(deleted = true, changed = stamp)) }
            val decks = family.filter { !it.deleted }
            decks.forEach { store.putDeck(it.copy(deleted = true, changed = stamp)) }
            val undo =
                listOfNotNull(
                    Command.SetDecksDeleted(decks.map { it.id }, false).takeIf { decks.isNotEmpty() },
                    Command.SetNotesDeleted(notes, false).takeIf { notes.isNotEmpty() },
                )
            return Done(Command.Several(undo), cards)
        }

        private suspend fun setDecksDeleted(command: Command.SetDecksDeleted): Done {
            val changed =
                store.decks().filter { it.id in command.decks && it.deleted != command.deleted }
            changed.forEach { store.putDeck(it.copy(deleted = command.deleted, changed = stamp)) }
            return Done(
                Command
                    .SetDecksDeleted(changed.map { it.id }, !command.deleted)
                    .takeIf { changed.isNotEmpty() },
            )
        }

        private fun named(name: String): String = name.trim().ifEmpty { throw Refused(Refusal.INCOMPLETE) }

        /** A deck another device deleted is still live while it holds notes. */
        private suspend fun liveDeck(id: DeckId): Deck {
            val decks = store.decks()
            val deck = decks.find { it.id == id } ?: throw Refused(Refusal.GONE)
            val live =
                !deck.deleted ||
                    decks.any { (it.id == id || it.parent == id) && store.notesIn(it.id).isNotEmpty() }
            if (!live) throw Refused(Refusal.GONE)
            return deck
        }

        private suspend fun topLevel(
            decks: List<Deck>,
            id: DeckId,
        ) {
            liveDeck(id)
            if (decks.any { it.id == id && it.parent != null }) throw Refused(Refusal.TOO_DEEP)
        }

        // --- settings

        private suspend fun settings(): StudySettings =
            StudySettings.fromRows(store.settings().associate { it.key to it.value })

        private suspend fun changeSettings(settings: StudySettings): Done {
            val rows = settings.toRows()
            if (StudySettings.fromRows(rows) != settings) throw Refused(Refusal.OUT_OF_RANGE)
            val now = settings().toRows()
            return putSettings(rows.filter { (key, value) -> now[key] != value })
        }

        private suspend fun putSettings(rows: Map<String, String?>): Done {
            val now = store.settings().associate { it.key to it.value }
            rows.forEach { (key, value) -> store.putSetting(Setting(key, value, stamp)) }
            return Done(Command.PutSettings(rows.keys.associateWith { now[it] }).takeIf { rows.isNotEmpty() })
        }
    }
}

/**
 * Writes notes and reviews together with what follows from them: a note's cards, a card's state and
 * the running total of reviews per day. Applying another device's changes goes through it too.
 */
class Rows(
    private val store: CollectionStore,
) {
    /** A card's own row has changed: its flags. Whether it is live follows from them and the note. */
    suspend fun put(
        card: Card,
        note: NoteId,
    ) {
        store.putCard(card)
        store.note(note)?.let { follow(it) }
    }

    suspend fun put(note: Note) {
        store.putNote(note)
        follow(note)
    }

    suspend fun put(review: Review) {
        val counted = store.review(review.id)?.counts ?: false
        store.putReview(review)
        if (review.counts != counted) store.addToDay(review.day, if (review.counts) 1 else -1)
        val card = store.cardsOf(review.card.note).find { it.id == review.card } ?: return
        store.putCard(card.copy(state = state(card.id)))
    }

    /** The same for many reviews, each at most once among them. */
    suspend fun put(reviews: List<Review>) {
        val before = store.reviews(reviews.map { it.id }).associateBy { it.id }
        store.putReviews(reviews)
        reviews
            .groupBy { it.day }
            .mapValues { (_, given) ->
                given.count { it.counts } - given.count { before[it.id]?.counts == true }
            }.forEach { (day, more) -> if (more != 0) store.addToDay(day, more) }
        val cards = reviews.map { it.card }.distinct()
        store.expect(cards.map { it.note })
        cards.forEach { id ->
            val card = store.cardsOf(id.note).find { it.id == id } ?: return@forEach
            val state = state(id)
            if (state != card.state) store.putCard(card.copy(state = state))
        }
    }

    /** Another device's flags. The note may come after them; until then the card is only a place for them. */
    suspend fun put(flags: Change.OfFlags) {
        val card =
            store.cardsOf(flags.card.note).find { it.id == flags.card }
                ?: Card(
                    id = flags.card,
                    deck = DeckId(Uuid.NIL),
                    state = state(flags.card),
                    live = false,
                    sortText = "",
                    flagsChanged = flags.stamp,
                )
        put(
            card.copy(
                suspended = flags.suspended,
                removed = flags.removed,
                position = flags.position,
                flagsChanged = flags.stamp,
            ),
            flags.card.note,
        )
    }

    suspend fun liveCards(note: NoteId): List<CardId> =
        store
            .cardsOf(note)
            .filter { it.live }
            .map { it.id }
            .sorted()

    private suspend fun state(card: CardId): CardState = store.latestReview(card)?.after ?: CardState.NEW

    /** Makes [note]'s cards what the note says they are. */
    private suspend fun follow(note: Note) {
        val places = note.content.places
        val present = store.cardsOf(note.id)
        present.forEach { card ->
            val follows =
                card.copy(
                    deck = note.content.deck,
                    live = !note.deleted && !card.removed && card.id.ord in places,
                    sortText = SearchText.sortText(note.content, card.id.ord),
                )
            if (follows != card) store.putCard(follows)
        }
        places.filter { place -> present.none { it.id.ord == place } }.forEach { place ->
            val id = CardId(note.id, place)
            store.putCard(
                Card(
                    id = id,
                    deck = note.content.deck,
                    state = state(id),
                    live = !note.deleted,
                    sortText = SearchText.sortText(note.content, place),
                    // Never changed by anyone, so any device's flags for this card are later.
                    flagsChanged = Stamp(0, 0),
                ),
            )
        }
    }
}

/** Runs [command] as a transaction of its own. */
suspend fun CollectionStorage.run(
    editor: Editor,
    command: Command,
): Done = write { editor.run(this, command) }

package dev.flashdance.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month
import kotlinx.datetime.isoDayNumber
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * Everything the designs phrase out of numbers, in English. Each function is one whole message, so a
 * translation can take their place one by one.
 */
object Wording {
    const val NOTHING = "—"
    private const val DAYS_IN_YEAR = 365
    private const val DAYS_IN_MONTH = 30
    private const val TENTHS = 10

    fun count(
        n: Int,
        word: String,
        several: String = "${word}s",
    ): String = "${number(n)} " + if (n == 1) word else several

    fun cards(n: Int): String = count(n, "card")

    fun reviews(n: Int): String = count(n, "review")

    // --- intervals

    /** "12 days", "1.2 months", "1.1 years". */
    fun span(days: Int): String =
        when {
            days >= DAYS_IN_YEAR -> tenths(days, DAYS_IN_YEAR, "year")
            days >= DAYS_IN_MONTH -> tenths(days, DAYS_IN_MONTH, "month")
            else -> count(days, "day")
        }

    /** [n] over [unit] to one decimal place, without a trailing ".0". */
    private fun tenths(
        n: Int,
        unit: Int,
        word: String,
    ): String {
        val tenths = (n * TENTHS + unit / 2) / unit
        val number =
            if (tenths % TENTHS ==
                0
            ) {
                "${tenths / TENTHS}"
            } else {
                "${tenths / TENTHS}.${tenths % TENTHS}"
            }
        return "$number $word" + if (tenths == TENTHS) "" else "s"
    }

    /** What a grade button says: "10 minutes" or "1.2 months". */
    fun after(
        next: CardState,
        now: Instant,
    ): String {
        val wait = roundedUp((next.dueAt ?: return span(next.intervalDays)) - now)
        return when {
            wait < 1.hours -> count(wait.inWholeMinutes.toInt(), "minute")
            wait < 1.days -> tenths(wait.inWholeMinutes.toInt(), 1.hours.inWholeMinutes.toInt(), "hour")
            else -> span(wait.inWholeDays.toInt())
        }
    }

    /** The same where there is less room: "10 min". */
    fun afterShort(
        next: CardState,
        now: Instant,
    ): String {
        val wait = next.dueAt?.let { roundedUp(it - now) } ?: return span(next.intervalDays)
        return if (wait < 1.hours) "${wait.inWholeMinutes} min" else after(next, now)
    }

    /** Whole minutes. Times due are kept in whole seconds, so ten minutes may be a moment less. */
    private fun roundedUp(wait: Duration): Duration = maxOf(0L, (wait + 59.seconds).inWholeMinutes).minutes

    /** Browse's Interval column. */
    fun interval(card: CardState): String = if (card.intervalDays == 0) NOTHING else span(card.intervalDays)

    /** Browse's Due column. */
    fun due(
        card: Card,
        today: LocalDate,
    ): String {
        val date = card.state.dueDate
        return when {
            card.suspended -> NOTHING
            card.state.phase == CardPhase.NEW -> "New"
            date == null || date <= today -> "Today"
            else -> inDays(daysBetween(today, date)).replaceFirstChar(Char::uppercase)
        }
    }

    private fun daysBetween(
        from: LocalDate,
        to: LocalDate,
    ): Int = (to.toEpochDays() - from.toEpochDays()).toInt()

    /** "tomorrow" or "in 5 days". */
    private fun inDays(days: Int): String = if (days == 1) "tomorrow" else "in $days days"

    /** Thousandths as a percentage. */
    fun ease(ease: Int): String = "${(ease + TENTHS / 2) / TENTHS}%"

    /** On a phone, where no heading says what the percentage is. */
    fun easeNamed(ease: Int): String = "${ease(ease)} ease"

    /** How often a card was forgotten, and whether that makes it one that keeps being forgotten. */
    fun lapses(
        card: CardState,
        settings: StudySettings,
    ): String = card.lapses.toString() + if (settings.isLeech(card)) " · leech" else ""

    fun averageEase(ease: Int?): String = ease?.let(::ease) ?: NOTHING

    fun status(status: CardStatus): String =
        when (status) {
            CardStatus.NEW -> "New"
            CardStatus.LEARNING -> "Learning"
            CardStatus.REVIEW -> "Review"
            CardStatus.SUSPENDED -> "Suspended"
        }

    fun grade(grade: Grade): String = grade.name.lowercase().replaceFirstChar(Char::uppercase)

    // --- decks and study

    fun headline(toStudy: Int): String =
        if (toStudy == 0) "Nothing left to study today" else "${cards(toStudy)} to study today"

    /** The end of a deck's row on the phone. */
    fun deckDue(counts: DeckCounts): String = if (counts.total == 0) "Done" else "${counts.total} due"

    fun deckAction(counts: DeckCounts): String = if (counts.total == 0) "Done" else "Study"

    /** The deck row's name for a screen reader. */
    fun deckActionSpoken(
        counts: DeckCounts,
        deck: String,
    ): String = if (counts.total == 0) "Nothing due in $deck" else "Study $deck"

    const val ALL_DECKS = "All decks"

    fun doneTitle(deck: String): String = "$deck is done for today"

    /** After studying everything, where the prototypes' "All decks is" reads wrong. */
    const val ALL_DONE = "All decks are done for today"

    /** [next] is the first day with a review after [today] in what was studied. */
    fun doneText(
        next: LocalDate?,
        today: LocalDate,
    ): String =
        if (next == null) {
            "There are no reviews scheduled."
        } else {
            "The next review is ${inDays(daysBetween(today, next))}."
        }

    /** While only learning cards are left and none is due yet. */
    fun nextCard(
        until: Instant,
        now: Instant,
    ): String {
        val minutes = maxOf(1, roundedUp(until - now).inWholeMinutes.toInt())
        return "Next card in ${count(minutes, "minute")}"
    }

    // --- the desktop's status bar

    fun sessionStatus(left: DeckCounts): String =
        "New ${left.new} · Learning ${left.learning} · Review ${left.review}"

    fun collectionStatus(
        cards: Int,
        reviewedToday: Int,
    ): String = "${cards(cards)} · ${reviews(reviewedToday)} today"

    fun browseStatus(
        shown: Int,
        all: Int,
    ): String = cards(shown) + if (shown < all) " of $all" else ""

    // --- messages after a change

    fun cardsAdded(
        cards: Int,
        deck: String,
    ): String = "${cards(cards)} added to $deck"

    fun cardsMoved(
        cards: Int,
        deck: String,
    ): String = "${cards(cards)} moved to $deck"

    fun cardsTagged(
        cards: Int,
        tag: String,
    ): String = "${cards(cards)} tagged $tag"

    fun cardsDeleted(cards: Int): String = changed(cards, "deleted")

    fun cardsSuspended(
        cards: Int,
        suspended: Boolean,
    ): String = changed(cards, if (suspended) "suspended" else "unsuspended")

    // --- files

    /** With a comma between the thousands. */
    fun number(n: Int): String =
        n
            .toString()
            .reversed()
            .chunked(THREE)
            .joinToString(",")
            .reversed()

    fun imported(
        added: Int,
        updated: Int,
    ): String =
        when {
            updated == 0 -> "${cards(added)} imported"
            added == 0 -> "${entries(updated)} updated"
            else -> "${cards(added)} imported, ${entries(updated)} updated"
        }

    /** Of notes, each with one card or several. "Note" is what the form calls the line under an answer. */
    fun foundInBrowse(cards: Int): String = "${number(cards)} found in Browse"

    fun entries(n: Int): String = count(n, "entry", "entries")

    fun importing(done: Float): String = "Importing… ${(done * WHOLE).toInt().coerceIn(0, WHOLE)}%"

    /** "2 pictures, 1 sound". Empty for none. */
    fun media(
        pictures: Int,
        sounds: Int,
    ): String =
        listOfNotNull(
            count(pictures, "picture").takeIf { pictures > 0 },
            count(sounds, "sound").takeIf { sounds > 0 },
        ).joinToString()

    fun media(all: List<Media>): String =
        all.count { it.type.kind == MediaKind.PICTURE }.let {
            media(
                it,
                all.size - it,
            )
        }

    fun media(files: Int): String = count(files, "picture or sound", "pictures and sounds")

    /** What a list says for a card: its question, or what that is when it has no words. */
    fun listed(
        note: NoteContent,
        place: Int,
    ): String =
        when (CardFace.wordless(note, place)) {
            MediaKind.PICTURE -> "Picture"
            MediaKind.SOUND -> "Sound"
            null -> CardFace.label(note, place)
        }

    /** What still has to come and go. */
    fun mediaMoving(
        files: Int,
        bytes: Long,
    ): String = "${media(files)} to go, ${size(bytes)}"

    fun mediaHeld(
        files: Int,
        bytes: Long,
    ): String = "${media(files)} wait for Wi-Fi, ${size(bytes)}"

    /** A field to choose, with what it says in one entry. */
    fun field(
        name: String,
        example: String,
    ): String = if (example.isEmpty()) name else "$name: $example"

    fun sameSides(cards: Int): String =
        if (cards == 1) {
            "1 card shows the same words on both sides."
        } else {
            "${cards(cards)} show the same words on both sides."
        }

    fun moreDecks(n: Int): String = "And ${count(n, "more deck")}."

    fun ankiSchedule(reviews: Int): String =
        if (reviews == 0) "As it is in Anki." else "As it is in Anki, with ${reviews(reviews)}."

    fun ankiEmpty(n: Int): String = "${entries(n)} with nothing to ask or to answer, or too long."

    fun ankiMedia(n: Int): String =
        "${media(
            n,
        )}: not in the file, damaged, too large, or of a kind Flashdance doesn't know. The text comes."

    fun ankiFormulas(n: Int): String =
        "The look of the formulas in ${entries(n)}. Their source comes as text."

    fun ankiSplit(n: Int): String =
        "Gaps that were asked together in ${entries(n)}. Each is a card of its own."

    fun ankiOtherCards(n: Int): String = "${cards(n)} with nothing to ask or to answer."

    fun ankiHidden(n: Int): String = "Fields that no card shows in Anki, in ${entries(n)}."

    fun column(
        number: Int,
        beginning: String,
    ): String = if (beginning.isEmpty()) "Column $number" else "$number: $beginning"

    fun tablePlan(
        added: Int,
        updated: Int,
        skipped: Int,
    ): String =
        listOf(added to "to add", updated to "to update", skipped to "skipped")
            .filter { (count, _) -> count > 0 }
            .joinToString(" · ") { (count, what) -> "${number(count)} $what" }
            .ifEmpty { "Nothing to import" }

    /** Rows that lack a front, an answer or a gap. */
    fun incompleteRows(rows: List<Int>): String {
        val named = rows.take(ROWS_NAMED).joinToString()
        val more = if (rows.size > ROWS_NAMED) " and ${rows.size - ROWS_NAMED} more" else ""
        return if (rows.size == 1) {
            "Row $named is left out: something is missing in it."
        } else {
            "Rows $named$more are left out: something is missing in them."
        }
    }

    fun size(bytes: Long): String {
        val kilobytes = (bytes + KILO - 1) / KILO
        if (kilobytes < KILO) return "$kilobytes kB"
        val tenths = bytes * TENTHS / (KILO * KILO)
        return if (tenths < WHOLE) "${tenths / TENTHS}.${tenths % TENTHS} MB" else "${tenths / TENTHS} MB"
    }

    private const val THREE = 3
    private const val WHOLE = 100
    private const val ROWS_NAMED = 5
    private const val KILO = 1_000L

    private fun changed(
        cards: Int,
        how: String,
    ): String = if (cards == 1) "Card $how" else "${cards(cards)} $how"

    /** Before saving a note that no longer makes cards which have been studied. */
    fun studiedCardsLost(cards: Int): String =
        if (cards == 1) {
            "One of its cards goes away, and you have already studied it. You can undo this."
        } else {
            "$cards of its cards go away, and you have already studied them. You can undo this."
        }

    /** After Undo: what is as it was before. */
    fun undone(command: Command): String = "Undone: " + deed(command)

    private fun deed(command: Command): String =
        when (command) {
            is Command.Answer -> "last answer"
            is Command.AddNote -> "added card"
            is Command.EditNote -> "edited card"
            is Command.MoveNotes -> "move to another deck"
            is Command.SetTags, is Command.AddTag -> "changed tags"
            is Command.DeleteCards -> if (command.cards.size == 1) "deleted card" else "deleted cards"
            is Command.SetSuspended ->
                (if (command.suspended) "suspended" else "unsuspended") +
                    if (command.cards.size == 1) " card" else " cards"
            is Command.SetSchedules -> "changed schedule"
            is Command.CreateDeck -> "new deck"
            is Command.RenameDeck -> "renamed deck"
            is Command.MoveDeck -> "moved deck"
            is Command.SetDeckOptions -> "deck options"
            is Command.DeleteDeck -> "deleted deck"
            is Command.ChangeSettings -> "changed setting"
            is Command.Import -> "import"
            is Command.Several -> command.commands.firstOrNull()?.let(::deed) ?: "last change"
            is Command.SetUndone, is Command.SetNotesDeleted, is Command.SetCardsRemoved,
            is Command.SetDecksDeleted, is Command.PutSettings,
            -> "last change"
        }

    fun selected(cards: Int): String = "$cards selected"

    /** How long ago something was, in the largest unit that fits. */
    fun ago(time: Duration): String =
        when {
            time < 1.minutes -> "just now"
            time < 1.hours -> count(time.inWholeMinutes.toInt(), "minute") + " ago"
            time < 1.days -> count(time.inWholeHours.toInt(), "hour") + " ago"
            else -> count(time.inWholeDays.toInt(), "day") + " ago"
        }

    fun synced(ago: Duration): String = "Synced ${ago(ago)}"

    /** Another device that syncs. */
    fun seen(
        platform: String,
        ago: Duration,
    ): String = "$platform, seen ${ago(ago)}"

    fun duplicate(deck: String): String = "Duplicate: $deck already has a card with this text."

    // --- statistics

    /** The tooltip of a day in the heatmap: "5 reviews, Sun 3 Jan". */
    fun heatDay(
        reviews: Int,
        day: LocalDate,
    ): String = "${reviews(reviews)}, ${date(day)}"

    /** "Sun 3 Jan". */
    fun date(day: LocalDate): String = "${weekday(day)} ${day.day} ${month(day.month)}"

    /** Under a bar of the forecast. */
    fun forecastDay(
        day: LocalDate,
        today: LocalDate,
    ): String = if (day == today) "Today" else weekday(day)

    fun forecastTip(day: ForecastDay): String =
        "${reviews(day.reviews)}, ${day.day.day} ${month(day.day.month)}"

    /** The time of day as a clock with 24 hours has it: "04:00". */
    fun time(
        hour: Int,
        minute: Int = 0,
    ): String = twoDigits(hour) + ":" + twoDigits(minute)

    fun twoDigits(number: Int): String = number.toString().padStart(2, '0')

    private val WEEKDAYS = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

    private val MONTHS =
        listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sept", "Oct", "Nov", "Dec")

    fun weekday(day: LocalDate): String = WEEKDAYS[day.dayOfWeek.isoDayNumber - 1]

    fun month(month: Month): String = MONTHS[month.ordinal]
}

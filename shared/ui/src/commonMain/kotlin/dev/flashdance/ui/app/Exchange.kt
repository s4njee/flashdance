package dev.flashdance.ui.app

import dev.flashdance.core.Clock
import dev.flashdance.core.Command
import dev.flashdance.core.DeckId
import dev.flashdance.core.StudySettings
import dev.flashdance.core.Wording
import dev.flashdance.data.Backup
import dev.flashdance.data.BrowseQuery
import dev.flashdance.data.CollectionFiles
import dev.flashdance.data.FlashdanceCollection
import dev.flashdance.data.Outcome
import dev.flashdance.data.Problem
import dev.flashdance.data.getOrNull
import dev.flashdance.data.problemOf
import dev.flashdance.io.AnkiCardKind
import dev.flashdance.io.AnkiReport
import dev.flashdance.io.AnkiSides
import dev.flashdance.io.Columns
import dev.flashdance.io.Contents
import dev.flashdance.io.FileKind
import dev.flashdance.io.ImportOutcome
import dev.flashdance.io.Intake
import dev.flashdance.io.Table
import dev.flashdance.io.TableChoice
import dev.flashdance.io.TablePlan
import dev.flashdance.io.plan
import dev.flashdance.io.writeTable
import dev.flashdance.ui.res.Res
import dev.flashdance.ui.res.backed_up
import dev.flashdance.ui.res.column_deck
import dev.flashdance.ui.res.export_file
import dev.flashdance.ui.res.export_found_file
import dev.flashdance.ui.res.export_no_windows
import dev.flashdance.ui.res.exported
import dev.flashdance.ui.res.field_back
import dev.flashdance.ui.res.field_front
import dev.flashdance.ui.res.field_note
import dev.flashdance.ui.res.field_tags
import dev.flashdance.ui.res.import_done_archive
import dev.flashdance.ui.res.not_exported
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.IOException
import okio.Path
import okio.buffer
import okio.use
import org.jetbrains.compose.resources.getString
import kotlin.uuid.Uuid

/** A file from outside, which has to be copied to where Flashdance can read it at leisure. */
class IncomingFile(
    val name: String,
    /** Throws an [IOException] when it cannot. */
    val copy: suspend (to: Path) -> Unit,
)

enum class Saving { DONE, CANCELLED, FAILED }

/** The system's own windows to choose files in. */
interface FileWindows {
    /**
     * Lets the person choose a file to import. It goes to [FlashdanceGraph.receive], later and perhaps never:
     * the system may even end the app meanwhile. False when there is no such window.
     */
    fun choose(): Boolean

    /** Lets the person say where [file] should go, under its name or another, and puts a copy there. */
    suspend fun save(
        file: Path,
        type: String,
    ): Saving
}

enum class ExportKind(
    internal val ending: String,
    internal val type: String,
) {
    /** Everything, for another Flashdance. */
    ARCHIVE("flashdance", "application/octet-stream"),

    /** The words of all cards, for other programs. */
    TABLE("csv", "text/csv"),
}

/** What is looked for in Browse, and how many cards that finds. */
data class Found(
    val query: BrowseQuery,
    val cards: Int,
)

/** The one thing with files that is going on, which a sheet shows. */
sealed interface ExchangeStep {
    data object Resting : ExchangeStep

    // --- importing, in this order

    data class Reading(
        val name: String,
    ) : ExchangeStep

    /** Something to look at before it is imported. */
    sealed interface Preview : ExchangeStep {
        val name: String
    }

    data class OfArchive(
        override val name: String,
        val contents: Contents,
    ) : Preview

    data class OfAnki(
        override val name: String,
        val report: AnkiReport,
        val withSchedule: Boolean = true,
        /**
         * What to ask of cards that say the same on both sides. Those of a kind that is not here stay out.
         */
        val sides: Map<AnkiCardKind, AnkiSides> = emptyMap(),
        /** [report] is not yet what these [sides] give. */
        val isLooking: Boolean = false,
    ) : Preview

    data class OfTable(
        override val name: String,
        val table: Table,
        /** The deck that is made if it is the one chosen. */
        val newDeck: DeckId,
        val choice: TableChoice,
        /** Null while it is being worked out. */
        val plan: TablePlan? = null,
    ) : Preview {
        val deckName: String get() = name.substringBeforeLast('.').trim().ifEmpty { name }
    }

    data class Importing(
        val name: String,
        /** From 0 to 1, where that is known. */
        val progress: Float? = null,
    ) : ExchangeStep

    /** The file cannot be imported. Nothing was changed. */
    data class Refused(
        val name: String,
        val why: ImportOutcome<Nothing>,
    ) : ExchangeStep

    // --- the rest

    data class Exporting(
        val kind: ExportKind = ExportKind.ARCHIVE,
        /** Null when Browse shows every card, or none. */
        val found: Found? = null,
        val isOnlyFound: Boolean = false,
        /** The pictures and sounds on this device, and what they take. None until they are counted. */
        val files: Int = 0,
        val bytes: Long = 0,
        /** An archive takes them along. */
        val withMedia: Boolean = true,
        val isBusy: Boolean = false,
    ) : ExchangeStep

    data class Backups(
        /** Newest first. Null until they are read. */
        val all: List<Backup>? = null,
        val isBusy: Boolean = false,
    ) : ExchangeStep

    data class Restoring(
        val backup: Backup,
    ) : ExchangeStep
}

/** Files into the collection and out of it, and its backups. */
class Exchange internal constructor(
    private val collection: FlashdanceCollection,
    private val collections: CollectionFiles,
    private val intake: Intake,
    private val windows: FileWindows,
    private val clock: Clock,
    private val scope: CoroutineScope,
    private val say: (Message) -> Unit,
) {
    private val files: FileSystem get() = collections.files
    private val steps = MutableStateFlow<ExchangeStep>(ExchangeStep.Resting)
    val step: StateFlow<ExchangeStep> = steps.asStateFlow()

    private var work: Job? = null

    /** What is imported: a copy, which goes when the sheet does. */
    private val incoming = intake.scratch / "incoming"

    /** Ends what is under way. An import that is not done by then changes nothing. */
    fun close() {
        steps.value = ExchangeStep.Resting
        begin {}
    }

    /** One thing at a time: what was under way ends first. */
    private fun begin(block: suspend () -> Unit) {
        val before = work
        work =
            scope.launch {
                before?.cancelAndJoin()
                block()
                // Nothing is shown any more, so nobody needs the copy.
                if (steps.value == ExchangeStep.Resting) dropCopy()
            }
    }

    private suspend fun dropCopy() =
        withContext(NonCancellable) {
            try {
                files.delete(incoming)
            } catch (_: IOException) {
                // It goes at the next start.
            }
        }

    private suspend fun tell(message: String) = say(Message(message, undo = false))

    // --- importing

    /** Opens the system's window. What is chosen there comes to [receive]. */
    fun choose() {
        steps.value = ExchangeStep.Resting
        if (!windows.choose()) scope.launch { tell(getString(Res.string.export_no_windows)) }
    }

    internal fun receive(file: IncomingFile) {
        steps.value = ExchangeStep.Reading(file.name)
        begin { steps.value = look(file) }
    }

    private suspend fun look(file: IncomingFile): ExchangeStep {
        val name = file.name
        try {
            files.createDirectories(intake.scratch)
            files.delete(incoming)
            file.copy(incoming)
        } catch (e: IOException) {
            return ExchangeStep.Refused(name, ImportOutcome.Failed(problemOf(e)))
        }
        return when (intake.kind(incoming)) {
            FileKind.ARCHIVE -> name.shows(intake.archive.look(incoming)) { ExchangeStep.OfArchive(name, it) }
            FileKind.ANKI ->
                name.shows(intake.anki.look(incoming, collection)) { report ->
                    val sides =
                        report.sameSides.mapNotNull { same ->
                            same.suggested?.let { same.kind to it }
                        }
                    looked(ExchangeStep.OfAnki(name, report, sides = sides.toMap()))
                }
            FileKind.TABLE -> name.shows(intake.table(incoming)) { planned(firstChoice(name, it)) }
            null -> ExchangeStep.Refused(name, ImportOutcome.Unreadable)
        }
    }

    private suspend fun <T> String.shows(
        outcome: ImportOutcome<T>,
        preview: suspend (T) -> ExchangeStep,
    ): ExchangeStep =
        when (outcome) {
            is ImportOutcome.Done -> preview(outcome.value)
            is ImportOutcome.Failed -> ExchangeStep.Refused(this, outcome)
            ImportOutcome.Newer -> ExchangeStep.Refused(this, ImportOutcome.Newer)
            ImportOutcome.TooLarge -> ExchangeStep.Refused(this, ImportOutcome.TooLarge)
            ImportOutcome.Unreadable -> ExchangeStep.Refused(this, ImportOutcome.Unreadable)
        }

    fun chooseSchedule(isKept: Boolean) =
        steps.update { (it as? ExchangeStep.OfAnki)?.copy(withSchedule = isKept) ?: it }

    /** Looks again with the sides that [step] has, if it has any. */
    private suspend fun looked(step: ExchangeStep.OfAnki): ExchangeStep {
        if (step.sides.isEmpty() && !step.isLooking) return step
        return step.name.shows(intake.anki.look(incoming, collection, sides = step.sides)) {
            step.copy(report = it, isLooking = false)
        }
    }

    /** Null leaves cards of that [kind] out. */
    fun chooseSides(
        kind: AnkiCardKind,
        sides: AnkiSides?,
    ) {
        val step = steps.value as? ExchangeStep.OfAnki ?: return
        val chosen = if (sides == null) step.sides - kind else step.sides + (kind to sides)
        val changed = step.copy(sides = chosen, isLooking = true)
        steps.value = changed
        begin {
            val next = looked(changed)
            steps.update { now ->
                // The schedule may have been chosen meanwhile.
                if (now is ExchangeStep.OfAnki && next is ExchangeStep.OfAnki) {
                    next.copy(withSchedule = now.withSchedule)
                } else {
                    next
                }
            }
        }
    }

    // --- tables

    /** A table that Flashdance wrote is known by the names of its columns. */
    private suspend fun firstChoice(
        name: String,
        table: Table,
    ): ExchangeStep.OfTable {
        val names = columnNames()
        val isOurs = table.rows.first().map { it.trim() } == names.take(table.width)
        val newDeck = DeckId(Uuid.generateV7())
        val choice = TableChoice(newDeck, columns = Columns.of(table), hasNames = isOurs)
        return ExchangeStep.OfTable(name, table, newDeck, choice)
    }

    private suspend fun columnNames() =
        listOf(
            Res.string.field_front,
            Res.string.field_back,
            Res.string.field_note,
            Res.string.field_tags,
            Res.string.column_deck,
        ).map { getString(it) }

    private suspend fun planned(step: ExchangeStep.OfTable): ExchangeStep =
        when (val plan = step.table.plan(collection, step.choice)) {
            is Outcome.Success -> step.copy(plan = plan.value)
            is Outcome.Failure -> ExchangeStep.Refused(step.name, ImportOutcome.Failed(plan.problem))
            is Outcome.No -> ExchangeStep.Refused(step.name, ImportOutcome.Failed(Problem.OTHER))
        }

    fun chooseTable(change: TableChoice.() -> TableChoice) {
        val step = steps.value as? ExchangeStep.OfTable ?: return
        val changed = step.copy(choice = step.choice.change(), plan = null)
        steps.value = changed
        begin {
            val next = planned(changed)
            steps.compareAndSet(changed, next)
        }
    }

    // --- done with looking

    /** Imports what the preview shows, after a backup. */
    fun import() {
        val preview = steps.value as? ExchangeStep.Preview ?: return
        if (preview is ExchangeStep.OfTable && preview.plan?.command == null) return
        if (preview is ExchangeStep.OfAnki && preview.isLooking) return
        steps.value = ExchangeStep.Importing(preview.name)
        begin {
            val kept = collections.backUp(Backup.Reason.BEFORE_IMPORT)
            val outcome =
                if (kept is Outcome.Failure) ImportOutcome.Failed(kept.problem) else imported(preview)
            steps.value =
                preview.name.shows(outcome) {
                    say(it)
                    ExchangeStep.Resting
                }
        }
    }

    private suspend fun imported(preview: ExchangeStep.Preview): ImportOutcome<Message> =
        when (preview) {
            is ExchangeStep.OfArchive ->
                intake.archive.import(incoming, collection).map {
                    Message(getString(Res.string.import_done_archive), undo = false)
                }
            is ExchangeStep.OfAnki ->
                intake.anki
                    .import(incoming, collection, preview.withSchedule, preview.sides) { done ->
                        steps.update { (it as? ExchangeStep.Importing)?.copy(progress = done) ?: it }
                    }.map { Message(Wording.imported(it.cards, it.illustrated), undo = it.isNew) }
            is ExchangeStep.OfTable -> imported(preview, checkNotNull(preview.plan))
        }

    private suspend fun imported(
        preview: ExchangeStep.OfTable,
        plan: TablePlan,
    ): ImportOutcome<Message> {
        val rows = checkNotNull(plan.command).commands
        val deck =
            Command
                .CreateDeck(preview.deckName, id = preview.newDeck)
                .takeIf { preview.choice.deck == preview.newDeck && plan.added.isNotEmpty() }
        val added = plan.added.sumOf { it.places.count() }
        return when (val done = collection.run(Command.Import(listOfNotNull(deck) + rows))) {
            is Outcome.Success ->
                ImportOutcome.Done(Message(Wording.imported(added, plan.updated.size), undo = true))
            is Outcome.Failure -> ImportOutcome.Failed(done.problem)
            // A deck was deleted, or a card changed, since the preview: it is no longer true.
            is Outcome.No -> ImportOutcome.Failed(Problem.OTHER)
        }
    }

    private suspend fun <T, R> ImportOutcome<T>.map(change: suspend (T) -> R): ImportOutcome<R> =
        when (this) {
            is ImportOutcome.Done -> ImportOutcome.Done(change(value))
            is ImportOutcome.Failed -> this
            ImportOutcome.Newer -> ImportOutcome.Newer
            ImportOutcome.TooLarge -> ImportOutcome.TooLarge
            ImportOutcome.Unreadable -> ImportOutcome.Unreadable
        }

    // --- exporting

    /** Offers to export only what [query] finds, too. */
    fun openExport(query: BrowseQuery? = null) {
        steps.value = ExchangeStep.Exporting()
        begin {
            val cards = query?.let { collection.browse(it).getOrNull()?.size } ?: 0
            if (query != null && cards > 0) {
                steps.update { (it as? ExchangeStep.Exporting)?.copy(found = Found(query, cards)) ?: it }
            }
            val media = collection.reading { media() }.getOrNull().orEmpty()
            val here = withContext(Dispatchers.Default) { media.filter(collections.media::has) }
            val bytes = here.sumOf { it.bytes.toLong() }
            steps.update { (it as? ExchangeStep.Exporting)?.copy(files = here.size, bytes = bytes) ?: it }
        }
    }

    fun chooseFound(isOnlyFound: Boolean) =
        steps.update {
            if (it is ExchangeStep.Exporting && !it.isBusy) it.copy(isOnlyFound = isOnlyFound) else it
        }

    fun chooseExport(kind: ExportKind) =
        steps.update { if (it is ExchangeStep.Exporting && !it.isBusy) it.copy(kind = kind) else it }

    fun chooseMedia(isIn: Boolean) =
        steps.update { if (it is ExchangeStep.Exporting && !it.isBusy) it.copy(withMedia = isIn) else it }

    fun export() {
        val step = steps.value as? ExchangeStep.Exporting ?: return
        if (step.isBusy) return
        steps.value = step.copy(isBusy = true)
        begin {
            val query = step.found?.query?.takeIf { step.isOnlyFound }
            val title = if (query == null) Res.string.export_file else Res.string.export_found_file
            val name = getString(title, today(), step.kind.ending)
            val isDone = saved(name, step.kind) { written(step.kind, query, step.withMedia, it) }
            steps.value = if (isDone) ExchangeStep.Resting else step
        }
    }

    private fun today() =
        StudySettings()
            .days
            .moment(clock)
            .day
            .toString()

    private suspend fun written(
        kind: ExportKind,
        query: BrowseQuery?,
        withMedia: Boolean,
        file: Path,
    ): Outcome<Unit> =
        when (kind) {
            ExportKind.ARCHIVE ->
                if (query == null) {
                    intake.archive.export(collection, file, withMedia = withMedia)
                } else {
                    part(query, withMedia, file)
                }
            ExportKind.TABLE -> table(query ?: BrowseQuery(), file)
        }

    private suspend fun part(
        query: BrowseQuery,
        withMedia: Boolean,
        file: Path,
    ): Outcome<Unit> {
        val found =
            when (val found = collection.browse(query)) {
                is Outcome.Success -> found.value
                is Outcome.Failure -> return found
                is Outcome.No -> return found
            }
        return when (val marks = found.marks(0..<found.size)) {
            is Outcome.Success ->
                intake.archive.export(
                    collection,
                    file,
                    only = marks.value.mapTo(HashSet()) { it.card.note },
                    withMedia = withMedia,
                )
            is Outcome.Failure -> marks
            is Outcome.No -> marks
        }
    }

    private suspend fun table(
        query: BrowseQuery,
        file: Path,
    ): Outcome<Unit> =
        when (val all = collection.browse(query)) {
            is Outcome.Success -> {
                val names = columnNames()
                files
                    .sink(file)
                    .buffer()
                    .use { all.value.writeTable(it, names) }
                    .withoutValue()
            }
            is Outcome.Failure -> all
            is Outcome.No -> all
        }

    private fun Outcome<*>.withoutValue(): Outcome<Unit> =
        when (this) {
            is Outcome.Success -> Outcome.Success(Unit)
            is Outcome.Failure -> this
            is Outcome.No -> this
        }

    /** Has [write] make a file called [name], and lets the person say where it goes. */
    private suspend fun saved(
        name: String,
        kind: ExportKind,
        write: suspend (Path) -> Outcome<Unit>,
    ): Boolean {
        val file = intake.scratch / name
        try {
            files.createDirectories(intake.scratch)
            val written = write(file)
            if (written !is Outcome.Success) {
                val problem = (written as? Outcome.Failure)?.problem ?: Problem.OTHER
                tell("${getString(Res.string.not_exported)} ${problem.title}. ${problem.advice}")
                return false
            }
            when (windows.save(file, kind.type)) {
                Saving.DONE -> tell(getString(Res.string.exported))
                Saving.CANCELLED -> return false
                Saving.FAILED -> {
                    tell(getString(Res.string.not_exported))
                    return false
                }
            }
            return true
        } catch (e: IOException) {
            val problem = problemOf(e)
            tell("${getString(Res.string.not_exported)} ${problem.title}. ${problem.advice}")
            return false
        } finally {
            withContext(NonCancellable) { files.delete(file) }
        }
    }

    // --- backups

    fun openBackups() {
        steps.value = ExchangeStep.Backups()
        begin { steps.value = ExchangeStep.Backups(collections.backups()) }
    }

    fun backUp() =
        busy {
            when (val made = collections.backUp(Backup.Reason.ASKED_FOR)) {
                is Outcome.Success -> tell(getString(Res.string.backed_up))
                is Outcome.Failure -> tell("${made.problem.title}. ${made.problem.advice}")
                is Outcome.No -> {}
            }
        }

    /** As an archive, which any Flashdance can import. */
    fun export(backup: Backup) =
        busy {
            val name = getString(Res.string.export_file, backup.day.toString(), ExportKind.ARCHIVE.ending)
            saved(name, ExportKind.ARCHIVE) { file ->
                collections.reading(backup, intake.scratch / "backup") { intake.archive.export(it, file) }
            }
        }

    private fun busy(block: suspend () -> Unit) {
        val step = steps.value as? ExchangeStep.Backups ?: return
        if (step.isBusy) return
        steps.value = step.copy(isBusy = true)
        begin {
            block()
            steps.value = ExchangeStep.Backups(collections.backups())
        }
    }

    /** Asks before [backup] is restored, which [FlashdanceGraph.restore] then does. */
    fun ask(backup: Backup) {
        steps.value = ExchangeStep.Restoring(backup)
    }
}

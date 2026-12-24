package dev.flashdance.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import dev.flashdance.core.DeckId
import dev.flashdance.core.NoteKind
import dev.flashdance.core.Wording
import dev.flashdance.data.Backup
import dev.flashdance.io.AnkiReport
import dev.flashdance.io.AnkiSameSides
import dev.flashdance.io.AnkiSides
import dev.flashdance.io.Columns
import dev.flashdance.io.Duplicates
import dev.flashdance.io.ImportOutcome
import dev.flashdance.io.TablePlan
import dev.flashdance.ui.add.forCards
import dev.flashdance.ui.app.Exchange
import dev.flashdance.ui.app.ExchangeStep
import dev.flashdance.ui.app.ExportKind
import dev.flashdance.ui.app.FlashdanceModel
import dev.flashdance.ui.kit.ButtonKind
import dev.flashdance.ui.kit.ChoiceButton
import dev.flashdance.ui.kit.FlashdanceButton
import dev.flashdance.ui.kit.Label
import dev.flashdance.ui.kit.MenuButton
import dev.flashdance.ui.kit.MenuItem
import dev.flashdance.ui.kit.SettingRow
import dev.flashdance.ui.kit.Sheet
import dev.flashdance.ui.res.Res
import dev.flashdance.ui.res.anki_all_there
import dev.flashdance.ui.res.anki_answer
import dev.flashdance.ui.res.anki_answer_help
import dev.flashdance.ui.res.anki_fresh
import dev.flashdance.ui.res.anki_keep
import dev.flashdance.ui.res.anki_left_out
import dev.flashdance.ui.res.anki_nothing
import dev.flashdance.ui.res.anki_only_media
import dev.flashdance.ui.res.anki_question
import dev.flashdance.ui.res.anki_schedule
import dev.flashdance.ui.res.anki_sides_none
import dev.flashdance.ui.res.archive_merges
import dev.flashdance.ui.res.back_up_now
import dev.flashdance.ui.res.backup_asked
import dev.flashdance.ui.res.backup_daily
import dev.flashdance.ui.res.backup_import
import dev.flashdance.ui.res.backup_options
import dev.flashdance.ui.res.backup_options_spoken
import dev.flashdance.ui.res.backup_replaced
import dev.flashdance.ui.res.backup_restore
import dev.flashdance.ui.res.backup_sync
import dev.flashdance.ui.res.backup_update
import dev.flashdance.ui.res.backups
import dev.flashdance.ui.res.backups_action
import dev.flashdance.ui.res.backups_help
import dev.flashdance.ui.res.backups_kept
import dev.flashdance.ui.res.backups_none
import dev.flashdance.ui.res.cancel
import dev.flashdance.ui.res.close
import dev.flashdance.ui.res.column_cards
import dev.flashdance.ui.res.column_deck
import dev.flashdance.ui.res.decks
import dev.flashdance.ui.res.export_action
import dev.flashdance.ui.res.export_all
import dev.flashdance.ui.res.export_archive
import dev.flashdance.ui.res.export_archive_text
import dev.flashdance.ui.res.export_cards
import dev.flashdance.ui.res.export_deleted
import dev.flashdance.ui.res.export_doing
import dev.flashdance.ui.res.export_format
import dev.flashdance.ui.res.export_found_archive_text
import dev.flashdance.ui.res.export_found_table_text
import dev.flashdance.ui.res.export_help
import dev.flashdance.ui.res.export_name
import dev.flashdance.ui.res.export_table
import dev.flashdance.ui.res.export_table_text
import dev.flashdance.ui.res.field_back
import dev.flashdance.ui.res.field_front
import dev.flashdance.ui.res.field_media
import dev.flashdance.ui.res.field_note
import dev.flashdance.ui.res.field_tags
import dev.flashdance.ui.res.import_action
import dev.flashdance.ui.res.import_backup_first
import dev.flashdance.ui.res.import_doing
import dev.flashdance.ui.res.import_help
import dev.flashdance.ui.res.import_name
import dev.flashdance.ui.res.import_newer
import dev.flashdance.ui.res.import_nothing_changed
import dev.flashdance.ui.res.import_other
import dev.flashdance.ui.res.import_reading
import dev.flashdance.ui.res.import_refused
import dev.flashdance.ui.res.import_title
import dev.flashdance.ui.res.import_too_large
import dev.flashdance.ui.res.import_unreadable
import dev.flashdance.ui.res.preview_added
import dev.flashdance.ui.res.preview_illustrated
import dev.flashdance.ui.res.preview_reviews
import dev.flashdance.ui.res.preview_there
import dev.flashdance.ui.res.restore
import dev.flashdance.ui.res.restore_sync
import dev.flashdance.ui.res.restore_text
import dev.flashdance.ui.res.restore_title
import dev.flashdance.ui.res.table_first
import dev.flashdance.ui.res.table_is_card
import dev.flashdance.ui.res.table_is_names
import dev.flashdance.ui.res.table_names
import dev.flashdance.ui.res.table_new_deck
import dev.flashdance.ui.res.table_no_column
import dev.flashdance.ui.res.table_skip
import dev.flashdance.ui.res.table_twins
import dev.flashdance.ui.res.table_type
import dev.flashdance.ui.res.table_update
import dev.flashdance.ui.res.type_basic
import dev.flashdance.ui.res.type_cloze
import dev.flashdance.ui.res.type_reversed
import dev.flashdance.ui.theme.FlashdanceTheme
import dev.flashdance.ui.theme.Space
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The Data section of the settings. */
@Composable
internal fun DataSettings(
    model: FlashdanceModel,
    exchange: Exchange,
) {
    SettingRow(stringResource(Res.string.import_name), stringResource(Res.string.import_help)) {
        FlashdanceButton(stringResource(Res.string.import_action), exchange::choose)
    }
    SettingRow(stringResource(Res.string.export_name), stringResource(Res.string.export_help)) {
        FlashdanceButton(
            stringResource(Res.string.export_action),
            { exchange.openExport(model.browse.narrowed) },
        )
    }
    SettingRow(stringResource(Res.string.backups), stringResource(Res.string.backups_help)) {
        FlashdanceButton(stringResource(Res.string.backups_action), exchange::openBackups)
    }
}

/** Whatever is going on with files, over any view. */
@Composable
internal fun ExchangeSheets(
    model: FlashdanceModel,
    onRestore: (Backup) -> Unit,
) {
    val exchange = model.exchange ?: return
    val step by exchange.step.collectAsState()
    when (val now = step) {
        ExchangeStep.Resting -> {}
        is ExchangeStep.Reading -> Waiting(now.name, stringResource(Res.string.import_reading), exchange)
        is ExchangeStep.Importing ->
            Waiting(
                now.name,
                now.progress?.let(Wording::importing) ?: stringResource(Res.string.import_doing),
                exchange,
            )
        is ExchangeStep.Refused -> RefusedSheet(now, exchange)
        is ExchangeStep.OfArchive -> ArchiveSheet(now, exchange)
        is ExchangeStep.OfAnki -> AnkiSheet(now, exchange)
        is ExchangeStep.OfTable -> TableSheet(now, model, exchange)
        is ExchangeStep.Exporting -> ExportSheet(now, exchange)
        is ExchangeStep.Backups -> BackupsSheet(now, exchange)
        is ExchangeStep.Restoring -> RestoreSheet(now.backup, model, exchange, onRestore)
    }
}

@Composable
private fun Text(text: String) = Label(text, lines = Int.MAX_VALUE)

@Composable
private fun Value(
    name: StringResource,
    value: String,
) = SettingRow(stringResource(name)) { Label(value, color = FlashdanceTheme.colors.textPrimary) }

// --- importing

@Composable
private fun Waiting(
    name: String,
    doing: String,
    exchange: Exchange,
) = Sheet(
    stringResource(Res.string.import_title, name),
    exchange::close,
    buttons = { FlashdanceButton(stringResource(Res.string.cancel), exchange::close) },
) { Text(doing) }

@Composable
private fun RefusedSheet(
    step: ExchangeStep.Refused,
    exchange: Exchange,
) = Sheet(
    stringResource(Res.string.import_refused, step.name),
    exchange::close,
    buttons = {
        FlashdanceButton(stringResource(Res.string.close), exchange::close)
        FlashdanceButton(
            stringResource(Res.string.import_other),
            exchange::choose,
            kind = ButtonKind.PRIMARY,
        )
    },
) {
    val why =
        when (val why = step.why) {
            is ImportOutcome.Failed -> "${why.problem.title}. ${why.problem.advice}"
            ImportOutcome.Newer -> stringResource(Res.string.import_newer)
            ImportOutcome.TooLarge -> stringResource(Res.string.import_too_large)
            else -> stringResource(Res.string.import_unreadable)
        }
    Text(why)
    Text(stringResource(Res.string.import_nothing_changed))
}

@Composable
private fun PreviewSheet(
    preview: ExchangeStep.Preview,
    exchange: Exchange,
    isReady: Boolean,
    content: @Composable () -> Unit,
) = Sheet(
    stringResource(Res.string.import_title, preview.name),
    exchange::close,
    buttons = {
        FlashdanceButton(stringResource(Res.string.cancel), exchange::close)
        FlashdanceButton(
            stringResource(Res.string.import_name),
            exchange::import,
            kind = ButtonKind.PRIMARY,
            enabled = isReady,
        )
    },
) {
    content()
    if (isReady) Text(stringResource(Res.string.import_backup_first))
}

@Composable
private fun ArchiveSheet(
    step: ExchangeStep.OfArchive,
    exchange: Exchange,
) = PreviewSheet(step, exchange, isReady = true) {
    Value(Res.string.decks, Wording.number(step.contents.decks))
    Value(Res.string.column_cards, Wording.number(step.contents.cards))
    Value(Res.string.preview_reviews, Wording.number(step.contents.reviews))
    if (step.contents.media > 0) {
        SettingRow(stringResource(Res.string.field_media), Wording.media(step.contents.media)) {
            Label(Wording.size(step.contents.mediaBytes), color = FlashdanceTheme.colors.textPrimary)
        }
    }
    Text(stringResource(Res.string.archive_merges))
}

private const val DECKS_NAMED = 6

@Composable
private fun AnkiSheet(
    step: ExchangeStep.OfAnki,
    exchange: Exchange,
) = PreviewSheet(step, exchange, isReady = step.report.isNew && !step.isLooking) {
    val report = step.report
    if (report.added == 0) {
        Text(
            stringResource(
                when {
                    report.illustrated > 0 -> Res.string.anki_only_media
                    report.there > 0 -> Res.string.anki_all_there
                    else -> Res.string.anki_nothing
                },
            ),
        )
        if (report.illustrated > 0) Value(Res.string.preview_illustrated, Wording.entries(report.illustrated))
        Media(report)
    } else {
        Value(Res.string.preview_added, Wording.number(report.cards))
        report.decks.entries.take(DECKS_NAMED).forEach { (name, notes) ->
            SettingRow(name) { Label(Wording.entries(notes)) }
        }
        val more = report.decks.size - DECKS_NAMED
        if (more > 0) Text(Wording.moreDecks(more))
        if (report.there > 0) Value(Res.string.preview_there, Wording.entries(report.there))
        if (report.illustrated > 0) Value(Res.string.preview_illustrated, Wording.entries(report.illustrated))
        Media(report)
        Choice(
            Res.string.anki_schedule,
            listOf(true, false),
            step.withSchedule,
            mapOf(
                true to stringResource(Res.string.anki_keep),
                false to stringResource(Res.string.anki_fresh),
            )::getValue,
            Wording.ankiSchedule(report.reviews).takeIf { step.withSchedule },
            exchange::chooseSchedule,
        )
    }
    report.sameSides.forEach { Sides(it, step.sides[it.kind], exchange) }
    LeftOut(report)
}

@Composable
private fun Media(report: AnkiReport) {
    if (report.pictures + report.sounds == 0) return
    SettingRow(stringResource(Res.string.field_media), Wording.media(report.pictures, report.sounds)) {
        Label(Wording.size(report.mediaBytes), color = FlashdanceTheme.colors.textPrimary)
    }
}

private const val EXAMPLE = 24

private fun shortened(
    text: String,
    most: Int,
) = if (text.length > most) text.take(most).trimEnd() + "…" else text

/** What to ask of cards that say the same on both sides. */
@Composable
private fun Sides(
    same: AnkiSameSides,
    chosen: AnkiSides?,
    exchange: Exchange,
) = Column(verticalArrangement = Arrangement.spacedBy(Space.m)) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Label(same.name, color = FlashdanceTheme.colors.textSecondary, lines = Int.MAX_VALUE)
        Text(Wording.sameSides(same.cards))
    }
    val none = stringResource(Res.string.anki_sides_none)
    val fields = same.fields.associateBy { it.number }

    fun title(field: Int?) =
        fields[field]?.let { Wording.field(it.name, shortened(it.example, EXAMPLE)) } ?: none
    Choice<Int?>(
        Res.string.anki_question,
        listOf(null) + fields.keys,
        chosen?.question,
        ::title,
    ) { question ->
        val sides =
            question?.let {
                val answer = chosen?.answer ?: same.suggested?.answer
                AnkiSides(
                    it,
                    answer.takeIf { old ->
                        old != it
                    } ?: fields.keys.first { other -> other != it },
                )
            }
        exchange.chooseSides(same.kind, sides)
    }
    if (chosen != null) {
        Choice(
            Res.string.anki_answer,
            fields.keys.filter { it != chosen.question },
            chosen.answer,
            ::title,
            stringResource(Res.string.anki_answer_help),
        ) { exchange.chooseSides(same.kind, chosen.copy(answer = it)) }
    }
}

@Composable
private fun LeftOut(report: AnkiReport) {
    val lines =
        listOf(
            report.empty to Wording::ankiEmpty,
            report.media to Wording::ankiMedia,
            report.formulas to Wording::ankiFormulas,
            report.split to Wording::ankiSplit,
            report.otherCards to Wording::ankiOtherCards,
            report.hidden to Wording::ankiHidden,
        ).filter { (count, _) -> count > 0 }
    if (lines.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Label(
            stringResource(Res.string.anki_left_out),
            color = FlashdanceTheme.colors.textSecondary,
            lines = Int.MAX_VALUE,
        )
        lines.forEach { (count, words) -> Text(words(count)) }
    }
}

// --- tables

private val NoteKind.title: StringResource
    get() =
        when (this) {
            NoteKind.BASIC -> Res.string.type_basic
            NoteKind.REVERSED -> Res.string.type_reversed
            NoteKind.CLOZE -> Res.string.type_cloze
        }

@Composable
private fun TableSheet(
    step: ExchangeStep.OfTable,
    model: FlashdanceModel,
    exchange: Exchange,
) = PreviewSheet(step, exchange, isReady = step.plan?.command != null) {
    val choice = step.choice
    val decks =
        model.decks
            .collectAsState()
            .value
            ?.forCards(null)
            .orEmpty()
            .associate { it.deck.id to it.deck.name }
    val newDeck = stringResource(Res.string.table_new_deck, step.deckName)
    Choice<DeckId>(
        Res.string.column_deck,
        listOf(step.newDeck) + decks.keys,
        choice.deck,
        { decks[it] ?: newDeck },
    ) { exchange.chooseTable { copy(deck = it) } }
    val kinds = NoteKind.entries.associateWith { stringResource(it.title) }
    Choice(Res.string.table_type, NoteKind.entries, choice.kind, kinds::getValue) {
        exchange.chooseTable { copy(kind = it) }
    }
    Choice(
        Res.string.table_names,
        listOf(false, true),
        choice.hasNames,
        mapOf(
            false to stringResource(Res.string.table_is_card),
            true to stringResource(Res.string.table_is_names),
        )::getValue,
    ) { exchange.chooseTable { copy(hasNames = it) } }
    TableColumns(step, exchange)
    Choice(
        Res.string.table_twins,
        Duplicates.entries,
        choice.duplicates,
        mapOf(
            Duplicates.SKIP to stringResource(Res.string.table_skip),
            Duplicates.UPDATE to stringResource(Res.string.table_update),
        )::getValue,
    ) { exchange.chooseTable { copy(duplicates = it) } }
    step.plan?.let { Planned(it) }
}

@Composable
private fun <T> Choice(
    name: StringResource,
    options: List<T>,
    chosen: T,
    text: (T) -> String,
    help: String? = null,
    onChoose: (T) -> Unit,
) = SettingRow(stringResource(name), help, isShared = true) {
    ChoiceButton(stringResource(name), options, chosen, text, onChoose = onChoose)
}

private const val CELL = 20

@Composable
private fun TableColumns(
    step: ExchangeStep.OfTable,
    exchange: Exchange,
) {
    val first = step.table.rows.first()
    val none = stringResource(Res.string.table_no_column)

    // As the file names it, or by how it begins.
    fun title(column: Int?): String {
        if (column == null) return none
        val cell =
            first
                .getOrNull(column)
                .orEmpty()
                .trim()
                .replace('\n', ' ')
        return Wording.column(column + 1, shortened(cell, CELL))
    }

    @Composable
    fun column(
        name: StringResource,
        chosen: Int?,
        isNeeded: Boolean = false,
        change: Columns.(Int?) -> Columns,
    ) {
        val all = (0 until step.table.width).toList()
        Choice(name, if (isNeeded) all else listOf(null) + all, chosen, ::title) { to ->
            exchange.chooseTable { copy(columns = columns.change(to)) }
        }
    }
    val columns = step.choice.columns
    column(Res.string.field_front, columns.front, isNeeded = true) { copy(front = it ?: front) }
    column(Res.string.field_back, columns.back) { copy(back = it) }
    column(Res.string.field_note, columns.hint) { copy(hint = it) }
    column(Res.string.field_tags, columns.tags) { copy(tags = it) }
}

@Composable
private fun Planned(plan: TablePlan) =
    Column(
        // Said again whenever a choice changes it.
        Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        plan.added.firstOrNull()?.let { first ->
            Label(stringResource(Res.string.table_first), color = FlashdanceTheme.colors.textSecondary)
            Label(first.front, color = FlashdanceTheme.colors.textPrimary, lines = 2)
            if (first.back.isNotEmpty()) Label(first.back, lines = 2)
        }
        Text(Wording.tablePlan(plan.added.size, plan.updated.size, plan.skipped))
        if (plan.incomplete.isNotEmpty()) {
            Label(
                Wording.incompleteRows(plan.incomplete),
                color = FlashdanceTheme.colors.stateLearning,
                lines = Int.MAX_VALUE,
            )
        }
    }

// --- exporting

@Composable
private fun ExportSheet(
    step: ExchangeStep.Exporting,
    exchange: Exchange,
) = Sheet(
    stringResource(Res.string.export_name),
    exchange::close,
    buttons = {
        FlashdanceButton(stringResource(Res.string.cancel), exchange::close)
        FlashdanceButton(
            stringResource(if (step.isBusy) Res.string.export_doing else Res.string.export_action),
            exchange::export,
            kind = ButtonKind.PRIMARY,
            enabled = !step.isBusy,
        )
    },
) {
    val found = step.found
    if (found != null) {
        Choice(
            Res.string.export_cards,
            listOf(false, true),
            step.isOnlyFound,
            mapOf(
                false to stringResource(Res.string.export_all),
                true to Wording.foundInBrowse(found.cards),
            )::getValue,
            onChoose = exchange::chooseFound,
        )
    }
    Choice(
        Res.string.export_format,
        ExportKind.entries,
        step.kind,
        mapOf(
            ExportKind.ARCHIVE to stringResource(Res.string.export_archive),
            ExportKind.TABLE to stringResource(Res.string.export_table),
        )::getValue,
        onChoose = exchange::chooseExport,
    )
    if (step.kind == ExportKind.ARCHIVE && step.files > 0) {
        val all = "${Wording.media(step.files)}, ${Wording.size(step.bytes)}"
        SettingRow(stringResource(Res.string.field_media), all.takeIf { !step.isOnlyFound }) {
            OnOrOff(step.withMedia, exchange::chooseMedia)
        }
    }
    if (step.isOnlyFound) {
        val isArchive = step.kind == ExportKind.ARCHIVE
        val text = if (isArchive) Res.string.export_found_archive_text else Res.string.export_found_table_text
        Text(stringResource(text))
    } else if (step.kind == ExportKind.ARCHIVE) {
        Text(stringResource(Res.string.export_archive_text))
        Text(stringResource(Res.string.export_deleted))
    } else {
        Text(stringResource(Res.string.export_table_text))
    }
}

// --- backups

private val Backup.Reason.title: StringResource
    get() =
        when (this) {
            Backup.Reason.DAILY -> Res.string.backup_daily
            Backup.Reason.BEFORE_IMPORT -> Res.string.backup_import
            Backup.Reason.BEFORE_SYNC -> Res.string.backup_sync
            Backup.Reason.BEFORE_UPDATE -> Res.string.backup_update
            Backup.Reason.ASKED_FOR -> Res.string.backup_asked
            Backup.Reason.REPLACED -> Res.string.backup_replaced
        }

@Composable
private fun BackupsSheet(
    step: ExchangeStep.Backups,
    exchange: Exchange,
) = Sheet(
    stringResource(Res.string.backups),
    exchange::close,
    buttons = {
        FlashdanceButton(stringResource(Res.string.close), exchange::close)
        FlashdanceButton(
            stringResource(Res.string.back_up_now),
            exchange::backUp,
            kind = ButtonKind.PRIMARY,
            enabled = step.all != null && !step.isBusy,
        )
    },
) {
    val all = step.all ?: return@Sheet
    Text(stringResource(if (all.isEmpty()) Res.string.backups_none else Res.string.backups_kept))
    all.forEach { backup ->
        val day = Wording.date(backup.day)
        SettingRow(day, "${stringResource(backup.reason.title)} · ${Wording.size(backup.bytes)}") {
            val items =
                listOf(
                    MenuItem(stringResource(Res.string.backup_restore)) { exchange.ask(backup) },
                    MenuItem(stringResource(Res.string.export_action)) { exchange.export(backup) },
                )
            MenuButton(
                stringResource(Res.string.backup_options),
                items,
                spoken = stringResource(Res.string.backup_options_spoken, day),
                enabled = !step.isBusy,
            )
        }
    }
}

@Composable
private fun RestoreSheet(
    backup: Backup,
    model: FlashdanceModel,
    exchange: Exchange,
    onRestore: (Backup) -> Unit,
) = Sheet(
    stringResource(Res.string.restore_title, Wording.date(backup.day)),
    exchange::openBackups,
    buttons = {
        FlashdanceButton(stringResource(Res.string.cancel), exchange::openBackups)
        FlashdanceButton(
            stringResource(Res.string.restore),
            {
                exchange.close()
                onRestore(backup)
            },
            kind = ButtonKind.PRIMARY,
        )
    },
) {
    Text(stringResource(Res.string.restore_text))
    val place =
        model.syncing
            ?.place
            ?.collectAsState()
            ?.value
    if (place != null) Text(stringResource(Res.string.restore_sync))
}

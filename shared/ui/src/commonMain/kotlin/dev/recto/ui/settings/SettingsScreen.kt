package dev.recto.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.recto.core.StudySettings
import dev.recto.core.Wording
import dev.recto.data.AccentChoice
import dev.recto.ui.app.Around
import dev.recto.ui.app.Page
import dev.recto.ui.app.Place
import dev.recto.ui.app.RectoGraph
import dev.recto.ui.app.RectoModel
import dev.recto.ui.app.Reminding
import dev.recto.ui.kit.ChoiceButton
import dev.recto.ui.kit.Heading
import dev.recto.ui.kit.Label
import dev.recto.ui.kit.RectoButton
import dev.recto.ui.kit.Segments
import dev.recto.ui.kit.SettingField
import dev.recto.ui.kit.SettingRow
import dev.recto.ui.kit.Swatch
import dev.recto.ui.kit.digitsUpTo
import dev.recto.ui.res.Res
import dev.recto.ui.res.about
import dev.recto.ui.res.about_privacy
import dev.recto.ui.res.about_version
import dev.recto.ui.res.accent
import dev.recto.ui.res.accent_blue
import dev.recto.ui.res.accent_green
import dev.recto.ui.res.accent_help
import dev.recto.ui.res.accent_purple
import dev.recto.ui.res.accent_red
import dev.recto.ui.res.appearance
import dev.recto.ui.res.changed_ahead
import dev.recto.ui.res.changed_day_start
import dev.recto.ui.res.changed_leech
import dev.recto.ui.res.changed_new
import dev.recto.ui.res.changed_reviews
import dev.recto.ui.res.changed_steps
import dev.recto.ui.res.data
import dev.recto.ui.res.licences
import dev.recto.ui.res.new_per_day
import dev.recto.ui.res.off
import dev.recto.ui.res.on
import dev.recto.ui.res.reminder
import dev.recto.ui.res.reminder_help
import dev.recto.ui.res.reminder_hour
import dev.recto.ui.res.reminder_minute
import dev.recto.ui.res.reminder_refused
import dev.recto.ui.res.reminder_settings
import dev.recto.ui.res.reminder_time
import dev.recto.ui.res.reminders
import dev.recto.ui.res.reviews_limit
import dev.recto.ui.res.set_ahead
import dev.recto.ui.res.set_ahead_help
import dev.recto.ui.res.set_day_start
import dev.recto.ui.res.set_day_start_help
import dev.recto.ui.res.set_leech
import dev.recto.ui.res.set_leech_help
import dev.recto.ui.res.set_new_help
import dev.recto.ui.res.set_reviews_help
import dev.recto.ui.res.set_sounds
import dev.recto.ui.res.set_sounds_help
import dev.recto.ui.res.set_sounds_pressed
import dev.recto.ui.res.set_sounds_themselves
import dev.recto.ui.res.set_steps
import dev.recto.ui.res.set_steps_help
import dev.recto.ui.res.settings
import dev.recto.ui.res.studying
import dev.recto.ui.res.sync
import dev.recto.ui.theme.Layout
import dev.recto.ui.theme.Metrics
import dev.recto.ui.theme.RectoAccent
import dev.recto.ui.theme.RectoTheme
import dev.recto.ui.theme.Space
import kotlinx.datetime.LocalTime
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** What the person can choose. Everything holds at once; what belongs to the collection can be undone. */
@Composable
internal fun SettingsScreen(
    around: Around,
    graph: RectoGraph,
) {
    val studying by around.model.settings.collectAsState()
    // Elsewhere the sidebar leads away again.
    val onBack = around.onBack.takeIf { RectoTheme.layout == Layout.PHONE }
    Page(stringResource(Res.string.settings), RectoTheme.metrics.section, onBack) {
        Section(Res.string.appearance) { Accent(graph) }
        studying?.let {
            Section(Res.string.studying) {
                Studying(it, around.model)
                if (around.model.media?.sounds != null) PlaySounds(graph)
            }
        }
        graph.reminding?.let { Section(Res.string.reminders) { DailyReminder(it) } }
        around.model.syncing?.let { Section(Res.string.sync) { SyncSettings(it, around.model, graph) } }
        around.model.exchange?.let { Section(Res.string.data) { DataSettings(around.model, it) } }
        Section(Res.string.about) {
            SettingRow(stringResource(Res.string.about_version)) {
                Label(graph.platform.version, color = RectoTheme.colors.textPrimary)
            }
            Label(stringResource(Res.string.about_privacy), lines = Int.MAX_VALUE)
            RectoButton(stringResource(Res.string.licences), { around.onOpen(Place.Licences) })
        }
    }
}

@Composable
private fun Section(
    name: StringResource,
    content: @Composable ColumnScope.() -> Unit,
) = Column(
    Modifier.widthIn(max = Metrics.settings),
    verticalArrangement = Arrangement.spacedBy(Space.l),
) {
    Heading(stringResource(name))
    content()
}

private val AccentChoice.title: StringResource
    get() =
        when (this) {
            AccentChoice.RED -> Res.string.accent_red
            AccentChoice.BLUE -> Res.string.accent_blue
            AccentChoice.PURPLE -> Res.string.accent_purple
            AccentChoice.GREEN -> Res.string.accent_green
        }

@Composable
private fun Accent(graph: RectoGraph) {
    val accent by graph.accent.collectAsState()
    SettingRow(stringResource(Res.string.accent), stringResource(Res.string.accent_help)) {
        Row(Modifier.selectableGroup()) {
            AccentChoice.entries.forEach {
                Swatch(stringResource(it.title), RectoAccent.valueOf(it.name).color, it == accent) {
                    graph.setAccent(it)
                }
            }
        }
    }
}

// --- studying

@Composable
private fun Studying(
    settings: StudySettings,
    model: RectoModel,
) {
    Number(
        Res.string.new_per_day,
        Res.string.set_new_help,
        settings.newPerDay,
        StudySettings.LIMITS,
        model,
    ) { chosen -> model.changeSettings(Res.string.changed_new) { copy(newPerDay = chosen) } }
    Number(
        Res.string.reviews_limit,
        Res.string.set_reviews_help,
        settings.reviewsPerDay,
        StudySettings.LIMITS,
        model,
    ) { chosen -> model.changeSettings(Res.string.changed_reviews) { copy(reviewsPerDay = chosen) } }
    val steps = stringResource(Res.string.set_steps)
    SettingRow(steps, stringResource(Res.string.set_steps_help)) {
        SettingField(
            steps,
            settings.stepsText,
            {
                val typed = StudySettings.steps(it)
                if (typed == null) model.refuseNumber()
                if (typed != null && typed != settings.learningSteps) {
                    model.changeSettings(Res.string.changed_steps) { copy(learningSteps = typed) }
                }
                // Typed another way, the same steps are shown as they are kept.
                typed != null && typed != settings.learningSteps
            },
            width = Metrics.stepsField,
        )
    }
    val dayStart = stringResource(Res.string.set_day_start)
    SettingRow(dayStart, stringResource(Res.string.set_day_start_help)) {
        ChoiceButton(
            dayStart,
            StudySettings.START_HOURS.toList(),
            settings.dayStartHour,
            { Wording.time(it) },
        ) { chosen -> model.changeSettings(Res.string.changed_day_start) { copy(dayStartHour = chosen) } }
    }
    Number(
        Res.string.set_ahead,
        Res.string.set_ahead_help,
        settings.learnAheadMinutes,
        StudySettings.AHEAD,
        model,
    ) { chosen -> model.changeSettings(Res.string.changed_ahead) { copy(learnAheadMinutes = chosen) } }
    Number(
        Res.string.set_leech,
        Res.string.set_leech_help,
        settings.leechLapses,
        StudySettings.LEECHES,
        model,
    ) { chosen -> model.changeSettings(Res.string.changed_leech) { copy(leechLapses = chosen) } }
}

@Composable
private fun PlaySounds(graph: RectoGraph) {
    val isOn by graph.playsSounds.collectAsState()
    val name = stringResource(Res.string.set_sounds)
    val words =
        mapOf(
            true to stringResource(Res.string.set_sounds_themselves),
            false to stringResource(Res.string.set_sounds_pressed),
        )
    SettingRow(name, stringResource(Res.string.set_sounds_help)) {
        ChoiceButton(name, listOf(true, false), isOn, words::getValue, onChoose = graph::setPlaysSounds)
    }
}

/** On or off, for a choice that belongs to this device. */
@Composable
internal fun OnOrOff(
    isOn: Boolean,
    onChoose: (Boolean) -> Unit,
) = // Shared out evenly, the two need a width to share.
    Segments(listOf(false, true), isOn, onChoose, Modifier.widthIn(max = Metrics.onOrOff)) {
        stringResource(if (it) Res.string.on else Res.string.off)
    }

@Composable
private fun Number(
    name: StringResource,
    help: StringResource,
    value: Int,
    allowed: IntRange,
    model: RectoModel,
    onChange: (Int) -> Unit,
) = SettingRow(stringResource(name), stringResource(help)) {
    SettingField(
        stringResource(name),
        value.toString(),
        {
            val typed = it.toIntOrNull()?.takeIf { number -> number in allowed }
            if (typed == null) {
                model.refuseNumber()
            } else if (typed != value) {
                onChange(typed)
            }
            typed != null && typed != value
        },
        input = digitsUpTo(allowed.last),
    )
}

// --- reminders

private const val MINUTE_STEP = 5
private val hours = (0..23).toList()

@Composable
private fun DailyReminder(reminding: Reminding) {
    val reminder by reminding.reminder.collectAsState()
    val isRefused by reminding.isRefused.collectAsState()
    SettingRow(stringResource(Res.string.reminder), stringResource(Res.string.reminder_help)) {
        OnOrOff(reminder.isOn, reminding::turn)
    }
    if (isRefused) {
        Label(
            stringResource(Res.string.reminder_refused),
            color = RectoTheme.colors.stateLearning,
            lines = Int.MAX_VALUE,
        )
        RectoButton(stringResource(Res.string.reminder_settings), reminding::openSystemSettings)
    }
    if (!reminder.isOn) return
    val time = reminder.time
    SettingRow(stringResource(Res.string.reminder_time)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Space.s),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            ChoiceButton(stringResource(Res.string.reminder_hour), hours, time.hour, Wording::twoDigits) {
                reminding.setTime(LocalTime(it, time.minute))
            }
            Label(":")
            ChoiceButton(
                stringResource(Res.string.reminder_minute),
                (0..59 step MINUTE_STEP).toList(),
                time.minute,
                Wording::twoDigits,
            ) { reminding.setTime(LocalTime(time.hour, it)) }
        }
    }
}

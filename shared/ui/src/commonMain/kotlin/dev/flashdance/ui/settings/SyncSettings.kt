package dev.flashdance.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import dev.flashdance.core.Clock
import dev.flashdance.core.Wording
import dev.flashdance.data.SyncPlace
import dev.flashdance.sync.Connection
import dev.flashdance.sync.Joining
import dev.flashdance.sync.SyncDevice
import dev.flashdance.sync.SyncProblem
import dev.flashdance.sync.Syncing
import dev.flashdance.ui.app.FlashdanceGraph
import dev.flashdance.ui.app.FlashdanceModel
import dev.flashdance.ui.app.Message
import dev.flashdance.ui.app.SyncSetUp
import dev.flashdance.ui.app.SyncStep
import dev.flashdance.ui.kit.ButtonKind
import dev.flashdance.ui.kit.Field
import dev.flashdance.ui.kit.FlashdanceButton
import dev.flashdance.ui.kit.Label
import dev.flashdance.ui.kit.SecretField
import dev.flashdance.ui.kit.SettingRow
import dev.flashdance.ui.kit.Sheet
import dev.flashdance.ui.res.Res
import dev.flashdance.ui.res.cancel
import dev.flashdance.ui.res.sync_about
import dev.flashdance.ui.res.sync_address
import dev.flashdance.ui.res.sync_address_example
import dev.flashdance.ui.res.sync_again
import dev.flashdance.ui.res.sync_backup_first
import dev.flashdance.ui.res.sync_both_text
import dev.flashdance.ui.res.sync_both_title
import dev.flashdance.ui.res.sync_both_unknown
import dev.flashdance.ui.res.sync_connect
import dev.flashdance.ui.res.sync_connecting
import dev.flashdance.ui.res.sync_device
import dev.flashdance.ui.res.sync_devices
import dev.flashdance.ui.res.sync_disconnect
import dev.flashdance.ui.res.sync_disconnect_action
import dev.flashdance.ui.res.sync_disconnect_text
import dev.flashdance.ui.res.sync_disconnect_title
import dev.flashdance.ui.res.sync_merge
import dev.flashdance.ui.res.sync_merge_help
import dev.flashdance.ui.res.sync_mobile
import dev.flashdance.ui.res.sync_mobile_help
import dev.flashdance.ui.res.sync_no_devices
import dev.flashdance.ui.res.sync_now
import dev.flashdance.ui.res.sync_password
import dev.flashdance.ui.res.sync_pause
import dev.flashdance.ui.res.sync_place
import dev.flashdance.ui.res.sync_remove
import dev.flashdance.ui.res.sync_remove_spoken
import dev.flashdance.ui.res.sync_removed
import dev.flashdance.ui.res.sync_replace
import dev.flashdance.ui.res.sync_replace_help
import dev.flashdance.ui.res.sync_resume
import dev.flashdance.ui.res.sync_set_up
import dev.flashdance.ui.res.sync_sign_in
import dev.flashdance.ui.res.sync_sign_in_title
import dev.flashdance.ui.res.sync_state
import dev.flashdance.ui.res.sync_state_busy
import dev.flashdance.ui.res.sync_state_never
import dev.flashdance.ui.res.sync_state_paused
import dev.flashdance.ui.res.sync_take
import dev.flashdance.ui.res.sync_take_help
import dev.flashdance.ui.res.sync_this_device
import dev.flashdance.ui.res.sync_title
import dev.flashdance.ui.res.sync_unreachable
import dev.flashdance.ui.res.sync_user
import dev.flashdance.ui.theme.FlashdanceTheme
import dev.flashdance.ui.theme.Space
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

internal class SyncState(
    val text: String,
    /** It does not go on by itself. */
    val needsPerson: Boolean = false,
)

/** How long ago [since] was, kept up to date. */
@Composable
private fun ago(
    since: Instant,
    clock: Clock,
): Duration {
    val now by produceState(clock.now(), since) {
        while (true) {
            value = clock.now()
            delay(1.minutes)
        }
    }
    return maxOf(now - since, Duration.ZERO)
}

/** In a few words. Null while nothing is synced. */
@Composable
internal fun syncState(
    syncing: Syncing,
    clock: Clock,
): SyncState? {
    val place = syncing.place.collectAsState().value ?: return null
    val isBusy by syncing.isBusy.collectAsState()
    val problem by syncing.problem.collectAsState()
    val last = place.last?.let { Wording.synced(ago(it, clock)) }
    return when {
        place.isPaused -> SyncState(stringResource(Res.string.sync_state_paused))
        isBusy -> SyncState(stringResource(Res.string.sync_state_busy))
        problem != null -> SyncState(problem?.title.orEmpty(), needsPerson = problem?.passes == false)
        else -> SyncState(last ?: stringResource(Res.string.sync_state_never))
    }
}

/** The pictures and sounds that still have to come or go. Null when there are none. */
@Composable
private fun mediaState(syncing: Syncing): String? {
    val waiting by syncing.media.collectAsState()
    val mayMove by syncing.mayMoveMedia.collectAsState(true)
    val files = waiting.filesToSend + waiting.filesToFetch
    val bytes = waiting.bytesToSend + waiting.bytesToFetch
    return when {
        files == 0 -> null
        mayMove -> Wording.mediaMoving(files, bytes)
        else -> Wording.mediaHeld(files, bytes)
    }
}

@Composable
internal fun SyncSettings(
    syncing: Syncing,
    model: FlashdanceModel,
    graph: FlashdanceGraph,
) {
    val place by syncing.place.collectAsState()
    val setUp = model.syncSetUp ?: return
    val at = place
    if (at == null) {
        Label(stringResource(Res.string.sync_about), lines = Int.MAX_VALUE)
        FlashdanceButton(stringResource(Res.string.sync_set_up), setUp::open)
    } else {
        Synced(at, syncing, model, graph)
    }
    SyncSetUpSheet(setUp, at, graph)
}

@Composable
private fun Synced(
    place: SyncPlace,
    syncing: Syncing,
    model: FlashdanceModel,
    graph: FlashdanceGraph,
) {
    val scope = rememberCoroutineScope()
    val problem by syncing.problem.collectAsState()
    val isBusy by syncing.isBusy.collectAsState()
    var isLeaving by remember { mutableStateOf(false) }
    var isSigningIn by remember { mutableStateOf(false) }
    SettingRow(stringResource(Res.string.sync_place), place.address) {
        Label(place.user, color = FlashdanceTheme.colors.textPrimary)
    }
    val state = syncState(syncing, model.clock)
    val about = listOfNotNull(state?.text, mediaState(syncing).takeIf { !place.isPaused }).joinToString("\n")
    SettingRow(stringResource(Res.string.sync_state), about) {
        FlashdanceButton(
            stringResource(Res.string.sync_now),
            syncing::soon,
            enabled = !isBusy && !place.isPaused,
        )
    }
    problem?.takeIf { !place.isPaused }?.let { ProblemLabel(it) }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Space.s),
        verticalArrangement = Arrangement.spacedBy(Space.s),
    ) {
        when (problem) {
            SyncProblem.SIGNED_OUT ->
                FlashdanceButton(stringResource(Res.string.sync_sign_in), { isSigningIn = true })
            SyncProblem.GONE ->
                FlashdanceButton(stringResource(Res.string.sync_again), { model.syncSetUp?.open() })
            else -> {}
        }
        val pause = if (place.isPaused) Res.string.sync_resume else Res.string.sync_pause
        FlashdanceButton(stringResource(pause), { syncing.pause(!place.isPaused) })
        FlashdanceButton(stringResource(Res.string.sync_disconnect), { isLeaving = true })
    }
    if (graph.platform.syncs?.freeNetwork != null) {
        val isOn by graph.mediaOnMobile.collectAsState()
        SettingRow(stringResource(Res.string.sync_mobile), stringResource(Res.string.sync_mobile_help)) {
            OnOrOff(isOn, graph::setMediaOnMobile)
        }
    }
    Devices(place, syncing, model)
    if (isSigningIn) SignInSheet(place, syncing) { isSigningIn = false }
    if (isLeaving) {
        Sheet(
            stringResource(Res.string.sync_disconnect_title),
            { isLeaving = false },
            buttons = {
                FlashdanceButton(stringResource(Res.string.cancel), { isLeaving = false })
                FlashdanceButton(
                    stringResource(Res.string.sync_disconnect_action),
                    {
                        isLeaving = false
                        scope.launch { syncing.disconnect() }
                    },
                    kind = ButtonKind.PRIMARY,
                )
            },
        ) {
            Label(stringResource(Res.string.sync_disconnect_text), lines = Int.MAX_VALUE)
        }
    }
}

@Composable
private fun ProblemLabel(problem: SyncProblem) =
    Notice(
        problem.advice,
        if (problem.passes) FlashdanceTheme.colors.textMuted else FlashdanceTheme.colors.stateLearning,
    )

/** In a sheet nothing is tried again by itself, so every problem is one for the person. */
@Composable
private fun SheetProblem(problem: SyncProblem) {
    val sight = remember { BringIntoViewRequester() }
    LaunchedEffect(problem) { sight.bringIntoView() }
    Notice(
        if (problem == SyncProblem.OFFLINE) {
            stringResource(Res.string.sync_unreachable)
        } else {
            "${problem.title}. ${problem.advice}"
        },
        FlashdanceTheme.colors.stateLearning,
        Modifier.bringIntoViewRequester(sight),
    )
}

@Composable
private fun Notice(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
) = Label(
    text,
    modifier.semantics { liveRegion = LiveRegionMode.Polite },
    color = color,
    lines = Int.MAX_VALUE,
)

@Composable
private fun Devices(
    place: SyncPlace,
    syncing: Syncing,
    model: FlashdanceModel,
) {
    val scope = rememberCoroutineScope()
    var isRead by remember { mutableStateOf(false) }
    var devices by remember { mutableStateOf<List<SyncDevice>?>(null) }
    LaunchedEffect(place.collection, place.last) {
        devices = syncing.devices() ?: devices
        isRead = true
    }
    if (!isRead) return
    Label(stringResource(Res.string.sync_devices), color = FlashdanceTheme.colors.textSecondary)
    val known = devices
    if (known == null) {
        Label(stringResource(Res.string.sync_no_devices), lines = Int.MAX_VALUE)
        return
    }
    known.forEach { device ->
        // This device knows best itself; the server hears of it at most once a minute.
        val seen = place.last?.takeIf { device.isThis } ?: device.seen
        val about = Wording.seen(device.face.platform, ago(seen, model.clock))
        SettingRow(device.face.name.ifEmpty { device.face.platform }, about) {
            if (device.isThis) {
                Label(stringResource(Res.string.sync_this_device))
            } else {
                FlashdanceButton(
                    stringResource(Res.string.sync_remove),
                    {
                        scope.launch {
                            val problem = syncing.remove(device)
                            val said = problem?.title ?: getString(Res.string.sync_removed, device.face.name)
                            devices = syncing.devices() ?: devices
                            model.say(Message(said, undo = false))
                        }
                    },
                    spoken = stringResource(Res.string.sync_remove_spoken, device.face.name),
                )
            }
        }
    }
}

@Composable
private fun SignInSheet(
    place: SyncPlace,
    syncing: Syncing,
    onClose: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val password = remember { TextFieldState() }
    var problem by remember { mutableStateOf<SyncProblem?>(null) }
    var isTrying by remember { mutableStateOf(false) }

    fun done() {
        if (isTrying || password.text.isEmpty()) return
        isTrying = true
        scope.launch {
            problem = syncing.signIn(password.text.toString())
            isTrying = false
            if (problem == null) onClose()
        }
    }
    Sheet(
        stringResource(Res.string.sync_sign_in_title, place.user),
        onClose,
        buttons = {
            FlashdanceButton(stringResource(Res.string.cancel), onClose)
            ConnectButton(isTrying, password.text.isNotEmpty(), ::done)
        },
    ) {
        SecretField(password, stringResource(Res.string.sync_password), Modifier.fillMaxWidth(), ::done)
        problem?.let { SheetProblem(it) }
    }
}

@Composable
private fun ConnectButton(
    isTrying: Boolean,
    isReady: Boolean,
    onConnect: () -> Unit,
) = FlashdanceButton(
    stringResource(if (isTrying) Res.string.sync_connecting else Res.string.sync_connect),
    onConnect,
    kind = ButtonKind.PRIMARY,
    enabled = isReady && !isTrying,
)

/** Asks where to sync, and what to do when there are cards on both sides. */
@Composable
internal fun SyncSetUpSheet(
    setUp: SyncSetUp,
    /** Where it synced until now. */
    before: SyncPlace?,
    graph: FlashdanceGraph,
) {
    val step by setUp.step.collectAsState()
    val now = step
    if (now == SyncStep.Resting) return
    if (now is SyncStep.Asking) return BothSheet(now.connection, setUp)
    val address = rememberTextFieldState(before?.address.orEmpty())
    val user = rememberTextFieldState(before?.user.orEmpty())
    // Not kept by the system while the app is away, as the others are.
    val password = remember { TextFieldState() }
    val name =
        rememberTextFieldState(
            before?.name ?: graph.platform.syncs
                ?.deviceName
                .orEmpty(),
        )

    fun isReady() = listOf(address, user, password, name).all { it.text.isNotBlank() }

    // The fields may keep the first of these functions, so it asks how things are and remembers nothing.
    fun connect() {
        if (!isReady() || setUp.step.value == SyncStep.Trying) return
        setUp.connect(
            address.text.toString(),
            user.text.toString(),
            password.text.toString(),
            name.text.toString(),
        )
    }
    Sheet(
        stringResource(Res.string.sync_title),
        setUp::close,
        buttons = {
            FlashdanceButton(stringResource(Res.string.cancel), setUp::close)
            ConnectButton(now == SyncStep.Trying, isReady(), ::connect)
        },
    ) {
        val plain = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Next)
        val uri = plain.copy(keyboardType = KeyboardType.Uri)
        Named(stringResource(Res.string.sync_address)) {
            val example = stringResource(Res.string.sync_address_example)
            Field(address, it, Modifier.fillMaxWidth(), placeholder = example, keyboard = uri)
        }
        Named(stringResource(Res.string.sync_user)) {
            Field(user, it, Modifier.fillMaxWidth(), keyboard = plain)
        }
        Named(stringResource(Res.string.sync_password)) {
            SecretField(password, it, Modifier.fillMaxWidth(), ::connect)
        }
        Named(stringResource(Res.string.sync_device)) {
            Field(name, it, Modifier.fillMaxWidth(), onDone = ::connect)
        }
        (now as? SyncStep.Typing)?.problem?.let { SheetProblem(it) }
    }
}

@Composable
private fun Named(
    name: String,
    field: @Composable (String) -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
    Label(name, color = FlashdanceTheme.colors.textSecondary)
    field(name)
}

@Composable
private fun BothSheet(
    connection: Connection,
    setUp: SyncSetUp,
) = Sheet(
    stringResource(Res.string.sync_both_title),
    setUp::close,
    buttons = { FlashdanceButton(stringResource(Res.string.cancel), setUp::close) },
) {
    val here = Wording.cards(connection.cardsHere ?: 0)
    val there = connection.found?.cards?.let(Wording::cards)
    Label(
        if (there == null) {
            stringResource(Res.string.sync_both_unknown, here)
        } else {
            stringResource(Res.string.sync_both_text, here, there)
        },
        lines = Int.MAX_VALUE,
    )
    val choices =
        listOf(
            Triple(Joining.MERGE, Res.string.sync_merge, Res.string.sync_merge_help),
            Triple(Joining.TAKE_SYNCED, Res.string.sync_take, Res.string.sync_take_help),
            Triple(Joining.REPLACE_SYNCED, Res.string.sync_replace, Res.string.sync_replace_help),
        )
    choices.forEach { (joining, name, help) ->
        Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            FlashdanceButton(
                stringResource(name),
                { setUp.choose(joining) },
                Modifier.fillMaxWidth(),
                kind = if (joining == Joining.MERGE) ButtonKind.PRIMARY else ButtonKind.PLAIN,
            )
            Label(
                stringResource(help),
                size = FlashdanceTheme.metrics.help,
                color = FlashdanceTheme.colors.textFaint,
                lines = Int.MAX_VALUE,
            )
        }
    }
    Label(stringResource(Res.string.sync_backup_first), lines = Int.MAX_VALUE)
}

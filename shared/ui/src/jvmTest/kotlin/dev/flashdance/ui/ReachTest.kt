package dev.flashdance.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isFocused
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Every control says what it is to a screen reader, and can be reached with the Tab key (S13.2, S13.3). */
class ReachTest {
    private fun SemanticsNode.isDisabled() = SemanticsProperties.Disabled in config

    private fun SemanticsNode.isRow() =
        config.getOrNull(SemanticsProperties.Role) == Role.Button && SemanticsProperties.Selected in config

    private fun SemanticsNode.name(): String =
        (
            config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
                config
                    .getOrNull(
                        SemanticsProperties.Text,
                    ).orEmpty()
                    .map { it.text }
        ).joinToString(" ").trim()

    private fun AppTest.controls(): List<SemanticsNode> {
        ui.waitForIdle()
        return ui
            .onAllNodes(hasClickAction() or hasSetTextAction())
            .fetchSemanticsNodes()
            .filter { !it.isDisabled() && it.size.width > 0 && it.size.height > 0 }
            // The ways into the debug menu, which released builds do not have.
            .filter { SemanticsActions.OnLongClick !in it.config || SemanticsProperties.Role in it.config }
    }

    private fun AppTest.check(
        screen: String,
        withKeys: Boolean,
    ) {
        val controls = controls()
        assertTrue(controls.isNotEmpty(), screen)
        val nameless = controls.filter { it.name().isEmpty() }
        assertEquals(emptyList(), nameless.map { it.config.toString() }, "$device $screen: without a name")
        val roleless =
            controls.filter {
                SemanticsProperties.Role !in it.config && SemanticsActions.SetText !in it.config
            }
        assertEquals(emptyList(), roleless.map { it.name() }, "$device $screen: without a role")
        if (!withKeys) return
        val reached = HashSet<Int>()
        // Twice round, for what comes into being on the way.
        repeat(controls.size * 2 + 10) {
            key(Key.Tab)
            ui.onAllNodes(isFocused()).fetchSemanticsNodes().forEach { reached += it.id }
        }
        // The arrow keys go through the list of cards.
        val missed = controls().filter { it.id !in reached && !(screen == "Browse" && it.isRow()) }
        assertEquals(emptyList(), missed.map { it.name() }, "$device $screen: Tab does not get there")
    }

    private fun reach(
        device: Device,
        withKeys: Boolean = !device.isPhone,
    ) = appTest(device) {
        see("Vocabulary")
        check("Decks", withKeys)
        press("Browse")
        wait("the list is read") { model.browse.view != null }
        check("Browse", withKeys)
        press("Statistics")
        see("Hardest cards")
        check("Statistics", withKeys)
        press("Add card")
        see("Deck")
        check("Add card", withKeys)
        if (device.isPhone) press("Close")
        press("Decks")
        press("Settings")
        see("Appearance")
        check("Settings", withKeys)
        press(if (device.isPhone) "Back" else "Decks")
        press("Study Japanese")
        see("Show answer")
        check("Question", withKeys)
        press("Show answer")
        see("Good")
        check("Answer", withKeys)
    }

    @Test
    fun phone() = reach(Device.PHONE)

    @Test
    fun phoneOnItsSide() = reach(Device.PHONE_ON_ITS_SIDE)

    @Test
    fun tablet() = reach(Device.TABLET)

    @Test
    fun tabletTall() = reach(Device.TABLET_TALL)

    @Test
    fun desktop() = reach(Device.DESKTOP)
}

package dev.flashdance.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import dev.flashdance.ui.kit.Heading
import dev.flashdance.ui.kit.IconButton
import dev.flashdance.ui.kit.Rule
import dev.flashdance.ui.kit.Title
import dev.flashdance.ui.res.Res
import dev.flashdance.ui.res.back
import dev.flashdance.ui.res.icon_back
import dev.flashdance.ui.theme.FlashdanceTheme
import dev.flashdance.ui.theme.Layout
import dev.flashdance.ui.theme.LocalSafeArea
import dev.flashdance.ui.theme.Space
import org.jetbrains.compose.resources.stringResource

/** A view that is read from top to bottom. The desktop has its title in a bar, the others above the rest. */
@Composable
internal fun Page(
    title: String,
    section: Dp,
    /** For a view that covers another one, to leave it by touch. */
    onBack: (() -> Unit)? = null,
    /** At the right of the title, for a view without [onBack]. */
    control: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) = Column(Modifier.fillMaxSize()) {
    PageBar(title, onBack, control)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(pagePadding(onBack != null)),
        verticalArrangement = Arrangement.spacedBy(section),
    ) {
        if (onBack == null) PageTitle(title, control)
        content()
    }
}

/** What stays in place while the view is scrolled: the desktop's title, elsewhere one with a way back. */
@Composable
internal fun PageBar(
    title: String,
    onBack: (() -> Unit)? = null,
    control: (@Composable () -> Unit)? = null,
) {
    if (FlashdanceTheme.layout != Layout.DESKTOP) {
        if (onBack != null) BackTitle(title, onBack)
        return
    }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = FlashdanceTheme.metrics.header)
            .padding(
                start = if (onBack == null) Space.l else Space.s,
                end =
                    if (control != null) {
                        Space.m
                    } else if (onBack == null) {
                        Space.l
                    } else {
                        Space.s
                    },
            ),
        horizontalArrangement = Arrangement.spacedBy(Space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) BackButton(onBack)
        Heading(title, if (control == null) Modifier else Modifier.weight(1f))
        control?.invoke()
    }
    Rule(color = FlashdanceTheme.colors.borderDefault)
}

/** On phones and tablets, a title that scrolls with the rest. One with a way back is in [PageBar]. */
@Composable
internal fun PageTitle(
    title: String,
    control: (@Composable () -> Unit)? = null,
) {
    if (FlashdanceTheme.layout == Layout.DESKTOP) return
    if (control == null) return Title(title)
    // Beside each other while both fit; a long name or large text goes below.
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(Space.s),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Title(title)
        control()
    }
}

@Composable
private fun BackTitle(
    title: String,
    onBack: () -> Unit,
) {
    val around = pagePadding()
    val direction = LocalLayoutDirection.current
    // The arrow, not the space to touch around it, is in line with what is below.
    val inset = (FlashdanceTheme.metrics.control - Space.xl) / 2
    Row(
        Modifier.fillMaxWidth().padding(
            start = (around.calculateStartPadding(direction) - inset).coerceAtLeast(Space.none),
            top = around.calculateTopPadding(),
            end = around.calculateEndPadding(direction),
            bottom = Space.s,
        ),
        horizontalArrangement = Arrangement.spacedBy(Space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BackButton(onBack)
        Title(title)
    }
}

@Composable
private fun BackButton(onBack: () -> Unit) =
    IconButton(Res.drawable.icon_back, stringResource(Res.string.back), onBack)

@Composable
internal fun pagePadding(
    /** There is a title with a way back above, which has kept clear of the edge already. */
    isUnderTitle: Boolean = false,
): PaddingValues {
    val metrics = FlashdanceTheme.metrics
    val safe = LocalSafeArea.current
    val hasRoom = isUnderTitle && FlashdanceTheme.layout != Layout.DESKTOP
    val top = if (hasRoom) Space.s else metrics.pageTop
    if (FlashdanceTheme.layout !=
        Layout.PHONE
    ) {
        return PaddingValues(metrics.page, top, metrics.page, metrics.pageTop)
    }
    val side = metrics.page + Space.xs
    return PaddingValues(
        side + safe.left,
        top + (if (hasRoom) Space.none else safe.top),
        side + safe.right,
        Space.xxl,
    )
}

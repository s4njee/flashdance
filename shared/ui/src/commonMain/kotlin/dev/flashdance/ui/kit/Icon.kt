package dev.flashdance.ui.kit

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.unit.Dp
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/** One of the design's line icons. It stands beside words or in a button that has a name, so it has none. */
@Composable
fun Icon(
    icon: DrawableResource,
    size: Dp,
    color: Color,
    modifier: Modifier = Modifier,
) = Image(
    painter = painterResource(icon),
    contentDescription = null,
    modifier = modifier.size(size),
    colorFilter = ColorFilter.tint(color),
)

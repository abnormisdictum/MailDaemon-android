package io.github.abnormisdictum.maildaemon.ui

import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import kotlinx.coroutines.flow.map

// What a screen's size decides, by Material 3's window sizes. The window
// counts, not the device: a tablet's split screen can be as narrow as a phone.

/** Folders, list and message side by side: how wide the list is, what separates it, and whether the folders fit too. */
data class Panes(val list: Dp, val gap: Dp = 1.dp, val folders: Boolean = false)

/** Where a fold divides the window into a left and a right half. */
data class Hinge(val left: Dp, val right: Dp)

/** The panes a window has room for, or null when it shows one screen at a time. */
fun panesFor(size: DpSize, hinge: Hinge? = null): Panes? = when {
    hinge != null && hinge.left >= 280.dp && size.width - hinge.right >= 280.dp -> Panes(hinge.left, hinge.right - hinge.left)
    size.width < 840.dp || isShort(size) -> null
    else -> Panes(list = if (size.width >= 1600.dp) 412.dp else 360.dp, folders = size.width >= 1200.dp)
}

/** A phone on its side, or half of a split screen: there is no height to spare for bars. */
fun isShort(size: DpSize): Boolean = size.height < 480.dp

@Composable
fun windowSize(): DpSize {
    val px = LocalWindowInfo.current.containerSize
    return with(LocalDensity.current) { DpSize(px.width.toDp(), px.height.toDp()) }
}

/** The fold of a half-open or two-screen device, when it runs from top to bottom. */
@Composable
fun rememberHinge(): Hinge? {
    val activity = LocalContext.current as? Activity ?: return null
    val folds = remember(activity) {
        WindowInfoTracker.getOrCreate(activity).windowLayoutInfo(activity).map { info ->
            info.displayFeatures.filterIsInstance<FoldingFeature>()
                .firstOrNull { it.isSeparating && it.orientation == FoldingFeature.Orientation.VERTICAL }?.bounds
        }
    }
    val fold by folds.collectAsState(null)
    return with(LocalDensity.current) { fold?.let { Hinge(it.left.toDp(), it.right.toDp()) } }
}

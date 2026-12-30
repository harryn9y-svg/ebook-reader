package com.ann.ebookreader.ui.common

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val ACTION = 72.dp

/** A row that is swiped to the left to uncover [count] actions over its right end. Swiping only ever shows them. */
@Composable
fun SwipeRow(
    open: Boolean,
    onOpen: (Boolean) -> Unit,
    count: Int,
    actions: @Composable RowScope.() -> Unit,
    content: @Composable () -> Unit,
) {
    val width = with(LocalDensity.current) { (ACTION * count).toPx() }
    val scope = rememberCoroutineScope()
    val shown = remember { Animatable(0f) }
    val visible by remember { derivedStateOf { shown.value > 0f } }
    LaunchedEffect(open, width) { shown.animateTo(if (open) width else 0f, tween(180)) }
    Box(
        Modifier.clipToBounds().draggable(
            state = rememberDraggableState { delta ->
                scope.launch { shown.snapTo((shown.value - delta).coerceIn(0f, width)) }
            },
            orientation = Orientation.Horizontal,
            // Closes the row that was open before this one.
            onDragStarted = { if (!open) onOpen(false) },
            onDragStopped = {
                val opens = shown.value > if (open) width * 2 / 3 else width / 3
                if (opens != open) onOpen(opens) else scope.launch { shown.animateTo(if (open) width else 0f, tween(180)) }
            },
        ),
    ) {
        content()
        if (visible) {
            Box(Modifier.matchParentSize(), contentAlignment = Alignment.CenterEnd) {
                Row(
                    modifier = Modifier.offset { IntOffset((width - shown.value).roundToInt(), 0) }.width(ACTION * count).fillMaxHeight(),
                    content = actions,
                )
            }
        }
    }
}

/** [label] is for screen readers and tests. */
@Composable
fun RowScope.SwipeAction(@DrawableRes icon: Int, label: String, background: Color, iconSize: Dp, onClick: () -> Unit) = Box(
    modifier = Modifier.weight(1f).fillMaxHeight().background(background).clickable(role = Role.Button, onClick = onClick),
    contentAlignment = Alignment.Center,
) {
    Icon(painterResource(icon), label, Modifier.size(iconSize), tint = Color.White)
}

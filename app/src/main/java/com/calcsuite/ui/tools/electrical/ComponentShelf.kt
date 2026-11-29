package com.calcsuite.ui.tools.electrical

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.calcsuite.R
import com.calcsuite.engine.electrical.ComponentKind
import kotlin.math.abs

/** Compact, horizontally scrolling component shelf with tap-place and vertical drag. */
@Composable
fun ComponentShelf(
    onPick: (ComponentKind) -> Unit,
    onDragStart: (ComponentKind, Offset) -> Unit,
    onDrag: (ComponentKind, Offset) -> Unit,
    onDragEnd: (ComponentKind, Offset) -> Unit,
    onDragCancel: () -> Unit,
    onInfo: (ComponentKind) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier
            .fillMaxWidth()
            .testTag("component_shelf"),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(ComponentKind.entries, key = { it.name }) { kind ->
            ShelfCard(
                kind = kind,
                onPick = onPick,
                onDragStart = onDragStart,
                onDrag = onDrag,
                onDragEnd = onDragEnd,
                onDragCancel = onDragCancel,
                onInfo = onInfo,
            )
        }
    }
}

@Composable
private fun ShelfCard(
    kind: ComponentKind,
    onPick: (ComponentKind) -> Unit,
    onDragStart: (ComponentKind, Offset) -> Unit,
    onDrag: (ComponentKind, Offset) -> Unit,
    onDragEnd: (ComponentKind, Offset) -> Unit,
    onDragCancel: () -> Unit,
    onInfo: (ComponentKind) -> Unit,
) {
    var root by remember { mutableStateOf(Offset.Zero) }
    val currentPick by rememberUpdatedState(onPick)
    val currentStart by rememberUpdatedState(onDragStart)
    val currentDrag by rememberUpdatedState(onDrag)
    val currentEnd by rememberUpdatedState(onDragEnd)
    val currentCancel by rememberUpdatedState(onDragCancel)
    val currentInfo by rememberUpdatedState(onInfo)
    val label = stringResource(ComponentCatalog.metadata(kind).info.shortLabelRes)
    val infoDescription = stringResource(R.string.tools_electrical_component_info_cd, label)

    Box(Modifier.width(88.dp).height(72.dp)) {
        Surface(
            modifier = Modifier
                .width(88.dp)
                .height(72.dp)
                .testTag("shelf_card_${kind.name}")
                .onGloballyPositioned { root = it.positionInRoot() }
                .pointerInput(kind) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val pointerId = down.id
                        var direction = DirectionLock.UNDECIDED
                        var started = false
                        var finalPosition = down.position
                        var cancelled = false
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.changes.count { it.pressed } > 1) {
                                if (started) currentCancel()
                                cancelled = true
                                break
                            }
                            val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                            finalPosition = change.position
                            if (!change.pressed) break
                            if (!change.positionChanged()) continue
                            val delta = change.position - down.position
                            if (direction == DirectionLock.UNDECIDED && delta.getDistance() > viewConfiguration.touchSlop) {
                                direction = if (abs(delta.y) > abs(delta.x)) DirectionLock.VERTICAL else DirectionLock.HORIZONTAL
                            }
                            if (direction == DirectionLock.VERTICAL) {
                                if (!started) {
                                    started = true
                                    currentStart(kind, root + change.position)
                                }
                                currentDrag(kind, root + change.position)
                                change.consume()
                            }
                        }
                        if (!cancelled) {
                            when {
                                started -> currentEnd(kind, root + finalPosition)
                                direction == DirectionLock.UNDECIDED -> currentPick(kind)
                            }
                        }
                    }
                }
                .semantics {
                    role = Role.Button
                    onClick(label = label) {
                        currentPick(kind)
                        true
                    }
                },
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(
                Modifier.padding(top = 5.dp, bottom = 5.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                CircuitSymbolThumbnail(kind)
                Text(
                    label,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
        IconButton(
            onClick = { currentInfo(kind) },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(30.dp)
                .testTag("shelf_info_${kind.name}"),
        ) {
            Icon(
                Icons.Filled.Info,
                contentDescription = infoDescription,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

private enum class DirectionLock { UNDECIDED, HORIZONTAL, VERTICAL }

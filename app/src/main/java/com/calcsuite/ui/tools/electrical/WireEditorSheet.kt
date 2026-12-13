package com.calcsuite.ui.tools.electrical

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.calcsuite.R
import com.calcsuite.core.Num
import com.calcsuite.engine.electrical.Circuit
import com.calcsuite.engine.electrical.CircuitGeometry
import com.calcsuite.engine.electrical.CircuitPoint
import com.calcsuite.engine.electrical.CircuitWire
import com.calcsuite.engine.electrical.OrthogonalWireRouter
import com.calcsuite.engine.electrical.WirePathOrthogonalizer
import com.calcsuite.engine.electrical.WireRoute
import com.calcsuite.engine.electrical.WireRouteMode
import com.calcsuite.engine.electrical.WireRouteResolver
import com.calcsuite.engine.electrical.WireRouting
import com.calcsuite.ui.components.InfoNote
import com.calcsuite.ui.components.rememberBackground
import com.calcsuite.ui.components.NumberField
import com.calcsuite.ui.components.SegmentedChoice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

/** Automatic/manual route editor with ordered, orthogonal waypoint fields. */
@Composable
fun WireEditorSheet(
    wire: CircuitWire,
    circuit: Circuit,
    onApply: (WireRoute?, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    // 16-F19: resolve off the main thread (was synchronous in composition,
    // janking sheet opens on large boards). Until it lands the manual
    // bend list starts empty and populates from this when the user
    // switches to Manual, which is minutes later in practice.
    val resolved = rememberBackground(wire.id to circuit) {
        WireRouteResolver.resolveWire(wire, circuit).orEmpty()
    }.orEmpty()
    val scope = rememberCoroutineScope()
    var routing by remember(wire.id) { mutableStateOf(false) }
    var mode by remember(wire.id) { mutableStateOf(wire.route?.mode ?: WireRouteMode.AUTO) }
    var waypoints by remember(wire.id) {
        mutableStateOf(resolved.drop(1).dropLast(1).map { WaypointText(it.x.toString(), it.y.toString()) })
    }
    var errorRes by remember(wire.id) { mutableStateOf<Int?>(null) }
    var automaticRoute by remember(wire.id) { mutableStateOf<WireRoute?>(null) }
    var tieBreakVariant by remember(wire.id) { mutableIntStateOf(0) }
    val manualRoute = remember(mode, waypoints, circuit, wire.id) { buildManualRoute(wire, circuit, waypoints) }
    val warning = manualRoute?.let { route -> manualRouteWarning(circuit, wire, route) } == true

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.tools_electrical_wire_editor_title, wire.id)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SegmentedChoice(
                    label = stringResource(R.string.tools_electrical_route_mode),
                    options = listOf(
                        WireRouteMode.AUTO to stringResource(R.string.tools_electrical_route_automatic),
                        WireRouteMode.MANUAL to stringResource(R.string.tools_electrical_route_manual),
                    ),
                    selected = mode,
                    onSelect = { selected ->
                        if (selected == WireRouteMode.MANUAL && mode != WireRouteMode.MANUAL) {
                            waypoints = resolved.drop(1).dropLast(1).map { WaypointText(it.x.toString(), it.y.toString()) }
                        }
                        mode = selected
                        errorRes = null
                    },
                )
                Text(
                    stringResource(
                        if (mode == WireRouteMode.AUTO) R.string.tools_electrical_route_auto_help
                        else R.string.tools_electrical_route_manual_help,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (mode == WireRouteMode.MANUAL) {
                    for (index in waypoints.indices) {
                        val point = waypoints[index]
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NumberField(
                                label = stringResource(R.string.tools_electrical_waypoint_x, index + 1),
                                value = point.x,
                                onValueChange = { updated ->
                                    waypoints = waypoints.toMutableList().also { it[index] = point.copy(x = updated) }
                                    errorRes = null
                                },
                                modifier = Modifier.weight(1f),
                            )
                            NumberField(
                                label = stringResource(R.string.tools_electrical_waypoint_y, index + 1),
                                value = point.y,
                                onValueChange = { updated ->
                                    waypoints = waypoints.toMutableList().also { it[index] = point.copy(y = updated) }
                                    errorRes = null
                                },
                                modifier = Modifier.weight(1f),
                            )
                            // 16-F19: per-bend delete (was dropLast only,
                            // so a middle bend could not be removed).
                            IconButton(
                                onClick = {
                                    waypoints = waypoints.filterIndexed { i, _ -> i != index }
                                    errorRes = null
                                },
                            ) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.tools_electrical_remove_bend),
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            onClick = {
                                val points = manualRoute?.points ?: resolved
                                val bend = newBendPoint(points)
                                waypoints = waypoints + WaypointText(bend.x.toString(), bend.y.toString())
                            },
                            enabled = waypoints.size < WireRouting.MAX_POINTS_PER_WIRE - 2,
                        ) {
                            Text(stringResource(R.string.tools_electrical_add_bend))
                        }
                        TextButton(
                            onClick = { waypoints = waypoints.dropLast(1) },
                            enabled = waypoints.isNotEmpty(),
                        ) {
                            Text(stringResource(R.string.tools_electrical_remove_bend))
                        }
                    }
                    if (warning) {
                        InfoNote(stringResource(R.string.tools_electrical_manual_route_warning))
                    }
                } else {
                    TextButton(
                        onClick = {
                            val variant = tieBreakVariant + 1
                            tieBreakVariant = variant
                            routing = true
                            scope.launch {
                                val route = withContext(Dispatchers.Default) { rerouteWire(wire, circuit, variant) }
                                automaticRoute = route
                                errorRes = if (route == null) R.string.tools_electrical_route_failed else null
                                routing = false
                            }
                        },
                        enabled = !routing,
                    ) {
                        Text(stringResource(R.string.tools_electrical_reroute))
                    }
                }
                errorRes?.let { InfoNote(stringResource(it)) }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (mode == WireRouteMode.MANUAL) {
                        val route = manualRoute
                        if (route == null) {
                            errorRes = R.string.tools_electrical_route_invalid
                        } else {
                            onApply(route, tieBreakVariant)
                        }
                    } else {
                        routing = true
                        scope.launch {
                            val route = automaticRoute ?: withContext(Dispatchers.Default) {
                                rerouteWire(wire, circuit, tieBreakVariant)
                            }
                            if (route == null) {
                                errorRes = R.string.tools_electrical_route_failed
                            } else {
                                onApply(route, tieBreakVariant)
                            }
                            routing = false
                        }
                    }
                },
                enabled = !routing && (mode == WireRouteMode.AUTO || manualRoute != null),
            ) {
                Text(stringResource(R.string.tools_electrical_apply))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.tools_electrical_cancel))
            }
        },
    )
}

private data class WaypointText(val x: String, val y: String)

private fun buildManualRoute(wire: CircuitWire, circuit: Circuit, waypoints: List<WaypointText>): WireRoute? {
    val from = CircuitGeometry.terminalPoint(circuit, wire.from) ?: return null
    val to = CircuitGeometry.terminalPoint(circuit, wire.to) ?: return null
    val bends = waypoints.map {
        val x = Num.parseOrNull(it.x)?.toDouble()?.takeIf(Double::isFinite) ?: return null
        val y = Num.parseOrNull(it.y)?.toDouble()?.takeIf(Double::isFinite) ?: return null
        CircuitPoint(CircuitGeometry.snap(x), CircuitGeometry.snap(y))
    }
    val points = WirePathOrthogonalizer.orthogonalizeOrNull(
        listOf(CircuitPoint(from.first, from.second)) + bends + CircuitPoint(to.first, to.second),
    ) ?: return null
    return WireRoute(WireRouteMode.MANUAL, points)
}

private fun rerouteWire(wire: CircuitWire, circuit: Circuit, tieBreakVariant: Int): WireRoute? =
    OrthogonalWireRouter.route(
        circuit = circuit,
        from = wire.from,
        to = wire.to,
        options = OrthogonalWireRouter.Options(tieBreakVariant = tieBreakVariant),
    )

private fun newBendPoint(points: List<CircuitPoint>): CircuitPoint {
    if (points.size < 2) return CircuitPoint(0.0, 0.0)
    var bestIndex = 0
    var bestLength = -1.0
    for (index in 1 until points.size) {
        val a = points[index - 1]
        val b = points[index]
        val length = abs(a.x - b.x) + abs(a.y - b.y)
        if (length > bestLength) {
            bestLength = length
            bestIndex = index
        }
    }
    val a = points[bestIndex - 1]
    val b = points[bestIndex]
    val middle = CircuitPoint(
        CircuitGeometry.snap(a.x / 2.0 + b.x / 2.0),
        CircuitGeometry.snap(a.y / 2.0 + b.y / 2.0),
    )
    return when {
        a.y == b.y -> middle.copy(y = CircuitGeometry.snap(middle.y + CircuitGeometry.GRID * 2.0))
        a.x == b.x -> middle.copy(x = CircuitGeometry.snap(middle.x + CircuitGeometry.GRID * 2.0))
        else -> middle
    }
}

private fun manualRouteWarning(circuit: Circuit, wire: CircuitWire, route: WireRoute): Boolean {
    val endpointIds = setOf(wire.from.componentId, wire.to.componentId)
    return circuit.components.any { component ->
        component.id !in endpointIds && WireRouting.polylineIntersectsBounds(
            route.points,
            CircuitGeometry.componentBounds(component),
        )
    }
}

package com.calcsuite.ui.tools.electrical

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.calcsuite.R
import com.calcsuite.engine.electrical.Circuit
import com.calcsuite.engine.electrical.CircuitComponent
import com.calcsuite.engine.electrical.CircuitWire
import com.calcsuite.engine.electrical.ComponentKind
import com.calcsuite.engine.electrical.ComponentResult
import com.calcsuite.engine.electrical.TerminalRef
import com.calcsuite.engine.electrical.WireRouteMaintenance

/** Read-only education for a catalog kind, with a real programmatic Circuit example. */
@Composable
fun ComponentInfoSheet(
    kind: ComponentKind,
    result: ComponentResult? = null,
    onDismiss: () -> Unit,
) {
    val metadata = remember(kind) { ComponentCatalog.metadata(kind) }
    val info = metadata.info
    val example = remember(kind) { miniCircuit(kind) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(info.titleRes)) },
        text = {
            val propertyLines = mutableListOf<String>()
            for (field in metadata.fields) {
                if (field.id == ComponentFieldId.LABEL) continue
                val unit = field.unitSymbol?.let { " ($it)" }.orEmpty()
                propertyLines.add("${stringResource(field.labelRes)}$unit")
            }
            val propertyText = propertyLines.joinToString("\n").ifBlank {
                stringResource(R.string.electrical_info_no_editable_value)
            }
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                InfoSection(stringResource(R.string.electrical_info_definition), stringResource(info.definitionRes))
                InfoSection(stringResource(R.string.electrical_info_use), stringResource(info.useRes))
                InfoSection(stringResource(R.string.electrical_info_terminals), stringResource(info.terminalsRes))
                InfoSection(stringResource(R.string.electrical_info_properties), propertyText)
                InfoSection(stringResource(R.string.electrical_info_dc_behavior), stringResource(info.dcBehaviorRes))
                InfoSection(stringResource(R.string.electrical_info_formulas), info.formula)
                InfoSection(stringResource(R.string.electrical_info_tip), stringResource(info.tipRes))
                InfoSection(stringResource(R.string.electrical_info_limitation), stringResource(info.limitationRes))
                if (result != null) {
                    InfoSection(
                        stringResource(R.string.electrical_info_current_values),
                        stringResource(R.string.tools_electrical_now_values, result.voltage, result.current, result.power),
                    )
                }
                Text(
                    stringResource(info.exampleCaptionRes),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                CircuitPreview(
                    circuit = example,
                    height = 150.dp,
                    showTerminals = true,
                    testTag = "component_info_example",
                )
                Text(
                    stringResource(R.string.tools_electrical_static_dc_scope),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.tools_electrical_close))
            }
        },
    )
}

@Composable
private fun InfoSection(title: String, body: String) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        Text(body, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Builds ordinary models only; no UI-only pseudo-components or hand-drawn example. */
private fun miniCircuit(kind: ComponentKind): Circuit {
    val source = ComponentCatalog.defaultComponent(ComponentKind.VOLTAGE_SOURCE, "V1", "V1", -120.0, -40.0)
        .copy(rotationDegrees = 270.0)
    val resistor = ComponentCatalog.defaultComponent(ComponentKind.RESISTOR, "R1", "R1", -30.0, 5.0)
    val ground = ComponentCatalog.defaultComponent(ComponentKind.GROUND, "GND", "GND", -120.0, -140.0)
    val components = mutableListOf(source, resistor, ground)
    val wires = mutableListOf(
        wire("w1", "V1", 0, "R1", 0),
        wire("w2", "R1", 1, "V1", 1),
        wire("w3", "V1", 1, "GND", 0),
    )

    // The resistor caption describes exactly one resistor, a source and the
    // ground return. The three-part loop above already is that circuit; adding
    // a second resistor below would contradict the caption.
    if (kind == ComponentKind.RESISTOR ||
        kind == ComponentKind.VOLTAGE_SOURCE ||
        kind == ComponentKind.GROUND
    ) {
        return WireRouteMaintenance.routeAllAutomatic(Circuit(components, wires))
    }

    if (kind == ComponentKind.CURRENT_SOURCE) {
        components.clear()
        components.add(ComponentCatalog.defaultComponent(kind, "I1", "I1", -120.0, -40.0).copy(rotationDegrees = 270.0))
        components.add(resistor)
        components.add(ground)
        wires.clear()
        wires.add(wire("w1", "I1", 0, "R1", 0))
        wires.add(wire("w2", "R1", 1, "I1", 1))
        wires.add(wire("w3", "I1", 1, "GND", 0))
        return WireRouteMaintenance.routeAllAutomatic(Circuit(components, wires))
    }

    val parallel = kind == ComponentKind.CAPACITOR || kind == ComponentKind.VOLTMETER
    val targetId = if (kind == ComponentKind.RESISTOR) "R2" else "${kind.prefix}1"
    val target = ComponentCatalog.defaultComponent(kind, targetId, targetId, if (parallel) -30.0 else 70.0, if (parallel) -75.0 else 5.0)
    components.add(target)
    if (parallel) {
        wires.add(wire("w4", "R1", 0, target.id, 0))
        wires.add(wire("w5", target.id, 1, "R1", 1))
    } else {
        wires[1] = wire("w2", "R1", 1, target.id, 0)
        wires.add(wire("w4", target.id, 1, "V1", 1))
    }
    return WireRouteMaintenance.routeAllAutomatic(Circuit(components, wires))
}

private fun wire(id: String, from: String, fromIndex: Int, to: String, toIndex: Int) =
    CircuitWire(id, TerminalRef(from, fromIndex), TerminalRef(to, toIndex))

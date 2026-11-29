package com.calcsuite.ui.tools.electrical

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.calcsuite.R
import com.calcsuite.engine.electrical.Circuit
import com.calcsuite.engine.electrical.ComponentResult
import com.calcsuite.engine.electrical.WireRouteMaintenance
import com.calcsuite.ui.components.rememberBackground

/** A read-only circuit fitted to the available thumbnail area. */
@Composable
fun CircuitPreview(
    circuit: Circuit,
    modifier: Modifier = Modifier,
    results: Map<String, ComponentResult> = emptyMap(),
    valueLabels: Map<String, String> = emptyMap(),
    showValues: Boolean = false,
    showTerminals: Boolean = false,
    height: androidx.compose.ui.unit.Dp = 280.dp,
    testTag: String = "circuit_preview",
) {
    var size by remember { androidx.compose.runtime.mutableStateOf(IntSize.Zero) }
    val style = rememberCircuitRenderStyle()
    val measurer = rememberTextMeasurer()
    val description = stringResource(R.string.tools_electrical_circuit_preview_cd)
    val resolved = rememberBackground(circuit) { WireRouteMaintenance.resolveAll(circuit) }.orEmpty()
    val routes = remember(circuit, resolved) { routesForDisplay(circuit, resolved) }
    val transform = remember(circuit, routes, size) {
        fittedCircuitTransform(
            circuit,
            size.width.toFloat(),
            size.height.toFloat(),
            padding = 30f,
            routes = routes,
        )
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .testTag(testTag)
            .semantics { contentDescription = description },
        shape = RoundedCornerShape(16.dp),
        color = style.background,
        tonalElevation = 0.dp,
    ) {
        Canvas(
            Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(16.dp))
                .onSizeChanged { size = it },
        ) {
            drawCircuit(
                circuit = circuit,
                transform = transform.copy(width = size.width.toFloat(), height = size.height.toFloat()),
                style = style,
                textMeasurer = measurer,
                results = results,
                valueLabels = valueLabels,
                showValues = showValues,
                showTerminals = showTerminals,
                routes = routes,
            )
        }
    }
}

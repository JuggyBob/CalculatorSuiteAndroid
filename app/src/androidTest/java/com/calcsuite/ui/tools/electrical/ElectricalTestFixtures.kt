package com.calcsuite.ui.tools.electrical

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.test.platform.app.InstrumentationRegistry
import com.calcsuite.AppContainer
import com.calcsuite.data.ToolRegistry
import com.calcsuite.engine.electrical.Circuit
import com.calcsuite.engine.electrical.CircuitCodec
import com.calcsuite.engine.electrical.CircuitComponent
import com.calcsuite.engine.electrical.CircuitGeometry
import com.calcsuite.engine.electrical.TerminalRef
import com.calcsuite.ui.LocalApp
import com.calcsuite.ui.tools.HistoryRecorder
import com.calcsuite.ui.tools.ToolArgs
import kotlinx.coroutines.runBlocking
import java.math.BigDecimal

internal const val ELECTRICAL_TOOL_ID = "other.electrical_circuits"

internal fun electricalArgs(circuit: Circuit? = null): ToolArgs = ToolArgs(
    tool = ToolRegistry.byId(ELECTRICAL_TOOL_ID)!!,
    favorite = false,
    onBack = {},
    onToggleFavorite = {},
    onRecord = HistoryRecorder { _, _, _ -> Unit },
    onOpenTool = {},
    prefillValues = if (circuit == null) emptyMap() else mapOf("circuit" to CircuitCodec.encode(circuit)),
)

internal fun electricalContainer(): AppContainer =
    AppContainer(InstrumentationRegistry.getInstrumentation().targetContext.applicationContext)

internal fun clearCircuitRepository(container: AppContainer) {
    runBlocking { container.circuits.clear(ELECTRICAL_TOOL_ID) }
}

/** Preset keys are separate from the current circuit, so tests clear both. */
internal fun clearPresetRepository(container: AppContainer) {
    runBlocking { container.circuitPresets.clear() }
}

internal fun ComposeContentTestRule.setElectricalContent(args: ToolArgs, container: AppContainer) {
    setContent {
        CompositionLocalProvider(LocalApp provides container) {
            ElectricalCircuitsScreen(args)
        }
    }
}

internal fun ComposeTestRule.openCircuitEditor() {
    onNodeWithTag("edit_circuit_button").performClick()
    waitUntil { onNodeWithTag("circuit_editor").isDisplayed() }
}

internal fun ComposeTestRule.waitForSelectionToolbar() {
    waitUntil(5_000) { onNodeWithTag("selection_toolbar").isDisplayed() }
}

/** A source and resistor at known positions, joined by nothing. */
internal fun twoTerminalCircuit(): Circuit {
    val source = CircuitComponent(
        id = "V1",
        kind = com.calcsuite.engine.electrical.ComponentKind.VOLTAGE_SOURCE,
        label = "V1",
        x = -120.0,
        y = -40.0,
        rotationDegrees = 270.0,
        voltage = BigDecimal("12"),
    )
    val resistor = CircuitComponent(
        id = "R1",
        kind = com.calcsuite.engine.electrical.ComponentKind.RESISTOR,
        label = "R1",
        x = -30.0,
        y = 5.0,
        resistance = BigDecimal("100"),
    )
    val ground = CircuitComponent(
        id = "GND",
        kind = com.calcsuite.engine.electrical.ComponentKind.GROUND,
        label = "GND",
        x = -120.0,
        y = -140.0,
    )
    return Circuit(components = listOf(source, resistor, ground))
}

/** Converts world points to canvas-local screen points using the editor's initial viewport. */
private fun ComposeTestRule.localPoint(x: Double, y: Double): Offset {
    val bounds = onNodeWithTag("circuit_canvas").fetchSemanticsNode().boundsInRoot
    val zoom = 0.5
    return Offset(
        bounds.width / 2f + (x / zoom).toFloat(),
        bounds.height / 2f - (y / zoom).toFloat(),
    )
}

internal fun ComposeTestRule.terminalLocalPoint(circuit: Circuit, terminal: TerminalRef): Offset {
    val world = CircuitGeometry.terminalPoint(circuit, terminal) ?: error("Missing terminal $terminal")
    return localPoint(world.first, world.second)
}

internal fun ComposeTestRule.componentLocalPoint(component: CircuitComponent): Offset =
    localPoint(component.x, component.y)

internal fun ignoreTimeout(block: () -> Unit) {
    try {
        block()
    } catch (_: ComposeTimeoutException) {
        // Test-only helper; assertions decide pass/fail, not the wait itself.
    }
}

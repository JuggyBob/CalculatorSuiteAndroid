package com.calcsuite.ui.tools.electrical

import androidx.compose.runtime.mutableStateListOf
import com.calcsuite.engine.electrical.CircuitComponent
import com.calcsuite.engine.electrical.ComponentKind
import com.calcsuite.engine.electrical.TerminalRef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.math.BigDecimal

/** Batch L electrical Low findings (slices 16): pure logic + source seams. */
class BatchLElectricalTest {

    private fun sourceRoot(): File {
        val inModule = File("src/main/java/com/calcsuite")
        return if (inModule.isDirectory) inModule else File("../app/src/main/java/com/calcsuite")
    }

    private fun source(path: String): String = File(sourceRoot(), path).readText()

    // 16-F16: a blank/invalid row must not silently shrink the circuit.
    @Test
    fun resistorListAllValid16_F16() {
        val values = allResistorValuesOrNull(
            listOf(ResistorInput("R1", "100"), ResistorInput("R2", "200.5")),
        )
        assertNotNull(values)
        assertEquals(2, values!!.size)
        assertEquals(BigDecimal("100"), values[0].second)
    }

    @Test
    fun resistorListAnyBlankOrInvalid16_F16() {
        assertNull(allResistorValuesOrNull(listOf(ResistorInput("R1", "100"), ResistorInput("R2", ""))))
        assertNull(allResistorValuesOrNull(listOf(ResistorInput("R1", "abc"))))
        assertNull(allResistorValuesOrNull(emptyList()))
    }

    // 16-F12: mixed-tree token encoding round-trips, nested groups included.
    @Test
    fun networkEncodeDecodeRoundTrip16_F12() {
        val tree = listOf(
            NetworkResistor("R1", "100"),
            NetworkGroup(
                "G1",
                GroupKind.PARALLEL,
                mutableStateListOf(
                    NetworkResistor("R2", "200"),
                    NetworkGroup(
                        "G2",
                        GroupKind.SERIES,
                        mutableStateListOf(NetworkResistor("R3", "300")),
                    ),
                ),
            ),
        )
        val decoded = decodeNetworkItems(encodeNetworkItems(tree))
        assertEquals(encodeNetworkItems(tree), encodeNetworkItems(decoded))
    }

    @Test
    fun networkDecodeToleratesTruncatedTokens16_F12() {
        val decoded = decodeNetworkItems(listOf("R", "R1"))
        assertTrue(decoded.isEmpty())
        val partial = decodeNetworkItems(listOf("R", "R1", "100", "X", "R", "R2", "200"))
        assertEquals(2, partial.size)
        assertTrue(partial[0] is NetworkResistor)
    }

    // 16-F18: required enforced, and every invalid field is reported.
    @Test
    fun blankRequiredAndLabelCollectBothErrors16_F18() {
        val component = CircuitComponent(
            id = "R1",
            kind = ComponentKind.RESISTOR,
            label = "R1",
            resistance = BigDecimal("100"),
        )
        val draft = ComponentDraft(
            label = "",
            switchClosed = true,
            values = mapOf(ComponentFieldId.RESISTANCE to ComponentFieldDraft(text = "")),
        )
        val result = ComponentCatalog.apply(component, draft, emptyList())
        assertTrue(result is ComponentDraftResult.Invalid)
        val errors = (result as ComponentDraftResult.Invalid).errors.map { it.first }
        assertTrue(ComponentFieldId.LABEL in errors)
        assertTrue(ComponentFieldId.RESISTANCE in errors)
    }

    @Test
    fun validDraftStillApplies16_F18() {
        val component = CircuitComponent(
            id = "R1",
            kind = ComponentKind.RESISTOR,
            label = "R1",
            resistance = BigDecimal("100"),
        )
        val draft = ComponentDraft(
            label = "R9",
            switchClosed = true,
            values = mapOf(ComponentFieldId.RESISTANCE to ComponentFieldDraft(text = "47")),
        )
        val result = ComponentCatalog.apply(component, draft, emptyList())
        assertTrue(result is ComponentDraftResult.Valid)
        assertEquals(BigDecimal("47"), (result as ComponentDraftResult.Valid).component.resistance)
    }

    // 16-F21: wire selections survive the legacy facade projection.
    @Test
    fun legacyFacadeKeepsWireSelection16_F21() {
        var state = CircuitEditor.addComponent(CircuitEditorState(), ComponentKind.RESISTOR, -100.0, 0.0)
        state = CircuitEditor.addComponent(state, ComponentKind.RESISTOR, 200.0, 0.0)
        state = CircuitEditor.addWire(state, TerminalRef("R1", 1), TerminalRef("R2", 0))
        assertNotNull(state.selected)
        assertNotNull(state.circuit.wire(state.selected!!))
    }

    @Test
    fun selectionToolbarWraps16_F10() {
        val toolbar = source("ui/tools/electrical/SelectionToolbar.kt")
        assertTrue(toolbar.contains("FlowRow"))
        assertFalse(toolbar.contains("horizontalScroll"))
    }

    @Test
    fun outOfCanvasDropFallsBackToPlacing16_F14() {
        val screen = source("ui/tools/electrical/CircuitEditorScreen.kt")
        val start = screen.indexOf("onDragEnd = { kind, position ->")
        assertTrue(start >= 0)
        val block = screen.substring(start, minOf(screen.length, start + 3000))
        assertTrue(block.contains("Placing(kind)"))
    }

    @Test
    fun ohmsDiagramInsertsMarginInsideCanvas16_F15() {
        val panel = source("ui/tools/electrical/OhmsLawPanel.kt")
        assertTrue(panel.contains("val margin = 28.dp.toPx()"))
        assertFalse(panel.contains(".padding(28.dp)"))
    }

    @Test
    fun wireApplyUsesSheetRouteAndPerBendDelete16_F19() {
        val sheet = source("ui/tools/electrical/WireEditorSheet.kt")
        assertTrue(sheet.contains("filterIndexed"))
        val screen = source("ui/tools/electrical/CircuitEditorScreen.kt")
        assertTrue(screen.contains("existing.copy(route = route)"))
    }

    @Test
    fun exampleReplaceConfirmAndNoDotLeader16_F20_F21() {
        val screen = source("ui/tools/electrical/ElectricalCircuitsScreen.kt")
        assertTrue(screen.contains("exampleToApply"))
        assertTrue(screen.contains("example_replace_dialog"))
        assertFalse(screen.contains("fun DotLeader"))
    }
}

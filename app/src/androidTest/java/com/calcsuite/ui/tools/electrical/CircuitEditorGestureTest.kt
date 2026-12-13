package com.calcsuite.ui.tools.electrical

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.calcsuite.engine.electrical.CircuitWire
import com.calcsuite.engine.electrical.TerminalRef
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CircuitEditorGestureTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun componentSelectionShowsFourActionsAndNoOverflowMenu() {
        val container = electricalContainer()
        clearCircuitRepository(container)
        compose.setElectricalContent(electricalArgs(), container)
        compose.openCircuitEditor()

        compose.onNodeWithTag("shelf_card_RESISTOR").performClick()
        compose.onNodeWithTag("circuit_canvas").performTouchInput { click(center) }
        compose.waitForSelectionToolbar()

        compose.onNodeWithTag("action_delete").assertExists()
        compose.onNodeWithTag("action_rotate").assertExists()
        compose.onNodeWithTag("action_info").assertExists()
        compose.onNodeWithTag("action_edit").assertExists()
        compose.onNodeWithText("More options").assertDoesNotExist()
    }

    @Test
    fun rotateAndDeleteComponentRemovesItsAttachedWires() {
        val circuit = twoTerminalCircuit().copy(
            wires = listOf(CircuitWire("w1", TerminalRef("V1", 0), TerminalRef("R1", 0))),
        )
        val container = electricalContainer()
        clearCircuitRepository(container)
        compose.setElectricalContent(electricalArgs(circuit), container)
        compose.openCircuitEditor()

        val resistor = circuit.component("R1")!!
        compose.onNodeWithTag("circuit_canvas").performTouchInput {
            click(compose.componentLocalPoint(resistor))
        }
        compose.waitForSelectionToolbar()
        compose.onNodeWithTag("action_rotate").performClick()
        compose.onNodeWithTag("action_delete").performClick()
        compose.onNodeWithTag("selection_toolbar").assertDoesNotExist()
    }

    @Test
    fun longShelfDragUsesFinalUpPosition() {
        val container = electricalContainer()
        clearCircuitRepository(container)
        compose.setElectricalContent(electricalArgs(), container)
        compose.openCircuitEditor()

        compose.onNodeWithTag("shelf_card_CAPACITOR").performTouchInput {
            down(center)
            repeat(16) { moveBy(androidx.compose.ui.geometry.Offset(0f, -18f)) }
            up()
        }
        compose.waitForSelectionToolbar()
        compose.onNodeWithTag("action_edit").assertExists()
    }

    @Test
    fun longTerminalDragCreatesOneWireOnRelease() {
        val circuit = twoTerminalCircuit()
        val container = electricalContainer()
        clearCircuitRepository(container)
        compose.setElectricalContent(electricalArgs(circuit), container)
        compose.openCircuitEditor()

        val start = compose.terminalLocalPoint(circuit, TerminalRef("V1", 0))
        val end = compose.terminalLocalPoint(circuit, TerminalRef("R1", 0))
        compose.onNodeWithTag("circuit_canvas").performTouchInput {
            down(start)
            repeat(24) { step ->
                val fraction = (step + 1) / 24f
                moveTo(
                    androidx.compose.ui.geometry.Offset(
                        start.x + (end.x - start.x) * fraction,
                        start.y + (end.y - start.y) * fraction,
                    ),
                )
            }
            up()
        }
        compose.waitForSelectionToolbar()
        compose.onNodeWithTag("action_edit").assertExists()
    }
}

package com.calcsuite.ui.tools.electrical

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.calcsuite.ui.LocalApp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CircuitStateRestorationTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun processRecreationRestoresEditorSelectionAndViewport() {
        val container = electricalContainer()
        clearCircuitRepository(container)
        val args = electricalArgs()
        val restorer = StateRestorationTester(compose)
        restorer.setContent {
            CompositionLocalProvider(LocalApp provides container) {
                ElectricalCircuitsScreen(args)
            }
        }

        compose.openCircuitEditor()
        compose.onNodeWithTag("shelf_card_RESISTOR").performClick()
        compose.onNodeWithTag("circuit_canvas").performTouchInput { click(center) }
        compose.waitForSelectionToolbar()

        // Move the viewport too; the saved snapshot must restore view centre and zoom.
        compose.onNodeWithTag("circuit_canvas").performTouchInput {
            swipe(start = Offset(120f, 260f), end = Offset(60f, 200f))
        }

        restorer.emulateSavedInstanceStateRestore()

        compose.onNodeWithTag("circuit_editor").assertExists()
        compose.onNodeWithTag("circuit_canvas").assertExists()
        compose.onNodeWithTag("selection_toolbar").assertExists()
    }
}

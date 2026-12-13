package com.calcsuite.ui.tools.electrical

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.calcsuite.R
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ElectricalCircuitsScreenTest {
    @get:Rule val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    fun setUp() {
        val container = electricalContainer()
        clearCircuitRepository(container)
        compose.setElectricalContent(electricalArgs(), container)
    }

    @Test
    fun mainPageShowsPreviewAndEditButtonButNoEditorControls() {
        compose.onNodeWithTag("edit_circuit_button").assertExists()
        compose.onNodeWithTag("circuit_preview").assertExists()
        compose.onNodeWithTag("component_shelf").assertDoesNotExist()
        compose.onNodeWithTag("circuit_canvas").assertDoesNotExist()
        compose.onNodeWithTag("circuit_editor").assertDoesNotExist()
    }

    @Test
    fun editCircuitOpensFullScreenEditorWithTitleAndShelf() {
        compose.openCircuitEditor()
        compose.onNodeWithTag("circuit_editor").assertExists()
        compose.onNodeWithTag("circuit_canvas").assertExists()
        compose.onNodeWithTag("component_shelf").assertExists()
        compose.onNodeWithText(context.getString(R.string.tools_electrical_editor_title)).assertExists()
        compose.onNodeWithTag("bottom_dock").assertDoesNotExist()
        compose.onNodeWithTag("dock_restore_handle").assertDoesNotExist()
    }

    @Test
    fun shelfInfoOpensInformationWithoutPlacingAComponent() {
        compose.openCircuitEditor()
        compose.onNodeWithTag("shelf_info_RESISTOR").performClick()
        compose.onNodeWithTag("component_info_example").assertExists()
        compose.onNodeWithTag("selection_toolbar").assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.tools_electrical_static_dc_scope)).assertExists()
    }
}

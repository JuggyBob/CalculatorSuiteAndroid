package com.calcsuite.ui.tools.electrical

import androidx.compose.runtime.mutableStateListOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Practical bounds for a nested resistor network. */
class NetworkLimitsTest {

    @Test fun addingIsBoundedByDepthAndCount() {
        assertTrue(NetworkLimits.canAdd(0, 0, 0))
        assertTrue(NetworkLimits.canAdd(NetworkLimits.MAX_DEPTH - 1, 1, 1))
        assertFalse(NetworkLimits.canAdd(NetworkLimits.MAX_DEPTH, 1, 1))
        assertFalse(NetworkLimits.canAdd(0, NetworkLimits.MAX_ITEMS_PER_LEVEL, 1))
        assertFalse(NetworkLimits.canAdd(0, 1, NetworkLimits.MAX_TOTAL_ITEMS))
    }

    @Test fun countWalksNestedGroups() {
        val tree = listOf(
            NetworkResistor("R1", "100"),
            NetworkGroup(
                "G1",
                GroupKind.SERIES,
                mutableStateListOf<NetworkItem>(
                    NetworkResistor("R2", "200"),
                    NetworkGroup(
                        "G2",
                        GroupKind.PARALLEL,
                        mutableStateListOf(NetworkResistor("R3", "300")),
                    ),
                ),
            ),
        )
        // Three resistors plus the two groups: count walks the whole tree.
        assertEquals(5, NetworkLimits.count(tree))
    }
}

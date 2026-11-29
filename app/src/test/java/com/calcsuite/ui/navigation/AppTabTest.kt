package com.calcsuite.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** JVM tests for the dock tab <-> route mapping. No Compose or device needed. */
class AppTabTest {

    @Test fun everyTabRoundTripsThroughItsRoute() {
        for (tab in AppTab.entries) {
            assertSame(tab, tabForRoute(routeForTab(tab)))
            assertTrue(isDockRootRoute(routeForTab(tab)))
        }
    }

    @Test fun everyTabRoundTripsThroughItsIndex() {
        assertSame(AppTab.Calculator, tabForIndex(tabIndex(AppTab.Calculator)))
        assertSame(AppTab.Tools, tabForIndex(tabIndex(AppTab.Tools)))
        assertSame(AppTab.Settings, tabForIndex(tabIndex(AppTab.Settings)))
    }

    @Test fun routeStringsAreExact() {
        assertEquals("main", AppTab.Calculator.route)
        assertEquals("tools", AppTab.Tools.route)
        assertEquals("settings", AppTab.Settings.route)
        assertEquals("main", routeForTab(AppTab.Calculator))
        assertEquals("tools", routeForTab(AppTab.Tools))
        assertEquals("settings", routeForTab(AppTab.Settings))
    }

    @Test fun labelsAndTestTagsAreExact() {
        assertEquals("Calculator", AppTab.Calculator.label)
        assertEquals("Tools", AppTab.Tools.label)
        assertEquals("Settings", AppTab.Settings.label)
        assertEquals("dock_calculator", AppTab.Calculator.testTag)
        assertEquals("dock_tools", AppTab.Tools.testTag)
        assertEquals("dock_settings", AppTab.Settings.testTag)
    }

    @Test fun tabIndicesAreStableForTheSelectionIndicator() {
        assertEquals(0, tabIndex(AppTab.Calculator))
        assertEquals(1, tabIndex(AppTab.Tools))
        assertEquals(2, tabIndex(AppTab.Settings))
    }

    @Test fun nullUnknownAndEmptyRoutesHaveNoTab() {
        assertNull(tabForRoute(null))
        assertNull(tabForRoute(""))
        assertNull(tabForRoute(" "))
        assertNull(tabForRoute("unknown"))
        assertNull(tabForRoute("calculator"))
        assertNull(tabForRoute("MAIN"))
    }

    @Test fun nearMissRoutesDoNotMatchBecauseMatchingIsExact() {
        assertNull(tabForRoute("/main"))
        assertNull(tabForRoute("main/"))
        assertNull(tabForRoute(" tools"))
        assertNull(tabForRoute("settings?tab=tools"))
    }

    @Test fun subScreenRoutesAreNotDockRoots() {
        val subScreens = listOf(
            "scientific",
            "search",
            "history",
            "ai",
            "ai/settings",
            "settings/appearance",
            "settings/calculation",
            "settings/history",
            "settings/about",
            "settings/support"
        )
        for (route in subScreens) {
            assertNull("'$route' must not select a tab", tabForRoute(route))
            assertFalse("'$route' must hide the dock", isDockRootRoute(route))
        }
    }

    @Test fun toolAndCategoryIdIshRoutesAreNotDockRoots() {
        val idIshRoutes = listOf(
            "tool/area",
            "tool/pid",
            "tool/quadratic-equation",
            "category/geometry",
            "category/algebra",
            "category/{categoryId}",
            "tool/{toolId}"
        )
        for (route in idIshRoutes) {
            assertNull("'$route' must not select a tab", tabForRoute(route))
            assertFalse("'$route' must hide the dock", isDockRootRoute(route))
        }
    }

    @Test fun dockVisibilityIsTrueOnlyForTheThreeTabRoots() {
        assertTrue(isDockRootRoute("main"))
        assertTrue(isDockRootRoute("tools"))
        assertTrue(isDockRootRoute("settings"))
        assertFalse(isDockRootRoute(null))
        assertFalse(isDockRootRoute(""))
        assertFalse(isDockRootRoute("tool/area"))
    }

    @Test fun tabForIndexIsBoundsChecked() {
        assertSame(AppTab.Calculator, tabForIndex(0))
        assertSame(AppTab.Tools, tabForIndex(1))
        assertSame(AppTab.Settings, tabForIndex(2))
        assertNull(tabForIndex(-1))
        assertNull(tabForIndex(3))
        assertNull(tabForIndex(Int.MIN_VALUE))
        assertNull(tabForIndex(Int.MAX_VALUE))
    }
}

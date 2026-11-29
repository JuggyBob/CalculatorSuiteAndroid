package com.calcsuite.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** JVM-only tests for the dock visibility policy. No Compose, Gradle or device needed. */
class DockVisibilityTest {

    private data class Case(
        val route: String?,
        val settingsSubpage: Boolean = false,
        val toolsSearchActive: Boolean = false,
    )

    private val hiddenCases = listOf(
        Case("settings", settingsSubpage = true),
        Case("tools", toolsSearchActive = true),
        Case("tool/area"),
        Case("tool/quadratic-equation"),
        Case("category/geometry"),
        Case("category/{categoryId}"),
        Case("search"),
        Case("history"),
        Case("ai"),
        Case("ai/settings"),
        Case("settings/appearance"),
        Case("settings/calculation"),
        Case("settings/history"),
        Case("settings/about"),
        Case("settings/support"),
        Case(null),
        Case(""),
        Case(" "),
        Case("unknown"),
        Case("calculator"),
        Case("MAIN"),
        Case("/main"),
        Case("main/"),
        Case("settings?tab=tools"),
    )

    @Test
    fun dockShowsOnAllThreeRootRoutes() {
        for (route in listOf("main", "tools", "settings")) {
            assertTrue("'$route' is a dock root", shouldShowDock(route))
            assertTrue("handle is allowed on '$route'", shouldShowHandle(route))
        }
    }

    @Test
    fun toolsSearchActiveHidesDockOnlyOnTheToolsRoot() {
        assertFalse(shouldShowDock("tools", toolsSearchActive = true))
        assertFalse(shouldShowHandle("tools", toolsSearchActive = true))
        assertTrue(shouldShowDock("tools", toolsSearchActive = false))

        // The flag is scoped to the Tools root and must not affect other roots.
        assertTrue(shouldShowDock("main", toolsSearchActive = true))
        assertTrue(shouldShowDock("settings", toolsSearchActive = true))
    }

    @Test
    fun settingsSubpageHidesDockOnlyOnTheSettingsHub() {
        assertTrue(shouldShowDock("settings", settingsSubpage = false))
        assertFalse(shouldShowDock("settings", settingsSubpage = true))
        assertFalse(shouldShowHandle("settings", settingsSubpage = true))

        // The flag is scoped to the Settings hub and must not affect other roots.
        assertTrue(shouldShowDock("main", settingsSubpage = true))
        assertTrue(shouldShowDock("tools", settingsSubpage = true))
    }

    @Test
    fun settingsSubscreensAndAiSettingsNeverShowDock() {
        val subscreens = listOf(
            "settings/appearance",
            "settings/calculation",
            "settings/history",
            "settings/about",
            "settings/support",
            "ai/settings",
        )
        for (route in subscreens) {
            assertFalse("'$route' is a settings subscreen", shouldShowDock(route))
            assertFalse(
                "'$route' stays hidden even with the hub flag off",
                shouldShowDock(route, settingsSubpage = false),
            )
        }
    }

    @Test
    fun toolAndCategoryRoutesNeverShowDock() {
        for (route in listOf("tool/area", "tool/pid", "tool/quadratic-equation", "category/geometry")) {
            assertFalse("'$route' is a tool/category screen", shouldShowDock(route))
            assertFalse(
                "'$route' stays hidden with search flag off",
                shouldShowDock(route, toolsSearchActive = false),
            )
        }
    }

    @Test
    fun searchHistoryAndAiRoutesNeverShowDock() {
        for (route in listOf("search", "history", "ai")) {
            assertFalse("'$route' is a sub-screen", shouldShowDock(route))
            assertFalse("handle not available on '$route'", shouldShowHandle(route))
        }
    }

    @Test
    fun nullEmptyUnknownAndNearMissRoutesNeverShowDock() {
        for (route in listOf(null, "", " ", "unknown", "calculator", "MAIN", "/main", "main/", "settings?tab=tools")) {
            assertFalse("'$route' is not a dock root", shouldShowDock(route))
            assertFalse("handle not available for '$route'", shouldShowHandle(route))
        }
    }

    @Test
    fun handleIsNotAvailableOnHiddenRoutes() {
        for (case in hiddenCases) {
            assertFalse(
                "handle must not be available for $case",
                shouldShowHandle(case.route, case.settingsSubpage, case.toolsSearchActive),
            )
        }
    }

    @Test
    fun handleFollowsTheDockAvailabilityAcrossTheMatrix() {
        val cases = hiddenCases + listOf(
            Case("main"),
            Case("tools"),
            Case("settings"),
            Case("main", settingsSubpage = true, toolsSearchActive = true),
        )
        for (case in cases) {
            val dock = shouldShowDock(case.route, case.settingsSubpage, case.toolsSearchActive)
            assertEquals(
                "handle is allowed exactly where the dock is a root for $case",
                dock,
                shouldShowHandle(case.route, case.settingsSubpage, case.toolsSearchActive),
            )
            assertEquals(
                "forcedHidden must be the inverse of dock for $case",
                !dock,
                dockForcedHidden(case.route, case.settingsSubpage, case.toolsSearchActive),
            )
        }
    }

    @Test
    fun dockForcedHiddenUsesAllThreeExplicitArguments() {
        assertFalse(dockForcedHidden("main", false, false))
        assertFalse(dockForcedHidden("tools", false, false))
        assertFalse(dockForcedHidden("settings", false, false))
        assertTrue(dockForcedHidden("settings", true, false))
        assertTrue(dockForcedHidden("tools", false, true))
        assertTrue(dockForcedHidden("history", false, false))
        assertTrue(dockForcedHidden(null, false, false))
    }

    @Test
    fun omittedFlagsMatchExplicitFalseArguments() {
        for (route in listOf("main", "tools", "settings", "history", null)) {
            assertEquals(shouldShowDock(route, false, false), shouldShowDock(route))
            assertEquals(shouldShowHandle(route, false, false), shouldShowHandle(route))
        }
        assertEquals(shouldShowDock("tools", false, false), shouldShowDock("tools", toolsSearchActive = false))
        assertEquals(shouldShowDock("settings", false, false), shouldShowDock("settings", settingsSubpage = false))
    }
}

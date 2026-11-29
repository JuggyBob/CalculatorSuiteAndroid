package com.calcsuite.ui.navigation

import androidx.annotation.StringRes
import com.calcsuite.R

/**
 * The three top-level destinations shown by the bottom dock.
 *
 * The route strings are the literal navigation destinations; this type is
 * intentionally pure Kotlin so the mapping can be tested on the JVM without
 * Compose or a device. [label] stays the canonical English text for those
 * tests; the UI reads [labelRes] instead so it follows the current locale.
 */
enum class AppTab(
    val route: String,
    val label: String,
    @StringRes val labelRes: Int,
    val testTag: String,
) {
    Calculator("main", "Calculator", R.string.nav_calculator, "dock_calculator"),
    Tools("tools", "Tools", R.string.nav_tools, "dock_tools"),
    Settings("settings", "Settings", R.string.nav_settings, "dock_settings"),
}

private val tabsByRoute: Map<String, AppTab> = AppTab.entries.associateBy { it.route }

/** Returns the tab whose root route is exactly [route], or null for any other destination. */
fun tabForRoute(route: String?): AppTab? = route?.let { tabsByRoute[it] }

/** True only for the three dock root routes; sub-screens never qualify. */
fun isDockRootRoute(route: String?): Boolean = tabForRoute(route) != null

/** The navigation route of a tab, for `navigate(...)` calls. */
fun routeForTab(tab: AppTab): String = tab.route

/** Stable dock position (Calculator 0, Tools 1, Settings 2) for the selection indicator. */
fun tabIndex(tab: AppTab): Int = tab.ordinal

/** Reverse hit-test for a dock release; null when the index is out of bounds. */
fun tabForIndex(index: Int): AppTab? = AppTab.entries.getOrNull(index)

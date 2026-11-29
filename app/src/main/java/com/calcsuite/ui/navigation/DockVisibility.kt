package com.calcsuite.ui.navigation

/**
 * Pure policy for when the bottom dock — and its restore handle — is available.
 *
 * Route strings stay as literals on purpose. This file is pure Kotlin so the rules
 * can be exercised in a JVM test without Compose or a device, and without importing
 * the app-level `Routes` constants from `CalcSuiteApp` (UI prompt §3.5/§3.6).
 *
 * The dock shows only on the three dock roots: Calculator ("main"), the Tools
 * category list ("tools") and the Settings hub ("settings"). It hides whenever an
 * overlay sub-screen replaces a root: a settings subscreen, an active tools search
 * (results / opened tool), a tool or category screen, history, or AI. The thin
 * restore handle stays available whenever the dock is hidden.
 */

/** Literal route of the Tools root; search results replace this root. */
private const val ROUTE_TOOLS = "tools"

/** Literal route of the Settings hub; its subscreens replace this root. */
private const val ROUTE_SETTINGS = "settings"

/**
 * True only when [route] is a dock root and no overlay state replaces it.
 *
 * - [settingsSubpage] hides the dock on the Settings hub while any settings
 *   subscreen is showing. Dedicated settings subscreen routes are not dock roots
 *   either, so they hide the dock regardless of this flag.
 * - [toolsSearchActive] hides the dock on the Tools root while search results or
 *   an opened tool are showing. It has no effect on other routes.
 *
 * Every other destination — tool/category ids, "search", "history", "ai",
 * "ai/settings", unknown routes, null or empty — never shows the dock.
 */
fun shouldShowDock(
    route: String?,
    settingsSubpage: Boolean = false,
    toolsSearchActive: Boolean = false,
): Boolean {
    if (route == ROUTE_SETTINGS && settingsSubpage) return false
    if (route == ROUTE_TOOLS && toolsSearchActive) return false
    return isDockRootRoute(route)
}

/**
 * Whether the restore handle may appear on this route at all.
 *
 * It is the same set of roots as the dock: the handle exists only for a root
 * whose bar has auto-hidden. Sub-screens, search results, history, AI and
 * settings subpages have their own back navigation; showing a handle there
 * used to present an inert control, because forceHide() had already cleared
 * [DockAutoHideState.canShow]. The host still combines this with the
 * auto-hide state, so it is false while the bar itself is visible.
 */
fun shouldShowHandle(
    route: String?,
    settingsSubpage: Boolean = false,
    toolsSearchActive: Boolean = false,
): Boolean = shouldShowDock(route, settingsSubpage, toolsSearchActive)

/**
 * True when navigation state forces the dock off. Explicit counterpart of
 * [shouldShowDock] for callers that need a "forced hidden" signal.
 */
fun dockForcedHidden(
    route: String?,
    settingsSubpage: Boolean,
    toolsSearchActive: Boolean,
): Boolean = !shouldShowDock(route, settingsSubpage, toolsSearchActive)

/*
 * Shell integration, wave 1/2. Decisions are recorded inline as "Shell note":
 * - Routes.TOOLS is added; every pre-existing route string, tool id and legacy
 *   alias is kept verbatim, including Search and Scientific (now without an
 *   entry point in the new shell, but still valid destinations).
 * - The three dock roots are Calculator (main), Tools and Settings. Tab changes
 *   use popUpTo(MAIN){saveState} + launchSingleTop + restoreState so the
 *   rememberSaveable state of CalculatorPanel survives switching away and back.
 * - The dock is a sibling overlay of the NavHost inside one full-size root Box.
 *   The real API 31+ backdrop blur is applied to the page container (never to
 *   the NavHost's parent padding), clipped to the dock's measured Rect. The
 *   Surface stays the theme's background so AMOLED remains true black.
 * - Visibility is driven by the pure DockAutoHideState; a single 80 ms tick
 *   loop feeds it the clock and mirrors its two booleans into Compose state.
 */
package com.calcsuite.ui

import android.app.Activity
import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.GridView
// Alias: the plain name is already taken by com.calcsuite.data.Settings.
import androidx.compose.material.icons.filled.Settings as SettingsIcon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.navDeepLink
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.calcsuite.AppContainer
import com.calcsuite.R
import com.calcsuite.data.HistoryEntry
import com.calcsuite.data.Settings
import com.calcsuite.data.SettingsSaveResult
import com.calcsuite.data.ToolRegistry
import com.calcsuite.expr.AngleMode
import com.calcsuite.ui.components.BottomDockBar
import com.calcsuite.ui.components.DockAutoHideState
import com.calcsuite.ui.components.DockItem
import com.calcsuite.ui.components.DockRestoreHandle
import com.calcsuite.ui.components.ErrorNotice
import com.calcsuite.ui.components.LocalBottomDockState
import com.calcsuite.ui.components.ProvideSettings
import com.calcsuite.ui.components.liquidGlassBackdrop
import com.calcsuite.ui.components.rememberBottomDockState
import com.calcsuite.ui.navigation.AppTab
import com.calcsuite.ui.navigation.HistoryOpenTarget
import com.calcsuite.ui.widget.CalcSuiteWidgetProvider
import com.calcsuite.ui.navigation.shouldShowDock
import com.calcsuite.ui.navigation.tabForIndex
import com.calcsuite.ui.navigation.tabForRoute
import com.calcsuite.ui.navigation.tabIndex
import com.calcsuite.ui.screens.CalculatorExpressionRestore
import com.calcsuite.ui.screens.CategoryScreen
import com.calcsuite.ui.screens.HistoryScreen
import com.calcsuite.ui.screens.MainScreen
import com.calcsuite.ui.screens.OnboardingScreen
import com.calcsuite.ui.screens.SearchScreen
import com.calcsuite.ui.screens.SettingsScreen
import com.calcsuite.ui.screens.ScientificScreen
import com.calcsuite.ui.screens.MissingToolRoute
import com.calcsuite.ui.screens.ToolsScreen
import com.calcsuite.ui.screens.ToolHostScreen
import com.calcsuite.ui.ai.AiSettingsScreen
import com.calcsuite.ui.ai.AiSolveScreen
import com.calcsuite.ui.ai.AiViewModel
import com.calcsuite.ui.theme.Accent
import com.calcsuite.ui.theme.AppFonts
import com.calcsuite.ui.theme.applyAppNightMode
import com.calcsuite.ui.theme.CalcSuiteTheme
import com.calcsuite.ui.theme.ThemeMode
import com.calcsuite.ui.theme.rememberGlassColors
import com.calcsuite.ui.update.UpdateGate
import com.calcsuite.ui.update.UpdateViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

val LocalApp = compositionLocalOf<AppContainer> { error("AppContainer is not available") }

object Routes {
    const val MAIN = "main"
    const val SCIENTIFIC = "scientific"
    const val SEARCH = "search"
    const val HISTORY = "history"
    const val SETTINGS = "settings"
    const val SETTINGS_APPEARANCE = "settings/appearance"

    // Shell note: new root for the catalogue. The existing routes above and
    // below (including "category/{id}", "tool/{id}" and the AI aliases) are
    // unchanged — this is purely additive.
    const val TOOLS = "tools"
    const val CATEGORY = "category/{categoryId}"
    const val TOOL = "tool/{toolId}"

    /** The AI feature: a photograph of a problem, read and worked out. */
    const val AI = "ai"

    /** Where the AI feature is set up. */
    const val AI_SETTINGS = "ai/settings"

    fun category(id: String) = "category/$id"
    fun tool(id: String) = "tool/$id"
}

/**
 * Shell note: global transitions are a 200 ms fade plus a very small
 * origin-less growth (0.98 -> 1). They apply to every destination that does not
 * override them, so the three dock roots share one calm, consistent swap.
 */
private fun shellEnter(): EnterTransition = fadeIn(animationSpec = tween(200)) +
    scaleIn(initialScale = 0.98f, animationSpec = tween(200))

/**
 * Shell note: History and AI get a slightly larger, still origin-less growth
 * (0.92 -> 1) with the same 200 ms fade. Per-destination transitions are
 * supported by navigation-compose 2.8.9, so no experimental shared-element API
 * is needed and no transition helper has to be approximated globally.
 */
private fun historyLikeEnter(): EnterTransition = fadeIn(animationSpec = tween(200)) +
    scaleIn(initialScale = 0.92f, animationSpec = tween(200))

/**
 * Whether a tap-down landed on the dock overlay zone (19-9).
 *
 * The dock pill and the restore handle below it are siblings drawn above the
 * page container, yet the Final-pass observer below still receives their
 * taps. The measured pill rect is retained while the bar is hidden, and the
 * centred handle sits within the same rect inflated downwards, so inflating
 * the pill rect covers both without needing handle geometry. Page taps that
 * happen to land in that strip while the dock is hidden are already covered
 * by the bar/handle zone, and hiding is a no-op in that state anyway.
 */
internal fun isDockOverlayTapDown(position: Offset, dockRect: Rect?, inflatePx: Float): Boolean {
    val rect = dockRect ?: return false
    if (rect.width <= 0f || rect.height <= 0f) return false
    return position.x in (rect.left - inflatePx)..(rect.right + inflatePx) &&
        position.y in (rect.top - inflatePx)..(rect.bottom + inflatePx)
}

/**
 * Whether the current destination already is the requested tool (19-7).
 * Only an exact same-tool repeat is suppressed; opening a different tool
 * from a tool keeps the normal stacking (Back returns to the previous tool).
 */
internal fun isSameToolDestination(
    currentRoute: String?,
    currentToolId: String?,
    targetToolId: String,
): Boolean = currentRoute == Routes.TOOL && currentToolId == targetToolId

/**
 * Route policy plus IME (19-10): while the keyboard is up the dock must
 * not toggle behind it (clearing a search query used to force-show it
 * behind the IME, then jump the page padding when the IME dismissed).
 */
internal fun dockRouteShown(
    route: String?,
    settingsSubpage: Boolean,
    toolsSearchActive: Boolean,
    imeVisible: Boolean,
): Boolean = !imeVisible && shouldShowDock(route, settingsSubpage, toolsSearchActive)

/**
 * Published dock top inset in dp (19-25): the measured pill height plus
 * the AnimatedVisibility bottom offset (14dp, outside the measurement)
 * plus the 12dp content gap. The fallback zeroes in at 102 before the
 * first measurement: 76 (dock minimum height) + 14 + 12, so first frames
 * and settled frames reserve the same inset instead of jumping 92 -> 88.
 */
internal const val DOCK_BOTTOM_OFFSET_DP = 14f
internal const val DOCK_TOP_GAP_DP = 12f
internal const val DOCK_TOP_INSET_FALLBACK_DP = 102f

internal fun dockTopInsetDp(measuredHeightDp: Float): Float =
    measuredHeightDp + DOCK_BOTTOM_OFFSET_DP + DOCK_TOP_GAP_DP

/**
 * Shell note: tap-away observation for the page container.
 *
 * Every complete tap on the page is reported, including one a button, text
 * field or list row consumed. The dock hides immediately on the first
 * interaction with the page, the same way it already did on the Tools root;
 * the calculator's keys used to be exempt only because this observer ignored
 * consumed ups. Taps that started on the dock pill or restore handle are
 * excluded instead (19-9): the Final pass still delivers them here, and
 * reporting them would undo the dock's own onSelect/onHandleClicked handling
 * (re-tap current tab hides the bar; handle tap re-hides the restored bar).
 * The gesture must not travel beyond touch slop, so a scroll or a drag does
 * not hide the dock. This modifier never calls consume() and never adds a
 * clickable, so it cannot steal an event from a control or from the sibling
 * dock overlay (which is above this container and therefore hit first).
 */
private fun Modifier.observeTap(
    isExcludedDown: (Offset, Float) -> Boolean,
    onTap: () -> Unit,
): Modifier = pointerInput(Unit) {
    val slop = viewConfiguration.touchSlop
    val dockInflatePx = 24.dp.toPx()
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Final)
        var tapCandidate = !isExcludedDown(down.position, dockInflatePx)
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Final)
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if ((change.position - down.position).getDistance() > slop) tapCandidate = false
            if (!change.pressed) {
                if (tapCandidate) onTap()
                break
            }
        }
    }
}

@Composable
fun CalcSuiteApp(container: AppContainer, initialSettings: Settings) {
    // Null until the stored preferences have been read, so the welcome pages
    // never flash for someone who has already been through them.
    val loaded by container.settings.settings.collectAsStateWithLifecycle(initialValue = null)
    val settings = loaded ?: initialSettings
    val favorites by container.settings.favorites.collectAsStateWithLifecycle(emptySet())
    val recents by container.settings.recents.collectAsStateWithLifecycle(emptyList())
    val history by container.history.history.collectAsStateWithLifecycle(emptyList())
    val historyCorrupt by container.history.corruptHistory.collectAsStateWithLifecycle(false)
    val storageProblem by container.settings.storageProblem.collectAsStateWithLifecycle(false)
    val aiSettings by container.ai.settings.collectAsStateWithLifecycle(
        com.calcsuite.ai.AiSettings.DEFAULT,
    )
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val nav = rememberNavController()
    // One Activity-scoped updater is shared by the startup gate and Settings.
    // Navigation destinations must not create a second downloader or state machine.
    val updater: UpdateViewModel = viewModel()

    // Resolved once per locale: the dock items and the history records below
    // use the same English resource text as the canonical tab labels.
    val calculatorLabel = stringResource(AppTab.Calculator.labelRes)
    val toolsLabel = stringResource(AppTab.Tools.labelRes)
    val settingsLabel = stringResource(AppTab.Settings.labelRes)
    val scientificLabel = stringResource(R.string.sci_title)

    fun record(
        toolId: String,
        toolTitle: String,
        category: String,
        input: String,
        result: String,
        values: Map<String, String> = emptyMap(),
    ) {
        scope.launch {
            container.history.add(
                HistoryEntry(
                    id = System.currentTimeMillis() * 1000 + (0..999).random(),
                    toolId = toolId,
                    toolTitle = toolTitle,
                    category = category,
                    input = input,
                    result = result,
                    timestamp = System.currentTimeMillis(),
                    values = values,
                ),
            )
            // Keep the home-screen widget on the newest result.
            com.calcsuite.ui.widget.CalcSuiteWidgetProvider.refresh(context)
        }
    }

    fun openTool(id: String) {
        scope.launch { container.settings.markRecent(id) }
        // 19-7: a double-tap on the same tool must not stack a duplicate
        // destination (Back would land on the same tool). NavController
        // updates its back stack synchronously, so the second call sees the
        // first entry. A different tool still navigates/stacks normally.
        val current = nav.currentBackStackEntry
        val alreadyThere = isSameToolDestination(
            current?.destination?.route,
            current?.arguments?.getString("toolId"),
            id,
        )
        if (!alreadyThere) nav.navigate(Routes.tool(id))
    }

    fun cycleAngle() {
        scope.launch {
            container.settings.setAngleMode(
                when (settings.angleMode) {
                    AngleMode.DEG -> AngleMode.RAD
                    AngleMode.RAD -> AngleMode.GRAD
                    AngleMode.GRAD -> AngleMode.DEG
                },
            )
        }
    }

    CalcSuiteTheme(
        themeMode = settings.themeMode,
        dynamicColor = settings.dynamicColor,
        accent = Accent.decode(settings.accent),
        font = AppFonts.find(settings.fontId),
    ) {
        ProvideSettings(settings) {
            // Opaque, theme-aware backdrop for every destination. Screens that
            // are transparent (or leave padding gaps) must never expose the
            // default light baseline surface. The AMOLED scheme's background is
            // true black, and the glass scrim is black too, so nothing greys it.
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background,
            ) {
                // One opt-in update check per app start. The gate waits for
                // onboarding itself and draws nothing over the welcome pages.
                UpdateGate(
                    viewModel = updater,
                    onOpenUpdates = {
                        updater.requestUpdatesUi()
                        nav.navigate(Routes.SETTINGS) { launchSingleTop = true }
                    },
                )
                // First launch: welcome pages instead of the main menu. The
                // shell below is untouched — it appears as soon as onboarding
                // is finished or skipped, and never again after that.
                when {
                    loaded == null -> Unit
                    !settings.onboardingComplete -> OnboardingScreen(
                        onFinish = { scope.launch { container.settings.setOnboardingComplete(true) } },
                    )

                    else -> {
                        // -------------------------------------------------- shell state
                        // Shell note: selected tab falls back to the last root the
                        // user chose while on a sub-screen (history, AI, a tool, ...).
                        // rememberSaveable keeps that fallback across rotation.
                        val entry by nav.currentBackStackEntryAsState()
                        val currentRoute = entry?.destination?.route
                        var lastSelected by rememberSaveable { mutableStateOf(AppTab.Calculator) }
                        val selectedTab = tabForRoute(currentRoute) ?: lastSelected
                        LaunchedEffect(currentRoute) {
                            tabForRoute(currentRoute)?.let { lastSelected = it }
                        }

                        // Shell note: the two overlay flags come from the screens
                        // themselves (SettingsScreen.onSubpageChanged and
                        // ToolsScreen.onSearchActiveChange). They are reset when
                        // their root is left, so a stale flag cannot keep the dock
                        // hidden after the user comes back through the restore
                        // handle or a tab tap.
                        var settingsSubpage by rememberSaveable { mutableStateOf(false) }
                        var toolsSearchActive by rememberSaveable { mutableStateOf(false) }
                        LaunchedEffect(currentRoute) {
                            if (currentRoute != Routes.SETTINGS) settingsSubpage = false
                            if (currentRoute != Routes.TOOLS) toolsSearchActive = false
                        }
                        // 19-10: the IME is part of dock visibility; clearing
                        // a search query must not force-show the dock behind
                        // the keyboard (padding jump on IME dismiss).
                        val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
                        val showDock = dockRouteShown(currentRoute, settingsSubpage, toolsSearchActive, imeVisible)

                        // 27-F13: one-shot expression restores handed from a
                        // History tap to the calculator panels. Plain remember
                        // on purpose: a pending handoff is transient, and the
                        // panel-side consumed nonce (saved state) is what stops
                        // a later tab revisit from re-applying it.
                        var standardRestore by remember { mutableStateOf<CalculatorExpressionRestore?>(null) }
                        var scientificRestore by remember { mutableStateOf<CalculatorExpressionRestore?>(null) }

                        // Shell note: the state machine is pure Kotlin. One 80 ms
                        // tick source feeds it the clock; after every call we mirror
                        // its two booleans into Compose state so AnimatedVisibility
                        // can animate. No call is left unsynchronised.
                        // onGestureStart/onGestureEnd are intentionally not driven:
                        // BottomDockBar exposes no gesture callbacks, and its quick
                        // taps are covered by onInteraction in onSelect below. The
                        // periodic tick therefore remains the only clock source.
                        val autoHide = remember { DockAutoHideState() }
                        var barVisible by remember { mutableStateOf(autoHide.isVisible) }
                        var handleVisible by remember { mutableStateOf(autoHide.isHandleVisible) }

                        fun syncDockVisibility() {
                            barVisible = autoHide.isVisible
                            handleVisible = autoHide.isHandleVisible
                        }

                        // 19-19: tick only while STARTED; a backgrounded but
                        // composed shell no longer wakes ~12x/s for nobody.
                        // The clock stays uptimeMillis throughout (every
                        // host call site feeds the same clock; switching
                        // clocks would need all of them changed together).
                        val lifecycleOwner = LocalLifecycleOwner.current
                        LaunchedEffect(lifecycleOwner) {
                            lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                                while (true) {
                                    delay(80)
                                    autoHide.onTick(SystemClock.uptimeMillis())
                                    syncDockVisibility()
                                }
                            }
                        }
                        LaunchedEffect(currentRoute, settingsSubpage, toolsSearchActive, imeVisible) {
                            if (dockRouteShown(currentRoute, settingsSubpage, toolsSearchActive, imeVisible)) {
                                autoHide.forceShow()
                            } else {
                                autoHide.forceHide()
                            }
                            syncDockVisibility()
                        }

                        // Shell note: the bar is shown only when both the route
                        // policy allows it and the idle state has not hidden it.
                        // The handle is the way back only on a dock root. On a
                        // sub-screen it used to appear but forceHide() had already
                        // cleared canShow, so it looked clickable and did nothing;
                        // those screens have their own back navigation instead.
                        val barShown = barVisible && showDock
                        val handleShown = handleVisible && showDock

                        // ---------------------------------------------- dock geometry
                        // Shell note: the Rect is measured in the root Box's
                        // coordinate space and is null until the first layout.
                        // It becomes the blur clip for the page underneath; the
                        // height (plus 12 dp) is published as topInset so pages
                        // never hardcode a dock size.
                        var rootCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
                        var dockRect by remember { mutableStateOf<Rect?>(null) }
                        var dockHeightPx by remember { mutableStateOf(0) }
                        val density = LocalDensity.current
                        // 19-25: measured height + 14dp bottom offset + 12dp
                        // gap (see dockTopInsetDp); fallback is the same
                        // formula at the dock's 76dp minimum height.
                        val dockTopInset: Dp = if (dockHeightPx > 0) {
                            dockTopInsetDp(with(density) { dockHeightPx.toDp() }.value).dp
                        } else {
                            DOCK_TOP_INSET_FALLBACK_DP.dp
                        }
                        // 19-8: publish an ANIMATED inset so Tools/Settings do
                        // not jump ~90 dp the frame the dock auto-hides.
                        // visible stays true while the inset animates to 0
                        // (it flips false exactly when the inset reaches 0,
                        // where consumers already resolve to 0 padding), and
                        // flips true immediately on show while the inset grows
                        // with the pill's slide-in. MainScreen floors the same
                        // animated value at its 44.dp handle clearance (19-20).
                        val animatedDockInset by animateDpAsState(
                            targetValue = if (barShown) dockTopInset else 0.dp,
                            animationSpec = tween(200),
                            label = "dockTopInset",
                        )
                        val publishedDockVisible = barShown || animatedDockInset > 0.dp
                        val dockState = rememberBottomDockState(
                            visible = publishedDockVisible,
                            attached = true,
                            topInset = animatedDockInset,
                        )
                        val glass = rememberGlassColors()
                        val dockItems = remember(calculatorLabel, toolsLabel, settingsLabel) {
                            listOf(
                                DockItem(
                                    id = AppTab.Calculator.route,
                                    label = calculatorLabel,
                                    icon = Icons.Filled.Calculate,
                                    contentDescription = calculatorLabel,
                                    testTag = AppTab.Calculator.testTag,
                                ),
                                DockItem(
                                    id = AppTab.Tools.route,
                                    label = toolsLabel,
                                    icon = Icons.Filled.GridView,
                                    contentDescription = toolsLabel,
                                    testTag = AppTab.Tools.testTag,
                                ),
                                DockItem(
                                    id = AppTab.Settings.route,
                                    label = settingsLabel,
                                    icon = Icons.Filled.SettingsIcon,
                                    contentDescription = settingsLabel,
                                    testTag = AppTab.Settings.testTag,
                                ),
                            )
                        }

                        CompositionLocalProvider(LocalBottomDockState provides dockState) {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .onGloballyPositioned { rootCoordinates = it },
                            ) {
                                // Shell note: page container, NOT the root Box. The
                                // backdrop records this content and blurs only the
                                // dock's Rect. The dock is a sibling drawn above it,
                                // so it is never part of its own blurred capture.
                                // AMOLED bug fix: liquidGlassBackdrop treats
                                // `bounds = null` as "blur/scrim the WHOLE
                                // composable", not "draw nothing". Passing null
                                // when the dock auto-hid washed the entire page
                                // and lifted true black to #030403–#1E2221. Null
                                // bounds must never be used here: apply the
                                // modifier only with a measured dock rect, and
                                // omit it entirely (no wash, no scrim) otherwise.
                                // 19-14: keep the blur while the bar exits
                                // (publishedDockVisible stays true until the
                                // animated inset reaches 0 at slide end), so
                                // the page does not snap sharp mid-slide.
                                val dockBackdropBounds = dockRect?.takeIf {
                                    publishedDockVisible && it.width > 0f && it.height > 0f
                                }
                                Box(
                                    Modifier
                                        .fillMaxSize()
                                        .observeTap(
                                            isExcludedDown = { position, inflatePx ->
                                                isDockOverlayTapDown(position, dockRect, inflatePx)
                                            },
                                        ) {
                                            autoHide.onTapAway(SystemClock.uptimeMillis())
                                            syncDockVisibility()
                                        }
                                        .then(
                                            if (dockBackdropBounds != null) {
                                                Modifier.liquidGlassBackdrop(
                                                    // Match the dock's rounded outline: a
                                                    // rectangular scrim used to show dark wedges
                                                    // outside the pill's corners.
                                                    shape = RoundedCornerShape(28.dp),
                                                    colors = glass,
                                                    blurRadius = 30.dp,
                                                    scrimAlpha = 0.28f,
                                                    bounds = dockBackdropBounds,
                                                )
                                            } else {
                                                // No backdrop at all when hidden/unmeasured.
                                                Modifier
                                            },
                                        ),
                                ) {
                                    @Composable
                                fun SettingsDestination(initialSection: String?) {
                                    SettingsScreen(
                                                    settings = settings,
                                                    checkOnStart = settings.checkOnStart,
                                                    onSetCheckOnStart = {
                                                        scope.launch { container.settings.setCheckOnStart(it) }
                                                    },
                                                    historyCount = history.size,
                                                    onBack = { nav.popBackStack() },
                                                    onSetTheme = { mode ->
                                                        // The app-level night mode decides the system launch
                                                        // window on the next cold start; update it on the user's
                                                        // selection, not on recomposition.
                                                        applyAppNightMode(context, mode)
                                                        scope.launch { container.settings.setThemeMode(mode) }
                                                    },
                                                    onSetAngle = { scope.launch { container.settings.setAngleMode(it) } },
                                                    onSetPrecision = { scope.launch { container.settings.setPrecision(it) } },
                                                    onSetGrouping = { scope.launch { container.settings.setGrouping(it) } },
                                                    onSetThousandsSeparator = {
                                                        scope.launch { container.settings.setThousandsSeparator(it) }
                                                    },
                                                    onSetHaptics = { scope.launch { container.settings.setHaptics(it) } },
                                                    onSetDynamicColor = { scope.launch { container.settings.setDynamicColor(it) } },
                                                    accent = Accent.decode(settings.accent),
                                                    onSetAccent = {
                                                        scope.launch { container.settings.setAccent(it.encode()) }
                                                    },
                                                    onSetFont = { id ->
                                                        scope.launch { container.settings.setFont(id) }
                                                    },
                                                    onSetLanguage = { tag ->
                                                        scope.launch {
                                                            // 22-19: recreate only when the write saved;
                                                            // on failure the old language stays in effect.
                                                            val result = container.settings.setLanguage(tag)
                                                            if (result == SettingsSaveResult.Saved) {
                                                                (context as? Activity)?.recreate()
                                                            }
                                                        }
                                                    },
                                                onClearHistory = { scope.launch { container.history.clear() } },
                                                updateViewModel = updater,
                                                onSubpageChanged = { settingsSubpage = it },
                                                    widgetButtons = settings.widgetButtons,
                                                    onSetWidgetButton = { index, toolId ->
                                                        scope.launch {
                                                            container.settings.setWidgetButton(index, toolId)
                                                            CalcSuiteWidgetProvider.refresh(context)
                                                        }
                                                    },
                                                    initialSection = initialSection,
                                            )
                                }

                                NavHost(
                                        navController = nav,
                                        startDestination = Routes.MAIN,
                                        modifier = Modifier.fillMaxSize(),
                                        enterTransition = { shellEnter() },
                                        exitTransition = { fadeOut(animationSpec = tween(200)) },
                                        popEnterTransition = { shellEnter() },
                                        popExitTransition = { fadeOut(animationSpec = tween(200)) },
                                    ) {
                                        composable(Routes.MAIN) {
                                            MainScreen(
                                                onOpenHistory = {
                                                    nav.navigate(Routes.HISTORY) { launchSingleTop = true }
                                                },
                                                onCycleAngle = ::cycleAngle,
                                                restoreExpression = standardRestore,
                                                onRecord = { expr, result ->
                                                    record(
                                                        "calc.standard",
                                                        calculatorLabel,
                                                        calculatorLabel,
                                                        expr,
                                                        result,
                                                        // 27-F13: carry the expression so a
                                                        // History tap can restore it.
                                                        values = mapOf("expression" to expr),
                                                    )
                                                },
                                            )
                                        }
                                        composable(Routes.TOOLS) {
                                            // Shell note: the page draws all the way behind
                                            // the floating dock; ToolsScreen adds the dock
                                            // height to its scroll content padding instead,
                                            // so the glass blurs real content rather than a
                                            // blank inset strip.
                                            ToolsScreen(
                                                onOpenCategory = {
                                                    nav.navigate(Routes.category(it)) { launchSingleTop = true }
                                                },
                                                onOpenTool = ::openTool,
                                                onSearchActiveChange = { toolsSearchActive = it },
                                                favorites = favorites,
                                                recents = recents,
                                                onOpenScientific = {
                                                    nav.navigate(Routes.SCIENTIFIC) { launchSingleTop = true }
                                                },
                                                onOpenAi = {
                                                    nav.navigate(Routes.AI) { launchSingleTop = true }
                                                },
                                            )
                                        }
                                        composable(Routes.SCIENTIFIC) {
                                            ScientificScreen(
                                                onBack = { nav.popBackStack() },
                                                onCycleAngle = ::cycleAngle,
                                                restoreExpression = scientificRestore,
                                                onOpenHistory = {
                                                    nav.navigate(Routes.HISTORY) { launchSingleTop = true }
                                                },
                                                onRecord = { expr, result ->
                                                    record(
                                                        "calc.scientific",
                                                        scientificLabel,
                                                        calculatorLabel,
                                                        expr,
                                                        result,
                                                        values = mapOf("expression" to expr),
                                                    )
                                                },
                                            )
                                        }
                                        composable(Routes.SEARCH) {
                                            // Kept as a valid destination: search is
                                            // now inside Tools, but old saved state
                                            // and deep links must still resolve.
                                            SearchScreen(
                                                favorites = favorites,
                                                onBack = { nav.popBackStack() },
                                                onOpenTool = ::openTool,
                                                // 27-F17: the result star toggles favourites.
                                                onToggleFavorite = { id ->
                                                    scope.launch { container.settings.toggleFavorite(id) }
                                                },
                                                // Batch I: scientific/AI pseudo-results route like Tools does.
                                                onOpenScientific = {
                                                    nav.navigate(Routes.SCIENTIFIC) { launchSingleTop = true }
                                                },
                                                onOpenAi = {
                                                    nav.navigate(Routes.AI) { launchSingleTop = true }
                                                },
                                            )
                                        }
                                        composable(
                                            route = Routes.HISTORY,
                                            enterTransition = { historyLikeEnter() },
                                            exitTransition = { fadeOut(animationSpec = tween(200)) },
                                            popEnterTransition = { historyLikeEnter() },
                                            popExitTransition = { fadeOut(animationSpec = tween(200)) },
                                        ) {
                                            HistoryScreen(
                                                history = history,
                                                onBack = { nav.popBackStack() },
                                                onOpenTool = { toolId, values ->
                                                    // The two calculators are screens, not tools in
                                                    // the registry. Open them directly instead of
                                                    // sending their ids to the tool host, which
                                                    // would report "Tool unavailable".
                                                    when (HistoryOpenTarget.forToolId(toolId)) {
                                                        // 19-2: pop back to the existing calculator
                                                        // instead of pushing a duplicate instance.
                                                        HistoryOpenTarget.Calculator -> {
                                                            // 27-F13: restore the saved expression
                                                            // when present. HistoryScreen passes only
                                                            // (toolId, values), so entries recorded
                                                            // before calculator values existed (empty
                                                            // map) simply navigate as before.
                                                            val expression = (values["expression"] ?: values["input"])
                                                                ?.takeIf { it.isNotBlank() }
                                                            if (expression != null) {
                                                                standardRestore = CalculatorExpressionRestore(
                                                                    expression,
                                                                    System.currentTimeMillis(),
                                                                )
                                                            }
                                                            nav.navigate(Routes.MAIN) {
                                                                launchSingleTop = true
                                                                popUpTo(Routes.MAIN) { inclusive = false }
                                                            }
                                                        }
                                                        HistoryOpenTarget.Scientific -> {
                                                            val expression = (values["expression"] ?: values["input"])
                                                                ?.takeIf { it.isNotBlank() }
                                                            if (expression != null) {
                                                                scientificRestore = CalculatorExpressionRestore(
                                                                    expression,
                                                                    System.currentTimeMillis(),
                                                                )
                                                            }
                                                            nav.navigate(Routes.SCIENTIFIC) {
                                                                launchSingleTop = true
                                                                popUpTo(Routes.SCIENTIFIC) { inclusive = false }
                                                            }
                                                        }
                                                        HistoryOpenTarget.AiSolver ->
                                                            nav.navigate(Routes.AI) {
                                                                launchSingleTop = true
                                                                popUpTo(Routes.AI) { inclusive = false }
                                                            }
                                                        is HistoryOpenTarget.Tool -> {
                                                            // The saved problem is handed over, so that the
                                                            // tool opens with it already in its fields.
                                                            // 19-16: only for tools in this build; an
                                                            // unknown id must not fill the single slot.
                                                            if (ToolRegistry.byId(toolId) != null) {
                                                                container.handoff.handOver(toolId, values)
                                                            }
                                                            openTool(toolId)
                                                        }
                                                    }
                                                },
                                                onDelete = { id -> scope.launch { container.history.remove(id) } },
                                                onClearAll = { scope.launch { container.history.clear() } },
                                            )
                                        }
                                        composable(Routes.SETTINGS) { SettingsDestination(initialSection = null) }
                                        composable(
                                            Routes.SETTINGS_APPEARANCE,
                                            deepLinks = listOf(
                                                navDeepLink { uriPattern = "calcsuite://settings/appearance" },
                                            ),
                                        ) { SettingsDestination(initialSection = "appearance") }
                                        composable(
                                            route = Routes.AI,
                                            enterTransition = { historyLikeEnter() },
                                            exitTransition = { fadeOut(animationSpec = tween(200)) },
                                            popEnterTransition = { historyLikeEnter() },
                                            popExitTransition = { fadeOut(animationSpec = tween(200)) },
                                        ) {
                                            val viewModel = androidx.lifecycle.viewmodel.compose.viewModel<AiViewModel>()
                                            AiSolveScreen(
                                                viewModel = viewModel,
                                                configured = aiSettings.isConfigured,
                                                onOpenSettings = {
                                                    nav.navigate(Routes.AI_SETTINGS) { launchSingleTop = true }
                                                },
                                                onOpenTool = { toolId, values ->
                                                    // The problem is handed over, and the tool opens
                                                    // with it already in its fields.
                                                    container.handoff.handOver(toolId, values)
                                                    openTool(toolId)
                                                },
                                                onBack = { nav.popBackStack() },
                                                onCopy = { text ->
                                                    scope.launch { container.history.addCopy(text) }
                                                },
                                            )
                                        }
                                        composable(Routes.AI_SETTINGS) {
                                            AiSettingsScreen(
                                                settings = aiSettings,
                                                onSetProvider = { provider ->
                                                    scope.launch { container.ai.setProvider(provider) }
                                                },
                                                onSetModel = { model ->
                                                    scope.launch { container.ai.setModel(model) }
                                                },
                                                onSetApiKey = { key ->
                                                    container.ai.setApiKey(aiSettings.provider, key)
                                                },
                                                onClearApiKey = {
                                                    scope.launch { container.ai.clearApiKey() }
                                                },
                                                onTestConnection = { provider, model, key ->
                                                    com.calcsuite.ai.AiConnectionTest.check(
                                                        provider = provider,
                                                        model = model,
                                                        apiKey = key,
                                                        savedKey = if (key.isBlank()) {
                                                            container.ai.apiKey(provider)
                                                        } else {
                                                            key
                                                        },
                                                    )
                                                },
                                                onBack = { nav.popBackStack() },
                                            )
                                        }
                                        composable(
                                            Routes.CATEGORY,
                                            arguments = listOf(navArgument("categoryId") { type = NavType.StringType }),
                                        ) { entry ->
                                            val categoryId = entry.arguments?.getString("categoryId").orEmpty()
                                            CategoryScreen(
                                                categoryId = categoryId,
                                                favorites = favorites,
                                                onBack = { nav.popBackStack() },
                                                onOpenTool = ::openTool,
                                                onToggleFavorite = { id -> scope.launch { container.settings.toggleFavorite(id) } },
                                            )
                                        }
                                        composable(
                                            Routes.TOOL,
                                            arguments = listOf(navArgument("toolId") { type = NavType.StringType }),
                                            // Widget/external deep links: calcsuite://tool/<toolId>.
                                            deepLinks = listOf(navDeepLink { uriPattern = "calcsuite://tool/{toolId}" }),
                                        ) { entry ->
                                            val toolId = entry.arguments?.getString("toolId").orEmpty()
                                            val tool = ToolRegistry.byId(toolId)
                                            if (tool == null) {
                                                // A tool that is not in this build — a history entry
                                                // from an older version, say — must not leave an
                                                // empty screen behind. The user is told what is
                                                // missing and can go back.
                                                // 19-16: speak for the abandoned handoff slot.
                                                LaunchedEffect(Unit) { container.handoff.clear() }
                                                MissingToolRoute(
                                                    toolId = toolId,
                                                    onBack = { nav.popBackStack() },
                                                )
                                            } else {
                                                // The values of a problem handed over from another
                                                // screen, such as the AI problem solver. They are
                                                // taken once, so that a later visit to the same
                                                // tool opens with its own values.
                                                val prefill = remember(toolId) { container.handoff.take(toolId) }
                                                ToolHostScreen(
                                                    tool = tool,
                                                    // 27-F18: canonical id (tool.id); the raw nav
                                                    // id inverts the star for legacy-id entries.
                                                    favorite = tool.id in favorites,
                                                    onBack = { nav.popBackStack() },
                                                    onToggleFavorite = {
                                                        scope.launch { container.settings.toggleFavorite(toolId) }
                                                    },
                                                    onRecord = com.calcsuite.ui.tools.HistoryRecorder {
                                                            input, result, values ->
                                                        record(
                                                            tool.id,
                                                            tool.title,
                                                            tool.category.label,
                                                            input,
                                                            result,
                                                            values,
                                                        )
                                                    },
                                                    onOpenTool = ::openTool,
                                                    prefill = prefill,
                                                )
                                            }
                                        }
                                    }
                                }

                                // Shell note: the bar always resets the idle timer on
                                // selection, including a re-tap of the current tab;
                                // only navigation is skipped in that case so the
                                // destination's saved state is not disturbed.
                                AnimatedVisibility(
                                    visible = barShown,
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        // Shell note: lift the pill above the navigation-bar
                                        // inset (gesture area); 14.dp stays as the minimum
                                        // when the bars are hidden and report no inset.
                                        .windowInsetsPadding(
                                            WindowInsets.navigationBars.only(WindowInsetsSides.Bottom),
                                        )
                                        .padding(bottom = 14.dp),
                                    enter = slideInVertically(animationSpec = tween(200)) { it } +
                                        fadeIn(animationSpec = tween(200)),
                                    exit = slideOutVertically(animationSpec = tween(200)) { it } +
                                        fadeOut(animationSpec = tween(200)),
                                ) {
                                    BottomDockBar(
                                        items = dockItems,
                                        selectedIndex = tabIndex(selectedTab),
                                        // Holding or dragging the dock pauses auto-hide for
                                        // the whole gesture, including a long hold that has not
                                        // released yet.
                                        onGestureStart = {
                                            autoHide.onGestureStart(SystemClock.uptimeMillis())
                                            syncDockVisibility()
                                        },
                                        onGestureEnd = {
                                            autoHide.onGestureEnd(SystemClock.uptimeMillis())
                                            syncDockVisibility()
                                        },
                                        onSelect = { index ->
                                            autoHide.onInteraction(SystemClock.uptimeMillis())
                                            syncDockVisibility()
                                            val tab = tabForIndex(index)
                                            if (tab != null && tab.route != currentRoute) {
                                                nav.navigate(tab.route) {
                                                    popUpTo(Routes.MAIN) { saveState = true }
                                                    launchSingleTop = true
                                                    restoreState = true
                                                }
                                            }
                                        },
                                        modifier = Modifier
                                            // Three destinations do not need a full-width bar;
                                            // 280 dp keeps the icons close together and the pill
                                            // comfortably clear of both screen edges.
                                            .widthIn(max = 280.dp)
                                            .onGloballyPositioned { coordinates ->
                                            // Rect in root coordinates for the blur clip.
                                            val root = rootCoordinates
                                            val rect = if (root != null && root.isAttached) {
                                                val p = coordinates.boundsInRoot().topLeft
                                                Rect(
                                                    p.x,
                                                    p.y,
                                                    p.x + coordinates.size.width,
                                                    p.y + coordinates.size.height,
                                                )
                                            } else {
                                                coordinates.boundsInRoot()
                                            }
                                            if (dockRect != rect) dockRect = rect
                                            // Keep the last good height while the bar
                                            // animates away; a zero-size exit frame
                                            // must not collapse the pages' inset.
                                            val h = coordinates.size.height
                                            if (h > 0 && dockHeightPx != h) dockHeightPx = h
                                        },
                                    )
                                }

                                // Shell note: the handle is the only way back
                                // while the bar is hidden; DockAutoHideState
                                // guarantees isHandleVisible == !isVisible.
                                AnimatedVisibility(
                                    visible = handleShown,
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        // Shell note: same navigation-bar lift as the pill,
                                        // with an 8.dp minimum so the capsule is never
                                        // seated flush in the gesture area.
                                        .windowInsetsPadding(
                                            WindowInsets.navigationBars.only(WindowInsetsSides.Bottom),
                                        )
                                        .padding(bottom = 8.dp),
                                    // 19-13: delay the handle enter by the bar's
                                    // 200ms exit so pill and capsule never overlap
                                    // mid-transition (both clickable then).
                                    enter = slideInVertically(animationSpec = tween(200, delayMillis = 200)) { it } +
                                        fadeIn(animationSpec = tween(200, delayMillis = 200)),
                                    exit = slideOutVertically(animationSpec = tween(200)) { it } +
                                        fadeOut(animationSpec = tween(200)),
                                ) {
                                    DockRestoreHandle(
                                        onClick = {
                                            autoHide.onHandleClicked(SystemClock.uptimeMillis())
                                            syncDockVisibility()
                                        },
                                    )
                                }

                                // Persistence problems are rare but must be visible:
                                // defaults or a quarantined document are in use, and a
                                // failed write may not have been saved.
                                if (historyCorrupt || storageProblem) {
                                    Column(
                                        Modifier
                                            .align(Alignment.TopCenter)
                                            .fillMaxWidth()
                                            // 19-15: stay below the status bar / cutout
                                            // instead of pinning over page headers.
                                            .windowInsetsPadding(
                                                WindowInsets.safeDrawing.only(WindowInsetsSides.Top),
                                            )
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                    ) {
                                        if (historyCorrupt) {
                                            ErrorNotice(stringResource(R.string.common_history_corrupt))
                                        }
                                        if (storageProblem) {
                                            ErrorNotice(stringResource(R.string.common_storage_error))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

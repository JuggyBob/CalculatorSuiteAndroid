package com.calcsuite.ui.screens

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Numbers
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Download
import com.calcsuite.data.BackupIO
import com.calcsuite.data.BackupMerge
import com.calcsuite.data.BackupSnapshot
import com.calcsuite.data.PresetWriteResult
import com.calcsuite.ui.LocalApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.calcsuite.R
import com.calcsuite.core.Num
import com.calcsuite.core.ThousandsSeparator
import com.calcsuite.data.AppLanguage
import com.calcsuite.data.Settings
import com.calcsuite.data.ToolCategory
import com.calcsuite.data.ToolRegistry
import com.calcsuite.data.WIDGET_TOOL_CALCULATOR_ID
import com.calcsuite.expr.AngleMode
import com.calcsuite.ui.components.InfoNote
import com.calcsuite.ui.components.LocalBottomDockState
import com.calcsuite.ui.components.PageTopBar
import com.calcsuite.ui.components.Option
import com.calcsuite.ui.components.SectionCard
import com.calcsuite.ui.components.SelectField
import com.calcsuite.ui.i18n.toolTitle
import com.calcsuite.ui.components.clickableRow
import com.calcsuite.ui.components.rememberFmt
import com.calcsuite.ui.theme.Accent
import com.calcsuite.ui.theme.AccentPreset
import com.calcsuite.ui.theme.AppFont
import com.calcsuite.ui.theme.AppFonts
import com.calcsuite.ui.theme.ThemeMode
import com.calcsuite.ui.theme.accentScheme
import com.calcsuite.ui.update.AboutDialog
import com.calcsuite.ui.update.InstallOutcome
import com.calcsuite.ui.update.UpdateCard
import com.calcsuite.ui.update.UpdateUiState
import com.calcsuite.ui.update.UpdateViewModel
import com.calcsuite.updater.ReleaseInfo
import com.calcsuite.updater.SafeLinks
import java.io.File
import java.math.BigDecimal
import kotlinx.coroutines.launch

/** The screen the user is on. The hub is the entry point; pages are internal. */
private enum class SettingsPage(@StringRes val titleRes: Int) {
    Hub(R.string.settings_page_settings),
    // The constant keeps its name for saved state; only the title is localised.
    Appearance(R.string.settings_page_preferences),
    Calculation(R.string.settings_page_calculation),
    HistoryAndData(R.string.settings_page_history_and_data),
    About(R.string.settings_page_about),
    Support(R.string.settings_page_support),
}

/**
 * The page swap: a 200 ms crossfade with a short horizontal slide.
 *
 * A subpage opens by coming in from the right and pushes the old page out to
 * the left; going back to the hub reverses both. The slide is only a fraction
 * of the width so the transition never looks like a full screen push.
 */
private fun settingsPageTransform(forward: Boolean): ContentTransform {
    val enter = fadeIn(animationSpec = tween(200)) + slideInHorizontally(
        animationSpec = tween(200),
        initialOffsetX = { width -> if (forward) width / 8 else -width / 8 },
    )
    val exit = fadeOut(animationSpec = tween(200)) + slideOutHorizontally(
        animationSpec = tween(200),
        targetOffsetX = { width -> if (forward) -width / 8 else width / 8 },
    )
    return enter togetherWith exit
}

/** Renders the same 1 234 567.89 the app would show, for the settings preview. */
private fun sampleNumber(separator: ThousandsSeparator, decimalMark: Char): String {
    val seps = Num.Sep(decimalMark, separator.resolve(decimalMark))
    return Num.format(BigDecimal("1234567.89"), 12, seps)
}

/**
 * Opens a page of the web in whatever the phone uses for that.
 *
 * A phone without a browser has nothing to show the page in, so the failure
 * is passed over rather than taken as an error of the app.
 */
private fun openPage(context: Context, address: String) {
    // The address comes from release metadata: do not launch an implicit
    // intent for anything but an explicit https link to github.com.
    val safe = SafeLinks.releasePageUrl(address) ?: return
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, safe.toUri()))
    } catch (e: Exception) {
        // Nothing on the phone can show a web page: say so instead of silence.
        Toast.makeText(context, R.string.settings_open_page_failed, Toast.LENGTH_SHORT).show()
    }
}

@Composable
fun SettingsScreen(
    settings: Settings,
    historyCount: Int,
    onBack: () -> Unit,
    onSetTheme: (ThemeMode) -> Unit,
    onSetAngle: (AngleMode) -> Unit,
    onSetPrecision: (Int) -> Unit,
    onSetGrouping: (Boolean) -> Unit,
    onSetThousandsSeparator: (ThousandsSeparator) -> Unit,
    onSetHaptics: (Boolean) -> Unit,
    onSetDynamicColor: (Boolean) -> Unit,
    /** The accent the user has chosen, and the way to change it. */
    accent: Accent = Accent.DEFAULT,
    onSetAccent: (Accent) -> Unit = {},
    /** The stored font id and language tag, resolved for the pickers. */
    onSetFont: (String) -> Unit = {},
    onSetLanguage: (String) -> Unit = {},
    onClearHistory: () -> Unit,
    /** The app-shell updater, shared with the startup gate when supplied. */
    updateViewModel: UpdateViewModel? = null,
    /** Lets the host hide its dock while a settings subpage is open. */
    onSubpageChanged: (Boolean) -> Unit = {},
    checkOnStart: Boolean = settings.checkOnStart,
    onSetCheckOnStart: (Boolean) -> Unit = {},
    /** Home-screen widget quick-button targets (tool ids) and their setter. */
    widgetButtons: List<String> = Settings.DEFAULT.widgetButtons,
    onSetWidgetButton: (Int, String) -> Unit = { _, _ -> },
    /** Deep-link section to open on ("appearance", ...); null opens the hub. */
    initialSection: String? = null,
) {
    // Which page is showing. Saved so a rotation does not drop the user back
    // to the hub, and kept here rather than in navigation routes.
    var page by rememberSaveable {
        mutableStateOf(
            when (initialSection) {
                "appearance" -> SettingsPage.Appearance
                "calculation" -> SettingsPage.Calculation
                "history" -> SettingsPage.HistoryAndData
                "about" -> SettingsPage.About
                "support" -> SettingsPage.Support
                else -> SettingsPage.Hub
            },
        )
    }
    val scope = rememberCoroutineScope()
    val dock = LocalBottomDockState.current
    val dockContentPadding = if (dock.visible) dock.topInset else 0.dp
    val updater = updateViewModel ?: viewModel<UpdateViewModel>()

    LaunchedEffect(page) {
        onSubpageChanged(page != SettingsPage.Hub)
    }

    // The startup dialog's Update action lands on the existing Updates card.
    // The request is process-scoped in the shared ViewModel, so it also survives
    // the Activity recreation that a locale change can cause.
    LaunchedEffect(updater.updatesUiRequest) {
        if (updater.updatesUiRequest > 0) {
            page = SettingsPage.About
            updater.consumeUpdatesUiRequest()
        }
    }

    var confirmClear by rememberSaveable { mutableStateOf(false) }

    // The pickers show the resolved choices, so a damaged stored id or tag
    // displays the same fallback the theme and MainActivity actually use.
    val currentFont = remember(settings.fontId) { AppFonts.find(settings.fontId) }
    val currentLanguage = remember(settings.languageTag) { AppLanguage.fromTag(settings.languageTag) }

    // The updater, and the About screen that shows the notes of the newest
    // release.
    val context = LocalContext.current
    // Resolved here: installUpdate() is a plain function, not a composable.
    val installerOpenFailed = stringResource(R.string.settings_install_open_failed)
    val settingsOpenFailed = stringResource(R.string.settings_install_settings_failed)
    val updateState by updater.state.collectAsStateWithLifecycle()
    val installedVersion = remember { updater.installedVersion() }
    var showAbout by rememberSaveable { mutableStateOf(false) }
    var cachedRelease by remember { mutableStateOf<ReleaseInfo?>(null) }

    // The release that is on show: the one that was just read, or the last one
    // that was read on this device, so that the notes are there offline too.
    val freshRelease: ReleaseInfo? = when (val state = updateState) {
        is UpdateUiState.Available -> state.release
        is UpdateUiState.Downloading -> state.release
        is UpdateUiState.Ready -> state.release
        is UpdateUiState.NoPackage -> state.release
        is UpdateUiState.UpToDate -> state.release
        else -> null
    }
    val aboutRelease: ReleaseInfo? = freshRelease ?: cachedRelease
    val notesAreCached = freshRelease == null && cachedRelease != null

    // When the About screen opens, the notes of the last release that was read
    // are shown until a check brings newer ones.
    LaunchedEffect(showAbout) {
        // Batch I (F7): reload on every open so the dialog never poses with
        // a cache captured by an earlier instance of this screen.
        if (showAbout) {
            cachedRelease = updater.cachedRelease()
        }
    }

    /** Opens the installer for a downloaded update. */
    fun installUpdate(file: File) {
        // The package check reads the whole APK; do it off the main thread and
        // come back on this screen's scope before starting an Activity.
        scope.launch {
            when (val outcome = updater.install(file)) {
                is InstallOutcome.Started -> {
                    try {
                        context.startActivity(updater.installIntent(file))
                    } catch (e: Exception) {
                        updater.reportProblem(installerOpenFailed)
                    }
                }
                is InstallOutcome.NeedsPermission -> {
                    try {
                        context.startActivity(updater.unknownSourcesIntent())
                    } catch (e: Exception) {
                        updater.reportProblem(settingsOpenFailed)
                    }
                }
                is InstallOutcome.Refused -> updater.reportProblem(outcome.message)
            }
        }
    }

    // Back walks one level at a time: a page goes to the hub, and the hub
    // leaves settings through the callback the host supplied. Only subpages
    // show the top-bar arrow; the hub's old arrow returned to the calculator
    // and was left over from the pre-dock layout.
    fun goBack() {
        if (page == SettingsPage.Hub) onBack() else page = SettingsPage.Hub
    }

    BackHandler(onBack = ::goBack)

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // The shared 56 dp safe-inset header puts Settings at the same height as
        // Tools and the calculator toolbar. Only subpages get the back arrow;
        // the hub has none. Only the body animates, so the arrow never jumps.
        PageTopBar(
            title = stringResource(page.titleRes),
            onBack = if (page == SettingsPage.Hub) null else ::goBack,
        )
        AnimatedContent(
            targetState = page,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            label = "SettingsPage",
            transitionSpec = {
                settingsPageTransform(targetState.ordinal > initialState.ordinal)
            },
        ) { targetPage ->
            // AnimatedContent lays its content out in a Box. Emitting several
            // cards straight into it stacked them on top of each other, which is
            // why About's update card and History's clear-history card were
            // hidden. Every page gets one scrollable Column of its own.
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(
                        start = 16.dp,
                        end = 16.dp,
                        bottom = 16.dp + dockContentPadding,
                    ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (targetPage) {
                    SettingsPage.Hub -> SettingsHub(
                        historyCount = historyCount,
                        installedVersion = installedVersion,
                        onOpen = { page = it },
                    )

                    SettingsPage.Appearance -> PreferencesPage(
                        settings = settings,
                        currentFont = currentFont,
                        currentLanguage = currentLanguage,
                        onSetTheme = onSetTheme,
                        onSetDynamicColor = onSetDynamicColor,
                        accent = accent,
                        onSetAccent = onSetAccent,
                        onSetFont = onSetFont,
                        onSetLanguage = onSetLanguage,
                        widgetButtons = widgetButtons,
                        onSetWidgetButton = onSetWidgetButton,
                    )

                    SettingsPage.Calculation -> CalculationPage(
                        settings = settings,
                        onSetAngle = onSetAngle,
                        onSetPrecision = onSetPrecision,
                        onSetGrouping = onSetGrouping,
                        onSetThousandsSeparator = onSetThousandsSeparator,
                        onSetHaptics = onSetHaptics,
                    )

                    SettingsPage.HistoryAndData -> HistoryAndDataPage(
                        historyCount = historyCount,
                        onClearHistory = { confirmClear = true },
                    )

                    SettingsPage.About -> AboutPage(
                        state = updateState,
                        installedVersion = installedVersion,
                        checkOnStart = checkOnStart,
                        onSetCheckOnStart = onSetCheckOnStart,
                        onCheck = { updater.check() },
                        onDownload = { updater.download() },
                        onCancel = { updater.cancelDownload() },
                        onInstall = {
                            val state = updateState
                            if (state is UpdateUiState.Ready) installUpdate(state.file)
                        },
                        onOpenReleasePage = { openPage(context, it) },
                        onOpenAbout = { showAbout = true },
                        installProblem = updater.installProblemMessage,
                    )

                    SettingsPage.Support -> SupportPage()
                }
            }
        }
    }

    // Dialogs live at the root so their state survives moving between pages.
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.settings_clear_history_title)) },
            text = {
                Text(
                    pluralStringResource(
                        R.plurals.settings_clear_history_message,
                        historyCount,
                        historyCount,
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    onClearHistory()
                }) { Text(stringResource(R.string.settings_clear_all)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) {
                    Text(stringResource(R.string.pref_cancel))
                }
            },
        )
    }

    if (showAbout) {
        AboutDialog(
            installedVersion = installedVersion,
            release = aboutRelease,
            fromCache = notesAreCached,
            state = updateState,
            onCheck = { updater.check() },
            onDownload = { updater.download() },
            onCancel = { updater.cancelDownload() },
            onInstall = {
                val state = updateState
                if (state is UpdateUiState.Ready) installUpdate(state.file)
            },
            onOpenReleasePage = { openPage(context, it) },
            installProblem = updater.installProblemMessage,
            onDismiss = { showAbout = false },
        )
    }
}

/** The hub: five icon-bearing rows, each opening one page. */
@Composable
private fun SettingsHub(
    historyCount: Int,
    installedVersion: String,
    onOpen: (SettingsPage) -> Unit,
) {
    val chevron: @Composable () -> Unit = {
        Icon(
            Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    val supportCd = stringResource(R.string.settings_page_support)
    SectionCard {
        SettingsRow(
            icon = Icons.Filled.Palette,
            label = stringResource(R.string.settings_page_preferences),
            description = stringResource(R.string.settings_preferences_description),
            onClick = { onOpen(SettingsPage.Appearance) },
            trailing = chevron,
        )
        SettingsRow(
            icon = Icons.Filled.Calculate,
            label = stringResource(R.string.settings_page_calculation),
            description = stringResource(R.string.settings_calculation_description),
            onClick = { onOpen(SettingsPage.Calculation) },
            trailing = chevron,
        )
        SettingsRow(
            icon = Icons.Filled.History,
            label = stringResource(R.string.settings_page_history_and_data),
            description = pluralStringResource(
                R.plurals.settings_history_count,
                historyCount,
                historyCount,
            ),
            onClick = { onOpen(SettingsPage.HistoryAndData) },
            trailing = chevron,
        )
        SettingsRow(
            icon = Icons.Filled.Info,
            label = stringResource(R.string.settings_page_about),
            description = stringResource(R.string.settings_about_description, installedVersion),
            onClick = { onOpen(SettingsPage.About) },
            trailing = chevron,
        )
        SettingsRow(
            icon = Icons.Filled.Subscriptions,
            label = stringResource(R.string.settings_page_support),
            description = stringResource(R.string.settings_support_description),
            onClick = { onOpen(SettingsPage.Support) },
            trailing = chevron,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .semantics { contentDescription = supportCd }
                .testTag("settings_support_row"),
        )
    }
}

/** Language, font, theme, system colours and the accent colour. */
@Composable
private fun PreferencesPage(
    settings: Settings,
    currentFont: AppFont,
    currentLanguage: AppLanguage,
    onSetTheme: (ThemeMode) -> Unit,
    onSetDynamicColor: (Boolean) -> Unit,
    accent: Accent,
    onSetAccent: (Accent) -> Unit,
    onSetFont: (String) -> Unit,
    onSetLanguage: (String) -> Unit,
    widgetButtons: List<String>,
    onSetWidgetButton: (Int, String) -> Unit,
) {
    var fontPickerOpen by rememberSaveable { mutableStateOf(false) }
    var languagePickerOpen by rememberSaveable { mutableStateOf(false) }

    val chevron: @Composable () -> Unit = {
        Icon(
            Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    SectionCard {
        // The language flag is the leading glyph instead of an icon: it also
        // tells the user at a glance which language is currently in force.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickableRow { languagePickerOpen = true }
                .padding(vertical = 8.dp)
                .testTag("prefs_language_row"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                currentLanguage.flag,
                fontSize = 22.sp,
                modifier = Modifier.padding(end = 16.dp),
            )
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.pref_language),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    currentLanguage.displayName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            chevron()
        }

        // The chosen name is drawn in the chosen face: the theme already
        // applies that family to the app's typography, and repeating it here
        // makes the row a live preview even before the sheet is opened.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickableRow { fontPickerOpen = true }
                .padding(vertical = 8.dp)
                .testTag("prefs_font_row"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Filled.TextFields,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 16.dp).size(24.dp),
            )
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.pref_font), style = MaterialTheme.typography.bodyLarge)
                Text(
                    AppFonts.displayNameOf(currentFont),
                    fontFamily = currentFont.family,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            chevron()
        }

        SettingsChoiceRow(
            icon = Icons.Filled.DarkMode,
            label = stringResource(R.string.pref_theme),
            options = listOf(
                ThemeMode.System to stringResource(R.string.pref_theme_system),
                ThemeMode.Light to stringResource(R.string.pref_theme_light),
                ThemeMode.Dark to stringResource(R.string.pref_theme_dark),
                ThemeMode.Amoled to stringResource(R.string.pref_theme_amoled),
            ),
            selected = settings.themeMode,
            onSelect = onSetTheme,
        )
        SettingsToggleRow(
            icon = Icons.Filled.Tune,
            label = stringResource(R.string.pref_system_colours),
            description = stringResource(R.string.pref_system_colours_description),
            checked = settings.dynamicColor,
            onCheckedChange = onSetDynamicColor,
        )
        AccentRow(accent = accent, onSetAccent = onSetAccent)
    }

    // Home-screen widget quick buttons: three tool pickers (the built-in
    // Calculator destination first), written through to the widget on change.
    val widgetOptions = listOf(
        Option(WIDGET_TOOL_CALCULATOR_ID, stringResource(R.string.widget_btn_calculator)),
    ) + ToolRegistry.all.map { Option(it.id, toolTitle(it)) }
    SectionCard(title = stringResource(R.string.settings_widget_title)) {
        Text(
            stringResource(R.string.settings_widget_description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        SelectField(
            label = stringResource(R.string.settings_widget_button_1),
            options = widgetOptions,
            selected = widgetButtons.getOrElse(0) { WIDGET_TOOL_CALCULATOR_ID },
            onSelect = { onSetWidgetButton(0, it) },
        )
        SelectField(
            label = stringResource(R.string.settings_widget_button_2),
            options = widgetOptions,
            selected = widgetButtons.getOrElse(1) { "" },
            onSelect = { onSetWidgetButton(1, it) },
        )
        SelectField(
            label = stringResource(R.string.settings_widget_button_3),
            options = widgetOptions,
            selected = widgetButtons.getOrElse(2) { "" },
            onSelect = { onSetWidgetButton(2, it) },
        )
    }

    if (fontPickerOpen) {
        FontPickerSheet(
            selectedId = currentFont.id,
            onSelect = { id ->
                onSetFont(id)
                fontPickerOpen = false
            },
            onDismiss = { fontPickerOpen = false },
        )
    }
    if (languagePickerOpen) {
        LanguagePickerSheet(
            selectedTag = currentLanguage.tag,
            onSelect = { tag ->
                onSetLanguage(tag)
                languagePickerOpen = false
            },
            onDismiss = { languagePickerOpen = false },
        )
    }
}

/** The calculation settings, unchanged except for the leading icons. */
@Composable
private fun CalculationPage(
    settings: Settings,
    onSetAngle: (AngleMode) -> Unit,
    onSetPrecision: (Int) -> Unit,
    onSetGrouping: (Boolean) -> Unit,
    onSetThousandsSeparator: (ThousandsSeparator) -> Unit,
    onSetHaptics: (Boolean) -> Unit,
) {
    // The same decimal mark the rest of the app displays with, so the warning
    // below can never disagree with what is on screen.
    val decimalMark = rememberFmt().decimalSeparator

    SectionCard {
        SettingsChoiceRow(
            icon = Icons.Filled.RotateRight,
            label = stringResource(R.string.pref_angle),
            options = listOf(
                AngleMode.DEG to stringResource(R.string.pref_angle_degrees),
                AngleMode.RAD to stringResource(R.string.pref_angle_radians),
                AngleMode.GRAD to stringResource(R.string.pref_angle_gradians),
            ),
            selected = settings.angleMode,
            onSelect = onSetAngle,
        )
        SettingsControlRow(
            icon = Icons.Filled.Numbers,
            label = stringResource(R.string.pref_precision),
            value = pluralStringResource(
                R.plurals.pref_precision_value,
                settings.precision,
                settings.precision,
            ),
        ) {
            Slider(
                value = settings.precision.toFloat(),
                onValueChange = { onSetPrecision(it.toInt()) },
                valueRange = Num.MIN_PRECISION.toFloat()..Num.MAX_PRECISION.toFloat(),
                steps = Num.MAX_PRECISION - Num.MIN_PRECISION - 1,
            )
        }
        SettingsToggleRow(
            icon = Icons.Filled.FormatListNumbered,
            label = stringResource(R.string.pref_thousands_separators),
            description = stringResource(R.string.pref_thousands_separators_description),
            checked = settings.grouping,
            onCheckedChange = onSetGrouping,
        )
        SettingsChoiceRow(
            icon = Icons.Filled.MoreHoriz,
            label = stringResource(R.string.pref_separator_style),
            options = ThousandsSeparator.entries.map {
                it to stringResource(it.labelRes)
            },
            selected = settings.thousandsSeparator,
            onSelect = onSetThousandsSeparator,
            modifier = if (settings.grouping) Modifier else Modifier.alpha(0.4f),
        )
        if (settings.grouping) {
            InfoNote(
                stringResource(
                    R.string.pref_large_numbers,
                    sampleNumber(settings.thousandsSeparator, decimalMark),
                ),
                icon = Icons.Filled.Visibility,
            )
        }
        InfoNote(stringResource(R.string.pref_separator_note))
        // Batch F (01-F1): resolve() now falls back to locale grouping when the
        // chosen glyph equals the decimal mark, so the old ambiguity warning
        // can never trigger and was removed. The sample above shows the
        // effective result.
        SettingsToggleRow(
            icon = Icons.Filled.TouchApp,
            label = stringResource(R.string.pref_haptics),
            description = stringResource(R.string.pref_haptics_description),
            checked = settings.haptics,
            onCheckedChange = onSetHaptics,
        )
    }
}

/** Saved-calculation count, clearing it, and the data-source notes. */
@Composable
private fun HistoryAndDataPage(
    historyCount: Int,
    onClearHistory: () -> Unit,
) {
    SectionCard(title = stringResource(R.string.settings_history_section)) {
        SettingsRow(
            icon = Icons.Filled.History,
            label = stringResource(R.string.settings_saved_calculations),
            description = stringResource(R.string.settings_history_private),
        ) {
            Text("$historyCount", style = MaterialTheme.typography.bodyLarge)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Filled.DeleteSweep,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 16.dp).size(24.dp),
            )
            TextButton(
                onClick = onClearHistory,
                enabled = historyCount > 0,
            ) { Text(stringResource(R.string.settings_clear_all_history)) }
        }
    }

    BackupSection()

    SectionCard(title = stringResource(R.string.settings_data_sources)) {
        InfoNote(stringResource(R.string.settings_currency_sources_note))
        InfoNote(stringResource(R.string.settings_local_only_note))
    }
}

/**
 * Full backup export/import (Batch D): one versioned zip of settings,
 * favourites/recents, history, circuit presets and the current circuit.
 * The AI key is never included. Import offers replace-all or merge.
 */
@Composable
private fun BackupSection() {
    val context = LocalContext.current
    val resources = LocalResources.current
    val container = LocalApp.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var pendingImport by remember { mutableStateOf<BackupSnapshot?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val outcome = withContext(Dispatchers.IO) {
                    runCatching {
                        val s = container.settings.settings.first()
                        val snapshot = BackupSnapshot(
                            appVersion = context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "unknown",
                            exportedAt = System.currentTimeMillis(),
                            settings = linkedMapOf(
                                "theme_mode" to s.themeMode.name,
                                "angle_mode" to s.angleMode.name,
                                "precision" to s.precision.toString(),
                                "grouping" to s.grouping.toString(),
                                "thousands_separator" to s.thousandsSeparator.name,
                                "haptics" to s.haptics.toString(),
                                "dynamic_color" to s.dynamicColor.toString(),
                                "onboarding_complete" to s.onboardingComplete.toString(),
                                "check_on_start" to s.checkOnStart.toString(),
                                "accent" to s.accent,
                                "font_id" to s.fontId,
                                "language_tag" to s.languageTag,
                                "widget_button_1" to s.widgetButton1,
                                "widget_button_2" to s.widgetButton2,
                                "widget_button_3" to s.widgetButton3,
                            ),
                            favourites = container.settings.favorites.first().toList(),
                            recents = container.settings.recents.first(),
                            history = container.history.history.first(),
                            presets = container.circuitPresets
                                .presets(BackupSnapshot.CIRCUIT_TOOL_ID).first(),
                            currentCircuit = container.circuits
                                .circuit(BackupSnapshot.CIRCUIT_TOOL_ID).first(),
                        )
                        context.contentResolver.openOutputStream(uri)?.use { stream ->
                            BackupIO.writeZip(stream, snapshot)
                        } ?: error("no output stream")
                        snapshot
                    }
                }
                message = outcome.fold(
                    { snap ->
                        resources.getString(
                            R.string.settings_backup_export_done,
                            snap.history.size, snap.presets.size,
                        )
                    },
                    { e ->
                        resources.getString(
                            R.string.settings_backup_error,
                            e.message ?: e.javaClass.simpleName,
                        )
                    },
                )
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val outcome = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { stream ->
                            BackupIO.readZip(stream)
                        } ?: error("no input stream")
                    }
                }
                outcome.fold(
                    { snap -> pendingImport = snap },
                    { e ->
                        message = resources.getString(
                            R.string.settings_backup_error,
                            e.message ?: e.javaClass.simpleName,
                        )
                    },
                )
            }
        }
    }

    fun applyImport(snapshot: BackupSnapshot, replace: Boolean) {
        scope.launch {
            val counts = withContext(Dispatchers.IO) {
                var presetsSaved = 0
                if (replace) {
                    val repo = container.settings
                    val m = snapshot.settings
                    m["theme_mode"]?.let {
                        runCatching { ThemeMode.valueOf(it) }.getOrNull()?.let { v -> repo.setThemeMode(v) }
                    }
                    m["angle_mode"]?.let {
                        runCatching { com.calcsuite.expr.AngleMode.valueOf(it) }.getOrNull()
                            ?.let { v -> repo.setAngleMode(v) }
                    }
                    m["precision"]?.toIntOrNull()?.let { repo.setPrecision(it) }
                    m["grouping"]?.toBooleanStrictOrNull()?.let { repo.setGrouping(it) }
                    m["thousands_separator"]?.let {
                        runCatching { com.calcsuite.core.ThousandsSeparator.valueOf(it) }.getOrNull()
                            ?.let { v -> repo.setThousandsSeparator(v) }
                    }
                    m["haptics"]?.toBooleanStrictOrNull()?.let { repo.setHaptics(it) }
                    m["dynamic_color"]?.toBooleanStrictOrNull()?.let { repo.setDynamicColor(it) }
                    m["onboarding_complete"]?.toBooleanStrictOrNull()
                        ?.let { repo.setOnboardingComplete(it) }
                    m["check_on_start"]?.toBooleanStrictOrNull()?.let { repo.setCheckOnStart(it) }
                    m["accent"]?.let { repo.setAccent(it) }
                    m["font_id"]?.let { repo.setFont(it) }
                    m["language_tag"]?.let { repo.setLanguage(it) }
                    m["widget_button_1"]?.let { repo.setWidgetButton(0, it) }
                    m["widget_button_2"]?.let { repo.setWidgetButton(1, it) }
                    m["widget_button_3"]?.let { repo.setWidgetButton(2, it) }
                    com.calcsuite.ui.widget.CalcSuiteWidgetProvider.refresh(context)
                    repo.replaceFavorites(snapshot.favourites)
                    repo.replaceRecents(snapshot.recents)
                    container.history.replaceAll(snapshot.history)
                    container.circuitPresets.clear()
                    for (preset in snapshot.presets) {
                        val result = container.circuitPresets.saveAs(
                            preset.toolId, preset.name, preset.encoded, System.currentTimeMillis(),
                        )
                        if (result is PresetWriteResult.Saved) presetsSaved++
                    }
                    val toolId = BackupSnapshot.CIRCUIT_TOOL_ID
                    if (snapshot.currentCircuit != null) {
                        container.circuits.save(toolId, snapshot.currentCircuit)
                    } else {
                        container.circuits.clear(toolId)
                    }
                } else {
                    val favourites = container.settings.favorites.first()
                    container.settings.replaceFavorites(
                        BackupMerge.mergeIds(favourites.toList(), snapshot.favourites),
                    )
                    val recents = container.settings.recents.first()
                    container.settings.replaceRecents(
                        BackupMerge.mergeIds(recents, snapshot.recents),
                    )
                    val currentHistory = container.history.history.first()
                    container.history.replaceAll(
                        BackupMerge.mergeHistory(currentHistory, snapshot.history),
                    )
                    val toolId = BackupSnapshot.CIRCUIT_TOOL_ID
                    val existingNames = container.circuitPresets.presets(toolId).first()
                        .map { it.name.lowercase(Locale.ROOT) }.toSet()
                    for (preset in snapshot.presets) {
                        if (preset.name.lowercase(Locale.ROOT) in existingNames) continue
                        val result = container.circuitPresets.saveAs(
                            preset.toolId, preset.name, preset.encoded, System.currentTimeMillis(),
                        )
                        if (result is PresetWriteResult.Saved) presetsSaved++
                    }
                    if (snapshot.currentCircuit != null &&
                        container.circuits.circuit(toolId).first() == null
                    ) {
                        container.circuits.save(toolId, snapshot.currentCircuit)
                    }
                }
                snapshot.history.size to presetsSaved
            }
            message = resources.getString(
                R.string.settings_backup_import_done, counts.first, counts.second,
            )
            pendingImport = null
        }
    }

    SectionCard(title = stringResource(R.string.settings_backup_section)) {
        SettingsRow(
            icon = Icons.Filled.Backup,
            label = stringResource(R.string.settings_backup_export),
            description = stringResource(R.string.settings_backup_note),
        ) {
            TextButton(onClick = { exportLauncher.launch("calcsuite-backup.zip") }) {
                Text(stringResource(R.string.settings_backup_export))
            }
        }
        SettingsRow(
            icon = Icons.Filled.Download,
            label = stringResource(R.string.settings_backup_import),
            description = stringResource(R.string.settings_backup_note),
        ) {
            TextButton(
                onClick = { importLauncher.launch(arrayOf("application/zip", "application/json")) },
            ) {
                Text(stringResource(R.string.settings_backup_import))
            }
        }
    }
    message?.let { InfoNote(it) }

    pendingImport?.let { snapshot ->
        val dateText = remember(snapshot.exportedAt) {
            SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault())
                .format(Date(snapshot.exportedAt))
        }
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text(stringResource(R.string.settings_backup_import_title)) },
            text = {
                Text(
                    "${snapshot.appVersion} \u00B7 $dateText\n" +
                        stringResource(
                            R.string.settings_backup_import_done,
                            snapshot.history.size, snapshot.presets.size,
                        ),
                )
            },
            confirmButton = {
                TextButton(onClick = { applyImport(snapshot, replace = true) }) {
                    Text(stringResource(R.string.settings_backup_replace))
                }
            },
            dismissButton = {
                TextButton(onClick = { applyImport(snapshot, replace = false) }) {
                    Text(stringResource(R.string.settings_backup_merge))
                }
            },
        )
    }
}

/** Updates, the About dialog and the version footer. *//** Updates, the About dialog and the version footer. */
@Composable
private fun AboutPage(
    state: UpdateUiState,
    installedVersion: String,
    checkOnStart: Boolean,
    onSetCheckOnStart: (Boolean) -> Unit,
    onCheck: () -> Unit,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onInstall: () -> Unit,
    onOpenReleasePage: (String) -> Unit,
    onOpenAbout: () -> Unit,
    installProblem: String? = null,
) {
    UpdateCard(
        state = state,
        installedVersion = installedVersion,
        onCheck = onCheck,
        onDownload = onDownload,
        onCancel = onCancel,
        onInstall = onInstall,
        onOpenReleasePage = onOpenReleasePage,
        installProblem = installProblem,
        checkOnStart = checkOnStart,
        onSetCheckOnStart = onSetCheckOnStart,
    )

    SectionCard {
        SettingsRow(
            icon = Icons.Filled.Info,
            label = stringResource(R.string.settings_about_row_label),
            description = stringResource(R.string.settings_about_row_description),
        ) {
            TextButton(onClick = onOpenAbout) { Text(stringResource(R.string.settings_open)) }
        }
    }

    val toolCount = ToolRegistry.all.size
    val categoryCount = ToolCategory.entries.size
    Text(
        stringResource(
            R.string.settings_version_footer,
            installedVersion,
            pluralStringResource(R.plurals.settings_tool_count, toolCount, toolCount),
            pluralStringResource(R.plurals.settings_category_count, categoryCount, categoryCount),
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = 12.dp),
    )
}

/**
 * The accent colour: a row of swatches for the presets, and a button that
 * opens the picker for a colour of the user's own choosing.
 */
@Composable
private fun AccentRow(
    accent: Accent,
    onSetAccent: (Accent) -> Unit,
) {
    var picking by rememberSaveable { mutableStateOf(false) }

    Column {
        SettingsRow(
            icon = Icons.Filled.ColorLens,
            label = stringResource(R.string.pref_accent_colour),
            description = stringResource(R.string.pref_accent_colour_description),
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            for (preset in AccentPreset.entries) {
                val selected = accent.preset == preset && !accent.isCustom
                AccentSwatch(
                    colour = preset.colour,
                    selected = selected,
                    label = stringResource(preset.labelRes),
                    onClick = { onSetAccent(Accent(preset = preset)) },
                )
            }
            // The custom colour, shown with the colour the user chose.
            AccentSwatch(
                colour = accent.colour,
                selected = accent.isCustom,
                label = stringResource(R.string.pref_accent_custom),
                onClick = { picking = true },
            )
        }
        if (accent.isCustom) {
            TextButton(
                onClick = { onSetAccent(Accent(preset = AccentPreset.DEFAULT)) },
                modifier = Modifier.padding(top = 4.dp),
            ) {
                Text(stringResource(R.string.pref_accent_default))
            }
        }
    }

    if (picking) {
        AccentPickerSheet(
            initial = accent.colour,
            onApply = {
                onSetAccent(Accent(preset = null, custom = it))
                picking = false
            },
            onDismiss = { picking = false },
        )
    }
}

/**
 * One round swatch, with a ring around it when it is the one in use.
 */
@Composable
private fun AccentSwatch(
    colour: Color,
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
) {
    val inUseCd = stringResource(R.string.pref_accent_in_use_cd, label)
    // Batch I (22-7): paint the tone the app actually applies, not the raw preset.
    val shownColour = accentScheme(
        MaterialTheme.colorScheme, colour,
        MaterialTheme.colorScheme.background.luminance() < 0.5f,
    ).primary
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(shownColour)
                .then(
                    if (selected) {
                        Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                    } else {
                        Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                    },
                )
                .clickableRow { onClick() }
                .semantics {
                    contentDescription = if (selected) inUseCd else label
                },
        )
    }
}

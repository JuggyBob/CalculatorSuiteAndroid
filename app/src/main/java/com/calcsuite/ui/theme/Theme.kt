package com.calcsuite.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.LocalTonalElevationEnabled
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val LightScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    secondary = LightSecondary,
    onSecondary = LightOnSecondary,
    secondaryContainer = LightSecondaryContainer,
    onSecondaryContainer = LightOnSecondaryContainer,
    tertiary = LightTertiary,
    onTertiary = LightOnTertiary,
    tertiaryContainer = LightTertiaryContainer,
    onTertiaryContainer = LightOnTertiaryContainer,
    error = LightError,
    onError = LightOnError,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightOnErrorContainer,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    surfaceContainerLowest = LightSurfaceContainerLowest,
    surfaceContainerLow = LightSurfaceContainerLow,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    surfaceContainerHighest = LightSurfaceContainerHighest,
    inverseSurface = LightInverseSurface,
)

private val DarkScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkSecondary,
    onSecondary = DarkOnSecondary,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkOnSecondaryContainer,
    tertiary = DarkTertiary,
    onTertiary = DarkOnTertiary,
    tertiaryContainer = DarkTertiaryContainer,
    onTertiaryContainer = DarkOnTertiaryContainer,
    error = DarkError,
    onError = DarkOnError,
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkOnErrorContainer,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    surfaceContainerLowest = DarkSurfaceContainerLowest,
    surfaceContainerLow = DarkSurfaceContainerLow,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceContainerHigh,
    surfaceContainerHighest = DarkSurfaceContainerHighest,
    inverseSurface = DarkInverseSurface,
)

// The accent families are the dark ones: only the surfaces change for AMOLED.
private val AmoledScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkSecondary,
    onSecondary = DarkOnSecondary,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkOnSecondaryContainer,
    tertiary = DarkTertiary,
    onTertiary = DarkOnTertiary,
    tertiaryContainer = DarkTertiaryContainer,
    onTertiaryContainer = DarkOnTertiaryContainer,
    error = DarkError,
    onError = DarkOnError,
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkOnErrorContainer,
    background = AmoledBackground,
    onBackground = AmoledOnBackground,
    surface = AmoledSurface,
    onSurface = AmoledOnSurface,
    surfaceVariant = AmoledSurfaceVariant,
    onSurfaceVariant = AmoledOnSurfaceVariant,
    outline = AmoledOutline,
    outlineVariant = AmoledOutlineVariant,
    surfaceContainerLowest = AmoledSurfaceContainerLowest,
    surfaceContainerLow = AmoledSurfaceContainerLow,
    surfaceContainer = AmoledSurfaceContainer,
    surfaceContainerHigh = AmoledSurfaceContainerHigh,
    surfaceContainerHighest = AmoledSurfaceContainerHighest,
    inverseSurface = AmoledInverseSurface,
)

enum class ThemeMode { System, Light, Dark, Amoled }

/**
 * The app's own colour scheme, before an accent is applied.
 *
 * It is exposed so that the accent can be tested against the scheme it
 * starts from.
 */
fun baseScheme(dark: Boolean, amoled: Boolean = false): ColorScheme = when {
    amoled -> AmoledScheme
    dark -> DarkScheme
    else -> LightScheme
}

/**
 * Whether wallpaper (dynamic) colours are actually in effect.
 *
 * The precedence is explicit, highest first: AMOLED (true black cannot
 * survive a wallpaper-tinted scheme), then dynamic colour, then the chosen
 * accent. Dynamic colour also needs Android 12 (API 31) or newer.
 */
/** The first API level with wallpaper dynamic colour (Android 12). */
internal const val DYNAMIC_COLOUR_MIN_SDK = 31

internal fun dynamicColourApplies(dynamicColor: Boolean, amoled: Boolean, sdkInt: Int): Boolean =
    dynamicColor && !amoled && sdkInt >= DYNAMIC_COLOUR_MIN_SDK

/**
 * The colour scheme to show for a base scheme and a chosen accent.
 *
 * When dynamic colour applies, the base scheme is returned untouched, so
 * the wallpaper colours the user asked for are the colours they see.
 * Otherwise the accent is applied on top of the app's own base scheme.
 * The two never combine: running a dynamic scheme through accentScheme
 * would silently replace its primary family with the accent's (finding
 * 22-3).
 */
internal fun resolveColourScheme(
    base: ColorScheme,
    accent: Color,
    dark: Boolean,
    useDynamicColour: Boolean,
): ColorScheme = if (useDynamicColour) base else accentScheme(base, accent, dark)

@Composable
fun CalcSuiteTheme(
    themeMode: ThemeMode = ThemeMode.System,
    dynamicColor: Boolean = false,
    /** The accent the user has chosen. */
    accent: Accent = Accent.DEFAULT,
    /** The font the user has chosen; also drives the numeric text style. */
    font: AppFont = AppFonts.DEFAULT,
    content: @Composable () -> Unit,
) {
    val amoled = themeMode == ThemeMode.Amoled
    val dark = when (themeMode) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Light -> false
        ThemeMode.Dark, ThemeMode.Amoled -> true
    }
    val context = LocalContext.current
    val useDynamicColour = dynamicColourApplies(dynamicColor, amoled, Build.VERSION.SDK_INT)
    // 22-20 (wontfix-document): a wallpaper change while the app runs is
    // not picked up here - the platform exposes no observable signal for
    // it and the dynamic scheme is a snapshot; it applies on the next
    // theme/settings change or cold start. Keying on more inputs cannot
    // fix that, and recomputing per recomposition would rebuild the
    // scheme (and invalidate the whole tree) on unrelated emissions.
    // These are the only inputs that can change the colour scheme. Dynamic
    // schemes allocate a fresh ColorScheme on every call, so key the cache on
    // the settings rather than on the allocated object: without this, every
    // settings emission (slider tick, history add, locale read) rebuilt the
    // scheme and invalidated every MaterialTheme consumer below the theme.
    val base = remember(themeMode, dynamicColor, dark, context) {
        when {
            // AMOLED ignores dynamic colour: a wallpaper-derived scheme would
            // tint the background and the surface, so they would not be black.
            amoled -> baseScheme(dark = true, amoled = true)
            // SDK check repeated inline for lint: useDynamicColour already
            // includes it (via dynamicColourApplies), but lint cannot prove that.
            useDynamicColour && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            dark -> DarkScheme
            else -> LightScheme
        }
    }
    // Dynamic colour wins over the accent: when it applies the scheme is
    // the wallpaper scheme untouched, and only otherwise does the accent
    // shape the app's own base scheme (see resolveColourScheme).
    val scheme = remember(base, accent.colour, dark, useDynamicColour) {
        resolveColourScheme(base, accent.colour, dark, useDynamicColour)
    }
    // Same for the 15-style typography and the numeric style: both are pure
    // functions of the chosen font and should not be rebuilt on recomposition.
    val typography = remember(font.family) { calcTypography(font.family) }
    val numberStyle = remember(font.family) { numberTextStyle(font.family) }
    MaterialTheme(
        colorScheme = scheme,
        typography = typography,
        shapes = CalcShapes,
    ) {
        // The providers are unconditional on purpose. Adding or removing one
        // only for AMOLED (or for a font change) changed the composition shape
        // whenever the user switched, which recreated every screen below the
        // theme and reset the settings subpage to the hub. A stable wrapper
        // keeps all remember/rememberSaveable state across theme changes.
        //
        // The default dark-theme elevation overlay is translucent white: on an
        // elevated card it would lift true black to grey. Disabling tonal
        // elevation turns that tinting off, keeping AMOLED black.
        CompositionLocalProvider(
            LocalTonalElevationEnabled provides !amoled,
            LocalNumberTextStyle provides numberStyle,
        ) {
            content()
        }
    }
}

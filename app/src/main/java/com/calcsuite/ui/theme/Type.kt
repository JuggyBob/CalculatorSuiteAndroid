package com.calcsuite.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val Default = Typography()

/**
 * Cohesive type scale. Headlines are tight and confident; the numeric style
 * uses tabular monospace figures so digits never shift while typing.
 */
val CalcTypography = Typography(
    displayLarge = Default.displayLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.5).sp),
    displayMedium = Default.displayMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.5).sp),
    displaySmall = Default.displaySmall.copy(fontWeight = FontWeight.SemiBold),
    headlineLarge = Default.headlineLarge.copy(fontWeight = FontWeight.SemiBold),
    headlineMedium = Default.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
    headlineSmall = Default.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
    titleLarge = Default.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = Default.titleMedium.copy(fontWeight = FontWeight.Medium, letterSpacing = 0.1.sp),
    titleSmall = Default.titleSmall.copy(fontWeight = FontWeight.Medium, letterSpacing = 0.1.sp),
    bodyLarge = Default.bodyLarge.copy(letterSpacing = 0.15.sp),
    bodyMedium = Default.bodyMedium.copy(letterSpacing = 0.2.sp),
    bodySmall = Default.bodySmall.copy(letterSpacing = 0.25.sp),
    labelLarge = Default.labelLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.1.sp),
    labelMedium = Default.labelMedium.copy(letterSpacing = 0.4.sp),
    labelSmall = Default.labelSmall.copy(letterSpacing = 0.5.sp),
)

/**
 * The app's type scale using [family] for every one of the 15 M3 styles.
 * Sizes, weights and letter spacing are exactly those of [CalcTypography], so
 * changing the font changes nothing about the layout rhythm.
 */
fun calcTypography(family: FontFamily): Typography = Typography(
    displayLarge = CalcTypography.displayLarge.copy(fontFamily = family),
    displayMedium = CalcTypography.displayMedium.copy(fontFamily = family),
    displaySmall = CalcTypography.displaySmall.copy(fontFamily = family),
    headlineLarge = CalcTypography.headlineLarge.copy(fontFamily = family),
    headlineMedium = CalcTypography.headlineMedium.copy(fontFamily = family),
    headlineSmall = CalcTypography.headlineSmall.copy(fontFamily = family),
    titleLarge = CalcTypography.titleLarge.copy(fontFamily = family),
    titleMedium = CalcTypography.titleMedium.copy(fontFamily = family),
    titleSmall = CalcTypography.titleSmall.copy(fontFamily = family),
    bodyLarge = CalcTypography.bodyLarge.copy(fontFamily = family),
    bodyMedium = CalcTypography.bodyMedium.copy(fontFamily = family),
    bodySmall = CalcTypography.bodySmall.copy(fontFamily = family),
    labelLarge = CalcTypography.labelLarge.copy(fontFamily = family),
    labelMedium = CalcTypography.labelMedium.copy(fontFamily = family),
    labelSmall = CalcTypography.labelSmall.copy(fontFamily = family),
)

/**
 * Tabular style for numbers, results and keypad glyphs.
 *
 * 22-14 (wontfix-document): the "tnum" feature request is silently
 * ignored by shaping when a font has no tnum feature (the slice-22
 * audit found many bundled families lack it), so digits in those fonts
 * render proportional. There is no Compose API to introspect a
 * FontFamily's OpenType features, and hard-coding a per-family
 * capability table from a one-off font-file audit would rot as fonts
 * change; the safe fallback (system monospace for numbers only) is a
 * product decision for the orchestrator, not a silent substitution
 * here. The request is harmless where unsupported (no crash, no
 * layout change beyond proportional digits); the default style above
 * is already real monospace.
 */
val NumberTextStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontWeight = FontWeight.Medium,
    fontFeatureSettings = "tnum",
)

/** [NumberTextStyle] for the font the user selected. */
fun numberTextStyle(family: FontFamily): TextStyle = NumberTextStyle.copy(fontFamily = family)

/** The numeric style provided by [CalcSuiteTheme]; defaults to [NumberTextStyle]. */
val LocalNumberTextStyle = compositionLocalOf { NumberTextStyle }

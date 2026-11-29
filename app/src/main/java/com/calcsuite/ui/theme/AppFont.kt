package com.calcsuite.ui.theme

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.calcsuite.R

/**
 * A font the user can pick in Settings.
 *
 * [id] is the stable value stored in DataStore: it must never be renamed, or a
 * saved preference would silently fall back to the default. [bundled] tells a
 * font picker which entries need the font files shipped in the APK rather than
 * being supplied by the system.
 */
data class AppFont(
    val id: String,
    val displayName: String,
    val family: FontFamily,
    val bundled: Boolean = false,
)

object AppFonts {
    /** The generic system families. They are present on every device. */
    val SYSTEM: List<AppFont> = listOf(
        AppFont(id = "system_sans", displayName = "System sans", family = FontFamily.SansSerif),
        AppFont(id = "system_serif", displayName = "System serif", family = FontFamily.Serif),
        AppFont(id = "system_monospace", displayName = "System monospace", family = FontFamily.Monospace),
        AppFont(id = "system_cursive", displayName = "System cursive", family = FontFamily.Cursive),
    )

    /** The font used before the user makes a choice: the app's original sans. */
    val DEFAULT: AppFont = SYSTEM.first()

    /**
     * Display name for the current locale. Only the four generic system
     * categories have translatable names; bundled brand names stay as they are.
     * The [AppFont.id] is never changed, so a saved preference still resolves.
     */
    /** The same name outside composition, for caches built in a remember block. */
    fun displayNameOf(font: AppFont, context: Context): String = when (font.id) {
        "system_sans" -> context.getString(R.string.font_system_sans)
        "system_serif" -> context.getString(R.string.font_system_serif)
        "system_monospace" -> context.getString(R.string.font_system_monospace)
        "system_cursive" -> context.getString(R.string.font_system_cursive)
        else -> font.displayName
    }

    @Composable
    fun displayNameOf(font: AppFont): String = displayNameOf(font, LocalContext.current)

    /**
     * Fonts shipped with the app, in the order the picker shows them. The first
     * nine have four static weight files in `res/font`; the remaining fifty are
     * upright variable TTFs registered at 400/500/600/700 through the font's
     * `wght` axis. Every one renders previews and the app's own typography
     * without depending on what the device happens to have installed.
     */
    val BUNDLED: List<AppFont> = listOf(
        bundled(
            id = "inter",
            displayName = "Inter",
            regular = R.font.inter_regular,
            medium = R.font.inter_medium,
            semibold = R.font.inter_semibold,
            bold = R.font.inter_bold,
        ),
        bundled(
            id = "manrope",
            displayName = "Manrope",
            regular = R.font.manrope_regular,
            medium = R.font.manrope_medium,
            semibold = R.font.manrope_semibold,
            bold = R.font.manrope_bold,
        ),
        bundled(
            id = "poppins",
            displayName = "Poppins",
            regular = R.font.poppins_regular,
            medium = R.font.poppins_medium,
            semibold = R.font.poppins_semibold,
            bold = R.font.poppins_bold,
        ),
        bundled(
            id = "nunito",
            displayName = "Nunito",
            regular = R.font.nunito_regular,
            medium = R.font.nunito_medium,
            semibold = R.font.nunito_semibold,
            bold = R.font.nunito_bold,
        ),
        bundled(
            id = "lora",
            displayName = "Lora",
            regular = R.font.lora_regular,
            medium = R.font.lora_medium,
            semibold = R.font.lora_semibold,
            bold = R.font.lora_bold,
        ),
        bundled(
            id = "playfair_display",
            displayName = "Playfair Display",
            regular = R.font.playfair_display_regular,
            medium = R.font.playfair_display_medium,
            semibold = R.font.playfair_display_semibold,
            bold = R.font.playfair_display_bold,
        ),
        bundled(
            id = "oswald",
            displayName = "Oswald",
            regular = R.font.oswald_regular,
            medium = R.font.oswald_medium,
            semibold = R.font.oswald_semibold,
            bold = R.font.oswald_bold,
        ),
        bundled(
            id = "jetbrains_mono",
            displayName = "JetBrains Mono",
            regular = R.font.jetbrains_mono_regular,
            medium = R.font.jetbrains_mono_medium,
            semibold = R.font.jetbrains_mono_semibold,
            bold = R.font.jetbrains_mono_bold,
        ),
        bundled(
            id = "ibm_plex_sans",
            displayName = "IBM Plex Sans",
            regular = R.font.ibm_plex_sans_regular,
            medium = R.font.ibm_plex_sans_medium,
            semibold = R.font.ibm_plex_sans_semibold,
            bold = R.font.ibm_plex_sans_bold,
        ),
        variableBundled(id = "agravepro", displayName = "Agrave Pro", resId = R.font.agrave_pro),
        variableBundled(id = "akt", displayName = "Akt", resId = R.font.akt),
        variableBundled(id = "alegreya", displayName = "Alegreya", resId = R.font.alegreya),
        variableBundled(id = "alyamama", displayName = "Alyamama", resId = R.font.alyamama),
        variableBundled(id = "ancizarsans", displayName = "Ancizar Sans", resId = R.font.ancizar_sans),
        variableBundled(id = "ancizarserif", displayName = "Ancizar Serif", resId = R.font.ancizar_serif),
        variableBundled(id = "arima", displayName = "Arima", resId = R.font.arima),
        variableBundled(id = "arimo", displayName = "Arimo", resId = R.font.arimo),
        variableBundled(id = "briemhand", displayName = "Briem Hand", resId = R.font.briem_hand),
        variableBundled(id = "brygada1918", displayName = "Brygada 1918", resId = R.font.brygada_1918),
        variableBundled(id = "cascadiamono", displayName = "Cascadia Mono", resId = R.font.cascadia_mono),
        variableBundled(id = "comfortaa", displayName = "Comfortaa", resId = R.font.comfortaa),
        variableBundled(id = "comme", displayName = "Comme", resId = R.font.comme),
        variableBundled(id = "crimsonpro", displayName = "Crimson Pro", resId = R.font.crimson_pro),
        variableBundled(id = "eczar", displayName = "Eczar", resId = R.font.eczar),
        variableBundled(id = "firacode", displayName = "Fira Code", resId = R.font.fira_code),
        variableBundled(id = "gelasio", displayName = "Gelasio", resId = R.font.gelasio),
        variableBundled(id = "geom", displayName = "Geom", resId = R.font.geom),
        variableBundled(
            id = "handjet",
            displayName = "Handjet",
            resId = R.font.handjet,
            extraAxes = arrayOf(axis("ELGR", 1f), axis("ELSH", 2f)),
        ),
        variableBundled(id = "intertight", displayName = "Inter Tight", resId = R.font.inter_tight),
        variableBundled(id = "jura", displayName = "Jura", resId = R.font.jura),
        variableBundled(id = "lilex", displayName = "Lilex", resId = R.font.lilex),
        variableBundled(id = "moderustic", displayName = "Moderustic", resId = R.font.moderustic),
        variableBundled(id = "monda", displayName = "Monda", resId = R.font.monda),
        variableBundled(id = "mulish", displayName = "Mulish", resId = R.font.mulish),
        variableBundled(id = "nevermind", displayName = "Nevermind", resId = R.font.nevermind),
        variableBundled(
            id = "nunitosans",
            displayName = "Nunito Sans",
            resId = R.font.nunito_sans,
            extraAxes = arrayOf(axis("wdth", 100f), axis("opsz", 12f), axis("YTLC", 500f)),
        ),
        variableBundled(
            id = "opensans",
            displayName = "Open Sans",
            resId = R.font.open_sans,
            extraAxes = arrayOf(axis("wdth", 100f)),
        ),
        variableBundled(
            id = "piazzolla",
            displayName = "Piazzolla",
            resId = R.font.piazzolla,
            extraAxes = arrayOf(axis("opsz", 30f)),
        ),
        variableBundled(
            id = "pliant",
            displayName = "Pliant",
            resId = R.font.pliant,
            extraAxes = arrayOf(axis("wdth", 100f)),
        ),
        variableBundled(id = "pontanosans", displayName = "Pontano Sans", resId = R.font.pontano_sans),
        variableBundled(id = "rokkitt", displayName = "Rokkitt", resId = R.font.rokkitt),
        variableBundled(
            id = "schibstedgrotesk",
            displayName = "Schibsted Grotesk",
            resId = R.font.schibsted_grotesk,
        ),
        variableBundled(id = "snpro", displayName = "SN Pro", resId = R.font.sn_pro),
        variableBundled(id = "sofiasans", displayName = "Sofia Sans", resId = R.font.sofia_sans),
        variableBundled(
            id = "sofiasanscondensed",
            displayName = "Sofia Sans Condensed",
            resId = R.font.sofia_sans_condensed,
        ),
        variableBundled(
            id = "sofiasansextracondensed",
            displayName = "Sofia Sans Extra Condensed",
            resId = R.font.sofia_sans_extra_condensed,
        ),
        variableBundled(
            id = "sofiasanssemicondensed",
            displayName = "Sofia Sans Semi Condensed",
            resId = R.font.sofia_sans_semi_condensed,
        ),
        variableBundled(id = "sourcecodepro", displayName = "Source Code Pro", resId = R.font.source_code_pro),
        variableBundled(id = "syne", displayName = "Syne", resId = R.font.syne),
        variableBundled(
            id = "tektur",
            displayName = "Tektur",
            resId = R.font.tektur,
            extraAxes = arrayOf(axis("wdth", 100f)),
        ),
        variableBundled(
            id = "tiny5",
            displayName = "Tiny5",
            resId = R.font.tiny5,
            extraAxes = arrayOf(
                axis("wdth", 100f), axis("ROND", 0f), axis("BLED", 0f), axis("JITT", 0f),
            ),
        ),
        variableBundled(
            id = "tiny5duo",
            displayName = "Tiny5 Duo",
            resId = R.font.tiny5_duo,
            extraAxes = arrayOf(
                axis("wdth", 100f), axis("ROND", 0f), axis("BLED", 0f), axis("JITT", 0f),
            ),
        ),
        variableBundled(id = "victormono", displayName = "Victor Mono", resId = R.font.victor_mono),
        variableBundled(id = "vollkorn", displayName = "Vollkorn", resId = R.font.vollkorn),
        variableBundled(id = "xmind", displayName = "Xmind", resId = R.font.xmind),
        variableBundled(id = "ysabeau", displayName = "Ysabeau", resId = R.font.ysabeau),
        variableBundled(id = "ysabeauinfant", displayName = "Ysabeau Infant", resId = R.font.ysabeau_infant),
        variableBundled(id = "ysabeauoffice", displayName = "Ysabeau Office", resId = R.font.ysabeau_office),
        variableBundled(id = "ysabeausc", displayName = "Ysabeau SC", resId = R.font.ysabeau_sc),
    )

    /** Builds one static bundled entry from its four weight resources. */
    private fun bundled(
        id: String,
        displayName: String,
        regular: Int,
        medium: Int,
        semibold: Int,
        bold: Int,
    ) = AppFont(
        id = id,
        displayName = displayName,
        family = FontFamily(
            Font(regular, FontWeight.Normal),
            Font(medium, FontWeight.Medium),
            Font(semibold, FontWeight.SemiBold),
            Font(bold, FontWeight.Bold),
        ),
        bundled = true,
    )

    /**
     * Builds one bundled entry from a single upright variable TTF. One resource
     * is registered at each of the four weights used by the type scale; Compose
     * applies the `wght` axis for each, so no weight is synthesized bold.
     * Families with additional axes pin them to their declared defaults.
     *
     * These are descriptors only: creating them does not load any TTF.
     */
    @OptIn(ExperimentalTextApi::class)
    private fun variableBundled(
        id: String,
        displayName: String,
        resId: Int,
        extraAxes: Array<FontVariation.Setting> = emptyArray(),
    ) = AppFont(
        id = id,
        displayName = displayName,
        family = FontFamily(
            variableFont(resId, FontWeight.W400, extraAxes),
            variableFont(resId, FontWeight.W500, extraAxes),
            variableFont(resId, FontWeight.W600, extraAxes),
            variableFont(resId, FontWeight.W700, extraAxes),
        ),
        bundled = true,
    )

    @OptIn(ExperimentalTextApi::class)
    private fun variableFont(
        resId: Int,
        weight: FontWeight,
        extraAxes: Array<FontVariation.Setting>,
    ): Font = Font(
        resId = resId,
        weight = weight,
        style = FontStyle.Normal,
        variationSettings = FontVariation.Settings(weight, FontStyle.Normal, *extraAxes),
    )

    /** An additional variable axis held at the value shipped as its default. */
    private fun axis(tag: String, value: Float): FontVariation.Setting = FontVariation.Setting(tag, value)

    /** Every selectable font, in the order the picker should show them. */
    val ALL: List<AppFont> = SYSTEM + BUNDLED

    /**
     * Resolves a stored id. An unknown, blank or legacy id falls back to
     * [DEFAULT], so a damaged or outdated preference never breaks the theme.
     */
    fun find(id: String?): AppFont = ALL.firstOrNull { it.id == id } ?: DEFAULT
}

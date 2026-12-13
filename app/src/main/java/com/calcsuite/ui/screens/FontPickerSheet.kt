package com.calcsuite.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calcsuite.R
import com.calcsuite.ui.components.clickableRow
import com.calcsuite.ui.theme.AppFonts
import java.util.Locale

/**
 * Pure search predicate behind the picker. Both the localized generic name and
 * the canonical display name are searched, so either spelling finds a font.
 * Extracted as a top-level helper so the 63-entry search is JVM-testable
 * without Compose.
 */
internal fun fontMatches(query: String, localizedName: String, canonicalName: String): Boolean =
    query.isBlank() ||
        localizedName.contains(query, ignoreCase = true) ||
        canonicalName.contains(query, ignoreCase = true)

/**
 * The sample line shown under each font name. For locales whose script the
 * bundled fonts may not cover (zh/ja/ru - see [fontCoverageNoteNeeded]) a
 * sample in that script follows the Latin/math specimen, so a font that
 * lacks those glyphs is visible as falling back instead of being hidden by
 * a Latin-only preview. Extracted so the mapping is JVM-testable.
 */
internal fun fontPreviewSample(locale: Locale): String =
    when (locale.language) {
        "zh" -> "Aa 123 × ÷ π 中文"
        "ja" -> "Aa 123 × ÷ π 日本語"
        "ru" -> "Aa 123 × ÷ π Русский"
        else -> "Aa 123 × ÷ π"
    }

/**
 * True when the current locale uses a script some bundled fonts do not
 * cover (every bundled font lacks CJK glyphs; some also lack Cyrillic), so
 * the picker shows its coverage note.
 */
internal fun fontCoverageNoteNeeded(locale: Locale): Boolean =
    locale.language == "zh" || locale.language == "ja" || locale.language == "ru"

/**
 * The font picker. Every system and bundled family is listed with a short
 * preview in its own face, so the choice is made from what it looks like rather
 * than from a name alone. Search keeps all 63 entries easy to scan.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FontPickerSheet(
    selectedId: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // 22-6: keyed by the selected font and cleared on select/dismiss
    // below, so reopening the picker never resurrects the old filtered
    // list (which could hide the currently selected font). The keyed
    // saveable still survives rotation and language-change recreation.
    var query by rememberSaveable(selectedId) { mutableStateOf("") }
    // Resolve the four generic system names for this locale once, and search
    // both the localized name and the canonical name so either spelling works.
    // The names are 63 localized string lookups; caching them by locale keeps a
    // keystroke from re-resolving all of them. The query is saved so it survives
    // the Activity recreation that a language change performs.
    val locale = LocalConfiguration.current.locales[0]
    val context = LocalContext.current
    val fontNames = remember(locale, context) {
        val names = HashMap<String, String>(AppFonts.ALL.size)
        for (font in AppFonts.ALL) {
            names[font.id] = AppFonts.displayNameOf(font, context)
        }
        names
    }
    val filteredFonts by remember(fontNames) {
        derivedStateOf {
            if (query.isBlank()) {
                AppFonts.ALL
            } else {
                AppFonts.ALL.filter { font ->
                    fontMatches(query, fontNames[font.id].orEmpty(), font.displayName)
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = {
            query = ""
            onDismiss()
        },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.pref_font), style = MaterialTheme.typography.titleMedium)

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("prefs_font_search"),
                placeholder = { Text(stringResource(R.string.pref_font_search_placeholder)) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    IconButton(onClick = { query = "" }, enabled = query.isNotEmpty()) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = stringResource(R.string.pref_search_clear_cd),
                        )
                    }
                },
                singleLine = true,
            )

            if (fontCoverageNoteNeeded(locale)) {
                Text(
                    stringResource(R.string.pref_font_coverage_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp),
            ) {
                if (filteredFonts.isEmpty()) {
                    item {
                        Text(
                            stringResource(R.string.pref_font_no_results),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 16.dp),
                        )
                    }
                }
                items(filteredFonts, key = { it.id }) { font ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickableRow {
                                query = ""
                                onSelect(font.id)
                            }
                            .padding(vertical = 10.dp)
                            .testTag("font_option_${font.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                fontNames[font.id].orEmpty(),
                                fontFamily = font.family,
                                fontSize = 18.sp,
                            )
                            // Math sample: a symbol specimen, never translated,
                            // plus a sample in this locale's script when the
                            // locale is zh/ja/ru, so missing glyphs show up as
                            // fallback rather than staying hidden.
                            Text(
                                fontPreviewSample(locale),
                                fontFamily = font.family,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (font.id == selectedId) {
                            Icon(
                                Icons.Filled.Check,
                                contentDescription = stringResource(R.string.pref_selected_cd),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .padding(start = 8.dp)
                                    .size(20.dp),
                            )
                        }
                    }
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                    )
                }
            }
        }
    }
}

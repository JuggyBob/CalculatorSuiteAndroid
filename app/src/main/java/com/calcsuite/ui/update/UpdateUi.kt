package com.calcsuite.ui.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdateAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.calcsuite.R
import com.calcsuite.ui.components.ActionButton
import com.calcsuite.ui.components.InfoNote
import com.calcsuite.ui.components.SectionCard
import com.calcsuite.ui.components.SettingRow
import com.calcsuite.ui.screens.SettingsToggleRow
import com.calcsuite.updater.AppVersion
import com.calcsuite.updater.NoteBlock
import com.calcsuite.updater.NoteSpan
import com.calcsuite.updater.SafeLinks
import com.calcsuite.updater.ReleaseInfo
import com.calcsuite.updater.ReleaseNotes
import com.calcsuite.updater.formatPublishedAt

/**
 * The release page address to actually offer, or null when it cannot be
 * opened safely (28-F8). Buttons are shown only for a validated github.com
 * https address, never merely because the string is non-empty: a dead
 * button that silently does nothing is worse than no button.
 */
internal fun validReleasePageUrl(url: String): String? = SafeLinks.releasePageUrl(url)

/**
 * The card in the settings that checks for a new release.
 *
 * It shows one line of status at a time and the button that follows from it,
 * so that the flow of the update is visible without any extra screens.
 */
@Composable
fun UpdateCard(
    state: UpdateUiState,
    installedVersion: String,
    onCheck: () -> Unit,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onInstall: () -> Unit,
    onOpenReleasePage: (String) -> Unit,
    modifier: Modifier = Modifier,
    checkOnStart: Boolean? = null,
    onSetCheckOnStart: (Boolean) -> Unit = {},
    /**
     * Why installing the ready package last failed (28-F6). Shown beside
     * Install without replacing the Ready state; null shows nothing.
     */
    installProblem: String? = null,
) {
    SectionCard(modifier = modifier, title = stringResource(R.string.update_card_title)) {
        if (checkOnStart != null) {
            SettingsToggleRow(
                icon = Icons.Filled.SystemUpdateAlt,
                label = stringResource(R.string.update_check_on_start),
                description = stringResource(R.string.update_check_on_start_description),
                checked = checkOnStart,
                onCheckedChange = onSetCheckOnStart,
                modifier = Modifier.testTag("settings_check_on_start_toggle"),
            )
        }
        SettingRow(
            label = stringResource(R.string.update_check_for_updates),
            description = statusLine(state, installedVersion),
        ) {
            TextButton(
                onClick = onCheck,
                enabled = state !is UpdateUiState.Checking && state !is UpdateUiState.Downloading,
            ) {
                Text(
                    stringResource(
                        if (state is UpdateUiState.Checking) {
                            R.string.update_checking
                        } else {
                            R.string.update_check
                        },
                    ),
                )
            }
        }

        when (state) {
            is UpdateUiState.Downloading -> {
                val total = state.total
                if (total > 0) {
                    LinearProgressIndicator(
                        progress = { (state.written.toFloat() / total.toFloat()).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                Text(
                    if (total > 0) {
                        stringResource(
                            R.string.update_download_progress,
                            megabytes(state.written),
                            megabytes(total),
                        )
                    } else {
                        stringResource(
                            R.string.update_download_progress_unknown_total,
                            megabytes(state.written),
                        )
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ActionButton(stringResource(R.string.update_cancel_download), onClick = onCancel)
            }

            is UpdateUiState.Available -> {
                ActionButton(
                    stringResource(R.string.update_download_update),
                    onClick = onDownload,
                    emphasised = true,
                )
                validReleasePageUrl(state.release.htmlUrl)?.let { pageUrl ->
                    ActionButton(
                        stringResource(R.string.update_open_release_page),
                        onClick = { onOpenReleasePage(pageUrl) },
                    )
                }
            }

            is UpdateUiState.Ready -> {
                ActionButton(
                    stringResource(R.string.update_install_update),
                    onClick = onInstall,
                    emphasised = true,
                )
                // 28-F6: an install refusal is shown here, beside Install,
                // instead of replacing Ready and stranding the download.
                installProblem?.let { problem ->
                    InfoNote(
                        localizedUpdateMessage(problem),
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
                InfoNote(stringResource(R.string.update_install_permission_note))
            }

            is UpdateUiState.NoPackage -> {
                InfoNote(
                    stringResource(R.string.update_no_package_note),
                    tint = MaterialTheme.colorScheme.tertiary,
                )
                validReleasePageUrl(state.release.htmlUrl)?.let { pageUrl ->
                    ActionButton(
                        stringResource(R.string.update_open_release_page),
                        onClick = { onOpenReleasePage(pageUrl) },
                    )
                }
            }

            is UpdateUiState.Failed -> {
                InfoNote(
                    localizedUpdateMessage(state.message),
                    tint = MaterialTheme.colorScheme.error,
                )
                // 28-F8: the failure named a release whose version could not
                // be read and sent the person to its page; offer that page
                // here (validated) instead of leaving it unreachable.
                state.release?.let { validReleasePageUrl(it.htmlUrl) }?.let { pageUrl ->
                    ActionButton(
                        stringResource(R.string.update_open_release_page),
                        onClick = { onOpenReleasePage(pageUrl) },
                    )
                }
            }

            else -> Unit
        }
    }
}

/**
 * The About screen: the version of the app, the newest release and its notes.
 *
 * The notes come from the release on GitHub, so they always say what the
 * release really says. When there is no connection the notes of the last
 * release that was read are shown instead, and the screen says so.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AboutDialog(
    installedVersion: String,
    release: ReleaseInfo?,
    fromCache: Boolean,
    state: UpdateUiState,
    onCheck: () -> Unit,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onInstall: () -> Unit,
    onOpenReleasePage: (String) -> Unit,
    onDismiss: () -> Unit,
    // 28-F9 (Low): the former onNeverShowAgain parameter was deleted. It
    // defaulted to null and the only caller never passed it, so the button
    // was unreachable; durable suppression lives on the startup dialog's
    // Cancel + "don't show again" checkbox instead.
    /** The primary action when a newer release can be downloaded. */
    downloadLabel: String? = null,
    /**
     * Why installing the ready package last failed (28-F6). Shown beside
     * the Ready text; null shows nothing.
     */
    installProblem: String? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.update_about_title)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    stringResource(R.string.update_installed_version, installedVersion),
                    style = MaterialTheme.typography.bodyMedium,
                )
                val latest = release?.version?.text
                // 28-F7: a cached release that is not newer than the installed
                // app (the app was updated out of band since it was read)
                // must not pose as the latest release. A fresh UpToDate
                // state keeps the normal header below the state text.
                val installedParsed = AppVersion.parse(installedVersion)
                val cachedNotNewer = fromCache && release?.version != null &&
                    installedParsed != null && release.version <= installedParsed
                if (latest != null && !cachedNotNewer) {
                    val published = formatPublishedAt(release.publishedAt)
                    Text(
                        if (published != null) {
                            stringResource(R.string.update_latest_release, latest, published)
                        } else {
                            stringResource(R.string.update_latest_release_no_date, latest)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else if (cachedNotNewer) {
                    Text(
                        stringResource(R.string.update_up_to_date),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                } else {
                    // 28-F7: nothing was ever read in this process (Idle)
                    // is not a failed read; only say unreadable after a
                    // check actually failed to produce a release.
                    Text(
                        stringResource(
                            if (state is UpdateUiState.Idle) {
                                R.string.update_status_idle
                            } else {
                                R.string.update_latest_release_unreadable
                            },
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (fromCache) {
                    InfoNote(
                        stringResource(R.string.update_cached_notes_note),
                    )
                }
                when (state) {
                    is UpdateUiState.UpToDate -> Text(
                        stringResource(R.string.update_up_to_date),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    is UpdateUiState.Available -> {
                        val version = state.release.version?.text
                        Text(
                            if (version != null) {
                                stringResource(R.string.update_available, version)
                            } else {
                                stringResource(R.string.update_available_unknown)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    is UpdateUiState.Downloading -> Text(
                        stringResource(R.string.update_downloading),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    is UpdateUiState.Ready -> Text(
                        stringResource(R.string.update_ready_to_install),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    is UpdateUiState.NoPackage -> Text(
                        stringResource(R.string.update_no_package_about),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                    is UpdateUiState.Failed -> Text(
                        localizedUpdateMessage(state.message),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    else -> Unit
                }
                // 28-F6: keep an install refusal visible without losing Ready.
                if (state is UpdateUiState.Ready) {
                    installProblem?.let { problem ->
                        Text(
                            localizedUpdateMessage(problem),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }

                if (release != null && release.body.isNotBlank()) {
                    Text(
                        stringResource(R.string.update_whats_new),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ReleaseNoteBlocks(release.body)
                } else if (release != null) {
                    Text(
                        stringResource(R.string.update_no_notes),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                // The release page lives in the scrollable body rather than in
                // the button row: that leaves the fixed-height button slot with
                // only the two short actions, which always fit on one line.
                // 28-F8: a failure that read a release (for example an
                // unreadable version) offers that release's page, validated,
                // rather than only a possibly older cached release's.
                val pageUrl = validReleasePageUrl(
                    ((state as? UpdateUiState.Failed)?.release ?: release)?.htmlUrl.orEmpty(),
                )
                if (pageUrl != null) {
                    TextButton(
                        onClick = { onOpenReleasePage(pageUrl) },
                        modifier = Modifier.align(Alignment.End),
                    ) {
                        Text(
                            stringResource(R.string.update_release_page),
                            // Let long localized labels wrap; ellipsis is a last
                            // resort rather than a hard clip.
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        },
        confirmButton = {
            when (state) {
                is UpdateUiState.Available -> ActionButton(
                    downloadLabel ?: stringResource(R.string.update_download),
                    onClick = onDownload,
                )
                is UpdateUiState.Downloading -> ActionButton(
                    stringResource(R.string.update_cancel),
                    onClick = onCancel,
                )
                is UpdateUiState.Ready -> ActionButton(
                    stringResource(R.string.update_install),
                    onClick = onInstall,
                )
                is UpdateUiState.UpToDate -> Unit
                // 28-F13: while Checking the button says so and is disabled,
                // mirroring UpdateCard, instead of looking live and doing
                // nothing (and clearing the startup-prompt flag).
                is UpdateUiState.Checking -> ActionButton(
                    stringResource(R.string.update_checking),
                    onClick = onCheck,
                    enabled = false,
                )
                else -> ActionButton(
                    stringResource(R.string.update_check_for_updates),
                    onClick = onCheck,
                )
            }
        },
        dismissButton = {
            // RU "Больше не показывать" and DE "Nicht mehr anzeigen" are much
            // wider than the English "Never show again". A FlowRow lets the two
            // actions wrap onto a second line instead of being clipped; each
            // label may wrap to two lines with an ellipsis as a final fallback.
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onDismiss) {
                    Text(
                        stringResource(R.string.update_close),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
    )
}

/**
 * The release-details prompt shown by the opt-in startup check.
 *
 * Notes use the same safe Markdown subset as the About dialog. The checkbox is
 * only a choice: the caller persists it when Cancel is pressed, never when the
 * dialog is dismissed with Back or an outside tap.
 */
@Composable
fun StartupUpdateDialog(
    release: ReleaseInfo,
    dontShowChecked: Boolean,
    onDontShowCheckedChange: (Boolean) -> Unit,
    onUpdate: () -> Unit,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
    // 28-F11 (Low): a newer release with no installable package still
    // prompts; its confirm action opens the release page instead of
    // offering a download that cannot exist.
    canInstall: Boolean = true,
    onOpenReleasePage: (() -> Unit)? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("update_startup_dialog"),
        title = { Text(stringResource(R.string.update_startup_title)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val version = release.version?.text
                    ?: release.tagName.trim().takeIf { it.isNotEmpty() }
                val published = formatPublishedAt(release.publishedAt)
                Text(
                    when {
                        version == null -> stringResource(R.string.update_latest_release_unreadable)
                        published != null -> stringResource(
                            R.string.update_latest_release,
                            version,
                            published,
                        )
                        else -> stringResource(R.string.update_latest_release_no_date, version)
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                )

                if (release.body.isNotBlank()) {
                    Text(
                        stringResource(R.string.update_whats_new),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ReleaseNoteBlocks(
                        body = release.body,
                        modifier = Modifier.testTag("update_startup_notes"),
                    )
                } else {
                    Text(
                        stringResource(R.string.update_no_notes),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(
                            value = dontShowChecked,
                            role = Role.Checkbox,
                            onValueChange = onDontShowCheckedChange,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = dontShowChecked,
                        onCheckedChange = null,
                        modifier = Modifier.testTag("update_startup_dont_show_again"),
                    )
                    Text(
                        stringResource(R.string.update_startup_dont_show_again),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        },
        confirmButton = {
            if (canInstall) {
                ActionButton(
                    stringResource(R.string.update_startup_update),
                    onClick = onUpdate,
                    emphasised = true,
                    modifier = Modifier.testTag("update_startup_update_button"),
                )
            } else if (onOpenReleasePage != null) {
                ActionButton(
                    stringResource(R.string.update_open_release_page),
                    onClick = onOpenReleasePage,
                    emphasised = true,
                    modifier = Modifier.testTag("update_startup_update_button"),
                )
            }
        },
        dismissButton = {
            ActionButton(
                stringResource(R.string.update_cancel),
                onClick = onCancel,
                plain = true,
                modifier = Modifier.testTag("update_startup_cancel_button"),
            )
        },
    )
}

/**
 * Draws the notes of a release.
 *
 * Only the small subset of Markdown that a release note uses is read, and
 * everything is drawn as ordinary text: nothing in the notes can run.
 */
@Composable
internal fun ReleaseNoteBlocks(body: String, modifier: Modifier = Modifier) {
    val blocks = remember(body) { ReleaseNotes.parse(body) }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (block in blocks) {
            when (block) {
                is NoteBlock.Heading -> Text(
                    block.spans.toAnnotated(),
                    style = when (block.level) {
                        1 -> MaterialTheme.typography.titleMedium
                        2 -> MaterialTheme.typography.titleSmall
                        else -> MaterialTheme.typography.labelLarge
                    },
                    color = MaterialTheme.colorScheme.onSurface,
                )
                is NoteBlock.Bullet -> Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Text(
                        "•",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = (block.level * 12).dp),
                    )
                    Text(
                        block.spans.toAnnotated(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                is NoteBlock.Paragraph -> Text(
                    block.spans.toAnnotated(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

/** The styled text of a piece of a note. */
private fun List<NoteSpan>.toAnnotated(): AnnotatedString = buildAnnotatedString {
    for (span in this@toAnnotated) {
        val style = SpanStyle(
            fontWeight = if (span.bold) FontWeight.Bold else null,
            fontStyle = if (span.italic) FontStyle.Italic else null,
            fontFamily = if (span.code) FontFamily.Monospace else null,
        )
        withStyle(style) { append(span.text) }
    }
}

/** The one line that says what the updater is doing. */
@Composable
private fun statusLine(state: UpdateUiState, installedVersion: String): String = when (state) {
    is UpdateUiState.Idle -> stringResource(R.string.update_status_idle)
    is UpdateUiState.Checking -> stringResource(R.string.update_status_checking)
    is UpdateUiState.UpToDate ->
        stringResource(R.string.update_status_up_to_date, installedVersion)
    is UpdateUiState.Available -> {
        val version = state.release.version?.text
        if (version != null) {
            stringResource(R.string.update_status_available, version)
        } else {
            stringResource(R.string.update_status_available_unknown)
        }
    }
    is UpdateUiState.Downloading -> stringResource(R.string.update_downloading)
    is UpdateUiState.Ready -> stringResource(R.string.update_ready_to_install)
    is UpdateUiState.NoPackage -> {
        val version = state.release.version?.text
        if (version != null) {
            stringResource(R.string.update_status_no_package, version)
        } else {
            stringResource(R.string.update_status_no_package_unknown)
        }
    }
    is UpdateUiState.Failed -> localizedUpdateMessage(state.message)
}

/** A size in megabytes, for the progress of the download. */
private fun megabytes(bytes: Long): String {
    val value = bytes.toDouble() / (1024.0 * 1024.0)
    return if (value >= 10.0) "%.0f MB".format(value) else "%.1f MB".format(value)
}

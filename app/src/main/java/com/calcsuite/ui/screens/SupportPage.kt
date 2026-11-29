package com.calcsuite.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.calcsuite.R
import com.calcsuite.ui.components.GitHubStarCard
import com.calcsuite.ui.components.SupportProjectCard

/**
 * The Support subpage of Settings.
 *
 * The "Support" title comes from the Settings top bar, which reads the title
 * of the current settings page. Back is handled by that bar and by the
 * screen's BackHandler, so from here it returns to the hub like every other
 * subpage.
 */
@Composable
internal fun SupportPage(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("settings_support_page"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.support_intro),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SupportProjectCard()
        GitHubStarCard()
    }
}

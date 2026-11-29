package com.calcsuite.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calcsuite.R
import com.calcsuite.ui.support.CODING_CHANNEL_URL
import com.calcsuite.ui.support.GITHUB_REPO_URL
import com.calcsuite.ui.support.MAIN_CHANNEL_URL
import com.calcsuite.ui.support.openSupportUrl

private val YouTubeRed = Color(0xFFFF0000)
private val YouTubeButtonRed = Color(0xFFCC0000)

/** White stays legible on the fixed #CC0000 button in every app theme. */
private val OnYouTubeRed = Color.White

private val GitHubIconColor = Color(0xFF181717)
private val GitHubButtonColor = Color(0xFF24292F)

/** White stays legible on the fixed #24292F button in every app theme. */
private val OnGitHubDark = Color.White

/**
 * "Support the Project" card.
 *
 * Self-contained and usable from a Support page: both buttons use the
 * allow-listed opener, so a tap either reaches the default browser or does
 * nothing.
 */
@Composable
fun SupportProjectCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("youtube_support_card"),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLow),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .background(YouTubeRed.copy(alpha = 0.15f), CircleShape)
                        .border(1.dp, YouTubeRed.copy(alpha = 0.4f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Subscriptions,
                        contentDescription = stringResource(R.string.support_youtube_cd),
                        tint = YouTubeRed,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.support_card_title),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                    color = colors.onSurface,
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = stringResource(R.string.support_card_body),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                lineHeight = 20.sp,
            )

            Spacer(modifier = Modifier.height(14.dp))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Main Channel Button
                Button(
                    onClick = { openSupportUrl(context, MAIN_CHANNEL_URL) },
                    colors = ButtonDefaults.buttonColors(containerColor = YouTubeButtonRed),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("subscribe_main_channel_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = stringResource(R.string.support_main_channel_cd),
                        tint = OnYouTubeRed,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.support_subscribe_main_channel, "@juggybob"),
                        color = OnYouTubeRed,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                }

                // Coding Channel Button
                OutlinedButton(
                    onClick = { openSupportUrl(context, CODING_CHANNEL_URL) },
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = colors.surfaceVariant,
                    ),
                    border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("subscribe_coding_channel_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.Code,
                        contentDescription = stringResource(R.string.support_coding_channel_cd),
                        tint = colors.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.support_subscribe_coding_channel, "@juggycode"),
                        color = colors.onSurface,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                }
            }
        }
    }
}

/**
 * "Star on GitHub" card, styled exactly like [SupportProjectCard].
 *
 * The whole card and its button use the allow-listed opener, so a tap either
 * reaches the default browser or does nothing. No other repository is opened.
 */
@Composable
fun GitHubStarCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val cardDescription = stringResource(R.string.support_github_card_cd)
    val buttonLabel = stringResource(R.string.support_github_button)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("github_support_card")
            .clickable(
                onClick = { openSupportUrl(context, GITHUB_REPO_URL) },
                onClickLabel = buttonLabel,
            )
            .semantics { contentDescription = cardDescription },
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLow),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .background(GitHubIconColor.copy(alpha = 0.15f), CircleShape)
                        .border(1.dp, GitHubIconColor.copy(alpha = 0.4f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_github),
                        contentDescription = null,
                        tint = GitHubIconColor,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.support_github_title),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                    color = colors.onSurface,
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = stringResource(R.string.support_github_body),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                lineHeight = 20.sp,
            )

            Spacer(modifier = Modifier.height(14.dp))

            Button(
                onClick = { openSupportUrl(context, GITHUB_REPO_URL) },
                colors = ButtonDefaults.buttonColors(containerColor = GitHubButtonColor),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("star_repo_button"),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_github),
                    contentDescription = null,
                    tint = OnGitHubDark,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = buttonLabel,
                    color = OnGitHubDark,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                )
            }
        }
    }
}

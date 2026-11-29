package com.calcsuite.ui.screens

import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.calcsuite.R
import com.calcsuite.data.ToolDef
import com.calcsuite.ui.components.ToolScaffold
import com.calcsuite.ui.i18n.localizedTool
import com.calcsuite.ui.tools.ToolArgs
import com.calcsuite.ui.tools.advanced.AdvancedTools
import com.calcsuite.ui.tools.algebra.AlgebraTools
import com.calcsuite.ui.tools.calculus.CalculusTools
import com.calcsuite.ui.tools.convert.ConvertTools
import com.calcsuite.ui.tools.datetime.DateTimeTools
import com.calcsuite.ui.tools.finance.FinanceTools
import com.calcsuite.ui.tools.geometry.GeometryTools
import com.calcsuite.ui.tools.health.HealthTools
import com.calcsuite.ui.tools.other.OtherTools

/**
 * Keeps an untrusted tool id from injecting newlines or other control
 * characters into a log line, and bounds how much of it is logged.
 */
private fun sanitisedLogId(id: String): String = id.filter { it.isLetterOrDigit() }.take(64)

/**
 * Host for every tool screen. The mapping below is the single place where a
 * tool id becomes a screen, which keeps navigation, favourites and history
 * consistent across all 48 tools.
 */
@Composable
fun ToolHostScreen(
    tool: ToolDef,
    favorite: Boolean,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit,
    onRecord: com.calcsuite.ui.tools.HistoryRecorder,
    onOpenTool: (String) -> Unit,
    prefill: Map<String, String> = emptyMap(),
) {
    // Resolve the display text once here. Every tool screen reads its title and
    // subtitle from args.tool, so a single localized copy makes them all use
    // the current locale without touching the individual tool screens.
    // The id, route and history toolId stay the canonical ones from ToolDef.
    val resolvedTool = localizedTool(tool)
    val args = remember(resolvedTool, favorite, prefill) {
        ToolArgs(
            tool = resolvedTool,
            favorite = favorite,
            onBack = onBack,
            onToggleFavorite = onToggleFavorite,
            onRecord = onRecord,
            onOpenTool = onOpenTool,
            prefillValues = prefill,
        )
    }
    ToolScreenDispatch(args)
}

/**
 * Each batch dispatcher handles the ids of its own domain and returns false
 * for every other id, so the chain resolves exactly one screen per tool.
 * Together the nine branches cover every registered tool.
 */
@Composable
private fun ToolScreenDispatch(args: ToolArgs) {
    when {
        AlgebraTools(args) -> Unit
        CalculusTools(args) -> Unit
        AdvancedTools(args) -> Unit
        GeometryTools(args) -> Unit
        ConvertTools(args) -> Unit
        FinanceTools(args) -> Unit
        HealthTools(args) -> Unit
        DateTimeTools(args) -> Unit
        OtherTools(args) -> Unit
        else -> MissingToolScreen(args)
    }
}

/**
 * Defensive fallback for a registry/dispatch mismatch. Unreachable while the
 * registry and the dispatch chain agree; logs loudly if it ever renders.
 */
@Composable
fun MissingToolRoute(toolId: String, onBack: () -> Unit) {
    SideEffect { Log.e("CalcSuiteApp", "No tool is registered for the id '${sanitisedLogId(toolId)}'") }
    ToolScaffold(
        title = stringResource(R.string.screen_tools_unavailable_title),
        subtitle = stringResource(R.string.screen_tools_unavailable_subtitle),
        onBack = onBack,
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(top = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                stringResource(R.string.screen_tools_unavailable_body, toolId),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                stringResource(R.string.screen_tools_unavailable_history_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Defensive fallback for a registry/dispatch mismatch. Unreachable while
 * the registry and the dispatch chain agree; logs loudly if it ever renders.
 */
@Composable
private fun MissingToolScreen(args: ToolArgs) {
    SideEffect {
        Log.e("ToolHostScreen", "No screen registered for tool id '${sanitisedLogId(args.tool.id)}'")
    }
    ToolScaffold(
        title = args.tool.title,
        subtitle = args.tool.description,
        onBack = args.onBack,
        favorite = args.favorite,
        onToggleFavorite = args.onToggleFavorite,
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(top = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                stringResource(R.string.screen_tools_unavailable_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                stringResource(R.string.screen_tools_unavailable_dispatch_body, args.tool.id),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

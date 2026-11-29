package com.calcsuite.ui.tools.algebra

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.calcsuite.R
import com.calcsuite.engine.algebra.inequality.InequalityMode
import com.calcsuite.engine.algebra.inequality.InequalityResult
import com.calcsuite.engine.algebra.inequality.InequalitySolver
import com.calcsuite.ui.components.ExpandablePanel
import com.calcsuite.ui.components.ExplainerCard
import com.calcsuite.ui.components.ExplainerEntry
import com.calcsuite.ui.components.FormulaCard
import com.calcsuite.ui.components.InfoNote
import com.calcsuite.ui.components.PlainField
import com.calcsuite.ui.components.ResultCard
import com.calcsuite.ui.components.ResultRow
import com.calcsuite.ui.components.SectionCard
import com.calcsuite.ui.components.SegmentedChoice
import com.calcsuite.ui.components.StepsCard
import com.calcsuite.ui.components.ToolScaffold
import com.calcsuite.ui.i18n.InequalityExplanationL10n
import com.calcsuite.ui.i18n.localizedInequalityNotes
import com.calcsuite.ui.i18n.localizedEngineError
import com.calcsuite.ui.i18n.localizedInequalityString
import com.calcsuite.ui.tools.ToolArgs
import com.calcsuite.ui.tools.prefill

/**
 * The Inequalities tool.
 *
 * The screen keeps the input, the mode and the result in one place, and
 * recomputes as soon as anything changes, so a result on screen always
 * belongs to the expression that is on screen.
 */
@Composable
fun InequalityToolScreen(args: ToolArgs) {
    // The expressions are held one by one, so that a system of them can be
    // written without needing a new line in the keyboard.
    val expressions = rememberSaveable(
        saver = listSaver<SnapshotStateList<String>, String>(
            save = { ArrayList(it) },
            restore = { mutableStateListOf<String>().also { list -> list.addAll(it) } },
        ),
    ) {
        mutableStateListOf(args.prefill("expression", "inequality") ?: "2x + 3 < 11")
    }
    var modeName by rememberSaveable { mutableStateOf(InequalityMode.SINGLE.name) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var probeX by rememberSaveable { mutableStateOf("") }
    var probeY by rememberSaveable { mutableStateOf("") }

    val mode = InequalityMode.entries.firstOrNull { it.name == modeName } ?: InequalityMode.SINGLE
    val accent = MaterialTheme.colorScheme.primary
    val poleColor = MaterialTheme.colorScheme.error

    // The solver reads one expression per line, so the fields are joined
    // with a new line.
    val expression = expressions.joinToString("\n")
    val result = remember(expression, modeName) {
        if (expression.isBlank()) null else InequalitySolver.solve(expression, mode)
    }

    ToolScaffold(
        title = args.tool.title,
        subtitle = args.tool.description,
        onBack = args.onBack,
        favorite = args.favorite,
        onToggleFavorite = args.onToggleFavorite,
        scrollable = !expanded,
        actions = {
            IconButton(onClick = { expanded = !expanded }) {
                Icon(
                    if (expanded) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                    contentDescription = if (expanded) {
                        stringResource(R.string.tools_algebra_collapse_cd)
                    } else {
                        stringResource(R.string.tools_algebra_expand_cd)
                    },
                )
            }
        },
    ) {
        if (!expanded) {
            SectionCard(title = stringResource(R.string.tools_algebra_inequality_title)) {
                // A system is written as one expression per field, so the
                // keyboard never has to produce a new line.
                val shown = if (mode == InequalityMode.SYSTEM) {
                    expressions.size.coerceAtLeast(2)
                } else {
                    1
                }
                for (index in 0 until shown) {
                    if (index >= expressions.size) expressions.add("")
                    PlainField(
                        label = if (shown == 1) {
                            stringResource(R.string.tools_algebra_inequality_expression)
                        } else {
                            stringResource(R.string.tools_algebra_inequality_expression_numbered, index + 1)
                        },
                        value = expressions.getOrElse(index) { "" },
                        onValueChange = { expressions[index] = it },
                        placeholder = if (index == 0) "2x + 3 < 11" else "x - 4 > 0",
                        monospace = true,
                        imeAction = androidx.compose.ui.text.input.ImeAction.Next,
                    )
                }
                if (mode == InequalityMode.SYSTEM) {
                    TextButton(onClick = { expressions.add("") }) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.tools_algebra_inequality_add_expression))
                    }
                }
                SegmentedChoice(
                    label = stringResource(R.string.tools_algebra_mode),
                    options = InequalityMode.entries.map {
                        it to localizedInequalityString(InequalityExplanationL10n.modeLabel(it.label), it.label)
                    },
                    selected = mode,
                    onSelect = { modeName = it.name },
                )
                Text(
                    localizedInequalityString(InequalityExplanationL10n.modeHint(mode.hint), mode.hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ExpandablePanel(title = stringResource(R.string.tools_algebra_syntax_help)) {
                    Text(
                        stringResource(R.string.tools_algebra_inequality_syntax_functions),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        val example = EXAMPLES[mode] ?: "2x + 3 < 11"
                        val lines = example.split("\n").filter { it.isNotBlank() }
                        expressions.clear()
                        expressions.addAll(if (lines.isEmpty()) listOf(example) else lines)
                    }) {
                        Icon(Icons.Filled.Lightbulb, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.tools_algebra_example))
                    }
                    TextButton(onClick = {
                        expressions.clear()
                        expressions.add("")
                        probeX = ""
                        probeY = ""
                    }) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.tools_algebra_clear))
                    }
                }
            }
        }

        when (val current = result) {
            null -> Unit

            is InequalityResult.Failed -> ResultCard(
                label = stringResource(R.string.tools_algebra_inequality_could_not_solve),
                value = null,
                error = localizedEngineError(current.l10n, current.message),
            )

            is InequalityResult.Plane -> PlaneResult(
                current = current,
                accent = accent,
                poleColor = poleColor,
                probeX = probeX,
                probeY = probeY,
                onProbeX = { probeX = it },
                onProbeY = { probeY = it },
                expanded = expanded,
            )

            is InequalityResult.Solved -> SolvedResult(
                current = current,
                accent = accent,
                poleColor = poleColor,
                expanded = expanded,
            )
        }
    }
}

/** The result of a one-variable solve: the answer, the number line and the working. */
@Composable
private fun SolvedResult(
    current: InequalityResult.Solved,
    accent: androidx.compose.ui.graphics.Color,
    poleColor: androidx.compose.ui.graphics.Color,
    expanded: Boolean,
) {
    val solution = current.solution
    ResultCard(
        label = stringResource(R.string.tools_algebra_inequality_solution_in, current.variable),
        value = solution.toIntervalNotation(),
        approx = current.approximate,
        caption = if (current.approximate) {
            stringResource(R.string.tools_algebra_inequality_approx_caption)
        } else {
            null
        },
    )
    ResultRow(
        label = stringResource(R.string.tools_algebra_inequality_set_builder),
        value = solution.toSetBuilder(current.variable),
        emphasis = false,
    )

    if (!expanded) {
        SectionCard(title = stringResource(R.string.tools_algebra_number_line)) {
            NumberLineView(
                intervals = solution.intervals,
                criticalPoints = current.criticalPoints,
                accent = accent,
                poleColor = poleColor,
                labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                stringResource(R.string.tools_algebra_inequality_legend),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    val domainNote = current.domainNote
    if (domainNote != null) {
        InfoNote(
            localizedInequalityString(
                InequalityExplanationL10n.domainNote(domainNote),
                domainNote,
            ),
        )
    }

    if (!expanded) {
        ExplainerCard(
            entries = listOf(
                ExplainerEntry(stringResource(R.string.tools_algebra_step_by_step)) {
                    StepsCard(steps = localizedInequalityNotes(current.steps, InequalityExplanationL10n::step))
                },
                ExplainerEntry(stringResource(R.string.tools_algebra_why_it_works)) {
                    Text(
                        localizedInequalityString(
                            InequalityExplanationL10n.principle(current.principle),
                            current.principle,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                },
            ),
        )
    } else {
        StepsCard(steps = localizedInequalityNotes(current.steps, InequalityExplanationL10n::step))
    }

    if (current.signChart.isNotEmpty()) {
        SectionCard(title = stringResource(R.string.tools_algebra_sign_chart)) {
            current.signChart.forEach { row ->
                ResultRow(
                    label = row.interval,
                    value = stringResource(
                        R.string.tools_algebra_inequality_sign_row,
                        localizedInequalityString(InequalityExplanationL10n.sign(row.sign), row.sign),
                        if (row.accepted) {
                            stringResource(R.string.tools_algebra_inequality_included)
                        } else {
                            stringResource(R.string.tools_algebra_inequality_excluded)
                        },
                    ),
                    emphasis = row.accepted,
                )
            }
        }
    }

    FormulaCard(
        formula = "a < b  ⟺  a − b < 0",
        explanation = stringResource(R.string.tools_algebra_inequality_formula_explanation),
        variables = listOf(
            "a" to stringResource(R.string.tools_algebra_inequality_var_left),
            "b" to stringResource(R.string.tools_algebra_inequality_var_right),
        ),
    )
}

/** The result of a two-variable system: the plane and the working. */
@Composable
private fun PlaneResult(
    current: InequalityResult.Plane,
    accent: androidx.compose.ui.graphics.Color,
    poleColor: androidx.compose.ui.graphics.Color,
    probeX: String,
    probeY: String,
    onProbeX: (String) -> Unit,
    onProbeY: (String) -> Unit,
    expanded: Boolean,
) {
    val system = current.system
    ResultCard(
        label = stringResource(R.string.tools_algebra_feasible_region),
        value = if (system.region.isEmpty()) {
            stringResource(R.string.tools_algebra_no_solution)
        } else {
            pluralStringResource(
                R.plurals.tools_algebra_inequality_corner_points,
                system.region.size,
                system.region.size,
            )
        },
        caption = if (system.region.isEmpty()) {
            stringResource(R.string.tools_algebra_inequality_no_region_caption)
        } else {
            stringResource(R.string.tools_algebra_inequality_clipped_caption)
        },
    )

    if (!expanded) {
        SectionCard(title = stringResource(R.string.tools_algebra_inequality_coordinate_plane)) {
            var planeView by remember { mutableStateOf(PlaneView.Default) }
            PlaneView(
                halfPlanes = system.halfPlanes,
                region = system.region,
                accent = accent,
                gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(320.dp),
                view = planeView,
                onViewChange = { planeView = it },
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { planeView = PlaneView.Default }) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.tools_algebra_reset_view))
                }
            }
            Text(
                stringResource(R.string.tools_algebra_inequality_plane_legend),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (!expanded) {
        ExplainerCard(
            entries = listOf(
                ExplainerEntry(stringResource(R.string.tools_algebra_step_by_step)) {
                    StepsCard(steps = localizedInequalityNotes(system.steps, InequalityExplanationL10n::planeStep))
                },
                ExplainerEntry(stringResource(R.string.tools_algebra_why_it_works)) {
                    Text(
                        localizedInequalityString(
                            InequalityExplanationL10n.principle(system.principle),
                            system.principle,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                },
            ),
        )
    } else {
        StepsCard(steps = localizedInequalityNotes(system.steps, InequalityExplanationL10n::planeStep))
    }

    SectionCard(title = stringResource(R.string.tools_algebra_inequality_check_point)) {
        PlainField(
            label = "x",
            value = probeX,
            onValueChange = onProbeX,
            placeholder = "0",
        )
        PlainField(
            label = "y",
            value = probeY,
            onValueChange = onProbeY,
            placeholder = "0",
        )
        val x = probeX.trim().toDoubleOrNull()
        val y = probeY.trim().toDoubleOrNull()
        if (x != null && y != null) {
            val checks = system.halfPlanes.map { plane ->
                plane to plane.satisfiedBy(x, y)
            }
            val all = checks.all { it.second }
            ResultRow(
                label = "($x, $y)",
                value = if (all) {
                    stringResource(R.string.tools_algebra_inequality_satisfies_all)
                } else {
                    stringResource(R.string.tools_algebra_inequality_not_satisfy_all)
                },
                emphasis = all,
            )
            checks.forEach { (plane, ok) ->
                ResultRow(
                    label = plane.original,
                    value = if (ok) {
                        stringResource(R.string.tools_algebra_inequality_holds)
                    } else {
                        stringResource(R.string.tools_algebra_inequality_fails)
                    },
                    emphasis = ok,
                )
            }
        } else {
            Text(
                stringResource(R.string.tools_algebra_inequality_enter_coordinates),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** A worked example for each mode, used by the Example button. */
private val EXAMPLES: Map<InequalityMode, String> = mapOf(
    InequalityMode.SINGLE to "x^2 - 5x + 6 <= 0",
    InequalityMode.COMPOUND to "-2 < 3x + 1 <= 10",
    InequalityMode.SYSTEM to "x^2 - 4 > 0\nx - 1 < 4",
    InequalityMode.TWO_VARIABLE to "y > 2x - 1\ny <= -x + 5",
)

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
import com.calcsuite.core.Num
import com.calcsuite.engine.algebra.inequality.InequalityMode
import com.calcsuite.engine.algebra.inequality.InequalityResult
import com.calcsuite.engine.algebra.inequality.InequalitySolver
import com.calcsuite.engine.algebra.inequality.PlanePoint
import com.calcsuite.ui.components.ExpandablePanel
import com.calcsuite.ui.components.ExplainerCard
import com.calcsuite.ui.components.ExplainerEntry
import com.calcsuite.ui.components.FormulaCard
import com.calcsuite.ui.components.InfoNote
import com.calcsuite.ui.components.NumberField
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
    var modeName by rememberSaveable {
        mutableStateOf(
            args.prefill("mode")
                ?.let { runCatching { InequalityMode.valueOf(it.uppercase()) }.getOrNull()?.name }
                ?: InequalityMode.SINGLE.name,
        )
    }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var probeX by rememberSaveable { mutableStateOf("") }
    var probeY by rememberSaveable { mutableStateOf("") }

    val mode = InequalityMode.entries.firstOrNull { it.name == modeName } ?: InequalityMode.SINGLE
    val accent = MaterialTheme.colorScheme.primary
    val poleColor = MaterialTheme.colorScheme.error

    // The solver reads one expression per line, so the fields are joined
    // with a new line. Only the expressions visible/active for the mode
    // are joined (20-F09): hidden lines from another mode must not feed
    // the solver.
    val expression = activeInequalityExpressions(expressions, mode)
    val result = remember(expression, modeName) {
        if (expression.isBlank()) null else InequalitySolver.solve(expression, mode)
    }

    // Expanded only hides the input section below; the page stays scrollable
    // so the steps and probe rows remain reachable at any screen size.
    ToolScaffold(
        title = args.tool.title,
        subtitle = args.tool.description,
        onBack = args.onBack,
        favorite = args.favorite,
        onToggleFavorite = args.onToggleFavorite,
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
                val shown = inequalityVisibleCount(mode, expressions.size)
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
                savedExpression = expressions.joinToString(" and "),
                savedMode = modeName,
                onRecordSave = { title, value, values -> args.onRecord.record(title, value, values) },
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
    savedExpression: String,
    savedMode: String,
    onRecordSave: (String, String, Map<String, String>) -> Unit,
) {
    val solution = current.solution
    val solutionLabel = stringResource(R.string.tools_algebra_inequality_solution_in, current.variable)
    val solutionValue = solution.toIntervalNotation()
    ResultCard(
        label = solutionLabel,
        value = solutionValue,
        onSave = {
            onRecordSave(
                solutionLabel, solutionValue,
                mapOf(
                    "expression" to savedExpression,
                    "mode" to savedMode,
                ),
            )
        },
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
    // 20-F04: branch on mathematical feasibility, not on the clipped
    // plotting polygon. An unbounded region's polygon vertices are
    // clipping-box corners, so no corner count is reported for it.
    val cornerCount = planeCornerCount(system.feasible, system.unbounded, system.region.size)
    val probe = probePointOrNull(probeX, probeY)
    ResultCard(
        label = stringResource(R.string.tools_algebra_feasible_region),
        value = when {
            !system.feasible -> stringResource(R.string.tools_algebra_no_solution)
            cornerCount != null -> pluralStringResource(
                R.plurals.tools_algebra_inequality_corner_points,
                cornerCount,
                cornerCount,
            )
            else -> null
        },
        caption = if (!system.feasible) {
            stringResource(R.string.tools_algebra_inequality_no_region_caption)
        } else {
            stringResource(R.string.tools_algebra_inequality_clipped_caption)
        },
    )

    SectionCard(title = stringResource(R.string.tools_algebra_inequality_coordinate_plane)) {
        // 20-F04: fit the opening view to the region when it lies outside
        // the default window; a new system starts from that fitted view.
        var planeView by remember(system) { mutableStateOf(fitPlaneView(system.region, PlaneView.Default)) }
        // weight() is inert in the scrolling column, so expanded uses a taller fixed height.
        PlaneView(
            halfPlanes = system.halfPlanes,
            region = system.region,
            accent = accent,
            gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .height(if (expanded) 480.dp else 320.dp),
            view = planeView,
            onViewChange = { planeView = it },
            probe = probe,
            feasible = system.feasible,
            unbounded = system.unbounded,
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
        // 20-F06: decimal keyboard and comma-decimal parsing (see
        // parseProbeCoordinate); the parsed point is drawn on the plane.
        NumberField(
            label = "x",
            value = probeX,
            onValueChange = onProbeX,
            placeholder = "0",
            imeAction = androidx.compose.ui.text.input.ImeAction.Next,
        )
        NumberField(
            label = "y",
            value = probeY,
            onValueChange = onProbeY,
            placeholder = "0",
            imeAction = androidx.compose.ui.text.input.ImeAction.Done,
        )
        if (probe != null) {
            val x = probe.x
            val y = probe.y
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

/**
 * How many expression fields [mode] shows (20-F09): System shows every
 * entered line (at least two), Two-variable shows its two lines, the
 * other modes show one.
 */
internal fun inequalityVisibleCount(mode: InequalityMode, expressionCount: Int): Int = when (mode) {
    InequalityMode.SYSTEM -> expressionCount.coerceAtLeast(2)
    InequalityMode.TWO_VARIABLE -> 2
    else -> 1
}

/** Joins only the visible/active expressions, one per line (20-F09). */
internal fun activeInequalityExpressions(expressions: List<String>, mode: InequalityMode): String =
    expressions.take(inequalityVisibleCount(mode, expressions.size)).joinToString("\n")

/**
 * Parses one probe coordinate (20-F06): comma decimals accepted via
 * [Num.parseOrNull], non-finite values ("NaN", overflowing magnitudes)
 * rejected.
 */
internal fun parseProbeCoordinate(text: String): Double? =
    Num.parseOrNull(text)?.toDouble()?.takeIf { it.isFinite() }

/** The probe point to draw and test, or null until both coordinates parse. */
internal fun probePointOrNull(xText: String, yText: String): PlanePoint? {
    val x = parseProbeCoordinate(xText) ?: return null
    val y = parseProbeCoordinate(yText) ?: return null
    return PlanePoint(x, y)
}

/** A worked example for each mode, used by the Example button. */
private val EXAMPLES: Map<InequalityMode, String> = mapOf(
    InequalityMode.SINGLE to "x^2 - 5x + 6 <= 0",
    InequalityMode.COMPOUND to "-2 < 3x + 1 <= 10",
    InequalityMode.SYSTEM to "x^2 - 4 > 0\nx - 1 < 4",
    InequalityMode.TWO_VARIABLE to "y > 2x - 1\ny <= -x + 5",
)

package com.calcsuite.ui.tools.advanced

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.calcsuite.R
import com.calcsuite.engine.advanced.Explanation
import com.calcsuite.engine.advanced.FiniteSpace
import com.calcsuite.engine.advanced.Homeomorphism
import com.calcsuite.engine.advanced.Interval
import com.calcsuite.engine.advanced.PlaneRegion
import com.calcsuite.engine.advanced.RealSet
import com.calcsuite.engine.advanced.parseInterval
import com.calcsuite.engine.advanced.formatReal
import com.calcsuite.ui.components.ErrorNotice
import com.calcsuite.ui.components.ExplanationCards
import com.calcsuite.ui.components.FormulaCard
import com.calcsuite.ui.components.InfoNote
import com.calcsuite.ui.components.PlainField
import com.calcsuite.ui.components.ResultCard
import com.calcsuite.ui.components.ResultRow
import com.calcsuite.ui.components.SectionCard
import com.calcsuite.ui.components.SegmentedChoice
import com.calcsuite.ui.components.ToolScaffold
import com.calcsuite.ui.i18n.localizedText
import com.calcsuite.ui.tools.ToolArgs
import kotlin.math.abs
import com.calcsuite.ui.tools.prefill

/**
 * The Topology Explorer.
 *
 * It works on three kinds of space: a set of real numbers, a finite space " +
 * "with a chosen topology, and a region of the plane. For each of them it " +
 * "computes the topological properties and shows them, and it always says " +
 * "which space and which topology the answer is about.
 */
@Composable
fun TopologyToolScreen(args: ToolArgs) {
    ToolScaffold(
        title = stringResource(R.string.tools_advanced_topology_title),
        subtitle = args.tool.description,
        onBack = args.onBack,
        favorite = args.favorite,
        onToggleFavorite = args.onToggleFavorite,
    ) {
        TopologyContent(args)
    }
}

/** The content of the tool, without the scaffold. */
@Composable
fun TopologyContent(args: ToolArgs) {
    var section by rememberSaveable { mutableStateOf("A set of real numbers") }

    FormulaCard(
        // Notation lines stay literal; the prose line and the variable meanings
        // are resource strings with the set name passed as an argument.
        formula = "int A ⊆ A ⊆ cl A\n" +
            "∂A = cl A − int A\n" +
            stringResource(R.string.explain_advanced_topology_formula_open_condition, "A"),
        explanation = stringResource(R.string.explain_advanced_topology_formula_body),
        variables = listOf(
            "int A" to stringResource(R.string.explain_advanced_topology_formula_var_interior, "A"),
            "cl A" to stringResource(R.string.explain_advanced_topology_formula_var_closure, "A"),
            "∂A" to stringResource(R.string.explain_advanced_topology_formula_var_boundary),
        ),
    )

    SegmentedChoice(
        options = listOf(
            "A set of real numbers" to stringResource(R.string.tools_advanced_topology_tab_in_reals),
            "A finite space" to stringResource(R.string.tools_advanced_topology_tab_finite),
            "A region of the plane" to stringResource(R.string.tools_advanced_topology_tab_in_plane),
            "Homeomorphisms" to stringResource(R.string.tools_advanced_topology_tab_shapes),
        ),
        selected = section,
        onSelect = { section = it },
        label = stringResource(R.string.tools_advanced_topology_sections_label),
    )

    when (section) {
        "A set of real numbers" -> RealLineSection(args)
        "A finite space" -> FiniteSpaceSection()
        "A region of the plane" -> PlaneSection()
        else -> ShapesSection()
    }
}

/**
 * A set of real numbers, drawn on a line.
 */
@Composable
private fun RealLineSection(args: ToolArgs) {
    var text by rememberSaveable { mutableStateOf(args.prefill("text") ?: "0, 1; 2, 3") }
    val set = remember(text) { parseSet(text) }

    SectionCard(title = stringResource(R.string.tools_advanced_topology_label_the_set)) {
        PlainField(
            label = stringResource(R.string.tools_advanced_topology_label_intervals),
            value = text,
            onValueChange = { text = it },
            monospace = true,
            placeholder = "0, 1; 2, 3",
        )
        InfoNote(
            stringResource(R.string.tools_advanced_topology_note_interval_format),
        )
    }

    if (set == null) {
        ErrorNotice(stringResource(R.string.tools_advanced_topology_error_set_unreadable))
        return
    }

    ResultCard(
        label = stringResource(R.string.tools_advanced_topology_label_the_set),
        value = set.render(),
        caption = stringResource(R.string.tools_advanced_topology_caption_reals),
    )
    ResultRow(
        label = stringResource(R.string.tools_advanced_topology_result_measure),
        value = formatReal(set.measure),
    )
    ResultRow(
        label = stringResource(R.string.tools_advanced_topology_result_is_open),
        value = stringResource(
            if (set.isOpen()) R.string.tools_advanced_common_yes
            else R.string.tools_advanced_common_no,
        ),
    )
    ResultRow(
        label = stringResource(R.string.tools_advanced_topology_result_is_closed),
        value = stringResource(
            if (set.isClosed()) R.string.tools_advanced_common_yes
            else R.string.tools_advanced_common_no,
        ),
    )
    ResultRow(
        label = stringResource(R.string.tools_advanced_topology_result_is_compact),
        value = stringResource(
            if (set.isCompact()) R.string.tools_advanced_topology_value_compact
            else R.string.tools_advanced_common_no,
        ),
    )
    ResultRow(
        label = stringResource(R.string.tools_advanced_topology_result_is_connected),
        value = stringResource(
            if (set.isConnected()) R.string.tools_advanced_common_yes
            else R.string.tools_advanced_topology_value_not_connected,
        ),
    )
    ResultRow(
        label = stringResource(R.string.tools_advanced_topology_result_interior),
        value = set.interior().render(),
    )
    ResultRow(
        label = stringResource(R.string.tools_advanced_topology_result_closure),
        value = set.closure().render(),
    )
    ResultRow(
        label = stringResource(R.string.tools_advanced_topology_result_boundary),
        value = set.boundary().render(),
    )
    ResultRow(
        label = stringResource(R.string.tools_advanced_topology_result_isolated_points),
        value = set.isolatedPoints().joinToString(", ") { formatReal(it) }
            .ifEmpty { stringResource(R.string.tools_advanced_common_none) },
    )
    ResultRow(
        label = stringResource(R.string.tools_advanced_topology_result_limit_points),
        value = set.derivedSet().render()
            .ifEmpty { stringResource(R.string.tools_advanced_common_none) },
    )

    SectionCard(title = stringResource(R.string.tools_advanced_topology_section_on_line)) {
        NumberLinePicture(
            set = set,
            modifier = Modifier.height(120.dp),
        )
        Text(
            stringResource(R.string.tools_advanced_topology_line_legend),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    ExplanationCards(
        Explanation(
            definition = "A topology on a set is a family of open sets that contains " +
                "the empty set and the whole set, and is closed under unions and " +
                "finite intersections. On the real line with the usual topology, an " +
                "open set is one that contains a small interval around each of its " +
                "points.",
            formula = "int A ⊆ A ⊆ cl A   ·   ∂A = cl A ∩ (ℝ \\ int A)",
            conditions = listOf(
                "Every property here is relative to the topology of the space. On a " +
                    "different space the same set can have different properties.",
                "A set is compact in ℝ exactly when it is closed and bounded, by the " +
                    "Heine–Borel theorem.",
            ),
            method = "The set is stored as a union of intervals, and the interior, " +
                "closure and boundary are read off from the ends of those intervals.",
            steps = listOf(
                "The set is ${set.render()}.",
                "Its interior is ${set.interior().render()} and its closure is " +
                    "${set.closure().render()}.",
                "Its boundary is therefore ${set.boundary().render()}.",
                "Its derived set of limit points is ${set.derivedSet().render()}.",
            ),
            interpretation = "The interior is the part that is firmly inside, the " +
                "closure is the part the set gathers at, and the boundary is where the " +
                "two meet.",
            verification = "The boundary was computed as the closure less the " +
                "interior, and drawn on the line to check.",
            limitations = "Only sets that are unions of intervals are handled. A set " +
                "such as the rationals has a very different interior and closure, and " +
                "the tool does not attempt those.",
            l10n = AdvancedExplanationL10n.topologyOpenSets(
                set.render(), set.interior().render(), set.closure().render(),
                set.boundary().render(),
            ),
        ),
    )
}

/**
 * A finite space, with its open sets listed.
 */
@Composable
private fun FiniteSpaceSection() {
    var spaceText by rememberSaveable { mutableStateOf("a: a; b: a, b; c: a, b, c") }
    val space = remember(spaceText) { parseFiniteSpace(spaceText) }
    // Enumerating the topology doubles with every point, so the parser stops
    // well before the mask could overflow or the screen could hang.
    val pointCount = spaceText.split(";").count { it.trim().isNotEmpty() }
    val tooManyPoints = pointCount > FiniteSpace.MAX_POINTS

    SectionCard(title = stringResource(R.string.tools_advanced_topology_sections_label)) {
        PlainField(
            label = stringResource(R.string.tools_advanced_topology_label_point_neighbourhood),
            value = spaceText,
            onValueChange = { spaceText = it },
            monospace = true,
            placeholder = "a: a; b: a, b; c: a, b, c",
        )
        InfoNote(
            stringResource(
                R.string.tools_advanced_topology_note_finite_space_format,
                FiniteSpace.MAX_POINTS,
            ),
        )
    }

    if (tooManyPoints) {
        ErrorNotice(
            stringResource(
                R.string.tools_advanced_topology_error_too_many_points,
                pointCount,
                pointCount - FiniteSpace.MAX_POINTS,
                FiniteSpace.MAX_POINTS,
            ),
        )
        return
    }

    if (space == null) {
        ErrorNotice(stringResource(R.string.tools_advanced_topology_error_space_unreadable))
        return
    }

    val openSets = space.openSets()
    ResultCard(
        label = stringResource(R.string.tools_advanced_topology_result_open_sets),
        value = stringResource(
            R.string.tools_advanced_topology_value_open_sets_count,
            openSets.size,
        ),
        caption = stringResource(R.string.tools_advanced_topology_caption_topology),
    )
    for (candidate in openSets.sortedBy { it.size }) {
        ResultRow(
            label = "",
            value = if (candidate.isEmpty()) {
                "∅"
            } else {
                candidate.sorted().joinToString(", ") { space.points[it] }
            },
        )
    }
    ResultRow(
        label = stringResource(R.string.tools_advanced_topology_result_space_connected),
        value = stringResource(
            if (space.isConnected()) R.string.tools_advanced_common_yes
            else R.string.tools_advanced_topology_value_space_not_connected,
        ),
    )

    ExplanationCards(
        Explanation(
            definition = "A finite topological space is described by giving, for each " +
                "point, the smallest open set that contains it. Every open set is a " +
                "union of those.",
            formula = "A set is open  ⇔  it is a union of the smallest neighbourhoods",
            conditions = listOf(
                "The neighbourhoods have to be consistent: i ∈ Nᵢ, and " +
                    "j ∈ Nᵢ implies Nⱼ ⊆ Nᵢ.",
            ),
            method = "Every union of the smallest neighbourhoods is formed, and the " +
                "duplicates are removed. That family is the topology.",
            steps = listOf(
                "The space has ${space.points.size} points.",
                "There are ${openSets.size} open sets, and they are listed above.",
            ),
            interpretation = "A space is connected when it cannot be split into two " +
                "non-empty open parts. A finite space with a single point is always " +
                "connected.",
            verification = "Each point was checked to belong to its own neighbourhood, " +
                "and nested neighbourhood containment was checked before the open sets " +
                "were formed by union.",
            limitations = "This is a genuine finite topology, but the examples are " +
                "small. Nothing here says anything about an infinite space.",
            l10n = AdvancedExplanationL10n.topologyFinite(
                space.points.size, openSets.size,
            ),
        ),
    )
}

/**
 * A region of the plane.
 */
@Composable
private fun PlaneSection() {
    var kindName by rememberSaveable { mutableStateOf(PlaneRegion.Kind.DISC.name) }
    var centre by rememberSaveable { mutableStateOf("0, 0") }
    var radius by rememberSaveable { mutableStateOf("2") }
    val kind = PlaneRegion.Kind.valueOf(kindName)
    val centreParts = centre.split(",").map { it.trim().toDoubleOrNull() ?: 0.0 }
    val region = PlaneRegion(
        kind = kind,
        centreX = centreParts.getOrElse(0) { 0.0 },
        centreY = centreParts.getOrElse(1) { 0.0 },
        radius = radius.trim().toDoubleOrNull() ?: 1.0,
    )
    // Region descriptions are engine English; resolve each at the render seam.
    val regionText = localizedText(
        AdvancedRegionL10n.regionRender(region.render()), region.render(),
    ) ?: region.render()
    val interiorText = localizedText(
        AdvancedRegionL10n.regionRender(region.interior().render()), region.interior().render(),
    ) ?: region.interior().render()
    val closureText = localizedText(
        AdvancedRegionL10n.regionRender(region.closure().render()), region.closure().render(),
    ) ?: region.closure().render()

    SectionCard(title = stringResource(R.string.tools_advanced_topology_section_region)) {
        SegmentedChoice(
            // The engine label stays canonical; only this display slot is localised.
            options = PlaneRegion.Kind.entries.map { shape ->
                val label = localizedText(
                    AdvancedRegionL10n.shapeLabel(shape.label), shape.label,
                ) ?: shape.label
                shape to label
            },
            selected = kind,
            onSelect = { kindName = it.name },
            label = stringResource(R.string.tools_advanced_topology_label_shape),
        )
        PlainField(
            label = stringResource(R.string.tools_advanced_topology_label_centre),
            value = centre,
            onValueChange = { centre = it },
            monospace = true,
            placeholder = "0, 0",
        )
        if (kind == PlaneRegion.Kind.DISC) {
            PlainField(
                label = stringResource(R.string.tools_advanced_topology_label_radius),
                value = radius,
                onValueChange = { radius = it },
                monospace = true,
                placeholder = "2",
            )
        }
    }

    ResultCard(
        label = stringResource(R.string.tools_advanced_topology_section_region),
        value = regionText,
        caption = stringResource(R.string.tools_advanced_topology_caption_plane),
    )
    ResultRow(
        label = stringResource(R.string.tools_advanced_topology_result_is_open),
        value = stringResource(
            if (region.isOpen()) R.string.tools_advanced_common_yes
            else R.string.tools_advanced_common_no,
        ),
    )
    ResultRow(
        label = stringResource(R.string.tools_advanced_topology_result_is_closed),
        value = stringResource(
            if (region.isClosed()) R.string.tools_advanced_common_yes
            else R.string.tools_advanced_common_no,
        ),
    )
    ResultRow(
        label = stringResource(R.string.tools_advanced_topology_result_is_connected),
        value = stringResource(
            if (region.isConnected()) R.string.tools_advanced_common_yes
            else R.string.tools_advanced_common_no,
        ),
    )
    ResultRow(
        label = stringResource(R.string.tools_advanced_topology_result_area),
        value = formatReal(region.area),
    )
    ResultRow(
        label = stringResource(R.string.tools_advanced_topology_result_interior),
        value = interiorText,
    )
    ResultRow(
        label = stringResource(R.string.tools_advanced_topology_result_closure),
        value = closureText,
    )

    SectionCard(title = stringResource(R.string.tools_advanced_topology_section_in_plane)) {
        RegionPicture(region = region, modifier = Modifier.height(240.dp))
        Text(
            stringResource(R.string.tools_advanced_topology_plane_legend),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    ExplanationCards(
        Explanation(
            definition = "In the plane with the usual topology, an open set contains a " +
                "small disc around each of its points. A closed set contains all its " +
                "limit points.",
            formula = "U is open  ⇔  every point of U has a disc inside U",
            conditions = listOf(
                "The properties are relative to the usual topology on the plane.",
            ),
            method = "The region is stored as its centre, its radius, its shape and " +
                "whether its edge is included; interior, closure and boundary follow " +
                "from that description.",
            steps = listOf(
                "The region is ${region.render()}.",
                "Its area is ${formatReal(region.area)}.",
            ),
            interpretation = "The whole plane is both open and closed; a disc is open " +
                "but not closed, because its edge is a limit point of it.",
            verification = "The boundary is drawn around the region, and it is the " +
                "part of the closure that is not in the interior.",
            limitations = "Only a disc, a square, a half plane and the whole plane are " +
                "handled. An arbitrary region would need its own description.",
            l10n = AdvancedExplanationL10n.topologyPlane(
                regionText, formatReal(region.area),
            ),
        ),
    )
}

/**
 * The homeomorphism examples.
 */
@Composable
private fun ShapesSection() {
    val examples = remember { Homeomorphism.examples() }
    for ((index, example) in examples.withIndex()) {
        val name = localizedText(
            AdvancedExplanationL10n.topologyExampleName(index), example.name,
        ) ?: example.name
        val note = localizedText(
            AdvancedExplanationL10n.topologyExampleNote(index), example.note,
        ) ?: example.note
        val from = localizedText(
            AdvancedExplanationL10n.topologyExampleFrom(index), example.from,
        ) ?: example.from
        val to = localizedText(
            AdvancedExplanationL10n.topologyExampleTo(index), example.to,
        ) ?: example.to
        SectionCard(title = name) {
            ResultRow(
                label = stringResource(R.string.tools_advanced_topology_label_from),
                value = from,
            )
            ResultRow(
                label = stringResource(R.string.tools_advanced_topology_label_to),
                value = to,
            )
            ResultRow(
                label = stringResource(R.string.tools_advanced_topology_label_map),
                value = example.formula,
            )
            Text(
                note,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    ExplanationCards(
        Explanation(
            definition = "A homeomorphism is a continuous map with a continuous " +
                "inverse. Two spaces are homeomorphic when such a map joins them, and " +
                "then they are the same space up to shape.",
            formula = "f is a homeomorphism  ⇔  f and f⁻¹ are both continuous",
            conditions = listOf(
                "A homeomorphism preserves the topological properties: connectedness, " +
                    "compactness, the number of holes.",
                "It does not preserve the metric properties: distances and angles.",
            ),
            method = "The examples are given with their maps and their inverses, and " +
                "the property that they preserve is named.",
            steps = listOf(
                "The real line and the open interval are joined by a map that can be " +
                    "undone continuously.",
                "A square and a disc are joined by stretching the square out.",
            ),
            interpretation = "A circle and a square look nothing alike, but you can " +
                "stretch one into the other without tearing it, so they are the same " +
                "space as far as topology is concerned.",
            verification = null,
            limitations = "The maps are given, not searched for. Deciding whether two " +
                "arbitrary spaces are homeomorphic is a deep question that this tool " +
                "does not attempt.",
            l10n = AdvancedExplanationL10n.topologyShapes(),
        ),
    )
}

/**
 * A set of real numbers drawn on a line.
 */
@Composable
private fun NumberLinePicture(set: RealSet, modifier: Modifier = Modifier) {
    Box(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            val from = -1.0
            val to = 6.0
            val axisY = size.height * 0.6f
            fun toPx(x: Double) = ((x - from) / (to - from) * size.width).toFloat()

            drawLine(
                Color(0xFF9E9E9E),
                Offset(0f, axisY),
                Offset(size.width, axisY),
                strokeWidth = 2f,
            )
            for (tick in 0..6) {
                val x = toPx(tick.toDouble())
                drawLine(
                    Color(0xFF9E9E9E),
                    Offset(x, axisY - 6f),
                    Offset(x, axisY + 6f),
                    strokeWidth = 1.4f,
                )
            }

            // The set.
            for (interval in set.intervals) {
                val left = toPx(interval.from).coerceIn(0f, size.width)
                val right = toPx(interval.to).coerceIn(0f, size.width)
                drawLine(
                    Color(0xFF7BE3B0),
                    Offset(left, axisY),
                    Offset(right, axisY),
                    strokeWidth = 8f,
                )
            }
            // The boundary points.
            for (point in set.boundary().intervals) {
                val x = toPx(point.from).coerceIn(0f, size.width)
                drawCircle(Color(0xFF101410), radius = 7f, center = Offset(x, axisY))
                drawCircle(Color(0xFFFFC46B), radius = 5f, center = Offset(x, axisY))
            }
        }
    }
}

/**
 * A region drawn in the plane.
 */
@Composable
private fun RegionPicture(region: PlaneRegion, modifier: Modifier = Modifier) {
    Box(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            val centre = Offset(size.width / 2f, size.height / 2f)
            val scale = size.minDimension / 8f
            when (region.kind) {
                PlaneRegion.Kind.DISC -> {
                    val radius = (region.radius * scale).toFloat()
                    drawCircle(
                        Color(0xFF7BE3B0),
                        radius = radius,
                        center = centre,
                    )
                    drawCircle(
                        Color(0xFFFFC46B),
                        radius = radius,
                        center = centre,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.5f),
                    )
                }
                PlaneRegion.Kind.RECTANGLE -> {
                    val side = (region.radius * scale * 2).toFloat()
                    drawRect(
                        Color(0xFF7BE3B0),
                        topLeft = Offset(centre.x - side / 2, centre.y - side / 2),
                        size = androidx.compose.ui.geometry.Size(side, side),
                    )
                    drawRect(
                        Color(0xFFFFC46B),
                        topLeft = Offset(centre.x - side / 2, centre.y - side / 2),
                        size = androidx.compose.ui.geometry.Size(side, side),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.5f),
                    )
                }
                else -> {
                    drawRect(
                        Color(0x337BE3B0),
                        topLeft = Offset(0f, 0f),
                        size = size,
                    )
                }
            }
            // The axes.
            drawLine(
                Color(0x669E9E9E),
                Offset(centre.x, 0f),
                Offset(centre.x, size.height),
                strokeWidth = 1.2f,
            )
            drawLine(
                Color(0x669E9E9E),
                Offset(0f, centre.y),
                Offset(size.width, centre.y),
                strokeWidth = 1.2f,
            )
        }
    }
}

/**
 * Reads a set of real numbers from text.
 */
private fun parseSet(text: String): RealSet? {
    val intervals = mutableListOf<Interval>()
    for (part in text.split(";")) {
        val trimmed = part.trim()
        if (trimmed.isEmpty()) continue
        val interval = parseInterval(trimmed) ?: return null
        intervals.add(interval)
    }
    if (intervals.isEmpty()) return null
    return RealSet.fromIntervals(intervals)
}

/**
 * Reads a finite space from text.
 */
private fun parseFiniteSpace(text: String): FiniteSpace? {
    val points = mutableListOf<String>()
    val groups = mutableListOf<List<String>>()
    for (part in text.split(";")) {
        val trimmed = part.trim()
        if (trimmed.isEmpty()) continue
        val pieces = trimmed.split(":")
        if (pieces.size != 2) return null
        val name = pieces[0].trim()
        if (name.isEmpty()) return null
        points.add(name)
        groups.add(pieces[1].split(",").map { it.trim() }.filter { it.isNotEmpty() })
    }
    if (points.isEmpty() || points.size > FiniteSpace.MAX_POINTS) return null
    if (points.distinct().size != points.size) return null
    val indices = mutableListOf<List<Int>>()
    for (group in groups) {
        val row = mutableListOf<Int>()
        for (name in group) {
            val index = points.indexOf(name)
            if (index < 0) return null
            row.add(index)
        }
        indices.add(row)
    }
    return FiniteSpace.ofOrNull(points, indices)
}

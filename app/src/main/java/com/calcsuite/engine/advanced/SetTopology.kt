package com.calcsuite.engine.advanced

import kotlin.math.abs
import kotlin.math.hypot

/**
 * An interval of real numbers, with each end either included or not.
 *
 * The ends are what make the difference between an open and a closed set, so
 * they are kept: `[0, 1]` and `(0, 1)` are different sets with different
 * interiors and closures.
 */
data class Interval(
    val from: Double,
    val to: Double,
    /** True when the left end is not part of the interval. */
    val openFrom: Boolean = false,
    /** True when the right end is not part of the interval. */
    val openTo: Boolean = false,
) {
    /** True when the interval is a single point. */
    val isPoint: Boolean get() = from == to && !openFrom && !openTo

    /** True when the point belongs to the interval. */
    fun contains(x: Double): Boolean {
        val lower = if (x > from) true else x == from && !openFrom
        val upper = if (x < to) true else x == to && !openTo
        return lower && upper
    }

    /** The length of the interval, which does not depend on the ends. */
    val length: Double get() = if (to - from <= 0.0) 0.0 else to - from

    /** The interval with both ends left out. */
    fun interior(): Interval = Interval(from, to, openFrom = true, openTo = true)

    /** The interval with both ends included. */
    fun closure(): Interval = Interval(from, to, openFrom = false, openTo = false)

    /** The interval written out. */
    fun render(): String {
        if (from == to) return if (openFrom || openTo) "∅" else "{${formatReal(from)}}"
        val left = if (openFrom) "(" else "["
        val right = if (openTo) ")" else "]"
        return "$left${formatReal(from)}, ${formatReal(to)}$right"
    }

    companion object {
        /** A closed interval. */
        fun closed(from: Double, to: Double) = Interval(from, to, false, false)
    }
}

/**
 * A set of real numbers, held as a finite union of intervals.
 *
 * The intervals are kept sorted and disjoint, so the set has one
 * representation, and each end remembers whether it is included.
 */
data class RealSet(val intervals: List<Interval>) {

    /** The empty set. */
    val isEmpty: Boolean get() = intervals.isEmpty()

    /** The total length of the set, when it is finite. */
    val measure: Double
        get() = intervals.sumOf {
            if (it.from.isInfinite() || it.to.isInfinite()) Double.POSITIVE_INFINITY
            else it.length
        }

    /** True when the set is bounded. */
    val isBounded: Boolean
        get() = intervals.all { !it.from.isInfinite() && !it.to.isInfinite() }

    /**
     * The interior: the points of the set that have a whole neighbourhood
     * inside it.
     */
    fun interior(): RealSet = RealSet(
        intervals.map { it.interior() }.filter { !it.isEmptyInterval() },
    )

    /**
     * The closure: the set together with all its limit points.
     */
    fun closure(): RealSet = fromIntervals(intervals.map { it.closure() })

    /**
     * The boundary: the parts of the closure that are not in the interior.
     */
    fun boundary(): RealSet {
        val points = mutableListOf<Interval>()
        for (interval in intervals) {
            if (interval.isPoint) {
                if (interval.from.isFinite()) points.add(interval)
                continue
            }
            // Both finite ends of an interval are limit points of it, whether
            // they are included or not, so both are in the boundary. An
            // infinite end is not a point of the real line.
            if (interval.from.isFinite()) points.add(Interval(interval.from, interval.from))
            if (interval.to.isFinite()) points.add(Interval(interval.to, interval.to))
        }
        return RealSet.fromIntervals(points)
    }

    /**
     * True when the set is open, that is, equal to its interior.
     *
     * Only finite ends decide: ±∞ are not points of the real line, so their
     * flags are a representation convention (10-10: the whole line is
     * clopen, but WHOLE stores both infinite ends as open).
     */
    fun isOpen(): Boolean {
        if (isEmpty) return true
        return intervals.all {
            (!it.from.isFinite() || it.openFrom) && (!it.to.isFinite() || it.openTo)
        }
    }

    /** True when the set is closed, that is, equal to its closure. */
    fun isClosed(): Boolean {
        if (isEmpty) return true
        return intervals.all {
            (!it.from.isFinite() || !it.openFrom) && (!it.to.isFinite() || !it.openTo)
        }
    }

    /**
     * True when the set is compact.
     *
     * In the real line a set is compact exactly when it is closed and
     * bounded, by the Heine–Borel theorem.
     */
    fun isCompact(): Boolean = isClosed() && isBounded

    /**
     * True when the set is connected, that is, when it cannot be split into
     * two non-empty parts that are open in the set.
     */
    fun isConnected(): Boolean {
        if (intervals.size <= 1) return true
        for (i in 0 until intervals.size - 1) {
            val left = intervals[i]
            val right = intervals[i + 1]
            // Equal ends join the set only when at least one interval contains
            // the shared point. (0,1) ∪ (1,2) is separated by the missing 1.
            if (left.to < right.from ||
                (left.to == right.from && left.openTo && right.openFrom)
            ) return false
        }
        return true
    }

    /** The isolated points: the points of the set with no other point near. */
    fun isolatedPoints(): List<Double> = intervals.filter { it.isPoint }.map { it.from }

    /**
     * The finite endpoints of the intervals, retained for callers that want a
     * list. This is not the full derived set; use [derivedSet] for limit points.
     */
    fun limitPoints(): List<Double> = intervals.flatMap { interval ->
        listOf(interval.from, interval.to).filter { it.isFinite() }
    }.distinct()

    /**
     * The derived set: every point with another point of the set arbitrarily
     * close by. For an interval this is its closure; isolated points contribute
     * nothing. Unlike [limitPoints], this can represent uncountably many points.
     */
    fun derivedSet(): RealSet = fromIntervals(
        intervals.filter { it.to > it.from }.map { it.closure() },
    )

    /** True when the point belongs to the set. */
    fun contains(x: Double): Boolean = intervals.any { it.contains(x) }

    /** The set written out. */
    fun render(): String {
        if (isEmpty) return "∅"
        return intervals.joinToString(" ∪ ") { it.render() }
    }

    companion object {
        /** The empty set. */
        val EMPTY = RealSet(emptyList())

        /** The whole line. */
        val WHOLE = RealSet(listOf(Interval(Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY, true, true)))

        /** Builds a set from closed intervals. */
        fun of(vararg intervals: DoubleArray): RealSet =
            fromIntervals(intervals.map { Interval.closed(it[0], it[1]) })

        /** Builds a set from intervals, sorting and merging them. */
        fun fromIntervals(intervals: List<Interval>): RealSet {
            if (intervals.isEmpty()) return EMPTY
            val usable = intervals.filter { it.to > it.from || it.isPoint }
            if (usable.isEmpty()) return EMPTY
            val sorted = usable.sortedBy { it.from }
            val merged = mutableListOf<Interval>()
            var current = sorted.first()
            for (next in sorted.drop(1)) {
                // Intervals that only meet at a missing point are not a single
                // interval: (0, 1) ∪ (1, 2) is not (0, 2). Every other kind of
                // contact joins them.
                val touching = next.from < current.to ||
                    (next.from == current.to && !(current.openTo && next.openFrom))
                if (touching) {
                    // The left end is still current's; a point that next also
                    // starts at is kept when either interval keeps it. The
                    // right end is the later of the two, and is excluded only
                    // when every interval reaching it excludes it.
                    val openFrom = current.openFrom && (next.from > current.from || next.openFrom)
                    val to = maxOf(current.to, next.to)
                    val openTo = (current.to < to || current.openTo) &&
                        (next.to < to || next.openTo)
                    current = Interval(current.from, to, openFrom, openTo)
                } else {
                    merged.add(current)
                    current = next
                }
            }
            merged.add(current)
            return RealSet(merged)
        }
    }
}

/** True when the interval has no points at all. */
private fun Interval.isEmptyInterval(): Boolean = from == to && (openFrom || openTo)

/**
 * Reads an interval from text.
 *
 * The notation is the usual one: `[0, 1]`, `(0, 1)`, `[0, 1)` and so on. A
 * pair of bounds with no brackets, such as `0, 1`, is read as a closed
 * interval.
 */
fun parseInterval(text: String): Interval? {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return null
    val first = trimmed[0]
    val last = trimmed[trimmed.length - 1]
    val hasBrackets = (first == '[' || first == '(') &&
        (last == ']' || last == ')')
    val inner = if (hasBrackets) {
        trimmed.substring(1, trimmed.length - 1)
    } else {
        trimmed
    }
    val bounds = inner.split(",").map { it.trim().toDoubleOrNull() ?: return null }
    if (bounds.size != 2 || bounds[0] > bounds[1]) return null
    if (bounds.any { !it.isFinite() }) return null
    return Interval(
        from = bounds[0],
        to = bounds[1],
        openFrom = hasBrackets && first == '(',
        openTo = hasBrackets && last == ')',
    )
}

/**
 * A finite topological space.
 *
 * A finite space is described by giving, for each point, the smallest open
 * set that contains it. A set is open exactly when it is a union of those
 * smallest neighbourhoods, and that is how the tool checks openness.
 */
data class FiniteSpace(
    /** The points of the space, by name. */
    val points: List<String>,
    /** The smallest open neighbourhood of each point, as indices into [points]. */
    val neighbourhoods: List<List<Int>>,
) {
    companion object {
        /**
         * The largest finite space the tool will enumerate.
         *
         * Enumerating the topology visits one mask per subset, so the work
         * doubles with every added point. Twelve points mean at most 4096
         * masks, which is quick; 31 points made the old `1 shl size` overflow
         * and silently gave a wrong answer.
         */
        const val MAX_POINTS = 12

        /**
         * Builds a space, or null when it is too large or its neighbourhoods
         * do not describe exactly the given points.
         *
         * Callers that read user text should use this rather than the
         * constructor, so an over-large space is rejected instead of throwing.
         */
        fun ofOrNull(points: List<String>, neighbourhoods: List<List<Int>>): FiniteSpace? {
            if (points.isEmpty() || points.size > MAX_POINTS) return null
            if (points.any { it.isBlank() } || points.distinct().size != points.size) return null
            if (neighbourhoods.size != points.size) return null
            if (neighbourhoods.any { it.any { index -> index !in points.indices } }) return null
            val normalized = neighbourhoods.map { it.distinct() }
            for (i in points.indices) {
                if (i !in normalized[i]) return null
                for (j in normalized[i]) {
                    if (normalized[j].any { it !in normalized[i] }) return null
                }
            }
            return FiniteSpace(points, normalized)
        }
    }

    init {
        // The engine guard as well as the parser guard: no space may be built
        // that would make the enumeration overflow or run for a long time.
        require(points.isNotEmpty() && points.size <= MAX_POINTS) {
            "a finite space may have at most $MAX_POINTS points"
        }
        require(points.none { it.isBlank() } && points.distinct().size == points.size) {
            "the point names must be non-empty and distinct"
        }
        require(neighbourhoods.size == points.size) {
            "there must be one neighbourhood for every point"
        }
        require(neighbourhoods.all { row -> row.all { it in points.indices } }) {
            "a neighbourhood contains an unknown point"
        }
        for (i in points.indices) {
            val own = neighbourhoods[i]
            require(i in own) { "every point must belong to its own neighbourhood" }
            for (j in own) {
                require(neighbourhoods[j].all { it in own }) {
                    "a neighbourhood of a contained point must be contained in turn"
                }
            }
        }
    }

    /**
     * The open sets of the space: every union of the smallest neighbourhoods.
     *
     * Computed once and shared. The topology is immutable, and several of the
     * questions below ask about it repeatedly; rebuilding it each time would
     * repeat the whole exponential enumeration.
     */
    private val computedOpenSets: List<Set<Int>> by lazy {
        val out = mutableSetOf<Set<Int>>()
        out.add(emptySet())
        // A Long mask keeps the shift well defined even if the guard above is
        // bypassed by reflection; with at most twelve points it is exact.
        val total = 1L shl points.size
        for (mask in 1L until total) {
            val union = mutableSetOf<Int>()
            for (i in points.indices) {
                if (mask and (1L shl i) != 0L) union.addAll(neighbourhoods[i])
            }
            out.add(union)
        }
        out.toList()
    }

    /** The same family as a set, for constant-time membership tests. */
    private val openSetLookup: Set<Set<Int>> by lazy { computedOpenSets.toSet() }

    /** The open sets of the space: every union of the smallest neighbourhoods. */
    fun openSets(): List<Set<Int>> = computedOpenSets

    /** True when the subset is open. */
    fun isOpen(subset: Set<Int>): Boolean = subset in openSetLookup

    /** True when the subset is closed. */
    fun isClosed(subset: Set<Int>): Boolean = isOpen(points.indices.toSet() - subset)

    /**
     * The largest open set inside the subset: the interior.
     */
    fun interior(subset: Set<Int>): Set<Int> {
        var out = emptySet<Int>()
        for (candidate in computedOpenSets) {
            if (candidate.all { it in subset }) {
                if (candidate.size > out.size) out = candidate
            }
        }
        return out
    }

    /**
     * The smallest closed set containing the subset: the closure.
     */
    fun closure(subset: Set<Int>): Set<Int> {
        // The closure is the smallest closed set that contains the subset,
        // which is the intersection of all the closed sets that contain it.
        var out = points.indices.toSet()
        var first = true
        for (candidate in computedOpenSets) {
            val complement = points.indices.toSet() - candidate
            if (subset.all { it in complement }) {
                if (first) {
                    out = complement
                    first = false
                } else {
                    out = out intersect complement
                }
            }
        }
        return if (first) subset else out
    }

    /** The boundary: the closure minus the interior. */
    fun boundary(subset: Set<Int>): Set<Int> = closure(subset) - interior(subset)

    /**
     * True when the space is connected, that is, when it has no split into
     * two non-empty open parts.
     */
    fun isConnected(): Boolean {
        for (candidate in openSetLookup) {
            if (candidate.isEmpty() || candidate.size == points.size) continue
            if ((points.indices.toSet() - candidate) in openSetLookup) return false
        }
        return true
    }
}

/**
 * A region of the plane, used for the two-dimensional examples.
 */
data class PlaneRegion(
    val kind: Kind,
    val a: Double = 0.0,
    val b: Double = 0.0,
    val centreX: Double = 0.0,
    val centreY: Double = 0.0,
    val radius: Double = 1.0,
    /** Whether the edge belongs to this region. Defaults match the rendered shape. */
    val includeBoundary: Boolean = kind != Kind.DISC,
    /** True for an edge-only result such as a circle or square boundary. */
    val boundaryOnly: Boolean = false,
    /** True for the empty region returned by the interior of an edge. */
    val isEmptyRegion: Boolean = false,
) {
    /** The shapes the tool knows. */
    enum class Kind(val label: String) {
        RECTANGLE("Rectangle"),
        DISC("Disc"),
        HALF_PLANE("Half plane"),
        WHOLE_PLANE("The whole plane"),
    }

    /**
     * Whether this spec is the empty set although isEmptyRegion is false:
     * a disc or square with a negative radius contains no points, and a
     * radius-0 disc or square with its edge off is empty too (10-11). A
     * radius-0 closed disc or square is the centre point, not empty.
     */
    private val isDegenerateEmpty: Boolean
        get() = (kind == Kind.DISC || kind == Kind.RECTANGLE) &&
            (radius < 0.0 || (radius == 0.0 && !includeBoundary && !boundaryOnly))

    /** The interior: the shape with its edge taken off. */
    fun interior(): PlaneRegion = when {
        isEmptyRegion || isDegenerateEmpty -> this
        boundaryOnly -> copy(isEmptyRegion = true, boundaryOnly = false, includeBoundary = false)
        kind == Kind.WHOLE_PLANE -> this
        else -> copy(includeBoundary = false, boundaryOnly = false)
    }

    /** The closure: the shape with its edge included. */
    fun closure(): PlaneRegion = when {
        isEmptyRegion || isDegenerateEmpty -> this
        kind == Kind.WHOLE_PLANE -> this
        else -> copy(includeBoundary = true)
    }

    /** The boundary: the edge of the shape, not a filled copy of it. */
    fun boundary(): PlaneRegion = when {
        isEmptyRegion || isDegenerateEmpty || kind == Kind.WHOLE_PLANE ->
            copy(isEmptyRegion = true, boundaryOnly = false, includeBoundary = false)
        else -> copy(includeBoundary = true, boundaryOnly = true)
    }

    /** True when the region is open. */
    fun isOpen(): Boolean = when {
        isEmptyRegion || isDegenerateEmpty || kind == Kind.WHOLE_PLANE -> true
        boundaryOnly -> false
        else -> !includeBoundary
    }

    /** True when the region is closed. */
    fun isClosed(): Boolean = when {
        isEmptyRegion || isDegenerateEmpty || kind == Kind.WHOLE_PLANE -> true
        boundaryOnly -> true
        else -> includeBoundary
    }

    /** True when the region is connected. */
    fun isConnected(): Boolean = true

    /** The area of the region. */
    val area: Double
        get() = when {
            isEmptyRegion || isDegenerateEmpty || boundaryOnly -> 0.0
            kind == Kind.RECTANGLE -> 4 * radius * radius
            kind == Kind.DISC -> Math.PI * radius * radius
            else -> Double.POSITIVE_INFINITY
        }

    /** The region written out. */
    fun render(): String = when {
        isEmptyRegion || isDegenerateEmpty -> "∅"
        boundaryOnly -> when (kind) {
            Kind.RECTANGLE -> "the boundary of the square " +
                "[${formatReal(centreX - radius)}, ${formatReal(centreX + radius)}] × " +
                "[${formatReal(centreY - radius)}, ${formatReal(centreY + radius)}]"
            Kind.DISC -> "the circle of radius ${formatReal(radius)} about " +
                "(${formatReal(centreX)}, ${formatReal(centreY)})"
            Kind.HALF_PLANE -> "the line x = 0"
            Kind.WHOLE_PLANE -> "∅"
        }
        else -> when (kind) {
            Kind.RECTANGLE -> {
                val left = if (includeBoundary) "[" else "("
                val right = if (includeBoundary) "]" else ")"
                "the square $left${formatReal(centreX - radius)}, ${formatReal(centreX + radius)}$right × " +
                    "$left${formatReal(centreY - radius)}, ${formatReal(centreY + radius)}$right"
            }
            Kind.DISC -> (if (includeBoundary) "the closed disc of radius " else "the disc of radius ") +
                "${formatReal(radius)} about (${formatReal(centreX)}, ${formatReal(centreY)})"
            Kind.HALF_PLANE -> "the half plane " + if (a >= 0.0) {
                if (includeBoundary) "x ≥ 0" else "x > 0"
            } else {
                if (includeBoundary) "x ≤ 0" else "x < 0"
            }
            Kind.WHOLE_PLANE -> "the whole plane"
        }
    }
}

/**
 * The homeomorphisms between the spaces the tool offers.
 */
object Homeomorphism {

    /** One named homeomorphism between two spaces. */
    data class Example(
        val name: String,
        val from: String,
        val to: String,
        val formula: String,
        /**
         * The one-dimensional map itself, for checking, or null for the
         * two-dimensional example, whose map is [mapPoint] instead. A
         * one-dimensional lambda cannot represent a map of the plane, so
         * null is stated rather than an identity placeholder (10-9).
         */
        val map: ((Double) -> Double)?,
        /** The one-dimensional inverse map, or null with [map]. */
        val inverse: ((Double) -> Double)?,
        /** What the example shows. */
        val note: String,
        /** The two-dimensional map, or null for the one-dimensional examples. */
        val mapPoint: ((Double, Double) -> Pair<Double, Double>)? = null,
        /** The inverse of [mapPoint], or null with it. */
        val inversePoint: ((Double, Double) -> Pair<Double, Double>)? = null,
    )

    /** The examples on offer. */
    fun examples(): List<Example> = listOf(
        Example(
            name = "The real line and the open interval",
            from = "ℝ",
            to = "(0, 1)",
            formula = "x ↦ 1 ÷ (1 + e^(−x))",
            map = { x -> 1.0 / (1.0 + Math.exp(-x)) },
            inverse = { u -> Math.log(u / (1.0 - u)) },
            note = "The two spaces look different, but the map is continuous with a " +
                "continuous inverse, so they are the same space up to shape.",
        ),
        Example(
            name = "The real line and the open interval, by another formula",
            from = "ℝ",
            to = "(0, 1)",
            formula = "x ↦ ½ + x ÷ (2·(1 + |x|))",
            // The map sends the whole line into the open interval: it tends to
            // 0 as x goes to minus infinity and to 1 as x goes to plus
            // infinity.
            map = { x -> 0.5 + x / (2 * (1 + abs(x))) },
            // The inverse is different on the two halves of the interval.
            inverse = { u ->
                if (u >= 0.5) (u - 0.5) / (1 - u) else (u - 0.5) / u
            },
            note = "There are many such maps. What matters is that they can be " +
                "undone continuously, not what the formula looks like.",
        ),
        Example(
            // The filled disc and the filled square: both are two-dimensional,
            // unlike a circle (one-dimensional) and a filled square. The
            // previous version multiplied by max(|x|, |y|) instead of
            // dividing, which sent the circle point (√2/2, √2/2) to the
            // interior point (0.5, 0.5), not onto the square boundary, and
            // its stated target conflated the circle, the square boundary
            // and the filled shapes (10-9).
            name = "A disc and a square",
            from = "the filled unit disc",
            to = "the filled square [−1, 1]²",
            formula = "(x, y) ↦ (x·r ÷ max(|x|, |y|), y·r ÷ max(|x|, |y|)), " +
                "where r = |(x, y)|; (0, 0) ↦ (0, 0)",
            map = null,
            inverse = null,
            note = "A filled disc and a filled square are the same space up to " +
                "shape: along each ray from the centre, one can be stretched " +
                "continuously onto the other and back.",
            // Radial map disc -> square: keep the direction, and rescale the
            // radius so a point at distance r from the centre lands at the
            // point of the square boundary in the same direction scaled by
            // the same fraction r of the way out.
            mapPoint = { x, y ->
                val r = hypot(x, y)
                if (r == 0.0) {
                    0.0 to 0.0
                } else {
                    val m = maxOf(abs(x), abs(y))
                    (x * r / m) to (y * r / m)
                }
            },
            inversePoint = { x, y ->
                val r = hypot(x, y)
                if (r == 0.0) {
                    0.0 to 0.0
                } else {
                    val m = maxOf(abs(x), abs(y))
                    val factor = m / r
                    (x * factor) to (y * factor)
                }
            },
        ),
    )
}

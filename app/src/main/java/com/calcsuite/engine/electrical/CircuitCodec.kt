package com.calcsuite.engine.electrical

import java.math.BigDecimal

/**
 * How a circuit is written down so that it can be saved and read back.
 *
 * Version 2 stores degree rotation, capacitance/inductance, and optional wire
 * routes. Version 1 remains readable and migrates quarter turns to degrees.
 * The format is plain text, one part per line, so that a saved circuit can be
 * kept in the history, sent anywhere as a string, and read back without
 * needing anything from the phone itself. A circuit that cannot be read back
 * is returned as null rather than as a broken circuit, so that a damaged
 * save never turns into a wrong answer.
 */
object CircuitCodec {

    /** The version of the format this writes. */
    const val VERSION = 2

    /** The largest circuit this format will read, matching the solver's limit. */
    const val MAX_COMPONENTS = DcSolver.MAX_COMPONENTS

    /** The largest number of wires this format will read. */
    const val MAX_WIRES = 800

    /** The largest number of points persisted for one wire. */
    const val MAX_POINTS_PER_WIRE = WireRouting.MAX_POINTS_PER_WIRE

    /** The largest number of route points persisted across a circuit. */
    const val MAX_TOTAL_ROUTE_POINTS = WireRouting.MAX_TOTAL_ROUTE_POINTS

    /**
     * The largest encoded text this format will read, mirroring the
     * persistence layer's 200,000-character cap without coupling the codec
     * to it (the same pattern as MAX_COMPONENTS above).
     */
    const val MAX_ENCODED_LENGTH = 200_000

    /** The largest absolute scale of a number this format will read. */
    private const val MAX_ABS_SCALE = 10_000

    /** The largest number of significant digits of a number this format will read. */
    private const val MAX_PRECISION = 10_000

    /** The longest numeric field accepted, long enough for the limits above. */
    private const val MAX_NUMBER_LENGTH = 20_100

    private const val FIELD = '|'
    private const val ESCAPE = '\\'

    /** The circuit, written as version 2 text. */
    fun encode(circuit: Circuit): String {
        val lines = mutableListOf("v$VERSION")
        for (component in circuit.components) {
            lines.add(
                listOf(
                    "c",
                    component.id,
                    component.kind.name,
                    component.label,
                    component.x.toString(),
                    component.y.toString(),
                    component.rotationDegrees.toString(),
                    component.resistance?.forStorage().orEmpty(),
                    component.voltage?.forStorage().orEmpty(),
                    component.current?.forStorage().orEmpty(),
                    component.switchClosed.toString(),
                    component.powerRating?.forStorage().orEmpty(),
                    component.capacitance?.forStorage().orEmpty(),
                    component.inductance?.forStorage().orEmpty(),
                ).joinToString(FIELD.toString()) { escape(it) },
            )
        }
        for (wire in circuit.wires) {
            lines.add(
                listOf(
                    "w",
                    wire.id,
                    wire.from.componentId,
                    wire.from.index.toString(),
                    wire.to.componentId,
                    wire.to.index.toString(),
                    wire.route.forStorage(),
                ).joinToString(FIELD.toString()) { escape(it) },
            )
        }
        return lines.joinToString("\n")
    }

    /** The circuit, read back from version 1 or version 2 text. */
    fun decode(text: String): Circuit? {
        if (text.length > MAX_ENCODED_LENGTH) return null
        if (text.isBlank()) return null
        val lines = text.lines().filter { it.isNotBlank() }
        if (lines.isEmpty()) return null
        val version = versionOf(lines.first()) ?: return null
        if (version != 1 && version != VERSION) return null

        val components = mutableListOf<CircuitComponent>()
        val wires = mutableListOf<CircuitWire>()
        // One shared id space for parts and wires, as CircuitIntegrity
        // enforces: a duplicated or blank id in a hand-damaged save is
        // refused whole rather than restored into a merged editor state.
        val ids = HashSet<String>()
        var totalRoutePoints = 0
        for (line in lines.drop(1)) {
            val parts = split(line)
            when (parts.firstOrNull()) {
                "c" -> {
                    if (components.size >= MAX_COMPONENTS) return null
                    val requiredFields = if (version == 1) 12 else 14
                    if (parts.size < requiredFields || (version == VERSION && parts.size != requiredFields)) {
                        return null
                    }
                    val kind = ComponentKind.entries.firstOrNull { it.name == parts[2] }
                        ?: return null
                    // A blank field is a part that has not been valued yet
                    // and is read back as null. A non-blank field that is not
                    // a sane number is a damaged save: refuse it all rather
                    // than quietly turning the value into null.
                    val resistance = parts[7].decodeNumberField()
                    val voltage = parts[8].decodeNumberField()
                    val current = parts[9].decodeNumberField()
                    val rating = parts[11].decodeNumberField()
                    val capacitance = if (version == 1) {
                        NumberField(null, true)
                    } else {
                        parts[12].decodeNumberField()
                    }
                    val inductance = if (version == 1) {
                        NumberField(null, true)
                    } else {
                        parts[13].decodeNumberField()
                    }
                    if (!resistance.valid || !voltage.valid || !current.valid || !rating.valid ||
                        !capacitance.valid || !inductance.valid
                    ) {
                        return null
                    }
                    val x = parts[4].decodeFiniteDoubleOrNull() ?: return null
                    val y = parts[5].decodeFiniteDoubleOrNull() ?: return null
                    val rotationDegrees = if (version == 1) {
                        // Preserve the v1 reader's historical fallback for a
                        // missing/legacy malformed quarter-turn field. Counts
                        // outside one turn (e.g. 4) normalize into [0, 360)
                        // instead of migrating to a rotation the integrity
                        // check then rejects.
                        val quarterTurns = parts[6].toIntOrNull() ?: 0
                        (((quarterTurns % 4) + 4) % 4).toDouble() * 90.0
                    } else {
                        parts[6].decodeFiniteDoubleOrNull() ?: return null
                    }
                    if (rotationDegrees < 0.0 || rotationDegrees >= 360.0) return null
                    val switchClosed = if (version == 1) {
                        // Preserve the v1 reader's historical fallback for an
                        // absent/legacy malformed switch-state field.
                        parts[10].toBooleanStrictOrNull() ?: true
                    } else {
                        parts[10].toBooleanStrictOrNull() ?: return null
                    }
                    if (parts[1].isBlank() || !ids.add(parts[1])) return null
                    components.add(
                        CircuitComponent(
                            id = parts[1],
                            kind = kind,
                            label = parts[3],
                            x = x,
                            y = y,
                            rotationDegrees = rotationDegrees,
                            resistance = resistance.value,
                            voltage = voltage.value,
                            current = current.value,
                            switchClosed = switchClosed,
                            powerRating = rating.value,
                            capacitance = capacitance.value,
                            inductance = inductance.value,
                        ),
                    )
                }
                "w" -> {
                    if (wires.size >= MAX_WIRES) return null
                    val requiredFields = if (version == 1) 6 else 7
                    if (parts.size < requiredFields || (version == VERSION && parts.size != requiredFields)) {
                        return null
                    }
                    val from = parts[3].toIntOrNull() ?: return null
                    val to = parts[5].toIntOrNull() ?: return null
                    val route = if (version == 1) {
                        RouteField(null, true)
                    } else {
                        parts[6].decodeRouteField()
                    }
                    if (!route.valid) return null
                    totalRoutePoints += route.value?.points?.size ?: 0
                    if (totalRoutePoints > MAX_TOTAL_ROUTE_POINTS) return null
                    if (parts[1].isBlank() || !ids.add(parts[1])) return null
                    wires.add(
                        CircuitWire(
                            id = parts[1],
                            from = TerminalRef(parts[2], from),
                            to = TerminalRef(parts[4], to),
                            route = route.value,
                        ),
                    )
                }
                else -> return null
            }
        }
        // Every wire endpoint must name a parsed component and one of its
        // terminals; a dangling reference or an out-of-range terminal index
        // is a damaged save, refused whole (the solver would reject it too,
        // but the canvas layer must never see it first).
        val byId = components.associateBy { it.id }
        for (wire in wires) {
            val fromComponent = byId[wire.from.componentId] ?: return null
            val toComponent = byId[wire.to.componentId] ?: return null
            if (wire.from.index !in 0 until fromComponent.terminalCount) return null
            if (wire.to.index !in 0 until toComponent.terminalCount) return null
        }
        return Circuit(components = components, wires = wires)
    }

    /** True when the text declares the legacy version, whether or not its body is valid. */
    fun needsMigration(text: String): Boolean {
        val first = text.lines().firstOrNull { it.isNotBlank() } ?: return false
        return versionOf(first) == 1
    }

    /** Valid v1 text encoded as v2; null for v2, unknown versions, or invalid v1 text. */
    fun migrateToCurrent(text: String): String? {
        if (!needsMigration(text)) return null
        val circuit = decode(text) ?: return null
        return encode(circuit)
    }

    /** A short description of a circuit, for the history. */
    fun summary(circuit: Circuit): String {
        val resistors = circuit.of(ComponentKind.RESISTOR).size
        val sources = circuit.of(ComponentKind.VOLTAGE_SOURCE).size +
            circuit.of(ComponentKind.CURRENT_SOURCE).size
        val switches = circuit.of(ComponentKind.SWITCH).size
        return buildString {
            append("$resistors resistor")
            if (resistors != 1) append("s")
            append(", $sources source")
            if (sources != 1) append("s")
            if (switches > 0) {
                append(", $switches switch")
                if (switches != 1) append("es")
            }
        }
    }

    // ------------------------------------------------------------ helpers

    private fun versionOf(firstLine: String): Int? {
        val first = firstLine.trim()
        if (!first.startsWith("v")) return null
        return first.drop(1).toIntOrNull()?.takeIf { it > 0 }
    }

    /** Escapes the separator so that a label can hold anything. */
    private fun escape(text: String): String =
        text.replace(ESCAPE.toString(), "$ESCAPE$ESCAPE")
            .replace(FIELD.toString(), "$ESCAPE" + "p")
            .replace("\n", "$ESCAPE" + "n")
            .replace("\r", "$ESCAPE" + "r")

    /** Splits a line into its parts, keeping the separators that were escaped. */
    private fun split(line: String): List<String> {
        val parts = mutableListOf<String>()
        val current = StringBuilder()
        var index = 0
        while (index < line.length) {
            val character = line[index]
            when {
                character == ESCAPE && index + 1 < line.length -> {
                    val next = line[index + 1]
                    current.append(
                        when (next) {
                            'p' -> FIELD.toString()
                            'n' -> "\n"
                            'r' -> "\r"
                            ESCAPE -> ESCAPE.toString()
                            else -> next.toString()
                        },
                    )
                    index += 2
                }
                character == FIELD -> {
                    parts.add(current.toString())
                    current.setLength(0)
                    index += 1
                }
                else -> {
                    current.append(character)
                    index += 1
                }
            }
        }
        parts.add(current.toString())
        return parts
    }

    private fun WireRoute?.forStorage(): String {
        this ?: return ""
        return buildString {
            append(mode.name)
            for (point in points) {
                append(';')
                append(point.x.toString())
                append(',')
                append(point.y.toString())
            }
        }
    }

    private fun String.decodeRouteField(): RouteField {
        if (isBlank()) return RouteField(null, true)
        val parts = split(';')
        if (parts.size < 3) return RouteField(null, false)
        val mode = WireRouteMode.entries.firstOrNull { it.name == parts[0] }
            ?: return RouteField(null, false)
        if (parts.size - 1 > MAX_POINTS_PER_WIRE) return RouteField(null, false)
        val points = mutableListOf<CircuitPoint>()
        for (pointText in parts.drop(1)) {
            val coordinates = pointText.split(',')
            if (coordinates.size != 2) return RouteField(null, false)
            val x = coordinates[0].decodeFiniteDoubleOrNull() ?: return RouteField(null, false)
            val y = coordinates[1].decodeFiniteDoubleOrNull() ?: return RouteField(null, false)
            points.add(CircuitPoint(x, y))
        }
        if (points.size !in 2..MAX_POINTS_PER_WIRE) return RouteField(null, false)
        return RouteField(WireRoute(mode, points), true)
    }

    private fun String.decodeFiniteDoubleOrNull(): Double? = toDoubleOrNull()?.takeIf { it.isFinite() }

    /**
     * A number written for saving.
     *
     * Plain decimal notation keeps ordinary values readable and round-trips
     * them exactly. A value with an extreme scale would take an enormous
     * amount of memory to write out in full, so those values are written in
     * scientific notation instead. The reader rejects them in any case.
     */
    private fun BigDecimal.forStorage(): String =
        if (scale() in -MAX_ABS_SCALE..MAX_ABS_SCALE &&
            precision() <= MAX_PRECISION &&
            toDouble().isFinite()
        ) {
            toPlainString()
        } else {
            toString()
        }

    /**
     * One numeric field of a saved part.
     *
     * A blank field is legitimate: a part can be put on the canvas before it
     * has a value, and the writer stores that as an empty field. Bad text or
     * an out-of-range number is not legitimate and has to fail the whole
     * save, so it is told apart from a blank field here.
     */
    private data class NumberField(val value: BigDecimal?, val valid: Boolean)

    /** Reads one numeric field, never downgrading a hostile value to null. */
    private fun String.decodeNumberField(): NumberField {
        if (isBlank()) return NumberField(null, true)
        if (length > MAX_NUMBER_LENGTH) return NumberField(null, false)
        val value = try {
            BigDecimal(this)
        } catch (_: NumberFormatException) {
            return NumberField(null, false)
        }
        // A tiny string such as 1E+1000000000 would make toPlainString try
        // to write a billion characters, so extreme scales, long numbers and
        // magnitudes the solver cannot use are all refused.
        if (value.scale() !in -MAX_ABS_SCALE..MAX_ABS_SCALE) return NumberField(null, false)
        if (value.precision() > MAX_PRECISION) return NumberField(null, false)
        if (!value.toDouble().isFinite()) return NumberField(null, false)
        return NumberField(value, true)
    }

    private data class RouteField(val value: WireRoute?, val valid: Boolean)
}

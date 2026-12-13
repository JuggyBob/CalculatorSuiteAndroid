package com.calcsuite.data

/**
 * Where the answer of an AI tool can be opened.
 *
 * @param toolId the id of the tool in the app's registry.
 * @param values the values the tool opens with, by the name the tool's own
 *   fields use.
 */
data class ToolDestination(
    val toolId: String,
    val values: Map<String, String> = emptyMap(),
)

/**
 * The link between the tools the AI knows about and the tools the app has.
 *
 * The AI names a tool by its own identifier, and those identifiers are not
 * always the identifiers the app's registry uses: the AI names the linear
 * equation `algebra.linear`, while the app has one Equations tool that
 * covers the linear, quadratic and system modes. The mapping lives here, in
 * one place, so that no screen has to know about it and so that the
 * identifier the AI gave is always resolved to a tool that really exists.
 */
object ToolDestinations {

    /**
     * The tool of the app that answers each AI tool.
     *
     * A tool that is not in the table is one whose identifier the app and
     * the AI share, and it opens itself.
     */
    private val AI_TOOL: Map<String, String> = mapOf(
        "calculus.derivative" to "calculus.derivatives",
        "calculus.integral" to "calculus.integrals",
        "calculus.limit" to "calculus.limits",
        "calculus.summation" to "calculus.summations",
        "calculus.ode" to "calculus.differential_equations",
        "calculus.partial" to "calculus.multivariable",
        "algebra.linear" to "algebra.equations",
        "algebra.quadratic" to "algebra.equations",
        "algebra.system" to "algebra.equations",
        "algebra.inequality" to "algebra.inequalities",
        "algebra.gcf" to "algebra.gcf_lcm",
        "algebra.lcm" to "algebra.gcf_lcm",
        "algebra.prime" to "algebra.primes",
        "algebra.combinatorics" to "algebra.combinations",
        "advanced.linear_algebra" to "advanced.functional",
        "advanced.complex" to "calculus.complex",
        "advanced.fourier" to "calculus.fourier",
        "advanced.pde" to "calculus.pde",
    )

    /**
     * The mode of the Equations tool that each of the AI's equation tools
     * opens.
     */
    private val EQUATION_MODE: Map<String, String> = mapOf(
        "algebra.linear" to "Linear",
        "algebra.quadratic" to "Quadratic",
        "algebra.system" to "System",
    )

    /**
     * The name each argument takes in the tool it opens.
     *
     * The AI's arguments are named after the tool the AI knows; the tools of
     * the app have their own names for the same thing.
     */
    private val ARGUMENT_NAMES: Map<String, Map<String, String>> = mapOf(
        "calculus.integral" to mapOf("lowerBound" to "lowerLimit", "upperBound" to "upperLimit"),
        "calculus.limit" to mapOf("point" to "atPoint"),
        "calculus.summation" to mapOf("from" to "seriesStart", "to" to "seriesEnd"),
        "calculus.series" to mapOf("firstTerm" to "seriesStart", "lastTerm" to "seriesEnd"),
        "calculus.partial" to mapOf(
            "expression" to "functionText",
            "variable" to "variablesText",
            "order" to "orderText",
        ),
        "calculus.ode" to mapOf("initialPoint" to "from"),
        "algebra.inequality" to mapOf("inequality" to "expression"),
        "advanced.linear_algebra" to mapOf(
            "firstVector" to "first",
            "secondVector" to "second",
        ),
        "advanced.measure" to mapOf(
            "firstSet" to "first",
            "secondSet" to "second",
        ),
        "advanced.complex" to mapOf("expression" to "functionText", "point" to "pointReal"),
        "advanced.fourier" to mapOf("expression" to "functionText"),
        "calculus.roots" to mapOf("from" to "lowerLimit", "to" to "upperLimit"),
        "calculus.extrema" to mapOf("from" to "lowerLimit", "to" to "upperLimit"),
        "advanced.pde" to mapOf(
            "initial" to "initialText",
            "boundary" to "boundaryText",
            "source" to "sourceText",
            "equation" to "kindName",
        ),
    )

    /**
     * Where the answer of an AI tool can be opened.
     *
     * @param aiToolId the identifier the AI gave the tool.
     * @param arguments the arguments the AI gave, as they were prepared for
     *   the engine.
     * @return the tool to open and the values to open it with, or null when
     *   the tool is one the app does not have.
     */
    fun forAiTool(aiToolId: String, arguments: Map<String, String>): ToolDestination? {
        val toolId = AI_TOOL[aiToolId] ?: aiToolId
        // A tool that the app does not have is not offered.
        if (!ToolRegistry.byId(toolId)?.id.equals(toolId, ignoreCase = true)) return null

        val names = ARGUMENT_NAMES[aiToolId] ?: emptyMap()
        val values = mutableMapOf<String, String>()
        for ((name, value) in arguments) {
            if (value.isBlank()) continue
            values[names[name] ?: name] = value
        }
        EQUATION_MODE[aiToolId]?.let { values["mode"] = it }

        // The differential equations tool wants its initial condition as one
        // expression, and the AI gives it as two numbers. 25-F6: the left-hand
        // side is the DEPENDENT variable y, never the independent variable.
        if (aiToolId == "calculus.ode") {
            val from = arguments["initialPoint"]
            val initial = arguments["initialValue"]
            if (from != null && initial != null) {
                values["condition"] = "y($from) = $initial"
            }
        }

        // 25-F7: the GCF/LCM screen reads one input field "a, b".
        if (aiToolId == "algebra.gcf" || aiToolId == "algebra.lcm") {
            val first = arguments["first"]
            val second = arguments["second"]
            if (first != null && second != null) {
                values["input"] = "$first, $second"
                values.remove("first")
                values.remove("second")
            }
        }

        // 25-F9: the AI gives the complex point as a pair "re, im"; the
        // screen has separate real/imaginary fields.
        if (aiToolId == "advanced.complex") {
            val parts = arguments["point"]?.split(",")?.map { it.trim() }
            if (parts != null && parts.size == 2) {
                values["pointReal"] = parts[0]
                values["pointImag"] = parts[1]
            }
        }

        // 25-F10: a partial with a second variable is a mixed partial on the
        // multivariable tool, opened in its PARTIAL operation with both variables.
        if (aiToolId == "calculus.partial") {
            val vars = listOfNotNull(arguments["variable"] ?: "x", arguments["secondVariable"])
                .joinToString(", ")
            values["variablesText"] = vars
            values["operation"] = "PARTIAL"
        }

        // 25-F14: the limit screen names its sides in words ("From right");
        // the AI side argument is both/right/left. (The screen reads this
        // "side" prefill only once CalculusToolScreen initialises its side
        // state from it - spec'd in batch-F-slice25.md.)
        if (aiToolId == "calculus.limit") {
            values["side"] = when (arguments["side"]?.trim()?.lowercase()) {
                "right", "from_right", "fromright" -> "From right"
                "left", "from_left", "fromleft" -> "From left"
                else -> "Both sides"
            }
        }

        // 25-F11: the Fourier screen recomputes with its own period/harmonics
        // unless they are handed over (the executor used period = to - from, 8).
        if (aiToolId == "advanced.fourier") {
            val from = arguments["from"]?.toDoubleOrNull()
            val to = arguments["to"]?.toDoubleOrNull()
            if (from != null && to != null && to > from) {
                values["period"] = (to - from).toString()
            }
            values["harmonics"] = "8"
        }

        // 25-F12: carry the operation's section and vector fields into the
        // functional-analysis tool instead of dropping them on the Norms tab.
        if (aiToolId == "advanced.linear_algebra") {
            val op = arguments["operation"]?.lowercase()
            when (op) {
                "projection" -> {
                    values["section"] = "Projections and least squares"
                    arguments["firstVector"]?.let { values["target"] = it }
                    val basis = arguments["vectors"] ?: arguments["secondVector"]
                    basis?.let { values["basis"] = it }
                }
                "gram_schmidt" -> {
                    values["section"] = "Projections and least squares"
                    val basis = arguments["vectors"]
                        ?: listOfNotNull(arguments["firstVector"], arguments["secondVector"])
                            .joinToString("; ")
                    if (basis.isNotBlank()) values["basis"] = basis
                }
                "least_squares" -> {
                    values["section"] = "Projections and least squares"
                    arguments["points"]?.let { pts ->
                        values["data"] = pts
                        val ys = pts.split(";").mapNotNull { it.split(",").getOrNull(1)?.trim() }
                        if (ys.isNotEmpty()) values["right"] = ys.joinToString(", ")
                    }
                }
            }
        }

        return ToolDestination(toolId, values)
    }

    /**
     * True when the app has a tool with that identifier.
     */
    fun exists(toolId: String): Boolean = ToolRegistry.byId(toolId) != null
}

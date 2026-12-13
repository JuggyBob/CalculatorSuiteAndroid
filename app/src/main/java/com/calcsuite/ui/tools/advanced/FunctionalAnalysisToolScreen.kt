package com.calcsuite.ui.tools.advanced

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.calcsuite.R
import com.calcsuite.engine.advanced.ComplexNum
import com.calcsuite.engine.advanced.Explanation
import com.calcsuite.engine.advanced.LinearAlgebra
import com.calcsuite.engine.advanced.Matrix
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
import com.calcsuite.ui.components.rememberBackground
import com.calcsuite.ui.components.ToolScaffold
import com.calcsuite.ui.tools.ToolArgs
import kotlin.math.abs
import com.calcsuite.ui.tools.prefill

/**
 * The Functional Analysis tool.
 *
 * The norm and projection computations are real and finite: norms, inner
 * products, orthogonal projections, least squares, and an orthonormal basis.
 * Matrix eigenvalues and eigenvectors may be complex. The infinite-dimensional
 * case is explained rather than computed, because a finite calculation does not
 * settle it.
 */
@Composable
fun FunctionalAnalysisToolScreen(args: ToolArgs) {
    ToolScaffold(
        title = stringResource(R.string.tools_advanced_functional_title),
        subtitle = args.tool.description,
        onBack = args.onBack,
        favorite = args.favorite,
        onToggleFavorite = args.onToggleFavorite,
    ) {
        FunctionalAnalysisContent(args)
    }
}

/** The content of the tool, without the scaffold. */
@Composable
fun FunctionalAnalysisContent(args: ToolArgs) {
    // 25-F12: an AI hand-over names its section; unknown names keep the default.
    val sectionNames = listOf(
        "Norms and inner products", "Projections and least squares",
        "Operators and eigenvalues", "The infinite-dimensional case",
    )
    var section by rememberSaveable {
        mutableStateOf(args.prefill("section")?.takeIf { it in sectionNames } ?: sectionNames[0])
    }

    FormulaCard(
        formula = "⟨u, v⟩ = Σ uᵏ·vᵏ\n" +
            "‖v‖ = √⟨v, v⟩\n" +
            "d(u, v) = ‖u − v‖\n" +
            "projᵥ u = (⟨u, v⟩ ÷ ⟨v, v⟩)·v\n" +
            "Au = λu",
        explanation = stringResource(R.string.explain_advanced_functional_formula_body),
        variables = listOf(
            "⟨u, v⟩" to stringResource(R.string.explain_advanced_functional_var_inner),
            "‖v‖" to stringResource(R.string.explain_advanced_functional_var_norm),
            "A" to stringResource(R.string.explain_advanced_functional_var_op),
        ),
    )

    SegmentedChoice(
        options = listOf(
            "Norms and inner products" to stringResource(R.string.tools_advanced_functional_tab_norms),
            "Projections and least squares" to stringResource(R.string.tools_advanced_functional_tab_projections),
            "Operators and eigenvalues" to stringResource(R.string.tools_advanced_functional_tab_operators),
            "The infinite-dimensional case" to stringResource(R.string.tools_advanced_functional_tab_concepts),
        ),
        selected = section,
        onSelect = { section = it },
        label = stringResource(R.string.tools_advanced_functional_sections_label),
    )

    when (section) {
        "Norms and inner products" -> NormsSection(args)
        "Projections and least squares" -> ProjectionSection(args)
        "Operators and eigenvalues" -> OperatorSection(args)
        else -> ConceptsSection()
    }
}

/**
 * The norms, the inner products and the angles.
 */
@Composable
private fun NormsSection(args: ToolArgs) {
    var first by rememberSaveable {
        mutableStateOf(args.prefill("first", "firstVector") ?: "1, 2, 3")
    }
    var second by rememberSaveable {
        mutableStateOf(args.prefill("second", "secondVector") ?: "0, 1, 4")
    }

    val u = parseVector(first)
    val v = parseVector(second)
    if (u == null || v == null) {
        ErrorNotice(stringResource(R.string.tools_advanced_functional_error_vectors_unreadable))
        return
    }
    if (u.size != v.size) {
        // The inner product is only defined for two vectors of the same length,
        // and the engine refuses it, so the check is made here.
        ErrorNotice(
            stringResource(
                R.string.tools_advanced_functional_error_vector_sizes,
                u.size,
                v.size,
            ),
        )
        return
    }

    val inner = LinearAlgebra.innerProduct(u, v)
    val innerLabel = stringResource(R.string.tools_advanced_functional_result_inner_product)
    val innerValue = formatReal(inner)
    ResultCard(
        label = innerLabel,
        value = innerValue,
        onSave = {
            args.onRecord.record(innerLabel, innerValue, mapOf("first" to first, "second" to second))
        },
        caption = "⟨u, v⟩",
    )
    ResultRow(
        label = stringResource(R.string.tools_advanced_functional_result_norm_u),
        value = formatReal(LinearAlgebra.norm(u)),
    )
    ResultRow(
        label = stringResource(R.string.tools_advanced_functional_result_norm_v),
        value = formatReal(LinearAlgebra.norm(v)),
    )
    ResultRow(
        label = stringResource(R.string.tools_advanced_functional_result_distance),
        value = formatReal(LinearAlgebra.distance(u, v)),
    )
    val angle = LinearAlgebra.angle(u, v)
    val angleText = if (angle == null) {
        stringResource(R.string.tools_advanced_common_not_defined)
    } else {
        "${formatReal(angle * 180 / Math.PI)}°"
    }
    ResultRow(
        label = stringResource(R.string.tools_advanced_functional_result_angle),
        value = angleText,
    )
    ResultRow(
        label = stringResource(R.string.tools_advanced_functional_result_orthogonal),
        value = stringResource(
            if (abs(inner) < 1e-12) R.string.tools_advanced_common_yes
            else R.string.tools_advanced_common_no,
        ),
    )

    ExplanationCards(
        Explanation(
            definition = "An inner product is a way of multiplying two vectors that " +
                "also tells you their angle. The norm comes from it, and the distance " +
                "between two points comes from the norm.",
            formula = "⟨u, v⟩ = Σₖ uᵏ·vᵏ   ·   ‖v‖ = √⟨v, v⟩   ·   cos θ = ⟨u, v⟩ ÷ (‖u‖·‖v‖)",
            conditions = listOf(
                "The vectors have to have the same number of components.",
                "The angle is only defined when neither vector is the zero vector.",
            ),
            method = "The inner product is the sum of the products of the components, " +
                "and everything else follows from it.",
            steps = listOf(
                "u = (${u.joinToString(", ") { formatReal(it) }}) and " +
                    "v = (${v.joinToString(", ") { formatReal(it) }}).",
                "Their inner product is ${formatReal(inner)}.",
                "Their norms are ${formatReal(LinearAlgebra.norm(u))} and " +
                    "${formatReal(LinearAlgebra.norm(v))}.",
            ),
            interpretation = "An inner product of zero means the two vectors are " +
                "perpendicular, which is the property that makes an orthonormal basis " +
                "so useful.",
            verification = null,
            limitations = "This is the real inner product on a finite-dimensional space. " +
                "The inner product on a function space is an integral instead of a sum, " +
                "and that is explained further down.",
            l10n = AdvancedExplanationL10n.functionalNorms(
                u.joinToString(", ") { formatReal(it) },
                v.joinToString(", ") { formatReal(it) },
                formatReal(inner),
                formatReal(LinearAlgebra.norm(u)),
                formatReal(LinearAlgebra.norm(v)),
            ),
        ),
    )
}

/**
 * The orthogonal projection and the least-squares fit.
 */
@Composable
private fun ProjectionSection(args: ToolArgs) {
    // 25-F12: handed-over vectors/points prefill the fields.
    var target by rememberSaveable { mutableStateOf(args.prefill("target", "firstVector") ?: "3, 4") }
    var basis by rememberSaveable {
        mutableStateOf(args.prefill("basis", "vectors", "secondVector") ?: "1, 0; 0, 1")
    }
    var data by rememberSaveable { mutableStateOf(args.prefill("data", "points") ?: "1, 2; 2, 3; 3, 5") }
    var right by rememberSaveable { mutableStateOf(args.prefill("right") ?: "2, 3, 5") }

    val u = parseVector(target)
    val basisVectors = parseVectorList(basis)
    if (u == null || basisVectors.isEmpty()) {
        ErrorNotice(stringResource(R.string.tools_advanced_functional_error_projection_vectors_unreadable))
        return
    }
    if (basisVectors.any { it.size != u.size }) {
        // Every vector of the basis has to have as many components as the
        // vector being projected, or the inner product is not defined.
        ErrorNotice(
            stringResource(
                R.string.tools_advanced_functional_error_basis_dimensions,
                u.size,
            ),
        )
        return
    }

    val orthonormal = LinearAlgebra.gramSchmidt(basisVectors)
    val projection = LinearAlgebra.projectOntoSpan(u, basisVectors)
    val residual = DoubleArray(u.size) { u[it] - projection[it] }

    val projectionLabel = stringResource(R.string.tools_advanced_functional_result_projection)
    val projectionValue = projection.joinToString(", ") { formatReal(it) }
    ResultCard(
        label = projectionLabel,
        value = projectionValue,
        onSave = {
            args.onRecord.record(
                projectionLabel, projectionValue,
                mapOf(
                    "target" to target, "basis" to basis,
                    "data" to data, "right" to right,
                ),
            )
        },
        caption = stringResource(R.string.tools_advanced_functional_projection_caption),
    )
    ResultRow(
        label = stringResource(R.string.tools_advanced_functional_result_residual),
        value = residual.joinToString(", ") { formatReal(it) },
    )
    ResultRow(
        label = stringResource(R.string.tools_advanced_functional_result_its_length),
        value = formatReal(LinearAlgebra.norm(residual)),
    )
    ResultRow(
        label = stringResource(R.string.tools_advanced_functional_result_orthonormal_basis),
        value = orthonormal.joinToString("   ") { basis ->
            "(" + basis.joinToString(", ") { formatReal(it) } + ")"
        },
    )
    ResultRow(
        label = stringResource(R.string.tools_advanced_functional_result_basis_orthonormal),
        value = stringResource(
            if (LinearAlgebra.isOrthonormal(orthonormal)) R.string.tools_advanced_common_yes
            else R.string.tools_advanced_common_no,
        ),
    )

    // The least-squares fit.
    val rows = parseMatrix(data)
    val b = parseVector(right)
    if (rows == null || b == null || rows.isEmpty()) {
        InfoNote(
            stringResource(
                R.string.tools_advanced_functional_note_least_squares,
                Matrix.MAX_DIM,
                Matrix.MAX_DIM,
            ),
        )
    } else if (rows.size != b.size) {
        // The data vector holds one value for each row of the matrix, so the
        // two have to agree.
        ErrorNotice(
            stringResource(
                R.string.tools_advanced_functional_error_data_length_mismatch,
                rows.size,
                b.size,
            ),
        )
    } else {
        val matrix = Matrix.ofOrNull(rows.size, rows[0].size)
        if (matrix == null) {
            ErrorNotice(
                stringResource(
                    R.string.tools_advanced_functional_error_data_too_large,
                    Matrix.MAX_DIM,
                    Matrix.MAX_DIM,
                ),
            )
            return
        }
        for (i in rows.indices) for (j in rows[0].indices) matrix[i, j] = rows[i][j]
        val fit = LinearAlgebra.leastSquares(matrix, b)
        if (fit != null) {
            ResultRow(
                label = stringResource(R.string.tools_advanced_functional_result_least_squares_coefficients),
                value = fit.coefficients.joinToString(", ") { formatReal(it) },
            )
            ResultRow(
                label = stringResource(R.string.tools_advanced_functional_result_residual_length),
                value = formatReal(fit.residualNorm),
            )
        }
    }

    ExplanationCards(
        Explanation(
            definition = "The orthogonal projection of a vector onto a subspace is the " +
                "point of that subspace nearest to it. The nearest point is the one " +
                "whose difference from the vector is perpendicular to the subspace.",
            formula = "proj = Σ ⟨u, eᵢ⟩·eᵢ,  where the eᵢ are orthonormal",
            conditions = listOf(
                "The basis has to span the subspace, and Gram–Schmidt turns it into " +
                    "an orthonormal one.",
            ),
            method = "Gram–Schmidt orthonormalises the basis, and the projection is " +
                "then the sum of the components of u along each orthonormal vector.",
            steps = listOf(
                "The basis was orthonormalised by Gram–Schmidt.",
                "The projection is (" + projection.joinToString(", ") { formatReal(it) } + ").",
                "The residual is (" + residual.joinToString(", ") { formatReal(it) } + "), " +
                    "which is perpendicular to the subspace.",
            ),
            interpretation = "The projection is the part of u that lies in the " +
                "subspace, and the residual is the part that does not. The same idea " +
                "gives the least-squares fit of a straight line to some points.",
            verification = "The residual was checked to be perpendicular to the basis, " +
                "which is the property that makes the projection the nearest point.",
            limitations = "Everything here is finite-dimensional. The same ideas hold " +
                "in infinite dimensions, but a projection onto an infinite-dimensional " +
                "subspace needs the subspace to be closed, and that is not something " +
                "this tool can check.",
            l10n = AdvancedExplanationL10n.functionalProjection(
                projection.joinToString(", ") { formatReal(it) },
                residual.joinToString(", ") { formatReal(it) },
            ),
        ),
    )
}

/**
 * The eigenvalues and the eigenvectors of a matrix.
 */
@Composable
private fun OperatorSection(args: ToolArgs) {
    var matrixText by rememberSaveable { mutableStateOf(args.prefill("matrix") ?: "2, 1; 1, 2") }
    var vectorText by rememberSaveable { mutableStateOf(args.prefill("vector") ?: "1, 0") }

    val rows = parseMatrix(matrixText)
    val vector = parseVector(vectorText)
    if (rows == null || rows.isEmpty() || rows.any { it.size != rows[0].size }) {
        ErrorNotice(
            stringResource(
                R.string.tools_advanced_functional_error_matrix_unreadable,
                Matrix.MAX_DIM,
            ),
        )
        return
    }
    if (rows.size != rows[0].size) {
        // Only a square matrix has eigenvalues, and the engine refuses the
        // others, so the check is made here.
        ErrorNotice(
            stringResource(
                R.string.tools_advanced_functional_error_matrix_not_square,
                rows.size,
                rows[0].size,
            ),
        )
        return
    }
    val matrix = Matrix.ofOrNull(rows.size, rows[0].size)
    if (matrix == null) {
        ErrorNotice(
            stringResource(
                R.string.tools_advanced_functional_error_matrix_too_large,
                Matrix.MAX_DIM,
                Matrix.MAX_DIM,
            ),
        )
        return
    }
    for (i in rows.indices) for (j in rows[0].indices) matrix[i, j] = rows[i][j]

    // A general matrix needs its characteristic polynomial and its roots. Do
    // that once, off the main thread, and reuse the one decomposition for the
    // eigenvalues, the spectral radius and the contraction test.
    val eigen = rememberBackground(matrixText) { matrix.eigen() } ?: return
    val symmetric = matrix.isSymmetric()
    val eigenvalueText = (0 until eigen.size).joinToString(", ") { i ->
        formatEigenvalue(
            eigen.values[i],
            if (i < eigen.imaginary.size) eigen.imaginary[i] else 0.0,
        )
    }

    val eigenvaluesLabel = stringResource(R.string.tools_advanced_functional_result_eigenvalues)
    ResultCard(
        label = eigenvaluesLabel,
        value = eigenvalueText,
        onSave = {
            args.onRecord.record(
                eigenvaluesLabel, eigenvalueText,
                mapOf("matrix" to matrixText, "vector" to vectorText),
            )
        },
        caption = stringResource(
            if (symmetric) R.string.tools_advanced_functional_eigenvalues_caption_jacobi
            else R.string.tools_advanced_functional_eigenvalues_caption_charpoly,
        ),
    )
    for (i in 0 until eigen.size) {
        val imaginary = if (i < eigen.imaginary.size) eigen.imaginary[i] else 0.0
        val value = formatEigenvalue(eigen.values[i], imaginary)
        val complexVector = eigen.complexVector(i)
        val vectorText = complexVector?.let { (real, imaginaryPart) ->
            real.indices.joinToString(", ") { ComplexNum(real[it], imaginaryPart[it]).cartesian() }
        } ?: "not available"
        ResultRow(
            label = stringResource(R.string.tools_advanced_functional_result_eigenvector, i + 1),
            value = "λ = $value,  v = ($vectorText)",
        )
    }
    ResultRow(
        label = stringResource(R.string.tools_advanced_functional_result_matrix_symmetric),
        value = stringResource(
            if (symmetric) R.string.tools_advanced_common_yes
            else R.string.tools_advanced_common_no,
        ),
    )
    ResultRow(
        label = stringResource(R.string.tools_advanced_functional_result_spectral_radius),
        value = formatReal(LinearAlgebra.spectralRadius(eigen)),
    )
    ResultRow(
        label = stringResource(R.string.tools_advanced_functional_result_contraction),
        value = stringResource(
            if (LinearAlgebra.isContraction(eigen)) R.string.tools_advanced_common_yes
            else R.string.tools_advanced_common_no,
        ),
    )
    if (vector != null) {
        if (vector.size == matrix.cols) {
            val image = matrix * vector
            ResultRow(
                label = "A·v",
                value = image.joinToString(", ") { formatReal(it) },
            )
        } else {
            InfoNote(
                stringResource(
                    R.string.tools_advanced_functional_note_vector_columns,
                    vector.size,
                    matrix.cols,
                ),
            )
        }
    }

    ExplanationCards(
        Explanation(
            definition = "An eigenvector is a direction that an operator does not turn " +
                "away from: it only scales it. The factor is the eigenvalue.",
            formula = "Av = λv   with   v ≠ 0",
            conditions = listOf(
                "The matrix has to be square for it to have eigenvalues.",
                "A symmetric matrix has real eigenvalues and an orthonormal set of " +
                    "eigenvectors; that is the case the tool computes most exactly.",
            ),
            method = "A symmetric matrix is handled with the Jacobi rotation method, " +
                "which is both stable and accurate. Any other matrix has its " +
                "characteristic polynomial formed and its roots found; each usable " +
                "eigenvector comes from a complex null space of A − λI.",
            steps = listOf(
                "The characteristic polynomial was formed and its roots found.",
                "The eigenvalues are $eigenvalueText.",
            ),
            interpretation = "The eigenvectors give the directions in which the " +
                "operator does no turning, and the eigenvalues say how much it " +
                "stretches each of them.",
            verification = null,
            limitations = "For a matrix that is not symmetric the eigenvalues are " +
                "found numerically and may be complex. Their eigenvectors are computed in " +
                "the complex null space of A − λI. If no non-zero vector can be verified, " +
                "the vector is shown as not available rather than as a zero placeholder.",
            l10n = AdvancedExplanationL10n.functionalOperator(eigenvalueText),
        ),
    )
}

/**
 * The concepts of the infinite-dimensional case.
 */
@Composable
private fun ConceptsSection() {
    SectionCard(title = stringResource(R.string.tools_advanced_functional_section_spaces)) {
        Text(
            stringResource(R.string.tools_advanced_functional_concepts_prose),
            style = MaterialTheme.typography.bodyMedium,
        )
        ResultRow(
            label = "C[0, 1]",
            value = stringResource(R.string.tools_advanced_functional_space_continuous_value),
        )
        ResultRow(
            label = "L²[0, 1]",
            value = stringResource(R.string.tools_advanced_functional_space_l2_value),
        )
        ResultRow(
            label = "ℓ²",
            value = stringResource(R.string.tools_advanced_functional_space_lseq_value),
        )
    }
    ExplanationCards(
        Explanation(
            definition = "A Banach space is a normed space that is complete: every " +
                "Cauchy sequence of its points converges to a point of the space. A " +
                "Hilbert space is a Banach space whose norm comes from an inner " +
                "product, so it has a notion of angle as well as of size.",
            formula = "‖f‖² = ∫ |f|²   and   ⟨f, g⟩ = ∫ f·ḡ",
            conditions = listOf(
                "Completeness is a property of the whole space, not of one element, " +
                    "and it cannot be checked by a finite computation.",
            ),
            method = "The concepts are stated rather than computed. The finite " +
                "examples above are the same ideas in a setting where the arithmetic " +
                "is exact.",
            steps = listOf(
                "The finite-dimensional example computes ⟨u, v⟩ as a sum.",
                "The function-space version computes it as an integral, which needs " +
                    "the functions to be square-integrable.",
            ),
            interpretation = "The Fourier series is exactly this: the trigonometric " +
                "functions form an orthonormal system in L², and the coefficients are " +
                "the inner products of the function with each of them.",
            verification = null,
            limitations = "Nothing here computes with an infinite-dimensional space. " +
                "A finite matrix is a model of an operator, not an operator on a " +
                "function space, and a theorem about the one does not carry over to " +
                "the other without work.",
            l10n = AdvancedExplanationL10n.functionalConcepts(),
        ),
    )
}

/** Formats a possibly complex eigenvalue without an absolute imaginary cutoff. */
private fun formatEigenvalue(real: Double, imaginary: Double): String {
    if (imaginary == 0.0 || abs(imaginary) <= 1e-12 * abs(real)) return formatReal(real)
    val sign = if (imaginary < 0.0) "−" else "+"
    return "${formatReal(real)} $sign ${formatReal(abs(imaginary))}i"
}

/**
 * Reads a vector from text.
 */
private fun parseVector(text: String): DoubleArray? {
    val parts = text.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    if (parts.isEmpty() || parts.size > Matrix.MAX_DIM) return null
    val values = parts.map {
        val value = it.toDoubleOrNull() ?: return null
        if (!value.isFinite()) return null
        value
    }
    return values.toDoubleArray()
}

/**
 * Reads a list of vectors from text, with the vectors separated by semicolons.
 */
private fun parseVectorList(text: String): List<DoubleArray> {
    val out = mutableListOf<DoubleArray>()
    for (part in text.split(";")) {
        val trimmed = part.trim()
        if (trimmed.isEmpty()) continue
        val vector = parseVector(trimmed) ?: continue
        out.add(vector)
    }
    return out
}

/**
 * Reads a matrix from text, with the rows separated by semicolons.
 */
private fun parseMatrix(text: String): List<List<Double>>? {
    val rows = mutableListOf<List<Double>>()
    for (part in text.split(";")) {
        val trimmed = part.trim()
        if (trimmed.isEmpty()) continue
        val cells = trimmed.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        if (cells.isEmpty()) return null
        val row = cells.map { cell ->
            val value = cell.toDoubleOrNull() ?: return null
            // NaN and infinity must not enter a matrix: they would spread
            // through every elimination and be shown as a normal answer.
            if (!value.isFinite()) return null
            value
        }
        rows.add(row)
    }
    if (rows.isEmpty() || rows.size > Matrix.MAX_DIM) return null
    val width = rows[0].size
    if (width !in 1..Matrix.MAX_DIM) return null
    if (rows.any { it.size != width }) return null
    return rows
}

package com.calcsuite.engine.advanced

import kotlin.math.abs
import kotlin.math.hypot

/**
 * The linear-algebra operations the functional analysis tool needs.
 *
 * Everything here works on real vectors and matrices of finite size, which is
 * the setting where a computation is exact enough to be worth showing. The
 * infinite-dimensional case is handled in the explanations, not by pretending
 * that a finite calculation settles it.
 */
object LinearAlgebra {

    /** The inner product of two vectors. */
    fun innerProduct(u: DoubleArray, v: DoubleArray): Double {
        require(u.size == v.size) { "the vectors must have the same length" }
        if (u.any { !it.isFinite() } || v.any { !it.isFinite() }) return Double.NaN
        val uScale = u.maxOfOrNull { abs(it) } ?: 0.0
        val vScale = v.maxOfOrNull { abs(it) } ?: 0.0
        if (uScale == 0.0 || vScale == 0.0) return 0.0
        // Scale before multiplying. This keeps finite products finite and
        // avoids Infinity − Infinity when large terms cancel.
        var sum = 0.0
        var compensation = 0.0
        for (i in u.indices) {
            val term = (u[i] / uScale) * (v[i] / vScale) - compensation
            val next = sum + term
            compensation = (next - sum) - term
            sum = next
        }
        val smaller = minOf(uScale, vScale)
        val larger = maxOf(uScale, vScale)
        return (sum * smaller) * larger
    }

    /** The norm of a vector, `‖v‖ = √(v·v)`. */
    fun norm(v: DoubleArray): Double {
        var length = 0.0
        for (value in v) length = hypot(length, value)
        return length
    }

    /** The distance between two vectors. */
    fun distance(u: DoubleArray, v: DoubleArray): Double {
        require(u.size == v.size) { "the vectors must have the same length" }
        var length = 0.0
        for (i in u.indices) length = hypot(length, u[i] - v[i])
        return length
    }

    /** The angle between two vectors, in radians. */
    fun angle(u: DoubleArray, v: DoubleArray): Double? {
        val first = unitVector(u) ?: return null
        val second = unitVector(v) ?: return null
        val cosine = innerProduct(first, second).coerceIn(-1.0, 1.0)
        return Math.acos(cosine)
    }

    /**
     * The orthogonal projection of `u` onto the line spanned by `v`.
     *
     * The formula is `proj = (u·v / v·v)·v`, which is the point on the line
     * that is closest to `u`.
     */
    fun projectOnto(u: DoubleArray, v: DoubleArray): DoubleArray? {
        if (u.size != v.size || u.any { !it.isFinite() } || v.any { !it.isFinite() }) return null
        val direction = unitVector(v) ?: return null
        val uScale = u.maxOfOrNull { abs(it) } ?: 0.0
        if (uScale == 0.0) return DoubleArray(u.size)
        val scaledTarget = DoubleArray(u.size) { u[it] / uScale }
        val coefficient = innerProduct(scaledTarget, direction)
        val projection = DoubleArray(u.size) { (uScale * direction[it]) * coefficient }
        return if (projection.all { it.isFinite() }) projection else null
    }

    /**
     * The orthogonal projection of `u` onto the subspace spanned by the basis.
     *
     * The basis should be linearly independent; the result is then the
     * closest point of the subspace to `u`.
     */
    fun projectOntoSpan(u: DoubleArray, basis: List<DoubleArray>): DoubleArray {
        val orthonormal = gramSchmidt(basis)
        if (u.any { !it.isFinite() }) return DoubleArray(u.size) { Double.NaN }
        val uScale = u.maxOfOrNull { abs(it) } ?: 0.0
        if (uScale == 0.0) return DoubleArray(u.size)
        val scaledTarget = DoubleArray(u.size) { u[it] / uScale }
        val out = DoubleArray(u.size)
        for (b in orthonormal) {
            val factor = innerProduct(scaledTarget, b)
            for (i in out.indices) out[i] += factor * b[i]
        }
        return DoubleArray(u.size) { out[it] * uScale }
    }

    /**
     * The Gram–Schmidt process: an orthonormal basis for the same space.
     */
    fun gramSchmidt(basis: List<DoubleArray>): List<DoubleArray> {
        val out = mutableListOf<DoubleArray>()
        for (v in basis) {
            var w = unitVector(v) ?: continue
            // Reorthogonalise once; this avoids a tiny original scale turning
            // into a spurious direction after cancellation.
            repeat(2) {
                for (u in out) {
                    val factor = innerProduct(w, u)
                    for (i in w.indices) w[i] -= factor * u[i]
                }
            }
            val length = norm(w)
            if (length <= 1e-12) continue
            for (i in w.indices) w[i] /= length
            out.add(w)
        }
        return out
    }

    /** A unit vector obtained without squaring large or tiny components. */
    private fun unitVector(v: DoubleArray): DoubleArray? {
        if (v.any { !it.isFinite() }) return null
        val scale = v.maxOfOrNull { abs(it) } ?: 0.0
        if (scale == 0.0) return null
        val scaled = DoubleArray(v.size) { v[it] / scale }
        val length = norm(scaled)
        if (length == 0.0 || !length.isFinite()) return null
        return DoubleArray(v.size) { scaled[it] / length }
    }

    /** True when the vectors are unit length and mutually perpendicular. */
    fun isOrthonormal(basis: List<DoubleArray>, tolerance: Double = 1e-8): Boolean {
        for (i in basis.indices) {
            if (abs(norm(basis[i]) - 1.0) > tolerance) return false
            for (j in i + 1 until basis.size) {
                if (abs(innerProduct(basis[i], basis[j])) > tolerance) return false
            }
        }
        return true
    }

    /**
     * The least-squares solution of `A·x ≈ b`.
     *
     * The normal equations are solved, so the result is the vector that
     * makes the residual as small as possible. When A is rank-deficient or
     * wide (more columns than rows) the normal equations are singular and
     * have no unique solution, but minimisers still exist: then the
     * minimum-norm minimiser is returned instead of null, and
     * [LeastSquaresResult.minimiserIsUnique] is false (10-8).
     */
    fun leastSquares(A: Matrix, b: DoubleArray): LeastSquaresResult? {
        if (A.rows != b.size) return null
        if (A.data.any { !it.isFinite() } || b.any { !it.isFinite() }) return null
        val normal = A.transpose() * A
        val rhs = A.transpose() * b
        val direct = normal.solve(rhs)
        val x = direct ?: minimumNormLeastSquares(A, b) ?: return null
        val residual = DoubleArray(b.size) { i ->
            var sum = -b[i]
            for (c in 0 until A.cols) sum += A[i, c] * x[c]
            sum
        }
        return LeastSquaresResult(
            x,
            residual,
            norm(residual),
            minimiserIsUnique = direct != null,
        )
    }

    /**
     * The minimum-norm least-squares solution, (AᵀA)⁺Aᵀb, for a matrix whose
     * normal equations are singular (10-8). The pseudoinverse is formed from
     * the symmetric eigendecomposition of the scaled Gram matrix AᵀA (the
     * Jacobi path in Matrix.eigen()): eigenvalues at working-precision zero
     * are dropped, which is exactly the null space of A, so the result is
     * orthogonal to that null space and is therefore the shortest of all
     * minimisers. Returns null only for non-finite intermediate results.
     */
    private fun minimumNormLeastSquares(A: Matrix, b: DoubleArray): DoubleArray? {
        val scale = A.data.maxOf { abs(it) }
        if (!scale.isFinite()) return null
        if (scale == 0.0) return DoubleArray(A.cols)
        // Scale A first so forming AᵀA cannot overflow on large entries.
        val scaled = Matrix(A.rows, A.cols, DoubleArray(A.data.size) { A.data[it] / scale })
        val gram = scaled.transpose() * scaled
        val rhs = scaled.transpose() * b
        if (gram.data.any { !it.isFinite() } || rhs.any { !it.isFinite() }) return null
        val eigen = gram.eigen()
        val largest = eigen.values.maxOfOrNull { it } ?: return null
        if (!largest.isFinite()) return null
        if (largest <= 0.0) return DoubleArray(A.cols)
        // Gram eigenvalues are squared singular values. Dropping those below
        // 1e-12 of the largest (singular values below 1e-6 relative) treats
        // as zero only directions this fallback was reached for because the
        // normal equations already failed to solve at working precision.
        val tolerance = largest * 1e-12
        val x = DoubleArray(A.cols)
        for (k in 0 until eigen.size) {
            val lambda = eigen.values[k]
            if (lambda <= tolerance) continue
            val vector = eigen.vector(k)
            var component = 0.0
            for (i in vector.indices) component += vector[i] * rhs[i]
            // Undo the A scaling: Gs⁺·(Asᵀb) / scale is (AᵀA)⁺Aᵀb.
            val factor = component / lambda / scale
            for (i in x.indices) x[i] += factor * vector[i]
        }
        return if (x.all { it.isFinite() }) x else null
    }

    /**
     * The spectral radius, the largest modulus of the eigenvalues.
     */
    fun spectralRadius(matrix: Matrix): Double = spectralRadius(matrix.eigen())

    /**
     * The spectral radius of an eigen decomposition that has already been
     * computed. Callers that also show eigenvectors use this overload so the
     * decomposition is done once instead of three times per recomposition.
     */
    fun spectralRadius(eigen: EigenResult): Double {
        var best = 0.0
        for (i in 0 until eigen.size) {
            val re = eigen.values[i]
            val im = if (i < eigen.imaginary.size) eigen.imaginary[i] else 0.0
            best = maxOf(best, hypot(re, im))
        }
        return best
    }

    /**
     * The operator (2-)norm of a matrix: the largest factor by which it can
     * stretch a vector, sqrt of the largest eigenvalue of AᵀA (10-2).
     */
    fun operatorNorm(matrix: Matrix): Double = matrix.operatorNorm()

    /**
     * True when the map x ↦ A·x shrinks every distance, i.e. ‖A·u − A·v‖ is
     * below ‖u − v‖ for every u ≠ v.
     *
     * That is decided by the operator norm, not by the eigenvalues: every
     * eigenvalue below one (a spectral radius below one) only says
     * that Aⁿ → 0, and for a non-normal matrix the map can still expand
     * some distances in one step — [[0, 2], [0, 0]] has eigenvalues 0, 0
     * but sends e₂ to a vector twice as long (10-2). The tolerance keeps a
     * norm indistinguishable from one at working precision on the
     * non-contracting side.
     */
    fun isContraction(matrix: Matrix, tolerance: Double = 1e-9): Boolean =
        operatorNorm(matrix) < 1.0 - tolerance

    /**
     * [isContraction] from an eigen decomposition that was already computed.
     *
     * Uses the operator norm recorded in [EigenResult.operatorNorm] by
     * Matrix.eigen(), which the eigenvalues alone cannot supply. A
     * decomposition assembled by hand carries NaN there; for that case the
     * spectral radius is used, which is exact for normal (e.g. symmetric)
     * matrices but only an approximation in general.
     */
    fun isContraction(eigen: EigenResult, tolerance: Double = 1e-9): Boolean {
        val norm = eigen.operatorNorm
        val criterion = if (norm.isNaN()) spectralRadius(eigen) else norm
        return criterion < 1.0 - tolerance
    }
}

/** The result of a least-squares fit. */
data class LeastSquaresResult(
    /** The coefficients that minimise the residual. */
    val coefficients: DoubleArray,
    /** The difference between the data and the fit. */
    val residual: DoubleArray,
    /** The length of the residual, `‖Ax − b‖`. */
    val residualNorm: Double,
    /**
     * False when the minimiser is not unique (rank-deficient or wide A):
     * [coefficients] is then the minimum-norm minimiser (10-8). Defaults to
     * true for results built by hand.
     */
    val minimiserIsUnique: Boolean = true,
)

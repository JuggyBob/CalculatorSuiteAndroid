package com.calcsuite.engine.advanced

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * A dense matrix of real numbers.
 *
 * The matrices the advanced tools work with are small — the ones a person can
 * write down — so a simple row-major array with a Gaussian elimination
 * solver is enough.
 */
class Matrix(val rows: Int, val cols: Int, val data: DoubleArray) {

    companion object {
        /**
         * The largest matrix accepted from user input.
         *
         * These matrices are the ones a person writes down; beyond thirty by
         * thirty the elimination methods are slow and the display is useless.
         */
        const val MAX_DIM = 30

        /** A hard allocation ceiling, so the primary constructor cannot overflow. */
        private const val HARD_DIM = 1000
        private const val HARD_ELEMENTS = 1_000_000L

        /** Builds the backing array, refusing a shape that could overflow. */
        private fun checkedData(rows: Int, cols: Int): DoubleArray {
            val count = rows.toLong() * cols.toLong()
            if (rows !in 1..HARD_DIM || cols !in 1..HARD_DIM || count > HARD_ELEMENTS) {
                throw IllegalArgumentException("the matrix dimensions are too large")
            }
            return DoubleArray(count.toInt())
        }

        /** A matrix of the given shape, or null if it is outside [MAX_DIM]. */
        fun ofOrNull(rows: Int, cols: Int): Matrix? {
            if (rows !in 1..MAX_DIM || cols !in 1..MAX_DIM) return null
            return Matrix(rows, cols)
        }

        /** A matrix from values, or null if the shape or an entry is unusable. */
        fun ofOrNull(rows: Int, cols: Int, data: DoubleArray): Matrix? {
            if (rows !in 1..MAX_DIM || cols !in 1..MAX_DIM) return null
            if (data.size.toLong() != rows.toLong() * cols.toLong()) return null
            if (data.any { !it.isFinite() }) return null
            return Matrix(rows, cols, data.copyOf())
        }
    }

    init {
        require(rows > 0 && cols > 0) { "a matrix needs at least one row and one column" }
        require(rows <= HARD_DIM && cols <= HARD_DIM) { "the matrix dimensions are too large" }
        // Compare as Long: an overflowing Int product could otherwise pass the
        // size check and give a matrix whose data is shorter than its shape.
        require(data.size.toLong() == rows.toLong() * cols.toLong()) {
            "the data does not fit the shape"
        }
    }

    constructor(rows: Int, cols: Int) : this(rows, cols, checkedData(rows, cols))

    operator fun get(row: Int, col: Int): Double = data[row * cols + col]

    operator fun set(row: Int, col: Int, value: Double) {
        data[row * cols + col] = value
    }

    val isSquare: Boolean get() = rows == cols

    /** The transpose. */
    fun transpose(): Matrix {
        val out = Matrix(cols, rows)
        for (r in 0 until rows) for (c in 0 until cols) out[c, r] = this[r, c]
        return out
    }

    /** The matrix product. */
    operator fun times(o: Matrix): Matrix = timesOrNull(o)
        ?: throw IllegalArgumentException("the shapes do not match")

    /** The matrix product, or null when the shapes do not match. */
    fun timesOrNull(o: Matrix): Matrix? {
        if (cols != o.rows) return null
        val out = Matrix(rows, o.cols)
        for (r in 0 until rows) {
            for (c in 0 until o.cols) {
                var sum = 0.0
                for (k in 0 until cols) sum += this[r, k] * o[k, c]
                out[r, c] = sum
            }
        }
        return out
    }

    /** The product with a column vector. */
    operator fun times(v: DoubleArray): DoubleArray = timesOrNull(v)
        ?: throw IllegalArgumentException("the shapes do not match")

    /** The product with a vector, or null when the shapes do not match. */
    fun timesOrNull(v: DoubleArray): DoubleArray? {
        if (v.size != cols) return null
        val out = DoubleArray(rows)
        for (r in 0 until rows) {
            var sum = 0.0
            for (k in 0 until cols) sum += this[r, k] * v[k]
            out[r] = sum
        }
        return out
    }

    /** The matrix with a column added. */
    fun withColumn(column: DoubleArray): Matrix = withColumnOrNull(column)
        ?: throw IllegalArgumentException("the column does not fit")

    /** The matrix with a column added, or null if it does not fit. */
    fun withColumnOrNull(column: DoubleArray): Matrix? {
        if (column.size != rows || cols >= MAX_DIM) return null
        val out = Matrix(rows, cols + 1)
        for (r in 0 until rows) {
            for (c in 0 until cols) out[r, c] = this[r, c]
            out[r, cols] = column[r]
        }
        return out
    }

    /** The trace, the sum of the diagonal entries. */
    fun trace(): Double {
        var sum = 0.0
        for (i in 0 until minOf(rows, cols)) sum += this[i, i]
        return sum
    }

    /** The determinant, by Gaussian elimination with partial pivoting. */
    fun determinant(): Double {
        require(isSquare) { "only a square matrix has a determinant" }
        val n = rows
        // Row-equilibrate first, so rows of very different sizes are judged
        // against their own scale (10-1). The determinant is scaled back by
        // the product of the row scales below.
        val rowScales = DoubleArray(n) { r -> (0 until n).maxOf { c -> abs(this[r, c]) } }
        if (rowScales.any { it == 0.0 }) return 0.0
        val work = DoubleArray(n * n)
        for (r in 0 until n) for (c in 0 until n) work[r * n + c] = this[r, c] / rowScales[r]
        // Column scales of the equilibrated matrix, taken BEFORE elimination.
        // Comparing a pivot with the current column maximum is a dead test:
        // partial pivoting has just chosen that maximum as the pivot, so a
        // rounding-sized residual pivot on a singular matrix passes it.
        val columnScales = DoubleArray(n) { c -> (0 until n).maxOf { r -> abs(work[r * n + c]) } }
        var det = 1.0
        for (column in 0 until n) {
            var pivot = column
            for (r in column + 1 until n) {
                if (abs(work[r * n + column]) > abs(work[pivot * n + column])) pivot = r
            }
            // The test has to follow the size of the column: an absolute
            // threshold would call a matrix of small entries singular.
            if (abs(work[pivot * n + column]) <= 1e-14 * columnScales[column]) {
                return 0.0
            }
            if (pivot != column) {
                for (c in 0 until n) {
                    val t = work[column * n + c]
                    work[column * n + c] = work[pivot * n + c]
                    work[pivot * n + c] = t
                }
                det = -det
            }
            det *= work[column * n + column]
            for (r in column + 1 until n) {
                val factor = work[r * n + column] / work[column * n + column]
                if (factor == 0.0) continue
                for (c in column until n) work[r * n + c] -= factor * work[column * n + c]
            }
        }
        var scaleProduct = 1.0
        for (scale in rowScales) scaleProduct *= scale
        return det * scaleProduct
    }

    /** The inverse, or null when the matrix is not square or is singular. */
    fun inverse(): Matrix? {
        if (!isSquare) return null
        val n = rows
        // Row-equilibrate first (10-1), scaling the augmented identity with
        // each row so the result is still the inverse of the original matrix.
        val rowScales = DoubleArray(n) { r -> (0 until n).maxOf { c -> abs(this[r, c]) } }
        if (rowScales.any { it == 0.0 }) return null
        val work = DoubleArray(n * 2 * n)
        for (r in 0 until n) {
            for (c in 0 until n) work[r * 2 * n + c] = this[r, c] / rowScales[r]
            work[r * 2 * n + n + r] = 1.0 / rowScales[r]
        }
        // Pre-elimination column scales: see determinant() (10-1).
        val columnScales = DoubleArray(n) { c -> (0 until n).maxOf { r -> abs(work[r * 2 * n + c]) } }
        for (column in 0 until n) {
            var pivot = column
            for (r in column + 1 until n) {
                if (abs(work[r * 2 * n + column]) > abs(work[pivot * 2 * n + column])) pivot = r
            }
            if (abs(work[pivot * 2 * n + column]) <= 1e-13 * columnScales[column]) {
                return null
            }
            if (pivot != column) {
                for (c in 0 until 2 * n) {
                    val t = work[column * 2 * n + c]
                    work[column * 2 * n + c] = work[pivot * 2 * n + c]
                    work[pivot * 2 * n + c] = t
                }
            }
            val lead = work[column * 2 * n + column]
            for (c in 0 until 2 * n) work[column * 2 * n + c] /= lead
            for (r in 0 until n) {
                if (r == column) continue
                val factor = work[r * 2 * n + column]
                if (factor == 0.0) continue
                for (c in 0 until 2 * n) work[r * 2 * n + c] -= factor * work[column * 2 * n + c]
            }
        }
        val out = Matrix(n, n)
        for (r in 0 until n) for (c in 0 until n) out[r, c] = work[r * 2 * n + n + c]
        // Belt and braces (10-1): never publish an inverse that does not
        // actually undo this matrix. A slipped-through singular pivot would
        // otherwise show up here as a product far from the identity.
        val product = this * out
        for (r in 0 until n) for (c in 0 until n) {
            val expected = if (r == c) 1.0 else 0.0
            if (!product[r, c].isFinite() || abs(product[r, c] - expected) > 1e-6) return null
        }
        return out
    }

    /**
     * The rank, the number of linearly independent rows.
     */
    fun rank(): Int {
        val n = rows
        val m = cols
        val work = copyData()
        var rank = 0
        for (column in 0 until m) {
            val columnScale = (rank until n).maxOf { abs(work[it * m + column]) }
            if (columnScale == 0.0) continue
            val threshold = 1e-10 * columnScale
            var pivot = -1
            for (r in rank until n) {
                if (abs(work[r * m + column]) > threshold) { pivot = r; break }
            }
            if (pivot < 0) continue
            for (c in 0 until m) {
                val t = work[rank * m + c]
                work[rank * m + c] = work[pivot * m + c]
                work[pivot * m + c] = t
            }
            val lead = work[rank * m + column]
            for (r in 0 until n) {
                if (r == rank) continue
                val factor = work[r * m + column] / lead
                if (factor == 0.0) continue
                for (c in column until m) work[r * m + c] -= factor * work[rank * m + c]
            }
            rank++
            if (rank == n) break
        }
        return rank
    }

    /**
     * The solution of `A·x = b`, by Gaussian elimination with partial
     * pivoting.
     *
     * Returns null when the system has no unique solution.
     */
    fun solve(b: DoubleArray): DoubleArray? {
        if (!isSquare || b.size != rows) return null
        val n = rows
        // Row-equilibrate first (10-1), scaling b with each row.
        val rowScales = DoubleArray(n) { r -> (0 until n).maxOf { c -> abs(this[r, c]) } }
        if (rowScales.any { it == 0.0 }) return null
        val work = DoubleArray(n * (n + 1))
        for (r in 0 until n) {
            for (c in 0 until n) work[r * (n + 1) + c] = this[r, c] / rowScales[r]
            work[r * (n + 1) + n] = b[r] / rowScales[r]
        }
        // Pre-elimination column scales: see determinant() (10-1).
        val columnScales = DoubleArray(n) { c ->
            (0 until n).maxOf { r -> abs(work[r * (n + 1) + c]) }
        }
        for (column in 0 until n) {
            var pivot = column
            for (r in column + 1 until n) {
                if (abs(work[r * (n + 1) + column]) > abs(work[pivot * (n + 1) + column])) pivot = r
            }
            if (abs(work[pivot * (n + 1) + column]) <= 1e-13 * columnScales[column]) {
                return null
            }
            if (pivot != column) {
                for (c in 0 until n + 1) {
                    val t = work[column * (n + 1) + c]
                    work[column * (n + 1) + c] = work[pivot * (n + 1) + c]
                    work[pivot * (n + 1) + c] = t
                }
            }
            for (r in column + 1 until n) {
                val factor = work[r * (n + 1) + column] / work[column * (n + 1) + column]
                if (factor == 0.0) continue
                for (c in column until n + 1) work[r * (n + 1) + c] -= factor * work[column * (n + 1) + c]
            }
        }
        val x = DoubleArray(n)
        for (row in n - 1 downTo 0) {
            var sum = work[row * (n + 1) + n]
            for (k in row + 1 until n) sum -= work[row * (n + 1) + k] * x[k]
            x[row] = sum / work[row * (n + 1) + row]
        }
        // Belt and braces (10-1): never publish a solution whose residual
        // A·x − b is not tiny relative to the terms that form it.
        val matrixNorm = data.maxOf { abs(it) }
        val xNorm = x.maxOf { abs(it) }
        val bNorm = b.maxOf { abs(it) }
        val residualTolerance = 1e-6 * (matrixNorm * xNorm + bNorm)
        for (r in 0 until n) {
            var residual = -b[r]
            for (c in 0 until n) residual += this[r, c] * x[c]
            if (!residual.isFinite() || abs(residual) > residualTolerance) return null
        }
        return x
    }

    /**
     * The characteristic polynomial, `det(λI − A)`, by the Faddeev–LeVerrier
     * recurrence.
     *
     * The coefficients come back highest degree first.
     */
    fun characteristicPolynomial(): DoubleArray {
        require(isSquare) { "only a square matrix has a characteristic polynomial" }
        val n = rows
        val c = DoubleArray(n + 1)
        c[0] = 1.0
        var previous = identity(n)
        for (k in 1..n) {
            val product = this * previous
            var trace = 0.0
            for (i in 0 until n) trace += product[i, i]
            c[k] = -trace / k
            previous = product
            for (i in 0 until n) previous[i, i] += c[k]
        }
        return c
    }

    /**
     * The eigenvalues and eigenvectors.
     *
     * A symmetric matrix is handled with the Jacobi rotation method, which
     * is both stable and accurate. Any other matrix has its characteristic
     * polynomial formed and its roots found, and the eigenvectors come from
     * the null space of `A − λI`.
     */
    fun eigen(): EigenResult {
        require(isSquare) { "only a square matrix has eigenvalues" }
        val result = if (isSymmetric()) jacobiEigen() else generalEigen()
        // Record the operator norm alongside the eigenvalues (10-2): the
        // eigenvalues alone cannot decide whether the map contracts, and
        // callers such as the contraction row only receive this result.
        return result.copy(operatorNorm = operatorNorm())
    }

    /**
     * The operator (2-)norm: the largest singular value, the square root of
     * the largest eigenvalue of AᵀA. This — not the spectral radius — decides
     * whether x ↦ A·x shrinks every distance (10-2).
     */
    fun operatorNorm(): Double {
        val scale = data.maxOf { abs(it) }
        if (scale == 0.0) return 0.0
        if (!scale.isFinite()) return Double.NaN
        // Form AᵀA from the scaled matrix so large entries cannot overflow.
        val scaled = Matrix(rows, cols, DoubleArray(data.size) { data[it] / scale })
        val gram = scaled.transpose() * scaled
        // gram is symmetric by construction, so the Jacobi path applies. It
        // is called directly to avoid eigen() recording a norm recursively.
        val largest = gram.jacobiEigen().values.maxOf { it }
        return scale * sqrt(maxOf(largest, 0.0))
    }

    /** True when the matrix equals its transpose. */
    fun isSymmetric(): Boolean {
        if (!isSquare) return false
        // An absolute tolerance makes a tiny, genuinely non-symmetric matrix
        // (for example a rotation through 1e-11) look symmetric and sends it
        // through the wrong eigensolver.
        for (r in 0 until rows) for (c in 0 until r) {
            if (this[r, c] != this[c, r]) return false
        }
        return true
    }

    /**
     * The eigenvalues and eigenvectors of a symmetric matrix, by the Jacobi
     * rotation method.
     */
    private fun jacobiEigen(maxSweeps: Int = 100): EigenResult {
        val n = rows
        val scale = data.maxOf { abs(it) }
        if (scale == 0.0) {
            return EigenResult(DoubleArray(n), identity(n).copyData(), n, exact = false)
        }
        // Normalise before forming off-diagonal energy. Absolute cut-offs lose
        // every eigenvalue of a tiny matrix and overflow for a huge one.
        val a = DoubleArray(n * n) { data[it] / scale }
        val vectors = identity(n)
        for (sweep in 0 until maxSweeps) {
            var off = 0.0
            for (r in 0 until n) {
                for (c in r + 1 until n) {
                    val value = a[r * n + c]
                    off += value * value
                }
            }
            if (off <= 1e-28) break
            for (p in 0 until n - 1) {
                for (q in p + 1 until n) {
                    val apq = a[p * n + q]
                    if (abs(apq) <= 1e-15) continue
                    val theta = (a[q * n + q] - a[p * n + p]) / (2 * apq)
                    val t = if (theta >= 0.0) {
                        1.0 / (theta + sqrt(1 + theta * theta))
                    } else {
                        -1.0 / (-theta + sqrt(1 + theta * theta))
                    }
                    val c = 1.0 / sqrt(1 + t * t)
                    val s = t * c
                    for (k in 0 until n) {
                        val akp = a[k * n + p]; val akq = a[k * n + q]
                        a[k * n + p] = c * akp - s * akq
                        a[k * n + q] = s * akp + c * akq
                    }
                    for (k in 0 until n) {
                        val apk = a[p * n + k]; val aqk = a[q * n + k]
                        a[p * n + k] = c * apk - s * aqk
                        a[q * n + k] = s * apk + c * aqk
                    }
                    for (k in 0 until n) {
                        val vkp = vectors[k, p]; val vkq = vectors[k, q]
                        vectors[k, p] = c * vkp - s * vkq
                        vectors[k, q] = s * vkp + c * vkq
                    }
                }
            }
        }
        val values = DoubleArray(n) { a[it * n + it] * scale }
        val order = (0 until n).sortedBy { values[it] }
        val sortedValues = DoubleArray(n) { values[order[it]] }
        val sortedVectors = DoubleArray(n * n)
        for (col in 0 until n) {
            val source = order[col]
            for (row in 0 until n) sortedVectors[row * n + col] = vectors[row, source]
        }
        return EigenResult(sortedValues, sortedVectors, n, exact = false)
    }

    /**
     * The eigenvalues and eigenvectors of a general matrix.
     *
     * The eigenvalues are the roots of the characteristic polynomial, and the
     * eigenvectors are verified vectors in the complex null space of `A − λI`.
     */
    private fun generalEigen(): EigenResult {
        val n = rows
        val matrixScale = data.maxOf { abs(it) }
        val normalized = Matrix(n, n, DoubleArray(n * n) { data[it] / matrixScale })
        val coefficients = normalized.characteristicPolynomial()
        // The roots of λ^n + c₁λ^(n−1) + … + cₙ for A / matrixScale.
        // The coefficients are NOT rounded to the nearest millionth (10-5):
        // Rat.approximate's default 1e6 denominator turned 2/9 into
        // 0.222222 exactly, shifted the eigenvalues of [[0, 1], [-2, 3]] by
        // 2e-6, and left A - λI full-rank to tolerance so no eigenvector
        // survived. A 1e15 denominator keeps the rounding at Double working
        // precision; the exact rational-root step in PolyRoots is only an
        // optimisation, so giving it huge numerators (which its divisor
        // scan then skips) costs nothing on the numerical path.
        val poly = com.calcsuite.core.Poly.of(
            coefficients.reversed().map {
                com.calcsuite.core.Rat.approximate(it, 1_000_000_000_000_000L)
            },
        )
        val roots = PolyRoots.complexRoots(poly)
        val values = DoubleArray(n)
        val imaginary = DoubleArray(n)
        for (i in 0 until n) {
            if (i < roots.size) {
                values[i] = roots[i].re * matrixScale
                imaginary[i] = roots[i].im * matrixScale
            }
        }
        val vectors = DoubleArray(n * n)
        val imaginaryVectors = DoubleArray(n * n)
        val vectorAvailable = BooleanArray(n)
        for (i in 0 until n) {
            val eigenvalue = ComplexNum(values[i], imaginary[i])
            val eigenvector = complexEigenvector(this, eigenvalue) ?: continue
            vectorAvailable[i] = true
            for (row in 0 until n) {
                vectors[row * n + i] = eigenvector[row].re
                imaginaryVectors[row * n + i] = eigenvector[row].im
            }
        }
        return EigenResult(
            values = values,
            vectors = vectors,
            size = n,
            exact = false,
            imaginary = imaginary,
            imaginaryVectors = imaginaryVectors,
            vectorAvailable = vectorAvailable,
        )
    }

    /**
     * One non-zero vector in the complex null space of `A − λI`, or null when
     * this numerical eigenvalue does not yield a usable eigenvector (as can
     * happen at a defective eigenvalue).
     */
    private fun complexEigenvector(A: Matrix, lambda: ComplexNum): List<ComplexNum>? {
        if (!lambda.isFinite) return null
        val n = A.rows
        val matrixScale = A.data.maxOf { abs(it) }
        var normalizer = maxOf(matrixScale, maxOf(abs(lambda.re), abs(lambda.im)))
        if (normalizer == 0.0) normalizer = 1.0
        val work = Array(n) { row ->
            Array(n + 1) { column ->
                if (column == n) {
                    ComplexNum.ZERO
                } else {
                    ComplexNum(A[row, column] / normalizer, 0.0) -
                        (if (row == column) ComplexNum(lambda.re / normalizer, lambda.im / normalizer)
                        else ComplexNum.ZERO)
                }
            }
        }
        var shiftedScale = 0.0
        for (r in 0 until n) for (c in 0 until n) {
            shiftedScale = maxOf(shiftedScale, work[r][c].modulus)
        }
        val pivotTolerance = 1e-10 * shiftedScale

        // Row reduction over C, with partial pivoting and scale-relative tests.
        val pivotColumns = mutableListOf<Int>()
        var row = 0
        for (column in 0 until n) {
            if (row >= n) break
            var pivot = -1
            var largest = pivotTolerance
            for (r in row until n) {
                val size = work[r][column].modulus
                if (size > largest) {
                    largest = size
                    pivot = r
                }
            }
            if (pivot < 0) continue
            val pivotRow = work[row]
            val replacement = work[pivot]
            work[pivot] = pivotRow
            work[row] = replacement
            val lead = work[row][column]
            for (c in column..n) work[row][c] = work[row][c] / lead
            for (r in 0 until n) {
                if (r == row) continue
                val factor = work[r][column]
                if (factor.modulus <= 1e-14) continue
                for (c in column..n) work[r][c] = work[r][c] - factor * work[row][c]
            }
            pivotColumns.add(column)
            row++
        }
        val free = (0 until n).filter { it !in pivotColumns }
        if (free.isEmpty()) return null

        // The first free variable is one and the others are zero.
        val x = Array(n) { ComplexNum.ZERO }
        x[free.first()] = ComplexNum.ONE
        for (i in pivotColumns.indices) {
            val column = pivotColumns[i]
            var sum = ComplexNum.ZERO
            for (c in 0 until n) {
                if (c != column) sum -= work[i][c] * x[c]
            }
            x[column] = sum
        }
        var length = 0.0
        for (value in x) length = hypot(length, value.modulus)
        if (length == 0.0 || !length.isFinite()) return null
        for (i in x.indices) x[i] = x[i] / ComplexNum(length, 0.0)

        // A root finder can leave a small residual. Do not publish a vector
        // unless it really satisfies the eigen-equation to working precision.
        var residual = 0.0
        for (r in 0 until n) {
            var image = ComplexNum.ZERO
            for (c in 0 until n) {
                image += ComplexNum(A[r, c] / normalizer, 0.0) * x[c]
            }
            image -= ComplexNum(lambda.re / normalizer, lambda.im / normalizer) * x[r]
            residual = maxOf(residual, image.modulus)
        }
        if (!residual.isFinite() || residual > 1e-7) return null
        return x.toList()
    }

    /** A copy of the data. */
    fun copyData(): DoubleArray = data.copyOf()

    /** The identity matrix of the given size. */
    fun identity(n: Int): Matrix {
        val out = Matrix(n, n)
        for (i in 0 until n) out[i, i] = 1.0
        return out
    }

    /** The matrix as rows of text. */
    fun toRows(): List<String> = (0 until rows).map { r ->
        (0 until cols).map { c -> formatReal(this[r, c]) }.joinToString("  ")
    }

    override fun toString(): String = toRows().joinToString("\n")
}

/**
 * The eigenvalues and eigenvectors of a matrix.
 *
 * The eigenvectors are stored column by column in [vectors]: the `i`-th
 * eigenvector is the `i`-th column. For complex eigenvectors, [vectors] holds
 * the real parts and [imaginaryVectors] holds the imaginary parts.
 */
data class EigenResult(
    val values: DoubleArray,
    val vectors: DoubleArray,
    val size: Int,
    /** True when the eigenvalues are exact rather than numerical. */
    val exact: Boolean,
    /** The imaginary parts of the eigenvalues, for a non-symmetric matrix. */
    val imaginary: DoubleArray = DoubleArray(0),
    /** Imaginary parts of complex eigenvectors, stored column by column. */
    val imaginaryVectors: DoubleArray = DoubleArray(0),
    /** False when no usable eigenvector was found for that column. */
    val vectorAvailable: BooleanArray = BooleanArray(0),
    /**
     * The operator (2-)norm of the matrix this decomposition came from, as
     * recorded by Matrix.eigen() (10-2). NaN when a decomposition was
     * assembled by hand without one.
     */
    val operatorNorm: Double = Double.NaN,
) {
    /** The `i`-th eigenvector's real part (zero when it is unavailable). */
    fun vector(i: Int): DoubleArray = DoubleArray(size) { vectors[it * size + i] }

    /**
     * The real and imaginary parts of the `i`-th eigenvector, or null when the
     * eigensolver could not produce a non-zero vector for that eigenvalue.
     */
    fun complexVector(i: Int): Pair<DoubleArray, DoubleArray>? {
        if (i !in 0 until size) return null
        if (vectorAvailable.isNotEmpty() && !vectorAvailable[i]) return null
        val real = vector(i)
        val imaginaryPart = if (i < imaginaryVectors.size / size) {
            DoubleArray(size) { imaginaryVectors[it * size + i] }
        } else {
            DoubleArray(size)
        }
        if (real.all { it == 0.0 } && imaginaryPart.all { it == 0.0 }) return null
        return real to imaginaryPart
    }

    /** The eigenvalue with the largest modulus. */
    fun dominantIndex(): Int {
        var best = 0
        var bestValue = -1.0
        for (i in 0 until size) {
            val magnitude = hypot(
                values[i],
                if (i < imaginary.size) imaginary[i] else 0.0,
            )
            if (magnitude > bestValue) { bestValue = magnitude; best = i }
        }
        return best
    }
}

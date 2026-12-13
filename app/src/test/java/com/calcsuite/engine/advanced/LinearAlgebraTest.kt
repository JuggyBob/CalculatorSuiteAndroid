package com.calcsuite.engine.advanced

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * Tests for the linear algebra: matrices, eigenvalues, projections and the
 * least-squares fit.
 */
class LinearAlgebraTest {

    private fun matrix(vararg rows: DoubleArray): Matrix {
        val m = Matrix(rows.size, rows[0].size)
        for (i in rows.indices) for (j in rows[0].indices) m[i, j] = rows[i][j]
        return m
    }

    @Test fun theDeterminantIsRight() {
        // The determinant of [[1, 2], [3, 4]] is 1·4 − 2·3 = −2.
        assertEquals(-2.0, matrix(doubleArrayOf(1.0, 2.0), doubleArrayOf(3.0, 4.0)).determinant(), 1e-12)
        assertEquals(1.0, matrix(doubleArrayOf(2.0, 1.0), doubleArrayOf(1.0, 1.0)).determinant(), 1e-12)
        assertEquals(0.0, matrix(doubleArrayOf(2.0, 4.0), doubleArrayOf(1.0, 2.0)).determinant(), 1e-12)
    }

    @Test fun theInverseUndoesTheMatrix() {
        val m = matrix(doubleArrayOf(4.0, 7.0), doubleArrayOf(2.0, 6.0))
        val inverse = m.inverse()!!
        val product = m * inverse
        for (i in 0..1) for (j in 0..1) {
            assertEquals(
                "the product should be the identity",
                if (i == j) 1.0 else 0.0,
                product[i, j],
                1e-12,
            )
        }
    }

    @Test fun aSingularMatrixHasNoInverse() {
        assertNull(matrix(doubleArrayOf(1.0, 2.0), doubleArrayOf(2.0, 4.0)).inverse())
    }

    @Test fun theExactlySingular123MatrixIsNotInvertedOrSolved() {
        // Finding 10-1: row3 = 2*row2 - row1, determinant exactly zero. The
        // old pivot test compared the pivot with itself, so the rounding
        // residue (~1e-16) passed and produced ~1e15 garbage.
        val singular = matrix(
            doubleArrayOf(1.0, 2.0, 3.0),
            doubleArrayOf(4.0, 5.0, 6.0),
            doubleArrayOf(7.0, 8.0, 9.0),
        )
        assertEquals(0.0, singular.determinant(), 0.0)
        assertEquals(2, singular.rank())
        assertNull(singular.inverse())
        // Inconsistent (row3 of b would have to be 2*0 - 1) and consistent
        // with infinitely many solutions (6, 15, 24): neither is unique.
        assertNull(singular.solve(doubleArrayOf(1.0, 0.0, 0.0)))
        assertNull(singular.solve(doubleArrayOf(6.0, 15.0, 24.0)))
    }

    @Test fun anInconsistentSingularSystemHasNoSolution() {
        // Finding 10-1: row3 = row1 + row2, but 0 != 1 + 0 for this b.
        val singular = matrix(
            doubleArrayOf(-2.0, -2.0, -2.0),
            doubleArrayOf(-1.0, -2.0, 0.0),
            doubleArrayOf(-3.0, -4.0, -2.0),
        )
        assertEquals(0.0, singular.determinant(), 0.0)
        assertNull(singular.inverse())
        assertNull(singular.solve(doubleArrayOf(1.0, 0.0, 0.0)))
    }

    @Test fun disparateRowScalesAreNotCalledSingular() {
        // Finding 10-1 guard: the relative pivot test must still invert a
        // matrix whose rows live at very different scales.
        val scaled = matrix(
            doubleArrayOf(1e12, 0.0),
            doubleArrayOf(0.0, 1e-12),
        )
        assertEquals(1.0, scaled.determinant(), 1e-12)
        assertNotNull(scaled.inverse())
        val solution = scaled.solve(doubleArrayOf(1e12, 1e-12))!!
        assertEquals(1.0, solution[0], 1e-12)
        assertEquals(1.0, solution[1], 1e-12)
    }

    @Test fun theRankCountsTheIndependentRows() {
        assertEquals(2, matrix(doubleArrayOf(1.0, 2.0), doubleArrayOf(3.0, 4.0)).rank())
        assertEquals(1, matrix(doubleArrayOf(1.0, 2.0), doubleArrayOf(2.0, 4.0)).rank())
    }

    @Test fun aSymmetricMatrixHasRealEigenvalues() {
        // The eigenvalues of [[2, 1], [1, 2]] are 1 and 3.
        val eigen = matrix(doubleArrayOf(2.0, 1.0), doubleArrayOf(1.0, 2.0)).eigen()
        assertEquals(2, eigen.size)
        val values = eigen.values.sortedArray()
        assertEquals(1.0, values[0], 1e-9)
        assertEquals(3.0, values[1], 1e-9)
    }

    @Test fun theEigenvectorsReallyAreEigenvectors() {
        val m = matrix(doubleArrayOf(2.0, 1.0), doubleArrayOf(1.0, 2.0))
        val eigen = m.eigen()
        for (i in 0 until eigen.size) {
            val vector = eigen.vector(i)
            val image = m * vector
            for (k in image.indices) {
                assertEquals(
                    "A·v should be λ·v",
                    eigen.values[i] * vector[k],
                    image[k],
                    1e-8,
                )
            }
        }
    }

    @Test fun theGeneralEigenvalueSolverFindsTheRoots() {
        // The eigenvalues of [[0, -1], [1, 0]] are ±i.
        val eigen = matrix(doubleArrayOf(0.0, -1.0), doubleArrayOf(1.0, 0.0)).eigen()
        assertEquals(2, eigen.size)
        val magnitudes = eigen.values.map { abs(it) }
        assertTrue("the eigenvalues should be imaginary", magnitudes.all { it < 1e-6 })
        assertEquals(1.0, abs(eigen.imaginary[0]), 1e-8)
        assertEquals(1.0, abs(eigen.imaginary[1]), 1e-8)
    }

    @Test fun complexEigenvectorsSatisfyTheEigenEquation() {
        val m = matrix(doubleArrayOf(0.0, -1.0), doubleArrayOf(1.0, 0.0))
        val eigen = m.eigen()
        for (i in 0 until eigen.size) {
            val parts = eigen.complexVector(i)
            assertNotNull("a complex eigenvalue needs a complex eigenvector", parts)
            val (real, imaginary) = parts!!
            val aReal = m * real
            val aImaginary = m * imaginary
            val lambda = ComplexNum(eigen.values[i], eigen.imaginary[i])
            for (row in real.indices) {
                val expected = lambda * ComplexNum(real[row], imaginary[row])
                // A·(Re v + i·Im v) = A·Re v + i·A·Im v, so the two
                // equations are compared component by component.
                assertEquals("A·v real part", expected.re, aReal[row], 1e-8)
                assertEquals("A·v imaginary part", expected.im, aImaginary[row], 1e-8)
            }
        }
    }

    @Test fun aTinySymmetricMatrixKeepsItsNonzeroEigenvalues() {
        val eigen = matrix(
            doubleArrayOf(0.0, 1e-11),
            doubleArrayOf(1e-11, 0.0),
        ).eigen()
        assertEquals(-1e-11, eigen.values[0], 1e-20)
        assertEquals(1e-11, eigen.values[1], 1e-20)
    }

    @Test fun tinyNonSymmetryDoesNotSelectTheRealEigensolver() {
        val tinyRotation = matrix(
            doubleArrayOf(0.0, 1e-11),
            doubleArrayOf(-1e-11, 0.0),
        )
        assertTrue(tinyRotation.isSymmetric().not())
        val eigen = tinyRotation.eigen()
        assertEquals(1e-11, abs(eigen.imaginary[0]), 1e-20)
        assertEquals(1e-11, abs(eigen.imaginary[1]), 1e-20)
    }

    @Test fun theInnerProductAndTheNormAreRight() {
        val u = doubleArrayOf(3.0, 4.0)
        assertEquals(25.0, LinearAlgebra.innerProduct(u, u), 1e-12)
        assertEquals(5.0, LinearAlgebra.norm(u), 1e-12)
        assertEquals(0.0, LinearAlgebra.innerProduct(u, doubleArrayOf(-4.0, 3.0)), 1e-12)
    }

    @Test fun hugeVectorScalesDoNotOverflowTheNormOrProjection() {
        val huge = doubleArrayOf(1e200, 0.0)
        assertEquals(1e200, LinearAlgebra.norm(huge), 0.0)
        val projection = LinearAlgebra.projectOnto(huge, huge)!!
        assertEquals(1e200, projection[0], 0.0)
        assertEquals(0.0, projection[1], 0.0)
        assertEquals(
            0.0,
            LinearAlgebra.innerProduct(
                doubleArrayOf(1e200, 1e200),
                doubleArrayOf(1e200, -1e200),
            ),
            0.0,
        )
    }

    @Test fun theSpectralRadiusUsesAnOverflowSafeModulus() {
        val result = EigenResult(
            values = doubleArrayOf(1e200, 1.7e200),
            vectors = DoubleArray(4),
            size = 2,
            exact = false,
        )
        assertEquals(1, result.dominantIndex())
        assertEquals(1.7e200, LinearAlgebra.spectralRadius(result), 0.0)
    }

    @Test fun theProjectionIsTheNearestPoint() {
        // The projection of (3, 4) onto the x-axis is (3, 0).
        val projection = LinearAlgebra.projectOnto(doubleArrayOf(3.0, 4.0), doubleArrayOf(1.0, 0.0))!!
        assertEquals(3.0, projection[0], 1e-12)
        assertEquals(0.0, projection[1], 1e-12)
    }

    @Test fun theGramSchmidtProcessGivesAnOrthonormalBasis() {
        val basis = LinearAlgebra.gramSchmidt(
            listOf(doubleArrayOf(1.0, 1.0), doubleArrayOf(1.0, 0.0)),
        )
        assertEquals(2, basis.size)
        assertTrue("the basis should be orthonormal", LinearAlgebra.isOrthonormal(basis))
    }

    @Test fun generalEigenvaluesAreNotRoundedToAMillionth() {
        // Finding 10-5: [[0, 1], [-2, 3]] has eigenvalues 1 and 2. Rounding
        // the normalised characteristic coefficient 2/9 to 0.222222 shifted
        // them by 2e-6 (visible at %.6f) and left A - λI full-rank to
        // tolerance, so both eigenvectors came back unavailable.
        val m = matrix(
            doubleArrayOf(0.0, 1.0),
            doubleArrayOf(-2.0, 3.0),
        )
        val eigen = m.eigen()
        val values = eigen.values.sortedArray()
        assertEquals(1.0, values[0], 1e-9)
        assertEquals(2.0, values[1], 1e-9)
        for (i in 0 until eigen.size) {
            assertTrue("eigenvalue $i should be real", abs(eigen.imaginary[i]) < 1e-9)
            val parts = eigen.complexVector(i)
            assertNotNull("eigenvector $i should be available", parts)
            val (real, imaginary) = parts!!
            val image = m * real
            for (row in real.indices) {
                assertEquals("A·v should be λ·v", eigen.values[i] * real[row], image[row], 1e-8)
                assertEquals(0.0, imaginary[row], 1e-12)
            }
        }
    }

    @Test fun rankDeficientLeastSquaresReturnsTheMinimumNormMinimiser() {
        // Finding 10-8: every row of A is (1, 1), so the minimisers for
        // b = (1, 2, 3) are the whole line a + b = 2 (fit (2, 2, 2),
        // residual norm √2). The normal equations are singular; the old
        // code returned null and the UI showed nothing. The minimum-norm
        // minimiser is (1, 1).
        val a = matrix(
            doubleArrayOf(1.0, 1.0),
            doubleArrayOf(1.0, 1.0),
            doubleArrayOf(1.0, 1.0),
        )
        val fit = LinearAlgebra.leastSquares(a, doubleArrayOf(1.0, 2.0, 3.0))!!
        assertEquals(1.0, fit.coefficients[0], 1e-9)
        assertEquals(1.0, fit.coefficients[1], 1e-9)
        assertEquals(kotlin.math.sqrt(2.0), fit.residualNorm, 1e-9)
        assertFalse("the minimiser is not unique", fit.minimiserIsUnique)

        // The zero matrix: every coefficient vector minimises, and the
        // minimum-norm one is the zero vector.
        val zeroFit = LinearAlgebra.leastSquares(
            Matrix(2, 2),
            doubleArrayOf(1.0, 2.0),
        )!!
        assertEquals(0.0, zeroFit.coefficients[0], 0.0)
        assertEquals(0.0, zeroFit.coefficients[1], 0.0)
        assertEquals(kotlin.math.sqrt(5.0), zeroFit.residualNorm, 1e-12)
        assertFalse(zeroFit.minimiserIsUnique)
    }

    @Test fun wideLeastSquaresReturnsTheMinimumNormExactFit() {
        // Finding 10-8: A is 2x3, so AᵀA (3x3, rank 2) is always singular
        // and the old code returned null although exact fits exist. The
        // minimum-norm exact fit of [[1,2,3],[4,5,6]]·x = (1,1) is
        // (-1/2, 0, 1/2): it satisfies both rows and is orthogonal to the
        // null vector (1, -2, 1).
        val wide = matrix(
            doubleArrayOf(1.0, 2.0, 3.0),
            doubleArrayOf(4.0, 5.0, 6.0),
        )
        val fit = LinearAlgebra.leastSquares(wide, doubleArrayOf(1.0, 1.0))!!
        assertEquals(-0.5, fit.coefficients[0], 1e-9)
        assertEquals(0.0, fit.coefficients[1], 1e-9)
        assertEquals(0.5, fit.coefficients[2], 1e-9)
        assertEquals(0.0, fit.residualNorm, 1e-9)
        assertFalse("the minimiser is not unique", fit.minimiserIsUnique)
    }

    @Test fun theLeastSquaresFitFindsTheBestLine() {
        // The points (1, 2), (2, 3) and (3, 5) are best fitted by the line
        // y = 1.5x + 1/3.
        val a = Matrix(3, 2)
        a[0, 0] = 1.0; a[0, 1] = 1.0
        a[1, 0] = 2.0; a[1, 1] = 1.0
        a[2, 0] = 3.0; a[2, 1] = 1.0
        val fit = LinearAlgebra.leastSquares(a, doubleArrayOf(2.0, 3.0, 5.0))!!
        assertEquals(1.5, fit.coefficients[0], 1e-9)
        assertEquals(1.0 / 3.0, fit.coefficients[1], 1e-9)
        assertTrue("a full-rank fit is unique", fit.minimiserIsUnique)
    }

    @Test fun theSpectralRadiusIsTheLargestEigenvalue() {
        val radius = LinearAlgebra.spectralRadius(matrix(doubleArrayOf(2.0, 1.0), doubleArrayOf(1.0, 2.0)))
        assertEquals(3.0, radius, 1e-9)
    }

    @Test fun aContractionHasEveryEigenvalueBelowOne() {
        assertTrue(
            LinearAlgebra.isContraction(matrix(doubleArrayOf(0.5, 0.0), doubleArrayOf(0.0, 0.5))),
        )
        assertTrue(
            !LinearAlgebra.isContraction(matrix(doubleArrayOf(2.0, 0.0), doubleArrayOf(0.0, 0.5))),
        )
    }

    @Test fun eigenvaluesBelowOneDoNotMakeANonNormalMapAContraction() {
        // Finding 10-2: [[0, 2], [0, 0]] has eigenvalues 0, 0 (spectral
        // radius 0) but sends e2 to (2, 0), doubling that distance. The
        // contraction verdict is the operator norm, on both overloads.
        val expanding = matrix(
            doubleArrayOf(0.0, 2.0),
            doubleArrayOf(0.0, 0.0),
        )
        assertEquals(0.0, LinearAlgebra.spectralRadius(expanding), 1e-6)
        assertEquals(2.0, LinearAlgebra.operatorNorm(expanding), 1e-12)
        assertFalse(LinearAlgebra.isContraction(expanding))
        assertFalse(LinearAlgebra.isContraction(expanding.eigen()))

        val skewed = matrix(
            doubleArrayOf(0.5, 10.0),
            doubleArrayOf(0.0, 0.5),
        )
        assertTrue(
            "the operator norm should exceed 10",
            LinearAlgebra.operatorNorm(skewed) > 10.0,
        )
        assertFalse(LinearAlgebra.isContraction(skewed))
        assertFalse(LinearAlgebra.isContraction(skewed.eigen()))
    }

    @Test fun aDefectiveMapCanStillBeAContraction() {
        // Finding 10-2: [[0, 0.5], [0, 0]] is defective (one eigenvalue 0)
        // but its operator norm is 0.5, so it genuinely contracts.
        val shrinking = matrix(
            doubleArrayOf(0.0, 0.5),
            doubleArrayOf(0.0, 0.0),
        )
        assertEquals(0.5, LinearAlgebra.operatorNorm(shrinking), 1e-12)
        assertTrue(LinearAlgebra.isContraction(shrinking))
        assertTrue(LinearAlgebra.isContraction(shrinking.eigen()))

        // Norm exactly one (identity) expands nothing but contracts nothing.
        val identity = matrix(
            doubleArrayOf(1.0, 0.0),
            doubleArrayOf(0.0, 1.0),
        )
        assertFalse(LinearAlgebra.isContraction(identity))
    }
}

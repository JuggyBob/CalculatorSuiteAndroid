package com.calcsuite.engine.advanced

import org.junit.Assert.assertEquals
import org.junit.Test

/** The spectral radius and contraction test reuse one eigen decomposition. */
class EigenReuseTest {

    @Test
    fun spectralRadiusFromEigenMatchesTheMatrixVersion() {
        val matrix = Matrix.ofOrNull(3, 3)!!
        matrix[0, 0] = 0.5
        matrix[0, 1] = -0.1
        matrix[1, 0] = 0.2
        matrix[1, 1] = 0.4
        matrix[2, 2] = 0.3

        val eigen = matrix.eigen()
        assertEquals(
            LinearAlgebra.spectralRadius(matrix),
            LinearAlgebra.spectralRadius(eigen),
            1e-12,
        )
        assertEquals(
            LinearAlgebra.isContraction(matrix),
            LinearAlgebra.isContraction(eigen),
        )
    }

    @Test
    fun aScalingMatrixHasTheExpectedRadius() {
        val matrix = Matrix.ofOrNull(2, 2)!!
        matrix[0, 0] = 3.0
        matrix[1, 1] = -4.0
        assertEquals(4.0, LinearAlgebra.spectralRadius(matrix.eigen()), 1e-12)
    }
}

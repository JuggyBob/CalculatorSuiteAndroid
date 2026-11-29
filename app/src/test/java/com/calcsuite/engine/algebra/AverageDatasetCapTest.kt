package com.calcsuite.engine.algebra

import com.calcsuite.core.CalcResult
import org.junit.Assert.assertTrue
import org.junit.Test

/** A pasted dataset is capped before it is parsed and summed. */
class AverageDatasetCapTest {

    @Test fun tooManyTokensAreRejected() {
        val data = (1..AverageEngine.MAX_TOKENS + 1).joinToString(",") { it.toString() }
        val result = AverageEngine.parseDataset(data)
        assertTrue(result is CalcResult.Err)
        assertTrue((result as CalcResult.Err).error.message.contains("many"))
    }

    @Test fun oversizedTextIsRejectedBeforeSplitting() {
        val data = "1,".repeat(AverageEngine.MAX_DATASET_CHARS / 2 + 1)
        assertTrue(AverageEngine.parseDataset(data) is CalcResult.Err)
    }

    @Test fun aNormalDatasetStillParses() {
        val result = AverageEngine.parseDataset("1, 2, 3")
        assertTrue(result is CalcResult.Ok)
        assertTrue((result as CalcResult.Ok<List<java.math.BigDecimal>>).value.size == 3)
    }
}

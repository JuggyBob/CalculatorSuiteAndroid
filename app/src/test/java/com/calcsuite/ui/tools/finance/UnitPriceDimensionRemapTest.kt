package com.calcsuite.ui.tools.finance

import com.calcsuite.engine.finance.Measure
import com.calcsuite.engine.finance.PriceUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Finding 21-F3: switching the compare dimension must not orphan every
 * product with a unit from the previous dimension.
 */
class UnitPriceDimensionRemapTest {

    private fun form(unit: PriceUnit, price: String = "2.50") = ProductForm(
        name = "Oats",
        price = price,
        quantity = "2",
        unitId = unit.id,
        discount = "10",
    )

    @Test
    fun massProductsRemapToVolumeDefaultOnDimensionSwitch() {
        val result = remapProductFormsForDimension(
            listOf(form(PriceUnit.KILOGRAM), form(PriceUnit.GRAM)),
            Measure.VOLUME,
        )
        assertEquals(listOf(PriceUnit.LITRE.id, PriceUnit.LITRE.id), result.map { it.unitId })
        // Price, quantity, name and discount text are preserved untouched.
        assertTrue(result.all { it.price == "2.50" && it.quantity == "2" && it.name == "Oats" && it.discount == "10" })
    }

    @Test
    fun productsAlreadyInDimensionKeepTheirUnit() {
        val result = remapProductFormsForDimension(
            listOf(form(PriceUnit.GRAM), form(PriceUnit.POUND)),
            Measure.MASS,
        )
        assertEquals(listOf(PriceUnit.GRAM.id, PriceUnit.POUND.id), result.map { it.unitId })
    }

    @Test
    fun eachDimensionFallsBackToItsDefaultUnit() {
        assertEquals(PriceUnit.ITEM.id, remapProductFormsForDimension(listOf(form(PriceUnit.KILOGRAM)), Measure.COUNT).single().unitId)
        assertEquals(PriceUnit.METRE.id, remapProductFormsForDimension(listOf(form(PriceUnit.LITRE)), Measure.LENGTH).single().unitId)
        assertEquals(PriceUnit.KILOGRAM.id, remapProductFormsForDimension(listOf(form(PriceUnit.LITRE)), Measure.MASS).single().unitId)
    }

    @Test
    fun unknownUnitIdRemapsToDefaultAndEmptyListStaysEmpty() {
        val unknown = ProductForm(name = "X", price = "1", quantity = "1", unitId = "nope", discount = "")
        assertEquals(PriceUnit.LITRE.id, remapProductFormsForDimension(listOf(unknown), Measure.VOLUME).single().unitId)
        assertTrue(remapProductFormsForDimension(emptyList(), Measure.VOLUME).isEmpty())
    }
}

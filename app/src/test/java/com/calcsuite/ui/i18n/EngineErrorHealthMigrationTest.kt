package com.calcsuite.ui.i18n

import com.calcsuite.core.CalcResult
import com.calcsuite.core.EngineErrorKeysHealth
import com.calcsuite.engine.health.BmiEngine
import com.calcsuite.engine.health.BodyFatEngine
import com.calcsuite.engine.health.BodyFatInput
import com.calcsuite.engine.health.CalorieEngine
import com.calcsuite.engine.health.FormulaVariant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.math.BigDecimal

/**
 * Health engine error migration guards: every migrated call site keeps its
 * exact English message, carries a registered local key, and has zero
 * positional args (all health errors are static templates).
 */
class EngineErrorHealthMigrationTest {

    private val allHealthKeys = listOf(
        EngineErrorKeysHealth.BMI_HEIGHT_NOT_POSITIVE,
        EngineErrorKeysHealth.BMI_HEIGHT_OUT_OF_RANGE,
        EngineErrorKeysHealth.BMI_BODY_MASS_NOT_POSITIVE,
        EngineErrorKeysHealth.BMI_BODY_MASS_OUT_OF_RANGE,
        EngineErrorKeysHealth.BMI_INCHES_UNDER_TWELVE,
        EngineErrorKeysHealth.BODYFAT_HEIGHT_NOT_POSITIVE,
        EngineErrorKeysHealth.BODYFAT_NECK_NOT_POSITIVE,
        EngineErrorKeysHealth.BODYFAT_MALE_ABDOMEN_MISSING,
        EngineErrorKeysHealth.BODYFAT_ABDOMEN_NOT_POSITIVE,
        EngineErrorKeysHealth.BODYFAT_ABDOMEN_NOT_GREATER_THAN_NECK,
        EngineErrorKeysHealth.BODYFAT_FEMALE_WAIST_MISSING,
        EngineErrorKeysHealth.BODYFAT_FEMALE_HIP_MISSING,
        EngineErrorKeysHealth.BODYFAT_WAIST_NOT_POSITIVE,
        EngineErrorKeysHealth.BODYFAT_HIP_NOT_POSITIVE,
        EngineErrorKeysHealth.BODYFAT_WAIST_PLUS_HIP_NOT_GREATER_THAN_NECK,
        EngineErrorKeysHealth.BODYFAT_MEASUREMENTS_OUT_OF_RANGE,
        EngineErrorKeysHealth.BODYFAT_BODY_MASS_NOT_POSITIVE,
        EngineErrorKeysHealth.CALORIE_UNKNOWN_ACTIVITY,
        EngineErrorKeysHealth.CALORIE_BODY_MASS_NOT_POSITIVE,
        EngineErrorKeysHealth.CALORIE_BODY_MASS_OUT_OF_RANGE,
        EngineErrorKeysHealth.CALORIE_DURATION_NOT_POSITIVE,
        EngineErrorKeysHealth.CALORIE_MET_NOT_POSITIVE,
    )

    private fun healthTemplate(key: String): String? {
        val values = File("src/main/res/values")
        val dir = if (values.isDirectory) values else File("../app/src/main/res/values")
        val text = File(dir, "strings_errors_health.xml").readText()
        val match = Regex(
            "<string name=\"${Regex.escape(key)}\">(.*?)</string>",
            RegexOption.DOT_MATCHES_ALL,
        ).find(text) ?: return null
        return match.groupValues[1].replace("\\\"", "\"")
    }

    /** Asserts key resolution, exact English, and template/args parity. */
    private fun assertMigrated(result: CalcResult<*>, key: String, english: String) {
        assertTrue("expected an Err, was $result", result is CalcResult.Err)
        val error = (result as CalcResult.Err).error
        assertEquals("canonical English for $key", english, error.message)

        val carrier = error.l10n
        assertNotNull("no localization carrier for $key", carrier)
        assertEquals("carrier key for $key", key, carrier!!.key)
        assertNotNull("unregistered key $key", EngineErrorRes.idFor(key))

        val template = healthTemplate(key)
        assertNotNull("no English resource for $key", template)
        val placeholders = ExplanationFormat.indices(template!!)
        assertEquals("$key is static: no placeholders", 0, placeholders.size)
        assertEquals("arg parity for $key", placeholders.size, carrier.args.size)
        assertEquals(
            "English fallback for $key",
            error.message,
            EngineErrorFallback.resolve(template, carrier.args, error.message),
        )
    }

    private fun male(
        height: String = "180",
        neck: String = "38",
        abdomen: String? = "90",
        mass: String? = null,
    ): CalcResult<*> = BodyFatEngine.estimate(
        BodyFatInput(
            variant = FormulaVariant.MALE,
            heightCm = BigDecimal(height),
            neckCm = BigDecimal(neck),
            abdomenCm = abdomen?.let(::BigDecimal),
            bodyMassKg = mass?.let(::BigDecimal),
        ),
    )

    private fun female(
        height: String = "165",
        neck: String = "33",
        waist: String? = "72",
        hip: String? = "96",
        mass: String? = null,
    ): CalcResult<*> = BodyFatEngine.estimate(
        BodyFatInput(
            variant = FormulaVariant.FEMALE,
            heightCm = BigDecimal(height),
            neckCm = BigDecimal(neck),
            waistCm = waist?.let(::BigDecimal),
            hipCm = hip?.let(::BigDecimal),
            bodyMassKg = mass?.let(::BigDecimal),
        ),
    )

    @Test
    fun everyHealthKeyResolvesInTheCompositeRegistryAndHasAnEnglishResource() {
        assertEquals(allHealthKeys.size, allHealthKeys.toSet().size)
        assertEquals(allHealthKeys.toSet(), EngineErrorResHealth.IDS.keys)
        for (key in allHealthKeys) {
            assertNotNull("composite idFor($key)", EngineErrorRes.idFor(key))
            assertNotNull("English resource for $key", healthTemplate(key))
        }
    }

    @Test
    fun bmiErrorsKeepEnglishAndCarryTheirKeys() {
        assertMigrated(
            BmiEngine.compute(BigDecimal("70"), BigDecimal.ZERO),
            EngineErrorKeysHealth.BMI_HEIGHT_NOT_POSITIVE,
            "Height must be greater than zero",
        )
        assertMigrated(
            BmiEngine.compute(BigDecimal("70"), BigDecimal("0.4")),
            EngineErrorKeysHealth.BMI_HEIGHT_OUT_OF_RANGE,
            "Height must be between 50 cm and 250 cm",
        )
        assertMigrated(
            BmiEngine.compute(BigDecimal("0"), BigDecimal("1.75")),
            EngineErrorKeysHealth.BMI_BODY_MASS_NOT_POSITIVE,
            "Body mass must be greater than zero",
        )
        assertMigrated(
            BmiEngine.compute(BigDecimal("600"), BigDecimal("1.75")),
            EngineErrorKeysHealth.BMI_BODY_MASS_OUT_OF_RANGE,
            "Body mass must be between 1 kg and 500 kg",
        )
        // The two imperial guards are separate err(...) call sites.
        assertMigrated(
            BmiEngine.computeImperial(BigDecimal("154"), -1, BigDecimal.ZERO),
            EngineErrorKeysHealth.BMI_HEIGHT_NOT_POSITIVE,
            "Height must be greater than zero",
        )
        assertMigrated(
            BmiEngine.computeImperial(BigDecimal("154"), 0, BigDecimal.ZERO),
            EngineErrorKeysHealth.BMI_HEIGHT_NOT_POSITIVE,
            "Height must be greater than zero",
        )
    }

    @Test
    fun bodyFatErrorsKeepEnglishAndCarryTheirKeys() {
        assertMigrated(
            male(height = "0"),
            EngineErrorKeysHealth.BODYFAT_HEIGHT_NOT_POSITIVE,
            "Height must be greater than zero",
        )
        assertMigrated(
            male(neck = "0"),
            EngineErrorKeysHealth.BODYFAT_NECK_NOT_POSITIVE,
            "Neck circumference must be greater than zero",
        )
        assertMigrated(
            male(abdomen = null),
            EngineErrorKeysHealth.BODYFAT_MALE_ABDOMEN_MISSING,
            "The male formula needs an abdomen circumference",
        )
        assertMigrated(
            male(abdomen = "0"),
            EngineErrorKeysHealth.BODYFAT_ABDOMEN_NOT_POSITIVE,
            "Abdomen circumference must be greater than zero",
        )
        assertMigrated(
            male(neck = "90", abdomen = "85"),
            EngineErrorKeysHealth.BODYFAT_ABDOMEN_NOT_GREATER_THAN_NECK,
            "Abdomen circumference must be greater than the neck circumference",
        )
        assertMigrated(
            female(waist = null),
            EngineErrorKeysHealth.BODYFAT_FEMALE_WAIST_MISSING,
            "The female formula needs a waist circumference",
        )
        assertMigrated(
            female(hip = null),
            EngineErrorKeysHealth.BODYFAT_FEMALE_HIP_MISSING,
            "The female formula needs a hip circumference",
        )
        assertMigrated(
            female(waist = "0"),
            EngineErrorKeysHealth.BODYFAT_WAIST_NOT_POSITIVE,
            "Waist circumference must be greater than zero",
        )
        assertMigrated(
            female(hip = "0"),
            EngineErrorKeysHealth.BODYFAT_HIP_NOT_POSITIVE,
            "Hip circumference must be greater than zero",
        )
        assertMigrated(
            female(neck = "100", waist = "40", hip = "50"),
            EngineErrorKeysHealth.BODYFAT_WAIST_PLUS_HIP_NOT_GREATER_THAN_NECK,
            "Waist plus hip circumference must exceed the neck circumference",
        )
        assertMigrated(
            male(height = "1e309"),
            EngineErrorKeysHealth.BODYFAT_MEASUREMENTS_OUT_OF_RANGE,
            "Measurements are outside the supported range",
        )
        assertMigrated(
            male(mass = "0"),
            EngineErrorKeysHealth.BODYFAT_BODY_MASS_NOT_POSITIVE,
            "Body mass must be greater than zero",
        )
    }

    @Test
    fun calorieErrorsKeepEnglishAndCarryTheirKeys() {
        assertMigrated(
            CalorieEngine.computeForActivity("teleporting", BigDecimal("70"), BigDecimal("30")),
            EngineErrorKeysHealth.CALORIE_UNKNOWN_ACTIVITY,
            "Unknown activity",
        )
        assertMigrated(
            CalorieEngine.compute(BigDecimal("0"), BigDecimal("30"), BigDecimal("8")),
            EngineErrorKeysHealth.CALORIE_BODY_MASS_NOT_POSITIVE,
            "Body mass must be greater than zero",
        )
        assertMigrated(
            CalorieEngine.compute(BigDecimal("0.5"), BigDecimal("30"), BigDecimal("8")),
            EngineErrorKeysHealth.CALORIE_BODY_MASS_OUT_OF_RANGE,
            "Body mass must be between 1 kg and 500 kg",
        )
        assertMigrated(
            CalorieEngine.compute(BigDecimal("70"), BigDecimal.ZERO, BigDecimal("8")),
            EngineErrorKeysHealth.CALORIE_DURATION_NOT_POSITIVE,
            "Duration must be greater than zero",
        )
        assertMigrated(
            CalorieEngine.compute(BigDecimal("70"), BigDecimal("30"), BigDecimal.ZERO),
            EngineErrorKeysHealth.CALORIE_MET_NOT_POSITIVE,
            "MET value must be greater than zero",
        )
    }
}

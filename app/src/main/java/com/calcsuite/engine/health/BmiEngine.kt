package com.calcsuite.engine.health

import com.calcsuite.core.CalcResult
import com.calcsuite.core.EngineErrorKeysHealth
import com.calcsuite.core.ErrorKind
import com.calcsuite.core.HealthValidationMessage
import com.calcsuite.core.err
import com.calcsuite.core.errLocalized
import com.calcsuite.core.ok
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/**
 * Body mass index (Quetelet index) with the WHO adult weight classification.
 *
 * BMI is a screening measure derived from height and mass only. It does not
 * measure body composition, and the reported category is not a diagnosis.
 * The adult classification is deliberately never applied to under-18s: for
 * children and adolescents BMI is read against age- and sex-specific growth
 * charts, which this tool does not implement.
 *
 * Formulas:
 * - metric:   BMI = mass(kg) / height(m)²
 * - imperial: BMI ≈ 703 × mass(lb) / height(in)²  (703 is the rounded form of
 *             the exact conversion below: 0.45359237 kg/lb and 0.0254 m/in,
 *             which is what [computeImperial] actually uses, so both routes agree)
 */
enum class BmiCategory(val label: String, val range: String) {
    UNDERWEIGHT("Underweight", "below 18.5"),
    HEALTHY("Healthy range", "18.5 – under 25.0"),
    OVERWEIGHT("Overweight", "25.0 – under 30.0"),
    OBESITY_CLASS_1("Obesity class 1", "30.0 – under 35.0"),
    OBESITY_CLASS_2("Obesity class 2", "35.0 – under 40.0"),
    OBESITY_CLASS_3("Obesity class 3", "40.0 and above"),
}

/** Outcome of a BMI evaluation. Values are kept at engine precision. */
data class BmiResult(
    /** Unrounded BMI (kg/m²). */
    val bmi: BigDecimal,
    /** WHO adult category, or null for under-18s (classification does not apply). */
    val category: BmiCategory?,
    val isMinor: Boolean,
    /** Lower end of the healthy adult BMI band (18.5) for this height, in kg. */
    val healthyMinKg: BigDecimal,
    /** Upper end (exclusive) of the healthy adult BMI band (just under BMI 25) for this height, in kg. */
    val healthyMaxKg: BigDecimal,
    val notes: List<String>,
)

object BmiEngine {

    const val MIN_HEIGHT_M = 0.5    // 50 cm
    const val MAX_HEIGHT_M = 2.5    // 250 cm
    const val MIN_MASS_KG = 1.0
    const val MAX_MASS_KG = 500.0

    private val CTX = MathContext(34, RoundingMode.HALF_UP)
    private val B18_5 = BigDecimal("18.5")
    private val B25 = BigDecimal("25.0")
    private val B30 = BigDecimal("30.0")
    private val B35 = BigDecimal("35.0")
    private val B40 = BigDecimal("40.0")

    private const val WHO_NOTE =
        "WHO adult classification: underweight below 18.5, healthy range 18.5 – under 25.0, " +
            "overweight 25.0 – under 30.0, obesity class 1 at 30.0 – under 35.0, class 2 at 35.0 – under 40.0, " +
            "class 3 at 40.0 and above."

    private const val SCREENING_NOTE =
        "BMI is a screening measure based on height and mass only; it is not a diagnosis and " +
            "does not describe body composition."

    private const val MINOR_NOTE =
        "The adults-only weight classification does not apply to people under 18. BMI for " +
            "children and adolescents is interpreted against age- and sex-specific growth " +
            "charts, which this tool does not implement. The value shown is the same " +
            "height/mass relationship, without a category."

    /** Metric entry point. [heightM] and [massKg] are SI values. */
    fun compute(massKg: BigDecimal, heightM: BigDecimal, isMinor: Boolean = false): CalcResult<BmiResult> {
        validateMass(massKg)?.let { return errLocalized(ErrorKind.InvalidInput, it.message, it.key) }
        validateHeightDetail(heightM)?.let { return errLocalized(ErrorKind.InvalidInput, it.message, it.key) }

        val squared = heightM.multiply(heightM, CTX)
        val bmi = massKg.divide(squared, CTX)

        val category = if (isMinor) null else classifyAdult(bmi)
        val (minKg, maxKg) = healthyRange(heightM)

        val notes = buildList {
            if (isMinor) {
                add(MINOR_NOTE)
            } else {
                add(WHO_NOTE)
                category?.let { add("This value falls in the \"${it.label}\" band (${it.range}).") }
            }
            add(SCREENING_NOTE)
            add("Category boundaries are applied to the unrounded BMI.")
        }
        return ok(BmiResult(bmi, category, isMinor, minKg, maxKg, notes))
    }

    /**
     * Imperial entry point: mass in pounds, height as feet + inches.
     * BMI ≈ 703 × lb / in², computed by exact conversion (see [compute]).
     * Inches must be below 12; a value of 12 or more is rejected rather than
     * silently folded into the total height under a misleading label.
     */
    fun computeImperial(
        pounds: BigDecimal,
        feet: Int,
        inches: BigDecimal,
        isMinor: Boolean = false,
    ): CalcResult<BmiResult> {
        if (feet < 0 || inches.signum() < 0) {
            return errLocalized(
                ErrorKind.InvalidInput,
                "Height must be greater than zero",
                EngineErrorKeysHealth.BMI_HEIGHT_NOT_POSITIVE,
            )
        }
        if (inches >= BigDecimal(12)) {
            // Plain (unkeyed) error until the i18n companion key lands; see
            // the batch note. The height arithmetic would be correct for the
            // total inches, but "5 ft 20 in" does not mean what the label says.
            return errLocalized(
            ErrorKind.InvalidInput, "Inches must be less than 12",
            EngineErrorKeysHealth.BMI_INCHES_UNDER_TWELVE,
        )
        }
        val heightIn = BigDecimal(feet).multiply(BigDecimal(12)).add(inches, CTX)
        if (heightIn.signum() <= 0) {
            return errLocalized(
                ErrorKind.InvalidInput,
                "Height must be greater than zero",
                EngineErrorKeysHealth.BMI_HEIGHT_NOT_POSITIVE,
            )
        }
        val massKg = pounds.multiply(BigDecimal("0.45359237"), CTX)
        val heightM = heightIn.multiply(BigDecimal("0.0254"), CTX)
        return compute(massKg, heightM, isMinor)
    }

    /**
     * Healthy adult weight band (BMI 18.5 to under 25) for [heightM], in kg.
     * The upper value is the exclusive bound 25 × height×height, matching
     * [classifyAdult]: a BMI just under 25 is healthy weight.
     */
    fun healthyRange(heightM: BigDecimal): Pair<BigDecimal, BigDecimal> {
        // Fail loudly on heights [compute] would reject: squaring a negative
        // or zero height silently returned a plausible-looking band before.
        require(heightM.signum() > 0) { "Height must be greater than zero" }
        require(heightM >= BigDecimal(MIN_HEIGHT_M) && heightM <= BigDecimal(MAX_HEIGHT_M)) {
            "Height must be between 50 cm and 250 cm"
        }
        val squared = heightM.multiply(heightM, CTX)
        return squared.multiply(B18_5, CTX) to squared.multiply(B25, CTX)
    }

    /**
     * WHO adult category for [bmi], decided on the unrounded value against
     * the 18.5 / 25 / 30 / 35 / 40 boundaries. Rounding first would shift
     * every boundary by 0.05 (e.g. 24.96 would read as overweight and
     * 18.45 as healthy) and contradict [healthyRange].
     */
    fun classifyAdult(bmi: BigDecimal): BmiCategory {
        // A negative BMI has no category; fail loudly instead of reporting
        // the underweight band for it.
        require(bmi.signum() >= 0) { "BMI must not be negative" }
        return when {
            bmi < B18_5 -> BmiCategory.UNDERWEIGHT
            bmi < B25 -> BmiCategory.HEALTHY
            bmi < B30 -> BmiCategory.OVERWEIGHT
            bmi < B35 -> BmiCategory.OBESITY_CLASS_1
            bmi < B40 -> BmiCategory.OBESITY_CLASS_2
            else -> BmiCategory.OBESITY_CLASS_3
        }
    }

    /** Remaining validation for [healthyRange] callers that skip [compute]. */
    fun validateHeight(heightM: BigDecimal): String? = validateHeightDetail(heightM)?.message

    /**
     * Keyed form of [validateHeight]: keeps the English message byte-identical
     * while attaching the stable carrier key at the `CalcResult.Err` seam.
     */
    private fun validateHeightDetail(heightM: BigDecimal): HealthValidationMessage? = when {
        heightM.signum() <= 0 -> HealthValidationMessage(
            "Height must be greater than zero",
            EngineErrorKeysHealth.BMI_HEIGHT_NOT_POSITIVE,
        )
        heightM < BigDecimal(MIN_HEIGHT_M) || heightM > BigDecimal(MAX_HEIGHT_M) -> HealthValidationMessage(
            "Height must be between 50 cm and 250 cm",
            EngineErrorKeysHealth.BMI_HEIGHT_OUT_OF_RANGE,
        )
        else -> null
    }

    private fun validateMass(massKg: BigDecimal): HealthValidationMessage? = when {
        massKg.signum() <= 0 -> HealthValidationMessage(
            "Body mass must be greater than zero",
            EngineErrorKeysHealth.BMI_BODY_MASS_NOT_POSITIVE,
        )
        massKg < BigDecimal(MIN_MASS_KG) || massKg > BigDecimal(MAX_MASS_KG) -> HealthValidationMessage(
            "Body mass must be between 1 kg and 500 kg",
            EngineErrorKeysHealth.BMI_BODY_MASS_OUT_OF_RANGE,
        )
        else -> null
    }
}

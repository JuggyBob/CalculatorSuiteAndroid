package com.calcsuite.engine.health

import com.calcsuite.core.CalcResult
import com.calcsuite.core.EngineErrorKeysHealth
import com.calcsuite.core.ErrorKind
import com.calcsuite.core.errLocalized
import com.calcsuite.core.ok
import java.math.BigDecimal
import java.math.RoundingMode

/** The US Navy method has a separate regression for each formula variant. */
enum class FormulaVariant(val label: String) {
    MALE("Male (abdomen, neck, height)"),
    FEMALE("Female (waist, hip, neck, height)"),
}

/**
 * Which measurement set the variant uses (the screen labels this the
 * "formula variant"). The two regressions differ because the underlying
 * circumference measurements were fitted separately for men and women, whose
 * fat distribution patterns differ; the tool therefore asks for the variant
 * the formula was published for rather than inferring anything.
 */
data class BodyFatInput(
    val variant: FormulaVariant,
    val heightCm: BigDecimal,
    val neckCm: BigDecimal,
    /** Required for [FormulaVariant.MALE]. */
    val abdomenCm: BigDecimal? = null,
    /** Required for [FormulaVariant.FEMALE]. */
    val waistCm: BigDecimal? = null,
    /** Required for [FormulaVariant.FEMALE]. */
    val hipCm: BigDecimal? = null,
    /** Optional: enables the lean/fat mass split. */
    val bodyMassKg: BigDecimal? = null,
)

data class BodyFatResult(
    /** Reported estimate in percent, rounded to 0.1 pp (clamped at the floor). */
    val percent: BigDecimal,
    /** Unrounded finite, non-negative formula output before clamping. */
    val rawPercent: BigDecimal,
    /** True when the raw estimate fell below the reliable floor and was clamped. */
    val clamped: Boolean,
    val methodName: String,
    val limitations: List<String>,
    val fatMassKg: BigDecimal?,
    val leanMassKg: BigDecimal?,
    val notes: List<String>,
)

/**
 * US Navy circumference method (Hodgdon–Beckett regressions).
 *
 * Published constants (measurements in **inches**):
 * - men:   %BF = 86.010·log10(abdomen − neck) − 70.041·log10(height) + 36.76
 * - women: %BF = 163.205·log10(waist + hip − neck) − 97.684·log10(height) − 78.387
 *
 * The UI works in centimetres (metric version), so centimetre inputs are
 * converted to inches (1 in = 2.54 cm exactly) before the constants are
 * applied. Applying the constants to centimetre numerals would misplace the
 * logarithm and overstate the estimate by several percentage points.
 *
 * The estimate uses circumference measurements only: it carries a measurement
 * error of roughly ±3–4 percentage points and is not a diagnosis. Non-finite,
 * negative and greater-than-100% regression outputs are rejected before any
 * fat/lean mass decomposition.
 */
object BodyFatEngine {

    const val METHOD_NAME = "US Navy circumference method (Hodgdon–Beckett regressions)"

    /** Male floor below which the regression is not considered reliable. */
    val MIN_RELIABLE_PERCENT = BigDecimal("3.0")

    /**
     * Female floor below which the regression is not considered reliable.
     * Female essential fat is typically about 10-13%, so a female estimate
     * of e.g. 5% is in the same unreliable-extreme territory the male floor
     * flags, and clamping it to the 10% floor (with the extreme-value note)
     * is more honest than reporting it silently.
     */
    val MIN_RELIABLE_PERCENT_FEMALE = BigDecimal("10.0")

    private const val CM_PER_INCH = 2.54
    private val HUNDRED = BigDecimal("100")

    val LIMITATIONS: List<String> = listOf(
        "Circumference estimates carry a measurement error of roughly ±3–4 percentage points.",
        "Accuracy differs by sex, age and ethnicity; the regressions were fitted on specific populations.",
        "The formula is statistically unreliable at the extremes (very low or very high body fat).",
        "This estimate is informational and is not a diagnosis or medical assessment.",
    )

    /** Evaluates [input] with the US Navy method. All lengths are centimetres. */
    fun estimate(input: BodyFatInput): CalcResult<BodyFatResult> {
        if (input.heightCm.signum() <= 0) {
            return errLocalized(
                ErrorKind.InvalidInput,
                "Height must be greater than zero",
                EngineErrorKeysHealth.BODYFAT_HEIGHT_NOT_POSITIVE,
            )
        }
        if (input.neckCm.signum() <= 0) {
            return errLocalized(
                ErrorKind.InvalidInput,
                "Neck circumference must be greater than zero",
                EngineErrorKeysHealth.BODYFAT_NECK_NOT_POSITIVE,
            )
        }

        val raw: Double = when (input.variant) {
            FormulaVariant.MALE -> {
                val abdomen = input.abdomenCm
                    ?: return errLocalized(
                        ErrorKind.InvalidInput,
                        "The male formula needs an abdomen circumference",
                        EngineErrorKeysHealth.BODYFAT_MALE_ABDOMEN_MISSING,
                    )
                if (abdomen.signum() <= 0) {
                    return errLocalized(
                        ErrorKind.InvalidInput,
                        "Abdomen circumference must be greater than zero",
                        EngineErrorKeysHealth.BODYFAT_ABDOMEN_NOT_POSITIVE,
                    )
                }
                if (abdomen <= input.neckCm) {
                    return errLocalized(
                        ErrorKind.InvalidInput,
                        "Abdomen circumference must be greater than the neck circumference",
                        EngineErrorKeysHealth.BODYFAT_ABDOMEN_NOT_GREATER_THAN_NECK,
                    )
                }
                if (outOfPlausibleRange(input.heightCm, HEIGHT_MIN_CM, HEIGHT_MAX_CM) ||
                    outOfPlausibleRange(input.neckCm, NECK_MIN_CM, NECK_MAX_CM) ||
                    outOfPlausibleRange(abdomen, CIRCUMFERENCE_MIN_CM, CIRCUMFERENCE_MAX_CM)
                ) {
                    return measurementsOutOfRange()
                }
                malePercent(input.heightCm, input.neckCm, abdomen)
            }
            FormulaVariant.FEMALE -> {
                val waist = input.waistCm
                    ?: return errLocalized(
                        ErrorKind.InvalidInput,
                        "The female formula needs a waist circumference",
                        EngineErrorKeysHealth.BODYFAT_FEMALE_WAIST_MISSING,
                    )
                val hip = input.hipCm
                    ?: return errLocalized(
                        ErrorKind.InvalidInput,
                        "The female formula needs a hip circumference",
                        EngineErrorKeysHealth.BODYFAT_FEMALE_HIP_MISSING,
                    )
                if (waist.signum() <= 0) {
                    return errLocalized(
                        ErrorKind.InvalidInput,
                        "Waist circumference must be greater than zero",
                        EngineErrorKeysHealth.BODYFAT_WAIST_NOT_POSITIVE,
                    )
                }
                if (hip.signum() <= 0) {
                    return errLocalized(
                        ErrorKind.InvalidInput,
                        "Hip circumference must be greater than zero",
                        EngineErrorKeysHealth.BODYFAT_HIP_NOT_POSITIVE,
                    )
                }
                if (waist.add(hip) <= input.neckCm) {
                    return errLocalized(
                        ErrorKind.InvalidInput,
                        "Waist plus hip circumference must exceed the neck circumference",
                        EngineErrorKeysHealth.BODYFAT_WAIST_PLUS_HIP_NOT_GREATER_THAN_NECK,
                    )
                }
                if (outOfPlausibleRange(input.heightCm, HEIGHT_MIN_CM, HEIGHT_MAX_CM) ||
                    outOfPlausibleRange(input.neckCm, NECK_MIN_CM, NECK_MAX_CM) ||
                    outOfPlausibleRange(waist, CIRCUMFERENCE_MIN_CM, CIRCUMFERENCE_MAX_CM) ||
                    outOfPlausibleRange(hip, CIRCUMFERENCE_MIN_CM, CIRCUMFERENCE_MAX_CM)
                ) {
                    return measurementsOutOfRange()
                }
                femalePercent(input.heightCm, input.neckCm, waist, hip)
            }
        }

        // The regressions use Double maths; an out-of-range measurement can
        // overflow to +/-Infinity or produce NaN, which BigDecimal.valueOf
        // rejects with an exception. Report it as a domain error instead.
        if (!raw.isFinite()) {
            return errLocalized(
                ErrorKind.Domain,
                "Measurements are outside the supported range",
                EngineErrorKeysHealth.BODYFAT_MEASUREMENTS_OUT_OF_RANGE,
            )
        }
        val rawValue = BigDecimal.valueOf(raw)
        if (rawValue.signum() < 0 || rawValue > HUNDRED) {
            return errLocalized(
                ErrorKind.Domain,
                "Measurements are outside the supported range",
                EngineErrorKeysHealth.BODYFAT_MEASUREMENTS_OUT_OF_RANGE,
            )
        }
        val reliableFloor = if (input.variant == FormulaVariant.FEMALE) {
            MIN_RELIABLE_PERCENT_FEMALE
        } else {
            MIN_RELIABLE_PERCENT
        }
        val clamped = rawValue < reliableFloor
        val percent = (if (clamped) reliableFloor else rawValue).setScale(1, RoundingMode.HALF_UP)

        var fatMass: BigDecimal? = null
        var leanMass: BigDecimal? = null
        input.bodyMassKg?.let { mass ->
            if (mass.signum() <= 0) {
                return errLocalized(
                    ErrorKind.InvalidInput,
                    "Body mass must be greater than zero",
                    EngineErrorKeysHealth.BODYFAT_BODY_MASS_NOT_POSITIVE,
                )
            }
            if (mass < MASS_MIN_KG || mass > MASS_MAX_KG) {
                return measurementsOutOfRange()
            }
            fatMass = mass.multiply(percent).divide(BigDecimal("100"), java.math.MathContext.DECIMAL64)
                .setScale(2, RoundingMode.HALF_UP)
            leanMass = mass.subtract(fatMass!!).setScale(2, RoundingMode.HALF_UP)
        }

        val notes = buildList {
            add(
                "Published constants are defined for measurements in inches; centimetre inputs are " +
                    "converted (1 in = 2.54 cm) before the regression is evaluated.",
            )
            if (clamped) {
                add(
                    "The raw estimate (${rawValue.setScale(2, RoundingMode.HALF_UP)}%) fell below the " +
                        "formula's reliable floor and is reported as ${percent}%; the value is " +
                        "unreliable at this extreme.",
                )
            }
            if (input.bodyMassKg != null) {
                add("Lean and fat mass are derived from the estimated percentage and the supplied body mass.")
            }
        }
        return ok(
            BodyFatResult(
                percent = percent,
                rawPercent = rawValue,
                clamped = clamped,
                methodName = METHOD_NAME,
                limitations = LIMITATIONS,
                fatMassKg = fatMass,
                leanMassKg = leanMass,
                notes = notes,
            ),
        )
    }

    // Plausible human ranges for the regressions (generous, in the style of
    // BmiEngine's height/mass bounds). Values outside them are extrapolated
    // regressions, not estimates, and are refused with the same Domain error
    // as an out-of-range regression output — after the existing > 0 and
    // relational checks, whose messages those checks keep.
    private val HEIGHT_MIN_CM = BigDecimal("50")
    private val HEIGHT_MAX_CM = BigDecimal("250")
    private val NECK_MIN_CM = BigDecimal("20")
    private val NECK_MAX_CM = BigDecimal("80")
    private val CIRCUMFERENCE_MIN_CM = BigDecimal("30")
    private val CIRCUMFERENCE_MAX_CM = BigDecimal("300")
    private val MASS_MIN_KG = BigDecimal.ONE
    private val MASS_MAX_KG = BigDecimal("500")

    private fun outOfPlausibleRange(value: BigDecimal, min: BigDecimal, max: BigDecimal): Boolean =
        value < min || value > max

    private fun measurementsOutOfRange(): CalcResult<Nothing> = errLocalized(
        ErrorKind.Domain,
        "Measurements are outside the supported range",
        EngineErrorKeysHealth.BODYFAT_MEASUREMENTS_OUT_OF_RANGE,
    )

    /**
     * Male regression, centimetres in, percentage out.
     *
     * Precondition: all measurements positive with abdomen greater than
     * neck (the [estimate] entry point enforces this and the plausible
     * ranges above). Standalone callers violating it get a loud failure
     * instead of a NaN or negative-infinity "percentage".
     */
    fun malePercent(heightCm: BigDecimal, neckCm: BigDecimal, abdomenCm: BigDecimal): Double {
        require(heightCm.signum() > 0 && neckCm.signum() > 0 && abdomenCm.signum() > 0) {
            "Measurements must be greater than zero"
        }
        require(abdomenCm > neckCm) { "Abdomen circumference must be greater than the neck circumference" }
        val abdomenMinusNeck = (abdomenCm.toDouble() - neckCm.toDouble()) / CM_PER_INCH
        val heightIn = heightCm.toDouble() / CM_PER_INCH
        return 86.010 * Math.log10(abdomenMinusNeck) - 70.041 * Math.log10(heightIn) + 36.76
    }

    /**
     * Female regression, centimetres in, percentage out.
     *
     * Precondition: all measurements positive with waist plus hip greater
     * than neck (enforced by [estimate]); standalone callers violating it
     * get a loud failure instead of NaN or negative infinity.
     */
    fun femalePercent(
        heightCm: BigDecimal,
        neckCm: BigDecimal,
        waistCm: BigDecimal,
        hipCm: BigDecimal,
    ): Double {
        require(heightCm.signum() > 0 && neckCm.signum() > 0 && waistCm.signum() > 0 && hipCm.signum() > 0) {
            "Measurements must be greater than zero"
        }
        require(waistCm.add(hipCm) > neckCm) {
            "Waist plus hip circumference must exceed the neck circumference"
        }
        val waistPlusHipMinusNeck =
            (waistCm.toDouble() + hipCm.toDouble() - neckCm.toDouble()) / CM_PER_INCH
        val heightIn = heightCm.toDouble() / CM_PER_INCH
        return 163.205 * Math.log10(waistPlusHipMinusNeck) - 97.684 * Math.log10(heightIn) - 78.387
    }
}

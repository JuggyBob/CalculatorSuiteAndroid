package com.calcsuite.engine.electrical

import java.math.BigDecimal

/** The editable electrical value checked by the circuit engines. */
internal enum class CircuitValueProperty {
    RESISTANCE,
    VOLTAGE,
    CURRENT,
    CAPACITANCE,
    INDUCTANCE,
    POWER_RATING,
}

/**
 * One missing or invalid component value.
 *
 * [missing] distinguishes an unfinished circuit from a value that must be
 * corrected. The caller supplies the wording appropriate to validation or a
 * direct solver call; the mathematical rule is shared by both.
 */
internal data class CircuitValueIssue(
    val componentId: String,
    val label: String,
    val property: CircuitValueProperty,
    val missing: Boolean,
    val finite: Boolean,
    val validSign: Boolean,
)

/** Shared finite-number and positivity rules for the validator and DC solver. */
internal object CircuitValueValidator {
    fun issue(component: CircuitComponent): CircuitValueIssue? {
        fun check(
            property: CircuitValueProperty,
            value: BigDecimal?,
            required: Boolean = true,
            strictlyPositive: Boolean = false,
            nonnegative: Boolean = false,
        ): CircuitValueIssue? {
            if (value == null) {
                return if (required) {
                    issue(component, property, missing = true, finite = true, validSign = true)
                } else {
                    null
                }
            }
            val number = value.toDouble()
            val finite = number.isFinite()
            val validSign = when {
                strictlyPositive -> number > 0.0
                nonnegative -> number >= 0.0
                else -> true
            }
            if (finite && validSign) return null
            return issue(component, property, missing = false, finite = finite, validSign = validSign)
        }

        return when (component.kind) {
            ComponentKind.RESISTOR, ComponentKind.LAMP -> {
                check(
                    CircuitValueProperty.RESISTANCE,
                    component.resistance,
                    strictlyPositive = true,
                ) ?: check(
                    CircuitValueProperty.POWER_RATING,
                    component.powerRating,
                    required = false,
                    nonnegative = true,
                )
            }
            ComponentKind.VOLTAGE_SOURCE -> check(CircuitValueProperty.VOLTAGE, component.voltage)
            ComponentKind.CURRENT_SOURCE -> check(CircuitValueProperty.CURRENT, component.current)
            ComponentKind.CAPACITOR -> check(
                CircuitValueProperty.CAPACITANCE,
                component.capacitance,
                strictlyPositive = true,
            )
            ComponentKind.INDUCTOR -> check(
                CircuitValueProperty.INDUCTANCE,
                component.inductance,
                strictlyPositive = true,
            )
            ComponentKind.SWITCH,
            ComponentKind.GROUND,
            ComponentKind.AMMETER,
            ComponentKind.VOLTMETER,
            -> null
        }
    }

    private fun issue(
        component: CircuitComponent,
        property: CircuitValueProperty,
        missing: Boolean,
        finite: Boolean,
        validSign: Boolean,
    ) = CircuitValueIssue(
        componentId = component.id,
        label = component.label,
        property = property,
        missing = missing,
        finite = finite,
        validSign = validSign,
    )
}

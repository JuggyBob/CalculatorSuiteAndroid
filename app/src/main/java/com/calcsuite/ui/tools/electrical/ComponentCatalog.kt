package com.calcsuite.ui.tools.electrical

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.calcsuite.R
import com.calcsuite.core.Num
import com.calcsuite.engine.electrical.CircuitComponent
import com.calcsuite.engine.electrical.ComponentKind
import com.calcsuite.engine.electrical.ElectricalUnits
import java.math.BigDecimal

/** The editable property families exposed by the catalog. */
enum class ComponentFieldId { LABEL, RESISTANCE, VOLTAGE, CURRENT, SWITCH, CAPACITANCE, INDUCTANCE, POWER_RATING }

/** A localized field and its pure validation/default contract. */
data class ComponentField(
    val id: ComponentFieldId,
    @StringRes val labelRes: Int,
    val unitSymbol: String? = null,
    val required: Boolean = false,
    val strictlyPositive: Boolean = false,
    val nonNegative: Boolean = false,
    val defaultValue: BigDecimal? = null,
)

/** Localized educational metadata for one component kind. */
data class ComponentInfo(
    @StringRes val titleRes: Int,
    @StringRes val shortLabelRes: Int,
    @StringRes val definitionRes: Int,
    @StringRes val useRes: Int,
    @StringRes val terminalsRes: Int,
    @StringRes val dcBehaviorRes: Int,
    val formula: String,
    @StringRes val tipRes: Int,
    @StringRes val limitationRes: Int,
    @StringRes val exampleCaptionRes: Int,
)

/** All UI metadata and defaults for a kind. */
data class ComponentMetadata(
    val kind: ComponentKind,
    val info: ComponentInfo,
    val fields: List<ComponentField>,
)

/** One numeric field as shown in the property sheet. */
data class ComponentFieldDraft(val text: String = "", val prefixId: String = "none")

/** A complete property draft. Blank required numbers are invalid on apply (16-F18); blank optional numbers stay null. */
data class ComponentDraft(
    val label: String,
    val switchClosed: Boolean,
    val values: Map<ComponentFieldId, ComponentFieldDraft>,
) {
    companion object {
        fun from(component: CircuitComponent): ComponentDraft = ComponentDraft(
            label = component.label,
            switchClosed = component.switchClosed,
            values = mapOf(
                ComponentFieldId.RESISTANCE to field(component.resistance),
                ComponentFieldId.VOLTAGE to field(component.voltage),
                ComponentFieldId.CURRENT to field(component.current),
                ComponentFieldId.CAPACITANCE to field(component.capacitance),
                ComponentFieldId.INDUCTANCE to field(component.inductance),
                ComponentFieldId.POWER_RATING to field(component.powerRating),
            ),
        )

        private fun field(value: BigDecimal?): ComponentFieldDraft {
            if (value == null) return ComponentFieldDraft()
            val prefix = ComponentCatalog.readablePrefix(value)
            return ComponentFieldDraft(
                text = value.scaleByPowerOfTen(-prefix.exponent).stripTrailingZeros().toPlainString(),
                prefixId = prefix.id,
            )
        }
    }
}

/** Result of validating and applying a property draft. */
sealed interface ComponentDraftResult {
    data class Valid(val component: CircuitComponent) : ComponentDraftResult

    /**
     * Every invalid field found (16-F18), not just the first: the sheet
     * shows each field's own error, so fixing one no longer uncovers the
     * next one invisibly. The field/messageRes accessors keep the first
     * error for callers that only need one.
     */
    data class Invalid(val errors: List<Pair<ComponentFieldId, Int>>) : ComponentDraftResult {
        constructor(field: ComponentFieldId, @StringRes messageRes: Int) : this(listOf(field to messageRes))

        val field: ComponentFieldId get() = errors.first().first
        val messageRes: Int get() = errors.first().second
    }
}

/** Single source of truth for names, fields, defaults, validation and info copy. */
object ComponentCatalog {
    fun metadata(kind: ComponentKind): ComponentMetadata = when (kind) {
        ComponentKind.RESISTOR -> ComponentMetadata(
            kind,
            ComponentInfo(
                R.string.electrical_component_resistor_title,
                R.string.electrical_component_resistor_short,
                R.string.electrical_component_resistor_definition,
                R.string.electrical_component_resistor_use,
                R.string.electrical_component_resistor_terminals,
                R.string.electrical_component_resistor_dc,
                "V = I R; P = V I = I² R = V² / R",
                R.string.electrical_component_resistor_tip,
                R.string.electrical_component_resistor_limitation,
                R.string.electrical_component_resistor_example,
            ),
            listOf(
                ComponentField(ComponentFieldId.LABEL, R.string.electrical_field_label, required = true),
                ComponentField(ComponentFieldId.RESISTANCE, R.string.electrical_field_resistance, "Ω", required = true, strictlyPositive = true, defaultValue = BigDecimal("100")),
                ComponentField(ComponentFieldId.POWER_RATING, R.string.electrical_field_power_rating, "W", nonNegative = true),
            ),
        )
        ComponentKind.VOLTAGE_SOURCE -> ComponentMetadata(
            kind,
            ComponentInfo(
                R.string.electrical_component_voltage_source_title,
                R.string.electrical_component_voltage_source_short,
                R.string.electrical_component_voltage_source_definition,
                R.string.electrical_component_voltage_source_use,
                R.string.electrical_component_voltage_source_terminals,
                R.string.electrical_component_voltage_source_dc,
                "V = Vₛ; P = V I",
                R.string.electrical_component_voltage_source_tip,
                R.string.electrical_component_voltage_source_limitation,
                R.string.electrical_component_voltage_source_example,
            ),
            listOf(
                ComponentField(ComponentFieldId.LABEL, R.string.electrical_field_label, required = true),
                ComponentField(ComponentFieldId.VOLTAGE, R.string.electrical_field_voltage, "V", required = true, defaultValue = BigDecimal("12")),
            ),
        )
        ComponentKind.CURRENT_SOURCE -> ComponentMetadata(
            kind,
            ComponentInfo(
                R.string.electrical_component_current_source_title,
                R.string.electrical_component_current_source_short,
                R.string.electrical_component_current_source_definition,
                R.string.electrical_component_current_source_use,
                R.string.electrical_component_current_source_terminals,
                R.string.electrical_component_current_source_dc,
                "I = Iₛ; P = V I",
                R.string.electrical_component_current_source_tip,
                R.string.electrical_component_current_source_limitation,
                R.string.electrical_component_current_source_example,
            ),
            listOf(
                ComponentField(ComponentFieldId.LABEL, R.string.electrical_field_label, required = true),
                ComponentField(ComponentFieldId.CURRENT, R.string.electrical_field_current, "A", required = true, defaultValue = BigDecimal("0.1")),
            ),
        )
        ComponentKind.SWITCH -> ComponentMetadata(
            kind,
            ComponentInfo(
                R.string.electrical_component_switch_title,
                R.string.electrical_component_switch_short,
                R.string.electrical_component_switch_definition,
                R.string.electrical_component_switch_use,
                R.string.electrical_component_switch_terminals,
                R.string.electrical_component_switch_dc,
                "Closed: V = 0; Open: I = 0",
                R.string.electrical_component_switch_tip,
                R.string.electrical_component_switch_limitation,
                R.string.electrical_component_switch_example,
            ),
            listOf(
                ComponentField(ComponentFieldId.LABEL, R.string.electrical_field_label, required = true),
                ComponentField(ComponentFieldId.SWITCH, R.string.electrical_field_switch),
            ),
        )
        ComponentKind.GROUND -> ComponentMetadata(
            kind,
            ComponentInfo(
                R.string.electrical_component_ground_title,
                R.string.electrical_component_ground_short,
                R.string.electrical_component_ground_definition,
                R.string.electrical_component_ground_use,
                R.string.electrical_component_ground_terminals,
                R.string.electrical_component_ground_dc,
                "V = 0 reference",
                R.string.electrical_component_ground_tip,
                R.string.electrical_component_ground_limitation,
                R.string.electrical_component_ground_example,
            ),
            listOf(ComponentField(ComponentFieldId.LABEL, R.string.electrical_field_label, required = true)),
        )
        ComponentKind.CAPACITOR -> ComponentMetadata(
            kind,
            ComponentInfo(
                R.string.electrical_component_capacitor_title,
                R.string.electrical_component_capacitor_short,
                R.string.electrical_component_capacitor_definition,
                R.string.electrical_component_capacitor_use,
                R.string.electrical_component_capacitor_terminals,
                R.string.electrical_component_capacitor_dc,
                "Q = C V; E = ½ C V²",
                R.string.electrical_component_capacitor_tip,
                R.string.electrical_component_capacitor_limitation,
                R.string.electrical_component_capacitor_example,
            ),
            listOf(
                ComponentField(ComponentFieldId.LABEL, R.string.electrical_field_label, required = true),
                ComponentField(ComponentFieldId.CAPACITANCE, R.string.electrical_field_capacitance, "F", required = true, strictlyPositive = true, defaultValue = BigDecimal("0.0001")),
            ),
        )
        ComponentKind.INDUCTOR -> ComponentMetadata(
            kind,
            ComponentInfo(
                R.string.electrical_component_inductor_title,
                R.string.electrical_component_inductor_short,
                R.string.electrical_component_inductor_definition,
                R.string.electrical_component_inductor_use,
                R.string.electrical_component_inductor_terminals,
                R.string.electrical_component_inductor_dc,
                "v = L di/dt; steady state: V = 0",
                R.string.electrical_component_inductor_tip,
                R.string.electrical_component_inductor_limitation,
                R.string.electrical_component_inductor_example,
            ),
            listOf(
                ComponentField(ComponentFieldId.LABEL, R.string.electrical_field_label, required = true),
                ComponentField(ComponentFieldId.INDUCTANCE, R.string.electrical_field_inductance, "H", required = true, strictlyPositive = true, defaultValue = BigDecimal("0.01")),
            ),
        )
        ComponentKind.AMMETER -> ComponentMetadata(
            kind,
            ComponentInfo(
                R.string.electrical_component_ammeter_title,
                R.string.electrical_component_ammeter_short,
                R.string.electrical_component_ammeter_definition,
                R.string.electrical_component_ammeter_use,
                R.string.electrical_component_ammeter_terminals,
                R.string.electrical_component_ammeter_dc,
                "Ideal meter: V = 0; displays branch I",
                R.string.electrical_component_ammeter_tip,
                R.string.electrical_component_ammeter_limitation,
                R.string.electrical_component_ammeter_example,
            ),
            listOf(ComponentField(ComponentFieldId.LABEL, R.string.electrical_field_label, required = true)),
        )
        ComponentKind.VOLTMETER -> ComponentMetadata(
            kind,
            ComponentInfo(
                R.string.electrical_component_voltmeter_title,
                R.string.electrical_component_voltmeter_short,
                R.string.electrical_component_voltmeter_definition,
                R.string.electrical_component_voltmeter_use,
                R.string.electrical_component_voltmeter_terminals,
                R.string.electrical_component_voltmeter_dc,
                "Ideal meter: I = 0; displays terminal V",
                R.string.electrical_component_voltmeter_tip,
                R.string.electrical_component_voltmeter_limitation,
                R.string.electrical_component_voltmeter_example,
            ),
            listOf(ComponentField(ComponentFieldId.LABEL, R.string.electrical_field_label, required = true)),
        )
        ComponentKind.LAMP -> ComponentMetadata(
            kind,
            ComponentInfo(
                R.string.electrical_component_lamp_title,
                R.string.electrical_component_lamp_short,
                R.string.electrical_component_lamp_definition,
                R.string.electrical_component_lamp_use,
                R.string.electrical_component_lamp_terminals,
                R.string.electrical_component_lamp_dc,
                "V = I R; P = V I",
                R.string.electrical_component_lamp_tip,
                R.string.electrical_component_lamp_limitation,
                R.string.electrical_component_lamp_example,
            ),
            listOf(
                ComponentField(ComponentFieldId.LABEL, R.string.electrical_field_label, required = true),
                ComponentField(ComponentFieldId.RESISTANCE, R.string.electrical_field_resistance, "Ω", required = true, strictlyPositive = true, defaultValue = BigDecimal("120")),
                ComponentField(ComponentFieldId.POWER_RATING, R.string.electrical_field_power_rating, "W", nonNegative = true),
            ),
        )
    }

    /** A new component with catalog defaults, snapped by the editor command. */
    fun defaultComponent(kind: ComponentKind, id: String, label: String, x: Double, y: Double): CircuitComponent {
        val defaults = metadata(kind).fields.associate { it.id to it.defaultValue }
        return CircuitComponent(
            id = id,
            kind = kind,
            label = label,
            x = x,
            y = y,
            resistance = defaults[ComponentFieldId.RESISTANCE],
            voltage = defaults[ComponentFieldId.VOLTAGE],
            current = defaults[ComponentFieldId.CURRENT],
            capacitance = defaults[ComponentFieldId.CAPACITANCE],
            inductance = defaults[ComponentFieldId.INDUCTANCE],
            powerRating = defaults[ComponentFieldId.POWER_RATING],
        )
    }

    /** Validate a draft and convert every SI-prefixed value back to base units. */
    fun apply(
        component: CircuitComponent,
        draft: ComponentDraft,
        existingSameKindLabels: List<String>,
    ): ComponentDraftResult {
        // 16-F18: collect every field error instead of returning on the
        // first, and enforce the required flag: blanking a required value
        // used to apply silently and leave the part unvalued, unwarned.
        val errors = mutableListOf<Pair<ComponentFieldId, Int>>()
        if (draft.label.isBlank()) {
            errors += ComponentFieldId.LABEL to R.string.electrical_error_label_blank
        } else if (existingSameKindLabels.any { it.equals(draft.label.trim(), ignoreCase = true) }) {
            errors += ComponentFieldId.LABEL to R.string.electrical_error_label_duplicate
        }
        val parsed = mutableMapOf<ComponentFieldId, BigDecimal?>()
        for (field in metadata(component.kind).fields) {
            if (field.id == ComponentFieldId.LABEL || field.id == ComponentFieldId.SWITCH) continue
            val fieldDraft = draft.values[field.id] ?: ComponentFieldDraft()
            if (fieldDraft.text.isBlank()) {
                if (field.required) {
                    errors += field.id to R.string.electrical_error_number
                } else {
                    parsed[field.id] = null
                }
                continue
            }
            val number = Num.parseOrNull(fieldDraft.text)
            if (number == null || !number.toDouble().isFinite()) {
                errors += field.id to R.string.electrical_error_number
                continue
            }
            if (field.strictlyPositive && number.signum() <= 0) {
                errors += field.id to R.string.electrical_error_positive
                continue
            }
            if (field.nonNegative && number.signum() < 0) {
                errors += field.id to R.string.electrical_error_nonnegative
                continue
            }
            parsed[field.id] = ElectricalUnits.toBase(number, fieldDraft.prefixId)
        }
        if (errors.isNotEmpty()) return ComponentDraftResult.Invalid(errors)
        return ComponentDraftResult.Valid(
            component.copy(
                label = draft.label.trim(),
                switchClosed = draft.switchClosed,
                resistance = parsed[ComponentFieldId.RESISTANCE],
                voltage = parsed[ComponentFieldId.VOLTAGE],
                current = parsed[ComponentFieldId.CURRENT],
                capacitance = parsed[ComponentFieldId.CAPACITANCE],
                inductance = parsed[ComponentFieldId.INDUCTANCE],
                powerRating = parsed[ComponentFieldId.POWER_RATING],
            ),
        )
    }

    internal fun readablePrefix(value: BigDecimal): ElectricalUnits.Prefix {
        val magnitude = value.abs()
        if (magnitude.signum() == 0) return ElectricalUnits.prefix("none")
        return ElectricalUnits.prefixes.lastOrNull { magnitude.scaleByPowerOfTen(-it.exponent) >= BigDecimal.ONE }
            ?: ElectricalUnits.prefix("pico")
    }

    internal fun formatSi(value: BigDecimal?, symbol: String): String? {
        value ?: return null
        if (value.signum() == 0) return "0 $symbol"
        val prefix = readablePrefix(value)
        val scaled = value.scaleByPowerOfTen(-prefix.exponent).stripTrailingZeros().toPlainString()
        return "$scaled ${prefix.symbol}$symbol"
    }
}

/** Localized value labels used by both preview and editor renderers. */
@Composable
fun rememberCircuitValueLabels(circuit: com.calcsuite.engine.electrical.Circuit): Map<String, String> = buildMap {
    for (component in circuit.components) {
        val closed = stringResource(if (component.switchClosed) R.string.tools_electrical_switch_closed else R.string.tools_electrical_switch_open)
        val value = when (component.kind) {
            ComponentKind.RESISTOR -> ComponentCatalog.run { formatSi(component.resistance, "Ω") }
            ComponentKind.LAMP -> ComponentCatalog.run { formatSi(component.resistance, "Ω") }
            ComponentKind.VOLTAGE_SOURCE -> ComponentCatalog.run { formatSi(component.voltage, "V") }
            ComponentKind.CURRENT_SOURCE -> ComponentCatalog.run { formatSi(component.current, "A") }
            ComponentKind.CAPACITOR -> ComponentCatalog.run { formatSi(component.capacitance, "F") }
            ComponentKind.INDUCTOR -> ComponentCatalog.run { formatSi(component.inductance, "H") }
            ComponentKind.SWITCH -> closed
            else -> null
        }
        if (value != null) put(component.id, value)
    }
}

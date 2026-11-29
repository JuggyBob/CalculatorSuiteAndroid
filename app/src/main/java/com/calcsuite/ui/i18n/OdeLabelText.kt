package com.calcsuite.ui.i18n

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.calcsuite.R
import com.calcsuite.engine.calculus.ode.NumericalMethod
import com.calcsuite.engine.calculus.ode.OdeClassification
import com.calcsuite.engine.calculus.ode.OdeMethod
import com.calcsuite.engine.calculus.ode.SolveMode

/**
 * Localized names for the ODE modes and methods.
 *
 * The engine enums keep their canonical English `label`, `fullLabel` and
 * `description` for JVM tests and for explanation bodies built by the engine.
 * Only Compose call sites that show these names as UI labels use these
 * resolvers, exactly as [odeOrderText] does for the order words.
 */

@Composable
fun odeModeLabel(mode: SolveMode): String = when (mode) {
    SolveMode.SYMBOLIC -> stringResource(R.string.tools_calculus_ode_mode_tab_symbolic)
    SolveMode.INITIAL_VALUE -> stringResource(R.string.tools_calculus_ode_mode_tab_initial)
    SolveMode.NUMERICAL -> stringResource(R.string.tools_calculus_ode_mode_tab_numerical)
}

@Composable
fun odeModeFullLabel(mode: SolveMode): String = when (mode) {
    SolveMode.SYMBOLIC -> stringResource(R.string.tools_calculus_ode_mode_full_symbolic)
    SolveMode.INITIAL_VALUE -> stringResource(R.string.tools_calculus_ode_mode_full_initial)
    SolveMode.NUMERICAL -> stringResource(R.string.tools_calculus_ode_mode_full_numerical)
}

@Composable
fun odeMethodLabel(method: OdeMethod): String = when (method) {
    OdeMethod.SEPARABLE -> stringResource(R.string.tools_calculus_ode_method_separable)
    OdeMethod.FIRST_ORDER_LINEAR -> stringResource(R.string.tools_calculus_ode_method_first_order_linear)
    OdeMethod.CONSTANT_COEFFICIENT -> stringResource(R.string.tools_calculus_ode_method_constant_coefficient)
    OdeMethod.EXACT -> stringResource(R.string.tools_calculus_ode_method_exact)
    OdeMethod.HOMOGENEOUS -> stringResource(R.string.tools_calculus_ode_method_homogeneous)
    OdeMethod.NUMERICAL -> stringResource(R.string.tools_calculus_ode_method_numerical)
}

@Composable
fun odeNumericalMethodLabel(method: NumericalMethod): String = when (method) {
    NumericalMethod.EULER -> stringResource(R.string.tools_calculus_ode_numerical_method_euler)
    NumericalMethod.HEUN -> stringResource(R.string.tools_calculus_ode_numerical_method_heun)
    NumericalMethod.RK4 -> stringResource(R.string.tools_calculus_ode_numerical_method_rk4)
}

@Composable
fun odeNumericalMethodDescription(method: NumericalMethod): String = when (method) {
    NumericalMethod.EULER -> stringResource(R.string.tools_calculus_ode_numerical_method_desc_euler)
    NumericalMethod.HEUN -> stringResource(R.string.tools_calculus_ode_numerical_method_desc_heun)
    NumericalMethod.RK4 -> stringResource(R.string.tools_calculus_ode_numerical_method_desc_rk4)
}

/**
 * The classification sentence the engine builds from the same flags. Each
 * optional clause is translated on its own and injected into one template, so
 * the composition can be reordered by a translator without changing the
 * canonical English engine text.
 */
@Composable
fun odeClassificationSummary(c: OdeClassification): String {
    val linear = if (c.isFirstOrderLinear) {
        stringResource(R.string.tools_calculus_ode_classification_linear)
    } else {
        ""
    }
    val homogeneous = if (c.isHomogeneous) {
        stringResource(R.string.tools_calculus_ode_classification_no_forcing)
    } else {
        ""
    }
    val rhs = if (c.order >= 1 && !c.isFirstOrderLinear && !c.isLinear) {
        stringResource(R.string.tools_calculus_ode_classification_not_linear)
    } else {
        stringResource(R.string.tools_calculus_ode_classification_period)
    }
    return stringResource(
        R.string.tools_calculus_ode_classification_summary,
        odeOrderText(c.order), linear, homogeneous, rhs,
    )
}

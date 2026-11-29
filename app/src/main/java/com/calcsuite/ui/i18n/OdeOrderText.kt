package com.calcsuite.ui.i18n

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.calcsuite.R

/**
 * The order word shown in ODE result rows and condition labels.
 *
 * The engine keeps returning its canonical English `orderText` for its own
 * messages; only Compose call sites that inject the word into a translated
 * resource use this resolver, so JVM engine tests stay unchanged.
 */
@Composable
fun odeOrderText(order: Int): String = when (order) {
    1 -> stringResource(R.string.tools_calculus_order_first)
    2 -> stringResource(R.string.tools_calculus_order_second)
    3 -> stringResource(R.string.tools_calculus_order_third)
    4 -> stringResource(R.string.tools_calculus_order_fourth)
    else -> stringResource(R.string.tools_calculus_order_nth, order)
}

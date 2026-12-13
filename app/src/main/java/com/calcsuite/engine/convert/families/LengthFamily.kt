package com.calcsuite.engine.convert.families

import com.calcsuite.engine.convert.UnitFamily
import com.calcsuite.engine.convert.UnitFamily.Companion.CTX
import com.calcsuite.engine.convert.bd
import com.calcsuite.expr.Consts
import com.calcsuite.engine.convert.linear
import com.calcsuite.engine.convert.pow10

/**
 * Length. Base unit: metre (exact definitions).
 * 1 in = 25.4 mm, 1 ft = 12 in, 1 yd = 3 ft, 1 mile = 5280 ft,
 * 1 nautical mile = 1852 m (exact).
 */
/** 1 parsec = 648000/π au, computed at working precision (…672.789… m, not rounded to …673). */
private val PARSEC_IN_M = bd("648000").divide(Consts.PI, CTX).multiply(bd("149597870700"), CTX)

val LengthFamily = UnitFamily(
    id = "length",
    name = "Length",
    baseUnitId = "m",
    units = listOf(
        linear("pm", "Picometres", "pm", pow10(-12), "Metric (SI)"),
        linear("angstrom", "Ångströms", "Å", pow10(-10), "Metric (SI)"),
        linear("nm", "Nanometres", "nm", pow10(-9), "Metric (SI)"),
        linear("um", "Micrometres", "µm", pow10(-6), "Metric (SI)"),
        linear("mm", "Millimetres", "mm", pow10(-3), "Metric (SI)"),
        linear("cm", "Centimetres", "cm", pow10(-2), "Metric (SI)"),
        linear("dm", "Decimetres", "dm", bd("0.1"), "Metric (SI)"),
        linear("m", "Metres", "m", bd("1"), "Metric (SI)"),
        linear("km", "Kilometres", "km", bd("1000"), "Metric (SI)"),
        linear("in", "Inches", "in", bd("0.0254"), "Imperial / US"),
        linear("ft", "Feet", "ft", bd("0.3048"), "Imperial / US"),
        linear("yd", "Yards", "yd", bd("0.9144"), "Imperial / US"),
        linear("mi", "Miles", "mi", bd("1609.344"), "Imperial / US"),
        linear("nmi", "Nautical miles", "nmi", bd("1852"), "Marine / aviation"),
        linear("au", "Astronomical units", "au", bd("149597870700"), "Astronomy"),
        linear("ly", "Light years", "ly", bd("9460730472580800"), "Astronomy"),
        linear("pc", "Parsecs", "pc", PARSEC_IN_M, "Astronomy"),
    ),
    notes = listOf(
        "1 inch = 25.4 mm exactly; 1 nautical mile = 1852 m exactly.",
        "Astronomical units, light years and parsecs use IAU 2012 exact definitions.",
    ),
)

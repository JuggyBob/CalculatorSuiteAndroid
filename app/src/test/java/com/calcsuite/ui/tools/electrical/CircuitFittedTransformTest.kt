package com.calcsuite.ui.tools.electrical

import com.calcsuite.engine.electrical.Circuit
import com.calcsuite.engine.electrical.CircuitComponent
import com.calcsuite.engine.electrical.CircuitGeometry
import com.calcsuite.engine.electrical.CircuitPoint
import com.calcsuite.engine.electrical.ComponentKind
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Pins the fit maths in fittedCircuitTransform.
 *
 * CanvasTransform.zoom is world units per pixel: screen() divides by it,
 * world() multiplies by it, and the editor pinch/pan/saver all store it in
 * those units. Fitting therefore needs span/usable (world per pixel), never
 * usable/span. An unrotated resistor's bounds are COMPONENT_WIDTH x
 * COMPONENT_HEIGHT centred on its position, which gives the spans below.
 */
class CircuitFittedTransformTest {

    private fun resistor(id: String, x: Double, y: Double) = CircuitComponent(
        id = id,
        kind = ComponentKind.RESISTOR,
        label = id,
        x = x,
        y = y,
        resistance = java.math.BigDecimal("100"),
    )

    private fun fit(circuit: Circuit, width: Float, height: Float, padding: Float) =
        fittedCircuitTransform(circuit, width, height, padding, routes = emptyMap<String, List<CircuitPoint>>())

    @Test fun widerThanTallContentFillsTheUsableWidthOnASquareCanvas() {
        // Centres 310 apart plus one component width: spanX 400, spanY 44 (floored to 80).
        val circuit = Circuit(components = listOf(resistor("R1", 0.0, 0.0), resistor("R2", 310.0, 0.0)))
        val transform = fit(circuit, 400f, 400f, padding = 36f)

        assertEquals("zoom is span/usable in world-per-pixel units", 400.0 / 328.0, transform.zoom, 1e-9)
        val left = -CircuitGeometry.COMPONENT_WIDTH / 2
        val right = 310.0 + CircuitGeometry.COMPONENT_WIDTH / 2
        assertEquals("left edge lands on the padding", 36f, transform.screen(left, 0.0).x, 0.01f)
        assertEquals("right edge lands width-padding from the edge", 364f, transform.screen(right, 0.0).x, 0.01f)
    }

    @Test fun tallerThanWideContentFillsTheUsableHeightOnASquareCanvas() {
        // The reported example scaled up: a 230-unit tall circuit in a 770px
        // preview with 30px padding must fill 710px, not render at ~75px.
        val circuit = Circuit(components = listOf(resistor("R1", 0.0, 0.0), resistor("R2", 0.0, 186.0)))
        val transform = fit(circuit, 770f, 770f, padding = 30f)

        assertEquals(230.0 / 710.0, transform.zoom, 1e-9)
        val minY = -CircuitGeometry.COMPONENT_HEIGHT / 2
        val maxY = 186.0 + CircuitGeometry.COMPONENT_HEIGHT / 2
        // World Y is inverted on screen: the largest world Y is the screen top.
        assertEquals("top lands on the padding", 30f, transform.screen(0.0, maxY).y, 0.01f)
        assertEquals("bottom lands height-padding from the edge", 740f, transform.screen(0.0, minY).y, 0.01f)
    }

    @Test fun fittedCircuitIsCentredAtTheCanvasCentre() {
        val circuit = Circuit(components = listOf(resistor("R1", 100.0, 50.0), resistor("R2", 410.0, 50.0)))
        val transform = fit(circuit, 600f, 400f, padding = 40f)

        val left = 100.0 - CircuitGeometry.COMPONENT_WIDTH / 2
        val right = 410.0 + CircuitGeometry.COMPONENT_WIDTH / 2
        assertEquals("centreX is the bounds midpoint", (left + right) / 2, transform.centreX, 1e-9)
        assertEquals("centreY is the bounds midpoint", 50.0, transform.centreY, 1e-9)
        val centre = transform.screen(transform.centreX, transform.centreY)
        assertEquals("the fitted centre lands on the canvas centre X", 300f, centre.x, 0.01f)
        assertEquals("the fitted centre lands on the canvas centre Y", 200f, centre.y, 0.01f)
        assertEquals(40f, transform.screen(left, 50.0).x, 0.01f)
        assertEquals(560f, transform.screen(right, 50.0).x, 0.01f)
    }

    @Test fun aCircuitLargerThanTheCanvasFitsInsteadOfOverflowing() {
        // Span 3000 on a 1000px usable canvas. The inverted zoom rendered this
        // at 3000^2/1000 = 9000px; the fitted zoom must render exactly 1000px.
        val circuit = Circuit(components = listOf(resistor("R1", 0.0, 0.0), resistor("R2", 2910.0, 0.0)))
        val transform = fit(circuit, 1072f, 1072f, padding = 36f)

        assertEquals(3000.0 / 1000.0, transform.zoom, 1e-9)
        val left = -CircuitGeometry.COMPONENT_WIDTH / 2
        val right = 2910.0 + CircuitGeometry.COMPONENT_WIDTH / 2
        assertEquals(36f, transform.screen(left, 0.0).x, 0.01f)
        assertEquals(1036f, transform.screen(right, 0.0).x, 0.01f)
    }

    @Test fun zoomStaysInsideTheEditorPinchAndSaverRange() {
        // The pinch gesture and the saver both clamp zoom to 0.03..4.0
        // (CircuitCanvas pinch, CircuitEditorSaver restore); Fit must agree, or
        // a fitted editor would be silently re-clamped on the next pinch/save.
        val huge = Circuit(components = listOf(resistor("R1", 0.0, 0.0), resistor("R2", 5910.0, 0.0)))
        assertEquals("span 6000 needs zoom 6.0, clamped to the editor maximum", 4.0, fit(huge, 1072f, 1072f, 36f).zoom, 1e-9)

        val tiny = Circuit(components = listOf(resistor("R1", 0.0, 0.0)))
        assertEquals("span 90 on 3928 usable px needs zoom ~0.023, clamped to the editor minimum", 0.03, fit(tiny, 4000f, 4000f, 36f).zoom, 1e-9)
    }

    @Test fun anEmptyCircuitUsesTheDefaultTransform() {
        val transform = fit(Circuit(), 400f, 300f, padding = 36f)

        assertEquals(0.0, transform.centreX, 1e-9)
        assertEquals(0.0, transform.centreY, 1e-9)
        assertEquals("same zoom as the zero-size fallback at the top of fittedCircuitTransform", 1.0, transform.zoom, 1e-9)
    }
}

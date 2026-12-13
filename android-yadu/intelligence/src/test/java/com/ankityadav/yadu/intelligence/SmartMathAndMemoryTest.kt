package com.ankityadav.yadu.intelligence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class SmartMathAndMemoryTest {

    @Test
    fun percentagesAndFractionsWorkOffline() {
        val pct = SmartMathEngine.solve("15% of 240")
        assertNotNull(pct)
        assertEquals("percentage", pct?.category)
        assertEquals("36", pct?.shortAnswer)

        val frac = SmartMathEngine.solve("1/2 + 3/4")
        assertNotNull(frac)
        assertEquals("fraction", frac?.category)
        assertEquals("5/4 (1.25)", frac?.shortAnswer)
    }

    @Test
    fun algebraAndCalculusWorkDeterministically() {
        val lin = SmartMathEngine.solve("Solve 2x + 5 = 15")
        assertEquals("x = 5", lin?.shortAnswer)

        val quad = SmartMathEngine.solve("x^2 - 5x + 6 = 0")
        assertEquals("x = 3, 2", quad?.shortAnswer)

        val deriv = SmartMathEngine.solve("d/dx(x^3 + 2x)")
        assertEquals("3x^2 + 2", deriv?.shortAnswer)

        val integral = SmartMathEngine.solve("integral 0 to 2 of 3x^2")
        assertEquals("8", integral?.shortAnswer)
    }

    @Test
    fun unitConversionIsAccurate() {
        assertEquals("5.0 GB is 5120 MB", SmartMathEngine.convertUnits("5 gb to mb"))
        assertEquals("100.0°C is 212.0°F", SmartMathEngine.convertUnits("100 c to f"))
    }
}

package com.ctools.itsnomy.calculator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CalculatorEngineTest {
    private fun assertValue(expression: String, expected: Double, degrees: Boolean = true) {
        val result = CalculatorEngine.evaluate(expression, degrees)
        assertTrue("$expression (degrees=$degrees): $result", result is CalculatorEngine.EvalResult.Success)
        assertEquals(expression, expected, (result as CalculatorEngine.EvalResult.Success).value, 1e-10)
    }

    @Test fun asinReturnsDistinctAnglesInDegrees() {
        listOf(-1.0 to -90.0, -0.5 to -30.0, 0.0 to 0.0, 0.5 to 30.0, 1.0 to 90.0)
            .forEach { (input, expected) -> assertValue("asin($input)", expected) }
    }

    @Test fun acosReturnsDistinctAnglesInDegrees() {
        listOf(-1.0 to 180.0, -0.5 to 120.0, 0.0 to 90.0, 0.5 to 60.0, 1.0 to 0.0)
            .forEach { (input, expected) -> assertValue("acos($input)", expected) }
    }

    @Test fun inverseTrigReturnsRadiansWhenSelected() {
        listOf(-1.0 to -Math.PI / 2, -0.5 to -Math.PI / 6, 0.0 to 0.0,
            0.5 to Math.PI / 6, 1.0 to Math.PI / 2).forEach { (input, expected) ->
            assertValue("asin($input)", expected, degrees = false)
            assertValue("acos($input)", Math.PI / 2 - expected, degrees = false)
        }
    }

    @Test fun outOfRangeInputsAreErrorsNotEndpointAngles() {
        for (degrees in listOf(true, false)) {
            for (function in listOf("asin", "acos")) {
                for (input in listOf("1.000001", "-1.000001", "2", "30", "90", "-2", "-30")) {
                    val expression = "$function($input)"
                    val result = CalculatorEngine.evaluate(expression, degrees)
                    assertTrue("$expression (degrees=$degrees): $result", result is CalculatorEngine.EvalResult.Error)
                    assertEquals("$function input must be between -1 and 1",
                        (result as CalculatorEngine.EvalResult.Error).message)
                }
            }
        }
    }

    @Test fun nonFiniteArgumentsAreRejected() {
        for (degrees in listOf(true, false)) {
            for (function in listOf("asin", "acos")) {
                for (input in listOf("1E309", "-1E309", "1E309-1E309")) {
                    val result = CalculatorEngine.evaluate("$function($input)", degrees)
                    assertTrue("$function($input): $result", result is CalculatorEngine.EvalResult.Error)
                }
            }
        }
    }

    @Test fun tinyFloatingPointOvershootsAtEndpointsAreTolerated() {
        val positive = Math.nextUp(1.0)
        val negative = Math.nextDown(-1.0)
        assertValue("asin($positive)", 90.0)
        assertValue("asin($negative)", -90.0)
        assertValue("acos($positive)", 0.0)
        assertValue("acos($negative)", 180.0)
    }

    @Test fun keypadDecimalsFractionsPercentagesAndAutoClosingWork() {
        assertValue("asin(.5)", 30.0)
        assertValue("acos(.5)", 60.0)
        assertValue("asin(1÷2)", 30.0)
        assertValue("acos(50%)", 60.0)
        assertValue("asin(0.5", 30.0)
        assertValue("acos(0.5", 60.0)
    }

    @Test fun nestedForwardAndInverseTrigWork() {
        assertValue("asin(sin(30))", 30.0)
        assertValue("acos(cos(60))", 60.0)
        assertValue("asin(sin(π/6))", Math.PI / 6, degrees = false)
        assertValue("acos(cos(π/3))", Math.PI / 3, degrees = false)
    }

    @Test fun atanStillAcceptsValuesOutsideUnitInterval() {
        assertValue("atan(1)", 45.0)
        assertValue("atan(2)", Math.toDegrees(kotlin.math.atan(2.0)))
        assertValue("atan(-2)", kotlin.math.atan(-2.0), degrees = false)
    }
}

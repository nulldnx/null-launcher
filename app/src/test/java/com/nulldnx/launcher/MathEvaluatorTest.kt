package com.nulldnx.launcher

import com.nulldnx.launcher.util.MathEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MathEvaluatorTest {

    @Test
    fun testIsMathExpression() {
        assertTrue(MathEvaluator.isMathExpression("5*6"))
        assertTrue(MathEvaluator.isMathExpression("100 / 4"))
        assertTrue(MathEvaluator.isMathExpression("2.5 + 3.5"))
        assertTrue(MathEvaluator.isMathExpression("(10 + 5) * 2"))

        assertFalse(MathEvaluator.isMathExpression("hello"))
        assertFalse(MathEvaluator.isMathExpression("04120000000"))
        assertFalse(MathEvaluator.isMathExpression("5+")) // Trailing operator
        assertFalse(MathEvaluator.isMathExpression("12")) // No operator
    }

    @Test
    fun testBasicOperations() {
        assertEquals("30", MathEvaluator.evaluate("5*6"))
        assertEquals("25", MathEvaluator.evaluate("100/4"))
        assertEquals("7", MathEvaluator.evaluate("10 - 3"))
        assertEquals("15", MathEvaluator.evaluate("8 + 7"))
        assertEquals("1", MathEvaluator.evaluate("10 % 3"))
    }

    @Test
    fun testPrecedenceAndParentheses() {
        assertEquals("14", MathEvaluator.evaluate("2 + 3 * 4"))
        assertEquals("20", MathEvaluator.evaluate("(2 + 3) * 4"))
        assertEquals("50", MathEvaluator.evaluate("100 - 25 * 2"))
    }

    @Test
    fun testDecimalOperations() {
        assertEquals("6", MathEvaluator.evaluate("2.5 + 3.5"))
        assertEquals("12.5", MathEvaluator.evaluate("25 / 2"))
    }
}

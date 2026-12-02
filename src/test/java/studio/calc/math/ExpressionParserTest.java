package studio.calc.math;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExpressionParserTest {
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "2+3×4−8÷2 | 10", "(2+3)*4 | 20", "8/4/2 | 1", "5-3-1 | 1",
            "0.1+0.2 | 0.3", ".75 + 2. | 2.75", "9007199254740993+1 | 9007199254740994",
            "2^3^2 | 512", "-2^2 | -4", "(-2)^2 | 4", "2^-3 | 0.125", "2^-2^2 | 0.0625",
            "3!^2 | 36", "2^3! | 64", "-3! | -6", "0! | 1", "fact(10) | 3628800",
            "200+10% | 200.1", "200*10% | 20", "50%% | 0.005", "6!% | 7.2",
            "2(3+4) | 14", "(1+2)(3+4) | 21", "2sin(90) | 2", "2π/pi | 2",
            "2e/e | 2", "2e3 | 2000", "4.2E-5*1E+5 | 4.2", "2√9 | 6",
            "log(1000) | 3", "log10(100) | 2", "log2(32) | 5", "logBase(3,81) | 4",
            "pow(logBase(2,8),2) | 9", "pow(-2,-3) | -0.125", "sqrt(0.0025) | 0.05",
            "cbrt(-27) | -3", "abs(-4) | 4", "floor(-1.2) | -2", "ceil(-1.2) | -1",
            "ln(e) | 1", "exp(0) | 1", "sin(180) | 0", "cos(90) | 0", "tan(45) | 1",
            "asin(0.5) | 30", "acos(0.5) | 60", "atan(1) | 45"
    })
    void evaluatesUsingConventionalPrecedenceAndDecimalArithmetic(String expression, String expected) {
        assertEquals(expected, ExpressionParser.evaluate(expression, true));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "sin(pi/2) | 1", "cos(π) | -1", "tan(pi/4) | 1", "asin(1) | 1.5707963267948966",
            "acos(0) | 1.5707963267948966", "atan(1) | 0.7853981633974483",
            "exp(1) | 2.718281828459045", "sqrt(2) | 1.4142135623730951",
            "(-8)^(1.0) | -8", "2^0.5 | 1.4142135623730951",
            "logBase(0.5,8) | -3", "sin(1e-10) | 1e-10"
    })
    void evaluatesScientificFunctionsInRadians(String expression, double expected) {
        double result = Double.parseDouble(ExpressionParser.evaluate(expression, false));
        assertEquals(expected, result, Math.abs(expected) * 1e-13);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "cbrt(1E-324) | 1E-108",
            "cbrt(9E308) | 9.6548938460563E102",
            "cbrt(9E306) | 2.0800838230519E102",
            "cbrt(-1E-324) | -1E-108",
            "sin(1E-324) | 1E-324",
            "tan(1E-324) | 1E-324",
            "cos(1E-324) | 1"
    })
    void preservesExtremeMagnitudesInCubeRootAndSmallAngleTrig(String expression, String expected) {
        assertEquals(expected, ExpressionParser.evaluate(expression, false));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
            "   ", "1+", ".", "()", "1 2", "2.3.4", "(1+2", "1+2)", "sin", "sin()",
            "atan(0,1)", "logBase(3)", "pow(2,)", "abc(1)", "1;2", "1/0", "0^-1",
            "sqrt(-1)", "ln(0)", "log(-1)", "log2(0)", "logBase(1,2)", "logBase(-2,4)",
            "logBase(2,-1)", "acos(1.1)", "asin(-1.1)", "tan(90)", "tan(-270)",
            "2.1!", "fact(-1)", "171!", "pow(-4,0.5)", "exp(1000)", "10^1000000",
            "1e999999999", "1e-999999999", "1e999999999999999999999999"
    })
    void rejectsInvalidSyntaxDomainsAndOutOfRangeResultsWithChineseFeedback(String expression) {
        var error = assertThrows(IllegalArgumentException.class, () -> ExpressionParser.evaluate(expression, true));
        assertTrue(error.getMessage().matches("(?s).*\\p{IsHan}.*"), error::getMessage);
    }

    @Test
    void rejectsTangentAtARadianPole() {
        assertThrows(IllegalArgumentException.class, () -> ExpressionParser.evaluate("tan(pi/2)", false));
        assertThrows(IllegalArgumentException.class, () -> ExpressionParser.evaluate("tan(acos(0))", false));
    }

    @Test
    void scientificNotationCanBeEditedAndEvaluatedAgain() {
        String tiny = ExpressionParser.evaluate("1E-120 / 8", false);
        assertTrue(tiny.contains("E"));
        assertEquals("1", ExpressionParser.evaluate(tiny + "*8E120", false));
    }

    @Test
    void exactFactorialCanBePastedBackWithoutLosingDigits() {
        String result = ExpressionParser.evaluate("100!", false);
        assertEquals(result, ExpressionParser.evaluate(result, false));
        assertEquals("1", ExpressionParser.evaluate("(" + result + "+1)-" + result, false));
        assertEquals(result, ExpressionParser.evaluate(result + "/2*2", false));
    }

    @Test
    void tangentPreservesTheSideOfANearbyDegreePole() {
        double result = Double.parseDouble(ExpressionParser.evaluate("tan(90 + 1E-20)", true));
        assertEquals(-5.729577951308232e21, result, 1e8);
    }

    @Test
    void limitsInputSizeAndRecursiveOperatorsBeforeExhaustingTheStack() {
        for (String input : new String[] {
                "9".repeat(10000), "(".repeat(500) + "1" + ")".repeat(500),
                "-".repeat(500) + "1", "1^".repeat(500) + "1", "√".repeat(500) + "1"
        }) {
            assertThrows(IllegalArgumentException.class, () -> ExpressionParser.evaluate(input, true));
        }
    }
}

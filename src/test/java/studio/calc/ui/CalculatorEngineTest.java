package studio.calc.ui;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.*;

class CalculatorEngineTest {
    final CalculatorEngine engine = new CalculatorEngine(true);

    @Test void consecutiveOperationsUseTheAnswerAndNewDigitsStartFresh() {
        assertEquals("12", engine.commit("3×4"));
        assertEquals(new CalculatorEngine.Edit("12+", 3), engine.insert("3×4", 3, 3, "+"));
        assertEquals(new CalculatorEngine.Edit("5", 1), engine.insert("3×4", 3, 3, "5"));
        engine.edited();
        assertEquals(new CalculatorEngine.Edit("3×54", 3), engine.insert("3×4", 2, 2, "5"));
    }

    @Test void squareAndPowersPreserveACommittedNegativeBase() {
        engine.commit("2−5");
        var square = engine.insert("2−5", 3, 3, "^2");
        assertEquals("9", engine.preview(square.text()));
        assertEquals("(-3)^", engine.insert("2−5", 3, 3, "^").text());
    }

    @Test void emptyAndSelectedFunctionTemplatesSupportBothParameters() {
        var template = engine.template("", 0, 0, "logBase(|,)");
        assertEquals(new CalculatorEngine.Edit("logBase(,)", 8), template);
        var base = engine.insert(template.text(), template.caret(), template.caret(), "2");
        var comma = engine.insert(base.text(), base.caret(), base.caret(), ",");
        var value = engine.insert(comma.text(), comma.caret(), comma.caret(), "8");
        var close = engine.insert(value.text(), value.caret(), value.caret(), ")");
        assertEquals(new CalculatorEngine.Edit("logBase(2,8)", 12), close);
        assertEquals("3", engine.commit(close.text()));
        assertEquals(new CalculatorEngine.Edit("pow(3,)", 6),
                engine.template(close.text(), 0, 0, "pow(|,)"));
        engine.edited();
        assertEquals(new CalculatorEngine.Edit("1+sqrt(16)", 10),
                engine.template("1+16", 2, 4, "sqrt(|)"));
    }

    @Test void incompleteExpressionsAndDomainErrorsCanBeRepaired() {
        assertThrows(IllegalArgumentException.class, () -> engine.commit("1÷0"));
        assertFalse(engine.committed());
        var edit = engine.insert("1÷0", 2, 3, "4");
        assertEquals("0.25", engine.commit(edit.text()));
        engine.edited();
        assertThrows(IllegalArgumentException.class, () -> engine.preview("cos("));
        assertEquals("1", engine.preview("cos(0)"));
    }

    @ParameterizedTest
    @CsvSource({"3+2,1", "3+sqrt(4),1", "3+2!,1", "3+(2+4),-3", "3+(−2),5", "3+2e-1,2.8"})
    void signTargetsOnlyLastOperand(String expression, String expected) {
        var edit = engine.toggleSign(expression, expression.length(), expression.length());
        assertEquals(expected, engine.preview(edit.text()));
    }

    @ParameterizedTest
    @CsvSource({"1+2,-3", "-1+2,-1", "(-1+2),-1", "-3,3"})
    void signTreatsASelectedExpressionAsAUnit(String expression, String expected) {
        var edit = engine.toggleSign(expression, 0, expression.length());
        assertEquals(expected, engine.preview(edit.text()));
    }

    @Test void backspaceDeletesTheSelectionOrOnePreviousCharacter() {
        assertEquals(new CalculatorEngine.Edit("12", 1), engine.backspace("1π2", 2, 2));
        assertEquals(new CalculatorEngine.Edit("12", 1), engine.backspace("1+π2", 1, 3));
        assertEquals(new CalculatorEngine.Edit("", 0), engine.backspace("", 0, 0));
    }

    @Test void changingAngleReevaluatesTheExpression() {
        assertEquals("1", engine.commit("sin(90)"));
        engine.setDegrees(false);
        assertFalse(engine.committed());
        assertEquals("1", engine.preview("sin(π/2)"));
    }

    @Test void fullWidthPunctuationFromAnImeMapsToExpressionSyntax() {
        assertEquals("logBase(2,8)", Workbench.normalizeInput("ｌｏｇＢａｓｅ（２，８）"));
        assertEquals("1+2", Workbench.normalizeInput("１＋２"));
        assertEquals("  ", Workbench.normalizeInput("　　"));
    }
}

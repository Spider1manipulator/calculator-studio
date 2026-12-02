package studio.calc.ui;

import studio.calc.math.ExpressionParser;

/** 文本框保留原始算式，只有连续运算使用上一次的计算结果。 */
final class CalculatorEngine {
    record Edit(String text, int caret) {}

    private boolean degrees;
    private String lastResult;

    CalculatorEngine(boolean degrees) {
        this.degrees = degrees;
    }

    void edited() {
        lastResult = null;
    }

    void setDegrees(boolean degrees) {
        this.degrees = degrees;
        edited();
    }

    boolean committed() {
        return lastResult != null;
    }

    String preview(String text) {
        return ExpressionParser.evaluate(text, degrees);
    }

    String commit(String text) {
        lastResult = preview(text);
        return lastResult;
    }

    Edit insert(String text, int start, int end, String token) {
        if (committed()) {
            text = isContinuation(token) ? resultOperand() : "";
            start = end = text.length();
        }
        if (start == end && token.length() == 1 && ",)".contains(token)
                && text.startsWith(token, start)) {
            return new Edit(text, start + 1);
        }
        return replace(text, start, end, token, token.length());
    }

    /** 模板中的竖线指定光标位置。选中的文本可直接作为第一个参数。 */
    Edit template(String text, int start, int end, String template) {
        if (committed()) {
            text = resultOperand();
            start = 0;
            end = text.length();
        }
        int cursor = template.indexOf('|');
        String selected = text.substring(start, end);
        String insertion = template.substring(0, cursor) + selected + template.substring(cursor + 1);
        int caret = cursor + selected.length();
        if (!selected.isEmpty()) {
            caret = insertion.indexOf(',', caret) >= 0 ? insertion.indexOf(',', caret) + 1 : insertion.length();
        }
        return replace(text, start, end, insertion, caret);
    }

    Edit backspace(String text, int start, int end) {
        if (start == end && start > 0) {
            start = text.offsetByCodePoints(start, -1);
        }
        return replace(text, start, end, "", 0);
    }

    Edit toggleSign(String text, int start, int end) {
        if (committed()) {
            text = resultOperand();
            start = 0;
            end = text.length();
        }
        if (start == end) {
            start = operandStart(text, end);
        }
        String operand = text.substring(start, end);
        if (operand.isEmpty()) {
            return replace(text, start, end, "(−)", 2);
        }
        String signed;
        boolean oneOperand = operandStart(operand, operand.length()) == 0;
        String inner = operand.length() > 3 && (operand.startsWith("(−") || operand.startsWith("(-"))
                && operand.endsWith(")") ? operand.substring(2, operand.length() - 1) : "";
        if (!inner.isEmpty() && matchingOpen(operand, operand.length()) == 0
                && operandStart(inner, inner.length()) == 0) {
            signed = inner;
        } else if (oneOperand && (operand.startsWith("−") || operand.startsWith("-"))) {
            signed = operand.substring(1);
        } else {
            signed = oneOperand ? "(−" + operand + ")" : "(−(" + operand + "))";
        }
        return replace(text, start, end, signed, signed.length());
    }

    private static int operandStart(String text, int end) {
        int p = end;
        while (p > 0 && "%!".indexOf(text.charAt(p - 1)) >= 0) p--;
        if (p > 0 && text.charAt(p - 1) == ')') {
            int open = matchingOpen(text, p);
            if (open < 0) return end;
            p = open;
            int name = p;
            while (name > 0 && Character.isLetterOrDigit(text.charAt(name - 1))) name--;
            if (name < p && Character.isLetter(text.charAt(name))) p = name;
        } else {
            while (p > 0) {
                char c = text.charAt(p - 1);
                if (!Character.isLetterOrDigit(c) && c != '.' && c != 'π') {
                    boolean exponentSign = "+-−".indexOf(c) >= 0 && p >= 3
                            && "eE".indexOf(text.charAt(p - 2)) >= 0
                            && Character.isDigit(text.charAt(p - 3));
                    if (!exponentSign) break;
                }
                p--;
            }
        }
        if (p < end && p > 0 && "-−".indexOf(text.charAt(p - 1)) >= 0
                && (p == 1 || "(,+-−×÷*/^".indexOf(text.charAt(p - 2)) >= 0)) p--;
        return p;
    }

    private static int matchingOpen(String text, int end) {
        int depth = 0;
        for (int i = end - 1; i >= 0; i--) {
            if (text.charAt(i) == ')') depth++;
            if (text.charAt(i) == '(' && --depth == 0) return i;
        }
        return -1;
    }

    private String resultOperand() {
        return lastResult.startsWith("-") ? "(" + lastResult + ")" : lastResult;
    }

    private static boolean isContinuation(String token) {
        return token.equals("^2") || token.length() == 1 && "+-−×÷*/^%!".contains(token);
    }

    private static Edit replace(String text, int start, int end, String insertion, int cursor) {
        return new Edit(text.substring(0, start) + insertion + text.substring(end), start + cursor);
    }
}

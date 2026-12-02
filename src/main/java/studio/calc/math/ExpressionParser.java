package studio.calc.math;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Locale;

/** 解析实数计算表达式。每次求值独立使用自己的读入位置和角度单位。 */
public final class ExpressionParser {
    private static final MathContext DECIMAL = MathContext.DECIMAL128;
    private static final MathContext SCIENTIFIC = new MathContext(15, RoundingMode.HALF_EVEN);
    private static final BigDecimal PI = new BigDecimal("3.141592653589793238462643383279503");
    private static final BigDecimal EULER = BigDecimal.valueOf(Math.E);
    private static final BigDecimal TWO = BigDecimal.valueOf(2);
    private static final BigDecimal NINETY = BigDecimal.valueOf(90);
    private static final int MAX_LENGTH = 4096;
    private static final int MAX_DEPTH = 64;

    private final String source;
    private final boolean degrees;
    private int position;
    private int depth;

    private ExpressionParser(String expression, boolean degrees) {
        this.source = expression.replace('×', '*').replace('÷', '/').replace('−', '-');
        this.degrees = degrees;
    }

    public static String evaluate(String expression, boolean degrees) {
        if (expression == null || expression.isBlank()) {
            throw new IllegalArgumentException("请输入表达式");
        }
        if (expression.length() > MAX_LENGTH) {
            throw new IllegalArgumentException("表达式过长");
        }
        var parser = new ExpressionParser(expression, degrees);
        try {
            BigDecimal result = parser.sum();
            if (parser.peek() != '\0' || parser.position != parser.source.length()) {
                throw parser.syntax("存在多余的字符");
            }
            return format(result);
        } catch (ArithmeticException exception) {
            throw outOfRange();
        }
    }

    private BigDecimal sum() {
        BigDecimal value = product();
        while (true) {
            if (take('+')) value = checked(value.add(product()));
            else if (take('-')) value = checked(value.subtract(product()));
            else return value;
        }
    }

    private BigDecimal product() {
        BigDecimal value = unary();
        while (true) {
            if (take('/')) {
                BigDecimal divisor = unary();
                if (divisor.signum() == 0) throw new IllegalArgumentException("除数不能为零");
                value = checked(divide(value, divisor));
            } else if (take('*') || startsImplicitFactor(peek())) {
                value = checked(value.multiply(unary()));
            } else {
                return value;
            }
        }
    }

    private static BigDecimal divide(BigDecimal x, BigDecimal y) {
        try {
            return x.divide(y);
        } catch (ArithmeticException nonTerminating) {
            return x.divide(y, DECIMAL);
        }
    }

    private static boolean startsImplicitFactor(char c) {
        return c == '(' || c == 'π' || c == '√' || asciiLetter(c);
    }

    // 幂的右侧允许一元符号，因而 -2^2 = -4，2^-3 = 0.125。
    private BigDecimal unary() {
        if (++depth > MAX_DEPTH) throw new IllegalArgumentException("表达式嵌套过深");
        try {
            if (take('+')) return unary();
            if (take('-')) return unary().negate();
            if (take('√')) return squareRoot(unary());
            BigDecimal value = primary();
            while (true) {
                if (take('!')) value = factorial(value);
                else if (take('%')) value = checked(value.movePointLeft(2));
                else break;
            }
            return take('^') ? power(value, unary()) : value;
        } finally {
            depth--;
        }
    }

    private BigDecimal primary() {
        if (take('(')) {
            BigDecimal value = sum();
            expect(')');
            return value;
        }
        if (take('π')) return PI;
        char c = peek();
        if (digit(c) || c == '.') return number();
        if (!asciiLetter(c)) throw syntax("需要数字、函数或左括号");

        int start = position++;
        while (asciiLetter(raw(position)) || digit(raw(position))) position++;
        String name = source.substring(start, position).toLowerCase(Locale.ROOT);
        if (name.equals("pi")) return PI;
        if (name.equals("e")) return EULER;
        expect('(');
        BigDecimal x = sum();
        if (name.equals("pow") || name.equals("logbase")) {
            expect(',');
            BigDecimal y = sum();
            expect(')');
            return name.equals("pow") ? power(x, y) : logarithm(x, y);
        }
        expect(')');
        return function(name, x);
    }

    private BigDecimal number() {
        int start = position;
        while (digit(raw(position))) position++;
        if (raw(position) == '.') {
            position++;
            while (digit(raw(position))) position++;
        }
        // e 后跟有符号或无符号整数时属于科学记数法，其余场合可作为常量。
        if (raw(position) == 'e' || raw(position) == 'E') {
            int digits = position + 1;
            if (raw(digits) == '+' || raw(digits) == '-') digits++;
            if (digit(raw(digits))) {
                position = digits + 1;
                while (digit(raw(position))) position++;
            }
        }
        try {
            return checked(new BigDecimal(source.substring(start, position)));
        } catch (NumberFormatException exception) {
            throw syntax("数字格式或指数超出范围");
        }
    }

    private BigDecimal function(String name, BigDecimal x) {
        return switch (name) {
            case "sqrt" -> squareRoot(x);
            case "cbrt" -> cubeRoot(x);
            case "abs" -> x.abs();
            case "floor" -> x.setScale(0, RoundingMode.FLOOR);
            case "ceil" -> x.setScale(0, RoundingMode.CEILING);
            case "fact" -> factorial(x);
            case "exp" -> nonzeroApproximation(Math.exp(x.doubleValue()));
            case "ln" -> approximate(naturalLog(x));
            case "log", "log10" -> logarithm(BigDecimal.TEN, x);
            case "log2" -> logarithm(TWO, x);
            case "sin", "cos", "tan" -> trigonometric(name, x);
            case "asin", "acos", "atan" -> inverseTrig(name, x);
            default -> throw new IllegalArgumentException("未知函数 " + name);
        };
    }

    private static BigDecimal squareRoot(BigDecimal value) {
        if (value.signum() < 0) throw new IllegalArgumentException("平方根的参数须大于等于零");
        return value.sqrt(DECIMAL);
    }

    private static BigDecimal cubeRoot(BigDecimal value) {
        if (value.signum() == 0) return BigDecimal.ZERO;
        int exponent = value.precision() - value.scale() - 1;
        int rootExponent = Math.floorDiv(exponent, 3);
        int remainder = Math.floorMod(exponent, 3);
        BigDecimal significand = value.abs().movePointLeft(exponent).scaleByPowerOfTen(remainder);
        BigDecimal root = approximate(Math.cbrt(significand.doubleValue()))
                .scaleByPowerOfTen(rootExponent);
        return checked(value.signum() < 0 ? root.negate() : root);
    }

    private static BigDecimal factorial(BigDecimal value) {
        if (value.signum() < 0 || value.stripTrailingZeros().scale() > 0) {
            throw new IllegalArgumentException("阶乘的参数须为非负整数");
        }
        if (value.compareTo(BigDecimal.valueOf(170)) > 0) {
            throw new IllegalArgumentException("阶乘的参数不能超过 170");
        }
        BigDecimal result = BigDecimal.ONE;
        for (int i = 2, n = value.intValue(); i <= n; i++) result = result.multiply(BigDecimal.valueOf(i));
        return result;
    }

    private static BigDecimal power(BigDecimal base, BigDecimal exponent) {
        if (exponent.signum() == 0) return BigDecimal.ONE;
        if (base.signum() == 0) {
            if (exponent.signum() < 0) throw new IllegalArgumentException("零不能取负指数幂");
            return BigDecimal.ZERO;
        }
        boolean integral = exponent.stripTrailingZeros().scale() <= 0;
        if (base.signum() < 0 && !integral) throw new IllegalArgumentException("负数的非整数次幂超出实数范围");
        if (integral && exponent.abs().compareTo(BigDecimal.valueOf(999_999_999)) <= 0) {
            return checked(base.pow(exponent.intValueExact(), DECIMAL));
        }
        BigDecimal magnitude = nonzeroApproximation(Math.pow(base.abs().doubleValue(), exponent.doubleValue()));
        return base.signum() < 0 && exponent.remainder(TWO).signum() != 0 ? magnitude.negate() : magnitude;
    }

    private static BigDecimal logarithm(BigDecimal base, BigDecimal value) {
        if (base.signum() <= 0 || base.compareTo(BigDecimal.ONE) == 0) {
            throw new IllegalArgumentException("对数底数须大于零且不能等于一");
        }
        return approximate(naturalLog(value) / naturalLog(base));
    }

    private static double naturalLog(BigDecimal value) {
        if (value.signum() <= 0) throw new IllegalArgumentException("对数的真数须大于零");
        BigDecimal delta = value.subtract(BigDecimal.ONE);
        if (delta.abs().compareTo(new BigDecimal("0.5")) < 0) return Math.log1p(delta.doubleValue());
        // 拆出十进制指数，使极小的正数也能求对数。
        int exponent = value.precision() - value.scale() - 1;
        return Math.log(value.movePointLeft(exponent).doubleValue()) + exponent * Math.log(10);
    }

    private BigDecimal trigonometric(String name, BigDecimal x) {
        if (x.signum() == 0) return name.equals("cos") ? BigDecimal.ONE : BigDecimal.ZERO;
        // 在小角度下 sin(x) 与 tan(x) 的误差小于 DECIMAL128 精度，保留输入的小数量级。
        if (x.abs().compareTo(new BigDecimal("1e-8")) < 0) {
            if (name.equals("cos")) return BigDecimal.ONE;
            if (!degrees) return checked(x.round(DECIMAL));
            return checked(x.multiply(PI).divide(BigDecimal.valueOf(180), DECIMAL));
        }
        // 大弧度参数交给数学库按高精度 π 做范围约简。
        if (!degrees && x.abs().compareTo(BigDecimal.valueOf(1_000_000)) > 0) {
            double angle = x.doubleValue();
            return approximate(switch (name) {
                case "sin" -> Math.sin(angle);
                case "cos" -> Math.cos(angle);
                default -> Math.tan(angle);
            });
        }
        BigDecimal quarterTurn = degrees ? NINETY : PI.divide(TWO);
        BigDecimal turns = x.divide(quarterTurn, 0, RoundingMode.HALF_EVEN);
        BigDecimal offset = x.subtract(quarterTurn.multiply(turns));
        int quadrant = Math.floorMod(turns.remainder(BigDecimal.valueOf(4)).intValue(), 4);
        boolean odd = (quadrant & 1) != 0;
        if (name.equals("tan") && odd && offset.signum() == 0) {
            throw new IllegalArgumentException("该角度的正切无定义");
        }
        // 先以十进制保留距离最近象限边界的偏移，再转换为浮点数。
        double angle = degrees ? Math.toRadians(offset.doubleValue()) : offset.doubleValue();
        double sin = Math.sin(angle);
        double cos = Math.cos(angle);
        return approximate(switch (name) {
            case "sin" -> (quadrant >= 2 ? -1 : 1) * (odd ? cos : sin);
            case "cos" -> (quadrant == 1 || quadrant == 2 ? -1 : 1) * (odd ? sin : cos);
            default -> odd ? -1 / Math.tan(angle) : Math.tan(angle);
        });
    }

    private BigDecimal inverseTrig(String name, BigDecimal x) {
        if (!name.equals("atan") && x.abs().compareTo(BigDecimal.ONE) > 0) {
            throw new IllegalArgumentException("反正弦和反余弦的参数须在 -1 到 1 之间");
        }
        double value = switch (name) {
            case "asin" -> Math.asin(x.doubleValue());
            case "acos" -> Math.acos(x.doubleValue());
            default -> Math.atan(x.doubleValue());
        };
        if (degrees) return approximate(Math.toDegrees(value));
        // 规范化精确的象限边界，使反函数返回值能直接参与后续三角计算。
        if (value == Math.PI && x.compareTo(BigDecimal.ONE.negate()) == 0) return PI;
        if ((name.equals("acos") && x.signum() == 0)
                || (name.equals("asin") && x.abs().compareTo(BigDecimal.ONE) == 0)) {
            return x.signum() < 0 ? PI.divide(TWO).negate() : PI.divide(TWO);
        }
        return BigDecimal.valueOf(value);
    }

    private static BigDecimal nonzeroApproximation(double value) {
        if (value == 0) throw outOfRange();
        return approximate(value);
    }

    private static BigDecimal approximate(double value) {
        if (!Double.isFinite(value)) throw outOfRange();
        return checked(BigDecimal.valueOf(value).round(SCIENTIFIC));
    }

    private static BigDecimal checked(BigDecimal value) {
        if (value.signum() == 0) return BigDecimal.ZERO;
        long exponent = (long) value.precision() - value.scale() - 1;
        if (exponent < -324 || exponent > 308 || value.precision() > MAX_LENGTH) throw outOfRange();
        return value;
    }

    private static IllegalArgumentException outOfRange() {
        return new IllegalArgumentException("数值超出计算范围");
    }

    private static String format(BigDecimal value) {
        value = value.stripTrailingZeros();
        int exponent = value.precision() - value.scale() - 1;
        if (exponent >= -9 && exponent <= 20) return value.toPlainString();
        return value.scaleByPowerOfTen(-exponent).toPlainString() + "E" + exponent;
    }

    private boolean take(char c) {
        if (peek() != c) return false;
        position++;
        return true;
    }

    private void expect(char c) {
        if (!take(c)) throw syntax("缺少 " + c);
    }

    private char peek() {
        while (position < source.length() && Character.isWhitespace(source.charAt(position))) position++;
        return raw(position);
    }

    private char raw(int index) {
        return index < source.length() ? source.charAt(index) : '\0';
    }

    private static boolean digit(char c) {
        return c >= '0' && c <= '9';
    }

    private static boolean asciiLetter(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
    }

    private IllegalArgumentException syntax(String reason) {
        return new IllegalArgumentException("第 " + (position + 1) + " 位" + reason);
    }
}

package net.nostalgica.reveritas.vulkan.shader;

import java.util.List;
import java.util.function.Function;

/** Evaluates constant GLSL expressions: #if conditions, array sizes and uniform initialisers. Vectors are flat arrays. */
final class ConstantExpression {
    private static final String[][] LEVELS = {
            {"||"}, {"^^"}, {"&&"}, {"|"}, {"^"}, {"&"}, {"==", "!="}, {"<", ">", "<=", ">="}, {"<<", ">>"}, {"+", "-"}, {"*", "/", "%"},
    };

    // never serialized
    @SuppressWarnings("serial")
    private static final class NotConstant extends RuntimeException {
        NotConstant() {
            super(null, null, false, false);
        }
    }

    private final List<Token> tokens;
    private final Function<String, double[]> names;
    private int at;
    /** Whether a floating point literal or type was seen; integer division truncates otherwise. */
    private boolean floating;

    ConstantExpression(List<Token> tokens, Function<String, double[]> names) {
        this.tokens = tokens;
        this.names = names;
    }

    /** Null when the expression is not constant or not understood. */
    double[] evaluate() {
        try {
            double[] value = ternary();
            return at == tokens.size() ? value : null;
        } catch (NotConstant | NumberFormatException e) {
            return null;
        }
    }

    private boolean accept(String text) {
        if (at < tokens.size() && tokens.get(at).is(text)) {
            at++;
            return true;
        }
        return false;
    }

    private void expect(String text) {
        if (!accept(text)) throw new NotConstant();
    }

    private double[] ternary() {
        double[] condition = binary(0);
        if (!accept("?")) return condition;
        double[] yes = ternary();
        expect(":");
        double[] no = ternary();
        return condition[0] != 0 ? yes : no;
    }

    private double[] binary(int level) {
        if (level == LEVELS.length) return unary();
        double[] left = binary(level + 1);
        while (at < tokens.size()) {
            String operator = null;
            for (String candidate : LEVELS[level]) if (tokens.get(at).is(candidate)) operator = candidate;
            if (operator == null) break;
            at++;
            double[] right = binary(level + 1);
            double[] result = new double[Math.max(left.length, right.length)];
            if (Math.min(left.length, right.length) != 1 && left.length != right.length) throw new NotConstant();
            for (int i = 0; i < result.length; i++) result[i] = apply(operator, left[left.length == 1 ? 0 : i], right[right.length == 1 ? 0 : i]);
            left = result;
        }
        return left;
    }

    private double apply(String operator, double a, double b) {
        return switch (operator) {
            case "||" -> a != 0 || b != 0 ? 1 : 0;
            case "^^" -> a != 0 ^ b != 0 ? 1 : 0;
            case "&&" -> a != 0 && b != 0 ? 1 : 0;
            case "|" -> (long) a | (long) b;
            case "^" -> (long) a ^ (long) b;
            case "&" -> (long) a & (long) b;
            case "==" -> a == b ? 1 : 0;
            case "!=" -> a != b ? 1 : 0;
            case "<" -> a < b ? 1 : 0;
            case ">" -> a > b ? 1 : 0;
            case "<=" -> a <= b ? 1 : 0;
            case ">=" -> a >= b ? 1 : 0;
            case "<<" -> (long) a << (long) b;
            case ">>" -> (long) a >> (long) b;
            case "+" -> a + b;
            case "-" -> a - b;
            case "*" -> a * b;
            case "/" -> {
                if (!floating && b == 0) throw new NotConstant();
                yield floating ? a / b : (double) (long) (a / b);
            }
            default -> {
                if (b == 0) throw new NotConstant();
                yield (long) a % (long) b;
            }
        };
    }

    private double[] unary() {
        if (accept("+")) return unary();
        boolean minus = accept("-");
        boolean not = !minus && accept("!");
        boolean invert = !minus && !not && accept("~");
        if (!minus && !not && !invert) return primary();
        double[] value = unary().clone();
        for (int i = 0; i < value.length; i++) value[i] = minus ? -value[i] : not ? value[i] == 0 ? 1 : 0 : ~(long) value[i];
        return value;
    }

    private double[] primary() {
        if (at >= tokens.size()) throw new NotConstant();
        Token token = tokens.get(at++);
        if (token.is("(")) {
            double[] value = ternary();
            expect(")");
            return value;
        }
        if (token.is("{")) return list("}");
        if (token.kind() == Token.Kind.NUMBER) {
            String text = token.text();
            if (text.startsWith("0x") || text.startsWith("0X")) return new double[]{Long.decode(text.replaceAll("[uU]$", ""))};
            if (text.indexOf('.') >= 0 || text.indexOf('e') >= 0) floating = true;
            else if (text.length() > 1 && text.charAt(0) == '0' && text.matches("[0-7]+u?")) return new double[]{Long.parseLong(text.replace("u", ""), 8)};
            return new double[]{Double.parseDouble(text.replace("u", "").replace("l", ""))};
        }
        if (!token.ident()) throw new NotConstant();
        if (token.is("true")) return new double[]{1};
        if (token.is("false")) return new double[]{0};
        GlslType.Basic type = GlslType.BASIC.get(token.text());
        if (type == null) {
            if (at < tokens.size() && (tokens.get(at).is("(") || tokens.get(at).is("[") || tokens.get(at).is("."))) throw new NotConstant();
            double[] value = names.apply(token.text());
            if (value == null) throw new NotConstant();
            return value;
        }
        boolean array = false;
        while (accept("[")) {
            array = true;
            while (!accept("]")) if (at++ >= tokens.size()) throw new NotConstant();
        }
        if (type.kind() == GlslType.FLOAT) floating = true;
        expect("(");
        double[] values = list(")");
        if (type.kind() == GlslType.INT || type.kind() == GlslType.UINT) for (int i = 0; i < values.length; i++) values[i] = (long) values[i];
        if (type.kind() == GlslType.BOOL) for (int i = 0; i < values.length; i++) values[i] = values[i] != 0 ? 1 : 0;
        int size = type.rows() * type.columns();
        if (array || values.length == size) return values;
        double[] out = new double[size];
        if (values.length == 1) {
            for (int i = 0; i < size; i += type.columns() > 1 ? type.rows() + 1 : 1) out[i] = values[0];
        } else if (values.length > size && type.columns() == 1) {
            System.arraycopy(values, 0, out, 0, size);
        } else {
            throw new NotConstant();
        }
        return out;
    }

    private double[] list(String close) {
        double[] out = {};
        if (accept(close)) return out;
        do {
            if (accept(close)) return out;
            double[] value = ternary();
            double[] joined = new double[out.length + value.length];
            System.arraycopy(out, 0, joined, 0, out.length);
            System.arraycopy(value, 0, joined, out.length, value.length);
            out = joined;
        } while (accept(","));
        expect(close);
        return out;
    }
}

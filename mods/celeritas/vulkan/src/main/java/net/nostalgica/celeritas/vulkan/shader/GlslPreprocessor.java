package net.nostalgica.celeritas.vulkan.shader;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Runs the GLSL preprocessor, so that later stages see plain tokens without directives, macros or comments. */
final class GlslPreprocessor {
    private static final String[] EXTENSIONS = {
            "GL_ARB_explicit_attrib_location", "GL_ARB_explicit_uniform_location", "GL_ARB_shader_texture_lod", "GL_ARB_shading_language_420pack",
            "GL_ARB_texture_rectangle", "GL_ARB_uniform_buffer_object", "GL_ARB_draw_instanced", "GL_ARB_shader_bit_encoding", "GL_ARB_gpu_shader5",
            "GL_ARB_shader_storage_buffer_object", "GL_ARB_fragment_coord_conventions", "GL_ARB_separate_shader_objects", "GL_ARB_shader_draw_parameters",
            "GL_ARB_shading_language_packing", "GL_ARB_texture_query_lod", "GL_EXT_gpu_shader4", "GL_EXT_texture_array", "GL_EXT_draw_instanced",
    };

    private record Macro(List<String> parameters, List<Token> body) {
    }

    private static final class Branch {
        final boolean outer;
        boolean active;
        boolean taken;

        Branch(boolean outer, boolean active) {
            this.outer = outer;
            this.active = outer && active;
            this.taken = active;
        }
    }

    int version = 110;
    boolean core;
    final Set<String> extensions = new HashSet<>();
    final List<Token> output = new ArrayList<>();
    private final Map<String, Macro> macros = new HashMap<>();

    GlslPreprocessor(String source) throws GlslException {
        String text = stripComments(source.replace("\0", "").replace("\r\n", "\n").replace('\r', '\n'));
        findVersion(text);
        for (String extension : EXTENSIONS) define(extension, "1");
        define("__VERSION__", Integer.toString(version));
        define("GL_ARB_compatibility", "1");
        if (version >= 150) define(core ? "GL_core_profile" : "GL_compatibility_profile", "1");
        run(text);
        for (int i = 0; i + 1 < output.size(); i++) {
            // The GL_EXT_gpu_shader4 spelling of uint.
            if (!output.get(i).is("unsigned") || !output.get(i + 1).is("int")) continue;
            output.set(i, output.get(i).with("uint"));
            output.remove(i + 1);
            extensions.add("GL_EXT_gpu_shader4");
        }
    }

    private void define(String name, String value) throws GlslException {
        macros.put(name, new Macro(null, tokenize(value, 0)));
    }

    /** The version decides the value of __VERSION__, and drivers accept the directive after other lines. */
    private void findVersion(String text) {
        for (String line : text.split("\n")) {
            String trimmed = line.strip();
            if (!trimmed.startsWith("#")) continue;
            String[] words = trimmed.substring(1).strip().split("\\s+");
            if (!words[0].equals("version") || words.length < 2) continue;
            String digits = words[1].replaceAll("\\D.*", "");
            if (!digits.isEmpty()) version = Integer.parseInt(digits);
            core = words.length > 2 ? words[2].equals("core") : version >= 150;
            return;
        }
    }

    /** Also joins continued lines; the removed newlines come back after the logical line so numbering stays right. */
    private static String stripComments(String text) {
        StringBuilder out = new StringBuilder(text.length());
        int owed = 0;
        for (int i = 0, n = text.length(); i < n; i++) {
            char c = text.charAt(i);
            char next = i + 1 < n ? text.charAt(i + 1) : 0;
            if (c == '\\' && next == '\n') {
                owed++;
                i++;
            } else if (c == '/' && next == '/') {
                while (i < n && text.charAt(i) != '\n') {
                    if (text.charAt(i) == '\\' && i + 1 < n && text.charAt(i + 1) == '\n') {
                        owed++;
                        i++;
                    }
                    i++;
                }
                i--;
            } else if (c == '/' && next == '*') {
                int end = text.indexOf("*/", i + 2);
                if (end < 0) end = n;
                for (int j = i; j < end; j++) if (text.charAt(j) == '\n') owed++;
                out.append(' ');
                i = end + 1;
            } else {
                out.append(c);
                if (c == '\n') {
                    for (; owed > 0; owed--) out.append('\n');
                }
            }
        }
        return out.toString();
    }

    static List<Token> tokenize(String text, int line) throws GlslException {
        List<Token> out = new ArrayList<>();
        int n = text.length();
        for (int i = 0; i < n;) {
            char c = text.charAt(i);
            int start = i;
            if (c <= ' ' || c == '\u00a0' || c == '\ufeff') {
                i++;
            } else if (Character.isLetter(c) || c == '_') {
                while (i < n && (Character.isLetterOrDigit(text.charAt(i)) || text.charAt(i) == '_')) i++;
                out.add(new Token(text.substring(start, i), line, Token.Kind.IDENT));
            } else if (Character.isDigit(c) || c == '.' && i + 1 < n && Character.isDigit(text.charAt(i + 1))) {
                boolean hex = c == '0' && i + 1 < n && (text.charAt(i + 1) | 32) == 'x';
                while (i < n) {
                    char d = text.charAt(i);
                    boolean exponentSign = !hex && (d == '+' || d == '-') && (text.charAt(i - 1) | 32) == 'e';
                    if (!Character.isLetterOrDigit(d) && d != '.' && !exponentSign) break;
                    i++;
                }
                out.add(new Token(number(text.substring(start, i), hex), line, Token.Kind.NUMBER));
            } else {
                String three = i + 3 <= n ? text.substring(i, i + 3) : "";
                String two = i + 2 <= n ? text.substring(i, i + 2) : "";
                if (three.equals("<<=") || three.equals(">>=")) i += 3;
                else if (switch (two) {
                    case "++", "--", "+=", "-=", "*=", "/=", "%=", "&=", "|=", "^=", "==", "!=", "<=", ">=", "&&", "||", "^^", "<<", ">>", "##" -> true;
                    default -> false;
                }) i += 2;
                else i++;
                out.add(new Token(text.substring(start, i), line, Token.Kind.PUNCT));
            }
        }
        return out;
    }

    /** Accepts "1f" and drops the double suffix: Metal has no doubles, they all become floats. */
    private static String number(String text, boolean hex) {
        if (hex) return text;
        String lower = text.toLowerCase(Locale.ROOT);
        if (lower.endsWith("lf")) lower = lower.substring(0, lower.length() - 2);
        boolean suffix = lower.endsWith("f");
        if (suffix) lower = lower.substring(0, lower.length() - 1);
        boolean floating = lower.indexOf('.') >= 0 || lower.indexOf('e') >= 0;
        return suffix && !floating ? lower + ".0" : lower;
    }

    private void run(String text) throws GlslException {
        ArrayDeque<Branch> branches = new ArrayDeque<>();
        List<Token> pending = new ArrayList<>();
        String[] lines = text.split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            int number = i + 1;
            boolean active = branches.isEmpty() || branches.peek().active;
            String line = lines[i].strip();
            if (!line.startsWith("#")) {
                if (active) pending.addAll(tokenize(line, number));
                continue;
            }
            output.addAll(expand(pending, new HashSet<>()));
            pending.clear();
            String directive = line.substring(1).strip();
            int split = 0;
            while (split < directive.length() && Character.isLetter(directive.charAt(split))) split++;
            String rest = directive.substring(split).strip();
            switch (directive.substring(0, split)) {
                case "ifdef" -> branches.push(new Branch(active, macros.containsKey(firstWord(rest))));
                case "ifndef" -> branches.push(new Branch(active, !macros.containsKey(firstWord(rest))));
                case "if" -> branches.push(new Branch(active, active && condition(rest, number)));
                case "elif" -> {
                    if (branches.isEmpty()) throw error(number, "#elif without #if");
                    Branch branch = branches.peek();
                    branch.active = branch.outer && !branch.taken && condition(rest, number);
                    branch.taken |= branch.active;
                }
                case "else" -> {
                    if (branches.isEmpty()) throw error(number, "#else without #if");
                    Branch branch = branches.peek();
                    branch.active = branch.outer && !branch.taken;
                    branch.taken = true;
                }
                case "endif" -> {
                    if (branches.isEmpty()) throw error(number, "#endif without #if");
                    branches.pop();
                }
                case "define" -> {
                    if (active) defineLine(rest, number);
                }
                case "undef" -> {
                    if (active) macros.remove(firstWord(rest));
                }
                case "error" -> {
                    if (active) throw error(number, "#error " + rest);
                }
                case "extension" -> {
                    if (active && !rest.endsWith("disable")) extensions.add(rest.split("[\\s:]+")[0]);
                }
                case "version", "pragma", "line", "" -> {
                }
                default -> {
                    if (active) throw error(number, "invalid directive #" + directive);
                }
            }
        }
        if (!branches.isEmpty()) throw error(lines.length, "missing #endif");
        output.addAll(expand(pending, new HashSet<>()));
    }

    private static GlslException error(int line, String message) {
        return new GlslException("ERROR: 0:" + line + ": " + message + "\n");
    }

    private static String firstWord(String text) {
        int end = 0;
        while (end < text.length() && (Character.isLetterOrDigit(text.charAt(end)) || text.charAt(end) == '_')) end++;
        return text.substring(0, end);
    }

    private void defineLine(String rest, int line) throws GlslException {
        String name = firstWord(rest);
        if (name.isEmpty()) throw error(line, "#define needs a name");
        String body = rest.substring(name.length());
        List<String> parameters = null;
        if (body.startsWith("(")) {
            int close = body.indexOf(')');
            if (close < 0) throw error(line, "missing ) in #define");
            parameters = new ArrayList<>();
            for (String parameter : body.substring(1, close).split(",")) if (!parameter.isBlank()) parameters.add(parameter.strip());
            body = body.substring(close + 1);
        }
        macros.put(name, new Macro(parameters, tokenize(body, line)));
    }

    private List<Token> expand(List<Token> tokens, Set<String> hidden) throws GlslException {
        List<Token> out = new ArrayList<>(tokens.size());
        for (int i = 0; i < tokens.size(); i++) {
            Token token = tokens.get(i);
            if (token.ident() && token.is("__LINE__")) {
                out.add(new Token(Integer.toString(token.line()), token.line(), Token.Kind.NUMBER));
                continue;
            }
            Macro macro = token.ident() && !hidden.contains(token.text()) ? macros.get(token.text()) : null;
            if (macro == null || macro.parameters != null && (i + 1 >= tokens.size() || !tokens.get(i + 1).is("("))) {
                out.add(token);
                continue;
            }
            List<Token> body = new ArrayList<>();
            if (macro.parameters == null) {
                body.addAll(macro.body);
            } else {
                List<List<Token>> arguments = new ArrayList<>();
                List<Token> argument = new ArrayList<>();
                int depth = 0;
                for (i++;; i++) {
                    if (i >= tokens.size()) throw error(token.line(), "unterminated call of macro " + token.text());
                    Token part = tokens.get(i);
                    if (part.is("(") && depth++ == 0) continue;
                    if (part.is(")") && --depth == 0) break;
                    if (part.is(",") && depth == 1) {
                        arguments.add(argument);
                        argument = new ArrayList<>();
                    } else {
                        argument.add(part);
                    }
                }
                arguments.add(argument);
                if (arguments.size() < macro.parameters.size()) throw error(token.line(), "too few arguments for macro " + token.text());
                for (int k = 0; k < macro.body.size(); k++) {
                    Token part = macro.body.get(k);
                    int parameter = part.ident() ? macro.parameters.indexOf(part.text()) : -1;
                    boolean pasted = k > 0 && macro.body.get(k - 1).is("##") || k + 1 < macro.body.size() && macro.body.get(k + 1).is("##");
                    if (parameter < 0) body.add(part);
                    else body.addAll(pasted ? arguments.get(parameter) : expand(arguments.get(parameter), hidden));
                }
            }
            for (int k = 1; k + 1 < body.size(); k++) {
                if (!body.get(k).is("##")) continue;
                List<Token> pasted = tokenize(body.get(k - 1).text() + body.get(k + 1).text(), token.line());
                body.subList(k - 1, k + 2).clear();
                body.addAll(k - 1, pasted);
                k = Math.max(0, k - 2);
            }
            Set<String> inner = new HashSet<>(hidden);
            inner.add(token.text());
            List<Token> expanded = expand(body, inner);
            // A macro may expand to the name of a function-like macro whose arguments follow the use.
            if (!expanded.isEmpty() && i + 1 < tokens.size() && tokens.get(i + 1).is("(")) {
                Token last = expanded.getLast();
                Macro follow = last.ident() && !inner.contains(last.text()) ? macros.get(last.text()) : null;
                if (follow != null && follow.parameters != null) {
                    List<Token> rest = new ArrayList<>(tokens.subList(i + 1, tokens.size()));
                    rest.addFirst(last);
                    for (Token part : expanded.subList(0, expanded.size() - 1)) out.add(new Token(part.text(), token.line(), part.kind()));
                    out.addAll(expand(rest, hidden));
                    return out;
                }
            }
            for (Token part : expanded) out.add(new Token(part.text(), token.line(), part.kind()));
        }
        return out;
    }

    private boolean condition(String text, int line) throws GlslException {
        List<Token> tokens = tokenize(text, line);
        List<Token> resolved = new ArrayList<>();
        for (int i = 0; i < tokens.size(); i++) {
            Token token = tokens.get(i);
            if (!token.is("defined")) {
                resolved.add(token);
                continue;
            }
            boolean parenthesis = i + 1 < tokens.size() && tokens.get(i + 1).is("(");
            i += parenthesis ? 2 : 1;
            if (i >= tokens.size()) throw error(line, "defined needs a name");
            resolved.add(new Token(macros.containsKey(tokens.get(i).text()) ? "1" : "0", line, Token.Kind.NUMBER));
            if (parenthesis) i++;
        }
        double[] value = new ConstantExpression(expand(resolved, new HashSet<>()), name -> new double[]{0}).evaluate();
        if (value == null) throw error(line, "bad #if expression: " + text);
        return value[0] != 0;
    }
}

package net.nostalgica.reveritas.vulkan.shader;

record Token(String text, int line, Kind kind) {
    enum Kind {
        IDENT, NUMBER, PUNCT
    }

    boolean is(String other) {
        return text.equals(other);
    }

    boolean ident() {
        return kind == Kind.IDENT;
    }

    Token with(String replacement) {
        return new Token(replacement, line, kind);
    }
}

package net.nostalgica.reveritas.vulkan.shader;

@SuppressWarnings("serial")
public final class GlslException extends Exception {
    public GlslException(String message) {
        super(message, null, false, false);
    }
}

package net.nostalgica.reveritas.vulkan.shader;

/** A shader that cannot be compiled or linked. The message goes to the GL info log. */
// never serialized
@SuppressWarnings("serial")
public final class GlslException extends Exception {
    public GlslException(String message) {
        super(message, null, false, false);
    }
}

package org.embeddedt.embeddium.impl.gl.device;

import lombok.Getter;
import org.taumc.celeritas.lwjgl.GL11;

import java.util.regex.Pattern;

import static org.taumc.celeritas.lwjgl.LWJGLServiceProvider.LWJGL;

/**
 * The identifying strings of the OpenGL implementation behind the current context. A string the driver did not
 * report is empty.
 */
@Getter
public final class GlDriverInfo {
    // Mesa appends "Mesa <release>" to every version string, e.g. "4.6 (Compatibility Profile) Mesa 26.3.1"
    private static final Pattern MESA_VERSION = Pattern.compile("\\bMesa \\d");

    private final String vendor;
    private final String renderer;
    private final String version;

    /**
     * Within Mesa, the vendor string identifies the driver: radeonsi reports "AMD", while r600, zink, llvmpipe and
     * nouveau report "Mesa" or "X.Org".
     */
    private final boolean mesa;

    private GlDriverInfo(String vendor, String renderer, String version) {
        this.vendor = vendor;
        this.renderer = renderer;
        this.version = version;
        this.mesa = MESA_VERSION.matcher(version).find();
    }

    public static GlDriverInfo query() {
        return new GlDriverInfo(queryString(GL11.GL_VENDOR), queryString(GL11.GL_RENDERER), queryString(GL11.GL_VERSION));
    }

    private static String queryString(int name) {
        String value = LWJGL.glGetString(name);
        return value != null ? value : "";
    }

    public boolean isComplete() {
        return !this.vendor.isEmpty() && !this.renderer.isEmpty() && !this.version.isEmpty();
    }
}

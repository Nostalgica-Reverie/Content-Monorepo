package org.embeddedt.embeddium.impl.gl.functions;

import org.embeddedt.embeddium.impl.gl.device.RenderDevice;
import org.taumc.celeritas.lwjgl.GLExtension;

import static org.taumc.celeritas.lwjgl.LWJGLServiceProvider.LWJGL;

public enum MultiDrawIndirectFunctions {
    CORE {
        @Override
        public void multiDrawElementsIndirect(int mode, int type, long indirect, int drawCount, int stride) {
            LWJGL.glMultiDrawElementsIndirect(mode, type, indirect, drawCount, stride);
        }
    },
    NONE {
        @Override
        public void multiDrawElementsIndirect(int mode, int type, long indirect, int drawCount, int stride) {
            throw new UnsupportedOperationException("Multi-draw indirect is not supported");
        }
    };

    /**
     * Draws from the buffer bound to {@code GL_DRAW_INDIRECT_BUFFER}, starting at byte offset {@code indirect}.
     */
    public abstract void multiDrawElementsIndirect(int mode, int type, long indirect, int drawCount, int stride);

    public boolean isSupported() {
        return this != NONE;
    }

    public static MultiDrawIndirectFunctions pickBest(RenderDevice device) {
        // The extension uses the core entry point names, which LWJGL loads for either
        if (LWJGL.isOpenGLVersionSupported(4, 3) || LWJGL.isExtensionSupported(GLExtension.ARB_multi_draw_indirect)) {
            return CORE;
        } else {
            return NONE;
        }
    }
}

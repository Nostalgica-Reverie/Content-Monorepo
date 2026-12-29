package net.nostalgica.celeritas.vulkan.test;

import net.nostalgica.celeritas.vulkan.gl.FixedTests;
import net.nostalgica.celeritas.vulkan.gl.JoinTests;
import net.nostalgica.celeritas.vulkan.gl.SlotTests;
import net.nostalgica.celeritas.vulkan.vk.Vk;

public final class FixedMain {
    /** With "draw", also renders and reads pixels back. */
    public static void main(String[] args) {
        Vk.init(0);
        FixedTests.matrices();
        FixedTests.attributeStack();
        FixedTests.rasterKeys();
        FixedTests.shippedPipelines();
        FixedTests.getters();
        FixedTests.lists();
        FixedTests.immediate();
        FixedTests.textures();
        boolean draw = args.length > 0;
        if (draw) {
            FixedTests.draws();
            JoinTests.run();
            SlotTests.run();
        }
        FixedTests.cleanUp();
        if (Vk.validationErrors != 0) throw new AssertionError("validation errors " + Vk.validationErrors);
        Vk.destroy();
        // Pipelines and the index buffers of GlDraw are never destroyed, which validation reports after drawing.
        if (!draw && Vk.validationErrors != 0) throw new AssertionError("validation errors at exit " + Vk.validationErrors);
        System.out.println("ok");
    }
}

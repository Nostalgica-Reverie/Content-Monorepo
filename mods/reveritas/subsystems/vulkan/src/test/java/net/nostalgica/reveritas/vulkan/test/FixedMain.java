package net.nostalgica.reveritas.vulkan.test;

import net.nostalgica.reveritas.vulkan.gl.FixedTests;
import net.nostalgica.reveritas.vulkan.gl.JoinTests;
import net.nostalgica.reveritas.vulkan.gl.PoseTests;
import net.nostalgica.reveritas.vulkan.gl.SettingsTests;
import net.nostalgica.reveritas.vulkan.gl.SlotTests;
import net.nostalgica.reveritas.vulkan.gl.TraceTests;
import net.nostalgica.reveritas.vulkan.vk.Vk;

public final class FixedMain {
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
            SettingsTests.run();
            TraceTests.run();
            PoseTests.run();
        }
        FixedTests.cleanUp();
        if (Vk.validationErrors != 0) throw new AssertionError("validation errors " + Vk.validationErrors);
        Vk.destroy();
        if (!draw && Vk.validationErrors != 0) throw new AssertionError("validation errors at exit " + Vk.validationErrors);
        System.out.println("ok");
    }
}

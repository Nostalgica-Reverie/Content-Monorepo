package net.nostalgica.celeritas.vulkan.vk;

import java.util.Locale;
import java.util.regex.Pattern;
import org.lwjgl.vulkan.VK12;
import org.lwjgl.vulkan.VK14;

/** Knows which GPUs must not run the renderer. */
public final class Gpus {
    private static final int AMD = 0x1002, NVIDIA = 0x10DE, INTEL = 0x8086;
    private static final Pattern DISCRETE = Pattern.compile("nvidia|geforce|arc (pro )?(a\\d{2,3}|b[5-9]\\d{1,2})"
            + "|radeont? rx(?! ?vega)|radeont? rx vega( 56| 64|$)|radeon vii|vega frontier|radeon (ai )?pro (wx? ?\\d{4}|r\\d{4})");

    private Gpus() {
    }

    /** Drivers that offer Vulkan but draw wrong or crash. Minecraft 26.4 refuses the same ones. */
    public static boolean broken(int driver, int vendor, int device) {
        return switch (driver) {
            // Ivy Bridge, Haswell, Bay Trail, Broadwell and Cherry View through Metal.
            case VK12.VK_DRIVER_ID_MOLTENVK -> vendor == INTEL && switch (device >>> 8) {
                case 0x01, 0x04, 0x0A, 0x0D, 0x0F, 0x16, 0x22 -> true;
                default -> false;
            };
            // Vulkan on top of Direct3D 12, for GPUs that have a driver of their own.
            case VK14.VK_DRIVER_ID_MESA_DOZEN -> vendor == AMD || vendor == 0x1022 || vendor == NVIDIA || vendor == 0x12D2;
            default -> false;
        };
    }

    /** Whether a GPU of this name is a discrete one that runs the game faster with Vulkan. */
    public static boolean discrete(String name) {
        return DISCRETE.matcher(name.toLowerCase(Locale.ROOT).replaceAll("\\((tm|r)\\)", " ").replaceAll("\\s+", " ").strip()).find();
    }
}

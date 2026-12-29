package org.taumc.celeritas.impl.gui;

import org.taumc.celeritas.api.options.structure.OptionStorage;
import org.taumc.celeritas.core.VulkanLaunch;

final class VulkanOptionStorage implements OptionStorage<VulkanOptionStorage> {
    boolean wanted = VulkanLaunch.isWanted();

    @Override
    public VulkanOptionStorage getData() {
        return this;
    }

    @Override
    public void save() {
        VulkanLaunch.setWanted(wanted);
    }
}

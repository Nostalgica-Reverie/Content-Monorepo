package org.taumc.celeritas.impl.render.terrain.tileentity;

public interface MeshedFrame {
    int NONE = 0, ITEM = 1, MAP = 2;

    int celeritas$getMeshedKind();

    void celeritas$setMeshedKind(int kind);
}

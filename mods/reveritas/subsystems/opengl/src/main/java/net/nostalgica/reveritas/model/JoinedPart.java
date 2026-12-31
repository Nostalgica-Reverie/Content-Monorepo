package net.nostalgica.reveritas.model;

import org.jetbrains.annotations.Nullable;

public interface JoinedPart {
    @Nullable PartMesh reveritas$getMesh(float scale);

    int reveritas$getList(float scale);
}

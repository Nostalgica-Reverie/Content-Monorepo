package org.lwjgl.opengl;

import java.nio.ByteBuffer;

final class SdlPeerInfo extends PeerInfo {
    SdlPeerInfo() {
        super(ByteBuffer.allocateDirect(8));
    }

    @Override
    protected void doLockAndInitHandle() {
    }

    @Override
    protected void doUnlock() {
    }
}

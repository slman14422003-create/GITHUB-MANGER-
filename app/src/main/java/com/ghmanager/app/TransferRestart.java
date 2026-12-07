package com.ghmanager.app;

import java.io.IOException;

final class TransferRestart extends IOException {
    TransferRestart() {
        super("restart");
    }
}

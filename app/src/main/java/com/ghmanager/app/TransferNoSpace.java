package com.ghmanager.app;

import java.io.IOException;

final class TransferNoSpace extends IOException {
    TransferNoSpace(String m) {
        super(m);
    }
}

package com.termux.x11;

import android.view.Surface;
import android.os.ParcelFileDescriptor;

interface ICmdEntryInterface {
    ParcelFileDescriptor getXConnection();
    ParcelFileDescriptor getLogcatOutput();
    void reportFatalError(String message);
    void windowChanged(in Surface surface);
    void cursorWindowChanged(in Surface surface);
    boolean isProbing();
    void probeDrawn(int pixel);
}

package com.limelight.pyrowave;

import android.os.Build;
import android.view.Surface;

/**
 * PyroWave, the codec Vibepollo can stream instead of H.264 / HEVC / AV1: every frame stands
 * alone (a lost packet costs one frame, never a smear until the next keyframe) and decodes in
 * a millisecond or two on the GPU, at the price of hundreds of megabits a second. Decoded with
 * Vulkan (PyroWave's own decoder) and drawn straight to the stream's surface.
 */
public final class PyroWave {

    /** decode(): shown. */
    public static final int DECODED = 0;
    /** decode(): not a complete frame, or nothing to show it on right now (the next one replaces it). */
    public static final int DROPPED = 1;
    /** decode(): the GPU was lost. */
    public static final int FAILED = -1;

    private static boolean loaded;
    private static String loadError;
    private static Boolean supported;
    private static String unsupportedWhy;

    private PyroWave() {
    }

    /** The native library is in (Android 10+). */
    public static synchronized boolean load() {
        if (loaded) {
            return true;
        }
        if (Build.VERSION.SDK_INT < 29) {
            loadError = "Android 10 or newer is needed";
            return false;
        }
        try {
            System.loadLibrary("pocketpw");
            loaded = true;
        } catch (Throwable t) {
            loadError = t.getMessage() != null ? t.getMessage() : t.toString();
        }
        return loaded;
    }

    /** This handheld can decode it (Vulkan 1.3 and what the decoder needs). Blocking, once. */
    public static synchronized boolean supported() {
        if (supported == null) {
            if (!load()) {
                supported = false;
                unsupportedWhy = loadError;
            }
            else {
                boolean ok;
                try {
                    ok = nativeProbe();
                    unsupportedWhy = ok ? null : nativeProbeError();
                } catch (Throwable t) {
                    ok = false;
                    unsupportedWhy = t.toString();
                }
                supported = ok;
            }
        }
        return supported;
    }

    /** Why supported() said no (null if it didn't). */
    public static synchronized String whyUnsupported() {
        return unsupportedWhy;
    }

    /**
     * A decoder drawing to surface (the stream's), width x height, with the stream's matrix
     * (colorSpace: 0 BT.601, 1 BT.709, 2 BT.2020) and range. 0 if it can't (see lastError).
     */
    public static long create(Surface surface, int width, int height, int colorSpace, boolean fullRange) {
        if (!load()) {
            return 0;
        }
        return nativeCreate(surface, width, height, colorSpace, fullRange);
    }

    public static int decode(long handle, byte[] data, int length) {
        return handle != 0 ? nativeDecode(handle, data, length) : FAILED;
    }

    public static String lastError(long handle) {
        return loaded ? nativeLastError(handle) : loadError;
    }

    public static void destroy(long handle) {
        if (handle != 0) {
            nativeDestroy(handle);
        }
    }

    private static native boolean nativeProbe();
    private static native String nativeProbeError();
    private static native long nativeCreate(Surface surface, int width, int height, int colorSpace, boolean fullRange);
    private static native int nativeDecode(long handle, byte[] data, int length);
    private static native String nativeLastError(long handle);
    private static native void nativeDestroy(long handle);
}

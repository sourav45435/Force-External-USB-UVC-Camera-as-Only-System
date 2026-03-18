package com.uvc.camera.enabler;

import android.content.Context;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.os.Handler;

import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface;
import io.github.libxposed.api.annotations.BeforeInvocation;
import io.github.libxposed.api.annotations.AfterInvocation;

/**
 * Main entry point for the UVC Camera Enabler LSPosed module.
 * This module forces USB UVC external camera to be the only usable system camera.
 */
public class MainHook extends XposedModule implements XposedModuleInterface {

    private static final String TAG = "UVCCameraEnabler";
    private static Context moduleContext;
    private static UVCCameraMonitor uvcMonitor;

    @Override
    public void onPackageLoaded(PackageLoadedParam param) {
        String packageName = param.getPackageName();
        log(TAG, "Loading module for package: " + packageName);

        // Initialize UVC monitor with the app context
        try {
            Context appContext = param.getLoadedApk().getApplicationContext();
            uvcMonitor = new UVCCameraMonitor(appContext);
        } catch (Throwable t) {
            log(TAG, "Failed to get app context: " + t.getMessage());
        }

        // Hook Camera2 API
        try {
            CameraManagerHook.hook(this, param.getClassLoader());
        } catch (Throwable t) {
            log(TAG, "Failed to hook Camera2 API: " + t.getMessage());
        }

        // Hook Legacy Camera API
        try {
            LegacyCameraHook.hook(this, param.getClassLoader());
        } catch (Throwable t) {
            log(TAG, "Failed to hook Legacy Camera API: " + t.getMessage());
        }

        // Hook Intent-based camera requests
        try {
            IntentCameraHook.hook(this, param.getClassLoader());
        } catch (Throwable t) {
            log(TAG, "Failed to hook Intent camera: " + t.getMessage());
        }
    }

    @Override
    public void onHookEnabled(HookEnabledParam param) {
        log(TAG, "Module hook enabled for: " + param.getPackageName());
    }

    /**
     * Check if UVC camera is available
     */
    public static boolean isUVCAvailable() {
        return uvcMonitor != null && uvcMonitor.isUVCAvailable();
    }

    /**
     * Get the mapped UVC camera ID for a requested camera ID
     */
    public static String getUVCCameraId(String requestedId) {
        if (uvcMonitor != null) {
            return uvcMonitor.getMappedCameraId(requestedId);
        }
        return "0"; // Default to first camera
    }

    /**
     * Get all available camera IDs (UVC only when available)
     */
    public static String[] getFilteredCameraIds() {
        if (uvcMonitor != null) {
            return uvcMonitor.getAvailableCameraIds();
        }
        return new String[]{"0", "1"};
    }

    /**
     * Check if we should block internal cameras
     */
    public static boolean shouldBlockInternalCameras() {
        return isUVCAvailable();
    }

    /**
     * Log utility
     */
    public static void logDebug(String tag, String message) {
        android.util.Log.d(tag, message);
    }
}
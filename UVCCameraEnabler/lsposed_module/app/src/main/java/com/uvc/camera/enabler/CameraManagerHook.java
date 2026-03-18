package com.uvc.camera.enabler;

import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.os.Handler;
import android.util.Size;
import android.util.Range;
import android.view.Surface;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedHooker;

/**
 * Hooks for Camera2 API CameraManager class.
 * Intercepts camera enumeration and device opening to redirect to UVC camera.
 */
public class CameraManagerHook {

    private static final String TAG = "UVCCameraManagerHook";

    // Original camera characteristics cache
    private static final Map<String, CameraCharacteristics> originalCharacteristics = new HashMap<>();

    // UVC camera characteristics (will be populated when UVC is detected)
    private static CameraCharacteristics uvcCharacteristics;

    /**
     * Install all CameraManager hooks
     */
    public static void hook(XposedModule module, ClassLoader classLoader) {
        module.log(TAG, "Installing CameraManager hooks...");

        try {
            hookGetCameraIdList(module, classLoader);
        } catch (Throwable t) {
            module.log(TAG, "Failed to hook getCameraIdList: " + t.getMessage());
        }

        try {
            hookOpenCamera(module, classLoader);
        } catch (Throwable t) {
            module.log(TAG, "Failed to hook openCamera: " + t.getMessage());
        }

        try {
            hookGetCameraCharacteristics(module, classLoader);
        } catch (Throwable t) {
            module.log(TAG, "Failed to hook getCameraCharacteristics: " + t.getMessage());
        }

        try {
            hookGetCameraIdListNoLazy(module, classLoader);
        } catch (Throwable t) {
            module.log(TAG, "Failed to hook getCameraIdListNoLazy: " + t.getMessage());
        }
    }

    /**
     * Hook CameraManager.getCameraIdList()
     * Returns only UVC camera IDs when UVC is connected
     */
    private static void hookGetCameraIdList(XposedModule module, ClassLoader classLoader) throws Throwable {
        Class<?> cameraManagerClass = classLoader.loadClass("android.hardware.camera2.CameraManager");
        Method getCameraIdListMethod = cameraManagerClass.getDeclaredMethod("getCameraIdList");

        module.hook(getCameraIdListMethod, new XposedHooker() {
            @Override
            public void before(HookParam param) throws Throwable {
                if (!MainHook.shouldBlockInternalCameras()) {
                    return; // Don't filter if no UVC connected
                }

                module.log(TAG, "getCameraIdList() intercepted - returning UVC cameras only");

                // Return only UVC camera IDs (mapped to 0, 1)
                String[] uvcCameraIds = MainHook.getFilteredCameraIds();
                param.setResult(uvcCameraIds);
            }
        });
    }

    /**
     * Hook internal getCameraIdListNoLazy method
     */
    private static void hookGetCameraIdListNoLazy(XposedModule module, ClassLoader classLoader) throws Throwable {
        Class<?> cameraManagerClass = classLoader.loadClass("android.hardware.camera2.CameraManager");

        // Try to find the internal method
        Method method = null;
        try {
            method = cameraManagerClass.getDeclaredMethod("getCameraIdListNoLazy");
        } catch (NoSuchMethodException e) {
            // Method might not exist on all Android versions
            return;
        }

        Method finalMethod = method;
        module.hook(finalMethod, new XposedHooker() {
            @Override
            public void before(HookParam param) throws Throwable {
                if (!MainHook.shouldBlockInternalCameras()) {
                    return;
                }

                String[] uvcCameraIds = MainHook.getFilteredCameraIds();
                param.setResult(uvcCameraIds);
            }
        });
    }

    /**
     * Hook CameraManager.openCamera()
     * Redirects camera opening to UVC camera
     */
    private static void hookOpenCamera(XposedModule module, ClassLoader classLoader) throws Throwable {
        Class<?> cameraManagerClass = classLoader.loadClass("android.hardware.camera2.CameraManager");
        Class<?> callbackClass = classLoader.loadClass("android.hardware.camera2.CameraDevice$StateCallback");

        // Hook openCamera(String, StateCallback, Handler)
        Method openCameraMethod = cameraManagerClass.getDeclaredMethod(
            "openCamera",
            String.class,
            callbackClass,
            Handler.class
        );

        module.hook(openCameraMethod, new XposedHooker() {
            @Override
            public void before(HookParam param) throws Throwable {
                String requestedCameraId = (String) param.args[0];

                module.log(TAG, "openCamera() called with cameraId: " + requestedCameraId);

                if (!MainHook.shouldBlockInternalCameras()) {
                    return;
                }

                // Redirect to UVC camera
                String uvcCameraId = MainHook.getUVCCameraId(requestedCameraId);
                param.args[0] = uvcCameraId;

                module.log(TAG, "Redirected camera open: " + requestedCameraId + " -> " + uvcCameraId);
            }
        });

        // Hook openCamera(String, Executor, StateCallback) - Android 11+
        try {
            Class<?> executorClass = classLoader.loadClass("java.util.concurrent.Executor");
            Method openCameraExecutorMethod = cameraManagerClass.getDeclaredMethod(
                "openCamera",
                String.class,
                executorClass,
                callbackClass
            );

            module.hook(openCameraExecutorMethod, new XposedHooker() {
                @Override
                public void before(HookParam param) throws Throwable {
                    String requestedCameraId = (String) param.args[0];

                    module.log(TAG, "openCamera(Executor) called with cameraId: " + requestedCameraId);

                    if (!MainHook.shouldBlockInternalCameras()) {
                        return;
                    }

                    String uvcCameraId = MainHook.getUVCCameraId(requestedCameraId);
                    param.args[0] = uvcCameraId;

                    module.log(TAG, "Redirected camera open: " + requestedCameraId + " -> " + uvcCameraId);
                }
            });
        } catch (NoSuchMethodException e) {
            // Method not available on older Android versions
        }
    }

    /**
     * Hook CameraManager.getCameraCharacteristics()
     * Modifies camera characteristics to appear as internal camera
     */
    private static void hookGetCameraCharacteristics(XposedModule module, ClassLoader classLoader) throws Throwable {
        Class<?> cameraManagerClass = classLoader.loadClass("android.hardware.camera2.CameraManager");
        Method getCharacteristicsMethod = cameraManagerClass.getDeclaredMethod(
            "getCameraCharacteristics",
            String.class
        );

        module.hook(getCharacteristicsMethod, new XposedHooker() {
            @Override
            public void after(HookParam param) throws Throwable {
                if (!MainHook.shouldBlockInternalCameras()) {
                    return;
                }

                String cameraId = (String) param.args[0];
                CameraCharacteristics original = (CameraCharacteristics) param.getResult();

                if (original == null) {
                    return;
                }

                module.log(TAG, "getCameraCharacteristics() for cameraId: " + cameraId);

                // Modify characteristics to hide "external" nature
                try {
                    CameraCharacteristics modified = modifyCharacteristics(original, module);
                    param.setResult(modified);
                } catch (Throwable t) {
                    module.log(TAG, "Failed to modify characteristics: " + t.getMessage());
                }
            }
        });
    }

    /**
     * Modify camera characteristics to appear as internal camera
     * Changes HARDWARE_LEVEL from EXTERNAL to FULL or LEVEL_3
     */
    private static CameraCharacteristics modifyCharacteristics(
        CameraCharacteristics original,
        XposedModule module
    ) {
        try {
            // Get the current hardware level
            Integer hardwareLevel = original.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL);

            if (hardwareLevel != null && hardwareLevel == CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_EXTERNAL) {
                module.log(TAG, "Spoofing EXTERNAL camera to FULL hardware level");

                // Create a wrapper that overrides specific keys
                return new SpoofedCameraCharacteristics(original);
            }
        } catch (Throwable t) {
            module.log(TAG, "Error modifying characteristics: " + t.getMessage());
        }

        return original;
    }

    /**
     * Spoofed CameraCharacteristics that overrides EXTERNAL to FULL hardware level
     */
    private static class SpoofedCameraCharacteristics extends CameraCharacteristics {

        private final CameraCharacteristics original;
        private final Map<Key<?>, Object> overrides = new HashMap<>();

        @SuppressWarnings("unchecked")
        public SpoofedCameraCharacteristics(CameraCharacteristics original) {
            this.original = original;

            // Override hardware level from EXTERNAL to FULL
            overrides.put(
                CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL,
                CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_FULL
            );

            // Optionally override other characteristics
            // Some apps may check these to determine camera quality
            try {
                Integer facing = original.get(CameraCharacteristics.LENS_FACING);
                if (facing != null) {
                    overrides.put(CameraCharacteristics.LENS_FACING, facing);
                }
            } catch (Throwable ignored) {}

            try {
                Integer sensorOrientation = original.get(CameraCharacteristics.SENSOR_ORIENTATION);
                if (sensorOrientation != null) {
                    overrides.put(CameraCharacteristics.SENSOR_ORIENTATION, sensorOrientation);
                }
            } catch (Throwable ignored) {}
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> T get(Key<T> key) {
            if (overrides.containsKey(key)) {
                return (T) overrides.get(key);
            }
            return original.get(key);
        }

        @Override
        public <T> T get(Key<T> key, T defaultValue) {
            T value = get(key);
            return value != null ? value : defaultValue;
        }

        @Override
        public java.util.List<Key<?>> getKeys() {
            java.util.List<Key<?>> keys = new java.util.ArrayList<>(original.getKeys());
            keys.addAll(overrides.keySet());
            return keys;
        }
    }
}
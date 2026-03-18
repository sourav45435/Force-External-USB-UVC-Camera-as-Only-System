package com.uvc.camera.enabler;

import android.hardware.Camera;
import android.hardware.Camera.CameraInfo;

import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedHooker;

import java.lang.reflect.Method;

/**
 * Hooks for Legacy Camera1 API.
 * Forces UVC camera for apps still using the deprecated Camera API.
 */
public class LegacyCameraHook {

    private static final String TAG = "UVCLegacyCameraHook";

    /**
     * Install all Legacy Camera API hooks
     */
    public static void hook(XposedModule module, ClassLoader classLoader) {
        module.log(TAG, "Installing Legacy Camera API hooks...");

        try {
            hookGetNumberOfCameras(module, classLoader);
        } catch (Throwable t) {
            module.log(TAG, "Failed to hook getNumberOfCameras: " + t.getMessage());
        }

        try {
            hookCameraOpen(module, classLoader);
        } catch (Throwable t) {
            module.log(TAG, "Failed to hook Camera.open: " + t.getMessage());
        }

        try {
            hookCameraOpenNoArg(module, classLoader);
        } catch (Throwable t) {
            module.log(TAG, "Failed to hook Camera.open(): " + t.getMessage());
        }

        try {
            hookGetCameraInfo(module, classLoader);
        } catch (Throwable t) {
            module.log(TAG, "Failed to hook getCameraInfo: " + t.getMessage());
        }
    }

    /**
     * Hook Camera.getNumberOfCameras()
     * Returns only UVC camera count when UVC is connected
     */
    private static void hookGetNumberOfCameras(XposedModule module, ClassLoader classLoader) throws Throwable {
        Class<?> cameraClass = classLoader.loadClass("android.hardware.Camera");
        Method getNumberOfCamerasMethod = cameraClass.getDeclaredMethod("getNumberOfCameras");

        module.hook(getNumberOfCamerasMethod, new XposedHooker() {
            @Override
            public void before(HookParam param) throws Throwable {
                if (!MainHook.shouldBlockInternalCameras()) {
                    return;
                }

                module.log(TAG, "getNumberOfCameras() intercepted");

                // Return 2 for front and back UVC cameras
                param.setResult(2);
            }
        });
    }

    /**
     * Hook Camera.open(int cameraId)
     * Redirects to UVC camera or blocks internal camera access
     */
    private static void hookCameraOpen(XposedModule module, ClassLoader classLoader) throws Throwable {
        Class<?> cameraClass = classLoader.loadClass("android.hardware.Camera");
        Method openMethod = cameraClass.getDeclaredMethod("open", int.class);

        module.hook(openMethod, new XposedHooker() {
            @Override
            public void before(HookParam param) throws Throwable {
                int requestedCameraId = (Integer) param.args[0];

                module.log(TAG, "Camera.open(" + requestedCameraId + ") intercepted");

                if (!MainHook.shouldBlockInternalCameras()) {
                    return;
                }

                // For Camera1 API, external cameras are not well supported
                // We have two options:
                // 1. Redirect to camera ID 0 (UVC mapped)
                // 2. Throw RuntimeException to indicate camera unavailable

                // Option 1: Redirect to UVC
                int uvcCameraId = 0; // UVC is mapped to camera 0
                if (requestedCameraId != uvcCameraId) {
                    module.log(TAG, "Redirecting Camera.open from " + requestedCameraId + " to " + uvcCameraId);
                    param.args[0] = uvcCameraId;
                }

                // Option 2: Block completely (uncomment to use)
                // param.setThrowable(new RuntimeException("Internal cameras are blocked. Use external UVC camera."));
            }
        });
    }

    /**
     * Hook Camera.open() (no arguments - opens default camera)
     */
    private static void hookCameraOpenNoArg(XposedModule module, ClassLoader classLoader) throws Throwable {
        Class<?> cameraClass = classLoader.loadClass("android.hardware.Camera");
        Method openMethod = cameraClass.getDeclaredMethod("open");

        module.hook(openMethod, new XposedHooker() {
            @Override
            public void before(HookParam param) throws Throwable {
                module.log(TAG, "Camera.open() (default) intercepted");

                if (!MainHook.shouldBlockInternalCameras()) {
                    return;
                }

                // The default open() calls open(0) internally
                // We let it proceed as 0 is mapped to UVC
                module.log(TAG, "Default camera open - will use UVC camera (ID 0)");
            }
        });
    }

    /**
     * Hook Camera.getCameraInfo(int, CameraInfo)
     * Spoofs camera info to hide external camera nature
     */
    private static void hookGetCameraInfo(XposedModule module, ClassLoader classLoader) throws Throwable {
        Class<?> cameraClass = classLoader.loadClass("android.hardware.Camera");
        Class<?> cameraInfoClass = classLoader.loadClass("android.hardware.Camera$CameraInfo");

        Method getCameraInfoMethod = cameraClass.getDeclaredMethod(
            "getCameraInfo",
            int.class,
            cameraInfoClass
        );

        module.hook(getCameraInfoMethod, new XposedHooker() {
            @Override
            public void after(HookParam param) throws Throwable {
                if (!MainHook.shouldBlockInternalCameras()) {
                    return;
                }

                int cameraId = (Integer) param.args[0];
                Object cameraInfo = param.args[1];

                module.log(TAG, "getCameraInfo(" + cameraId + ") intercepted");

                // Modify CameraInfo fields
                if (cameraInfo != null) {
                    try {
                        // facing: CAMERA_FACING_BACK = 0, CAMERA_FACING_FRONT = 1
                        java.lang.reflect.Field facingField = cameraInfoClass.getDeclaredField("facing");
                        facingField.setAccessible(true);

                        java.lang.reflect.Field orientationField = cameraInfoClass.getDeclaredField("orientation");
                        orientationField.setAccessible(true);

                        java.lang.reflect.Field canDisableShutterSoundField = 
                            cameraInfoClass.getDeclaredField("canDisableShutterSound");
                        canDisableShutterSoundField.setAccessible(true);

                        if (cameraId == 0) {
                            // Back camera
                            facingField.setInt(cameraInfo, CameraInfo.CAMERA_FACING_BACK);
                            orientationField.setInt(cameraInfo, 90); // Typical back camera orientation
                        } else if (cameraId == 1) {
                            // Front camera
                            facingField.setInt(cameraInfo, CameraInfo.CAMERA_FACING_FRONT);
                            orientationField.setInt(cameraInfo, 270); // Typical front camera orientation
                        }

                        canDisableShutterSoundField.setBoolean(cameraInfo, true);

                        module.log(TAG, "Spoofed CameraInfo for camera " + cameraId);

                    } catch (Throwable t) {
                        module.log(TAG, "Failed to modify CameraInfo: " + t.getMessage());
                    }
                }
            }
        });
    }
}
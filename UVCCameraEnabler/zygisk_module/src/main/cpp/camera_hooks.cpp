/**
 * Camera Service Native Hooks Implementation
 * 
 * This file implements native hooks for CameraService and related
 * camera HAL interfaces to redirect camera access to UVC.
 */

#include "camera_hooks.h"
#include <android/log.h>
#include <dlfcn.h>
#include <string.h>
#include <stdlib.h>
#include <unistd.h>

#define LOG_TAG "UVCCameraHooks"
#define LOGD(...) __android_log_print(ANDROID_LOG_DEBUG, LOG_TAG, __VA_ARGS__)
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

// Original function pointers (for calling original implementations)
static void* (*orig_getCameraIdList)(void*) = nullptr;
static void* (*orig_connectDevice)(void*, int, int, int, void*, void*) = nullptr;
static void* (*orig_getCameraCharacteristics)(void*, const char*, void*) = nullptr;

// Hooked function implementations
static void* hooked_getCameraIdList(void* thiz);
static void* hooked_connectDevice(void* thiz, int cameraId, int clientPid, int clientUid, void* clientPackage, void* clientName);

// UVC state
static bool g_uvc_available = false;
static char g_uvc_camera_id[32] = "0";
static zygisk::Api* g_zygisk_api = nullptr;

/**
 * Hook implementation for getCameraIdList
 * Filters the camera list to return only UVC camera IDs
 */
static void* hooked_getCameraIdList(void* thiz) {
    LOGD("hooked_getCameraIdList called");
    
    // Call original function
    void* result = orig_getCameraIdList(thiz);
    
    if (result == nullptr) {
        return result;
    }
    
    // Check if UVC is available
    if (!g_uvc_available) {
        LOGD("UVC not available, returning original list");
        return result;
    }
    
    // The result is typically a Vector<String16> or similar
    // We need to filter it to only include UVC camera IDs
    // This requires knowledge of CameraService internals
    
    LOGI("Filtering camera list to UVC only");
    
    // In a real implementation, we would:
    // 1. Cast result to appropriate type (Vector<String16>)
    // 2. Clear it and add only UVC camera IDs
    // 3. Return the modified list
    
    // For now, we return the original and rely on Java hooks
    return result;
}

/**
 * Hook implementation for connectDevice
 * Redirects camera device opening to UVC camera
 */
static void* hooked_connectDevice(void* thiz, int cameraId, int clientPid, 
                                   int clientUid, void* clientPackage, void* clientName) {
    LOGD("hooked_connectDevice called for cameraId=%d", cameraId);
    
    if (g_uvc_available) {
        // Redirect to UVC camera
        LOGI("Redirecting camera %d to UVC camera %s", cameraId, g_uvc_camera_id);
        
        // Map requested cameraId to UVC camera
        int uvcCameraId = atoi(g_uvc_camera_id);
        
        // Call original with modified camera ID
        return orig_connectDevice(thiz, uvcCameraId, clientPid, clientUid, 
                                   clientPackage, clientName);
    }
    
    // No UVC, use original
    return orig_connectDevice(thiz, cameraId, clientPid, clientUid, 
                               clientPackage, clientName);
}

/**
 * Find CameraService symbols in memory
 */
static void* findSymbol(const char* libPath, const char* symbolName) {
    void* handle = dlopen(libPath, RTLD_NOW);
    if (handle == nullptr) {
        LOGD("Could not open %s: %s", libPath, dlerror());
        return nullptr;
    }
    
    void* sym = dlsym(handle, symbolName);
    if (sym == nullptr) {
        LOGD("Could not find symbol %s in %s", symbolName, libPath);
    }
    
    return sym;
}

/**
 * Install hooks for CameraService
 */
bool installCameraServiceHooks(zygisk::Api* api) {
    if (api == nullptr) {
        LOGE("Invalid API pointer");
        return false;
    }
    
    g_zygisk_api = api;
    
    // Check for UVC presence
    g_uvc_available = isUVCAvailableNative();
    LOGI("UVC camera available: %s", g_uvc_available ? "yes" : "no");
    
    // CameraService is typically in libcameraservice.so
    const char* cameraLibs[] = {
        "libcameraservice.so",
        "/system/lib64/libcameraservice.so",
        "/apex/com.android.camera/lib64/libcameraservice.so",
        nullptr
    };
    
    bool hooksInstalled = false;
    
    for (int i = 0; cameraLibs[i] != nullptr; i++) {
        const char* lib = cameraLibs[i];
        LOGD("Attempting to hook %s", lib);
        
        // Try to find and hook CameraService::getCameraIdList
        // Symbol names are mangled C++ names
        
        // Example mangled names (actual names vary by Android version):
        // _ZN7android13CameraService13getCameraIdListEv
        // _ZN7android13CameraService14connectDevice_EiijRKNS_8String16ES3_
        
        // For Android 14/15, CameraService uses AIDL interfaces
        // We need to hook ICameraProvider methods instead
        
        // Register PLT hooks
        // Note: Actual implementation requires precise symbol names
        
        // Hook attempt for getCameraIdList
        api->pltHookRegister(
            lib,
            "_ZN7android13CameraService13getCameraIdListEv", // Mangled name
            (void*)hooked_getCameraIdList,
            (void**)&orig_getCameraIdList
        );
        
        // Hook attempt for connectDevice
        api->pltHookRegister(
            lib,
            "_ZN7android13CameraService14connectDevice_EiijRKNS_8String16ES3_",
            (void*)hooked_connectDevice,
            (void**)&orig_connectDevice
        );
        
        hooksInstalled = true; // At least we tried
    }
    
    // Commit hooks
    if (hooksInstalled) {
        bool success = api->pltHookCommit();
        LOGI("PLT hooks committed: %s", success ? "success" : "failed");
        return success;
    }
    
    return false;
}

/**
 * Check for UVC camera presence at native level
 */
bool isUVCAvailableNative() {
    // Check /dev/video* devices
    for (int i = 0; i < 10; i++) {
        char path[32];
        snprintf(path, sizeof(path), "/dev/video%d", i);
        if (access(path, F_OK) == 0) {
            LOGD("Found video device: %s", path);
            
            // In production, we would check if this is specifically a UVC device
            // by reading from /sys/class/video4linux/videoX/name or similar
            
            return true;
        }
    }
    
    // Check sysfs for UVC devices
    if (access("/sys/bus/usb/drivers/uvcvideo", F_OK) == 0) {
        LOGD("UVC driver present in sysfs");
        // Check if any devices are bound
        // In production, parse /sys/bus/usb/drivers/uvcvideo/
    }
    
    return false;
}

/**
 * Get the UVC camera ID to use
 */
const char* getUVCCameraIdNative() {
    return g_uvc_camera_id;
}
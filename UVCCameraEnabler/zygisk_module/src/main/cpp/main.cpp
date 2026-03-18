/**
 * UVC Camera Enabler - Zygisk Native Module
 * 
 * This module hooks native camera service methods to redirect
 * camera access to USB UVC external cameras.
 * 
 * Target: Android 15 (API 35)
 * Architecture: arm64-v8a
 */

#include <jni.h>
#include <string>
#include <vector>
#include <map>
#include <mutex>
#include <dlfcn.h>
#include <unistd.h>
#include <android/log.h>

#include "include/zygisk.h"
#include "camera_hooks.h"

#define LOG_TAG "UVCZygisk"
#define LOGD(...) __android_log_print(ANDROID_LOG_DEBUG, LOG_TAG, __VA_ARGS__)
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)

// Module configuration
static const char* MODULE_NAME = "UVCCameraEnabler";
static const char* TARGET_PROP = "persist.uvc.camera.enabled";

// Global state
static zygisk::Api* g_api = nullptr;
static JNIEnv* g_env = nullptr;
static bool g_hooks_installed = false;
static bool g_uvc_enabled = false;
static std::mutex g_hook_mutex;

// UVC Camera configuration
struct UvcCameraConfig {
    std::string uvcCameraId;
    bool blockInternal;
    bool spoofHardwareLevel;
    bool verboseLogging;
};

static UvcCameraConfig g_config = {
    .uvcCameraId = "0",
    .blockInternal = true,
    .spoofHardwareLevel = true,
    .verboseLogging = false
};

// Forward declarations
static bool shouldHookPackage(const char* packageName);
static void installCameraHooks();
static bool checkUVCPresence();

/**
 * Main Zygisk Module class
 */
class UVCCameraModule : public zygisk::ModuleBase {
public:
    void onLoad(zygisk::Api* api, JNIEnv* env) override {
        g_api = api;
        g_env = env;
        
        LOGI("UVC Camera Enabler Zygisk module loaded");
        
        // Check if UVC camera is present
        g_uvc_enabled = checkUVCPresence();
        LOGI("UVC camera present: %s", g_uvc_enabled ? "yes" : "no");
        
        // Load configuration
        loadConfig();
    }

    void preAppSpecialize(zygisk::AppSpecializeArgs* args) override {
        const char* packageName = env()->GetStringUTFChars(args->nice_name, nullptr);
        
        LOGD("preAppSpecialize: %s", packageName);
        
        if (shouldHookPackage(packageName)) {
            LOGI("Installing camera hooks for: %s", packageName);
            installCameraHooks();
        }
        
        env()->ReleaseStringUTFChars(args->nice_name, packageName);
    }

    void postAppSpecialize(const zygisk::AppSpecializeArgs* args) override {
        // Hooks are installed in preAppSpecialize
        LOGD("postAppSpecialize completed");
    }

    void preServerSpecialize(zygisk::ServerSpecializeArgs* args) override {
        LOGD("preServerSpecialize: system_server");
        // Install hooks for system_server
        installCameraHooks();
    }

    void postServerSpecialize(const zygisk::ServerSpecializeArgs* args) override {
        LOGD("postServerSpecialize completed");
    }

private:
    JNIEnv* env() { return g_env; }

    void loadConfig() {
        // Load configuration from system property or file
        char value[PROP_VALUE_MAX] = {0};
        if (__system_property_get(TARGET_PROP, value) > 0) {
            g_uvc_enabled = (strcmp(value, "1") == 0);
        }
    }
};

/**
 * Check if we should hook this package
 */
static bool shouldHookPackage(const char* packageName) {
    if (packageName == nullptr) {
        return false;
    }

    // Always hook system_server and framework
    if (strcmp(packageName, "android") == 0 || 
        strcmp(packageName, "system_server") == 0) {
        return true;
    }

    // Hook camera-related packages
    const char* cameraPackages[] = {
        "com.android.camera",
        "com.android.camera2",
        "com.google.android.GoogleCamera",
        "com.google.android.GoogleCameraEng",
        "com.android.gallery3d",
        "net.sourceforge.opencamera",
        nullptr
    };

    for (int i = 0; cameraPackages[i] != nullptr; i++) {
        if (strcmp(packageName, cameraPackages[i]) == 0) {
            return true;
        }
    }

    // Hook communication apps that use camera
    const char* commPackages[] = {
        "com.whatsapp",
        "com.instagram.android",
        "com.snapchat.android",
        "com.discord",
        "com.telegram.messenger",
        "com.google.android.apps.meetings",
        "us.zoom.videomeetings",
        "com.microsoft.teams",
        "com.skype.raider",
        nullptr
    };

    for (int i = 0; commPackages[i] != nullptr; i++) {
        if (strcmp(packageName, commPackages[i]) == 0) {
            return true;
        }
    }

    // Check for camera permission in manifest (simplified check)
    // In production, would parse the APK manifest
    
    return false;
}

/**
 * Check for UVC camera presence
 */
static bool checkUVCPresence() {
    // Check for video devices in /dev
    for (int i = 0; i < 10; i++) {
        char path[32];
        snprintf(path, sizeof(path), "/dev/video%d", i);
        if (access(path, F_OK) == 0) {
            LOGD("Found video device: %s", path);
            // In production, would check if this is a UVC device
            return true;
        }
    }
    
    // Check sysfs for UVC devices
    if (access("/sys/class/video4linux", F_OK) == 0) {
        // Parse video4linux devices
        return true;
    }
    
    return false;
}

/**
 * Install camera hooks using PLT hooking
 */
static void installCameraHooks() {
    std::lock_guard<std::mutex> lock(g_hook_mutex);
    
    if (g_hooks_installed) {
        LOGD("Hooks already installed");
        return;
    }
    
    LOGI("Installing native camera hooks...");
    
    // Install hooks using the API
    if (g_api == nullptr) {
        LOGE("API not available");
        return;
    }
    
    // Hook libcameraservice.so
    bool success = installCameraServiceHooks(g_api);
    
    if (success) {
        g_hooks_installed = true;
        LOGI("Native camera hooks installed successfully");
    } else {
        LOGE("Failed to install some camera hooks");
    }
}

/**
 * Zygisk module entry point
 */
REGISTER_ZYGISK_MODULE(UVCCameraModule)
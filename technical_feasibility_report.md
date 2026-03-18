# Android UVC Camera Override System - Technical Feasibility Report

## Executive Summary

This report analyzes the technical feasibility of developing a system that forces a USB UVC external camera to behave as the only usable system camera on a Pixel 8a running EvolutionX 15 (Android 15) with Magisk + Zygisk + LSPosed.

### Verdict: **Technically Challenging but Feasible with Significant Limitations**

The proposed solution requires deep integration across multiple layers of the Android camera stack, combining Java-level hooks (LSPosed), native-level interception (Zygisk), and careful coordination with the UVC camera subsystem.

---

## Technical Architecture Overview

### Android Camera Stack (Android 15)

```
┌─────────────────────────────────────────────────────────────┐
│                    Application Layer                         │
│  (CameraX, Camera2 API, Camera1 API, Direct Intent)         │
└─────────────────────────┬───────────────────────────────────┘
                          │
┌─────────────────────────▼───────────────────────────────────┐
│                 Framework Layer (Java)                       │
│  CameraManager, CameraDevice, CameraCharacteristics         │
│  - getCameraIdList()                                         │
│  - openCamera()                                              │
│  - getCameraCharacteristics()                               │
└─────────────────────────┬───────────────────────────────────┘
                          │
┌─────────────────────────▼───────────────────────────────────┐
│                 CameraService (Native)                       │
│  cameraservice (system_server process)                       │
│  - CameraProviderManager                                     │
│  - CameraDeviceClient                                        │
└─────────────────────────┬───────────────────────────────────┘
                          │
┌─────────────────────────▼───────────────────────────────────┐
│                 HAL Layer (AIDL/HIDL)                        │
│  ICameraProvider (internal/0, external/0)                   │
│  ICameraDevice                                               │
│  - ExternalCameraProvider                                    │
│  - Internal Camera HAL                                       │
└─────────────────────────┬───────────────────────────────────┘
                          │
┌─────────────────────────▼───────────────────────────────────┐
│                 Kernel Layer                                 │
│  V4L2 Driver, UVC Driver (CONFIG_USB_VIDEO_CLASS)           │
│  /dev/video* devices                                         │
└─────────────────────────────────────────────────────────────┘
```

---

## Technical Challenges & Solutions

### Challenge 1: Camera ID Enumeration Override

**Problem:** Android's CameraManager.getCameraIdList() returns all available cameras including internal cameras.

**Solution Approach (LSPosed Java Hooks):**

```java
// Hook CameraManager.getCameraIdList()
Xposed.hookMethod(
    CameraManager.class.getDeclaredMethod("getCameraIdList"),
    new MethodHook() {
        @Override
        protected void before(MethodHookParam param) {
            // Return only UVC camera IDs
            param.setResult(new String[]{"0", "1"}); // Remapped to UVC
        }
    }
);

// Hook CameraManager.getCameraCharacteristics()
// Redirect characteristics requests to UVC camera capabilities
```

**Key Hook Points:**
1. `CameraManager.getCameraIdList()` → Return filtered list
2. `CameraManager.getCameraIdListNoLazy()` → Internal method hook
3. `CameraManager.openCamera()` → Redirect to UVC device

### Challenge 2: Internal Camera Blocking

**Problem:** Need to make internal cameras invisible or unusable while UVC is connected.

**Solution Approaches:**

**Option A - Framework-Level Filtering (LSPosed):**
- Hook `CameraManager.getCameraIdList()` to exclude internal cameras
- Hook `openCamera()` to reject internal camera IDs
- Works for Camera2 API apps

**Option B - HAL-Level Interception (Zygisk Native):**
- Hook `CameraProviderManager::getCameraDeviceIds()` in cameraservice
- More comprehensive but requires AOSP knowledge
- Complex due to AIDL/HIDL interface

**Option C - Combined Approach (Recommended):**
- LSPosed for Java-level Camera2 API interception
- Zygisk for native CameraService hooks
- Provides defense-in-depth

### Challenge 3: UVC Camera Integration

**Problem:** UVC cameras on Android are treated as "external" cameras with different characteristics.

**Current Android UVC Support (Android 15):**
- External camera provider: `android.hardware.camera.provider-V1-external-service`
- Requires `external_camera_config.xml` configuration
- UVC cameras appear with `INFO_SUPPORTED_HARDWARE_LEVEL_EXTERNAL`
- Not all apps handle external cameras correctly

**Solution Architecture:**

```
┌──────────────────────────────────────────────────────────────┐
│                   Proposed Hook Architecture                  │
├──────────────────────────────────────────────────────────────┤
│                                                              │
│  ┌─────────────────────────────────────────────────────┐    │
│  │              LSPosed Module (Java)                   │    │
│  │  • Hook CameraManager.getCameraIdList()             │    │
│  │  • Hook CameraManager.openCamera()                  │    │
│  │  • Hook CameraManager.getCameraCharacteristics()    │    │
│  │  • Hook android.hardware.Camera.open() [Legacy]     │    │
│  │  • Filter camera list to UVC only                   │    │
│  │  • Remap camera IDs 0,1 → UVC device               │    │
│  └─────────────────────────────────────────────────────┘    │
│                                                              │
│  ┌─────────────────────────────────────────────────────┐    │
│  │              Zygisk Module (Native C++)              │    │
│  │  • Hook CameraService methods                       │    │
│  │  • Intercept CameraProviderManager calls            │    │
│  │  • Block internal camera HAL access                 │    │
│  │  • Redirect to external camera provider             │    │
│  │  • Native PLT hooking via ShadowHook/xHook          │    │
│  └─────────────────────────────────────────────────────┘    │
│                                                              │
│  ┌─────────────────────────────────────────────────────┐    │
│  │              Magisk Module Structure                 │    │
│  │  • Module ZIP with Zygisk .so (arm64)               │    │
│  │  • LSPosed module APK                               │    │
│  │  • Installation scripts                             │    │
│  │  • Post-fs-data.sh for early loading               │    │
│  └─────────────────────────────────────────────────────┘    │
│                                                              │
└──────────────────────────────────────────────────────────────┘
```

### Challenge 4: UVC Camera Detection & Mapping

**Problem:** Need to detect when UVC camera is connected and map it to camera IDs 0 and 1.

**Solution:**
- Monitor USB device attachments via `UsbManager.ACTION_USB_DEVICE_ATTACHED`
- Query V4L2 devices at `/dev/video*`
- Use UVCCamera library or libuvc for device enumeration
- Create virtual camera ID mapping

```java
// UVC Detection Service
public class UVCCameraMonitor {
    private UsbManager usbManager;
    private String uvcDevicePath;
    
    public boolean isUVCAvailable() {
        // Check for UVC devices
        for (UsbDevice device : usbManager.getDeviceList().values()) {
            if (device.getDeviceClass() == UsbConstants.USB_CLASS_VIDEO) {
                return true;
            }
        }
        return false;
    }
    
    public String getUVCCameraId() {
        // Return mapped camera ID for UVC device
        return "0"; // Mapped to first camera
    }
}
```

---

## Detailed Implementation Plan

### Part 1: LSPosed Module Development

**Module Structure:**
```
UVCCameraEnabler/
├── app/
│   └── src/main/
│       ├── java/com/uvc/camera/enabler/
│       │   ├── MainHook.java
│       │   ├── CameraManagerHook.java
│       │   ├── CameraDeviceHook.java
│       │   ├── LegacyCameraHook.java
│       │   └── UVCCameraMonitor.java
│       ├── assets/
│       │   └── module.prop
│       └── AndroidManifest.xml
├── build.gradle
└── proguard-rules.pro
```

**Critical Hook Implementations:**

```java
// MainHook.java - Entry point
public class MainHook implements XposedModule {
    @Override
    public void onPackageLoaded(Xposed.PackageLoadedParam param) {
        String packageName = param.getPackageName();
        
        // Hook Camera2 API
        if (shouldHookCamera(param.classLoader)) {
            hookCamera2API(param.classLoader);
            hookLegacyCameraAPI(param.classLoader);
        }
    }
    
    private void hookCamera2API(ClassLoader classLoader) {
        // Hook CameraManager.getCameraIdList()
        Xposed.hookMethod(
            findMethod("android.hardware.camera2.CameraManager", "getCameraIdList"),
            new MethodHook() {
                @Override
                protected void before(MethodHookParam param) {
                    if (UVCCameraMonitor.isUVCAvailable()) {
                        // Return only UVC-mapped IDs
                        param.setResult(new String[]{"0", "1"});
                    }
                }
            }
        );
        
        // Hook openCamera
        Xposed.hookMethod(
            findMethod("android.hardware.camera2.CameraManager", "openCamera",
                String.class, CameraDevice.StateCallback.class, Handler.class),
            new MethodHook() {
                @Override
                protected void before(MethodHookParam param) {
                    String cameraId = (String) param.args[0];
                    // Redirect to UVC camera
                    param.args[0] = UVCCameraMonitor.getUVCCameraId();
                }
            }
        );
    }
}
```

**Legacy Camera1 API Hooks:**

```java
// LegacyCameraHook.java
public class LegacyCameraHook {
    public static void hook(ClassLoader classLoader) {
        // Hook Camera.open(int cameraId)
        Xposed.hookMethod(
            findMethod("android.hardware.Camera", "open", int.class),
            new MethodHook() {
                @Override
                protected void before(MethodHookParam param) {
                    if (UVCCameraMonitor.isUVCAvailable()) {
                        // Redirect to UVC - this is tricky as Camera1 doesn't support external
                        // May need to throw exception or return null
                        param.setResult(null); // Or throw RuntimeException
                    }
                }
            }
        );
        
        // Hook Camera.getNumberOfCameras()
        Xposed.hookMethod(
            findMethod("android.hardware.Camera", "getNumberOfCameras"),
            new MethodHook() {
                @Override
                protected void before(MethodHookParam param) {
                    if (UVCCameraMonitor.isUVCAvailable()) {
                        param.setResult(2); // UVC cameras mapped as 0 and 1
                    }
                }
            }
        );
    }
}
```

### Part 2: Zygisk Native Module Development

**Module Structure:**
```
uvc_camera_native/
├── src/
│   ├── main.cpp
│   ├── camera_service_hook.cpp
│   ├── camera_service_hook.h
│   └── include/
│       └── zygisk.h
├── CMakeLists.txt
└── build.gradle.kts
```

**Native Hook Implementation:**

```cpp
// main.cpp - Zygisk module entry
#include "zygisk.h"
#include "camera_service_hook.h"

class UVCCameraModule : public zygisk::ModuleBase {
public:
    void onLoad(zygisk::Api *api, JNIEnv *env) override {
        this->api = api;
        this->env = env;
    }
    
    void preAppSpecialize(zygisk::AppSpecializeArgs *args) override {
        // Determine if we should hook this app
        const char *package = args->app_data_dir;
        if (shouldHookPackage(package)) {
            installHooks();
        }
    }
    
private:
    zygisk::Api *api;
    JNIEnv *env;
    
    void installHooks() {
        // Hook CameraService native methods
        hookCameraService();
    }
    
    bool shouldHookPackage(const char *package) {
        // Hook all camera-using apps
        return true;
    }
};

ZYGISK_EXPORT {
    zygisk::ModuleBase *create() {
        return new UVCCameraModule();
    }
}
```

```cpp
// camera_service_hook.cpp
#include <dlfcn.h>
#include "shadowhook.h"
#include "camera_service_hook.h"

// Original function pointers
static auto original_getCameraIds = nullptr;
static auto original_connectDevice = nullptr;

// Hooked functions
void* hooked_getCameraIds(void* thiz) {
    // Return only UVC camera IDs
    // This requires understanding CameraService internals
    return filterToUVCCameras(original_getCameraIds(thiz));
}

void* hooked_connectDevice(void* thiz, int cameraId, void* callback) {
    // Redirect to external camera provider
    return original_connectDevice(thiz, mapToUVCCameraId(cameraId), callback);
}

void hookCameraService() {
    // Find libcameraservice.so
    void* handle = dlopen("libcameraservice.so", RTLD_NOW);
    
    // Use ShadowHook for inline hooking
    shadowhook_init(SHADOWHOOK_MODE_UNIQUE, true);
    
    // Hook CameraService methods
    // Note: Actual symbol names depend on Android version
    void* target = dlsym(handle, "_ZN7android13CameraService13getCameraIdsEv");
    
    if (target) {
        original_getCameraIds = shadowhook_hook_sym_addr(
            target,
            (void*)hooked_getCameraIds,
            nullptr
        );
    }
}
```

### Part 3: Magisk Module Packaging

**Module Structure:**
```
uvccamera_enabler.zip/
├── META-INF/
│   └── com/
│       └── google/
│           └── android/
│               ├── update-binary
│               └── updater-script
├── module.prop
├── post-fs-data.sh
├── service.sh
├── system/
│   └── lib64/
│       └── libuvc_camera.so
├── zygisk/
│   └── arm64-v8a.so
└── customize.sh
```

**module.prop:**
```
id=uvccamera_enabler
name=UVC Camera Enabler
version=1.0.0
versionCode=100
author=YourName
description=Forces USB UVC external camera as the only usable system camera
```

**post-fs-data.sh:**
```bash
#!/system/bin/sh
# Early initialization
MODDIR=${0%/*}

# Wait for system boot
while [ "$(getprop sys.boot_completed)" != "1" ]; do
    sleep 1
done

# Start UVC camera monitor
# (Implementation depends on approach)
```

---

## Known Limitations & Edge Cases

### 1. Camera1 API Legacy Apps
- Apps using deprecated `android.hardware.Camera` API may not work correctly
- External cameras aren't properly supported in Camera1
- **Workaround:** Hook to return error or null for Camera1 calls

### 2. Hardware Level Characteristics
- UVC cameras report `INFO_SUPPORTED_HARDWARE_LEVEL_EXTERNAL`
- Some apps may reject external hardware level cameras
- **Workaround:** Hook `getCameraCharacteristics()` to spoof `FULL` or `LEVEL_3` hardware level

### 3. Camera Capabilities Mismatch
- UVC cameras may not support all features (HDR, RAW, etc.)
- Apps may crash if expected features are missing
- **Workaround:** Carefully craft fake characteristics matching UVC capabilities

### 4. Multiple UVC Cameras
- If multiple UVC cameras connected, need prioritization logic
- **Solution:** Implement configurable priority list

### 5. Hot-Plug Handling
- UVC camera disconnection during use needs graceful handling
- **Solution:** Monitor USB events and fallback mechanism

### 6. Secure Camera Apps
- Banking apps, face recognition apps may have additional checks
- May detect hooks and refuse to work
- **Workaround:** Module scope control in LSPosed

---

## Testing Requirements

### Test Scenarios

1. **Camera ID Enumeration**
   - Verify `getCameraIdList()` returns only UVC IDs
   - Verify `getNumberOfCameras()` returns correct count

2. **Camera Opening**
   - Test `openCamera("0")` opens UVC device
   - Test `openCamera("1")` opens UVC device (if dual camera)
   - Test internal camera IDs are rejected

3. **Characteristics**
   - Verify characteristics match UVC capabilities
   - Test resolution, FPS, format support

4. **App Compatibility**
   - Google Camera
   - Open Camera
   - WhatsApp
   - Instagram
   - Banking apps with camera
   - Face recognition apps

5. **Edge Cases**
   - UVC hot-plug during camera use
   - No UVC connected behavior
   - Multiple UVC cameras

---

## Risk Assessment

| Risk | Severity | Mitigation |
|------|----------|------------|
| System crash due to hook conflicts | High | Thorough testing, fallback mechanisms |
| Camera app crashes | Medium | Comprehensive characteristics spoofing |
| SELinux denials | Medium | Proper SE policy in module |
| Android 15 compatibility issues | Medium | Test on target ROM specifically |
| Detection by secure apps | Low | Scope control, hook hiding |

---

## Estimated Development Effort

| Component | Estimated Time | Complexity |
|-----------|---------------|------------|
| LSPosed Module | 2-3 weeks | High |
| Zygisk Native Module | 3-4 weeks | Very High |
| Magisk Module Packaging | 1 week | Medium |
| Testing & Debugging | 2-3 weeks | High |
| Documentation | 1 week | Low |
| **Total** | **9-12 weeks** | **Very High** |

---

## Prerequisites for Development

1. **Development Environment**
   - Android Studio 2024.2.2+
   - NDK r26+
   - Android 15 SDK

2. **Test Device**
   - Pixel 8a (akita) with EvolutionX 15
   - Magisk v27+ with Zygisk enabled
   - LSPosed v1.9+ installed

3. **UVC Camera Hardware**
   - USB UVC compatible webcam
   - USB OTG adapter for Pixel 8a

4. **Knowledge Requirements**
   - Deep Android framework knowledge
   - Camera2 API internals
   - Native development (C++)
   - Hook frameworks (LSPosed API, ShadowHook)
   - Magisk/Zygisk module development

---

## Conclusion

This project is technically feasible but represents a **high-complexity, high-risk** undertaking that requires:

1. **Expert-level knowledge** of Android camera subsystem
2. **Strong understanding** of Java/native hooking techniques
3. **Significant testing** across multiple apps
4. **Careful handling** of edge cases and error conditions

The proposed dual-layer approach (LSPosed + Zygisk) provides the most comprehensive solution, but also doubles the complexity. A simpler LSPosed-only approach may suffice for many use cases, though it won't be as comprehensive.

**Recommendation:** Start with an LSPosed-only implementation targeting Camera2 API, then add Zygisk native hooks if needed for deeper integration.
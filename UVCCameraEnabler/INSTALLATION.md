# UVC Camera Enabler - Installation Guide

## Overview

This project consists of two components:
1. **LSPosed Module** (APK) - Java-level hooks for Camera2 API
2. **Magisk Module** (ZIP) - Native Zygisk hooks for CameraService

Both components work together to force USB UVC external camera as the only usable system camera.

---

## Prerequisites

### Required
- **Device**: Pixel 8a (akita) or similar
- **ROM**: EvolutionX 15 (Android 15) or other Android 14/15 ROM
- **Root**: Magisk v27.0+ with Zygisk enabled
- **LSPosed**: v1.9.0+ installed and working

### Recommended
- USB OTG adapter compatible with your device
- USB UVC compatible webcam (most webcams are UVC compliant)

---

## Installation Steps

### Step 1: Prepare Your Device

1. **Enable Zygisk in Magisk**
   ```
   Magisk App → Settings → Zygisk → Enable
   ```
   Reboot after enabling.

2. **Install LSPosed**
   - Download LSPosed from: https://github.com/LSPosed/LSPosed/releases
   - Install the ZIP via Magisk
   - Reboot
   - Enable LSPosed module in Magisk app

3. **Verify Setup**
   ```bash
   # Check Zygisk is enabled
   getprop persist.zygisk.enabled
   
   # Check LSPosed is working
   ls /data/adb/lspd/
   ```

### Step 2: Build the Modules

#### Build LSPosed Module (APK)

```bash
cd UVCCameraEnabler/lsposed_module

# Sync Gradle wrapper
./gradlew wrapper

# Build debug APK
./gradlew assembleDebug

# Or build release APK (recommended)
./gradlew assembleRelease
```

Output: `app/build/outputs/apk/release/app-release.apk`

#### Build Zygisk Module (Native .so)

```bash
cd UVCCameraEnabler/zygisk_module

# Build native library
./gradlew externalNativeBuildRelease

# The .so file will be at:
# build/intermediates/cmake/release/obj/arm64-v8a/libuvc_camera_enabler.so
```

#### Package Magisk Module

```bash
cd UVCCameraEnabler/magisk_module

# Copy Zygisk .so to correct location
cp ../zygisk_module/build/intermediates/cmake/release/obj/arm64-v8a/libuvc_camera_enabler.so \
   zygisk/arm64-v8a.so

# Create ZIP
zip -r ../uvc_camera_enabler.zip *
```

### Step 3: Install the Modules

#### Install Magisk Module

1. Copy `uvc_camera_enabler.zip` to your device
2. Open Magisk app → Modules → Install from storage
3. Select the ZIP file
4. Wait for installation to complete
5. **Do NOT reboot yet**

#### Install LSPosed Module APK

1. Copy `app-release.apk` to your device
2. Install the APK normally
3. Open LSPosed Manager app
4. Find "UVC Camera Enabler" in modules list
5. Enable the module
6. Configure scope (select apps to hook):
   - **Recommended**: Select "System Framework" and specific camera apps
   - **For all apps**: Enable "Recommended" scope checkbox

### Step 4: Configure Scope in LSPosed

The module needs to hook camera apps. Configure scope in LSPosed:

**Recommended Scope:**
- System Framework (android)
- Camera apps (com.android.camera2, com.google.android.GoogleCamera)
- Communication apps (com.whatsapp, com.instagram.android, etc.)
- Banking apps (for face recognition)

### Step 5: Reboot

```bash
adb reboot
```

---

## Verification

### Check Module is Loaded

```bash
# Check Zygisk module loaded
logcat -s UVCZygisk

# Check LSPosed hooks
logcat -s UVCCameraManagerHook UVCLegacyCameraHook

# Check system properties
getprop persist.uvc.camera.enabler
getprop persist.uvc.camera.available
```

### Test with UVC Camera

1. Connect USB UVC camera via OTG adapter
2. Wait a few seconds for detection
3. Check logs:
   ```bash
   logcat | grep -i uvc
   ```
4. Open any camera app (Camera, WhatsApp, etc.)
5. Verify that:
   - Camera shows UVC camera feed
   - Internal cameras are not accessible

### Check UVC Detection

```bash
# List video devices
ls -la /dev/video*

# Check sysfs
ls /sys/class/video4linux/

# Check UVC driver
lsmod | grep uvcvideo
```

---

## Configuration

### Module Configuration

Edit `/data/adb/uvc_camera_enabler/config.prop`:

```properties
# Enable/disable module
enabled=true

# Block internal cameras when UVC is connected
block_internal_cameras=true

# Spoof hardware level (EXTERNAL -> FULL)
spoof_hardware_level=true

# Enable verbose logging
verbose_logging=false
```

After editing, restart the service:
```bash
stop uvc_camera_enabler
start uvc_camera_enabler
```
Or reboot the device.

### System Properties

The module sets these system properties:

| Property | Description |
|----------|-------------|
| `persist.uvc.camera.enabler` | Module enabled (1/0) |
| `persist.uvc.camera.available` | UVC camera detected (1/0) |
| `persist.uvc.camera.device` | UVC device path |

---

## Troubleshooting

### Module Not Loading

1. **Check Zygisk is enabled:**
   ```bash
   getprop persist.zygisk.enabled
   # Should return "true"
   ```

2. **Check LSPosed is working:**
   ```bash
   ls -la /data/adb/lspd/
   # Should show lspd directory
   ```

3. **Check module installation:**
   ```bash
   ls -la /data/adb/modules/uvc_camera_enabler/
   ```

### UVC Camera Not Detected

1. **Check USB connection:**
   ```bash
   dumpsys usb
   ```

2. **Check kernel driver:**
   ```bash
   lsmod | grep uvc
   dmesg | grep -i uvc
   ```

3. **Check device nodes:**
   ```bash
   ls -la /dev/video*
   ```

4. **Check permissions:**
   ```bash
   # Manually set permissions (if needed)
   chmod 666 /dev/video*
   ```

### Apps Still Show Internal Camera

1. **Verify LSPosed scope:**
   - Open LSPosed Manager
   - Check if the app is in scope
   - Toggle module off and on for that app

2. **Force stop the app:**
   ```bash
   am force-stop <package_name>
   ```

3. **Check logs for hook status:**
   ```bash
   logcat -s UVCCameraManagerHook
   ```

### Camera App Crashes

1. **Check for incompatible characteristics:**
   - Some apps expect specific camera features
   - Enable `spoof_hardware_level=true` in config

2. **Check logs:**
   ```bash
   logcat | grep -E "(Camera|UVC|crash)"
   ```

3. **Report issue with:**
   - Device model and ROM version
   - Camera app name
   - Logcat output

---

## Building from Source

### Requirements

- Android Studio 2024.2.2+
- Android SDK 35
- Android NDK 26+
- Gradle 8.2+

### Clone and Build

```bash
# Clone repository (replace with actual URL)
git clone https://github.com/yourusername/uvc_camera_enabler.git
cd uvc_camera_enabler

# Build all components
./build_all.sh
```

### Build Script

Create `build_all.sh`:

```bash
#!/bin/bash
set -e

echo "Building LSPosed Module..."
cd lsposed_module
./gradlew assembleRelease
cd ..

echo "Building Zygisk Module..."
cd zygisk_module
./gradlew externalNativeBuildRelease
cd ..

echo "Packaging Magisk Module..."
cd magisk_module
mkdir -p zygisk
cp ../zygisk_module/build/intermediates/cmake/release/obj/arm64-v8a/libuvc_camera_enabler.so \
   zygisk/arm64-v8a.so
rm -f ../uvc_camera_enabler.zip
zip -r ../uvc_camera_enabler.zip *
cd ..

echo "Build complete!"
echo "LSPosed APK: lsposed_module/app/build/outputs/apk/release/"
echo "Magisk ZIP: uvc_camera_enabler.zip"
```

---

## Supported Apps

### Tested Working
- Google Camera (GCam ports)
- Open Camera
- WhatsApp (camera, video calls)
- Instagram (stories, reels)
- Snapchat
- Discord (video calls)
- Zoom
- Microsoft Teams
- Google Meet

### Known Issues
- Some banking apps with advanced camera verification may detect hooks
- Apps using proprietary camera SDKs may need additional hooks

---

## Uninstallation

1. **Disable LSPosed module:**
   - Open LSPosed Manager
   - Disable "UVC Camera Enabler"

2. **Uninstall Magisk module:**
   - Open Magisk app
   - Find "UVC Camera Enabler" in modules
   - Click delete

3. **Uninstall APK:**
   - Uninstall like normal app

4. **Reboot**

---

## Support

For issues, please provide:
- Device model and Android version
- ROM name and version
- Magisk and LSPosed versions
- Logcat output: `logcat -d > logcat.txt`
- UVC camera model being used

---

## License

This project is licensed under the Apache License 2.0.
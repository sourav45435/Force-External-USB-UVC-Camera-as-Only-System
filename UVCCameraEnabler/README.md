# UVC Camera Enabler

Force USB UVC external camera as the **only usable system camera** on Android.

## Overview

This project provides a complete solution for making USB UVC (USB Video Class) external webcams the primary camera source on Android devices. It redirects all camera requests to the external UVC camera while hiding internal cameras.

### Target Platform
- **Device**: Pixel 8a (akita) and similar
- **ROM**: EvolutionX 15 (Android 15) or Android 14+
- **Root**: Magisk + Zygisk + LSPosed

## Features

- ✅ Redirects all Camera2 API camera requests to UVC
- ✅ Hooks legacy Camera1 API for older apps
- ✅ Native Zygisk hooks for CameraService
- ✅ Spoofs camera hardware level (EXTERNAL → FULL)
- ✅ Hot-plug detection for UVC cameras
- ✅ Configurable scope via LSPosed
- ✅ Blocks internal cameras when UVC connected

## Architecture

```
┌─────────────────────────────────────────────────────────────┐
│                    Application Layer                         │
└─────────────────────────┬───────────────────────────────────┘
                          │
┌─────────────────────────▼───────────────────────────────────┐
│              LSPosed Module (Java Hooks)                     │
│  • CameraManager.getCameraIdList() → UVC IDs only           │
│  • CameraManager.openCamera() → Redirect to UVC             │
│  • Camera.open() → Redirect to UVC                          │
│  • getCameraCharacteristics() → Spoof hardware level        │
└─────────────────────────┬───────────────────────────────────┘
                          │
┌─────────────────────────▼───────────────────────────────────┐
│              Zygisk Module (Native Hooks)                    │
│  • CameraService native methods                             │
│  • PLT hooks for camera providers                           │
│  • System-level camera interception                         │
└─────────────────────────────────────────────────────────────┘
```

## Components

### 1. LSPosed Module (`lsposed_module/`)
- Java-based Xposed module
- Hooks Camera2 API and Camera1 API
- Handles UVC camera detection
- Provides settings UI

### 2. Zygisk Module (`zygisk_module/`)
- Native C++ module
- Hooks CameraService at native level
- Provides deeper interception than Java hooks alone

### 3. Magisk Module (`magisk_module/`)
- Installation package
- Contains both LSPosed APK and Zygisk .so
- Scripts for startup and UVC detection

## Quick Start

### Prerequisites
1. Magisk v27.0+ with Zygisk enabled
2. LSPosed v1.9.0+
3. USB OTG adapter
4. UVC-compatible webcam

### Installation

```bash
# Build everything
./build_all.sh

# Install Magisk module (copy ZIP to device, install via Magisk)
adb push uvc_camera_enabler.zip /sdcard/
# Then install via Magisk app

# Reboot
adb reboot

# After reboot, enable LSPosed module and select scope apps
```

See [INSTALLATION.md](INSTALLATION.md) for detailed instructions.

## Project Structure

```
UVCCameraEnabler/
├── lsposed_module/           # LSPosed Java module
│   ├── app/
│   │   └── src/main/
│   │       ├── java/com/uvc/camera/enabler/
│   │       │   ├── MainHook.java
│   │       │   ├── CameraManagerHook.java
│   │       │   ├── LegacyCameraHook.java
│   │       │   ├── IntentCameraHook.java
│   │       │   ├── UVCCameraMonitor.java
│   │       │   └── SettingsActivity.java
│   │       ├── assets/
│   │       ├── res/
│   │       └── AndroidManifest.xml
│   └── build.gradle.kts
│
├── zygisk_module/            # Zygisk native module
│   └── src/main/cpp/
│       ├── main.cpp
│       ├── camera_hooks.cpp
│       ├── camera_hooks.h
│       ├── CMakeLists.txt
│       └── include/zygisk.h
│
├── magisk_module/            # Magisk packaging
│   ├── module.prop
│   ├── post-fs-data.sh
│   ├── service.sh
│   ├── customize.sh
│   └── zygisk/              # .so files go here
│
├── build_all.sh             # Build script
├── INSTALLATION.md          # Detailed installation guide
└── README.md                # This file
```

## How It Works

### Camera ID Filtering
When apps request available cameras via `CameraManager.getCameraIdList()`, the module:
1. Detects if UVC camera is connected
2. Returns only mapped UVC camera IDs (0, 1)
3. Hides internal camera IDs

### Camera Opening Redirection
When apps open a camera via `openCamera()`:
1. Original camera ID is intercepted
2. Request is redirected to UVC camera ID
3. App receives UVC camera feed

### Hardware Level Spoofing
UVC cameras report `INFO_SUPPORTED_HARDWARE_LEVEL_EXTERNAL`, which some apps reject. The module spoofs this to `FULL` or `LEVEL_3` for better compatibility.

## Configuration

Edit `/data/adb/uvc_camera_enabler/config.prop`:

| Setting | Default | Description |
|---------|---------|-------------|
| `enabled` | true | Enable/disable module |
| `block_internal_cameras` | true | Hide internal cameras |
| `spoof_hardware_level` | true | Spoof EXTERNAL to FULL |
| `verbose_logging` | false | Enable detailed logs |

## Troubleshooting

### Logs
```bash
# LSPosed hooks
logcat -s UVCCameraManagerHook UVCLegacyCameraHook

# Zygisk module
logcat -s UVCZygisk UVCCameraHooks

# System properties
getprop persist.uvc.camera
```

### Common Issues
- **Camera not detected**: Check USB connection, try different OTG adapter
- **Apps still show internal camera**: Check LSPosed scope, force stop app
- **App crashes**: Enable hardware level spoofing, check logs

## Development

### Build Requirements
- Android Studio 2024.2.2+
- Android SDK 35
- Android NDK 26+
- Gradle 8.2+

### Building
```bash
./build_all.sh
```

### Debugging
Enable verbose logging in config, then:
```bash
logcat | grep -E "(UVC|Camera)" > debug.log
```

## Known Limitations

1. **Camera1 API apps**: Some legacy apps may not fully support external cameras
2. **Secure apps**: Banking apps with advanced detection may identify hooks
3. **Multiple UVC cameras**: Currently uses first detected camera
4. **Performance**: High-resolution streaming may have latency on some devices

## Compatibility

### Tested Apps
- Google Camera (GCam)
- Open Camera
- WhatsApp
- Instagram
- Snapchat
- Discord
- Zoom
- Microsoft Teams
- Google Meet

### Tested Devices
- Pixel 8a (akita) - EvolutionX 15

## Contributing

1. Fork the repository
2. Create a feature branch
3. Make your changes
4. Submit a pull request

## License

Apache License 2.0

## Credits

- [LSPosed](https://github.com/LSPosed/LSPosed) - Modern Xposed Framework
- [Magisk](https://github.com/topjohnwu/Magisk) - Root Solution
- [UVCCamera](https://github.com/saki4510t/UVCCamera) - UVC Library Reference

## Disclaimer

This module modifies system-level camera behavior. Use at your own risk. The developers are not responsible for any damage to your device or data loss. Always backup before installing system modifications.
#!/bin/bash
# Build script for UVC Camera Enabler
# Builds both LSPosed module APK and Magisk module ZIP

set -e

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$SCRIPT_DIR"

echo "=========================================="
echo "UVC Camera Enabler Build Script"
echo "=========================================="

# Colors for output
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
NC='\033[0m' # No Color

# Build LSPosed Module
echo ""
echo -e "${YELLOW}Building LSPosed Module (APK)...${NC}"
cd lsposed_module

if [ -f "gradlew" ]; then
    chmod +x gradlew
    ./gradlew clean assembleRelease
else
    echo "Gradle wrapper not found, using system gradle..."
    gradle clean assembleRelease
fi

LSPSED_APK="app/build/outputs/apk/release/app-release.apk"
if [ -f "$LSPSED_APK" ]; then
    echo -e "${GREEN}LSPosed APK built successfully!${NC}"
    echo "Output: $LSPSED_APK"
else
    echo -e "${RED}Failed to build LSPosed APK${NC}"
    exit 1
fi

cd "$SCRIPT_DIR"

# Build Zygisk Native Module
echo ""
echo -e "${YELLOW}Building Zygisk Native Module...${NC}"
cd zygisk_module

if [ -f "gradlew" ]; then
    chmod +x gradlew
    ./gradlew externalNativeBuildRelease
else
    gradle externalNativeBuildRelease
fi

ZYGISK_SO="build/intermediates/cmake/release/obj/arm64-v8a/libuvc_camera_enabler.so"
if [ -f "$ZYGISK_SO" ]; then
    echo -e "${GREEN}Zygisk .so built successfully!${NC}"
    echo "Output: $ZYGISK_SO"
else
    echo -e "${RED}Failed to build Zygisk native library${NC}"
    exit 1
fi

cd "$SCRIPT_DIR"

# Package Magisk Module
echo ""
echo -e "${YELLOW}Packaging Magisk Module...${NC}"
cd magisk_module

# Create zygisk directory and copy .so
mkdir -p zygisk
cp "../zygisk_module/$ZYGISK_SO" "zygisk/arm64-v8a.so"

# Copy LSPosed APK to magisk module for bundled installation
mkdir -p system/priv-app/UVCEnabler
cp "../lsposed_module/$LSPSED_APK" "system/priv-app/UVCEnabler/UVCEnabler.apk"

# Remove old ZIP if exists
rm -f "../uvc_camera_enabler.zip"

# Create new ZIP
zip -r "../uvc_camera_enabler.zip" * -x "*.DS_Store" -x "__MACOSX/*"

cd "$SCRIPT_DIR"

if [ -f "uvc_camera_enabler.zip" ]; then
    echo -e "${GREEN}Magisk Module ZIP created successfully!${NC}"
    echo "Output: uvc_camera_enabler.zip"
else
    echo -e "${RED}Failed to create Magisk Module ZIP${NC}"
    exit 1
fi

# Summary
echo ""
echo "=========================================="
echo -e "${GREEN}Build Complete!${NC}"
echo "=========================================="
echo ""
echo "Generated files:"
echo "  1. LSPosed APK: lsposed_module/app/build/outputs/apk/release/app-release.apk"
echo "  2. Magisk ZIP: uvc_camera_enabler.zip"
echo ""
echo "Installation:"
echo "  1. Install uvc_camera_enabler.zip via Magisk"
echo "  2. Reboot device"
echo "  3. Enable module in LSPosed Manager"
echo "  4. Select apps to apply hooks"
echo "  5. Connect UVC camera and test"
echo ""
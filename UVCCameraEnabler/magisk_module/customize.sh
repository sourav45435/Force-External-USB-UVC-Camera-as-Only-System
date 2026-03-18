#!/system/bin/sh
# UVC Camera Enabler - Customization Script
# Runs during module installation

MODDIR="${0%/*}"
PERSISTENT_DIR="/data/adb/uvc_camera_enabler"

echo "=========================================="
echo "UVC Camera Enabler Installation"
echo "=========================================="

# Check device architecture
ARCH=$(getprop ro.product.cpu.abi)
echo "Device architecture: $ARCH"

if [ "$ARCH" != "arm64-v8a" ]; then
    echo "WARNING: This module is optimized for arm64-v8a"
    echo "Your device is $ARCH - some features may not work"
fi

# Create persistent data directory
mkdir -p "$PERSISTENT_DIR"

# Copy configuration files
if [ -f "$MODDIR/config.prop" ]; then
    cp "$MODDIR/config.prop" "$PERSISTENT_DIR/"
fi

# Set proper permissions
chmod 755 "$MODDIR/post-fs-data.sh"
chmod 755 "$MODDIR/service.sh"
chmod 644 "$MODDIR/module.prop"

# Check for Zygisk support
if [ ! -d "/data/adb/zygisk" ]; then
    echo "WARNING: Zygisk not detected. Native hooks will not work."
    echo "For full functionality, please enable Zygisk in Magisk settings."
fi

# Check for LSPosed
if [ ! -d "/data/adb/lspd" ]; then
    echo "WARNING: LSPosed not detected."
    echo "For Camera2 API hooks, please install LSPosed."
fi

# Check for UVC kernel support
if [ -f "/proc/config.gz" ]; then
    if zcat /proc/config.gz | grep -q "CONFIG_USB_VIDEO_CLASS=y"; then
        echo "UVC kernel support: Yes"
    else
        echo "WARNING: UVC kernel support may not be enabled"
    fi
fi

echo ""
echo "Installation Notes:"
echo "1. This module works best with both Zygisk and LSPosed enabled"
echo "2. Connect your UVC camera via USB OTG adapter"
echo "3. Reboot after installation"
echo "4. Enable the LSPosed module for target apps"
echo ""
echo "Please reboot to activate the module."
echo "=========================================="
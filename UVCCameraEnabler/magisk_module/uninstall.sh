#!/system/bin/sh
# UVC Camera Enabler - Uninstall Script
# Runs when the module is uninstalled

PERSISTENT_DIR="/data/adb/uvc_camera_enabler"

echo "UVC Camera Enabler uninstalling..."

# Remove persistent data
if [ -d "$PERSISTENT_DIR" ]; then
    rm -rf "$PERSISTENT_DIR"
fi

# Reset system properties
setprop persist.uvc.camera.enabler 0
setprop persist.uvc.camera.available 0
setprop persist.uvc.camera.device ""

echo "UVC Camera Enabler uninstalled successfully"
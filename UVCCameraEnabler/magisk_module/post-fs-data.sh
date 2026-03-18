#!/system/bin/sh
# UVC Camera Enabler - Post FS Data Script
# This runs early in the boot process after filesystem is mounted

MODDIR="${0%/*}"
LOGFILE="/cache/uvc_camera_enabler.log"

# Logging function
log() {
    echo "$(date '+%Y-%m-%d %H:%M:%S') $1" >> "$LOGFILE"
}

log "UVC Camera Enabler starting..."

# Check for UVC camera devices
check_uvc_devices() {
    for i in 0 1 2 3 4 5 6 7 8 9; do
        if [ -e "/dev/video$i" ]; then
            log "Found video device: /dev/video$i"
        fi
    done
    
    if [ -d "/sys/class/video4linux" ]; then
        log "V4L2 devices found in sysfs"
        ls /sys/class/video4linux/ >> "$LOGFILE"
    fi
}

# Set permissions for video devices
set_video_permissions() {
    for i in 0 1 2 3 4 5 6 7 8 9; do
        if [ -e "/dev/video$i" ]; then
            chmod 666 "/dev/video$i" 2>/dev/null
            log "Set permissions for /dev/video$i"
        fi
    done
}

# Check if UVC driver is loaded
check_uvc_driver() {
    if lsmod | grep -q uvcvideo; then
        log "UVC driver is loaded"
    else
        log "UVC driver not loaded, attempting to load..."
        modprobe uvcvideo 2>/dev/null || insmod /system/lib/modules/uvcvideo.ko 2>/dev/null
    fi
}

# Main execution
check_uvc_driver
check_uvc_devices
set_video_permissions

# Set system property for module status
setprop persist.uvc.camera.enabler 1
setprop persist.uvc.camera.available 0

log "UVC Camera Enabler initialization complete"
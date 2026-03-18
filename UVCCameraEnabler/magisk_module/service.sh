#!/system/bin/sh
# UVC Camera Enabler - Service Script
# This runs later in the boot process when system services start

MODDIR="${0%/*}"
LOGFILE="/cache/uvc_camera_enabler.log"

# Logging function
log() {
    echo "$(date '+%Y-%m-%d %H:%M:%S') $1" >> "$LOGFILE"
}

log "UVC Camera Enabler service starting..."

# Wait for system boot to complete
wait_for_boot() {
    while [ "$(getprop sys.boot_completed)" != "1" ]; do
        sleep 1
    done
    log "Boot completed"
}

# Monitor USB devices for UVC cameras
monitor_uvc() {
    log "Starting UVC camera monitor..."
    
    while true; do
        # Check for UVC video devices
        uvc_found=0
        
        for i in 0 1 2 3 4 5; do
            if [ -e "/dev/video$i" ]; then
                # Check if this is a UVC device via sysfs
                if [ -f "/sys/class/video4linux/video$i/name" ]; then
                    name=$(cat "/sys/class/video4linux/video$i/name" 2>/dev/null)
                    log "Video device $i: $name"
                    
                    # UVC devices often have specific names or we can check the driver
                    if [ -f "/sys/class/video4linux/video$i/device/driver" ]; then
                        driver=$(readlink "/sys/class/video4linux/video$i/device/driver" 2>/dev/null)
                        if echo "$driver" | grep -q "uvcvideo"; then
                            log "UVC device found at /dev/video$i"
                            uvc_found=1
                            setprop persist.uvc.camera.available 1
                            setprop persist.uvc.camera.device "/dev/video$i"
                        fi
                    fi
                fi
            fi
        done
        
        if [ "$uvc_found" -eq 0 ]; then
            setprop persist.uvc.camera.available 0
            setprop persist.uvc.camera.device ""
        fi
        
        sleep 5
    done
}

# Notify LSPosed module about UVC status
notify_lsposed() {
    # This would communicate with the LSPosed module if needed
    log "LSPosed notification not implemented yet"
}

# Main execution
wait_for_boot

# Start UVC monitor in background
monitor_uvc &

log "UVC Camera Enabler service started"
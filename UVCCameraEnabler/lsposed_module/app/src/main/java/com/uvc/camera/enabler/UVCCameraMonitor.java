package com.uvc.camera.enabler;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.hardware.usb.UsbConstants;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbManager;
import android.os.Build;
import android.util.Log;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Monitors and manages UVC (USB Video Class) camera detection and mapping.
 * Handles hot-plug detection and camera ID mapping.
 */
public class UVCCameraMonitor {

    private static final String TAG = "UVCCameraMonitor";

    // USB device class for video devices
    private static final int USB_CLASS_VIDEO = 0x0E;

    // V4L2 device paths
    private static final String VIDEO_DEVICE_PATH = "/dev/video";
    private static final String SYSFS_VIDEO_PATH = "/sys/class/video4linux";

    // Context for USB monitoring
    private final Context context;
    private final UsbManager usbManager;

    // Detected UVC cameras
    private final List<UvcCameraInfo> detectedCameras = new ArrayList<>();

    // Camera ID mapping (requested ID -> UVC device)
    private final Map<String, String> cameraIdMapping = new HashMap<>();

    // Broadcast receiver for USB events
    private BroadcastReceiver usbReceiver;

    // Current state
    private boolean uvcConnected = false;

    /**
     * Camera information holder
     */
    public static class UvcCameraInfo {
        public String deviceId;
        public String videoDevice;
        public String v4l2Device;
        public int vendorId;
        public int productId;
        public String productName;
        public boolean isFrontFacing;
        public int orientation;

        public UvcCameraInfo(String deviceId, String videoDevice) {
            this.deviceId = deviceId;
            this.videoDevice = videoDevice;
            this.orientation = 90; // Default
        }
    }

    /**
     * Constructor
     */
    public UVCCameraMonitor(Context context) {
        this.context = context;
        this.usbManager = (UsbManager) context.getSystemService(Context.USB_SERVICE);

        // Register for USB events
        registerUsbReceiver();

        // Initial scan for UVC cameras
        scanForUVCCameras();

        Log.d(TAG, "UVCCameraMonitor initialized. UVC connected: " + uvcConnected);
    }

    /**
     * Register broadcast receiver for USB device events
     */
    private void registerUsbReceiver() {
        usbReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                String action = intent.getAction();

                if (UsbManager.ACTION_USB_DEVICE_ATTACHED.equals(action)) {
                    UsbDevice device = intent.getParcelableExtra(UsbManager.EXTRA_DEVICE);
                    if (device != null && isUVCDevice(device)) {
                        Log.d(TAG, "UVC device attached: " + device.getDeviceName());
                        onUVCDeviceAttached(device);
                    }
                } else if (UsbManager.ACTION_USB_DEVICE_DETACHED.equals(action)) {
                    UsbDevice device = intent.getParcelableExtra(UsbManager.EXTRA_DEVICE);
                    if (device != null && isUVCDevice(device)) {
                        Log.d(TAG, "UVC device detached: " + device.getDeviceName());
                        onUVCDeviceDetached(device);
                    }
                }
            }
        };

        IntentFilter filter = new IntentFilter();
        filter.addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED);
        filter.addAction(UsbManager.ACTION_USB_DEVICE_DETACHED);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(usbReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            context.registerReceiver(usbReceiver, filter);
        }
    }

    /**
     * Check if a USB device is a UVC (USB Video Class) device
     */
    private boolean isUVCDevice(UsbDevice device) {
        // Check device class
        if (device.getDeviceClass() == USB_CLASS_VIDEO) {
            return true;
        }

        // Check interface classes
        for (int i = 0; i < device.getInterfaceCount(); i++) {
            if (device.getInterface(i).getInterfaceClass() == USB_CLASS_VIDEO) {
                return true;
            }
        }

        return false;
    }

    /**
     * Handle UVC device attachment
     */
    private void onUVCDeviceAttached(UsbDevice device) {
        scanForUVCCameras();
        updateCameraIdMapping();
    }

    /**
     * Handle UVC device detachment
     */
    private void onUVCDeviceDetached(UsbDevice device) {
        scanForUVCCameras();
        updateCameraIdMapping();
    }

    /**
     * Scan for connected UVC cameras
     */
    public synchronized void scanForUVCCameras() {
        detectedCameras.clear();

        // Method 1: Scan USB devices via UsbManager
        if (usbManager != null) {
            HashMap<String, UsbDevice> deviceList = usbManager.getDeviceList();
            for (Map.Entry<String, UsbDevice> entry : deviceList.entrySet()) {
                UsbDevice device = entry.getValue();
                if (isUVCDevice(device)) {
                    UvcCameraInfo info = new UvcCameraInfo(
                        entry.getKey(),
                        findVideoDeviceForUsbDevice(device)
                    );
                    info.vendorId = device.getVendorId();
                    info.productId = device.getProductId();
                    info.productName = device.getProductName();

                    detectedCameras.add(info);
                    Log.d(TAG, "Found UVC camera: " + info.productName + " at " + info.videoDevice);
                }
            }
        }

        // Method 2: Scan V4L2 devices (requires root)
        scanV4L2Devices();

        // Update connection state
        uvcConnected = !detectedCameras.isEmpty();

        Log.d(TAG, "Scan complete. Found " + detectedCameras.size() + " UVC cameras");
    }

    /**
     * Scan V4L2 video devices
     */
    private void scanV4L2Devices() {
        File videoDir = new File(SYSFS_VIDEO_PATH);
        if (!videoDir.exists() || !videoDir.isDirectory()) {
            Log.d(TAG, "V4L2 sysfs path not available");
            return;
        }

        File[] videoDevices = videoDir.listFiles();
        if (videoDevices == null) {
            return;
        }

        for (File deviceDir : videoDevices) {
            String deviceName = deviceDir.getName();
            if (deviceName.startsWith("video")) {
                try {
                    // Read device info from sysfs
                    String index = deviceName.substring(5);
                    String devPath = VIDEO_DEVICE_PATH + index;

                    // Check if this is already in our list
                    boolean found = false;
                    for (UvcCameraInfo info : detectedCameras) {
                        if (devPath.equals(info.videoDevice)) {
                            found = true;
                            break;
                        }
                    }

                    if (!found) {
                        // Try to determine if this is a UVC device
                        // This is a simplified check - real implementation would parse more info
                        UvcCameraInfo info = new UvcCameraInfo("v4l2-" + index, devPath);
                        detectedCameras.add(info);
                        Log.d(TAG, "Found V4L2 device: " + devPath);
                    }
                } catch (Exception e) {
                    Log.e(TAG, "Error reading V4L2 device info: " + e.getMessage());
                }
            }
        }
    }

    /**
     * Find the V4L2 video device path for a USB device
     */
    private String findVideoDeviceForUsbDevice(UsbDevice device) {
        // This requires root access to map USB device to V4L2 device
        // Simplified implementation - returns placeholder
        // Real implementation would read from sysfs

        String deviceName = device.getDeviceName();

        // Try to find matching video device
        for (int i = 0; i < 10; i++) {
            String videoPath = VIDEO_DEVICE_PATH + i;
            File videoFile = new File(videoPath);
            if (videoFile.exists()) {
                // Check if this video device corresponds to our USB device
                // This is simplified - real implementation needs sysfs parsing
                return videoPath;
            }
        }

        return deviceName;
    }

    /**
     * Update camera ID mapping
     */
    private void updateCameraIdMapping() {
        cameraIdMapping.clear();

        // Map internal camera IDs to UVC cameras
        // Camera 0 (back) -> First UVC camera
        // Camera 1 (front) -> Second UVC camera (if available)

        if (detectedCameras.size() > 0) {
            cameraIdMapping.put("0", detectedCameras.get(0).videoDevice);
            cameraIdMapping.put("0", "0"); // Use system camera ID for external

            Log.d(TAG, "Mapped camera 0 to UVC device: " + detectedCameras.get(0).videoDevice);
        }

        if (detectedCameras.size() > 1) {
            cameraIdMapping.put("1", detectedCameras.get(1).videoDevice);
            cameraIdMapping.put("1", "1"); // Use system camera ID for external

            Log.d(TAG, "Mapped camera 1 to UVC device: " + detectedCameras.get(1).videoDevice);
        }
    }

    /**
     * Check if UVC camera is available
     */
    public boolean isUVCAvailable() {
        return uvcConnected && !detectedCameras.isEmpty();
    }

    /**
     * Get available camera IDs (UVC only when connected)
     */
    public String[] getAvailableCameraIds() {
        if (!isUVCAvailable()) {
            // Return default IDs when no UVC connected
            // This allows normal operation when UVC is not present
            return null; // null means use original behavior
        }

        // Return mapped camera IDs
        int count = Math.min(detectedCameras.size(), 2);
        String[] ids = new String[count];
        for (int i = 0; i < count; i++) {
            ids[i] = String.valueOf(i);
        }
        return ids;
    }

    /**
     * Get the mapped camera ID for a requested camera ID
     */
    public String getMappedCameraId(String requestedId) {
        if (!isUVCAvailable()) {
            return requestedId;
        }

        // Map to UVC camera
        // All requests go to first UVC camera
        if (detectedCameras.size() > 0) {
            // Return the external camera's system ID
            // Android assigns camera IDs, external cameras get higher IDs
            // We need to find the actual external camera ID

            // For simplicity, return "0" which we've mapped to UVC
            return "0";
        }

        return requestedId;
    }

    /**
     * Get detected camera count
     */
    public int getCameraCount() {
        return detectedCameras.size();
    }

    /**
     * Get detected cameras list
     */
    public List<UvcCameraInfo> getDetectedCameras() {
        return new ArrayList<>(detectedCameras);
    }

    /**
     * Cleanup - unregister receiver
     */
    public void cleanup() {
        if (usbReceiver != null) {
            try {
                context.unregisterReceiver(usbReceiver);
            } catch (Exception e) {
                Log.e(TAG, "Error unregistering USB receiver: " + e.getMessage());
            }
        }
    }

    /**
     * Check if we have permission to access the UVC device
     */
    public boolean hasUsbPermission(UsbDevice device) {
        if (usbManager == null) {
            return false;
        }
        return usbManager.hasPermission(device);
    }

    /**
     * Request permission to access a USB device
     */
    public void requestUsbPermission(UsbDevice device) {
        if (usbManager != null && !usbManager.hasPermission(device)) {
            // This would typically be done from an Activity with a PendingIntent
            Log.d(TAG, "Permission needed for device: " + device.getDeviceName());
        }
    }
}
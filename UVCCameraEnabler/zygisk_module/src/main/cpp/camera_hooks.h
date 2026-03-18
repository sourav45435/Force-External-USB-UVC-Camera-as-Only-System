/**
 * Camera Service Native Hooks Header
 * 
 * Provides function declarations for hooking CameraService and related
 * native camera functions.
 */

#ifndef CAMERA_HOOKS_H
#define CAMERA_HOOKS_H

#include "include/zygisk.h"
#include <jni.h>
#include <stdbool.h>

#ifdef __cplusplus
extern "C" {
#endif

/**
 * Install hooks for CameraService
 * @param api Zygisk API pointer
 * @return true if hooks installed successfully
 */
bool installCameraServiceHooks(zygisk::Api* api);

/**
 * Hook function for getCameraIdList
 */
void* hook_getCameraIdList(void* thiz);

/**
 * Hook function for connectDevice
 */
void* hook_connectDevice(void* thiz, int cameraId, void* clientPid, void* clientUid, void* clientPackage, void* clientName);

/**
 * Check if UVC camera is available
 */
bool isUVCAvailableNative();

/**
 * Get the UVC camera ID to use
 */
const char* getUVCCameraIdNative();

#ifdef __cplusplus
}
#endif

#endif // CAMERA_HOOKS_H
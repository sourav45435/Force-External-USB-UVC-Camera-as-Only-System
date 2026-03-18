# Add project specific ProGuard rules here.

# Keep all Xposed hook classes
-keep class com.uvc.camera.enabler.** { *; }
-keepclassmembers class com.uvc.camera.enabler.** { *; }

# Keep Xposed API classes
-keep class io.github.libxposed.api.** { *; }
-keepclassmembers class io.github.libxposed.api.** { *; }

# Keep Android camera classes that we hook
-keep class android.hardware.camera2.CameraManager { *; }
-keep class android.hardware.camera2.CameraDevice { *; }
-keep class android.hardware.camera2.CameraCharacteristics { *; }
-keep class android.hardware.Camera { *; }
-keep class android.hardware.Camera$CameraInfo { *; }

# Keep methods that might be called via reflection
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Keep native methods
-keepclasseswithmembernames class * {
    native <methods>;
}

# Keep for reflection
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault

# Don't warn about Xposed API
-dontwarn io.github.libxposed.api.**
-dontwarn de.robv.android.xposed.**

# Allow obfuscation but keep the init list
-adaptresourcefilenames
-keep class META-INF.xposed.** { *; }
-keepclassmembers class META-INF.xposed.** { *; }
import com.android.build.gradle.tasks.ExternalNativeBuild

plugins {
    id("com.android.application") version "8.2.0"
}

android {
    namespace = "com.uvc.camera.enabler.zygisk"
    compileSdk = 35
    ndkVersion = "26.1.10909125"

    defaultConfig {
        applicationId = "com.uvc.camera.enabler.zygisk"
        minSdk = 26
        targetSdk = 35
        versionCode = 100
        versionName = "1.0.0"

        externalNativeBuild {
            cmake {
                cppFlags += listOf("-std=c++20", "-fvisibility=hidden", "-ffunction-sections", "-fdata-sections")
                arguments += listOf("-DANDROID_STL=c++_static", "-DANDROID_TOOLCHAIN=clang")
                
                // Only build arm64-v8a
                abiFilters += listOf("arm64-v8a")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            
            // Optimize native code
            ndk {
                debugSymbolLevel = "none"
            }
        }
        debug {
            isMinifyEnabled = false
            isDebuggable = true
            
            externalNativeBuild {
                cmake {
                    cppFlags += listOf("-DDEBUG_BUILD")
                }
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    // Don't generate APK - we only need the .so file
    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }

    // No resources needed for Zygisk module
    buildFeatures {
        buildConfig = false
        resValues = false
    }
}

// Task to copy built .so to Magisk module structure
tasks.register("copyZygiskSo") {
    dependsOn("externalNativeBuildRelease")
    
    doLast {
        val sourceFile = file("build/intermediates/cmake/release/obj/arm64-v8a/libuvc_camera_enabler.so")
        val destDir = file("../magisk_module/zygisk")
        destDir.mkdirs()
        
        if (sourceFile.exists()) {
            copy {
                from(sourceFile)
                into(destDir)
                rename { "arm64-v8a.so" }
            }
            println("Copied Zygisk .so to Magisk module")
        } else {
            println("Source .so file not found: ${sourceFile.path}")
        }
    }
}

// Hook into build process
tasks.named("assembleRelease") {
    finalizedBy("copyZygiskSo")
}
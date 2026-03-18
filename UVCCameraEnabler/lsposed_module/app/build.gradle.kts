import java.util.Base64

plugins {
    id("com.android.application")
}

android {
    namespace = "com.uvc.camera.enabler"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.uvc.camera.enabler"
        minSdk = 26
        targetSdk = 35
        versionCode = 100
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    // For Xposed module
    buildFeatures {
        buildConfig = true
    }
}

dependencies {
    // LSPosed Modern API
    compileOnly("io.github.libxposed:api:100")
    
    // LSPosed Service (for communication with framework)
    implementation("io.github.libxposed:service:100")
    
    // AndroidX dependencies
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("androidx.preference:preference:1.2.1")
    
    // Testing
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.1")
}

// Copy Xposed init files
tasks.named("processResources", Copy::class) {
    from("src/main/resources")
    into("build/resources/main")
}

// Task to generate Xposed scope
tasks.register("generateScope") {
    doLast {
        val scopeFile = file("src/main/resources/META-INF/xposed/scope.list")
        scopeFile.parentFile.mkdirs()
        
        val scopes = listOf(
            "android",
            "com.android.camera2",
            "com.google.android.GoogleCamera",
            "com.whatsapp",
            "com.instagram.android"
        )
        
        scopeFile.writeText(scopes.joinToString("\n"))
    }
}

// PreBuild depends on generateScope
tasks.named("preBuild") {
    dependsOn("generateScope")
}
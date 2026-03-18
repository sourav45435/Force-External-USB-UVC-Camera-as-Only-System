import java.util.Base64

plugins {
    id("com.android.application") version "8.2.0" apply false
}

buildscript {
    repositories {
        google()
        mavenCentral()
    }
    dependencies {
        classpath("com.android.tools.build:gradle:8.2.0")
    }
}

allprojects {
    repositories {
        google()
        mavenCentral()
        // LSPosed API
        maven { url = uri("https://s01.oss.sonatype.org/content/repositories/releases/") }
    }
}

// Task to create module prop file
tasks.register("createModuleProp") {
    doLast {
        val file = file("app/src/main/assets/module.prop")
        file.parentFile.mkdirs()
        file.writeText("""
            id=uvccamera_enabler
            name=UVC Camera Enabler
            version=1.0.0
            versionCode=100
            author=UVCEnabler
            description=Force USB UVC external camera as the only usable system camera
            minApiVersion=100
            targetApiVersion=100
        """.trimIndent())
    }
}
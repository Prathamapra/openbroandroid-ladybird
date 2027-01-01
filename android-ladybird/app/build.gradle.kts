import java.io.File

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val ladybirdSourceDir: String =
    (project.findProperty("ladybirdSourceDir") as String?)
        ?: System.getenv("LADYBIRD_SOURCE_DIR")
        ?: file("${rootDir}/third_party/ladybird").absolutePath

val ladybirdRef: String =
    (project.findProperty("ladybirdRef") as String?)
        ?: System.getenv("LADYBIRD_REF")
        ?: "master"

val enableLadybirdEngine: Boolean =
    ((project.findProperty("enableLadybirdEngine") as String?)
        ?: System.getenv("ENABLE_LADYBIRD_ENGINE")
        ?: "false").toBoolean()

val cmakeVersionProp: String =
    (project.findProperty("cmakeVersion") as String?)
        ?: System.getenv("CMAKE_VERSION")
        ?: "3.22.1"

val hasUpstreamSource: Boolean = File(ladybirdSourceDir, "CMakeLists.txt").isFile

android {
    namespace = "dev.openbro.ladybird"
    compileSdk = 35
    ndkVersion = System.getenv("ANDROID_NDK_VERSION") ?: "27.2.12479018"

    defaultConfig {
        applicationId = "dev.openbro.ladybird"
        // API 28 gives AAudio, AHardwareBuffer, C++23-capable NDK, and stable isolated services.
        minSdk = 28
        targetSdk = 35
        versionCode = 1
        versionName = (System.getenv("OPENBRO_VERSION") ?: "1.0.6") + "-ladybird-alpha"

        ndk {
            abiFilters += listOf("arm64-v8a")
        }

        buildConfigField("boolean", "LADYBIRD_ENGINE_ENABLED", (enableLadybirdEngine && hasUpstreamSource).toString())
        buildConfigField("String", "LADYBIRD_UPSTREAM_REF", "\"$ladybirdRef\"")

        externalNativeBuild {
            cmake {
                cppFlags += listOf("-std=c++23", "-fexceptions", "-frtti", "-Wall")
                arguments += listOf(
                    "-DANDROID_STL=c++_shared",
                    "-DANDROID_PLATFORM=android-28",
                    "-DENABLE_LADYBIRD_ENGINE=${if (enableLadybirdEngine && hasUpstreamSource) "ON" else "OFF"}",
                    "-DLADYBIRD_SOURCE_DIR=$ladybirdSourceDir",
                )
            }
        }
    }

    buildFeatures {
        buildConfig = true
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = cmakeVersionProp
        }
    }

    signingConfigs {
        create("ciRelease") {
            val ksPath = System.getenv("ANDROID_KEYSTORE_PATH")
            if (!ksPath.isNullOrBlank()) {
                storeFile = file(ksPath)
                storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ANDROID_KEY_ALIAS")
                keyPassword = System.getenv("ANDROID_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            isDebuggable = true
            isJniDebuggable = true
        }
        release {
            isMinifyEnabled = false
            signingConfig = if (!System.getenv("ANDROID_KEYSTORE_PATH").isNullOrBlank()) {
                signingConfigs.getByName("ciRelease")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }

    packaging {
        jniLibs {
            // Keep shared libraries uncompressed & extractable for consistent dlopen behavior across API 28+.
            useLegacyPackaging = true
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
}

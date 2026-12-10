import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// An unset GitHub secret arrives as an empty string, and file("") is the
// project directory, which exists. Treat blank as absent so CI falls back to
// the debug key instead of building a release keystore with no passwords.
val keystorePath = System.getenv("ANYLEGAL_KEYSTORE")?.trim().orEmpty()
val keystoreFile: File? = if (keystorePath.isEmpty()) null else file(keystorePath)
val hasReleaseKeystore = keystoreFile != null && keystoreFile.isFile

android {
    namespace = "ai.anylegal.prose"
    compileSdk = 34

    defaultConfig {
        applicationId = "ai.anylegal.prose"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "0.1.0"
        // Direct-APK / F-Droid track: 64-bit ARM only. The bundled proot
        // binary in jniLibs is aarch64, so other ABIs cannot work anyway.
        ndk {
            abiFilters += listOf("arm64-v8a")
        }
        buildConfigField(
            "String",
            "DEFAULT_ROOTFS_URL",
            "\"https://github.com/justfukkinoff-oss/anylegal-oss/releases/latest/download/anylegal-rootfs-arm64.tar.gz\"",
        )
    }

    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                storeFile = keystoreFile
                storePassword = System.getenv("ANYLEGAL_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ANYLEGAL_KEY_ALIAS")
                keyPassword = System.getenv("ANYLEGAL_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            signingConfig = if (hasReleaseKeystore) {
                signingConfigs.getByName("release")
            } else {
                // No keystore secret configured: sign with the debug key so
                // the APK installs directly. F-Droid re-signs its own build.
                signingConfigs.getByName("debug")
            }
        }
    }

    // useLegacyPackaging puts lib*.so in the APK as real files and extracts
    // them to nativeLibraryDir at install time. Android 10+ refuses execve()
    // on files in app data, so the proot binary must live in jniLibs and be
    // started from nativeLibraryDir. Without this flag it cannot run.
    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.14"
    }

    lint {
        abortOnError = false
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.06.00")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.2")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
}

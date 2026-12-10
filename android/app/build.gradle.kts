plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// One version for every flavor. F-Droid reads versionCode/versionName from this
// file, so both APKs always agree.
val appVersionCode = 4
val appVersionName = "0.3.1"

// An unset GitHub secret arrives as an empty string, and file("") is the
// project directory, which exists. Treat blank as absent so CI falls back to
// the debug key instead of building a release keystore with no passwords.
// The foss flavor must build with no secrets at all, which this allows.
val keystorePath = System.getenv("ANYLEGAL_KEYSTORE")?.trim().orEmpty()
val keystoreFile: File? = if (keystorePath.isEmpty()) null else file(keystorePath)
val hasReleaseKeystore = keystoreFile != null && keystoreFile.isFile

android {
    namespace = "ai.anylegal.prose"
    compileSdk = 34
    ndkVersion = "26.1.10909125"

    defaultConfig {
        applicationId = "ai.anylegal.prose"
        minSdk = 26
        targetSdk = 34
        versionCode = appVersionCode
        versionName = appVersionName

        // 64-bit ARM only. The bundled proot binary (direct flavor) is aarch64,
        // and the small ABI library in src/main/cpp is built for the same ABI.
        ndk {
            abiFilters += listOf("arm64-v8a")
        }

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField(
            "String",
            "DEFAULT_ROOTFS_URL",
            "\"https://github.com/justfukkinoff-oss/anylegal-oss/releases/latest/download/anylegal-rootfs-arm64.tar.gz\"",
        )

        externalNativeBuild {
            cmake {
                arguments += listOf("-DANDROID_STL=c++_static")
            }
        }
    }

    // Two distribution flavors, one codebase. The legal logic, the UI, the
    // agent and the runtime drivers are identical in both.
    flavorDimensions += "distribution"
    productFlavors {
        create("direct") {
            dimension = "distribution"
            // proot lives in src/direct/jniLibs/arm64-v8a (downloaded at build
            // time, never committed) and is started from nativeLibraryDir.
            buildConfigField("boolean", "BUNDLED_PROOT", "true")
            buildConfigField("String", "DISTRIBUTION_LABEL", "\"Direct APK\"")
            resValue("string", "distribution_label", "Direct APK")
        }
        create("foss") {
            dimension = "distribution"
            // proot lives in nativeLibraryDir in both flavors. Android 10 and
            // later refuse execve() on any file in app storage, so a proot that
            // arrives by download cannot start on a modern phone. The foss
            // flavor therefore uses the same jniLibs as direct; only the
            // signing and the label differ. The rootfs is still a verified
            // download, never part of the APK.
            buildConfigField("boolean", "BUNDLED_PROOT", "true")
            buildConfigField("String", "DISTRIBUTION_LABEL", "\"F-Droid (FOSS)\"")
            resValue("string", "distribution_label", "F-Droid (FOSS)")
        }
    }

    sourceSets {
        // The foss build needs the same proot libraries as direct. They are
        // fetched by android/scripts/fetch-proot.sh at build time and are not
        // in the git tree.
        getByName("foss").jniLibs.srcDir("src/direct/jniLibs")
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
                // No keystore: sign with the debug key so the APK installs.
                // F-Droid re-signs its own build with its own key.
                signingConfigs.getByName("debug")
            }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    // useLegacyPackaging puts lib*.so in the APK as real files and extracts
    // them to nativeLibraryDir at install time. Android 10+ refuses execve()
    // on files in app data, so proot must live in jniLibs and start from
    // nativeLibraryDir. Without this flag the direct flavor cannot run proot.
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

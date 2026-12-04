plugins {
    id("com.android.application")
    // AGP 9.5 provides built-in Kotlin; do not apply org.jetbrains.kotlin.android.
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    id("androidx.baselineprofile")
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

val releaseKeystore = System.getenv("HOMA_KEYSTORE_FILE")
val releaseKeystorePassword = System.getenv("HOMA_KEYSTORE_PASSWORD")
val releaseKeyAlias = System.getenv("HOMA_KEY_ALIAS")
val releaseKeyPassword = System.getenv("HOMA_KEY_PASSWORD")
val hasReleaseSigning = !releaseKeystore.isNullOrBlank()
if (hasReleaseSigning &&
    (releaseKeystorePassword.isNullOrBlank() ||
        releaseKeyAlias.isNullOrBlank() ||
        releaseKeyPassword.isNullOrBlank())
) {
    throw GradleException(
        "HOMA_KEYSTORE_FILE is set but one of HOMA_KEYSTORE_PASSWORD, HOMA_KEY_ALIAS " +
            "or HOMA_KEY_PASSWORD is missing"
    )
}

android {
    namespace = "com.homa.sms"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "com.homa.sms"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "1.0.1"

        ndk {
            // Android 15+ devices may use 16 KB pages and are 64-bit only.
            // Ship the ABIs the Rust core is built for and drop the dead ones
            // (armeabi, mips, mips64, x86) that the JNA AAR still contains.
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_25
        targetCompatibility = JavaVersion.VERSION_25
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(releaseKeystore!!)
                storePassword = releaseKeystorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            // Never fall back to the debug key: a debug-signed APK can be
            // upgraded by anyone holding the public debug key. Without signing
            // material this stays unsigned and the release assembly below fails
            // with an explanation. CI builds the debug APK explicitly instead.
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }

        // Target of `:macrobenchmark`. Release-like so timings are meaningful,
        // but debug-signed so it needs no release keystore; it is never
        // published and only exists to be measured.
        create("benchmark") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
        }
    }

    buildFeatures {
        compose = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    testOptions {
        unitTests {
            // Robolectric-backed DAO and Compose tests need the merged
            // resources and manifest.
            isIncludeAndroidResources = true
        }
    }
}

// Guard rail for the release path only; debug and test tasks are unaffected.
tasks.configureEach {
    if (name.startsWith("assembleRelease") || name.startsWith("bundleRelease")) {
        doFirst {
            check(hasReleaseSigning) {
                "Release builds require HOMA_KEYSTORE_FILE, HOMA_KEYSTORE_PASSWORD, " +
                    "HOMA_KEY_ALIAS and HOMA_KEY_PASSWORD. Refusing to produce an " +
                    "unsigned or debug-signed release artifact; use assembleDebug for " +
                    "an installable test build."
            }
        }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.11.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.emoji2:emoji2-emojipicker:1.7.0")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.navigation:navigation-compose:2.7.7")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.4")

    implementation("androidx.room:room-runtime:2.8.5")
    implementation("androidx.room:room-ktx:2.8.5")
    implementation("androidx.room:room-paging:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")

    implementation("androidx.paging:paging-runtime:3.3.2")
    implementation("androidx.paging:paging-compose:3.3.2")

    // JNA is required by the UniFFI-generated Kotlin bindings.
    // 5.15.0+ ships 16 KB page-size aligned libjnidispatch.so builds.
    implementation("net.java.dev.jna:jna:5.19.1@aar")

    // Regenerated with `./gradlew :app:generateBaselineProfile`; packaged into
    // the release APK so startup and first scrolling skip most JIT work.
    baselineProfile(project(":baselineprofile"))

    implementation("androidx.core:core-ktx:1.13.1")
    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
    // JVM-only Android tests: Room DAOs, receivers and Compose UI run under
    // Robolectric, so no device or emulator is required.
    testImplementation(platform("androidx.compose:compose-bom:2026.11.01"))
    testImplementation("androidx.test:core:1.7.0")
    testImplementation("androidx.test.ext:junit:1.3.0")
    testImplementation("org.robolectric:robolectric:4.16.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

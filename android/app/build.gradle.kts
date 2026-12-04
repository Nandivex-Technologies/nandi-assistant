import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.kapt)
    alias(libs.plugins.objectbox)
    alias(libs.plugins.hilt)
}

// Firebase (Crashlytics, Analytics, Remote Config) is build-time only. Without google-services.json the app
// still builds. The Gemini key is always entered by the user inside the app.
if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
    apply(plugin = "com.google.firebase.crashlytics")
}

val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) load(file.inputStream())
}

// The version is kept in android/version.properties; version 1.2.3 is version code 10203.
val versionProperties = Properties().apply { rootProject.file("version.properties").inputStream().use { load(it) } }
val appVersionName: String = (project.findProperty("appVersionName") as String?) ?: versionProperties.getProperty("versionName").trim()
val appVersionCode: Int = (project.findProperty("appVersionCode") as String?)?.toIntOrNull()
    ?: appVersionName.split(".").fold(0) { code, part -> code * 100 + part.toInt() }

// Release signing comes from local.properties (gitignored) so keystore paths and passwords never reach git.
val releaseStoreFile = localProperties.getProperty("RELEASE_STORE_FILE", "")
val releaseStorePassword = localProperties.getProperty("RELEASE_STORE_PASSWORD", "")
val releaseKeyAlias = localProperties.getProperty("RELEASE_KEY_ALIAS", "")
val releaseKeyPassword = localProperties.getProperty("RELEASE_KEY_PASSWORD", "")
val hasReleaseSigningConfig = releaseStoreFile.isNotBlank() &&
    releaseStorePassword.isNotBlank() &&
    releaseKeyAlias.isNotBlank() &&
    releaseKeyPassword.isNotBlank()

android {
    namespace = "com.nandi.assistant"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.nandi.assistant"
        minSdk = 26
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersionName
    }

    signingConfigs {
        if (hasReleaseSigningConfig) {
            create("release") {
                storeFile = rootProject.file(releaseStoreFile)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (hasReleaseSigningConfig) signingConfig = signingConfigs.getByName("release")
            // The app is installed on phones only, and every current phone is 64-bit Arm. Dropping the 32-bit and x86 copies
            // of the database's native library keeps the download small.
            ndk { abiFilters += "arm64-v8a" }
        }
    }

    testOptions { unitTests.isReturnDefaultValues = true }
    lint {
        disable += "PropertyEscape"
        // The CI lint job runs the full lintRelease. Running its "vital" subset again inside every assembleRelease only adds minutes.
        checkReleaseBuilds = false
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    // The same question set is used by the unit tests and, on a phone, by the debug eval receiver.
    sourceSets.getByName("debug").assets.srcDir("src/test/resources/eval")
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.core.ktx)
    implementation(libs.datastore.preferences)

    implementation(libs.hilt.android)
    kapt(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)
    implementation(libs.work.runtime)

    // The libraries are always present, but nothing starts without google-services.json. See Telemetry.
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.analytics)
    implementation(libs.firebase.crashlytics)
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.coroutines.play)

    implementation(libs.okhttp)
    implementation(libs.coroutines.android)
    coreLibraryDesugaring(libs.desugar)

    testImplementation(libs.junit)
    testImplementation(libs.org.json)
    testImplementation(libs.okhttp.mockwebserver)
    debugImplementation(libs.compose.ui.tooling)
}

kapt { correctErrorTypes = true }

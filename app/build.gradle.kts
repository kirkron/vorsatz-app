import java.util.Properties

plugins {
    alias(libs.plugins.android.application)   // AGP 9: Kotlin support is built in
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

// D-82: release signing from keystore.properties (git-ignored; the key itself lives outside the repo)
val keystoreProps = Properties().apply {
    rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}

android {
    namespace = "de.kronhardt.vorsatz"
    // compileSdk 37.1 is required by the current AndroidX libraries; it only affects which APIs compile.
    // targetSdk stays 36 (runtime behaviour); minSdk 29 (D-21).
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "de.kronhardt.vorsatz"   // D-42
        minSdk = 29                               // D-21
        targetSdk = 36
        versionCode = 13
        versionName = "0.12.0"
    }

    signingConfigs {
        if (keystoreProps.isNotEmpty()) create("release") {
            storeFile = file(keystoreProps.getProperty("storeFile"))
            storePassword = keystoreProps.getProperty("storePassword")
            keyAlias = keystoreProps.getProperty("keyAlias")
            keyPassword = keystoreProps.getProperty("keyPassword")
        }
    }

    buildTypes {
        debug {
            // D-82; -PdebugBuild=2 gives "0.10.0-debug-2" for successive phone installs of one version
            versionNameSuffix = "-debug" + (findProperty("debugBuild")?.let { "-$it" } ?: "")
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    // FR-SET-4: only English (default) and German resources are shipped
    androidResources {
        localeFilters += listOf("en", "de")
    }
}

dependencies {
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.animation.graphics)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    debugImplementation(libs.androidx.compose.ui.tooling)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    testImplementation(libs.junit)
}

// Room schema export (for migrations from M2 on)
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

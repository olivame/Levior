plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "app.levior.geo"
    compileSdk = 37

    defaultConfig {
        applicationId = "app.levior.geo"
        minSdk = 29
        targetSdk = 37
        versionCode = 4
        versionName = "1.2.0"
    }

    signingConfigs {
        create("release") {
            val ksPath = System.getenv("LEVIOR_KEYSTORE_PATH")
            if (!ksPath.isNullOrBlank() && file(ksPath).exists()) {
                storeFile = file(ksPath)
                storePassword = System.getenv("LEVIOR_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("LEVIOR_KEY_ALIAS")
                keyPassword = System.getenv("LEVIOR_KEY_PASSWORD")
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    val enableAbiSplits = gradle.startParameter.taskNames.any {
        it.contains("Release", ignoreCase = true)
    } || providers.gradleProperty("enableAbiSplits").orNull == "true"

    splits {
        abi {
            isEnable = enableAbiSplits
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64")
            isUniversalApk = true
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            val releaseSigning = signingConfigs.findByName("release")
            if (releaseSigning?.storeFile != null) {
                signingConfig = releaseSigning
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    packaging {
        jniLibs {
            useLegacyPackaging = false
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
    }
}

dependencies {
    implementation(project(":core-model"))
    implementation(project(":core-location"))
    implementation(project(":core-data"))
    implementation(project(":core-map-api"))
    implementation(project(":map-maplibre"))
    implementation(project(":core-designsystem"))
    implementation(project(":feature-map"))
    implementation(project(":feature-library"))
    implementation(project(":feature-joystick"))
    implementation(project(":feature-settings"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
}

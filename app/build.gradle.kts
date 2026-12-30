plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.vaani.assistant"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.vaani.assistant"
        minSdk = 26
        targetSdk = 35
        versionCode = 52
        versionName = "19.3.0"

        // Slim modern-phone build (keeps full-speed Silero VAD v6 arm64-v8a; cuts ~56 MB dead ABIs!)
        ndk {
            abiFilters += listOf("arm64-v8a")
        }

        vectorDrawables {
            useSupportLibrary = true
        }
    }

    val stableKsPath = System.getenv("VAANI_KEYSTORE_PATH")
    val stableKsPass = System.getenv("VAANI_KEYSTORE_PASS")
    val stableKeyAlias = System.getenv("VAANI_KEY_ALIAS")
    val stableKeyPass = System.getenv("VAANI_KEY_PASS")
    val hasStableKeystore = !stableKsPath.isNullOrBlank() &&
        file(stableKsPath).exists() &&
        !stableKsPass.isNullOrBlank() &&
        !stableKeyAlias.isNullOrBlank() &&
        !stableKeyPass.isNullOrBlank()

    signingConfigs {
        if (hasStableKeystore) {
            create("stable") {
                storeFile = file(stableKsPath!!)
                storePassword = stableKsPass
                keyAlias = stableKeyAlias
                keyPassword = stableKeyPass
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (hasStableKeystore) {
                signingConfig = signingConfigs.getByName("stable")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            applicationIdSuffix = ".debug"
            if (hasStableKeystore) {
                signingConfig = signingConfigs.getByName("stable")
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

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    debugImplementation(libs.androidx.ui.tooling)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.okhttp)
    implementation(libs.androidx.webkit)
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)
    implementation(libs.onnxruntime.android)
    implementation(libs.mlkit.text.devanagari)

    testImplementation(libs.junit)
    testImplementation(libs.org.json)
}

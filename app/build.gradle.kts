plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.tsukistudio.chessmate"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.tsukistudio.chessmate"
        minSdk = 26
        targetSdk = 35
        versionCode = 5
        versionName = "0.4.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk { abiFilters += listOf("arm64-v8a") }
    }

    signingConfigs {
        // The signing key is not in this repository. CI decodes it from repository secrets into a
        // file and passes the path and passwords through the environment; a checkout without them
        // builds an unsigned APK instead of failing, so local builds still work.
        val keyStorePath = System.getenv("CHESSMATE_KEYSTORE")
        val keyStorePassword = System.getenv("CHESSMATE_KEYSTORE_PASSWORD")
        val keyPasswordValue = System.getenv("CHESSMATE_KEY_PASSWORD")
        if (keyStorePath != null && keyStorePassword != null && keyPasswordValue != null &&
            file(keyStorePath).exists()
        ) {
            create("dev") {
                storeFile = file(keyStorePath)
                storePassword = keyStorePassword
                keyAlias = System.getenv("CHESSMATE_KEY_ALIAS") ?: "chessmate"
                keyPassword = keyPasswordValue
            }
        }
    }

    buildTypes {
        debug {
            signingConfigs.findByName("dev")?.let { signingConfig = it }
        }
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
        jniLibs {
            useLegacyPackaging = true
            keepDebugSymbols += "**/libstockfish.so"
        }
    }

    testOptions { unitTests.isReturnDefaultValues = true }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.savedstate:savedstate-ktx:1.2.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    testImplementation("junit:junit:4.13.2")
    androidTestImplementation(composeBom)
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
}

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "com.amine.nialauncher"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.amine.nialauncher"
        minSdk = 26; targetSdk = 34
        versionCode = 22; versionName = "20.2 ColorOS"
    }
    signingConfigs {
        create("nia") {
            storeFile = file("nia.keystore"); storePassword = "nialauncher"
            keyAlias = "nia"; keyPassword = "nialauncher"
        }
    }
    buildTypes {
        getByName("debug") { signingConfig = signingConfigs.getByName("nia") }
        getByName("release") { signingConfig = signingConfigs.getByName("nia"); isMinifyEnabled = true; isShrinkResources = true; proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro") }
    }
    buildFeatures { compose = true }
    lint { checkReleaseBuilds = false; abortOnError = false }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
}

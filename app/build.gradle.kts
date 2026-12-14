plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "sa.toffano.abata"
    compileSdk = 35

    defaultConfig {
        applicationId = "sa.toffano.abata"
        minSdk = 30          // Android 11+: needed for system trash / move-permission dialogs
        targetSdk = 35
        versionCode = 3
        versionName = "2.1-gallery"
    }

    // Fixed signing key (from GitHub secrets) so each new build installs over the previous one.
    val ks = file("abata.keystore")
    if (ks.exists()) {
        signingConfigs.create("abata") {
            storeFile = ks
            storePassword = System.getenv("ABATA_KEY_PASS")
            keyAlias = "abata"
            keyPassword = System.getenv("ABATA_KEY_PASS")
        }
        buildTypes.getByName("debug").signingConfig = signingConfigs.getByName("abata")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    lint { abortOnError = false; checkReleaseBuilds = false }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.security:security-crypto:1.1.0-alpha06")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("androidx.browser:browser:1.8.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
}

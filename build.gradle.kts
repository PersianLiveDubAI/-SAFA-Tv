plugins {
id("com.android.application") version "8.7.3"
id("org.jetbrains.kotlin.android") version "2.0.21"
id("org.jetbrains.kotlin.plugin.compose") version "2.0.21"
}

android {
namespace = "com.safatv.app"
compileSdk = 35

defaultConfig {
    applicationId = "com.safatv.app"
    minSdk = 24
    targetSdk = 35
    versionCode = 5
    versionName = "1.1.0"
}

sourceSets {
    getByName("main") {
        manifest.srcFile("src/main/AndroidManifest.xml")
        java.srcDirs("src/main/java")
        res.srcDirs("src/main/res")
    }
}

buildFeatures {
    compose = true
}

compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlinOptions {
    jvmTarget = "17"
}

}

dependencies {
implementation(platform("androidx.compose:compose-bom:2024.12.01"))

implementation("androidx.activity:activity-compose:1.10.0")
implementation("androidx.compose.ui:ui")
implementation("androidx.compose.ui:ui-graphics")
implementation("androidx.compose.ui:ui-tooling-preview")
implementation("androidx.compose.material3:material3")
implementation("androidx.compose.material:material")
implementation("androidx.compose.material:material-icons-extended")

implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

implementation("androidx.media3:media3-exoplayer:1.5.1")
implementation("androidx.media3:media3-ui:1.5.1")

implementation("com.squareup.okhttp3:okhttp:4.12.0")
implementation("androidx.security:security-crypto:1.1.0")

}

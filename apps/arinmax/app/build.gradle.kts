plugins { id("com.android.application") }
android {
    namespace = "com.rasaser.free.arinmax"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.rasaser.free.arinmax"
        minSdk = 26
        targetSdk = 36
        versionCode = 24
        versionName = "0.20.4"
    }
    buildFeatures { aidl = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    buildTypes { release { isMinifyEnabled = false } }
}
dependencies {
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")

    implementation("androidx.media3:media3-transformer:1.8.0")
    implementation("androidx.media3:media3-effect:1.8.0")
    testImplementation("junit:junit:4.13.2")
}

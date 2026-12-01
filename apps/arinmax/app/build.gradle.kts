plugins { id("com.android.application") }
android {
    namespace = "com.rasaser.free.arinmax"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.rasaser.free.arinmax"
        minSdk = 26
        targetSdk = 36
        versionCode = 22
        versionName = "0.20.2"
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    buildTypes { release { isMinifyEnabled = false } }
}
dependencies {

    implementation("androidx.media3:media3-transformer:1.8.0")
    implementation("androidx.media3:media3-effect:1.8.0")
    testImplementation("junit:junit:4.13.2")
}

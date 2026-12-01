plugins { id("com.android.application") }
android {
    namespace = "com.rasaser.free.arinmax"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.rasaser.free.arinmax"
        minSdk = 26
        targetSdk = 36
        versionCode = 5
        versionName = "0.5.0"
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    buildTypes { release { isMinifyEnabled = false } }
}
dependencies { testImplementation("junit:junit:4.13.2") }

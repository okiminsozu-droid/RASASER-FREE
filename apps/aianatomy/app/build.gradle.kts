plugins { id("com.android.application") }
android {
    namespace = "com.rasaser.free.aianatomy"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.rasaser.free.aianatomy"
        minSdk = 26
        targetSdk = 35
        versionCode = 110
        versionName = "1.10-free-test"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
dependencies { testImplementation("junit:junit:4.13.2") }

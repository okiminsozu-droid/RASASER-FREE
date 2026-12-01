plugins { id("com.android.application") }
android {
    namespace = "com.rasaser.free.arinmax"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.rasaser.free.arinmax"
        minSdk = 26
        targetSdk = 36
        versionCode = 21
        versionName = "0.20.1"
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    packaging { resources.excludes.addAll(listOf("META-INF/versions/**", "META-INF/DEPENDENCIES", "META-INF/INDEX.LIST")) }
    buildTypes { release { isMinifyEnabled = false } }
}
dependencies {
    implementation("com.github.MuntashirAkon:libadb-android:3.1.1")
    implementation("org.conscrypt:conscrypt-android:2.5.3")
    implementation("org.bouncycastle:bcpkix-jdk15to18:1.81")
    // Bouncy Castle artifacts share harmless META-INF metadata.

    implementation("androidx.media3:media3-transformer:1.8.0")
    implementation("androidx.media3:media3-effect:1.8.0")
    testImplementation("junit:junit:4.13.2")
}

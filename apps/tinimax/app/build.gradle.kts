import java.util.Base64
import java.security.MessageDigest

plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
val brandRes = layout.buildDirectory.dir("generated/tinimaxBrand/res")
val logoSource = rootProject.file("brand/approved-logo-96.webp.b64")
val generateBrand = tasks.register("generateTinimaxBrand") {
    inputs.file(logoSource)
    outputs.dir(brandRes)
    doLast {
        val bytes = Base64.getMimeDecoder().decode(logoSource.readText())
        val hash = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 255) }
        check(hash == "57e00ff1ecc25e508f55147e2c486e8ce2dc227d1f6429169f2c2bfb1df785e5") { "Approved logo derivative checksum mismatch" }
        val output = brandRes.get().file("drawable-nodpi/tinimax_logo.webp").asFile
        output.parentFile.mkdirs()
        output.writeBytes(bytes)
    }
}
android {
    sourceSets.getByName("main").res.srcDir(brandRes)

    namespace = "com.rasaser.free.tinimax"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.rasaser.free.tinimax"
        minSdk = 26
        targetSdk = 36
        versionCode = 11
        versionName = "0.11.0"
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    buildTypes { release { isMinifyEnabled = false } }
}
tasks.named("preBuild").configure { dependsOn(generateBrand) }

dependencies {
    testImplementation("junit:junit:4.13.2")
    implementation("androidx.media3:media3-exoplayer:1.8.0")
    implementation("androidx.media3:media3-ui:1.8.0")
    implementation("androidx.media3:media3-session:1.8.0")
    implementation("org.videolan.android:libvlc-all:3.7.5")
}

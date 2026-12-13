import java.util.Base64
import javax.imageio.ImageIO
import java.awt.image.BufferedImage
import java.awt.RenderingHints
import java.awt.Color

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "com.rasaser.free.basirtv"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.rasaser.free.basirtv"
        minSdk = 26
        targetSdk = 35
        versionCode = 9
        versionName = "0.9.0"
    }
    buildFeatures { compose = true }
    sourceSets.getByName("main").res.srcDir(layout.buildDirectory.dir("generated/basirBrand/res"))
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.appcompat:appcompat:1.7.1")
    implementation("androidx.mediarouter:mediarouter:1.7.0")
    implementation("com.google.android.gms:play-services-cast-framework:22.1.0")
    implementation(platform("androidx.compose:compose-bom:2025.08.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("io.coil-kt:coil-svg:2.7.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    testImplementation("junit:junit:4.13.2")
    val media3 = "1.8.0"
    implementation("androidx.media3:media3-exoplayer:$media3")
    implementation("androidx.media3:media3-exoplayer-hls:$media3")
    implementation("androidx.media3:media3-exoplayer-dash:$media3")
    implementation("androidx.media3:media3-ui:$media3")
}

val generateBasirBrand by tasks.registering {
    val html = rootProject.file("../index.html")
    val out = layout.buildDirectory.dir("generated/basirBrand/res")
    inputs.file(html)
    outputs.dir(out)
    doLast {
        val encoded = Regex("data:image/png;base64,([A-Za-z0-9+/=]+)")
            .find(html.readText())?.groupValues?.get(1) ?: error("Approved logo missing")
        val bytes = Base64.getDecoder().decode(encoded)
        val logo = ImageIO.read(bytes.inputStream()) ?: error("Invalid approved logo")
        val dir = out.get().asFile.resolve("drawable-nodpi").apply { mkdirs() }
        dir.resolve("basir_logo.png").writeBytes(bytes)
        fun canvas(width: Int, height: Int, size: Int, name: String) {
            val bitmap = BufferedImage(width,height,BufferedImage.TYPE_INT_RGB)
            val g = bitmap.createGraphics()
            try {
                g.color = Color.BLACK; g.fillRect(0,0,width,height)
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC)
                g.drawImage(logo,(width-size)/2,(height-size)/2,size,size,null)
            } finally { g.dispose() }
            ImageIO.write(bitmap,"png",dir.resolve(name))
        }
        canvas(512,512,320,"basir_icon.png")
        canvas(320,180,180,"basir_tv_banner.png")
    }
}
tasks.named("preBuild").configure { dependsOn(generateBasirBrand) }

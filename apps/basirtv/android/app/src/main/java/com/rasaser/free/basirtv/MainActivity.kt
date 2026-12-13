package com.rasaser.free.basirtv

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView

private val Gold = Color(0xFFD4AF37)
private val Oled = Color(0xFF09090B)

@UnstableApi
class MainActivity : ComponentActivity() {
    private lateinit var engine: LiveEngine
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        engine = LiveEngine(this)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Gold, background = Oled,
                surface = Color(0xFF121216))) {
                Screen(engine)
            }
        }
    }
    override fun onStop() { super.onStop(); engine.pauseForBackground() }
    override fun onDestroy() { engine.release(); super.onDestroy() }
}

@UnstableApi
@Composable
private fun Screen(engine: LiveEngine) {
    var url by remember { mutableStateOf("") }
    var backup by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().background(Oled).windowInsetsPadding(WindowInsets.safeDrawing)
        .verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("BASİR TV", style = MaterialTheme.typography.headlineMedium, color = Gold)
        Text("PREMIUM • Yayın motoru test ekranı", color = Gold)
        AndroidView(factory = { ctx -> PlayerView(ctx).apply {
            player = engine.player
            useController = true
            setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
        } }, modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
            update = { it.player = engine.player })
        Text(engine.status)
        Text("Gerçek video çözünürlüğü: ${engine.quality}", color = Gold)
        OutlinedTextField(value = url, onValueChange = { url = it }, singleLine = true,
            label = { Text("İzinli HTTPS yayın adresi") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = backup, onValueChange = { backup = it }, singleLine = true,
            label = { Text("Yetkili alternatif adres (isteğe bağlı)") }, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = { engine.start(listOf(url, backup)) }) { Text("Oynat") }
            OutlinedButton(onClick = { engine.stop() }) { Text("Durdur") }
        }
        Text("HLS / DASH / uyumlu doğrudan video • Otomatik kalite")
        Text("Kanal kataloğu, asıl arayüz ve marka görselleri sonraki entegrasyon aşamasındadır.",
            style = MaterialTheme.typography.bodySmall)
    }
}

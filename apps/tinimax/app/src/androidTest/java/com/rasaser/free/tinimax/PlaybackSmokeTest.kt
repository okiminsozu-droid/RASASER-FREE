package com.rasaser.free.tinimax

import android.content.*
import android.net.Uri
import android.os.IBinder
import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

@RunWith(AndroidJUnit4::class)
class PlaybackSmokeTest {
    private val inst=InstrumentationRegistry.getInstrumentation()
    private val target=inst.targetContext
    private fun <T> main(block:()->T):T{
        val result=AtomicReference<Result<T>>()
        inst.runOnMainSync{result.set(runCatching(block))}
        return result.get().getOrThrow()
    }
    private fun waitFor(label:String,timeout:Long=25000,condition:()->Boolean){
        val end=SystemClock.elapsedRealtime()+timeout
        while(SystemClock.elapsedRealtime()<end){
            if(main(condition))return
            SystemClock.sleep(100)
        }
        fail(label)
    }
    private fun fixture(name:String):File{
        val file=File(target.cacheDir,"smoke-"+name)
        inst.context.assets.open(name).use{input->file.outputStream().use{input.copyTo(it)}}
        return file
    }
    private fun withPlayer(block:(PlaybackService)->Unit){
        ActivityScenario.launch(MainActivity::class.java).use{
            val ready=CountDownLatch(1)
            var service:PlaybackService?=null
            val connection=object:ServiceConnection{
                override fun onServiceConnected(name:ComponentName?,binder:IBinder?){
                    service=(binder as PlaybackService.LocalBinder).service;ready.countDown()
                }
                override fun onServiceDisconnected(name:ComponentName?){}
            }
            val bound=main{target.bindService(Intent(target,PlaybackService::class.java),connection,Context.BIND_AUTO_CREATE)}
            assertTrue("Service binding",bound)
            try{
                assertTrue("Service ready",ready.await(15,TimeUnit.SECONDS))
                block(requireNotNull(service))
            }finally{
                main{service?.active?.let{service?.stopIfActive(it)};target.unbindService(connection)}
            }
        }
    }
    private fun probe(p:PlaybackService,name:String,engine:Int){
        val file=fixture(name);val uri=Uri.fromFile(file)
        try{
            main{p.open(uri);if(engine!=0)p.chooseEngine(engine)}
            waitFor("$name engine $engine did not advance"){p.engine==engine&&p.playing()&&p.position()>500&&p.duration()>8000}
            main{p.seekTo(4000)}
            waitFor("$name seek failed"){p.engine==engine&&p.position() in 3300L..7500L}
            main{p.pause()}
            waitFor("$name pause failed"){!p.playing()&&!p.wantsPlay()}
            main{p.play()}
            waitFor("$name resume failed"){p.playing()&&p.engine==engine}
        }finally{main{p.stopIfActive(uri)};file.delete()}
    }
    @Test fun media3LocalFormats(){
        withPlayer{p->listOf("tone.mp3","tone.wav","tone.flac","tone.ogg","sample.mp4","sample.mkv","sample.webm").forEach{probe(p,it,0)}}
    }
    @Test fun bundledVlcSoftwareFormats(){
        withPlayer{p->listOf("tone.mp3","tone.flac","sample.mp4","sample.mkv","sample.avi","sample.webm").forEach{probe(p,it,2)}}
    }
    @Test fun switchAndSubtitle(){
        withPlayer{p->
            val file=fixture("sample.mp4");val subtitle=fixture("sample.srt");val uri=Uri.fromFile(file)
            try{
                main{p.open(uri)}
                waitFor("Media3 startup"){p.engine==0&&p.playing()&&p.position()>500}
                main{p.seekTo(3500);p.chooseEngine(2)}
                waitFor("VLC switch did not resume near target"){p.engine==2&&p.playing()&&p.position() in 2800L..8500L}
                main{assertTrue(p.attachSubtitle(subtitle))}
                waitFor("External subtitle track missing"){p.subtitleChoices().size>1}
                main{assertTrue(p.setSubtitleDelay(500));p.pause()}
                waitFor("Pause after subtitle"){!p.playing()}
            }finally{main{p.stopIfActive(uri)};file.delete();subtitle.delete()}
        }
    }
    @Test fun packagedBrandAndLanguages(){
        assertNotNull(target.getDrawable(R.drawable.tinimax_logo))
        val previous=UiLanguage.selected(target)
        try{
            UiLanguage.codes.forEach{code->
                UiLanguage.set(target,code)
                val translated=UiLanguage.text(target,"Gördüklerin ve duydukların ruhunu etkiler.")
                assertTrue(code,translated.isNotBlank())
                assertEquals(code,UiLanguage.code(target))
                val direction=UiLanguage.localized(target).resources.configuration.layoutDirection
                assertEquals(if(code=="ar")android.view.View.LAYOUT_DIRECTION_RTL else android.view.View.LAYOUT_DIRECTION_LTR,direction)
            }
        }finally{UiLanguage.set(target,previous)}
    }
}

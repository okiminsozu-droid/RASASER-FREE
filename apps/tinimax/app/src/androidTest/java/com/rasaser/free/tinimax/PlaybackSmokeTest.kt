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
    private fun withPlayer(block:(PlaybackService)->Unit)=withPlayerUi{service,_->block(service)}
    private fun withPlayerUi(block:(PlaybackService,MainActivity)->Unit){
        ActivityScenario.launch(MainActivity::class.java).use{scenario->
            lateinit var activity:MainActivity
            scenario.onActivity{activity=it}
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
                block(requireNotNull(service),activity)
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
    @Test fun responsiveVideoArea(){
        ActivityScenario.launch(MainActivity::class.java).use{scenario->
            lateinit var activity:MainActivity
            scenario.onActivity{activity=it;it.requestedOrientation=android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE}
            fun root()=activity.findViewById<android.view.ViewGroup>(android.R.id.content).findViewWithTag<android.view.ViewGroup>("tinimax_root")
            try{
                waitFor("Landscape video must occupy most of the root",20000){
                    val root=root();val video=root.findViewWithTag<android.view.View>("tinimax_video")
                    val controls=root.findViewWithTag<android.view.View>("tinimax_controls")
                    root.width>root.height&&video.height>root.height*0.75&&controls.parent===video
                }
                main{activity.requestedOrientation=android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT}
                waitFor("Portrait video must have a separate control row",20000){
                    val root=root();val video=root.findViewWithTag<android.view.View>("tinimax_video")
                    val controls=root.findViewWithTag<android.view.View>("tinimax_controls")
                    root.height>root.width&&video.height>0&&controls.parent===root
                }
            }finally{main{activity.requestedOrientation=android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED}}
        }
    }
    @Test fun musicAnimationAndVideoMode(){
        withPlayerUi{p,activity->
            val audio=fixture("tone.mp3");val video=fixture("sample.mp4")
            val prefs=target.getSharedPreferences("player_ui",Context.MODE_PRIVATE)
            val old=prefs.getBoolean("electric",true)
            try{
                prefs.edit().putBoolean("electric",true).commit()
                val view=main{activity.findViewById<android.view.ViewGroup>(android.R.id.content).findViewWithTag<ElectricMusicView>("tinimax_electric")}
                main{p.open(Uri.fromFile(audio))}
                waitFor("Music animation visible"){view.visibility==android.view.View.VISIBLE}
                main{p.pause()}
                waitFor("Playback paused"){!p.wantsPlay()}
                main{p.open(Uri.fromFile(video))}
                waitFor("Animation must be hidden for video"){view.visibility==android.view.View.GONE}
            }finally{
                main{p.active?.let{p.stopIfActive(it)}}
                prefs.edit().putBoolean("electric",old).commit()
                audio.delete();video.delete()
            }
        }
    }
    @Test fun settingsShortcutPersists(){
        val prefs=target.getSharedPreferences("player_ui",Context.MODE_PRIVATE)
        val had=prefs.contains("shortcut_eq");val old=prefs.getBoolean("shortcut_eq",true)
        val label=UiLanguage.text(target,"Shortcut hint")+" "+UiLanguage.text(target,"Ekolayzer / Equalizer")
        try{
            prefs.edit().putBoolean("shortcut_eq",true).commit()
            ActivityScenario.launch(MainActivity::class.java).use{scenario->
                scenario.onActivity{a->
                    fun find(v:android.view.View):android.view.View?{
                        if(v.contentDescription==UiLanguage.text(target,"Settings"))return v
                        if(v is android.view.ViewGroup)for(i in 0 until v.childCount)find(v.getChildAt(i))?.let{return it}
                        return null
                    }
                    val gear=find(a.findViewById(android.R.id.content))
                    assertNotNull("Settings gear",gear);gear!!.performClick()
                }
                scenario.onActivity{activity->
                    val field=MainActivity::class.java.getDeclaredField("settingsDialog").apply{isAccessible=true}
                    val dialog=field.get(activity) as android.app.AlertDialog
                    assertTrue("Settings open",dialog.isShowing)
                    val checkbox=dialog.window!!.decorView.findViewWithTag<android.widget.CheckBox>("shortcut_eq")
                    assertNotNull("Shortcut checkbox",checkbox)
                    checkbox.performClick()
                    assertTrue("Checkbox must not dismiss settings",dialog.isShowing)
                    assertFalse(checkbox.isChecked)
                    assertFalse(prefs.getBoolean("shortcut_eq",true))
                    checkbox.performClick()
                    assertTrue("Second checkbox change must keep settings open",dialog.isShowing)
                    assertTrue(checkbox.isChecked)
                    checkbox.performClick()
                    assertTrue(dialog.isShowing)
                    dialog.dismiss()
                }
                waitFor("Shortcut preference persisted"){!prefs.getBoolean("shortcut_eq",true)}
            }
        }finally{
            val edit=prefs.edit();if(had)edit.putBoolean("shortcut_eq",old)else edit.remove("shortcut_eq");edit.commit()
        }
    }
    @Test fun languageSelectorAndLauncherArtwork(){
        val old=UiLanguage.selected(target)
        try{
            UiLanguage.set(target,"tr")
            ActivityScenario.launch(MainActivity::class.java).use{scenario->
                scenario.onActivity{a->
                    val selector=a.findViewById<android.view.ViewGroup>(android.R.id.content).findViewWithTag<android.widget.Button>("tinimax_language")
                    assertNotNull("Top language selector",selector)
                    assertTrue(selector.text.toString().contains("TR"))
                    assertEquals(R.drawable.tinimax_logo,a.applicationInfo.icon)
                }
            }
        }finally{UiLanguage.set(target,old)}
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

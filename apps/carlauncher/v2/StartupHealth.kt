package com.rasaser.launcher

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Process
import android.util.Log
import java.io.File

// Local only. Does not send diagnostics, location or account data anywhere.
object StartupHealth {
    private var installed=false
    private val session=StartupSession()
    @Volatile var recovery=false
        private set
    private fun prefs(context:Context)=context.getSharedPreferences("startup_health_v40",Context.MODE_PRIVATE)

    @Synchronized fun install(context: Context) {
        if(installed) return
        installed=true
        val app=context.applicationContext
        recovery=prefs(app).getBoolean("starting",false)
        session.foreground()
        // Mark the first incomplete foreground startup before optional components initialize.
        prefs(app).edit().putBoolean("starting",session.interrupted).commit()
        val previous=Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread,error ->
            runCatching {
                synchronized(this) {
                    session.crash()
                    prefs(app).edit().putBoolean("starting",true).commit()
                }
                val text="Android API "+Build.VERSION.SDK_INT+" | "+Build.MANUFACTURER+" "+Build.MODEL+" | "+Build.SUPPORTED_ABIS.joinToString()+ "\n"+Log.getStackTraceString(error).take(24000)
                File(app.filesDir,"last_launcher_error.txt").writeText(text)
            }
            if(previous!=null) previous.uncaughtException(thread,error) else { Process.killProcess(Process.myPid()); kotlin.system.exitProcess(10) }
        }
        WeatherCache.install(app)
    }
    @Synchronized fun foreground(context:Context) {
        session.foreground()
        prefs(context).edit().putBoolean("starting",session.interrupted).apply()
    }
    @Synchronized fun background(context:Context) {
        session.background()
        prefs(context).edit().putBoolean("starting",session.interrupted).apply()
    }
    @Synchronized fun stable(context: Context) {
        session.healthy()
        prefs(context).edit().putBoolean("starting",session.interrupted).apply()
    }
    fun text(lang:String,key:String):String {
        val i=when(lang){"tr"->0;"de"->2;"es"->3;"ar"->4;"ja"->5;else->1}
        return when(key) {
            "home"->listOf("Varsayılan ana ekran","Default home app","Standard-Startseite","Inicio predeterminado","الشاشة الرئيسية الافتراضية","既定のホームアプリ")
            "diagnostics"->listOf("Cihaz hata raporu","Device error report","Gerätefehlerbericht","Informe de errores","تقرير أخطاء الجهاز","端末エラーレポート")
            "radio"->listOf("Açılışta radyoyu çal","Resume radio at launch","Radio beim Start fortsetzen","Reanudar radio al iniciar","استئناف الراديو عند التشغيل","起動時にラジオを再開")
            "on"->listOf("Açık","On","An","Activado","تشغيل","オン")
            "off"->listOf("Kapalı","Off","Aus","Desactivado","إيقاف","オフ")
            "recovery"->listOf("Uyumlu açılış · Radyo elle başlatılır","Recovery startup · Start radio manually","Sicherer Start · Radio manuell starten","Inicio de recuperación · radio manual","بدء الاسترداد · تشغيل الراديو يدويًا","回復起動・ラジオは手動再開")
            else->listOf("Açılış","Startup","Start","Inicio","التشغيل","起動")
        }[i]
    }
    fun conservative(context: Context): Boolean = runCatching {
        val manager=context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val info=ActivityManager.MemoryInfo().also { manager.getMemoryInfo(it) }
        val type=context.resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK
        val identity=(Build.MANUFACTURER+" "+Build.MODEL+" "+Build.DEVICE+" "+Build.HARDWARE).lowercase(java.util.Locale.ROOT)
        recovery || Build.VERSION.SDK_INT<=29 || !Process.is64Bit() || manager.isLowRamDevice || info.totalMem<2500000000L ||
            type==Configuration.UI_MODE_TYPE_CAR || listOf("ac8227","8227l","yt921","yt9218","ts10","ts18","uis7862","px5","px6","rk3399","fyt","headunit").any { identity.contains(it) }
    }.getOrDefault(true)
    fun report(context: Context) {
        val report=runCatching { File(context.filesDir,"last_launcher_error.txt").takeIf { it.isFile }?.readText() }.getOrNull()
        val version=runCatching { context.packageManager.getPackageInfo(context.packageName,0).versionName }.getOrNull().orEmpty()
        val details="RaSaSeR "+version+" | Android "+Build.VERSION.RELEASE+" (API "+Build.VERSION.SDK_INT+") | "+Build.MANUFACTURER+" "+Build.MODEL+" | "+Build.SUPPORTED_ABIS.joinToString()+"\nUyumlu açılış: "+conservative(context)+"\n"+(report ?: "Java hata kaydı yok. Native GPU hataları bu dosyada görünmeyebilir.")
        runCatching { context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,details),"Hata raporu")) }
    }
}

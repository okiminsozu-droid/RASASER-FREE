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
    var recovery=false
        private set
    fun install(context: Context) {
        if(installed) return
        installed=true
        WeatherCache.install(context.applicationContext)
        val prefs=context.getSharedPreferences("startup_health_v40",Context.MODE_PRIVATE)
        recovery=prefs.getBoolean("starting",false)
        prefs.edit().putBoolean("starting",true).commit()
        val previous=Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread,error ->
            runCatching {
                val text="Android API "+Build.VERSION.SDK_INT+" | "+Build.MANUFACTURER+" "+Build.MODEL+" | "+Build.SUPPORTED_ABIS.joinToString()+ "\n"+Log.getStackTraceString(error).take(24000)
                File(context.filesDir,"last_launcher_error.txt").writeText(text)
                prefs.edit().putBoolean("starting",true).commit()
            }
            if(previous!=null) previous.uncaughtException(thread,error) else { Process.killProcess(Process.myPid()); kotlin.system.exitProcess(10) }
        }
    }
    fun stable(context: Context) {
        context.getSharedPreferences("startup_health_v40",Context.MODE_PRIVATE).edit().putBoolean("starting",false).apply()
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
        val details="RaSaSeR V5.11 | Android "+Build.VERSION.RELEASE+" (API "+Build.VERSION.SDK_INT+") | "+Build.MANUFACTURER+" "+Build.MODEL+" | "+Build.SUPPORTED_ABIS.joinToString()+"\nUyumlu açılış: "+conservative(context)+"\n"+(report ?: "Java hata kaydı yok. Native GPU hataları bu dosyada görünmeyebilir.")
        runCatching { context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,details),"Hata raporu")) }
    }
}

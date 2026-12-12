package com.rasaser.launcher

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.AtomicFile
import org.json.JSONObject
import java.io.File
import java.io.IOException
import kotlin.math.abs

// A single local weather response; never pretend that cached data is live.
// Only use it near the original coordinates and for at most 24 hours.
object WeatherCache {
    private var context: Context?=null
    @Volatile private var lastCached=false
    @Volatile private var lastAt=0L
    fun install(ctx:Context) { context=ctx.applicationContext }
    fun isWeather(url:String):Boolean = runCatching {
        val uri=Uri.parse(url)
        uri.scheme=="https" && uri.host=="api.open-meteo.com" && uri.path=="/v1/forecast"
    }.getOrDefault(false)
    private fun coords(url:String):Pair<Double,Double>? = runCatching {
        val uri=Uri.parse(url)
        val lat=uri.getQueryParameter("latitude")!!.toDouble()
        val lon=uri.getQueryParameter("longitude")!!.toDouble()
        if(lat.isFinite() && lon.isFinite() && lat in -90.0..90.0 && lon in -180.0..180.0) lat to lon else null
    }.getOrNull()
    private fun online(ctx:Context):Boolean=runCatching {
        val cm=ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)==true
    }.getOrDefault(false)
    private fun valid(body:String):Boolean=runCatching {
        val o=JSONObject(body)
        !o.optBoolean("error") && (o.optJSONObject("current_weather")!=null || o.optJSONObject("current")!=null)
    }.getOrDefault(false)
    @Synchronized fun get(url:String, load:()->String):String {
        val ctx=context ?: return load()
        val file=AtomicFile(File(ctx.filesDir,"weather_last_valid_v44.json"))
        val point=coords(url) ?: return load()
        if(online(ctx)) {
            try {
                val body=load()
                if(!valid(body)) throw IOException("Invalid weather response")
                lastAt=System.currentTimeMillis()
                lastCached=false
                runCatching {
                    val record=JSONObject().put("lat",point.first).put("lon",point.second).put("at",lastAt).put("body",body)
                    val out=file.startWrite()
                    try { out.write(record.toString().toByteArray(Charsets.UTF_8)); file.finishWrite(out) }
                    catch(e:Exception) { file.failWrite(out); throw e }
                }
                return body
            } catch(e:Exception) { /* Try the last valid local observation. */ }
        }
        val record=runCatching { JSONObject(String(file.readFully(),Charsets.UTF_8)) }.getOrNull()
        val now=System.currentTimeMillis()
        if(record!=null) {
            val at=record.optLong("at")
            val body=record.optString("body")
            if(now-at in 0L..86400000L && abs(point.first-record.optDouble("lat"))<=.10 && abs(point.second-record.optDouble("lon"))<=.10 && valid(body)) {
                lastAt=at; lastCached=true; return body
            }
        }
        lastCached=true
        throw IOException("No valid cached weather for this location")
    }
    data class Observation(val temperature:Double,val code:Int,val cached:Boolean)
    fun observation(lat:Double,lon:Double,online:Boolean):Observation?=runCatching {
        val ctx=context ?: return null
        val file=AtomicFile(File(ctx.filesDir,"weather_last_valid_v44.json"))
        val record=JSONObject(String(file.readFully(),Charsets.UTF_8))
        val age=System.currentTimeMillis()-record.optLong("at")
        if(age !in 0L..86400000L || abs(lat-record.optDouble("lat"))>.10 || abs(lon-record.optDouble("lon"))>.10) return null
        val body=JSONObject(record.getString("body"))
        val current=body.optJSONObject("current_weather") ?: body.optJSONObject("current") ?: return null
        val temp=current.optDouble("temperature",current.optDouble("temperature_2m"))
        if(!temp.isFinite()) return null
        Observation(temp,current.optInt("weathercode",current.optInt("weather_code",-1)),!online || age>1800000L || lastCached)
    }.getOrNull()
    fun badge(lang:String,online:Boolean):String {
        if(!lastCached && online && lastAt>0L && System.currentTimeMillis()-lastAt in 0L..1800000L) return ""
        val label=when(lang) { "tr"->"Kayıtlı"; "de"->"Gespeichert"; "es"->"Guardado"; "ar"->"محفوظ"; "ja"->"保存済み"; else->"Cached" }
        return " · "+label
    }
}

package com.rasaser.free.tinimax

import android.content.Context
import org.json.JSONObject
import kotlin.math.ln

class SoundProfile(context:Context) {
    private val prefs=context.getSharedPreferences("sound_profiles",Context.MODE_PRIVATE)
    var enabled=prefs.getBoolean("enabled",false)
    var gains=decode(prefs.getString("gains",null))
    var bass=prefs.getInt("bass",0).coerceIn(0,100)
    var treble=prefs.getInt("treble",0).coerceIn(-6,6)
    var spatial=prefs.getInt("spatial",0).coerceIn(0,100)
    fun persist(){
        prefs.edit().putBoolean("enabled",enabled).putString("gains",gains.joinToString(","))
            .putInt("bass",bass).putInt("treble",treble).putInt("spatial",spatial).apply()
    }
    fun save(name:String){
        val key=name.trim().take(60);if(key.isBlank())return
        val obj=custom();obj.put(key,JSONObject().put("gains",gains.joinToString(",")).put("bass",bass).put("treble",treble).put("spatial",spatial))
        prefs.edit().putString("custom",obj.toString()).apply()
    }
    fun customNames():List<String> = custom().keys().asSequence().sorted().toList()
    fun delete(name:String){val obj=custom();obj.remove(name);prefs.edit().putString("custom",obj.toString()).apply()}
    fun load(name:String){
        val item=custom().optJSONObject(name)?:return
        gains=decode(item.optString("gains"));bass=item.optInt("bass").coerceIn(0,100)
        treble=item.optInt("treble").coerceIn(-6,6);spatial=item.optInt("spatial").coerceIn(0,100)
        enabled=true;persist()
    }
    fun preset(name:String){
        gains=(PRESETS[name]?:PRESETS.getValue("Flat")).copyOf()
        bass=0;treble=0;spatial=0;enabled=true;persist()
    }
    fun gainAt(hz:Float,includeBass:Boolean):Float{
        val base=interpolate(hz,gains)
        val low=if(includeBass)bass/100f*6f*(1f-(hz/300f)).coerceIn(0f,1f) else 0f
        val high=treble*(hz/6000f).coerceIn(0f,1f)
        return (base+low+high).coerceIn(-15f,15f)
    }
    private fun custom()=runCatching{JSONObject(prefs.getString("custom","{}").orEmpty())}.getOrElse{JSONObject()}
    private fun decode(value:String?):FloatArray{
        val split=value?.split(",").orEmpty()
        return FloatArray(10){i->split.getOrNull(i)?.toFloatOrNull()?.takeIf{it.isFinite()}?.coerceIn(-12f,12f)?:0f}
    }
    companion object{
        val FREQUENCIES=floatArrayOf(31f,63f,125f,250f,500f,1000f,2000f,4000f,8000f,16000f)
        val PRESETS=linkedMapOf(
            "Flat" to floatArrayOf(0f,0f,0f,0f,0f,0f,0f,0f,0f,0f),
            "Rock" to floatArrayOf(5f,4f,3f,0f,-2f,-1f,2f,4f,5f,4f),
            "Pop" to floatArrayOf(-1f,1f,3f,4f,3f,1f,-1f,-1f,1f,2f),
            "Jazz" to floatArrayOf(3f,2f,1f,2f,-2f,-2f,0f,2f,3f,4f),
            "Classical" to floatArrayOf(4f,3f,2f,0f,-1f,-1f,0f,2f,3f,4f),
            "Bass" to floatArrayOf(7f,6f,5f,3f,1f,0f,0f,0f,0f,0f),
            "Vocal" to floatArrayOf(-3f,-2f,-1f,1f,3f,4f,4f,2f,0f,-1f),
            "Cinema" to floatArrayOf(4f,4f,2f,-1f,0f,2f,3f,3f,2f,1f),
            "Electronic" to floatArrayOf(5f,4f,1f,0f,-2f,2f,1f,3f,4f,5f)
        )
        fun interpolate(hz:Float,values:FloatArray):Float{
            if(hz<=FREQUENCIES.first())return values.first()
            if(hz>=FREQUENCIES.last())return values.last()
            val high=FREQUENCIES.indexOfFirst{it>=hz};val low=high-1
            val t=(ln(hz)-ln(FREQUENCIES[low]))/(ln(FREQUENCIES[high])-ln(FREQUENCIES[low]))
            return values[low]+(values[high]-values[low])*t
        }
    }
}

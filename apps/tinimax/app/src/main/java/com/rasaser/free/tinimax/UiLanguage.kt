package com.rasaser.free.tinimax

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

object UiLanguage {
    val codes=listOf("tr","en","de","es","ar","ja")
    val names=listOf("Türkçe","English","Deutsch","Español","العربية","日本語")
    @Volatile private var catalogue:Map<String,List<String>>?=null
    private fun prefs(c:Context)=c.getSharedPreferences("ui_language",Context.MODE_PRIVATE)
    fun selected(c:Context)=prefs(c).getString("selected","")?.takeIf{it in codes}.orEmpty()
    fun code(c:Context):String=selected(c).ifEmpty{
        android.content.res.Resources.getSystem().configuration.locales[0].language.takeIf{it in codes}?:"en"
    }
    fun set(c:Context,code:String){require(code.isEmpty()||code in codes);prefs(c).edit().putString("selected",code).apply()}
    fun localized(c:Context):Context{
        val locale=Locale.forLanguageTag(code(c))
        val config=Configuration(c.resources.configuration)
        config.setLocale(locale);config.setLayoutDirection(locale)
        return c.createConfigurationContext(config)
    }
    private fun data(c:Context):Map<String,List<String>>{
        catalogue?.let{return it}
        return synchronized(this){
            catalogue?:c.assets.open("ui_languages.tsv").bufferedReader(Charsets.UTF_8).useLines{lines->
                lines.filter{it.isNotBlank()}.map{it.split('|')}.filter{it.size==7}.associate{it[0] to it.drop(1)}
            }.also{catalogue=it}
        }
    }
    fun text(c:Context,key:String):String{
        val values=runCatching{data(c)[key]}.getOrNull()?:return key
        return values[codes.indexOf(code(c)).coerceAtLeast(0)].ifBlank{values[1]}
    }
}

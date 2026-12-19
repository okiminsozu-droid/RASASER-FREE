package com.rasaser.launcher

object StartupRules {
    fun warmupMillis(conservative:Boolean,recovery:Boolean):Long =
        if(recovery) 4500L else if(conservative) 3500L else 2500L
    const val HEALTHY_FOREGROUND_MILLIS=18000L
    fun savedStream(url:String?):Boolean =
        url?.let { it.startsWith("https://",true) || it.startsWith("http://",true) } == true
    fun autoResume(requested:Boolean,recovery:Boolean,url:String?):Boolean =
        requested && !recovery && savedStream(url)
}

/** Persist only an unclean startup or a recorded exception, not a normal stop. */
class StartupSession {
    enum class Phase { COLD, WARMING, BACKGROUND, HEALTHY, CRASHED }
    var phase=Phase.COLD
        private set
    val interrupted:Boolean get() = phase==Phase.WARMING || phase==Phase.CRASHED
    fun foreground() {
        if(phase==Phase.COLD || phase==Phase.BACKGROUND) phase=Phase.WARMING
    }
    fun background() {
        if(phase==Phase.WARMING) phase=Phase.BACKGROUND
    }
    fun healthy() {
        if(phase==Phase.WARMING) phase=Phase.HEALTHY
    }
    fun crash() { phase=Phase.CRASHED }
}

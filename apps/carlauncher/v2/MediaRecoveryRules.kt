package com.rasaser.launcher

object MediaRecoveryRules {
    const val MAX_RETRIES=3
    const val STABLE_MILLIS=30000L
    enum class LinkAction { NONE, WAIT_OFFLINE, RECONNECT }
    fun linkAction(wanted:Boolean,online:Boolean,previousOnline:Boolean,networkChanged:Boolean,playing:Boolean):LinkAction =
        when {
            !wanted -> LinkAction.NONE
            !online -> LinkAction.WAIT_OFFLINE
            !previousOnline -> LinkAction.RECONNECT
            networkChanged && !playing -> LinkAction.RECONNECT
            else -> LinkAction.NONE
        }
    fun radioDelay(retry:Int):Long=25000L+retry.coerceIn(0,MAX_RETRIES)*5000L
    fun tvDelay(retry:Int):Long=2500L*retry.coerceIn(1,MAX_RETRIES)
    fun canRetry(retry:Int):Boolean=retry in 0 until MAX_RETRIES
    fun nextFailure(failure:Int):Int=(failure.coerceIn(0,MAX_RETRIES)+1)
    fun offlineLabel(lang:String):String=when(lang) {
        "tr"->"İnternet bekleniyor";"de"->"Warte auf Internet";"es"->"Esperando conexión";"ar"->"بانتظار الإنترنت";"ja"->"接続待機中";else->"Waiting for internet"
    }
}

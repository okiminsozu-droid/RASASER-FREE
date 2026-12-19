package com.rasaser.launcher

fun main() {
    val none=MediaRecoveryRules.LinkAction.NONE
    val wait=MediaRecoveryRules.LinkAction.WAIT_OFFLINE
    val reconnect=MediaRecoveryRules.LinkAction.RECONNECT
    check(MediaRecoveryRules.linkAction(false,true,false,true,false)==none)
    check(MediaRecoveryRules.linkAction(true,false,true,true,false)==wait)
    check(MediaRecoveryRules.linkAction(true,true,false,true,false)==reconnect)
    check(MediaRecoveryRules.linkAction(true,true,true,true,true)==none)
    check(MediaRecoveryRules.linkAction(true,true,true,true,false)==reconnect)
    check(MediaRecoveryRules.linkAction(true,true,true,false,false)==none)
    check(MediaRecoveryRules.canRetry(0) && MediaRecoveryRules.canRetry(2))
    check(!MediaRecoveryRules.canRetry(3))
    check(MediaRecoveryRules.nextFailure(50)==4)
    check(MediaRecoveryRules.radioDelay(99)==40000L)
    check(MediaRecoveryRules.tvDelay(99)==7500L)
    println("Media connection recovery rules OK")
}

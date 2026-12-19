package com.rasaser.launcher

fun main() {
    val session=StartupSession()
    check(!session.interrupted)
    session.foreground(); check(session.interrupted)
    session.background(); check(!session.interrupted)
    session.healthy(); check(session.phase==StartupSession.Phase.BACKGROUND)
    session.foreground(); check(session.interrupted)
    session.healthy(); check(!session.interrupted)
    session.background();session.foreground();check(!session.interrupted)
    session.crash();check(session.interrupted)
    session.background();session.healthy();check(session.interrupted)
    check(StartupRules.warmupMillis(true,true)>StartupRules.warmupMillis(false,false))
    check(StartupRules.autoResume(true,false,"https://example.org/stream"))
    check(!StartupRules.autoResume(true,true,"https://example.org/stream"))
    check(!StartupRules.autoResume(false,false,"https://example.org/stream"))
    check(!StartupRules.autoResume(true,false,"file:///stream"))
    println("Startup lifecycle and guarded radio restore rules OK")
}

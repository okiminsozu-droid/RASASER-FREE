package com.rasaser.launcher

fun main() {
    check(ProjectionReceiverRules.suggested("ZLink 5","com.example.zlink"))
    check(ProjectionReceiverRules.suggested("Car Play","com.vendor.receiver"))
    check(!ProjectionReceiverRules.suggested("Music Player","com.vendor.music"))
    check(!ProjectionReceiverRules.eligible("com.rasaser.launcher","com.rasaser.launcher"))
    check(!ProjectionReceiverRules.eligible("com.google.android.projection.gearhead","com.rasaser.launcher"))
    check(ProjectionReceiverRules.eligible("com.vendor.receiver","com.rasaser.launcher"))
    check(!ProjectionReceiverRules.eligible("","com.rasaser.launcher"))
    println("Projection receiver selection rules OK")
}

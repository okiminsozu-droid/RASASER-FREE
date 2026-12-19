package com.rasaser.launcher

import java.util.Locale

/** Name hints are only suggestions, never proof of projection support. */
object ProjectionReceiverRules {
    private val receiverHints=listOf("zlink","tlink","carlink","autokit","carplay","androidauto","hicar","autolink")
    fun eligible(packageName:String, ownPackage:String):Boolean =
        packageName.isNotBlank() && packageName!=ownPackage &&
            packageName!="com.google.android.projection.gearhead"
    fun suggested(label:String,packageName:String):Boolean {
        val value=(label+" "+packageName).lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }
        return receiverHints.any { value.contains(it) }
    }
}

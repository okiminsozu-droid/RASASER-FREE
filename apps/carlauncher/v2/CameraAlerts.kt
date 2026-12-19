package com.rasaser.launcher

import android.content.Context

// Legacy layout ABI only. No radar location acquisition or alerting is implemented.
data class CameraPoint(val id:Long,val latitude:Double,val longitude:Double)
class CameraVoice(@Suppress("UNUSED_PARAMETER") context:Context){
    fun stop()=Unit
}

package com.kajo.myoutube

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class MediaActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = when (intent?.action) {
            PlaybackKeepAliveService.ACTION_MEDIA_PLAY -> PlaybackKeepAliveService.ACTION_MEDIA_PLAY
            PlaybackKeepAliveService.ACTION_MEDIA_PAUSE -> PlaybackKeepAliveService.ACTION_MEDIA_PAUSE
            else -> return
        }
        context.sendBroadcast(Intent(action).setPackage(context.packageName))
    }
}

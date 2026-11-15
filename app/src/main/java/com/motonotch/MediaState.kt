package com.motonotch

import android.content.ComponentName
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService

/** Holds the currently active media session, filled by [MediaListener]. */
object MediaState {
    @Volatile var controller: MediaController? = null

    fun title(): String = controller?.metadata?.getString(android.media.MediaMetadata.METADATA_KEY_TITLE) ?: ""
    fun artist(): String = controller?.metadata?.getString(android.media.MediaMetadata.METADATA_KEY_ARTIST) ?: ""
    fun playing(): Boolean = controller?.playbackState?.state == PlaybackState.STATE_PLAYING
}

class MediaListener : NotificationListenerService() {
    private var msm: MediaSessionManager? = null
    private val component by lazy { ComponentName(this, MediaListener::class.java) }
    private val listener = MediaSessionManager.OnActiveSessionsChangedListener { list -> pick(list) }

    private fun pick(list: List<MediaController>?) {
        MediaState.controller =
            list?.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: list?.firstOrNull()
    }

    override fun onListenerConnected() {
        val m = getSystemService(MediaSessionManager::class.java)
        msm = m
        try {
            m.addOnActiveSessionsChangedListener(listener, component)
            pick(m.getActiveSessions(component))
        } catch (e: SecurityException) {
            MediaState.controller = null
        }
    }

    override fun onListenerDisconnected() {
        msm?.removeOnActiveSessionsChangedListener(listener)
        MediaState.controller = null
    }
}

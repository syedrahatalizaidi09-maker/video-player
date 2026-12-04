package com.myplayer.app

import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

/**
 * App band (minimise) ho to bhi music chalta rahe,
 * aur notification / lock screen par play-pause-next ke buttons aayein.
 */
class PlaybackService : MediaSessionService() {

    private var session: MediaSession? = null

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        val openApp = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val s = MediaSession.Builder(this, PlayerHolder.get(this))
            .setSessionActivity(openApp)
            .build()
        session = s
        addSession(s)   // notification bina kisi controller ke bhi dikhe
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    /** App recent se hata di aur kuch chal nahi raha: service band. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        session?.run {
            removeSession(this)
            release()
        }
        session = null
        // Player app ke paas hi rehta hai (screen dobara khulne par wahi kaam aata hai)
        PlayerHolder.get(this).pause()
        super.onDestroy()
    }
}

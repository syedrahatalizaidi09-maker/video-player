package com.myplayer.app

import android.content.Context
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import com.myplayer.app.data.Media

/**
 * Poori app ka EK player (video aur music dono).
 *
 * Sab se zaroori baat: yeh Android se "audio focus" NAHI maangta.
 * Is liye jab yeh chalta hai to Chrome / YouTube waghera ruk-te nahi,
 * dono awaazein ek saath chalti hain (Windows ki tarah).
 */
object PlayerHolder {

    private var player: ExoPlayer? = null

    private val attributes = AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
        .build()

    /** true = dusri apps ke saath chalo (default). false = dusri apps ko rok do. */
    fun applyMixSetting(mixWithOthers: Boolean) {
        player?.setAudioAttributes(attributes, !mixWithOthers)
    }

    @OptIn(UnstableApi::class)
    fun get(context: Context): ExoPlayer {
        player?.let { return it }
        val app = context.applicationContext
        val renderers = DefaultRenderersFactory(app)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            .setEnableDecoderFallback(true)
        val extractors = DefaultExtractorsFactory().setConstantBitrateSeekingEnabled(true)
        val mix = app.getSharedPreferences("player", Context.MODE_PRIVATE).getBoolean("mix", true)
        return ExoPlayer.Builder(app, renderers)
            .setMediaSourceFactory(DefaultMediaSourceFactory(app, extractors))
            .setAudioAttributes(attributes, !mix)   // handleAudioFocus = false -> dusri apps nahi rukti
            .setHandleAudioBecomingNoisy(true)      // headphone nikle to ruk jaye
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
            .also { player = it }
    }

    /** List chalao (agli/pichli ke liye poori list player mein jati hai). */
    fun playList(context: Context, items: List<Media>, index: Int) {
        val p = get(context)
        p.setMediaItems(items.map { it.toMediaItem() }, index.coerceIn(0, (items.size - 1).coerceAtLeast(0)), 0L)
        p.prepare()
        p.playWhenReady = true
        startService(context)
    }

    /** Kisi dusri app se aayi file. */
    fun playUri(context: Context, uri: android.net.Uri, title: String, isAudio: Boolean) {
        val p = get(context)
        p.setMediaItem(
            MediaItem.Builder()
                .setUri(uri)
                .setMediaId(if (isAudio) "ext:audio" else "ext:video")
                .setMediaMetadata(MediaMetadata.Builder().setTitle(title).build())
                .build()
        )
        p.prepare()
        p.playWhenReady = true
        startService(context)
    }

    /** Background music aur notification ke liye service. */
    private fun startService(context: Context) {
        // App screen par hai, is liye seedha startService theek hai.
        // Gaana chalte hi Media3 khud isay "foreground" (notification wala) bana deta hai.
        runCatching { context.startService(Intent(context, PlaybackService::class.java)) }
    }

    fun release() {
        player?.release()
        player = null
    }
}

fun Media.toMediaItem(): MediaItem =
    MediaItem.Builder()
        .setUri(uri)
        .setMediaId((if (isVideo) "v" else "a") + id)   // "a..." = audio, "v..." = video
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist.ifBlank { null })
                .setAlbumTitle(folder)
                .build()
        )
        .build()

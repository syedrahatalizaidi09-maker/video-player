package com.myplayer.app

import android.app.Application
import android.content.Context
import android.os.Build
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

class PlayerApplication : Application(), ImageLoaderFactory {

    override fun onCreate() {
        super.onCreate()
        // Crash ho to report file mein likho; agli dafa app dikhati hai (Copy / Share)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
                crashFile(this).writeText(
                    "App: Video Player\n" +
                        "Phone: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})\n" +
                        "Thread: ${thread.name}\n\n" + trace
                )
            }
            previous?.uncaughtException(thread, error)
        }
    }

    /** Video thumbnails ke liye. */
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .components { add(VideoFrameDecoder.Factory()) }
            .crossfade(true)
            .build()

    companion object {
        fun crashFile(context: Context): File = File(context.filesDir, "last_crash.txt")
    }
}

package com.example.down_any_media

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL

/** One successful initialization per application process. The upstream library
 * reuses versioned, extracted Python and FFmpeg files across process deaths. */
internal object EngineRuntime {
    private var ytReady = false
    private var ffmpegReady = false

    @Synchronized
    fun initialize(context: Context, progress: ((Double?, String) -> Unit)? = null) {
        val started = SystemClock.elapsedRealtime()
        if (!ytReady) {
            progress?.invoke(0.15, "Preparing Python and yt-dlp…")
            YoutubeDL.getInstance().init(context.applicationContext)
            ytReady = true
        }
        if (!ffmpegReady) {
            progress?.invoke(0.55, "Preparing FFmpeg libraries…")
            try {
                FFmpeg.getInstance().init(context.applicationContext)
                ffmpegReady = true
            } catch (error: Exception) {
                Log.w("DAMStartup", "FFmpeg initialization will be retried", error)
            }
        }
        Log.i("DAMStartup", "runtime_init_ms=${SystemClock.elapsedRealtime() - started}")
    }
}

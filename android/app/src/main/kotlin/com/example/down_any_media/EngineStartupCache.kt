package com.example.down_any_media

import android.content.Context
import android.os.Build
import java.io.File

/** Successful probe results only. Extracted packages remain in noBackupFilesDir. */
internal class EngineStartupCache(private val context: Context) {
    private val prefs = context.getSharedPreferences("engine_startup_v1", Context.MODE_PRIVATE)

    data class Probe(val version: String, val message: String)

    private fun signature(executable: File): String? {
        val packageDir = File(context.noBackupFilesDir, "youtubedl-android/packages/ffmpeg/usr/lib")
        val files = listOf(
            executable,
            File(context.applicationInfo.nativeLibraryDir, "libffmpeg.zip.so"),
            File(packageDir, "libavcodec.so"),
            File(packageDir, "libavformat.so"),
            File(packageDir, "libavutil.so"),
        )
        if (files.any { !it.isFile || it.length() <= 0 }) return null
        return (listOf(Build.FINGERPRINT, Build.SUPPORTED_ABIS.joinToString(",")) +
            files.map { "${it.absolutePath}:${it.length()}:${it.lastModified()}" }
        ).joinToString("|")
    }

    fun read(executable: File): Probe? {
        if (!executable.canExecute()) return null
        val key = signature(executable) ?: return null
        if (prefs.getString("ffmpeg_signature", null) != key) return null
        val version = prefs.getString("ffmpeg_version", null) ?: return null
        val message = prefs.getString("ffmpeg_message", null) ?: return null
        return Probe(version, message)
    }

    fun save(executable: File, version: String, message: String) {
        val key = signature(executable) ?: return
        prefs.edit().putString("ffmpeg_signature", key)
            .putString("ffmpeg_version", version)
            .putString("ffmpeg_message", message).apply()
    }

    fun invalidate() {
        prefs.edit().remove("ffmpeg_signature").remove("ffmpeg_version")
            .remove("ffmpeg_message").apply()
    }

    fun updateDue(): Boolean {
        val now = System.currentTimeMillis()
        val last = prefs.getLong("last_update_attempt", 0L)
        val successful = prefs.getBoolean("last_update_success", false)
        val interval = if (successful) 24L * 60 * 60 * 1000 else 60L * 60 * 1000
        return last <= 0 || now < last || now - last >= interval
    }

    fun recordUpdate(success: Boolean) {
        prefs.edit().putLong("last_update_attempt", System.currentTimeMillis())
            .putBoolean("last_update_success", success).apply()
    }

    fun updateLabel(): String = when {
        prefs.getLong("last_update_attempt", 0L) == 0L -> "Not checked; updates on demand"
        updateDue() -> "Update check due"
        prefs.getBoolean("last_update_success", false) -> "Recently checked"
        else -> "Using installed engine; update retry scheduled on demand"
    }
}

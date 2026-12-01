package com.example.down_any_media

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

/**
 * Public Pinterest-video fallback. The upstream yt-dlp Pinterest extractor may receive
 * HTTP 403/404 from PinResource even while this public endpoint accepts a request
 * with source_url, context and the current pin handler.
 *
 * No credentials/cookies or unofficial server are required. If the public endpoint
 * stops working, callers fall back to the normal yt-dlp engine.
 */
internal data class PinterestMedia(
    val id: String,
    val title: String,
    val url: String,
)

internal object PinterestMediaResolver {
    private const val userAgent =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
    private val pinPattern = Regex("/pin/(?:[^/]*--)?(\\d+)")
    private val fullPinIdPattern = Regex("^\\d+$")

    fun isPinterestUrl(rawUrl: String): Boolean {
        val host = runCatching { URI(rawUrl).host?.lowercase(Locale.ROOT) }.getOrNull() ?: return false
        return host == "pin.it" || host == "pinterest.com" || host.endsWith(".pinterest.com")
    }

    fun resolve(rawUrl: String): PinterestMedia? {
        if (!isPinterestUrl(rawUrl)) return null
        val pinId = pinIdFromUrl(rawUrl) ?: return null
        return runCatching {
            val options = JSONObject()
                .put("id", pinId)
                .put("field_set_key", "detailed")
            val data = JSONObject()
                .put("options", options)
                .put("context", JSONObject())
            val endpoint = "https://www.pinterest.com/resource/PinResource/get/" +
                "?source_url=" + URLEncoder.encode("/pin/$pinId/", "UTF-8") +
                "&data=" + URLEncoder.encode(data.toString(), "UTF-8")
            val connection = URL(endpoint).openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "GET"
                connection.connectTimeout = 10_000
                connection.readTimeout = 12_000
                connection.setRequestProperty("User-Agent", userAgent)
                connection.setRequestProperty("Accept", "application/json")
                connection.setRequestProperty("Accept-Language", "en-US,en;q=0.9")
                connection.setRequestProperty("X-Pinterest-PWS-Handler", "www/[username]/pin.js")
                connection.setRequestProperty("Referer", "https://www.pinterest.com/pin/$pinId/")
                if (connection.responseCode != HttpURLConnection.HTTP_OK) return null
                val json = connection.inputStream.bufferedReader().use { it.readText() }
                val response = JSONObject(json).optJSONObject("resource_response")
                if (response?.optString("status") != "success") return null
                val pin = response.optJSONObject("data") ?: return null
                val mediaUrl = bestVideoUrl(pin) ?: return null
                val title = (pin.optString("title").ifBlank {
                    pin.optString("grid_title")
                }).ifBlank { "Pinterest video $pinId" }
                PinterestMedia(pinId, title, mediaUrl)
            } finally {
                connection.disconnect()
            }
        }.getOrNull()
    }

    private fun pinIdFromUrl(url: String): String? {
        val directId = runCatching { URI(url).path }.getOrNull()
            ?.let { pinPattern.find(it)?.groupValues?.getOrNull(1) }
        if (directId != null && fullPinIdPattern.matches(directId)) return directId
        // Pinterest's pin.it links resolve to a canonical /pin/{id}/ path.
        if (runCatching { URI(url).host?.lowercase(Locale.ROOT) }.getOrNull() != "pin.it") return null
        return runCatching {
            val connection = URL(url).openConnection() as HttpURLConnection
            try {
                connection.instanceFollowRedirects = true
                connection.connectTimeout = 8_000
                connection.readTimeout = 8_000
                connection.setRequestProperty("User-Agent", userAgent)
                connection.responseCode
                val finalUrl = connection.url.toString()
                if (!isPinterestUrl(finalUrl)) return null
                pinPattern.find(URI(finalUrl).path)?.groupValues?.getOrNull(1)
            } finally {
                connection.disconnect()
            }
        }.getOrNull()
    }

    private fun bestVideoUrl(pin: JSONObject): String? {
        val candidates = mutableListOf<Pair<Int, String>>()
        fun walk(value: Any?, depth: Int) {
            if (depth > 8) return
            when (value) {
                is JSONObject -> {
                    val videoLists = listOf("video_list", "videoList", "videoUrls")
                    for (listName in videoLists) {
                        val list = value.optJSONObject(listName) ?: continue
                        val names = list.keys()
                        while (names.hasNext()) {
                            val key = names.next()
                            val format = list.optJSONObject(key) ?: continue
                            val mediaUrl = format.optString("url")
                            val uri = runCatching { URI(mediaUrl) }.getOrNull() ?: continue
                            val host = uri.host?.lowercase(Locale.ROOT) ?: continue
                            if (uri.scheme != "https" || !(host == "pinimg.com" || host.endsWith(".pinimg.com"))) continue
                            val path = uri.path?.lowercase(Locale.ROOT).orEmpty()
                            if (!path.endsWith(".mp4") && !path.endsWith(".m3u8")) continue
                            val resolution = format.optInt("height").takeIf { it > 0 }
                                ?: Regex("(\\d{3,4})[pP]").find(key)?.groupValues?.getOrNull(1)?.toIntOrNull()
                                ?: 0
                            val score = (if (path.endsWith(".mp4")) 100_000 else 0) + resolution
                            candidates.add(score to mediaUrl)
                        }
                    }
                    val keys = value.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        if (key !in videoLists) walk(value.opt(key), depth + 1)
                    }
                }
                is JSONArray -> for (index in 0 until value.length()) walk(value.opt(index), depth + 1)
            }
        }
        walk(pin, 0)
        return candidates.maxByOrNull { it.first }?.second
    }
}

package com.nexora.music

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class AudiusTrack(val id: String, val title: String, val artist: String, val streamUrl: String)

suspend fun searchAudiusTracks(query: String): List<AudiusTrack> = withContext(Dispatchers.IO) {
    val encoded = URLEncoder.encode(query, "UTF-8")
    val url = URL("https://discoveryprovider.audius.co/v1/tracks/search?query=" + encoded + "&app_name=NEXORA_MUSIC&limit=25")
    val connection = url.openConnection() as HttpURLConnection
    connection.requestMethod = "GET"
    connection.connectTimeout = 15000
    connection.readTimeout = 20000
    try {
        if (connection.responseCode !in 200..299) throw IllegalStateException("Audius request failed")
        val json = connection.inputStream.bufferedReader().use { it.readText() }
        val data = JSONObject(json).optJSONArray("data") ?: return@withContext emptyList()
        buildList {
            for (index in 0 until data.length()) {
                val item = data.optJSONObject(index) ?: continue
                val id = item.optString("id")
                val title = item.optString("title").trim()
                val artist = item.optJSONObject("user")?.optString("name") ?: "Неизвестный исполнитель"
                if (id.isNotBlank() && title.isNotBlank()) {
                    val stream = "https://discoveryprovider.audius.co/v1/tracks/" + id + "/stream?app_name=NEXORA_MUSIC"
                    add(AudiusTrack(id, title, artist, stream))
                }
            }
        }
    } finally {
        connection.disconnect()
    }
}
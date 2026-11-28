package `in`.melo.data.youtube

import org.json.JSONObject

/** Muxed formats (picture and sound in one progressive file): 720p (itag 22) first, then 360p (itag 18). */
internal fun videoFormats(response: JSONObject): List<YouTubeFormat> {
    val formats = response.optJSONObject("streamingData")?.optJSONArray("formats") ?: return emptyList()
    return (0 until formats.length()).mapNotNull { formats.optJSONObject(it) }
        .filter { it.optString("mimeType").startsWith("video/") && it.optInt("itag") in MUXED_ITAGS }
        .map { format ->
            YouTubeFormat(
                itag = format.optInt("itag"), url = format.optString("url").takeIf(String::isNotBlank),
                signatureCipher = format.optString("signatureCipher").takeIf(String::isNotBlank) ?: format.optString("cipher").takeIf(String::isNotBlank),
                mimeType = format.optString("mimeType"), bitrate = format.optLong("bitrate"),
                contentLength = format.optString("contentLength").toLongOrNull() ?: -1, sampleRate = 0,
            )
        }
        .sortedBy { it.itag != 22 }
}

private val MUXED_ITAGS = setOf(22, 18)

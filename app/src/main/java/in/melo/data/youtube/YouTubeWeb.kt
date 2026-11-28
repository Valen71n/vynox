package `in`.melo.data.youtube

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.Locale

/** One video of a YouTube list (search results, related videos). */
data class YouTubeVideoItem(
    val id: String,
    val title: String,
    val channel: String,
    val duration: String?,
    val views: String?,
) {
    val thumbnail: String get() = "https://i.ytimg.com/vi/$id/mqdefault.jpg"
}

/** The video page of [YouTubeWeb.watch]: the title and channel of the video, and what YouTube suggests after it. */
data class YouTubeWatchPage(val title: String?, val channel: String?, val related: List<YouTubeVideoItem>)

/**
 * YouTube (not YouTube Music) through the anonymous InnerTube endpoints of www.youtube.com, for
 * the video tab. Every call blocks: run it on an IO thread.
 */
object YouTubeWeb {
    private val JSON = "application/json".toMediaType()

    fun search(query: String): List<YouTubeVideoItem> =
        videos(call("search", JSONObject().put("query", query)))

    fun watch(videoId: String): YouTubeWatchPage {
        val response = call("next", JSONObject().put("videoId", videoId))
        val primary = find(response, "videoPrimaryInfoRenderer").firstOrNull()
        val owner = find(response, "videoOwnerRenderer").firstOrNull()
        return YouTubeWatchPage(
            title = primary?.optJSONObject("title")?.let(::text),
            channel = owner?.optJSONObject("title")?.let(::text),
            related = videos(response).filter { it.id != videoId },
        )
    }

    private fun call(endpoint: String, payload: JSONObject): JSONObject {
        val client = YouTubeClient.WEB
        val language = Locale.getDefault().language.ifBlank { "en" }
        payload.put("context", JSONObject().put("client", JSONObject()
            .put("clientName", client.clientName).put("clientVersion", client.clientVersion)
            .put("hl", language).put("gl", Locale.getDefault().country.ifBlank { "US" })))
        val request = Request.Builder().url("https://www.youtube.com/youtubei/v1/$endpoint?prettyPrint=false")
            .header("User-Agent", client.userAgent)
            .header("X-YouTube-Client-Name", client.clientNumber)
            .header("X-YouTube-Client-Version", client.clientVersion)
            .header("Origin", "https://www.youtube.com")
            .post(payload.toString().toRequestBody(JSON)).build()
        return YouTubeMusic.http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("YouTube answered ${response.code}.")
            JSONObject(response.body?.string().orEmpty())
        }
    }
}

/** Every video of [response], in page order, once each: classic renderers and the newer lockup view models. */
internal fun videos(response: JSONObject): List<YouTubeVideoItem> {
    val seen = HashSet<String>()
    val out = ArrayList<YouTubeVideoItem>()
    walk(response) { key, node ->
        val item = when (key) {
            "videoRenderer", "compactVideoRenderer" -> fromRenderer(node)
            "lockupViewModel" -> fromLockup(node)
            else -> null
        }
        if (item != null && seen.add(item.id)) out += item
    }
    return out
}

private fun fromRenderer(node: JSONObject): YouTubeVideoItem? {
    val id = node.optString("videoId").takeIf(String::isNotBlank) ?: return null
    // Live streams and premieres have no length: they cannot be played from a progressive stream.
    val duration = node.optJSONObject("lengthText")?.let(::text) ?: return null
    return YouTubeVideoItem(
        id = id,
        title = node.optJSONObject("title")?.let(::text).orEmpty(),
        channel = (node.optJSONObject("ownerText") ?: node.optJSONObject("longBylineText") ?: node.optJSONObject("shortBylineText"))?.let(::text).orEmpty(),
        duration = duration,
        views = (node.optJSONObject("shortViewCountText") ?: node.optJSONObject("viewCountText"))?.let(::text),
    )
}

private fun fromLockup(node: JSONObject): YouTubeVideoItem? {
    if (node.optString("contentType") != "LOCKUP_CONTENT_TYPE_VIDEO") return null
    val id = node.optString("contentId").takeIf(String::isNotBlank) ?: return null
    val metadata = node.optJSONObject("metadata")?.optJSONObject("lockupMetadataViewModel") ?: return null
    val rows = metadata.optJSONObject("metadata")?.optJSONObject("contentMetadataViewModel")?.optJSONArray("metadataRows")
    fun part(row: Int, index: Int): String? = rows?.optJSONObject(row)?.optJSONArray("metadataParts")
        ?.optJSONObject(index)?.optJSONObject("text")?.optString("content")?.takeIf(String::isNotBlank)
    var duration: String? = null
    walk(node.optJSONObject("contentImage") ?: JSONObject()) { key, badge ->
        if (key == "thumbnailBadgeViewModel" && duration == null) {
            duration = badge.optString("text").takeIf { it.isNotBlank() && it.any(Char::isDigit) }
        }
    }
    // Without a length the lockup is a live stream: skip it, as for the classic renderer.
    if (duration == null) return null
    return YouTubeVideoItem(
        id = id,
        title = metadata.optJSONObject("title")?.optString("content").orEmpty(),
        channel = part(0, 0).orEmpty(),
        duration = duration,
        views = part(1, 0),
    )
}

/** The plain text of a YouTube text object: `simpleText`, or its `runs` joined. */
private fun text(node: JSONObject): String? {
    node.optString("simpleText").takeIf(String::isNotBlank)?.let { return it }
    val runs = node.optJSONArray("runs") ?: return null
    return (0 until runs.length()).joinToString("") { runs.optJSONObject(it)?.optString("text").orEmpty() }.takeIf(String::isNotBlank)
}

private fun find(root: JSONObject, wanted: String): List<JSONObject> {
    val found = ArrayList<JSONObject>()
    walk(root) { key, node -> if (key == wanted) found += node }
    return found
}

/** Calls [visit] with every object of the tree and the key it sits under, depth first. */
private fun walk(node: Any?, visit: (String, JSONObject) -> Unit) {
    when (node) {
        is JSONObject -> node.keys().forEach { key ->
            val child = node.opt(key)
            if (child is JSONObject) visit(key, child)
            walk(child, visit)
        }
        is JSONArray -> for (i in 0 until node.length()) walk(node.opt(i), visit)
    }
}

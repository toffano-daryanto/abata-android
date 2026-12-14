package sa.toffano.abata

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class Tagging(val id: Long, val caption: String, val tags: String, val category: String)
data class Query(val keywords: List<String>, val from: String?, val to: String?, val category: String?)

/** Talks to the Claude API. Only small thumbnails (max 512 px) ever leave the phone. */
class Claude(private val apiKey: String, private val model: String) {

    private val http = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    private fun call(content: JSONArray, maxTokens: Int): String {
        val body = JSONObject()
            .put("model", model)
            .put("max_tokens", maxTokens)
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", content)))
        val req = Request.Builder()
            .url("https://api.anthropic.com/v1/messages")
            .header("x-api-key", apiKey)
            .header("anthropic-version", "2023-06-01")
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()
        http.newCall(req).execute().use { r ->
            val txt = r.body?.string() ?: ""
            if (r.code == 429 || r.code >= 500) throw java.io.IOException("Claude busy (${r.code})")
            if (!r.isSuccessful) throw RuntimeException("Claude API ${r.code}: ${txt.take(300)}")
            val parts = JSONObject(txt).getJSONArray("content")
            val sb = StringBuilder()
            for (i in 0 until parts.length()) {
                val p = parts.getJSONObject(i)
                if (p.optString("type") == "text") sb.append(p.getString("text"))
            }
            return sb.toString()
        }
    }

    private fun slice(s: String, open: Char, close: Char): String {
        val a = s.indexOf(open); val b = s.lastIndexOf(close)
        if (a < 0 || b <= a) throw RuntimeException("Unexpected reply from Claude: ${s.take(200)}")
        return s.substring(a, b + 1)
    }

    /** Describe a batch of photos (id to base64 jpeg) and put each in one of the categories. */
    fun tag(batch: List<Pair<Long, String>>, categories: List<String>): List<Tagging> {
        val content = JSONArray()
        for ((id, b64) in batch) {
            content.put(JSONObject().put("type", "text").put("text", "Photo id=$id"))
            content.put(JSONObject().put("type", "image").put("source",
                JSONObject().put("type", "base64").put("media_type", "image/jpeg").put("data", b64)))
        }
        content.put(JSONObject().put("type", "text").put("text", """
            For each photo above, return a JSON array only, no other text:
            [{"id": <id>, "caption": "<one short sentence of what is in it, include any visible shop/brand/text>",
              "tags": "<8-15 lowercase search words, English and Indonesian where natural, comma separated>",
              "category": "<exactly one of: ${categories.joinToString(", ")}>"}]
        """.trimIndent()))
        val arr = JSONArray(slice(call(content, 300 * batch.size + 200), '[', ']'))
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Tagging(o.getLong("id"), o.optString("caption"), o.optString("tags"), o.optString("category"))
        }
    }

    /** Turn "receipts from last week" into search filters. */
    fun parseQuery(q: String, today: String, categories: List<String>): Query {
        val content = JSONArray().put(JSONObject().put("type", "text").put("text", """
            Today is $today. A user is searching their phone photo gallery for: "$q"
            Photos are indexed with English/Indonesian captions and tags, and one category from: ${categories.joinToString(", ")}.
            Return JSON only:
            {"keywords": [<5-12 lowercase words or synonyms that would appear in matching captions/tags; [] if the query is only about dates>],
             "from": "<YYYY-MM-DD or null>", "to": "<YYYY-MM-DD or null>",
             "category": "<one category if clearly implied, else null>"}
        """.trimIndent()))
        val o = JSONObject(slice(call(content, 400), '{', '}'))
        val kw = o.optJSONArray("keywords") ?: JSONArray()
        fun s(k: String) = o.optString(k).takeIf { o.has(k) && !o.isNull(k) && it.isNotBlank() && it != "null" }
        return Query((0 until kw.length()).map { kw.getString(it).lowercase() }, s("from"), s("to"), s("category"))
    }
}

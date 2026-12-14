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

    private fun call(content: JSONArray, maxTokens: Int): String = text(raw(content, maxTokens, null))

    private fun text(parts: JSONArray): String {
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val p = parts.getJSONObject(i)
            if (p.optString("type") == "text") sb.append(p.getString("text"))
        }
        return sb.toString()
    }

    /** Sends one message; with [tool] set, Claude must answer by filling that tool's schema (always valid JSON). */
    private fun raw(content: JSONArray, maxTokens: Int, tool: JSONObject?): JSONArray {
        val body = JSONObject()
            .put("model", model)
            .put("max_tokens", maxTokens)
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", content)))
        if (tool != null) {
            body.put("tools", JSONArray().put(tool))
            body.put("tool_choice", JSONObject().put("type", "tool").put("name", tool.getString("name")))
        }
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
            return JSONObject(txt).getJSONArray("content")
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
        content.put(JSONObject().put("type", "text").put("text",
            "Describe each photo above and save them all with save_photos. " +
            "caption: one short sentence of what is in it, including any visible shop, brand or text. " +
            "tags: 8-15 lowercase search words, English and Indonesian where natural, comma separated. " +
            "category: exactly one of: ${categories.joinToString(", ")}."))
        val photo = JSONObject().put("type", "object").put("properties", JSONObject()
            .put("id", JSONObject().put("type", "integer"))
            .put("caption", JSONObject().put("type", "string"))
            .put("tags", JSONObject().put("type", "string"))
            .put("category", JSONObject().put("type", "string").put("enum", JSONArray(categories))))
            .put("required", JSONArray(listOf("id", "caption", "tags", "category")))
        val tool = JSONObject().put("name", "save_photos")
            .put("description", "Save the description of every photo.")
            .put("input_schema", JSONObject().put("type", "object")
                .put("properties", JSONObject().put("photos", JSONObject().put("type", "array").put("items", photo)))
                .put("required", JSONArray(listOf("photos"))))
        val parts = raw(content, 300 * batch.size + 400, tool)
        for (i in 0 until parts.length()) {
            val p = parts.getJSONObject(i)
            if (p.optString("type") == "tool_use") {
                val arr = p.getJSONObject("input").optJSONArray("photos") ?: JSONArray()
                return (0 until arr.length()).map {
                    val o = arr.getJSONObject(it)
                    Tagging(o.getLong("id"), o.optString("caption"), o.optString("tags"), o.optString("category"))
                }
            }
        }
        throw RuntimeException("Claude gave no photo descriptions")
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

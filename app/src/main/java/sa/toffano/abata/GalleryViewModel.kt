package sa.toffano.abata

import android.app.Application
import android.content.ContentValues
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class GalleryViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx get() = getApplication<Application>()
    val settings = Settings(app)
    private val db = PhotoDb(app)

    var photos by mutableStateOf<List<Photo>>(emptyList()); private set
    var info by mutableStateOf<Map<Long, PhotoInfo>>(emptyMap()); private set
    var status by mutableStateOf(""); private set
    var busy by mutableStateOf(false); private set
    var results by mutableStateOf<List<Photo>>(emptyList()); private set
    var lastQuery by mutableStateOf(""); private set

    private var job: Job? = null
    private val day = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    fun stop() { job?.cancel(); busy = false; status = "Stopped." }

    private fun task(label: String, block: suspend () -> Unit) {
        if (busy) return
        busy = true; status = label
        job = viewModelScope.launch {
            try { block() } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                status = explain(e)
            } finally { busy = false }
        }
    }

    // ---------- loading & on-phone scan ----------

    fun refresh(thenScan: Boolean = true) = task("Reading gallery…") {
        reload()
        if (thenScan) scanLocalInner()
    }

    private suspend fun reload() {
        val (p, i) = withContext(Dispatchers.IO) {
            val p = MediaRepo.loadAll(ctx)
            val i = db.all()
            val live = p.map { it.id }.toHashSet()
            val gone = i.keys.filter { it !in live }
            if (gone.isNotEmpty()) { db.forget(gone); gone.forEach { i.remove(it) } }
            p to i
        }
        photos = p; info = i
        status = "${p.size} photos."
    }

    private suspend fun scanLocalInner() {
        val todo = photos.filter { info[it.id]?.dhash == null }
        if (todo.isEmpty()) { status = "${photos.size} photos, all checked."; return }
        val buf = ArrayList<Triple<Long, Long, Double>>()
        var done = 0
        withContext(Dispatchers.Default) {
            for (p in todo) {
                if (!isActive) break
                try {
                    val bmp = Analyzer.thumb(ctx, p.uri, 256)
                    buf += Triple(p.id, Analyzer.dHash(bmp), Analyzer.sharpness(bmp))
                } catch (_: Exception) { /* unreadable file: skip */ }
                done++
                if (buf.size >= 100) { flush(buf); status = "Checking photos on phone… $done / ${todo.size}" }
            }
            flush(buf)
        }
        status = "${photos.size} photos checked for duplicates and blur."
    }

    private suspend fun flush(buf: ArrayList<Triple<Long, Long, Double>>) {
        if (buf.isEmpty()) return
        val copy = ArrayList(buf); buf.clear()
        withContext(Dispatchers.IO) { db.putLocal(copy) }
        val m = info.toMutableMap()
        for ((id, h, s) in copy) m[id] = (m[id] ?: PhotoInfo(id)).copy(dhash = h, sharpness = s)
        info = m
    }

    // ---------- Claude tagging ----------

    /** Retries network hiccups (no signal, DNS, Claude busy) with growing pauses: 3s, 6s, 12s, 24s, 48s. */
    private suspend fun <T> retry(times: Int = 6, block: () -> T): T {
        var wait = 3000L
        repeat(times - 1) {
            try { return block() } catch (e: java.io.IOException) {
                status = "Network problem, retrying in ${wait / 1000}s…"
                kotlinx.coroutines.delay(wait); wait *= 2
            }
        }
        return block()
    }

    fun untaggedRecent(): List<Photo> {
        val cutoff = System.currentTimeMillis() - settings.tagDays * 86_400_000L
        return photos.filter { it.date >= cutoff && info[it.id]?.tagged != true }
    }

    fun tagRecent() = task("Sending thumbnails to Claude…") {
        if (settings.apiKey.isBlank()) { status = "Add your Claude API key in Settings first."; return@task }
        val claude = Claude(settings.apiKey, settings.model)
        val cats = settings.categoryList()
        val todo = untaggedRecent()
        var done = 0
        val skippedCount = java.util.concurrent.atomic.AtomicInteger(0)
        val px = settings.previewPx.coerceIn(256, 768)
        val quality = if (px <= 384) 60 else 70
        // Several batches of 8 travel to Claude at once: on a slow connection, waiting is the bottleneck.
        for (group in todo.chunked(8).chunked(settings.parallel.coerceIn(1, 6))) {
            val results = coroutineScope {
                group.map { batch ->
                    async(Dispatchers.IO) {
                        val imgs = batch.mapNotNull { p ->
                            try { p.id to Analyzer.jpegBase64(Analyzer.thumb(ctx, p.uri, px), px, quality) } catch (_: Exception) { null }
                        }
                        if (imgs.isEmpty()) emptyList() else try {
                            retry { claude.tag(imgs, cats) }
                        } catch (e: java.io.IOException) {
                            throw e // connection really down: stop and say so
                        } catch (e: Exception) {
                            // One bad reply: try once more, then skip these photos and keep going.
                            try { claude.tag(imgs, cats) } catch (_: Exception) { skippedCount.addAndGet(imgs.size); emptyList() }
                        }
                    }
                }.awaitAll()
            }.flatten()
            withContext(Dispatchers.IO) { results.forEach { db.putTags(it.id, it.caption, it.tags, it.category) } }
            val m = info.toMutableMap()
            for (t in results) m[t.id] = (m[t.id] ?: PhotoInfo(t.id)).copy(caption = t.caption, tags = t.tags, category = t.category)
            info = m
            done += group.sumOf { it.size }
            status = "Claude has described $done / ${todo.size} photos…"
        }
        val skipped = skippedCount.get()
        status = "Done: ${done - skipped} photos described." +
            if (skipped > 0) " $skipped skipped — tap Describe again to retry them." else ""
    }

    /** Friendlier text for network errors. */
    private fun explain(e: Exception): String = when (e) {
        is java.net.UnknownHostException, is java.net.SocketTimeoutException, is java.net.ConnectException ->
            "No internet connection to Claude. Check Wi-Fi/data, then tap the button again — finished photos are saved."
        else -> "Error: ${e.message}"
    }

    // ---------- Find ----------

    fun find(q: String) = task("Searching…") {
        lastQuery = q
        val query = if (settings.apiKey.isNotBlank()) withContext(Dispatchers.IO) {
            retry(3) { Claude(settings.apiKey, settings.model).parseQuery(q, day.format(Date()), settings.categoryList()) }
        } else Query(q.lowercase().split(" ").filter { it.length > 2 }, null, null, null)

        val from = query.from?.let { runCatching { day.parse(it)!!.time }.getOrNull() }
        val to = query.to?.let { runCatching { day.parse(it)!!.time + 86_399_999L }.getOrNull() }
        results = photos.filter { p ->
            val i = info[p.id]
            val text = "${i?.text() ?: ""} ${p.album} ${p.name}".lowercase()
            (from == null || p.date >= from) &&
            (to == null || p.date <= to) &&
            (query.category == null || i?.category.equals(query.category, true) || query.keywords.any { text.contains(it) }) &&
            (query.keywords.isEmpty() || query.keywords.any { text.contains(it) })
        }
        val untagged = untaggedRecent().size
        status = "${results.size} found" + if (untagged > 0) " · $untagged recent photos not described yet (Settings → Describe)" else ""
    }

    // ---------- Clean up ----------

    /** Groups of look-alike photos. First in each group is the one to keep (biggest file). */
    fun duplicateGroups(): List<List<Photo>> {
        val maxD = settings.dupDistance
        val list = photos.filter { info[it.id]?.dhash != null }
        val hashes = list.map { info[it.id]!!.dhash!! }
        val parent = IntArray(list.size) { it }
        fun root(x: Int): Int { var r = x; while (parent[r] != r) r = parent[r]; parent[x] = r; return r }
        for (a in list.indices) for (b in a + 1 until list.size) {
            if (Analyzer.hamming(hashes[a], hashes[b]) <= maxD) {
                val ra = root(a); val rb = root(b); if (ra != rb) parent[rb] = ra
            }
        }
        return list.indices.groupBy { root(it) }.values
            .filter { it.size > 1 }
            .map { g -> g.map { list[it] }.sortedByDescending { it.size } }
            .sortedByDescending { it.size }
    }

    fun screenshots() = photos.filter { it.isScreenshot }

    fun blurry(): List<Photo> {
        val t = settings.blurThreshold
        return photos.filter { p -> !p.isScreenshot && (info[p.id]?.sharpness ?: Double.MAX_VALUE) < t }
            .sortedBy { info[it.id]?.sharpness }
    }

    // ---------- Sort into albums ----------

    fun targetPath(category: String) = "Pictures/${settings.albumPrefix}${category}/"

    /** Category -> photos that are not yet in that category's album. */
    fun sortProposals(): Map<String, List<Photo>> =
        photos.filter { p ->
            val c = info[p.id]?.category ?: ""
            c.isNotBlank() && !c.equals("Other", true) && !p.relPath.equals(targetPath(c), true)
        }.groupBy { info[it.id]!!.category }.toSortedMap()

    /** Called after Android has granted write access to these photos. */
    fun applyMoves(moves: List<Pair<Photo, String>>) = task("Moving photos…") {
        var ok = 0; var fail = 0
        withContext(Dispatchers.IO) {
            for ((p, path) in moves) {
                try {
                    val n = ctx.contentResolver.update(p.uri,
                        ContentValues().apply { put(MediaStore.Images.Media.RELATIVE_PATH, path) }, null, null)
                    if (n > 0) ok++ else fail++
                } catch (_: Exception) { fail++ }
            }
        }
        reload()
        status = "Moved $ok photos" + if (fail > 0) ", $fail could not be moved." else "."
    }

    fun afterTrash(count: Int) {
        status = "$count photos moved to the phone's trash (restorable for 30 days)."
        refresh(thenScan = false)
    }
}

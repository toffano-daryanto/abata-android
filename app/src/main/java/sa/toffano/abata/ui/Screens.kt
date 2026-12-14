package sa.toffano.abata.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsIntent
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sa.toffano.abata.GalleryViewModel
import sa.toffano.abata.Photo

// ---------------- Abata (the existing web assistant) ----------------

/** Abata itself runs on claude.ai, opened in a Chrome tab so sign-in, connectors and the mic keep working. */
fun openAbata(ctx: Context, url: String) {
    val uri = Uri.parse(url)
    try {
        val colors = CustomTabColorSchemeParams.Builder()
            .setToolbarColor(android.graphics.Color.parseColor("#F3F7FA"))
            .setNavigationBarColor(android.graphics.Color.parseColor("#F3F7FA")).build()
        CustomTabsIntent.Builder()
            .setDefaultColorSchemeParams(colors)
            .setColorScheme(CustomTabsIntent.COLOR_SCHEME_LIGHT)
            .setShowTitle(true).setUrlBarHidingEnabled(true)
            .setShareState(CustomTabsIntent.SHARE_STATE_OFF)
            .build().launchUrl(ctx, uri)
    } catch (e: Exception) {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, uri))
    }
}

@Composable
fun AbataTab(url: String) {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { openAbata(ctx, url) }
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Abata opens in a Chrome tab.", fontWeight = FontWeight.SemiBold)
        Button({ openAbata(ctx, url) }) { Text("Open Abata") }
        Text("Close the Chrome tab to come back to the gallery tools.", fontSize = 13.sp)
    }
}

// ---------------- Find & send ----------------

@Composable
fun FindScreen(vm: GalleryViewModel) {
    val ctx = LocalContext.current
    var q by remember { mutableStateOf(vm.lastQuery) }
    var sel by remember { mutableStateOf(setOf<Long>()) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(q, { q = it }, Modifier.weight(1f), singleLine = true,
                placeholder = { Text("e.g. receipts from last week") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { sel = emptySet(); vm.find(q) }))
            Button({ sel = emptySet(); vm.find(q) }, Modifier.padding(start = 8.dp), enabled = q.isNotBlank() && !vm.busy) {
                Text("Find")
            }
        }
        LazyRow(Modifier.padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(listOf("receipts this month", "diecast photos", "documents last week", "screenshots today", "food in Riyadh")) { s ->
                AssistChip({ q = s; sel = emptySet(); vm.find(s) }, label = { Text(s) })
            }
        }
        if (vm.results.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${sel.size} selected", Modifier.weight(1f))
            OutlinedButton({ sel = if (sel.size == vm.results.size) emptySet() else vm.results.map { it.id }.toSet() }) {
                Text(if (sel.size == vm.results.size) "Clear" else "Select all")
            }
            Button({ sharePhotos(ctx, vm.results.filter { it.id in sel }.map { it.uri }) }, enabled = sel.isNotEmpty()) {
                Text("Send…")
            }
        }
        PhotoGrid(vm.results, sel, { p -> sel = if (p.id in sel) sel - p.id else sel + p.id },
            Modifier.weight(1f), label = { vm.info[it.id]?.category?.takeIf { c -> c.isNotBlank() } })
    }
}

// ---------------- Clean up ----------------

@Composable
fun CleanScreen(vm: GalleryViewModel) {
    val ctx = LocalContext.current
    var mode by remember { mutableIntStateOf(0) }
    var sel by remember { mutableStateOf(setOf<Long>()) }
    var pending by remember { mutableIntStateOf(0) }
    val trash = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        if (it.resultCode == Activity.RESULT_OK) { vm.afterTrash(pending); sel = emptySet() }
    }
    // Recomputed whenever photos/info change
    val groups = remember(vm.photos, vm.info, mode) { if (mode == 0) vm.duplicateGroups() else emptyList() }
    val list: List<Photo> = remember(vm.photos, vm.info, mode) {
        when (mode) { 1 -> vm.screenshots(); 2 -> vm.blurry(); else -> groups.flatten() }
    }

    Column(Modifier.fillMaxSize()) {
        TabRow(mode) {
            listOf("Duplicates", "Screenshots", "Blurry").forEachIndexed { i, t ->
                Tab(mode == i, { mode = i; sel = emptySet() }, text = { Text(t) })
            }
        }
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (mode == 0) "${groups.size} sets · ${sel.size} selected" else "${list.size} · ${sel.size} selected",
                Modifier.weight(1f), fontSize = 13.sp)
            OutlinedButton({
                sel = if (mode == 0) groups.flatMap { g -> g.drop(1).map { it.id } }.toSet()
                      else if (sel.size == list.size) emptySet() else list.map { it.id }.toSet()
            }) { Text(if (mode == 0) "Select extras" else if (sel.size == list.size && list.isNotEmpty()) "Clear" else "Select all") }
            Button({
                val uris = list.filter { it.id in sel }.map { it.uri }
                pending = uris.size
                val req = MediaStore.createTrashRequest(ctx.contentResolver, uris, true)
                trash.launch(IntentSenderRequest.Builder(req.intentSender).build())
            }, enabled = sel.isNotEmpty() && !vm.busy) { Text("Trash ${sel.size}") }
        }
        val toggle: (Photo) -> Unit = { p -> sel = if (p.id in sel) sel - p.id else sel + p.id }
        if (mode == 0) {
            Text("Look-alike photos. The first in each row is the largest file (kept); tap to change.",
                Modifier.padding(horizontal = 8.dp), fontSize = 12.sp)
            LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                items(groups, key = { g -> g.first().id }) { g ->
                    LazyRow(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        items(g, key = { it.id }) { p ->
                            Thumb(p, p.id in sel, { toggle(p) }, Modifier.size(112.dp),
                                label = "${p.size / 1024} KB")
                        }
                    }
                    HorizontalDivider()
                }
            }
        } else {
            if (mode == 2) Text("Blur threshold ${vm.settings.blurThreshold} (change in Settings). Check before trashing — dark or plain photos can look blurry.",
                Modifier.padding(horizontal = 8.dp), fontSize = 12.sp)
            PhotoGrid(list, sel, toggle, Modifier.weight(1f))
        }
    }
}

// ---------------- Sort into albums ----------------

@Composable
fun SortScreen(vm: GalleryViewModel) {
    val ctx = LocalContext.current
    val proposals = remember(vm.photos, vm.info) { vm.sortProposals() }
    var chosen by remember { mutableStateOf(setOf<String>()) }
    var pendingMoves by remember { mutableStateOf<List<Pair<Photo, String>>>(emptyList()) }
    val grant = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        if (it.resultCode == Activity.RESULT_OK) { vm.applyMoves(pendingMoves); chosen = emptySet() }
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Claude's suggested albums for photos it has described. Tick the albums to move.",
                Modifier.weight(1f), fontSize = 13.sp)
            Button({
                val moves = proposals.filterKeys { it in chosen }
                    .flatMap { (cat, ps) -> ps.map { it to vm.targetPath(cat) } }
                pendingMoves = moves
                val req = MediaStore.createWriteRequest(ctx.contentResolver, moves.map { it.first.uri })
                grant.launch(IntentSenderRequest.Builder(req.intentSender).build())
            }, enabled = chosen.isNotEmpty() && !vm.busy) {
                Text("Move ${proposals.filterKeys { it in chosen }.values.sumOf { it.size }}")
            }
        }
        if (proposals.isEmpty()) Text(
            "Nothing to sort yet. Go to Settings → \"Describe recent photos with Claude\" first.",
            Modifier.padding(16.dp))
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            items(proposals.entries.toList(), key = { it.key }) { (cat, ps) ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(cat in chosen, { c -> chosen = if (c) chosen + cat else chosen - cat })
                    Column(Modifier.weight(1f)) {
                        Text("$cat · ${ps.size} photos", fontWeight = FontWeight.SemiBold)
                        Text("→ ${vm.targetPath(cat)}", fontSize = 12.sp, color = MaterialTheme.colorScheme.secondary)
                    }
                }
                LazyRow(Modifier.fillMaxWidth()) {
                    items(ps.take(30), key = { it.id }) { p -> Thumb(p, false, {}, Modifier.size(84.dp)) }
                }
                HorizontalDivider(Modifier.padding(top = 6.dp))
            }
        }
    }
}

// ---------------- Settings ----------------

@Composable
fun SettingsScreen(vm: GalleryViewModel) {
    val s = vm.settings
    var key by remember { mutableStateOf(s.apiKey) }
    var model by remember { mutableStateOf(s.model) }
    var url by remember { mutableStateOf(s.abataUrl) }
    var cats by remember { mutableStateOf(s.categories) }
    var prefix by remember { mutableStateOf(s.albumPrefix) }
    var days by remember { mutableStateOf(s.tagDays.toString()) }
    var blur by remember { mutableStateOf(s.blurThreshold.toString()) }
    var dup by remember { mutableStateOf(s.dupDistance.toString()) }
    var px by remember { mutableStateOf(s.previewPx.toString()) }
    var par by remember { mutableStateOf(s.parallel.toString()) }
    val untagged = remember(vm.photos, vm.info, s.tagDays) { vm.untaggedRecent().size }
    val tagged = vm.info.values.count { it.tagged }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Gallery: ${vm.photos.size} photos · $tagged described by Claude", fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({ vm.tagRecent() }, enabled = !vm.busy && untagged > 0) { Text("Describe $untagged recent photos with Claude") }
        }
        OutlinedButton({ vm.refresh() }, enabled = !vm.busy) { Text("Rescan gallery") }
        Text("Only small previews (384 px by default) are sent to Claude; full photos stay on the phone. Describing costs a little API credit per photo, so it only covers the last N days below.",
            fontSize = 12.sp)
        HorizontalDivider()

        OutlinedTextField(key, { key = it }, Modifier.fillMaxWidth(), label = { Text("Claude API key") },
            singleLine = true, visualTransformation = PasswordVisualTransformation())
        OutlinedTextField(model, { model = it }, Modifier.fillMaxWidth(), label = { Text("Model") }, singleLine = true)
        OutlinedTextField(url, { url = it }, Modifier.fillMaxWidth(), label = { Text("Abata web address (https://…)") }, singleLine = true)
        OutlinedTextField(cats, { cats = it }, Modifier.fillMaxWidth(), label = { Text("Album categories (comma separated)") })
        OutlinedTextField(prefix, { prefix = it }, Modifier.fillMaxWidth(),
            label = { Text("Album folder prefix (optional, e.g. \"Abata-\")") }, singleLine = true)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(days, { days = it }, Modifier.weight(1f), label = { Text("Describe last N days") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
            OutlinedTextField(blur, { blur = it }, Modifier.weight(1f), label = { Text("Blur threshold") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
            OutlinedTextField(dup, { dup = it }, Modifier.weight(1f), label = { Text("Duplicate strictness") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(px, { px = it }, Modifier.weight(1f), label = { Text("Preview size px (smaller = faster)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
            OutlinedTextField(par, { par = it }, Modifier.weight(1f), label = { Text("Batches at once (1-6)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
        }
        Button({
            px.toIntOrNull()?.let { s.previewPx = it.coerceIn(256, 768) }
            par.toIntOrNull()?.let { s.parallel = it.coerceIn(1, 6) }
            s.apiKey = key; s.model = model; s.abataUrl = url; s.categories = cats; s.albumPrefix = prefix
            days.toIntOrNull()?.let { s.tagDays = it.coerceIn(1, 3650) }
            blur.toIntOrNull()?.let { s.blurThreshold = it.coerceIn(1, 1000) }
            dup.toIntOrNull()?.let { s.dupDistance = it.coerceIn(0, 16) }
            vm.refresh(thenScan = false)
        }) { Text("Save settings") }
        Text("Duplicate strictness: 0 = only identical, 5 = default, 10 = loose. Blur threshold: higher flags more photos.",
            fontSize = 12.sp)
    }
}

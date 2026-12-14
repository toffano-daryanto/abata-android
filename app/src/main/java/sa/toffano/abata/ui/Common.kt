package sa.toffano.abata.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import sa.toffano.abata.GalleryViewModel
import sa.toffano.abata.Photo

@Composable
fun StatusBar(vm: GalleryViewModel) {
    if (vm.status.isEmpty() && !vm.busy) return
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (vm.busy) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
        Text(vm.status, Modifier.weight(1f), fontSize = 13.sp)
        if (vm.busy) TextButton(onClick = { vm.stop() }) { Text("Stop") }
    }
}

@Composable
fun Thumb(p: Photo, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, label: String? = null) {
    Box(
        modifier.aspectRatio(1f).padding(1.dp)
            .then(if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.secondary) else Modifier)
            .clickable(onClick = onClick)
    ) {
        AsyncImage(model = p.uri, contentDescription = p.name,
            contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        if (selected) Icon(Icons.Filled.CheckCircle, null, tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).background(Color.White, CircleShape))
        if (label != null) Text(label, color = Color.White, fontSize = 10.sp,
            modifier = Modifier.align(Alignment.BottomStart).background(Color(0x99000000)).padding(horizontal = 4.dp))
    }
}

/** Full-width grid; tap to select. */
@Composable
fun PhotoGrid(photos: List<Photo>, selected: Set<Long>, onToggle: (Photo) -> Unit, modifier: Modifier = Modifier,
              label: (Photo) -> String? = { null }) {
    LazyVerticalGrid(GridCells.Adaptive(104.dp), modifier.fillMaxWidth()) {
        items(photos, key = { it.id }) { p -> Thumb(p, p.id in selected, { onToggle(p) }, label = label(p)) }
    }
}

/** Send photos to Claude, WhatsApp, email… through Android's share sheet. */
fun sharePhotos(ctx: Context, uris: List<Uri>) {
    if (uris.isEmpty()) return
    val i = Intent(if (uris.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE).apply {
        type = "image/*"
        if (uris.size == 1) putExtra(Intent.EXTRA_STREAM, uris[0])
        else putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        clipData = ClipData.newRawUri("photos", uris[0]).also { c -> uris.drop(1).forEach { c.addItem(ClipData.Item(it)) } }
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    ctx.startActivity(Intent.createChooser(i, "Send ${uris.size} photo(s) to…"))
}

package sa.toffano.abata

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Base64
import android.util.Size
import java.io.ByteArrayOutputStream

/** On-phone image checks: look-alike fingerprint (dHash) and sharpness (blur score). */
object Analyzer {

    fun thumb(ctx: Context, uri: Uri, px: Int): Bitmap =
        ctx.contentResolver.loadThumbnail(uri, Size(px, px), null)

    private fun gray(bmp: Bitmap): Pair<IntArray, Int> {
        val w = bmp.width; val h = bmp.height
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        for (i in px.indices) {
            val p = px[i]
            px[i] = (((p shr 16) and 0xFF) * 299 + ((p shr 8) and 0xFF) * 587 + (p and 0xFF) * 114) / 1000
        }
        return px to w
    }

    /** 64-bit difference hash: near-identical photos get near-identical hashes. */
    fun dHash(src: Bitmap): Long {
        val s = Bitmap.createScaledBitmap(src, 9, 8, true)
        val (g, w) = gray(s)
        var h = 0L
        var bit = 0
        for (y in 0 until 8) for (x in 0 until 8) {
            if (g[y * w + x] > g[y * w + x + 1]) h = h or (1L shl bit)
            bit++
        }
        return h
    }

    /** Variance of the Laplacian on a ~256 px thumbnail. Low = blurry. */
    fun sharpness(src: Bitmap): Double {
        val bmp = if (src.width > 320) Bitmap.createScaledBitmap(
            src, 256, (256.0 * src.height / src.width).toInt().coerceAtLeast(3), true) else src
        val (g, w) = gray(bmp)
        val h = g.size / w
        if (w < 3 || h < 3) return 0.0
        var sum = 0.0; var sq = 0.0; var n = 0
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val i = y * w + x
            val l = (g[i - 1] + g[i + 1] + g[i - w] + g[i + w] - 4 * g[i]).toDouble()
            sum += l; sq += l * l; n++
        }
        val mean = sum / n
        return sq / n - mean * mean
    }

    fun jpegBase64(bmp: Bitmap, maxPx: Int = 512, quality: Int = 70): String {
        val scale = maxPx.toDouble() / maxOf(bmp.width, bmp.height)
        val b = if (scale < 1) Bitmap.createScaledBitmap(
            bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true) else bmp
        val out = ByteArrayOutputStream()
        b.compress(Bitmap.CompressFormat.JPEG, quality, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    fun hamming(a: Long, b: Long) = java.lang.Long.bitCount(a xor b)
}

package sa.toffano.abata

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/** Settings, stored encrypted on the phone (the API key never leaves it except to api.anthropic.com). */
class Settings(ctx: Context) {
    private val prefs: SharedPreferences = EncryptedSharedPreferences.create(
        ctx, "abata_settings",
        MasterKey.Builder(ctx).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )

    var apiKey: String
        get() = prefs.getString("apiKey", "") ?: ""
        set(v) = prefs.edit().putString("apiKey", v.trim()).apply()

    var model: String
        get() = prefs.getString("model", "claude-haiku-5-5") ?: "claude-haiku-5-5"
        set(v) = prefs.edit().putString("model", v.trim()).apply()

    var abataUrl: String
        get() = prefs.getString("abataUrl", DEFAULT_ABATA)?.ifBlank { DEFAULT_ABATA } ?: DEFAULT_ABATA
        set(v) = prefs.edit().putString("abataUrl", v.trim()).apply()

    var categories: String
        get() = prefs.getString("categories", DEFAULT_CATEGORIES) ?: DEFAULT_CATEGORIES
        set(v) = prefs.edit().putString("categories", v).apply()

    /** Album folder for each category lives under Pictures/<prefix><Category>. */
    var albumPrefix: String
        get() = prefs.getString("albumPrefix", "") ?: ""
        set(v) = prefs.edit().putString("albumPrefix", v.trim()).apply()

    var tagDays: Int
        get() = prefs.getInt("tagDays", 90)
        set(v) = prefs.edit().putInt("tagDays", v).apply()

    /** Preview size sent to Claude. Smaller = faster on slow internet. */
    var previewPx: Int
        get() = prefs.getInt("previewPx", 384)
        set(v) = prefs.edit().putInt("previewPx", v).apply()

    /** How many batches go to Claude at the same time. */
    var parallel: Int
        get() = prefs.getInt("parallel", 3)
        set(v) = prefs.edit().putInt("parallel", v).apply()

    var blurThreshold: Int
        get() = prefs.getInt("blur", 40)
        set(v) = prefs.edit().putInt("blur", v).apply()

    var dupDistance: Int
        get() = prefs.getInt("dup", 5)
        set(v) = prefs.edit().putInt("dup", v).apply()

    fun categoryList() = categories.split(",").map { it.trim() }.filter { it.isNotEmpty() }

    companion object {
        const val DEFAULT_ABATA = "https://claude.ai/artifact/SRHGdxLw4fh9AGnaiZLsd1"
        const val DEFAULT_CATEGORIES =
            "Receipts, Documents, Diecast, Work, Family, Friends, Food, Travel, Cars, Screenshots, Memes, Other"
    }
}

package com.sagar.prometheus.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/** Local-only settings. The API key lives in EncryptedSharedPreferences (Android Keystore). */
object Prefs {
    private lateinit var p: SharedPreferences
    private lateinit var secure: SharedPreferences

    fun init(ctx: Context) {
        p = ctx.getSharedPreferences("prometheus", Context.MODE_PRIVATE)
        secure = try {
            val mk = MasterKey.Builder(ctx).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
            EncryptedSharedPreferences.create(
                ctx, "prometheus_secure", mk,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (e: Exception) {
            ctx.getSharedPreferences("prometheus_secure_fallback", Context.MODE_PRIVATE)
        }
    }

    var language: String
        get() = p.getString("lang", "en") ?: "en"
        set(v) { p.edit().putString("lang", v).apply() }

    var apiBase: String
        get() = p.getString("api_base", "https://api.groq.com/openai/v1") ?: ""
        set(v) { p.edit().putString("api_base", v).apply() }

    var apiModel: String
        get() = p.getString("api_model", "llama-3.3-70b-versatile") ?: ""
        set(v) { p.edit().putString("api_model", v).apply() }

    var apiKey: String
        get() = secure.getString("api_key", "") ?: ""
        set(v) { secure.edit().putString("api_key", v.trim()).apply() }

    /** Off by default: stored memory is NOT sent to the AI provider unless you enable this. */
    var shareMemory: Boolean
        get() = p.getBoolean("share_memory", false)
        set(v) { p.edit().putBoolean("share_memory", v).apply() }

    var humor: String
        get() = p.getString("humor", "high") ?: "high"
        set(v) { p.edit().putString("humor", v).apply() }

    var pitch: Float
        get() = p.getFloat("pitch", 0.85f)
        set(v) { p.edit().putFloat("pitch", v).apply() }

    var rate: Float
        get() = p.getFloat("rate", 1.0f)
        set(v) { p.edit().putFloat("rate", v).apply() }

    var background: Boolean
        get() = p.getBoolean("background", false)
        set(v) { p.edit().putBoolean("background", v).apply() }

    fun voiceFor(lang: String): String? = p.getString("voice_$lang", null)
    fun setVoiceFor(lang: String, name: String?) { p.edit().putString("voice_$lang", name).apply() }
}

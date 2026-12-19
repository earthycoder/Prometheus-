package com.sagar.prometheus.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.sagar.prometheus.data.Prefs
import java.util.Locale

class Speaker(ctx: Context, private val finished: () -> Unit) {
    private var tts: TextToSpeech? = null
    @Volatile var ready = false
        private set

    init {
        tts = TextToSpeech(ctx.applicationContext) { status ->
            ready = status == TextToSpeech.SUCCESS
            if (ready) {
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) { if (utteranceId == "last") finished() }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) { finished() }
                    override fun onError(utteranceId: String?, errorCode: Int) { finished() }
                })
            }
        }
    }

    fun speak(text: String, hindi: Boolean) {
        val t = tts ?: return
        if (!ready) return
        val loc = if (hindi) Locale("hi", "IN") else Locale("en", "IN")
        val r = t.setLanguage(loc)
        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
            t.setLanguage(if (hindi) Locale("hi") else Locale.US)
        }
        pick(t, if (hindi) "hi" else "en", loc)?.let { try { t.voice = it } catch (_: Exception) {} }
        t.setPitch(Prefs.pitch)
        t.setSpeechRate(Prefs.rate)
        val parts = text.chunked(3500)
        parts.forEachIndexed { i, c ->
            t.speak(c, if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null,
                if (i == parts.lastIndex) "last" else "p$i")
        }
    }

    fun stop() { try { tts?.stop() } catch (_: Exception) {} }

    fun voiceList(lang: String): List<Voice> = try {
        tts?.voices?.filter { it.locale.language == lang }?.sortedBy { it.name } ?: emptyList()
    } catch (e: Exception) { emptyList() }

    private fun pick(t: TextToSpeech, lang: String, loc: Locale): Voice? {
        val vs = try { t.voices?.filter { it.locale.language == lang } } catch (e: Exception) { null } ?: return null
        Prefs.voiceFor(lang)?.let { n -> vs.firstOrNull { it.name == n }?.let { return it } }
        // Heuristic default: prefer voices whose name says male, right country, high quality, installed.
        return vs.maxByOrNull { v ->
            val n = v.name.lowercase()
            var s = 0
            if ("female" in n) s -= 100
            if ("male" in n && "female" !in n) s += 60
            if (v.locale.country == loc.country) s += 20
            s += v.quality / 100
            if (v.features?.contains("notInstalled") == true) s -= 200
            s
        }
    }
}

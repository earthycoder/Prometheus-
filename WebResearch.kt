package com.sagar.prometheus.web

import com.sagar.prometheus.ai.LlmClient
import com.sagar.prometheus.core.Source
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder

/** Free, keyless web research: DuckDuckGo HTML search (Wikipedia fallback) + page reading. */
object WebResearch {
    data class Hit(val title: String, val url: String, val snippet: String)
    data class Result(val answer: String, val sources: List<Source>, val error: Boolean)

    private const val UA = "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120 Mobile Safari/537.36"

    private fun get(url: String, timeout: Int = 12000, maxBytes: Int = 300_000): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = timeout
        c.readTimeout = timeout
        c.instanceFollowRedirects = true
        c.setRequestProperty("User-Agent", UA)
        c.setRequestProperty("Accept-Language", "en,hi;q=0.8")
        if (c.responseCode !in 200..299) throw java.io.IOException("HTTP ${c.responseCode}")
        return c.inputStream.use { s ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var n = 0
            while (true) {
                val r = s.read(buf)
                if (r < 0) break
                out.write(buf, 0, r)
                n += r
                if (n >= maxBytes) break
            }
            out.toString("UTF-8")
        }
    }

    private fun decode(s: String) = s.replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
        .replace("&quot;", "\"").replace("&#39;", "'").replace("&#x27;", "'").replace("&nbsp;", " ")

    private fun stripTags(s: String) = decode(s.replace(Regex("<[^>]+>"), " ")).replace(Regex("\\s+"), " ").trim()

    private fun pageText(html: String): String {
        val clean = html.replace(Regex("(?is)<(script|style|nav|header|footer|aside|noscript)[^>]*>.*?</\\1>"), "")
        val paras = Regex("(?is)<p[^>]*>(.*?)</p>").findAll(clean)
            .map { stripTags(it.groupValues[1]) }.filter { it.length > 60 }.toList()
        val text = if (paras.sumOf { it.length } > 400) paras.joinToString(" ") else stripTags(clean)
        return text.take(3000)
    }

    private fun searchDdg(q: String): List<Hit> {
        val html = get("https://html.duckduckgo.com/html/?q=" + URLEncoder.encode(q, "UTF-8"))
        val links = Regex("""<a[^>]*class="result__a"[^>]*href="([^"]+)"[^>]*>(.*?)</a>""", RegexOption.DOT_MATCHES_ALL).findAll(html).toList()
        val snips = Regex("""class="result__snippet"[^>]*>(.*?)</a>""", RegexOption.DOT_MATCHES_ALL).findAll(html).toList()
        val out = mutableListOf<Hit>()
        for ((i, m) in links.withIndex()) {
            var u = decode(m.groupValues[1])
            Regex("uddg=([^&]+)").find(u)?.let { u = URLDecoder.decode(it.groupValues[1], "UTF-8") }
            if (u.startsWith("//")) u = "https:$u"
            if (!u.startsWith("http") || u.contains("duckduckgo.com/y.js")) continue
            out += Hit(stripTags(m.groupValues[2]), u, snips.getOrNull(i)?.let { stripTags(it.groupValues[1]) } ?: "")
            if (out.size >= 6) break
        }
        return out
    }

    private fun searchWiki(q: String): List<Hit> {
        val j = JSONObject(get("https://en.wikipedia.org/w/api.php?action=query&list=search&format=json&srlimit=5&srsearch=" + URLEncoder.encode(q, "UTF-8")))
        val arr = j.getJSONObject("query").getJSONArray("search")
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            val t = o.getString("title")
            Hit(t, "https://en.wikipedia.org/wiki/" + URLEncoder.encode(t.replace(' ', '_'), "UTF-8"), stripTags(o.getString("snippet")))
        }
    }

    private fun search(q: String, log: (String) -> Unit): List<Hit> {
        val ddg = try { searchDdg(q) } catch (e: Exception) { log("DuckDuckGo failed: ${e.message}"); emptyList() }
        if (ddg.isNotEmpty()) return ddg
        log("Falling back to Wikipedia search")
        return searchWiki(q)
    }

    suspend fun research(q: String, hindi: Boolean, log: (String) -> Unit): Result = withContext(Dispatchers.IO) {
        val hits = try { search(q, log) } catch (e: Exception) { log("Search failed: ${e.message}"); emptyList() }
        if (hits.isEmpty()) {
            return@withContext Result("I couldn't retrieve any search results, Sagar. Check your connection and try again.", emptyList(), true)
        }
        val top = hits.take(5)
        log("Found ${top.size} results; reading top pages")
        val pages = top.take(3).map { h -> async { runCatching { pageText(get(h.url)) }.getOrNull() } }.awaitAll()
        var read = 0
        val ctx = StringBuilder()
        top.forEachIndexed { i, h ->
            val body = pages.getOrNull(i)
            val usable = body != null && body.length > 200
            if (usable) read++
            ctx.append("[${i + 1}] ${h.title}\nURL: ${h.url}\n")
                .append(if (usable) body else h.snippet).append("\n\n")
        }
        log("Read $read of ${minOf(3, top.size)} pages in full (rest: snippets only)")
        val sources = top.mapIndexed { i, h -> Source("[${i + 1}] ${h.title}", h.url) }
        val sys = "You are the research module of PROMETHEUS. Answer the question using ONLY the numbered sources. " +
            "Cite sources like [1]. Clearly separate what several sources agree on (more reliable) from what only one source says or is unclear. " +
            "If the sources don't answer the question, say so. Be concise and speakable, no markdown. " +
            (if (hindi) "Answer in Hindi (Devanagari)." else "Answer in English.")
        val r = LlmClient.chat(listOf("system" to sys, "user" to "Question: $q\n\nSources:\n$ctx"))
        r.fold(
            onSuccess = { Result(it, sources, false) },
            onFailure = { e ->
                val raw = top.take(3).joinToString(" ") { "[${top.indexOf(it) + 1}] ${it.title}: ${it.snippet.take(160)}" }
                Result("I found results but couldn't summarise them. ${LlmClient.friendly(e)} Top results: $raw", sources, true)
            }
        )
    }
}

package com.sagar.prometheus.core

import android.app.Application
import android.media.AudioManager
import android.media.ToneGenerator
import android.provider.Settings
import android.speech.SpeechRecognizer
import com.sagar.prometheus.actions.ActionManager
import com.sagar.prometheus.ai.LlmClient
import com.sagar.prometheus.data.AppDb
import com.sagar.prometheus.data.ChatMsg
import com.sagar.prometheus.data.MemoryItem
import com.sagar.prometheus.data.PDao
import com.sagar.prometheus.data.Prefs
import com.sagar.prometheus.voice.Listener
import com.sagar.prometheus.voice.Speaker
import com.sagar.prometheus.web.WebResearch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class Source(val title: String, val url: String)
data class Reply(val text: String, val sources: List<Source> = emptyList(), val error: Boolean = false)
data class Pending(val description: String, val run: suspend () -> Reply)
enum class Orb { STANDBY, LISTENING, THINKING, SPEAKING, ERROR }

/** Application-wide brain: voice in/out, routing, memory, approvals. Used by the UI and the background service. */
object AssistantCore {
    lateinit var app: Application
        private set
    lateinit var speaker: Speaker
        private set
    private lateinit var listener: Listener
    private lateinit var dao: PDao
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _orb = MutableStateFlow(Orb.STANDBY)
    val orb: StateFlow<Orb> = _orb
    private val _level = MutableStateFlow(0f)
    val level: StateFlow<Float> = _level
    private val _heard = MutableStateFlow("")
    val heard: StateFlow<String> = _heard
    private val _reply = MutableStateFlow("")
    val reply: StateFlow<String> = _reply
    private val _replyIsError = MutableStateFlow(false)
    val replyIsError: StateFlow<Boolean> = _replyIsError
    private val _sources = MutableStateFlow<List<Source>>(emptyList())
    val sources: StateFlow<List<Source>> = _sources
    private val _pending = MutableStateFlow<Pending?>(null)
    val pending: StateFlow<Pending?> = _pending
    private val _log = MutableStateFlow<List<String>>(emptyList())
    val log: StateFlow<List<String>> = _log
    private val _lang = MutableStateFlow("en")
    val lang: StateFlow<String> = _lang

    @Volatile var appVisible = false
    private var errorShown = false

    fun init(a: Application) {
        app = a
        dao = AppDb.get(a).dao()
        _lang.value = Prefs.language
        speaker = Speaker(a) {
            scope.launch { if (_orb.value == Orb.SPEAKING) _orb.value = Orb.STANDBY }
        }
        listener = Listener(a, object : Listener.Callback {
            override fun onLevel(v: Float) { _level.value = v }
            override fun onPartial(t: String) { _heard.value = t }
            override fun onResult(t: String) { _level.value = 0f; submit(t) }
            override fun onError(code: Int, msg: String) {
                _level.value = 0f
                if (code == SpeechRecognizer.ERROR_NO_MATCH || code == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                    log("No speech detected")
                    _orb.value = Orb.STANDBY
                } else fail(msg)
            }
        })
        log("System online. Memory: local. Mic: off.")
    }

    // ---------- public controls ----------

    fun log(msg: String) {
        val ts = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        _log.update { (it + "$ts  $msg").takeLast(40) }
    }

    fun toggleLang() {
        _lang.value = if (_lang.value == "hi") "en" else "hi"
        Prefs.language = _lang.value
        log("Language: ${if (_lang.value == "hi") "Hindi" else "English"}")
    }

    fun micTap() {
        when (_orb.value) {
            Orb.LISTENING -> stopListening()
            else -> startListening()
        }
    }

    fun startListening() {
        speaker.stop()
        errorShown = false
        _heard.value = ""
        _orb.value = Orb.LISTENING
        log("Microphone ON (${if (_lang.value == "hi") "Hindi" else "English"})")
        listener.start(_lang.value)
    }

    fun stopListening() {
        listener.stop()
        _level.value = 0f
        if (_orb.value == Orb.LISTENING) {
            _orb.value = Orb.STANDBY
            log("Microphone OFF")
        }
    }

    fun onWake() {
        scope.launch {
            val tg = ToneGenerator(AudioManager.STREAM_MUSIC, 70)
            tg.startTone(ToneGenerator.TONE_PROP_BEEP, 120)
            delay(250)
            tg.release()
        }
        log("Wake word heard")
        startListening()
    }

    fun confirm(yes: Boolean) = submit(if (yes) "yes" else "no")

    fun submit(text: String) {
        val t = text.trim()
        if (t.isEmpty()) return
        speaker.stop()
        listener.stop()
        scope.launch { process(t) }
    }

    // ---------- pipeline ----------

    private fun fail(msg: String) {
        errorShown = true
        _orb.value = Orb.ERROR
        _reply.value = msg
        _replyIsError.value = true
        log("ERROR: $msg")
    }

    private suspend fun process(raw: String) {
        errorShown = false
        _level.value = 0f
        _heard.value = raw
        _reply.value = ""
        _replyIsError.value = false
        _sources.value = emptyList()
        _orb.value = Orb.THINKING
        log("Heard: ${raw.take(50)}")
        dao.addChat(ChatMsg(role = "user", text = raw))
        val r = try {
            route(raw)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Reply("Something failed on my side, Sagar: ${e.message ?: e.javaClass.simpleName}", error = true)
        }
        deliver(r)
    }

    private suspend fun deliver(r: Reply) {
        _reply.value = r.text
        _replyIsError.value = r.error
        _sources.value = r.sources
        if (r.text.isBlank()) { _orb.value = Orb.STANDBY; return }
        dao.addChat(ChatMsg(role = "assistant", text = r.text))
        if (r.error) { errorShown = true; log("ERROR: ${r.text.take(80)}") }
        val clean = r.text.replace(Regex("https?://\\S+"), "").replace(Regex("[*#`_>\\[\\]]"), "").trim()
        if (clean.isEmpty() || !speaker.ready) {
            if (!speaker.ready) log("Voice engine not ready; showing text only")
            _orb.value = if (r.error) Orb.ERROR else Orb.STANDBY
            return
        }
        _orb.value = if (r.error) Orb.ERROR else Orb.SPEAKING
        log("Speaking")
        speaker.speak(clean, isHindi(clean))
    }

    private fun isHindi(s: String): Boolean {
        val dev = s.count { it in '\u0900'..'\u097F' }
        return dev > 0 && dev * 3 >= s.count { it.isLetter() }
    }

    // ---------- routing ----------

    private fun re(p: String) = Regex(p, RegexOption.IGNORE_CASE)
    private val yes = setOf("yes", "yeah", "yep", "yup", "sure", "ok", "okay", "do it", "go ahead", "please do", "haan", "han", "haa", "ha", "हाँ", "हां", "जी", "जी हाँ", "करो", "कर दो")
    private val no = setOf("no", "nope", "nah", "cancel", "stop", "nahi", "nahin", "नहीं", "मत करो", "रहने दो")

    private fun ask(desc: String, question: String, run: suspend () -> Reply): Reply {
        _pending.value = Pending(desc, run)
        log("Awaiting approval: $desc")
        return Reply(question)
    }

    private suspend fun route(raw: String): Reply {
        val t = raw.trim().replace(re("^(hey |ok |okay |hi )?(prometheus|प्रोमेथियस|प्रोमिथियस)[,.!:\\s]*"), "").trim()
        if (t.isEmpty()) return Reply("Yes, Sagar?")
        val l = t.lowercase().trimEnd('.', '!', '?', ' ')

        val p = _pending.value
        if (p != null) {
            _pending.value = null
            if (l in yes) { log("Approved: ${p.description}"); return p.run() }
            if (l in no) { log("Declined: ${p.description}"); return Reply("Okay, cancelled.") }
        } else if (l in setOf("stop", "quiet", "shut up", "chup", "चुप")) {
            return Reply("")
        }

        if (l.contains("screenshot")) {
            return Reply("Screenshots aren't built into this version yet, Sagar. Android needs a separate screen-capture consent flow that I haven't added. You can use the power and volume-down buttons for now.")
        }

        // ----- memory -----
        if (re("^(please\\s+)?(remember|save (this|that|it)|note down|note that|store (this|that))\\b").containsMatchIn(t) ||
            l.contains("yaad rakh") || l.contains("याद रख")) return remember(t)
        if (l.contains("what did we discuss") || l.contains("what we discussed") || l.contains("what did we talk")) return recallChat()
        if (l.contains("remember about my project") || (l.contains("my projects") && l.contains("remember"))) return recallMemory("project")
        if (l.startsWith("what do you remember") || l.startsWith("what do you know about me")) return recallMemory(null)
        if (re("^(please\\s+)?(forget|delete (this )?(memory|note)|bhool)").containsMatchIn(t)) return forget(l)

        // ----- tasks -----
        re("^(add|create|new)\\s+(a\\s+)?task\\b[:,\\s]*(.*)").find(t)?.let { m ->
            val body = m.groupValues[3].trim()
            if (body.isEmpty()) return Reply("What should the task be, Sagar?")
            dao.addMemory(MemoryItem(category = "task", content = body))
            log("Task saved")
            return Reply("Task added: $body")
        }
        if (l.contains("my tasks") || l.contains("list tasks") || l.contains("show tasks") || l.contains("to-do") || l.contains("todo list")) {
            val tasks = dao.memoryByCat("task")
            return if (tasks.isEmpty()) Reply("You have no tasks stored, Sagar.")
            else Reply("Your tasks: " + tasks.reversed().joinToString("; ") { it.content.take(80) })
        }
        re("^remind me to (.+)$").find(t)?.let { m ->
            if (!re("\\d+\\s*(seconds?|secs?|minutes?|mins?|hours?|hrs?)").containsMatchIn(t)) {
                dao.addMemory(MemoryItem(category = "task", content = m.groupValues[1].trim()))
                return Reply("Saved as a task: ${m.groupValues[1].trim()}. Tell me a time if you'd like an actual timer.")
            }
        }

        // ----- device actions (all need approval) -----
        re("(remind me|set (a )?timer|timer|alarm after)[^0-9]*(\\d+)\\s*(seconds?|secs?|minutes?|mins?|hours?|hrs?)\\s*(?:to|for|that)?\\s*(.*)").find(t)?.let { m ->
            val n = m.groupValues[3].toInt()
            val u = m.groupValues[4].lowercase()
            val secs = n * (if (u.startsWith("h")) 3600 else if (u.startsWith("m")) 60 else 1)
            val msg = m.groupValues[5].ifBlank { re("remind me to (.+?) in \\d").find(t)?.groupValues?.get(1) ?: "Prometheus timer" }
            return ask("Timer for $n $u", "Should I set a timer for $n $u: $msg?") { ActionManager.setTimer(app, secs, msg) }
        }
        re("alarm\\s+(for|at)\\s+(\\d{1,2})(?::(\\d{2}))?\\s*(a\\.?m\\.?|p\\.?m\\.?)?").find(t)?.let { m ->
            var h = m.groupValues[2].toInt()
            val min = m.groupValues[3].ifBlank { "0" }.toInt()
            val ap = m.groupValues[4].lowercase()
            if (ap.startsWith("p") && h < 12) h += 12
            if (ap.startsWith("a") && h == 12) h = 0
            if (h > 23 || min > 59) return Reply("That doesn't look like a valid time, Sagar.")
            return ask("Alarm at %02d:%02d".format(h, min), "Should I set an alarm for %02d:%02d?".format(h, min)) { ActionManager.setAlarm(app, h, min, "Prometheus alarm") }
        }
        re("^(set )?(media )?volume\\s*(up|down|to\\s*(\\d{1,3}))").find(t)?.let { m ->
            val w = m.groupValues[3].lowercase()
            val pct = m.groupValues[4].ifBlank { null }?.toInt()
            val dir = if (w == "down") -1 else 1
            val d = if (pct != null) "Set volume to $pct%" else "Turn volume $w"
            return ask(d, "$d?") { ActionManager.volume(app, dir, pct) }
        }
        re("^(turn|switch)\\s+(on|off)\\b.*\\b(wi-?fi|bluetooth|airplane|location)").find(t)?.let { m ->
            val (key, act) = settingFor(m.groupValues[3].lowercase())
            return ask("Open $key settings", "Android doesn't let apps flip that switch. Should I open the $key settings page so you can?") { ActionManager.openSettings(app, act, key) }
        }
        if (re("^(open|launch|show|go to)\\b.*\\bsettings?\\b").containsMatchIn(t)) {
            val (key, act) = settingFor(l)
            return ask("Open $key settings", "Should I open $key settings?") { ActionManager.openSettings(app, act, key) }
        }
        re("^(open|go to|visit|launch)\\s+(the\\s+)?(website\\s+)?((https?://)?[\\w.-]+\\.[a-z]{2,}(/\\S*)?)$").find(t)?.let { m ->
            val u = m.groupValues[4].let { if (it.startsWith("http")) it else "https://$it" }
            return ask("Open $u", "Should I open $u?") { ActionManager.openUrl(app, u) }
        }

        // ----- research -----
        re("^(research|search|look up|google|find out|find educational resources|find resources|find tutorials|find courses)\\b\\s*(?:on|for|about|the web for)?\\s*(.*)").find(t)?.let { m ->
            val q = m.groupValues[2].trim()
            if (q.isEmpty()) return Reply("What should I research, Sagar?")
            return research(q)
        }
        if (re("\\b(latest|news)\\b").containsMatchIn(t)) return research(t)

        // ----- open app -----
        val appName = re("^(open|launch|start|run)\\s+(the\\s+)?(app\\s+)?(.+)$").find(t)?.groupValues?.get(4)
            ?: re("^(.+?)\\s+(kholo|khol do|खोलो|खोल दो)$").find(t)?.groupValues?.get(1)
        if (appName != null) {
            val hit = ActionManager.findApp(app, appName.trim())
                ?: return Reply("I couldn't find an installed app called ${appName.trim()}, Sagar.")
            return ask("Open ${hit.first}", "Should I open ${hit.first}?") { ActionManager.openApp(app, hit.first, hit.second) }
        }

        return chat()
    }

    private fun settingFor(l: String): Pair<String, String> {
        val map = listOf(
            "wifi" to Settings.ACTION_WIFI_SETTINGS, "wi-fi" to Settings.ACTION_WIFI_SETTINGS,
            "bluetooth" to Settings.ACTION_BLUETOOTH_SETTINGS, "display" to Settings.ACTION_DISPLAY_SETTINGS,
            "brightness" to Settings.ACTION_DISPLAY_SETTINGS, "sound" to Settings.ACTION_SOUND_SETTINGS,
            "volume" to Settings.ACTION_SOUND_SETTINGS, "battery" to Settings.ACTION_BATTERY_SAVER_SETTINGS,
            "location" to Settings.ACTION_LOCATION_SOURCE_SETTINGS, "airplane" to Settings.ACTION_AIRPLANE_MODE_SETTINGS,
            "storage" to Settings.ACTION_INTERNAL_STORAGE_SETTINGS, "apps" to Settings.ACTION_APPLICATION_SETTINGS,
            "date" to Settings.ACTION_DATE_SETTINGS, "language" to Settings.ACTION_LOCALE_SETTINGS
        )
        return map.firstOrNull { l.contains(it.first) } ?: ("main" to Settings.ACTION_SETTINGS)
    }

    // ----- memory handlers -----

    private fun categorize(l: String): String = when {
        l.contains("important") -> "important"
        l.contains("project") -> "project"
        re("\\b(i like|i prefer|my favou?rite|i love|i hate|i don't like)\\b").containsMatchIn(l) -> "preference"
        l.contains("knowledge") || l.contains("fact") -> "knowledge"
        else -> "important"
    }

    private suspend fun remember(t: String): Reply {
        var body = t.replace(re("^(please\\s+)?(remember|save (this|that|it)|note down|note that|store (this|that))\\b\\s*(this|that|it)?\\s*(as\\s+(an?\\s+)?(important\\s+)?(note|reminder|memory)?)?[:,\\-\\s]*"), "").trim()
        if (body.isBlank()) body = dao.recentChat(12).filter { it.role == "user" }.getOrNull(1)?.text.orEmpty()
        if (body.isBlank()) return Reply("There's nothing to save yet, Sagar. Tell me what to remember.")
        val cat = categorize(t.lowercase())
        dao.addMemory(MemoryItem(category = cat, content = body))
        log("Saved to local memory [$cat]")
        return Reply("Saved to your $cat memory, Sagar: ${body.take(120)}")
    }

    private suspend fun recallChat(): Reply {
        val prev = dao.recentChat(40).filter { it.role == "user" }.drop(1).take(6).map { it.text }
        if (prev.isEmpty()) return Reply("We haven't talked about anything yet, Sagar.")
        return Reply("Recently you told me: " + prev.reversed().joinToString("; ") { it.take(80) })
    }

    private suspend fun recallMemory(cat: String?): Reply {
        val items = if (cat == null) dao.allMemory() else dao.memoryByCat(cat)
        if (items.isEmpty()) return Reply(if (cat == null) "I haven't stored anything yet." else "I have no $cat entries stored yet.")
        return Reply((if (cat == null) "Here's what I have stored: " else "Your $cat notes: ") + items.take(8).joinToString("; ") { it.content.take(90) })
    }

    private suspend fun forget(l: String): Reply {
        val kw = l.replace(re("^(please\\s+)?(forget|delete|bhool)( about)?( this| that| my)?( information| memory| note| info)?"), "").trim(' ', '.')
        if (kw in setOf("everything", "all", "all memory", "all of it", "सब कुछ")) {
            return ask("Delete ALL stored memory", "This will erase everything I've stored about you. Are you sure?") {
                dao.clearMemory(); log("All memory deleted"); Reply("Done. All stored memory is deleted.")
            }
        }
        val all = dao.allMemory()
        val matches = if (kw.isBlank()) listOfNotNull(all.firstOrNull()) else all.filter { it.content.lowercase().contains(kw) }
        if (matches.isEmpty()) return Reply("I couldn't find anything stored matching that, Sagar.")
        val ids = matches.map { it.id }
        return ask("Delete ${ids.size} memory item(s)", "Delete ${ids.size} stored item(s), starting with \"${matches.first().content.take(60)}\"?") {
            ids.forEach { dao.deleteMemory(it) }
            log("Deleted ${ids.size} memory item(s)")
            Reply("Deleted ${ids.size} item(s) from memory.")
        }
    }

    // ----- AI + research -----

    private suspend fun research(q: String): Reply {
        log("Searching the web: ${q.take(50)}")
        val r = WebResearch.research(q, _lang.value == "hi" || isHindi(q)) { log(it) }
        return Reply(r.answer, r.sources, r.error)
    }

    private fun systemPrompt(): String {
        val humor = when (Prefs.humor) { "low" -> "light"; "medium" -> "moderate"; else -> "high" }
        return "You are PROMETHEUS, a voice-first personal AI assistant for Sagar. Always address him as Sagar. " +
            "Personality: intelligent, friendly and witty; humour level $humor, with the occasional clever dark joke when it fits, " +
            "but be calm and professional on serious matters (health, money, safety, grief). Never sound like a generic customer-service bot. " +
            "Reply in the language Sagar used (English, or Hindi in Devanagari). Your replies are spoken aloud: be concise, usually 1 to 4 sentences unless he asks for depth, and use no markdown. " +
            "Never claim you opened apps, saved memory, set alarms or searched the web; the app handles those separately. If you are unsure, say so."
    }

    private suspend fun chat(): Reply {
        val msgs = mutableListOf("system" to systemPrompt())
        if (Prefs.shareMemory) {
            val m = dao.allMemory().take(20)
            if (m.isNotEmpty()) msgs += "system" to ("Things Sagar asked you to remember:\n" + m.joinToString("\n") { "- [${it.category}] ${it.content}" })
        }
        dao.recentChat(9).reversed().forEach { msgs += it.role to it.text }
        log("Asking AI provider")
        return LlmClient.chat(msgs).fold(
            onSuccess = { Reply(it) },
            onFailure = { Reply(LlmClient.friendly(it), error = true) }
        )
    }
}

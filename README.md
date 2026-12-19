# PROMETHEUS — private voice assistant for Android (Phases 1–5)

Kotlin + Jetpack Compose + Room. No paid services. Target: Redmi Pad SE (4 GB).

## Get the APK (free, no Android Studio needed)
1. Create a free GitHub account and a NEW repository (private is fine).
2. Upload everything in this folder (including the hidden `.github` folder).
   If `.github/workflows/build.yml` doesn't upload, use "Add file → Create new file",
   type `.github/workflows/build.yml` as the name and paste the file contents.
3. Open the **Actions** tab → "Build Prometheus APK" → wait ~5–8 min.
4. Open the finished run → **Artifacts** → download `Prometheus-APK` → unzip → install the APK
   (allow "install unknown apps" for your browser/file manager).
If the build fails, copy the red error text and send it to me; I'll fix it.

Alternative: open this folder in Android Studio and press Run / Build APK.

## First-run setup
- Settings → pick Groq / Gemini / OpenRouter, paste a free API key from that provider.
  (Free tiers have limits; model names change, so edit the model field if a preset errors.)
- Settings → VOICE → tap voices to audition and select a male voice; lower Pitch for deeper.
- Tap TALK and grant the microphone permission.

## What works (by design)
- Orb UI with STANDBY / LISTENING / THINKING / SPEAKING / ERROR, code-rain background, system log, tablet layout.
- English + Hindi speech in and out (Android SpeechRecognizer + TTS), tap orb/TALK to interrupt speech.
- AI chat through any OpenAI-compatible provider, with conversation context, humour setting.
- Room memory: remember / recall / forget by voice or text, memory screen to inspect/delete, categories.
- Device actions (always asks YES/NO first): open app, open settings pages, open website,
  timer/alarm (handed to Clock app), media volume (read back to confirm), tasks.
- Web research: DuckDuckGo (Wikipedia fallback) → reads pages → AI summary with numbered source links.
- Optional background "Prometheus" listening via foreground service.

## Known limits (not hidden)
- NOT compiled or run by the author of this package; first build may need small fixes.
- Wake word is not a true local detector (see ListenService.kt). Upgrade path: Vosk/Porcupine.
- Screenshots are not implemented. Brightness/wifi toggling are blocked by Android; Prometheus opens the page instead.
- Device actions only run while the app is on screen. Timers/alarms can't be confirmed by Android.
- Settings use SharedPreferences (API key encrypted), not DataStore.
- DuckDuckGo may block automated requests sometimes; then Wikipedia is used.

package com.sagar.prometheus.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.SpeechRecognizer
import androidx.core.app.ServiceCompat
import com.sagar.prometheus.MainActivity
import com.sagar.prometheus.core.AssistantCore
import com.sagar.prometheus.core.Orb
import com.sagar.prometheus.data.Prefs
import com.sagar.prometheus.voice.Listener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Background "say Prometheus" listening. IMPORTANT: this uses Android's SpeechRecognizer in a loop,
 * which is NOT a true on-device wake-word engine (it may use Google's servers and may click/beep
 * on some devices). A dedicated local detector (e.g. Vosk/Porcupine) is the documented upgrade path.
 * The mic is only active while this notification is showing. Never starts by itself after reboot.
 */
class ListenService : Service() {
    companion object {
        const val ACTION_STOP = "com.sagar.prometheus.STOP"
        @Volatile var running = false
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val handler = Handler(Looper.getMainLooper())
    private var wake: Listener? = null
    private val wakeRe = Regex("prometh|प्रोमे|प्रोमि", RegexOption.IGNORE_CASE)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            Prefs.background = false
            stopSelf()
            return START_NOT_STICKY
        }
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel("listen", "Wake word listening", NotificationManager.IMPORTANCE_LOW))
        ServiceCompat.startForeground(this, 1, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        running = true
        Prefs.background = true
        if (wake == null) {
            wake = Listener(this, object : Listener.Callback {
                override fun onLevel(v: Float) {}
                override fun onPartial(t: String) {}
                override fun onResult(t: String) {
                    if (wakeRe.containsMatchIn(t)) {
                        val rest = t.replace(Regex("^.*?(prometheus|प्रोमेथियस|प्रोमिथियस)[,.!:\\s]*", RegexOption.IGNORE_CASE), "").trim()
                        if (rest.length > 2) AssistantCore.submit(t) else AssistantCore.onWake()
                    } else restart()
                }
                override fun onError(code: Int, msg: String) {
                    if (code == -1 || code == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                        AssistantCore.log("Wake listening stopped: $msg")
                        return
                    }
                    restart()
                }
            })
            scope.launch {
                AssistantCore.orb.collect { s ->
                    if (s == Orb.STANDBY || s == Orb.ERROR) restart() else wake?.stop()
                }
            }
            AssistantCore.log("Background wake listening ON (mic active)")
        }
        return START_STICKY
    }

    private fun restart() {
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({
            val s = AssistantCore.orb.value
            if (running && (s == Orb.STANDBY || s == Orb.ERROR)) wake?.start(Prefs.language)
        }, 800)
    }

    private fun notification(): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, Intent(this, ListenService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, "listen")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Prometheus is listening for its name")
            .setContentText("Microphone is active. Tap to open, or stop below.")
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, "Stop listening", stop).build())
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        running = false
        handler.removeCallbacksAndMessages(null)
        wake?.stop()
        wake = null
        scope.cancel()
        AssistantCore.log("Background wake listening OFF (mic released)")
        super.onDestroy()
    }
}

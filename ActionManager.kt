package com.sagar.prometheus.actions

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.provider.AlarmClock
import com.sagar.prometheus.core.AssistantCore
import com.sagar.prometheus.core.Reply

/**
 * Every device action goes through here, and only AFTER the user approved it in AssistantCore.
 * Replies only claim what Android actually reported.
 */
object ActionManager {
    private fun guard(): Reply? =
        if (AssistantCore.appVisible) null
        else Reply("I can only run device actions while Prometheus is open on screen, Sagar. Open the app and ask again.", error = true)

    private fun start(ctx: Context, i: Intent, ok: String, fail: String): Reply = try {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(i)
        Reply(ok)
    } catch (e: Exception) {
        Reply("$fail: ${e.message ?: e.javaClass.simpleName}", error = true)
    }

    fun findApp(ctx: Context, name: String): Pair<String, String>? {
        val pm = ctx.packageManager
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(i, 0).map { it.loadLabel(pm).toString() to it.activityInfo.packageName }
        val n = name.lowercase().trim()
        return apps.firstOrNull { it.first.lowercase() == n }
            ?: apps.firstOrNull { it.first.lowercase().contains(n) }
            ?: apps.firstOrNull { it.first.length > 2 && n.contains(it.first.lowercase()) }
    }

    fun openApp(ctx: Context, label: String, pkg: String): Reply {
        guard()?.let { return it }
        val i = ctx.packageManager.getLaunchIntentForPackage(pkg)
            ?: return Reply("Android gave me no launch entry for $label.", error = true)
        return start(ctx, i, "Android accepted the request to open $label.", "I couldn't open $label")
    }

    fun openSettings(ctx: Context, action: String, label: String): Reply {
        guard()?.let { return it }
        return start(ctx, Intent(action), "Android accepted the request to open $label settings.", "I couldn't open $label settings")
    }

    fun openUrl(ctx: Context, url: String): Reply {
        guard()?.let { return it }
        return start(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(url)), "Android accepted the request to open $url.", "I couldn't open that website")
    }

    fun setTimer(ctx: Context, seconds: Int, msg: String): Reply {
        guard()?.let { return it }
        val i = Intent(AlarmClock.ACTION_SET_TIMER)
            .putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            .putExtra(AlarmClock.EXTRA_MESSAGE, msg)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        return start(ctx, i,
            "I handed a timer for ${fmt(seconds)} to your Clock app. Android doesn't report back whether it started, so please glance at the Clock app to confirm.",
            "I couldn't set the timer")
    }

    fun setAlarm(ctx: Context, hour: Int, minute: Int, msg: String): Reply {
        guard()?.let { return it }
        val i = Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, hour)
            .putExtra(AlarmClock.EXTRA_MINUTES, minute)
            .putExtra(AlarmClock.EXTRA_MESSAGE, msg)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        return start(ctx, i,
            "I handed an alarm for %02d:%02d to your Clock app. Android doesn't report back whether it was saved, so please check the Clock app.".format(hour, minute),
            "I couldn't set the alarm")
    }

    /** dir: +1 / -1 steps; percent overrides. Reads the volume back from Android to confirm. */
    fun volume(ctx: Context, dir: Int, percent: Int?): Reply {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val before = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val step = (max / 7).coerceAtLeast(1)
        val target = if (percent != null) (max * percent.coerceIn(0, 100) / 100) else (before + dir * step).coerceIn(0, max)
        return try {
            am.setStreamVolume(AudioManager.STREAM_MUSIC, target, AudioManager.FLAG_SHOW_UI)
            val after = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            if (after == target) Reply("Media volume is now ${after * 100 / max} percent.")
            else Reply("Android didn't apply that change. Volume is at ${after * 100 / max} percent.", error = true)
        } catch (e: Exception) {
            Reply("I couldn't change the volume: ${e.message}", error = true)
        }
    }

    private fun fmt(s: Int) = when {
        s % 3600 == 0 -> "${s / 3600} hour(s)"
        s % 60 == 0 -> "${s / 60} minute(s)"
        else -> "$s seconds"
    }
}

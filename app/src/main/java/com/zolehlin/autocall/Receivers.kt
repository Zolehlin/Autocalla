package com.zolehlin.autocall

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.CallLog
import android.telecom.TelecomManager
import android.telephony.PhoneNumberUtils

private const val RETRY_DELAY = 75_000L
private const val WAIT_DELAY = 20_000L

object Notifier {
    private const val CHANNEL = "autocall_results"

    fun show(context: Context, title: String, text: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return
        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Call results", NotificationManager.IMPORTANCE_DEFAULT)
            )
            val n = Notification.Builder(context, CHANNEL)
                .setSmallIcon(android.R.drawable.sym_call_outgoing)
                .setContentTitle(title)
                .setContentText(text)
                .setAutoCancel(true)
                .build()
            nm.notify((System.currentTimeMillis() % 100000L).toInt(), n)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}

class CallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra("id", -1)
        val isRetry = intent.getBooleanExtra("retry", false)
        val all = ScheduleStore.load(context)
        val s = all.firstOrNull { it.id == id } ?: return
        if (!s.enabled) return
        val number = s.number
        val now = System.currentTimeMillis()

        if (!isRetry) {
            val sessionStart = now - (now % 60_000L)
            if (s.days.isNotEmpty()) Scheduler.schedule(context, s)

            if (now < s.pausedUntil) {
                log(context, s, "Skipped (paused)")
                disableOneShot(context, all, s)
                return
            }

            placeCall(context, number)
            val stopAt = computeStopAt(s, sessionStart)
            if (stopAt > 0L) {
                Scheduler.scheduleRetry(context, s, sessionStart, stopAt, RETRY_DELAY)
            } else {
                finish(context, all, s, "Call placed")
            }
            return
        }

        val sessionStart = intent.getLongExtra("sessionStart", 0L)
        val stopAt = intent.getLongExtra("stopAt", 0L)

        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (audio.mode == AudioManager.MODE_IN_CALL || audio.mode == AudioManager.MODE_RINGTONE) {
            if (now < stopAt) {
                Scheduler.scheduleRetry(context, s, sessionStart, stopAt, WAIT_DELAY)
            } else {
                finish(context, all, s, "Answered")
            }
            return
        }

        if (wasAnswered(context, number, sessionStart)) {
            finish(context, all, s, "Answered")
            return
        }

        if (now >= stopAt) {
            if (s.backupNumber.isNotBlank()) {
                placeCall(context, s.backupNumber)
                val who = s.backupName.ifBlank { s.backupNumber }
                finish(context, all, s, "No answer, called backup: $who")
            } else {
                finish(context, all, s, "No answer")
            }
            return
        }

        placeCall(context, number)
        Scheduler.scheduleRetry(context, s, sessionStart, stopAt, RETRY_DELAY)
    }

    private fun computeStopAt(s: CallSchedule, start: Long): Long {
        if (s.stopHour < 0 || s.stopMinute < 0) return 0L
        val diff = ((s.stopHour * 60 + s.stopMinute) - (s.hour * 60 + s.minute) + 1440) % 1440
        if (diff == 0) return 0L
        return start + diff * 60_000L
    }

    private fun log(context: Context, s: CallSchedule, result: String) {
        HistoryStore.add(
            context,
            HistoryEntry(System.currentTimeMillis(), s.name, s.number, result)
        )
    }

    private fun finish(context: Context, all: List<CallSchedule>, s: CallSchedule, result: String) {
        log(context, s, result)
        Notifier.show(context, "Autocall", "${s.name}: $result")
        disableOneShot(context, all, s)
    }

    private fun disableOneShot(context: Context, all: List<CallSchedule>, s: CallSchedule) {
        if (s.days.isEmpty()) {
            ScheduleStore.save(
                context,
                all.map { if (it.id == s.id) it.copy(enabled = false) else it }
            )
        }
    }

    private fun placeCall(context: Context, number: String) {
        if (context.checkSelfPermission(Manifest.permission.CALL_PHONE) !=
            PackageManager.PERMISSION_GRANTED
        ) return
        try {
            val telecom = context.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
            telecom.placeCall(Uri.fromParts("tel", number, null), Bundle())
        } catch (e: SecurityException) {
            e.printStackTrace()
        }
    }

    private fun wasAnswered(context: Context, number: String, since: Long): Boolean {
        if (context.checkSelfPermission(Manifest.permission.READ_CALL_LOG) !=
            PackageManager.PERMISSION_GRANTED
        ) return true
        val cursor = context.contentResolver.query(
            CallLog.Calls.CONTENT_URI,
            arrayOf(CallLog.Calls.NUMBER, CallLog.Calls.DURATION),
            "${CallLog.Calls.TYPE} = ? AND ${CallLog.Calls.DATE} >= ?",
            arrayOf(CallLog.Calls.OUTGOING_TYPE.toString(), since.toString()),
            null
        ) ?: return true
        cursor.use {
            while (it.moveToNext()) {
                val n = it.getString(0) ?: continue
                val duration = it.getLong(1)
                if (duration > 0 && PhoneNumberUtils.compare(context, n, number)) return true
            }
        }
        return false
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            Scheduler.scheduleAll(context)
        }
    }
}

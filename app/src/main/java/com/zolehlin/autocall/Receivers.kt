package com.zolehlin.autocall

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.provider.CallLog
import android.telecom.TelecomManager
import android.telephony.PhoneNumberUtils

private const val RETRY_DELAY = 75_000L
private const val WAIT_DELAY = 20_000L

class CallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra("id", -1)
        val number = intent.getStringExtra("number") ?: return
        val isRetry = intent.getBooleanExtra("retry", false)
        val all = ScheduleStore.load(context)
        val s = all.firstOrNull { it.id == id } ?: return
        val now = System.currentTimeMillis()

        if (!isRetry) {
            val sessionStart = now - (now % 60_000L)
            val stopAt = computeStopAt(s, sessionStart)
            placeCall(context, number)
            if (s.days.isNotEmpty()) Scheduler.schedule(context, s)
            if (stopAt > 0L) {
                Scheduler.scheduleRetry(context, s, sessionStart, stopAt, RETRY_DELAY)
            } else {
                endSession(context, all, s)
            }
            return
        }

        val sessionStart = intent.getLongExtra("sessionStart", 0L)
        val stopAt = intent.getLongExtra("stopAt", 0L)

        if (!s.enabled) return

        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (audio.mode == AudioManager.MODE_IN_CALL || audio.mode == AudioManager.MODE_RINGTONE) {
            if (now < stopAt) {
                Scheduler.scheduleRetry(context, s, sessionStart, stopAt, WAIT_DELAY)
            } else {
                endSession(context, all, s)
            }
            return
        }

        if (wasAnswered(context, number, sessionStart) || now >= stopAt) {
            endSession(context, all, s)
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

    private fun endSession(context: Context, all: List<CallSchedule>, s: CallSchedule) {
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

package com.zolehlin.autocall

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

data class CallSchedule(
    val id: Int,
    val name: String,
    val number: String,
    val hour: Int,
    val minute: Int,
    val days: List<Int>,
    val enabled: Boolean,
    val stopHour: Int = -1,
    val stopMinute: Int = -1,
    val pausedUntil: Long = 0L,
    val backupName: String = "",
    val backupNumber: String = ""
)

data class HistoryEntry(
    val time: Long,
    val name: String,
    val number: String,
    val result: String
)

object ScheduleStore {
    private const val PREFS = "autocall"
    private const val KEY = "schedules"

    fun toJson(list: List<CallSchedule>): String {
        val arr = JSONArray()
        for (s in list) {
            val o = JSONObject()
            o.put("id", s.id)
            o.put("name", s.name)
            o.put("number", s.number)
            o.put("hour", s.hour)
            o.put("minute", s.minute)
            o.put("days", JSONArray(s.days))
            o.put("enabled", s.enabled)
            o.put("stopHour", s.stopHour)
            o.put("stopMinute", s.stopMinute)
            o.put("pausedUntil", s.pausedUntil)
            o.put("backupName", s.backupName)
            o.put("backupNumber", s.backupNumber)
            arr.put(o)
        }
        return arr.toString(2)
    }

    fun fromJson(text: String): List<CallSchedule> {
        val arr = JSONArray(text)
        val list = mutableListOf<CallSchedule>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val daysArr = o.optJSONArray("days") ?: JSONArray()
            val days = mutableListOf<Int>()
            for (d in 0 until daysArr.length()) days.add(daysArr.getInt(d))
            list.add(
                CallSchedule(
                    o.getInt("id"),
                    o.optString("name", ""),
                    o.getString("number"),
                    o.optInt("hour", 8),
                    o.optInt("minute", 0),
                    days,
                    o.optBoolean("enabled", true),
                    o.optInt("stopHour", -1),
                    o.optInt("stopMinute", -1),
                    o.optLong("pausedUntil", 0L),
                    o.optString("backupName", ""),
                    o.optString("backupNumber", "")
                )
            )
        }
        return list
    }

    fun load(context: Context): List<CallSchedule> {
        val text = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, "[]") ?: "[]"
        return try {
            fromJson(text)
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun save(context: Context, list: List<CallSchedule>) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, toJson(list)).apply()
    }
}

object HistoryStore {
    private const val PREFS = "autocall"
    private const val KEY = "history"
    private const val MAX = 60

    fun load(context: Context): List<HistoryEntry> {
        val text = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, "[]") ?: "[]"
        return try {
            val arr = JSONArray(text)
            val list = mutableListOf<HistoryEntry>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    HistoryEntry(
                        o.optLong("t", 0L),
                        o.optString("n", ""),
                        o.optString("p", ""),
                        o.optString("r", "")
                    )
                )
            }
            list
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun add(context: Context, entry: HistoryEntry) {
        val list = (listOf(entry) + load(context)).take(MAX)
        val arr = JSONArray()
        for (h in list) {
            val o = JSONObject()
            o.put("t", h.time)
            o.put("n", h.name)
            o.put("p", h.number)
            o.put("r", h.result)
            arr.put(o)
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, arr.toString()).apply()
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, "[]").apply()
    }
}

object Scheduler {
    fun nextTime(s: CallSchedule): Long {
        val now = System.currentTimeMillis()
        val cal = Calendar.getInstance()
        for (offset in 0..7) {
            cal.timeInMillis = now
            cal.add(Calendar.DAY_OF_YEAR, offset)
            cal.set(Calendar.HOUR_OF_DAY, s.hour)
            cal.set(Calendar.MINUTE, s.minute)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            val dayOk = s.days.isEmpty() || s.days.contains(cal.get(Calendar.DAY_OF_WEEK))
            if (dayOk && cal.timeInMillis > now) return cal.timeInMillis
        }
        return now + 24L * 60 * 60 * 1000
    }

    private fun pending(context: Context, s: CallSchedule): PendingIntent {
        val intent = Intent(context, CallReceiver::class.java)
        intent.putExtra("id", s.id)
        intent.putExtra("number", s.number)
        return PendingIntent.getBroadcast(
            context, s.id, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun retryPending(
        context: Context,
        s: CallSchedule,
        sessionStart: Long,
        stopAt: Long
    ): PendingIntent {
        val intent = Intent(context, CallReceiver::class.java)
        intent.putExtra("id", s.id)
        intent.putExtra("number", s.number)
        intent.putExtra("retry", true)
        intent.putExtra("sessionStart", sessionStart)
        intent.putExtra("stopAt", stopAt)
        return PendingIntent.getBroadcast(
            context, -s.id - 1, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun schedule(context: Context, s: CallSchedule) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        try {
            if (!s.enabled) {
                am.cancel(pending(context, s))
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextTime(s), pending(context, s))
            }
        } catch (e: SecurityException) {
            e.printStackTrace()
        }
    }

    fun scheduleRetry(
        context: Context,
        s: CallSchedule,
        sessionStart: Long,
        stopAt: Long,
        delayMs: Long
    ) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        try {
            am.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                System.currentTimeMillis() + delayMs,
                retryPending(context, s, sessionStart, stopAt)
            )
        } catch (e: SecurityException) {
            e.printStackTrace()
        }
    }

    fun cancel(context: Context, s: CallSchedule) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(pending(context, s))
        am.cancel(retryPending(context, s, 0L, 0L))
    }

    fun scheduleAll(context: Context) {
        ScheduleStore.load(context).forEach { schedule(context, it) }
    }
}

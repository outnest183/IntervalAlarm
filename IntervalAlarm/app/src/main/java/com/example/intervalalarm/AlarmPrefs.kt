package com.example.intervalalarm

import android.content.Context
import java.util.Calendar

data class AlarmConfig(
    val enabled: Boolean = false,
    val intervalHours: Int = 1,
    val intervalMinutes: Int = 0,
    val startMinutesOfDay: Int = 9 * 60,   // 0..1440 (00:00 .. 24:00)
    val endMinutesOfDay: Int = 18 * 60,    // 0..1440 (00:00 .. 24:00)
    val enabledDays: Set<Int> = setOf(
        Calendar.MONDAY,
        Calendar.TUESDAY,
        Calendar.WEDNESDAY,
        Calendar.THURSDAY,
        Calendar.FRIDAY
    ),
    val nextTriggerAtMillis: Long = 0L,
    val ringCount: Int = 0
) {
    val intervalTotalMinutes: Int
        get() = (intervalHours * 60 + intervalMinutes).coerceAtLeast(1)
}

object AlarmPrefs {
    private const val PREFS_NAME = "interval_alarm_prefs"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_INTERVAL_HOURS = "interval_hours"
    private const val KEY_INTERVAL_MINUTES = "interval_minutes"
    private const val KEY_START_MIN = "start_min"
    private const val KEY_END_MIN = "end_min"
    private const val KEY_DAYS = "enabled_days"
    private const val KEY_NEXT_TRIGGER = "next_trigger"
    private const val KEY_RING_COUNT = "ring_count"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(context: Context): AlarmConfig {
        val p = prefs(context)
        val defaultDays = setOf(
            Calendar.MONDAY.toString(),
            Calendar.TUESDAY.toString(),
            Calendar.WEDNESDAY.toString(),
            Calendar.THURSDAY.toString(),
            Calendar.FRIDAY.toString()
        )
        val days = (p.getStringSet(KEY_DAYS, defaultDays) ?: defaultDays)
            .mapNotNull { it.toIntOrNull() }
            .toSet()

        return AlarmConfig(
            enabled = p.getBoolean(KEY_ENABLED, false),
            intervalHours = p.getInt(KEY_INTERVAL_HOURS, 1),
            intervalMinutes = p.getInt(KEY_INTERVAL_MINUTES, 0),
            startMinutesOfDay = p.getInt(KEY_START_MIN, 9 * 60),
            endMinutesOfDay = p.getInt(KEY_END_MIN, 18 * 60),
            enabledDays = days,
            nextTriggerAtMillis = p.getLong(KEY_NEXT_TRIGGER, 0L),
            ringCount = p.getInt(KEY_RING_COUNT, 0)
        )
    }

    fun save(context: Context, config: AlarmConfig) {
        prefs(context).edit()
            .putBoolean(KEY_ENABLED, config.enabled)
            .putInt(KEY_INTERVAL_HOURS, config.intervalHours)
            .putInt(KEY_INTERVAL_MINUTES, config.intervalMinutes)
            .putInt(KEY_START_MIN, config.startMinutesOfDay)
            .putInt(KEY_END_MIN, config.endMinutesOfDay)
            .putStringSet(KEY_DAYS, config.enabledDays.map { it.toString() }.toSet())
            .putLong(KEY_NEXT_TRIGGER, config.nextTriggerAtMillis)
            .putInt(KEY_RING_COUNT, config.ringCount)
            .apply()
    }

    fun incrementRingCount(context: Context): Int {
        val p = prefs(context)
        val newCount = p.getInt(KEY_RING_COUNT, 0) + 1
        p.edit().putInt(KEY_RING_COUNT, newCount).apply()
        return newCount
    }

    fun resetRingCount(context: Context) {
        prefs(context).edit().putInt(KEY_RING_COUNT, 0).apply()
    }

    fun updateNextTrigger(context: Context, triggerMillis: Long) {
        prefs(context).edit().putLong(KEY_NEXT_TRIGGER, triggerMillis).apply()
    }
}

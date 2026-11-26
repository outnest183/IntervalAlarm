package com.example.intervalalarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.util.Calendar

object AlarmScheduler {
    private const val ALARM_REQUEST_CODE = 1001

    /**
     * 计算下一次合法的闹钟触发时间（毫秒时间戳）：
     * - 基准时间为 nowMillis + interval
     * - 必须落在用户选定的星期与 [startMinutesOfDay, endMinutesOfDay] 时段内
     * - 支持 00:00-24:00（全天）以及跨午夜时段（如 22:00-06:00）
     */
    fun computeNextTriggerMillis(config: AlarmConfig, nowMillis: Long = System.currentTimeMillis()): Long? {
        if (!config.enabled || config.enabledDays.isEmpty()) return null

        val intervalMs = config.intervalTotalMinutes * 60_000L
        val candidate = Calendar.getInstance().apply {
            timeInMillis = nowMillis + intervalMs
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        // 如果截断秒后不晚于 nowMillis + intervalMs - 1000，保留精确秒数以避免提前触发
        if (candidate.timeInMillis <= nowMillis) {
            candidate.timeInMillis = nowMillis + intervalMs
        }

        val startMin = config.startMinutesOfDay.coerceIn(0, 1440)
        val endMin = config.endMinutesOfDay.coerceIn(0, 1440)
        val isFullDay = (startMin == 0 && endMin == 1440) || (startMin == endMin)

        // 最多向后查找 14 天
        for (attempt in 0..14) {
            val dow = candidate.get(Calendar.DAY_OF_WEEK)
            val minuteOfDay = candidate.get(Calendar.HOUR_OF_DAY) * 60 + candidate.get(Calendar.MINUTE)

            if (isFullDay) {
                if (dow in config.enabledDays) {
                    return candidate.timeInMillis
                }
                moveToStartOfNextDay(candidate, 0)
                continue
            }

            if (startMin < endMin) {
                // 当天时段，例如 09:00 - 18:00
                if (dow in config.enabledDays) {
                    if (minuteOfDay < startMin) {
                        setMinuteOfDay(candidate, startMin)
                        if (candidate.timeInMillis > nowMillis) return candidate.timeInMillis
                    } else if (minuteOfDay <= endMin) {
                        return candidate.timeInMillis
                    }
                }
                moveToStartOfNextDay(candidate, startMin)
            } else {
                // 跨午夜时段，例如 22:00 - 06:00
                // 凌晨 [0, endMin] 归属于前一天的星期是否启用
                val prevDow = previousDayOfWeek(dow)
                if (minuteOfDay <= endMin && prevDow in config.enabledDays) {
                    return candidate.timeInMillis
                }
                if (dow in config.enabledDays) {
                    if (minuteOfDay >= startMin) {
                        return candidate.timeInMillis
                    }
                    if (minuteOfDay > endMin) {
                        setMinuteOfDay(candidate, startMin)
                        if (candidate.timeInMillis > nowMillis) return candidate.timeInMillis
                    }
                }
                moveToStartOfNextDay(candidate, startMin)
            }
        }
        return null
    }

    private fun setMinuteOfDay(cal: Calendar, minuteOfDay: Int) {
        if (minuteOfDay >= 1440) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
        } else {
            cal.set(Calendar.HOUR_OF_DAY, minuteOfDay / 60)
            cal.set(Calendar.MINUTE, minuteOfDay % 60)
        }
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
    }

    private fun moveToStartOfNextDay(cal: Calendar, startMin: Int) {
        cal.add(Calendar.DAY_OF_YEAR, 1)
        setMinuteOfDay(cal, startMin)
    }

    private fun previousDayOfWeek(dow: Int): Int {
        return if (dow == Calendar.SUNDAY) Calendar.SATURDAY else dow - 1
    }

    fun scheduleNext(context: Context, fromMillis: Long = System.currentTimeMillis()): Long? {
        val config = AlarmPrefs.load(context)
        val nextMillis = computeNextTriggerMillis(config, fromMillis)
        if (nextMillis == null) {
            cancel(context)
            return null
        }

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pendingIntent = buildAlarmPendingIntent(context)

        // 使用 setAlarmClock：在小米 MIUI/HyperOS 与 Android Doze 模式下优先级最高、最不易被延迟
        val showIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val canUseExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            alarmManager.canScheduleExactAlarms()

        if (canUseExact) {
            val info = AlarmManager.AlarmClockInfo(nextMillis, showIntent)
            alarmManager.setAlarmClock(info, pendingIntent)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextMillis, pendingIntent)
        }

        AlarmPrefs.updateNextTrigger(context, nextMillis)
        return nextMillis
    }

    fun cancel(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(buildAlarmPendingIntent(context))
        AlarmPrefs.updateNextTrigger(context, 0L)
    }

    private fun buildAlarmPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java)
        return PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

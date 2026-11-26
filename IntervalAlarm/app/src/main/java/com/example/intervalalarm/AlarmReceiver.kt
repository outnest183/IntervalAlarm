package com.example.intervalalarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val config = AlarmPrefs.load(context)
        if (!config.enabled) return

        // 1. 计数 +1
        val newCount = AlarmPrefs.incrementRingCount(context)

        // 2. 立即安排下一次间隔闹钟
        AlarmScheduler.scheduleNext(context)

        // 3. 启动前台响铃服务（持续响铃直到手动关闭）
        val serviceIntent = Intent(context, AlarmRingingService::class.java).apply {
            action = AlarmRingingService.ACTION_START
            putExtra(AlarmRingingService.EXTRA_RING_COUNT, newCount)
        }
        ContextCompat.startForegroundService(context, serviceIntent)
    }
}

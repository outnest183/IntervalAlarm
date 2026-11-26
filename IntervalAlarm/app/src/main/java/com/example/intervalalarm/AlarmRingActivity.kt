package com.example.intervalalarm

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AlarmRingActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 锁屏显示并点亮屏幕
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setContentView(R.layout.activity_alarm_ring)

        // 禁止按返回键误关闭，必须点击“关闭闹钟”按钮
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // 不响应返回键，确保持续响铃直到手动点击关闭
            }
        })

        val count = intent.getIntExtra(
            AlarmRingingService.EXTRA_RING_COUNT,
            AlarmPrefs.load(this).ringCount
        )
        val tvTime = findViewById<TextView>(R.id.tvRingTime)
        val tvCount = findViewById<TextView>(R.id.tvRingCountInfo)
        val btnStop = findViewById<Button>(R.id.btnStopAlarm)

        tvTime.text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        tvCount.text = "累计响铃次数：$count"

        btnStop.setOnClickListener {
            val stopIntent = Intent(this, AlarmRingingService::class.java).apply {
                action = AlarmRingingService.ACTION_STOP
            }
            startService(stopIntent)
            finish()
        }
    }
}

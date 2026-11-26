package com.example.intervalalarm

import android.Manifest
import android.app.AlarmManager
import android.app.TimePickerDialog
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.switchmaterial.SwitchMaterial
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var switchEnable: SwitchMaterial
    private lateinit var etHours: EditText
    private lateinit var etMinutes: EditText
    private lateinit var btnStartTime: Button
    private lateinit var btnEndTime: Button
    private lateinit var btnFullDay: Button
    private lateinit var btnWorkdays: Button
    private lateinit var btnAllDays: Button
    private lateinit var tvRingCount: TextView
    private lateinit var btnResetCount: Button
    private lateinit var tvNextAlarm: TextView
    private lateinit var btnSaveAndApply: Button
    private lateinit var btnMiuiGuide: Button

    private lateinit var dayCheckBoxes: Map<Int, CheckBox>

    private var startMinOfDay: Int = 9 * 60
    private var endMinOfDay: Int = 18 * 60

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            Toast.makeText(this, "未授予通知权限，锁屏可能无法弹出提醒", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        bindViews()
        setupListeners()
        requestNeededPermissions()
    }

    override fun onResume() {
        super.onResume()
        loadStateToUi()
    }

    private fun bindViews() {
        switchEnable = findViewById(R.id.switchEnable)
        etHours = findViewById(R.id.etHours)
        etMinutes = findViewById(R.id.etMinutes)
        btnStartTime = findViewById(R.id.btnStartTime)
        btnEndTime = findViewById(R.id.btnEndTime)
        btnFullDay = findViewById(R.id.btnFullDay)
        btnWorkdays = findViewById(R.id.btnWorkdays)
        btnAllDays = findViewById(R.id.btnAllDays)
        tvRingCount = findViewById(R.id.tvRingCount)
        btnResetCount = findViewById(R.id.btnResetCount)
        tvNextAlarm = findViewById(R.id.tvNextAlarm)
        btnSaveAndApply = findViewById(R.id.btnSaveAndApply)
        btnMiuiGuide = findViewById(R.id.btnMiuiGuide)

        dayCheckBoxes = mapOf(
            Calendar.MONDAY to findViewById(R.id.cbMon),
            Calendar.TUESDAY to findViewById(R.id.cbTue),
            Calendar.WEDNESDAY to findViewById(R.id.cbWed),
            Calendar.THURSDAY to findViewById(R.id.cbThu),
            Calendar.FRIDAY to findViewById(R.id.cbFri),
            Calendar.SATURDAY to findViewById(R.id.cbSat),
            Calendar.SUNDAY to findViewById(R.id.cbSun)
        )
    }

    private fun setupListeners() {
        btnStartTime.setOnClickListener {
            showTimePicker(startMinOfDay, allow24 = false) { picked ->
                startMinOfDay = picked
                updateTimeButtons()
            }
        }

        btnEndTime.setOnClickListener {
            showEndTimeDialog()
        }

        btnFullDay.setOnClickListener {
            startMinOfDay = 0
            endMinOfDay = 1440
            updateTimeButtons()
        }

        btnWorkdays.setOnClickListener {
            val workdays = setOf(
                Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY,
                Calendar.THURSDAY, Calendar.FRIDAY
            )
            dayCheckBoxes.forEach { (day, cb) -> cb.isChecked = day in workdays }
        }

        btnAllDays.setOnClickListener {
            dayCheckBoxes.values.forEach { it.isChecked = true }
        }

        btnResetCount.setOnClickListener {
            AlarmPrefs.resetRingCount(this)
            tvRingCount.text = "0"
            Toast.makeText(this, "计数器已清零", Toast.LENGTH_SHORT).show()
        }

        btnSaveAndApply.setOnClickListener {
            saveAndSchedule()
        }

        switchEnable.setOnCheckedChangeListener { _, _ ->
            // 由用户点击“保存并生效”统一落盘，或直接切换开关时即时生效
        }

        btnMiuiGuide.setOnClickListener {
            showMiuiPermissionDialog()
        }
    }

    private fun loadStateToUi() {
        val config = AlarmPrefs.load(this)
        switchEnable.isChecked = config.enabled
        etHours.setText(config.intervalHours.toString())
        etMinutes.setText(config.intervalMinutes.toString())
        startMinOfDay = config.startMinutesOfDay
        endMinOfDay = config.endMinutesOfDay
        updateTimeButtons()

        dayCheckBoxes.forEach { (day, cb) ->
            cb.isChecked = day in config.enabledDays
        }

        tvRingCount.text = config.ringCount.toString()
        updateNextAlarmText(config.enabled, config.nextTriggerAtMillis)
    }

    private fun saveAndSchedule() {
        val hours = etHours.text.toString().trim().toIntOrNull() ?: 0
        val minutes = etMinutes.text.toString().trim().toIntOrNull() ?: 0

        if (hours < 0 || minutes < 0 || minutes > 59) {
            Toast.makeText(this, "请输入有效的时间间隔（分钟范围 0-59）", Toast.LENGTH_SHORT).show()
            return
        }
        if (hours == 0 && minutes == 0) {
            Toast.makeText(this, "间隔时间不能为 0", Toast.LENGTH_SHORT).show()
            return
        }

        val selectedDays = dayCheckBoxes.filterValues { it.isChecked }.keys
        if (switchEnable.isChecked && selectedDays.isEmpty()) {
            Toast.makeText(this, "请至少选择一个星期", Toast.LENGTH_SHORT).show()
            return
        }

        val current = AlarmPrefs.load(this)
        val newConfig = current.copy(
            enabled = switchEnable.isChecked,
            intervalHours = hours,
            intervalMinutes = minutes,
            startMinutesOfDay = startMinOfDay,
            endMinutesOfDay = endMinOfDay,
            enabledDays = selectedDays
        )
        AlarmPrefs.save(this, newConfig)

        if (newConfig.enabled) {
            checkExactAlarmPermission()
            val next = AlarmScheduler.scheduleNext(this)
            updateNextAlarmText(true, next ?: 0L)
            Toast.makeText(this, "已开启间隔闹钟", Toast.LENGTH_SHORT).show()
        } else {
            AlarmScheduler.cancel(this)
            updateNextAlarmText(false, 0L)
            Toast.makeText(this, "已关闭间隔闹钟", Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateTimeButtons() {
        btnStartTime.text = formatMinutesOfDay(startMinOfDay)
        btnEndTime.text = formatMinutesOfDay(endMinOfDay)
    }

    private fun formatMinutesOfDay(totalMinutes: Int): String {
        if (totalMinutes >= 1440) return "24:00"
        val h = totalMinutes / 60
        val m = totalMinutes % 60
        return String.format(Locale.getDefault(), "%02d:%02d", h, m)
    }

    private fun showTimePicker(currentMin: Int, allow24: Boolean, onPicked: (Int) -> Unit) {
        val h = (currentMin / 60).coerceIn(0, 23)
        val m = (currentMin % 60).coerceIn(0, 59)
        TimePickerDialog(this, { _, hourOfDay, minute ->
            val picked = hourOfDay * 60 + minute
            onPicked(if (allow24 && picked == 0) 1440 else picked)
        }, h, m, true).show()
    }

    private fun showEndTimeDialog() {
        val options = arrayOf("自定义结束时间 (00:00 - 23:59)", "设为 24:00（当天结束）")
        AlertDialog.Builder(this)
            .setTitle("选择结束时间")
            .setItems(options) { _, which ->
                if (which == 0) {
                    showTimePicker(endMinOfDay.coerceAtMost(1439), allow24 = false) { picked ->
                        endMinOfDay = picked
                        updateTimeButtons()
                    }
                } else {
                    endMinOfDay = 1440
                    updateTimeButtons()
                }
            }
            .show()
    }

    private fun updateNextAlarmText(enabled: Boolean, nextMillis: Long) {
        if (!enabled || nextMillis <= 0L) {
            tvNextAlarm.text = "下次响铃：未开启"
            return
        }
        val sdf = SimpleDateFormat("yyyy-MM-dd (E) HH:mm", Locale.CHINA)
        tvNextAlarm.text = "下次响铃：${sdf.format(Date(nextMillis))}"
    }

    private fun requestNeededPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun checkExactAlarmPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val am = getSystemService(Context.ALARM_SERVICE) as AlarmManager
            if (!am.canScheduleExactAlarms()) {
                AlertDialog.Builder(this)
                    .setTitle("需要精确闹钟权限")
                    .setMessage("为保证后台准时响铃，请在系统设置中允许本应用设置“闹钟和提醒”。")
                    .setPositiveButton("去设置") { _, _ ->
                        startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                            data = Uri.parse("package:$packageName")
                        })
                    }
                    .setNegativeButton("稍后", null)
                    .show()
            }
        }
    }

    private fun showMiuiPermissionDialog() {
        val items = arrayOf(
            "1. 忽略电池优化（省电策略设为无限制）",
            "2. 打开小米自启动管理",
            "3. 打开应用权限详情（允许锁屏显示/后台弹出界面）"
        )
        AlertDialog.Builder(this)
            .setTitle("小米手机后台保活设置")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> requestIgnoreBatteryOptimization()
                    1 -> openMiuiAutoStart()
                    2 -> openAppDetailsSettings()
                }
            }
            .setNegativeButton("关闭", null)
            .show()
    }

    private fun requestIgnoreBatteryOptimization() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (!pm.isIgnoringBatteryOptimizations(packageName)) {
            try {
                startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:$packageName")
                })
            } catch (_: Exception) {
                openAppDetailsSettings()
            }
        } else {
            Toast.makeText(this, "已开启忽略电池优化", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openMiuiAutoStart() {
        try {
            val intent = Intent().apply {
                component = ComponentName(
                    "com.miui.securitycenter",
                    "com.miui.permcenter.autostart.AutoStartManagementActivity"
                )
            }
            startActivity(intent)
        } catch (_: Exception) {
            openAppDetailsSettings()
        }
    }

    private fun openAppDetailsSettings() {
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:$packageName")
        })
    }
}

package com.example.siri

import android.app.NotificationManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.provider.AlarmClock
import android.net.wifi.WifiManager
import android.bluetooth.BluetoothManager
import android.media.AudioManager
import android.os.PowerManager
import android.provider.CalendarContract
import android.provider.Settings
import android.view.KeyEvent
import android.util.Log

class SystemManager(private val context: Context) {

    fun openApp(appName: String) {
        val pm = context.packageManager
        val intent = pm.getLaunchIntentForPackage(appName) ?: run {
            val packages = pm.getInstalledApplications(0)
            packages.find { it.loadLabel(pm).toString().contains(appName, ignoreCase = true) }?.packageName?.let {
                pm.getLaunchIntentForPackage(it)
            }
        }
        
        intent?.let {
            it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(it)
        }
    }

    fun setAlarm(message: String, hour: Int, minute: Int) {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_MESSAGE, message)
            putExtra(AlarmClock.EXTRA_HOUR, hour)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun startTimer(message: String, seconds: Int) {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_MESSAGE, message)
            putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun controlDevice(target: String, value: String) {
        when (target.lowercase()) {
            "wifi" -> {
                val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
                @Suppress("DEPRECATION")
                wifiManager.isWifiEnabled = value == "on"
            }
            "bluetooth" -> {
                val bluetoothAdapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
                if (value == "on") bluetoothAdapter?.enable() else bluetoothAdapter?.disable()
            }
            "volume" -> {
                val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                when (value) {
                    "up" -> audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, 0)
                    "down" -> audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, 0)
                    "max" -> audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC), 0)
                    "min" -> audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0)
                }
            }
            "speaker" -> {
                val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                audioManager.isSpeakerphoneOn = value == "on"
            }
            "screen" -> {
                if (value == "off") lockScreen() else wakeUpScreen()
            }
            "flashlight" -> {
                toggleFlashlight(value == "on")
            }
            "brightness" -> {
                setBrightness(value)
            }
            "dnd" -> {
                setDoNotDisturb(value == "on")
            }
            "media" -> {
                controlMedia(value)
            }
        }
    }

    private fun controlMedia(action: String) {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val event = when (action.lowercase()) {
            "play", "pause", "toggle" -> KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            "next", "skip" -> KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_NEXT)
            "previous", "back" -> KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            "stop" -> KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_STOP)
            else -> null
        }
        event?.let {
            audioManager.dispatchMediaKeyEvent(it)
            audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, it.keyCode))
        }
    }

    fun addCalendarEvent(title: String, startTime: Long) {
        val intent = Intent(Intent.ACTION_INSERT)
            .setData(CalendarContract.Events.CONTENT_URI)
            .putExtra(CalendarContract.Events.TITLE, title)
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startTime)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    fun openMap(location: String) {
        val gmmIntentUri = Uri.parse("google.navigation:q=$location")
        val mapIntent = Intent(Intent.ACTION_VIEW, gmmIntentUri)
        mapIntent.setPackage("com.google.android.apps.maps")
        mapIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(mapIntent)
    }

    private fun toggleFlashlight(status: Boolean) {
        val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        try {
            val cameraId = cameraManager.cameraIdList[0]
            cameraManager.setTorchMode(cameraId, status)
        } catch (e: Exception) {
            Log.e("SystemManager", "Error toggling flashlight", e)
        }
    }

    private fun setBrightness(value: String) {
        if (Settings.System.canWrite(context)) {
            val brightness = when (value) {
                "max" -> 255
                "min" -> 10
                "medium" -> 128
                else -> value.toIntOrNull() ?: 128
            }
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, brightness)
        } else {
            val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS)
            intent.data = Uri.parse("package:" + context.packageName)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    private fun setDoNotDisturb(status: Boolean) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (notificationManager.isNotificationPolicyAccessGranted) {
            val filter = if (status) NotificationManager.INTERRUPTION_FILTER_NONE else NotificationManager.INTERRUPTION_FILTER_ALL
            notificationManager.setInterruptionFilter(filter)
        } else {
            val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    private fun lockScreen() {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val adminComponent = ComponentName(context, AppDeviceAdminReceiver::class.java)
        try {
            if (dpm.isAdminActive(adminComponent)) {
                dpm.lockNow()
            }
        } catch (e: SecurityException) {
            Log.e("SystemManager", "Device Admin error", e)
        }
    }

    private fun wakeUpScreen() {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val wakeLock = pm.newWakeLock(PowerManager.FULL_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP or PowerManager.ON_AFTER_RELEASE, "Nova:WakeLock")
        wakeLock.acquire(3000)
    }
}

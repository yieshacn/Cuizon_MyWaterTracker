package com.example.mywatertracker

import android.app.*
import android.content.Context
import android.content.Intent
import android.os.*
import androidx.core.app.NotificationCompat
import kotlin.math.roundToInt
import android.content.pm.ServiceInfo

class WaterTrackingService : Service() {

    companion object {
        const val CHANNEL_ID = "water_tracker_channel"
        const val NOTIF_ID = 1
        const val EXTRA_ADD_ML = "extra_add_ml"
        const val ACTION_ADD_WATER = "action_add_water"
        const val ACTION_START = "action_start"
        const val PREFS_NAME = "water_prefs"
        const val PREF_CURRENT_WATER = "current_water"
    }

    private var waterLevelMl: Double = 2500.0
    private val handler = Handler(Looper.getMainLooper())
    private val decrementRunnable = object : Runnable {
        override fun run() {
            waterLevelMl -= 0.144
            if (waterLevelMl < 0) waterLevelMl = 0.0
            saveWaterLevel()   // persist after decrement
            updateNotification()
            handler.postDelayed(this, 5_000L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        loadWaterLevel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_ADD_WATER -> {
                val addMl = intent.getDoubleExtra(EXTRA_ADD_ML, 0.0)
                addWater(addMl)
            }
            ACTION_START -> startAsForeground()
            else -> startAsForeground()
        }
        return START_STICKY
    }

    private fun startAsForeground() {
        val notif = buildNotification("Water: ${formatMl(waterLevelMl)}")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIF_ID, notif)
        }

        handler.removeCallbacks(decrementRunnable)
        handler.postDelayed(decrementRunnable, 5_000L)
    }

    private fun addWater(amountMl: Double) {
        if (amountMl <= 0) return
        waterLevelMl += amountMl
        if (waterLevelMl > 2500.0) waterLevelMl = 2500.0
        saveWaterLevel()
        updateNotification()
    }

    private fun buildNotification(contentText: String): Notification {
        val notifIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this, 0, notifIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("My Water Tracker")
            .setContentText(contentText)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    private fun updateNotification() {
        val notif = buildNotification("Water: ${formatMl(waterLevelMl)}")
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_ID, notif)
    }

    private fun formatMl(value: Double): String = "${value.roundToInt()} ml"

    /** Persist water level */
    private fun saveWaterLevel() {
        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        prefs.edit().putFloat(PREF_CURRENT_WATER, waterLevelMl.toFloat()).apply()
    }

    /** Load water level from SharedPreferences */
    private fun loadWaterLevel() {
        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        waterLevelMl = prefs.getFloat(PREF_CURRENT_WATER, 2500f).toDouble()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Water Tracker Updates",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows current tracked water level"
            }
            nm.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

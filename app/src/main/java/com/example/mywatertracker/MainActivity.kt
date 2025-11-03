package com.example.mywatertracker

import android.Manifest
import android.animation.ValueAnimator
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var waterText: TextView
    private lateinit var drankButton: Button
    private lateinit var waterImage: ImageView
    private lateinit var waterContainer: FrameLayout

    private var currentWater = 2500.0
    private val maxWater = 2500.0

    private val handler = Handler(Looper.getMainLooper())

    private val decrementRunnable = object : Runnable {
        override fun run() {
            currentWater -= 0.144
            if (currentWater < 0) currentWater = 0.0
            updateWaterLevel(animated = true)
            saveWaterLevel() // persist after decrement
            handler.postDelayed(this, 5000L)
        }
    }

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> startTrackerService() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        waterText = findViewById(R.id.textWaterLevel)
        drankButton = findViewById(R.id.button_drank)
        waterImage = findViewById(R.id.waterImage)
        waterContainer = findViewById(R.id.waterContainer)

        loadWaterLevel() // load last saved water level
        updateWaterLevel(animated = false)

        // Request POST_NOTIFICATIONS for Android 13+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val perm = Manifest.permission.POST_NOTIFICATIONS
            when {
                ContextCompat.checkSelfPermission(this, perm) == PackageManager.PERMISSION_GRANTED -> startTrackerService()
                shouldShowRequestPermissionRationale(perm) -> notifPermissionLauncher.launch(perm)
                else -> notifPermissionLauncher.launch(perm)
            }
        } else startTrackerService()

        // Start auto-decrement
        handler.postDelayed(decrementRunnable, 5000L)

        // Handle button click
        drankButton.setOnClickListener {
            currentWater += 250.0
            if (currentWater > maxWater) currentWater = maxWater
            updateWaterLevel(animated = true)
            saveWaterLevel() // persist after drinking

            // Notify the service
            val addIntent = Intent(this, WaterTrackingService::class.java).apply {
                action = WaterTrackingService.ACTION_ADD_WATER
                putExtra(WaterTrackingService.EXTRA_ADD_ML, 250.0)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(addIntent)
            else startService(addIntent)
        }
    }

    /** Update UI: water text and bottom-up water fill animation */
    private fun updateWaterLevel(animated: Boolean) {
        // Update text
        waterText.text = getString(R.string.water_level_text, currentWater.toInt())

        // Animate bottom-up fill
        val containerHeight = waterContainer.height
        if (containerHeight > 0) {
            val targetTranslationY = containerHeight * (1 - currentWater / maxWater)
            if (animated) {
                val animator = ValueAnimator.ofFloat(waterImage.translationY, targetTranslationY.toFloat())
                animator.addUpdateListener { valueAnimator ->
                    waterImage.translationY = valueAnimator.animatedValue as Float
                }
                animator.duration = 500
                animator.start()
            } else {
                waterImage.translationY = targetTranslationY.toFloat()
            }
        } else {
            // Delay if layout not measured yet
            waterContainer.post { updateWaterLevel(animated) }
        }
    }

    /** Persist water level across app restarts */
    private fun saveWaterLevel() {
        val prefs = getSharedPreferences("water_prefs", MODE_PRIVATE)
        prefs.edit().putFloat("current_water", currentWater.toFloat()).apply()
    }

    /** Load water level from storage */
    private fun loadWaterLevel() {
        val prefs = getSharedPreferences("water_prefs", MODE_PRIVATE)
        currentWater = prefs.getFloat("current_water", 2500f).toDouble()
    }

    private fun startTrackerService() {
        val startIntent = Intent(this, WaterTrackingService::class.java).apply {
            action = WaterTrackingService.ACTION_START
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(startIntent)
        else startService(startIntent)
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
    }
}

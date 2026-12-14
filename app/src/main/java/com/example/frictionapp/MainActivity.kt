package com.example.frictionapp

import android.Manifest
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.util.Locale
import kotlin.random.Random

class MainActivity : AppCompatActivity() {

    private lateinit var tvCombinedStatus: TextView
    private lateinit var btnGrantUsageAccess: Button
    private lateinit var circularUsageView: CircularUsageView
    private lateinit var tvInstagramUsage: TextView
    private lateinit var tvInstagramLimit: TextView
    private lateinit var tvCircleSublabel: TextView
    private lateinit var sbLimit: SeekBar
    private lateinit var tvSelectedLimit: TextView
    private lateinit var btnSaveLimit: Button
    private lateinit var btnStartMonitoring: Button
    private lateinit var btnStopMonitoring: Button
    private lateinit var btnResetUsage: TextView

    private lateinit var layoutUnlockSection: View
    private lateinit var tvUnlockChallenge: TextView
    private lateinit var etUnlockCode: EditText
    private lateinit var tvUnlockError: TextView
    private lateinit var btnUnlock: Button

    private var currentUnlockOffset = 0

    private var isMonitoringState = false
    private var hasUsageAccessState = false

    private val prefs: SharedPreferences by lazy {
        getSharedPreferences(Constants.PREFS_NAME, MODE_PRIVATE)
    }

    private val prefChangeListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            when (key) {
                Constants.KEY_USAGE_SECONDS -> {
                    val seconds = prefs.getLong(Constants.KEY_USAGE_SECONDS, 0L)
                    runOnUiThread {
                        updateUsageDisplay(seconds)
                        updateUnlockUi()
                    }
                }
                Constants.KEY_IS_MONITORING -> {
                    val isMonitoring = prefs.getBoolean(Constants.KEY_IS_MONITORING, false)
                    runOnUiThread {
                        updateMonitoringUi(isMonitoring)
                    }
                }
                Constants.KEY_AUTO_BLOCK_TRIGGERED -> {
                    runOnUiThread {
                        updateUnlockUi()
                    }
                }
            }
        }

    private val vpnConsentLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK) {
                executeStartMonitoring()
            } else {
                Toast.makeText(
                    this,
                    "VPN permission denied. Cannot auto-block Instagram without it.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

    private val notifPermLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
            requestVpnConsentAndStartMonitoring()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        initPhase2Views()
        initPhase4Views()
    }

    override fun onStart() {
        super.onStart()
        prefs.registerOnSharedPreferenceChangeListener(prefChangeListener)
    }

    override fun onResume() {
        super.onResume()
        updateUsageAccessUi()

        val isMonitoring =
            prefs.getBoolean(Constants.KEY_IS_MONITORING, false) || MonitoringService.isRunning
        updateMonitoringUi(isMonitoring)

        val limitSeconds =
            prefs.getLong(Constants.KEY_USAGE_LIMIT_SECONDS, Constants.DEFAULT_LIMIT_SECONDS)
        val limitMinutes = (limitSeconds / 60).toInt()
            .coerceIn(Constants.MIN_LIMIT_MINUTES, Constants.MAX_LIMIT_MINUTES)
        sbLimit.progress = limitMinutes
        tvSelectedLimit.text = "Selected Limit: $limitMinutes Minutes"

        val usageSeconds = prefs.getLong(Constants.KEY_USAGE_SECONDS, 0L)
        updateUsageDisplay(usageSeconds)
        updateUnlockUi()
    }

    override fun onStop() {
        super.onStop()
        prefs.unregisterOnSharedPreferenceChangeListener(prefChangeListener)
    }

    private fun initPhase2Views() {
        tvCombinedStatus = findViewById(R.id.tvCombinedStatus)
        btnGrantUsageAccess = findViewById(R.id.btnGrantUsageAccess)
        circularUsageView = findViewById(R.id.circularUsageView)
        tvInstagramUsage = findViewById(R.id.tvInstagramUsage)
        tvInstagramLimit = findViewById(R.id.tvInstagramLimit)
        tvCircleSublabel = findViewById(R.id.tvCircleSublabel)
        sbLimit = findViewById(R.id.sbLimit)
        tvSelectedLimit = findViewById(R.id.tvSelectedLimit)
        btnSaveLimit = findViewById(R.id.btnSaveLimit)
        btnStartMonitoring = findViewById(R.id.btnStartMonitoring)
        btnStopMonitoring = findViewById(R.id.btnStopMonitoring)
        btnResetUsage = findViewById(R.id.btnResetUsage)

        val initialLimitSeconds =
            prefs.getLong(Constants.KEY_USAGE_LIMIT_SECONDS, Constants.DEFAULT_LIMIT_SECONDS)
        val initialLimitMinutes = (initialLimitSeconds / 60).toInt()
            .coerceIn(Constants.MIN_LIMIT_MINUTES, Constants.MAX_LIMIT_MINUTES)
        sbLimit.progress = initialLimitMinutes
        tvSelectedLimit.text = "Selected Limit: $initialLimitMinutes Minutes"

        sbLimit.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val minutes =
                    progress.coerceIn(Constants.MIN_LIMIT_MINUTES, Constants.MAX_LIMIT_MINUTES)
                tvSelectedLimit.text = "Selected Limit: $minutes Minutes"
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        btnSaveLimit.setOnClickListener {
            val minutes =
                sbLimit.progress.coerceIn(Constants.MIN_LIMIT_MINUTES, Constants.MAX_LIMIT_MINUTES)
            val newLimitSeconds = minutes * 60L
            prefs.edit().putLong(Constants.KEY_USAGE_LIMIT_SECONDS, newLimitSeconds).apply()
            val currentUsage = prefs.getLong(Constants.KEY_USAGE_SECONDS, 0L)
            updateUsageDisplay(currentUsage)
            updateUnlockUi()
            Toast.makeText(this, "Limit saved: $minutes minutes", Toast.LENGTH_SHORT).show()
        }

        btnGrantUsageAccess.setOnClickListener {
            openUsageAccessSettings()
        }

        btnStartMonitoring.setOnClickListener {
            onStartMonitoringClicked()
        }

        btnStopMonitoring.setOnClickListener {
            onStopMonitoringClicked()
        }

        btnResetUsage.setOnClickListener {
            prefs.edit()
                .putLong(Constants.KEY_USAGE_SECONDS, 0L)
                .putBoolean(Constants.KEY_AUTO_BLOCK_TRIGGERED, false)
                .apply()
            updateUsageDisplay(0L)
            updateUnlockUi()
            Toast.makeText(this, "Usage counter reset to 00:00", Toast.LENGTH_SHORT).show()
        }
    }

    private fun initPhase4Views() {
        layoutUnlockSection = findViewById(R.id.layoutUnlockSection)
        tvUnlockChallenge = findViewById(R.id.tvUnlockChallenge)
        etUnlockCode = findViewById(R.id.etUnlockCode)
        tvUnlockError = findViewById(R.id.tvUnlockError)
        btnUnlock = findViewById(R.id.btnUnlock)

        btnUnlock.setOnClickListener {
            onUnlockClicked()
        }
    }

    private fun onUnlockClicked() {
        val enteredCode = etUnlockCode.text.toString().trim()
        val expectedCode = (Constants.UNLOCK_CODE.toInt() + currentUnlockOffset).toString()
        if (enteredCode == expectedCode) {
            tvUnlockError.visibility = View.GONE
            etUnlockCode.setText("")

            val intent = Intent(this, BlockingVpnService::class.java).apply {
                action = BlockingVpnService.ACTION_STOP
            }
            startService(intent)

            currentUnlockOffset = 0
            prefs.edit()
                .putBoolean(Constants.KEY_AUTO_BLOCK_TRIGGERED, false)
                .putLong(Constants.KEY_USAGE_SECONDS, 0L)
                .apply()

            updateUsageDisplay(0L)
            layoutUnlockSection.visibility = View.GONE
            Toast.makeText(this, "Instagram unlocked successfully.", Toast.LENGTH_SHORT).show()
        } else {
            tvUnlockError.text = "Incorrect unlock code."
            tvUnlockError.visibility = View.VISIBLE
            Toast.makeText(this, "Incorrect unlock code.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateUnlockUi() {
        val isVpnRunning = BlockingVpnService.isRunning
        val autoBlockTriggered = prefs.getBoolean(Constants.KEY_AUTO_BLOCK_TRIGGERED, false)
        val usageSeconds = prefs.getLong(Constants.KEY_USAGE_SECONDS, 0L)
        val limit = prefs.getLong(Constants.KEY_USAGE_LIMIT_SECONDS, Constants.DEFAULT_LIMIT_SECONDS)
        val isBlockedDueToLimit = isVpnRunning && (autoBlockTriggered || usageSeconds >= limit)

        if (isBlockedDueToLimit) {
            if (currentUnlockOffset == 0) {
                currentUnlockOffset = Random.nextInt(10, 100)
            }
            tvUnlockChallenge.text = "+$currentUnlockOffset"
            layoutUnlockSection.visibility = View.VISIBLE
        } else {
            currentUnlockOffset = 0
            layoutUnlockSection.visibility = View.GONE
            tvUnlockError.visibility = View.GONE
        }
    }

    private fun updateUsageAccessUi() {
        hasUsageAccessState = UsageStatsHelper.hasUsageStatsPermission(this)
        btnGrantUsageAccess.visibility = if (hasUsageAccessState) View.GONE else View.VISIBLE
        renderCombinedStatus()
    }

    private fun renderCombinedStatus() {
        val monitoringText = if (isMonitoringState) "● Monitoring Active" else "○ Monitoring Inactive"
        val accessText = if (hasUsageAccessState) "Usage Access Granted" else "Usage Access Needed"
        tvCombinedStatus.text = "$monitoringText  •  $accessText"
    }

    private fun openUsageAccessSettings() {
        try {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        } catch (e: Exception) {
            Toast.makeText(
                this,
                "Cannot open Usage Access settings: ${e.message}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun onStartMonitoringClicked() {
        if (!UsageStatsHelper.hasUsageStatsPermission(this)) {
            Toast.makeText(this, "Please grant Usage Access permission first.", Toast.LENGTH_LONG)
                .show()
            openUsageAccessSettings()
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }

        requestVpnConsentAndStartMonitoring()
    }

    private fun requestVpnConsentAndStartMonitoring() {
        val consentIntent = VpnService.prepare(this)
        if (consentIntent != null) {
            vpnConsentLauncher.launch(consentIntent)
        } else {
            executeStartMonitoring()
        }
    }

    private fun executeStartMonitoring() {
        val intent = Intent(this, MonitoringService::class.java).apply {
            action = MonitoringService.ACTION_START
        }
        ContextCompat.startForegroundService(this, intent)
        updateMonitoringUi(true)
        Toast.makeText(this, "Monitoring started", Toast.LENGTH_SHORT).show()
    }

    private fun onStopMonitoringClicked() {
        val intent = Intent(this, MonitoringService::class.java).apply {
            action = MonitoringService.ACTION_STOP
        }
        startService(intent)
        updateMonitoringUi(false)
        Toast.makeText(this, "Monitoring stopped", Toast.LENGTH_SHORT).show()
    }

    private fun updateMonitoringUi(isMonitoring: Boolean) {
        isMonitoringState = isMonitoring
        renderCombinedStatus()

        btnStartMonitoring.isEnabled = !isMonitoring
        btnStartMonitoring.setBackgroundResource(
            if (isMonitoring) R.drawable.bg_brutal_white_pill else R.drawable.bg_brutal_purple_pill
        )
        btnStartMonitoring.alpha = 1f

        btnStopMonitoring.isEnabled = isMonitoring
        btnStopMonitoring.alpha = if (isMonitoring) 1f else 0.55f
    }

    private fun updateUsageDisplay(seconds: Long) {
        val limitSeconds =
            prefs.getLong(Constants.KEY_USAGE_LIMIT_SECONDS, Constants.DEFAULT_LIMIT_SECONDS)
        val limitMinutes = (limitSeconds / 60).toInt()
            .coerceIn(Constants.MIN_LIMIT_MINUTES, Constants.MAX_LIMIT_MINUTES)

        tvInstagramUsage.text = formatTime(seconds)
        tvInstagramLimit.text = "/${formatTime(limitSeconds)}"
        tvCircleSublabel.text = "Instagram Usage Today · ${limitMinutes}m Limit"
        circularUsageView.setProgress(seconds, limitSeconds)
    }

    private fun formatTime(seconds: Long): String {
        val m = seconds / 60
        val s = seconds % 60
        return String.format(Locale.getDefault(), "%02d:%02d", m, s)
    }
}

package com.makoallc.slinkarena

import android.app.Activity
import android.app.AlertDialog
import android.app.ProgressDialog
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast

/**
 * Stage 0 home screen: deliberately minimal native UI proving the day-1
 * integrations (logger, crash routing, updater + channel) and giving access
 * to the performance spike. The real home screen arrives in Stage 4.
 */
class HomeActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Crash screen routing: a crash report from a previous run is shown
        // before anything else (plan §8).
        if (CrashHandler.hasCrash(this)) {
            startActivity(Intent(this, CrashActivity::class.java))
            finish()
            return
        }

        AppLogger.log("Home", "home screen shown")

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(48, 64, 48, 48)
        }

        root.addView(TextView(this).apply {
            text = "Slink Arena"
            textSize = 32f
            gravity = Gravity.CENTER
        })
        root.addView(TextView(this).apply {
            text = "Stage 1 playable core — v${BuildConfig.VERSION_NAME}\nLog: ${AppLogger.logFilePath()}"
            gravity = Gravity.CENTER
        })

        root.addView(Button(this).apply {
            text = "Play"
            textSize = 22f
            setOnClickListener {
                AppLogger.log("Home", "opening game (Stage 1)")
                startActivity(Intent(this@HomeActivity, GameActivity::class.java))
            }
        })

        root.addView(Button(this).apply {
            text = "Open Performance Spike"
            setOnClickListener {
                AppLogger.log("Home", "opening performance spike")
                startActivity(Intent(this@HomeActivity, SpikeActivity::class.java))
            }
        })

        // Update channel (Beta is a release channel, not a branch).
        root.addView(TextView(this).apply { text = "Update channel:" })
        val group = RadioGroup(this).apply { orientation = RadioGroup.HORIZONTAL }
        val stableBtn = RadioButton(this).apply { text = "Stable"; id = 1 }
        val betaBtn = RadioButton(this).apply { text = "Beta"; id = 2 }
        group.addView(stableBtn)
        group.addView(betaBtn)
        group.check(if (SettingsStore.getChannel(this) == UpdateChannel.BETA) 2 else 1)
        group.setOnCheckedChangeListener { _, checkedId ->
            SettingsStore.setChannel(
                this,
                if (checkedId == 2) UpdateChannel.BETA else UpdateChannel.STABLE
            )
        }
        root.addView(group)

        root.addView(Button(this).apply {
            text = "Check for Updates"
            setOnClickListener { checkForUpdates() }
        })

        if (BuildConfig.DEBUG) {
            // DEBUG ONLY: temporary crash trigger so the crash handler + crash
            // screen can be phone-tested in Stage 0. Removed before release.
            root.addView(Button(this).apply {
                text = "Force Crash (DEBUG ONLY)"
                setOnClickListener {
                    AppLogger.log("Home", "forcing a crash for testing")
                    throw RuntimeException("Slink Arena forced test crash (debug only)")
                }
            })
        }

        // Keep all content clear of the status/nav bars (edge-to-edge
        // window, targetSdk 36): insets become extra root padding.
        SystemBars.addPadding(root)
        setContentView(root)
    }

    private fun checkForUpdates() {
        val channel = SettingsStore.getChannel(this)
        val progress = ProgressDialog(this).apply {
            setMessage("Checking for updates ($channel)…")
            setCancelable(false)
            show()
        }
        AppUpdater.checkForUpdate(channel, BuildConfig.VERSION_NAME) { result ->
            runOnUiThread {
                progress.dismiss()
                when (result) {
                    is AppUpdater.CheckResult.UpToDate ->
                        Toast.makeText(this, "You're on the latest version.", Toast.LENGTH_LONG).show()
                    is AppUpdater.CheckResult.Error ->
                        Toast.makeText(this, "Update check failed: ${result.message}", Toast.LENGTH_LONG).show()
                    is AppUpdater.CheckResult.UpdateAvailable -> {
                        val info = result.info
                        AlertDialog.Builder(this)
                            .setTitle("Update available")
                            .setMessage("Slink Arena ${info.tag} is available (you have v${BuildConfig.VERSION_NAME}). Download and install?")
                            .setPositiveButton("Download") { _, _ -> downloadUpdate(info) }
                            .setNegativeButton("Later", null)
                            .show()
                    }
                }
            }
        }
    }

    private fun downloadUpdate(info: AppUpdater.UpdateInfo) {
        val progress = ProgressDialog(this).apply {
            setMessage("Downloading ${info.apkName}…")
            setProgressStyle(ProgressDialog.STYLE_HORIZONTAL)
            max = 100
            setCancelable(false)
            show()
        }
        Thread {
            try {
                val apk = AppUpdater.downloadAndVerify(this, info) { pct ->
                    runOnUiThread { progress.progress = pct }
                }
                runOnUiThread {
                    progress.dismiss()
                    AlertDialog.Builder(this)
                        .setTitle("Download verified")
                        .setMessage("${info.apkName} passed SHA-256 verification. Install now?")
                        .setPositiveButton("Install") { _, _ -> AppUpdater.installApk(this, apk) }
                        .setNegativeButton("Later", null)
                        .show()
                }
            } catch (e: Exception) {
                AppLogger.log("Updater", "download/verify failed: $e")
                runOnUiThread {
                    progress.dismiss()
                    Toast.makeText(this, "Update failed: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }
}

package com.makoallc.slinkarena

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * Crash screen (plan §8): shown on the launch after a crash. The full report
 * is the view; the user can restart the app or dismiss the report and
 * continue to the home screen.
 */
class CrashActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppLogger.log("Crash", "crash screen shown")

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 48, 32, 32)
        }
        root.addView(TextView(this).apply {
            text = "Slink Arena crashed last time"
            textSize = 22f
            gravity = Gravity.CENTER
        })
        val report = CrashHandler.readCrash(this)
        // The report scrolls inside a ScrollView so the text itself can
        // be selectable (beta.1 finding: the details could not be copied
        // at all — non-selectable text and no copy path).
        val reportView = TextView(this).apply {
            text = report
            setTextIsSelectable(true)
            setPadding(0, 24, 0, 24)
        }
        root.addView(ScrollView(this).apply {
            addView(reportView)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
        })
        // Keep all content clear of the status/nav bars (edge-to-edge
        // window, targetSdk 36): insets become extra root padding.
        SystemBars.addPadding(root)
        root.addView(Button(this).apply {
            text = "Copy Crash Report"
            setOnClickListener {
                val clipboard =
                    getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(
                    ClipData.newPlainText("Slink Arena crash report", report)
                )
                Toast.makeText(
                    this@CrashActivity, "Crash report copied", Toast.LENGTH_SHORT
                ).show()
            }
        })
        root.addView(Button(this).apply {
            text = "Restart App"
            setOnClickListener {
                CrashHandler.clearCrash(this@CrashActivity)
                startActivity(
                    Intent(this@CrashActivity, HomeActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
                finish()
            }
        })
        root.addView(Button(this).apply {
            text = "Dismiss and Continue"
            setOnClickListener {
                CrashHandler.clearCrash(this@CrashActivity)
                startActivity(Intent(this@CrashActivity, HomeActivity::class.java))
                finish()
            }
        })
        setContentView(root)
    }
}

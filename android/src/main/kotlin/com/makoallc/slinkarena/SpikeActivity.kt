package com.makoallc.slinkarena

import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import com.badlogic.gdx.backends.android.AndroidApplication
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration
import com.badlogic.gdx.backends.android.AndroidGraphics

/** Hosts the Stage 0 performance-spike libGDX view. */
class SpikeActivity : AndroidApplication() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val config = AndroidApplicationConfiguration().apply {
            useAccelerometer = false
            useCompass = false
            useGyroscope = false
            // NOT immersive mode: immersive hides the system bars and
            // reports zero insets, so the bars reappear OVER the game —
            // the beta.1 phone-test finding. With it off, the bars stay
            // visible and the insets below are stable.
            useImmersiveMode = false
        }
        AppLogger.log("Spike", "starting performance spike")
        initialize(SpikeGame(), config)
        // Shrink the GL surface out from under the status/nav bars:
        // system-bar insets become layout margins on the GL view itself
        // (the view initialize() installed as the content view), so the
        // renderer only draws in the area between the bars.
        val glView = (graphics as AndroidGraphics).view
        SystemBars.addMargins(glView)

        // --- Beta.5 diagnostics (log only, no behaviour change) ---
        // The beta.4 HUD fix is in the code but the text still renders at
        // the top edge on Brandon's phone, so the mechanism is not fully
        // understood from source. Capture the real on-device numbers —
        // window bounds vs decor size vs GL view size/margins — in the
        // log file, where Brandon's diagnostics rule says they belong.
        AppLogger.log("Diag", "SpikeActivity GL view class=${glView.javaClass.name}")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            AppLogger.log(
                "Diag",
                "window bounds=${bounds.width()}x${bounds.height()} rect=$bounds"
            )
        } else {
            AppLogger.log(
                "Diag",
                "window bounds unavailable (API ${Build.VERSION.SDK_INT} < 30)"
            )
        }
        logLayoutChanges("glView", glView)
        logLayoutChanges("decorView", window.decorView)
    }

    /**
     * Logs [view]'s laid-out size (and layout margins, when it has any)
     * every time they change: first layout, the system-bar margins
     * landing, rotation. Deduped on the logged values so it cannot spam.
     */
    private fun logLayoutChanges(name: String, view: View) {
        var last = ""
        view.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
            val lp = v.layoutParams as? ViewGroup.MarginLayoutParams
            val margins = if (lp != null) {
                " margins=${lp.leftMargin}/${lp.topMargin}/${lp.rightMargin}/${lp.bottomMargin}"
            } else {
                ""
            }
            val state = "w=${v.width} h=${v.height}$margins"
            if (state != last) {
                last = state
                AppLogger.log("Diag", "$name laid out: $state")
            }
        }
    }
}

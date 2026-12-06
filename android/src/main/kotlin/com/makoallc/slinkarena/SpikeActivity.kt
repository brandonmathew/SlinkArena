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
        val game = SpikeGame()
        initialize(game, config)
        // The GL view stays FULL-BLEED: it fills the whole window and
        // the game world renders to every edge, behind the transparent
        // system bars. (Beta.2–beta.6 shrank the view inside the bars
        // with layout margins; beta.6's phone test got the text right
        // but left a dead band at the top where the world stopped
        // drawing — Brandon rejected that trade.) Only the HUD needs
        // the safe area, so the tracked insets are handed to the game
        // and the game offsets just its HUD by them.
        val glView = (graphics as AndroidGraphics).view
        SystemBars.trackSafeInsets(glView) { l, t, r, b ->
            game.setSafeInsets(l, t, r, b)
        }

        // --- Beta.5 diagnostics, kept in beta.7 (log only) ---
        // Window bounds vs decor size vs GL view size: in beta.7 the GL
        // view should lay out at the FULL window size (1080x2340 in
        // portrait on Brandon's phone) with zero margins — the device
        // log is the verification.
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
     * every time they change: first layout, rotation. Deduped on the
     * logged values so it cannot spam.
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

package com.makoallc.slinkarena

import android.os.Bundle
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
        SystemBars.addMargins((graphics as AndroidGraphics).view)
    }
}

package com.makoallc.slinkarena

import android.os.Bundle
import com.badlogic.gdx.backends.android.AndroidApplication
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration

/** Hosts the Stage 0 performance-spike libGDX view. */
class SpikeActivity : AndroidApplication() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val config = AndroidApplicationConfiguration().apply {
            useAccelerometer = false
            useCompass = false
            useGyroscope = false
            useImmersiveMode = true
        }
        AppLogger.log("Spike", "starting performance spike")
        initialize(SpikeGame(), config)
    }
}

package com.makoallc.slinkarena

import android.os.Bundle
import com.badlogic.gdx.backends.android.AndroidApplication
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration
import com.badlogic.gdx.backends.android.AndroidGraphics

/** Hosts the Stage 1 playable game (plan §12): [PlayGame] in a libGDX view. */
class GameActivity : AndroidApplication() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val config = AndroidApplicationConfiguration().apply {
            useAccelerometer = false
            useCompass = false
            useGyroscope = false
            // NOT immersive mode — same reasoning as SpikeActivity: the
            // bars stay visible and the insets below are stable.
            useImmersiveMode = false
        }
        AppLogger.log("Game", "starting game (Stage 1 playable core)")
        val game = PlayGame(onExitToHome = { runOnUiThread { finish() } })
        initialize(game, config)
        // Full-bleed GL view (beta.7 pattern): the world renders to
        // every edge of the window; the tracked safe insets go to the
        // game so it can keep its HUD (pause button, menus) clear of
        // the status bar, nav bar and display cutout.
        val glView = (graphics as AndroidGraphics).view
        SystemBars.trackSafeInsets(glView) { l, t, r, b ->
            game.setSafeInsets(l, t, r, b)
        }
    }
}

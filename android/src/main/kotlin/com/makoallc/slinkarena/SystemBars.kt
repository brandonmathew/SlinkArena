package com.makoallc.slinkarena

import android.content.res.Configuration
import android.os.Build
import android.view.View
import android.view.WindowInsets

/**
 * System-bar (status bar + navigation bar) inset handling.
 *
 * Beta.1 phone-test finding: with targetSdk 36 the window is laid out
 * edge-to-edge, and no screen handled window insets, so the navigation
 * bar sat over the content on every screen.
 *
 * Two shapes, by screen kind:
 * - Native screens (home, crash): [addPadding] pushes their layout
 *   content inside the safe area with padding.
 * - The libGDX spike: the GL view stays FULL-BLEED — it fills the whole
 *   window and the game world renders to every edge, behind the
 *   transparent bars (beta.6 pushed the whole view inside the bars with
 *   layout margins, which fixed the HUD text but left a dead band where
 *   the world stopped drawing; Brandon rejected that trade). Only the
 *   HUD needs the safe area, so [trackSafeInsets] reports the tracked
 *   inset values to the game and the game offsets just its HUD.
 *
 * Plain platform APIs only — no new dependencies.
 */
object SystemBars {

    /**
     * Adds the system-bar insets on top of [view]'s existing padding.
     * For the native screens (home, crash), whose content is a layout.
     */
    fun addPadding(view: View) {
        val baseLeft = view.paddingLeft
        val baseTop = view.paddingTop
        val baseRight = view.paddingRight
        val baseBottom = view.paddingBottom
        view.setOnApplyWindowInsetsListener { v, insets ->
            val bars = systemBarInsets(insets)
            v.setPadding(
                baseLeft + bars[0], baseTop + bars[1],
                baseRight + bars[2], baseBottom + bars[3]
            )
            // Beta.5 diagnostics: what insets did this device actually
            // report, and what padding did they produce? (Log only — the
            // beta.4 HUD investigation needs the real on-device numbers.)
            AppLogger.log(
                "Diag",
                "SystemBars.addPadding insets l=${bars[0]} t=${bars[1]} r=${bars[2]} b=${bars[3]}" +
                    " -> padding l=${baseLeft + bars[0]} t=${baseTop + bars[1]}" +
                    " r=${baseRight + bars[2]} b=${baseBottom + bars[3]}"
            )
            insets
        }
        view.requestApplyInsets()
    }

    /**
     * Tracks the safe-area insets reported to [view] and hands each
     * update to [onInsets] as (left, top, right, bottom) pixels. The
     * view itself is NOT moved or shrunk — the caller decides what the
     * values mean (the spike leaves its GL view full-bleed and offsets
     * only its HUD by them).
     *
     * Top-inset stability (beta.6, proven on Brandon's SM-S931U /
     * Android 17 by the beta.5 diagnostic log): the spike window's
     * insets dispatch is unreliable for the TOP side only — the first
     * dispatch reports the true status-bar inset (103), then nearly
     * every later dispatch reports top=0, and the correct value
     * reappears only sporadically (once after ~23 s and several
     * rotations). Left/right/bottom were stable in every dispatch, so
     * ONLY the top is stabilised: once a larger top inset has been seen
     * for the current orientation, a later smaller/zero one must not
     * shrink the tracked value back. The tracker is keyed to the
     * configuration orientation read at each dispatch and reset the
     * moment it changes (SpikeActivity handles orientation via
     * configChanges, so this listener survives rotation and the
     * configuration it reads is already the new orientation when
     * post-rotation insets are dispatched) — a portrait value can
     * therefore never leak into landscape or vice versa; at worst one
     * mid-rotation dispatch uses the old orientation's max and the next
     * dispatch corrects it.
     */
    fun trackSafeInsets(view: View, onInsets: (left: Int, top: Int, right: Int, bottom: Int) -> Unit) {
        var trackedOrientation = Configuration.ORIENTATION_UNDEFINED
        var maxTopInset = 0
        view.setOnApplyWindowInsetsListener { v, insets ->
            val bars = systemBarInsets(insets)
            val orientation = v.resources.configuration.orientation
            if (orientation != trackedOrientation) {
                AppLogger.log(
                    "Diag",
                    "SystemBars.trackSafeInsets orientation $trackedOrientation -> $orientation:" +
                        " top-inset tracker reset"
                )
                trackedOrientation = orientation
                maxTopInset = 0
            }
            if (bars[1] > maxTopInset) maxTopInset = bars[1]
            onInsets(bars[0], maxTopInset, bars[2], bars[3])
            // Beta.5 diagnostics, kept in beta.7: the raw insets this
            // device reported, and the tracked values handed on — the
            // beta.7 device log is the verification that safeTop holds
            // at the true value from the first frame.
            AppLogger.log(
                "Diag",
                "SystemBars.trackSafeInsets insets l=${bars[0]} t=${bars[1]} r=${bars[2]} b=${bars[3]}" +
                    " -> safe l=${bars[0]} t=$maxTopInset r=${bars[2]} b=${bars[3]}"
            )
            insets
        }
        view.requestApplyInsets()
    }

    /**
     * [left, top, right, bottom] insets the content must clear, in
     * pixels: the per-side maximum of the system-bars insets and the
     * display-cutout insets.
     *
     * Beta.6: the cutout is combined in because systemBars() alone
     * carries no cutout inset — Brandon's beta.5 log showed landscape
     * insets l=0 while his phone's camera cutout sits on the left in
     * landscape, leaving the spike HUD (x=24) too far left / partly
     * clipped. In portrait the cutout's top is within the status-bar
     * height, so the max changes nothing there. The API 29 fallback has
     * no cutout equivalent in the deprecated fields and is unchanged.
     */
    private fun systemBarInsets(insets: WindowInsets): IntArray {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bars = insets.getInsets(WindowInsets.Type.systemBars())
            val cutout = insets.getInsets(WindowInsets.Type.displayCutout())
            intArrayOf(
                maxOf(bars.left, cutout.left), maxOf(bars.top, cutout.top),
                maxOf(bars.right, cutout.right), maxOf(bars.bottom, cutout.bottom)
            )
        } else {
            // API 29 is the minSdk and WindowInsets.Type needs API 30;
            // the deprecated systemWindowInset* fields are the API 29
            // equivalent of the system-bars insets.
            @Suppress("DEPRECATION")
            intArrayOf(
                insets.systemWindowInsetLeft, insets.systemWindowInsetTop,
                insets.systemWindowInsetRight, insets.systemWindowInsetBottom
            )
        }
    }
}

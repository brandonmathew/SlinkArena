package com.makoallc.slinkarena

import android.content.res.Configuration
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets

/**
 * System-bar (status bar + navigation bar) inset handling.
 *
 * Beta.1 phone-test finding: with targetSdk 36 the window is laid out
 * edge-to-edge, and no screen handled window insets, so the navigation
 * bar sat over the content on every screen. These helpers apply the
 * system-bar insets to a screen's root view so nothing is drawn under
 * the bars. Plain platform APIs only — no new dependencies.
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
     * Adds the system-bar insets on top of [view]'s existing layout
     * margins. For the libGDX GL view: margins genuinely shrink the
     * surface inside its parent frame, so OpenGL only renders in the
     * area between the bars (padding on a GL surface would be ignored
     * by the renderer).
     */
    fun addMargins(view: View) {
        val initial = view.layoutParams as? ViewGroup.MarginLayoutParams ?: return
        val baseLeft = initial.leftMargin
        val baseTop = initial.topMargin
        val baseRight = initial.rightMargin
        val baseBottom = initial.bottomMargin
        // Beta.6 fix — top-inset stability. Brandon's beta.5 device log
        // (SM-S931U, Android 17) proved the spike window's insets dispatch
        // is unreliable for the TOP side only: the first dispatch reports
        // the true status-bar inset (103), then nearly every later
        // dispatch reports top=0, which reset the top margin to 0 and left
        // the GL surface (and the HUD drawn on it) under the status bar
        // indefinitely — the correct value reappeared only sporadically
        // (once after ~23 s and several rotations). Left/right/bottom
        // were stable in every dispatch, so ONLY the top is stabilised:
        // once a larger top inset has been seen for the current
        // orientation, a later smaller/zero one must not shrink the top
        // margin back. The tracker is keyed to the configuration
        // orientation read at each dispatch and reset the moment it
        // changes (SpikeActivity handles orientation via configChanges,
        // so this listener survives rotation and the configuration it
        // reads is already the new orientation when post-rotation insets
        // are dispatched) — a portrait value can therefore never leak
        // into landscape or vice versa; at worst one mid-rotation
        // dispatch uses the old orientation's max and the next dispatch
        // corrects it.
        var trackedOrientation = Configuration.ORIENTATION_UNDEFINED
        var maxTopInset = 0
        view.setOnApplyWindowInsetsListener { v, insets ->
            val bars = systemBarInsets(insets)
            val orientation = v.resources.configuration.orientation
            if (orientation != trackedOrientation) {
                AppLogger.log(
                    "Diag",
                    "SystemBars.addMargins orientation $trackedOrientation -> $orientation:" +
                        " top-inset tracker reset"
                )
                trackedOrientation = orientation
                maxTopInset = 0
            }
            if (bars[1] > maxTopInset) maxTopInset = bars[1]
            val lp = v.layoutParams as ViewGroup.MarginLayoutParams
            lp.setMargins(
                baseLeft + bars[0], baseTop + maxTopInset,
                baseRight + bars[2], baseBottom + bars[3]
            )
            v.layoutParams = lp
            // Beta.5 diagnostics: what insets did this device actually
            // report for the GL view, and what margins did they produce?
            // (Log only — the beta.4 HUD investigation needs the real
            // on-device numbers.)
            AppLogger.log(
                "Diag",
                "SystemBars.addMargins insets l=${bars[0]} t=${bars[1]} r=${bars[2]} b=${bars[3]}" +
                    " -> margins l=${lp.leftMargin} t=${lp.topMargin}" +
                    " r=${lp.rightMargin} b=${lp.bottomMargin}"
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

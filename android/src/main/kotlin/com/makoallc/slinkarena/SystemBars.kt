package com.makoallc.slinkarena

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
        view.setOnApplyWindowInsetsListener { v, insets ->
            val bars = systemBarInsets(insets)
            val lp = v.layoutParams as ViewGroup.MarginLayoutParams
            lp.setMargins(
                baseLeft + bars[0], baseTop + bars[1],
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

    /** [left, top, right, bottom] system-bar insets, in pixels. */
    private fun systemBarInsets(insets: WindowInsets): IntArray {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val b = insets.getInsets(WindowInsets.Type.systemBars())
            intArrayOf(b.left, b.top, b.right, b.bottom)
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

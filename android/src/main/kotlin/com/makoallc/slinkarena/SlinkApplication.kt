package com.makoallc.slinkarena

import android.app.Application
import android.os.Build

/** App entry point: logger first, then the crash handler, from day 1. */
class SlinkApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AppLogger.init(this)
        CrashHandler.install(this)
        AppLogger.log(
            "App",
            "Slink Arena ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) starting on " +
                "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
        )
    }
}

package com.makoallc.slinkarena

import android.content.Context

/** Update channels for the auto-updater (plan §8). Beta is a release
 *  channel, not a branch: Beta sees GitHub pre-releases, Stable does not. */
enum class UpdateChannel { STABLE, BETA }

/** Tiny SharedPreferences-backed settings store (Stage 0 scope: the update
 *  channel; the full Settings screen arrives in Stage 4). */
object SettingsStore {
    private const val PREFS = "slink_settings"
    private const val KEY_CHANNEL = "update_channel"

    fun getChannel(context: Context): UpdateChannel {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_CHANNEL, UpdateChannel.STABLE.name)
        return try {
            UpdateChannel.valueOf(raw ?: UpdateChannel.STABLE.name)
        } catch (e: Exception) {
            UpdateChannel.STABLE
        }
    }

    fun setChannel(context: Context, channel: UpdateChannel) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_CHANNEL, channel.name).apply()
        AppLogger.log("Settings", "update channel set to $channel")
    }
}

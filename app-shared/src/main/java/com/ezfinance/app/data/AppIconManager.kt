package com.ezfinance.app.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.ezfinance.app.R

enum class AppIconChoice(
    val key: String,
    val label: String,
    val componentClass: String,
    val iconRes: Int,
    val roundIconRes: Int,
    val proOnly: Boolean,
) {
    DEFAULT(
        key = "default",
        label = "Forest",
        componentClass = "com.ezfinance.app.MainActivityDefault",
        iconRes = R.mipmap.ic_launcher,
        roundIconRes = R.mipmap.ic_launcher_round,
        proOnly = false,
    ),
    AURORA(
        key = "aurora",
        label = "Aurora",
        componentClass = "com.ezfinance.app.MainActivityAurora",
        iconRes = R.mipmap.ic_launcher_aurora,
        roundIconRes = R.mipmap.ic_launcher_aurora,
        proOnly = true,
    ),
    MIDNIGHT(
        key = "midnight",
        label = "Midnight",
        componentClass = "com.ezfinance.app.MainActivityMidnight",
        iconRes = R.mipmap.ic_launcher_midnight,
        roundIconRes = R.mipmap.ic_launcher_midnight,
        proOnly = true,
    ),
}

/** Switches between launcher activity-aliases (one visible icon at a time). */
object AppIconManager {
    private const val PREFS = "ezfinance_app_icon"
    private const val KEY = "selected"

    fun current(context: Context): AppIconChoice {
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        return AppIconChoice.entries.firstOrNull { it.key == saved } ?: AppIconChoice.DEFAULT
    }

    fun apply(context: Context, choice: AppIconChoice) {
        val pm = context.packageManager
        val pkg = context.packageName
        for (option in AppIconChoice.entries) {
            val state = if (option == choice) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            runCatching {
                pm.setComponentEnabledSetting(
                    ComponentName(pkg, option.componentClass),
                    state,
                    PackageManager.DONT_KILL_APP,
                )
            }
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, choice.key)
            .apply()
    }
}

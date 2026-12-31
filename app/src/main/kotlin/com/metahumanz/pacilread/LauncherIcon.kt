package com.metahumanz.pacilread

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

internal class LauncherIcon(context: Context) {
    private val manager = context.packageManager
    private val blue = ComponentName(context, "com.metahumanz.pacilread.BlueLauncher")
    private val classic = ComponentName(context, "com.metahumanz.pacilread.ClassicLauncher")

    val isClassic: Boolean
        get() = manager.getComponentEnabledSetting(classic) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED

    fun select(useClassic: Boolean) {
        val enable = if (useClassic) classic else blue
        val disable = if (useClassic) blue else classic
        val on = PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        val off = PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        val flags = PackageManager.DONT_KILL_APP
        if (Build.VERSION.SDK_INT >= 33) {
            manager.setComponentEnabledSettings(listOf(
                PackageManager.ComponentEnabledSetting(enable, on, flags),
                PackageManager.ComponentEnabledSetting(disable, off, flags),
            ))
        } else {
            // Enable first so an interrupted update always leaves a launchable entry.
            val previous = manager.getComponentEnabledSetting(enable)
            manager.setComponentEnabledSetting(enable, on, flags)
            try {
                manager.setComponentEnabledSetting(disable, off, flags)
            } catch (error: RuntimeException) {
                manager.setComponentEnabledSetting(enable, previous, flags)
                throw error
            }
        }
    }
}

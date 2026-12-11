package com.crimson.launcher.launcher

import android.app.Activity
import android.content.Intent
import com.crimson.launcher.ui.ExtraPanels

/** Wires optional modules into the UI. Modules that are not built here simply return null. */
object Modules {
    fun panels(activity: Activity, vm: LauncherViewModel): ExtraPanels = ExtraPanels()

    @Suppress("UNUSED_PARAMETER")
    fun onActivityResult(activity: Activity, vm: LauncherViewModel, requestCode: Int, resultCode: Int, data: Intent?) = Unit
}

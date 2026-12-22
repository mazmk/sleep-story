package com.offlinewellbeing.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.util.LruCache
import androidx.core.graphics.drawable.toBitmap

/** Names and icons of installed apps. */
class InstalledApps(context: Context) {
    private val packages = context.packageManager
    private val icons = LruCache<String, Bitmap>(64)

    fun label(packageName: String): String? = try {
        packages.getApplicationLabel(packages.getApplicationInfo(packageName, 0)).toString()
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }

    fun icon(packageName: String): Bitmap? {
        icons.get(packageName)?.let { return it }
        return try {
            packages.getApplicationIcon(packageName).toBitmap(ICON_SIZE, ICON_SIZE).also { icons.put(packageName, it) }
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
    }

    /** Home screens and system surfaces: on screen, but not something the user chose to open. */
    fun notApps(): Set<String> {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val launchers = packages.queryIntentActivities(home, PackageManager.MATCH_DEFAULT_ONLY).map { it.activityInfo.packageName }
        // Settings contains a fallback home screen, but is itself an app people use.
        return launchers.toSet() - "com.android.settings" + "com.android.systemui" + "android"
    }

    private companion object {
        const val ICON_SIZE = 96
    }
}

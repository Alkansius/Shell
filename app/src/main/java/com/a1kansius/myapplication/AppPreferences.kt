package com.a1kansius.myapplication

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

class AppPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("n9_launcher_prefs", Context.MODE_PRIVATE)

    fun getCustomLabel(packageName: String): String? {
        return prefs.getString("label_$packageName", null)
    }

    fun setCustomLabel(packageName: String, label: String?) {
        val trimmed = label?.trim()
        prefs.edit {
            if (trimmed.isNullOrEmpty()) {
                remove("label_$packageName")
            } else {
                putString("label_$packageName", trimmed)
            }
        }
    }

    fun getHiddenPackages(): Set<String> {
        return prefs.getStringSet("hidden_packages", emptySet()) ?: emptySet()
    }

    fun setAppHidden(packageName: String, hidden: Boolean) {
        val current = getHiddenPackages().toMutableSet()
        if (hidden) {
            current.add(packageName)
        } else {
            current.remove(packageName)
        }
        prefs.edit {
            putStringSet("hidden_packages", current)
        }
    }

    fun getWallpaperBlur(): Float {
        return prefs.getFloat("wallpaper_blur", 12f)
    }

    fun setWallpaperBlur(blur: Float) {
        prefs.edit { putFloat("wallpaper_blur", blur) }
    }

    fun getWallpaperDim(): Float {
        return prefs.getFloat("wallpaper_dim", 0.35f)
    }

    fun setWallpaperDim(dim: Float) {
        prefs.edit { putFloat("wallpaper_dim", dim) }
    }

    fun hasCustomWallpaper(): Boolean {
        return prefs.getBoolean("has_custom_wallpaper", false)
    }

    fun setHasCustomWallpaper(has: Boolean) {
        prefs.edit { putBoolean("has_custom_wallpaper", has) }
    }
}

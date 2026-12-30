package com.ldlywt.hkbuseta.data

import android.content.Context
import android.content.SharedPreferences

/**
 * Lightweight persistence with SharedPreferences (chosen over DataStore to
 * keep dependencies minimal). Values are read synchronously in
 * MainActivity.attachBaseContext for the language override, which
 * SharedPreferences supports well.
 */
class Prefs(context: Context) {
    private val sp: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var language: AppLanguage
        get() = AppLanguage.fromPref(sp.getString(KEY_LANGUAGE, null))
        set(value) = sp.edit().putString(KEY_LANGUAGE, value.prefValue).apply()

    var accentIndex: Int
        get() = sp.getInt(KEY_ACCENT, 0)
        set(value) = sp.edit().putInt(KEY_ACCENT, value).apply()

    var darkMode: DarkMode
        get() = DarkMode.fromPref(sp.getString(KEY_DARK, null))
        set(value) = sp.edit().putString(KEY_DARK, value.prefValue).apply()

    /** Favourite route keys (routeFareList routeList keys). */
    var favorites: Set<String>
        get() = sp.getStringSet(KEY_FAVORITES, emptySet()) ?: emptySet()
        set(value) = sp.edit().putStringSet(KEY_FAVORITES, value).apply()

    companion object {
        const val PREFS_NAME = "hkbuseta"
        private const val KEY_LANGUAGE = "language"
        private const val KEY_ACCENT = "accent_index"
        private const val KEY_DARK = "dark_mode"
        private const val KEY_FAVORITES = "favorites"

        fun peekLanguage(context: Context): AppLanguage {
            val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return AppLanguage.fromPref(sp.getString(KEY_LANGUAGE, null))
        }
    }
}

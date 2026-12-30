package com.ldlywt.hkbuseta.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.serialization.encodeToString

/**
 * Persistence with SharedPreferences. Values are read synchronously in
 * MainActivity.attachBaseContext for the language override, which
 * SharedPreferences supports well. Collections / emotion records are
 * stored as JSON via Kotlinx Serialization.
 *
 * Field names for export/import follow the web version (savedStops,
 * savedEtas, collections, etaFormat, ...). Internal eta keys are
 * "routeKey|co|seq"; the web format is "routeId/seq" and conversion
 * happens in [UserData].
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

    // ---------------------------------------------------- web-parity settings

    var etaFormat: EtaFormat
        get() = EtaFormat.fromPref(sp.getString("etaFormat", null))
        set(value) = sp.edit().putString("etaFormat", value.prefValue).apply()

    var numPadOrder: NumPadOrder
        get() = NumPadOrder.fromPref(sp.getString("numPadOrder", null))
        set(value) = sp.edit().putString("numPadOrder", value.prefValue).apply()

    var busSortOrder: BusSortOrder
        get() = BusSortOrder.fromPref(sp.getString("busSortOrder", null))
        set(value) = sp.edit().putString("busSortOrder", value.prefValue).apply()

    /** Only show routes running at the current time (web isRouteFilter). */
    var isRouteFilter: Boolean
        get() = sp.getBoolean("isRouteFilter", false)
        set(value) = sp.edit().putBoolean("isRouteFilter", value).apply()

    /** Energy saving: stop auto-refresh (web energyMode). */
    var energyMode: Boolean
        get() = sp.getBoolean("energyMode", false)
        set(value) = sp.edit().putBoolean("energyMode", value).apply()

    /** Show platform info prominently (web platformMode). */
    var platformMode: Boolean
        get() = sp.getBoolean("platformMode", false)
        set(value) = sp.edit().putBoolean("platformMode", value).apply()

    /** Annotate scheduled (non-GPS) departures (web annotateScheduled). */
    var annotateScheduled: Boolean
        get() = sp.getBoolean("annotateScheduled", false)
        set(value) = sp.edit().putBoolean("annotateScheduled", value).apply()

    var isRecentSearchShown: Boolean
        get() = sp.getBoolean("isRecentSearchShown", true)
        set(value) = sp.edit().putBoolean("isRecentSearchShown", value).apply()

    /** ETA auto-refresh interval in ms; 0 = off (web refreshInterval). */
    var refreshIntervalMs: Long
        get() = sp.getLong("refreshInterval", 30_000L)
        set(value) = sp.edit().putLong("refreshInterval", value).apply()

    /** Base font size sp (web fontSize, default 14). */
    var fontSize: Int
        get() = sp.getInt("fontSize", 14)
        set(value) = sp.edit().putInt("fontSize", value).apply()

    /** Nearby search range in metres (web searchRange). */
    var searchRange: Int
        get() = sp.getInt("searchRange", 100)
        set(value) = sp.edit().putInt("searchRange", value).apply()

    /** Vibration duration on ETA refresh, 0 = off (web vibrateDuration). */
    var vibrateDuration: Int
        get() = sp.getInt("vibrateDuration", 0)
        set(value) = sp.edit().putInt("vibrateDuration", value).apply()

    // ------------------------------------------------------- user collections

    /** Saved (bookmarked) merged stop ids, in user order (web savedStops). */
    var savedStops: List<String>
        get() = decodeStringList(sp.getString("savedStops", null))
        set(value) = sp.edit()
            .putString("savedStops", Network.json.encodeToString(value)).apply()

    /**
     * Saved ETAs in the default "常用" collection (web savedEtas),
     * internal keys "routeKey|co|seq", in user order.
     */
    var savedEtas: List<String>
        get() = decodeStringList(sp.getString("savedEtas", null))
        set(value) = sp.edit()
            .putString("savedEtas", Network.json.encodeToString(value)).apply()

    /** Named collections with schedules (web collections). */
    var collections: List<RouteCollection>
        get() {
            val raw = sp.getString("collections", null) ?: return defaultCollections()
            return runCatching {
                Network.json.decodeFromString<List<RouteCollection>>(raw)
            }.getOrElse { defaultCollections() }
        }
        set(value) = sp.edit()
            .putString("collections", Network.json.encodeToString(value)).apply()

    /** Pinned ETAs shown in a floating bar (web pinnedEtas, persisted here). */
    var pinnedEtas: List<String>
        get() = decodeStringList(sp.getString("pinnedEtas", null))
        set(value) = sp.edit()
            .putString("pinnedEtas", Network.json.encodeToString(value)).apply()

    /** Recent route searches (web routeSearchHistory). */
    var routeSearchHistory: List<String>
        get() = decodeStringList(sp.getString("routeSearchHistory", null))
        set(value) = sp.edit()
            .putString("routeSearchHistory", Network.json.encodeToString(value)).apply()

    /** Emotion check-ins, newest last. */
    var emotionCheckIns: List<EmotionCheckIn>
        get() {
            val raw = sp.getString("emotionCheckIns", null) ?: return emptyList()
            return runCatching {
                Network.json.decodeFromString<List<EmotionCheckIn>>(raw)
            }.getOrDefault(emptyList())
        }
        set(value) = sp.edit()
            .putString("emotionCheckIns", Network.json.encodeToString(value)).apply()

    private fun decodeStringList(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            Network.json.decodeFromString<List<String>>(raw)
        }.getOrDefault(emptyList())
    }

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

        /** Same defaults as the web version: Home (all day) and Work. */
        fun defaultCollections(): List<RouteCollection> = listOf(
            RouteCollection(
                name = "Home",
                list = emptyList(),
                schedules = (0..6).map { day ->
                    DaySchedule(day = day, startHour = 0, endHour = 23, endMinute = 59)
                },
            ),
            RouteCollection(
                name = "Work",
                list = emptyList(),
                schedules = (1..5).map { day ->
                    DaySchedule(
                        day = day,
                        startHour = 7, startMinute = 30,
                        endHour = 11, endMinute = 30,
                    )
                },
            ),
        )
    }
}

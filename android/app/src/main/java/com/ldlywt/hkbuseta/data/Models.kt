package com.ldlywt.hkbuseta.data

/** One direction of one route, as in the HK Bus Crawling routeFareList DB. */
data class RouteEntry(
    val key: String,
    val route: String,
    val co: List<String>,
    val origZh: String,
    val origEn: String,
    val destZh: String,
    val destEn: String,
    /** Fare from each stop (same index as the stop list), may be null. */
    val fares: List<String>?,
    val serviceType: String,
    /** company -> ordered company stop ids */
    val stops: Map<String, List<String>>,
    /** company -> bound ("O"/"I"/"DT"/"UT" ...) */
    val bound: Map<String, String>,
    val gtfsId: String?,
    val nlbId: String?,
    val journeyTime: String?,
    /** Holiday fares per stop, when different from [fares]. */
    val faresHoliday: List<String>? = null,
    /**
     * Timetable: serviceDayId -> (start "HHmm" -> [end "HHmm", headwaySec]
     * or null for an exact departure). Same shape as the web DB `freq`.
     */
    val freq: Map<String, Map<String, List<String>?>>? = null,
    // Precomputed search index (filled at DB parse time on IO) so filtering
    // 3,783 routes per keystroke does not redo Simplified conversion and
    // lower-casing on the main thread.
    val destZhHans: String = "",
    val origZhHans: String = "",
    val destEnLower: String = "",
    val origEnLower: String = "",
) {
    /** Stop ids of the first company that has a stop list. */
    val primaryCo: String get() = co.firstOrNull { stops[it]?.isNotEmpty() == true } ?: co.firstOrNull() ?: ""
    val primaryStops: List<String> get() = stops[primaryCo] ?: emptyList()
    /** Fare boarding at stop index [seq] (fares are per-stop). */
    fun fareAt(seq: Int): String? =
        fares?.getOrNull(seq)?.takeIf { it.isNotBlank() && it != "0" }

    fun holidayFareAt(seq: Int): String? =
        faresHoliday?.getOrNull(seq)?.takeIf { it.isNotBlank() && it != "0" }

    /**
     * JoyYou ($2 scheme) fare, same rule as upstream getJoyYouFare:
     * no JoyYou fare on A/NA/H/P routes of KMB/CTB; under $2 the fare
     * itself; under $10 flat $2.0; otherwise 20% rounded to 0.1.
     */
    fun joyYouFareAt(seq: Int): String? {
        val airportRoute = route.startsWith("A") || route.startsWith("NA") ||
            route.startsWith("H") || route.startsWith("P")
        if (airportRoute && (co.contains("ctb") || co.contains("kmb"))) return null
        val base = fareAt(seq)?.toDoubleOrNull() ?: return null
        return when {
            base < 2 -> fareAt(seq)
            base < 10 -> "2.0"
            else -> "%.1f".format(Math.round(base * 2) / 10.0)
        }
    }
}

data class StopEntry(
    val id: String,
    val lat: Double,
    val lng: Double,
    val nameZh: String,
    val nameEn: String,
)

/**
 * A physical stop merged across companies (a stopMap key in the DB).
 * [companyStops] holds (company, companyStopId) pairs serving this stop.
 */
data class MergedStop(
    val id: String,
    val lat: Double,
    val lng: Double,
    val nameZh: String,
    val nameEn: String,
    val companyStops: List<Pair<String, String>>,
    // Precomputed search index, see RouteEntry.
    val nameZhHans: String = "",
    val nameEnLower: String = "",
)

data class EtaEntry(
    /** Epoch millis, null when the operator only returned a remark. */
    val etaMillis: Long?,
    val remarkZh: String,
    val remarkEn: String,
    val destZh: String,
    val destEn: String,
    val co: String,
)

sealed interface EtaState {
    data object Loading : EtaState
    data class Loaded(val etas: List<EtaEntry>) : EtaState
    /** Operator has no live ETA integration (e.g. ferries) or returned nothing. */
    data object NoData : EtaState
    data class Failed(val message: String) : EtaState
}

enum class AppLanguage(val prefValue: String) {
    SYSTEM("system"), SIMPLIFIED("sc"), TRADITIONAL("tc"), ENGLISH("en");

    companion object {
        fun fromPref(value: String?): AppLanguage =
            entries.firstOrNull { it.prefValue == value } ?: SYSTEM
    }
}

enum class DarkMode(val prefValue: String) {
    SYSTEM("system"), LIGHT("light"), DARK("dark");

    companion object {
        fun fromPref(value: String?): DarkMode =
            entries.firstOrNull { it.prefValue == value } ?: SYSTEM
    }
}

/** Language actually used for data names, after resolving "system". */
enum class DataLanguage { SIMPLIFIED, TRADITIONAL, ENGLISH }

fun RouteEntry.destName(lang: DataLanguage): String = when (lang) {
    DataLanguage.ENGLISH -> destEn.ifBlank { destZh }
    DataLanguage.TRADITIONAL -> destZh.ifBlank { destEn }
    DataLanguage.SIMPLIFIED -> ZhHans.toSimplified(destZh.ifBlank { destEn })
}

fun RouteEntry.origName(lang: DataLanguage): String = when (lang) {
    DataLanguage.ENGLISH -> origEn.ifBlank { origZh }
    DataLanguage.TRADITIONAL -> origZh.ifBlank { origEn }
    DataLanguage.SIMPLIFIED -> ZhHans.toSimplified(origZh.ifBlank { origEn })
}

fun StopEntry.displayName(lang: DataLanguage): String = when (lang) {
    DataLanguage.ENGLISH -> nameEn.ifBlank { nameZh }
    DataLanguage.TRADITIONAL -> nameZh.ifBlank { nameEn }
    DataLanguage.SIMPLIFIED -> ZhHans.toSimplified(nameZh.ifBlank { nameEn })
}

fun MergedStop.displayName(lang: DataLanguage): String = when (lang) {
    DataLanguage.ENGLISH -> nameEn.ifBlank { nameZh }
    DataLanguage.TRADITIONAL -> nameZh.ifBlank { nameEn }
    DataLanguage.SIMPLIFIED -> ZhHans.toSimplified(nameZh.ifBlank { nameEn })
}

fun EtaEntry.remark(lang: DataLanguage): String = when (lang) {
    DataLanguage.ENGLISH -> remarkEn
    DataLanguage.TRADITIONAL -> remarkZh
    DataLanguage.SIMPLIFIED -> ZhHans.toSimplified(remarkZh)
}

/** ETA display format, same options as the web version. */
enum class EtaFormat(val prefValue: String) {
    DIFF("diff"), EXACT("exact"), MIXED("mixed");

    companion object {
        fun fromPref(value: String?): EtaFormat =
            entries.firstOrNull { it.prefValue == value } ?: DIFF
    }
}

/** Route-number pad layout, same options as the web version. */
enum class NumPadOrder(val prefValue: String, val keys: String) {
    ORDER_123("123456789c0b", "123456789c0b"),
    ORDER_789("789456123c0b", "789456123c0b");

    companion object {
        fun fromPref(value: String?): NumPadOrder =
            entries.firstOrNull { it.prefValue == value } ?: ORDER_123
    }
}

/** Operator sort preference for stop route lists (web: KMB first / CTB first). */
enum class BusSortOrder(val prefValue: String) {
    KMB_FIRST("KMB first"), CTB_FIRST("CTB first");

    companion object {
        fun fromPref(value: String?): BusSortOrder =
            entries.firstOrNull { it.prefValue == value } ?: KMB_FIRST
    }
}

/** HKO weather warning in force. */
data class WeatherWarning(
    val code: String,
    val name: String,
    val issueTime: String,
)

/** App notice (notice.hkbus.app) or special traffic news item. */
data class NoticeItem(
    val title: String,
    val content: String,
    val date: String = "",
    val url: String = "",
)

/** Address search result (map.gov.hk), converted to WGS84. */
data class AddressResult(
    val nameZh: String,
    val nameEn: String,
    val addressZh: String,
    val addressEn: String,
    val lat: Double,
    val lng: Double,
) {
    fun displayName(lang: DataLanguage): String = when (lang) {
        DataLanguage.ENGLISH -> nameEn.ifBlank { nameZh }
        DataLanguage.TRADITIONAL -> nameZh.ifBlank { nameEn }
        DataLanguage.SIMPLIFIED -> ZhHans.toSimplified(nameZh.ifBlank { nameEn })
    }
}


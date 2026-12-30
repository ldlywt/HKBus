package com.ldlywt.hkbuseta

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.location.LocationRequest
import android.os.Build
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ldlywt.hkbuseta.data.AddressResult
import com.ldlywt.hkbuseta.data.AppLanguage
import com.ldlywt.hkbuseta.data.BusSortOrder
import com.ldlywt.hkbuseta.data.DataLanguage
import com.ldlywt.hkbuseta.data.DarkMode
import com.ldlywt.hkbuseta.data.EtaFormat
import com.ldlywt.hkbuseta.data.EtaState
import com.ldlywt.hkbuseta.data.MergedStop
import com.ldlywt.hkbuseta.data.NoticeItem
import com.ldlywt.hkbuseta.data.NumPadOrder
import com.ldlywt.hkbuseta.data.Planner
import com.ldlywt.hkbuseta.data.Prefs
import com.ldlywt.hkbuseta.data.Repository
import com.ldlywt.hkbuseta.data.RouteEntry
import com.ldlywt.hkbuseta.data.UserData
import com.ldlywt.hkbuseta.data.WeatherWarning
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/** Outcome of a location refresh, so the UI can tell the user plainly. */
enum class LocationRefreshResult {
    /** A fresh fix arrived and is now the current location. */
    FRESH,

    /** No fresh fix in time; fell back to the newest last-known fix. */
    STALE_FALLBACK,

    /** No fix at all (fresh or last-known). */
    FAILED,

    /** Location permission not granted. */
    NO_PERMISSION,

    /** GPS/network location providers are switched off. */
    PROVIDERS_OFF,
}

sealed interface DbState {
    data object Loading : DbState
    data class Ready(val db: Repository.Database) : DbState
    data class Failed(val message: String) : DbState
}

/** All user settings in one immutable snapshot for Compose. */
data class SettingsState(
    val language: AppLanguage,
    val accentIndex: Int,
    val darkMode: DarkMode,
    val etaFormat: EtaFormat,
    val numPadOrder: NumPadOrder,
    val busSortOrder: BusSortOrder,
    val isRouteFilter: Boolean,
    val energyMode: Boolean,
    val platformMode: Boolean,
    val annotateScheduled: Boolean,
    val isRecentSearchShown: Boolean,
    val refreshIntervalMs: Long,
    val fontSize: Int,
    val searchRange: Int,
    val vibrateDuration: Int,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {

    val prefs = Prefs(app)
    val repository = Repository(app)

    private val _dbState = MutableStateFlow<DbState>(DbState.Loading)
    val dbState: StateFlow<DbState> = _dbState.asStateFlow()

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<SettingsState> = _settings.asStateFlow()

    // Back-compat accessors used across the UI.
    val language: StateFlow<AppLanguage> get() = _languageFlow
    val accentIndex: StateFlow<Int> get() = _accentFlow
    val darkMode: StateFlow<DarkMode> get() = _darkFlow
    private val _languageFlow = MutableStateFlow(prefs.language)
    private val _accentFlow = MutableStateFlow(prefs.accentIndex)
    private val _darkFlow = MutableStateFlow(prefs.darkMode)

    private val _favorites = MutableStateFlow(prefs.favorites)
    val favorites: StateFlow<Set<String>> = _favorites.asStateFlow()

    private val _savedStops = MutableStateFlow(prefs.savedStops)
    val savedStops: StateFlow<List<String>> = _savedStops.asStateFlow()

    private val _savedEtas = MutableStateFlow(prefs.savedEtas)
    val savedEtas: StateFlow<List<String>> = _savedEtas.asStateFlow()


    private val _pinnedEtas = MutableStateFlow(prefs.pinnedEtas)
    val pinnedEtas: StateFlow<List<String>> = _pinnedEtas.asStateFlow()

    /** Favorites tab sort mode (true = by next ETA), persisted. */
    private val _favSortByTime = MutableStateFlow(prefs.favSortByTime)
    val favSortByTime: StateFlow<Boolean> = _favSortByTime.asStateFlow()

    /** Directions hidden from whole-stop favorites, "stopId|routeKey". */
    private val _favHiddenRows = MutableStateFlow(prefs.favHiddenRows)
    val favHiddenRows: StateFlow<Set<String>> = _favHiddenRows.asStateFlow()

    private val _searchHistory = MutableStateFlow(prefs.routeSearchHistory)
    val searchHistory: StateFlow<List<String>> = _searchHistory.asStateFlow()

    /** ETA cache keyed by "routeKey|co|seq", entries expire after 60s. */
    private val _etaCache = MutableStateFlow<Map<String, EtaState>>(emptyMap())
    val etaCache: StateFlow<Map<String, EtaState>> = _etaCache.asStateFlow()
    private val etaInFlight = HashSet<String>()
    private val etaPendingRefresh = HashSet<String>()
    private val etaFetchedAt = HashMap<String, Long>()

    /** Last successful fetch time per eta key, for "updated x ago". */
    private val _etaFetchedAt = MutableStateFlow<Map<String, Long>>(emptyMap())
    val etaFetchedAtFlow: StateFlow<Map<String, Long>> = _etaFetchedAt.asStateFlow()
    private val etaSemaphore = Semaphore(8)
    private var loadJob: Job? = null
    private var autoRefreshJob: Job? = null

    private val _location = MutableStateFlow<Location?>(null)
    val location: StateFlow<Location?> = _location.asStateFlow()

    private val _weather = MutableStateFlow<List<WeatherWarning>>(emptyList())
    val weather: StateFlow<List<WeatherWarning>> = _weather.asStateFlow()

    private val _appNotices = MutableStateFlow<List<NoticeItem>>(emptyList())
    val appNotices: StateFlow<List<NoticeItem>> = _appNotices.asStateFlow()

    private val _trafficNews = MutableStateFlow<List<NoticeItem>>(emptyList())
    val trafficNews: StateFlow<List<NoticeItem>> = _trafficNews.asStateFlow()
    private val _noticesLoading = MutableStateFlow(false)
    val noticesLoading: StateFlow<Boolean> = _noticesLoading.asStateFlow()

    init {
        loadDatabase()
        refreshWeatherAndNotices()
        restartAutoRefresh()
    }

    private fun readSettings() = SettingsState(
        language = prefs.language,
        accentIndex = prefs.accentIndex,
        darkMode = prefs.darkMode,
        etaFormat = prefs.etaFormat,
        numPadOrder = prefs.numPadOrder,
        busSortOrder = prefs.busSortOrder,
        isRouteFilter = prefs.isRouteFilter,
        energyMode = prefs.energyMode,
        platformMode = prefs.platformMode,
        annotateScheduled = prefs.annotateScheduled,
        isRecentSearchShown = prefs.isRecentSearchShown,
        refreshIntervalMs = prefs.refreshIntervalMs,
        fontSize = prefs.fontSize,
        searchRange = prefs.searchRange,
        vibrateDuration = prefs.vibrateDuration,
    )

    private fun publishSettings() {
        _settings.value = readSettings()
        _languageFlow.value = prefs.language
        _accentFlow.value = prefs.accentIndex
        _darkFlow.value = prefs.darkMode
    }

    /** Language for data names, resolving "follow system". */
    fun dataLanguage(): DataLanguage = when (_settings.value.language) {
        AppLanguage.SIMPLIFIED -> DataLanguage.SIMPLIFIED
        AppLanguage.TRADITIONAL -> DataLanguage.TRADITIONAL
        AppLanguage.ENGLISH -> DataLanguage.ENGLISH
        AppLanguage.SYSTEM -> {
            val locale = MainActivity.systemLocale
            when {
                locale.language != "zh" -> DataLanguage.ENGLISH
                locale.script == "Hans" || locale.country in setOf("CN", "SG", "MY") ->
                    DataLanguage.SIMPLIFIED
                else -> DataLanguage.TRADITIONAL
            }
        }
    }

    fun loadDatabase(forceRefresh: Boolean = false) {
        if (_dbState.value !is DbState.Ready) _dbState.value = DbState.Loading
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            try {
                val db = repository.loadDatabase(forceRefresh)
                _dbState.value = DbState.Ready(db)
                _etaCache.value = emptyMap()
                synchronized(etaFetchedAt) { etaFetchedAt.clear() }
        _etaFetchedAt.value = emptyMap()
                _etaFetchedAt.value = emptyMap()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (_dbState.value !is DbState.Ready) {
                    _dbState.value = DbState.Failed(e.message ?: "load failed")
                }
            }
        }
    }

    fun refreshWeatherAndNotices() {
        viewModelScope.launch {
            _noticesLoading.value = true
            val lang = dataLanguage()
            _weather.value = repository.fetchWeatherWarnings(lang)
            _appNotices.value = repository.fetchAppNotices(lang)
            _trafficNews.value = repository.fetchTrafficNews(lang)
            _noticesLoading.value = false
        }
    }

    // ------------------------------------------------------------- settings

    fun setLanguage(language: AppLanguage) {
        prefs.language = language
        publishSettings()
        _etaCache.value = emptyMap()
        synchronized(etaFetchedAt) { etaFetchedAt.clear() }
        refreshWeatherAndNotices()
    }

    fun setAccent(index: Int) {
        prefs.accentIndex = index
        publishSettings()
    }

    fun setDarkMode(mode: DarkMode) {
        prefs.darkMode = mode
        publishSettings()
    }

    fun setEtaFormat(value: EtaFormat) {
        prefs.etaFormat = value
        publishSettings()
    }

    fun setNumPadOrder(value: NumPadOrder) {
        prefs.numPadOrder = value
        publishSettings()
    }

    fun setBusSortOrder(value: BusSortOrder) {
        prefs.busSortOrder = value
        publishSettings()
    }

    fun setRouteFilter(value: Boolean) {
        prefs.isRouteFilter = value
        publishSettings()
    }

    fun setEnergyMode(value: Boolean) {
        prefs.energyMode = value
        publishSettings()
        restartAutoRefresh()
    }

    fun setPlatformMode(value: Boolean) {
        prefs.platformMode = value
        publishSettings()
    }

    fun setAnnotateScheduled(value: Boolean) {
        prefs.annotateScheduled = value
        publishSettings()
    }

    fun setRecentSearchShown(value: Boolean) {
        prefs.isRecentSearchShown = value
        publishSettings()
    }

    fun setRefreshInterval(ms: Long) {
        prefs.refreshIntervalMs = ms
        publishSettings()
        restartAutoRefresh()
    }

    fun setFontSize(value: Int) {
        prefs.fontSize = value
        publishSettings()
    }

    fun setSearchRange(value: Int) {
        prefs.searchRange = value
        publishSettings()
    }

    fun setVibrateDuration(value: Int) {
        prefs.vibrateDuration = value
        publishSettings()
    }

    // ------------------------------------------------------------ favorites

    fun toggleFavorite(routeKey: String) {
        val next = _favorites.value.toMutableSet()
        if (!next.add(routeKey)) next.remove(routeKey)
        prefs.favorites = next
        _favorites.value = next
    }

    fun toggleSavedStop(stopId: String) {
        val next = _savedStops.value.toMutableList()
        if (!next.remove(stopId)) next.add(stopId)
        prefs.savedStops = next
        _savedStops.value = next
        clearHiddenRows(stopId)
    }

    /** Drop individually-hidden directions of a stop (fresh start). */
    private fun clearHiddenRows(stopId: String) {
        val next = _favHiddenRows.value.filterNot { it.startsWith("$stopId|") }.toSet()
        if (next != _favHiddenRows.value) {
            prefs.favHiddenRows = next
            _favHiddenRows.value = next
        }
    }

    fun setFavSortByTime(value: Boolean) {
        prefs.favSortByTime = value
        _favSortByTime.value = value
    }

    /** Home nearby sort mode (true = fastest ETA first), persisted. */
    private val _nearbySortByTime = MutableStateFlow(prefs.nearbySortByTime)
    val nearbySortByTime: StateFlow<Boolean> = _nearbySortByTime.asStateFlow()

    fun setNearbySortByTime(value: Boolean) {
        prefs.nearbySortByTime = value
        _nearbySortByTime.value = value
    }

    /**
     * Apply a whole favorites snapshot at once. The favorites tab uses
     * this for removals and for snackbar undo (restore the snapshot
     * taken before the removal), so every data source stays in sync.
     */
    fun applyFavoriteData(
        favorites: Set<String>,
        savedEtas: List<String>,
        savedStops: List<String>,
        hiddenRows: Set<String>,
    ) {
        prefs.favorites = favorites
        _favorites.value = favorites
        prefs.savedEtas = savedEtas
        _savedEtas.value = savedEtas
        prefs.savedStops = savedStops
        _savedStops.value = savedStops
        prefs.favHiddenRows = hiddenRows
        _favHiddenRows.value = hiddenRows
    }

    fun etaKey(route: RouteEntry, co: String, seq: Int): String =
        "${route.key}|$co|$seq"

    fun toggleSavedEta(key: String) {
        val next = _savedEtas.value.toMutableList()
        if (!next.remove(key)) next.add(key)
        prefs.savedEtas = next
        _savedEtas.value = next
    }

    fun togglePinnedEta(key: String) {
        val next = _pinnedEtas.value.toMutableList()
        if (!next.remove(key)) next.add(key)
        prefs.pinnedEtas = next
        _pinnedEtas.value = next
    }

    /** Remove a saved line from both saved ETAs and favorite routes. */
    fun removeSavedLine(routeKey: String, etaKey: String) {
        val nextEtas = _savedEtas.value - etaKey
        if (nextEtas != _savedEtas.value) {
            prefs.savedEtas = nextEtas
            _savedEtas.value = nextEtas
        }
        val nextFavs = _favorites.value - routeKey
        if (nextFavs != _favorites.value) {
            prefs.favorites = nextFavs
            _favorites.value = nextFavs
        }
    }

    fun removeSavedStop(stopId: String) {
        val next = _savedStops.value - stopId
        if (next != _savedStops.value) {
            prefs.savedStops = next
            _savedStops.value = next
        }
        clearHiddenRows(stopId)
    }

    fun clearPinnedEtas() {
        prefs.pinnedEtas = emptyList()
        _pinnedEtas.value = emptyList()
    }

    // --------------------------------------------------------------- history

    fun addSearchHistory(route: String) {
        val value = route.trim()
        if (value.isEmpty()) return
        val next = (listOf(value) + _searchHistory.value.filter { it != value })
            .take(20)
        prefs.routeSearchHistory = next
        _searchHistory.value = next
    }

    fun clearSearchHistory() {
        prefs.routeSearchHistory = emptyList()
        _searchHistory.value = emptyList()
    }

    // ---------------------------------------------------------- import/export

    fun exportUserData(): String = UserData.exportJson(prefs, prefs.darkMode)

    fun importUserData(text: String): UserData.ImportSummary {
        val db = (_dbState.value as? DbState.Ready)?.db
        val summary = UserData.importJson(prefs, db, text)
        _savedStops.value = prefs.savedStops
        _savedEtas.value = prefs.savedEtas
        _pinnedEtas.value = prefs.pinnedEtas
        _favorites.value = prefs.favorites
        publishSettings()
        restartAutoRefresh()
        return summary
    }

    // ------------------------------------------------------------------ ETA

    fun setLocation(location: Location?) {
        if (location == null) return
        // Never let an older cached fix overwrite a fresher one: after
        // walking to a new stop, a stale last-known replayed by the
        // system would otherwise pin "nearby" to the old district.
        val current = _location.value
        if (current == null || location.time >= current.time) {
            _location.value = location
        }
    }

    /** True when there is no fix or it is older than [maxAgeMs]. */
    fun locationIsStale(maxAgeMs: Long = LOCATION_STALE_MS): Boolean {
        val current = _location.value ?: return true
        return System.currentTimeMillis() - current.time > maxAgeMs
    }

    private fun hasLocationPermission(): Boolean {
        val app = getApplication<Application>()
        return ContextCompat.checkSelfPermission(
            app, Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                app, Manifest.permission.ACCESS_COARSE_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED
    }

    private fun lastKnownLocation(manager: LocationManager): Location? =
        listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER,
        ).mapNotNull { provider ->
            try {
                @Suppress("MissingPermission")
                manager.getLastKnownLocation(provider)
            } catch (e: Exception) {
                null
            }
        }.maxByOrNull { it.time }

    /**
     * Force a fresh location fix. This is what pull-to-refresh calls:
     * it registers for live updates on every enabled provider (GPS +
     * network, fused on API 31+) instead of trusting last-known, which
     * can be from wherever the user was when the app last ran.
     *
     * Returns as soon as a fix is accurate enough (<= 50 m), or after
     * a short grace period with the best fix seen, or at [timeoutMs].
     * Fixes timestamped well before the request are cached replays and
     * are ignored. Every accepted fix is published immediately, so the
     * nearby list recomputes as soon as the position moves. On timeout
     * it falls back to the newest last-known fix and says so via
     * [LocationRefreshResult.STALE_FALLBACK] instead of failing silently.
     *
     * With [forceFresh] false (app start / resume), a fix younger than
     * 60 s is kept as-is and no providers are woken up.
     */
    suspend fun refreshLocationFresh(
        forceFresh: Boolean = true,
        timeoutMs: Long = 8_000L,
    ): LocationRefreshResult {
        if (!hasLocationPermission()) return LocationRefreshResult.NO_PERMISSION
        if (!forceFresh && !locationIsStale()) return LocationRefreshResult.FRESH
        val app = getApplication<Application>()
        val manager = app.getSystemService(Context.LOCATION_SERVICE)
            as? LocationManager ?: return LocationRefreshResult.FAILED
        // Seed the UI with last-known right away (guarded by timestamp
        // in setLocation) while the fresh fix is on its way.
        setLocation(lastKnownLocation(manager))
        val providers = buildList {
            if (Build.VERSION.SDK_INT >= 31) add(LocationManager.FUSED_PROVIDER)
            add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
        }.filter { provider ->
            try {
                manager.isProviderEnabled(provider)
            } catch (e: Exception) {
                false
            }
        }
        if (providers.isEmpty()) return LocationRefreshResult.PROVIDERS_OFF
        val startedAt = System.currentTimeMillis()
        var best: Location? = null
        val listener = LocationListener { fix ->
            // Ignore cached replays from before this request.
            if (fix.time < startedAt - 20_000L) return@LocationListener
            val previous = best
            if (previous == null ||
                (fix.hasAccuracy() && fix.accuracy < previous.accuracy)
            ) {
                best = fix
            }
            setLocation(fix)
        }
        try {
            for (provider in providers) {
                try {
                    @Suppress("MissingPermission")
                    if (Build.VERSION.SDK_INT >= 31) {
                        manager.requestLocationUpdates(
                            provider,
                            LocationRequest.Builder(1_000L)
                                .setQuality(LocationRequest.QUALITY_HIGH_ACCURACY)
                                .setMinUpdateDistanceMeters(0f)
                                .build(),
                            ContextCompat.getMainExecutor(app),
                            listener,
                        )
                    } else {
                        @Suppress("DEPRECATION")
                        manager.requestLocationUpdates(
                            provider, 0L, 0f, listener, Looper.getMainLooper(),
                        )
                    }
                } catch (e: Exception) {
                    // One provider failing must not block the others.
                }
            }
            // Wait for a good-enough fix: accurate fix wins instantly,
            // any fix is accepted after a grace period (network fixes
            // are usually plenty for a 100 m nearby radius), and the
            // hard timeout bounds the pull-to-refresh spinner.
            while (true) {
                val fix = best
                val elapsed = System.currentTimeMillis() - startedAt
                if (fix != null && fix.hasAccuracy() && fix.accuracy <= 50f) break
                if (fix != null && elapsed >= 2_500L) break
                if (elapsed >= timeoutMs) break
                delay(100L)
            }
        } finally {
            try {
                manager.removeUpdates(listener)
            } catch (e: Exception) {
                // Nothing sensible to do; updates die with the process.
            }
        }
        if (best != null) return LocationRefreshResult.FRESH
        val fallback = lastKnownLocation(manager)
        if (fallback != null) {
            setLocation(fallback)
            return LocationRefreshResult.STALE_FALLBACK
        }
        return LocationRefreshResult.FAILED
    }

    fun requestEta(route: RouteEntry, co: String, seq: Int, force: Boolean = false) {
        val db = (_dbState.value as? DbState.Ready)?.db ?: return
        val key = etaKey(route, co, seq)
        if (!force) {
            val fetchedAt = synchronized(etaFetchedAt) { etaFetchedAt[key] }
            if (fetchedAt != null &&
                System.currentTimeMillis() - fetchedAt < ETA_TTL_MS &&
                _etaCache.value[key] is EtaState.Loaded
            ) {
                return
            }
        }
        synchronized(etaInFlight) {
            if (!etaInFlight.add(key)) {
                if (force) etaPendingRefresh.add(key)
                return
            }
        }
        if (_etaCache.value[key] !is EtaState.Loaded) {
            _etaCache.update { it + (key to EtaState.Loading) }
        }
        viewModelScope.launch {
            val result = etaSemaphore.withPermit {
                repository.fetchEtas(db, route, seq, co, dataLanguage())
            }
            _etaCache.update { it + (key to result) }
            val fetchedAt = System.currentTimeMillis()
            synchronized(etaFetchedAt) { etaFetchedAt[key] = fetchedAt }
            _etaFetchedAt.update { it + (key to fetchedAt) }
            val rerun = synchronized(etaInFlight) {
                etaInFlight.remove(key)
                etaPendingRefresh.remove(key)
            }
            if (rerun) requestEta(route, co, seq, force = true)
        }
    }

    fun refreshEtas(requests: List<Triple<RouteEntry, String, Int>>) {
        requests.forEach { (route, co, seq) -> requestEta(route, co, seq, force = true) }
    }

    /**
     * Force-refresh [requests] and suspend until they settle (loaded,
     * no-data or failed) or [timeoutMs] passes, so a pull-to-refresh
     * spinner reflects real work instead of a fixed delay. Requests
     * already in flight are awaited too.
     */
    suspend fun refreshEtasAndWait(
        requests: List<Triple<RouteEntry, String, Int>>,
        timeoutMs: Long = 6_000L,
    ) {
        if (requests.isEmpty()) return
        val keys = requests.map { (route, co, seq) -> etaKey(route, co, seq) }
        refreshEtas(requests)
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val pending = synchronized(etaInFlight) {
                keys.any { it in etaInFlight || it in etaPendingRefresh }
            }
            if (!pending) return
            delay(100L)
        }
    }

    /** Auto-refresh visible ETAs on the configured interval. */
    private fun restartAutoRefresh() {
        autoRefreshJob?.cancel()
        val interval = prefs.refreshIntervalMs
        if (interval <= 0 || prefs.energyMode) return
        autoRefreshJob = viewModelScope.launch {
            while (isActive) {
                delay(interval)
                val db = (_dbState.value as? DbState.Ready)?.db ?: continue
                // Refresh everything currently cached (i.e. on screen
                // recently); TTL logic in requestEta is bypassed by force.
                val keys = _etaCache.value.keys.toList()
                for (key in keys) {
                    val parts = key.split("|")
                    if (parts.size != 3) continue
                    val route = db.routeByKey[parts[0]] ?: continue
                    val seq = parts[2].toIntOrNull() ?: continue
                    requestEta(route, parts[1], seq, force = true)
                }
            }
        }
    }

    // --------------------------------------------------------------- planner

    suspend fun planJourney(
        startLat: Double,
        startLng: Double,
        endLat: Double,
        endLng: Double,
    ): List<Planner.Plan> {
        val db = (_dbState.value as? DbState.Ready)?.db ?: return emptyList()
        return withContext(Dispatchers.Default) {
            Planner.plan(db, startLat, startLng, endLat, endLng)
        }
    }

    suspend fun searchAddress(query: String): List<AddressResult> =
        repository.searchAddress(query)

    private companion object {
        const val ETA_TTL_MS = 60_000L

        /** A fix older than this is refreshed on home entry / resume. */
        const val LOCATION_STALE_MS = 60_000L
    }
}

/** Distance in metres between two lat/lng points. */
fun distanceMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Float {
    val result = FloatArray(1)
    Location.distanceBetween(lat1, lng1, lat2, lng2, result)
    return result[0]
}

fun List<MergedStop>.nearestTo(
    location: Location,
    limit: Int,
): List<Pair<MergedStop, Float>> =
    map { it to distanceMeters(location.latitude, location.longitude, it.lat, it.lng) }
        .sortedBy { it.second }
        .take(limit)

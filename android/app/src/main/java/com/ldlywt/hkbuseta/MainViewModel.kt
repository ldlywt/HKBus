package com.ldlywt.hkbuseta

import android.app.Application
import android.location.Location
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ldlywt.hkbuseta.data.AddressResult
import com.ldlywt.hkbuseta.data.AppLanguage
import com.ldlywt.hkbuseta.data.BusSortOrder
import com.ldlywt.hkbuseta.data.DataLanguage
import com.ldlywt.hkbuseta.data.DarkMode
import com.ldlywt.hkbuseta.data.EmotionCheckIn
import com.ldlywt.hkbuseta.data.EtaFormat
import com.ldlywt.hkbuseta.data.EtaState
import com.ldlywt.hkbuseta.data.MergedStop
import com.ldlywt.hkbuseta.data.NoticeItem
import com.ldlywt.hkbuseta.data.NumPadOrder
import com.ldlywt.hkbuseta.data.Planner
import com.ldlywt.hkbuseta.data.Prefs
import com.ldlywt.hkbuseta.data.Repository
import com.ldlywt.hkbuseta.data.RouteCollection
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

    private val _collections = MutableStateFlow(prefs.collections)
    val collections: StateFlow<List<RouteCollection>> = _collections.asStateFlow()

    private val _pinnedEtas = MutableStateFlow(prefs.pinnedEtas)
    val pinnedEtas: StateFlow<List<String>> = _pinnedEtas.asStateFlow()

    private val _searchHistory = MutableStateFlow(prefs.routeSearchHistory)
    val searchHistory: StateFlow<List<String>> = _searchHistory.asStateFlow()

    private val _emotionCheckIns = MutableStateFlow(prefs.emotionCheckIns)
    val emotionCheckIns: StateFlow<List<EmotionCheckIn>> =
        _emotionCheckIns.asStateFlow()

    /** ETA cache keyed by "routeKey|co|seq", entries expire after 60s. */
    private val _etaCache = MutableStateFlow<Map<String, EtaState>>(emptyMap())
    val etaCache: StateFlow<Map<String, EtaState>> = _etaCache.asStateFlow()
    private val etaInFlight = HashSet<String>()
    private val etaPendingRefresh = HashSet<String>()
    private val etaFetchedAt = HashMap<String, Long>()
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

    fun clearPinnedEtas() {
        prefs.pinnedEtas = emptyList()
        _pinnedEtas.value = emptyList()
    }

    // ----------------------------------------------------------- collections

    fun addCollection(name: String) {
        val next = _collections.value + RouteCollection(
            name = name.ifBlank { "Collection ${_collections.value.size + 1}" },
            schedules = Prefs.defaultCollections().first().schedules,
        )
        prefs.collections = next
        _collections.value = next
    }

    fun removeCollection(index: Int) {
        val next = _collections.value.filterIndexed { i, _ -> i != index }
        prefs.collections = next
        _collections.value = next
    }

    fun renameCollection(index: Int, name: String) {
        val next = _collections.value.mapIndexed { i, c ->
            if (i == index) c.copy(name = name) else c
        }
        prefs.collections = next
        _collections.value = next
    }

    fun toggleCollectionEta(index: Int, key: String) {
        val next = _collections.value.mapIndexed { i, c ->
            if (i != index) {
                c
            } else {
                val list = c.list.toMutableList()
                if (!list.remove(key)) list.add(key)
                c.copy(list = list)
            }
        }
        prefs.collections = next
        _collections.value = next
    }

    fun updateCollectionSchedules(
        index: Int,
        schedules: List<com.ldlywt.hkbuseta.data.DaySchedule>,
    ) {
        val next = _collections.value.mapIndexed { i, c ->
            if (i == index) c.copy(schedules = schedules) else c
        }
        prefs.collections = next
        _collections.value = next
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

    // --------------------------------------------------------------- emotion

    fun addEmotionCheckIn(checkIn: EmotionCheckIn) {
        val next = _emotionCheckIns.value + checkIn
        prefs.emotionCheckIns = next
        _emotionCheckIns.value = next
    }

    fun updateLastEmotionGratitude(count: Int) {
        val current = _emotionCheckIns.value
        if (current.isEmpty()) return
        val next = current.dropLast(1) + current.last().copy(gratitudeCnt = count)
        prefs.emotionCheckIns = next
        _emotionCheckIns.value = next
    }

    // ---------------------------------------------------------- import/export

    fun exportUserData(): String = UserData.exportJson(prefs, prefs.darkMode)

    fun importUserData(text: String): UserData.ImportSummary {
        val db = (_dbState.value as? DbState.Ready)?.db
        val summary = UserData.importJson(prefs, db, text)
        _savedStops.value = prefs.savedStops
        _savedEtas.value = prefs.savedEtas
        _collections.value = prefs.collections
        _pinnedEtas.value = prefs.pinnedEtas
        _favorites.value = prefs.favorites
        publishSettings()
        restartAutoRefresh()
        return summary
    }

    // ------------------------------------------------------------------ ETA

    fun setLocation(location: Location?) {
        if (location != null) _location.value = location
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
            synchronized(etaFetchedAt) { etaFetchedAt[key] = System.currentTimeMillis() }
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

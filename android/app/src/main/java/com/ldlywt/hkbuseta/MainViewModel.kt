package com.ldlywt.hkbuseta

import android.app.Application
import android.location.Location
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ldlywt.hkbuseta.data.AppLanguage
import com.ldlywt.hkbuseta.data.DataLanguage
import com.ldlywt.hkbuseta.data.DarkMode
import com.ldlywt.hkbuseta.data.EtaState
import com.ldlywt.hkbuseta.data.MergedStop
import com.ldlywt.hkbuseta.data.Prefs
import com.ldlywt.hkbuseta.data.Repository
import com.ldlywt.hkbuseta.data.RouteEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.Locale

sealed interface DbState {
    data object Loading : DbState
    data class Ready(val db: Repository.Database) : DbState
    data class Failed(val message: String) : DbState
}

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = Prefs(app)
    private val repository = Repository(app)

    private val _dbState = MutableStateFlow<DbState>(DbState.Loading)
    val dbState: StateFlow<DbState> = _dbState.asStateFlow()

    private val _language = MutableStateFlow(prefs.language)
    val language: StateFlow<AppLanguage> = _language.asStateFlow()

    private val _accentIndex = MutableStateFlow(prefs.accentIndex)
    val accentIndex: StateFlow<Int> = _accentIndex.asStateFlow()

    private val _darkMode = MutableStateFlow(prefs.darkMode)
    val darkMode: StateFlow<DarkMode> = _darkMode.asStateFlow()

    private val _favorites = MutableStateFlow(prefs.favorites)
    val favorites: StateFlow<Set<String>> = _favorites.asStateFlow()

    /** ETA cache keyed by "routeKey|co|seq", entries expire after 60s. */
    private val _etaCache = MutableStateFlow<Map<String, EtaState>>(emptyMap())
    val etaCache: StateFlow<Map<String, EtaState>> = _etaCache.asStateFlow()
    private val etaInFlight = HashSet<String>()
    private val etaPendingRefresh = HashSet<String>()
    private val etaFetchedAt = HashMap<String, Long>()
    // Route detail requests ETA per visible stop; cap concurrency so
    // scrolling a long route does not flood the operators.
    private val etaSemaphore = Semaphore(8)
    private var loadJob: Job? = null

    private val _location = MutableStateFlow<Location?>(null)
    val location: StateFlow<Location?> = _location.asStateFlow()

    init {
        loadDatabase()
    }

    /** Language for data names, resolving "follow system". */
    fun dataLanguage(): DataLanguage = when (_language.value) {
        AppLanguage.SIMPLIFIED -> DataLanguage.SIMPLIFIED
        AppLanguage.TRADITIONAL -> DataLanguage.TRADITIONAL
        AppLanguage.ENGLISH -> DataLanguage.ENGLISH
        AppLanguage.SYSTEM -> {
            // Locale.getDefault() may hold a previous in-app override;
            // MainActivity captured the real system locale at startup.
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
        // Keep showing current data while refreshing; only the first load
        // (or a retry after failure) shows the loading screen.
        if (_dbState.value !is DbState.Ready) _dbState.value = DbState.Loading
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            try {
                val db = withContext(Dispatchers.IO) {
                    repository.loadDatabase(forceRefresh)
                }
                _dbState.value = DbState.Ready(db)
                _etaCache.value = emptyMap()
                synchronized(etaFetchedAt) { etaFetchedAt.clear() }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                // A failed refresh keeps the previously loaded data.
                if (_dbState.value !is DbState.Ready) {
                    _dbState.value = DbState.Failed(e.message ?: "load failed")
                }
            }
        }
    }

    fun setLanguage(language: AppLanguage) {
        prefs.language = language
        _language.value = language
        // Some operators return remarks in the requested language; cached
        // ETAs would keep showing the previous language after recreate().
        _etaCache.value = emptyMap()
        synchronized(etaFetchedAt) { etaFetchedAt.clear() }
    }

    fun setAccent(index: Int) {
        prefs.accentIndex = index
        _accentIndex.value = index
    }

    fun setDarkMode(mode: DarkMode) {
        prefs.darkMode = mode
        _darkMode.value = mode
    }

    fun toggleFavorite(routeKey: String) {
        val next = _favorites.value.toMutableSet()
        if (!next.add(routeKey)) next.remove(routeKey)
        prefs.favorites = next
        _favorites.value = next
    }

    fun setLocation(location: Location?) {
        if (location != null) _location.value = location
    }

    fun etaKey(route: RouteEntry, co: String, seq: Int): String = "${route.key}|$co|$seq"

    /**
     * Fetch ETA if not cached or cached more than 60s ago (or [force]).
     * Without expiry, revisiting a screen would show minutes-old ETAs
     * ticking down past zero forever.
     */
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
                // A refresh tapped while a fetch is running is queued
                // instead of silently dropped.
                if (force) etaPendingRefresh.add(key)
                return
            }
        }
        if (_etaCache.value[key] !is EtaState.Loaded) {
            _etaCache.update { it + (key to EtaState.Loading) }
        }
        viewModelScope.launch {
            val result = etaSemaphore.withPermit {
                withContext(Dispatchers.IO) {
                    repository.fetchEtas(db, route, seq, co, dataLanguage())
                }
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

    private companion object {
        const val ETA_TTL_MS = 60_000L
    }

    fun refreshEtas(requests: List<Triple<RouteEntry, String, Int>>) {
        requests.forEach { (route, co, seq) -> requestEta(route, co, seq, force = true) }
    }
}

/** Distance in metres between two lat/lng points. */
fun distanceMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Float {
    val result = FloatArray(1)
    Location.distanceBetween(lat1, lng1, lat2, lng2, result)
    return result[0]
}

fun List<MergedStop>.nearestTo(location: Location, limit: Int): List<Pair<MergedStop, Float>> =
    map { it to distanceMeters(location.latitude, location.longitude, it.lat, it.lng) }
        .sortedBy { it.second }
        .take(limit)

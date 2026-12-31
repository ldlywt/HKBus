package com.ldlywt.hkbuseta.ui

import android.location.Location
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ldlywt.hkbuseta.LocationRefreshResult
import com.ldlywt.hkbuseta.MainViewModel
import com.ldlywt.hkbuseta.R
import com.ldlywt.hkbuseta.data.BusSortOrder
import com.ldlywt.hkbuseta.data.DataLanguage
import com.ldlywt.hkbuseta.data.EtaState
import com.ldlywt.hkbuseta.data.MergedStop
import com.ldlywt.hkbuseta.data.Repository
import com.ldlywt.hkbuseta.data.RouteEntry
import com.ldlywt.hkbuseta.data.destName
import com.ldlywt.hkbuseta.data.displayName
import com.ldlywt.hkbuseta.data.origName
import com.ldlywt.hkbuseta.distanceMeters
import com.ldlywt.hkbuseta.nearestTo
import java.time.LocalDateTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Natural sort for route numbers: 2 < 5C < 10 < A21 < N271. */
fun routeSortKey(route: String): String {
    val digits = route.takeWhile { it.isDigit() }
    val prefix = route.takeWhile { !it.isDigit() }
    return prefix.padEnd(2, ' ') + digits.padStart(4, '0') + route
}

data class RouteAtStop(val route: RouteEntry, val co: String, val seq: Int)

/** Distinct routes serving a merged stop, sorted by route number. */
fun routesAtStop(
    db: Repository.Database,
    stop: MergedStop,
    sortOrder: BusSortOrder = BusSortOrder.KMB_FIRST,
): List<RouteAtStop> {
    val byKey = LinkedHashMap<String, RouteAtStop>()
    for ((co, stopId) in stop.companyStops) {
        for ((route, seq) in db.routesByCompanyStop[co to stopId].orEmpty()) {
            byKey.putIfAbsent(route.key, RouteAtStop(route, co, seq))
        }
    }
    val preferred = if (sortOrder == BusSortOrder.KMB_FIRST) "kmb" else "ctb"
    return byKey.values.sortedWith(
        compareBy(
            { if (it.co == preferred) 0 else 1 },
            { routeSortKey(it.route.route) },
        ),
    )
}

/** Resolve an internal eta key "routeKey|co|seq" against the DB. */
fun resolveEtaKey(
    db: Repository.Database,
    key: String,
): Triple<RouteEntry, String, Int>? {
    val parts = key.split("|")
    if (parts.size != 3) return null
    val route = db.routeByKey[parts[0]] ?: return null
    val seq = parts[2].toIntOrNull() ?: return null
    val co = parts[1].ifBlank { route.primaryCo }
    if (seq !in (route.stops[co]?.indices ?: IntRange.EMPTY)) return null
    return Triple(route, co, seq)
}

/** Max nearby routes whose ETA is prefetched for display + time sort. */
private const val NEARBY_ETA_FETCH_CAP = 160

data class NearbyRoute(
    val route: RouteEntry,
    val co: String,
    val seq: Int,
    val stopId: String,
    val distanceMeters: Float,
)

/**
 * Nearby routes exactly as upstream NearbyRouteList.getRoutes: every
 * raw stop within [rangeMeters] (sorted by distance, first 200), all
 * routes serving those stops grouped by transport type, de-duplicated
 * by route+company keeping the lowest serviceType seen first, capped
 * at 80 per type. Companies scanned match upstream (mtr/ferry are not
 * part of the nearby list upstream either).
 */
fun nearbyRoutesGrouped(
    db: Repository.Database,
    location: Location,
    rangeMeters: Int,
    isRouteFilter: Boolean,
): Map<String, List<NearbyRoute>> {
    val coToType = mapOf(
        "kmb" to "bus", "nlb" to "bus", "ctb" to "bus",
        "lrtfeeder" to "bus", "gmb" to "minibus", "lightRail" to "lightRail",
    )
    val routeOrder = db.routes.withIndex().associate { (i, r) -> r.key to i }
    val nearStops = db.stopById.values
        .map { stop ->
            stop to distanceMeters(
                location.latitude, location.longitude, stop.lat, stop.lng,
            )
        }
        .filter { (_, meters) -> meters < rangeMeters }
        .sortedBy { it.second }
        .take(200)
    val added = ArrayList<Triple<String, String, String>>()
    val grouped = linkedMapOf<String, MutableList<NearbyRoute>>(
        "bus" to ArrayList(), "mtr" to ArrayList(),
        "lightRail" to ArrayList(), "minibus" to ArrayList(),
        "ferry" to ArrayList(),
    )
    for ((stop, meters) in nearStops) {
        for (co in listOf("kmb", "lrtfeeder", "lightRail", "gmb", "ctb", "nlb")) {
            val serving = db.routesByCompanyStop[co to stop.id].orEmpty()
                .sortedBy { routeOrder[it.first.key] ?: Int.MAX_VALUE }
            for ((route, seq) in serving) {
                val seenLower = added.any { (r, c, svc) ->
                    r == route.route && c == co &&
                        (svc.toIntOrNull() ?: 0) < (route.serviceType.toIntOrNull() ?: 0)
                }
                if (seenLower) continue
                grouped.getValue(coToType.getValue(co)) +=
                    NearbyRoute(route, co, seq, stop.id, meters)
                added += Triple(route.route, co, route.serviceType)
            }
        }
    }
    return grouped.mapValues { (_, list) ->
        list.distinctBy { "${it.route.key}/${it.seq}" }
            .filter { !isRouteFilter || db.runsToday(it.route) }
            .take(80)
    }.filterValues { it.isNotEmpty() }
}

@Composable
fun HomeScreen(
    vm: MainViewModel,
    db: Repository.Database,
    lang: DataLanguage,
    location: Location?,
    hasLocationPermission: Boolean,
    onRequestLocation: () -> Unit,
    onRefreshLocation: suspend () -> LocationRefreshResult,
    onOpenRoute: (RouteEntry, String, Int) -> Unit,
    onOpenStop: (MergedStop) -> Unit,
    onOpenNotices: () -> Unit = {},
) {
    val palette = LocalPalette.current
    val context = LocalContext.current
    val settings by vm.settings.collectAsState()
    val weather by vm.weather.collectAsState()
    val appNotices by vm.appNotices.collectAsState()
    val etaCache by vm.etaCache.collectAsState()
    val sortByTime by vm.nearbySortByTime.collectAsState()

    // Bucket the position to a ~50 m grid: a fresh fix a few metres
    // from the last one (tab switch / resume auto-refresh) must not
    // recompute the whole nearby set and reshuffle the cards.
    val latBucket = location?.let { (it.latitude * 2000).toInt() }
    val lngBucket = location?.let { (it.longitude * 2000).toInt() }
    val nearbyGrouped = remember(
        db, latBucket, lngBucket, settings.searchRange, settings.isRouteFilter,
    ) {
        location?.let {
            nearbyRoutesGrouped(db, it, settings.searchRange, settings.isRouteFilter)
        } ?: emptyMap()
    }
    // Fastest bus first (default) or nearest stop first, per group.
    // The order is frozen when the nearby set or sort mode changes:
    // etaCache is read only for that snapshot and is deliberately not
    // a remember key. Re-sorting on every arriving ETA (with item
    // placement animation) made the cards slide up and down on each
    // refresh; now ETA numbers update in place and cards stay put.
    // Routes with no live ETA yet / no service sort behind timed ones,
    // then by distance.
    val displayGrouped = remember(nearbyGrouped, sortByTime) {
        if (!sortByTime) {
            nearbyGrouped.mapValues { (_, routes) ->
                routes.sortedBy { it.distanceMeters }
            }
        } else {
            val now = System.currentTimeMillis()
            nearbyGrouped.mapValues { (_, routes) ->
                routes.sortedWith(
                    compareBy(
                        { item: NearbyRoute ->
                            val state = etaCache[
                                vm.etaKey(item.route, item.co, item.seq)
                            ]
                            val next = (state as? EtaState.Loaded)?.etas
                                ?.mapNotNull { it.etaMillis }
                                ?.filter { it >= now - 90_000L }
                                ?.minOrNull()
                            // No timed ETA (loading / no data / failed)
                            // goes behind every timed route.
                            next ?: Long.MAX_VALUE
                        },
                        { it.distanceMeters },
                    ),
                )
            }
        }
    }
    val nearbyFlat = remember(nearbyGrouped) { nearbyGrouped.values.flatten() }
    // ETA coverage for sorting: fetch every displayed route, nearest
    // first, in batches. The old cap of 40 left the rest of an 80-route
    // group unsortable (and showing "no live data"). Each route is one
    // small operator request (joint routes one per company) behind an
    // 8-wide semaphore in the ViewModel; batching keeps a 400 m+ list
    // from firing 160 requests in one burst. Beyond the cap (huge
    // custom ranges) routes simply sort as no-data until opened.
    LaunchedEffect(nearbyFlat) {
        val prioritised = nearbyFlat.sortedBy { it.distanceMeters }
            .take(NEARBY_ETA_FETCH_CAP)
        prioritised.chunked(40).forEachIndexed { index, batch ->
            if (index > 0) delay(600L)
            batch.forEach { vm.requestEta(it.route, it.co, it.seq) }
        }
    }
    val favSnackbarHost = remember { SnackbarHostState() }
    val favoriteBuses = rememberFavoriteBuses(vm, db, lang, favSnackbarHost)

    // Recommended lines at the top of the nearby section, scored by
    // HomeRanking (usage history, time-of-day habit, walking
    // distance, ETA-vs-walk fit). A line already in the favorites
    // section above (same route key) is filtered out of the whole
    // nearby section instead of showing twice.
    //
    // The order is frozen for the refresh cycle: etaCache is read as
    // a snapshot and is deliberately not a remember key, so arriving
    // ETAs only update numbers. It recomputes when the nearby set
    // changes (location bucket / range), the sort mode switches,
    // the user pull-refreshes (rankEpoch), or once when the first
    // batch of ETAs has landed (etaReady) so the ETA-fit factor is
    // judged on real data instead of the loading state.
    val searchHistory by vm.searchHistory.collectAsState()
    val searchCounts by vm.routeSearchCounts.collectAsState()
    val routeBehavior by vm.routeBehavior.collectAsState()
    var rankEpoch by remember { mutableStateOf(0) }
    val etaReady = remember(nearbyFlat, etaCache) {
        nearbyFlat.isNotEmpty() && nearbyFlat.count {
            etaCache[vm.etaKey(it.route, it.co, it.seq)] is EtaState.Loaded
        } * 5 >= nearbyFlat.size * 3
    }
    val (recommended, remainingGrouped) = remember(
        displayGrouped, favoriteBuses.favoriteRouteKeys, rankEpoch, etaReady,
    ) {
        val now = System.currentTimeMillis()
        val hour = java.util.Calendar.getInstance()
            .get(java.util.Calendar.HOUR_OF_DAY)
        val recentRank = searchHistory
            .map { it.uppercase() }
            .withIndex()
            .associate { (index, value) -> value to index }
        val candidates = displayGrouped.values.flatten()
            .filter { it.route.key !in favoriteBuses.favoriteRouteKeys }
            .distinctBy { it.route.key }
        val ranked = candidates.map { item ->
            val etas = (etaCache[vm.etaKey(item.route, item.co, item.seq)]
                as? EtaState.Loaded)?.etas.orEmpty()
            rankNearby(
                item = item,
                behavior = routeBehavior[item.route.key],
                searchCount = searchCounts[item.route.route.uppercase()] ?: 0,
                recentSearchRank = recentRank[item.route.route.uppercase()],
                etaMillis = etas.mapNotNull { it.etaMillis },
                nowMillis = now,
                hour = hour,
            )
        }.sortedWith(
            compareByDescending<RankedNearby> { it.score }
                .thenBy { it.item.distanceMeters },
        )
        val top = ranked.take(HomeRankingWeights.RECOMMENDED_LIMIT)
        val removedKeys = top.map { it.item.route.key }.toSet()
        val remaining = displayGrouped.mapValues { (_, routes) ->
            routes.filterNot {
                it.route.key in removedKeys ||
                    it.route.key in favoriteBuses.favoriteRouteKeys
            }
        }.filterValues { it.isNotEmpty() }
        top to remaining
    }
    var showCustomRange by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val locationStaleText = stringResource(R.string.location_stale_fallback)
    val locationFailedText = stringResource(R.string.location_failed)
    val locationOffText = stringResource(R.string.location_providers_off)

    Box(Modifier.fillMaxSize()) {
    ThemedPullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = {
            if (!refreshing) {
                refreshing = true
                scope.launch {
                    try {
                        if (!hasLocationPermission) {
                            onRequestLocation()
                        } else {
                            // Real refresh: fresh fix first (the old code
                            // never re-located, so after walking to a new
                            // stop it kept refreshing the old district's
                            // routes), then nearby recomputes from the new
                            // position and ETAs are force-refetched.
                            when (onRefreshLocation()) {
                                LocationRefreshResult.FRESH -> Unit
                                LocationRefreshResult.STALE_FALLBACK ->
                                    Toast.makeText(
                                        context, locationStaleText,
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                LocationRefreshResult.PROVIDERS_OFF ->
                                    Toast.makeText(
                                        context, locationOffText,
                                        Toast.LENGTH_LONG,
                                    ).show()
                                LocationRefreshResult.FAILED,
                                LocationRefreshResult.NO_PERMISSION ->
                                    Toast.makeText(
                                        context, locationFailedText,
                                        Toast.LENGTH_LONG,
                                    ).show()
                            }
                        }
                        vm.refreshWeatherAndNotices()
                        val freshLocation = vm.location.value
                        val targets = if (freshLocation != null) {
                            nearbyRoutesGrouped(
                                db, freshLocation,
                                settings.searchRange, settings.isRouteFilter,
                            ).values.flatten()
                        } else {
                            nearbyFlat
                        }
                        vm.refreshEtasAndWait(
                            targets.sortedBy { it.distanceMeters }
                                .take(NEARBY_ETA_FETCH_CAP)
                                .map { Triple(it.route, it.co, it.seq) } +
                                favoriteBuses.refreshTargets,
                        )
                        // Manual refresh is a new cycle: re-rank once
                        // with the fresh ETAs / position.
                        rankEpoch++
                    } finally {
                        refreshing = false
                    }
                }
            }
        },
        modifier = Modifier.fillMaxSize(),
    ) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp, end = 16.dp, top = 6.dp,
            bottom = glassNavBottomContentPadding(),
        ),
    ) {
        if (weather.isNotEmpty()) {
            item {
                AppCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(
                        horizontal = 12.dp, vertical = 9.dp,
                    ),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "⚠ ${stringResource(R.string.weather_warnings)}",
                            color = palette.accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            weather.joinToString(" · ") { it.name },
                            color = palette.ink,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
        if (appNotices.isNotEmpty()) {
            item {
                // One-line notice bar: label + title (ellipsised) +
                // view-all, instead of a tall two-line card.
                AppCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onOpenNotices,
                    contentPadding = PaddingValues(
                        horizontal = 12.dp, vertical = 9.dp,
                    ),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.app_notices),
                            color = palette.ink,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            appNotices.first().title,
                            color = palette.sub,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            stringResource(R.string.view_all),
                            color = palette.accent,
                            fontSize = 12.sp,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        // Favorite buses: below the notices, above nearby. Renders
        // nothing when the user has no favorites.
        favoriteBusesItems(
            state = favoriteBuses,
            lang = lang,
            location = location,
            etaFormat = settings.etaFormat,
            annotateScheduled = settings.annotateScheduled,
            platformMode = settings.platformMode,
            onOpenRoute = onOpenRoute,
            onOpenStop = onOpenStop,
        )
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    stringResource(R.string.settings_range),
                    color = palette.sub,
                    fontSize = 12.sp,
                    maxLines = 1,
                )
                listOf(100, 200, 400).forEach { range ->
                    FilterChip(
                        label = "$range m",
                        selected = settings.searchRange == range,
                        modifier = Modifier.weight(1f),
                        compact = true,
                        onClick = { vm.setSearchRange(range) },
                    )
                }
                FilterChip(
                    label = if (settings.searchRange in listOf(100, 200, 400)) {
                        stringResource(R.string.custom_range)
                    } else {
                        "${stringResource(R.string.custom_range)} ${settings.searchRange}m"
                    },
                    selected = settings.searchRange !in listOf(100, 200, 400),
                    modifier = Modifier.weight(1f),
                    compact = true,
                    onClick = { showCustomRange = true },
                )
            }
        }
        if (location == null) {
            item {
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        Text(
                            stringResource(
                                if (hasLocationPermission) {
                                    R.string.location_unavailable
                                } else {
                                    R.string.location_needed_title
                                },
                            ),
                            color = palette.ink,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        if (!hasLocationPermission) {
                            Text(
                                stringResource(R.string.location_needed_body),
                                color = palette.sub,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(top = 5.dp),
                            )
                            Box(
                                modifier = Modifier
                                    .padding(top = 12.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(palette.accent)
                                    .clickable { onRequestLocation() }
                                    .padding(horizontal = 16.dp, vertical = 9.dp),
                            ) {
                                Text(
                                    stringResource(R.string.allow_location),
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
        } else if (nearbyGrouped.isEmpty()) {
            item {
                EmptyState(stringResource(R.string.no_nearby_routes))
            }
        }
        if (nearbyGrouped.isNotEmpty()) {
            // Recommend title and the nearby sort chips share one line.
            item(key = "nearby-sort") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 4.dp, end = 4.dp, top = 12.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (recommended.isNotEmpty()) {
                        Text(
                            stringResource(R.string.recommend_title),
                            color = palette.ink,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    FilterChip(
                        label = stringResource(R.string.fav_sort_time),
                        selected = sortByTime,
                        compact = true,
                        onClick = { vm.setNearbySortByTime(true) },
                    )
                    Spacer(Modifier.width(6.dp))
                    FilterChip(
                        label = stringResource(R.string.nearby_sort_distance),
                        selected = !sortByTime,
                        compact = true,
                        onClick = { vm.setNearbySortByTime(false) },
                    )
                }
            }
        }
        if (recommended.isNotEmpty()) {
            itemsIndexed(
                recommended,
                key = { _, it ->
                    "rec-${it.item.route.key}-${it.item.co}-${it.item.seq}"
                },
            ) { _, ranked ->
                val item = ranked.item
                RouteCard(
                    route = item.route,
                    lang = lang,
                    etaState = etaCache[
                        vm.etaKey(item.route, item.co, item.seq)
                    ],
                    stopName = (db.stopById[item.stopId]
                        ?.displayName(lang) ?: "") +
                        " · " + distanceText(item.distanceMeters),
                    onClick = { onOpenRoute(item.route, item.co, item.seq) },
                    etaFormat = settings.etaFormat,
                    annotateScheduled = settings.annotateScheduled,
                    platformMode = settings.platformMode,
                    seq = item.seq,
                    reasonLabel = when (ranked.reason) {
                        RecommendReason.TIME_REGULAR ->
                            stringResource(R.string.reason_time_regular)
                        RecommendReason.REGULAR ->
                            stringResource(R.string.reason_regular)
                        RecommendReason.SEARCHED ->
                            stringResource(R.string.reason_searched)
                        RecommendReason.WALK_CATCH -> stringResource(
                            R.string.reason_walk_catch, ranked.walkMinutes,
                        )
                        RecommendReason.WALK_NEAR -> stringResource(
                            R.string.reason_walk, ranked.walkMinutes,
                        )
                        RecommendReason.NONE -> null
                    },
                )
            }
        }
        remainingGrouped.forEach { (type, routes) ->
            item(key = "nearby-header-$type") {
                SectionTitle(
                    stringResource(
                        when (type) {
                            "bus" -> R.string.cat_bus
                            "mtr" -> R.string.cat_mtr
                            "lightRail" -> R.string.co_lightRail
                            "minibus" -> R.string.cat_minibus
                            else -> R.string.cat_ferry
                        },
                    ),
                    routes.size.toString(),
                )
            }
            itemsIndexed(
                routes,
                key = { _, it -> "near-$type-${it.route.key}-${it.co}-${it.seq}" },
            ) { _, item ->
                // No placement/stagger animation here: cards must not
                // move when ETAs refresh.
                RouteCard(
                            route = item.route,
                            lang = lang,
                            etaState = etaCache[
                                vm.etaKey(item.route, item.co, item.seq)
                            ],
                            stopName = (db.stopById[item.stopId]
                                ?.displayName(lang) ?: "") +
                                " · " + distanceText(item.distanceMeters),
                            onClick = { onOpenRoute(item.route, item.co, item.seq) },
                            etaFormat = settings.etaFormat,
                            annotateScheduled = settings.annotateScheduled,
                            platformMode = settings.platformMode,
                            seq = item.seq,
                )
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
    }
    SnackbarHost(
        hostState = favSnackbarHost,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(
                start = 16.dp, end = 16.dp,
                bottom = glassNavOverlayBottomPadding(),
            ),
    ) { data ->
        Snackbar(
            snackbarData = data,
            shape = RoundedCornerShape(14.dp),
            containerColor = palette.ink,
            contentColor = palette.bg,
            actionContentColor = palette.accent,
        )
    }
    }
    if (showCustomRange) {
        var custom by remember { mutableStateOf(settings.searchRange.toFloat()) }
        AlertDialog(
            onDismissRequest = { showCustomRange = false },
            title = { Text(stringResource(R.string.settings_range)) },
            text = {
                Column {
                    Text(
                        "${custom.toInt()} m",
                        color = palette.ink,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Slider(
                        value = custom,
                        onValueChange = { custom = it },
                        valueRange = 50f..2000f,
                        steps = 38,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.setSearchRange(custom.toInt())
                        showCustomRange = false
                    },
                ) { Text(stringResource(R.string.confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { showCustomRange = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

fun stopNameAt(
    db: Repository.Database,
    route: RouteEntry,
    co: String,
    seq: Int,
    lang: DataLanguage,
): String? {
    val stopId = route.stops[co]?.getOrNull(seq) ?: return null
    return db.stopById[stopId]?.displayName(lang)
}

@Composable
fun distanceText(meters: Float): String =
    if (meters < 1000) {
        stringResource(R.string.distance_m, meters.toInt())
    } else {
        stringResource(R.string.distance_km, meters / 1000f)
    }

enum class SearchCategory { ALL, BUS, MTR, MINIBUS, FERRY }

fun RouteEntry.inCategory(category: SearchCategory): Boolean = when (category) {
    SearchCategory.ALL -> true
    SearchCategory.BUS -> co.any { it in setOf("kmb", "ctb", "nlb", "lrtfeeder") }
    SearchCategory.MTR -> co.any { it in setOf("mtr", "lightRail") }
    SearchCategory.MINIBUS -> co.contains("gmb")
    SearchCategory.FERRY -> co.any {
        it in setOf("sunferry", "hkkf", "fortuneferry")
    }
}

@Composable
fun SearchScreen(
    vm: MainViewModel,
    db: Repository.Database,
    lang: DataLanguage,
    onOpenRoute: (RouteEntry, String, Int) -> Unit,
) {
    val palette = LocalPalette.current
    val settings by vm.settings.collectAsState()
    val etaCache by vm.etaCache.collectAsState()
    val history by vm.searchHistory.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var categoryName by rememberSaveable { mutableStateOf(SearchCategory.ALL.name) }
    var padOpen by rememberSaveable { mutableStateOf(false) }
    val category = SearchCategory.entries.firstOrNull { it.name == categoryName }
        ?: SearchCategory.ALL

    val results = remember(db, query, category, settings.isRouteFilter) {
        val q = query.trim()
        val qLower = q.lowercase()
        db.routes.filter { route ->
            if (!route.inCategory(category)) return@filter false
            if (settings.isRouteFilter && !db.runsToday(route)) return@filter false
            if (route.serviceType != "1" && route.route != q) return@filter false
            q.isEmpty() ||
                route.route.startsWith(q, ignoreCase = true) ||
                route.destZh.contains(q) || route.origZh.contains(q) ||
                route.destZhHans.contains(q) || route.origZhHans.contains(q) ||
                route.destEnLower.contains(qLower) ||
                route.origEnLower.contains(qLower)
        }.sortedWith(
            compareBy({ routeSortKey(it.route) }, { it.serviceType }),
        ).take(80)
    }

    LaunchedEffect(results) {
        results.take(20).forEach { vm.requestEta(it, it.primaryCo, 0) }
    }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SearchField(
                    value = query,
                    onValueChange = { query = it },
                    hint = stringResource(R.string.search_hint),
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (padOpen) palette.accent else palette.card)
                        .clickable { padOpen = !padOpen }
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                ) {
                    Text(
                        "123",
                        color = if (padOpen) Color.White else palette.accent,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            if (padOpen) {
                Spacer(Modifier.height(10.dp))
                RouteInputPad(
                    order = settings.numPadOrder.keys,
                    onKey = { key ->
                        query = when (key) {
                            'c' -> ""
                            'b' -> query.dropLast(1)
                            else -> query + key
                        }
                    },
                )
            }
            Spacer(Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(
                    listOf(
                        SearchCategory.ALL to R.string.cat_all,
                        SearchCategory.BUS to R.string.cat_bus,
                        SearchCategory.MTR to R.string.cat_mtr,
                        SearchCategory.MINIBUS to R.string.cat_minibus,
                        SearchCategory.FERRY to R.string.cat_ferry,
                    ),
                ) { (value, labelRes) ->
                    FilterChip(
                        label = stringResource(labelRes),
                        selected = category == value,
                        onClick = { categoryName = value.name },
                    )
                }
            }
            if (settings.isRecentSearchShown && query.isEmpty() && history.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.recent_search),
                        color = palette.ink,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        stringResource(R.string.clear),
                        color = palette.accent,
                        fontSize = 12.sp,
                        modifier = Modifier.clickable { vm.clearSearchHistory() },
                    )
                }
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(history) { item ->
                        FilterChip(label = item, selected = false) { query = item }
                    }
                }
            }
        }
        if (results.isEmpty()) {
            EmptyState(stringResource(R.string.no_results))
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp, end = 16.dp, top = 6.dp,
                    bottom = glassNavBottomContentPadding(),
                ),
            ) {
                itemsIndexed(results, key = { _, it -> it.key }) { index, route ->
                    StaggerItem(index, group = "search-results") {
                    RouteCard(
                        route = route,
                        lang = lang,
                        etaState = etaCache[vm.etaKey(route, route.primaryCo, 0)],
                        stopName = route.origName(lang),
                        onClick = {
                            vm.addSearchHistory(query.ifBlank { route.route })
                            vm.recordRouteSearch(route.route)
                            onOpenRoute(route, route.primaryCo, 0)
                        },
                        etaFormat = settings.etaFormat,
                        annotateScheduled = settings.annotateScheduled,
                        platformMode = settings.platformMode,
                    )
                    }
                }
            }
        }
    }
}

/** Route-number input pad (web RouteInputPad), order from settings. */
@Composable
fun RouteInputPad(order: String, onKey: (Char) -> Unit) {
    val palette = LocalPalette.current
    val letters = listOf('A', 'B', 'C', 'E', 'H', 'K', 'M', 'N', 'P', 'R', 'S', 'X')
    Column {
        order.chunked(3).forEach { rowKeys ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                rowKeys.forEach { key ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.card)
                            .clickable { onKey(key) }
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            when (key) {
                                'c' -> "C"
                                'b' -> "⌫"
                                else -> key.toString()
                            },
                            color = palette.ink,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(letters) { letter ->
                FilterChip(label = letter.toString(), selected = false) {
                    onKey(letter)
                }
            }
        }
    }
}

@Composable
fun StopsScreen(
    db: Repository.Database,
    lang: DataLanguage,
    location: Location?,
    hasLocationPermission: Boolean,
    onRequestLocation: () -> Unit,
    onOpenStop: (MergedStop) -> Unit,
) {
    val palette = LocalPalette.current
    var query by rememberSaveable { mutableStateOf("") }

    val nearby = remember(db, location) {
        location?.let { db.mergedStops.nearestTo(it, 30) } ?: emptyList()
    }
    val searchResults = remember(db, query) {
        val q = query.trim()
        if (q.isEmpty()) {
            emptyList()
        } else {
            val qLower = q.lowercase()
            db.mergedStops.filter { stop ->
                stop.nameZh.contains(q) || stop.nameZhHans.contains(q) ||
                    stop.nameEnLower.contains(qLower)
            }.take(50)
        }
    }
    val mapPoints = remember(nearby, searchResults, query) {
        val source = if (query.isBlank()) nearby.map { it.first } else searchResults
        source.take(30).mapIndexed { index, stop ->
            MapPoint(stop.lat, stop.lng, highlighted = index == 0)
        }
    }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            HkMap(
                points = mapPoints,
                centerLat = location?.latitude,
                centerLng = location?.longitude,
                zoom = 15.0,
            )
            Spacer(Modifier.height(12.dp))
            SearchField(
                value = query,
                onValueChange = { query = it },
                hint = stringResource(R.string.search_stop_hint),
            )
            Spacer(Modifier.height(6.dp))
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp, top = 6.dp,
                bottom = glassNavBottomContentPadding(),
            ),
        ) {
            if (query.isNotBlank()) {
                if (searchResults.isEmpty()) {
                    item { EmptyState(stringResource(R.string.no_results)) }
                }
                items(searchResults, key = { it.id }) { stop ->
                    StopRow(
                        stop = stop,
                        lang = lang,
                        routeCount = routesAtStop(db, stop).size,
                        distanceMeters = location?.let {
                            distanceMeters(it.latitude, it.longitude, stop.lat, stop.lng)
                        },
                        onClick = { onOpenStop(stop) },
                    )
                }
            } else {
                item {
                    SectionTitle(stringResource(R.string.nearby_stops))
                    when {
                        !hasLocationPermission -> AppCard(
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column {
                                Text(
                                    stringResource(R.string.location_needed_title),
                                    color = palette.ink,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Box(
                                    modifier = Modifier
                                        .padding(top = 12.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(palette.accent)
                                        .clickable { onRequestLocation() }
                                        .padding(horizontal = 16.dp, vertical = 9.dp),
                                ) {
                                    Text(
                                        stringResource(R.string.allow_location),
                                        color = Color.White,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                        location == null -> EmptyState(
                            stringResource(R.string.location_unavailable),
                        )
                    }
                }
                items(nearby, key = { it.first.id }) { (stop, meters) ->
                    StopRow(
                        stop = stop,
                        lang = lang,
                        routeCount = routesAtStop(db, stop).size,
                        distanceMeters = meters,
                        onClick = { onOpenStop(stop) },
                    )
                }
            }
        }
    }
}

@Composable
fun StopRow(
    stop: MergedStop,
    lang: DataLanguage,
    routeCount: Int,
    distanceMeters: Float?,
    onClick: () -> Unit,
    etaText: String? = null,
) {
    val palette = LocalPalette.current
    AppCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                AppIcons.Pin,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stop.displayName(lang),
                    color = palette.ink,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    stringResource(R.string.routes_count, routeCount),
                    color = palette.sub,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 1.dp),
                )
            }
            if (etaText != null) {
                Text(
                    etaText,
                    color = palette.accent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            } else if (distanceMeters != null) {
                Text(
                    distanceText(distanceMeters),
                    color = palette.sub,
                    fontSize = 12.sp,
                )
            }
        }
    }
}

@Composable
fun StopDetailScreen(
    vm: MainViewModel,
    db: Repository.Database,
    lang: DataLanguage,
    stop: MergedStop,
    onBack: () -> Unit,
    onOpenRoute: (RouteEntry, String, Int) -> Unit,
) {
    val palette = LocalPalette.current
    val settings by vm.settings.collectAsState()
    val etaCache by vm.etaCache.collectAsState()
    val routes = remember(db, stop, settings.busSortOrder, settings.isRouteFilter) {
        routesAtStop(db, stop, settings.busSortOrder)
            .filter { !settings.isRouteFilter || db.runsToday(it.route) }
    }

    LaunchedEffect(routes) {
        routes.take(30).forEach { vm.requestEta(it.route, it.co, it.seq) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp, end = 16.dp, top = 6.dp,
            bottom = glassNavBottomContentPadding(),
        ),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BackButton(onBack)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        stop.displayName(lang),
                        color = palette.ink,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        stringResource(R.string.routes_count, routes.size),
                        color = palette.sub,
                        fontSize = 12.sp,
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(palette.card)
                        .clickable {
                            vm.refreshEtas(
                                routes.take(30).map { Triple(it.route, it.co, it.seq) },
                            )
                        }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            AppIcons.Refresh,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            stringResource(R.string.refresh),
                            color = palette.accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            HkMap(
                points = listOf(MapPoint(stop.lat, stop.lng, highlighted = true)),
                centerLat = stop.lat,
                centerLng = stop.lng,
                zoom = 16.0,
            )
            Spacer(Modifier.height(6.dp))
        }
        items(routes, key = { "${it.route.key}-${it.co}-${it.seq}" }) { item ->
            RouteCard(
                route = item.route,
                lang = lang,
                etaState = etaCache[vm.etaKey(item.route, item.co, item.seq)],
                stopName = stop.displayName(lang),
                onClick = { onOpenRoute(item.route, item.co, item.seq) },
                etaFormat = settings.etaFormat,
                annotateScheduled = settings.annotateScheduled,
                platformMode = settings.platformMode,
                seq = item.seq,
            )
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
fun BackButton(onBack: () -> Unit) {
    val palette = LocalPalette.current
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(palette.card)
            .clickable { onBack() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            AppIcons.Back,
            contentDescription = stringResource(R.string.back),
            tint = palette.ink,
            modifier = Modifier.size(20.dp),
        )
    }
}

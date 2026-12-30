package com.ldlywt.hkbuseta.ui

import android.location.Location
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ldlywt.hkbuseta.MainViewModel
import com.ldlywt.hkbuseta.R
import com.ldlywt.hkbuseta.data.BusSortOrder
import com.ldlywt.hkbuseta.data.DataLanguage
import com.ldlywt.hkbuseta.data.MergedStop
import com.ldlywt.hkbuseta.data.Repository
import com.ldlywt.hkbuseta.data.RouteCollection
import com.ldlywt.hkbuseta.data.RouteEntry
import com.ldlywt.hkbuseta.data.destName
import com.ldlywt.hkbuseta.data.displayName
import com.ldlywt.hkbuseta.data.origName
import com.ldlywt.hkbuseta.distanceMeters
import com.ldlywt.hkbuseta.nearestTo
import java.time.LocalDateTime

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

/** Whether a collection's schedule matches right now (smart collections). */
fun collectionActiveNow(collection: RouteCollection): Boolean {
    if (collection.schedules.isEmpty()) return true
    val now = LocalDateTime.now(Repository.HK_ZONE)
    val day = now.dayOfWeek.value % 7 // 0 = Sunday
    val minutes = now.hour * 60 + now.minute
    return collection.schedules.any { s ->
        s.day == day &&
            minutes >= s.startHour * 60 + s.startMinute &&
            minutes <= s.endHour * 60 + s.endMinute
    }
}

@Composable
fun HomeScreen(
    vm: MainViewModel,
    db: Repository.Database,
    lang: DataLanguage,
    location: Location?,
    hasLocationPermission: Boolean,
    onRequestLocation: () -> Unit,
    onOpenRoute: (RouteEntry, String, Int) -> Unit,
    onOpenStop: (MergedStop) -> Unit,
    onOpenNotices: () -> Unit = {},
    onOpenCollections: () -> Unit = {},
) {
    val palette = LocalPalette.current
    val settings by vm.settings.collectAsState()
    val favorites by vm.favorites.collectAsState()
    val savedEtas by vm.savedEtas.collectAsState()
    val savedStops by vm.savedStops.collectAsState()
    val collections by vm.collections.collectAsState()
    val weather by vm.weather.collectAsState()
    val appNotices by vm.appNotices.collectAsState()
    val etaCache by vm.etaCache.collectAsState()

    val nearest = remember(db, location, settings.searchRange) {
        location?.let {
            db.mergedStops.nearestTo(it, 30)
                .filter { (_, meters) -> meters <= maxOf(settings.searchRange, 500) }
                .firstOrNull()
                ?: db.mergedStops.nearestTo(it, 1).firstOrNull()
        }
    }
    val nearestRoutes = remember(db, nearest, settings.busSortOrder, settings.isRouteFilter) {
        nearest?.let {
            routesAtStop(db, it.first, settings.busSortOrder)
                .filter { r -> !settings.isRouteFilter || db.runsToday(r.route) }
                .take(8)
        } ?: emptyList()
    }
    val favoriteRoutes = remember(db, favorites) {
        favorites.mapNotNull { db.routeByKey[it] }
            .sortedBy { routeSortKey(it.route) }
    }
    val savedEtaRoutes = remember(db, savedEtas) {
        savedEtas.mapNotNull { resolveEtaKey(db, it) }
    }
    val savedStopList = remember(db, savedStops) {
        savedStops.mapNotNull { id -> db.mergedStops.firstOrNull { it.id == id } }
    }
    // Smart collections: active-schedule collections first, then the rest.
    val orderedCollections = remember(collections) {
        collections.sortedByDescending { collectionActiveNow(it) }
    }

    LaunchedEffect(nearestRoutes, favoriteRoutes, savedEtaRoutes, orderedCollections) {
        nearestRoutes.forEach { vm.requestEta(it.route, it.co, it.seq) }
        favoriteRoutes.forEach { vm.requestEta(it, it.primaryCo, 0) }
        savedEtaRoutes.forEach { (route, co, seq) -> vm.requestEta(route, co, seq) }
        orderedCollections.forEach { collection ->
            collection.list.forEach { key ->
                resolveEtaKey(db, key)?.let { (route, co, seq) ->
                    vm.requestEta(route, co, seq)
                }
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
    ) {
        if (weather.isNotEmpty()) {
            item {
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        Text(
                            "⚠ ${stringResource(R.string.weather_warnings)}",
                            color = palette.accent,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        weather.forEach { warning ->
                            Text(
                                warning.name,
                                color = palette.ink,
                                fontSize = 14.sp,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
        if (appNotices.isNotEmpty()) {
            item {
                AppCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onOpenNotices,
                ) {
                    Column {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                stringResource(R.string.app_notices),
                                color = palette.ink,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                stringResource(R.string.view_all),
                                color = palette.accent,
                                fontSize = 12.sp,
                            )
                        }
                        Text(
                            appNotices.first().title,
                            color = palette.sub,
                            fontSize = 13.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
        }
        item {
            when {
                nearest != null -> {
                    val (stop, meters) = nearest
                    AppCard(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onOpenStop(stop) },
                    ) {
                        Column {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "◎ ${stringResource(R.string.nearby_stop)} · " +
                                        distanceText(meters),
                                    color = palette.sub,
                                    fontSize = 12.sp,
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(palette.bg)
                                        .clickable {
                                            vm.refreshEtas(
                                                nearestRoutes.map {
                                                    Triple(it.route, it.co, it.seq)
                                                },
                                            )
                                        }
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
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
                                        )
                                    }
                                }
                            }
                            Text(
                                stop.displayName(lang),
                                color = palette.ink,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 5.dp),
                            )
                            Text(
                                stringResource(
                                    R.string.routes_count,
                                    routesAtStop(db, stop).size,
                                ),
                                color = palette.sub,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(top = 3.dp),
                            )
                        }
                    }
                }
                !hasLocationPermission -> {
                    AppCard(modifier = Modifier.fillMaxWidth()) {
                        Column {
                            Text(
                                stringResource(R.string.location_needed_title),
                                color = palette.ink,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                            )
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
                else -> {
                    AppCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            stringResource(R.string.location_unavailable),
                            color = palette.sub,
                            fontSize = 13.sp,
                        )
                    }
                }
            }
        }
        items(nearestRoutes, key = { "near-${it.route.key}-${it.co}-${it.seq}" }) { item ->
            Spacer(Modifier.height(10.dp))
            RouteCard(
                route = item.route,
                lang = lang,
                etaState = etaCache[vm.etaKey(item.route, item.co, item.seq)],
                stopName = nearest?.first?.displayName(lang),
                onClick = { onOpenRoute(item.route, item.co, item.seq) },
                etaFormat = settings.etaFormat,
                annotateScheduled = settings.annotateScheduled,
                platformMode = settings.platformMode,
            )
        }
        if (savedEtaRoutes.isNotEmpty()) {
            item {
                SectionTitle(
                    stringResource(R.string.saved_etas),
                    savedEtaRoutes.size.toString(),
                )
            }
            items(savedEtaRoutes, key = { "saved-${it.first.key}-${it.second}-${it.third}" }) {
                (route, co, seq) ->
                RouteCard(
                    route = route,
                    lang = lang,
                    etaState = etaCache[vm.etaKey(route, co, seq)],
                    stopName = stopNameAt(db, route, co, seq, lang),
                    onClick = { onOpenRoute(route, co, seq) },
                    etaFormat = settings.etaFormat,
                    annotateScheduled = settings.annotateScheduled,
                    platformMode = settings.platformMode,
                )
            }
        }
        orderedCollections.forEach { collection ->
            val resolved = collection.list.mapNotNull { resolveEtaKey(db, it) }
            if (resolved.isNotEmpty()) {
                item(key = "collection-title-${collection.name}") {
                    SectionTitle(
                        if (collectionActiveNow(collection)) {
                            "● ${collection.name}"
                        } else {
                            collection.name
                        },
                        resolved.size.toString(),
                    )
                }
                items(
                    resolved,
                    key = { "col-${collection.name}-${it.first.key}-${it.second}-${it.third}" },
                ) { (route, co, seq) ->
                    RouteCard(
                        route = route,
                        lang = lang,
                        etaState = etaCache[vm.etaKey(route, co, seq)],
                        stopName = stopNameAt(db, route, co, seq, lang),
                        onClick = { onOpenRoute(route, co, seq) },
                        etaFormat = settings.etaFormat,
                        annotateScheduled = settings.annotateScheduled,
                        platformMode = settings.platformMode,
                    )
                }
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SectionTitle(
                    stringResource(R.string.collections),
                    collections.size.toString(),
                )
            }
            AppCard(
                modifier = Modifier.fillMaxWidth(),
                onClick = onOpenCollections,
            ) {
                Text(
                    stringResource(R.string.manage_collections),
                    color = palette.accent,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        if (savedStopList.isNotEmpty()) {
            item {
                SectionTitle(
                    stringResource(R.string.saved_stops),
                    savedStopList.size.toString(),
                )
            }
            items(savedStopList, key = { "stop-${it.id}" }) { stop ->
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
        }
        item {
            SectionTitle(
                stringResource(R.string.favorites),
                favoriteRoutes.size.toString(),
            )
            if (favoriteRoutes.isEmpty()) {
                EmptyState(stringResource(R.string.favorites_empty))
            }
        }
        items(favoriteRoutes, key = { "fav-${it.key}" }) { route ->
            RouteCard(
                route = route,
                lang = lang,
                etaState = etaCache[vm.etaKey(route, route.primaryCo, 0)],
                stopName = route.origName(lang),
                onClick = { onOpenRoute(route, route.primaryCo, 0) },
                etaFormat = settings.etaFormat,
                annotateScheduled = settings.annotateScheduled,
                platformMode = settings.platformMode,
            )
        }
        item { Spacer(Modifier.height(16.dp)) }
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
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            ) {
                items(results, key = { it.key }) { route ->
                    RouteCard(
                        route = route,
                        lang = lang,
                        etaState = etaCache[vm.etaKey(route, route.primaryCo, 0)],
                        stopName = route.origName(lang),
                        onClick = {
                            vm.addSearchHistory(query.ifBlank { route.route })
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
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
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
) {
    val palette = LocalPalette.current
    AppCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp),
        onClick = onClick,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                AppIcons.Pin,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(20.dp),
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
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            if (distanceMeters != null) {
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
    val savedStops by vm.savedStops.collectAsState()
    val routes = remember(db, stop, settings.busSortOrder, settings.isRouteFilter) {
        routesAtStop(db, stop, settings.busSortOrder)
            .filter { !settings.isRouteFilter || db.runsToday(it.route) }
    }

    LaunchedEffect(routes) {
        routes.take(30).forEach { vm.requestEta(it.route, it.co, it.seq) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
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
                        .background(
                            if (stop.id in savedStops) palette.accent else palette.card,
                        )
                        .clickable { vm.toggleSavedStop(stop.id) }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                ) {
                    Text(
                        stringResource(
                            if (stop.id in savedStops) {
                                R.string.saved_route
                            } else {
                                R.string.save_stop
                            },
                        ),
                        color = if (stop.id in savedStops) Color.White else palette.accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Spacer(Modifier.width(8.dp))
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

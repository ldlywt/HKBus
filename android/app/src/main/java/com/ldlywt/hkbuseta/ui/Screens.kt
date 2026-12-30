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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ldlywt.hkbuseta.MainViewModel
import com.ldlywt.hkbuseta.R
import com.ldlywt.hkbuseta.data.DataLanguage
import com.ldlywt.hkbuseta.data.MergedStop
import com.ldlywt.hkbuseta.data.Repository
import com.ldlywt.hkbuseta.data.RouteEntry
import com.ldlywt.hkbuseta.data.destName
import com.ldlywt.hkbuseta.data.displayName
import com.ldlywt.hkbuseta.data.origName
import com.ldlywt.hkbuseta.nearestTo

/** Natural sort for route numbers: 2 < 5C < 10 < A21 < N271. */
fun routeSortKey(route: String): String {
    val digits = route.takeWhile { it.isDigit() }
    val prefix = route.takeWhile { !it.isDigit() }
    return prefix.padEnd(2, ' ') + digits.padStart(4, '0') + route
}

data class RouteAtStop(val route: RouteEntry, val co: String, val seq: Int)

/** Distinct routes serving a merged stop, sorted by route number. */
fun routesAtStop(db: Repository.Database, stop: MergedStop): List<RouteAtStop> {
    val byKey = LinkedHashMap<String, RouteAtStop>()
    for ((co, stopId) in stop.companyStops) {
        for ((route, seq) in db.routesByCompanyStop[co to stopId].orEmpty()) {
            byKey.putIfAbsent(route.key, RouteAtStop(route, co, seq))
        }
    }
    return byKey.values.sortedBy { routeSortKey(it.route.route) }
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
) {
    val palette = LocalPalette.current
    val favorites by vm.favorites.collectAsState()
    val etaCache by vm.etaCache.collectAsState()

    val nearest = remember(db, location) {
        location?.let { db.mergedStops.nearestTo(it, 1).firstOrNull() }
    }
    val nearestRoutes = remember(db, nearest) {
        nearest?.let { routesAtStop(db, it.first).take(8) } ?: emptyList()
    }
    val favoriteRoutes = remember(db, favorites) {
        favorites.mapNotNull { db.routeByKey[it] }
            .sortedBy { routeSortKey(it.route) }
    }

    LaunchedEffect(nearestRoutes, favoriteRoutes) {
        nearestRoutes.forEach { vm.requestEta(it.route, it.co, it.seq) }
        favoriteRoutes.forEach { vm.requestEta(it, it.primaryCo, 0) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
    ) {
        item {
            when {
                nearest != null -> {
                    val (stop, meters) = nearest
                    AppCard(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onOpenStop(stop) },
                    ) {
                        Column {
                            Text(
                                "◎ ${stringResource(R.string.nearby_stop)} · " +
                                    distanceText(meters),
                                color = palette.sub,
                                fontSize = 12.sp,
                            )
                            Text(
                                stop.displayName(lang),
                                color = palette.ink,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 6.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    stringResource(
                                        R.string.routes_count,
                                        routesAtStop(db, stop).size,
                                    ),
                                    color = palette.accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(palette.accentSoft)
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                                Row(
                                    modifier = Modifier.clickable {
                                        vm.refreshEtas(
                                            nearestRoutes.map {
                                                Triple(it.route, it.co, it.seq)
                                            },
                                        )
                                    },
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        AppIcons.Refresh,
                                        contentDescription = null,
                                        tint = palette.accent,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        stringResource(R.string.refresh),
                                        color = palette.accent,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }
                    if (nearestRoutes.isNotEmpty()) {
                        SectionTitle(stringResource(R.string.nearby_stop))
                    }
                }
                !hasLocationPermission -> {
                    AppCard(modifier = Modifier.fillMaxWidth()) {
                        Column {
                            Text(
                                stringResource(R.string.location_needed_title),
                                color = palette.ink,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                stringResource(R.string.location_needed_body),
                                color = palette.sub,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                            Box(
                                modifier = Modifier
                                    .padding(top = 14.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(palette.accent)
                                    .clickable { onRequestLocation() }
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                            ) {
                                Text(
                                    stringResource(R.string.allow_location),
                                    color = androidx.compose.ui.graphics.Color.White,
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
        items(nearestRoutes, key = { "near-${it.route.key}" }) { item ->
            RouteCard(
                route = item.route,
                lang = lang,
                etaState = etaCache[vm.etaKey(item.route, item.co, item.seq)],
                stopName = nearest?.first?.displayName(lang),
                onClick = { onOpenRoute(item.route, item.co, item.seq) },
            )
        }
        item {
            SectionTitle(
                stringResource(R.string.favorites),
                trailing = favoriteRoutes.size.toString(),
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
            )
        }
        item { Spacer(Modifier.height(18.dp)) }
    }
}

@Composable
fun distanceText(meters: Float): String =
    if (meters < 1000f) {
        stringResource(R.string.distance_m, meters.toInt())
    } else {
        stringResource(R.string.distance_km, meters / 1000f)
    }

enum class SearchCategory { ALL, BUS, MTR, MINIBUS }

fun RouteEntry.inCategory(category: SearchCategory): Boolean = when (category) {
    SearchCategory.ALL -> true
    SearchCategory.BUS -> co.any { it in setOf("kmb", "ctb", "nlb", "lrtfeeder") }
    SearchCategory.MTR -> co.any { it in setOf("mtr", "lightRail") }
    SearchCategory.MINIBUS -> co.any { it == "gmb" }
}

@Composable
fun SearchScreen(
    vm: MainViewModel,
    db: Repository.Database,
    lang: DataLanguage,
    onOpenRoute: (RouteEntry, String, Int) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var categoryName by rememberSaveable { mutableStateOf(SearchCategory.ALL.name) }
    val category = SearchCategory.entries.firstOrNull { it.name == categoryName }
        ?: SearchCategory.ALL
    val etaCache by vm.etaCache.collectAsState()

    val results = remember(db, query, category) {
        val q = query.trim()
        val qLower = q.lowercase()
        db.routes.asSequence()
            .filter { it.inCategory(category) }
            .filter { route ->
                q.isEmpty() ||
                    route.route.equals(q, ignoreCase = true) ||
                    route.route.startsWith(q, ignoreCase = true) ||
                    route.destZh.contains(q) ||
                    route.origZh.contains(q) ||
                    route.destZhHans.contains(q) ||
                    route.origZhHans.contains(q) ||
                    route.destEnLower.contains(qLower) ||
                    route.origEnLower.contains(qLower)
            }
            // Prefer the main service type unless the user typed the exact route.
            .filter { it.serviceType == "1" || it.route.equals(q, ignoreCase = true) }
            .sortedWith(compareBy({ routeSortKey(it.route) }, { it.serviceType }))
            .take(80)
            .toList()
    }

    // ETA at the origin stop for the first results only, to avoid flooding
    // the operators with requests while typing.
    LaunchedEffect(results) {
        results.take(20).forEach { vm.requestEta(it, it.primaryCo, 0) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
    ) {
        item {
            SearchField(
                value = query,
                onValueChange = { query = it },
                hint = stringResource(R.string.search_hint),
            )
            Spacer(Modifier.height(12.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        stringResource(R.string.cat_all),
                        category == SearchCategory.ALL,
                    ) { categoryName = SearchCategory.ALL.name }
                }
                item {
                    FilterChip(
                        stringResource(R.string.cat_bus),
                        category == SearchCategory.BUS,
                    ) { categoryName = SearchCategory.BUS.name }
                }
                item {
                    FilterChip(
                        stringResource(R.string.cat_mtr),
                        category == SearchCategory.MTR,
                    ) { categoryName = SearchCategory.MTR.name }
                }
                item {
                    FilterChip(
                        stringResource(R.string.cat_minibus),
                        category == SearchCategory.MINIBUS,
                    ) { categoryName = SearchCategory.MINIBUS.name }
                }
            }
            Spacer(Modifier.height(14.dp))
            if (results.isEmpty()) EmptyState(stringResource(R.string.no_results))
        }
        items(results, key = { it.key }) { route ->
            RouteCard(
                route = route,
                lang = lang,
                etaState = etaCache[vm.etaKey(route, route.primaryCo, 0)],
                stopName = route.origName(lang),
                onClick = { onOpenRoute(route, route.primaryCo, 0) },
            )
        }
        item { Spacer(Modifier.height(18.dp)) }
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
    val searched = remember(db, query) {
        val q = query.trim()
        if (q.isEmpty()) {
            emptyList()
        } else {
            val qLower = q.lowercase()
            db.mergedStops.filter { stop ->
                stop.nameZh.contains(q) ||
                    stop.nameZhHans.contains(q) ||
                    stop.nameEnLower.contains(qLower)
            }.take(50)
        }
    }
    val showingSearch = query.isNotBlank()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
    ) {
        item {
            // Map is intentionally not integrated in v1; say so, no fake map.
            AppCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        AppIcons.Pin,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        stringResource(R.string.map_not_yet),
                        color = palette.sub,
                        fontSize = 13.sp,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            SearchField(
                value = query,
                onValueChange = { query = it },
                hint = stringResource(R.string.search_stop_hint),
            )
            if (!showingSearch) {
                SectionTitle(stringResource(R.string.nearby_stops))
                if (nearby.isEmpty()) {
                    if (!hasLocationPermission) {
                        AppCard(modifier = Modifier.fillMaxWidth()) {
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
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                ) {
                                    Text(
                                        stringResource(R.string.allow_location),
                                        color = androidx.compose.ui.graphics.Color.White,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    } else {
                        EmptyState(stringResource(R.string.location_unavailable))
                    }
                }
            } else if (searched.isEmpty()) {
                EmptyState(stringResource(R.string.no_results))
            }
            Spacer(Modifier.height(4.dp))
        }
        if (showingSearch) {
            items(searched, key = { it.id }) { stop ->
                StopRow(db, stop, lang, null) { onOpenStop(stop) }
            }
        } else {
            items(nearby, key = { it.first.id }) { (stop, meters) ->
                StopRow(db, stop, lang, meters) { onOpenStop(stop) }
            }
        }
        item { Spacer(Modifier.height(18.dp)) }
    }
}

@Composable
fun StopRow(
    db: Repository.Database,
    stop: MergedStop,
    lang: DataLanguage,
    meters: Float?,
    onClick: () -> Unit,
) {
    val palette = LocalPalette.current
    val routeCount = remember(db, stop) { routesAtStop(db, stop).size }
    AppCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp),
        onClick = onClick,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.accentSoft),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    AppIcons.Pin,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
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
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
            if (meters != null) {
                Text(
                    distanceText(meters),
                    color = palette.accent,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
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
    val etaCache by vm.etaCache.collectAsState()
    val routes = remember(db, stop) { routesAtStop(db, stop) }

    LaunchedEffect(routes) {
        routes.take(30).forEach { vm.requestEta(it.route, it.co, it.seq) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
    ) {
        item {
            BackButton(onBack)
            AppCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    Text(
                        stop.displayName(lang),
                        color = palette.ink,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(R.string.routes_count, routes.size),
                            color = palette.sub,
                            fontSize = 13.sp,
                        )
                        Row(
                            modifier = Modifier.clickable {
                                vm.refreshEtas(
                                    routes.take(30).map { Triple(it.route, it.co, it.seq) },
                                )
                            },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                AppIcons.Refresh,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                stringResource(R.string.refresh),
                                color = palette.accent,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        items(routes, key = { it.route.key }) { item ->
            RouteCard(
                route = item.route,
                lang = lang,
                etaState = etaCache[vm.etaKey(item.route, item.co, item.seq)],
                stopName = stop.displayName(lang),
                onClick = { onOpenRoute(item.route, item.co, item.seq) },
            )
        }
        item { Spacer(Modifier.height(18.dp)) }
    }
}

@Composable
fun BackButton(onBack: () -> Unit) {
    val palette = LocalPalette.current
    Box(
        modifier = Modifier
            .padding(bottom = 12.dp)
            .size(36.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(palette.card)
            .clickable { onBack() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            AppIcons.Back,
            contentDescription = null,
            tint = palette.ink,
            modifier = Modifier.size(18.dp),
        )
    }
}

package com.ldlywt.hkbuseta.ui

import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ldlywt.hkbuseta.MainViewModel
import com.ldlywt.hkbuseta.R
import com.ldlywt.hkbuseta.data.DataLanguage
import com.ldlywt.hkbuseta.data.EtaState
import com.ldlywt.hkbuseta.data.MergedStop
import com.ldlywt.hkbuseta.data.Repository
import com.ldlywt.hkbuseta.data.RouteEntry
import com.ldlywt.hkbuseta.data.origName
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Favorites tab (second bottom-nav button in the confirmed design).
 * Two blocks: saved stops and saved lines (favorite routes + saved
 * ETAs), each with its own empty state.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavoritesScreen(
    vm: MainViewModel,
    db: Repository.Database,
    lang: DataLanguage,
    onOpenRoute: (RouteEntry, String, Int) -> Unit,
    onOpenStop: (MergedStop) -> Unit,
    onGoStops: () -> Unit,
    onGoSearch: () -> Unit,
) {
    val palette = LocalPalette.current
    val settings by vm.settings.collectAsState()
    val favorites by vm.favorites.collectAsState()
    val savedEtas by vm.savedEtas.collectAsState()
    val savedStops by vm.savedStops.collectAsState()
    val etaCache by vm.etaCache.collectAsState()

    val savedStopList = remember(db, savedStops) {
        savedStops.mapNotNull { id -> db.mergedStops.firstOrNull { it.id == id } }
    }
    // Routes serving each saved stop (for route count + nearest ETA).
    val stopRoutes = remember(db, savedStopList, settings.busSortOrder) {
        savedStopList.associate { stop ->
            stop.id to routesAtStop(db, stop, settings.busSortOrder)
        }
    }
    // Saved lines: saved ETAs first, then favorite routes at their
    // origin stop, de-duplicated by eta key.
    val savedLines = remember(db, savedEtas, favorites) {
        val seen = HashSet<String>()
        buildList {
            savedEtas.mapNotNull { resolveEtaKey(db, it) }.forEach { triple ->
                if (seen.add(vm.etaKey(triple.first, triple.second, triple.third))) {
                    add(triple)
                }
            }
            favorites.mapNotNull { db.routeByKey[it] }
                .sortedBy { routeSortKey(it.route) }
                .forEach { route ->
                    val triple = Triple(route, route.primaryCo, 0)
                    if (seen.add(vm.etaKey(triple.first, triple.second, triple.third))) {
                        add(triple)
                    }
                }
        }
    }

    LaunchedEffect(savedLines, stopRoutes) {
        savedLines.forEach { (route, co, seq) -> vm.requestEta(route, co, seq) }
        // Nearest-ETA preview per saved stop: ask for its first routes.
        stopRoutes.values.forEach { routes ->
            routes.take(6).forEach { vm.requestEta(it.route, it.co, it.seq) }
        }
    }

    var refreshing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val removedText = stringResource(R.string.fav_removed)
    // Keys currently fading out before the unfavorite is applied.
    var removing by remember { mutableStateOf<Set<String>>(emptySet()) }
    fun unfavorite(key: String, apply: () -> Unit) {
        if (key in removing) return
        removing = removing + key
        scope.launch {
            delay(260)
            apply()
            removing = removing - key
            Toast.makeText(context, removedText, Toast.LENGTH_SHORT).show()
        }
    }

    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = {
            refreshing = true
            vm.refreshEtas(savedLines)
            stopRoutes.values.forEach { routes ->
                vm.refreshEtas(
                    routes.take(6).map { Triple(it.route, it.co, it.seq) },
                )
            }
            scope.launch {
                delay(700)
                refreshing = false
            }
        },
        modifier = Modifier.fillMaxSize(),
    ) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
    ) {
        item {
            SectionTitle(
                stringResource(R.string.tab_favorites),
                (savedStopList.size + savedLines.size).toString(),
            )
        }
        // ---- Block 1: saved stops ----
        item {
            SectionTitle(
                stringResource(R.string.saved_stops),
                savedStopList.size.toString(),
            )
            if (savedStopList.isEmpty()) {
                EmptyStateCard(
                    icon = AppIcons.Pin,
                    text = stringResource(R.string.fav_stops_empty),
                    actionLabel = stringResource(R.string.fav_add_stop),
                    onAction = onGoStops,
                )
            }
        }
        itemsIndexed(savedStopList, key = { _, it -> "fav-stop-${it.id}" }) { index, stop ->
            val routes = stopRoutes[stop.id].orEmpty()
            val nearestMillis = routes.take(6)
                .mapNotNull { item ->
                    (etaCache[vm.etaKey(item.route, item.co, item.seq)]
                        as? EtaState.Loaded)
                        ?.etas?.firstOrNull()?.etaMillis
                }
                .minOrNull()
            val minutes = rememberMinutesUntil(nearestMillis)
            StaggerItem(index, group = "fav-stops") {
            val fade by animateFloatAsState(
                targetValue = if ("stop-${stop.id}" in removing) 0f else 1f,
                animationSpec = tween(240),
                label = "favStopFade",
            )
            Box(Modifier.graphicsLayer { alpha = fade }) {
            StopRow(
                stop = stop,
                lang = lang,
                routeCount = routes.size,
                distanceMeters = null,
                onClick = { onOpenStop(stop) },
                onUnfavorite = {
                    unfavorite("stop-${stop.id}") { vm.removeSavedStop(stop.id) }
                },
                etaText = if (nearestMillis != null) {
                    etaLabelFor(
                        nearestMillis,
                        minutes,
                        settings.etaFormat,
                        settings.annotateScheduled,
                    )
                } else {
                    null
                },
            )
            }
            }
        }
        // ---- Block 2: saved lines ----
        item {
            SectionTitle(
                stringResource(R.string.fav_lines),
                savedLines.size.toString(),
            )
            if (savedLines.isEmpty()) {
                EmptyStateCard(
                    icon = AppIcons.StarOutline,
                    text = stringResource(R.string.fav_lines_empty),
                    actionLabel = stringResource(R.string.fav_add_line),
                    onAction = onGoSearch,
                )
            }
        }
        itemsIndexed(
            savedLines,
            key = { _, it -> "fav-line-${it.first.key}-${it.second}-${it.third}" },
        ) { index, (route, co, seq) ->
            StaggerItem(index, group = "fav-lines") {
            val lineKey = vm.etaKey(route, co, seq)
            val fade by animateFloatAsState(
                targetValue = if ("line-$lineKey" in removing) 0f else 1f,
                animationSpec = tween(240),
                label = "favLineFade",
            )
            Box(Modifier.graphicsLayer { alpha = fade }) {
            RouteCard(
                route = route,
                lang = lang,
                etaState = etaCache[vm.etaKey(route, co, seq)],
                stopName = stopNameAt(db, route, co, seq, lang)
                    ?: route.origName(lang),
                onClick = { onOpenRoute(route, co, seq) },
                etaFormat = settings.etaFormat,
                annotateScheduled = settings.annotateScheduled,
                platformMode = settings.platformMode,
                seq = seq,
                onUnfavorite = {
                    unfavorite("line-$lineKey") {
                        vm.removeSavedLine(route.key, lineKey)
                    }
                },
            )
            }
            }
        }
    }
    }
}

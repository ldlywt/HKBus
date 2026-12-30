package com.ldlywt.hkbuseta.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ldlywt.hkbuseta.MainViewModel
import com.ldlywt.hkbuseta.R
import com.ldlywt.hkbuseta.data.DataLanguage
import com.ldlywt.hkbuseta.data.EtaState
import com.ldlywt.hkbuseta.data.MergedStop
import com.ldlywt.hkbuseta.data.Repository
import com.ldlywt.hkbuseta.data.RouteEntry
import com.ldlywt.hkbuseta.data.StopEntry
import com.ldlywt.hkbuseta.data.destName
import com.ldlywt.hkbuseta.data.displayName
import com.ldlywt.hkbuseta.data.origName
import com.ldlywt.hkbuseta.data.remark
import com.ldlywt.hkbuseta.distanceMeters
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Favorites tab, grouped by boarding stop: one card per stop, one row
 * per saved direction ("at this stop, waiting for that direction").
 *
 * The three legacy data sources merge into the same structure:
 * - savedStops (whole stop): every route direction serving the stop,
 *   collapsed to the first few rows with expand/collapse;
 * - savedEtas (one departure board entry): that single row;
 * - favorites (whole route): the row at its origin stop (primary
 *   company, seq 0), same mapping the old saved-lines list used.
 * Same stop + same route direction de-duplicates to one row carrying
 * all its sources, so removing a row clears every source behind it.
 *
 * Removing one direction of a whole-stop favorite cannot be expressed
 * by deleting a saved item, so it records a hidden row
 * ("stopId|routeKey", Prefs.favHiddenRows); un-starring the whole stop
 * clears its hidden rows. Every removal (row star, swipe, stop star)
 * snapshots all four data sets first and offers snackbar undo.
 */

private data class FavRow(
    val route: RouteEntry,
    val co: String,
    val seq: Int,
    val fromWholeStop: Boolean = false,
    /** Internal eta key when this row is a saved ETA. */
    val savedEtaKey: String? = null,
    /** Route key when this row comes from a whole-route favorite. */
    val routeFavKey: String? = null,
) {
    val etaKey: String get() = "${route.key}|$co|$seq"
    val individual: Boolean get() = savedEtaKey != null || routeFavKey != null
}

private data class FavGroup(
    val key: String,
    val mergedStop: MergedStop?,
    val rawStop: StopEntry?,
    val rows: List<FavRow>,
    val isWholeStop: Boolean,
) {
    fun title(lang: DataLanguage): String =
        mergedStop?.displayName(lang)
            ?: rawStop?.displayName(lang)
            ?: rows.firstOrNull()?.route?.origName(lang)
            ?: ""

    val lat: Double? get() = mergedStop?.lat ?: rawStop?.lat
    val lng: Double? get() = mergedStop?.lng ?: rawStop?.lng
}

private class FavGroupBuilder(
    val key: String,
    var mergedStop: MergedStop?,
    var rawStop: StopEntry?,
) {
    val rows = LinkedHashMap<String, FavRow>()
    var isWholeStop = false

    fun add(row: FavRow, preferBoardingPoint: Boolean) {
        val existing = rows[row.route.key]
        rows[row.route.key] = if (existing == null) {
            row
        } else {
            existing.copy(
                // A saved ETA names the exact boarding point the user
                // picked; it wins over the whole-stop row's co/seq.
                co = if (preferBoardingPoint) row.co else existing.co,
                seq = if (preferBoardingPoint) row.seq else existing.seq,
                fromWholeStop = existing.fromWholeStop || row.fromWholeStop,
                savedEtaKey = existing.savedEtaKey ?: row.savedEtaKey,
                routeFavKey = existing.routeFavKey ?: row.routeFavKey,
            )
        }
    }

    fun build(hiddenRows: Set<String>): FavGroup = FavGroup(
        key = key,
        mergedStop = mergedStop,
        rawStop = rawStop,
        rows = rows.values.filter { row ->
            row.individual || !row.fromWholeStop ||
                "$key|${row.route.key}" !in hiddenRows
        },
        isWholeStop = isWholeStop,
    )
}

private fun buildFavGroups(
    db: Repository.Database,
    savedStops: List<String>,
    savedEtas: List<String>,
    favorites: Set<String>,
    hiddenRows: Set<String>,
    sortOrder: com.ldlywt.hkbuseta.data.BusSortOrder,
    routeFilter: Boolean,
): List<FavGroup> {
    val mergedByCompanyStop = HashMap<Pair<String, String>, MergedStop>()
    for (stop in db.mergedStops) {
        for (companyStop in stop.companyStops) {
            mergedByCompanyStop.putIfAbsent(companyStop, stop)
        }
    }
    val builders = LinkedHashMap<String, FavGroupBuilder>()
    fun builderFor(co: String, stopId: String): FavGroupBuilder {
        val merged = mergedByCompanyStop[co to stopId]
        val key = merged?.id ?: "raw:$co:$stopId"
        return builders.getOrPut(key) {
            FavGroupBuilder(key, merged, db.stopById[stopId])
        }
    }

    // Whole-stop favorites first, in the user's saved order.
    for (stopId in savedStops) {
        val stop = db.mergedStops.firstOrNull { it.id == stopId } ?: continue
        val builder = builders.getOrPut(stop.id) {
            FavGroupBuilder(stop.id, stop, null)
        }
        builder.isWholeStop = true
        routesAtStop(db, stop, sortOrder)
            .filter { !routeFilter || db.runsToday(it.route) }
            .forEach { item ->
                builder.add(
                    FavRow(item.route, item.co, item.seq, fromWholeStop = true),
                    preferBoardingPoint = false,
                )
            }
    }
    // Saved departures.
    for (key in savedEtas) {
        val (route, co, seq) = resolveEtaKey(db, key) ?: continue
        val stopId = route.stops[co]?.getOrNull(seq) ?: continue
        builderFor(co, stopId).add(
            FavRow(route, co, seq, savedEtaKey = key),
            preferBoardingPoint = true,
        )
    }
    // Whole-route favorites board at their origin stop.
    for (route in favorites.mapNotNull { db.routeByKey[it] }
        .sortedBy { routeSortKey(it.route) }) {
        val co = route.primaryCo
        val stopId = route.stops[co]?.firstOrNull() ?: continue
        builderFor(co, stopId).add(
            FavRow(route, co, 0, routeFavKey = route.key),
            preferBoardingPoint = false,
        )
    }
    return builders.values.map { it.build(hiddenRows) }
}

/** Rows shown while a group is collapsed; individual rows always show. */
private fun visibleRows(group: FavGroup, expanded: Boolean): List<FavRow> {
    if (expanded || group.rows.size <= COLLAPSED_ROWS) return group.rows
    val individual = group.rows.filter { it.individual }
    val rest = group.rows.filter { !it.individual }
    return (individual + rest).take(maxOf(COLLAPSED_ROWS, individual.size))
}

private const val COLLAPSED_ROWS = 5

private data class FavSnapshot(
    val favorites: Set<String>,
    val savedEtas: List<String>,
    val savedStops: List<String>,
    val hiddenRows: Set<String>,
)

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
    val hiddenRows by vm.favHiddenRows.collectAsState()
    val sortByTime by vm.favSortByTime.collectAsState()
    val etaCache by vm.etaCache.collectAsState()
    val etaFetchedAt by vm.etaFetchedAtFlow.collectAsState()
    val location by vm.location.collectAsState()

    val groups = remember(
        db, savedStops, savedEtas, favorites, hiddenRows,
        settings.busSortOrder, settings.isRouteFilter,
    ) {
        buildFavGroups(
            db, savedStops, savedEtas, favorites, hiddenRows,
            settings.busSortOrder, settings.isRouteFilter,
        )
    }

    fun nextEtaMillis(row: FavRow): Long? =
        (etaCache[row.etaKey] as? EtaState.Loaded)
            ?.etas?.firstOrNull { it.etaMillis != null }?.etaMillis

    val sortedGroups = remember(groups, sortByTime, etaCache, lang) {
        if (sortByTime) {
            groups.map { group ->
                group.copy(
                    rows = group.rows.sortedWith(
                        compareBy(
                            { nextEtaMillis(it) == null },
                            { nextEtaMillis(it) ?: Long.MAX_VALUE },
                            { routeSortKey(it.route.route) },
                        ),
                    ),
                )
            }.sortedWith(
                compareBy(
                    { group: FavGroup ->
                        group.rows.mapNotNull { nextEtaMillis(it) }.minOrNull() == null
                    },
                    { group: FavGroup ->
                        group.rows.mapNotNull { nextEtaMillis(it) }.minOrNull()
                            ?: Long.MAX_VALUE
                    },
                    { group: FavGroup -> group.title(lang) },
                ),
            )
        } else {
            groups.map { group ->
                group.copy(
                    rows = group.rows.sortedBy { routeSortKey(it.route.route) },
                )
            }.sortedBy { it.title(lang) }
        }
    }

    var expandedKeys by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }

    // Fetch ETAs for every individual row plus each group's visible
    // rows; expanding a group fetches the rest. The ViewModel's
    // auto-refresh keeps everything cached fresh on one interval, and
    // the header shows the newest fetch time among displayed rows.
    val fetchRows = remember(sortedGroups, expandedKeys) {
        sortedGroups.flatMap { group ->
            val visible = visibleRows(group, group.key in expandedKeys)
            (visible + group.rows.filter { it.individual })
                .distinctBy { it.etaKey }
        }
    }
    LaunchedEffect(fetchRows) {
        fetchRows.forEach { vm.requestEta(it.route, it.co, it.seq) }
    }
    val lastFetchedAt = fetchRows.mapNotNull { etaFetchedAt[it.etaKey] }.maxOrNull()

    // One clock for every row's countdown, ticking so minutes decrease
    // between auto-refreshes.
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000)
            now = System.currentTimeMillis()
        }
    }

    val scope = rememberCoroutineScope()
    val snackbarHost = remember { SnackbarHostState() }
    val removedText = stringResource(R.string.fav_removed)
    val stopAddedText = stringResource(R.string.fav_stop_added)
    val undoText = stringResource(R.string.fav_undo)

    fun snapshot() = FavSnapshot(favorites, savedEtas, savedStops, hiddenRows)
    fun apply(data: FavSnapshot) = vm.applyFavoriteData(
        data.favorites, data.savedEtas, data.savedStops, data.hiddenRows,
    )
    fun applyWithUndo(message: String, transform: (FavSnapshot) -> FavSnapshot) {
        val before = snapshot()
        apply(transform(before))
        scope.launch {
            snackbarHost.currentSnackbarData?.dismiss()
            val result = snackbarHost.showSnackbar(
                message = message,
                actionLabel = undoText,
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) apply(before)
        }
    }

    fun removeRow(group: FavGroup, row: FavRow) {
        applyWithUndo(removedText) { before ->
            before.copy(
                favorites = row.routeFavKey?.let { before.favorites - it }
                    ?: before.favorites,
                savedEtas = row.savedEtaKey?.let { before.savedEtas - it }
                    ?: before.savedEtas,
                hiddenRows = if (row.fromWholeStop) {
                    before.hiddenRows + "${group.key}|${row.route.key}"
                } else {
                    before.hiddenRows
                },
            )
        }
    }

    fun toggleWholeStop(group: FavGroup) {
        val stop = group.mergedStop ?: return
        if (group.isWholeStop) {
            applyWithUndo(removedText) { before ->
                before.copy(
                    savedStops = before.savedStops - stop.id,
                    hiddenRows = before.hiddenRows
                        .filterNot { it.startsWith("${stop.id}|") }.toSet(),
                )
            }
        } else {
            applyWithUndo(stopAddedText) { before ->
                before.copy(
                    savedStops = if (stop.id in before.savedStops) {
                        before.savedStops
                    } else {
                        before.savedStops + stop.id
                    },
                    hiddenRows = before.hiddenRows
                        .filterNot { it.startsWith("${stop.id}|") }.toSet(),
                )
            }
        }
    }

    var refreshing by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = {
                refreshing = true
                vm.refreshEtas(fetchRows.map { Triple(it.route, it.co, it.seq) })
                scope.launch {
                    delay(700)
                    refreshing = false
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
                item {
                    SectionTitle(
                        stringResource(R.string.tab_favorites),
                        if (sortedGroups.isEmpty()) {
                            null
                        } else {
                            stringResource(
                                R.string.fav_group_count,
                                sortedGroups.size,
                                sortedGroups.sumOf { it.rows.size },
                            )
                        },
                    )
                    if (sortedGroups.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 4.dp, end = 4.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            UpdatedLabel(lastFetchedAt)
                            Spacer(Modifier.weight(1f))
                            FilterChip(
                                label = stringResource(R.string.fav_sort_time),
                                selected = sortByTime,
                                onClick = { vm.setFavSortByTime(true) },
                            )
                            Spacer(Modifier.width(8.dp))
                            FilterChip(
                                label = stringResource(R.string.fav_sort_name),
                                selected = !sortByTime,
                                onClick = { vm.setFavSortByTime(false) },
                            )
                        }
                    }
                }
                if (sortedGroups.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = AppIcons.StarOutline,
                            text = stringResource(R.string.fav_empty),
                            actionLabel = stringResource(R.string.fav_go_add),
                            onAction = onGoSearch,
                        )
                    }
                }
                itemsIndexed(
                    sortedGroups,
                    key = { _, group -> "fav-group-${group.key}" },
                ) { index, group ->
                    StaggerItem(index, group = "fav-groups") {
                        Box(Modifier.padding(bottom = 12.dp)) {
                            FavGroupCard(
                                group = group,
                                lang = lang,
                                expanded = group.key in expandedKeys,
                                onToggleExpanded = {
                                    expandedKeys = if (group.key in expandedKeys) {
                                        expandedKeys - group.key
                                    } else {
                                        expandedKeys + group.key
                                    }
                                },
                                distanceMeters = if (location != null &&
                                    group.lat != null && group.lng != null
                                ) {
                                    distanceMeters(
                                        location!!.latitude, location!!.longitude,
                                        group.lat!!, group.lng!!,
                                    )
                                } else {
                                    null
                                },
                                etaStateFor = { row -> etaCache[row.etaKey] },
                                now = now,
                                etaFormat = settings.etaFormat,
                                annotateScheduled = settings.annotateScheduled,
                                platformMode = settings.platformMode,
                                onOpenStop = { group.mergedStop?.let(onOpenStop) },
                                onToggleWholeStop = { toggleWholeStop(group) },
                                onOpenRow = { row ->
                                    onOpenRoute(row.route, row.co, row.seq)
                                },
                                onRemoveRow = { row -> removeRow(group, row) },
                            )
                        }
                    }
                }
            }
        }
        SnackbarHost(
            hostState = snackbarHost,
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
}

/** "Updated just now / xs ago", ticking every second on its own. */
@Composable
private fun UpdatedLabel(fetchedAt: Long?) {
    val palette = LocalPalette.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000)
            now = System.currentTimeMillis()
        }
    }
    val text = when {
        fetchedAt == null -> stringResource(R.string.fav_updating)
        now - fetchedAt < 5_000 -> stringResource(R.string.fav_updated_just_now)
        now - fetchedAt < 60_000 -> stringResource(
            R.string.fav_updated_seconds,
            ((now - fetchedAt) / 1_000).toInt(),
        )
        else -> stringResource(
            R.string.fav_updated_minutes,
            ((now - fetchedAt) / 60_000).toInt(),
        )
    }
    Text(text, color = palette.sub, fontSize = 12.sp)
}

@Composable
private fun FavGroupCard(
    group: FavGroup,
    lang: DataLanguage,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    distanceMeters: Float?,
    etaStateFor: (FavRow) -> EtaState?,
    now: Long,
    etaFormat: com.ldlywt.hkbuseta.data.EtaFormat,
    annotateScheduled: Boolean,
    platformMode: Boolean,
    onOpenStop: () -> Unit,
    onToggleWholeStop: () -> Unit,
    onOpenRow: (FavRow) -> Unit,
    onRemoveRow: (FavRow) -> Unit,
) {
    val palette = LocalPalette.current
    val visible = visibleRows(group, expanded)
    val collapsible = group.rows.size > COLLAPSED_ROWS

    Box(
        Modifier
            .fillMaxWidth()
            .shadow(elevation = 0.5.dp, shape = RoundedCornerShape(20.dp), clip = false)
            .clip(RoundedCornerShape(20.dp))
            .background(palette.card),
    ) {
        Column(Modifier.padding(vertical = 8.dp)) {
            // Stop header: name is the first visual layer.
            Row(
                modifier = Modifier.padding(start = 16.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .pressScaleClickable { onOpenStop() }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        AppIcons.Pin,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            group.title(lang),
                            color = palette.ink,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val subParts = buildList {
                            add(stringResource(R.string.routes_count, group.rows.size))
                            if (distanceMeters != null) {
                                add(distanceText(distanceMeters))
                            }
                        }
                        Text(
                            subParts.joinToString(" · "),
                            color = palette.sub,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
                if (group.mergedStop != null) {
                    FavoriteStarButton(
                        isFavorite = group.isWholeStop,
                        onToggle = onToggleWholeStop,
                    )
                }
            }
            if (group.rows.isEmpty()) {
                Text(
                    stringResource(R.string.fav_all_hidden),
                    color = palette.sub,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(
                        start = 16.dp, end = 16.dp, top = 8.dp, bottom = 10.dp,
                    ),
                )
            }
            visible.forEachIndexed { index, row ->
                if (index > 0) {
                    Box(
                        Modifier
                            .padding(horizontal = 16.dp)
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(palette.line),
                    )
                }
                key(row.route.key) {
                FavDirectionRow(
                    row = row,
                    lang = lang,
                    etaState = etaStateFor(row),
                    now = now,
                    etaFormat = etaFormat,
                    annotateScheduled = annotateScheduled,
                    platformMode = platformMode,
                    onClick = { onOpenRow(row) },
                    onRemove = { onRemoveRow(row) },
                )
                }
            }
            if (collapsible) {
                Box(
                    Modifier
                        .padding(horizontal = 16.dp)
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(palette.line),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pressScaleClickable { onToggleExpanded() }
                        .padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (expanded) {
                            stringResource(R.string.fav_collapse)
                        } else {
                            stringResource(R.string.fav_expand_all, group.rows.size)
                        },
                        color = palette.accent,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FavDirectionRow(
    row: FavRow,
    lang: DataLanguage,
    etaState: EtaState?,
    now: Long,
    etaFormat: com.ldlywt.hkbuseta.data.EtaFormat,
    annotateScheduled: Boolean,
    platformMode: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit,
) {
    val palette = LocalPalette.current
    val fontScale = LocalFontScale.current
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart) {
                onRemove()
            }
            // The row leaves via the data change (and returns on undo);
            // never let the dismiss itself settle.
            false
        },
    )
    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = true,
        backgroundContent = {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.accent),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Row(
                    modifier = Modifier.padding(end = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        AppIcons.StarOutline,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        stringResource(R.string.fav_unfavorite),
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.card)
                .pressScaleClickable { onClick() }
                .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(width = 56.dp, height = 40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.accentSoft),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    row.route.route,
                    color = palette.accent,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.to_dest, row.route.destName(lang)),
                    color = palette.ink,
                    fontSize = (15 * fontScale).sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val etas = (etaState as? EtaState.Loaded)?.etas.orEmpty()
                if (platformMode) {
                    val remark = etas.firstOrNull()?.remark(lang).orEmpty()
                    if (remark.isNotBlank()) {
                        Text(
                            remark,
                            color = palette.accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
                val subParts = buildList {
                    add(companyNames(row.route))
                    // Fare boarding at this stop (fares are per-stop).
                    row.route.fareAt(row.seq)?.let { add("$$it") }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 3.dp),
                ) {
                    CompanyDot(row.co)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        subParts.joinToString(" · "),
                        color = palette.sub,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val following = etas.drop(1).take(2).map { eta ->
                    etaLabelFor(
                        eta.etaMillis,
                        eta.etaMillis?.let { ((it - now) / 60_000L).toInt() },
                        etaFormat,
                        annotateScheduled,
                        eta.remark(lang),
                    )
                }
                if (following.isNotEmpty()) {
                    Text(
                        stringResource(
                            R.string.fav_following,
                            following.joinToString(" · "),
                        ),
                        color = palette.sub,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 3.dp),
                    )
                }
            }
            FavoriteStarButton(isFavorite = true, onToggle = onRemove)
            Spacer(Modifier.width(4.dp))
            FavEtaColumn(row = row, lang = lang, etaState = etaState, now = now)
        }
    }
}

/** Big ETA minutes with the exact clock time underneath. */
@Composable
private fun FavEtaColumn(
    row: FavRow,
    lang: DataLanguage,
    etaState: EtaState?,
    now: Long,
) {
    val palette = LocalPalette.current
    Column(
        modifier = Modifier.width(72.dp),
        horizontalAlignment = Alignment.End,
    ) {
        when (etaState) {
            is EtaState.Loading -> CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                color = palette.accent,
                strokeWidth = 2.dp,
            )
            is EtaState.Loaded -> {
                val first = etaState.etas.firstOrNull { it.etaMillis != null }
                if (first?.etaMillis != null) {
                    val minutes = ((first.etaMillis - now) / 60_000L).toInt()
                    if (minutes <= 0) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            BreathingDot(palette.accent)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                stringResource(R.string.arriving),
                                color = palette.accent,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                            )
                        }
                    } else {
                        val urgent = minutes <= 3
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (urgent) {
                                BreathingDot(palette.accent)
                                Spacer(Modifier.width(6.dp))
                            }
                            AnimatedEtaNumber(
                                value = minutes,
                                color = if (urgent) palette.accent else palette.ink,
                                fontSize = if (urgent) 28.sp else 26.sp,
                            )
                            Spacer(Modifier.width(2.dp))
                            Text(
                                stringResource(R.string.min_unit),
                                color = palette.sub,
                                fontSize = 11.sp,
                            )
                        }
                    }
                    Text(
                        etaClockLabel(first.etaMillis),
                        color = palette.sub,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(top = 1.dp),
                    )
                } else {
                    Text(
                        etaState.etas.firstOrNull()?.remark(lang)
                            ?.ifBlank { stringResource(R.string.no_eta) }
                            ?: stringResource(R.string.no_eta),
                        color = palette.sub,
                        fontSize = 12.sp,
                        maxLines = 2,
                        textAlign = TextAlign.End,
                    )
                }
            }
            else -> Text(
                stringResource(R.string.no_eta),
                color = palette.sub,
                fontSize = 12.sp,
                textAlign = TextAlign.End,
            )
        }
    }
}

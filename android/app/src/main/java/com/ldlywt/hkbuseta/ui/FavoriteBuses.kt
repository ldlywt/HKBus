package com.ldlywt.hkbuseta.ui

import android.location.Location
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.ldlywt.hkbuseta.data.EtaFormat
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
 * Favorite buses on the home tab (below the notices, above nearby):
 * one card per boarding stop, one row per saved direction ("at this
 * stop, waiting for that direction"). There is no favorites tab and
 * no whole-stop favorite any more; only saved departures (savedEtas)
 * and whole-route favorites (boarded at their origin stop) remain.
 * Same stop + same route direction de-duplicates to one row carrying
 * both sources, so removing a row clears every source behind it.
 * Every removal (row star, swipe) snapshots both data sets first and
 * offers snackbar undo. With no favorites the section renders
 * nothing, so the home tab stays exactly as before.
 *
 * Row order is frozen when the favorites / sort mode change: ETAs
 * update in place but never re-sort the section, so cards do not
 * slide up and down on every refresh.
 */

internal data class FavRow(
    val route: RouteEntry,
    val co: String,
    val seq: Int,
    /** Internal eta key when this row is a saved ETA. */
    val savedEtaKey: String? = null,
    /** Route key when this row comes from a whole-route favorite. */
    val routeFavKey: String? = null,
) {
    val etaKey: String get() = "${route.key}|$co|$seq"
}

internal data class FavGroup(
    val key: String,
    val mergedStop: MergedStop?,
    val rawStop: StopEntry?,
    val rows: List<FavRow>,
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

    fun add(row: FavRow, preferBoardingPoint: Boolean) {
        val existing = rows[row.route.key]
        rows[row.route.key] = if (existing == null) {
            row
        } else {
            existing.copy(
                // A saved ETA names the exact boarding point the user
                // picked; it wins over the whole-route row's co/seq.
                co = if (preferBoardingPoint) row.co else existing.co,
                seq = if (preferBoardingPoint) row.seq else existing.seq,
                savedEtaKey = existing.savedEtaKey ?: row.savedEtaKey,
                routeFavKey = existing.routeFavKey ?: row.routeFavKey,
            )
        }
    }

    fun build(): FavGroup = FavGroup(
        key = key,
        mergedStop = mergedStop,
        rawStop = rawStop,
        rows = rows.values.toList(),
    )
}

private fun buildFavGroups(
    db: Repository.Database,
    savedEtas: List<String>,
    favorites: Set<String>,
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

    // Saved departures, in the user's saved order.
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
    return builders.values.map { it.build() }
}

private data class FavSnapshot(
    val favorites: Set<String>,
    val savedEtas: List<String>,
)

/** State for the home favorites section, created by [rememberFavoriteBuses]. */
class FavoriteBusesState internal constructor(
    internal val groups: List<FavGroup>,
    internal val sortByTime: Boolean,
    internal val lastFetchedAt: Long?,
    internal val etaCache: Map<String, EtaState>,
    internal val now: Long,
    /** ETA targets so home pull-to-refresh refreshes favorites too. */
    val refreshTargets: List<Triple<RouteEntry, String, Int>>,
    /** Route keys (line + direction) shown above, for de-duplication. */
    val favoriteRouteKeys: Set<String>,
    internal val onSortByTime: (Boolean) -> Unit,
    internal val onRemoveRow: (FavGroup, FavRow) -> Unit,
) {
    val isEmpty: Boolean get() = groups.isEmpty()
}

@Composable
fun rememberFavoriteBuses(
    vm: MainViewModel,
    db: Repository.Database,
    lang: DataLanguage,
    snackbarHost: SnackbarHostState,
): FavoriteBusesState {
    val favorites by vm.favorites.collectAsState()
    val savedEtas by vm.savedEtas.collectAsState()
    val sortByTime by vm.favSortByTime.collectAsState()
    val etaCache by vm.etaCache.collectAsState()
    val etaFetchedAt by vm.etaFetchedAtFlow.collectAsState()

    val groups = remember(db, savedEtas, favorites) {
        buildFavGroups(db, savedEtas, favorites)
    }

    // Frozen order: sorted from the ETA snapshot taken when the
    // favorites or the sort mode last changed. etaCache is read for
    // that snapshot only and is deliberately not a remember key, so
    // arriving ETAs update numbers in place without moving cards.
    val sortedGroups = remember(groups, sortByTime, lang) {
        fun nextEtaMillis(row: FavRow): Long? =
            (etaCache[row.etaKey] as? EtaState.Loaded)
                ?.etas?.firstOrNull { it.etaMillis != null }?.etaMillis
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

    val fetchRows = remember(sortedGroups) {
        sortedGroups.flatMap { it.rows }.distinctBy { it.etaKey }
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
    val removedText = stringResource(R.string.fav_removed)
    val undoText = stringResource(R.string.fav_undo)

    fun removeRow(group: FavGroup, row: FavRow) {
        val before = FavSnapshot(favorites, savedEtas)
        vm.applyFavoriteData(
            favorites = row.routeFavKey?.let { before.favorites - it }
                ?: before.favorites,
            savedEtas = row.savedEtaKey?.let { before.savedEtas - it }
                ?: before.savedEtas,
        )
        scope.launch {
            snackbarHost.currentSnackbarData?.dismiss()
            val result = snackbarHost.showSnackbar(
                message = removedText,
                actionLabel = undoText,
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) {
                vm.applyFavoriteData(before.favorites, before.savedEtas)
            }
        }
    }

    return FavoriteBusesState(
        groups = sortedGroups,
        sortByTime = sortByTime,
        lastFetchedAt = lastFetchedAt,
        etaCache = etaCache,
        now = now,
        refreshTargets = fetchRows.map { Triple(it.route, it.co, it.seq) },
        favoriteRouteKeys = fetchRows.map { it.route.key }.toSet(),
        onSortByTime = { vm.setFavSortByTime(it) },
        onRemoveRow = ::removeRow,
    )
}

/**
 * Favorites section items for the home LazyColumn. Renders nothing
 * when there are no favorites.
 */
fun LazyListScope.favoriteBusesItems(
    state: FavoriteBusesState,
    lang: DataLanguage,
    location: Location?,
    etaFormat: EtaFormat,
    annotateScheduled: Boolean,
    platformMode: Boolean,
    onOpenRoute: (RouteEntry, String, Int) -> Unit,
    onOpenStop: (MergedStop) -> Unit,
) {
    if (state.isEmpty) return
    item(key = "fav-header") {
        // One line: title + counts/updated + small sort chips.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.fav_section_title),
                color = LocalPalette.current.ink,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.width(8.dp))
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(
                        R.string.fav_group_count_short,
                        state.groups.size,
                        state.groups.sumOf { it.rows.size },
                    ) + " · ",
                    color = LocalPalette.current.sub,
                    fontSize = 11.sp,
                    maxLines = 1,
                )
                UpdatedLabel(state.lastFetchedAt)
            }
            FilterChip(
                label = stringResource(R.string.fav_sort_time),
                selected = state.sortByTime,
                compact = true,
                onClick = { state.onSortByTime(true) },
            )
            Spacer(Modifier.width(6.dp))
            FilterChip(
                label = stringResource(R.string.fav_sort_name),
                selected = !state.sortByTime,
                compact = true,
                onClick = { state.onSortByTime(false) },
            )
        }
    }
    item(key = "fav-card") {
        // All favorite departures in one card, compact rows with
        // dividers (was one tall card per boarding stop).
        val palette = LocalPalette.current
        Box(
            Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp)
                .shadow(
                    elevation = 0.5.dp,
                    shape = RoundedCornerShape(16.dp),
                    clip = false,
                )
                .clip(RoundedCornerShape(16.dp))
                .background(palette.card),
        ) {
            Column {
                val flat = state.groups.flatMap { group ->
                    group.rows.map { group to it }
                }
                flat.forEachIndexed { index, (group, row) ->
                    if (index > 0) {
                        Box(
                            Modifier
                                .padding(horizontal = 12.dp)
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(palette.line),
                        )
                    }
                    key(row.route.key) {
                        FavDirectionRow(
                            group = group,
                            row = row,
                            lang = lang,
                            distanceMeters = if (location != null &&
                                group.lat != null && group.lng != null
                            ) {
                                distanceMeters(
                                    location.latitude, location.longitude,
                                    group.lat!!, group.lng!!,
                                )
                            } else {
                                null
                            },
                            etaState = state.etaCache[row.etaKey],
                            now = state.now,
                            etaFormat = etaFormat,
                            annotateScheduled = annotateScheduled,
                            platformMode = platformMode,
                            onClick = {
                                onOpenRoute(row.route, row.co, row.seq)
                            },
                            onOpenStop = {
                                group.mergedStop?.let(onOpenStop)
                            },
                            onRemove = { state.onRemoveRow(group, row) },
                        )
                    }
                }
            }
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
    Text(text, color = palette.sub, fontSize = 11.sp, maxLines = 1)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FavDirectionRow(
    group: FavGroup,
    row: FavRow,
    lang: DataLanguage,
    distanceMeters: Float?,
    etaState: EtaState?,
    now: Long,
    etaFormat: EtaFormat,
    annotateScheduled: Boolean,
    platformMode: Boolean,
    onClick: () -> Unit,
    onOpenStop: () -> Unit,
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
                    .padding(horizontal = 4.dp, vertical = 4.dp)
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
                .padding(start = 12.dp, end = 6.dp, top = 9.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(width = 52.dp, height = 36.dp)
                    .clip(RoundedCornerShape(10.dp))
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
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                val etas = (etaState as? EtaState.Loaded)?.etas.orEmpty()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.to_dest, row.route.destName(lang)),
                        color = palette.ink,
                        fontSize = (15 * fontScale).sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    val remark = if (platformMode) {
                        etas.firstOrNull()?.remark(lang).orEmpty()
                    } else {
                        ""
                    }
                    if (remark.isNotBlank()) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            remark,
                            color = palette.accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
                // Boarding stop · distance, in full: wraps to a
                // second line when long instead of truncating (the
                // name is static, so this never jumps on refresh).
                // Tapping it opens the stop.
                val stopParts = buildList {
                    add(group.title(lang))
                    if (distanceMeters != null) {
                        add(distanceText(distanceMeters))
                    }
                }
                Row(
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .pressScaleClickable { onOpenStop() },
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        AppIcons.Pin,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(12.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        stopParts.joinToString(" · "),
                        color = palette.sub,
                        fontSize = 12.sp,
                        lineHeight = 15.sp,
                        maxLines = 3,
                    )
                }
                // Operator · fare are static; following departures
                // use the compact "其后 16/26 分钟" label so the
                // whole line fits without ellipsis truncation (the
                // old "其后 16 分钟 · 26 分钟" overflowed this row,
                // squeezed by the star and ETA column). The line
                // height is reserved either way, so ETAs loading
                // never changes the row height; in the rare case a
                // long joint-operator name still wraps, it wraps in
                // full instead of truncating.
                val followingEtas = etas.drop(1).take(2)
                val following = followingLabel(
                    followingEtas,
                    followingEtas.map { eta ->
                        eta.etaMillis?.let { ((it - now) / 60_000L).toInt() }
                    },
                    etaFormat,
                    annotateScheduled,
                    lang,
                )
                val subParts = buildList {
                    add(companyNames(row.route))
                    // Fare boarding at this stop (fares are per-stop).
                    row.route.fareAt(row.seq)?.let { add("$$it") }
                    following?.let { add(it) }
                }
                Row(
                    verticalAlignment = Alignment.Top,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .heightIn(min = 15.dp),
                ) {
                    CompanyDot(
                        row.co,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        subParts.joinToString(" · "),
                        color = palette.sub,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        maxLines = 2,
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
        modifier = Modifier.width(64.dp),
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
                                fontSize = if (urgent) 26.sp else 24.sp,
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

package com.ldlywt.hkbuseta.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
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
import com.ldlywt.hkbuseta.data.NoticeItem
import com.ldlywt.hkbuseta.data.Repository
import com.ldlywt.hkbuseta.data.RouteEntry
import com.ldlywt.hkbuseta.data.destName
import com.ldlywt.hkbuseta.data.displayName
import com.ldlywt.hkbuseta.data.origName
import com.ldlywt.hkbuseta.data.remark
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Route detail, redesigned to HKBus's own confirmed mock: a full-screen
 * content flow (back + title only, no brand top bar), a route-progress
 * card with the next-bus countdown and an estimated bus position on a
 * horizontal track, segmented tabs (stops / timetable / journey /
 * notices), an expandable embedded MapLibre card, and the stop list
 * with per-stop fares and ETAs.
 *
 * Data-accuracy rules are unchanged from the previous detail page:
 * fares are per boarding stop (`route.fareAt(seq)`, i.e. fares[seq]),
 * joint-operator ETAs are merged by the repository, and [seq] always
 * indexes the current company's stop list.
 */
private enum class DetailTab { STOPS, TIMETABLE, JOURNEY, NOTICES }

/** Number of fixed LazyColumn items before the stop rows. */
private const val HEADER_ITEMS = 4

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RouteDetailScreen(
    vm: MainViewModel,
    db: Repository.Database,
    lang: DataLanguage,
    route: RouteEntry,
    co: String,
    highlightSeq: Int,
    onBack: () -> Unit,
    onOpenRoute: (RouteEntry, String, Int) -> Unit,
) {
    val palette = LocalPalette.current
    val settings by vm.settings.collectAsState()
    val favorites by vm.favorites.collectAsState()
    val savedEtas by vm.savedEtas.collectAsState()
    val pinnedEtas by vm.pinnedEtas.collectAsState()
    val etaCache by vm.etaCache.collectAsState()
    val etaFetchedAt by vm.etaFetchedAtFlow.collectAsState()
    val appNotices by vm.appNotices.collectAsState()
    val trafficNews by vm.trafficNews.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var currentCo by rememberSaveable(route.key) {
        mutableStateOf(co.ifBlank { route.primaryCo })
    }
    val stopIds = route.stops[currentCo].orEmpty()
    // The boarding stop the user came in on, clamped to this company's
    // stop list (joint operators can have different stop counts).
    val currentSeq = highlightSeq.coerceIn(0, (stopIds.size - 1).coerceAtLeast(0))
    var tabName by rememberSaveable(route.key) { mutableStateOf(DetailTab.STOPS.name) }
    val tab = DetailTab.entries.firstOrNull { it.name == tabName } ?: DetailTab.STOPS
    var expandedSeq by rememberSaveable(route.key) { mutableStateOf<Int?>(null) }
    var mapExpanded by rememberSaveable(route.key) { mutableStateOf(false) }
    var mapSelectedSeq by rememberSaveable(route.key) { mutableStateOf<Int?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    var swapTurns by remember { mutableFloatStateOf(0f) }
    val noReverseText = stringResource(R.string.detail_no_reverse)

    val reverseRoute = remember(db, route) {
        db.routes.firstOrNull { other ->
            other.key != route.key &&
                other.route == route.route &&
                other.serviceType == route.serviceType &&
                other.origEn.equals(route.destEn, ignoreCase = true) &&
                other.destEn.equals(route.origEn, ignoreCase = true)
        }
    }

    val currentStop = stopIds.getOrNull(currentSeq)?.let { db.stopById[it] }
    val currentEtaKey = vm.etaKey(route, currentCo, currentSeq)
    val currentEtaState = etaCache[currentEtaKey]
    val currentEtas = (currentEtaState as? EtaState.Loaded)?.etas.orEmpty()
    val nextMinutes = rememberMinutesUntil(currentEtas.firstOrNull()?.etaMillis)
    val lastFetchedAt = etaFetchedAt[currentEtaKey]

    val timetableRows = remember(db, route) { vm.repository.timetableRows(db, route) }
    val serviceHours = remember(timetableRows) {
        if (timetableRows.isEmpty()) {
            null
        } else {
            val start = timetableRows.first().first
            val end = timetableRows.mapNotNull { it.second ?: it.first }.maxOrNull()
            if (end == null || end == start) start else "$start–$end"
        }
    }
    val fareRange = remember(route) {
        val values = route.fares.orEmpty()
            .mapNotNull { it.toDoubleOrNull() }
            .filter { it > 0 }
        when {
            values.isEmpty() -> null
            values.min() == values.max() -> "$${formatFare(values.min())}"
            else -> "$${formatFare(values.min())}–$${formatFare(values.max())}"
        }
    }

    val relevantNotices = remember(appNotices, trafficNews, route) {
        (appNotices + trafficNews).filter { notice -> noticeMatchesRoute(notice, route) }
    }

    // Map markers keep their stop seq so a tap can scroll the list.
    val mapStops = remember(db, route, currentCo) {
        stopIds.mapIndexedNotNull { seq, stopId ->
            db.stopById[stopId]?.let { stop -> seq to stop }
        }
    }
    val mapHighlightSeq = mapSelectedSeq ?: currentSeq
    val mapPoints = remember(mapStops, mapHighlightSeq) {
        mapStops.map { (seq, stop) ->
            MapPoint(stop.lat, stop.lng, highlighted = seq == mapHighlightSeq)
        }
    }

    fun refreshAll() {
        vm.refreshEtas(stopIds.indices.map { Triple(route, currentCo, it) })
        vm.refreshWeatherAndNotices()
    }

    fun scrollToStop(seq: Int) {
        scope.launch {
            // Let the tab switch / expansion settle before scrolling.
            delay(140)
            runCatching {
                listState.animateScrollToItem(HEADER_ITEMS + seq, scrollOffset = -12)
            }
        }
    }

    fun reverseDirection() {
        val reverse = reverseRoute
        if (reverse == null) {
            Toast.makeText(context, noReverseText, Toast.LENGTH_SHORT).show()
            return
        }
        swapTurns += 1f
        val reverseCo = if (reverse.stops[currentCo]?.isNotEmpty() == true) {
            currentCo
        } else {
            reverse.primaryCo
        }
        // Land on the same-named stop in the opposite direction when
        // there is one (the opposite kerb usually shares the name);
        // otherwise start from its terminus, as before.
        val reverseStops = reverse.stops[reverseCo].orEmpty()
        val sameStopSeq = currentStop?.let { stop ->
            reverseStops.indexOfFirst { db.stopById[it]?.nameZh == stop.nameZh }
        } ?: -1
        scope.launch {
            delay(200) // let the swap arrow flip before navigating
            onOpenRoute(reverse, reverseCo, if (sameStopSeq >= 0) sameStopSeq else 0)
        }
    }

    LaunchedEffect(route.key, currentCo, currentSeq) {
        vm.requestEta(route, currentCo, currentSeq)
    }
    LaunchedEffect(Unit) { vm.refreshWeatherAndNotices() }
    // Auto-scroll the stop list to the boarding stop on entry.
    LaunchedEffect(route.key, currentCo) {
        if (currentSeq > 2) {
            delay(350)
            runCatching {
                listState.animateScrollToItem(HEADER_ITEMS + currentSeq, scrollOffset = -12)
            }
        }
    }

    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = {
            refreshing = true
            refreshAll()
            scope.launch {
                delay(700)
                refreshing = false
            }
        },
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp, top = 6.dp,
                bottom = glassNavBottomContentPadding(),
            ),
        ) {
            // ---- header: back + title, refresh, updated time ----
            item(key = "header") {
                Row(
                    modifier = Modifier.padding(top = 4.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BackButton(onBack)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "${route.route} · " +
                                stringResource(R.string.to_dest, route.destName(lang)),
                            color = palette.ink,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        UpdatedLabel(lastFetchedAt)
                    }
                    val rotation by animateFloatAsState(
                        targetValue = if (refreshing) 360f else 0f,
                        animationSpec = tween(durationMillis = 700),
                        label = "refreshSpin",
                    )
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(palette.card)
                            .pressScaleClickable {
                                refreshing = true
                                refreshAll()
                                scope.launch {
                                    delay(700)
                                    refreshing = false
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            AppIcons.Refresh,
                            contentDescription = stringResource(R.string.refresh),
                            tint = palette.accent,
                            modifier = Modifier
                                .size(19.dp)
                                .graphicsLayer { rotationZ = rotation },
                        )
                    }
                }
            }

            // ---- route progress card ----
            item(key = "progress") {
                RouteProgressCard(
                    lang = lang,
                    route = route,
                    currentCo = currentCo,
                    stopCount = stopIds.size,
                    currentSeq = currentSeq,
                    currentStopName = currentStop?.displayName(lang),
                    etaState = currentEtaState,
                    nextMinutes = nextMinutes,
                    etaFormat = settings.etaFormat,
                    annotateScheduled = settings.annotateScheduled,
                    serviceHours = serviceHours,
                    fareRange = fareRange,
                    swapTurns = swapTurns,
                    hasReverse = reverseRoute != null,
                    onSwap = { reverseDirection() },
                    isSavedEta = currentEtaKey in savedEtas,
                    onToggleSavedEta = { vm.toggleSavedEta(currentEtaKey) },
                    isFavoriteRoute = route.key in favorites,
                    onToggleFavoriteRoute = { vm.toggleFavorite(route.key) },
                    isPinned = currentEtaKey in pinnedEtas,
                    onTogglePinned = { vm.togglePinnedEta(currentEtaKey) },
                )
                Spacer(Modifier.height(12.dp))
            }

            // ---- segmented tabs ----
            item(key = "tabs") {
                DetailSegmentedTabs(
                    tab = tab,
                    hasNotices = relevantNotices.isNotEmpty(),
                    onSelect = { tabName = it.name },
                )
                Spacer(Modifier.height(12.dp))
            }

            // ---- embedded expandable map ----
            item(key = "map") {
                RouteMapCard(
                    points = mapPoints,
                    expanded = mapExpanded,
                    selectedStopName = mapSelectedSeq
                        ?.let { seq -> stopIds.getOrNull(seq) }
                        ?.let { db.stopById[it]?.displayName(lang) },
                    onToggleExpanded = { mapExpanded = !mapExpanded },
                    onPointClick = { pointIndex ->
                        val seq = mapStops.getOrNull(pointIndex)?.first
                            ?: return@RouteMapCard
                        mapSelectedSeq = seq
                        expandedSeq = seq
                        tabName = DetailTab.STOPS.name
                        vm.requestEta(route, currentCo, seq)
                        scrollToStop(seq)
                    },
                )
                Spacer(Modifier.height(12.dp))
            }

            // ---- tab content ----
            when (tab) {
                DetailTab.STOPS -> {
                    if (stopIds.isEmpty()) {
                        item(key = "stops-empty") {
                            EmptyState(stringResource(R.string.no_results))
                        }
                    }
                    items(stopIds.indices.toList(), key = { "stop-$it" }) { seq ->
                        val stopId = stopIds[seq]
                        val stop = db.stopById[stopId]
                        LaunchedEffect(route.key, currentCo, seq) {
                            vm.requestEta(route, currentCo, seq)
                        }
                        StopRowCard(
                            modifier = Modifier.animateItem(),
                            seq = seq,
                            stopCount = stopIds.size,
                            stopName = stop?.displayName(lang) ?: stopId,
                            isCurrent = seq == currentSeq,
                            isPassed = seq < currentSeq,
                            isMapSelected = seq == mapSelectedSeq,
                            expanded = expandedSeq == seq,
                            fare = route.fareAt(seq),
                            holidayFare = route.holidayFareAt(seq),
                            joyYouFare = route.joyYouFareAt(seq),
                            etaState = etaCache[vm.etaKey(route, currentCo, seq)],
                            lang = lang,
                            etaFormat = settings.etaFormat,
                            annotateScheduled = settings.annotateScheduled,
                            isSavedEta = vm.etaKey(route, currentCo, seq) in savedEtas,
                            isPinned = vm.etaKey(route, currentCo, seq) in pinnedEtas,
                            onToggleExpanded = {
                                expandedSeq = if (expandedSeq == seq) null else seq
                                mapSelectedSeq = seq
                                vm.requestEta(route, currentCo, seq)
                            },
                            onToggleSavedEta = {
                                vm.toggleSavedEta(vm.etaKey(route, currentCo, seq))
                            },
                            onTogglePinned = {
                                vm.togglePinnedEta(vm.etaKey(route, currentCo, seq))
                            },
                        )
                    }
                }
                else -> item(key = "tab-content") {
                    AnimatedContent(
                        targetState = tab,
                        transitionSpec = {
                            val direction =
                                if (targetState.ordinal >= initialState.ordinal) 1 else -1
                            (slideInHorizontally(tween(220)) { width ->
                                direction * width / 6
                            } + fadeIn(tween(220))) togetherWith
                                (slideOutHorizontally(tween(220)) { width ->
                                    -direction * width / 6
                                } + fadeOut(tween(220)))
                        },
                        label = "detailTabContent",
                    ) { currentTab ->
                        when (currentTab) {
                            DetailTab.TIMETABLE -> TimetableCard(
                                route = route,
                                rows = timetableRows,
                                serviceHours = serviceHours,
                            )
                            DetailTab.JOURNEY -> JourneyCard(
                                lang = lang,
                                route = route,
                                currentCo = currentCo,
                                stopCount = stopIds.size,
                                serviceHours = serviceHours,
                                fareRange = fareRange,
                                hasReverse = reverseRoute != null,
                                isFavoriteRoute = route.key in favorites,
                                isPinned = currentEtaKey in pinnedEtas,
                                onSelectCo = { company ->
                                    currentCo = company
                                    expandedSeq = null
                                    mapSelectedSeq = null
                                },
                                onReverse = { reverseDirection() },
                                onToggleFavoriteRoute = { vm.toggleFavorite(route.key) },
                                onTogglePinned = { vm.togglePinnedEta(currentEtaKey) },
                                onOpenOfficial = {
                                    val url = officialRouteUrl(route, currentCo, lang)
                                    if (url.isNotBlank()) {
                                        runCatching {
                                            context.startActivity(
                                                Intent(Intent.ACTION_VIEW, Uri.parse(url)),
                                            )
                                        }
                                    }
                                },
                            )
                            DetailTab.NOTICES -> NoticesTab(notices = relevantNotices)
                            DetailTab.STOPS -> Unit
                        }
                    }
                }
            }
            item(key = "bottom") { Spacer(Modifier.height(16.dp)) }
        }
    }
}

private fun formatFare(value: Double): String =
    if (value == value.roundToInt().toDouble()) {
        value.roundToInt().toString()
    } else {
        "%.1f".format(value)
    }

/**
 * A notice counts as route-related when it names the route number as a
 * standalone token, or either terminus. General app notices that never
 * mention this route stay on the notices page only.
 */
private fun noticeMatchesRoute(notice: NoticeItem, route: RouteEntry): Boolean {
    val text = notice.title + "\n" + notice.content
    val routeToken = Regex(
        "(?<![0-9A-Za-z年月日])" + Regex.escape(route.route) + "(?![0-9A-Za-z年月日])",
        RegexOption.IGNORE_CASE,
    )
    if (routeToken.containsMatchIn(text)) return true
    return listOf(route.destZh, route.origZh)
        .any { it.length >= 2 && text.contains(it) }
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
    Text(text, color = palette.sub, fontSize = 11.sp)
}

// ---------------------------------------------------------- progress card

@Composable
private fun RouteProgressCard(
    lang: DataLanguage,
    route: RouteEntry,
    currentCo: String,
    stopCount: Int,
    currentSeq: Int,
    currentStopName: String?,
    etaState: EtaState?,
    nextMinutes: Int?,
    etaFormat: com.ldlywt.hkbuseta.data.EtaFormat,
    annotateScheduled: Boolean,
    serviceHours: String?,
    fareRange: String?,
    swapTurns: Float,
    hasReverse: Boolean,
    onSwap: () -> Unit,
    isSavedEta: Boolean,
    onToggleSavedEta: () -> Unit,
    isFavoriteRoute: Boolean,
    onToggleFavoriteRoute: () -> Unit,
    isPinned: Boolean,
    onTogglePinned: () -> Unit,
) {
    val palette = LocalPalette.current
    val etas = (etaState as? EtaState.Loaded)?.etas.orEmpty()
    val nextEta = etas.firstOrNull()

    AppCard(modifier = Modifier.fillMaxWidth()) {
        Column {
            // Badge (the unified route badge used across the app),
            // operator dot + names, current stop, save-this-stop star.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(width = 64.dp, height = 44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.accentSoft),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        route.route,
                        color = palette.accent,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CompanyDot(currentCo)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            companyNames(route),
                            color = palette.ink,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (!currentStopName.isNullOrBlank()) {
                        Text(
                            stringResource(R.string.detail_current_stop) +
                                " · " + currentStopName,
                            color = palette.sub,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 3.dp),
                        )
                    }
                }
                FavoriteStarButton(isFavorite = isSavedEta, onToggle = onToggleSavedEta)
            }

            Spacer(Modifier.height(12.dp))

            // Origin ⇄ destination capsule; tapping flips direction
            // (the arrow rotates while the reverse route opens).
            val swapRotation by animateFloatAsState(
                targetValue = swapTurns * 180f,
                animationSpec = tween(durationMillis = 200),
                label = "swapFlip",
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.bg)
                    .pressScaleClickable(onSwap)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    route.origName(lang),
                    color = palette.ink,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(
                            if (hasReverse) palette.accent else palette.line,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        AppIcons.Swap,
                        contentDescription = stringResource(R.string.reverse_direction),
                        tint = Color.White,
                        modifier = Modifier
                            .size(16.dp)
                            .graphicsLayer {
                                // Swap icon points up/down; rotate to
                                // horizontal, then flip on each tap.
                                rotationZ = 90f + swapRotation
                            },
                    )
                }
                Text(
                    route.destName(lang),
                    color = palette.ink,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(Modifier.height(14.dp))

            // Big next-bus countdown at the boarding stop + clock time,
            // following departures as chips on the right.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.next_bus) +
                            (currentStopName?.let { " · $it" } ?: ""),
                        color = palette.sub,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    when {
                        etaState is EtaState.Loading && nextEta == null -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(26.dp),
                                    color = palette.accent,
                                    strokeWidth = 3.dp,
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    stringResource(R.string.fav_updating),
                                    color = palette.sub,
                                    fontSize = 14.sp,
                                )
                            }
                        }
                        nextMinutes != null -> {
                            Row(verticalAlignment = Alignment.Bottom) {
                                if (nextMinutes <= 3) {
                                    BreathingDot(
                                        palette.accent,
                                        Modifier.padding(bottom = 14.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                }
                                AnimatedEtaNumber(
                                    value = nextMinutes.coerceAtLeast(0),
                                    color = if (nextMinutes <= 3) {
                                        palette.accent
                                    } else {
                                        palette.ink
                                    },
                                    fontSize = 44.sp,
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    if (nextMinutes <= 0) {
                                        stringResource(R.string.arriving)
                                    } else {
                                        stringResource(R.string.min_unit)
                                    },
                                    color = palette.sub,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(bottom = 6.dp),
                                )
                            }
                            val clock = etaClockLabel(nextEta?.etaMillis)
                            val remark = nextEta?.remark(lang).orEmpty()
                            val subLine = listOfNotNull(
                                clock.takeIf { it.isNotBlank() }?.let {
                                    stringResource(R.string.detail_at_clock, it)
                                },
                                remark.takeIf { it.isNotBlank() },
                            ).joinToString(" · ")
                            if (subLine.isNotBlank()) {
                                Text(
                                    subLine,
                                    color = palette.sub,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        else -> {
                            Text(
                                nextEta?.remark(lang)?.ifBlank {
                                    stringResource(R.string.no_eta)
                                } ?: stringResource(R.string.no_eta),
                                color = palette.sub,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                            )
                        }
                    }
                }
                if (etas.size > 1) {
                    Spacer(Modifier.width(12.dp))
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        etas.drop(1).take(2).forEach { eta ->
                            val minutes = rememberMinutesUntil(eta.etaMillis)
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.bg)
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            ) {
                                Text(
                                    stringResource(
                                        R.string.fav_following,
                                        etaLabelFor(
                                            eta.etaMillis, minutes, etaFormat,
                                            annotateScheduled, eta.remark(lang),
                                        ),
                                    ),
                                    color = palette.sub,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Horizontal progress track with the estimated bus position.
            BusProgressTrack(
                route = route,
                lang = lang,
                stopCount = stopCount,
                currentSeq = currentSeq,
                nextMinutes = nextMinutes,
            )

            // Service hours / fare range / journey time, one quiet line.
            val metaLine = listOfNotNull(
                serviceHours?.let {
                    stringResource(R.string.detail_service_hours, it)
                },
                fareRange?.let { stringResource(R.string.detail_fare_range, it) },
                route.journeyTime?.let {
                    stringResource(R.string.journey_time_min, it)
                },
            ).joinToString(" · ")
            if (metaLine.isNotBlank()) {
                Text(
                    metaLine,
                    color = palette.sub,
                    fontSize = 12.sp,
                    maxLines = 2,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }

            Spacer(Modifier.height(12.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        label = stringResource(
                            if (isFavoriteRoute) {
                                R.string.saved_route
                            } else {
                                R.string.save_route
                            },
                        ),
                        selected = isFavoriteRoute,
                        onClick = onToggleFavoriteRoute,
                    )
                }
                item {
                    FilterChip(
                        label = stringResource(
                            if (isPinned) R.string.unpin_eta else R.string.pin_eta,
                        ),
                        selected = isPinned,
                        onClick = onTogglePinned,
                    )
                }
                item {
                    FilterChip(
                        label = stringResource(
                            if (isSavedEta) {
                                R.string.detail_saved_this_stop
                            } else {
                                R.string.detail_save_this_stop
                            },
                        ),
                        selected = isSavedEta,
                        onClick = onToggleSavedEta,
                    )
                }
            }
        }
    }
}

/**
 * Estimated position of the next bus on a horizontal origin→destination
 * track.
 *
 * Estimation, deliberately coarse: the average minutes per stop come
 * from the end-to-end journey time divided by the number of segments
 * (falling back to 2 min/stop when no journey time is published).
 * Dividing the next-bus ETA at the boarding stop by that average gives
 * a rough "stops away", so the bus marker sits that many stops before
 * the boarding stop, clamped to the route. This is an estimate from
 * ETA + timetable data only — there is no live vehicle position feed —
 * so when the ETA is unknown the marker rests half a segment before
 * the boarding stop instead of pretending to know where the bus is.
 */
@Composable
private fun BusProgressTrack(
    route: RouteEntry,
    lang: DataLanguage,
    stopCount: Int,
    currentSeq: Int,
    nextMinutes: Int?,
) {
    val palette = LocalPalette.current
    if (stopCount < 2) return
    val segments = (stopCount - 1).coerceAtLeast(1)
    val journeyMinutes = route.journeyTime?.toDoubleOrNull()
    val minutesPerStop = if (journeyMinutes != null && journeyMinutes > 0) {
        (journeyMinutes / segments).coerceIn(0.5, 6.0)
    } else {
        2.0
    }
    val busSeq = when {
        nextMinutes == null -> (currentSeq - 0.5f).coerceAtLeast(0f)
        nextMinutes <= 0 -> currentSeq.toFloat()
        else -> (currentSeq - nextMinutes / minutesPerStop)
            .toFloat()
            .coerceIn(0f, currentSeq.toFloat())
    }
    val targetFraction = (busSeq / segments).coerceIn(0f, 1f)
    val fraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = tween(durationMillis = 600),
        label = "busTrackFraction",
    )
    val stopsAway = (currentSeq - busSeq).roundToInt()

    Column {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp),
        ) {
            val trackWidth = maxWidth - 30.dp // room for the bus marker
            // Base track.
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = 15.dp)
                    .width(trackWidth)
                    .height(4.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.line),
            )
            // Travelled portion up to the bus.
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = 15.dp)
                    .width(trackWidth * fraction)
                    .height(4.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.accent),
            )
            // Origin / destination end dots.
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = 11.dp)
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(palette.sub),
            )
            Box(
                Modifier
                    .align(Alignment.CenterEnd)
                    .offset(x = (-11).dp)
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(palette.accent),
            )
            // Boarding-stop tick.
            val currentFraction = currentSeq.toFloat() / segments
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = 15.dp + trackWidth * currentFraction - 1.dp)
                    .width(2.dp)
                    .height(14.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.ink.copy(alpha = 0.45f)),
            )
            // Bus marker.
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = trackWidth * fraction)
                    .size(30.dp)
                    .shadow(elevation = 2.dp, shape = CircleShape, clip = false)
                    .clip(CircleShape)
                    .background(palette.accent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    AppIcons.Bus,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(17.dp),
                )
            }
        }
        Row(Modifier.fillMaxWidth()) {
            Text(
                route.origName(lang),
                color = palette.sub,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                when {
                    nextMinutes == null -> ""
                    nextMinutes <= 0 -> stringResource(R.string.arriving)
                    stopsAway >= 1 -> stringResource(
                        R.string.detail_bus_estimate, stopsAway,
                    )
                    else -> stringResource(R.string.detail_bus_near)
                },
                color = palette.accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            Text(
                route.destName(lang),
                color = palette.sub,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

// ---------------------------------------------------------- segmented tabs

@Composable
private fun DetailSegmentedTabs(
    tab: DetailTab,
    hasNotices: Boolean,
    onSelect: (DetailTab) -> Unit,
) {
    val palette = LocalPalette.current
    val labels = listOf(
        DetailTab.STOPS to stringResource(R.string.tab_stops),
        DetailTab.TIMETABLE to stringResource(R.string.timetable),
        DetailTab.JOURNEY to stringResource(R.string.detail_journey_tab),
        DetailTab.NOTICES to stringResource(R.string.notices),
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(elevation = 0.5.dp, shape = RoundedCornerShape(14.dp), clip = false)
            .clip(RoundedCornerShape(14.dp))
            .background(palette.card)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        labels.forEach { (value, label) ->
            val selected = value == tab
            val background by androidx.compose.animation.animateColorAsState(
                targetValue = if (selected) palette.accent else Color.Transparent,
                animationSpec = tween(durationMillis = 200),
                label = "detailTabBg",
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(background)
                    .pressScaleClickable { onSelect(value) }
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        label,
                        color = if (selected) Color.White else palette.sub,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (value == DetailTab.NOTICES && hasNotices) {
                        Spacer(Modifier.width(4.dp))
                        Box(
                            Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFE5484D)),
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------- map card

@Composable
private fun RouteMapCard(
    points: List<MapPoint>,
    expanded: Boolean,
    selectedStopName: String?,
    onToggleExpanded: () -> Unit,
    onPointClick: (Int) -> Unit,
) {
    val palette = LocalPalette.current
    val mapHeight by animateDpAsState(
        targetValue = if (expanded) 320.dp else 148.dp,
        animationSpec = tween(durationMillis = 300),
        label = "detailMapHeight",
    )
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.detail_map_title),
                    color = palette.ink,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
                if (!selectedStopName.isNullOrBlank()) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        selectedStopName,
                        color = palette.accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(palette.bg)
                        .pressScaleClickable(onToggleExpanded)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(
                        stringResource(
                            if (expanded) {
                                R.string.detail_map_collapse
                            } else {
                                R.string.detail_map_expand
                            },
                        ),
                        color = palette.accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            if (points.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.bg),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            AppIcons.Pin,
                            contentDescription = null,
                            tint = palette.sub,
                            modifier = Modifier.size(28.dp),
                        )
                        Text(
                            stringResource(R.string.detail_map_unavailable),
                            color = palette.sub,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            } else {
                HkMap(
                    points = points,
                    drawLine = true,
                    height = mapHeight,
                    onPointClick = onPointClick,
                )
            }
        }
    }
}

// ---------------------------------------------------------- stop rows

@Composable
private fun StopRowCard(
    modifier: Modifier = Modifier,
    seq: Int,
    stopCount: Int,
    stopName: String,
    isCurrent: Boolean,
    isPassed: Boolean,
    isMapSelected: Boolean,
    expanded: Boolean,
    fare: String?,
    holidayFare: String?,
    joyYouFare: String?,
    etaState: EtaState?,
    lang: DataLanguage,
    etaFormat: com.ldlywt.hkbuseta.data.EtaFormat,
    annotateScheduled: Boolean,
    isSavedEta: Boolean,
    isPinned: Boolean,
    onToggleExpanded: () -> Unit,
    onToggleSavedEta: () -> Unit,
    onTogglePinned: () -> Unit,
) {
    val palette = LocalPalette.current
    val etas = (etaState as? EtaState.Loaded)?.etas.orEmpty()
    val firstMinutes = rememberMinutesUntil(etas.firstOrNull()?.etaMillis)
    val nameColor = when {
        isCurrent -> palette.accent
        isPassed -> palette.sub
        else -> palette.ink
    }

    // Single opaque background per row: the current stop uses a solid
    // accent tint (not translucent accentSoft over a shadow, which showed
    // the shadow through as a mismatched second layer on device).
    val rowShape = RoundedCornerShape(14.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp)
            .clip(rowShape)
            .background(
                if (isCurrent) {
                    lerp(palette.card, palette.accent, 0.12f)
                } else {
                    palette.card
                },
            )
            .border(
                width = 1.dp,
                color = if (isCurrent) {
                    palette.accent.copy(alpha = 0.35f)
                } else {
                    Color.Transparent
                },
                shape = rowShape,
            )
            .clickable { onToggleExpanded() }
            .padding(horizontal = 14.dp, vertical = 9.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Thin rail + stop dot; passed stops grey out.
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.width(16.dp),
                ) {
                    Box(
                        Modifier
                            .width(2.dp)
                            .height(10.dp)
                            .background(
                                if (seq == 0) Color.Transparent else palette.line,
                            ),
                    )
                    Box(
                        Modifier
                            .size(if (isCurrent || isMapSelected) 12.dp else 8.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isCurrent || isMapSelected -> palette.accent
                                    isPassed -> palette.line
                                    else -> palette.sub
                                },
                            ),
                    )
                    Box(
                        Modifier
                            .width(2.dp)
                            .height(10.dp)
                            .background(
                                if (seq >= stopCount - 1) {
                                    Color.Transparent
                                } else {
                                    palette.line
                                },
                            ),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        stopName,
                        color = nameColor,
                        fontSize = 14.sp,
                        fontWeight = if (isCurrent) {
                            FontWeight.Bold
                        } else {
                            FontWeight.Normal
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val subParts = buildList {
                        if (isCurrent) add(stringResource(R.string.detail_current_stop))
                        fare?.let { add("$$it") }
                        etas.firstOrNull()?.remark(lang)
                            ?.takeIf { it.isNotBlank() }?.let { add(it) }
                    }
                    if (subParts.isNotEmpty()) {
                        Text(
                            subParts.joinToString(" · "),
                            color = palette.sub,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(horizontalAlignment = Alignment.End) {
                    when {
                        etaState is EtaState.Loading && etas.isEmpty() ->
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = palette.accent,
                                strokeWidth = 2.dp,
                            )
                        firstMinutes != null -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (firstMinutes <= 3 && !isPassed) {
                                    BreathingDot(palette.accent)
                                    Spacer(Modifier.width(6.dp))
                                }
                                AnimatedEtaNumber(
                                    value = firstMinutes.coerceAtLeast(0),
                                    color = when {
                                        isPassed -> palette.sub
                                        firstMinutes <= 3 -> palette.accent
                                        else -> palette.ink
                                    },
                                    fontSize = 18.sp,
                                )
                                Spacer(Modifier.width(2.dp))
                                Text(
                                    if (firstMinutes <= 0) {
                                        stringResource(R.string.arriving)
                                    } else {
                                        stringResource(R.string.min_unit)
                                    },
                                    color = palette.sub,
                                    fontSize = 11.sp,
                                )
                            }
                            if (etas.size > 1) {
                                val secondMinutes =
                                    rememberMinutesUntil(etas[1].etaMillis)
                                Text(
                                    etaLabelFor(
                                        etas[1].etaMillis, secondMinutes, etaFormat,
                                    ),
                                    color = palette.sub,
                                    fontSize = 11.sp,
                                )
                            }
                        }
                        else -> Text(
                            etas.firstOrNull()?.remark(lang)
                                ?.ifBlank { stringResource(R.string.no_eta) }
                                ?: stringResource(R.string.no_eta),
                            color = palette.sub,
                            fontSize = 12.sp,
                            maxLines = 1,
                        )
                    }
                }
            }

            // Tap-to-expand detail: fares, departures, save/pin actions.
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(tween(220)) + fadeIn(tween(220)),
                exit = shrinkVertically(tween(200)) + fadeOut(tween(200)),
            ) {
                Column(Modifier.padding(start = 26.dp, top = 10.dp)) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(palette.line),
                    )
                    Spacer(Modifier.height(10.dp))
                    val fareParts = buildList {
                        fare?.let {
                            add(
                                stringResource(R.string.fare_from_stop) + " $$it",
                            )
                        }
                        holidayFare?.let {
                            add(stringResource(R.string.fare_holiday) + " $$it")
                        }
                        joyYouFare?.let {
                            add(
                                stringResource(R.string.detail_fare_joyyou) +
                                    " $$it",
                            )
                        }
                    }
                    if (fareParts.isNotEmpty()) {
                        Text(
                            fareParts.joinToString(" · "),
                            color = palette.ink,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    if (etas.isEmpty()) {
                        Text(
                            stringResource(R.string.no_eta),
                            color = palette.sub,
                            fontSize = 13.sp,
                        )
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(etas.take(3)) { eta ->
                                val minutes = rememberMinutesUntil(eta.etaMillis)
                                val isFirst = eta == etas.first()
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (isFirst) {
                                                palette.accentSoft
                                            } else {
                                                palette.bg
                                            },
                                        )
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                ) {
                                    Text(
                                        etaLabelFor(
                                            eta.etaMillis, minutes, etaFormat,
                                            annotateScheduled, eta.remark(lang),
                                        ) + eta.remark(lang)
                                            .takeIf { it.isNotBlank() }
                                            ?.let { " · $it" }.orEmpty(),
                                        color = if (isFirst) {
                                            palette.accent
                                        } else {
                                            palette.sub
                                        },
                                        fontSize = 12.sp,
                                        fontWeight = if (isFirst) {
                                            FontWeight.Bold
                                        } else {
                                            FontWeight.Normal
                                        },
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FavoriteStarButton(
                            isFavorite = isSavedEta,
                            onToggle = onToggleSavedEta,
                        )
                        Text(
                            stringResource(
                                if (isSavedEta) {
                                    R.string.detail_saved_this_stop
                                } else {
                                    R.string.detail_save_this_stop
                                },
                            ),
                            color = palette.sub,
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f),
                        )
                        FilterChip(
                            label = stringResource(
                                if (isPinned) R.string.unpin_eta else R.string.pin_eta,
                            ),
                            selected = isPinned,
                            onClick = onTogglePinned,
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------- timetable tab

@Composable
private fun TimetableCard(
    route: RouteEntry,
    rows: List<Triple<String, String?, Int?>>,
    serviceHours: String?,
) {
    val palette = LocalPalette.current
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Column {
            Text(
                stringResource(R.string.timetable),
                color = palette.ink,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
            )
            val subLine = listOfNotNull(
                serviceHours?.let {
                    stringResource(R.string.detail_service_hours, it)
                },
                route.journeyTime?.let {
                    stringResource(R.string.journey_time_min, it)
                },
            ).joinToString(" · ")
            if (subLine.isNotBlank()) {
                Text(
                    subLine,
                    color = palette.sub,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            if (rows.isEmpty()) {
                Text(
                    stringResource(R.string.no_timetable),
                    color = palette.sub,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 12.dp),
                )
            } else {
                Spacer(Modifier.height(6.dp))
                rows.take(40).forEachIndexed { index, (start, end, headway) ->
                    if (index > 0) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(palette.line),
                        )
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            start,
                            color = palette.ink,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.width(64.dp),
                        )
                        Text(
                            when {
                                end != null && headway != null ->
                                    "– $end · " + stringResource(
                                        R.string.headway_min, headway,
                                    )
                                end != null -> "– $end"
                                headway != null -> stringResource(
                                    R.string.headway_min, headway,
                                )
                                else -> ""
                            },
                            color = palette.sub,
                            fontSize = 13.sp,
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------- journey tab

@Composable
private fun JourneyCard(
    lang: DataLanguage,
    route: RouteEntry,
    currentCo: String,
    stopCount: Int,
    serviceHours: String?,
    fareRange: String?,
    hasReverse: Boolean,
    isFavoriteRoute: Boolean,
    isPinned: Boolean,
    onSelectCo: (String) -> Unit,
    onReverse: () -> Unit,
    onToggleFavoriteRoute: () -> Unit,
    onTogglePinned: () -> Unit,
    onOpenOfficial: () -> Unit,
) {
    val palette = LocalPalette.current
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Column {
            JourneyInfoRow(
                label = stringResource(R.string.journey_time),
                value = route.journeyTime?.let {
                    stringResource(R.string.journey_time_min, it)
                } ?: "—",
            )
            JourneyDivider()
            JourneyInfoRow(
                label = stringResource(R.string.fare),
                value = fareRange ?: "—",
            )
            JourneyDivider()
            JourneyInfoRow(
                label = stringResource(R.string.detail_service_hours_label),
                value = serviceHours ?: "—",
            )
            JourneyDivider()
            JourneyInfoRow(
                label = stringResource(R.string.tab_stops),
                value = stringResource(R.string.detail_stops_count, stopCount),
            )
            if (route.co.size > 1) {
                JourneyDivider()
                Column(Modifier.padding(vertical = 12.dp)) {
                    Text(
                        stringResource(R.string.detail_switch_operator),
                        color = palette.ink,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(route.co) { company ->
                            FilterChip(
                                label = companyName(company),
                                selected = company == currentCo,
                                onClick = { onSelectCo(company) },
                            )
                        }
                    }
                }
            }
            JourneyDivider()
            JourneyActionRow(
                label = stringResource(R.string.official_site),
                onClick = onOpenOfficial,
            )
            JourneyDivider()
            JourneyActionRow(
                label = stringResource(R.string.reverse_direction),
                value = if (hasReverse) {
                    stringResource(R.string.to_dest, route.origName(lang))
                } else {
                    stringResource(R.string.detail_no_reverse)
                },
                onClick = onReverse,
            )
            JourneyDivider()
            JourneyActionRow(
                label = stringResource(
                    if (isFavoriteRoute) R.string.saved_route else R.string.save_route,
                ),
                onClick = onToggleFavoriteRoute,
            )
            JourneyDivider()
            JourneyActionRow(
                label = stringResource(
                    if (isPinned) R.string.unpin_eta else R.string.pin_eta,
                ),
                onClick = onTogglePinned,
            )
        }
    }
}

@Composable
private fun JourneyDivider() {
    val palette = LocalPalette.current
    Box(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(palette.line),
    )
}

@Composable
private fun JourneyInfoRow(label: String, value: String) {
    val palette = LocalPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            color = palette.sub,
            fontSize = 13.sp,
            modifier = Modifier.weight(1f),
        )
        Text(
            value,
            color = palette.ink,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun JourneyActionRow(
    label: String,
    value: String? = null,
    onClick: () -> Unit,
) {
    val palette = LocalPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            color = palette.ink,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
        if (!value.isNullOrBlank()) {
            Text(
                value,
                color = palette.sub,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(6.dp))
        }
        Text("›", color = palette.sub, fontSize = 18.sp)
    }
}

// ---------------------------------------------------------- notices tab

@Composable
private fun NoticesTab(notices: List<NoticeItem>) {
    val palette = LocalPalette.current
    val context = LocalContext.current
    if (notices.isEmpty()) {
        AppCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(palette.accentSoft),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        AppIcons.Check,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(26.dp),
                    )
                }
                Text(
                    stringResource(R.string.detail_no_notices),
                    color = palette.sub,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        }
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        notices.forEach { notice ->
            AppCard(
                modifier = Modifier.fillMaxWidth(),
                onClick = if (notice.url.isNotBlank()) {
                    {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(notice.url)),
                            )
                        }
                    }
                } else {
                    null
                },
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFE5484D)),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            notice.title,
                            color = palette.ink,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (notice.content.isNotBlank()) {
                        Text(
                            notice.content,
                            color = palette.sub,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                    if (notice.date.isNotBlank()) {
                        Text(
                            notice.date,
                            color = palette.sub,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
            }
        }
    }
}

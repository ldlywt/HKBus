package com.ldlywt.hkbuseta.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.ldlywt.hkbuseta.data.AppLanguage
import com.ldlywt.hkbuseta.data.DataLanguage
import com.ldlywt.hkbuseta.data.DarkMode
import com.ldlywt.hkbuseta.data.EtaState
import com.ldlywt.hkbuseta.data.MergedStop
import com.ldlywt.hkbuseta.data.Repository
import com.ldlywt.hkbuseta.data.RouteEntry
import com.ldlywt.hkbuseta.data.destName
import com.ldlywt.hkbuseta.data.displayName
import com.ldlywt.hkbuseta.data.origName

data class DirectPlan(
    val route: RouteEntry,
    val co: String,
    val fromSeq: Int,
    val toSeq: Int,
) {
    val stopsAway: Int get() = toSeq - fromSeq
    val fare: String? get() = route.fares?.getOrNull(fromSeq)
}

/** Direct routes only: same route contains both stops in the right order. */
fun findDirectPlans(
    db: Repository.Database,
    from: MergedStop,
    to: MergedStop,
): List<DirectPlan> {
    val fromIds = from.companyStops.toSet()
    val toIds = to.companyStops.toSet()
    val plans = ArrayList<DirectPlan>()
    for (route in db.routes) {
        if (route.serviceType != "1") continue
        for ((co, stopIds) in route.stops) {
            val fromSeq = stopIds.indexOfFirst { (co to it) in fromIds }
            if (fromSeq < 0) continue
            // Search after fromSeq: loop/circular routes may pass the
            // destination stop earlier as well as later.
            val toSeq = (fromSeq + 1 until stopIds.size)
                .firstOrNull { (co to stopIds[it]) in toIds } ?: -1
            if (toSeq > fromSeq) {
                plans += DirectPlan(route, co, fromSeq, toSeq)
                break
            }
        }
    }
    return plans.sortedWith(
        compareBy({ it.stopsAway }, { routeSortKey(it.route.route) }),
    ).take(30)
}

@Composable
fun PlanScreen(
    vm: MainViewModel,
    db: Repository.Database,
    lang: DataLanguage,
    onOpenRoute: (RouteEntry, String, Int) -> Unit,
) {
    val palette = LocalPalette.current
    val etaCache by vm.etaCache.collectAsState()
    var fromId by rememberSaveable { mutableStateOf<String?>(null) }
    var toId by rememberSaveable { mutableStateOf<String?>(null) }
    val from = remember(db, fromId) {
        fromId?.let { id -> db.mergedStops.firstOrNull { it.id == id } }
    }
    val to = remember(db, toId) {
        toId?.let { id -> db.mergedStops.firstOrNull { it.id == id } }
    }
    var pickingFrom by remember { mutableStateOf<Boolean?>(null) } // true=from, false=to
    var plans by remember { mutableStateOf<List<DirectPlan>?>(null) }

    LaunchedEffect(plans) {
        plans?.take(15)?.forEach { vm.requestEta(it.route, it.co, it.fromSeq) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
    ) {
        item {
            SectionTitle(stringResource(R.string.tab_plan))
            AppCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    PlanStopRow(
                        dotColor = palette.accent,
                        label = stringResource(R.string.plan_from),
                        stop = from,
                        lang = lang,
                    ) { pickingFrom = true }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Spacer(Modifier.width(29.dp))
                        Box(
                            Modifier
                                .weight(1f)
                                .height(1.dp)
                                .background(palette.line),
                        )
                        Box(
                            modifier = Modifier
                                .padding(start = 8.dp)
                                .size(34.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(palette.accentSoft)
                                .clickable {
                                    val tmp = fromId
                                    fromId = toId
                                    toId = tmp
                                    plans = null
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                AppIcons.Swap,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    PlanStopRow(
                        dotColor = palette.ink,
                        label = stringResource(R.string.plan_to),
                        stop = to,
                        lang = lang,
                    ) { pickingFrom = false }
                    val canPlan = from != null && to != null && from!!.id != to!!.id
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (canPlan) palette.accent else palette.line)
                            .clickable(enabled = canPlan) {
                                plans = findDirectPlans(db, from!!, to!!)
                            }
                            .padding(vertical = 13.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            stringResource(R.string.plan_go),
                            color = if (canPlan) Color.White else palette.sub,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            if (plans != null && plans!!.isEmpty()) {
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        stringResource(R.string.plan_no_direct),
                        color = palette.sub,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                    )
                }
            }
        }
        items(plans.orEmpty(), key = { it.route.key }) { plan ->
            Column {
                RouteCard(
                    route = plan.route,
                    lang = lang,
                    etaState = etaCache[vm.etaKey(plan.route, plan.co, plan.fromSeq)],
                    stopName = from?.displayName(lang),
                    onClick = { onOpenRoute(plan.route, plan.co, plan.fromSeq) },
                )
                Row(
                    modifier = Modifier.padding(start = 4.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PlanTag(stringResource(R.string.plan_direct))
                    PlanTag(stringResource(R.string.plan_stops_away, plan.stopsAway))
                    plan.fare?.let { PlanTag("${stringResource(R.string.fare)} $$it") }
                }
            }
        }
        item { Spacer(Modifier.height(18.dp)) }
    }

    pickingFrom?.let { isFrom ->
        StopPickerDialog(
            db = db,
            lang = lang,
            onDismiss = { pickingFrom = null },
            onPick = { stop ->
                if (isFrom) fromId = stop.id else toId = stop.id
                plans = null
                pickingFrom = null
            },
        )
    }
}

@Composable
private fun PlanTag(text: String) {
    val palette = LocalPalette.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(palette.accentSoft)
            .padding(horizontal = 9.dp, vertical = 4.dp),
    ) {
        Text(text, color = palette.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun PlanStopRow(
    dotColor: Color,
    label: String,
    stop: MergedStop?,
    lang: DataLanguage,
    onClick: () -> Unit,
) {
    val palette = LocalPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(11.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Spacer(Modifier.width(11.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(11.dp))
                .background(palette.bg)
                .clickable { onClick() }
                .padding(horizontal = 13.dp, vertical = 12.dp),
        ) {
            Text(
                stop?.displayName(lang)
                    ?: "$label · ${stringResource(R.string.plan_pick_stop)}",
                color = if (stop == null) palette.sub else palette.ink,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun StopPickerDialog(
    db: Repository.Database,
    lang: DataLanguage,
    onDismiss: () -> Unit,
    onPick: (MergedStop) -> Unit,
) {
    val palette = LocalPalette.current
    var query by remember { mutableStateOf("") }
    val results = remember(db, query) {
        val q = query.trim()
        if (q.isEmpty()) {
            emptyList()
        } else {
            val qLower = q.lowercase()
            db.mergedStops.filter { stop ->
                stop.nameZh.contains(q) ||
                    stop.nameZhHans.contains(q) ||
                    stop.nameEnLower.contains(qLower)
            }.take(40)
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = {
            Text(
                stringResource(R.string.plan_pick_stop),
                color = palette.ink,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column {
                SearchField(
                    value = query,
                    onValueChange = { query = it },
                    hint = stringResource(R.string.search_stop_hint),
                )
                Spacer(Modifier.height(10.dp))
                LazyColumn(Modifier.heightIn(max = 380.dp)) {
                    items(results, key = { it.id }) { stop ->
                        Text(
                            stop.displayName(lang),
                            color = palette.ink,
                            fontSize = 14.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPick(stop) }
                                .padding(vertical = 11.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (results.isEmpty()) {
                        item { EmptyState(stringResource(R.string.no_results)) }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel), color = palette.accent)
            }
        },
    )
}

@Composable
fun SettingsScreen(
    vm: MainViewModel,
    onLanguageChanged: () -> Unit,
) {
    val palette = LocalPalette.current
    val language by vm.language.collectAsState()
    val accentIndex by vm.accentIndex.collectAsState()
    val darkMode by vm.darkMode.collectAsState()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
    ) {
        item {
            SectionTitle(stringResource(R.string.tab_settings))
            AppCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    SettingRow(
                        title = stringResource(R.string.settings_language),
                        subtitle = stringResource(R.string.settings_language_sub),
                    ) {
                        SegmentedControl(
                            options = listOf(
                                AppLanguage.SYSTEM to stringResource(R.string.lang_system),
                                AppLanguage.SIMPLIFIED to stringResource(R.string.lang_sc),
                                AppLanguage.TRADITIONAL to stringResource(R.string.lang_tc),
                                AppLanguage.ENGLISH to stringResource(R.string.lang_en),
                            ),
                            selected = language,
                            onSelect = {
                                vm.setLanguage(it)
                                onLanguageChanged()
                            },
                        )
                    }
                    DividerLine()
                    SettingRow(
                        title = stringResource(R.string.settings_theme),
                        subtitle = stringResource(R.string.settings_theme_sub),
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            AppColors.Accents.forEachIndexed { index, color ->
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(color)
                                        .then(
                                            if (index == accentIndex) {
                                                Modifier.border(2.dp, palette.ink, CircleShape)
                                            } else {
                                                Modifier
                                            },
                                        )
                                        .clickable { vm.setAccent(index) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (index == accentIndex) {
                                        Icon(
                                            AppIcons.Check,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    DividerLine()
                    SettingRow(
                        title = stringResource(R.string.settings_dark),
                        subtitle = null,
                    ) {
                        SegmentedControl(
                            options = listOf(
                                DarkMode.SYSTEM to stringResource(R.string.dark_system),
                                DarkMode.LIGHT to stringResource(R.string.dark_light),
                                DarkMode.DARK to stringResource(R.string.dark_dark),
                            ),
                            selected = darkMode,
                            onSelect = { vm.setDarkMode(it) },
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            AppCard(
                modifier = Modifier.fillMaxWidth(),
                onClick = { vm.loadDatabase(forceRefresh = true) },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.update_data),
                        color = palette.ink,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Icon(
                        AppIcons.Refresh,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            SectionTitle(stringResource(R.string.about))
            Text(
                stringResource(R.string.about_body),
                color = palette.sub,
                fontSize = 12.sp,
                lineHeight = 18.sp,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun DividerLine() {
    val palette = LocalPalette.current
    Box(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(palette.line),
    )
}

@Composable
private fun SettingRow(
    title: String,
    subtitle: String?,
    control: @Composable () -> Unit,
) {
    val palette = LocalPalette.current
    Column(Modifier.padding(vertical = 12.dp)) {
        Text(title, color = palette.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        if (subtitle != null) {
            Text(
                subtitle,
                color = palette.sub,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
        control()
    }
}

@Composable
fun <T> SegmentedControl(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    val palette = LocalPalette.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(palette.bg)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEach { (value, label) ->
            val isSelected = value == selected
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isSelected) palette.card else Color.Transparent)
                    .clickable { onSelect(value) }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Text(
                    label,
                    color = if (isSelected) palette.ink else palette.sub,
                    fontSize = 12.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
    }
}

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
    val favorites by vm.favorites.collectAsState()
    val etaCache by vm.etaCache.collectAsState()
    val isFavorite = route.key in favorites
    val stopIds = route.stops[co] ?: route.primaryStops
    val effectiveCo = if (route.stops[co] != null) co else route.primaryCo

    // Counterpart direction: same route + service type, orig/dest swapped.
    val reverseRoute = remember(db, route) {
        db.routes.firstOrNull { other ->
            other.key != route.key &&
                other.route == route.route &&
                other.serviceType == route.serviceType &&
                other.origEn == route.destEn &&
                other.destEn == route.origEn
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
    ) {
        item {
            BackButton(onBack)
            AppCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.accentSoft)
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                    ) {
                        Text(
                            route.route,
                            color = palette.accent,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                    Text(
                        stringResource(R.string.to_dest, route.destName(lang)),
                        color = palette.ink,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                    Text(
                        buildString {
                            append(companyNames(route))
                            append(" · ")
                            append(route.origName(lang))
                            route.fareFromFirstStop?.let {
                                append(" · ")
                                append(stringResource(R.string.fare))
                                append(" $$it")
                            }
                        },
                        color = palette.sub,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    Row(
                        modifier = Modifier.padding(top = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.accent)
                                .clickable { vm.toggleFavorite(route.key) }
                                .padding(vertical = 11.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    AppIcons.Star,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    stringResource(
                                        if (isFavorite) R.string.saved_route
                                        else R.string.save_route,
                                    ),
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (reverseRoute != null) palette.bg else palette.line,
                                )
                                .clickable(enabled = reverseRoute != null) {
                                    reverseRoute?.let {
                                        onOpenRoute(it, it.primaryCo, 0)
                                    }
                                }
                                .padding(vertical = 11.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    AppIcons.Swap,
                                    contentDescription = null,
                                    tint = if (reverseRoute != null) palette.ink else palette.sub,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    stringResource(R.string.reverse_direction),
                                    color = if (reverseRoute != null) palette.ink else palette.sub,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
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
            SectionTitle(
                stringResource(R.string.stops_on_route),
                trailing = stopIds.size.toString(),
            )
        }
        itemsIndexed(stopIds, key = { index, id -> "$index-$id" }) { index, stopId ->
            val stop = db.stopById[stopId]
            LaunchedEffect(route.key, effectiveCo, index) {
                vm.requestEta(route, effectiveCo, index)
            }
            val etaState = etaCache[vm.etaKey(route, effectiveCo, index)]
            val firstEta = (etaState as? EtaState.Loaded)?.etas?.firstOrNull()
            val minutes = rememberMinutesUntil(firstEta?.etaMillis)
            Row(Modifier.padding(horizontal = 4.dp)) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.width(20.dp),
                ) {
                    Spacer(Modifier.height(16.dp))
                    Box(
                        Modifier
                            .size(11.dp)
                            .clip(CircleShape)
                            .background(
                                if (index == highlightSeq) palette.accent else palette.card,
                            )
                            .border(2.dp, palette.accent, CircleShape),
                    )
                    if (index < stopIds.lastIndex) {
                        Box(
                            Modifier
                                .width(2.dp)
                                .height(30.dp)
                                .background(palette.line),
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            stop?.displayName(lang) ?: stopId,
                            color = palette.ink,
                            fontSize = 14.sp,
                            fontWeight = if (index == highlightSeq) {
                                FontWeight.Bold
                            } else {
                                FontWeight.SemiBold
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val fare = route.fares?.getOrNull(index)
                        if (fare != null) {
                            Text(
                                "${stringResource(R.string.fare)} $$fare",
                                color = palette.sub,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                    }
                    Text(
                        when (etaState) {
                            is EtaState.Loaded -> etaLabel(minutes)
                            is EtaState.Loading -> stringResource(R.string.eta_loading)
                            else -> stringResource(R.string.no_eta)
                        },
                        color = if (minutes != null) palette.accent else palette.sub,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            if (index < stopIds.lastIndex) {
                Box(
                    Modifier
                        .padding(start = 34.dp)
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(palette.line),
                )
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

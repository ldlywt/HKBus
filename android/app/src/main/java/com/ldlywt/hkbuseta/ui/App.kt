package com.ldlywt.hkbuseta.ui

import android.Manifest
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.ldlywt.hkbuseta.DbState
import com.ldlywt.hkbuseta.MainViewModel
import com.ldlywt.hkbuseta.R
import com.ldlywt.hkbuseta.data.MergedStop
import com.ldlywt.hkbuseta.data.RouteEntry

// Bottom navigation order from the confirmed design: Home, Favorites,
// Search, Stops, Plan. Settings lives behind the gear at the top-right
// of the home top bar, not in the bottom nav.
enum class Tab(val labelRes: Int, val icon: ImageVector) {
    HOME(R.string.tab_home, AppIcons.Home),
    FAVORITES(R.string.tab_favorites, AppIcons.StarOutline),
    SEARCH(R.string.tab_search, AppIcons.Search),
    STOPS(R.string.tab_stops, AppIcons.Pin),
    PLAN(R.string.tab_plan, AppIcons.Plan),
}

sealed interface Destination {
    data class RouteDetail(val route: RouteEntry, val co: String, val seq: Int) : Destination
    data class StopDetail(val stop: MergedStop) : Destination
    data object Notice : Destination
    data object Collections : Destination
    data object Settings : Destination
    data object Donate : Destination
}

@Composable
fun HkBusEtaApp(vm: MainViewModel, onLanguageChanged: () -> Unit) {
    val accentIndex by vm.accentIndex.collectAsState()
    val darkMode by vm.darkMode.collectAsState()
    val language by vm.language.collectAsState()
    val settings by vm.settings.collectAsState()

    HkBusEtaTheme(
        accentIndex = accentIndex,
        darkMode = darkMode,
        fontSize = settings.fontSize,
    ) {
        val palette = LocalPalette.current
        val dbState by vm.dbState.collectAsState()
        val location by vm.location.collectAsState()
        // Saveable so language-switch recreate() and process death do not
        // dump the user back on Home. Destination is stored as ids and
        // resolved against the loaded DB below.
        var tabName by rememberSaveable { mutableStateOf(Tab.HOME.name) }
        val tab = Tab.entries.firstOrNull { it.name == tabName } ?: Tab.HOME
        var destRouteKey by rememberSaveable { mutableStateOf<String?>(null) }
        var destCo by rememberSaveable { mutableStateOf("") }
        var destSeq by rememberSaveable { mutableStateOf(0) }
        var destStopId by rememberSaveable { mutableStateOf<String?>(null) }
        var destPage by rememberSaveable { mutableStateOf<String?>(null) }
        fun clearDestination() {
            destRouteKey = null
            destStopId = null
            destPage = null
        }
        val lang = remember(language) { vm.dataLanguage() }

        // ---- location permission + last known location ----
        val context = LocalContext.current
        var hasLocationPermission by remember {
            mutableStateOf(
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACCESS_FINE_LOCATION,
                ) == PackageManager.PERMISSION_GRANTED ||
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.ACCESS_COARSE_LOCATION,
                    ) == PackageManager.PERMISSION_GRANTED,
            )
        }
        fun refreshLocation() {
            if (!hasLocationPermission) return
            try {
                val manager =
                    context.getSystemService(android.content.Context.LOCATION_SERVICE)
                        as LocationManager
                val best: Location? = listOf(
                    LocationManager.GPS_PROVIDER,
                    LocationManager.NETWORK_PROVIDER,
                    LocationManager.PASSIVE_PROVIDER,
                ).mapNotNull { provider ->
                    try {
                        manager.getLastKnownLocation(provider)
                    } catch (e: Exception) {
                        null
                    }
                }.maxByOrNull { it.time }
                vm.setLocation(best)
                // Last-known can be hours old (or from another district);
                // if it is stale, ask for one fresh fix as well.
                val stale = best == null ||
                    System.currentTimeMillis() - best.time > 5 * 60_000L
                if (stale) {
                    val provider = when {
                        manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ->
                            LocationManager.NETWORK_PROVIDER
                        manager.isProviderEnabled(LocationManager.GPS_PROVIDER) ->
                            LocationManager.GPS_PROVIDER
                        else -> null
                    }
                    if (provider != null) {
                        if (android.os.Build.VERSION.SDK_INT >= 30) {
                            manager.getCurrentLocation(
                                provider,
                                null,
                                ContextCompat.getMainExecutor(context),
                            ) { fresh -> vm.setLocation(fresh) }
                        } else {
                            @Suppress("DEPRECATION")
                            manager.requestSingleUpdate(
                                provider,
                                { fresh -> vm.setLocation(fresh) },
                                null,
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                // Location is best-effort; UI shows the unavailable state.
            }
        }
        val permissionLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions(),
        ) { grants ->
            hasLocationPermission = grants.values.any { it }
            if (hasLocationPermission) refreshLocation()
        }
        LaunchedEffect(hasLocationPermission) {
            if (hasLocationPermission) refreshLocation()
        }
        fun requestLocation() {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                ),
            )
        }

        BackHandler(
            enabled = destRouteKey != null || destStopId != null || destPage != null,
        ) { clearDestination() }

        Column(
            Modifier
                .fillMaxSize()
                .background(palette.bg),
        ) {
            val destinationOpen = destRouteKey != null || destStopId != null ||
                destPage != null
            if (destinationOpen) {
                // Secondary pages go straight to their own back button +
                // title header; no brand top bar above them.
                Spacer(Modifier.statusBarsPadding().height(6.dp))
            } else {
                TopBar(onSettings = { destPage = "settings" })
            }
            Box(Modifier.weight(1f)) {
                when (val state = dbState) {
                    is DbState.Loading -> Box(
                        Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        LoadingState(stringResource(R.string.loading_data))
                    }
                    is DbState.Failed -> Column(
                        Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Spacer(Modifier.height(48.dp))
                        AppCard(modifier = Modifier.fillMaxWidth()) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    stringResource(R.string.load_failed),
                                    color = palette.ink,
                                    fontSize = 14.sp,
                                    lineHeight = 20.sp,
                                )
                                Box(
                                    modifier = Modifier
                                        .padding(top = 14.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(palette.accent)
                                        .pressScaleClickable { vm.loadDatabase(forceRefresh = true) }
                                        .padding(horizontal = 18.dp, vertical = 10.dp),
                                ) {
                                    Text(
                                        stringResource(R.string.retry),
                                        color = Color.White,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }
                    is DbState.Ready -> {
                        val db = state.db
                        val openRoute: (RouteEntry, String, Int) -> Unit = { route, co, seq ->
                            destRouteKey = route.key
                            destCo = co
                            destSeq = seq
                            destStopId = null
                        }
                        val destRoute = destRouteKey?.let { db.routeByKey[it] }
                        val destStop = remember(db, destStopId) {
                            destStopId?.let { id -> db.mergedStops.firstOrNull { it.id == id } }
                        }
                        val destination: Destination? = when {
                            destRoute != null ->
                                Destination.RouteDetail(destRoute, destCo, destSeq)
                            destStop != null -> Destination.StopDetail(destStop)
                            destPage == "notice" -> Destination.Notice
                            destPage == "collections" -> Destination.Collections
                            destPage == "settings" -> Destination.Settings
                            destPage == "donate" -> Destination.Donate
                            else -> null
                        }
                        val destinationSlidePx =
                            with(LocalDensity.current) { 24.dp.roundToPx() }
                        val tabSlidePx =
                            with(LocalDensity.current) { 16.dp.roundToPx() }
                        AnimatedContent(
                            targetState = destination ?: tab,
                            modifier = Modifier.fillMaxSize(),
                            transitionSpec = {
                                // Pages paint an opaque background (see
                                // below), so the incoming page can slide
                                // over the outgoing one. Fading the old
                                // page out faster than the new one fades
                                // in over transparent pages dipped the
                                // whole screen brightness mid-switch,
                                // which read as a flash.
                                if (targetState is Destination) {
                                    slideInHorizontally(tween(220)) {
                                        destinationSlidePx
                                    } togetherWith fadeOut(tween(220))
                                } else {
                                    (slideInVertically(tween(200)) {
                                        tabSlidePx
                                    } + fadeIn(tween(200))) togetherWith
                                        fadeOut(tween(200))
                                }
                            },
                            contentKey = { state ->
                                when (state) {
                                    is Destination.RouteDetail ->
                                        "route:${state.route.key}:${state.co}:${state.seq}"
                                    is Destination.StopDetail ->
                                        "stop:${state.stop.id}"
                                    is Destination ->
                                        "page:${state::class.simpleName}"
                                    is Tab -> "tab:${state.name}"
                                    else -> state.toString()
                                }
                            },
                            label = "pageSwitch",
                        ) { target ->
                          Box(
                            Modifier
                                .fillMaxSize()
                                .background(palette.bg),
                          ) {
                            when (target) {
                                is Destination.RouteDetail -> RouteDetailScreen(
                                    vm = vm,
                                    db = db,
                                    lang = lang,
                                    route = target.route,
                                    co = target.co,
                                    highlightSeq = target.seq,
                                    onBack = { clearDestination() },
                                    onOpenRoute = openRoute,
                                )
                                is Destination.StopDetail -> StopDetailScreen(
                                    vm = vm,
                                    db = db,
                                    lang = lang,
                                    stop = target.stop,
                                    onBack = { clearDestination() },
                                    onOpenRoute = openRoute,
                                )
                                Destination.Notice -> NoticeScreen(
                                    vm = vm,
                                    lang = lang,
                                    onBack = { clearDestination() },
                                )
                                Destination.Settings -> SettingsScreen(
                                    vm,
                                    onLanguageChanged,
                                    onBack = { clearDestination() },
                                    onOpenNotices = { destPage = "notice" },
                                    onOpenCollections = { destPage = "collections" },
                                    onOpenDonate = { destPage = "donate" },
                                )
                                Destination.Donate -> DonateScreen(
                                    onBack = { destPage = "settings" },
                                )
                                Destination.Collections -> CollectionsScreen(
                                    vm = vm,
                                    db = db,
                                    lang = lang,
                                    onBack = { clearDestination() },
                                    onOpenRoute = openRoute,
                                )
                                    is Tab -> when (target) {
                                    Tab.HOME -> HomeScreen(
                                        vm = vm,
                                        db = db,
                                        lang = lang,
                                        location = location,
                                        hasLocationPermission = hasLocationPermission,
                                        onRequestLocation = { requestLocation() },
                                        onOpenRoute = openRoute,
                                        onOpenStop = { destStopId = it.id; destRouteKey = null },
                                        onOpenNotices = { destPage = "notice" },
                                    )
                                    Tab.FAVORITES -> FavoritesScreen(
                                        vm = vm,
                                        db = db,
                                        lang = lang,
                                        onOpenRoute = openRoute,
                                        onOpenStop = { destStopId = it.id; destRouteKey = null },
                                        onOpenCollections = { destPage = "collections" },
                                        onGoStops = { tabName = Tab.STOPS.name },
                                        onGoSearch = { tabName = Tab.SEARCH.name },
                                    )
                                    Tab.SEARCH -> SearchScreen(vm, db, lang, openRoute)
                                    Tab.STOPS -> StopsScreen(
                                        db = db,
                                        lang = lang,
                                        location = location,
                                        hasLocationPermission = hasLocationPermission,
                                        onRequestLocation = { requestLocation() },
                                        onOpenStop = { destStopId = it.id; destRouteKey = null },
                                    )
                                    Tab.PLAN -> PlanScreen(
                                        vm = vm,
                                        db = db,
                                        lang = lang,
                                        location = location,
                                        onRefreshLocation = { refreshLocation() },
                                        onOpenRoute = openRoute,
                                    )
                                }
                                else -> Unit
                            }
                          }
                        }
                    }
                }
            }
            val readyDb = (dbState as? DbState.Ready)?.db
            if (readyDb != null) {
                PinnedEtasBar(vm = vm, db = readyDb, lang = lang) { route, co, seq ->
                    destRouteKey = route.key
                    destCo = co
                    destSeq = seq
                    destStopId = null
                    destPage = null
                }
            }
            BottomNav(
                tab = tab,
                destinationOpen = destRouteKey != null || destStopId != null ||
                    destPage != null,
                onSelect = {
                    tabName = it.name
                    clearDestination()
                },
            )
        }
    }
}

@Composable
private fun TopBar(onSettings: () -> Unit) {
    val palette = LocalPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(palette.accent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                AppIcons.Bus,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(23.dp),
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.app_name),
                color = palette.ink,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                stringResource(R.string.app_subtitle),
                color = palette.sub,
                fontSize = 12.sp,
            )
        }
        // Settings entry: white circular gear button at the top-right.
        // Language switching lives in Settings only.
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(palette.card)
                .pressScaleClickable { onSettings() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                AppIcons.Settings,
                contentDescription = stringResource(R.string.tab_settings),
                tint = palette.ink,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun BottomNav(tab: Tab, destinationOpen: Boolean, onSelect: (Tab) -> Unit) {
    val palette = LocalPalette.current
    Column(Modifier.background(palette.card)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(palette.line),
        )
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 6.dp, vertical = 8.dp),
        ) {
            val tabWidth = maxWidth / Tab.entries.size
            val selectedIndex = Tab.entries.indexOf(tab)
            // Sliding accent-soft capsule behind the selected tab icon.
            val indicatorX by animateDpAsState(
                targetValue = tabWidth * selectedIndex + (tabWidth - 52.dp) / 2,
                animationSpec = tween(durationMillis = 250),
                label = "navIndicatorX",
            )
            val indicatorAlpha by animateFloatAsState(
                targetValue = if (destinationOpen) 0f else 1f,
                animationSpec = tween(durationMillis = 200),
                label = "navIndicatorAlpha",
            )
            Box(
                Modifier
                    .offset(x = indicatorX, y = 4.dp)
                    .width(52.dp)
                    .height(32.dp)
                    .graphicsLayer { alpha = indicatorAlpha }
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.accentSoft),
            )
            Row(Modifier.fillMaxWidth()) {
                Tab.entries.forEach { item ->
                    val selected = item == tab && !destinationOpen
                    val tint by animateColorAsState(
                        targetValue = if (selected) palette.accent else palette.sub,
                        animationSpec = tween(durationMillis = 200),
                        label = "navTint",
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .pressScaleClickable { onSelect(item) }
                            .padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier.height(32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                item.icon,
                                contentDescription = stringResource(item.labelRes),
                                tint = tint,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            stringResource(item.labelRes),
                            color = tint,
                            fontSize = 10.sp,
                            fontWeight = if (selected) {
                                FontWeight.Bold
                            } else {
                                FontWeight.Normal
                            },
                        )
                    }
                }
            }
        }
    }
}

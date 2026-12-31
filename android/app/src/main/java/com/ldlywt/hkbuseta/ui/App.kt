package com.ldlywt.hkbuseta.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.ldlywt.hkbuseta.DbState
import com.ldlywt.hkbuseta.MainViewModel
import com.ldlywt.hkbuseta.R
import com.ldlywt.hkbuseta.data.MergedStop
import com.ldlywt.hkbuseta.data.RouteEntry
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.haze
import dev.chrisbanes.haze.hazeChild
import kotlinx.coroutines.launch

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

// ---- Liquid-glass floating bottom nav geometry (shared by every page) ----
// The capsule floats above the content: lists scroll underneath it (and
// show through the glass), so every scrollable page reserves this much
// bottom content padding to keep its last item clear of the capsule.
val GlassNavHeight = 64.dp
val GlassNavBottomMargin = 12.dp
val GlassNavHorizontalMargin = 20.dp

/** Bottom content padding for scrollable pages: nav-bar inset + capsule + gap. */
@Composable
fun glassNavBottomContentPadding() =
    WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() +
        GlassNavBottomMargin + GlassNavHeight + 16.dp

/** Bottom offset for floating bars (pinned ETAs, snackbar) above the capsule. */
@Composable
fun glassNavOverlayBottomPadding() =
    WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() +
        GlassNavBottomMargin + GlassNavHeight + 12.dp

sealed interface Destination {
    data class RouteDetail(val route: RouteEntry, val co: String, val seq: Int) : Destination
    data class StopDetail(val stop: MergedStop) : Destination
    data object Notice : Destination
    data object Settings : Destination
    data object Donate : Destination
    data object About : Destination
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
        val appScope = rememberCoroutineScope()
        // Location lives in the ViewModel: refreshLocationFresh forces
        // a live fix (GPS + network) instead of trusting last-known,
        // which pinned "nearby" to wherever the app last ran. The old
        // code here only read last-known and asked for one update when
        // it was >5 min old, and pull-to-refresh never called it at all.
        fun refreshLocation(forceFresh: Boolean = false) {
            if (!hasLocationPermission) return
            appScope.launch { vm.refreshLocationFresh(forceFresh = forceFresh) }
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
        // Coming back to the app (or back to the home tab) after
        // walking somewhere: if the fix is over a minute old, take a
        // fresh one automatically instead of showing the old district.
        val lifecycleOwner = LocalLifecycleOwner.current
        DisposableEffect(lifecycleOwner, hasLocationPermission) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME &&
                    hasLocationPermission && vm.locationIsStale()
                ) {
                    refreshLocation(forceFresh = true)
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }
        LaunchedEffect(tab, hasLocationPermission) {
            if (tab == Tab.HOME && hasLocationPermission && vm.locationIsStale()) {
                refreshLocation(forceFresh = true)
            }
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
        ) {
            // About/Donate are stacked on Settings; step back one level
            // instead of dropping straight to the tab underneath.
            when (destPage) {
                "donate" -> destPage = "about"
                "about" -> destPage = "settings"
                else -> clearDestination()
            }
        }

        // The glass capsule floats over the content (see BottomNav), so
        // the page column is the Haze blur source and the capsule is an
        // overlay sibling drawn on top of it.
        val hazeState = remember { HazeState() }
        Box(
            Modifier
                .fillMaxSize()
                .background(palette.bg),
        ) {
        Column(
            Modifier
                .fillMaxSize()
                .haze(hazeState),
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
                            destPage == "settings" -> Destination.Settings
                            destPage == "donate" -> Destination.Donate
                            destPage == "about" -> Destination.About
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
                                // over the outgoing one. No alpha fades:
                                // fading either page makes map pages
                                // (GL texture) pop against the fading
                                // Compose layer and dips overall
                                // brightness mid-switch, which read as
                                // a screen flash when opening the stops
                                // tab / stop detail / route detail.
                                // Both pages stay fully opaque and only
                                // slide.
                                if (targetState is Destination) {
                                    slideInHorizontally(tween(220)) {
                                        destinationSlidePx
                                    } togetherWith
                                        slideOutHorizontally(tween(220)) {
                                            -destinationSlidePx
                                        }
                                } else {
                                    slideInVertically(tween(200)) {
                                        tabSlidePx
                                    } togetherWith
                                        slideOutVertically(tween(200)) {
                                            -tabSlidePx
                                        }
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
                                    onOpenAbout = { destPage = "about" },
                                )
                                Destination.About -> AboutScreen(
                                    onBack = { destPage = "settings" },
                                    onOpenDonate = { destPage = "donate" },
                                )
                                Destination.Donate -> DonateScreen(
                                    onBack = { destPage = "about" },
                                )
                                    is Tab -> when (target) {
                                    Tab.HOME -> HomeScreen(
                                        vm = vm,
                                        db = db,
                                        lang = lang,
                                        location = location,
                                        hasLocationPermission = hasLocationPermission,
                                        onRequestLocation = { requestLocation() },
                                        onRefreshLocation = {
                                            vm.refreshLocationFresh(forceFresh = true)
                                        },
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
                                        onRefreshLocation = {
                                            refreshLocation(forceFresh = true)
                                        },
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
                // Sits in the layout flow above the floating capsule:
                // its bottom padding clears the capsule, and the page
                // area above shrinks instead of hiding behind it.
                PinnedEtasBar(
                    vm = vm,
                    db = readyDb,
                    lang = lang,
                    modifier = Modifier.padding(
                        bottom = glassNavOverlayBottomPadding(),
                    ),
                ) { route, co, seq ->
                    destRouteKey = route.key
                    destCo = co
                    destSeq = seq
                    destStopId = null
                    destPage = null
                }
            }
        }
        BottomNav(
            tab = tab,
            destinationOpen = destRouteKey != null || destStopId != null ||
                destPage != null,
            hazeState = hazeState,
            modifier = Modifier.align(Alignment.BottomCenter),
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

/**
 * Liquid-glass floating capsule bottom nav (confirmed design): five
 * icon-only tabs, no labels (the tab strings stay as the icons'
 * contentDescriptions for accessibility), a soft accent indicator that
 * springs between tabs, translucent frosted glass over the scrolling
 * content with a top inner highlight, hairline border and soft shadow.
 *
 * Blur comes from Haze: the page column is the haze source, this capsule
 * is the haze child. On API 32+ the content underneath is really blurred
 * (RenderEffect); on API 26-31 Haze falls back to a translucent scrim
 * (fallbackTint), so the capsule stays readable without blur. Dark mode
 * and the five accent colours flow through [LocalPalette] as before.
 * Secondary pages keep the existing rule: the capsule stays visible with
 * no tab selected.
 */
@Composable
private fun BottomNav(
    tab: Tab,
    destinationOpen: Boolean,
    hazeState: HazeState,
    modifier: Modifier = Modifier,
    onSelect: (Tab) -> Unit,
) {
    val palette = LocalPalette.current
    val shape = RoundedCornerShape(999.dp)
    val navBarInset =
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .padding(
                start = GlassNavHorizontalMargin,
                end = GlassNavHorizontalMargin,
                bottom = navBarInset + GlassNavBottomMargin,
            )
            .height(GlassNavHeight)
            .shadow(
                elevation = 18.dp,
                shape = shape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = if (palette.dark) 0.55f else 0.22f),
                spotColor = Color.Black.copy(alpha = if (palette.dark) 0.55f else 0.22f),
            )
            .clip(shape)
            .hazeChild(
                state = hazeState,
                style = HazeStyle(
                    backgroundColor = palette.bg,
                    tint = HazeTint(
                        palette.card.copy(alpha = if (palette.dark) 0.52f else 0.48f),
                    ),
                    blurRadius = 24.dp,
                    noiseFactor = 0.05f,
                    // No-blur fallback (API 26-31): near-opaque glass so
                    // icons stay readable over any content.
                    fallbackTint = HazeTint(
                        palette.card.copy(alpha = if (palette.dark) 0.90f else 0.88f),
                    ),
                ),
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (palette.dark) 0.28f else 0.75f),
                        Color.White.copy(alpha = if (palette.dark) 0.08f else 0.25f),
                        palette.line.copy(alpha = 0.45f),
                    ),
                ),
                shape = shape,
            )
            .padding(6.dp),
    ) {
        // Liquid top highlight: a soft sheen fading down from the top
        // edge, drawn under the indicator and icons.
        Box(
            Modifier
                .fillMaxSize()
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(
                                alpha = if (palette.dark) 0.10f else 0.28f,
                            ),
                            Color.Transparent,
                        ),
                        endY = 90f,
                    ),
                ),
        )
        val tabWidth = maxWidth / Tab.entries.size
        val selectedIndex = Tab.entries.indexOf(tab)
        // Elastic sliding indicator: spring with a slight overshoot so
        // it settles like liquid instead of stopping dead.
        val indicatorX by animateDpAsState(
            targetValue = tabWidth * selectedIndex,
            animationSpec = spring(dampingRatio = 0.72f, stiffness = 380f),
            label = "navIndicatorX",
        )
        val indicatorAlpha by animateFloatAsState(
            targetValue = if (destinationOpen) 0f else 1f,
            animationSpec = tween(durationMillis = 200),
            label = "navIndicatorAlpha",
        )
        Box(
            Modifier
                .offset(x = indicatorX)
                .width(tabWidth)
                .fillMaxHeight()
                .graphicsLayer { alpha = indicatorAlpha }
                .clip(RoundedCornerShape(999.dp))
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            palette.accent.copy(
                                alpha = if (palette.dark) 0.34f else 0.20f,
                            ),
                            palette.accent.copy(
                                alpha = if (palette.dark) 0.22f else 0.12f,
                            ),
                        ),
                    ),
                )
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(
                                alpha = if (palette.dark) 0.22f else 0.55f,
                            ),
                            palette.accent.copy(alpha = 0.18f),
                        ),
                    ),
                    shape = RoundedCornerShape(999.dp),
                ),
        )
        Row(Modifier.fillMaxSize()) {
            Tab.entries.forEach { item ->
                val selected = item == tab && !destinationOpen
                val tint by animateColorAsState(
                    targetValue = if (selected) palette.accent else palette.sub,
                    animationSpec = tween(durationMillis = 200),
                    label = "navTint",
                )
                val iconScale by animateFloatAsState(
                    targetValue = if (selected) 1.1f else 1f,
                    animationSpec = spring(dampingRatio = 0.55f, stiffness = 420f),
                    label = "navIconScale",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(999.dp))
                        .semantics {
                            role = Role.Tab
                            this.selected = selected
                        }
                        .pressScaleClickable { onSelect(item) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        item.icon,
                        // Icon-only nav: the localised tab name stays as
                        // the accessibility label in all three languages.
                        contentDescription = stringResource(item.labelRes),
                        tint = tint,
                        modifier = Modifier
                            .size(24.dp)
                            .graphicsLayer {
                                scaleX = iconScale
                                scaleY = iconScale
                            },
                    )
                }
            }
        }
    }
}

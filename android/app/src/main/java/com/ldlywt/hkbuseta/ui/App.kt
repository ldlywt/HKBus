package com.ldlywt.hkbuseta.ui

import android.Manifest
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.ldlywt.hkbuseta.DbState
import com.ldlywt.hkbuseta.MainViewModel
import com.ldlywt.hkbuseta.R
import com.ldlywt.hkbuseta.data.AppLanguage
import com.ldlywt.hkbuseta.data.MergedStop
import com.ldlywt.hkbuseta.data.RouteEntry

enum class Tab(val labelRes: Int, val icon: ImageVector) {
    HOME(R.string.tab_home, AppIcons.Home),
    SEARCH(R.string.tab_search, AppIcons.Search),
    STOPS(R.string.tab_stops, AppIcons.Pin),
    PLAN(R.string.tab_plan, AppIcons.Plan),
    SETTINGS(R.string.tab_settings, AppIcons.Settings),
}

sealed interface Destination {
    data class RouteDetail(val route: RouteEntry, val co: String, val seq: Int) : Destination
    data class StopDetail(val stop: MergedStop) : Destination
}

@Composable
fun HkBusEtaApp(vm: MainViewModel, onLanguageChanged: () -> Unit) {
    val accentIndex by vm.accentIndex.collectAsState()
    val darkMode by vm.darkMode.collectAsState()
    val language by vm.language.collectAsState()

    HkBusEtaTheme(accentIndex = accentIndex, darkMode = darkMode) {
        val palette = LocalPalette.current
        val dbState by vm.dbState.collectAsState()
        val location by vm.location.collectAsState()
        var tab by remember { mutableStateOf(Tab.HOME) }
        var destination by remember { mutableStateOf<Destination?>(null) }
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

        BackHandler(enabled = destination != null) { destination = null }

        Column(
            Modifier
                .fillMaxSize()
                .background(palette.bg),
        ) {
            TopBar(
                language = language,
                onLanguage = { picked ->
                    vm.setLanguage(picked)
                    onLanguageChanged()
                },
            )
            Box(Modifier.weight(1f)) {
                when (val state = dbState) {
                    is DbState.Loading -> LoadingState(stringResource(R.string.loading_data))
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
                                        .clickable { vm.loadDatabase(forceRefresh = true) }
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
                            destination = Destination.RouteDetail(route, co, seq)
                        }
                        when (val dest = destination) {
                            is Destination.RouteDetail -> RouteDetailScreen(
                                vm = vm,
                                db = db,
                                lang = lang,
                                route = dest.route,
                                co = dest.co,
                                highlightSeq = dest.seq,
                                onBack = { destination = null },
                                onOpenRoute = openRoute,
                            )
                            is Destination.StopDetail -> StopDetailScreen(
                                vm = vm,
                                db = db,
                                lang = lang,
                                stop = dest.stop,
                                onBack = { destination = null },
                                onOpenRoute = openRoute,
                            )
                            null -> when (tab) {
                                Tab.HOME -> HomeScreen(
                                    vm = vm,
                                    db = db,
                                    lang = lang,
                                    location = location,
                                    hasLocationPermission = hasLocationPermission,
                                    onRequestLocation = { requestLocation() },
                                    onOpenRoute = openRoute,
                                    onOpenStop = { destination = Destination.StopDetail(it) },
                                )
                                Tab.SEARCH -> SearchScreen(vm, db, lang, openRoute)
                                Tab.STOPS -> StopsScreen(
                                    db = db,
                                    lang = lang,
                                    location = location,
                                    hasLocationPermission = hasLocationPermission,
                                    onRequestLocation = { requestLocation() },
                                    onOpenStop = { destination = Destination.StopDetail(it) },
                                )
                                Tab.PLAN -> PlanScreen(vm, db, lang, openRoute)
                                Tab.SETTINGS -> SettingsScreen(vm, onLanguageChanged)
                            }
                        }
                    }
                }
            }
            BottomNav(
                tab = tab,
                destinationOpen = destination != null,
                onSelect = {
                    tab = it
                    destination = null
                },
            )
        }
    }
}

@Composable
private fun TopBar(language: AppLanguage, onLanguage: (AppLanguage) -> Unit) {
    val palette = LocalPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 10.dp),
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
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.app_name),
                color = palette.ink,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                stringResource(R.string.app_subtitle),
                color = palette.sub,
                fontSize = 12.sp,
            )
        }
        // Language quick switch: 简 / 繁 / EN
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(palette.card)
                .padding(3.dp),
        ) {
            listOf(
                AppLanguage.SIMPLIFIED to "简",
                AppLanguage.TRADITIONAL to "繁",
                AppLanguage.ENGLISH to "EN",
            ).forEach { (value, label) ->
                val selected = language == value
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (selected) palette.accent else Color.Transparent)
                        .clickable { onLanguage(value) }
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                ) {
                    Text(
                        label,
                        color = if (selected) Color.White else palette.sub,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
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
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 8.dp),
        ) {
            Tab.entries.forEach { item ->
                val selected = item == tab && !destinationOpen
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelect(item) }
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        item.icon,
                        contentDescription = stringResource(item.labelRes),
                        tint = if (selected) palette.accent else palette.sub,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        stringResource(item.labelRes),
                        color = if (selected) palette.accent else palette.sub,
                        fontSize = 10.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    )
                }
            }
        }
    }
}

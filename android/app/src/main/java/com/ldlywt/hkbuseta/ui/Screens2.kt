package com.ldlywt.hkbuseta.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import com.ldlywt.hkbuseta.MainViewModel
import com.ldlywt.hkbuseta.R
import com.ldlywt.hkbuseta.data.AddressResult
import com.ldlywt.hkbuseta.data.AppLanguage
import com.ldlywt.hkbuseta.data.BusSortOrder
import com.ldlywt.hkbuseta.data.DataLanguage
import com.ldlywt.hkbuseta.data.DarkMode
import com.ldlywt.hkbuseta.data.EtaFormat
import com.ldlywt.hkbuseta.data.MergedStop
import com.ldlywt.hkbuseta.data.NumPadOrder
import com.ldlywt.hkbuseta.data.Planner
import com.ldlywt.hkbuseta.data.Repository
import com.ldlywt.hkbuseta.data.RouteEntry
import com.ldlywt.hkbuseta.data.destName
import com.ldlywt.hkbuseta.data.displayName
import com.ldlywt.hkbuseta.data.origName
import com.ldlywt.hkbuseta.data.remark
import kotlinx.coroutines.launch

/** A chosen plan endpoint: a stop, an address, or the user's location. */
data class PlanPoint(
    val label: String,
    val lat: Double,
    val lng: Double,
)

@Composable
fun PlanScreen(
    vm: MainViewModel,
    db: Repository.Database,
    lang: DataLanguage,
    location: Location?,
    onRefreshLocation: () -> Unit,
    onOpenRoute: (RouteEntry, String, Int) -> Unit,
) {
    val palette = LocalPalette.current
    val settings by vm.settings.collectAsState()
    val etaCache by vm.etaCache.collectAsState()
    val scope = rememberCoroutineScope()

    var fromLabel by rememberSaveable { mutableStateOf("") }
    var fromLat by rememberSaveable { mutableStateOf<Double?>(null) }
    var fromLng by rememberSaveable { mutableStateOf<Double?>(null) }
    var toLabel by rememberSaveable { mutableStateOf("") }
    var toLat by rememberSaveable { mutableStateOf<Double?>(null) }
    var toLng by rememberSaveable { mutableStateOf<Double?>(null) }
    var pickingFrom by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var plans by remember { mutableStateOf<List<Planner.Plan>?>(null) }
    var planning by remember { mutableStateOf(false) }

    fun runPlan() {
        val fLat = fromLat ?: location?.latitude ?: return
        val fLng = fromLng ?: location?.longitude ?: return
        val tLat = toLat ?: return
        val tLng = toLng ?: return
        planning = true
        plans = null
        scope.launch {
            plans = vm.planJourney(fLat, fLng, tLat, tLng)
            planning = false
        }
    }

    LaunchedEffect(plans) {
        plans?.forEach { plan ->
            plan.legs.forEach { leg ->
                vm.requestEta(leg.route, leg.co, leg.onSeq)
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
    ) {
        item {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    PlanPointRow(
                        label = stringResource(R.string.plan_from),
                        value = fromLabel.ifBlank {
                            if (location != null) {
                                stringResource(R.string.use_my_location)
                            } else {
                                stringResource(R.string.plan_pick_stop)
                            }
                        },
                        accent = true,
                        onClick = { pickingFrom = true },
                    )
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(palette.bg)
                                .clickable {
                                    val tmpLabel = fromLabel
                                    val tmpLat = fromLat
                                    val tmpLng = fromLng
                                    fromLabel = toLabel
                                    fromLat = toLat
                                    fromLng = toLng
                                    toLabel = tmpLabel
                                    toLat = tmpLat
                                    toLng = tmpLng
                                    plans = null
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    AppIcons.Swap,
                                    contentDescription = stringResource(R.string.swap),
                                    tint = palette.accent,
                                    modifier = Modifier.size(14.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    stringResource(R.string.swap),
                                    color = palette.accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                    PlanPointRow(
                        label = stringResource(R.string.plan_to),
                        value = toLabel.ifBlank {
                            stringResource(R.string.plan_pick_stop)
                        },
                        accent = false,
                        onClick = { pickingFrom = false },
                    )
                    Spacer(Modifier.height(14.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.accent)
                            .clickable(enabled = !planning) { runPlan() }
                            .padding(vertical = 13.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (planning) {
                                stringResource(R.string.planning)
                            } else {
                                stringResource(R.string.plan_go2)
                            },
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Text(
                        stringResource(R.string.plan_estimated),
                        color = palette.sub,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }
        when {
            planning -> item { LoadingState(stringResource(R.string.planning)) }
            plans != null && plans!!.isEmpty() -> item {
                EmptyState(stringResource(R.string.plan_no_result))
            }
            plans != null -> {
                items(plans!!, key = { plan ->
                    plan.legs.joinToString(">") {
                        "${it.route.key}:${it.onSeq}-${it.offSeq}"
                    }
                }) { plan ->
                    PlanCard(
                        vm = vm,
                        db = db,
                        lang = lang,
                        plan = plan,
                        etaFormat = settings.etaFormat,
                        onOpenRoute = onOpenRoute,
                    )
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }

    if (pickingFrom != null) {
        PlanPointPickerDialog(
            vm = vm,
            db = db,
            lang = lang,
            location = location,
            onRefreshLocation = onRefreshLocation,
            onDismiss = { pickingFrom = null },
            onPick = { point ->
                if (pickingFrom == true) {
                    fromLabel = point.label
                    fromLat = point.lat
                    fromLng = point.lng
                } else {
                    toLabel = point.label
                    toLat = point.lat
                    toLng = point.lng
                }
                pickingFrom = null
                plans = null
            },
        )
    }
}

@Composable
private fun PlanPointRow(
    label: String,
    value: String,
    accent: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(if (accent) palette.accent else palette.sub),
        )
        Spacer(Modifier.width(12.dp))
        Column {
            Text(label, color = palette.sub, fontSize = 11.sp)
            Text(
                value,
                color = palette.ink,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PlanCard(
    vm: MainViewModel,
    db: Repository.Database,
    lang: DataLanguage,
    plan: Planner.Plan,
    etaFormat: EtaFormat,
    onOpenRoute: (RouteEntry, String, Int) -> Unit,
) {
    val palette = LocalPalette.current
    val etaCache by vm.etaCache.collectAsState()
    AppCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp),
    ) {
        Column {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.plan_total_min, plan.totalMinutes),
                    color = palette.ink,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PlanTag(
                        if (plan.transfers == 0) {
                            stringResource(R.string.plan_direct)
                        } else {
                            stringResource(R.string.plan_transfer, plan.transfers)
                        },
                    )
                    PlanTag(stringResource(R.string.plan_walk, plan.walkMeters))
                    plan.totalFare?.let {
                        PlanTag(stringResource(R.string.plan_fare_total, it))
                    }
                }
            }
            plan.legs.forEachIndexed { index, leg ->
                Spacer(Modifier.height(12.dp))
                if (index > 0) {
                    Text(
                        "⇄ ${leg.onStop.displayName(lang)}",
                        color = palette.sub,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                }
                val etaState = etaCache[vm.etaKey(leg.route, leg.co, leg.onSeq)]
                RouteCard(
                    route = leg.route,
                    lang = lang,
                    etaState = etaState,
                    stopName = leg.onStop.displayName(lang),
                    onClick = { onOpenRoute(leg.route, leg.co, leg.onSeq) },
                    etaFormat = etaFormat,
                )
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        "${leg.onStop.displayName(lang)} → " +
                            leg.offStop.displayName(lang),
                        color = palette.sub,
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        stringResource(R.string.plan_stops_away, leg.stopsAway) +
                            " · " + stringResource(
                                R.string.plan_total_min,
                                leg.rideMinutes,
                            ) + (leg.fare?.let { " · $$it" } ?: ""),
                        color = palette.sub,
                        fontSize = 12.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun PlanTag(text: String) {
    val palette = LocalPalette.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(palette.bg)
            .padding(horizontal = 9.dp, vertical = 4.dp),
    ) {
        Text(text, color = palette.sub, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Pick a plan endpoint: my location, a stop, or an address (map.gov.hk). */
@Composable
fun PlanPointPickerDialog(
    vm: MainViewModel,
    db: Repository.Database,
    lang: DataLanguage,
    location: Location?,
    onRefreshLocation: () -> Unit,
    onDismiss: () -> Unit,
    onPick: (PlanPoint) -> Unit,
) {
    val palette = LocalPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val myLocationLabel = stringResource(R.string.use_my_location)
    val permissionDeniedText = stringResource(R.string.location_permission_denied)
    val locationFailedText = stringResource(R.string.location_failed)
    // True after tapping "Use my location" while no fix is available yet:
    // pick automatically once a location arrives, toast if it never does.
    var pendingMyLocation by remember { mutableStateOf(false) }

    fun pickMyLocation(loc: Location) {
        pendingMyLocation = false
        onPick(PlanPoint(myLocationLabel, loc.latitude, loc.longitude))
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        if (grants.values.any { it }) {
            onRefreshLocation()
        } else {
            pendingMyLocation = false
            Toast.makeText(context, permissionDeniedText, Toast.LENGTH_LONG).show()
        }
    }

    fun onUseMyLocation() {
        val loc = location
        if (loc != null) {
            pickMyLocation(loc)
            return
        }
        pendingMyLocation = true
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            onRefreshLocation()
        } else {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                ),
            )
        }
    }

    LaunchedEffect(location, pendingMyLocation) {
        if (pendingMyLocation && location != null) pickMyLocation(location)
    }
    LaunchedEffect(pendingMyLocation) {
        if (pendingMyLocation) {
            kotlinx.coroutines.delay(10_000)
            if (pendingMyLocation) {
                pendingMyLocation = false
                Toast.makeText(context, locationFailedText, Toast.LENGTH_LONG).show()
            }
        }
    }
    var query by rememberSaveable { mutableStateOf("") }
    var addresses by remember { mutableStateOf<List<AddressResult>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }

    val stopResults = remember(db, query) {
        val q = query.trim()
        if (q.isEmpty()) {
            emptyList()
        } else {
            val qLower = q.lowercase()
            db.mergedStops.filter { stop ->
                stop.nameZh.contains(q) || stop.nameZhHans.contains(q) ||
                    stop.nameEnLower.contains(qLower)
            }.take(30)
        }
    }

    LaunchedEffect(query) {
        if (query.trim().length >= 2) {
            searching = true
            addresses = vm.searchAddress(query.trim())
            searching = false
        } else {
            addresses = emptyList()
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(palette.bg)
                .padding(16.dp),
        ) {
            Column {
                Text(
                    stringResource(R.string.plan_pick_stop),
                    color = palette.ink,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(12.dp))
                SearchField(
                    value = query,
                    onValueChange = { query = it },
                    hint = stringResource(R.string.address_search_hint),
                )
                Spacer(Modifier.height(10.dp))
                AppCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onUseMyLocation() },
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "◎ ${stringResource(R.string.use_my_location)}",
                            color = palette.accent,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        if (pendingMyLocation) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = palette.accent,
                                strokeWidth = 2.dp,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                stringResource(R.string.locating),
                                color = palette.sub,
                                fontSize = 12.sp,
                            )
                        }
                    }
                }
                if (searching) {
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = palette.accent,
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            stringResource(R.string.searching),
                            color = palette.sub,
                            fontSize = 12.sp,
                        )
                    }
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(380.dp),
                    contentPadding = PaddingValues(vertical = 10.dp),
                ) {
                    items(addresses, key = { "addr-${it.nameZh}-${it.lat}-${it.lng}" }) {
                        address ->
                        AppCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                            onClick = {
                                onPick(
                                    PlanPoint(
                                        label = address.displayName(lang),
                                        lat = address.lat,
                                        lng = address.lng,
                                    ),
                                )
                            },
                        ) {
                            Column {
                                Text(
                                    address.displayName(lang),
                                    color = palette.ink,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                val sub = if (lang == DataLanguage.ENGLISH) {
                                    address.addressEn
                                } else {
                                    address.addressZh
                                }
                                if (sub.isNotBlank()) {
                                    Text(sub, color = palette.sub, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                    items(stopResults, key = { "stop-${it.id}" }) { stop ->
                        StopRow(
                            stop = stop,
                            lang = lang,
                            routeCount = routesAtStop(db, stop).size,
                            distanceMeters = location?.let {
                                com.ldlywt.hkbuseta.distanceMeters(
                                    it.latitude, it.longitude, stop.lat, stop.lng,
                                )
                            },
                            onClick = {
                                onPick(
                                    PlanPoint(
                                        label = stop.displayName(lang),
                                        lat = stop.lat,
                                        lng = stop.lng,
                                    ),
                                )
                            },
                        )
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.cancel), color = palette.accent)
                }
            }
        }
    }
}

// ------------------------------------------------------------------ settings

@Composable
fun SettingsScreen(
    vm: MainViewModel,
    onLanguageChanged: () -> Unit,
    onBack: () -> Unit = {},
    onOpenNotices: () -> Unit = {},
    onOpenCollections: () -> Unit = {},
    onOpenDonate: () -> Unit = {},
) {
    val palette = LocalPalette.current
    val settings by vm.settings.collectAsState()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var importText by remember { mutableStateOf("") }
    var showImport by remember { mutableStateOf(false) }
    val importDoneText = stringResource(R.string.import_done, 0, 0, 0)
    val importFailedText = stringResource(R.string.import_failed, "")
    val copiedText = stringResource(R.string.copied)
    val dataUpdatedText = stringResource(R.string.data_updated)

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(vm.exportUserData().toByteArray(Charsets.UTF_8))
                    }
                }
                message = copiedText
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val text = runCatching {
                    context.contentResolver.openInputStream(uri)
                        ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                }.getOrNull()
                message = if (text == null) {
                    importFailedText
                } else {
                    runCatching {
                        val summary = vm.importUserData(text)
                        "✓ ${summary.savedStops}/${summary.savedEtas}/" +
                            "${summary.collections}"
                    }.getOrElse { importFailedText + it.message }
                }
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
    ) {
        item {
            // Header with back button: Settings is opened from the gear
            // at the top-right of the home top bar, not a bottom tab.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BackButton(onBack)
                Spacer(Modifier.width(12.dp))
                Text(
                    stringResource(R.string.tab_settings),
                    color = palette.ink,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            SectionTitle(stringResource(R.string.settings_language))
            SegmentedControl(
                options = listOf(
                    AppLanguage.SYSTEM to stringResource(R.string.lang_system),
                    AppLanguage.SIMPLIFIED to stringResource(R.string.lang_sc),
                    AppLanguage.TRADITIONAL to stringResource(R.string.lang_tc),
                    AppLanguage.ENGLISH to stringResource(R.string.lang_en),
                ),
                selected = settings.language,
                onSelect = { picked ->
                    vm.setLanguage(picked)
                    onLanguageChanged()
                },
            )
            SectionTitle(stringResource(R.string.settings_theme))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AppColors.Accents.forEachIndexed { index, color ->
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(color)
                            .then(
                                if (index == settings.accentIndex) {
                                    Modifier.border(3.dp, palette.ink, CircleShape)
                                } else {
                                    Modifier
                                },
                            )
                            .clickable { vm.setAccent(index) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (index == settings.accentIndex) {
                            Icon(
                                AppIcons.Check,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
            SectionTitle(stringResource(R.string.settings_dark))
            SegmentedControl(
                options = listOf(
                    DarkMode.SYSTEM to stringResource(R.string.dark_system),
                    DarkMode.LIGHT to stringResource(R.string.dark_light),
                    DarkMode.DARK to stringResource(R.string.dark_dark),
                ),
                selected = settings.darkMode,
                onSelect = { vm.setDarkMode(it) },
            )
            SectionTitle(stringResource(R.string.settings_eta_format))
            SegmentedControl(
                options = listOf(
                    EtaFormat.DIFF to stringResource(R.string.eta_diff),
                    EtaFormat.EXACT to stringResource(R.string.eta_exact),
                    EtaFormat.MIXED to stringResource(R.string.eta_mixed),
                ),
                selected = settings.etaFormat,
                onSelect = { vm.setEtaFormat(it) },
            )
            SectionTitle(stringResource(R.string.settings_refresh))
            SegmentedControl(
                options = listOf(
                    0L to stringResource(R.string.refresh_off),
                    15_000L to stringResource(R.string.refresh_sec, 15),
                    30_000L to stringResource(R.string.refresh_sec, 30),
                    60_000L to stringResource(R.string.refresh_sec, 60),
                ),
                selected = settings.refreshIntervalMs,
                onSelect = { vm.setRefreshInterval(it) },
            )
            Spacer(Modifier.height(16.dp))
            AppCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    SettingSwitchRow(
                        title = stringResource(R.string.settings_energy),
                        subtitle = stringResource(R.string.settings_energy_sub),
                        checked = settings.energyMode,
                        onCheckedChange = { vm.setEnergyMode(it) },
                    )
                    DividerLine()
                    SettingSwitchRow(
                        title = stringResource(R.string.settings_platform),
                        subtitle = stringResource(R.string.settings_platform_sub),
                        checked = settings.platformMode,
                        onCheckedChange = { vm.setPlatformMode(it) },
                    )
                    DividerLine()
                    SettingSwitchRow(
                        title = stringResource(R.string.settings_annotate),
                        subtitle = null,
                        checked = settings.annotateScheduled,
                        onCheckedChange = { vm.setAnnotateScheduled(it) },
                    )
                    DividerLine()
                    SettingSwitchRow(
                        title = stringResource(R.string.settings_route_filter),
                        subtitle = null,
                        checked = settings.isRouteFilter,
                        onCheckedChange = { vm.setRouteFilter(it) },
                    )
                    DividerLine()
                    SettingSwitchRow(
                        title = stringResource(R.string.settings_recent),
                        subtitle = null,
                        checked = settings.isRecentSearchShown,
                        onCheckedChange = { vm.setRecentSearchShown(it) },
                    )
                }
            }
            SectionTitle(stringResource(R.string.settings_numpad))
            SegmentedControl(
                options = listOf(
                    NumPadOrder.ORDER_123 to "123456789",
                    NumPadOrder.ORDER_789 to "789456123",
                ),
                selected = settings.numPadOrder,
                onSelect = { vm.setNumPadOrder(it) },
            )
            SectionTitle(stringResource(R.string.settings_sort))
            SegmentedControl(
                options = listOf(
                    BusSortOrder.KMB_FIRST to stringResource(R.string.kmb_first),
                    BusSortOrder.CTB_FIRST to stringResource(R.string.ctb_first),
                ),
                selected = settings.busSortOrder,
                onSelect = { vm.setBusSortOrder(it) },
            )
            SectionTitle(
                stringResource(R.string.settings_font),
                settings.fontSize.toString(),
            )
            Slider(
                value = settings.fontSize.toFloat(),
                onValueChange = { vm.setFontSize(it.toInt()) },
                valueRange = 12f..20f,
                steps = 7,
            )
            SectionTitle(stringResource(R.string.settings_range))
            SegmentedControl(
                options = listOf(
                    100 to "100 m",
                    200 to "200 m",
                    400 to "400 m",
                    800 to "800 m",
                ),
                selected = settings.searchRange,
                onSelect = { vm.setSearchRange(it) },
            )
            SectionTitle(stringResource(R.string.settings_vibrate))
            SegmentedControl(
                options = listOf(
                    0 to stringResource(R.string.refresh_off),
                    1 to "1",
                    2 to "2",
                ),
                selected = settings.vibrateDuration,
                onSelect = { vm.setVibrateDuration(it) },
            )
            Spacer(Modifier.height(16.dp))
            AppCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    SettingActionRow(
                        title = stringResource(R.string.collections),
                        onClick = onOpenCollections,
                    )
                    DividerLine()
                    SettingActionRow(
                        title = stringResource(R.string.notices),
                        onClick = onOpenNotices,
                    )
                    DividerLine()
                    SettingActionRow(
                        title = stringResource(R.string.update_data),
                        onClick = {
                            vm.loadDatabase(forceRefresh = true)
                            message = dataUpdatedText
                        },
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            AppCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    SettingActionRow(
                        title = stringResource(R.string.export_copy),
                        onClick = {
                            clipboard.setText(AnnotatedString(vm.exportUserData()))
                            message = copiedText
                        },
                    )
                    DividerLine()
                    SettingActionRow(
                        title = stringResource(R.string.export_file),
                        onClick = { exportLauncher.launch("hkbus-export.json") },
                    )
                    DividerLine()
                    SettingActionRow(
                        title = stringResource(R.string.import_file),
                        onClick = {
                            importLauncher.launch(arrayOf("application/json", "text/plain"))
                        },
                    )
                    DividerLine()
                    SettingActionRow(
                        title = stringResource(R.string.import_paste),
                        onClick = { showImport = true },
                    )
                }
            }
            if (message != null) {
                Spacer(Modifier.height(12.dp))
                Text(message!!, color = palette.accent, fontSize = 13.sp)
            }
            SectionTitle(stringResource(R.string.donate_title))
            AppCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenDonate() }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(palette.accentSoft),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            AppIcons.Star,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.donate_title),
                            color = palette.ink,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            stringResource(R.string.donate_entry_sub),
                            color = palette.sub,
                            fontSize = 12.sp,
                        )
                    }
                    Text("›", color = palette.sub, fontSize = 18.sp)
                }
            }
            SectionTitle(stringResource(R.string.about))
            AppCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    stringResource(R.string.about_body),
                    color = palette.sub,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showImport) {
        AlertDialog(
            onDismissRequest = { showImport = false },
            title = { Text(stringResource(R.string.data_import)) },
            text = {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.bg)
                        .padding(12.dp),
                ) {
                    BasicTextField(
                        value = importText,
                        onValueChange = { importText = it },
                        textStyle = TextStyle(color = palette.ink, fontSize = 12.sp),
                        cursorBrush = SolidColor(palette.accent),
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        message = runCatching {
                            val summary = vm.importUserData(importText)
                            "✓ ${summary.savedStops}/${summary.savedEtas}/" +
                                "${summary.collections}"
                        }.getOrElse { importFailedText + it.message }
                        showImport = false
                    },
                ) {
                    Text(stringResource(R.string.confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showImport = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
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
private fun SettingSwitchRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val palette = LocalPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = palette.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            if (subtitle != null) {
                Text(subtitle, color = palette.sub, fontSize = 12.sp)
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingActionRow(title: String, onClick: () -> Unit) {
    val palette = LocalPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            color = palette.ink,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
        Text("›", color = palette.sub, fontSize = 18.sp)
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
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.card)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { (value, label) ->
            val isSelected = value == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isSelected) palette.accent else Color.Transparent)
                    .clickable { onSelect(value) }
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    color = if (isSelected) Color.White else palette.sub,
                    fontSize = 13.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                )
            }
        }
    }
}

// -------------------------------------------------------------- route detail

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
    val collections by vm.collections.collectAsState()
    val etaCache by vm.etaCache.collectAsState()
    val context = LocalContext.current

    var currentCo by rememberSaveable(route.key) {
        mutableStateOf(co.ifBlank { route.primaryCo })
    }
    val stopIds = route.stops[currentCo].orEmpty()
    var dialogSeq by remember { mutableStateOf<Int?>(null) }
    var showTimetable by remember { mutableStateOf(false) }
    var showCollections by remember { mutableStateOf(false) }

    val reverseRoute = remember(db, route) {
        db.routes.firstOrNull { other ->
            other.key != route.key &&
                other.route == route.route &&
                other.serviceType == route.serviceType &&
                other.origEn.equals(route.destEn, ignoreCase = true) &&
                other.destEn.equals(route.origEn, ignoreCase = true)
        }
    }

    val mapPoints = remember(db, route, currentCo, highlightSeq) {
        stopIds.mapIndexedNotNull { index, stopId ->
            db.stopById[stopId]?.let { stop ->
                MapPoint(stop.lat, stop.lng, highlighted = index == highlightSeq)
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BackButton(onBack)
                Spacer(Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .width(72.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.accentSoft)
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        route.route,
                        color = palette.accent,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.to_dest, route.destName(lang)),
                        color = palette.ink,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        listOfNotNull(
                            companyNames(route),
                            route.origName(lang),
                            route.fareFromFirstStop?.let { "$$it" },
                            route.journeyTime?.let {
                                stringResource(R.string.journey_time_min, it)
                            },
                        ).joinToString(" · "),
                        color = palette.sub,
                        fontSize = 12.sp,
                        maxLines = 2,
                    )
                }
                FavoriteStarButton(
                    isFavorite = route.key in favorites,
                    onToggle = { vm.toggleFavorite(route.key) },
                )
            }
            Spacer(Modifier.height(12.dp))
            HkMap(points = mapPoints, drawLine = true)
            Spacer(Modifier.height(12.dp))
            if (route.co.size > 1) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(route.co) { company ->
                        FilterChip(
                            label = companyName(company),
                            selected = company == currentCo,
                            onClick = { currentCo = company },
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        label = stringResource(
                            if (route.key in favorites) {
                                R.string.saved_route
                            } else {
                                R.string.save_route
                            },
                        ),
                        selected = route.key in favorites,
                        onClick = { vm.toggleFavorite(route.key) },
                    )
                }
                item {
                    FilterChip(
                        label = stringResource(R.string.reverse_direction),
                        selected = false,
                        onClick = {
                            reverseRoute?.let {
                                onOpenRoute(it, it.primaryCo, 0)
                            }
                        },
                    )
                }
                item {
                    FilterChip(
                        label = stringResource(R.string.timetable),
                        selected = showTimetable,
                        onClick = { showTimetable = !showTimetable },
                    )
                }
                item {
                    val etaKey = vm.etaKey(route, currentCo, highlightSeq)
                    FilterChip(
                        label = stringResource(
                            if (etaKey in savedEtas) {
                                R.string.saved_eta
                            } else {
                                R.string.save_eta
                            },
                        ),
                        selected = etaKey in savedEtas,
                        onClick = { vm.toggleSavedEta(etaKey) },
                    )
                }
                item {
                    val etaKey = vm.etaKey(route, currentCo, highlightSeq)
                    FilterChip(
                        label = stringResource(
                            if (etaKey in pinnedEtas) {
                                R.string.unpin_eta
                            } else {
                                R.string.pin_eta
                            },
                        ),
                        selected = etaKey in pinnedEtas,
                        onClick = { vm.togglePinnedEta(etaKey) },
                    )
                }
                item {
                    FilterChip(
                        label = stringResource(R.string.add_to_collection),
                        selected = false,
                        onClick = { showCollections = true },
                    )
                }
                item {
                    FilterChip(
                        label = stringResource(R.string.official_site),
                        selected = false,
                        onClick = {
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
                }
                item {
                    FilterChip(
                        label = stringResource(R.string.refresh),
                        selected = false,
                        onClick = {
                            vm.refreshEtas(
                                stopIds.indices.map { Triple(route, currentCo, it) },
                            )
                        },
                    )
                }
            }
            if (showTimetable) {
                Spacer(Modifier.height(12.dp))
                TimetableCard(vm = vm, db = db, route = route)
            }
            Spacer(Modifier.height(6.dp))
        }
        items(stopIds.indices.toList(), key = { it }) { seq ->
            val stopId = stopIds[seq]
            val stop = db.stopById[stopId]
            LaunchedEffect(route.key, currentCo, seq) {
                vm.requestEta(route, currentCo, seq)
            }
            val etaState = etaCache[vm.etaKey(route, currentCo, seq)]
            val etas = (etaState as? com.ldlywt.hkbuseta.data.EtaState.Loaded)
                ?.etas.orEmpty()
            val firstMinutes = rememberMinutesUntil(etas.firstOrNull()?.etaMillis)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { dialogSeq = seq }
                    .padding(vertical = 9.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier
                            .size(if (seq == highlightSeq) 13.dp else 9.dp)
                            .clip(CircleShape)
                            .background(
                                if (seq == highlightSeq) palette.accent else palette.sub,
                            ),
                    )
                    if (seq < stopIds.lastIndex) {
                        Box(
                            Modifier
                                .width(2.dp)
                                .height(26.dp)
                                .background(palette.line),
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        stop?.displayName(lang) ?: stopId,
                        color = palette.ink,
                        fontSize = 14.sp,
                        fontWeight = if (seq == highlightSeq) {
                            FontWeight.Bold
                        } else {
                            FontWeight.Normal
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val subParts = buildList {
                        route.fares?.getOrNull(seq)?.let { add("$$it") }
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
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        etaLabelFor(
                            etas.firstOrNull()?.etaMillis,
                            firstMinutes,
                            settings.etaFormat,
                            settings.annotateScheduled,
                            etas.firstOrNull()?.remark(lang).orEmpty(),
                        ),
                        color = if (firstMinutes != null) palette.accent else palette.sub,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    if (etas.size > 1) {
                        val secondMinutes =
                            rememberMinutesUntil(etas[1].etaMillis)
                        Text(
                            etaLabelFor(
                                etas[1].etaMillis,
                                secondMinutes,
                                settings.etaFormat,
                            ),
                            color = palette.sub,
                            fontSize = 11.sp,
                        )
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }

    if (dialogSeq != null) {
        val seq = dialogSeq!!
        val stopId = stopIds.getOrNull(seq)
        val stop = stopId?.let { db.stopById[it] }
        val etaKey = vm.etaKey(route, currentCo, seq)
        AlertDialog(
            onDismissRequest = { dialogSeq = null },
            title = { Text(stop?.displayName(lang) ?: stringResource(R.string.stop_info)) },
            text = {
                Column {
                    route.fares?.getOrNull(seq)?.let { fare ->
                        Text(
                            "${stringResource(R.string.fare_from_stop)}: $$fare",
                            fontSize = 14.sp,
                        )
                    }
                    route.faresHoliday?.getOrNull(seq)?.let { fare ->
                        Text(
                            "${stringResource(R.string.fare_holiday)}: $$fare",
                            fontSize = 14.sp,
                        )
                    }
                    val etas = (etaCache[etaKey] as?
                        com.ldlywt.hkbuseta.data.EtaState.Loaded)?.etas.orEmpty()
                    etas.take(3).forEach { eta ->
                        val minutes = rememberMinutesUntil(eta.etaMillis)
                        Text(
                            etaLabelFor(
                                eta.etaMillis, minutes, settings.etaFormat,
                                settings.annotateScheduled, eta.remark(lang),
                            ) + if (eta.remark(lang).isNotBlank()) {
                                " · ${eta.remark(lang)}"
                            } else {
                                ""
                            },
                            fontSize = 14.sp,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.toggleSavedEta(etaKey)
                        dialogSeq = null
                    },
                ) {
                    Text(
                        stringResource(
                            if (etaKey in savedEtas) {
                                R.string.saved_eta
                            } else {
                                R.string.save_eta
                            },
                        ),
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { dialogSeq = null }) {
                    Text(stringResource(R.string.close))
                }
            },
        )
    }

    if (showCollections) {
        val etaKey = vm.etaKey(route, currentCo, highlightSeq)
        AlertDialog(
            onDismissRequest = { showCollections = false },
            title = { Text(stringResource(R.string.add_to_collection)) },
            text = {
                Column {
                    FilterChip(
                        label = stringResource(R.string.common_collection),
                        selected = etaKey in savedEtas,
                        onClick = { vm.toggleSavedEta(etaKey) },
                    )
                    Spacer(Modifier.height(8.dp))
                    collections.forEachIndexed { index, collection ->
                        FilterChip(
                            label = collection.name,
                            selected = etaKey in collection.list,
                            onClick = { vm.toggleCollectionEta(index, etaKey) },
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCollections = false }) {
                    Text(stringResource(R.string.confirm))
                }
            },
        )
    }
}

@Composable
private fun TimetableCard(
    vm: MainViewModel,
    db: Repository.Database,
    route: RouteEntry,
) {
    val palette = LocalPalette.current
    val rows = remember(db, route) { vm.repository.timetableRows(db, route) }
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Column {
            Text(
                stringResource(R.string.timetable),
                color = palette.ink,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
            )
            route.journeyTime?.let {
                Text(
                    stringResource(R.string.journey_time_min, it),
                    color = palette.sub,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
            if (rows.isEmpty()) {
                Text(
                    stringResource(R.string.no_timetable),
                    color = palette.sub,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 8.dp),
                )
            } else {
                rows.take(40).forEach { (start, end, headway) ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(start, color = palette.ink, fontSize = 13.sp)
                        Text(
                            when {
                                end != null && headway != null ->
                                    "– $end · " + stringResource(
                                        R.string.headway_min, headway,
                                    )
                                end != null -> "– $end"
                                else -> ""
                            },
                            color = palette.sub,
                            fontSize = 12.sp,
                        )
                    }
                }
            }
        }
    }
}

/** Official operator route page, same URLs as the web RouteOfficialUrlBtn. */
fun officialRouteUrl(route: RouteEntry, co: String, lang: DataLanguage): String {
    val en = lang == DataLanguage.ENGLISH
    return when (co) {
        "ctb" -> "https://mobile.citybus.com.hk/nwp3/?f=1&ds=${route.route}" +
            "&dsmode=1&l=${if (en) 1 else 0}"
        "kmb" -> "https://search.kmb.hk/KMBWebSite/?action=routesearch" +
            "&route=${route.route}&lang=${if (en) "en" else "zh-hk"}"
        "gmb" -> "https://h2-app-rr.hkemobility.gov.hk/ris_page/" +
            "get_gmb_detail.php?lang=${if (en) "EN" else "TC"}" +
            "&route_id=${route.gtfsId ?: ""}"
        "nlb" -> "https://www.nlb.com.hk/${if (en) "en" else "tc"}" +
            "/route?q=${route.route}"
        "lrtfeeder" -> "https://www.mtr.com.hk/${if (en) "en" else "ch"}" +
            "/customer/services/searchBusRouteDetails.php?routeID=${route.route}"
        "lightRail" -> "https://www.mtr.com.hk/${if (en) "en" else "ch"}" +
            "/customer/services/schedule_index.html"
        "mtr" -> "https://www.mtr.com.hk/${if (en) "en" else "ch"}" +
            "/customer/services/train_service_index.html"
        "sunferry" -> "https://www.sunferry.com.hk/"
        "hkkf" -> "https://www.hkkf.com.hk/"
        "fortuneferry" -> "https://www.hongkongwatertaxi.com.hk/"
        else -> ""
    }
}

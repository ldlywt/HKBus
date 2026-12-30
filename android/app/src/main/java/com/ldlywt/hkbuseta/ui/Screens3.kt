package com.ldlywt.hkbuseta.ui

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ldlywt.hkbuseta.MainViewModel
import com.ldlywt.hkbuseta.R
import com.ldlywt.hkbuseta.data.DataLanguage
import com.ldlywt.hkbuseta.data.DaySchedule
import com.ldlywt.hkbuseta.data.EmotionCheckIn
import com.ldlywt.hkbuseta.data.Repository
import com.ldlywt.hkbuseta.data.RouteEntry
import com.ldlywt.hkbuseta.data.destName
import java.time.Instant
import java.time.LocalDateTime

@Composable
fun NoticeScreen(
    vm: MainViewModel,
    lang: DataLanguage,
    onBack: () -> Unit,
) {
    val palette = LocalPalette.current
    val weather by vm.weather.collectAsState()
    val appNotices by vm.appNotices.collectAsState()
    val trafficNews by vm.trafficNews.collectAsState()
    val loading by vm.noticesLoading.collectAsState()
    val context = LocalContext.current

    LaunchedEffect(Unit) { vm.refreshWeatherAndNotices() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BackButton(onBack)
                Spacer(Modifier.width(10.dp))
                Text(
                    stringResource(R.string.notices),
                    color = palette.ink,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(palette.card)
                        .clickable { vm.refreshWeatherAndNotices() }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                ) {
                    Text(
                        stringResource(R.string.refresh),
                        color = palette.accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            if (loading && appNotices.isEmpty() && trafficNews.isEmpty()) {
                LoadingState(stringResource(R.string.loading_data))
            }
            if (weather.isNotEmpty()) {
                SectionTitle(stringResource(R.string.weather_warnings))
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        weather.forEach { warning ->
                            Text(
                                "⚠ ${warning.name}",
                                color = palette.ink,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(vertical = 3.dp),
                            )
                        }
                    }
                }
            }
            SectionTitle(stringResource(R.string.app_notices))
            if (appNotices.isEmpty() && !loading) {
                EmptyState(stringResource(R.string.no_results))
            }
        }
        items(appNotices, key = { it.title + it.date }) { notice ->
            AppCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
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
                    Text(
                        notice.title,
                        color = palette.ink,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (notice.content.isNotBlank()) {
                        Text(
                            notice.content,
                            color = palette.sub,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    if (notice.date.isNotBlank()) {
                        Text(
                            notice.date,
                            color = palette.sub,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
        }
        item {
            SectionTitle(stringResource(R.string.traffic_news))
            if (trafficNews.isEmpty() && !loading) {
                EmptyState(stringResource(R.string.no_results))
            }
        }
        items(trafficNews, key = { it.title + it.date }) { notice ->
            AppCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
            ) {
                Column {
                    Text(
                        notice.title,
                        color = palette.ink,
                        fontSize = 14.sp,
                    )
                    if (notice.content.isNotBlank()) {
                        Text(
                            notice.content,
                            color = palette.sub,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    if (notice.date.isNotBlank()) {
                        Text(
                            notice.date,
                            color = palette.sub,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

/**
 * Emotion page (web EmotionPage): local mood check-in, history chart,
 * and sympathy/support links. Records stay on the device.
 */
@Composable
fun EmotionScreen(
    vm: MainViewModel,
    onBack: () -> Unit,
) {
    val palette = LocalPalette.current
    val checkIns by vm.emotionCheckIns.collectAsState()
    val context = LocalContext.current
    var happiness by remember { mutableStateOf(0) }
    var scene by remember { mutableStateOf("") }
    var gratitude by remember { mutableStateOf("") }
    var gratitudeCount by remember { mutableStateOf(0) }

    val scenes = listOf("Home", "Work", "School", "Transport", "Nature", "Friends")
    val gratitudes = listOf("Family", "Friends", "Health", "Work", "Nature", "Food")

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BackButton(onBack)
                Spacer(Modifier.width(10.dp))
                Text(
                    stringResource(R.string.emotion),
                    color = palette.ink,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.height(12.dp))
            AppCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    Text(
                        stringResource(R.string.emotion_happiness),
                        color = palette.ink,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        (1..5).forEach { value ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (happiness == value) {
                                            palette.accent
                                        } else {
                                            palette.bg
                                        },
                                    )
                                    .clickable { happiness = value }
                                    .padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    listOf("😖", "🙁", "😐", "🙂", "😄")[value - 1],
                                    fontSize = 20.sp,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(
                        stringResource(R.string.emotion_scene),
                        color = palette.ink,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(scenes) { value ->
                            FilterChip(
                                label = value,
                                selected = scene == value,
                                onClick = { scene = value },
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(
                        stringResource(R.string.emotion_gratitude),
                        color = palette.ink,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(gratitudes) { value ->
                            FilterChip(
                                label = value,
                                selected = gratitude == value,
                                onClick = { gratitude = value },
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(
                        stringResource(R.string.emotion_count),
                        color = palette.ink,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        (0..5).forEach { value ->
                            FilterChip(
                                label = value.toString(),
                                selected = gratitudeCount == value,
                                onClick = { gratitudeCount = value },
                            )
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    val complete = happiness > 0 && scene.isNotBlank() &&
                        gratitude.isNotBlank()
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (complete) palette.accent else palette.line,
                            )
                            .clickable(enabled = complete) {
                                vm.addEmotionCheckIn(
                                    EmotionCheckIn(
                                        ts = System.currentTimeMillis(),
                                        happiness = happiness,
                                        moodScene = scene,
                                        gratitudeObj = gratitude,
                                        gratitudeCnt = gratitudeCount,
                                    ),
                                )
                                happiness = 0
                                scene = ""
                                gratitude = ""
                                gratitudeCount = 0
                            }
                            .padding(vertical = 13.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            stringResource(R.string.emotion_submit),
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            SectionTitle(
                stringResource(R.string.emotion_history),
                checkIns.size.toString(),
            )
            if (checkIns.isEmpty()) {
                EmptyState(stringResource(R.string.emotion_empty))
            } else {
                // Simple happiness bar chart of the last 14 check-ins.
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        checkIns.takeLast(14).forEach { record ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    Modifier
                                        .width(14.dp)
                                        .height((record.happiness * 16).dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(palette.accent),
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    record.happiness.toString(),
                                    color = palette.sub,
                                    fontSize = 10.sp,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
        items(checkIns.reversed(), key = { it.ts }) { record ->
            val dateTime = LocalDateTime.ofInstant(
                Instant.ofEpochMilli(record.ts),
                Repository.HK_ZONE,
            )
            AppCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        listOf("😖", "🙁", "😐", "🙂", "😄")
                            .getOrElse(record.happiness - 1) { "😐" },
                        fontSize = 20.sp,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "${record.moodScene} · ${record.gratitudeObj}",
                            color = palette.ink,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            "%04d-%02d-%02d %02d:%02d".format(
                                dateTime.year, dateTime.monthValue,
                                dateTime.dayOfMonth, dateTime.hour, dateTime.minute,
                            ),
                            color = palette.sub,
                            fontSize = 12.sp,
                        )
                    }
                    Text(
                        "♥ ${record.gratitudeCnt}",
                        color = palette.accent,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
        item {
            SectionTitle(stringResource(R.string.emotion_sympathy))
            AppCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    Text(
                        stringResource(R.string.emotion_sympathy_body),
                        color = palette.sub,
                        fontSize = 13.sp,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            label = "ediversity.org",
                            selected = false,
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(
                                            Intent.ACTION_VIEW,
                                            Uri.parse("https://www.ediversity.org/"),
                                        ),
                                    )
                                }
                            },
                        )
                        FilterChip(
                            label = "WhatsApp",
                            selected = false,
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(
                                            Intent.ACTION_VIEW,
                                            Uri.parse("https://wa.me/85253634035"),
                                        ),
                                    )
                                }
                            },
                        )
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun CollectionsScreen(
    vm: MainViewModel,
    db: Repository.Database,
    lang: DataLanguage,
    onBack: () -> Unit,
    onOpenRoute: (RouteEntry, String, Int) -> Unit,
) {
    val palette = LocalPalette.current
    val settings by vm.settings.collectAsState()
    val collections by vm.collections.collectAsState()
    val savedEtas by vm.savedEtas.collectAsState()
    val etaCache by vm.etaCache.collectAsState()
    var newName by remember { mutableStateOf("") }
    var editingIndex by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(collections, savedEtas) {
        (savedEtas + collections.flatMap { it.list }).forEach { key ->
            resolveEtaKey(db, key)?.let { (route, co, seq) ->
                vm.requestEta(route, co, seq)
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
                Text(
                    stringResource(R.string.collections),
                    color = palette.ink,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.height(12.dp))
            AppCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        if (newName.isEmpty()) {
                            Text(
                                stringResource(R.string.collection_name),
                                color = palette.sub,
                                fontSize = 14.sp,
                            )
                        }
                        BasicTextField(
                            value = newName,
                            onValueChange = { newName = it },
                            singleLine = true,
                            textStyle = TextStyle(color = palette.ink, fontSize = 14.sp),
                            cursorBrush = SolidColor(palette.accent),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.accent)
                            .clickable {
                                vm.addCollection(newName.trim())
                                newName = ""
                            }
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                    ) {
                        Text(
                            stringResource(R.string.add_collection),
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            SectionTitle(
                stringResource(R.string.common_collection),
                savedEtas.size.toString(),
            )
            if (savedEtas.isEmpty()) {
                EmptyState(stringResource(R.string.favorites_empty))
            }
        }
        items(savedEtas, key = { "common-$it" }) { key ->
            val resolved = resolveEtaKey(db, key)
            if (resolved != null) {
                val (route, co, seq) = resolved
                RouteCard(
                    route = route,
                    lang = lang,
                    etaState = etaCache[vm.etaKey(route, co, seq)],
                    stopName = stopNameAt(db, route, co, seq, lang),
                    onClick = { onOpenRoute(route, co, seq) },
                    etaFormat = settings.etaFormat,
                )
            }
        }
        collections.forEachIndexed { index, collection ->
            item(key = "collection-header-$index") {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SectionTitle(
                        if (collectionActiveNow(collection)) {
                            "● ${collection.name}"
                        } else {
                            collection.name
                        },
                        collection.list.size.toString(),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        label = stringResource(R.string.schedule),
                        selected = false,
                        onClick = { editingIndex = index },
                    )
                    FilterChip(
                        label = stringResource(R.string.delete),
                        selected = false,
                        onClick = { vm.removeCollection(index) },
                    )
                }
                if (collection.list.isEmpty()) {
                    EmptyState(stringResource(R.string.favorites_empty))
                }
            }
            items(collection.list, key = { "col-$index-$it" }) { key ->
                val resolved = resolveEtaKey(db, key)
                if (resolved != null) {
                    val (route, co, seq) = resolved
                    RouteCard(
                        route = route,
                        lang = lang,
                        etaState = etaCache[vm.etaKey(route, co, seq)],
                        stopName = stopNameAt(db, route, co, seq, lang),
                        onClick = { onOpenRoute(route, co, seq) },
                        etaFormat = settings.etaFormat,
                    )
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }

    if (editingIndex != null) {
        val index = editingIndex!!
        val collection = collections.getOrNull(index)
        if (collection != null) {
            CollectionScheduleDialog(
                name = collection.name,
                schedules = collection.schedules,
                onDismiss = { editingIndex = null },
                onSave = { name, schedules ->
                    if (name.isNotBlank()) vm.renameCollection(index, name)
                    vm.updateCollectionSchedules(index, schedules)
                    editingIndex = null
                },
            )
        } else {
            editingIndex = null
        }
    }
}

@Composable
private fun CollectionScheduleDialog(
    name: String,
    schedules: List<DaySchedule>,
    onDismiss: () -> Unit,
    onSave: (String, List<DaySchedule>) -> Unit,
) {
    val palette = LocalPalette.current
    var editedName by remember { mutableStateOf(name) }
    // day -> (enabled, startHour, endHour)
    var days by remember {
        mutableStateOf(
            (0..6).map { day ->
                val existing = schedules.firstOrNull { it.day == day }
                Triple(existing != null, existing?.startHour ?: 7, existing?.endHour ?: 23)
            },
        )
    }
    val dayLabels = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.schedule)) },
        text = {
            Column {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.bg)
                        .padding(12.dp),
                ) {
                    BasicTextField(
                        value = editedName,
                        onValueChange = { editedName = it },
                        singleLine = true,
                        textStyle = TextStyle(color = palette.ink, fontSize = 14.sp),
                        cursorBrush = SolidColor(palette.accent),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.height(12.dp))
                days.forEachIndexed { day, (enabled, startHour, endHour) ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilterChip(
                            label = dayLabels[day],
                            selected = enabled,
                            onClick = {
                                days = days.mapIndexed { i, value ->
                                    if (i == day) {
                                        value.copy(first = !value.first)
                                    } else {
                                        value
                                    }
                                }
                            },
                        )
                        Spacer(Modifier.width(10.dp))
                        if (enabled) {
                            HourStepper(
                                hour = startHour,
                                onChange = { hour ->
                                    days = days.mapIndexed { i, value ->
                                        if (i == day) value.copy(second = hour) else value
                                    }
                                },
                            )
                            Text(" – ", color = palette.sub, fontSize = 13.sp)
                            HourStepper(
                                hour = endHour,
                                onChange = { hour ->
                                    days = days.mapIndexed { i, value ->
                                        if (i == day) value.copy(third = hour) else value
                                    }
                                },
                            )
                        } else {
                            Text(
                                stringResource(R.string.all_day),
                                color = palette.sub,
                                fontSize = 12.sp,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val result = days.mapIndexedNotNull { day, (enabled, start, end) ->
                        if (!enabled) {
                            null
                        } else {
                            DaySchedule(
                                day = day,
                                startHour = start,
                                startMinute = 0,
                                endHour = end,
                                endMinute = 59,
                            )
                        }
                    }
                    onSave(editedName.trim(), result)
                },
            ) {
                Text(stringResource(R.string.confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

@Composable
private fun HourStepper(hour: Int, onChange: (Int) -> Unit) {
    val palette = LocalPalette.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            "−",
            color = palette.accent,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .clickable { onChange((hour + 23) % 24) }
                .padding(horizontal = 6.dp),
        )
        Text(
            "%02d:00".format(hour),
            color = palette.ink,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            "+",
            color = palette.accent,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .clickable { onChange((hour + 1) % 24) }
                .padding(horizontal = 6.dp),
        )
    }
}

/** Floating pinned-ETA bar above the bottom nav (web PinDialog). */
@Composable
fun PinnedEtasBar(
    vm: MainViewModel,
    db: Repository.Database,
    lang: DataLanguage,
    onOpenRoute: (RouteEntry, String, Int) -> Unit,
) {
    val palette = LocalPalette.current
    val pinned by vm.pinnedEtas.collectAsState()
    val etaCache by vm.etaCache.collectAsState()
    val settings by vm.settings.collectAsState()
    if (pinned.isEmpty()) return

    LaunchedEffect(pinned) {
        pinned.forEach { key ->
            resolveEtaKey(db, key)?.let { (route, co, seq) ->
                vm.requestEta(route, co, seq)
            }
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .background(palette.card)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "📌 ${stringResource(R.string.pinned_etas)}",
                color = palette.ink,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                stringResource(R.string.clear),
                color = palette.accent,
                fontSize = 12.sp,
                modifier = Modifier.clickable { vm.clearPinnedEtas() },
            )
        }
        Spacer(Modifier.height(6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(pinned, key = { it }) { key ->
                val resolved = resolveEtaKey(db, key)
                if (resolved != null) {
                    val (route, co, seq) = resolved
                    val etas = (etaCache[vm.etaKey(route, co, seq)] as?
                        com.ldlywt.hkbuseta.data.EtaState.Loaded)?.etas.orEmpty()
                    val minutes = rememberMinutesUntil(etas.firstOrNull()?.etaMillis)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.accentSoft)
                            .clickable { onOpenRoute(route, co, seq) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Column {
                            Text(
                                "${route.route} ${stringResource(R.string.to_dest, route.destName(lang))}",
                                color = palette.ink,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                etaLabelFor(
                                    etas.firstOrNull()?.etaMillis,
                                    minutes,
                                    settings.etaFormat,
                                ),
                                color = palette.accent,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                        }
                    }
                }
            }
        }
    }
}

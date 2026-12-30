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
import com.ldlywt.hkbuseta.data.Repository
import com.ldlywt.hkbuseta.data.RouteEntry
import com.ldlywt.hkbuseta.data.destName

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
        contentPadding = PaddingValues(
            start = 16.dp, end = 16.dp, top = 6.dp,
            bottom = glassNavBottomContentPadding(),
        ),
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
                        maxLines = 1,
                        softWrap = false,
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

/** Floating pinned-ETA bar above the bottom nav (web PinDialog). */
@Composable
fun PinnedEtasBar(
    vm: MainViewModel,
    db: Repository.Database,
    lang: DataLanguage,
    modifier: Modifier = Modifier,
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

    // Floating card above the glass capsule (the caller pads its bottom
    // by glassNavOverlayBottomPadding), not a full-width strip.
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(palette.card.copy(alpha = 0.96f))
            .padding(horizontal = 14.dp, vertical = 10.dp),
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

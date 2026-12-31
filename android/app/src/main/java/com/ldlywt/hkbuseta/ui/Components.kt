package com.ldlywt.hkbuseta.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ldlywt.hkbuseta.R
import com.ldlywt.hkbuseta.data.DataLanguage
import com.ldlywt.hkbuseta.data.EtaFormat
import com.ldlywt.hkbuseta.data.EtaState
import com.ldlywt.hkbuseta.data.RouteEntry
import com.ldlywt.hkbuseta.data.destName
import com.ldlywt.hkbuseta.data.remark
import kotlinx.coroutines.delay

/**
 * Pull-to-refresh with the indicator in the current accent colour on a
 * card-coloured disc, so it matches whichever of the five theme colours
 * (and light/dark mode) is active instead of Material's default purple.
 * Every pull-to-refresh surface in the app goes through here.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemedPullToRefreshBox(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val palette = LocalPalette.current
    val state = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier,
        state = state,
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = state,
                isRefreshing = isRefreshing,
                modifier = Modifier.align(Alignment.TopCenter),
                containerColor = palette.card,
                color = palette.accent,
            )
        },
        content = content,
    )
}

@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val palette = LocalPalette.current
    var boxModifier = modifier
        .shadow(elevation = 0.5.dp, shape = RoundedCornerShape(20.dp), clip = false)
        .clip(RoundedCornerShape(20.dp))
        .background(palette.card)
    if (onClick != null) boxModifier = boxModifier.pressScaleClickable { onClick() }
    Box(boxModifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
        content()
    }
}

@Composable
fun SectionTitle(title: String, trailing: String? = null) {
    val palette = LocalPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 16.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(title, color = palette.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        if (trailing != null) {
            Text(trailing, color = palette.sub, fontSize = 12.sp)
        }
    }
}

@Composable
fun companyName(co: String): String = stringResource(
    when (co) {
        "kmb" -> R.string.co_kmb
        "ctb" -> R.string.co_ctb
        "nlb" -> R.string.co_nlb
        "gmb" -> R.string.co_gmb
        "mtr" -> R.string.co_mtr
        "lightRail" -> R.string.co_lightRail
        "lrtfeeder" -> R.string.co_lrtfeeder
        "sunferry" -> R.string.co_sunferry
        "hkkf" -> R.string.co_hkkf
        "fortuneferry" -> R.string.co_fortuneferry
        else -> R.string.co_kmb
    },
)

@Composable
fun companyNames(route: RouteEntry): String =
    route.co.map { companyName(it) }.distinct().joinToString(" · ")

/** Minutes until [etaMillis], ticking every 20s. Null when unknown. */
@Composable
fun rememberMinutesUntil(etaMillis: Long?): Int? {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(20_000)
            now = System.currentTimeMillis()
        }
    }
    if (etaMillis == null) return null
    return ((etaMillis - now) / 60_000L).toInt()
}

@Composable
fun etaLabel(minutes: Int?): String = when {
    minutes == null -> stringResource(R.string.no_eta)
    minutes <= 0 -> stringResource(R.string.arriving)
    else -> "$minutes ${stringResource(R.string.min_unit)}"
}

/** Clock time "HH:mm" in Hong Kong time for exact/mixed ETA formats. */
fun etaClockLabel(etaMillis: Long?): String {
    if (etaMillis == null) return ""
    val time = java.time.LocalDateTime.ofInstant(
        java.time.Instant.ofEpochMilli(etaMillis),
        java.time.ZoneId.of("Asia/Hong_Kong"),
    )
    return "%02d:%02d".format(time.hour, time.minute)
}

@Composable
fun etaLabelFor(
    etaMillis: Long?,
    minutes: Int?,
    format: EtaFormat,
    annotateScheduled: Boolean = false,
    remark: String = "",
): String {
    val base = when (format) {
        EtaFormat.DIFF -> etaLabel(minutes)
        EtaFormat.EXACT ->
            if (etaMillis == null) etaLabel(minutes) else etaClockLabel(etaMillis)
        EtaFormat.MIXED ->
            if (etaMillis == null) {
                etaLabel(minutes)
            } else {
                "${etaLabel(minutes)} · ${etaClockLabel(etaMillis)}"
            }
    }
    return if (annotateScheduled &&
        (remark.contains("預定") || remark.contains("Scheduled"))
    ) {
        "$base *"
    } else {
        base
    }
}

/**
 * Unified route card from the design mock: soft accent route badge,
 * destination, operator · stop · fare, big ETA minutes on the right,
 * following departures as chips.
 */
@Composable
fun RouteCard(
    route: RouteEntry,
    lang: DataLanguage,
    etaState: EtaState?,
    stopName: String?,
    onClick: () -> Unit,
    etaFormat: EtaFormat = EtaFormat.DIFF,
    annotateScheduled: Boolean = false,
    platformMode: Boolean = false,
    seq: Int = 0,
    reasonLabel: String? = null,
) {
    val palette = LocalPalette.current
    val fontScale = LocalFontScale.current
    val etas = (etaState as? EtaState.Loaded)?.etas.orEmpty()
    val firstMinutes = rememberMinutesUntil(etas.firstOrNull()?.etaMillis)

    AppCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp),
        onClick = onClick,
    ) {
        Column {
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
                    Text(
                        stringResource(R.string.to_dest, route.destName(lang)),
                        color = palette.ink,
                        fontSize = (15 * fontScale).sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val subParts = buildList {
                        add(companyNames(route))
                        if (!stopName.isNullOrBlank()) add(stopName)
                        val fareParts = listOfNotNull(
                            route.fareAt(seq)?.let { "$$it" },
                            route.holidayFareAt(seq)?.let { "$$it" },
                            route.joyYouFareAt(seq)?.let { "$$it" },
                        )
                        if (fareParts.isNotEmpty()) {
                            add(fareParts.joinToString(", "))
                        }
                    }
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 4.dp),
                    ) {
                        CompanyDot(route.co.firstOrNull().orEmpty())
                        Spacer(Modifier.width(6.dp))
                        Text(
                            subParts.joinToString(" · "),
                            color = palette.sub,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (!reasonLabel.isNullOrBlank()) {
                        // One short reason the line is recommended.
                        Box(
                            modifier = Modifier
                                .padding(top = 6.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(palette.accentSoft)
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            Text(
                                reasonLabel,
                                color = palette.accent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                        }
                    }
                }
                Spacer(Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    when (etaState) {
                        is EtaState.Loading -> CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = palette.accent,
                            strokeWidth = 2.dp,
                        )
                        is EtaState.Loaded -> {
                            if (firstMinutes != null) {
                                val urgent = firstMinutes <= 3
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (urgent) {
                                        BreathingDot(palette.accent)
                                        Spacer(Modifier.width(6.dp))
                                    }
                                    AnimatedEtaNumber(
                                        value = firstMinutes.coerceAtLeast(0),
                                        color = if (urgent) palette.accent else palette.ink,
                                        fontSize = if (urgent) 28.sp else 26.sp,
                                    )
                                }
                                Text(
                                    if (firstMinutes <= 0) {
                                        stringResource(R.string.arriving)
                                    } else {
                                        stringResource(R.string.min_unit)
                                    },
                                    color = if (firstMinutes <= 0) {
                                        palette.accent
                                    } else {
                                        palette.sub
                                    },
                                    fontSize = 11.sp,
                                    fontWeight = if (firstMinutes <= 0) {
                                        FontWeight.SemiBold
                                    } else {
                                        FontWeight.Normal
                                    },
                                )
                            } else {
                                Text(
                                    etas.firstOrNull()?.remark(lang)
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
            if (etaState is EtaState.Loading) {
                // Reserve the following-departures area (divider +
                // chips) while loading, so the card does not grow
                // and push the cards below it when ETAs land.
                Spacer(Modifier.height(47.dp))
            }
            if (etas.size > 1) {
                Spacer(Modifier.height(10.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(palette.line),
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    etas.take(3).forEachIndexed { index, eta ->
                        val minutes = rememberMinutesUntil(eta.etaMillis)
                        val formatted = etaLabelFor(
                            eta.etaMillis, minutes, etaFormat,
                            annotateScheduled, eta.remark(lang),
                        )
                        val label = if (index == 0) {
                            "${stringResource(R.string.next_bus)} $formatted"
                        } else {
                            formatted
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (index == 0) palette.accentSoft else palette.bg)
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        ) {
                            Text(
                                label,
                                color = if (index == 0) palette.accent else palette.sub,
                                fontSize = 12.sp,
                                fontWeight = if (index == 0) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    modifier: Modifier = Modifier,
) {
    val palette = LocalPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.card)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            AppIcons.Search,
            contentDescription = null,
            tint = palette.sub,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text(hint, color = palette.sub, fontSize = 15.sp)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(color = palette.ink, fontSize = 15.sp),
                cursorBrush = SolidColor(palette.accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
fun FilterChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val palette = LocalPalette.current
    val background by animateColorAsState(
        targetValue = if (selected) palette.accent else palette.card,
        animationSpec = tween(durationMillis = 200),
        label = "chipBackground",
    )
    val foreground by animateColorAsState(
        targetValue = if (selected) {
            androidx.compose.ui.graphics.Color.White
        } else {
            palette.sub
        },
        animationSpec = tween(durationMillis = 200),
        label = "chipForeground",
    )
    Box(
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(background)
            .pressScaleClickable { onClick() }
            .padding(horizontal = 13.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = foreground,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Empty-state card from the design mock: white card, centred outline icon
 * in a soft accent circle, one grey guidance line, accent action pill.
 */
@Composable
fun EmptyStateCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    actionLabel: String,
    onAction: () -> Unit,
) {
    val palette = LocalPalette.current
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.accentSoft),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(26.dp),
                )
            }
            Text(
                text,
                color = palette.sub,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 12.dp),
            )
            Box(
                modifier = Modifier
                    .padding(top = 14.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.accent)
                    .pressScaleClickable { onAction() }
                    .padding(horizontal = 18.dp, vertical = 9.dp),
            ) {
                Text(
                    actionLabel,
                    color = androidx.compose.ui.graphics.Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
fun EmptyState(text: String) {
    val palette = LocalPalette.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 36.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = palette.sub, fontSize = 13.sp)
    }
}

@Composable
fun LoadingState(text: String) {
    val palette = LocalPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SkeletonRouteCards()
        Spacer(Modifier.height(12.dp))
        Text(text, color = palette.sub, fontSize = 13.sp)
    }
}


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
import androidx.compose.foundation.layout.heightIn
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
    contentPadding: androidx.compose.foundation.layout.PaddingValues =
        androidx.compose.foundation.layout.PaddingValues(
            horizontal = 14.dp, vertical = 12.dp,
        ),
    content: @Composable () -> Unit,
) {
    val palette = LocalPalette.current
    var boxModifier = modifier
        .shadow(elevation = 0.5.dp, shape = RoundedCornerShape(16.dp), clip = false)
        .clip(RoundedCornerShape(16.dp))
        .background(palette.card)
    if (onClick != null) boxModifier = boxModifier.pressScaleClickable { onClick() }
    Box(boxModifier.padding(contentPadding)) {
        content()
    }
}

@Composable
fun SectionTitle(title: String, trailing: String? = null) {
    val palette = LocalPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 12.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(title, color = palette.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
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
 * Compact "following departures" label: "其后 16/26 分钟" /
 * "Then 16/26 min" / "Then 17:50/18:00". The unit is written once
 * so the whole label fits one sub line without ellipsis truncation
 * (the old "其后 16 分钟 · 26 分钟" overflowed the favorite row).
 * MIXED format shows minutes only; the first bus clock time is
 * already under the big ETA number. Null when there is no
 * following departure with a time.
 */
@Composable
fun followingLabel(
    followingEtas: List<com.ldlywt.hkbuseta.data.EtaEntry>,
    minutesList: List<Int?>,
    format: EtaFormat,
    annotateScheduled: Boolean = false,
    lang: DataLanguage,
): String? {
    val tokens = followingEtas.zip(minutesList).mapNotNull { (eta, minutes) ->
        val token = when (format) {
            EtaFormat.EXACT ->
                eta.etaMillis?.let { etaClockLabel(it) }
            else -> when {
                minutes == null -> null
                minutes <= 0 -> stringResource(R.string.arriving)
                else -> minutes.toString()
            }
        } ?: return@mapNotNull null
        val remark = eta.remark(lang)
        if (annotateScheduled &&
            (remark.contains("預定") || remark.contains("Scheduled"))
        ) {
            "$token *"
        } else {
            token
        }
    }
    if (tokens.isEmpty()) return null
    val joined = tokens.joinToString("/")
    val withUnit = if (format != EtaFormat.EXACT &&
        tokens.any { it.first().isDigit() }
    ) {
        "$joined ${stringResource(R.string.min_unit)}"
    } else {
        joined
    }
    return stringResource(R.string.fav_following, withUnit)
}

/**
 * Compact route row (min 78dp, grows only for long stop names) used
 * on home (recommended /
 * nearby), search results, stop detail and plan results: route badge,
 * destination (+ scheduled remark / recommend reason), a static sub
 * line (operator · boarding stop · fare, wraps in full, never
 * ellipsized) and a reserved following-departures line, big ETA
 * minutes + clock time on the right. Everything that can change on
 * refresh lives in the reserved line, so ETAs loading cannot push
 * rows around; only a long (static) stop name makes a row taller.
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
    val firstEta = etas.firstOrNull { it.etaMillis != null }
    val firstMinutes = rememberMinutesUntil(firstEta?.etaMillis)

    AppCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .heightIn(min = 78.dp),
        onClick = onClick,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            horizontal = 12.dp, vertical = 9.dp,
        ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(width = 56.dp, height = 38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.accentSoft),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    route.route,
                    color = palette.accent,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.to_dest, route.destName(lang)),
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
                    if (!reasonLabel.isNullOrBlank()) {
                        Spacer(Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(palette.accentSoft)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Text(
                                reasonLabel,
                                color = palette.accent,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                        }
                    }
                }
                // Static sub line (operator · stop · fare): known
                // before ETAs load, wraps in full with no ellipsis
                // so long stop names are never truncated. Only this
                // static content can make the row taller.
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
                Row(
                    modifier = Modifier.padding(top = 3.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    CompanyDot(
                        route.co.firstOrNull().orEmpty(),
                        modifier = Modifier.padding(top = 5.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        subParts.joinToString(" · "),
                        color = palette.sub,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        maxLines = 3,
                    )
                }
                // Following departures on their own reserved line
                // (blank until ETAs load, compact "16/26 分钟"
                // format): always fully visible, and the reserved
                // height means loading never changes the row height.
                val followingEtas = etas.drop(1).take(2)
                val following = followingLabel(
                    followingEtas,
                    followingEtas.map { rememberMinutesUntil(it.etaMillis) },
                    etaFormat,
                    annotateScheduled,
                    lang,
                )
                Text(
                    following.orEmpty(),
                    color = palette.sub,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .padding(start = 14.dp, top = 1.dp)
                        .height(15.dp),
                )
            }
            Spacer(Modifier.width(8.dp))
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
                        if (firstMinutes != null) {
                            val urgent = firstMinutes <= 3
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (urgent) {
                                    BreathingDot(palette.accent)
                                    Spacer(Modifier.width(5.dp))
                                }
                                if (firstMinutes <= 0) {
                                    Text(
                                        stringResource(R.string.arriving),
                                        color = palette.accent,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                    )
                                } else {
                                    AnimatedEtaNumber(
                                        value = firstMinutes,
                                        color = if (urgent) {
                                            palette.accent
                                        } else {
                                            palette.ink
                                        },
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
                                etaClockLabel(firstEta?.etaMillis),
                                color = palette.sub,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(top = 1.dp),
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
    compact: Boolean = false,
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
            .height(if (compact) 28.dp else 34.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(background)
            .pressScaleClickable { onClick() }
            .padding(horizontal = if (compact) 10.dp else 13.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = foreground,
            fontSize = if (compact) 12.sp else 13.sp,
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


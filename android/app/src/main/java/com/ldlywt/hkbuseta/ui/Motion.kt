package com.ldlywt.hkbuseta.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * Shared motion primitives for the whole app. All animations are kept
 * restrained (120–300ms) and use only the official Compose animation APIs.
 */

/** Press feedback: scale down to 0.98 while pressed, no ripple. */
@Composable
fun Modifier.pressScaleClickable(onClick: () -> Unit): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.98f else 1f,
        animationSpec = tween(durationMillis = 120),
        label = "pressScale",
    )
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick,
        )
}

/**
 * Groups whose first-entry stagger already played in this process.
 * Tab pages are disposed when switched away, so a plain remember()
 * replayed the fade-from-transparent on every return visit, which
 * read as a flash. Keying by screen group keeps the stagger for the
 * first entry only; later visits render fully opaque immediately.
 */
private val staggerPlayedGroups = mutableSetOf<String>()

/**
 * First-entry stagger: fade in while rising 12dp, delayed by
 * [index] * 40ms (capped at 8 items so long lists do not crawl in).
 * Plays once per [group] per process; switching back to a tab does
 * not replay it.
 */
@Composable
fun StaggerItem(index: Int, group: String = "default", content: @Composable () -> Unit) {
    val alreadyPlayed = remember(group) { group in staggerPlayedGroups }
    var shown by remember(group) { mutableStateOf(alreadyPlayed) }
    LaunchedEffect(group) {
        if (!alreadyPlayed) {
            delay(index.coerceIn(0, 8) * 40L)
            shown = true
            staggerPlayedGroups += group
        }
    }
    val alpha by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(durationMillis = 250),
        label = "staggerAlpha",
    )
    val offsetY by animateDpAsState(
        targetValue = if (shown) 0.dp else 12.dp,
        animationSpec = tween(durationMillis = 250),
        label = "staggerOffset",
    )
    Box(
        Modifier.graphicsLayer {
            this.alpha = alpha
            translationY = offsetY.toPx()
        },
    ) {
        content()
    }
}

/** Breathing dot shown next to imminent (≤3 min) ETAs. */
@Composable
fun BreathingDot(color: Color, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "breathingDot")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "breathingProgress",
    )
    Box(
        modifier
            .size(8.dp)
            .graphicsLayer {
                val scale = 0.8f + progress * 0.35f
                scaleX = scale
                scaleY = scale
                alpha = 0.45f + progress * 0.55f
            }
            .clip(CircleShape)
            .background(color),
    )
}

/** ETA minute number that rolls vertically when the value changes. */
@Composable
fun AnimatedEtaNumber(value: Int, color: Color, fontSize: TextUnit = 28.sp) {
    AnimatedContent(
        targetState = value,
        transitionSpec = {
            val direction = if (targetState >= initialState) 1 else -1
            (slideInVertically(tween(durationMillis = 200)) { height ->
                direction * height / 2
            } + fadeIn(tween(durationMillis = 200))) togetherWith
                (slideOutVertically(tween(durationMillis = 200)) { height ->
                    -direction * height / 2
                } + fadeOut(tween(durationMillis = 200)))
        },
        label = "etaNumber",
    ) { current ->
        Text(
            current.toString(),
            color = color,
            fontSize = fontSize,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = fontSize,
            maxLines = 1,
        )
    }
}

/** Skeleton placeholder block with a soft shimmer sweep. */
@Composable
fun ShimmerBox(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(10.dp),
) {
    val palette = LocalPalette.current
    val transition = rememberInfiniteTransition(label = "shimmer")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmerProgress",
    )
    var widthPx by remember { mutableIntStateOf(0) }
    val base = palette.line.copy(alpha = 0.65f)
    val highlight = palette.accentSoft
    val brush = if (widthPx > 0) {
        val sweep = widthPx * 2f * progress
        Brush.linearGradient(
            colors = listOf(base, highlight, base),
            start = Offset(-widthPx + sweep, 0f),
            end = Offset(sweep, 0f),
        )
    } else {
        Brush.linearGradient(colors = listOf(base, highlight, base))
    }
    Box(
        modifier
            .clip(shape)
            .onSizeChanged { widthPx = it.width }
            .background(brush),
    )
}

/** Three skeleton route cards, mirroring the RouteCard layout. */
@Composable
fun SkeletonRouteCards() {
    val palette = LocalPalette.current
    Column(Modifier.fillMaxWidth()) {
        repeat(3) { index ->
            StaggerItem(index, group = "skeleton") {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .shadow(
                            elevation = 0.5.dp,
                            shape = RoundedCornerShape(20.dp),
                            clip = false,
                        )
                        .clip(RoundedCornerShape(20.dp))
                        .background(palette.card)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ShimmerBox(
                                Modifier.size(width = 64.dp, height = 44.dp),
                                shape = RoundedCornerShape(12.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                ShimmerBox(
                                    Modifier
                                        .fillMaxWidth(0.72f)
                                        .height(16.dp),
                                )
                                Spacer(Modifier.height(8.dp))
                                ShimmerBox(
                                    Modifier
                                        .fillMaxWidth(0.48f)
                                        .height(12.dp),
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(horizontalAlignment = Alignment.End) {
                                ShimmerBox(Modifier.size(width = 34.dp, height = 28.dp))
                                Spacer(Modifier.height(6.dp))
                                ShimmerBox(Modifier.size(width = 24.dp, height = 11.dp))
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ShimmerBox(
                                Modifier.size(width = 76.dp, height = 24.dp),
                                shape = RoundedCornerShape(10.dp),
                            )
                            ShimmerBox(
                                Modifier.size(width = 56.dp, height = 24.dp),
                                shape = RoundedCornerShape(10.dp),
                            )
                            ShimmerBox(
                                Modifier.size(width = 56.dp, height = 24.dp),
                                shape = RoundedCornerShape(10.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Operator brand colour, used for the small dot on route cards. */
fun companyColor(co: String): Color = when (co) {
    "kmb" -> Color(0xFFD8232A)
    "ctb" -> Color(0xFFF2A900)
    "nlb" -> Color(0xFF1E6FB8)
    "gmb" -> Color(0xFF1FA855)
    "mtr" -> Color(0xFF9E1B32)
    "lightRail" -> Color(0xFF7B4FA6)
    "lrtfeeder" -> Color(0xFFE87AA1)
    "sunferry" -> Color(0xFF0E9594)
    "hkkf" -> Color(0xFF14919B)
    "fortuneferry" -> Color(0xFF2A9D8F)
    else -> Color(0xFF9AA0A8)
}

/** 8dp operator colour dot. */
@Composable
fun CompanyDot(co: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(8.dp)
            .clip(CircleShape)
            .background(companyColor(co)),
    )
}

/**
 * Favourite star: filled accent star with a springy pop when favourited,
 * grey outline otherwise.
 */
@Composable
fun FavoriteStarButton(isFavorite: Boolean, onToggle: () -> Unit) {
    val palette = LocalPalette.current
    val scale by animateFloatAsState(
        targetValue = if (isFavorite) 1.15f else 1f,
        animationSpec = spring(
            dampingRatio = 0.4f,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "favoriteStarScale",
    )
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .pressScaleClickable(onToggle),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (isFavorite) AppIcons.StarFilled else AppIcons.StarOutline,
            contentDescription = null,
            tint = if (isFavorite) palette.accent else palette.sub,
            modifier = Modifier
                .size(22.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
        )
    }
}

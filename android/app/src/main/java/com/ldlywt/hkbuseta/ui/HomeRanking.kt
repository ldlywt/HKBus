package com.ldlywt.hkbuseta.ui

import com.ldlywt.hkbuseta.data.RouteBehavior
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max

/**
 * Home "recommended" ranking, inspired by the idea behind 车来了:
 * the lines you actually ride should be the first thing you see,
 * judged against whether you can walk to the stop in time.
 * Only the algorithm idea is borrowed; UI and copy are HKBus's own.
 *
 * Every nearby line (route + direction + boarding stop) gets one
 * score from local signals only. Nothing leaves the device.
 * Weights are plain constants so they can be tuned in one place.
 */
object HomeRankingWeights {
    /** Detail opens, log-scaled so a daily commute cannot run away. */
    const val OPEN_WEIGHT = 8.0
    const val OPEN_CAP = 24.0

    /** Opens from search, by route number (existing counter). */
    const val SEARCH_WEIGHT = 6.0
    const val SEARCH_CAP = 18.0

    /** Position in the recent-search list (most recent first). */
    const val RECENT_SEARCH_CAP = 8.0

    /** How recently the line was last opened, decaying over ~2 weeks. */
    const val RECENCY_CAP = 10.0
    const val RECENCY_HALF_LIFE_DAYS = 14.0

    /** Share of opens that happened in the current time bucket. */
    const val TIME_HABIT_CAP = 20.0

    /** Boarding-stop distance, decaying with metres. */
    const val DISTANCE_CAP = 20.0
    const val DISTANCE_SCALE_METERS = 400.0

    /** ETA vs walking time fit (see etaFitScore). */
    const val ETA_FIT_CAP = 25.0

    /** Assumed walking speed for the catch-it judgement. */
    const val WALK_METERS_PER_MINUTE = 80.0

    /** How many lines the recommended section shows at most. */
    const val RECOMMENDED_LIMIT = 5
}

/** Why a recommended line is there; only the strongest reason shows. */
enum class RecommendReason {
    TIME_REGULAR, // usually ridden at this time of day
    REGULAR, // opened often
    SEARCHED, // searched often / recently
    WALK_CATCH, // walk there and just catch it
    WALK_NEAR, // very close stop
    NONE,
}

data class RankedNearby(
    val item: NearbyRoute,
    val score: Double,
    val reason: RecommendReason,
    val walkMinutes: Int,
)

/** Time-of-day bucket: 0 morning, 1 midday, 2 evening, 3 night. */
fun timeBucket(hour: Int): Int = when (hour) {
    in 5..10 -> 0
    in 11..16 -> 1
    in 17..22 -> 2
    else -> 3
}

private fun etaFitScore(
    etaMinutes: List<Double>,
    walkMinutes: Double,
): Pair<Double, Boolean> {
    if (etaMinutes.isEmpty()) {
        // No live data yet: neutral, neither promoted nor buried.
        return HomeRankingWeights.ETA_FIT_CAP * 0.24 to false
    }
    // Judge by the first bus you could still catch; buses that leave
    // before you can walk there do not count in your favour.
    val catchable = etaMinutes.firstOrNull { it >= walkMinutes - 0.5 }
        ?: return 2.0 to false // every known bus is uncatchable
    val slack = max(0.0, catchable - walkMinutes)
    val score = when {
        slack <= 3.0 -> HomeRankingWeights.ETA_FIT_CAP - slack * 2.0
        slack <= 10.0 -> 19.0 - (slack - 3.0) * 1.5
        else -> max(0.0, 8.5 - (slack - 10.0) * 0.5)
    }
    return score to (slack <= 3.0)
}

/**
 * Score one nearby line. [etaMillis] is the live ETA snapshot taken
 * when the order is frozen; [nowMillis] and [hour] are injected so
 * the ranking is deterministic within one refresh cycle.
 */
fun rankNearby(
    item: NearbyRoute,
    behavior: RouteBehavior?,
    searchCount: Int,
    recentSearchRank: Int?,
    etaMillis: List<Long>,
    nowMillis: Long,
    hour: Int,
): RankedNearby {
    val w = HomeRankingWeights
    val opens = behavior?.opens ?: 0
    val openScore = minOf(w.OPEN_CAP, w.OPEN_WEIGHT * ln(1.0 + opens))
    val searchScore =
        minOf(w.SEARCH_CAP, w.SEARCH_WEIGHT * ln(1.0 + searchCount))
    val recentScore = recentSearchRank?.let { rank ->
        max(0.0, w.RECENT_SEARCH_CAP * (1.0 - rank / 20.0))
    } ?: 0.0
    val recencyScore = behavior?.takeIf { it.lastOpenAt > 0 }?.let {
        val ageDays = (nowMillis - it.lastOpenAt) / 86_400_000.0
        w.RECENCY_CAP * exp(-max(0.0, ageDays) / w.RECENCY_HALF_LIFE_DAYS)
    } ?: 0.0

    // Time habit: only once there is enough history to mean anything,
    // so one accidental open does not brand a line "morning only".
    val bucketOpens = behavior?.buckets?.getOrNull(timeBucket(hour)) ?: 0
    val timeScore = if (opens >= 3 && bucketOpens >= 2) {
        w.TIME_HABIT_CAP * bucketOpens.toDouble() / opens
    } else {
        0.0
    }

    val distanceScore = w.DISTANCE_CAP *
        exp(-item.distanceMeters / w.DISTANCE_SCALE_METERS)
    val walkMinutesExact = item.distanceMeters / w.WALK_METERS_PER_MINUTE
    val etaMinutes = etaMillis
        .filter { it >= nowMillis - 90_000L }
        .map { (it - nowMillis) / 60_000.0 }
        .sorted()
    val (etaScore, justCatchable) = etaFitScore(etaMinutes, walkMinutesExact)

    val reason = when {
        timeScore >= 10.0 -> RecommendReason.TIME_REGULAR
        opens >= 3 -> RecommendReason.REGULAR
        searchCount >= 3 || (recentSearchRank != null && recentSearchRank < 3) ->
            RecommendReason.SEARCHED
        justCatchable && walkMinutesExact >= 1.0 -> RecommendReason.WALK_CATCH
        item.distanceMeters <= 150f -> RecommendReason.WALK_NEAR
        else -> RecommendReason.NONE
    }
    return RankedNearby(
        item = item,
        score = openScore + searchScore + recentScore + recencyScore +
            timeScore + distanceScore + etaScore,
        reason = reason,
        walkMinutes = max(1, Math.round(walkMinutesExact).toInt()),
    )
}

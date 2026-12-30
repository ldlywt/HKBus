package com.ldlywt.hkbuseta.data

import java.util.PriorityQueue
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Point-to-point journey planning with transfers.
 *
 * The web version runs a DFS worker (public/search-worker.js) with
 * maxDepth 2 (direct or one transfer) and a 500 m walking radius around
 * the start/end points. This is the same search space done as Dijkstra
 * over merged stops:
 *
 * - Nodes: merged (physical) stops near the start/end, plus every stop
 *   reachable by riding.
 * - Ride edges: board a route at stop i, alight at any later stop j.
 *   Cost = estimated ride minutes (route journey time jt spread over
 *   its stops when available, else distance-based) + waiting allowance.
 * - Walk edges: between merged stops within [WALK_RADIUS_M], cost =
 *   walking minutes at 80 m/min. Also start/end point walk legs.
 * - Transfer penalty discourages needless changes.
 *
 * Results are real routes/stops/fares from the database; durations are
 * estimates and labelled as such in the UI. No invented services:
 * routes are only used in their actual stop order.
 */
object Planner {

    const val WALK_RADIUS_M = 500.0
    private const val WALK_METERS_PER_MIN = 80.0
    private const val TRANSFER_PENALTY_MIN = 5.0
    private const val WAIT_ALLOWANCE_MIN = 4.0

    data class Leg(
        val route: RouteEntry,
        val co: String,
        val onSeq: Int,
        val offSeq: Int,
        val onStop: MergedStop,
        val offStop: MergedStop,
        val fare: Double?,
        val rideMinutes: Int,
    ) {
        val stopsAway: Int get() = offSeq - onSeq
    }

    data class Plan(
        val legs: List<Leg>,
        val walkMeters: Int,
        val totalMinutes: Int,
        val totalFare: Double?,
    ) {
        val transfers: Int get() = (legs.size - 1).coerceAtLeast(0)
    }

    fun distanceMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val r = 6371e3
        val phi1 = Math.toRadians(lat1)
        val phi2 = Math.toRadians(lat2)
        val dPhi = Math.toRadians(lat2 - lat1)
        val dLambda = Math.toRadians(lng2 - lng1)
        val a = sin(dPhi / 2) * sin(dPhi / 2) +
            cos(phi1) * cos(phi2) * sin(dLambda / 2) * sin(dLambda / 2)
        return r * 2 * atan2(sqrt(a), sqrt(1 - a))
    }

    /**
     * Plan from a start point to an end point (lat/lng). Returns up to
     * [limit] distinct plans sorted by estimated total time, then fare.
     * Runs on IO: builds indexes over the whole DB.
     */
    fun plan(
        db: Repository.Database,
        startLat: Double,
        startLng: Double,
        endLat: Double,
        endLng: Double,
        limit: Int = 10,
    ): List<Plan> {
        // merged stop lookup by (co, companyStopId)
        val mergedByCompanyStop = HashMap<Pair<String, String>, MergedStop>()
        for (stop in db.mergedStops) {
            for (pair in stop.companyStops) mergedByCompanyStop[pair] = stop
        }
        // routes serving each merged stop: stopId -> (route, co, seq)
        val routesAtMerged = HashMap<String, MutableList<Triple<RouteEntry, String, Int>>>()
        for (route in db.routes) {
            if (route.serviceType != "1") continue
            val co = route.primaryCo
            val stopIds = route.stops[co].orEmpty()
            stopIds.forEachIndexed { seq, stopId ->
                val merged = mergedByCompanyStop[co to stopId] ?: return@forEachIndexed
                routesAtMerged.getOrPut(merged.id) { ArrayList() } +=
                    Triple(route, co, seq)
            }
        }
        val mergedById = db.mergedStops.associateBy { it.id }

        // Spatial grid index so nearby() does not scan all 12k stops
        // on every Dijkstra expansion.
        val cellSize = 0.01 // ~1.1 km
        val grid = HashMap<Pair<Int, Int>, MutableList<MergedStop>>()
        for (stop in db.mergedStops) {
            val key = (stop.lat / cellSize).toInt() to (stop.lng / cellSize).toInt()
            grid.getOrPut(key) { ArrayList() } += stop
        }
        fun nearby(lat: Double, lng: Double, radius: Double): List<Pair<MergedStop, Double>> {
            val latCell = (lat / cellSize).toInt()
            val lngCell = (lng / cellSize).toInt()
            val out = ArrayList<Pair<MergedStop, Double>>()
            for (dLat in -1..1) {
                for (dLng in -1..1) {
                    for (stop in grid[latCell + dLat to lngCell + dLng].orEmpty()) {
                        val d = distanceMeters(lat, lng, stop.lat, stop.lng)
                        if (d <= radius) out += stop to d
                    }
                }
            }
            return out.sortedBy { it.second }
        }

        val startStops = nearby(startLat, startLng, WALK_RADIUS_M)
        val endStops = nearby(endLat, endLng, WALK_RADIUS_M)
        if (startStops.isEmpty() || endStops.isEmpty()) return emptyList()
        val endWalk = endStops.associate { it.first.id to it.second }

        // Dijkstra state: merged stop id, with the plan-so-far.
        data class State(
            val stopId: String,
            val cost: Double,
            val legs: List<Leg>,
            val walkMeters: Double,
        )
        // Best cost per (stop, legs used): arriving with fewer transfers
        // is a different state from arriving cheaper with more transfers.
        val bestCost = HashMap<Pair<String, Int>, Double>()
        val queue = PriorityQueue<State>(compareBy { it.cost })
        for ((stop, walk) in startStops) {
            val cost = walk / WALK_METERS_PER_MIN
            val key = stop.id to 0
            if (cost < (bestCost[key] ?: Double.MAX_VALUE)) {
                bestCost[key] = cost
                queue += State(stop.id, cost, emptyList(), walk)
            }
        }

        val results = ArrayList<Plan>()
        val seenSignatures = HashSet<String>()
        var expansions = 0
        while (queue.isNotEmpty() && results.size < limit * 3) {
            val state = queue.poll() ?: break
            if (state.cost >
                (bestCost[state.stopId to state.legs.size] ?: Double.MAX_VALUE) + 1e-9
            ) {
                continue
            }
            if (++expansions > 60_000) break
            val stop = mergedById[state.stopId] ?: continue

            // Arrive by walking to the destination.
            val endDistance = endWalk[state.stopId]
            if (endDistance != null && state.legs.isNotEmpty()) {
                val totalWalk = state.walkMeters + endDistance
                val totalMinutes = state.cost + endDistance / WALK_METERS_PER_MIN
                val signature = state.legs.joinToString(">") {
                    "${it.route.key}:${it.onSeq}-${it.offSeq}"
                }
                if (seenSignatures.add(signature)) {
                    val fares = state.legs.map { it.fare }
                    results += Plan(
                        legs = state.legs,
                        walkMeters = totalWalk.toInt(),
                        totalMinutes = totalMinutes.toInt().coerceAtLeast(1),
                        totalFare = if (fares.all { it != null }) {
                            fares.filterNotNull().sum()
                        } else {
                            null
                        },
                    )
                }
                if (results.size >= limit) break
                // Keep expanding: a slightly longer ride may walk less.
            }
            if (state.legs.size >= 3) continue // at most 2 transfers

            // Walk to nearby merged stops (transfer on foot).
            // Only from stops reached by riding, to bound the search.
            if (state.legs.isNotEmpty()) {
                for ((near, walk) in nearby(stop.lat, stop.lng, WALK_RADIUS_M)) {
                    if (near.id == stop.id) continue
                    val cost = state.cost + walk / WALK_METERS_PER_MIN
                    val key = near.id to state.legs.size
                    if (cost < (bestCost[key] ?: Double.MAX_VALUE)) {
                        bestCost[key] = cost
                        queue += State(
                            near.id, cost, state.legs, state.walkMeters + walk,
                        )
                    }
                }
            }

            // Ride each route serving this stop.
            val serving = routesAtMerged[state.stopId].orEmpty()
            for ((route, co, onSeq) in serving) {
                if (state.legs.any { it.route.key == route.key }) continue
                val stopIds = route.stops[co].orEmpty()
                if (onSeq >= stopIds.lastIndex) continue
                val perStopMinutes = rideMinutesPerStop(db, route, co)
                // Alight candidates: every later stop, but prune to stops
                // that are transfer points or near the destination, plus
                // the terminus, to keep the graph small.
                for (offSeq in onSeq + 1..stopIds.lastIndex) {
                    val offMerged = mergedByCompanyStop[co to stopIds[offSeq]]
                        ?: continue
                    val isNearEnd = endWalk.containsKey(offMerged.id)
                    val isTransfer = (routesAtMerged[offMerged.id]?.size ?: 0) > 1
                    if (!isNearEnd && !isTransfer && offSeq != stopIds.lastIndex) {
                        continue
                    }
                    val rideMinutes = perStopMinutes * (offSeq - onSeq)
                    val transferPenalty =
                        if (state.legs.isEmpty()) 0.0 else TRANSFER_PENALTY_MIN
                    val cost = state.cost + WAIT_ALLOWANCE_MIN +
                        transferPenalty + rideMinutes
                    val key = offMerged.id to (state.legs.size + 1)
                    if (cost >= (bestCost[key] ?: Double.MAX_VALUE)) {
                        // Still allow arrival recording via a distinct
                        // plan when this stop is near the end.
                        if (!isNearEnd) continue
                        if (cost > (bestCost[key] ?: Double.MAX_VALUE) + 15) {
                            continue
                        }
                    } else {
                        bestCost[key] = cost
                    }
                    val fare = route.fares?.getOrNull(onSeq)?.toDoubleOrNull()
                    queue += State(
                        stopId = offMerged.id,
                        cost = cost,
                        legs = state.legs + Leg(
                            route = route,
                            co = co,
                            onSeq = onSeq,
                            offSeq = offSeq,
                            onStop = stop,
                            offStop = offMerged,
                            fare = fare,
                            rideMinutes = rideMinutes.toInt().coerceAtLeast(1),
                        ),
                        walkMeters = state.walkMeters,
                    )
                }
            }
        }

        return results
            .sortedWith(compareBy({ it.totalMinutes }, { it.totalFare ?: 999.0 }))
            .distinctBy { plan ->
                plan.legs.joinToString(">") { it.route.route + it.route.destEn }
            }
            .take(limit)
    }

    /** Estimated minutes per stop segment for a route. */
    private fun rideMinutesPerStop(
        db: Repository.Database,
        route: RouteEntry,
        co: String,
    ): Double {
        val stopIds = route.stops[co].orEmpty()
        val segments = (stopIds.size - 1).coerceAtLeast(1)
        val journey = route.journeyTime?.toDoubleOrNull()
        if (journey != null && journey > 0) {
            return (journey / segments).coerceIn(0.5, 15.0)
        }
        // Distance-based fallback: average segment length at ~25 km/h
        // plus dwell. Ferries/MTR get their own typical speeds.
        var totalMeters = 0.0
        var counted = 0
        for (i in 0 until stopIds.lastIndex) {
            val a = db.stopById[stopIds[i]] ?: continue
            val b = db.stopById[stopIds[i + 1]] ?: continue
            totalMeters += distanceMeters(a.lat, a.lng, b.lat, b.lng)
            counted++
        }
        if (counted == 0) return 2.0
        val avgMeters = totalMeters / counted
        val speedMPerMin = when (co) {
            "mtr" -> 550.0
            "sunferry", "hkkf", "fortuneferry" -> 450.0
            "lightRail" -> 300.0
            else -> 380.0
        }
        return (avgMeters / speedMPerMin + 0.4).coerceIn(0.5, 20.0)
    }
}

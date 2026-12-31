package com.ldlywt.hkbuseta.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs

/**
 * Data layer on Retrofit + OkHttp + Kotlinx Serialization + Coroutines.
 * Same sources as the web version (hk-bus-eta npm package):
 *
 * Route/stop/fare database (HK Bus Crawling):
 *   https://data.hkbus.app/routeFareList.min.json (+ .md5, mirror fallback)
 *
 * Live ETA per operator: KMB, Citybus, NLB, GMB, MTR, Light Rail,
 * MTR Bus, Sun Ferry, Hong Kong & Kowloon Ferry; Fortune Ferry has no
 * working live API upstream, so its ETAs come from the timetable (freq)
 * in the route database, exactly like hk-bus-eta.
 *
 * Extras: HKO weather warnings, app notices (notice.hkbus.app),
 * special traffic news (TD XML), address search (map.gov.hk).
 */
class Repository(context: Context) {

    private val cacheFile = File(context.filesDir, "routeFareList.min.json")
    private val md5File = File(context.filesDir, "routeFareList.md5")

    data class Database(
        val routes: List<RouteEntry>,
        val routeByKey: Map<String, RouteEntry>,
        val stopById: Map<String, StopEntry>,
        val mergedStops: List<MergedStop>,
        /** (company, companyStopId) -> routes serving it, with stop index. */
        val routesByCompanyStop: Map<Pair<String, String>, List<Pair<RouteEntry, Int>>>,
        /** Public holiday dates "yyyyMMdd" from the DB. */
        val holidays: List<String>,
        /** serviceDayId -> 7 flags ("1"/"0"), index 0 = Sunday/holiday. */
        val serviceDayMap: Map<String, List<String>>,
    ) {
        fun isHoliday(date: LocalDate = LocalDate.now(HK_ZONE)): Boolean =
            date.dayOfWeek.value == 7 ||
                holidays.contains(date.format(HOLIDAY_FORMAT))

        /** Whether a route runs today per its freq service days. */
        fun runsToday(route: RouteEntry, date: LocalDate = LocalDate.now(HK_ZONE)): Boolean {
            val freq = route.freq ?: return true
            if (freq.isEmpty()) return true
            val dayIndex = if (isHoliday(date)) 0 else date.dayOfWeek.value % 7
            return freq.keys.any { serviceDayMap[it]?.getOrNull(dayIndex) == "1" }
        }
    }

    /**
     * Load DB from cache when unchanged, otherwise download. Downloaded
     * data is parsed before it replaces the cache, and cache writes are
     * atomic (temp file + rename), so a truncated download or a killed
     * process can never leave a corrupt cache. A corrupt cache falls back
     * to re-downloading instead of failing.
     */
    suspend fun loadDatabase(forceRefresh: Boolean = false): Database =
        withContext(Dispatchers.IO) {
            val remoteMd5 = if (forceRefresh) null else fetchMd5()
            val cachedMd5 = if (md5File.exists()) md5File.readText().trim() else null
            val cacheUsable = cacheFile.exists() && cacheFile.length() > 0
            if (cacheUsable && !forceRefresh && remoteMd5 != null && remoteMd5 == cachedMd5) {
                runCatching { return@withContext parseDatabase(cacheFile.readText()) }
                // Corrupt cache: fall through and re-download.
            }
            val downloaded = downloadDb()
            if (downloaded != null) {
                val parsed = runCatching { parseDatabase(downloaded) }.getOrNull()
                if (parsed != null) {
                    writeAtomically(cacheFile, downloaded)
                    (remoteMd5 ?: fetchMd5())?.let { writeAtomically(md5File, it) }
                    return@withContext parsed
                }
                // Invalid download: keep serving the old cache if there is one.
            }
            if (cacheUsable) {
                runCatching { return@withContext parseDatabase(cacheFile.readText()) }
            }
            throw IllegalStateException("Route database download failed and no usable cache exists")
        }

    private fun writeAtomically(target: File, text: String) {
        val tmp = File(target.parentFile, target.name + ".tmp")
        try {
            tmp.writeText(text)
            if (!tmp.renameTo(target)) {
                target.writeText(text)
                tmp.delete()
            }
        } catch (e: Exception) {
            tmp.delete()
            // Cache write failure is not fatal; the parsed DB is still returned.
        }
    }

    private suspend fun fetchMd5(): String? =
        runCatching { Network.hkbus.routeFareListMd5().string().trim() }.getOrNull()
            ?: runCatching {
                Network.generic.getText(
                    "https://hkbus.github.io/hk-bus-crawling/routeFareList.md5",
                ).string().trim()
            }.getOrNull()

    private suspend fun downloadDb(): String? =
        runCatching { Network.hkbus.routeFareList().string() }.getOrNull()
            ?: runCatching {
                Network.generic.getText(
                    "https://hkbus.github.io/hk-bus-crawling/routeFareList.min.json",
                ).string()
            }.getOrNull()

    private fun parseDatabase(jsonText: String): Database {
        val root = Network.json.parseToJsonElement(jsonText).jsonObject

        val stopById = HashMap<String, StopEntry>()
        val stopList = root["stopList"]?.jsonObject ?: JsonObject(emptyMap())
        for ((id, value) in stopList) {
            val o = value as? JsonObject ?: continue
            val loc = o["location"] as? JsonObject
            val name = o["name"] as? JsonObject
            stopById[id] = StopEntry(
                id = id,
                lat = loc?.get("lat")?.jsonPrimitive?.doubleOrNull ?: 0.0,
                lng = loc?.get("lng")?.jsonPrimitive?.doubleOrNull ?: 0.0,
                nameZh = name.str("zh"),
                nameEn = name.str("en"),
            )
        }

        val routes = ArrayList<RouteEntry>()
        val routeList = root["routeList"]?.jsonObject ?: JsonObject(emptyMap())
        for ((key, value) in routeList) {
            val o = value as? JsonObject ?: continue
            val co = o["co"].toStringList()
            val stops = HashMap<String, List<String>>()
            (o["stops"] as? JsonObject)?.forEach { (c, arr) ->
                stops[c] = arr.toStringList()
            }
            val bound = HashMap<String, String>()
            (o["bound"] as? JsonObject)?.forEach { (c, b) ->
                bound[c] = (b as? JsonPrimitive)?.contentOrNull ?: ""
            }
            val freq = (o["freq"] as? JsonObject)?.mapValues { (_, dayFreq) ->
                (dayFreq as? JsonObject)?.mapValues { (_, range) ->
                    (range as? JsonArray)?.toStringList()
                } ?: emptyMap()
            }
            routes += RouteEntry(
                key = key,
                route = o.str("route"),
                co = co,
                origZh = (o["orig"] as? JsonObject).str("zh"),
                origEn = (o["orig"] as? JsonObject).str("en"),
                destZh = (o["dest"] as? JsonObject).str("zh"),
                destEn = (o["dest"] as? JsonObject).str("en"),
                fares = (o["fares"] as? JsonArray)?.toStringList(),
                serviceType = o.str("serviceType").ifBlank { "1" },
                stops = stops,
                bound = bound,
                gtfsId = o.strOrNull("gtfsId"),
                nlbId = o.strOrNull("nlbId"),
                journeyTime = o.strOrNull("jt"),
                faresHoliday = (o["faresHoliday"] as? JsonArray)?.toStringList(),
                freq = freq,
                destZhHans = ZhHans.toSimplified((o["dest"] as? JsonObject).str("zh")),
                origZhHans = ZhHans.toSimplified((o["orig"] as? JsonObject).str("zh")),
                destEnLower = (o["dest"] as? JsonObject).str("en").lowercase(),
                origEnLower = (o["orig"] as? JsonObject).str("en").lowercase(),
            )
        }

        val mergedStops = ArrayList<MergedStop>()
        val stopMap = root["stopMap"]?.jsonObject ?: JsonObject(emptyMap())
        for ((id, value) in stopMap) {
            val base = stopById[id] ?: continue
            val tuples = value as? JsonArray ?: continue
            val companyStops = ArrayList<Pair<String, String>>()
            for (tuple in tuples) {
                val pair = tuple as? JsonArray ?: continue
                if (pair.size >= 2) {
                    val c = (pair[0] as? JsonPrimitive)?.contentOrNull ?: continue
                    val sid = (pair[1] as? JsonPrimitive)?.contentOrNull ?: continue
                    companyStops += c to sid
                }
            }
            if (companyStops.isNotEmpty()) {
                mergedStops += MergedStop(
                    id = id,
                    lat = base.lat,
                    lng = base.lng,
                    nameZh = base.nameZh,
                    nameEn = base.nameEn,
                    companyStops = companyStops,
                    nameZhHans = ZhHans.toSimplified(base.nameZh),
                    nameEnLower = base.nameEn.lowercase(),
                )
            }
        }

        val routesByCompanyStop =
            HashMap<Pair<String, String>, MutableList<Pair<RouteEntry, Int>>>()
        for (route in routes) {
            for ((co, stopIds) in route.stops) {
                stopIds.forEachIndexed { index, stopId ->
                    routesByCompanyStop.getOrPut(co to stopId) { ArrayList() } +=
                        route to index
                }
            }
        }

        val holidays = root["holidays"].toStringList()
        val serviceDayMap = (root["serviceDayMap"] as? JsonObject)
            ?.mapValues { (_, v) -> v.toStringList() } ?: emptyMap()

        return Database(
            routes = routes,
            routeByKey = routes.associateBy { it.key },
            stopById = stopById,
            mergedStops = mergedStops,
            routesByCompanyStop = routesByCompanyStop,
            holidays = holidays,
            serviceDayMap = serviceDayMap,
        )
    }

    // ------------------------------------------------------------------ ETA

    /**
     * Live ETA for [route] at stop index [seq] (0-based, in the primary
     * company's stop list unless [co] is given).
     */
    suspend fun fetchEtas(
        db: Database,
        route: RouteEntry,
        seq: Int,
        co: String = route.primaryCo,
        language: DataLanguage = DataLanguage.TRADITIONAL,
        singleCompany: Boolean = false,
    ): EtaState {
        // Joint-operated routes: upstream hk-bus-eta queries every
        // company and merges; seq indexes each company's stop list.
        if (route.co.size > 1 && !singleCompany) {
            val merged = route.co.flatMap { company ->
                val state = fetchEtas(db, route, seq, company, language, singleCompany = true)
                (state as? EtaState.Loaded)?.etas.orEmpty()
            }
            val timed = merged.filter { it.etaMillis != null }
            val result = (if (timed.isNotEmpty()) timed else merged)
                .sortedWith(compareBy(nullsLast()) { it.etaMillis })
            return if (result.isEmpty()) EtaState.NoData else EtaState.Loaded(result)
        }
        val stopId = route.stops[co]?.getOrNull(seq) ?: return EtaState.NoData
        return try {
            val etas = when (co) {
                "kmb" -> etaKmb(route, stopId, seq)
                "ctb" -> etaCtb(route, stopId, seq)
                "nlb" -> etaNlb(route, stopId, language)
                "gmb" -> etaGmb(route, stopId, seq)
                "mtr" -> etaMtr(db, route, stopId)
                "lightRail" -> etaLightRail(route, stopId)
                "lrtfeeder" -> etaLrtFeeder(route, stopId, language)
                "sunferry" -> etaSunFerry(db, route, seq)
                "hkkf" -> etaHkkf(db, route, seq)
                "fortuneferry" -> etaFortuneFerry(db, route, seq)
                else -> return EtaState.NoData
            }
            // Upstream: if any timed ETA exists, remark-only rows drop.
            val timedOnly = if (etas.any { it.etaMillis != null }) {
                etas.filter { it.etaMillis != null }
            } else {
                etas
            }
            val sorted = timedOnly.sortedWith(compareBy(nullsLast()) { it.etaMillis })
            val cutoff = System.currentTimeMillis() - 90_000L
            val upcoming = sorted.filter { it.etaMillis == null || it.etaMillis >= cutoff }
            val result = if (upcoming.isNotEmpty()) upcoming else sorted
            if (result.isEmpty()) EtaState.NoData else EtaState.Loaded(result)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            EtaState.Failed(e.message ?: "ETA request failed")
        }
    }

    private suspend fun etaKmb(route: RouteEntry, stopId: String, seq: Int): List<EtaEntry> {
        val data = Network.kmb.eta(stopId, route.route, route.serviceType).data
        val bound = route.bound["kmb"] ?: ""
        val rows = data.filter { it.dir == bound }
            .sortedBy { abs(it.seq - seq) }
        if (rows.isEmpty()) return emptyList()
        val nearestSeq = rows.first().seq
        return rows.filter { it.seq == nearestSeq }
            .filter {
                route.co.size > 1 ||
                    route.serviceType != it.serviceType ||
                    it.seq == seq + 1
            }
            .filter {
                // Circular route: at the terminus (first == last stop) only
                // the departure seq is valid, as in upstream hk-bus-eta.
                val stops = route.stops["kmb"].orEmpty()
                stops.firstOrNull() != stops.lastOrNull() ||
                    stopId != stops.firstOrNull() ||
                    it.seq == seq + 1
            }
            .map {
                EtaEntry(
                    etaMillis = parseIso(it.eta),
                    remarkZh = it.remarkTc,
                    remarkEn = it.remarkEn,
                    destZh = it.destTc,
                    destEn = it.destEn,
                    co = "kmb",
                )
            }
    }

    private suspend fun etaCtb(route: RouteEntry, stopId: String, seq: Int): List<EtaEntry> {
        val data = Network.dataGov.citybusEta(stopId, route.route).data
        val bound = route.bound["ctb"] ?: ""
        val rows = data.filter { bound.contains(it.dir) }
            .sortedBy { abs(it.seq - seq) }
        if (rows.isEmpty()) return emptyList()
        val nearestSeq = rows.first().seq
        return rows.filter { it.seq == nearestSeq }.map {
            EtaEntry(
                etaMillis = parseIso(it.eta),
                remarkZh = it.remarkTc,
                remarkEn = it.remarkEn,
                destZh = it.destTc,
                destEn = it.destEn,
                co = "ctb",
            )
        }
    }

    private suspend fun etaNlb(
        route: RouteEntry,
        stopId: String,
        language: DataLanguage,
    ): List<EtaEntry> {
        val nlbId = route.nlbId ?: return emptyList()
        val lang = if (language == DataLanguage.ENGLISH) "en" else "zh"
        val root = Network.dataGov.nlbEta(
            routeId = nlbId,
            stopId = stopId,
            language = lang,
        )
        val out = ArrayList<EtaEntry>()
        for (e in root.estimatedArrivals) {
            val time = e.estimatedArrivalTime ?: continue
            val scheduled = e.departed != "1" || e.noGPS == "1"
            out += EtaEntry(
                etaMillis = parseIso(time.replace(" ", "T") + ".000+08:00"),
                remarkZh = if (scheduled) "預定班次" else "",
                remarkEn = if (scheduled) "Scheduled" else "",
                destZh = if (lang == "zh") e.routeVariantName else "",
                destEn = if (lang == "en") e.routeVariantName else "",
                co = "nlb",
            )
        }
        if (out.isEmpty()) {
            root.message?.takeIf { it.isNotBlank() }?.let { msg ->
                out += EtaEntry(
                    null,
                    if (lang == "zh") msg else "",
                    if (lang == "en") msg else "",
                    "", "", "nlb",
                )
            }
        }
        return out
    }

    private suspend fun etaGmb(route: RouteEntry, stopId: String, seq: Int): List<EtaEntry> {
        val gtfsId = route.gtfsId ?: return emptyList()
        val data = Network.gmb.eta(gtfsId, stopId).data
        val bound = route.bound["gmb"] ?: ""
        val out = ArrayList<EtaEntry>()
        for (row in data) {
            val boundMatches =
                (bound == "O" && row.routeSeq == 1) || (bound == "I" && row.routeSeq == 2)
            if (!boundMatches) continue
            if (row.stopSeq != seq + 1) continue
            if (row.enabled) {
                for (e in row.eta) {
                    out += EtaEntry(
                        etaMillis = parseIso(e.timestamp),
                        remarkZh = e.remarksTc,
                        remarkEn = e.remarksEn,
                        destZh = "",
                        destEn = "",
                        co = "gmb",
                    )
                }
            } else {
                out += EtaEntry(
                    etaMillis = null,
                    remarkZh = row.descriptionTc,
                    remarkEn = row.descriptionEn,
                    destZh = "",
                    destEn = "",
                    co = "gmb",
                )
            }
        }
        return out
    }

    private suspend fun etaMtr(
        db: Database,
        route: RouteEntry,
        stopId: String,
    ): List<EtaEntry> {
        val root = runCatching {
            Network.dataGov.mtrSchedule(route.route, stopId)
        }.getOrNull() ?: runCatching {
            val text = Network.generic.getText(
                "https://mtr.hkbus.app/?line=${route.route}&sta=$stopId",
            ).string()
            Network.json.decodeFromString<MtrScheduleResponse>(text)
        }.getOrNull() ?: return emptyList()
        if (root.status == 0) {
            val msg = root.message
                ?.replace("Please click here for more information.", "")?.trim()
            return if (msg.isNullOrBlank()) emptyList()
            else listOf(EtaEntry(null, msg, msg, "", "", "mtr"))
        }
        val bound = route.bound["mtr"] ?: ""
        val direction = if (bound.endsWith("UT")) "UP" else "DOWN"
        val arrElement = (root.data as? JsonObject)
            ?.get("${route.route}-$stopId") as? JsonObject
        val trains = arrElement?.get(direction)?.let {
            runCatching {
                Network.json.decodeFromJsonElement<List<MtrTrainDto>>(it)
            }.getOrNull()
        } ?: return emptyList()
        return trains.map { e ->
            val destStop = db.stopById[e.dest]
            EtaEntry(
                etaMillis = parseIso(e.time.replace(" ", "T") + "+08:00"),
                remarkZh = "${e.plat}號月台",
                remarkEn = "Platform ${e.plat}",
                destZh = destStop?.nameZh ?: "",
                destEn = destStop?.nameEn ?: "",
                co = "mtr",
            )
        }
    }

    private suspend fun etaLightRail(route: RouteEntry, stopId: String): List<EtaEntry> {
        val stationId = stopId.drop(2)
        val platforms = Network.dataGov.lightRailSchedule(stationId).platformList
        val out = ArrayList<EtaEntry>()
        var allEnded = platforms.isNotEmpty()
        for (platform in platforms) {
            if (!platform.endServiceStatus) allEnded = false
            for (e in platform.routeList) {
                val matchesRoute = route.route == e.routeNo ||
                    route.route == e.additionalInfo1
                val matchesDest = e.destCh == route.destZh ||
                    e.destEn.contains("Circular")
                if (!matchesRoute || !matchesDest || e.stop != 0) continue
                // time_en looks like "8 mins", "Arriving", "Departing" or "-".
                val waitMin = e.timeEn.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
                val carsZh = if (e.trainLength > 0) {
                    " - " + "▭".repeat(e.trainLength)
                } else ""
                out += EtaEntry(
                    etaMillis = System.currentTimeMillis() + waitMin * 60_000L,
                    remarkZh = "${platform.platformId}號月台$carsZh" +
                        if (e.routeRemarkChi2.isNotBlank()) " - ${e.routeRemarkChi2}" else "",
                    remarkEn = "Platform ${platform.platformId}$carsZh" +
                        if (e.routeRemarkEng2.isNotBlank()) " - ${e.routeRemarkEng2}" else "",
                    destZh = e.destCh,
                    destEn = e.destEn,
                    co = "lightRail",
                )
            }
        }
        if (out.isEmpty() && allEnded) {
            out += EtaEntry(
                null,
                "此站今日服務已經終止",
                "This stop's service for today has ended",
                "", "", "lightRail",
            )
        }
        return out
    }

    private suspend fun etaLrtFeeder(
        route: RouteEntry,
        stopId: String,
        language: DataLanguage,
    ): List<EtaEntry> {
        val lang = if (language == DataLanguage.ENGLISH) "en" else "zh"
        val root = Network.dataGov.mtrBusSchedule(
            MtrBusRequest(language = lang, routeName = route.route),
        )
        val out = ArrayList<EtaEntry>()
        for (stop in root.busStop) {
            if (stop.busStopId != stopId) continue
            for (bus in stop.bus) {
                val seconds = (if (bus.arrivalTimeInSecond == "108000") {
                    bus.departureTimeInSecond
                } else {
                    bus.arrivalTimeInSecond
                }).toLongOrNull() ?: continue
                val apiRemark = stop.busStopRemark?.takeIf { it.isNotBlank() }
                    ?: bus.busRemark?.takeIf { it.isNotBlank() } ?: ""
                val scheduled = bus.isScheduled == "1"
                out += EtaEntry(
                    etaMillis = System.currentTimeMillis() + seconds * 1000L,
                    remarkZh = apiRemark.ifBlank { if (scheduled) "預定班次" else "" },
                    remarkEn = apiRemark.ifBlank { if (scheduled) "Scheduled" else "" },
                    destZh = "",
                    destEn = "",
                    co = "lrtfeeder",
                )
            }
        }
        if (root.busStop.isEmpty()) {
            root.routeStatusRemarkTitle?.takeIf { it.isNotBlank() }?.let { msg ->
                out += EtaEntry(
                    null,
                    if (lang == "zh") msg else "",
                    if (lang == "en") msg else "",
                    "", "", "lrtfeeder",
                )
            }
        }
        return out
    }

    // ------------------------------------------------------------- ferries

    /**
     * Sun Ferry: live API gives departures/arrivals; at the origin pier
     * (seq 0) show upcoming departures plus timetable departures after
     * them, at the destination (seq 1) show vessel ETAs. Mirrors
     * hk-bus-eta sunferry.ts.
     */
    private suspend fun etaSunFerry(
        db: Database,
        route: RouteEntry,
        seq: Int,
    ): List<EtaEntry> {
        if (seq > 1) return emptyList()
        val response = runCatching { Network.sunFerry.eta(route.route) }.getOrNull()
        val generated = parseIso(response?.generatedTimestamp)
            ?: System.currentTimeMillis()
        data class ApiEta(
            val departMillis: Long?,
            val etaMillis: Long?,
            val remarkZh: String,
            val remarkEn: String,
            val destZh: String,
            val destEn: String,
        )
        val apiEtas = response?.data.orEmpty().map { d ->
            val destZh = ferryDest(d.routeTc)
            val destEn = ferryDest(d.routeEn)
            ApiEta(
                departMillis = guessTimeMillis(d.departTime, generated),
                etaMillis = d.eta?.let { guessTimeMillis(it, generated) },
                remarkZh = d.remarkTc ?: "",
                remarkEn = d.remarkEn ?: "",
                destZh = destZh,
                destEn = destEn,
            )
        }
        val now = System.currentTimeMillis()
        return if (seq == 0) {
            val greatestDepart = apiEtas.mapNotNull { it.departMillis }.maxOrNull()
            val live = apiEtas
                .filter { (it.departMillis ?: 0) >= now - 60_000 && it.etaMillis == null }
                .map {
                    EtaEntry(
                        etaMillis = it.departMillis,
                        remarkZh = listOf(it.remarkZh, "預定班次")
                            .filter { s -> s.isNotBlank() }.joinToString("；"),
                        remarkEn = listOf(it.remarkEn, "Scheduled")
                            .filter { s -> s.isNotBlank() }.joinToString("; "),
                        destZh = it.destZh,
                        destEn = it.destEn,
                        co = "sunferry",
                    )
                }
            val timetableFrom = maxOf(now, (greatestDepart ?: now) + 60_000)
            val timetable = upcomingTimetable(db, route, timetableFrom)
                .filter { it - now < 180 * 60_000L }
                .map { scheduledEta(it, "sunferry") }
            live + timetable
        } else {
            apiEtas.filter { it.etaMillis != null }.map {
                EtaEntry(
                    etaMillis = it.etaMillis,
                    remarkZh = it.remarkZh,
                    remarkEn = it.remarkEn,
                    destZh = it.destZh,
                    destEn = it.destEn,
                    co = "sunferry",
                )
            }
        }
    }

    /** HKKF: timetable departures at origin, live ETA at destination. */
    private suspend fun etaHkkf(
        db: Database,
        route: RouteEntry,
        seq: Int,
    ): List<EtaEntry> {
        val now = System.currentTimeMillis()
        return when (seq) {
            0 -> upcomingTimetable(db, route, now)
                .filter { it - now < 180 * 60_000L }
                .map { scheduledEta(it, "hkkf") }
            1 -> {
                val bound = if (route.bound["hkkf"] == "I") "inbound" else "outbound"
                val response = runCatching {
                    Network.hkkf.eta(route.route.drop(2), bound)
                }.getOrNull()
                response?.data.orEmpty().mapNotNull { d ->
                    parseIso(d.eta)?.let {
                        EtaEntry(it, "", "", "", "", "hkkf")
                    }
                }
            }
            else -> emptyList()
        }
    }

    /**
     * Fortune Ferry: the official ETA API is broken upstream, so
     * hk-bus-eta serves timetable departures only. Same here.
     */
    private fun etaFortuneFerry(
        db: Database,
        route: RouteEntry,
        seq: Int,
    ): List<EtaEntry> {
        if (seq >= 1) return emptyList()
        val now = System.currentTimeMillis()
        return upcomingTimetable(db, route, now)
            .filter { it - now < 180 * 60_000L }
            .map { scheduledEta(it, "fortuneferry") }
    }

    private fun scheduledEta(millis: Long, co: String) = EtaEntry(
        etaMillis = millis,
        remarkZh = "預定班次",
        remarkEn = "Scheduled",
        destZh = "",
        destEn = "",
        co = co,
    )

    private fun ferryDest(routeName: String): String {
        val inner = Regex("""\((.*)\)""").find(routeName)?.groupValues?.get(1)
            ?: routeName
        return inner.split("-").map { it.trim() }.getOrElse(1) { "" }
    }

    /** "HH:mm" on the generated date, choosing the closest of -1/0/+1 day. */
    private fun guessTimeMillis(hhmm: String, generatedMillis: Long): Long? {
        val parts = hhmm.split(":")
        if (parts.size != 2) return null
        val hour = parts[0].toIntOrNull() ?: return null
        val minute = parts[1].toIntOrNull() ?: return null
        val generated = LocalDateTime.ofInstant(
            java.time.Instant.ofEpochMilli(generatedMillis), HK_ZONE,
        )
        val candidates = listOf(-1L, 0L, 1L).map { offset ->
            generated.toLocalDate().plusDays(offset)
                .atTime(hour % 24, minute)
                .atZone(HK_ZONE).toInstant().toEpochMilli()
        }
        return candidates.minByOrNull { abs(it - generatedMillis) }
    }

    /**
     * Upcoming exact departures from the route timetable (freq entries
     * with a null range), scanning today and tomorrow with the correct
     * service-day flags. Used for ferries, as in hk-bus-eta
     * getUpcomingFerry.
     */
    fun upcomingTimetable(
        db: Database,
        route: RouteEntry,
        fromMillis: Long,
    ): List<Long> {
        val freq = route.freq ?: return emptyList()
        val from = LocalDateTime.ofInstant(
            java.time.Instant.ofEpochMilli(fromMillis), HK_ZONE,
        )
        val out = sortedSetOf<Long>()
        for (dayOffset in 0..1) {
            val date = from.toLocalDate().plusDays(dayOffset.toLong())
            val dayIndex = if (db.isHoliday(date)) 0 else date.dayOfWeek.value % 7
            for ((serviceId, dayFreq) in freq) {
                if (db.serviceDayMap[serviceId]?.getOrNull(dayIndex) != "1") continue
                for ((start, range) in dayFreq) {
                    if (range != null) continue // headway range, not exact
                    val millis = hhmmToMillis(date, start) ?: continue
                    if (millis >= fromMillis) out += millis
                }
            }
        }
        return out.toList()
    }

    /**
     * Timetable rows for display: for the service day matching [date],
     * (start "HH:mm", end "HH:mm" or null, headway minutes or null).
     */
    fun timetableRows(
        db: Database,
        route: RouteEntry,
        date: LocalDate = LocalDate.now(HK_ZONE),
    ): List<Triple<String, String?, Int?>> {
        val freq = route.freq ?: return emptyList()
        val dayIndex = if (db.isHoliday(date)) 0 else date.dayOfWeek.value % 7
        val rows = ArrayList<Triple<String, String?, Int?>>()
        for ((serviceId, dayFreq) in freq) {
            if (db.serviceDayMap[serviceId]?.getOrNull(dayIndex) != "1") continue
            for ((start, range) in dayFreq) {
                rows += Triple(
                    formatHhmm(start),
                    range?.getOrNull(0)?.let { formatHhmm(it) },
                    range?.getOrNull(1)?.toIntOrNull()?.div(60),
                )
            }
        }
        return rows.sortedBy { it.first }
    }

    private fun formatHhmm(value: String): String {
        val v = value.padStart(4, '0')
        val hour = v.take(2).toIntOrNull() ?: return value
        return "%02d:%s".format(hour % 24, v.drop(2))
    }

    private fun hhmmToMillis(date: LocalDate, hhmm: String): Long? {
        val v = hhmm.padStart(4, '0')
        val hour = v.take(2).toIntOrNull() ?: return null
        val minute = v.drop(2).take(2).toIntOrNull() ?: return null
        // Timetable times can exceed 24:00 (after-midnight services).
        return date.atTime(LocalTime.of(hour % 24, minute))
            .plusDays((hour / 24).toLong())
            .atZone(HK_ZONE).toInstant().toEpochMilli()
    }

    // --------------------------------------------------------------- extras

    /** HKO weather warnings currently in force (warnsum). */
    /** Null on fetch failure, so callers can keep the previous list. */
    suspend fun fetchWeatherWarnings(language: DataLanguage): List<WeatherWarning>? {
        val lang = when (language) {
            DataLanguage.ENGLISH -> "en"
            DataLanguage.SIMPLIFIED -> "sc"
            DataLanguage.TRADITIONAL -> "tc"
        }
        return runCatching {
            Network.weather.warnings(language = lang).values
                .filter { it.actionCode != "CANCEL" }
                .map { WeatherWarning(it.code, it.name, it.issueTime) }
        }.getOrNull()
    }

    /** App notices from notice.hkbus.app (same source as web NoticeCard). */
    suspend fun fetchAppNotices(language: DataLanguage): List<NoticeItem>? =
        runCatching {
            val text = Network.generic.getText("https://notice.hkbus.app/notices.json")
                .string()
            val items = Network.json.parseToJsonElement(text) as? JsonArray
                ?: JsonArray(emptyList())
            val langKey = if (language == DataLanguage.ENGLISH) "en" else "zh"
            val now = System.currentTimeMillis()
            items.mapNotNull { element ->
                val o = element as? JsonObject ?: return@mapNotNull null
                if ((o["isShown"] as? JsonPrimitive)?.contentOrNull == "false") {
                    return@mapNotNull null
                }
                val start = parseIso(o.strOrNull("startDate"))
                val end = parseIso(o.strOrNull("endDate"))
                if (start != null && now < start) return@mapNotNull null
                if (end != null && now > end) return@mapNotNull null
                val contentLines = ((o["content"] as? JsonObject)
                    ?.get(langKey) as? JsonArray)?.toStringList().orEmpty()
                val title = contentLines.firstOrNull().orEmpty()
                if (title.isBlank()) return@mapNotNull null
                val link = ((o["link"] as? JsonObject)?.get(langKey)
                    as? JsonPrimitive)?.contentOrNull
                    ?: o.strOrNull("url") ?: ""
                NoticeItem(
                    title = title,
                    content = contentLines.drop(1).joinToString("\n"),
                    date = o.strOrNull("startDate")?.take(10) ?: "",
                    url = link,
                )
            }
        }.getOrNull()

    /** Special traffic news from the Transport Department (XML). */
    suspend fun fetchTrafficNews(language: DataLanguage): List<NoticeItem>? =
        runCatching {
            val langPath = if (language == DataLanguage.ENGLISH) "en" else "tc"
            val xml = Network.generic.getText(
                "https://resource.data.one.gov.hk/td/$langPath/specialtrafficnews.xml",
            ).string()
            parseTrafficNewsXml(xml, language)
        }.getOrNull()

    private fun parseTrafficNewsXml(
        xml: String,
        language: DataLanguage,
    ): List<NoticeItem> {
        fun tag(block: String, name: String): String =
            Regex("<$name>(.*?)</$name>", RegexOption.DOT_MATCHES_ALL)
                .find(block)?.groupValues?.get(1)
                ?.replace(Regex("<[^>]+>"), "")
                ?.replace("&amp;", "&")?.replace("&lt;", "<")
                ?.replace("&gt;", ">")?.replace("&quot;", "\"")
                ?.trim() ?: ""
        val blocks = Regex(
            "<message>(.*?)</message>",
            RegexOption.DOT_MATCHES_ALL,
        ).findAll(xml).map { it.groupValues[1] }.toList()
        val textTag = if (language == DataLanguage.ENGLISH) "EngText" else "ChinText"
        val shortTag = if (language == DataLanguage.ENGLISH) "EngShort" else "ChinShort"
        return blocks.mapNotNull { block ->
            val content = tag(block, textTag)
            val title = tag(block, shortTag).ifBlank { content }
            if (title.isBlank()) return@mapNotNull null
            NoticeItem(
                title = title,
                content = if (content == title) "" else content,
                date = tag(block, "ReferenceDate"),
            )
        }
    }

    /** Address search via map.gov.hk, HK1980 grid converted to WGS84. */
    suspend fun searchAddress(query: String): List<AddressResult> {
        if (query.isBlank()) return emptyList()
        return runCatching {
            Network.address.search(query).map { dto ->
                val (lat, lng) = HkGrid.toWgs84(dto.x, dto.y)
                AddressResult(
                    nameZh = dto.nameZH,
                    nameEn = dto.nameEN,
                    addressZh = dto.addressZH,
                    addressEn = dto.addressEN,
                    lat = lat,
                    lng = lng,
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun parseIso(value: String?): Long? {
        if (value.isNullOrBlank()) return null
        return runCatching {
            OffsetDateTime.parse(value, DateTimeFormatter.ISO_OFFSET_DATE_TIME)
                .toInstant().toEpochMilli()
        }.getOrElse {
            runCatching {
                LocalDateTime.parse(
                    value,
                    DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss"),
                ).atZone(HK_ZONE).toInstant().toEpochMilli()
            }.getOrNull()
        }
    }

    companion object {
        val HK_ZONE: ZoneId = ZoneId.of("Asia/Hong_Kong")
        private val HOLIDAY_FORMAT: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyyMMdd")
    }
}

private fun JsonObject?.str(name: String): String =
    (this?.get(name) as? JsonPrimitive)?.contentOrNull ?: ""

private fun JsonObject.strOrNull(name: String): String? =
    (this[name] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

private fun JsonElement?.toStringList(): List<String> =
    (this as? JsonArray)?.map {
        (it as? JsonPrimitive)?.contentOrNull ?: ""
    } ?: emptyList()


package com.ldlywt.hkbuseta.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Data layer. Uses the exact same sources as the web version
 * (hk-bus-eta npm package):
 *
 * Route/stop/fare database (HK Bus Crawling):
 *   https://data.hkbus.app/routeFareList.min.json
 *   fallback https://hkbus.github.io/hk-bus-crawling/routeFareList.min.json
 *   (+ routeFareList.md5 for change detection)
 *
 * Live ETA per operator:
 *   KMB        https://data.etabus.gov.hk/v1/transport/kmb/eta/{stopId}/{route}/{serviceType}
 *   Citybus    https://rt.data.gov.hk/v2/transport/citybus/eta/CTB/{stopId}/{route}
 *   NLB        https://rt.data.gov.hk/v2/transport/nlb/stop.php?action=estimatedArrivals&routeId=&stopId=&language=
 *   GMB        https://data.etagmb.gov.hk/eta/route-stop/{gtfsId}/{stopId}
 *   MTR        https://rt.data.gov.hk/v1/transport/mtr/getSchedule.php?line=&sta=
 *   Light Rail https://rt.data.gov.hk/v1/transport/mtr/lrt/getSchedule?station_id=&with_special=1
 *   MTR Bus    POST https://rt.data.gov.hk/v1/transport/mtr/bus/getSchedule
 *   Ferries (sunferry/hkkf/fortuneferry) have no live integration here and
 *   report [EtaState.NoData] instead of invented times.
 *
 * Networking is HttpURLConnection and JSON is org.json: both built into
 * Android, so no extra dependencies.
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
    )

    /**
     * Load DB from cache when unchanged, otherwise download. Blocking: call
     * on IO. Downloaded data is parsed before it replaces the cache, and
     * cache writes are atomic (temp file + rename), so a truncated download
     * or a killed process can never leave a corrupt cache that fails every
     * launch until the upstream md5 changes. A corrupt cache falls back to
     * re-downloading instead of failing.
     */
    fun loadDatabase(forceRefresh: Boolean = false): Database {
        val remoteMd5 = if (forceRefresh) null else fetchMd5()
        val cachedMd5 = if (md5File.exists()) md5File.readText().trim() else null
        val cacheUsable = cacheFile.exists() && cacheFile.length() > 0
        if (cacheUsable && !forceRefresh && remoteMd5 != null && remoteMd5 == cachedMd5) {
            runCatching { return parseDatabase(cacheFile.readText()) }
            // Corrupt cache: fall through and re-download.
        }
        val downloaded = downloadDb()
        if (downloaded != null) {
            val parsed = runCatching { parseDatabase(downloaded) }.getOrNull()
            if (parsed != null) {
                writeAtomically(cacheFile, downloaded)
                (remoteMd5 ?: fetchMd5())?.let { writeAtomically(md5File, it) }
                return parsed
            }
            // Invalid download: keep serving the old cache if there is one.
        }
        if (cacheUsable) {
            runCatching { return parseDatabase(cacheFile.readText()) }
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

    private fun fetchMd5(): String? =
        httpGetText("https://data.hkbus.app/routeFareList.md5")?.trim()
            ?: httpGetText("https://hkbus.github.io/hk-bus-crawling/routeFareList.md5")?.trim()

    private fun downloadDb(): String? =
        httpGetText("https://data.hkbus.app/routeFareList.min.json")
            ?: httpGetText("https://hkbus.github.io/hk-bus-crawling/routeFareList.min.json")

    private fun parseDatabase(jsonText: String): Database {
        val root = JSONObject(jsonText)

        val stopById = HashMap<String, StopEntry>()
        val stopList = root.optJSONObject("stopList") ?: JSONObject()
        for (id in stopList.keys()) {
            val o = stopList.optJSONObject(id) ?: continue
            val loc = o.optJSONObject("location")
            val name = o.optJSONObject("name")
            stopById[id] = StopEntry(
                id = id,
                lat = loc?.optDouble("lat", 0.0) ?: 0.0,
                lng = loc?.optDouble("lng", 0.0) ?: 0.0,
                nameZh = name?.str("zh") ?: "",
                nameEn = name?.str("en") ?: "",
            )
        }

        val routes = ArrayList<RouteEntry>()
        val routeList = root.optJSONObject("routeList") ?: JSONObject()
        for (key in routeList.keys()) {
            val o = routeList.optJSONObject(key) ?: continue
            val co = o.optJSONArray("co").toStringList()
            val stopsObj = o.optJSONObject("stops")
            val stops = HashMap<String, List<String>>()
            if (stopsObj != null) {
                for (c in stopsObj.keys()) {
                    stops[c] = stopsObj.optJSONArray(c).toStringList()
                }
            }
            val boundObj = o.optJSONObject("bound")
            val bound = HashMap<String, String>()
            if (boundObj != null) {
                for (c in boundObj.keys()) bound[c] = boundObj.str(c)
            }
            routes += RouteEntry(
                key = key,
                route = o.str("route"),
                co = co,
                origZh = o.optJSONObject("orig")?.str("zh") ?: "",
                origEn = o.optJSONObject("orig")?.str("en") ?: "",
                destZh = o.optJSONObject("dest")?.str("zh") ?: "",
                destEn = o.optJSONObject("dest")?.str("en") ?: "",
                fares = o.optJSONArray("fares")?.toStringList(),
                serviceType = o.str("serviceType", "1"),
                stops = stops,
                bound = bound,
                gtfsId = o.strOrNull("gtfsId"),
                nlbId = o.strOrNull("nlbId"),
                journeyTime = o.strOrNull("jt"),
                destZhHans = ZhHans.toSimplified(
                    o.optJSONObject("dest")?.str("zh") ?: "",
                ),
                origZhHans = ZhHans.toSimplified(
                    o.optJSONObject("orig")?.str("zh") ?: "",
                ),
                destEnLower = (o.optJSONObject("dest")?.str("en") ?: "").lowercase(),
                origEnLower = (o.optJSONObject("orig")?.str("en") ?: "").lowercase(),
            )
        }

        val mergedStops = ArrayList<MergedStop>()
        val stopMap = root.optJSONObject("stopMap") ?: JSONObject()
        for (id in stopMap.keys()) {
            val base = stopById[id] ?: continue
            val tuples = stopMap.optJSONArray(id) ?: continue
            val companyStops = ArrayList<Pair<String, String>>()
            for (i in 0 until tuples.length()) {
                val pair = tuples.optJSONArray(i) ?: continue
                if (pair.length() >= 2) {
                    companyStops += pair.str(0) to pair.str(1)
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

        val routesByCompanyStop = HashMap<Pair<String, String>, MutableList<Pair<RouteEntry, Int>>>()
        for (route in routes) {
            for ((co, stopIds) in route.stops) {
                stopIds.forEachIndexed { index, stopId ->
                    routesByCompanyStop.getOrPut(co to stopId) { ArrayList() } += route to index
                }
            }
        }

        return Database(
            routes = routes,
            routeByKey = routes.associateBy { it.key },
            stopById = stopById,
            mergedStops = mergedStops,
            routesByCompanyStop = routesByCompanyStop,
        )
    }

    // ------------------------------------------------------------------ ETA

    /**
     * Live ETA for [route] at stop index [seq] (0-based, in the primary
     * company's stop list unless [co] is given). Blocking: call on IO.
     */
    fun fetchEtas(
        db: Database,
        route: RouteEntry,
        seq: Int,
        co: String = route.primaryCo,
        language: DataLanguage = DataLanguage.TRADITIONAL,
    ): EtaState {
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
                else -> return EtaState.NoData // ferries etc.: no live integration
            }
            val sorted = etas.sortedWith(compareBy(nullsLast()) { it.etaMillis })
            val cutoff = System.currentTimeMillis() - 90_000L
            val upcoming = sorted.filter { it.etaMillis == null || it.etaMillis >= cutoff }
            val result = if (upcoming.isNotEmpty()) upcoming else sorted
            if (result.isEmpty()) EtaState.NoData else EtaState.Loaded(result)
        } catch (e: Exception) {
            EtaState.Failed(e.message ?: "ETA request failed")
        }
    }

    private fun etaKmb(route: RouteEntry, stopId: String, seq: Int): List<EtaEntry> {
        val url = "https://data.etabus.gov.hk/v1/transport/kmb/eta/" +
            "${enc(stopId)}/${enc(route.route)}/${enc(route.serviceType)}"
        val data = httpGetJson(url)?.optJSONArray("data") ?: return emptyList()
        val bound = route.bound["kmb"] ?: ""
        val rows = (0 until data.length()).mapNotNull { data.optJSONObject(it) }
            .filter { it.str("dir") == bound }
            .sortedBy { kotlin.math.abs(it.optInt("seq", -1) - seq) }
        if (rows.isEmpty()) return emptyList()
        val nearestSeq = rows.first().optInt("seq", -1)
        return rows.filter { it.optInt("seq", -1) == nearestSeq }
            .filter {
                route.co.size > 1 ||
                    route.serviceType != it.str("service_type") ||
                    it.optInt("seq", -1) == seq + 1
            }
            .filter {
                // Circular route: at the terminus (first == last stop) only
                // the departure seq is valid, as in upstream hk-bus-eta.
                val stops = route.stops["kmb"].orEmpty()
                stops.firstOrNull() != stops.lastOrNull() ||
                    stopId != stops.firstOrNull() ||
                    it.optInt("seq", -1) == seq + 1
            }
            .map {
                EtaEntry(
                    etaMillis = parseIso(it.strOrNull("eta")),
                    remarkZh = it.str("rmk_tc"),
                    remarkEn = it.str("rmk_en"),
                    destZh = it.str("dest_tc"),
                    destEn = it.str("dest_en"),
                    co = "kmb",
                )
            }
    }

    private fun etaCtb(route: RouteEntry, stopId: String, seq: Int): List<EtaEntry> {
        val url = "https://rt.data.gov.hk/v2/transport/citybus/eta/CTB/" +
            "${enc(stopId)}/${enc(route.route)}"
        val data = httpGetJson(url)?.optJSONArray("data") ?: return emptyList()
        val bound = route.bound["ctb"] ?: ""
        val rows = (0 until data.length()).mapNotNull { data.optJSONObject(it) }
            .filter { bound.contains(it.str("dir")) }
            .sortedBy { kotlin.math.abs(it.optInt("seq", -1) - seq) }
        if (rows.isEmpty()) return emptyList()
        val nearestSeq = rows.first().optInt("seq", -1)
        return rows.filter { it.optInt("seq", -1) == nearestSeq }.map {
            EtaEntry(
                etaMillis = parseIso(it.strOrNull("eta")),
                remarkZh = it.str("rmk_tc"),
                remarkEn = it.str("rmk_en"),
                destZh = it.str("dest_tc"),
                destEn = it.str("dest_en"),
                co = "ctb",
            )
        }
    }

    private fun etaNlb(route: RouteEntry, stopId: String, language: DataLanguage): List<EtaEntry> {
        val nlbId = route.nlbId ?: return emptyList()
        val lang = if (language == DataLanguage.ENGLISH) "en" else "zh"
        val url = "https://rt.data.gov.hk/v2/transport/nlb/stop.php" +
            "?action=estimatedArrivals&routeId=${enc(nlbId)}&stopId=${enc(stopId)}&language=$lang"
        val root = httpGetJson(url) ?: return emptyList()
        val arrivals = root.optJSONArray("estimatedArrivals") ?: JSONArray()
        val out = ArrayList<EtaEntry>()
        for (i in 0 until arrivals.length()) {
            val e = arrivals.optJSONObject(i) ?: continue
            val time = e.strOrNull("estimatedArrivalTime") ?: continue
            val scheduled = e.str("departed") != "1" || e.str("noGPS") == "1"
            out += EtaEntry(
                etaMillis = parseIso(time.replace(" ", "T") + ".000+08:00"),
                remarkZh = if (scheduled) "預定班次" else "",
                remarkEn = if (scheduled) "Scheduled" else "",
                destZh = if (lang == "zh") e.str("routeVariantName") else "",
                destEn = if (lang == "en") e.str("routeVariantName") else "",
                co = "nlb",
            )
        }
        if (out.isEmpty()) {
            root.strOrNull("message")?.let { msg ->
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

    private fun etaGmb(route: RouteEntry, stopId: String, seq: Int): List<EtaEntry> {
        val gtfsId = route.gtfsId ?: return emptyList()
        val url = "https://data.etagmb.gov.hk/eta/route-stop/${enc(gtfsId)}/${enc(stopId)}"
        val data = httpGetJson(url)?.optJSONArray("data") ?: return emptyList()
        val bound = route.bound["gmb"] ?: ""
        val out = ArrayList<EtaEntry>()
        for (i in 0 until data.length()) {
            val row = data.optJSONObject(i) ?: continue
            val routeSeq = row.optInt("route_seq", -1)
            val boundMatches = (bound == "O" && routeSeq == 1) || (bound == "I" && routeSeq == 2)
            if (!boundMatches) continue
            if (row.optInt("stop_seq", -1) != seq + 1) continue
            if (row.optBoolean("enabled", false)) {
                val etaArr = row.optJSONArray("eta") ?: continue
                for (j in 0 until etaArr.length()) {
                    val e = etaArr.optJSONObject(j) ?: continue
                    out += EtaEntry(
                        etaMillis = parseIso(e.strOrNull("timestamp")),
                        remarkZh = e.str("remarks_tc"),
                        remarkEn = e.str("remarks_en"),
                        destZh = "",
                        destEn = "",
                        co = "gmb",
                    )
                }
            } else {
                out += EtaEntry(
                    etaMillis = null,
                    remarkZh = row.str("description_tc"),
                    remarkEn = row.str("description_en"),
                    destZh = "",
                    destEn = "",
                    co = "gmb",
                )
            }
        }
        return out
    }

    private fun etaMtr(db: Database, route: RouteEntry, stopId: String): List<EtaEntry> {
        val url = "https://rt.data.gov.hk/v1/transport/mtr/getSchedule.php" +
            "?line=${enc(route.route)}&sta=${enc(stopId)}"
        val root = httpGetJson(url)
            ?: httpGetJson("https://mtr.hkbus.app/?line=${enc(route.route)}&sta=${enc(stopId)}")
            ?: return emptyList()
        if (root.optInt("status", 1) == 0) {
            val msg = root.strOrNull("message")
                ?.replace("Please click here for more information.", "")?.trim()
            return if (msg.isNullOrBlank()) emptyList()
            else listOf(EtaEntry(null, msg, msg, "", "", "mtr"))
        }
        val bound = route.bound["mtr"] ?: ""
        val direction = if (bound.endsWith("UT")) "UP" else "DOWN"
        val arr = root.optJSONObject("data")
            ?.optJSONObject("${route.route}-$stopId")
            ?.optJSONArray(direction) ?: return emptyList()
        val out = ArrayList<EtaEntry>()
        for (i in 0 until arr.length()) {
            val e = arr.optJSONObject(i) ?: continue
            val destStop = db.stopById[e.str("dest")]
            out += EtaEntry(
                etaMillis = parseIso(e.str("time").replace(" ", "T") + "+08:00"),
                remarkZh = "${e.str("plat")}號月台",
                remarkEn = "Platform ${e.str("plat")}",
                destZh = destStop?.nameZh ?: "",
                destEn = destStop?.nameEn ?: "",
                co = "mtr",
            )
        }
        return out
    }

    private fun etaLightRail(route: RouteEntry, stopId: String): List<EtaEntry> {
        val stationId = stopId.drop(2)
        val url = "https://rt.data.gov.hk/v1/transport/mtr/lrt/getSchedule" +
            "?station_id=${enc(stationId)}&with_special=1"
        val platforms = httpGetJson(url)?.optJSONArray("platform_list") ?: return emptyList()
        val out = ArrayList<EtaEntry>()
        var allEnded = platforms.length() > 0
        for (i in 0 until platforms.length()) {
            val platform = platforms.optJSONObject(i) ?: continue
            if (!platform.optBoolean("end_service_status", false)) allEnded = false
            val routeList = platform.optJSONArray("route_list") ?: continue
            for (j in 0 until routeList.length()) {
                val e = routeList.optJSONObject(j) ?: continue
                val matchesRoute = route.route == e.str("route_no") ||
                    route.route == e.str("additionalInfo1")
                val matchesDest = e.str("dest_ch") == route.destZh ||
                    e.str("dest_en").contains("Circular")
                if (!matchesRoute || !matchesDest || e.optInt("stop", 0) != 0) continue
                // time_en looks like "8 mins", "Arriving", "Departing" or "-".
                val waitMin = e.str("time_en").takeWhile { it.isDigit() }
                    .toIntOrNull() ?: 0
                val trainLength = e.optInt("train_length", 0)
                val carsZh = if (trainLength > 0) " - " + "▭".repeat(trainLength) else ""
                val extraZh = e.str("routeRemarkChi2")
                val extraEn = e.str("routeRemarkEng2")
                out += EtaEntry(
                    etaMillis = System.currentTimeMillis() + waitMin * 60_000L,
                    remarkZh = "${platform.str("platform_id")}號月台$carsZh" +
                        if (extraZh.isNotBlank()) " - $extraZh" else "",
                    remarkEn = "Platform ${platform.str("platform_id")}$carsZh" +
                        if (extraEn.isNotBlank()) " - $extraEn" else "",
                    destZh = e.str("dest_ch"),
                    destEn = e.str("dest_en"),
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

    private fun etaLrtFeeder(route: RouteEntry, stopId: String, language: DataLanguage): List<EtaEntry> {
        val lang = if (language == DataLanguage.ENGLISH) "en" else "zh"
        val body = JSONObject()
            .put("language", lang)
            .put("routeName", route.route)
            .toString()
        val root = httpPostJson("https://rt.data.gov.hk/v1/transport/mtr/bus/getSchedule", body)
            ?: return emptyList()
        val busStops = root.optJSONArray("busStop") ?: JSONArray()
        val out = ArrayList<EtaEntry>()
        for (i in 0 until busStops.length()) {
            val stop = busStops.optJSONObject(i) ?: continue
            if (stop.str("busStopId") != stopId) continue
            val buses = stop.optJSONArray("bus") ?: continue
            for (j in 0 until buses.length()) {
                val bus = buses.optJSONObject(j) ?: continue
                val arrival = bus.str("arrivalTimeInSecond")
                val seconds = (if (arrival == "108000") {
                    bus.str("departureTimeInSecond")
                } else arrival).toLongOrNull() ?: continue
                // busStopRemark/busRemark come back in the requested
                // language; only the scheduled fallback is ours to localise.
                val apiRemark = stop.str("busStopRemark")
                    .ifBlank { bus.str("busRemark") }
                val scheduled = bus.str("isScheduled") == "1"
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
        if (busStops.length() == 0) {
            root.strOrNull("routeStatusRemarkTitle")?.let { msg ->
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

    // ------------------------------------------------------------------ http

    private fun httpGetText(url: String): String? = try {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("User-Agent", "HkBusEta-Android/1.0 (com.ldlywt.hkbuseta)")
        }
        if (conn.responseCode !in 200..299) null
        else conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    } catch (e: Exception) {
        null
    }

    private fun httpGetJson(url: String): JSONObject? =
        httpGetText(url)?.let { runCatching { JSONObject(it) }.getOrNull() }

    private fun httpPostJson(url: String, body: String): JSONObject? = try {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 30_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("User-Agent", "HkBusEta-Android/1.0 (com.ldlywt.hkbuseta)")
        }
        conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        if (conn.responseCode !in 200..299) null
        else JSONObject(
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() },
        )
    } catch (e: Exception) {
        null
    }

    private fun enc(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private fun parseIso(value: String?): Long? {
        if (value.isNullOrBlank()) return null
        return runCatching {
            OffsetDateTime.parse(value, DateTimeFormatter.ISO_OFFSET_DATE_TIME)
                .toInstant().toEpochMilli()
        }.getOrElse {
            runCatching {
                java.time.LocalDateTime.parse(
                    value,
                    DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss"),
                ).atZone(ZoneId.of("Asia/Hong_Kong")).toInstant().toEpochMilli()
            }.getOrNull()
        }
    }
}

private fun JSONObject.strOrNull(name: String): String? {
    if (!has(name) || isNull(name)) return null
    return str(name).ifBlank { null }
}

/**
 * Null-safe optString: Android's org.json returns the literal string
 * "null" for JSON null values, which would otherwise leak into the UI
 * (e.g. MTR Bus busRemark is often JSON null).
 */
private fun JSONObject.str(name: String, fallback: String = ""): String {
    if (!has(name) || isNull(name)) return fallback
    return optString(name, fallback)
}

private fun JSONArray.str(index: Int): String {
    if (isNull(index)) return ""
    return optString(index, "")
}

private fun JSONArray?.toStringList(): List<String> {
    if (this == null) return emptyList()
    return (0 until length()).map { str(it) }
}

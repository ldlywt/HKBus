package com.ldlywt.hkbuseta.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/**
 * User data export/import, field-compatible with the web version's
 * DataExport/DataImport JSON:
 * { savedStops, savedEtas, collections, _colorMode, energyMode,
 *   platformMode, refreshInterval, annotateScheduled, vibrateDuration,
 *   etaFormat, numPadOrder, isRouteFilter, busSortOrder, analytics,
 *   isRecentSearchShown }
 *
 * Differences, stated plainly:
 * - The web version wraps this JSON in an LZUTF8-compressed Base64 URL.
 *   Android exports/imports the plain JSON (file or clipboard), which is
 *   the same data without the compression layer. Import also accepts a
 *   pasted export URL only if it contains plain JSON; compressed web
 *   URLs are rejected with a clear error instead of silently failing.
 * - Web eta keys are "routeId/seq"; Android internal keys are
 *   "routeKey|co|seq". Export converts to the web form, import converts
 *   back (co resolved from the route's primary company).
 * - Web collections schedules use {day, start:{hour,minute},
 *   end:{hour,minute}}; converted both ways.
 * - analytics is exported as false and ignored on import (this app has
 *   no analytics).
 */
object UserData {

    fun exportJson(prefs: Prefs, darkMode: DarkMode): String {
        val root = buildJsonObject {
            put("savedStops", buildJsonArray {
                prefs.savedStops.forEach { add(JsonPrimitive(it)) }
            })
            put("savedEtas", buildJsonArray {
                prefs.savedEtas.forEach { add(JsonPrimitive(toWebEtaKey(it))) }
            })
            put("collections", buildJsonArray {
                prefs.collections.forEach { collection ->
                    add(buildJsonObject {
                        put("name", collection.name)
                        put("list", buildJsonArray {
                            collection.list.forEach { add(JsonPrimitive(toWebEtaKey(it))) }
                        })
                        put("schedules", buildJsonArray {
                            collection.schedules.forEach { s ->
                                add(buildJsonObject {
                                    put("day", s.day)
                                    put("start", buildJsonObject {
                                        put("hour", s.startHour)
                                        put("minute", s.startMinute)
                                    })
                                    put("end", buildJsonObject {
                                        put("hour", s.endHour)
                                        put("minute", s.endMinute)
                                    })
                                })
                            }
                        })
                    })
                }
            })
            put(
                "_colorMode",
                when (darkMode) {
                    DarkMode.DARK -> "dark"
                    DarkMode.LIGHT -> "light"
                    DarkMode.SYSTEM -> "system"
                },
            )
            put("energyMode", prefs.energyMode)
            put("platformMode", prefs.platformMode)
            put("refreshInterval", prefs.refreshIntervalMs)
            put("annotateScheduled", prefs.annotateScheduled)
            put("vibrateDuration", prefs.vibrateDuration)
            put("etaFormat", prefs.etaFormat.prefValue)
            put("numPadOrder", prefs.numPadOrder.prefValue)
            put("isRouteFilter", prefs.isRouteFilter)
            put("busSortOrder", prefs.busSortOrder.prefValue)
            put("analytics", false)
            put("isRecentSearchShown", prefs.isRecentSearchShown)
            // Android-only extras (ignored by the web version).
            put("pinnedEtas", buildJsonArray {
                prefs.pinnedEtas.forEach { add(JsonPrimitive(toWebEtaKey(it))) }
            })
            put("favorites", buildJsonArray {
                prefs.favorites.forEach { add(JsonPrimitive(it)) }
            })
        }
        return Network.json.encodeToString(JsonObject.serializer(), root)
    }

    /** Returns a summary of what was imported, or throws on bad input. */
    fun importJson(
        prefs: Prefs,
        db: Repository.Database?,
        text: String,
    ): ImportSummary {
        val trimmed = text.trim()
        val jsonText = when {
            trimmed.startsWith("{") -> trimmed
            trimmed.contains("/import/") -> {
                val tail = trimmed.substringAfter("/import/")
                val decoded = runCatching {
                    java.net.URLDecoder.decode(tail, "UTF-8")
                }.getOrDefault(tail)
                if (!decoded.trim().startsWith("{")) {
                    throw IllegalArgumentException(
                        "Compressed web export URLs are not supported; " +
                            "export the plain JSON instead.",
                    )
                }
                decoded
            }
            else -> throw IllegalArgumentException("Not a HkBus export file.")
        }
        val root = Network.json.parseToJsonElement(jsonText) as? JsonObject
            ?: throw IllegalArgumentException("Not a HkBus export file.")

        fun stringList(name: String): List<String> =
            (root[name] as? JsonArray)?.mapNotNull {
                (it as? JsonPrimitive)?.contentOrNull
            } ?: emptyList()

        fun bool(name: String): Boolean? =
            (root[name] as? JsonPrimitive)?.contentOrNull?.toBooleanStrictOrNull()

        val savedStops = stringList("savedStops")
        if (savedStops.isNotEmpty() || root.containsKey("savedStops")) {
            prefs.savedStops = savedStops
        }
        val savedEtas = stringList("savedEtas").map { fromWebEtaKey(it, db) }
        if (savedEtas.isNotEmpty() || root.containsKey("savedEtas")) {
            prefs.savedEtas = savedEtas
        }
        val collections = (root["collections"] as? JsonArray)?.mapNotNull { element ->
            val o = element as? JsonObject ?: return@mapNotNull null
            val name = (o["name"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
            val list = (o["list"] as? JsonArray)?.mapNotNull {
                (it as? JsonPrimitive)?.contentOrNull
            }?.map { fromWebEtaKey(it, db) } ?: emptyList()
            val schedules = (o["schedules"] as? JsonArray)?.mapNotNull { sElement ->
                val s = sElement as? JsonObject ?: return@mapNotNull null
                fun intOf(obj: JsonObject?, key: String, fallback: Int): Int =
                    (obj?.get(key) as? JsonPrimitive)?.contentOrNull
                        ?.toIntOrNull() ?: fallback
                DaySchedule(
                    day = intOf(s, "day", 0),
                    startHour = intOf(s["start"] as? JsonObject, "hour", 0),
                    startMinute = intOf(s["start"] as? JsonObject, "minute", 0),
                    endHour = intOf(s["end"] as? JsonObject, "hour", 23),
                    endMinute = intOf(s["end"] as? JsonObject, "minute", 59),
                )
            } ?: emptyList()
            RouteCollection(name = name, list = list, schedules = schedules)
        }
        if (collections != null) prefs.collections = collections

        bool("energyMode")?.let { prefs.energyMode = it }
        bool("platformMode")?.let { prefs.platformMode = it }
        bool("annotateScheduled")?.let { prefs.annotateScheduled = it }
        bool("isRouteFilter")?.let { prefs.isRouteFilter = it }
        bool("isRecentSearchShown")?.let { prefs.isRecentSearchShown = it }
        (root["refreshInterval"] as? JsonPrimitive)?.contentOrNull
            ?.toLongOrNull()?.let { prefs.refreshIntervalMs = it }
        (root["vibrateDuration"] as? JsonPrimitive)?.contentOrNull
            ?.toIntOrNull()?.let { prefs.vibrateDuration = it }
        (root["etaFormat"] as? JsonPrimitive)?.contentOrNull
            ?.let { prefs.etaFormat = EtaFormat.fromPref(it) }
        (root["numPadOrder"] as? JsonPrimitive)?.contentOrNull
            ?.let { prefs.numPadOrder = NumPadOrder.fromPref(it) }
        (root["busSortOrder"] as? JsonPrimitive)?.contentOrNull
            ?.let { prefs.busSortOrder = BusSortOrder.fromPref(it) }

        val pinned = stringList("pinnedEtas").map { fromWebEtaKey(it, db) }
        if (pinned.isNotEmpty()) prefs.pinnedEtas = pinned
        val favorites = stringList("favorites")
        if (favorites.isNotEmpty()) prefs.favorites = favorites.toSet()

        return ImportSummary(
            savedStops = savedStops.size,
            savedEtas = savedEtas.size,
            collections = collections?.size ?: 0,
        )
    }

    data class ImportSummary(
        val savedStops: Int,
        val savedEtas: Int,
        val collections: Int,
    )

    /** "routeKey|co|seq" -> "routeId/seq" (web form). */
    fun toWebEtaKey(internalKey: String): String {
        val parts = internalKey.split("|")
        return if (parts.size == 3) "${parts[0]}/${parts[2]}" else internalKey
    }

    /** "routeId/seq" (web) or internal key -> "routeKey|co|seq". */
    fun fromWebEtaKey(key: String, db: Repository.Database?): String {
        if (key.contains("|")) return key
        val routeId = key.substringBefore("/")
        val seq = key.substringAfter("/", "0").toIntOrNull() ?: 0
        val co = db?.routeByKey?.get(routeId)?.primaryCo ?: ""
        return "$routeId|$co|$seq"
    }
}

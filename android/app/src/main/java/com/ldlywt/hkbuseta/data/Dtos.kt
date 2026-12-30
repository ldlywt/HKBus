package com.ldlywt.hkbuseta.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/** Typed DTOs for operator ETA APIs (Kotlinx Serialization). */

@Serializable
data class KmbEtaResponse(val data: List<KmbEtaDto> = emptyList())

@Serializable
data class KmbEtaDto(
    val dir: String = "",
    val seq: Int = -1,
    @SerialName("service_type") val serviceType: String = "",
    val eta: String? = null,
    @SerialName("rmk_tc") val remarkTc: String = "",
    @SerialName("rmk_en") val remarkEn: String = "",
    @SerialName("dest_tc") val destTc: String = "",
    @SerialName("dest_en") val destEn: String = "",
)

@Serializable
data class NlbEtaResponse(
    val estimatedArrivals: List<NlbArrivalDto> = emptyList(),
    val message: String? = null,
)

@Serializable
data class NlbArrivalDto(
    val estimatedArrivalTime: String? = null,
    val departed: String = "",
    val noGPS: String = "",
    val routeVariantName: String = "",
)

@Serializable
data class GmbEtaResponse(val data: List<GmbEtaDto> = emptyList())

@Serializable
data class GmbEtaDto(
    @SerialName("route_seq") val routeSeq: Int = -1,
    @SerialName("stop_seq") val stopSeq: Int = -1,
    val enabled: Boolean = false,
    @SerialName("description_tc") val descriptionTc: String = "",
    @SerialName("description_en") val descriptionEn: String = "",
    val eta: List<GmbEtaItemDto> = emptyList(),
)

@Serializable
data class GmbEtaItemDto(
    val timestamp: String? = null,
    @SerialName("remarks_tc") val remarksTc: String = "",
    @SerialName("remarks_en") val remarksEn: String = "",
)

/** MTR schedule: data is keyed by "{line}-{station}", parsed as JsonElement. */
@Serializable
data class MtrScheduleResponse(
    val status: Int = 1,
    val message: String? = null,
    val data: JsonElement? = null,
)

@Serializable
data class MtrTrainDto(
    val plat: String = "",
    val time: String = "",
    val dest: String = "",
)

@Serializable
data class LightRailResponse(
    @SerialName("platform_list") val platformList: List<LightRailPlatformDto> = emptyList(),
)

@Serializable
data class LightRailPlatformDto(
    @SerialName("platform_id") val platformId: String = "",
    @SerialName("end_service_status") val endServiceStatus: Boolean = false,
    @SerialName("route_list") val routeList: List<LightRailRouteDto> = emptyList(),
)

@Serializable
data class LightRailRouteDto(
    @SerialName("route_no") val routeNo: String = "",
    val additionalInfo1: String = "",
    @SerialName("dest_ch") val destCh: String = "",
    @SerialName("dest_en") val destEn: String = "",
    val stop: Int = 0,
    @SerialName("time_en") val timeEn: String = "",
    @SerialName("train_length") val trainLength: Int = 0,
    val routeRemarkChi2: String = "",
    val routeRemarkEng2: String = "",
)

@Serializable
data class MtrBusRequest(val language: String, val routeName: String)

@Serializable
data class MtrBusResponse(
    val busStop: List<MtrBusStopDto> = emptyList(),
    val routeStatusRemarkTitle: String? = null,
)

@Serializable
data class MtrBusStopDto(
    val busStopId: String = "",
    val busStopRemark: String? = null,
    val bus: List<MtrBusItemDto> = emptyList(),
)

@Serializable
data class MtrBusItemDto(
    val arrivalTimeInSecond: String = "",
    val departureTimeInSecond: String = "",
    val busRemark: String? = null,
    val isScheduled: String = "",
)

@Serializable
data class SunFerryResponse(
    val data: List<SunFerryDto>? = null,
    @SerialName("generated_timestamp") val generatedTimestamp: String = "",
)

@Serializable
data class SunFerryDto(
    val routecode: String = "",
    @SerialName("route_en") val routeEn: String = "",
    @SerialName("route_tc") val routeTc: String = "",
    @SerialName("depart_time") val departTime: String = "",
    val eta: String? = null,
    @SerialName("rmk_en") val remarkEn: String? = null,
    @SerialName("rmk_tc") val remarkTc: String? = null,
)

@Serializable
data class HkkfResponse(val data: List<HkkfDto>? = null)

@Serializable
data class HkkfDto(
    @SerialName("ETA") val eta: String? = null,
)

@Serializable
data class WeatherWarningDto(
    val name: String = "",
    val code: String = "",
    val actionCode: String = "",
    val issueTime: String = "",
    val updateTime: String = "",
)

@Serializable
data class AddressDto(
    val nameZH: String = "",
    val nameEN: String = "",
    val addressZH: String = "",
    val addressEN: String = "",
    val x: Double = 0.0,
    val y: Double = 0.0,
)

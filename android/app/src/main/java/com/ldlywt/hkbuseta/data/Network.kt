package com.ldlywt.hkbuseta.data

import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Url
import java.util.concurrent.TimeUnit

/**
 * Modern networking stack: Retrofit + OkHttp + Kotlinx Serialization +
 * Coroutines (suspend service methods).
 *
 * One shared [OkHttpClient] with connect/read timeouts and a User-Agent
 * interceptor; one Retrofit instance per operator host, all sharing the
 * client and the lenient [Json] configuration (operators add fields and
 * return JSON nulls liberally, so unknown keys are ignored and nulls
 * coerce to defaults).
 */
object Network {

    val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        explicitNulls = false
    }

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val request = chain.request().newBuilder()
                .header("User-Agent", "HkBus-Android/2.0 (com.ldlywt.hkbuseta)")
                .header("Accept", "application/json, text/plain, */*")
                .build()
            chain.proceed(request)
        }
        .build()

    private fun retrofit(baseUrl: String): Retrofit = Retrofit.Builder()
        .baseUrl(baseUrl)
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()

    /** Route/stop/fare database (HK Bus Crawling) + app notices. */
    val hkbus: HkbusService by lazy {
        retrofit("https://data.hkbus.app/").create(HkbusService::class.java)
    }

    /** KMB ETA (data.etabus.gov.hk). */
    val kmb: KmbService by lazy {
        retrofit("https://data.etabus.gov.hk/").create(KmbService::class.java)
    }

    /** Citybus / NLB / MTR / Light Rail / MTR Bus (rt.data.gov.hk). */
    val dataGov: DataGovService by lazy {
        retrofit("https://rt.data.gov.hk/").create(DataGovService::class.java)
    }

    /** Green minibus ETA (data.etagmb.gov.hk). */
    val gmb: GmbService by lazy {
        retrofit("https://data.etagmb.gov.hk/").create(GmbService::class.java)
    }

    /** Sun Ferry ETA. */
    val sunFerry: SunFerryService by lazy {
        retrofit("https://www.sunferry.com.hk/").create(SunFerryService::class.java)
    }

    /** Hong Kong & Kowloon Ferry ETA. */
    val hkkf: HkkfService by lazy {
        retrofit("https://www.hkkfeta.com/").create(HkkfService::class.java)
    }

    /** Hong Kong Observatory weather warnings. */
    val weather: WeatherService by lazy {
        retrofit("https://data.weather.gov.hk/").create(WeatherService::class.java)
    }

    /** Lands Department address search (map.gov.hk). */
    val address: AddressService by lazy {
        retrofit("https://www.map.gov.hk/").create(AddressService::class.java)
    }

    /** Generic absolute-URL GET for fallbacks (mirror DB, notices, XML). */
    val generic: GenericService by lazy {
        retrofit("https://data.hkbus.app/").create(GenericService::class.java)
    }
}

interface GenericService {
    @GET
    suspend fun getText(@Url url: String): ResponseBody
}

interface HkbusService {
    @GET("routeFareList.md5")
    suspend fun routeFareListMd5(): ResponseBody

    @GET("routeFareList.min.json")
    suspend fun routeFareList(): ResponseBody
}

interface KmbService {
    @GET("v1/transport/kmb/eta/{stopId}/{route}/{serviceType}")
    suspend fun eta(
        @Path("stopId") stopId: String,
        @Path("route") route: String,
        @Path("serviceType") serviceType: String,
    ): KmbEtaResponse
}

interface DataGovService {
    @GET("v2/transport/citybus/eta/CTB/{stopId}/{route}")
    suspend fun citybusEta(
        @Path("stopId") stopId: String,
        @Path("route") route: String,
    ): KmbEtaResponse

    @GET("v2/transport/nlb/stop.php")
    suspend fun nlbEta(
        @Query("action") action: String = "estimatedArrivals",
        @Query("routeId") routeId: String,
        @Query("stopId") stopId: String,
        @Query("language") language: String,
    ): NlbEtaResponse

    @GET("v1/transport/mtr/getSchedule.php")
    suspend fun mtrSchedule(
        @Query("line") line: String,
        @Query("sta") station: String,
    ): MtrScheduleResponse

    @GET("v1/transport/mtr/lrt/getSchedule")
    suspend fun lightRailSchedule(
        @Query("station_id") stationId: String,
        @Query("with_special") withSpecial: Int = 1,
    ): LightRailResponse

    @POST("v1/transport/mtr/bus/getSchedule")
    suspend fun mtrBusSchedule(@Body body: MtrBusRequest): MtrBusResponse
}

interface GmbService {
    @GET("eta/route-stop/{gtfsId}/{stopId}")
    suspend fun eta(
        @Path("gtfsId") gtfsId: String,
        @Path("stopId") stopId: String,
    ): GmbEtaResponse
}

interface SunFerryService {
    @GET("eta/")
    suspend fun eta(@Query("route") route: String): SunFerryResponse
}

interface HkkfService {
    @GET("opendata/eta/{route}/{bound}")
    suspend fun eta(
        @Path("route") route: String,
        @Path("bound") bound: String,
    ): HkkfResponse
}

interface WeatherService {
    @GET("weatherAPI/opendata/weather.php")
    suspend fun warnings(
        @Query("dataType") dataType: String = "warnsum",
        @Query("lang") language: String,
    ): Map<String, WeatherWarningDto>
}

interface AddressService {
    @GET("gs/api/v1.0.0/locationSearch")
    suspend fun search(@Query("q") query: String): List<AddressDto>
}

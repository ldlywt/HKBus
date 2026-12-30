package com.ldlywt.hkbuseta.data

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Hong Kong 1980 Grid (EPSG:2326) to WGS84 conversion, used by the
 * map.gov.hk address search which returns grid x/y. The web version
 * uses proj4 with:
 * +proj=tmerc +lat_0=22.31213333333334 +lon_0=114.1785555555556 +k=1
 * +x_0=836694.05 +y_0=819069.8 +ellps=intl
 * +towgs84=-162.619,-276.959,-161.764,0.067753,-2.24365,-1.15883,-1.09425
 *
 * Implemented directly: inverse transverse Mercator on the International
 * ellipsoid, then the 7-parameter Helmert datum shift to WGS84.
 */
object HkGrid {

    // International ellipsoid (Hayford 1924)
    private const val A = 6378388.0
    private const val F = 1.0 / 297.0
    private const val LAT0 = 22.31213333333334 * PI / 180.0
    private const val LON0 = 114.1785555555556 * PI / 180.0
    private const val X0 = 836694.05
    private const val Y0 = 819069.8

    // WGS84 ellipsoid
    private const val A_WGS = 6378137.0
    private const val F_WGS = 1.0 / 298.257223563

    /** Returns (lat, lng) in degrees. */
    fun toWgs84(x: Double, y: Double): Pair<Double, Double> {
        val e2 = 2 * F - F * F
        val e = sqrt(e2)
        val ep2 = e2 / (1 - e2)

        val m = meridionalArc(LAT0, e2) + (y - Y0)
        val mu = m / (A * (1 - e2 / 4 - 3 * e2 * e2 / 64 - 5 * e2 * e2 * e2 / 256))
        val e1 = (1 - sqrt(1 - e2)) / (1 + sqrt(1 - e2))
        val fp = mu +
            (3 * e1 / 2 - 27 * e1 * e1 * e1 / 32) * sin(2 * mu) +
            (21 * e1 * e1 / 16 - 55 * e1 * e1 * e1 * e1 / 32) * sin(4 * mu) +
            (151 * e1 * e1 * e1 / 96) * sin(6 * mu) +
            (1097 * e1 * e1 * e1 * e1 / 512) * sin(8 * mu)

        val sinFp = sin(fp)
        val cosFp = cos(fp)
        val tanFp = tan(fp)
        val c1 = ep2 * cosFp * cosFp
        val t1 = tanFp * tanFp
        val n1 = A / sqrt(1 - e2 * sinFp * sinFp)
        val r1 = A * (1 - e2) / Math.pow(1 - e2 * sinFp * sinFp, 1.5)
        val d = (x - X0) / n1

        val lat = fp - (n1 * tanFp / r1) * (
            d * d / 2 -
                (5 + 3 * t1 + 10 * c1 - 4 * c1 * c1 - 9 * ep2) * d * d * d * d / 24 +
                (61 + 90 * t1 + 298 * c1 + 45 * t1 * t1 - 252 * ep2 - 3 * c1 * c1) *
                Math.pow(d, 6.0) / 720
            )
        val lng = LON0 + (
            d -
                (1 + 2 * t1 + c1) * d * d * d / 6 +
                (5 - 2 * c1 + 28 * t1 - 8 * ep2 + 8 * c1 * c1 + 24 * t1 * t1) *
                Math.pow(d, 5.0) / 120
            ) / cosFp

        // Geodetic (HK1980) -> ECEF on International ellipsoid
        val sinLat = sin(lat)
        val n = A / sqrt(1 - e2 * sinLat * sinLat)
        val ecefX = n * cos(lat) * cos(lng)
        val ecefY = n * cos(lat) * sin(lng)
        val ecefZ = n * (1 - e2) * sinLat

        // Helmert towgs84 (translations m, rotations arc-seconds, scale ppm)
        val tx = -162.619
        val ty = -276.959
        val tz = -161.764
        val rx = 0.067753 * PI / (180 * 3600)
        val ry = -2.24365 * PI / (180 * 3600)
        val rz = -1.15883 * PI / (180 * 3600)
        val s = 1 + (-1.09425) * 1e-6
        val wx = tx + s * (ecefX - rz * ecefY + ry * ecefZ)
        val wy = ty + s * (rz * ecefX + ecefY - rx * ecefZ)
        val wz = tz + s * (-ry * ecefX + rx * ecefY + ecefZ)

        // ECEF -> geodetic WGS84 (iterative)
        val e2W = 2 * F_WGS - F_WGS * F_WGS
        val p = sqrt(wx * wx + wy * wy)
        var latW = Math.atan2(wz, p * (1 - e2W))
        repeat(10) {
            val sinL = sin(latW)
            val nW = A_WGS / sqrt(1 - e2W * sinL * sinL)
            latW = Math.atan2(wz + e2W * nW * sinL, p)
        }
        val lngW = Math.atan2(wy, wx)
        return (latW * 180 / PI) to (lngW * 180 / PI)
    }

    private fun meridionalArc(lat: Double, e2: Double): Double {
        val e4 = e2 * e2
        val e6 = e4 * e2
        return A * (
            (1 - e2 / 4 - 3 * e4 / 64 - 5 * e6 / 256) * lat -
                (3 * e2 / 8 + 3 * e4 / 32 + 45 * e6 / 1024) * sin(2 * lat) +
                (15 * e4 / 256 + 45 * e6 / 1024) * sin(4 * lat) -
                (35 * e6 / 3072) * sin(6 * lat)
            )
    }

    @Suppress("unused")
    private fun unused() = abs(0.0)
}

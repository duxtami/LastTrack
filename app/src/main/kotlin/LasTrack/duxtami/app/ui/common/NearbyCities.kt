package LasTrack.duxtami.app.ui.common

import LasTrack.duxtami.app.core.model.GeoPoint
import LasTrack.duxtami.app.core.parser.GeoMath
import android.content.Context
import kotlin.math.floor
import kotlin.math.ln

/** In-memory latitude bands from GeoNames cities15000. No location leaves the phone. */
internal object NearbyCities {
    private data class City(val lat: Double, val lon: Double, val population: Int, val name: String)
    private var index: Map<Int, List<City>>? = null

    @Synchronized
    fun near(context: Context, point: GeoPoint): String? {
        val bands = index ?: runCatching {
            context.assets.open("cities.tsv").bufferedReader().useLines { rows ->
                rows.map { row ->
                    val (lat, lon, population, name) = row.split('\t')
                    City(lat.toDouble(), lon.toDouble(), population.toInt(), name)
                }.groupBy { floor(it.lat).toInt() }
            }
        }.getOrDefault(emptyMap()).also { index = it }
        val band = floor(point.latitude).toInt()
        return (band - 1..band + 1).asSequence().flatMap { bands[it].orEmpty() }
            .map { it to GeoMath.haversineMeters(point.latitude, point.longitude, it.lat, it.lon) }
            .filter { it.second <= 30_000 }
            .minByOrNull { (city, meters) -> meters - 1600 * ln(city.population.coerceAtLeast(1).toDouble()) }
            ?.first?.name
    }
}

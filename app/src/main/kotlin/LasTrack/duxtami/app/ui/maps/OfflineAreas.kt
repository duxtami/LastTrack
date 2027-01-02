package LasTrack.duxtami.app.ui.maps

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import com.mapbox.common.Cancelable
import com.mapbox.common.MapboxOptions
import com.mapbox.common.NetworkRestriction
import com.mapbox.common.TileRegionLoadOptions
import com.mapbox.common.TileStore
import com.mapbox.geojson.Point
import com.mapbox.geojson.Polygon
import com.mapbox.maps.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.math.cos

internal data class Area(val lat: Double, val lon: Double, val radiusKm: Int, val zoom: Int, val style: String) {
    val id get() = "lasttrack|$lat|$lon|$radiusKm|$zoom|$style"
    val uri get() = IndependentSatelliteSources.mapboxSatelliteUri(style) ?: when (style) {
        "mapbox_outdoors" -> Style.OUTDOORS
        "mapbox_dark" -> Style.DARK
        else -> Style.STANDARD
    }
    fun corners(): List<Pair<Double,Double>> {
        val dy = radiusKm / 111.0
        val dx = dy / cos(Math.toRadians(lat))
        require(radiusKm in 1..10 && zoom in 12..17 && kotlin.math.abs(lat)+dy < 85 && kotlin.math.abs(lon)+dx < 180)
        return listOf(-dx to -dy, dx to -dy, dx to dy, -dx to dy, -dx to -dy).map { lon + it.first to lat + it.second }
    }
    companion object {
        fun parse(id: String): Area? = runCatching {
            val parts = id.split('|')
            require(parts.size == 6 && parts.first() == "lasttrack")
            Area(parts[1].toDouble(),parts[2].toDouble(),parts[3].toInt(),parts[4].toInt(),parts[5]).also { it.corners() }
        }.getOrNull()
    }
}

/** One SDK store for rendering and user-requested downloads. All transitions run on main. */
internal object OfflineAreas {
    private val store by lazy { TileStore.create() }
    private val manager by lazy { OfflineManager() }
    private val main by lazy { Handler(Looper.getMainLooper()) }
    val saved = MutableStateFlow<List<Pair<Area,Long>>>(emptyList())
    val status = MutableStateFlow("")
    val active = MutableStateFlow(false)
    private var task: Cancelable? = null
    private var generation = 0
    private var configured = false
    private var incomplete = emptySet<String>()

    fun attach() {
        if (configured) return
        MapboxOptions.mapsOptions.tileStore = store
        MapboxOptions.mapsOptions.tileStoreUsageMode = TileStoreUsageMode.READ_ONLY
        configured = true
    }

    fun refresh() {
        store.getAllTileRegions { result ->
            main.post {
                if (result.isValue) {
                    val regions = result.value.orEmpty()
                    incomplete = regions.filter { it.completedResourceCount < it.requiredResourceCount ||
                        it.requiredResourceCount == 0L }.map { it.id }.toSet()
                    saved.value = regions.mapNotNull { region ->
                        Area.parse(region.id)?.let { it to region.completedResourceSize }
                    }
                } else status.value = "Couldn’t read downloaded regions."
            }
        }
    }

    fun isComplete(area: Area) = area.id !in incomplete

    fun delete(area: Area) {
        if (active.value) return
        val remaining = saved.value.filterNot { it.first.id == area.id }
        store.removeTileRegion(area.id)
        if (remaining.none { it.first.uri == area.uri }) manager.removeStylePack(area.uri)
        saved.value = remaining
        status.value = "Region removed. Shared resources can remain in the SDK cache."
    }

    fun cancel(reason: String = "Cancelled. Retry with the same settings to resume.") {
        generation++
        task?.cancel()
        task = null
        active.value = false
        status.value = reason
        refresh()
    }

    fun start(context: Context, area: Area, wifiOnly: Boolean) {
        if (active.value) return
        val app = context.applicationContext
        val cm = app.getSystemService(ConnectivityManager::class.java)
        val key = ++generation
        fun guard(): Boolean {
            if (key != generation || !active.value) return false
            val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
            when {
                caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) != true -> cancel("Connect to the internet and retry.")
                wifiOnly && (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)) -> cancel("Connect to unmetered Wi-Fi and retry.")
                app.filesDir.usableSpace < 300L * 1024 * 1024 -> cancel("Free at least 300 MB of storage and retry.")
                else -> return true
            }
            return false
        }
        active.value = true
        if (!guard()) return
        val polygon = runCatching { Polygon.fromLngLats(listOf(area.corners().map { Point.fromLngLat(it.first,it.second) })) }
            .getOrElse { return cancel("Choose a smaller area away from the date line or poles.") }
        val options = StylePackLoadOptions.Builder().acceptExpired(false).build()
        val descriptor = manager.createTilesetDescriptor(TilesetDescriptorOptions.Builder()
            .styleURI(area.uri).minZoom(8.toByte()).maxZoom(area.zoom.toByte()).build())
        val request = TileRegionLoadOptions.Builder().geometry(polygon).descriptors(listOf(descriptor))
            .acceptExpired(false).networkRestriction(if (wifiOnly) NetworkRestriction.DISALLOW_EXPENSIVE else NetworkRestriction.NONE).build()
        status.value = "Preparing map style…"
        fun loadTiles() {
            status.value = "Preparing region…"
            task = store.loadTileRegion(area.id,request,{ p ->
                main.post {
                    if (guard()) status.value = "Map resources · " + p.completedResourceCount + " / " + p.requiredResourceCount +
                        " · " + p.completedResourceSize / 1048576 + " MB"
                }
            }) { result ->
                main.post {
                    if (key != generation) return@post
                    active.value = false
                    task = null
                    val region = result.value
                    status.value = if (result.isValue && region != null && region.completedResourceCount >= region.requiredResourceCount)
                        "Ready offline · open with this Mapbox style."
                    else "Incomplete region. Check storage, token, connectivity and Mapbox tile limits, then retry."
                    refresh()
                }
            }
        }
        task = manager.loadStylePack(area.uri,options,{ p ->
            main.post { if (guard()) status.value = "Style · " + p.completedResourceCount + " / " + p.requiredResourceCount }
        }) { result ->
            main.post {
                if (guard()) {
                    if (result.isValue) loadTiles() else cancel("Style unavailable. Check your Mapbox token, limits and connection.")
                }
            }
        }
        main.postDelayed(object : Runnable {
            override fun run() { if (guard()) main.postDelayed(this,1000) }
        },1000)
    }
}

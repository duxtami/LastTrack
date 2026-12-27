package LasTrack.duxtami.app.ui.maps

import LasTrack.duxtami.app.core.model.MapProviderId
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import org.osmdroid.tileprovider.tilesource.ITileSource
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.util.MapTileIndex

/**
 * Authentic, high-definition, zero-API-key-watermark map tile sources:
 * 1. Google Maps HD (512x512 Retina tiles with &scale=2):
 *    - Standard Places (lyrs=m)
 *    - Dark Mode (lyrs=m + hue-preserving dark color matrix)
 *    - Satellite Hybrid (lyrs=y)
 *    - Terrain & Relief (lyrs=p)
 * 2. OpenStreetMap (Dark Mode only, zero API key required):
 *    - Official OpenStreetMap Standard tiles rendered in crisp dark mode
 * 3. Esri ArcGIS Online (100% official Esri REST services):
 *    - World Street Map
 *    - World Imagery + Boundaries & Places + Transportation
 *    - World Topographic Map
 *    - Dark Gray Canvas + Reference Labels
 */
object MapTileSources {

    // =========================================================================
    // 1. Google Maps HD (512x512 Retina Tiles with &scale=2)
    // =========================================================================

    private val GoogleSubdomains = arrayOf(
        "https://mt0.google.com/vt/",
        "https://mt1.google.com/vt/",
        "https://mt2.google.com/vt/",
        "https://mt3.google.com/vt/",
    )

    val GoogleRoadHD = object : OnlineTileSourceBase(
        "GoogleRoadHD", 0, 21, 512, ".png", GoogleSubdomains,
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            val z = MapTileIndex.getZoom(pMapTileIndex)
            val x = MapTileIndex.getX(pMapTileIndex)
            val y = MapTileIndex.getY(pMapTileIndex)
            return baseUrl + "lyrs=m&scale=2&hl=en&x=" + x + "&y=" + y + "&z=" + z
        }
    }

    val GoogleHybridHD = object : OnlineTileSourceBase(
        "GoogleHybridHD", 0, 21, 512, ".jpg", GoogleSubdomains,
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            val z = MapTileIndex.getZoom(pMapTileIndex)
            val x = MapTileIndex.getX(pMapTileIndex)
            val y = MapTileIndex.getY(pMapTileIndex)
            return baseUrl + "lyrs=y&scale=2&hl=en&x=" + x + "&y=" + y + "&z=" + z
        }
    }

    val GoogleTerrainHD = object : OnlineTileSourceBase(
        "GoogleTerrainHD", 0, 20, 512, ".png", GoogleSubdomains,
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            val z = MapTileIndex.getZoom(pMapTileIndex)
            val x = MapTileIndex.getX(pMapTileIndex)
            val y = MapTileIndex.getY(pMapTileIndex)
            return baseUrl + "lyrs=p&scale=2&hl=en&x=" + x + "&y=" + y + "&z=" + z
        }
    }

    // =========================================================================
    // 2. OpenStreetMap Dark Mode Only (Keyless Official OSM + Dark Filter)
    // =========================================================================

    private val OsmStandardServers = arrayOf(
        "https://tile.openstreetmap.org/",
    )

    val OsmStandard = object : OnlineTileSourceBase(
        "OsmStandard", 0, 19, 256, ".png", OsmStandardServers,
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            val z = MapTileIndex.getZoom(pMapTileIndex)
            val x = MapTileIndex.getX(pMapTileIndex)
            val y = MapTileIndex.getY(pMapTileIndex)
            return baseUrl + z + "/" + x + "/" + y + ".png"
        }
    }

    val OsmTopo = object : OnlineTileSourceBase(
        "OpenTopoMap", 0, 17, 256, ".png",
        arrayOf(
            "https://a.tile.opentopomap.org/",
            "https://b.tile.opentopomap.org/",
            "https://c.tile.opentopomap.org/",
        ),
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            val z = MapTileIndex.getZoom(pMapTileIndex)
            val x = MapTileIndex.getX(pMapTileIndex)
            val y = MapTileIndex.getY(pMapTileIndex)
            return baseUrl + z + "/" + x + "/" + y + ".png"
        }
    }

    val OsmCyclo = object : OnlineTileSourceBase(
        "CyclOSM", 0, 20, 256, ".png",
        arrayOf(
            "https://a.tile-cyclosm.openstreetmap.fr/cyclosm/",
            "https://b.tile-cyclosm.openstreetmap.fr/cyclosm/",
            "https://c.tile-cyclosm.openstreetmap.fr/cyclosm/",
        ),
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            val z = MapTileIndex.getZoom(pMapTileIndex)
            val x = MapTileIndex.getX(pMapTileIndex)
            val y = MapTileIndex.getY(pMapTileIndex)
            return baseUrl + z + "/" + x + "/" + y + ".png"
        }
    }

    val OsmHot = object : OnlineTileSourceBase(
        "OsmHumanitarian", 0, 19, 256, ".png",
        arrayOf(
            "https://a.tile.openstreetmap.fr/hot/",
            "https://b.tile.openstreetmap.fr/hot/",
        ),
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            val z = MapTileIndex.getZoom(pMapTileIndex)
            val x = MapTileIndex.getX(pMapTileIndex)
            val y = MapTileIndex.getY(pMapTileIndex)
            return baseUrl + z + "/" + x + "/" + y + ".png"
        }
    }

    // =========================================================================
    // 3. 100% Authentic Esri ArcGIS Online Map Services
    // =========================================================================

    // OpenStreetMap does not publish satellite imagery. EOX serves a separate
    // Copernicus Sentinel-2 mosaic and transparent OSM-derived reference labels.
    private val EoxTiles = arrayOf("https://tiles.maps.eox.at/wmts/1.0.0/")

    val OsmSatellite = object : OnlineTileSourceBase(
        "EoxSentinel2024", 0, 13, 256, ".jpg", EoxTiles,
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String = baseUrl +
            IndependentSatelliteSources.imageryPath(MapTileIndex.getZoom(pMapTileIndex),
                MapTileIndex.getX(pMapTileIndex), MapTileIndex.getY(pMapTileIndex))
    }

    // Below z14 this endpoint only contains a catalogue grid, never request it there.
    val OpenAerial = object : OnlineTileSourceBase(
        "OpenAerialMap", IndependentSatelliteSources.DETAIL_ZOOM, 19, 256, ".png",
        arrayOf("https://global.imagery.hotosm.org/"),
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String =
            IndependentSatelliteSources.aerialUrl(MapTileIndex.getZoom(pMapTileIndex),
                MapTileIndex.getX(pMapTileIndex), MapTileIndex.getY(pMapTileIndex))
    }

    val OsmSatelliteLabels = object : OnlineTileSourceBase(
        "EoxOsmLabels", 0, 14, 256, ".png", EoxTiles,
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String = baseUrl +
            IndependentSatelliteSources.labelsPath(MapTileIndex.getZoom(pMapTileIndex),
                MapTileIndex.getX(pMapTileIndex), MapTileIndex.getY(pMapTileIndex))
    }

    private val EsriServers = arrayOf(
        "https://server.arcgisonline.com/ArcGIS/rest/services/",
        "https://services.arcgisonline.com/ArcGIS/rest/services/",
    )

    val ArcGisWorldStreetMap = object : OnlineTileSourceBase(
        "ArcGisWorldStreetMap", 0, 19, 256, ".jpg", EsriServers,
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            val z = MapTileIndex.getZoom(pMapTileIndex)
            val x = MapTileIndex.getX(pMapTileIndex)
            val y = MapTileIndex.getY(pMapTileIndex)
            return baseUrl + "World_Street_Map/MapServer/tile/" + z + "/" + y + "/" + x
        }
    }

    val ArcGisWorldTopoMap = object : OnlineTileSourceBase(
        "ArcGisWorldTopoMap", 0, 19, 256, ".jpg", EsriServers,
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            val z = MapTileIndex.getZoom(pMapTileIndex)
            val x = MapTileIndex.getX(pMapTileIndex)
            val y = MapTileIndex.getY(pMapTileIndex)
            return baseUrl + "World_Topo_Map/MapServer/tile/" + z + "/" + y + "/" + x
        }
    }

    val ArcGisWorldImagery = object : OnlineTileSourceBase(
        "ArcGisWorldImagery", 0, 19, 256, ".jpg", EsriServers,
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            val z = MapTileIndex.getZoom(pMapTileIndex)
            val x = MapTileIndex.getX(pMapTileIndex)
            val y = MapTileIndex.getY(pMapTileIndex)
            return baseUrl + "World_Imagery/MapServer/tile/" + z + "/" + y + "/" + x
        }
    }

    val ArcGisBoundariesAndPlaces = object : OnlineTileSourceBase(
        "ArcGisBoundariesAndPlaces", 0, 19, 256, ".png", EsriServers,
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            val z = MapTileIndex.getZoom(pMapTileIndex)
            val x = MapTileIndex.getX(pMapTileIndex)
            val y = MapTileIndex.getY(pMapTileIndex)
            return baseUrl + "Reference/World_Boundaries_and_Places/MapServer/tile/" + z + "/" + y + "/" + x
        }
    }

    val ArcGisTransportation = object : OnlineTileSourceBase(
        "ArcGisTransportation", 0, 19, 256, ".png", EsriServers,
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            val z = MapTileIndex.getZoom(pMapTileIndex)
            val x = MapTileIndex.getX(pMapTileIndex)
            val y = MapTileIndex.getY(pMapTileIndex)
            return baseUrl + "Reference/World_Transportation/MapServer/tile/" + z + "/" + y + "/" + x
        }
    }

    val ArcGisDarkGrayBase = object : OnlineTileSourceBase(
        "ArcGisDarkGrayBase", 0, 16, 256, ".jpg", EsriServers,
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            val z = MapTileIndex.getZoom(pMapTileIndex)
            val x = MapTileIndex.getX(pMapTileIndex)
            val y = MapTileIndex.getY(pMapTileIndex)
            return baseUrl + "Canvas/World_Dark_Gray_Base/MapServer/tile/" + z + "/" + y + "/" + x
        }
    }

    val ArcGisDarkGrayReference = object : OnlineTileSourceBase(
        "ArcGisDarkGrayReference", 0, 16, 256, ".png", EsriServers,
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            val z = MapTileIndex.getZoom(pMapTileIndex)
            val x = MapTileIndex.getX(pMapTileIndex)
            val y = MapTileIndex.getY(pMapTileIndex)
            return baseUrl + "Canvas/World_Dark_Gray_Reference/MapServer/tile/" + z + "/" + y + "/" + x
        }
    }

    // =========================================================================
    // Resolvers & Dark Mode Hue-Preserving Matrix
    // =========================================================================

    fun resolve(provider: MapProviderId, basemapId: String?, zoom: Int): ITileSource {
        return when (provider) {
            MapProviderId.GOOGLE_MAPS -> when (basemapId) {
                "google_hybrid" -> GoogleHybridHD
                "google_terrain" -> GoogleTerrainHD
                else -> GoogleRoadHD
            }

            MapProviderId.OPEN_STREET_MAP -> when (basemapId) {
                "osm_topo" -> OsmTopo
                "osm_cyclosm" -> OsmCyclo
                "osm_hot" -> OsmHot
                "osm_satellite", "osm_satellite_hybrid" ->
                    if (zoom < IndependentSatelliteSources.DETAIL_ZOOM) OsmSatellite else OsmStandard
                else -> OsmStandard
            }
            MapProviderId.MAPBOX -> OsmStandard

            MapProviderId.ARCGIS -> when (basemapId) {
                "arcgis_hybrid" -> ArcGisWorldImagery
                "arcgis_topo" -> ArcGisWorldTopoMap
                "arcgis_dark" -> ArcGisDarkGrayBase
                else -> ArcGisWorldStreetMap
            }
        }
    }

    fun resolveOverlays(provider: MapProviderId, basemapId: String?, zoom: Int): List<ITileSource> {
        return when (provider) {
            MapProviderId.ARCGIS -> when (basemapId) {
                "arcgis_hybrid" -> listOf(ArcGisBoundariesAndPlaces, ArcGisTransportation)
                "arcgis_dark" -> listOf(ArcGisDarkGrayReference)
                else -> emptyList()
            }
            MapProviderId.OPEN_STREET_MAP -> when (basemapId) {
                "osm_satellite", "osm_satellite_hybrid" -> {
                    val layers = IndependentSatelliteSources.satelliteLayers(
                        hybrid = basemapId == "osm_satellite_hybrid",
                        zoom = zoom,
                    )
                    buildList {
                        if ("aerial" in layers) add(OpenAerial)
                        if ("labels" in layers) add(OsmSatelliteLabels)
                    }
                }
                else -> emptyList()
            }
            else -> emptyList()
        }
    }

    fun isDarkFilterRequired(provider: MapProviderId, basemapId: String?): Boolean {
        return (provider == MapProviderId.GOOGLE_MAPS && basemapId == "google_dark") ||
            (provider == MapProviderId.OPEN_STREET_MAP && basemapId == "osm_dark")
    }

    fun isDarkBasemap(provider: MapProviderId, basemapId: String?): Boolean {
        return basemapId == "google_dark" ||
            basemapId == "google_hybrid" ||
            basemapId == "osm_dark" ||
            basemapId == "osm_satellite" ||
            basemapId == "osm_satellite_hybrid" ||
            basemapId == "arcgis_dark" ||
            basemapId == "arcgis_hybrid" ||
            basemapId == "mapbox_dark" ||
            IndependentSatelliteSources.isMapboxSatellite(basemapId)
    }

    /**
     * Inverts tile lightness while rotating hue by 180 degrees so light road maps
     * render in crisp dark slate with preserved blue water, green parks, and legible labels.
     */
    fun createGoogleDarkColorFilter(): ColorMatrixColorFilter {
        val invert = ColorMatrix(
            floatArrayOf(
                -0.90f, 0f, 0f, 0f, 238f,
                0f, -0.90f, 0f, 0f, 238f,
                0f, 0f, -0.90f, 0f, 238f,
                0f, 0f, 0f, 1f, 0f,
            )
        )
        val hueRotate180 = ColorMatrix(
            floatArrayOf(
                -0.574f, 1.430f, 0.144f, 0f, 22f,
                0.426f, 0.430f, 0.144f, 0f, 22f,
                0.426f, 1.430f, -0.856f, 0f, 24f,
                0f, 0f, 0f, 1f, 0f,
            )
        )
        hueRotate180.preConcat(invert)
        return ColorMatrixColorFilter(hueRotate180)
    }

    fun createOsmBlackColorFilter(): ColorMatrixColorFilter = ColorMatrixColorFilter(
        floatArrayOf(
            -0.238f, -0.801f, -0.081f, 0f, 270f,
            -0.238f, -0.801f, -0.081f, 0f, 270f,
            -0.238f, -0.801f, -0.081f, 0f, 270f,
            0f, 0f, 0f, 1f, 0f,
        )
    )
}

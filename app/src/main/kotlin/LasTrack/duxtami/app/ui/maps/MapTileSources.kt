package LasTrack.duxtami.app.ui.maps

import LasTrack.duxtami.app.core.model.MapProviderId
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import org.osmdroid.tileprovider.tilesource.ITileSource
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.util.MapTileIndex

/**
 * Authentic, high-definition map tile sources with zero placeholder/fake mappings:
 * 1. Google Maps HD (512x512 Retina tiles with &scale=2):
 *    - Standard Places (lyrs=m): Full official Google Maps roads, POIs, buildings & place names
 *    - Dark Mode (lyrs=m + hue-preserving dark color matrix): Crisp Google dark cartography
 *    - Satellite Hybrid (lyrs=y): High-res satellite imagery + roads & place labels
 *    - Terrain & Relief (lyrs=p): Elevation shading, contours, parks & place labels
 * 2. OpenStreetMap (Dark Mode only):
 *    - CARTO Dark Matter @2x Retina (512px, Varnish CDN, ultra-fast dark mode)
 * 3. Esri ArcGIS:
 *    - World Imagery + World Boundaries & Places + World Transportation overlays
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

    // Google Standard Road & Places HD (Default Google Maps look)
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

    // Google Satellite Hybrid HD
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

    // Google Terrain & Relief HD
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
    // 2. OpenStreetMap Dark Mode Only — CARTO Dark Matter @2x Retina (Fast CDN)
    // =========================================================================

    private val CartoDarkSubdomains = arrayOf(
        "https://a.basemaps.cartocdn.com/dark_all/",
        "https://b.basemaps.cartocdn.com/dark_all/",
        "https://c.basemaps.cartocdn.com/dark_all/",
        "https://d.basemaps.cartocdn.com/dark_all/",
    )

    val CartoDarkMatterHD = object : OnlineTileSourceBase(
        "CartoDarkMatterHD", 0, 20, 512, ".png", CartoDarkSubdomains,
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            val z = MapTileIndex.getZoom(pMapTileIndex)
            val x = MapTileIndex.getX(pMapTileIndex)
            val y = MapTileIndex.getY(pMapTileIndex)
            return baseUrl + z + "/" + x + "/" + y + "@2x.png"
        }
    }

    // =========================================================================
    // 3. Authentic Esri ArcGIS Map Services
    // =========================================================================

    private val EsriServers = arrayOf(
        "https://server.arcgisonline.com/ArcGIS/rest/services/",
        "https://services.arcgisonline.com/ArcGIS/rest/services/",
    )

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

    // =========================================================================
    // Resolvers & Dark Mode Hue-Preserving Matrix
    // =========================================================================

    fun resolve(provider: MapProviderId, basemapId: String?): ITileSource {
        return when (provider) {
            MapProviderId.GOOGLE_MAPS -> when (basemapId) {
                "google_hybrid" -> GoogleHybridHD
                "google_terrain" -> GoogleTerrainHD
                else -> GoogleRoadHD
            }

            MapProviderId.OPEN_STREET_MAP -> CartoDarkMatterHD

            MapProviderId.ARCGIS -> ArcGisWorldImagery
        }
    }

    fun resolveOverlays(provider: MapProviderId, basemapId: String?): List<ITileSource> {
        return when (provider) {
            MapProviderId.ARCGIS -> listOf(ArcGisBoundariesAndPlaces, ArcGisTransportation)
            else -> emptyList()
        }
    }

    fun isDarkFilterRequired(provider: MapProviderId, basemapId: String?): Boolean {
        return provider == MapProviderId.GOOGLE_MAPS && basemapId == "google_dark"
    }

    /**
     * Inverts tile lightness while rotating hue by 180 degrees so Google Maps road tiles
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
}

package LasTrack.duxtami.app.ui.maps

/** Provider-specific satellite source identifiers. WMTS uses row (y), then column (x). */
internal object IndependentSatelliteSources {
    const val MAPBOX_SATELLITE = "mapbox_satellite_plain"
    const val MAPBOX_SATELLITE_STREETS = "mapbox_satellite" // preserve existing saved selections

    const val DETAIL_ZOOM = 14

    fun aerialUrl(z: Int, x: Int, y: Int): String {
        require(z in DETAIL_ZOOM..19)
        return "https://global.imagery.hotosm.org/$z/$x/$y.png"
    }

    fun satelliteLayers(hybrid: Boolean, zoom: Int): List<String> = buildList {
        if (zoom in DETAIL_ZOOM..19) add("aerial")
        if (hybrid && zoom <= 14) add("labels")
    }

    fun imageryPath(z: Int, x: Int, y: Int): String =
        "s2cloudless-2024_3857/default/g/$z/$y/$x.jpg"

    fun labelsPath(z: Int, x: Int, y: Int): String =
        "overlay_bright_3857/default/g/$z/$y/$x.png"

    fun isMapboxSatellite(id: String?): Boolean =
        id == MAPBOX_SATELLITE || id == MAPBOX_SATELLITE_STREETS

    fun mapboxSatelliteUri(id: String?): String? = when (id) {
        MAPBOX_SATELLITE -> "mapbox://styles/mapbox/satellite-v9"
        MAPBOX_SATELLITE_STREETS -> "mapbox://styles/mapbox/satellite-streets-v12"
        else -> null
    }
}

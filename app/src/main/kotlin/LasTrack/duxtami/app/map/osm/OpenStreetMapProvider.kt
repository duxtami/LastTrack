package LasTrack.duxtami.app.map.osm

import LasTrack.duxtami.app.core.map.BasemapStyle
import LasTrack.duxtami.app.core.map.MapAvailability
import LasTrack.duxtami.app.core.map.MapProvider
import LasTrack.duxtami.app.core.model.MapProviderId

/**
 * Keyless OpenStreetMap provider inspired by Vela, offering multiple open map styles:
 * Standard OSM, Dark Mode, OpenTopoMap (contours & relief), CyclOSM (trails & cycling),
 * and Humanitarian (HOT).
 */
class OpenStreetMapProvider : MapProvider {
    override val id: MapProviderId = MapProviderId.OPEN_STREET_MAP

    override val availability: MapAvailability = MapAvailability.Ready

    override val basemaps: List<BasemapStyle> = listOf(
        BasemapStyle("osm_standard", "Standard (OSM)"),
        BasemapStyle("osm_dark", "Dark Mode (OSM HD)"),
        BasemapStyle("osm_satellite", "Satellite / Aerial · EOX + OpenAerialMap"),
        BasemapStyle("osm_satellite_hybrid", "Hybrid · Aerial + OSM"),
        BasemapStyle("osm_topo", "OpenTopoMap · Terrain"),
        BasemapStyle("osm_cyclosm", "CyclOSM · Trails"),
        BasemapStyle("osm_hot", "Humanitarian (HOT)"),
    )
}

package LasTrack.duxtami.app.map.google

import LasTrack.duxtami.app.core.map.BasemapStyle
import LasTrack.duxtami.app.core.map.MapAvailability
import LasTrack.duxtami.app.core.map.MapProvider
import LasTrack.duxtami.app.core.model.MapProviderId

/**
 * Official Google Maps HD provider (512px Retina tiles) featuring detailed roads,
 * buildings, businesses, landmarks, dark mode, satellite hybrid, and terrain.
 */
class GoogleMapProvider : MapProvider {
    override val id: MapProviderId = MapProviderId.GOOGLE_MAPS

    override val availability: MapAvailability = MapAvailability.Ready

    override val basemaps: List<BasemapStyle> = listOf(
        BasemapStyle("default", "Standard Places (HD)"),
        BasemapStyle("google_dark", "Dark Mode (HD)"),
        BasemapStyle("google_hybrid", "Satellite Hybrid (HD)"),
        BasemapStyle("google_terrain", "Terrain & Relief (HD)"),
    )
}

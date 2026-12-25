package LasTrack.duxtami.app.ui.maps

import LasTrack.duxtami.app.core.map.BasemapStyle
import LasTrack.duxtami.app.core.map.MapAvailability
import LasTrack.duxtami.app.core.map.MapProvider
import LasTrack.duxtami.app.core.model.MapProviderId

class MapboxProvider : MapProvider {
    override val id = MapProviderId.MAPBOX
    override val availability = MapAvailability.Ready
    override val basemaps = listOf(
        BasemapStyle("mapbox_standard", "Standard · 3D buildings"),
        BasemapStyle("mapbox_dark", "Dark"),
        BasemapStyle("mapbox_outdoors", "Outdoors & trails"),
        BasemapStyle(IndependentSatelliteSources.MAPBOX_SATELLITE, "Satellite"),
        BasemapStyle(IndependentSatelliteSources.MAPBOX_SATELLITE_STREETS, "Satellite Streets"),
        BasemapStyle("mapbox_studio", "My Mapbox Studio style"),
    )
}

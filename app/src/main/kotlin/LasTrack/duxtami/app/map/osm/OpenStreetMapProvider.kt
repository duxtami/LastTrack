package LasTrack.duxtami.app.map.osm

import LasTrack.duxtami.app.core.map.BasemapStyle
import LasTrack.duxtami.app.core.map.MapAvailability
import LasTrack.duxtami.app.core.map.MapProvider
import LasTrack.duxtami.app.core.model.MapProviderId

/**
 * Fast OpenStreetMap dark-mode provider powered by CARTO Dark Matter @2x Retina CDN tiles.
 */
class OpenStreetMapProvider : MapProvider {
    override val id: MapProviderId = MapProviderId.OPEN_STREET_MAP

    override val availability: MapAvailability = MapAvailability.Ready

    override val basemaps: List<BasemapStyle> = listOf(
        BasemapStyle("osm_dark", "Dark Matter (Fast HD)"),
    )
}

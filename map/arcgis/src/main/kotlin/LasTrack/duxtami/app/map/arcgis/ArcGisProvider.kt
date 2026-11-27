package LasTrack.duxtami.app.map.arcgis

import LasTrack.duxtami.app.core.map.BasemapStyle
import LasTrack.duxtami.app.core.map.MapAvailability
import LasTrack.duxtami.app.core.map.MapProvider
import LasTrack.duxtami.app.core.model.MapProviderId

/**
 * 100% Authentic Esri ArcGIS Online Provider featuring official ArcGIS World Street Map,
 * Satellite Hybrid, World Topographic, and Dark Gray Canvas services.
 */
class ArcGisProvider : MapProvider {
    override val id: MapProviderId = MapProviderId.ARCGIS

    override val availability: MapAvailability = MapAvailability.Ready

    override val basemaps: List<BasemapStyle> = listOf(
        BasemapStyle("default", "World Street Map (ArcGIS)"),
        BasemapStyle("arcgis_hybrid", "Satellite Hybrid (ArcGIS)"),
        BasemapStyle("arcgis_topo", "World Topographic (ArcGIS)"),
        BasemapStyle("arcgis_dark", "Dark Canvas (ArcGIS)"),
    )
}

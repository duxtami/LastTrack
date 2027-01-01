package LasTrack.duxtami.app.ui.maps

import LasTrack.duxtami.app.core.map.MapProviderRegistry
import LasTrack.duxtami.app.core.model.AppPreferences
import LasTrack.duxtami.app.core.model.EndMarkerStyle
import LasTrack.duxtami.app.core.model.MapProviderId
import LasTrack.duxtami.app.core.model.ParkingMarkerStyle
import LasTrack.duxtami.app.core.model.StartMarkerStyle
import LasTrack.duxtami.app.core.model.WaypointMarkerStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IndependentSatelliteSourcesTest {
    @Test fun mapboxSatelliteIsDefaultAndExplicitStylesSurviveProviderChanges() {
        val registry = MapProviderRegistry(listOf(MapboxProvider()))
        val initial = AppPreferences()
        assertEquals(MapProviderId.MAPBOX, initial.mapProvider)
        assertEquals(IndependentSatelliteSources.MAPBOX_SATELLITE,
            registry.resolveBasemap(initial.mapProvider, initial.basemapFor(initial.mapProvider))?.id)
        val restored = initial.withProviderBasemap(MapProviderId.MAPBOX, IndependentSatelliteSources.MAPBOX_SATELLITE_STREETS)
            .withSelectedProvider(MapProviderId.OPEN_STREET_MAP).withSelectedProvider(MapProviderId.MAPBOX)
        assertEquals(IndependentSatelliteSources.MAPBOX_SATELLITE_STREETS, restored.basemapFor(restored.mapProvider))
    }

    @Test fun eoxTilesUseWebMercatorAndRowBeforeColumn() {
        assertEquals("s2cloudless-2024_3857/default/g/15/13664/23411.jpg",
            IndependentSatelliteSources.imageryPath(15, 23411, 13664))
        assertEquals("overlay_bright_3857/default/g/14/6832/11705.png",
            IndependentSatelliteSources.labelsPath(14, 11705, 6832))
    }

    @Test fun mapboxUsesNativeStylesAndRetainsExistingPreference() {
        assertEquals("mapbox://styles/mapbox/satellite-streets-v12",
            IndependentSatelliteSources.mapboxSatelliteUri("mapbox_satellite"))
        assertEquals("mapbox://styles/mapbox/satellite-v9",
            IndependentSatelliteSources.mapboxSatelliteUri("mapbox_satellite_plain"))
        assertTrue(IndependentSatelliteSources.isMapboxSatellite("mapbox_satellite"))
        assertTrue(IndependentSatelliteSources.isMapboxSatellite("mapbox_satellite_plain"))
        assertFalse(IndependentSatelliteSources.isMapboxSatellite("arcgis_hybrid"))
        assertEquals(null, IndependentSatelliteSources.mapboxSatelliteUri("mapbox_dark"))
    }

    @Test fun everyMarkerCategoryHasEightDistinctOptions() {
        listOf(ParkingMarkerStyle.entries.map { it.label }, StartMarkerStyle.entries.map { it.label },
            EndMarkerStyle.entries.map { it.label }, WaypointMarkerStyle.entries.map { it.label })
            .forEach { labels ->
                assertEquals(8, labels.size)
                assertEquals(8, labels.toSet().size)
            }
    }

    @Test fun detailLayersNeverUseTheCoverageGrid() {
        assertEquals("https://global.imagery.hotosm.org/15/15179/15608.png",
            IndependentSatelliteSources.aerialUrl(15, 15179, 15608))
        assertTrue(runCatching { IndependentSatelliteSources.aerialUrl(13, 0, 0) }.isFailure)
        assertEquals(listOf("labels"), IndependentSatelliteSources.satelliteLayers(true, 13))
        assertEquals(listOf("aerial", "labels"), IndependentSatelliteSources.satelliteLayers(true, 14))
        assertEquals(listOf("aerial"), IndependentSatelliteSources.satelliteLayers(false, 17))
        assertEquals(listOf("aerial"), IndependentSatelliteSources.satelliteLayers(true, 17))
    }

    @Test fun mapboxErrorsAndCooldownAreScopedToTheCredential() {
        assertEquals(MapboxFailure.NETWORK, MapboxRequests.classify("Tile 15/429/121 not found"))
        assertEquals(MapboxFailure.AUTH, MapboxRequests.classify("HTTP 401 Unauthorized"))
        assertEquals(MapboxFailure.AUTH, MapboxRequests.classify("status code: 403"))
        assertEquals(MapboxFailure.LIMIT, MapboxRequests.classify("HTTP/2 429"))
        assertFalse(MapboxRequests.validToken("sk.private"))
        assertEquals(60L, MapboxRequests.limit("test", 1000))
        assertEquals(59L, MapboxRequests.limit("test", 2000))
        assertEquals(0L, MapboxRequests.remaining("other", 2000))
        assertEquals(0L, MapboxRequests.remaining("test", 61000))
    }
}

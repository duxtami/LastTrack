package LasTrack.duxtami.app.core.map

import LasTrack.duxtami.app.core.model.MapProviderId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MapProviderRegistryTest {
    private class Fake(override val id: MapProviderId, override val basemaps: List<BasemapStyle>) : MapProvider {
        override val availability: MapAvailability = MapAvailability.Ready
    }

    private val registry = MapProviderRegistry(
        listOf(
            Fake(MapProviderId.GOOGLE_MAPS, listOf(BasemapStyle("default", "Standard"), BasemapStyle("google_hybrid", "Satellite"))),
            Fake(MapProviderId.OPEN_STREET_MAP, listOf(BasemapStyle("osm_dark", "Dark Mode"))),
        ),
    )

    @Test fun resolvesKnownBasemap() {
        assertEquals("google_hybrid", registry.resolveBasemap(MapProviderId.GOOGLE_MAPS, "google_hybrid")?.id)
    }

    @Test fun fallsBackToProviderDefaultWhenBasemapUnknown() {
        assertEquals("osm_dark", registry.resolveBasemap(MapProviderId.OPEN_STREET_MAP, "unknown")?.id)
    }

    @Test fun unknownProviderHasNoBasemaps() {
        assertNull(registry.resolveBasemap(MapProviderId.ARCGIS, "default"))
        assertEquals(emptyList<BasemapStyle>(), registry.basemapsFor(MapProviderId.ARCGIS))
    }
}

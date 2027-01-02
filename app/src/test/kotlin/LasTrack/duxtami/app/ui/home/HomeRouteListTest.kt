package LasTrack.duxtami.app.ui.home

import LasTrack.duxtami.app.core.model.RouteSortOrder
import LasTrack.duxtami.app.core.model.RouteStats
import LasTrack.duxtami.app.core.model.RouteSummary
import LasTrack.duxtami.app.core.model.SourceFormat
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class HomeRouteListTest {
    private fun route(
        id: String,
        name: String,
        format: SourceFormat = SourceFormat.GPX,
        description: String? = null,
        gainMeters: Double? = null,
    ) = RouteSummary(
        id = id,
        name = name,
        fileName = "$id.${format.extension}",
        format = format,
        fileSizeBytes = 10,
        stats = RouteStats(1_000.0, null, gainMeters, null, null, null, null, 3, 0, 1),
        description = description,
        importedAt = 0,
    )

    @Test fun queryTokensMatchAcrossNameDescriptionAndFormat() {
        val routes = listOf(
            route("one", "Morning ride", description = "Along the river"),
            route("two", "Evening ride", format = SourceFormat.KML),
        )

        assertEquals(
            listOf("one"),
            filterHomeRoutes(routes, HomeRouteFilter.ALL, " river  GPX\nride ", emptySet(), RouteSortOrder.NEWEST).map { it.id },
        )
    }

    @Test fun everySearchTokenMustMatch() {
        val routes = listOf(route("one", "Morning ride"))

        assertEquals(
            emptyList<RouteSummary>(),
            filterHomeRoutes(routes, HomeRouteFilter.ALL, "morning hike", emptySet(), RouteSortOrder.NEWEST),
        )
    }

    @Test fun onMapFilterIntersectsWithSearch() {
        val routes = listOf(route("one", "Morning ride"), route("two", "Evening ride"))

        assertEquals(
            listOf("two"),
            filterHomeRoutes(routes, HomeRouteFilter.ON_MAP, "ride", setOf("two", "deleted"), RouteSortOrder.NEWEST).map { it.id },
        )
    }

    @Test fun recordedFilterUsesRecordingMetadataAfterRename() {
        val recorded = route("one", "Weekend walk", description = "Recorded live in LastTrack")
        val imported = route("two", "Weekend walk")

        assertEquals(
            listOf(recorded),
            filterHomeRoutes(listOf(recorded, imported), HomeRouteFilter.RECORDED, "", emptySet(), RouteSortOrder.NEWEST),
        )
        assertEquals(
            listOf(imported),
            filterHomeRoutes(listOf(recorded, imported), HomeRouteFilter.IMPORTED, "", emptySet(), RouteSortOrder.NEWEST),
        )
    }

    @Test fun missingElevationSortsAfterKnownElevation() {
        val routes = listOf(
            route("unknown", "Unknown"),
            route("flat", "Flat", gainMeters = 0.0),
            route("hill", "Hill", gainMeters = 650.0),
        )

        assertEquals(
            listOf("hill", "flat", "unknown"),
            filterHomeRoutes(routes, HomeRouteFilter.ALL, "", emptySet(), RouteSortOrder.HIGHEST_GAIN).map { it.id },
        )
    }

    @Test fun searchAndAlphabeticalSortStayConsistentInTurkishLocale() {
        val previousLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            val routes = listOf(route("izmir", "IZMIR ride"), route("istanbul", "istanbul ride"))

            assertEquals(
                listOf("istanbul", "izmir"),
                filterHomeRoutes(routes, HomeRouteFilter.ALL, "I", emptySet(), RouteSortOrder.NAME_ASC).map { it.id },
            )
        } finally {
            Locale.setDefault(previousLocale)
        }
    }
}

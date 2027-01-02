package LasTrack.duxtami.app.ui.home

import LasTrack.duxtami.app.core.model.RouteSortOrder
import LasTrack.duxtami.app.core.model.RouteSummary
import LasTrack.duxtami.app.core.model.SourceFormat
import LasTrack.duxtami.app.ui.common.isRecordedTrack
import java.util.Locale

enum class HomeRouteFilter(val label: String) {
    ALL("All"),
    RECORDED("Recorded"),
    IMPORTED("Imported"),
    GPX("GPX"),
    KML("KML"),
    KMZ("KMZ"),
    ON_MAP("On Map"),
}

internal fun filterHomeRoutes(
    routes: List<RouteSummary>,
    filter: HomeRouteFilter,
    query: String,
    visibleRouteIds: Set<String>,
    sortOrder: RouteSortOrder,
): List<RouteSummary> {
    val tokens = query.trim().lowercase(Locale.ROOT).split(Regex("\\s+")).filter(String::isNotEmpty)
    val matches = routes.filter { route ->
        val matchesFilter = when (filter) {
            HomeRouteFilter.ALL -> true
            HomeRouteFilter.RECORDED -> isRecordedTrack(route)
            HomeRouteFilter.IMPORTED -> !isRecordedTrack(route)
            HomeRouteFilter.GPX -> route.format == SourceFormat.GPX
            HomeRouteFilter.KML -> route.format == SourceFormat.KML
            HomeRouteFilter.KMZ -> route.format == SourceFormat.KMZ
            HomeRouteFilter.ON_MAP -> route.id in visibleRouteIds
        }
        if (!matchesFilter) return@filter false
        if (tokens.isEmpty()) return@filter true
        val searchableFields = listOfNotNull(
            route.name,
            route.fileName,
            route.description,
            route.format.displayName,
        ).map { it.lowercase(Locale.ROOT) }
        tokens.all { token -> searchableFields.any { token in it } }
    }
    return when (sortOrder) {
        RouteSortOrder.NEWEST -> matches.sortedByDescending { it.importedAt }
        RouteSortOrder.OLDEST -> matches.sortedBy { it.importedAt }
        RouteSortOrder.LONGEST -> matches.sortedByDescending { it.stats.distanceMeters }
        RouteSortOrder.SHORTEST -> matches.sortedBy { it.stats.distanceMeters }
        RouteSortOrder.NAME_ASC -> matches.sortedBy { it.name.lowercase(Locale.ROOT) }
        RouteSortOrder.HIGHEST_GAIN -> matches.sortedByDescending { it.stats.elevationGainMeters ?: -1.0 }
    }
}

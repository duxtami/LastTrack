package LasTrack.duxtami.app.ui.common

import LasTrack.duxtami.app.core.model.RouteSummary

fun isRecordedTrack(route: RouteSummary): Boolean =
    route.fileName.startsWith("rec_") ||
        route.fileName.startsWith("Track ") ||
        route.name.startsWith("Track ") ||
        route.description?.contains("Recorded live in", ignoreCase = true) == true

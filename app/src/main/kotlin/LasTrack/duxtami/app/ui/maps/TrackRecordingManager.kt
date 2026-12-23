package LasTrack.duxtami.app.ui.maps

import LasTrack.duxtami.app.core.model.GeoPoint
import LasTrack.duxtami.app.core.model.GeoRoute
import LasTrack.duxtami.app.core.model.GeoSegment
import LasTrack.duxtami.app.core.model.GeoSegmentBuilder
import LasTrack.duxtami.app.core.model.GeoWaypoint
import LasTrack.duxtami.app.core.model.RouteMetadata
import LasTrack.duxtami.app.core.model.RouteRepository
import LasTrack.duxtami.app.core.model.SegmentKind
import LasTrack.duxtami.app.core.model.SourceFormat
import LasTrack.duxtami.app.core.model.RecordingFix
import LasTrack.duxtami.app.core.model.RecordingFixFilter
import LasTrack.duxtami.app.core.parser.GeoMath
import LasTrack.duxtami.app.core.parser.RouteStatsCalculator
import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.TimeZone
import javax.inject.Inject
import javax.inject.Singleton

enum class RecordingStatus {
    IDLE,
    RECORDING,
    PAUSED,
}

data class ParkedBikeReminder(
    val latitude: Double,
    val longitude: Double,
    val note: String,
    val timestamp: Long = System.currentTimeMillis(),
)

data class RecordingStats(
    val durationMillis: Long = 0L,
    val distanceMeters: Double = 0.0,
    val currentSpeedKmh: Double = 0.0,
    val avgSpeedKmh: Double = 0.0,
    val elevationGainMeters: Double = 0.0,
    val currentElevationMeters: Double? = null,
    val accuracyMeters: Float? = null,
    val pointCount: Int = 0,
    val waypointCount: Int = 0,
)

@Singleton
class TrackRecordingManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val routeRepository: RouteRepository,
) {
    private val scope = CoroutineScope(Dispatchers.Main + Job())
    private val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

    private val _status = MutableStateFlow(RecordingStatus.IDLE)
    val status: StateFlow<RecordingStatus> = _status.asStateFlow()

    private val _recordedPoints = MutableStateFlow<List<GeoPoint>>(emptyList())
    val recordedPoints: StateFlow<List<GeoPoint>> = _recordedPoints.asStateFlow()

    private val _currentLocation = MutableStateFlow<GeoPoint?>(null)
    val currentLocation: StateFlow<GeoPoint?> = _currentLocation.asStateFlow()

    private val _stats = MutableStateFlow(RecordingStats())
    val stats: StateFlow<RecordingStats> = _stats.asStateFlow()

    private val _parkedBike = MutableStateFlow<ParkedBikeReminder?>(null)
    val parkedBike: StateFlow<ParkedBikeReminder?> = _parkedBike.asStateFlow()

    private val recordedWaypoints = mutableListOf<GeoWaypoint>()
    private var timerJob: Job? = null
    private var startTimeMillis: Long = 0L
    private var accumulatedDurationMillis: Long = 0L
    private var lastTimerTickTime: Long = 0L
    private var totalDistanceMeters: Double = 0.0
    private var elevationGainMeters: Double = 0.0
    private var lastRecordedElevation: Double? = null
    private val fixFilter = RecordingFixFilter()
    private val segmentStarts = mutableListOf(0)
    val recordedSegmentStarts: List<Int> get() = segmentStarts.toList()
    private var pendingSegment = false
    private var lastAcceptedLocation: Location? = null
    private var lastGpsFixNanos: Long = 0L
    private var smoothLat: Double? = null
    private var smoothLon: Double? = null
    private var updatesStarted = false

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(loc: Location) {
            val nowNanos = SystemClock.elapsedRealtimeNanos()
            if (nowNanos - loc.elapsedRealtimeNanos !in 0L..15_000_000_000L) return
            val isGps = loc.provider == LocationManager.GPS_PROVIDER
            if (isGps) {
                lastGpsFixNanos = loc.elapsedRealtimeNanos
            } else if (_status.value == RecordingStatus.RECORDING) {
                // Prevent network/fused fixes from pulling the recorded route sideways when GPS is active
                val gpsActive = lastGpsFixNanos > 0L && (nowNanos - lastGpsFixNanos) < 12_000_000_000L
                if (gpsActive || !loc.hasAccuracy() || loc.accuracy > 18f) return
            }
            val point = GeoPoint(
                latitude = loc.latitude,
                longitude = loc.longitude,
                elevation = if (loc.hasAltitude()) loc.altitude else null,
                timestamp = if (loc.time > 0) loc.time else System.currentTimeMillis(),
            )
            if (isGps || lastGpsFixNanos == 0L || (nowNanos - lastGpsFixNanos) > 10_000_000_000L) {
                _currentLocation.value = point
            }

            if (_status.value == RecordingStatus.RECORDING) {
                appendPoint(loc)
            } else if (loc.hasAccuracy() && (isGps || _stats.value.accuracyMeters == null)) {
                _stats.value = _stats.value.copy(accuracyMeters = loc.accuracy)
            }
        }

        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
    }

    init {
        startLocationUpdates()
    }

    @SuppressLint("MissingPermission")
    fun startLocationUpdates() {
        if (locationManager == null || updatesStarted) return
        try {
            val providers = locationManager.getProviders(true)
            if (LocationManager.GPS_PROVIDER in providers) {
                locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, locationListener)
            }
            if (LocationManager.NETWORK_PROVIDER in providers) {
                locationManager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 1500L, 0f, locationListener)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && LocationManager.FUSED_PROVIDER in providers) {
                locationManager.requestLocationUpdates(LocationManager.FUSED_PROVIDER, 1000L, 0f, locationListener)
            }
            updatesStarted = true
            val best = bestLastKnownLocation()
            if (best != null) {
                _currentLocation.value = GeoPoint(
                    latitude = best.latitude,
                    longitude = best.longitude,
                    elevation = if (best.hasAltitude()) best.altitude else null,
                    timestamp = if (best.time > 0) best.time else System.currentTimeMillis(),
                )
            }
        } catch (_: SecurityException) {
            // Permissions handled by UI launcher
        }
    }

    @SuppressLint("MissingPermission")
    private fun bestLastKnownLocation(): Location? {
        if (locationManager == null) return null
        val candidates = buildList {
            runCatching { locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER) }.getOrNull()?.let(::add)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching { locationManager.getLastKnownLocation(LocationManager.FUSED_PROVIDER) }.getOrNull()?.let(::add)
            }
            runCatching { locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) }.getOrNull()?.let(::add)
        }
        return candidates.filter {
            SystemClock.elapsedRealtimeNanos() - it.elapsedRealtimeNanos in 0L..15_000_000_000L &&
                it.hasAccuracy() && it.accuracy <= 50f
        }.minByOrNull { it.accuracy }
    }

    @SuppressLint("MissingPermission")
    fun getCurrentLocationDirectly(): GeoPoint? {
        if (locationManager == null) return _currentLocation.value
        try {
            val best = bestLastKnownLocation()
            if (best != null) {
                val pt = GeoPoint(
                    latitude = best.latitude,
                    longitude = best.longitude,
                    elevation = if (best.hasAltitude()) best.altitude else null,
                    timestamp = if (best.time > 0) best.time else System.currentTimeMillis(),
                )
                _currentLocation.value = pt
                return pt
            }
        } catch (_: SecurityException) {}
        return _currentLocation.value
    }

    @SuppressLint("MissingPermission")
    fun startRecording(): Boolean {
        val manager = locationManager ?: return false
        if (!runCatching { manager.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)) return false
        if (_status.value != RecordingStatus.IDLE) return false
        try {
            TrackerService.start(context)
        } catch (_: RuntimeException) {
            return false
        }
        _status.value = RecordingStatus.RECORDING
        fixFilter.reset()
        segmentStarts.clear()
        segmentStarts.add(0)
        pendingSegment = false
        lastAcceptedLocation = null
        smoothLat = null
        smoothLon = null
        recordedWaypoints.clear()
        totalDistanceMeters = 0.0
        elevationGainMeters = 0.0
        lastRecordedElevation = null
        accumulatedDurationMillis = 0L
        startTimeMillis = SystemClock.elapsedRealtime()
        lastTimerTickTime = startTimeMillis

        startLocationUpdates()
        val initialFix = bestLastKnownLocation()
        _recordedPoints.value = emptyList()
        _stats.value = RecordingStats()
        initialFix?.let(::appendPoint)

        startTimer()
        return true
    }

    fun pauseRecording() {
        if (_status.value == RecordingStatus.RECORDING) {
            _status.value = RecordingStatus.PAUSED
            accumulatedDurationMillis += SystemClock.elapsedRealtime() - lastTimerTickTime
            timerJob?.cancel()
        }
    }

    fun resumeRecording() {
        if (_status.value == RecordingStatus.PAUSED) {
            pendingSegment = true
            fixFilter.reset()
            lastAcceptedLocation = null
            lastRecordedElevation = null
            smoothLat = null
            smoothLon = null
            _status.value = RecordingStatus.RECORDING
            lastTimerTickTime = SystemClock.elapsedRealtime()
            startTimer()
        }
    }

    fun stopAndDiscard() {
        runCatching { TrackerService.stop(context) }
        _status.value = RecordingStatus.IDLE
        timerJob?.cancel()
        recordedWaypoints.clear()
        _recordedPoints.value = emptyList()
        _stats.value = RecordingStats()
    }

    suspend fun stopAndSave(trackName: String? = null, description: String? = null): GeoRoute? {
        if (_status.value == RecordingStatus.RECORDING) pauseRecording()
        val rawPoints = _recordedPoints.value
        val points = rawPoints
        if (points.isEmpty()) {
            stopAndDiscard()
            return null
        }

        val name = trackName?.trim()?.ifEmpty { null }
            ?: ("Track " + SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date()))

        val segments = (segmentStarts + points.size).zipWithNext().mapNotNull { (start, end) ->
            if (end <= start) return@mapNotNull null
            val builder = GeoSegmentBuilder(end - start)
            points.subList(start, end).forEach { point ->
                builder.add(point.latitude, point.longitude, point.elevation ?: Double.NaN, point.timestamp ?: GeoSegment.TIME_UNKNOWN)
            }
            builder.build(name = name, kind = SegmentKind.TRACK)
        }

        val waypointsList = ArrayList(recordedWaypoints)
        _parkedBike.value?.let { bike ->
            if (waypointsList.none { it.name == "Parked Bike" }) {
                waypointsList.add(
                    GeoWaypoint(
                        latitude = bike.latitude,
                        longitude = bike.longitude,
                        name = "Parked Bike",
                        description = bike.note,
                    )
                )
            }
        }

        val computedStats = RouteStatsCalculator.calculate(segments, waypointsList.size)
        val id = UUID.randomUUID().toString()
        val safeBase = name.replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_").take(32).ifBlank { "track" }
        val gpxFileName = "rec_${safeBase}_${id.take(6)}.gpx"
        val finalDesc = description?.trim()?.takeIf { it.isNotEmpty() } ?: "Recorded live in LastTrack"

        val route = GeoRoute(
            id = id,
            name = name,
            sourceFile = gpxFileName,
            sourceFormat = SourceFormat.GPX,
            segments = segments,
            waypoints = waypointsList,
            metadata = RouteMetadata(description = finalDesc),
            stats = computedStats,
            createdAt = System.currentTimeMillis(),
        )

        val tempFile = File(context.cacheDir, gpxFileName)
        tempFile.writeText(generateGpx(route))

        routeRepository.saveRoute(route, tempFile.absolutePath)
        tempFile.delete()

        stopAndDiscard()
        return route
    }

    fun setParkedBike(note: String = "Parked Bike"): ParkedBikeReminder? {
        val loc = _currentLocation.value ?: _recordedPoints.value.lastOrNull() ?: getCurrentLocationDirectly() ?: return null
        val reminder = ParkedBikeReminder(
            latitude = loc.latitude,
            longitude = loc.longitude,
            note = note.trim().ifEmpty { "Parked Bike" },
            timestamp = System.currentTimeMillis(),
        )
        _parkedBike.value = reminder
        recordedWaypoints.add(
            GeoWaypoint(
                latitude = reminder.latitude,
                longitude = reminder.longitude,
                name = "Parked Bike",
                description = reminder.note,
            )
        )
        _stats.value = _stats.value.copy(waypointCount = recordedWaypoints.size)
        return reminder
    }

    fun clearParkedBike() {
        _parkedBike.value = null
    }

    fun addWaypoint(name: String, description: String? = null): Boolean {
        val loc = _currentLocation.value ?: _recordedPoints.value.lastOrNull() ?: getCurrentLocationDirectly() ?: return false
        recordedWaypoints.add(
            GeoWaypoint(
                latitude = loc.latitude,
                longitude = loc.longitude,
                name = name.trim().ifEmpty { "Waypoint ${recordedWaypoints.size + 1}" },
                description = description?.trim()?.ifEmpty { null },
                elevation = loc.elevation,
            )
        )
        _stats.value = _stats.value.copy(waypointCount = recordedWaypoints.size)
        return true
    }

    private fun appendPoint(loc: Location) {
        val accuracy = if (loc.hasAccuracy()) loc.accuracy else Float.MAX_VALUE
        _stats.value = _stats.value.copy(accuracyMeters = if (loc.hasAccuracy()) accuracy else null)
        // Reject coarse fixes while recording so route lines don't jump sideways
        if (accuracy > 25f) return
        val fix = RecordingFix(loc.latitude, loc.longitude, accuracy,
            loc.elapsedRealtimeNanos, if (loc.hasSpeed()) loc.speed else null)
        if (!fixFilter.accept(fix, SystemClock.elapsedRealtimeNanos())) return

        val prevLat = smoothLat
        val prevLon = smoothLon
        val alpha = when {
            accuracy <= 6f -> 0.85
            accuracy <= 12f -> 0.70
            else -> 0.50
        }
        val filteredLat = if (prevLat == null || pendingSegment) loc.latitude else prevLat + alpha * (loc.latitude - prevLat)
        val filteredLon = if (prevLon == null || pendingSegment) loc.longitude else prevLon + alpha * (loc.longitude - prevLon)
        smoothLat = filteredLat
        smoothLon = filteredLon

        val point = GeoPoint(
            latitude = filteredLat,
            longitude = filteredLon,
            elevation = if (loc.hasAltitude()) loc.altitude else null,
            timestamp = if (loc.time > 0) loc.time else System.currentTimeMillis(),
        )

        val currentList = _recordedPoints.value
        if (pendingSegment) {
            if (segmentStarts.last() != currentList.size) segmentStarts.add(currentList.size)
            pendingSegment = false
        }
        val lastPoint = if (lastAcceptedLocation == null) null else currentList.lastOrNull()
        var derivedSpeed = 0.0

        if (lastPoint != null) {
            val dist = GeoMath.haversineMeters(lastPoint.latitude, lastPoint.longitude, point.latitude, point.longitude)
            totalDistanceMeters += dist
            val seconds = (loc.elapsedRealtimeNanos - (lastAcceptedLocation?.elapsedRealtimeNanos ?: loc.elapsedRealtimeNanos)) / 1_000_000_000.0
            if (seconds > 0.0) derivedSpeed = dist / seconds * 3.6

            point.elevation?.let { ele ->
                val prevEle = lastRecordedElevation
                if (prevEle != null && ele > prevEle + 3.0) {
                    elevationGainMeters += (ele - prevEle)
                    lastRecordedElevation = ele
                }
                if (prevEle == null || ele < prevEle - 3.0) lastRecordedElevation = ele
            }
        } else {
            lastRecordedElevation = point.elevation
        }

        val updated = currentList + point
        _recordedPoints.value = updated
        lastAcceptedLocation = Location(loc)

        val currentDuration = accumulatedDurationMillis + (SystemClock.elapsedRealtime() - lastTimerTickTime)
        val durationSec = currentDuration / 1000.0
        val currentSpeedKmh = if (loc.hasSpeed()) loc.speed * 3.6 else derivedSpeed
        val avgSpeedKmh = if (durationSec > 2.0 && totalDistanceMeters > 0.0) (totalDistanceMeters / durationSec) * 3.6 else 0.0

        _stats.value = RecordingStats(
            durationMillis = currentDuration,
            distanceMeters = totalDistanceMeters,
            currentSpeedKmh = currentSpeedKmh,
            avgSpeedKmh = avgSpeedKmh,
            elevationGainMeters = elevationGainMeters,
            currentElevationMeters = point.elevation,
            accuracyMeters = if (loc.hasAccuracy()) loc.accuracy else null,
            pointCount = updated.size,
            waypointCount = recordedWaypoints.size,
        )
    }

    private fun startTimer() {
        timerJob?.cancel()
        timerJob = scope.launch {
            while (isActive && _status.value == RecordingStatus.RECORDING) {
                delay(1000L)
                val currentDuration = accumulatedDurationMillis + (SystemClock.elapsedRealtime() - lastTimerTickTime)
                val durationSec = currentDuration / 1000.0
                val avg = if (durationSec > 2.0 && totalDistanceMeters > 0.0) (totalDistanceMeters / durationSec) * 3.6 else 0.0

                _stats.value = _stats.value.copy(
                    durationMillis = currentDuration,
                    avgSpeedKmh = avg,
                    currentSpeedKmh = if (lastAcceptedLocation?.let { SystemClock.elapsedRealtimeNanos() - it.elapsedRealtimeNanos > 8_000_000_000L } != false) 0.0 else _stats.value.currentSpeedKmh,
                )
            }
        }
    }

    private fun generateGpx(route: GeoRoute): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8"?>""").append("\n")
        sb.append("""<gpx version="1.1" creator="LastTrack" xmlns="http://www.topografix.com/GPX/1/1">""").append("\n")
        sb.append("  <metadata><name>").append(escapeXml(route.name)).append("</name></metadata>\n")

        route.waypoints.forEach { wp ->
            sb.append("""  <wpt lat="${wp.latitude}" lon="${wp.longitude}">""").append("\n")
            sb.append("    <name>").append(escapeXml(wp.name ?: "Waypoint")).append("</name>\n")
            if (wp.description != null) sb.append("    <desc>").append(escapeXml(wp.description!!)).append("</desc>\n")
            sb.append("  </wpt>\n")
        }

        route.segments.forEach { seg ->
            sb.append("  <trk>\n    <name>").append(escapeXml(route.name)).append("</name>\n    <trkseg>\n")
            for (i in 0 until seg.size) {
                val pt = seg[i]
                sb.append("""      <trkpt lat="${pt.latitude}" lon="${pt.longitude}">""").append("\n")
                pt.elevation?.let { sb.append("        <ele>").append(it).append("</ele>\n") }
                pt.timestamp?.let {
                    val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(it))
                    sb.append("        <time>").append(iso).append("</time>\n")
                }
                sb.append("      </trkpt>\n")
            }
            sb.append("    </trkseg>\n  </trk>\n")
        }
        sb.append("</gpx>\n")
        return sb.toString()
    }

    private fun escapeXml(input: String): String =
        input.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
}

package LasTrack.duxtami.app.ui.maps

import LasTrack.duxtami.app.core.model.SavedPlacesRepository
import LasTrack.duxtami.app.core.model.PlaceCategory
import LasTrack.duxtami.app.core.model.SavedPlace
import LasTrack.duxtami.app.core.model.parkingWaypoint
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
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
    private val places: SavedPlacesRepository,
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

    val parkedBike = places.observeAll().map { list ->
        list.firstOrNull { it.category == PlaceCategory.PARKING && it.isReminderActive && it.showOnMap }?.let {
            ParkedBikeReminder(it.latitude, it.longitude, it.reminderNote ?: it.description ?: it.name, it.createdAt)
        }
    }.stateIn(scope, SharingStarted.Eagerly, null)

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
    private var segmentStartNanos = 0L
    private var recordingEpoch = 0L
    private var updatesStarted = false

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(loc: Location) {
            val nowNanos = SystemClock.elapsedRealtimeNanos()
            if (nowNanos - loc.elapsedRealtimeNanos !in 0L..5_000_000_000L ||
                !loc.hasAccuracy() || !loc.accuracy.isFinite() || loc.accuracy <= 0f ||
                loc.latitude !in -90.0..90.0 || loc.longitude !in -180.0..180.0) return
            val isGps = loc.provider == LocationManager.GPS_PROVIDER
            if (_status.value == RecordingStatus.RECORDING) {
                if (loc.elapsedRealtimeNanos < segmentStartNanos) return
                if (!isGps && (loc.accuracy > 15f ||
                    (lastGpsFixNanos > 0L && nowNanos - lastGpsFixNanos < 5_000_000_000L))) return
                appendPoint(loc)
                return
            }
            if (loc.accuracy > 50f) return
            if (isGps && loc.accuracy <= 20f) lastGpsFixNanos = loc.elapsedRealtimeNanos
            val point = GeoPoint(
                latitude = loc.latitude,
                longitude = loc.longitude,
                elevation = if (loc.hasAltitude()) loc.altitude else null,
                timestamp = if (loc.time > 0) loc.time else System.currentTimeMillis(),
            )
            if (isGps || lastGpsFixNanos == 0L || (nowNanos - lastGpsFixNanos) > 10_000_000_000L) {
                _currentLocation.value = point
            }

            if (isGps || _stats.value.accuracyMeters == null) {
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
            val fused = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && LocationManager.FUSED_PROVIDER in providers
            if (!fused && LocationManager.NETWORK_PROVIDER in providers) {
                locationManager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 1500L, 0f, locationListener)
            }
            if (fused) {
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
        val now = SystemClock.elapsedRealtimeNanos()
        return candidates.filter {
            now - it.elapsedRealtimeNanos in 0L..10_000_000_000L &&
                it.hasAccuracy() && it.accuracy > 0f && it.accuracy <= 50f &&
                it.latitude in -90.0..90.0 && it.longitude in -180.0..180.0
        }.minByOrNull { it.accuracy + (now - it.elapsedRealtimeNanos) / 1e9 * 2.0 }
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
        segmentStartNanos = SystemClock.elapsedRealtimeNanos()
        recordingEpoch = System.currentTimeMillis()
        lastGpsFixNanos = 0L
        recordedWaypoints.clear()
        totalDistanceMeters = 0.0
        elevationGainMeters = 0.0
        lastRecordedElevation = null
        accumulatedDurationMillis = 0L
        startTimeMillis = SystemClock.elapsedRealtime()
        lastTimerTickTime = startTimeMillis

        startLocationUpdates()
        _recordedPoints.value = emptyList()
        _stats.value = RecordingStats()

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
            segmentStartNanos = SystemClock.elapsedRealtimeNanos()
            lastGpsFixNanos = 0L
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

    suspend fun setParkedBike(note: String): Boolean {
        val fix = bestLastKnownLocation()?.takeIf { it.accuracy <= 25f } ?: return false
        return markParking(SavedPlace(
            id = "lasttrack-current-parking-" + UUID.randomUUID(),
            name = "Parked Bike",
            category = PlaceCategory.PARKING,
            latitude = fix.latitude,
            longitude = fix.longitude,
            reminderNote = note.trim().ifEmpty { null },
            iconKey = "parking",
        ), fromMap = true)
    }

    suspend fun markParking(place: SavedPlace, fromMap: Boolean = false): Boolean {
        val session = startTimeMillis
        val recording = status.value != RecordingStatus.IDLE
        val saved = try {
            places.markParking(place, fromMap)
        } catch (e: android.database.sqlite.SQLiteException) {
            return false
        }
        if (recording && session == startTimeMillis && status.value != RecordingStatus.IDLE) {
            // Snapshot only explicit parking actions made during this recording.
            val point = saved.parkingWaypoint()
            recordedWaypoints.removeAll { it.name == "Parked Bike" &&
                GeoMath.haversineMeters(point.latitude, point.longitude, it.latitude, it.longitude) <= 15 }
            recordedWaypoints.add(point)
            _stats.value = _stats.value.copy(waypointCount = recordedWaypoints.size)
        }
        return true
    }

    fun clearParkedBike() {
        scope.launch { places.clearParking() }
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
        val speed = loc.speed.takeIf {
            loc.hasSpeed() && it in 0f..90f && (!loc.hasSpeedAccuracy() || loc.speedAccuracyMetersPerSecond <= 2f)
        }
        val fix = RecordingFix(loc.latitude, loc.longitude, accuracy, loc.elapsedRealtimeNanos, speed)
        val retain = fixFilter.accept(fix, SystemClock.elapsedRealtimeNanos())
        // Good stationary observations should continue to suppress network drift.
        if (loc.provider == LocationManager.GPS_PROVIDER && accuracy <= 20f &&
            fixFilter.lastObservation == loc.elapsedRealtimeNanos) lastGpsFixNanos = loc.elapsedRealtimeNanos
        if (!retain) return
        if (fixFilter.startsSegment) {
            pendingSegment = true
            lastAcceptedLocation = null
            lastRecordedElevation = null
        }
        // Keep measured coordinates, including tight bends. A fixed low-pass filter cuts corners.
        val point = GeoPoint(
            latitude = loc.latitude,
            longitude = loc.longitude,
            elevation = loc.altitude.takeIf {
                loc.hasAltitude() && it.isFinite() && (!loc.hasVerticalAccuracy() || loc.verticalAccuracyMeters <= 15f)
            },
            timestamp = recordingEpoch + loc.elapsedRealtimeNanos / 1_000_000L - startTimeMillis,
        )
        _currentLocation.value = point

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
        val currentSpeedKmh = speed?.let { it * 3.6 } ?: derivedSpeed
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
                    val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(it))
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

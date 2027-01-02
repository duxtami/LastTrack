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
import LasTrack.duxtami.app.core.parser.GpxWriter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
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
    val maxSpeedKmh: Double = 0.0,
    val elevationGainMeters: Double = 0.0,
    val currentElevationMeters: Double? = null,
    val liveBearingDegrees: Float? = null,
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
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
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
    private var maxSpeedKmh: Double = 0.0
    private var lastRecordedElevation: Double? = null
    private val fixFilter = RecordingFixFilter()
    private val segmentStarts = mutableListOf(0)
    val recordedSegmentStarts: List<Int> get() = synchronized(segmentStarts) { segmentStarts.toList() }
    private var pendingSegment = false
    private var lastAcceptedLocation: Location? = null
    private var lastGpsFixNanos: Long = 0L
    private var segmentStartNanos = 0L
    private var recordingEpoch = 0L
    private val sessionSeq = AtomicLong(0L)
    @Volatile private var activeSessionId = 0L
    private val isSaving = AtomicBoolean(false)
    private var gpsRegistered = false
    private var secondaryRegistered = false
    @Volatile private var appInForeground = true

    private var latestFixNanos = 0L

    private fun Location.observationTime() = System.currentTimeMillis() -
        ((SystemClock.elapsedRealtimeNanos() - elapsedRealtimeNanos) / 1_000_000L).coerceAtLeast(0L)

    private fun Location.course() = bearing.takeIf {
        hasBearing() && it.isFinite() && (!hasSpeed() || speed >= 0.8f) &&
            (!hasBearingAccuracy() || bearingAccuracyDegrees < 40f)
    }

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
            if (loc.accuracy > 50f || loc.elapsedRealtimeNanos <= latestFixNanos) return
            if (isGps && loc.accuracy <= 20f) lastGpsFixNanos = loc.elapsedRealtimeNanos
            val point = GeoPoint(
                latitude = loc.latitude,
                longitude = loc.longitude,
                elevation = if (loc.hasAltitude()) loc.altitude else null,
                timestamp = loc.observationTime(),
            )
            if (isGps || lastGpsFixNanos == 0L || (nowNanos - lastGpsFixNanos) > 10_000_000_000L) {
                val previous = _currentLocation.value
                val seconds = (loc.elapsedRealtimeNanos - latestFixNanos) / 1e9
                if (previous != null && seconds in 0.0..10.0 &&
                    GeoMath.haversineMeters(previous.latitude,previous.longitude,point.latitude,point.longitude) >
                    95 * seconds + loc.accuracy + (_stats.value.accuracyMeters ?: 50f)) return
                latestFixNanos = loc.elapsedRealtimeNanos
                _currentLocation.value = point
                val liveSpeed = loc.speed.takeIf { loc.hasSpeed() && it in 0f..90f }?.let { it * 3.6 } ?: 0.0
                val liveBearing = loc.course()
                _stats.value = _stats.value.copy(
                    accuracyMeters = loc.accuracy,
                    currentSpeedKmh = liveSpeed,
                    currentElevationMeters = point.elevation ?: _stats.value.currentElevationMeters,
                    liveBearingDegrees = liveBearing,
                )
            }
        }

        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        override fun onProviderEnabled(provider: String) {
            if (appInForeground || _status.value != RecordingStatus.IDLE) {
                startLocationUpdates()
            }
        }
        override fun onProviderDisabled(provider: String) {
            if (provider == LocationManager.GPS_PROVIDER) gpsRegistered = false
        }
    }

    init {
        startLocationUpdates()
    }

    fun setAppForeground(inForeground: Boolean) {
        appInForeground = inForeground
        if (inForeground) {
            startLocationUpdates()
        } else if (_status.value == RecordingStatus.IDLE) {
            stopLocationUpdates()
        }
    }

    @SuppressLint("MissingPermission")
    fun stopLocationUpdates() {
        val manager = locationManager ?: return
        if (!gpsRegistered && !secondaryRegistered) return
        runCatching { manager.removeUpdates(locationListener) }
        gpsRegistered = false
        secondaryRegistered = false
    }

    @SuppressLint("MissingPermission")
    fun startLocationUpdates() {
        val manager = locationManager ?: return
        if (gpsRegistered && secondaryRegistered) return
        try {
            val providers = manager.getProviders(true)
            var anyRegistered = gpsRegistered || secondaryRegistered
            if (!gpsRegistered && LocationManager.GPS_PROVIDER in providers) {
                manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, locationListener)
                gpsRegistered = true
                anyRegistered = true
            }
            if (!secondaryRegistered) {
                val fused = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && LocationManager.FUSED_PROVIDER in providers
                if (fused) {
                    manager.requestLocationUpdates(LocationManager.FUSED_PROVIDER, 1000L, 0f, locationListener)
                    secondaryRegistered = true
                    anyRegistered = true
                } else if (LocationManager.NETWORK_PROVIDER in providers) {
                    manager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 1500L, 0f, locationListener)
                    secondaryRegistered = true
                    anyRegistered = true
                }
            }
            if (anyRegistered) {
                val best = bestLastKnownLocation()
                if (best != null && best.elapsedRealtimeNanos > latestFixNanos && _status.value == RecordingStatus.IDLE) {
                    latestFixNanos = best.elapsedRealtimeNanos
                    _stats.value = _stats.value.copy(accuracyMeters = best.accuracy, liveBearingDegrees = best.course())
                    _currentLocation.value = GeoPoint(
                        latitude = best.latitude,
                        longitude = best.longitude,
                        elevation = if (best.hasAltitude()) best.altitude else null,
                        timestamp = best.observationTime(),
                    )
                }
            }
        } catch (_: SecurityException) {
            // Permissions handled by UI launcher; keep flags false so retries succeed after grant.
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
                    timestamp = best.observationTime(),
                )
                if (best.elapsedRealtimeNanos > latestFixNanos && _status.value == RecordingStatus.IDLE) {
                    latestFixNanos = best.elapsedRealtimeNanos
                    _currentLocation.value = pt
                    _stats.value = _stats.value.copy(accuracyMeters = best.accuracy, liveBearingDegrees = best.course())
                }
                return _currentLocation.value ?: pt
            }
        } catch (_: SecurityException) {}
        return _currentLocation.value
    }

    @SuppressLint("MissingPermission")
    fun startRecording(): Boolean {
        val manager = locationManager ?: return false
        val gpsEnabled = runCatching { manager.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)
        val fusedEnabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            runCatching { manager.isProviderEnabled(LocationManager.FUSED_PROVIDER) }.getOrDefault(false)
        if (!gpsEnabled && !fusedEnabled) return false
        if (_status.value != RecordingStatus.IDLE || isSaving.get()) return false
        try {
            TrackerService.start(context)
        } catch (_: RuntimeException) {
            return false
        }
        activeSessionId = sessionSeq.incrementAndGet()
        _status.value = RecordingStatus.RECORDING
        fixFilter.reset()
        synchronized(segmentStarts) {
            segmentStarts.clear()
            segmentStarts.add(0)
        }
        pendingSegment = false
        lastAcceptedLocation = null
        segmentStartNanos = SystemClock.elapsedRealtimeNanos()
        recordingEpoch = System.currentTimeMillis()
        lastGpsFixNanos = 0L
        recordedWaypoints.clear()
        totalDistanceMeters = 0.0
        elevationGainMeters = 0.0
        maxSpeedKmh = 0.0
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
        if (isSaving.get()) return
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
        activeSessionId = sessionSeq.incrementAndGet()
        _status.value = RecordingStatus.IDLE
        timerJob?.cancel()
        timerJob = null
        recordedWaypoints.clear()
        synchronized(segmentStarts) {
            segmentStarts.clear()
            segmentStarts.add(0)
        }
        pendingSegment = false
        lastAcceptedLocation = null
        lastGpsFixNanos = 0L
        segmentStartNanos = 0L
        totalDistanceMeters = 0.0
        elevationGainMeters = 0.0
        maxSpeedKmh = 0.0
        lastRecordedElevation = null
        accumulatedDurationMillis = 0L
        fixFilter.reset()
        _recordedPoints.value = emptyList()
        _stats.value = RecordingStats()
        if (!appInForeground) stopLocationUpdates()
    }

    suspend fun stopAndSave(trackName: String? = null, description: String? = null): GeoRoute? {
        if (!isSaving.compareAndSet(false, true)) return null
        val savedSessionId = activeSessionId
        try {
            if (_status.value == RecordingStatus.RECORDING) pauseRecording()
            val points = _recordedPoints.value.toList()
            val startsSnapshot = synchronized(segmentStarts) { segmentStarts.toList() }
            val waypointsList = ArrayList(recordedWaypoints)
            if (points.isEmpty()) {
                if (activeSessionId == savedSessionId) stopAndDiscard()
                return null
            }

            val name = trackName?.trim()?.ifEmpty { null }
                ?: ("Track " + SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date()))

            val route = withContext(Dispatchers.IO) {
                val segments = (startsSnapshot + points.size).zipWithNext().mapNotNull { (start, end) ->
                    if (end <= start || start < 0 || end > points.size) return@mapNotNull null
                    val builder = GeoSegmentBuilder(end - start)
                    points.subList(start, end).forEach { point ->
                        builder.add(
                            point.latitude,
                            point.longitude,
                            point.elevation ?: Double.NaN,
                            point.timestamp ?: GeoSegment.TIME_UNKNOWN,
                        )
                    }
                    builder.build(name = name, kind = SegmentKind.TRACK)
                }
                if (segments.isEmpty()) return@withContext null

                val computedStats = RouteStatsCalculator.calculate(segments, waypointsList.size)
                val id = UUID.randomUUID().toString()
                val safeBase = name.replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_").take(32).ifBlank { "track" }
                val gpxFileName = "rec_${safeBase}_${id.take(6)}.gpx"
                val finalDesc = description?.trim()?.takeIf { it.isNotEmpty() } ?: "Recorded live in LastTrack"

                val built = GeoRoute(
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
                try {
                    tempFile.bufferedWriter(Charsets.UTF_8).use { writer ->
                        GpxWriter.write(built, writer)
                    }
                    routeRepository.saveRoute(built, tempFile.absolutePath)
                } finally {
                    runCatching { tempFile.delete() }
                }
                built
            }

            if (activeSessionId == savedSessionId) {
                stopAndDiscard()
            }
            return route
        } finally {
            isSaving.set(false)
        }
    }

    suspend fun setParkedBike(note: String): Boolean {
        val freshFix = bestLastKnownLocation()?.takeIf { it.accuracy <= 25f }
        val lat: Double
        val lon: Double
        if (freshFix != null) {
            lat = freshFix.latitude
            lon = freshFix.longitude
        } else {
            val cached = _currentLocation.value ?: _recordedPoints.value.lastOrNull() ?: return false
            lat = cached.latitude
            lon = cached.longitude
        }
        return markParking(SavedPlace(
            id = "lasttrack-current-parking-" + UUID.randomUUID(),
            name = "Parked Bike",
            category = PlaceCategory.PARKING,
            latitude = lat,
            longitude = lon,
            reminderNote = note.trim().ifEmpty { null },
            iconKey = "parking",
        ), fromMap = true)
    }

    suspend fun markParking(place: SavedPlace, fromMap: Boolean = false): Boolean {
        val session = activeSessionId
        val recording = status.value != RecordingStatus.IDLE
        val saved = try {
            places.markParking(place, fromMap)
        } catch (_: android.database.sqlite.SQLiteException) {
            return false
        }
        if (recording && session == activeSessionId && status.value != RecordingStatus.IDLE) {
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
        scope.launch {
            runCatching { places.clearParking() }
        }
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
        if (fixFilter.lastObservation == loc.elapsedRealtimeNanos) {
            latestFixNanos = loc.elapsedRealtimeNanos
            // Fresh stationary measurements update the display only, never the track or distance.
            if (!retain) {
                _currentLocation.value = GeoPoint(loc.latitude,loc.longitude,timestamp = loc.observationTime())
                _stats.value = _stats.value.copy(accuracyMeters = accuracy,
                    currentSpeedKmh = speed?.times(3.6) ?: 0.0, liveBearingDegrees = loc.course())
            }
        }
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
                loc.hasAltitude() && it.isFinite() && (!loc.hasVerticalAccuracy() || loc.verticalAccuracyMeters <= 25f)
            },
            timestamp = recordingEpoch + (loc.elapsedRealtimeNanos / 1_000_000L - startTimeMillis).coerceAtLeast(0L),
        )
        _currentLocation.value = point

        val currentList = _recordedPoints.value
        if (pendingSegment) {
            synchronized(segmentStarts) {
                if (segmentStarts.lastOrNull() != currentList.size) segmentStarts.add(currentList.size)
            }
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
                if (prevEle != null && ele - prevEle >= 3.0) {
                    elevationGainMeters += (ele - prevEle)
                    lastRecordedElevation = ele
                }
                if (prevEle == null || prevEle - ele >= 3.0) lastRecordedElevation = ele
            }
        } else {
            lastRecordedElevation = point.elevation
        }

        val updated = ArrayList<GeoPoint>(currentList.size + 1).apply {
            addAll(currentList)
            add(point)
        }
        _recordedPoints.value = updated
        lastAcceptedLocation = Location(loc)

        val currentDuration = accumulatedDurationMillis + (SystemClock.elapsedRealtime() - lastTimerTickTime)
        val durationSec = currentDuration / 1000.0
        val currentSpeedKmh = speed?.let { it * 3.6 } ?: derivedSpeed
        if (currentSpeedKmh.isFinite() && currentSpeedKmh in 0.0..320.0 && currentSpeedKmh > maxSpeedKmh) {
            maxSpeedKmh = currentSpeedKmh
        }
        val avgSpeedKmh = if (durationSec > 2.0 && totalDistanceMeters > 0.0) (totalDistanceMeters / durationSec) * 3.6 else 0.0
        val liveBearing = loc.course()

        _stats.value = RecordingStats(
            durationMillis = currentDuration,
            distanceMeters = totalDistanceMeters,
            currentSpeedKmh = currentSpeedKmh,
            avgSpeedKmh = avgSpeedKmh,
            maxSpeedKmh = maxSpeedKmh,
            elevationGainMeters = elevationGainMeters,
            currentElevationMeters = point.elevation,
            liveBearingDegrees = liveBearing,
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
}

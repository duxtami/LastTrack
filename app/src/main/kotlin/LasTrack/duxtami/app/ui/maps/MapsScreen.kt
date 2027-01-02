@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package LasTrack.duxtami.app.ui.maps

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import LasTrack.duxtami.app.R
import LasTrack.duxtami.app.core.map.MapAvailability
import LasTrack.duxtami.app.core.model.AppPreferences
import LasTrack.duxtami.app.core.model.CoordinateParser
import LasTrack.duxtami.app.core.model.GeoPoint
import LasTrack.duxtami.app.core.model.MapProviderId
import LasTrack.duxtami.app.core.model.NavBarStyle
import LasTrack.duxtami.app.core.model.PlaceCategory
import LasTrack.duxtami.app.core.model.RouteGeometry
import LasTrack.duxtami.app.core.model.RouteLineStyle
import LasTrack.duxtami.app.core.model.SavedPlace
import LasTrack.duxtami.app.core.parser.GeoMath
import LasTrack.duxtami.app.core.parser.RouteColorizer
import LasTrack.duxtami.app.core.parser.TurnManeuver
import LasTrack.duxtami.app.core.model.RouteColorMode
import LasTrack.duxtami.app.theme.GroupedItemShapes
import LasTrack.duxtami.app.ui.common.Formatters
import LasTrack.duxtami.app.ui.common.GoogleMapsLauncher
import LasTrack.duxtami.app.ui.details.maneuverIcon
import LasTrack.duxtami.app.ui.glass.LocalAppBackdrop
import LasTrack.duxtami.app.ui.glass.LocalGlassEffectConfig
import LasTrack.duxtami.app.ui.glass.LocalIsGlassNavBar
import LasTrack.duxtami.app.ui.glass.LocalMapGlassBackdrop
import LasTrack.duxtami.app.ui.glass.backdrop.backdrops.layerBackdrop
import LasTrack.duxtami.app.ui.glass.backdrop.backdrops.rememberLayerBackdrop
import LasTrack.duxtami.app.ui.glass.isGlassAllowed
import LasTrack.duxtami.app.ui.glass.liquidGlass
import LasTrack.duxtami.app.ui.glass.rememberLastTrackGlassConfig
import LasTrack.duxtami.app.ui.logs.AppLogger
import LasTrack.duxtami.app.ui.places.PlaceIcons
import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Accessible
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.DirectionsBike
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.LocalParking
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.SatelliteAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.RateReview
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarOutline
import androidx.compose.material.icons.automirrored.filled.StarHalf
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.Train
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import LasTrack.duxtami.app.ui.glass.LastWaveIcon as Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import org.osmdroid.events.DelayedMapListener
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.MapTileProviderBasic
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint as OsmGeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.FolderOverlay
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.ScaleBarOverlay
import org.osmdroid.views.overlay.TilesOverlay
import org.osmdroid.views.overlay.compass.CompassOverlay
import org.osmdroid.views.overlay.compass.InternalCompassOrientationProvider
import org.osmdroid.views.overlay.gestures.RotationGestureOverlay
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun providerName(id: MapProviderId): String = stringResource(
    when (id) {
        MapProviderId.GOOGLE_MAPS -> R.string.provider_google
        MapProviderId.OPEN_STREET_MAP -> R.string.provider_osm
        MapProviderId.ARCGIS -> R.string.provider_arcgis
        MapProviderId.MAPBOX -> R.string.provider_mapbox
    },
)

@Composable
fun providerRequirement(id: MapProviderId): String = stringResource(
    when (id) {
        MapProviderId.GOOGLE_MAPS -> R.string.provider_google_requirement
        MapProviderId.OPEN_STREET_MAP -> R.string.provider_osm_requirement
        MapProviderId.ARCGIS -> R.string.provider_arcgis_requirement
        MapProviderId.MAPBOX -> R.string.provider_mapbox_requirement
    },
)

@Composable
fun availabilityText(availability: MapAvailability): String = stringResource(
    when (availability) {
        MapAvailability.Ready -> R.string.availability_ready
        is MapAvailability.NotConfigured -> R.string.availability_not_configured
        is MapAvailability.Unavailable -> R.string.availability_unavailable
    },
)

data class SelectedMapPlace(
    val latitude: Double,
    val longitude: Double,
    val title: String,
    val address: String,
    val categoryLabel: String? = null,
    val suggestedCategory: PlaceCategory = PlaceCategory.FAVORITE,
    val phone: String? = null,
    val website: String? = null,
    val openingHours: String? = null,
    val cuisine: String? = null,
    val operatorName: String? = null,
    val wheelchair: String? = null,
    val isLoading: Boolean = false,
    val details: String? = null,
    val trainData: Boolean = false,
)

@Composable
internal fun MapsScreen(
    onExplore: (StopPin?) -> Unit,
    onTrains: () -> Unit,
    targetLat: Double? = null,
    targetLon: Double? = null,
    targetTitle: String? = null,
    initialRouteId: String? = null,
    startNavigation: Boolean = false,
    startReplay: Boolean = false,
    trainDataAttribution: Boolean = false,
    viewModel: MapsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isGlassNav = LocalIsGlassNavBar.current
    val recordingInset = if (isGlassNav) 92.dp else 16.dp
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val useGlassPills = state.preferences.navBarStyle == NavBarStyle.LIQUID_GLASS &&
        LocalGlassEffectConfig.current.anyComponentEnabled
    val mapboxToken = state.preferences.mapboxAccessToken.ifBlank { context.getString(R.string.mapbox_access_token) }.trim()
    val trainsEnabled = state.preferences.showLiveTrains && state.selectedAvailability is MapAvailability.Ready &&
        (state.selected != MapProviderId.MAPBOX || MapboxRequests.validToken(mapboxToken))
    val mapTrains = rememberMainMapTrains(trainsEnabled)
    var trainViewport by remember(state.selected) { mutableStateOf<BoundingBox?>(null) }

    var liveCamera by rememberSaveable { mutableStateOf(LiveCamera.FREE) }
    var tool by rememberSaveable { mutableStateOf<MapTool?>(null) }
    var tripTarget by remember { mutableStateOf<StopPin?>(null) }
    val recent = remember { androidx.compose.runtime.mutableStateListOf<StopPin>() }
    var showProviders by remember { mutableStateOf(false) }
    var showNavStepsSheet by remember { mutableStateOf(false) }
    var showDirectionsPage by remember { mutableStateOf(false) }
    var activeMapView by remember { mutableStateOf<MapView?>(null) }
    var activeMapbox by remember { mutableStateOf<MapboxController?>(null) }
    var showMapboxSetup by remember { mutableStateOf(false) }
    val replay = rememberJourneyReplayState()
    val replayTimeline = rememberRouteReplayTimeline(state.routeGeometry)
    var pendingReplay by rememberSaveable(initialRouteId, startReplay) { mutableStateOf(startReplay) }
    var pendingReplayRouteId by rememberSaveable(initialRouteId) { mutableStateOf(initialRouteId) }
    var locationOverlayRef by remember { mutableStateOf<MyLocationNewOverlay?>(null) }

    var showSaveSheet by remember { mutableStateOf(false) }
    var showParkBikeDialog by remember { mutableStateOf(false) }
    var showAddWaypointDialog by remember { mutableStateOf(false) }
    var trackNameInput by remember { mutableStateOf("") }
    var trackDescInput by remember { mutableStateOf("") }
    var bikeNoteInput by remember { mutableStateOf("Parked Bike") }
    var waypointNameInput by remember { mutableStateOf("") }
    var waypointDescInput by remember { mutableStateOf("") }

    var showSearchDialog by remember { mutableStateOf(false) }
    var showSpeedometer by remember { mutableStateOf(false) }
    var compassTarget by remember { mutableStateOf<Triple<String, Double, Double>?>(null) }
    var placeSearchJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var selectedPlace by remember { mutableStateOf<SelectedMapPlace?>(null) }

    fun requestReplay() {
        if (replayTimeline == null || state.recordingStatus != RecordingStatus.IDLE) return
        val token = state.preferences.mapboxAccessToken.ifBlank { context.getString(R.string.mapbox_access_token) }.trim()
        pendingReplayRouteId = state.route?.id
        pendingReplay = true
        if (!MapboxRequests.validToken(token)) {
            showMapboxSetup = true
            return
        }
        if (state.selected != MapProviderId.MAPBOX) viewModel.selectProvider(MapProviderId.MAPBOX)
    }

    LaunchedEffect(pendingReplay, pendingReplayRouteId, replayTimeline, state.route?.id, state.selected, state.preferences.mapboxAccessToken, state.recordingStatus, state.isNavigating) {
        if (!pendingReplay || replayTimeline == null) return@LaunchedEffect
        if (pendingReplayRouteId != null && state.route?.id != pendingReplayRouteId) return@LaunchedEffect
        if (state.recordingStatus != RecordingStatus.IDLE) {
            pendingReplay = false
            Toast.makeText(context, "Finish recording before replaying a journey", Toast.LENGTH_SHORT).show()
            return@LaunchedEffect
        }
        val token = state.preferences.mapboxAccessToken.ifBlank { context.getString(R.string.mapbox_access_token) }.trim()
        if (!MapboxRequests.validToken(token)) {
            showMapboxSetup = true
            return@LaunchedEffect
        }
        if (state.selected != MapProviderId.MAPBOX) {
            viewModel.selectProvider(MapProviderId.MAPBOX)
            return@LaunchedEffect
        }
        if (state.isNavigating) {
            viewModel.stopRouteNavigation()
            return@LaunchedEffect
        }
        selectedPlace = null
        showDirectionsPage = false
        state.pendingMapTarget?.id?.let(viewModel::consumePendingMapTarget)
        state.route?.id?.let(viewModel::consumeAutoFit)
        replay.open(replayTimeline)
        pendingReplay = false
    }

    LaunchedEffect(replayTimeline, state.selected, mapboxToken, state.selectedAvailability, state.recordingStatus, state.isNavigating) {
        if (replay.isActive && (replay.timeline !== replayTimeline || state.selected != MapProviderId.MAPBOX ||
                !MapboxRequests.validToken(mapboxToken) || state.selectedAvailability !is MapAvailability.Ready ||
                state.recordingStatus != RecordingStatus.IDLE || state.isNavigating)) {
            replay.close()
        }
    }

    // Seed adaptive glass contrast immediately from active basemap style
    val basemapIsDark = MapTileSources.isDarkBasemap(state.selected, state.basemap?.id)
    var sampledBottomDark by remember(state.selected, state.basemap?.id) { mutableStateOf(basemapIsDark) }
    var sampledTopDark by remember(state.selected, state.basemap?.id) { mutableStateOf(basemapIsDark) }

    LaunchedEffect(sampledTopDark, sampledBottomDark) {
        viewModel.updateMapSurfaceBrightness(topDark = sampledTopDark, bottomDark = sampledBottomDark)
    }

    LaunchedEffect(initialRouteId, startNavigation) {
        if (!initialRouteId.isNullOrBlank()) {
            viewModel.handleIncomingRoute(initialRouteId, startNavigation)
        }
    }

    val pendingTarget = state.pendingMapTarget
    LaunchedEffect(pendingTarget?.id, activeMapView, activeMapbox) {
        if (replay.isActive) return@LaunchedEffect
        if (pendingTarget != null) {
            val tLat = pendingTarget.latitude
            val tLon = pendingTarget.longitude
            val tTitle = pendingTarget.title ?: "Selected Location"
            selectedPlace = SelectedMapPlace(
                latitude = tLat,
                longitude = tLon,
                title = tTitle,
                address = String.format(Locale.US, "%.5f, %.5f", tLat, tLon),
                isLoading = true,
            )
            activeMapView?.controller?.let { ctrl ->
                ctrl.animateTo(OsmGeoPoint(tLat, tLon))
                ctrl.setZoom(17.0)
            }
            activeMapbox?.move(tLat, tLon, 17.0)
            if (activeMapView != null || activeMapbox != null) {
                viewModel.consumePendingMapTarget(pendingTarget.id)
            }
            val details = runCatching { PlaceSearchManager.reverseGeocode(tLat, tLon) }.getOrNull()
            if (replay.isActive) return@LaunchedEffect
            selectedPlace = SelectedMapPlace(
                latitude = tLat,
                longitude = tLon,
                title = pendingTarget.title ?: details?.name ?: tTitle,
                address = details?.address ?: String.format(Locale.US, "%.5f, %.5f", tLat, tLon),
                categoryLabel = details?.categoryLabel,
                suggestedCategory = details?.suggestedCategory ?: PlaceCategory.FAVORITE,
                phone = details?.phone,
                website = details?.website,
                openingHours = details?.openingHours,
                cuisine = details?.cuisine,
                operatorName = details?.operatorName,
                wheelchair = details?.wheelchair,
                details = details?.details,
            )
        }
    }

    LaunchedEffect(targetLat, targetLon, activeMapView, activeMapbox) {
        if (replay.isActive) return@LaunchedEffect
        if (targetLat != null && targetLon != null && state.pendingMapTarget == null) {
            selectedPlace = SelectedMapPlace(
                latitude = targetLat,
                longitude = targetLon,
                title = targetTitle ?: "Selected Location",
                address = String.format(Locale.US, "%.5f, %.5f", targetLat, targetLon),
                isLoading = !trainDataAttribution,
                categoryLabel = if (trainDataAttribution) "Railway journey" else null,
                trainData = trainDataAttribution,
            )
            activeMapView?.controller?.let { ctrl ->
                ctrl.animateTo(OsmGeoPoint(targetLat, targetLon))
                ctrl.setZoom(17.0)
            }
            activeMapbox?.move(targetLat, targetLon, 17.0)
            if (trainDataAttribution) return@LaunchedEffect
            val details = runCatching { PlaceSearchManager.reverseGeocode(targetLat, targetLon) }.getOrNull()
            if (replay.isActive) return@LaunchedEffect
            selectedPlace = SelectedMapPlace(
                latitude = targetLat,
                longitude = targetLon,
                title = targetTitle ?: details?.name ?: "Selected Location",
                address = details?.address ?: String.format(Locale.US, "%.5f, %.5f", targetLat, targetLon),
                categoryLabel = details?.categoryLabel,
                suggestedCategory = details?.suggestedCategory ?: PlaceCategory.FAVORITE,
                phone = details?.phone,
                website = details?.website,
                openingHours = details?.openingHours,
                cuisine = details?.cuisine,
                operatorName = details?.operatorName,
                wheelchair = details?.wheelchair,
                details = details?.details,
            )
        }
    }

    BackHandler(enabled = replay.isActive || showDirectionsPage || state.isNavigating || state.route != null || selectedPlace != null) {
        when {
            replay.isActive -> replay.close()
            showDirectionsPage -> showDirectionsPage = false
            selectedPlace != null -> selectedPlace = null
            state.isNavigating -> viewModel.stopRouteNavigation()
            state.route != null -> viewModel.clearActiveRoute()
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* Live recording notification displays automatically once granted */ }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { perms ->
        val granted = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            viewModel.recordingManager.startLocationUpdates()
            locationOverlayRef?.enableMyLocation()
        }
    }

    LaunchedEffect(Unit) {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (fine || coarse) {
            viewModel.recordingManager.startLocationUpdates()
        } else {
            permissionLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
            )
        }
    }

    fun checkAndStartRecording() {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (fine) {
            // Request POST_NOTIFICATIONS on Android 13+ so the Live Updates notification actually shows up!
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val notifGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                if (!notifGranted) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            if (viewModel.startRecording()) {
                val loc = viewModel.recordingManager.getCurrentLocationDirectly() ?: state.currentLocation
                if (loc != null) {
                    activeMapbox?.move(loc.latitude, loc.longitude)
                    activeMapView?.controller?.animateTo(OsmGeoPoint(loc.latitude, loc.longitude))
                    if ((activeMapView?.zoomLevelDouble ?: 5.0) < 16.0) {
                        activeMapView?.controller?.setZoom(17.0)
                    }
                }
                Toast.makeText(context, "Live GPS recording started", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "Enable GPS / precise location to start recording", Toast.LENGTH_LONG).show()
            }
        } else {
            permissionLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
            )
        }
    }

    fun animateToCurrentLocation() {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!fine && !coarse) {
            permissionLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
            )
            return
        }

        viewModel.recordingManager.startLocationUpdates()
        val loc = viewModel.recordingManager.getCurrentLocationDirectly() ?: state.currentLocation
        if (loc != null) {
            activeMapbox?.move(loc.latitude, loc.longitude)
            activeMapView?.controller?.animateTo(OsmGeoPoint(loc.latitude, loc.longitude))
            activeMapView?.controller?.setZoom(17.0)
        } else {
            locationOverlayRef?.myLocation?.let { myLoc ->
                activeMapView?.controller?.animateTo(myLoc)
                activeMapView?.controller?.setZoom(17.0)
            } ?: run {
                Toast.makeText(context, "Acquiring GPS location…", Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(state.isNavigating, replay.isActive, state.selected) {
        liveCamera = when {
            replay.isActive || !state.isNavigating -> LiveCamera.FREE
            state.selected == MapProviderId.MAPBOX -> LiveCamera.FOLLOW
            else -> LiveCamera.NORTH
        }
    }
    LaunchedEffect(liveCamera, activeMapView, state.currentLocation) {
        if (liveCamera == LiveCamera.NORTH && !replay.isActive) {
            state.currentLocation?.let { fix ->
                if (System.currentTimeMillis() - (fix.timestamp ?: 0) in 0..10000L) {
                    activeMapView?.mapOrientation = 0f
                    activeMapView?.controller?.animateTo(OsmGeoPoint(fix.latitude,fix.longitude))
                }
            }
        }
    }
    fun handlePlacesPillClick() {
        activeMapbox?.let { map ->
            if (!state.preferences.showMapPlaces) viewModel.setShowMapPlaces(true)
            if (map.zoom < 12.0) {
                map.move(map.center.latitude(), map.center.longitude(), 15.2)
            } else if (state.preferences.showMapPlaces && state.nearbyPois.isNotEmpty()) {
                viewModel.setShowMapPlaces(false)
            } else {
                val (box, zoom) = map.viewport()
                viewModel.refreshVisiblePois(box.latSouth, box.lonWest, box.latNorth, box.lonEast, zoom, true, immediate = true)
            }
            return
        }
        val map = activeMapView
        val currentZoom = map?.zoomLevelDouble ?: 5.0
        val wasEnabled = state.preferences.showMapPlaces

        if (!wasEnabled) {
            viewModel.setShowMapPlaces(true)
            if (map != null && currentZoom < 12.0) {
                map.controller.setZoom(15.2)
                Toast.makeText(context, "Zooming in to load live places…", Toast.LENGTH_SHORT).show()
            } else if (map != null) {
                val box = map.boundingBox
                viewModel.refreshVisiblePois(box.latSouth, box.lonWest, box.latNorth, box.lonEast, currentZoom, true, immediate = true)
            }
        } else if (state.nearbyPois.isEmpty() && map != null) {
            if (currentZoom < 12.0) {
                map.controller.setZoom(15.2)
                Toast.makeText(context, "Zooming in to load live places…", Toast.LENGTH_SHORT).show()
            } else {
                val box = map.boundingBox
                viewModel.refreshVisiblePois(box.latSouth, box.lonWest, box.latNorth, box.lonEast, currentZoom, true, immediate = true)
            }
        } else {
            viewModel.setShowMapPlaces(false)
        }
    }

    fun inspectCoordinate(latitude: Double, longitude: Double) {
        selectedPlace = SelectedMapPlace(latitude, longitude, "Selected location", "Loading place details…", isLoading = true)
        scope.launch {
            val details = PlaceSearchManager.reverseGeocode(latitude, longitude)
            if (selectedPlace?.latitude == latitude && selectedPlace?.longitude == longitude) {
                selectedPlace = SelectedMapPlace(latitude, longitude, details.name, details.address,
                    details.categoryLabel, details.suggestedCategory, details.phone, details.website,
                    details.openingHours, details.cuisine, details.operatorName, details.wheelchair)
                    .copy(details = details.details)
            }
        }
    }

    if (showMapboxSetup) {
        var submitted by remember { mutableStateOf(false) }
        MapboxSetupDialog(
            state.preferences,
            onSave = { token, style ->
                submitted = true
                viewModel.configureMapbox(token, style)
            },
            onDismiss = {
                showMapboxSetup = false
                if (!submitted) pendingReplay = false
            },
        )
    }
    LaunchedEffect(state.selected) {
        if (state.selected == MapProviderId.MAPBOX) {
            activeMapView = null
            locationOverlayRef = null
        } else activeMapbox = null
    }

    val mapContentBackdrop = rememberLayerBackdrop()
    val nativeMapGlassAllowed = useGlassPills && state.selected == MapProviderId.MAPBOX &&
        state.selectedAvailability is MapAvailability.Ready && isGlassAllowed()
    val publishMapGlassBackdrop = LocalMapGlassBackdrop.current

    Box(modifier = Modifier.fillMaxSize()) {
        val nativeMapBackdrop = if (nativeMapGlassAllowed && activeMapbox != null) {
            MapboxGlassBackdrop(
                controller = activeMapbox!!,
                refreshKey = listOf(state.basemap?.id, state.routeGeometry, state.recordedPoints.lastOrNull(), replay.sample),
                modifier = Modifier.fillMaxSize(),
            )
        } else null
        val activeMapBackdrop = nativeMapBackdrop ?: mapContentBackdrop
        val useRealGlassOnMapPills = useGlassPills && state.selectedAvailability is MapAvailability.Ready &&
            isGlassAllowed() && (state.selected != MapProviderId.MAPBOX || nativeMapBackdrop != null)
        SideEffect { publishMapGlassBackdrop?.invoke(nativeMapBackdrop) }
        DisposableEffect(publishMapGlassBackdrop) {
            onDispose { publishMapGlassBackdrop?.invoke(null) }
        }
        if (state.selectedAvailability is MapAvailability.Ready) {
            if (state.selected == MapProviderId.MAPBOX) {
                val token = state.preferences.mapboxAccessToken.ifBlank { context.getString(R.string.mapbox_access_token) }.trim()
                if (!MapboxRequests.validToken(token)) {
                    Column(
                        modifier = Modifier.align(Alignment.Center).padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(72.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.Layers, contentDescription = null, modifier = Modifier.size(34.dp), tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                        Text("Mapbox Satellite", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text(
                            "Add a free public Mapbox token (pk.…) for Satellite, 3D terrain, and journey replay — or switch to Google Maps, ArcGIS, or OpenStreetMap right away.",
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(onClick = { showMapboxSetup = true }) { Text("Connect Mapbox Token") }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = { viewModel.selectProvider(MapProviderId.GOOGLE_MAPS) }) { Text("Google Maps") }
                            TextButton(onClick = { viewModel.selectProvider(MapProviderId.ARCGIS) }) { Text("ArcGIS") }
                            TextButton(onClick = { viewModel.selectProvider(MapProviderId.OPEN_STREET_MAP) }) { Text("OSM") }
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(if (useRealGlassOnMapPills) Modifier.layerBackdrop(mapContentBackdrop) else Modifier),
                    ) {
                        MapboxLiveMap(
                            modifier = Modifier.fillMaxSize(),
                            basemapId = state.basemap?.id,
                            initialCamera = state.cameraState,
                            autoFitRouteId = state.autoFitPendingRouteId,
                            geometry = state.routeGeometry,
                            pinnedRoutes = state.pinnedRoutes,
                            recordedPoints = state.recordedPoints,
                            recordedSegmentStarts = state.recordedSegmentStarts,
                            currentLocation = state.currentLocation,
                            liveCamera = liveCamera,
                            liveBearing = state.recordingStats.liveBearingDegrees?.toDouble(),
                            onManualCamera = { liveCamera = LiveCamera.FREE },
                            travelled = state.navigationProgress?.takeUnless { it.isOffRoute }?.let {
                                (it.closestPointIndex - (state.directionsPlan?.approachPoints?.size?.minus(1) ?: 0).coerceAtLeast(0)).coerceAtLeast(0)
                            } ?: 0,
                            parkedBike = state.parkedBike,
                            nearbyPois = state.nearbyPois,
                            savedPlaces = state.savedPlaces,
                            selectedPlace = selectedPlace,
                            preferences = state.preferences,
                            replaySample = replay.sample,
                            replayCameraMode = replay.cameraMode,
                            replayVehicle = replay.vehicle,
                            onCreated = { activeMapbox = it },
                            onSetup = { showMapboxSetup = true },
                            onFallbackProvider = { viewModel.selectProvider(MapProviderId.GOOGLE_MAPS) },
                            onCameraChanged = viewModel::onCameraMoved,
                            onAutoFitConsumed = viewModel::consumeAutoFit,
                            onViewportChanged = { box, zoom ->
                                trainViewport = box.takeIf { zoom >= 9.0 }
                                viewModel.refreshVisiblePois(box.latSouth, box.lonWest, box.latNorth, box.lonEast, zoom, state.preferences.showMapPlaces)
                            },
                            onPoiClicked = { poi ->
                                selectedPlace = SelectedMapPlace(poi.latitude, poi.longitude, poi.name,
                                    poi.address ?: String.format(Locale.US, "%.5f, %.5f", poi.latitude, poi.longitude),
                                    poi.categoryLabel, poi.suggestedCategory, poi.phone, poi.website,
                                    poi.openingHours, poi.cuisine, poi.operatorName, poi.wheelchair)
                                    .copy(details = poi.details)
                            },
                            onSavedPlaceClicked = { place ->
                                selectedPlace = SelectedMapPlace(place.latitude, place.longitude, place.name,
                                    place.description.orEmpty(), place.displayCategory, place.category)
                            },
                            onMapClicked = { latitude, longitude ->
                                replay.close()
                                if (mapTrains.selectNearest(latitude, longitude, activeMapbox?.zoom ?: state.cameraState.zoom)) {
                                    selectedPlace = null
                                } else {
                                    inspectCoordinate(latitude, longitude)
                                }
                            },
                        ) { view ->
                            if (trainsEnabled) MainMapboxTrains(view, mapTrains, trainViewport)
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (useRealGlassOnMapPills) Modifier.layerBackdrop(mapContentBackdrop) else Modifier),
                ) {
                    LiveMapView(
                        modifier = Modifier.fillMaxSize(),
                        provider = state.selected,
                        basemapId = state.basemap?.id,
                        initialCamera = state.cameraState,
                        autoFitRouteId = state.autoFitPendingRouteId,
                        geometry = state.routeGeometry,
                        approachPoints = state.directionsPlan?.approachPoints.orEmpty(),
                        pinnedRoutes = state.pinnedRoutes,
                        recordedPoints = state.recordedPoints,
                        recordedSegmentStarts = state.recordedSegmentStarts,
                        parkedBike = state.parkedBike,
                        nearbyPois = state.nearbyPois,
                        savedPlaces = state.savedPlaces,
                        selectedPlace = selectedPlace,
                        preferences = state.preferences,
                        onMapCreated = { activeMapView = it },
                        onLocationOverlayCreated = { locationOverlayRef = it },
                        onCameraChanged = viewModel::onCameraMoved,
                        onAutoFitConsumed = viewModel::consumeAutoFit,
                        onSurfaceBrightnessSampled = { topDark, bottomDark ->
                            sampledTopDark = topDark
                            sampledBottomDark = bottomDark
                        },
                        onViewportChanged = { box, zoom ->
                            viewModel.refreshVisiblePois(
                                south = box.latSouth,
                                west = box.lonWest,
                                north = box.latNorth,
                                east = box.lonEast,
                                zoom = zoom,
                                showPlaces = state.preferences.showMapPlaces,
                            )
                        },
                        onPoiClicked = { poi ->
                            selectedPlace = SelectedMapPlace(
                                latitude = poi.latitude,
                                longitude = poi.longitude,
                                title = poi.name,
                                address = poi.address ?: String.format(Locale.US, "%.5f, %.5f", poi.latitude, poi.longitude),
                                categoryLabel = poi.categoryLabel,
                                suggestedCategory = poi.suggestedCategory,
                                phone = poi.phone,
                                website = poi.website,
                                openingHours = poi.openingHours,
                                cuisine = poi.cuisine,
                                operatorName = poi.operatorName,
                                wheelchair = poi.wheelchair,
                                details = poi.details,
                            )
                            if (poi.address == null) {
                                scope.launch {
                                    val details = PlaceSearchManager.reverseGeocode(poi.latitude, poi.longitude)
                                    if (selectedPlace?.latitude == poi.latitude && selectedPlace?.longitude == poi.longitude) {
                                        selectedPlace = selectedPlace?.copy(address = details.address)
                                    }
                                }
                            }
                        },
                        onSavedPlaceClicked = { place ->
                            selectedPlace = SelectedMapPlace(
                                latitude = place.latitude,
                                longitude = place.longitude,
                                title = place.name,
                                address = place.description?.takeIf { it.isNotBlank() }
                                    ?: String.format(Locale.US, "%.5f, %.5f", place.latitude, place.longitude),
                                categoryLabel = place.displayCategory,
                                suggestedCategory = place.category,
                            )
                        },
                        onMapClicked = mapClick@ { lat, lon ->
                            if (mapTrains.selectNearest(lat, lon, activeMapView?.zoomLevelDouble ?: state.cameraState.zoom)) {
                                selectedPlace = null
                                return@mapClick
                            }
                            val defaultTitle = String.format(Locale.US, "%.5f, %.5f", lat, lon)
                            selectedPlace = SelectedMapPlace(
                                latitude = lat,
                                longitude = lon,
                                title = defaultTitle,
                                address = "Looking up real place details…",
                                isLoading = true,
                            )
                            scope.launch {
                                val details = PlaceSearchManager.reverseGeocode(lat, lon)
                                selectedPlace = SelectedMapPlace(
                                    latitude = lat,
                                    longitude = lon,
                                    title = details.name,
                                    address = details.address,
                                    categoryLabel = details.categoryLabel,
                                    suggestedCategory = details.suggestedCategory,
                                    phone = details.phone,
                                    website = details.website,
                                    openingHours = details.openingHours,
                                    cuisine = details.cuisine,
                                    operatorName = details.operatorName,
                                    wheelchair = details.wheelchair,
                                    details = details.details,
                                    isLoading = false,
                                )
                            }
                        },
                    )
                    if (trainsEnabled) activeMapView?.let { MainOsmMapTrains(it, mapTrains) }
                }
            }

            // Adaptive content colors for top Liquid Glass / frosted pills
            val pillContentColor = when {
                useGlassPills && sampledTopDark -> Color.White
                useGlassPills && !sampledTopDark -> Color(0xFF141619)
                else -> MaterialTheme.colorScheme.onSurface
            }
            val pillAccentColor = when {
                useGlassPills && sampledTopDark -> Color(0xFF80E2CC)
                useGlassPills && !sampledTopDark -> Color(0xFF006B58)
                else -> MaterialTheme.colorScheme.primary
            }
            val topPillConfig = rememberLastTrackGlassConfig(forceDarkBackdrop = sampledTopDark)
            val sidePillConfig = rememberLastTrackGlassConfig(forceDarkBackdrop = sampledBottomDark)
            val sideContentColor = if (sampledBottomDark) Color.White else Color(0xFF141619)
            val sideAccentColor = if (sampledBottomDark) Color(0xFF80E2CC) else Color(0xFF006B58)
            val smallControlShape = MaterialTheme.shapes.medium
            val largeControlShape = MaterialTheme.shapes.large
            val glassControlElevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp)
            val pillColor = if (useGlassPills) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHigh

            @Composable
            fun Modifier.mapPillGlass(): Modifier {
                if (!useGlassPills) return this
                val base = if (useRealGlassOnMapPills) this else shadow(5.dp, CircleShape, clip = false)
                return base.liquidGlass(
                    config = topPillConfig,
                    shape = CircleShape,
                    backdropAvailable = useRealGlassOnMapPills,
                )
            }

            @Composable
            fun Modifier.mapFloatingGlass(shape: CornerBasedShape, selected: Boolean = false): Modifier {
                if (!useGlassPills) return this
                val config = if (selected) sidePillConfig.copy(
                    surfaceTintColor = MaterialTheme.colorScheme.primaryContainer,
                    surfaceOpacity = 0.64f,
                ) else sidePillConfig
                val base = if (useRealGlassOnMapPills) this else shadow(5.dp, shape, clip = false)
                return base.liquidGlass(
                    config = config,
                    shape = shape,
                    backdropAvailable = useRealGlassOnMapPills,
                )
            }

            // --- Top Expressive Map Controls Bar (Places pill hidden; works in background!) ---
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CompositionLocalProvider(LocalAppBackdrop provides activeMapBackdrop) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        // Map Provider / Style Selector Pill (solid when glass OFF, optical Liquid Glass on both osmdroid and Mapbox)
                        Surface(
                            shape = CircleShape,
                            color = pillColor,
                            shadowElevation = if (useGlassPills) 0.dp else 6.dp,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .padding(end = 10.dp)
                                .mapPillGlass(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .clickable { showProviders = true }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    Icons.Filled.Layers,
                                    contentDescription = "Map Style",
                                    tint = pillAccentColor,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = "${providerName(state.selected)} · ${state.basemap?.name ?: "Default"}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = pillContentColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            // Open in Google Maps Pill
                            Surface(
                                shape = CircleShape,
                                color = pillColor,
                                shadowElevation = if (useGlassPills) 0.dp else 6.dp,
                                modifier = Modifier.mapPillGlass(),
                            ) {
                                IconButton(
                                    onClick = {
                                        val activeRoute = state.route
                                        if (activeRoute != null) {
                                            GoogleMapsLauncher.openRoute(context, activeRoute.name, state.routeGeometry)
                                        } else {
                                            val center = activeMapView?.let { runCatching { it.mapCenter }.getOrNull() }
                                            val lat = activeMapbox?.center?.latitude() ?: center?.latitude ?: state.cameraState.latitude
                                            val lon = activeMapbox?.center?.longitude() ?: center?.longitude ?: state.cameraState.longitude
                                            GoogleMapsLauncher.openCoordinates(context, lat, lon, "Location")
                                        }
                                    },
                                    modifier = Modifier.size(42.dp),
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.OpenInNew,
                                        contentDescription = stringResource(R.string.action_open_google_maps),
                                        tint = pillAccentColor,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }

                            // Search Pill
                            Surface(
                                shape = CircleShape,
                                color = if (useGlassPills) Color.Transparent else MaterialTheme.colorScheme.primaryContainer,
                                shadowElevation = if (useGlassPills) 0.dp else 6.dp,
                                modifier = Modifier.mapPillGlass(),
                            ) {
                                IconButton(
                                    onClick = { showSearchDialog = true },
                                    modifier = Modifier.size(42.dp),
                                ) {
                                    Icon(
                                        Icons.Filled.Search,
                                        contentDescription = "Search places",
                                        tint = if (useGlassPills) pillContentColor else MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                if (!replay.isActive) {
                    JourneyStrip(state, activeMapbox != null,
                        onTrip = { tool = MapTool.TRIPS },
                        onNearby = { tool = MapTool.ROADS },
                        onExplore = { onExplore(null) },
                        onTrains = onTrains,
                        camera = liveCamera, select = {
                            if (it != LiveCamera.FREE && (activeMapbox == null || state.currentLocation == null)) animateToCurrentLocation()
                            liveCamera = it
                        })
                }
                if (trainsEnabled && !replay.isActive && (mapTrains.selected != null ||
                    !state.isNavigating && state.recordingStatus == RecordingStatus.IDLE &&
                    state.cameraState.latitude in 6.0..38.0 && state.cameraState.longitude in 67.0..98.0)) MainMapTrainStatus(
                    state = mapTrains,
                    onShowTrains = {
                        val originLat = state.currentLocation?.latitude ?: state.cameraState.latitude
                        val originLon = state.currentLocation?.longitude ?: state.cameraState.longitude
                        val nearestTrain = mapTrains.network?.trains?.minByOrNull { train ->
                            GeoMath.haversineMeters(originLat, originLon, train.coordinates.latitude, train.coordinates.longitude)
                        }
                        nearestTrain?.let { train ->
                            mapTrains.selected = train
                            selectedPlace = null
                            val latitude = train.coordinates.latitude
                            val longitude = train.coordinates.longitude
                            activeMapbox?.move(latitude, longitude, 12.0)
                            activeMapView?.controller?.let { controller ->
                                controller.animateTo(OsmGeoPoint(latitude, longitude))
                                controller.setZoom(12.0)
                            }
                        }
                    },
                )

                // Official Google Maps-style Turn-by-Turn Navigation Banner & Compact Route Pill
                val activePlan = state.directionsPlan
                if (state.isNavigating && activePlan != null) {
                    GoogleMapsNavBanner(
                        plan = activePlan,
                        locked = state.streetDestination != null,
                        progress = state.navigationProgress,
                        onFlipRoute = {
                            viewModel.flipActiveRoute()
                            Toast.makeText(context, "Flipped route (A ↔ B)", Toast.LENGTH_SHORT).show()
                        },
                        onShowSteps = { showNavStepsSheet = true },
                    )
                } else {
                    state.route?.let { route ->
                        CompactRoutePill(
                            route = route,
                            routeColorArgb = state.preferences.routeLineColor,
                            onOpenDirections = {
                                showDirectionsPage = true
                            },
                            onCloseRoute = {
                                showDirectionsPage = false
                                viewModel.clearActiveRoute()
                            },
                        )
                    }
                }
                state.parkedBike?.let { bike ->
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.96f),
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 500.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Filled.DirectionsBike, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(20.dp))
                                    }
                                }
                                Column {
                                    Text(bike.note, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    val distText = state.currentLocation?.let { cur ->
                                        val d = GeoMath.haversineMeters(cur.latitude, cur.longitude, bike.latitude, bike.longitude)
                                        "${Formatters.distance(d)} away"
                                    } ?: "Location marked"
                                    Text(distText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                IconButton(
                                    onClick = {
                                        compassTarget = Triple(bike.note, bike.latitude, bike.longitude)
                                    },
                                ) {
                                    Icon(Icons.Filled.Explore, contentDescription = "Compass to Bike", tint = MaterialTheme.colorScheme.primary)
                                }
                                IconButton(
                                    onClick = {
                                        GoogleMapsLauncher.openCoordinates(context, bike.latitude, bike.longitude, bike.note)
                                    },
                                ) {
                                    Icon(Icons.Filled.Navigation, contentDescription = "Navigate to Bike", tint = MaterialTheme.colorScheme.primary)
                                }
                                IconButton(onClick = viewModel::clearParkedBike) {
                                    Icon(Icons.Filled.Close, contentDescription = "Clear")
                                }
                            }
                        }
                    }
                }
            }

            // Reserve only the visible dashboard. On short screens these controls scroll.
            val density = LocalDensity.current
            var dashboardHeight by remember { mutableStateOf(0.dp) }
            val expanded = state.recordingStatus != RecordingStatus.IDLE && !state.isRecordingMinimized
            val bottomControls = if (expanded) dashboardHeight + 8.dp else 72.dp
            // --- Right Map Controls ---
            if (!replay.isActive) {
            CompositionLocalProvider(LocalAppBackdrop provides activeMapBackdrop) {
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .navigationBarsPadding()
                    .padding(top = 64.dp, end = 16.dp, bottom = recordingInset + bottomControls)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val is3dActive = state.preferences.map3d && state.selected == MapProviderId.MAPBOX
                SmallFloatingActionButton(
                    onClick = {
                        if (state.selected == MapProviderId.MAPBOX) viewModel.toggle3d()
                        else if (state.preferences.mapboxAccessToken.isNotBlank() || context.getString(R.string.mapbox_access_token).isNotBlank()) {
                            viewModel.selectProvider(MapProviderId.MAPBOX)
                            if (!state.preferences.map3d) viewModel.toggle3d()
                        } else showMapboxSetup = true
                    },
                    containerColor = if (useGlassPills) Color.Transparent else if (is3dActive) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = if (useGlassPills) {
                        if (is3dActive) MaterialTheme.colorScheme.onPrimaryContainer else sideContentColor
                    } else if (is3dActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                    shape = smallControlShape,
                    elevation = if (useGlassPills) glassControlElevation else FloatingActionButtonDefaults.elevation(),
                    modifier = Modifier
                        .mapFloatingGlass(smallControlShape, selected = is3dActive)
                        .semantics {
                            contentDescription = if (is3dActive) "Switch to 2D map" else "Toggle 3D map (Mapbox)"
                        },
                ) {
                    Text(if (is3dActive) "2D" else "3D", fontWeight = FontWeight.Bold)
                }
                val osmOrientation = activeMapView?.let { runCatching { it.mapOrientation }.getOrDefault(0.0f) } ?: 0.0f
                val mbBearing = activeMapbox?.let { runCatching { it.bearing }.getOrDefault(0.0) } ?: 0.0
                if (kotlin.math.abs(osmOrientation) > 0.5f || kotlin.math.abs(mbBearing) > 0.5) {
                    SmallFloatingActionButton(
                        onClick = {
                            activeMapView?.setMapOrientation(0.0f, true)
                            activeMapbox?.resetNorth()
                        },
                        containerColor = if (useGlassPills) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = smallControlShape,
                        elevation = if (useGlassPills) glassControlElevation else FloatingActionButtonDefaults.elevation(3.dp),
                        modifier = Modifier.mapFloatingGlass(smallControlShape),
                    ) {
                        Icon(Icons.Filled.Explore, contentDescription = "Reset North", tint = if (useGlassPills) sideAccentColor else MaterialTheme.colorScheme.primary)
                    }
                }

                SmallFloatingActionButton(
                    onClick = { showSpeedometer = true },
                    containerColor = if (useGlassPills) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = if (useGlassPills) sideAccentColor else MaterialTheme.colorScheme.primary,
                    shape = smallControlShape,
                    elevation = if (useGlassPills) glassControlElevation else FloatingActionButtonDefaults.elevation(3.dp),
                    modifier = Modifier.mapFloatingGlass(smallControlShape),
                ) {
                    Icon(Icons.Filled.Speed, contentDescription = "Speedometer & HUD")
                }

                SmallFloatingActionButton(
                    onClick = { showParkBikeDialog = true },
                    containerColor = if (useGlassPills) Color.Transparent else MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = if (useGlassPills) sideContentColor else MaterialTheme.colorScheme.onSecondaryContainer,
                    shape = smallControlShape,
                    elevation = if (useGlassPills) glassControlElevation else FloatingActionButtonDefaults.elevation(3.dp),
                    modifier = Modifier.mapFloatingGlass(smallControlShape),
                ) {
                    Icon(Icons.Filled.DirectionsBike, contentDescription = "Park Bike")
                }

                SmallFloatingActionButton(
                    onClick = { animateToCurrentLocation() },
                    containerColor = if (useGlassPills) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = if (useGlassPills) sideAccentColor else MaterialTheme.colorScheme.primary,
                    shape = smallControlShape,
                    elevation = if (useGlassPills) glassControlElevation else FloatingActionButtonDefaults.elevation(3.dp),
                    modifier = Modifier.mapFloatingGlass(smallControlShape),
                ) {
                    Icon(Icons.Filled.MyLocation, contentDescription = "My Live Location")
                }

                if (state.routeGeometry != null) {
                    if (!replay.isActive && state.recordingStatus == RecordingStatus.IDLE && !state.isNavigating) {
                        SmallFloatingActionButton(
                            onClick = ::requestReplay,
                            containerColor = if (useGlassPills) Color.Transparent else MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = if (useGlassPills) sideContentColor else MaterialTheme.colorScheme.onSecondaryContainer,
                            shape = smallControlShape,
                            elevation = if (useGlassPills) glassControlElevation else FloatingActionButtonDefaults.elevation(),
                            modifier = Modifier.mapFloatingGlass(smallControlShape),
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = "Replay journey")
                        }
                    }
                    FloatingActionButton(
                        onClick = { activeMapView?.let { map -> fitRoute(map, state.routeGeometry) }; activeMapbox?.fit(state.routeGeometry) },
                        containerColor = if (useGlassPills) Color.Transparent else MaterialTheme.colorScheme.primaryContainer,
                        contentColor = if (useGlassPills) sideAccentColor else MaterialTheme.colorScheme.onPrimaryContainer,
                        shape = largeControlShape,
                        elevation = if (useGlassPills) glassControlElevation else FloatingActionButtonDefaults.elevation(4.dp),
                        modifier = Modifier.size(44.dp).mapFloatingGlass(largeControlShape),
                    ) {
                        Icon(Icons.Filled.CenterFocusStrong, contentDescription = stringResource(R.string.fit_route), modifier = Modifier.size(20.dp))
                    }
                }

                SmallFloatingActionButton(
                    onClick = { activeMapView?.controller?.zoomIn(); activeMapbox?.zoomBy(1.0) },
                    containerColor = if (useGlassPills) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = if (useGlassPills) sideContentColor else MaterialTheme.colorScheme.onSurface,
                    shape = smallControlShape,
                    elevation = if (useGlassPills) glassControlElevation else FloatingActionButtonDefaults.elevation(2.dp),
                    modifier = Modifier.mapFloatingGlass(smallControlShape),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Zoom In")
                }

                SmallFloatingActionButton(
                    onClick = { activeMapView?.controller?.zoomOut(); activeMapbox?.zoomBy(-1.0) },
                    containerColor = if (useGlassPills) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = if (useGlassPills) sideContentColor else MaterialTheme.colorScheme.onSurface,
                    shape = smallControlShape,
                    elevation = if (useGlassPills) glassControlElevation else FloatingActionButtonDefaults.elevation(2.dp),
                    modifier = Modifier.mapFloatingGlass(smallControlShape),
                ) {
                    Icon(Icons.Filled.Remove, contentDescription = "Zoom Out")
                }
            }
            }
            }

            // --- Slide-up Google-Maps-Style Place Details Bottom Sheet ---
            selectedPlace?.let { place ->
                val distText = remember(place.latitude, place.longitude, state.currentLocation) {
                    state.currentLocation?.let { cur ->
                        Formatters.distance(GeoMath.haversineMeters(cur.latitude, cur.longitude, place.latitude, place.longitude)) + " away"
                    }
                }
                val placesApiKey = remember(state.preferences.googlePlacesApiKey) {
                    state.preferences.googlePlacesApiKey.ifBlank { context.getString(R.string.google_places_api_key) }.trim()
                }
                val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
                val placeUriHandler = LocalUriHandler.current
                var richInfo by remember(place.latitude, place.longitude, place.title, placesApiKey) {
                    mutableStateOf<PlaceRichInfo?>(null)
                }
                var placeWeather by remember(place.latitude, place.longitude) {
                    mutableStateOf<PlaceWeather?>(null)
                }
                var isFetchingRich by remember(place.latitude, place.longitude, place.title, placesApiKey) {
                    mutableStateOf(true)
                }
                val loadedPhotos = remember(place.latitude, place.longitude, place.title, placesApiKey) {
                    androidx.compose.runtime.mutableStateMapOf<String, Bitmap>()
                }
                var showAllHours by remember(place.latitude, place.longitude, place.title) { mutableStateOf(false) }

                LaunchedEffect(place.latitude, place.longitude) {
                    placeWeather = PlaceWeatherFetcher.fetchCurrent(place.latitude, place.longitude)
                }

                LaunchedEffect(place.latitude, place.longitude, place.title, place.isLoading, placesApiKey) {
                    if (place.trainData) {
                        isFetchingRich = false
                        return@LaunchedEffect
                    }
                    if (!place.isLoading) {
                        isFetchingRich = true
                        try {
                            val info = PlaceMediaFetcher.fetchRichInfo(
                                title = place.title,
                                latitude = place.latitude,
                                longitude = place.longitude,
                                googlePlacesApiKey = placesApiKey,
                            )
                            richInfo = info
                            isFetchingRich = false
                            coroutineScope {
                                info.photoUrls.take(6).map { url ->
                                    async {
                                        val bmp = runCatching { PlaceMediaFetcher.loadBitmap(url) }.getOrNull()
                                        if (bmp != null) url to bmp else null
                                    }
                                }.awaitAll().forEach { pair ->
                                    if (pair != null) loadedPhotos[pair.first] = pair.second
                                }
                            }
                        } finally {
                            isFetchingRich = false
                        }
                    }
                }

                val openExternalGoogleMaps: () -> Unit = {
                    val uri = richInfo?.googleMapsUri
                    if (!uri.isNullOrBlank()) {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri))) }
                            .onFailure { GoogleMapsLauncher.openCoordinates(context, place.latitude, place.longitude, place.title) }
                    } else {
                        GoogleMapsLauncher.openCoordinates(context, place.latitude, place.longitude, place.title)
                    }
                }
                val effectivePhone = richInfo?.phone ?: place.phone
                val effectiveWebsite = richInfo?.website ?: place.website
                val photoUrls = richInfo?.photoUrls.orEmpty()
                val visibleBitmaps = photoUrls.mapNotNull { loadedPhotos[it] }

                ModalBottomSheet(
                    onDismissRequest = { selectedPlace = null },
                    sheetState = sheetState,
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(bottom = 32.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                            TextButton({
                                tripTarget = StopPin(place.title,place.latitude,place.longitude)
                                selectedPlace = null
                                tool = MapTool.TRIPS
                            }) { Text("Transit options") }
                            TextButton({
                                selectedPlace = null
                                onExplore(StopPin(place.title,place.latitude,place.longitude))
                            }) { Text("Directions") }
                        }
                        if (!replay.isActive) {
                            StreetDirections(StopPin(place.title,place.latitude,place.longitude),viewModel) {
                                selectedPlace = null
                                liveCamera = if (activeMapbox == null) LiveCamera.NORTH else LiveCamera.FOLLOW
                            }
                        }
                        // Title + badges + close
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                ) {
                                    place.categoryLabel?.let { cat ->
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                        ) {
                                            Text(
                                                text = cat,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                maxLines = 1,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            )
                                        }
                                    }
                                    placeWeather?.let { w ->
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.tertiaryContainer,
                                        ) {
                                            Text(
                                                text = buildString {
                                                    append("${w.symbol} ${w.temperatureC.roundToInt()}°C · ${w.conditionLabel}")
                                                    append(" · ${w.windSpeedKmh.roundToInt()} km/h")
                                                    w.precipitationProbPercent?.takeIf { it > 0 }?.let { append(" · $it% rain") }
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                                maxLines = 1,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            )
                                        }
                                    }
                                    richInfo?.sourceLabel?.let { src ->
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.secondaryContainer,
                                        ) {
                                            Text(
                                                text = src,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                maxLines = 1,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            )
                                        }
                                    }
                                    distText?.let { d ->
                                        Text(
                                            text = d,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                        )
                                    }
                                    if (place.isLoading || isFetchingRich) {
                                        LoadingIndicator(modifier = Modifier.size(16.dp))
                                    }
                                }

                                Text(
                                    text = place.title,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (place.trainData) {
                                    TextButton(onClick = { runCatching { placeUriHandler.openUri("https://loko.devh.in") } }) {
                                        Text("Train data by Loko")
                                    }
                                }

                                // Google Places live rating, review count, price & open status
                                val ratingVal = richInfo?.rating
                                val openNow = richInfo?.openNow
                                val priceLevel = richInfo?.priceLevel
                                if (ratingVal != null || openNow != null || priceLevel != null) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    ) {
                                        if (ratingVal != null) {
                                            Text(
                                                text = String.format(Locale.US, "%.1f", ratingVal),
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                            )
                                            Row(horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                                                val rounded = (kotlin.math.round(ratingVal * 2.0) / 2.0).coerceIn(0.0, 5.0)
                                                val fullStars = rounded.toInt()
                                                val hasHalfStar = (rounded - fullStars) >= 0.5
                                                repeat(5) { idx ->
                                                    val isFilled = idx < fullStars
                                                    val isHalf = idx == fullStars && hasHalfStar
                                                    Icon(
                                                        imageVector = when {
                                                            isFilled -> Icons.Filled.Star
                                                            isHalf -> Icons.AutoMirrored.Filled.StarHalf
                                                            else -> Icons.Filled.StarOutline
                                                        },
                                                        contentDescription = null,
                                                        tint = if (isFilled || isHalf) Color(0xFFFBBC04) else MaterialTheme.colorScheme.outlineVariant,
                                                        modifier = Modifier.size(15.dp),
                                                    )
                                                }
                                            }
                                            richInfo?.userRatingCount?.let { count ->
                                                Text(
                                                    text = "(${Formatters.count(count)})",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                        priceLevel?.let { p ->
                                            Text(
                                                text = "· $p",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        openNow?.let { isOpen ->
                                            Text(
                                                text = if (isOpen) "· Open now" else "· Closed",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (isOpen) Color(0xFF34A853) else MaterialTheme.colorScheme.error,
                                            )
                                        }
                                    }
                                }

                                Text(
                                    text = place.address,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(onClick = { selectedPlace = null }) {
                                Icon(Icons.Filled.Close, contentDescription = "Close")
                            }
                        }

                        // Google Maps-style Action Pills Row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = {
                                    viewModel.savePlace(
                                        name = place.title,
                                        latitude = place.latitude,
                                        longitude = place.longitude,
                                        category = place.suggestedCategory,
                                        description = buildString {
                                            place.categoryLabel?.let { append("$it · ") }
                                            append(place.address)
                                        },
                                    )
                                    Toast.makeText(context, "Added to Saved Places", Toast.LENGTH_SHORT).show()
                                    selectedPlace = null
                                },
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            ) {
                                Icon(Icons.Filled.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("Save", maxLines = 1, softWrap = false)
                            }
                            FilledTonalButton(
                                onClick = {
                                    compassTarget = Triple(place.title, place.latitude, place.longitude)
                                },
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            ) {
                                Icon(Icons.Filled.Explore, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("Compass", maxLines = 1, softWrap = false)
                            }
                            FilledTonalButton(
                                onClick = openExternalGoogleMaps,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("Google Maps", maxLines = 1, softWrap = false)
                            }
                            OutlinedButton(
                                onClick = {
                                    GoogleMapsLauncher.openInOtherMapApp(context, place.latitude, place.longitude, place.title)
                                },
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            ) {
                                Icon(Icons.Filled.Map, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("Open in…", maxLines = 1, softWrap = false)
                            }
                            OutlinedButton(
                                onClick = {
                                    GoogleMapsLauncher.copyToClipboard(
                                        context,
                                        "Coordinates",
                                        GoogleMapsLauncher.formatDecimal(place.latitude, place.longitude),
                                    )
                                },
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            ) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("Copy", maxLines = 1, softWrap = false)
                            }
                            OutlinedButton(
                                onClick = {
                                    GoogleMapsLauncher.copyToClipboard(
                                        context,
                                        "DMS Coordinates",
                                        GoogleMapsLauncher.formatDms(place.latitude, place.longitude),
                                    )
                                },
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            ) {
                                Icon(Icons.Filled.Place, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("DMS", maxLines = 1, softWrap = false)
                            }
                            effectivePhone?.let { phone ->
                                FilledTonalButton(
                                    onClick = {
                                        runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone"))) }
                                    },
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                ) {
                                    Icon(Icons.Filled.Call, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.size(6.dp))
                                    Text("Call", maxLines = 1, softWrap = false)
                                }
                            }
                            effectiveWebsite?.let { site ->
                                FilledTonalButton(
                                    onClick = {
                                        val trimmed = site.trim()
                                        val lower = trimmed.lowercase(Locale.US)
                                        val normalized = when {
                                            lower.startsWith("http://") || lower.startsWith("https://") -> trimmed
                                            trimmed.contains("://") -> return@FilledTonalButton
                                            else -> "https://$trimmed"
                                        }
                                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(normalized))) }
                                    },
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                ) {
                                    Icon(Icons.Filled.Language, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.size(6.dp))
                                    Text("Website", maxLines = 1, softWrap = false)
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    val shareText = buildString {
                                        append(place.title)
                                        if (place.address.isNotBlank()) append('\n').append(place.address)
                                        append("\nhttps://maps.google.com/?q=${place.latitude},${place.longitude}")
                                    }
                                    val send = Intent(Intent.ACTION_SEND).apply {
                                        putExtra(Intent.EXTRA_TEXT, shareText)
                                        type = "text/plain"
                                    }
                                    runCatching {
                                        context.startActivity(Intent.createChooser(send, "Share Place"))
                                    }.onFailure {
                                        Toast.makeText(context, "No app available to share place", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = "Share", modifier = Modifier.size(17.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("Share", maxLines = 1, softWrap = false)
                            }
                        }

                        // Horizontal Swipeable Photo Carousel (Google Places or Wikimedia Commons / Wikipedia)
                        if (visibleBitmaps.isNotEmpty()) {
                            androidx.compose.foundation.lazy.LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                items(visibleBitmaps.size) { index ->
                                    val bmp = visibleBitmaps[index]
                                    androidx.compose.foundation.Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "${place.title} photo ${index + 1}",
                                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                        modifier = Modifier
                                            .width(if (visibleBitmaps.size == 1) 340.dp else 248.dp)
                                            .height(176.dp)
                                            .clip(RoundedCornerShape(18.dp)),
                                    )
                                }
                            }
                        } else if (isFetchingRich) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(140.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    LoadingIndicator(modifier = Modifier.size(28.dp))
                                }
                            }
                        } else if (placesApiKey.isNotBlank()) {
                            Text(
                                text = "No photos available for this location.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 20.dp),
                            )
                        }

                        // Visible error banner if configured Google Places API key failed
                        richInfo?.errorBanner?.let { err ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp),
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(Icons.Filled.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                    Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                                }
                            }
                        }

                        // Rich Description / Editorial Summary
                        val summaryText = richInfo?.summary ?: place.details
                        summaryText?.takeIf { it.isNotBlank() }?.let { summary ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp),
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = summary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    richInfo?.wikipediaUrl?.let { wikiUrl ->
                                        Text(
                                            text = "Read more on Wikipedia →",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.clickable {
                                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(wikiUrl))) }
                                            },
                                        )
                                    }
                                }
                            }
                        }

                        // Opening hours (Google Places expandable schedule) & extra OSM tags
                        val weekdayHours = richInfo?.weekdayHours.orEmpty()
                        if (weekdayHours.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp)
                                    .clickable { showAllHours = !showAllHours },
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    val todayName = remember {
                                        java.util.Calendar.getInstance().getDisplayName(
                                            java.util.Calendar.DAY_OF_WEEK,
                                            java.util.Calendar.LONG,
                                            Locale.ENGLISH,
                                        ).orEmpty()
                                    }
                                    val todayLine = remember(weekdayHours, todayName) {
                                        weekdayHours.firstOrNull { todayName.isNotEmpty() && it.startsWith(todayName, ignoreCase = true) }
                                            ?: weekdayHours.first()
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(Icons.Filled.Schedule, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                        Text(
                                            text = if (showAllHours) "Opening hours" else todayLine,
                                            style = MaterialTheme.typography.labelLarge,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(
                                            text = if (showAllHours) "Hide" else "All days",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    if (showAllHours) {
                                        weekdayHours.forEach { dayLine ->
                                            Text(dayLine, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }

                        val hasOsmExtras = (place.openingHours != null && weekdayHours.isEmpty()) ||
                            place.cuisine != null || !place.operatorName.isNullOrBlank() || place.wheelchair == "yes"
                        if (hasOsmExtras) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (weekdayHours.isEmpty()) {
                                    place.openingHours?.let { hours ->
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                Icon(Icons.Filled.Schedule, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                                Text(hours, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                                            }
                                        }
                                    }
                                }
                                place.cuisine?.let { cuisine ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Icon(Icons.Filled.Restaurant, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                            Text(cuisine, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                                        }
                                    }
                                }
                                place.operatorName?.takeIf { it.isNotBlank() }?.let { operator ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Icon(Icons.Filled.Place, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                            Text(operator, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                                        }
                                    }
                                }
                                place.wheelchair?.takeIf { it == "yes" }?.let {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Icon(Icons.Filled.Accessible, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                            Text("Accessible", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }

                        // Coordinates (tap to copy)
                        val coordsStr = String.format(Locale.US, "%.5f, %.5f", place.latitude, place.longitude)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .padding(horizontal = 20.dp)
                                .clickable {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("Coordinates", coordsStr))
                                    Toast.makeText(context, R.string.copied_to_clipboard, Toast.LENGTH_SHORT).show()
                                },
                        ) {
                            Icon(Icons.Filled.Place, contentDescription = null, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.primary)
                            Text(coordsStr, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            Icon(Icons.Filled.ContentCopy, contentDescription = "Copy", modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }

                        // Reviews Section (real Google Places reviews when API key returns them)
                        val reviews = richInfo?.reviews.orEmpty()
                        if (reviews.isNotEmpty()) {
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 20.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Filled.RateReview, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                Text("Reviews", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                            Column(
                                modifier = Modifier.padding(horizontal = 20.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                reviews.forEach { review ->
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainer,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                            ) {
                                                Text(
                                                    text = review.authorName,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f),
                                                )
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                                    Icon(Icons.Filled.Star, contentDescription = null, tint = Color(0xFFFBBC04), modifier = Modifier.size(14.dp))
                                                    Text(
                                                        text = String.format(Locale.US, "%.1f", review.rating),
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.Bold,
                                                    )
                                                    review.relativeTime?.let { rt ->
                                                        Text(
                                                            text = "· $rt",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        )
                                                    }
                                                }
                                            }
                                            Text(
                                                text = review.text,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 5,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // --- Active Turn-by-Turn Navigation Footer Bar (Google Maps style) ---
            val navFooterPlan = state.directionsPlan
            if (state.isNavigating && navFooterPlan != null && selectedPlace == null) {
                GoogleMapsNavBottomBar(
                    plan = navFooterPlan,
                    progress = state.navigationProgress,
                    travelMode = state.travelMode,
                    onShowSteps = { showNavStepsSheet = true },
                    onRecenter = {
                        animateToCurrentLocation()
                        liveCamera = if (activeMapbox == null) LiveCamera.NORTH else LiveCamera.FOLLOW
                    },
                    onStopNavigation = viewModel::stopRouteNavigation,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = recordingInset),
                )
            }

            // --- Idle Recording FAB ---
            val isRecordingActive = state.recordingStatus != RecordingStatus.IDLE
            if (!isRecordingActive && selectedPlace == null && !state.isNavigating && !replay.isActive) {
                CompositionLocalProvider(LocalAppBackdrop provides activeMapBackdrop) {
                FloatingActionButton(
                    onClick = { checkAndStartRecording() },
                    containerColor = if (useGlassPills) Color.Transparent else MaterialTheme.colorScheme.primaryContainer,
                    contentColor = if (useGlassPills) sideContentColor else MaterialTheme.colorScheme.onPrimaryContainer,
                    elevation = if (useGlassPills) glassControlElevation else FloatingActionButtonDefaults.elevation(6.dp),
                    shape = CircleShape,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .navigationBarsPadding()
                        .padding(end = 16.dp, bottom = recordingInset)
                        .size(56.dp)
                        .mapFloatingGlass(CircleShape),
                ) {
                    Icon(
                        Icons.Filled.FiberManualRecord,
                        contentDescription = "Start Recording",
                        tint = if (useGlassPills && sampledBottomDark) Color(0xFFFFB4AB) else MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(26.dp),
                    )
                }
                }
            }

            if (replay.isActive) {
                JourneyReplayControls(
                    isPlaying = replay.isPlaying,
                    progress = replay.progress,
                    speed = replay.speed,
                    elapsedMillis = replay.elapsedMillis,
                    durationMillis = replay.durationMillis,
                    cameraMode = replay.cameraMode,
                    vehicle = replay.vehicle,
                    onPlayPause = replay::togglePlayback,
                    onSeek = replay::seek,
                    onSpeedChange = replay::setPlaybackSpeed,
                    onCameraModeChange = { replay.cameraMode = it },
                    onVehicleChange = { replay.vehicle = it },
                    onClose = replay::close,
                    recordedTiming = replay.timeline?.hasRecordedTiming == true,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = recordingInset),
                )
            }

            // --- Redesigned Professional Live Recording Dashboard (with Minimize-to-Bubble!) ---
            if (isRecordingActive) {
                val stats = state.recordingStats
                if (state.isRecordingMinimized) {
                    val distText = Formatters.distance(stats.distanceMeters)
                    val timeText = Formatters.duration(stats.durationMillis)
                    CompositionLocalProvider(LocalAppBackdrop provides activeMapBackdrop) {
                    Surface(
                        onClick = { viewModel.setRecordingMinimized(false) },
                        shape = CircleShape,
                        color = if (useGlassPills) Color.Transparent else if (state.recordingStatus == RecordingStatus.RECORDING) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer
                        },
                        shadowElevation = if (useGlassPills) 0.dp else 10.dp,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .navigationBarsPadding()
                            .padding(end = 16.dp, bottom = recordingInset)
                            .mapFloatingGlass(CircleShape),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (state.recordingStatus == RecordingStatus.RECORDING) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.secondary
                                },
                                modifier = Modifier.size(10.dp),
                            ) {}
                            Text(
                                text = "$distText · $timeText",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (useGlassPills) sideContentColor else if (state.recordingStatus == RecordingStatus.RECORDING) {
                                    MaterialTheme.colorScheme.onErrorContainer
                                } else {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                },
                                maxLines = 1,
                            )
                        }
                    }
                    }
                } else {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.98f),
                    shadowElevation = 12.dp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(start = 14.dp, end = 14.dp, bottom = recordingInset)
                        .fillMaxWidth()
                        .widthIn(max = 580.dp)
                        .onSizeChanged { dashboardHeight = with(density) { it.height.toDp() } },
                ) {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        // Header Row: Recording Status + Point Count + GPS Accuracy + Minimize Button
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (state.recordingStatus == RecordingStatus.RECORDING) {
                                    MaterialTheme.colorScheme.errorContainer
                                } else {
                                    MaterialTheme.colorScheme.secondaryContainer
                                },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (state.recordingStatus == RecordingStatus.RECORDING) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.secondary
                                        },
                                        modifier = Modifier.size(8.dp),
                                    ) {}
                                    Text(
                                        text = if (state.recordingStatus == RecordingStatus.RECORDING) "RECORDING" else "PAUSED",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (state.recordingStatus == RecordingStatus.RECORDING) {
                                            MaterialTheme.colorScheme.onErrorContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSecondaryContainer
                                        },
                                        maxLines = 1,
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "${stats.pointCount} pts",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            Icons.Filled.GpsFixed,
                                            contentDescription = null,
                                            modifier = Modifier.size(13.dp),
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                        Text(
                                            text = stats.accuracyMeters?.let { "±${it.roundToInt()}m" } ?: "GPS",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { showSpeedometer = true },
                                    modifier = Modifier.size(30.dp),
                                ) {
                                    Icon(
                                        Icons.Filled.Speed,
                                        contentDescription = "Open speedometer HUD",
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.setRecordingMinimized(true) },
                                    modifier = Modifier.size(30.dp),
                                ) {
                                    Icon(
                                        Icons.Filled.KeyboardArrowDown,
                                        contentDescription = "Minimize recording window",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }

                        // Primary Metrics Row (3 columns, spacious)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            RecordingMetricCell(
                                label = "Duration",
                                value = Formatters.duration(stats.durationMillis),
                                highlight = false,
                                modifier = Modifier.weight(1f),
                            )
                            RecordingMetricCell(
                                label = "Distance",
                                value = Formatters.distance(stats.distanceMeters),
                                highlight = true,
                                modifier = Modifier.weight(1f),
                            )
                            RecordingMetricCell(
                                label = "Elevation",
                                value = stats.currentElevationMeters?.let { Formatters.elevation(it) } ?: "—",
                                highlight = false,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        // Secondary Metrics Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            RecordingMetricCell(
                                label = "Speed",
                                value = "${String.format(Locale.US, "%.1f", stats.currentSpeedKmh)} km/h",
                                highlight = false,
                                modifier = Modifier.weight(1f),
                            )
                            RecordingMetricCell(
                                label = "Avg Speed",
                                value = "${String.format(Locale.US, "%.1f", stats.avgSpeedKmh)} km/h",
                                highlight = false,
                                modifier = Modifier.weight(1f),
                            )
                            RecordingMetricCell(
                                label = "Waypoints",
                                value = "${stats.waypointCount}",
                                highlight = false,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        // Two Clean Rows of Full-Label Buttons (No text truncation or wrapping!)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = { showParkBikeDialog = true },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Filled.DirectionsBike, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("Park Bike", maxLines = 1, softWrap = false)
                            }

                            OutlinedButton(
                                onClick = { showAddWaypointDialog = true },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Filled.AddLocationAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("Waypoint", maxLines = 1, softWrap = false)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    if (state.recordingStatus == RecordingStatus.RECORDING) {
                                        viewModel.pauseRecording()
                                    } else {
                                        viewModel.resumeRecording()
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(
                                    if (state.recordingStatus == RecordingStatus.RECORDING) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.size(6.dp))
                                Text(
                                    if (state.recordingStatus == RecordingStatus.RECORDING) "Pause" else "Resume",
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }

                            Button(
                                onClick = { showSaveSheet = true },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("Finish & Save", maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .statusBarsPadding()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        Modifier.padding(horizontal = 24.dp, vertical = 40.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.size(88.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Outlined.Map, contentDescription = null, modifier = Modifier.size(40.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                            }
                        }
                        Text(
                            stringResource(R.string.provider_not_configured_title, providerName(state.selected)),
                            style = MaterialTheme.typography.titleLarge,
                            textAlign = TextAlign.Center,
                        )
                        Button(onClick = { viewModel.selectProvider(MapProviderId.GOOGLE_MAPS) }) {
                            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(8.dp))
                            Text("Switch to Google Maps")
                        }
                    }
                }
            }
        }
    }

    // --- Live GPS Speedometer & OLED HUD Mode ---
    if (showSpeedometer) {
        SpeedometerHudDialog(
            stats = state.recordingStats,
            isRecording = state.recordingStatus == RecordingStatus.RECORDING,
            onDismiss = { showSpeedometer = false },
        )
    }

    // --- Offline Point-to-Point Compass Guide ---
    compassTarget?.let { (targetName, targetLat, targetLon) ->
        CompassGuideDialog(
            targetName = targetName,
            targetLat = targetLat,
            targetLon = targetLon,
            currentLocation = state.currentLocation,
            accuracyMeters = state.recordingStats.accuracyMeters,
            onDismiss = { compassTarget = null },
        )
    }

    tool?.let { page ->
        MapTools(page,state,tripTarget,MapboxRequests.validToken(mapboxToken),close = { tool = null },
            focus = { pin ->
                tool = null
                activeMapbox?.move(pin.lat,pin.lon)
                activeMapView?.controller?.animateTo(OsmGeoPoint(pin.lat,pin.lon))
                selectedPlace = SelectedMapPlace(pin.lat,pin.lon,pin.name,"")
            },
            openArea = { area ->
                tool = null
                viewModel.selectBasemap(area.style)
                activeMapbox?.move(area.lat,area.lon,area.zoom.toDouble() - 1.0)
            },
            explore = { tool = null; onExplore(it) }, trains = { tool = null; onTrains() })
    }
    // --- Expressive Search Places Bottom Sheet (with Quick Categories & Coordinate Jump) ---
    if (showSearchDialog) {
        var queryInput by remember { mutableStateOf("") }
        var searchResults by remember { mutableStateOf<List<PlaceSearchResult>>(emptyList()) }
        var isSearching by remember { mutableStateOf(false) }

        fun runSearch(raw: String) {
            queryInput = raw
            placeSearchJob?.cancel()
            val trimmed = raw.trim()
            if (trimmed.length >= 2) {
                val parsed = CoordinateParser.parse(trimmed)
                if (parsed != null) {
                    searchResults = listOf(
                        PlaceSearchResult(
                            title = parsed.suggestedName ?: "Coordinates",
                            subtitle = GoogleMapsLauncher.formatDecimal(parsed.latitude, parsed.longitude),
                            categoryLabel = "Exact Pin",
                            latitude = parsed.latitude,
                            longitude = parsed.longitude,
                        ),
                    )
                    isSearching = false
                    return
                }
                isSearching = true
                val center = activeMapView?.mapCenter
                val latitude = activeMapbox?.center?.latitude() ?: center?.latitude
                val longitude = activeMapbox?.center?.longitude() ?: center?.longitude
                placeSearchJob = scope.launch {
                    kotlinx.coroutines.delay(280)
                    val results = PlaceSearchManager.search(trimmed, latitude, longitude)
                    if (queryInput.trim() == trimmed) {
                        searchResults = results
                        isSearching = false
                    }
                }
            } else {
                searchResults = emptyList()
                isSearching = false
            }
        }

        ModalBottomSheet(
            onDismissRequest = { showSearchDialog = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Where to?", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton({ showSearchDialog = false; tool = MapTool.TRIPS }) { Text("Plan a trip") }
                    TextButton({ showSearchDialog = false; tool = MapTool.ROADS }) { Text("Stops & roads") }
                    TextButton({ showSearchDialog = false; onTrains() }) { Text("Trains") }
                    TextButton({ showSearchDialog = false; onExplore(null) }) { Text("Explore layers") }
                }
                if (queryInput.isEmpty() && (recent.isNotEmpty() || state.savedPlaces.isNotEmpty())) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        (recent + state.savedPlaces.take(16).map { StopPin(it.name,it.latitude,it.longitude) }).distinct().forEach { pin ->
                            TextButton({
                                showSearchDialog = false
                                selectedPlace = SelectedMapPlace(pin.lat,pin.lon,pin.name,"")
                                activeMapbox?.move(pin.lat,pin.lon)
                                activeMapView?.controller?.animateTo(OsmGeoPoint(pin.lat,pin.lon))
                            }) { Text((if (pin in recent) "Recent · " else "Saved · ") + pin.name) }
                        }
                    }
                }
                OutlinedTextField(
                    value = queryInput,
                    onValueChange = ::runSearch,
                    placeholder = { Text("Search places, addresses, or paste lat, lon…") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (isSearching) {
                            LoadingIndicator(modifier = Modifier.size(22.dp))
                        } else if (queryInput.isNotEmpty()) {
                            IconButton(onClick = { placeSearchJob?.cancel(); queryInput = ""; searchResults = emptyList(); isSearching = false }) {
                                Icon(Icons.Filled.Clear, contentDescription = "Clear")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                val quickCategories = listOf(
                    "Restaurant" to Icons.Filled.Restaurant,
                    "Fuel" to Icons.Filled.LocalGasStation,
                    "Parking" to Icons.Filled.LocalParking,
                    "Hospital" to Icons.Filled.LocalHospital,
                    "Station" to Icons.Filled.Train,
                    "ATM" to Icons.Filled.AccountBalance,
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    quickCategories.forEach { (label, icon) ->
                        Surface(
                            onClick = { runSearch(label) },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                            }
                        }
                    }
                }

                if (searchResults.isNotEmpty()) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        items(searchResults) { result ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth().clickable {
                                    showSearchDialog = false
                                    val pin = StopPin(result.title,result.latitude,result.longitude)
                                    recent.remove(pin)
                                    recent.add(0,pin)
                                    if (recent.size > 8) recent.removeAt(8)
                                    selectedPlace = SelectedMapPlace(
                                        latitude = result.latitude,
                                        longitude = result.longitude,
                                        title = result.title,
                                        address = result.subtitle,
                                        categoryLabel = result.categoryLabel,
                                        isLoading = true,
                                    )
                                    activeMapView?.controller?.animateTo(OsmGeoPoint(result.latitude, result.longitude))
                                    activeMapView?.controller?.setZoom(17.2)
                                    activeMapbox?.move(result.latitude, result.longitude, 17.2)
                                    scope.launch {
                                        val details = PlaceSearchManager.reverseGeocode(result.latitude, result.longitude)
                                        selectedPlace = SelectedMapPlace(
                                            latitude = result.latitude,
                                            longitude = result.longitude,
                                            title = if (result.categoryLabel == "Exact Pin") details.name.ifBlank { result.title } else result.title,
                                            address = details.address.ifBlank { result.subtitle },
                                            categoryLabel = result.categoryLabel ?: details.categoryLabel,
                                            suggestedCategory = details.suggestedCategory,
                                            phone = details.phone,
                                            website = details.website,
                                            openingHours = details.openingHours,
                                            cuisine = details.cuisine,
                                            operatorName = details.operatorName,
                                            wheelchair = details.wheelchair,
                                            isLoading = false,
                                        )
                                    }
                                },
                            ) {
                                ListItem(
                                    colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = Color.Transparent),
                                    overlineContent = result.categoryLabel?.let { { Text(it, color = MaterialTheme.colorScheme.primary) } },
                                    headlineContent = { Text(result.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    supportingContent = { Text(result.subtitle, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                                )
                            }
                        }
                    }
                } else if (!isSearching && queryInput.trim().length >= 2) {
                    Text(
                        "No matches found. Try another keyword or paste exact coordinates.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                }
            }
        }
    }

    // --- Material 3 Expressive Segmented Provider and Style BottomSheet ---
    if (showProviders) {
        ModalBottomSheet(
            onDismissRequest = { showProviders = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    TextButton({ showProviders = false; tool = MapTool.DOWNLOADS }) { Text("Offline maps") }
                    TextButton({ showProviders = false; onExplore(null) }) { Text("Explore layers") }
                    TextButton({ showProviders = false; tool = MapTool.ROADS }) { Text("Road information") }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Checkbox(state.preferences.showLiveTrains,viewModel::setShowTrains)
                    Text("Live train layer · Indian Railways via Loko")
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(42.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Filled.Layers,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.map_provider),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Choose map source & layer style",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // Segmented Provider Group
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    state.providers.forEachIndexed { idx, option ->
                        val selected = option.id == state.selected
                        val shape = GroupedItemShapes.forIndex(idx, state.providers.size)
                        val icon = when (option.id) {
                            MapProviderId.GOOGLE_MAPS -> Icons.Filled.Map
                            MapProviderId.OPEN_STREET_MAP -> Icons.Filled.Public
                            MapProviderId.ARCGIS -> Icons.Filled.SatelliteAlt
                            MapProviderId.MAPBOX -> Icons.Filled.Layers
                        }
                        Surface(
                            onClick = {
                                viewModel.selectProvider(option.id)
                                if (option.id == MapProviderId.OPEN_STREET_MAP && state.availableBasemaps.size <= 1) {
                                    showProviders = false
                                }
                            },
                            shape = shape,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHighest
                                    },
                                    modifier = Modifier.size(38.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = null,
                                            tint = if (selected) {
                                                MaterialTheme.colorScheme.onPrimary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = providerName(option.id),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                    )
                                    Text(
                                        text = providerRequirement(option.id),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                }
                                if (selected) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(26.dp),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                Icons.Filled.Check,
                                                contentDescription = "Selected",
                                                tint = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Segmented Basemap Style Group
                if (state.availableBasemaps.size > 1) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.basemap_select),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            state.availableBasemaps.forEachIndexed { idx, style ->
                                val selected = style.id == state.basemap?.id
                                val shape = GroupedItemShapes.forIndex(idx, state.availableBasemaps.size)
                                val styleIcon = when {
                                    style.id.contains("dark", true) -> Icons.Filled.DarkMode
                                    style.id.contains("satellite", true) || style.id.contains("hybrid", true) -> Icons.Filled.SatelliteAlt
                                    style.id.contains("topo", true) || style.id.contains("terrain", true) -> Icons.Filled.Terrain
                                    style.id.contains("cyclo", true) -> Icons.Filled.DirectionsBike
                                    else -> Icons.Filled.Map
                                }
                                Surface(
                                    onClick = {
                                        viewModel.selectBasemap(style.id)
                                        showProviders = false
                                    },
                                    shape = shape,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.secondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Icon(
                                            imageVector = styleIcon,
                                            contentDescription = null,
                                            tint = if (selected) {
                                                MaterialTheme.colorScheme.onSecondaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.size(20.dp),
                                        )
                                        Text(
                                            text = style.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.onSecondaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                            modifier = Modifier.weight(1f),
                                        )
                                        if (selected) {
                                            Icon(
                                                Icons.Filled.Check,
                                                contentDescription = "Selected",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // --- Redesigned Expressive Save Recorded Track BottomSheet (No Text Clipping!) ---
    if (showSaveSheet) {
        val stats = state.recordingStats
        ModalBottomSheet(
            onDismissRequest = { showSaveSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(40.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Save, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                    }
                    Column {
                        Text(stringResource(R.string.save_track_title), style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Recorded tracks appear on Home & Routes",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // Summary Strip inside Save Window
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceAround,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(Formatters.distance(stats.distanceMeters), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                            Text("Distance", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(Formatters.duration(stats.durationMillis), style = MaterialTheme.typography.titleMedium)
                            Text("Duration", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${stats.pointCount}", style = MaterialTheme.typography.titleMedium)
                            Text("Points", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                OutlinedTextField(
                    value = trackNameInput,
                    onValueChange = { trackNameInput = it },
                    label = { Text(stringResource(R.string.track_name_label)) },
                    placeholder = { Text("e.g. Morning Ride") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = trackDescInput,
                    onValueChange = { trackDescInput = it },
                    label = { Text(stringResource(R.string.track_description_label)) },
                    placeholder = { Text("Optional notes") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )

                Button(
                    onClick = {
                        scope.launch {
                            val saved = viewModel.stopAndSave(trackNameInput, trackDescInput)
                            showSaveSheet = false
                            trackNameInput = ""
                            trackDescInput = ""
                            if (saved != null) {
                                Toast.makeText(context, "Saved \"${saved.name}\" to Home & Routes!", Toast.LENGTH_LONG).show()
                            } else {
                                Toast.makeText(context, "No GPS coordinates recorded yet", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    contentPadding = PaddingValues(vertical = 14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Save Recording", maxLines = 1)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            viewModel.stopAndDiscard()
                            showSaveSheet = false
                            trackNameInput = ""
                            trackDescInput = ""
                            Toast.makeText(context, "Recording discarded", Toast.LENGTH_SHORT).show()
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Discard", color = MaterialTheme.colorScheme.error, maxLines = 1)
                    }

                    FilledTonalButton(
                        onClick = { showSaveSheet = false },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Keep Recording", maxLines = 1)
                    }
                }
            }
        }
    }

    // --- Add Waypoint Dialog ---
    if (showAddWaypointDialog) {
        AlertDialog(
            onDismissRequest = { showAddWaypointDialog = false },
            icon = { Icon(Icons.Filled.AddLocationAlt, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text("Add Track Waypoint") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = waypointNameInput,
                        onValueChange = { waypointNameInput = it },
                        label = { Text("Waypoint Name") },
                        placeholder = { Text("e.g. Water Stop, Viewpoint") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = waypointDescInput,
                        onValueChange = { waypointDescInput = it },
                        label = { Text("Notes (Optional)") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val added = viewModel.addWaypoint(waypointNameInput, waypointDescInput)
                        showAddWaypointDialog = false
                        waypointNameInput = ""
                        waypointDescInput = ""
                        Toast.makeText(
                            context,
                            if (added) "Waypoint added to recording" else "Waiting for GPS location…",
                            Toast.LENGTH_SHORT,
                        ).show()
                    },
                ) {
                    Text("Add Waypoint")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddWaypointDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    // --- Park Bike Dialog ---
    if (showParkBikeDialog) {
        AlertDialog(
            onDismissRequest = { showParkBikeDialog = false },
            icon = { Icon(Icons.Filled.DirectionsBike, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text(stringResource(R.string.park_bike_reminder_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(R.string.park_bike_reminder_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = bikeNoteInput,
                        onValueChange = { bikeNoteInput = it },
                        label = { Text("Note / Location Details") },
                        placeholder = { Text("e.g. Parked near Pillar B2") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val note = bikeNoteInput
                        showParkBikeDialog = false
                        scope.launch {
                            val saved = viewModel.setParkedBike(note)
                            Toast.makeText(context, if (saved) "Parking saved in Places" else
                                "Couldn’t save parking. Wait for a precise fix and retry.", Toast.LENGTH_LONG).show()
                        }
                    },
                ) {
                    Text("Save parking")
                }
            },
            dismissButton = {
                TextButton(onClick = { showParkBikeDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    val sheetPlan = state.directionsPlan
    if (showNavStepsSheet && sheetPlan != null) {
        GoogleMapsDirectionsStepsSheet(
            plan = sheetPlan,
            locked = state.streetDestination != null,
            progress = state.navigationProgress,
            travelMode = state.travelMode,
            onSelectTravelMode = viewModel::selectTravelMode,
            onFlipRoute = {
                viewModel.flipActiveRoute()
                Toast.makeText(context, "Route flipped (A ↔ B)", Toast.LENGTH_SHORT).show()
            },
            onStepSelected = { step ->
                activeMapView?.controller?.animateTo(OsmGeoPoint(step.point.latitude, step.point.longitude))
                activeMapView?.controller?.setZoom(17.0)
                activeMapbox?.move(step.point.latitude, step.point.longitude, 17.0)
                showNavStepsSheet = false
            },
            onDismiss = { showNavStepsSheet = false },
        )
    }

    var confirmApproach by remember { mutableStateOf(false) }
    if (confirmApproach) {
        androidx.compose.material3.AlertDialog(onDismissRequest = { confirmApproach = false },
            title = { Text("Connect to the start?") },
            text = { Text("Send your current location and route start to routing.openstreetmap.de for a walking, cycling or car connection. Changes of mode update this connection. The saved path stays unchanged.") },
            confirmButton = { TextButton({
                confirmApproach = false
                viewModel.refreshApproachFromLiveLocation()
            }) { Text("Get directions") } },
            dismissButton = { TextButton({ confirmApproach = false }) { Text("Stay offline") } })
    }
    val directionsRoute = state.route
    if (showDirectionsPage && directionsRoute != null) {
        GoogleMapsDirectionsPage(
            route = directionsRoute,
            plan = state.directionsPlan,
            hasLiveLocation = state.currentLocation != null || locationOverlayRef?.myLocation != null,
            isLoadingApproach = state.isLoadingApproach,
            travelMode = state.travelMode,
            colorMode = state.preferences.routeColorMode,
            onSelectTravelMode = viewModel::selectTravelMode,
            onFlipRoute = {
                viewModel.flipActiveRoute()
                Toast.makeText(context, "Route flipped (A ↔ B)", Toast.LENGTH_SHORT).show()
            },
            onRefreshLocation = { confirmApproach = true },
            onStartNavigation = {
                showDirectionsPage = false
                viewModel.startRouteNavigation()
            },
            onStepSelected = { step ->
                showDirectionsPage = false
                activeMapView?.controller?.animateTo(OsmGeoPoint(step.point.latitude, step.point.longitude))
                activeMapView?.controller?.setZoom(17.0)
                activeMapbox?.move(step.point.latitude, step.point.longitude, 17.0)
            },
            onClose = { showDirectionsPage = false },
        )
    }
}

@Composable
private fun RecordingMetricCell(
    label: String,
    value: String,
    highlight: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun LiveMapView(
    modifier: Modifier = Modifier,
    provider: MapProviderId,
    basemapId: String?,
    initialCamera: MapCameraState,
    autoFitRouteId: String?,
    geometry: RouteGeometry?,
    approachPoints: List<GeoPoint> = emptyList(),
    pinnedRoutes: List<RouteGeometry> = emptyList(),
    recordedPoints: List<GeoPoint>,
    recordedSegmentStarts: List<Int>,
    parkedBike: ParkedBikeReminder?,
    nearbyPois: List<MapPoi>,
    savedPlaces: List<SavedPlace>,
    selectedPlace: SelectedMapPlace?,
    preferences: AppPreferences,
    onMapCreated: (MapView) -> Unit,
    onLocationOverlayCreated: (MyLocationNewOverlay) -> Unit,
    onCameraChanged: (lat: Double, lon: Double, zoom: Double, bearing: Double, pitch: Double) -> Unit,
    onAutoFitConsumed: (String) -> Unit,
    onSurfaceBrightnessSampled: (topDark: Boolean, bottomDark: Boolean) -> Unit,
    onViewportChanged: (BoundingBox, Double) -> Unit,
    onPoiClicked: (MapPoi) -> Unit,
    onSavedPlaceClicked: (SavedPlace) -> Unit,
    onMapClicked: (latitude: Double, longitude: Double) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentMapClick by rememberUpdatedState(onMapClicked)
    val currentViewportChanged by rememberUpdatedState(onViewportChanged)
    val currentCameraChanged by rememberUpdatedState(onCameraChanged)
    val currentAutoFitConsumed by rememberUpdatedState(onAutoFitConsumed)
    val currentBrightnessSampled by rememberUpdatedState(onSurfaceBrightnessSampled)

    LaunchedEffect(Unit) {
        org.osmdroid.config.Configuration.getInstance().apply {
            tileDownloadThreads = 4
            tileDownloadMaxQueueSize = 48
            cacheMapTileCount = 64
        }
    }

    val arrowBitmap = remember(context) { createNavigationArrowBitmap(context) }
    val markerBitmaps = remember(context) {
        object : android.util.LruCache<String, Bitmap>(4 * 1024 * 1024) {
            override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
        }
    }
    val dotBitmap = remember(context) { createPersonDotBitmap(context) }
    val startMarkerDrawable = remember(context, preferences.startMarkerStyle) {
        BitmapDrawable(context.resources, MapMarkerArt.createStartMarker(context, preferences.startMarkerStyle))
    }
    val endMarkerDrawable = remember(context, preferences.endMarkerStyle) {
        BitmapDrawable(context.resources, MapMarkerArt.createEndMarker(context, preferences.endMarkerStyle))
    }
    val parkingMarkerDrawable = remember(context, preferences.parkingMarkerStyle) {
        BitmapDrawable(context.resources, MapMarkerArt.createParkingMarker(context, preferences.parkingMarkerStyle))
    }
    val selectedPinDrawable = remember(context) { BitmapDrawable(context.resources, MapMarkerArt.createSelectedPin(context)) }
    val waypointMarkerDrawable = remember(context, preferences.waypointMarkerStyle) {
        BitmapDrawable(context.resources, MapMarkerArt.createWaypointMarker(context, preferences.waypointMarkerStyle))
    }
    val recHeadDrawable = remember(context) { BitmapDrawable(context.resources, MapMarkerArt.createRecordingHead(context)) }

    val dynamicOverlayFolder = remember { FolderOverlay() }
    val arrowFolder = remember { FolderOverlay() }
    val routeOverlayFolder = remember { FolderOverlay() }
    val poiOverlayFolder = remember { FolderOverlay() }
    val labelTilesOverlays = remember { mutableListOf<TilesOverlay>() }
    var locOverlayRef by remember { mutableStateOf<MyLocationNewOverlay?>(null) }
    var compassOverlayRef by remember { mutableStateOf<CompassOverlay?>(null) }
    var scaleBarOverlayRef by remember { mutableStateOf<ScaleBarOverlay?>(null) }

    val currentProvider by rememberUpdatedState(provider)
    val currentBasemapId by rememberUpdatedState(basemapId)

    val lastBrightnessSampleMs = remember { longArrayOf(0L) }
    val sampleSurfaceBrightness: (MapView) -> Unit = remember(context) {
        sample@{ mv ->
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - lastBrightnessSampleMs[0] < 800L) {
                return@sample
            }
            lastBrightnessSampleMs[0] = now
            val fallbackDark = MapTileSources.isDarkBasemap(currentProvider, currentBasemapId)
            val activity = context as? Activity
            if (activity != null &&
                !activity.isFinishing &&
                !activity.isDestroyed &&
                mv.isAttachedToWindow &&
                mv.width > 40 &&
                mv.height > 200 &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
            ) {
                runCatching {
                    val decor = activity.window?.decorView
                    if (decor == null || decor.width <= 0 || decor.height <= 0) {
                        currentBrightnessSampled(fallbackDark, fallbackDark)
                        return@runCatching
                    }
                    val loc = IntArray(2)
                    mv.getLocationInWindow(loc)
                    val maxW = decor.width
                    val maxH = decor.height
                    val left = (loc[0] + mv.width / 6).coerceIn(0, maxW - 1)
                    val right = (loc[0] + mv.width * 5 / 6).coerceIn(left + 1, maxW)
                    val topY1 = (loc[1] + 24).coerceIn(0, maxH - 1)
                    val topY2 = (loc[1] + (mv.height * 0.14f).toInt().coerceAtLeast(60)).coerceIn(topY1 + 1, maxH)
                    val botY1 = (loc[1] + (mv.height * 0.84f).toInt()).coerceIn(0, maxH - 1)
                    val botY2 = (loc[1] + (mv.height * 0.96f).toInt()).coerceIn(botY1 + 1, maxH)
                    val sampleTop = Rect(left, topY1, right, topY2)
                    val sampleBot = Rect(left, botY1, right, botY2)
                    val win = activity.window
                    if (win == null || sampleTop.width() <= 0 || sampleTop.height() <= 0 || sampleBot.width() <= 0 || sampleBot.height() <= 0) {
                        currentBrightnessSampled(fallbackDark, fallbackDark)
                        return@runCatching
                    }
                    val handler = Handler(Looper.getMainLooper())
                    var topRes = fallbackDark
                    var botRes = fallbackDark
                    val topBmp = Bitmap.createBitmap(16, 4, Bitmap.Config.ARGB_8888)
                    val botBmp = Bitmap.createBitmap(16, 4, Bitmap.Config.ARGB_8888)
                    val safeRecycle: (Bitmap) -> Unit = { b -> if (!b.isRecycled) runCatching { b.recycle() } }
                    runCatching {
                        PixelCopy.request(win, sampleTop, topBmp, { code1 ->
                            runCatching {
                                if (code1 == PixelCopy.SUCCESS && !topBmp.isRecycled) {
                                    topRes = averageLuminance(topBmp) < 0.50
                                }
                                safeRecycle(topBmp)
                                if (!activity.isFinishing && !activity.isDestroyed && mv.isAttachedToWindow) {
                                    PixelCopy.request(win, sampleBot, botBmp, { code2 ->
                                        runCatching {
                                            if (code2 == PixelCopy.SUCCESS && !botBmp.isRecycled) {
                                                botRes = averageLuminance(botBmp) < 0.50
                                            }
                                            safeRecycle(botBmp)
                                            currentBrightnessSampled(topRes, botRes)
                                        }.onFailure {
                                            safeRecycle(botBmp)
                                            currentBrightnessSampled(fallbackDark, fallbackDark)
                                        }
                                    }, handler)
                                } else {
                                    safeRecycle(botBmp)
                                }
                            }.onFailure {
                                safeRecycle(topBmp)
                                safeRecycle(botBmp)
                                currentBrightnessSampled(fallbackDark, fallbackDark)
                            }
                        }, handler)
                    }.onFailure {
                        safeRecycle(topBmp)
                        safeRecycle(botBmp)
                        currentBrightnessSampled(fallbackDark, fallbackDark)
                    }
                }.onFailure {
                    currentBrightnessSampled(fallbackDark, fallbackDark)
                }
            } else {
                currentBrightnessSampled(fallbackDark, fallbackDark)
            }
        }
    }

    var isDisposed by remember { mutableStateOf(false) }

    val mapView = remember {
        MapView(context).apply {
            setMultiTouchControls(true)
            // Completely REMOVE osmdroid's ugly built-in +/- zoom buttons!
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            isTilesScaledToDpi = true
            minZoomLevel = 3.0
            maxZoomLevel = 21.0
            controller.setZoom(initialCamera.zoom.coerceIn(3.0, 21.0))
            controller.setCenter(OsmGeoPoint(initialCamera.latitude, initialCamera.longitude))
            if (initialCamera.bearing != 0.0) {
                mapOrientation = initialCamera.bearing.toFloat()
            }

            val rotationOverlay = RotationGestureOverlay(this).apply { isEnabled = true }
            overlays.add(rotationOverlay)

            val eventsOverlay = MapEventsOverlay(object : MapEventsReceiver {
                override fun singleTapConfirmedHelper(p: OsmGeoPoint): Boolean {
                    if (!isDisposed) currentMapClick(p.latitude, p.longitude)
                    return true
                }
                override fun longPressHelper(p: OsmGeoPoint): Boolean {
                    if (!isDisposed) currentMapClick(p.latitude, p.longitude)
                    return true
                }
            })
            overlays.add(eventsOverlay)

            val locOverlay = MyLocationNewOverlay(GpsMyLocationProvider(context), this).apply {
                setDirectionIcon(arrowBitmap)
                setPersonIcon(dotBitmap)
                setDirectionAnchor(0.5f, 0.5f)
                setPersonAnchor(0.5f, 0.5f)
                enableMyLocation()
            }
            overlays.add(locOverlay)
            locOverlayRef = locOverlay
            onLocationOverlayCreated(locOverlay)

            overlays.add(poiOverlayFolder)
            overlays.add(routeOverlayFolder)
            overlays.add(dynamicOverlayFolder)
            overlays.add(arrowFolder)

            onMapCreated(this)
        }
    }

    val orientationListener = remember(context) {
        DeviceOrientationListener(context) { heading ->
            if (!isDisposed) {
                locOverlayRef?.let { overlay ->
                    runCatching {
                        val last = overlay.lastFix
                        if (last != null) {
                            val updated = android.location.Location(last).apply { bearing = heading }
                            overlay.onLocationChanged(updated, null)
                        }
                    }
                }
            }
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        isDisposed = false
        val mapListener = DelayedMapListener(
            object : MapListener {
                override fun onScroll(event: ScrollEvent?): Boolean {
                    if (isDisposed || !mapView.isAttachedToWindow) return false
                    runCatching {
                        val c = mapView.mapCenter
                        currentCameraChanged(c.latitude, c.longitude, mapView.zoomLevelDouble, mapView.mapOrientation.toDouble(), 0.0)
                        currentViewportChanged(mapView.boundingBox, mapView.zoomLevelDouble)
                        sampleSurfaceBrightness(mapView)
                    }.onFailure { AppLogger.w("Map", "onScroll callback error", it) }
                    return false
                }
                override fun onZoom(event: ZoomEvent?): Boolean {
                    if (isDisposed || !mapView.isAttachedToWindow) return false
                    runCatching {
                        val c = mapView.mapCenter
                        currentCameraChanged(c.latitude, c.longitude, mapView.zoomLevelDouble, mapView.mapOrientation.toDouble(), 0.0)
                        currentViewportChanged(mapView.boundingBox, mapView.zoomLevelDouble)
                        sampleSurfaceBrightness(mapView)
                    }.onFailure { AppLogger.w("Map", "onZoom callback error", it) }
                    return false
                }
            },
            250L,
        )
        mapView.addMapListener(mapListener)

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> if (!isDisposed) {
                    runCatching {
                        mapView.onResume()
                        locOverlayRef?.enableMyLocation()
                        compassOverlayRef?.enableCompass()
                        orientationListener.start()
                    }
                }
                Lifecycle.Event.ON_PAUSE -> if (!isDisposed) {
                    runCatching {
                        val c = mapView.mapCenter
                        currentCameraChanged(c.latitude, c.longitude, mapView.zoomLevelDouble, mapView.mapOrientation.toDouble(), 0.0)
                    }
                    runCatching { orientationListener.stop() }
                    runCatching { compassOverlayRef?.disableCompass() }
                    runCatching { locOverlayRef?.disableMyLocation() }
                    runCatching { mapView.onPause() }
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            isDisposed = true
            runCatching { mapView.removeMapListener(mapListener) }
            runCatching {
                val c = mapView.mapCenter
                currentCameraChanged(c.latitude, c.longitude, mapView.zoomLevelDouble, mapView.mapOrientation.toDouble(), 0.0)
            }
            runCatching { orientationListener.stop() }
            runCatching { compassOverlayRef?.disableCompass() }
            runCatching { locOverlayRef?.disableMyLocation() }
            runCatching {
                labelTilesOverlays.forEach {
                    mapView.overlays.remove(it)
                    it.onDetach(mapView)
                }
                labelTilesOverlays.clear()
            }
            runCatching { lifecycleOwner.lifecycle.removeObserver(observer) }
            runCatching { mapView.onPause() }
            runCatching { mapView.onDetach() }
        }
    }

    // Tile Source, Dark Filter, Overlays & Live Places sync
    val isAerial = provider == MapProviderId.OPEN_STREET_MAP &&
        basemapId in listOf("osm_satellite", "osm_satellite_hybrid")
    val aerialBand = if (isAerial) {
        IndependentSatelliteSources.satelliteLayers(
            hybrid = basemapId == "osm_satellite_hybrid",
            zoom = initialCamera.zoom.toInt().coerceIn(0, 19),
        )
    } else {
        emptyList()
    }
    LaunchedEffect(provider, basemapId, aerialBand) {
        if (isDisposed) return@LaunchedEffect
        runCatching {
            val zoom = initialCamera.zoom.toInt().coerceIn(0, 19)
            val tileSource = MapTileSources.resolve(provider, basemapId, zoom)
            val layers = MapTileSources.resolveOverlays(provider, basemapId, zoom)
            AppLogger.i("Map", "Provider=$provider basemap=${basemapId ?: "default"} tileSource=${tileSource.name()}")
            mapView.maxZoomLevel = if (isAerial || provider == MapProviderId.ARCGIS) 19.0 else 21.0
            if (mapView.tileProvider.tileSource != tileSource) mapView.setTileSource(tileSource)
            mapView.isTilesScaledToDpi = (tileSource.tileSizePixels == 256)

            val darkFilter = if (provider == MapProviderId.OPEN_STREET_MAP && basemapId == "osm_dark") {
                MapTileSources.createOsmBlackColorFilter()
            } else if (MapTileSources.isDarkFilterRequired(provider, basemapId)) {
                MapTileSources.createGoogleDarkColorFilter()
            } else {
                null
            }
            mapView.overlayManager.tilesOverlay.setColorFilter(darkFilter)
            mapView.overlayManager.tilesOverlay.loadingBackgroundColor =
                if (MapTileSources.isDarkBasemap(provider, basemapId)) {
                    android.graphics.Color.BLACK
                } else {
                    android.graphics.Color.parseColor("#E8ECEA")
                }

            labelTilesOverlays.forEach {
                mapView.overlays.remove(it)
                it.onDetach(mapView)
            }
            labelTilesOverlays.clear()

            layers.forEach { overlaySource ->
                val tileProvider = MapTileProviderBasic(context, overlaySource)
                // Secondary layers need their own redraw notification after asynchronous downloads.
                tileProvider.tileRequestCompleteHandlers.addAll(mapView.tileProvider.tileRequestCompleteHandlers)
                tileProvider.setTileLoadFailureImage(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
                val newOverlay = TilesOverlay(tileProvider, context).apply {
                    loadingBackgroundColor = android.graphics.Color.TRANSPARENT
                    loadingLineColor = android.graphics.Color.TRANSPARENT
                }
                val insertIdx = mapView.overlays.indexOf(poiOverlayFolder).let { if (it >= 0) it else 0 }
                mapView.overlays.add(insertIdx, newOverlay)
                labelTilesOverlays.add(newOverlay)
            }

            mapView.invalidate()
            val isDark = MapTileSources.isDarkBasemap(provider, basemapId)
            currentBrightnessSampled(isDark, isDark)
            onViewportChanged(mapView.boundingBox, mapView.zoomLevelDouble)
        }.onFailure { err ->
            AppLogger.e("Map", "Failed configuring tile source for $provider/$basemapId", err)
        }
    }

    LaunchedEffect(preferences.showCompass, preferences.showScale) {
        compassOverlayRef?.let {
            it.disableCompass()
            mapView.overlays.remove(it)
        }
        compassOverlayRef = null
        if (preferences.showCompass) {
            val dm = context.resources.displayMetrics
            val compass = CompassOverlay(context, InternalCompassOrientationProvider(context), mapView).apply {
                enableCompass()
                setCompassCenter(28f * dm.density, 148f * dm.density)
            }
            mapView.overlays.add(compass)
            compassOverlayRef = compass
        }

        scaleBarOverlayRef?.let { mapView.overlays.remove(it) }
        scaleBarOverlayRef = null
        if (preferences.showScale) {
            val dm = context.resources.displayMetrics
            val scaleBar = ScaleBarOverlay(mapView).apply {
                setCentred(false)
                setScaleBarOffset((18 * dm.density).toInt(), (112 * dm.density).toInt())
                setTextSize(11f * dm.density)
            }
            mapView.overlays.add(scaleBar)
            scaleBarOverlayRef = scaleBar
        }
        mapView.invalidate()
    }

    // Live POIs & Custom-Icon Saved Places Layer
    LaunchedEffect(nearbyPois, savedPlaces, preferences.showMapPlaces, provider, basemapId) {
        if (isDisposed) return@LaunchedEffect
        val cleared = runCatching { poiOverlayFolder.items?.clear() != null }.getOrDefault(false)
        if (!cleared || isDisposed) return@LaunchedEffect
        val isDarkMap = (provider == MapProviderId.OPEN_STREET_MAP && basemapId == "osm_dark") ||
            basemapId == "google_dark" ||
            basemapId == "google_hybrid" ||
            basemapId == "arcgis_hybrid" ||
            basemapId == "arcgis_dark"

        runCatching {
            if (preferences.showMapPlaces) {
                nearbyPois.forEach { poi ->
                    val bitmapKey = "poi:${poi.name}:${poi.group}:$isDarkMap"
                    val bmp = markerBitmaps.get(bitmapKey) ?: createPoiBadgeBitmap(context, poi.name, poi.group, isDarkMap).also { markerBitmaps.put(bitmapKey, it) }
                    val marker = Marker(mapView).apply {
                        position = OsmGeoPoint(poi.latitude, poi.longitude)
                        icon = BitmapDrawable(context.resources, bmp)
                        setAnchor(Marker.ANCHOR_CENTER, 0.35f)
                        setOnMarkerClickListener { _, _ ->
                            onPoiClicked(poi)
                            true
                        }
                    }
                    poiOverlayFolder.add(marker)
                }
            }

            savedPlaces.forEach { place ->
                val iconVector = PlaceIcons.resolve(place.iconKey, place.category)
                val bitmapKey = "saved:$place:$isDarkMap"
                val bmp = markerBitmaps.get(bitmapKey) ?: createSavedPlaceBadgeBitmap(context, place, iconVector, isDarkMap).also { markerBitmaps.put(bitmapKey, it) }
                val marker = Marker(mapView).apply {
                    position = OsmGeoPoint(place.latitude, place.longitude)
                    icon = BitmapDrawable(context.resources, bmp)
                    setAnchor(Marker.ANCHOR_CENTER, 0.35f)
                    setOnMarkerClickListener { _, _ ->
                        onSavedPlaceClicked(place)
                        true
                    }
                }
                poiOverlayFolder.add(marker)
            }
            if (!isDisposed) mapView.invalidate()
        }.onFailure { AppLogger.w("Map", "Skipped POI overlay update during detach", it) }
    }

    // Active Route + Persistently Pinned Routes with RouteColorizer & A->B Arrows
    LaunchedEffect(
        geometry, approachPoints, pinnedRoutes,
        preferences.routeLineWidth, preferences.routeLineStyle,
        preferences.routeColorMode, preferences.routeLineColor,
        preferences.showStartEndMarkers, preferences.showWaypoints,
        startMarkerDrawable, endMarkerDrawable, waypointMarkerDrawable, parkingMarkerDrawable,
    ) {
        if (isDisposed) return@LaunchedEffect
        val cleared = runCatching { routeOverlayFolder.items?.clear() != null }.getOrDefault(false)
        if (!cleared || isDisposed) return@LaunchedEffect
        runCatching {
            val density = context.resources.displayMetrics.density
            val lineWidthPx = preferences.routeLineWidth.dp * density

            // Draw dashed blue approach leg (user live location -> route start)
            if (approachPoints.size >= 2) {
                val approachLine = Polyline(mapView).apply {
                    outlinePaint.color = android.graphics.Color.parseColor("#1A73E8")
                    outlinePaint.strokeWidth = (lineWidthPx * 0.95f).coerceAtLeast(4f * density)
                    outlinePaint.strokeCap = Paint.Cap.ROUND
                    outlinePaint.strokeJoin = Paint.Join.ROUND
                    outlinePaint.pathEffect = DashPathEffect(floatArrayOf(18f * density / 2f, 12f * density / 2f), 0f)
                    setPoints(approachPoints.map { OsmGeoPoint(it.latitude, it.longitude) })
                }
                routeOverlayFolder.add(approachLine)
            }

            // Draw persistently pinned routes first (teal/emerald)
            pinnedRoutes.forEach { pinned ->
                val segs = pinned.segments
                val pts = segs.flatMap { it.points() }
                if (pts.isNotEmpty()) {
                    segs.forEach { segment ->
                        val polyline = Polyline(mapView).apply {
                            outlinePaint.color = android.graphics.Color.parseColor("#00897B")
                            outlinePaint.strokeWidth = lineWidthPx * 0.9f
                            outlinePaint.strokeCap = Paint.Cap.ROUND
                            outlinePaint.strokeJoin = Paint.Join.ROUND
                            if (preferences.routeLineStyle == RouteLineStyle.DASHED) {
                                outlinePaint.pathEffect = DashPathEffect(floatArrayOf(24f, 16f), 0f)
                            }
                            setPoints(segment.points().map { OsmGeoPoint(it.latitude, it.longitude) }.toList())
                        }
                        routeOverlayFolder.add(polyline)
                    }
                    if (preferences.showStartEndMarkers) {
                        val startPt = pts.first()
                        val endPt = pts.last()
                        routeOverlayFolder.add(
                            Marker(mapView).apply {
                                position = OsmGeoPoint(startPt.latitude, startPt.longitude)
                                title = "Start"
                                icon = startMarkerDrawable
                                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                            }
                        )
                        routeOverlayFolder.add(
                            Marker(mapView).apply {
                                position = OsmGeoPoint(endPt.latitude, endPt.longitude)
                                title = "Finish"
                                icon = endMarkerDrawable
                                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                            }
                        )
                    }
                }
            }

            // Draw active opened route on top using RouteColorizer modes
            val activeGeom = geometry
            val allPoints = activeGeom?.segments.orEmpty().flatMap { it.points().toList() }

            if (activeGeom != null && allPoints.isNotEmpty()) {
                val coloredRuns = RouteColorizer.colorize(activeGeom, preferences.routeColorMode, preferences.routeLineColor)
                coloredRuns.forEach { run ->
                    if (run.points.size >= 2) {
                        val polyline = Polyline(mapView).apply {
                            outlinePaint.color = run.argb
                            outlinePaint.strokeWidth = lineWidthPx
                            outlinePaint.strokeCap = Paint.Cap.ROUND
                            outlinePaint.strokeJoin = Paint.Join.ROUND
                            if (preferences.routeLineStyle == RouteLineStyle.DASHED) {
                                outlinePaint.pathEffect = DashPathEffect(floatArrayOf(24f, 16f), 0f)
                            }
                            setPoints(run.points.map { OsmGeoPoint(it.latitude, it.longitude) })
                        }
                        routeOverlayFolder.add(polyline)
                    }
                }

                if (preferences.showStartEndMarkers) {
                    val startPt = allPoints.first()
                    val endPt = allPoints.last()
                    routeOverlayFolder.add(
                        Marker(mapView).apply {
                            position = OsmGeoPoint(startPt.latitude, startPt.longitude)
                            title = "Start (A)"
                            icon = startMarkerDrawable
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                        }
                    )
                    routeOverlayFolder.add(
                        Marker(mapView).apply {
                            position = OsmGeoPoint(endPt.latitude, endPt.longitude)
                            title = "Finish (B)"
                            icon = endMarkerDrawable
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                        }
                    )
                }

                if (preferences.showWaypoints && activeGeom.waypoints.isNotEmpty()) {
                    activeGeom.waypoints.forEach { wp ->
                        routeOverlayFolder.add(
                            Marker(mapView).apply {
                                position = OsmGeoPoint(wp.latitude, wp.longitude)
                                title = wp.name
                                snippet = wp.description
                                icon = if (wp.name == "Parked Bike") parkingMarkerDrawable else waypointMarkerDrawable
                                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                            }
                        )
                    }
                }
            }
            if (!isDisposed) mapView.invalidate()
        }.onFailure { AppLogger.w("Map", "Skipped route overlay update during detach", it) }
    }

    LaunchedEffect(initialCamera, geometry, pinnedRoutes, recordedPoints, recordedSegmentStarts,
        provider, basemapId, preferences.routeLineStyle, preferences.routeLineColor) {
        if (isDisposed) return@LaunchedEffect
        val dm = context.resources.displayMetrics
        val tileDp = if (provider == MapProviderId.GOOGLE_MAPS) 512.0 / dm.density else 256.0
        val heads = if (preferences.routeLineStyle == RouteLineStyle.ARROWS) visibleArrows(
            initialCamera, tileDp, maxOf(dm.widthPixels, dm.heightPixels).toDouble() / dm.density,
            geometry, pinnedRoutes, recordedPoints, recordedSegmentStarts,
        ) else emptyList()
        if (isDisposed) return@LaunchedEffect
        val cleared = runCatching { arrowFolder.items?.clear() != null }.getOrDefault(false)
        if (!cleared || isDisposed) return@LaunchedEffect
        runCatching {
            if (heads.isNotEmpty()) {
                val bitmap = MapMarkerArt.createDirectionArrow(context, preferences.routeLineColor)
                heads.forEach { head ->
                    arrowFolder.add(Marker(mapView).apply {
                        position = OsmGeoPoint(head.latitude, head.longitude)
                        icon = BitmapDrawable(context.resources, bitmap)
                        // osmdroid draws flat markers with negative mBearing on a rotated canvas.
                        rotation = -head.bearing.toFloat()
                        isFlat = true
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                        infoWindow = null
                        setOnMarkerClickListener { _, _ -> false }
                    })
                }
            }
            if (!isDisposed) mapView.invalidate()
        }.onFailure { AppLogger.w("Map", "Skipped arrow overlay update during detach", it) }
    }

    // Auto-fit ONLY ONCE when a new route is opened (never resets user camera when switching tabs!)
    LaunchedEffect(geometry, autoFitRouteId, preferences.autoFitRoute) {
        if (isDisposed) return@LaunchedEffect
        if (autoFitRouteId != null && geometry != null) {
            if (preferences.autoFitRoute) runCatching { fitRoute(mapView, geometry) }
            currentAutoFitConsumed(autoFitRouteId)
        }
    }

    LaunchedEffect(preferences.showMapPlaces) {
        if (isDisposed) return@LaunchedEffect
        runCatching { currentViewportChanged(mapView.boundingBox, mapView.zoomLevelDouble) }
    }

    LaunchedEffect(recordedPoints, recordedSegmentStarts, parkedBike, selectedPlace, startMarkerDrawable, parkingMarkerDrawable) {
        if (isDisposed) return@LaunchedEffect
        val cleared = runCatching { dynamicOverlayFolder.items?.clear() != null }.getOrDefault(false)
        if (!cleared || isDisposed) return@LaunchedEffect
        runCatching {
            val density = context.resources.displayMetrics.density

        if (recordedPoints.size >= 2) {
            (recordedSegmentStarts + recordedPoints.size).zipWithNext().forEach { (start, end) ->
                if (start >= 0 && end <= recordedPoints.size && end - start >= 2) {
                    val recPolyline = Polyline(mapView).apply {
                        outlinePaint.color = android.graphics.Color.parseColor("#FF1744")
                        outlinePaint.strokeWidth = 6f * density
                        outlinePaint.strokeCap = Paint.Cap.ROUND
                        outlinePaint.strokeJoin = Paint.Join.ROUND
                        setPoints(recordedPoints.subList(start, end).map { OsmGeoPoint(it.latitude, it.longitude) })
                    }
                    dynamicOverlayFolder.add(recPolyline)
                }
            }
        }

        // Always show where live recording STARTED (even on the very first GPS point!)
        if (recordedPoints.isNotEmpty()) {
            val recStart = recordedPoints.first()
            dynamicOverlayFolder.add(
                Marker(mapView).apply {
                    position = OsmGeoPoint(recStart.latitude, recStart.longitude)
                    title = "Recording Start"
                    icon = startMarkerDrawable
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                }
            )
            if (recordedPoints.size >= 2) {
                val last = recordedPoints.last()
                dynamicOverlayFolder.add(
                    Marker(mapView).apply {
                        position = OsmGeoPoint(last.latitude, last.longitude)
                        title = "Recording Location"
                        icon = recHeadDrawable
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    }
                )
            }
        }

        parkedBike?.let { bike ->
            dynamicOverlayFolder.add(
                Marker(mapView).apply {
                    position = OsmGeoPoint(bike.latitude, bike.longitude)
                    title = "Parked Bike"
                    snippet = bike.note
                    icon = parkingMarkerDrawable
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                }
            )
        }

        selectedPlace?.let { sel ->
            dynamicOverlayFolder.add(
                Marker(mapView).apply {
                    position = OsmGeoPoint(sel.latitude, sel.longitude)
                    title = sel.title
                    snippet = sel.address
                    icon = selectedPinDrawable
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                }
            )
        }

        if (!isDisposed) mapView.invalidate()
        }.onFailure { AppLogger.w("Map", "Skipped dynamic overlay update during detach", it) }
    }

    AndroidView(
        factory = { mapView },
        modifier = modifier,
    )
}

private fun averageLuminance(bitmap: Bitmap): Double {
    var total = 0.0
    val w = bitmap.width
    val h = bitmap.height
    val count = (w * h).coerceAtLeast(1)
    for (y in 0 until h) {
        for (x in 0 until w) {
            val px = bitmap.getPixel(x, y)
            val r = android.graphics.Color.red(px) / 255.0
            val g = android.graphics.Color.green(px) / 255.0
            val b = android.graphics.Color.blue(px) / 255.0
            total += 0.2126 * r + 0.7152 * g + 0.0722 * b
        }
    }
    return total / count
}

private fun fitRoute(mapView: MapView, geometry: RouteGeometry?) {
    val allPoints = geometry?.segments.orEmpty().flatMap { it.points() }
    if (allPoints.isEmpty()) return

    val minLat = allPoints.minOf { it.latitude }
    val maxLat = allPoints.maxOf { it.latitude }
    val minLon = allPoints.minOf { it.longitude }
    val maxLon = allPoints.maxOf { it.longitude }
    val delta = 0.002
    val box = BoundingBox(
        if (maxLat == minLat) maxLat + delta else maxLat,
        if (maxLon == minLon) maxLon + delta else maxLon,
        if (maxLat == minLat) minLat - delta else minLat,
        if (maxLon == minLon) minLon - delta else minLon,
    )
    mapView.post {
        mapView.zoomToBoundingBox(box, true, 90)
    }
}

internal fun createPoiBadgeBitmap(
    context: Context,
    rawName: String,
    group: PoiCategoryGroup,
    isDarkMap: Boolean,
): Bitmap {
    val d = context.resources.displayMetrics.density
    val label = if (rawName.length > 18) rawName.take(17) + "…" else rawName

    val badgeColor = when (group) {
        PoiCategoryGroup.FOOD -> android.graphics.Color.parseColor("#F57C00")
        PoiCategoryGroup.SHOP -> android.graphics.Color.parseColor("#1E88E5")
        PoiCategoryGroup.HEALTH -> android.graphics.Color.parseColor("#E53935")
        PoiCategoryGroup.FUEL_TRANSIT -> android.graphics.Color.parseColor("#00897B")
        PoiCategoryGroup.PARK_SCENIC -> android.graphics.Color.parseColor("#2E7D32")
        PoiCategoryGroup.LODGING_CIVIC -> android.graphics.Color.parseColor("#5E35B1")
    }

    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 11f * d
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        color = if (isDarkMap) android.graphics.Color.WHITE else android.graphics.Color.parseColor("#1B1D21")
        textAlign = Paint.Align.CENTER
    }
    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 11f * d
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        style = Paint.Style.STROKE
        strokeWidth = 3.2f * d
        color = if (isDarkMap) android.graphics.Color.parseColor("#CC14161A") else android.graphics.Color.parseColor("#EBFFFFFF")
        textAlign = Paint.Align.CENTER
    }

    val textWidth = textPaint.measureText(label)
    val pinRadius = 7.5f * d
    val width = maxOf(textWidth + 10f * d, pinRadius * 2 + 8f * d).toInt().coerceAtLeast(24)
    val height = (pinRadius * 2 + 18f * d).toInt().coerceAtLeast(28)

    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val cx = width / 2f
    val cy = pinRadius + 2f * d

    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = android.graphics.Color.WHITE
    }
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = badgeColor
    }
    val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = android.graphics.Color.WHITE
    }

    canvas.drawCircle(cx, cy, pinRadius + 1.5f * d, borderPaint)
    canvas.drawCircle(cx, cy, pinRadius, fillPaint)
    canvas.drawCircle(cx, cy, pinRadius * 0.35f, dotPaint)

    val textY = cy + pinRadius + 12f * d
    canvas.drawText(label, cx, textY, strokePaint)
    canvas.drawText(label, cx, textY, textPaint)
    return bitmap
}

/**
 * Draws the Saved Place marker on the map using the exact Material icon chosen by the user
 * in the Places tab, inside a crisp colored pin badge + name pill.
 */
internal fun createSavedPlaceBadgeBitmap(
    context: Context,
    place: SavedPlace,
    iconVector: ImageVector,
    isDarkMap: Boolean,
): Bitmap {
    val d = context.resources.displayMetrics.density
    val label = if (place.name.length > 20) place.name.take(19) + "…" else place.name

    val pinBgColor = place.iconColor ?: when (place.category) {
        PlaceCategory.PARKING -> android.graphics.Color.parseColor("#1565C0")
        PlaceCategory.FAVORITE -> android.graphics.Color.parseColor("#D81B60")
        PlaceCategory.WORK -> android.graphics.Color.parseColor("#5E35B1")
        PlaceCategory.HOME -> android.graphics.Color.parseColor("#00796B")
        PlaceCategory.SCENIC -> android.graphics.Color.parseColor("#2E7D32")
        PlaceCategory.FOOD -> android.graphics.Color.parseColor("#EF6C00")
        PlaceCategory.FUEL -> android.graphics.Color.parseColor("#00838F")
        PlaceCategory.CAMPING -> android.graphics.Color.parseColor("#388E3C")
        PlaceCategory.CUSTOM -> android.graphics.Color.parseColor("#006B58")
    }

    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 11.5f * d
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        color = if (isDarkMap) android.graphics.Color.parseColor("#8CF7DC") else android.graphics.Color.parseColor("#003D33")
        textAlign = Paint.Align.CENTER
    }
    val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = if (isDarkMap) android.graphics.Color.parseColor("#E6101F1A") else android.graphics.Color.parseColor("#F2FFFFFF")
    }
    val pillStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.3f * d
        color = pinBgColor
    }

    val textW = textPaint.measureText(label)
    val padX = 8f * d
    val pinR = 14f * d
    val width = maxOf(textW + padX * 2 + 6f * d, pinR * 2 + 8f * d).toInt().coerceAtLeast(40)
    val height = (pinR * 2 + 24f * d).toInt().coerceAtLeast(48)

    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val cx = width / 2f
    val cy = pinR + 2f * d

    val outerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE }
    val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pinBgColor }
    val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = android.graphics.Color.WHITE
    }

    canvas.drawCircle(cx, cy, pinR + 2f * d, outerPaint)
    canvas.drawCircle(cx, cy, pinR, innerPaint)

    // Render exact ImageVector paths centered inside the badge
    val iconSize = pinR * 1.25f
    val scaleX = iconSize / iconVector.viewportWidth
    val scaleY = iconSize / iconVector.viewportHeight
    canvas.save()
    canvas.translate(cx - iconSize / 2f, cy - iconSize / 2f)
    canvas.scale(scaleX, scaleY)
    drawVectorGroup(canvas, iconVector.root, iconPaint)
    canvas.restore()

    val rectTop = cy + pinR + 3f * d
    val rect = RectF(cx - textW / 2f - padX, rectTop, cx + textW / 2f + padX, rectTop + 16f * d)
    canvas.drawRoundRect(rect, 8f * d, 8f * d, pillPaint)
    canvas.drawRoundRect(rect, 8f * d, 8f * d, pillStroke)
    canvas.drawText(label, cx, rectTop + 12f * d, textPaint)
    return bitmap
}

private fun drawVectorGroup(canvas: Canvas, group: VectorGroup, paint: Paint) {
    for (node in group) {
        when (node) {
            is VectorPath -> {
                val androidPath = PathParser().addPathNodes(node.pathData).toPath().asAndroidPath()
                if (node.pathFillType == PathFillType.EvenOdd) {
                    androidPath.fillType = Path.FillType.EVEN_ODD
                }
                canvas.drawPath(androidPath, paint)
            }
            is VectorGroup -> {
                canvas.save()
                canvas.translate(node.translationX, node.translationY)
                canvas.rotate(node.rotation, node.pivotX, node.pivotY)
                canvas.scale(node.scaleX, node.scaleY, node.pivotX, node.pivotY)
                drawVectorGroup(canvas, node, paint)
                canvas.restore()
            }
        }
    }
}

private fun createNavigationArrowBitmap(context: Context): Bitmap {
    val density = context.resources.displayMetrics.density
    val size = (36 * density).toInt().coerceAtLeast(36)
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = android.graphics.Color.parseColor("#1A73E8")
    }
    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f * density
        color = android.graphics.Color.WHITE
    }
    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = android.graphics.Color.parseColor("#33000000")
    }

    val shadowPath = Path().apply {
        moveTo(size / 2f, size * 0.12f)
        lineTo(size * 0.85f, size * 0.90f)
        lineTo(size / 2f, size * 0.70f)
        lineTo(size * 0.15f, size * 0.90f)
        close()
    }
    val path = Path().apply {
        moveTo(size / 2f, size * 0.09f)
        lineTo(size * 0.85f, size * 0.87f)
        lineTo(size / 2f, size * 0.67f)
        lineTo(size * 0.15f, size * 0.87f)
        close()
    }
    canvas.drawPath(shadowPath, shadowPaint)
    canvas.drawPath(path, fillPaint)
    canvas.drawPath(path, strokePaint)
    return bitmap
}

internal fun createPersonDotBitmap(context: Context): Bitmap {
    val density = context.resources.displayMetrics.density
    val size = (28 * density).toInt().coerceAtLeast(28)
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val center = size / 2f

    val auraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = android.graphics.Color.parseColor("#334285F4")
    }
    val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = android.graphics.Color.WHITE
    }
    val bluePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = android.graphics.Color.parseColor("#1A73E8")
    }

    canvas.drawCircle(center, center, center, auraPaint)
    canvas.drawCircle(center, center, center * 0.75f, whitePaint)
    canvas.drawCircle(center, center, center * 0.52f, bluePaint)
    return bitmap
}

class DeviceOrientationListener(
    context: Context,
    private val onHeadingChanged: (Float) -> Unit,
) : android.hardware.SensorEventListener {
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? android.hardware.SensorManager
    private val rotationMatrix = FloatArray(9)
    private val orientation = FloatArray(3)

    @Suppress("DEPRECATION")
    private val rotationSensor = sensorManager?.getDefaultSensor(android.hardware.Sensor.TYPE_ROTATION_VECTOR)
        ?: sensorManager?.getDefaultSensor(android.hardware.Sensor.TYPE_ORIENTATION)

    fun start() {
        rotationSensor?.let {
            sensorManager?.registerListener(this, it, android.hardware.SensorManager.SENSOR_DELAY_UI)
        }
    }

    fun stop() {
        sensorManager?.unregisterListener(this)
    }

    override fun onSensorChanged(event: android.hardware.SensorEvent) {
        if (event.sensor.type == android.hardware.Sensor.TYPE_ROTATION_VECTOR) {
            android.hardware.SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
            android.hardware.SensorManager.getOrientation(rotationMatrix, orientation)
            val azimuthDeg = Math.toDegrees(orientation[0].toDouble()).toFloat()
            val heading = (azimuthDeg + 360f) % 360f
            onHeadingChanged(heading)
        } else {
            val heading = (event.values[0] + 360f) % 360f
            onHeadingChanged(heading)
        }
    }

    override fun onAccuracyChanged(sensor: android.hardware.Sensor?, accuracy: Int) {}
}

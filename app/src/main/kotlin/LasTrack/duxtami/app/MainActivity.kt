package LasTrack.duxtami.app

import LasTrack.duxtami.app.core.model.AppPreferences
import LasTrack.duxtami.app.core.model.PreferencesRepository
import LasTrack.duxtami.app.navigation.LasTrackApp
import LasTrack.duxtami.app.theme.LastTrackTheme
import LasTrack.duxtami.app.theme.isDarkTheme
import LasTrack.duxtami.app.ui.maps.MapSessionState
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    preferences: PreferencesRepository,
    private val mapSessionState: MapSessionState,
) : ViewModel() {
    /** Null until the first DataStore read completes, so the first frame never flashes the wrong theme. */
    val preferences: StateFlow<AppPreferences?> = preferences.preferences
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val mapBottomDark: StateFlow<Boolean?> = mapSessionState.isMapBottomDark

    private val _sharedPlaceInput = MutableStateFlow<String?>(null)
    val sharedPlaceInput: StateFlow<String?> = _sharedPlaceInput

    private val _sharedFileUri = MutableStateFlow<String?>(null)
    val sharedFileUri: StateFlow<String?> = _sharedFileUri
    private val _openExplore = MutableStateFlow(false)
    val openExplore: StateFlow<Boolean> = _openExplore
    private val queuedFiles = java.util.ArrayDeque<String>()

    fun setSharedPlaceInput(input: String?) {
        _sharedPlaceInput.value = input
    }

    fun requestMapTarget(latitude: Double, longitude: Double, title: String?) {
        mapSessionState.requestTargetLocation(latitude, longitude, title)
    }

    fun requestExplore() {
        _openExplore.value = true
    }

    fun consumeExploreRequest() {
        _openExplore.value = false
    }

    fun setSharedFileUri(uri: String?) {
        if (uri == null) {
            _sharedFileUri.value = queuedFiles.pollFirst()
        } else if (_sharedFileUri.value == null) {
            _sharedFileUri.value = uri
        } else {
            queuedFiles.addLast(uri)
        }
    }
}

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    @javax.inject.Inject
    lateinit var recordingManager: LasTrack.duxtami.app.ui.maps.TrackRecordingManager

    private val mainViewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handleIncomingIntent(intent)
        setContent { Root() }
    }

    override fun onStart() {
        super.onStart()
        recordingManager.setAppForeground(true)
    }

    override fun onStop() {
        recordingManager.setAppForeground(false)
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        if (openInExplorer(intent)) return
        val action = intent.action
        val mimeType = intent.type?.lowercase().orEmpty()

        // Extract any shared text/link candidates first (Google Maps shares often attach both EXTRA_TEXT and a preview clipData URI).
        val sharedText = extractSharedText(intent)
        val textLooksLikeLocation = !sharedText.isNullOrBlank() && looksLikeMapLinkOrCoords(sharedText)

        when (action) {
            Intent.ACTION_SEND_MULTIPLE -> {
                val streams = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
                }
                val uris = (streams.orEmpty() +
                    (0 until (intent.clipData?.itemCount ?: 0)).mapNotNull { intent.clipData?.getItemAt(it)?.uri })
                    .distinct()
                    .filter { it.scheme in listOf("content", "file") }
                val routeUris = uris.filter { isLikelyRouteFile(it, mimeType) }
                if (routeUris.isNotEmpty()) {
                    routeUris.forEach { mainViewModel.setSharedFileUri(it.toString()) }
                    return
                }
                if (!sharedText.isNullOrBlank()) {
                    mainViewModel.setSharedPlaceInput(sharedText)
                    return
                }
                uris.firstOrNull()?.let { uri ->
                    readTextLinkFromUri(uri)?.let {
                        mainViewModel.setSharedPlaceInput(it)
                        return
                    }
                }
            }

            Intent.ACTION_SEND -> {
                val streamUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
                } ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri

                // 1. If the share contains a real GPX/KML/KMZ/GeoJSON route file, import it as a route.
                if (streamUri != null && streamUri.scheme in listOf("content", "file")) {
                    if (isLikelyRouteFile(streamUri, mimeType)) {
                        mainViewModel.setSharedFileUri(streamUri.toString())
                        return
                    }
                    // Otherwise check if this content URI is a plain-text map link or coordinate snippet.
                    if (!textLooksLikeLocation) {
                        readTextLinkFromUri(streamUri)?.let { linkText ->
                            mainViewModel.setSharedPlaceInput(linkText)
                            return
                        }
                    }
                }

                // 2. Shared text / Google Maps URL / geo: URI / coordinates (even if share sheet also attached a thumbnail URI).
                if (!sharedText.isNullOrBlank()) {
                    mainViewModel.setSharedPlaceInput(sharedText)
                    return
                }

                // 3. Fallback: if only an ambiguous content/file URI was sent without text, attempt file import.
                if (streamUri != null && streamUri.scheme in listOf("content", "file") &&
                    !mimeType.startsWith("image/") && !mimeType.startsWith("video/") && !mimeType.startsWith("audio/")
                ) {
                    mainViewModel.setSharedFileUri(streamUri.toString())
                }
            }

            Intent.ACTION_VIEW -> {
                val dataUri = intent.data ?: return
                val scheme = dataUri.scheme?.lowercase()
                if (scheme == "https" || scheme == "http" || scheme == "geo") {
                    mainViewModel.setSharedPlaceInput(intent.dataString ?: dataUri.toString())
                    return
                }
                if (scheme == "content" || scheme == "file") {
                    if (isLikelyRouteFile(dataUri, mimeType)) {
                        mainViewModel.setSharedFileUri(dataUri.toString())
                        return
                    }
                    readTextLinkFromUri(dataUri)?.let { linkText ->
                        mainViewModel.setSharedPlaceInput(linkText)
                        return
                    }
                    mainViewModel.setSharedFileUri(dataUri.toString())
                }
            }
        }
    }

    private fun extractSharedText(intent: Intent): String? {
        val extraText = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val subject = intent.getCharSequenceExtra(Intent.EXTRA_SUBJECT)?.toString()?.trim().orEmpty()
        val processText = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()?.trim().orEmpty()
        val clipText = (0 until (intent.clipData?.itemCount ?: 0))
            .mapNotNull { intent.clipData?.getItemAt(it)?.text?.toString()?.trim()?.takeIf(String::isNotEmpty) }
            .firstOrNull()
            .orEmpty()
        val body = extraText.ifBlank { clipText.ifBlank { processText } }
        return when {
            body.isBlank() -> subject.takeIf { it.isNotBlank() }
            subject.isNotBlank() && !body.contains(subject, ignoreCase = true) -> "$subject\n$body"
            else -> body
        }
    }

    private fun openInExplorer(incoming: Intent): Boolean {
        val scheme = incoming.data?.scheme?.lowercase()
        val direct = incoming.action == Intent.ACTION_VIEW && scheme in setOf("myosm-sync", "google.navigation")
        val file = when (incoming.action) {
            Intent.ACTION_VIEW -> incoming.data
            Intent.ACTION_SEND -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                incoming.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                incoming.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
            }
            else -> null
        }?.takeIf { it.scheme in setOf("content", "file") }
        val name = file?.let(::queryDisplayName).orEmpty()
        val geoJson = file != null && (
            name.endsWith(".geojson", ignoreCase = true) ||
                incoming.type?.lowercase() in setOf("application/geo+json", "application/vnd.geo+json")
            )
        if (!direct && !geoJson) return false
        val forwarded = if (geoJson && file != null) {
            org.osmlocal.plans.ExplorerIncoming.prepareFile(applicationContext, file, name.ifBlank { "Imported.geojson" })
        } else incoming
        setIntent(forwarded)
        supportFragmentManager.fragments.filterIsInstance<org.osmlocal.plans.ExplorerFragment>()
            .forEach { it.deliverIntent(forwarded) }
        mainViewModel.requestExplore()
        return true
    }

    private fun looksLikeMapLinkOrCoords(text: String): Boolean {
        val lower = text.lowercase()
        return lower.contains("maps.app.goo.gl") ||
            lower.contains("goo.gl/maps") ||
            lower.contains("g.co/maps") ||
            lower.contains("maps.google.") ||
            lower.contains("google.") && lower.contains("/maps") ||
            lower.startsWith("geo:") ||
            lower.contains("geo:") ||
            LasTrack.duxtami.app.core.model.CoordinateParser.parse(text) != null
    }

    private fun isLikelyRouteFile(uri: Uri, intentMime: String): Boolean {
        val resolvedMime = runCatching { contentResolver.getType(uri) }.getOrNull()?.lowercase().orEmpty()
        val effectiveMime = resolvedMime.ifBlank { intentMime }
        if (effectiveMime.startsWith("image/") || effectiveMime.startsWith("video/") || effectiveMime.startsWith("audio/")) {
            return false
        }
        val displayName = queryDisplayName(uri).orEmpty().lowercase()
        val path = uri.path.orEmpty().lowercase()
        val routeExtensions = listOf(".gpx", ".kml", ".kmz", ".geojson", ".zip")
        if (routeExtensions.any { displayName.endsWith(it) || path.endsWith(it) }) return true

        val routeMimes = listOf(
            "application/gpx+xml",
            "application/x-gpx+xml",
            "application/x-gpx",
            "application/vnd.google-earth.kml+xml",
            "application/vnd.google-earth.kmz",
            "application/geo+json",
            "application/zip",
        )
        if (effectiveMime in routeMimes) return true

        // Ambiguous MIME (text/*, application/xml, application/octet-stream, or empty): sniff the opening bytes.
        val head = readHeadBytes(uri, 512) ?: return false
        if (head.size >= 2 && head[0] == 'P'.code.toByte() && head[1] == 'K'.code.toByte()) {
            return true
        }
        val snippet = head.toString(Charsets.UTF_8).trimStart('\uFEFF', ' ', '\t', '\r', '\n').lowercase()
        if (snippet.startsWith("<gpx") || snippet.startsWith("<kml")) return true
        if (snippet.startsWith("<?xml") && (snippet.contains("<gpx") || snippet.contains("<kml"))) return true
        if (snippet.startsWith("{") && snippet.contains("\"featurecollection\"")) return true
        return false
    }

    private fun readTextLinkFromUri(uri: Uri): String? {
        val resolvedMime = runCatching { contentResolver.getType(uri) }.getOrNull()?.lowercase().orEmpty()
        if (resolvedMime.startsWith("image/") || resolvedMime.startsWith("video/") || resolvedMime.startsWith("audio/")) {
            return null
        }
        val bytes = readHeadBytes(uri, 4096) ?: return null
        if (bytes.isEmpty() || bytes.any { it == 0.toByte() }) return null
        val text = bytes.toString(Charsets.UTF_8).trim()
        return text.takeIf { it.isNotBlank() && looksLikeMapLinkOrCoords(it) }
    }

    private fun queryDisplayName(uri: Uri): String? {
        if (uri.scheme != "content") return uri.lastPathSegment
        return runCatching {
            contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    .takeIf { it >= 0 }
                    ?.let { c.getString(it) }
                else null
            }
        }.getOrNull()
    }

    private fun readHeadBytes(uri: Uri, maxBytes: Int): ByteArray? = runCatching {
        contentResolver.openInputStream(uri)?.use { stream ->
            val buf = ByteArray(maxBytes)
            var total = 0
            while (total < maxBytes) {
                val n = stream.read(buf, total, maxBytes - total)
                if (n <= 0) break
                total += n
            }
            buf.copyOf(total)
        }
    }.getOrNull()

    @Composable
    private fun Root() {
        val prefs by mainViewModel.preferences.collectAsStateWithLifecycle()
        val mapBottomDark by mainViewModel.mapBottomDark.collectAsStateWithLifecycle()
        val sharedPlace by mainViewModel.sharedPlaceInput.collectAsStateWithLifecycle()
        val sharedFile by mainViewModel.sharedFileUri.collectAsStateWithLifecycle()
        val p = prefs ?: return
        val dark = isDarkTheme(p.themeMode)

        DisposableEffect(dark) {
            enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                navigationBarStyle = SystemBarStyle.auto(
                    lightScrim = Color.argb(0xe6, 0xFF, 0xFF, 0xFF),
                    darkScrim = Color.argb(0x80, 0x1b, 0x1b, 0x1b),
                ) { dark },
            )
            onDispose {}
        }
        LastTrackTheme(p.themeMode, p.dynamicColor, p.amoled) {
            val openExplore by mainViewModel.openExplore.collectAsStateWithLifecycle()
            LasTrackApp(
                navBarStyle = p.navBarStyle,
                mapBottomDark = mapBottomDark,
                sharedPlaceInput = sharedPlace,
                onConsumeSharedPlace = { mainViewModel.setSharedPlaceInput(null) },
                onRequestMapTarget = mainViewModel::requestMapTarget,
                sharedFileUri = sharedFile,
                onConsumeSharedFile = { mainViewModel.setSharedFileUri(null) },
                openExplore = openExplore,
                onConsumeExploreRequest = mainViewModel::consumeExploreRequest,
            )
        }
    }
}

@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package LasTrack.duxtami.app.ui.explore

import LasTrack.duxtami.app.core.model.AppPreferences
import LasTrack.duxtami.app.core.model.NavBarStyle
import LasTrack.duxtami.app.core.model.PreferencesRepository
import LasTrack.duxtami.app.ui.glass.LocalIsGlassNavBar
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import LasTrack.duxtami.app.ui.glass.LastWaveIcon as Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.compose.AndroidFragment
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import org.json.JSONObject
import org.osmlocal.plans.ExplorerFragment

@HiltViewModel
class ExplorerViewModel @Inject constructor(preferencesRepository: PreferencesRepository) : ViewModel() {
    val preferences = preferencesRepository.preferences.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        AppPreferences(),
    )
}

@Composable
internal fun ExplorerScreen(
    destination: LasTrack.duxtami.app.ui.maps.StopPin? = null,
    onBack: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    viewModel: ExplorerViewModel = hiltViewModel(),
) {
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    val glassNavigation = LocalIsGlassNavBar.current
    var fragment by remember { mutableStateOf<ExplorerFragment?>(null) }
    var failure by remember { mutableStateOf<String?>(null) }
    var reloadGeneration by remember { mutableIntStateOf(0) }
    val appearance = JSONObject()
        .put("destination", destination?.let {
            JSONObject().put("name",it.name).put("lat",it.lat).put("lon",it.lon)
        })
        .put("accent", colors.primary.cssColor())
        .put("onAccent", colors.onPrimary.cssColor())
        .put("surface", colors.surface.cssColor())
        .put("onSurface", colors.onSurface.cssColor())
        .put("surfaceVariant", colors.surfaceContainerHigh.cssColor())
        .put("outline", colors.onSurfaceVariant.cssColor())
        .put("isDark", colors.surface.luminance() < 0.5f)
        .put("interfaceStyle", if (preferences.navBarStyle == NavBarStyle.LIQUID_GLASS) "ios" else "material")

    SideEffect { fragment?.setAppearance(appearance) }

    Column(
        modifier = Modifier.fillMaxSize()
            .background(colors.surface)
            .statusBarsPadding()
            .padding(bottom = if (glassNavigation) 80.dp else 0.dp)
            .then(if (glassNavigation) Modifier.navigationBarsPadding() else Modifier),
    ) {
        TopAppBar(
            title = { Text("Directions & layers") },
            navigationIcon = {
                androidx.compose.material3.TextButton(onClick = onBack) { Text("Map") }
            },
            actions = {
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Outlined.Settings, contentDescription = "LastTrack settings")
                }
            },
        )
        Box(Modifier.fillMaxWidth().weight(1f)) {
            if (failure == null) {
                key(reloadGeneration) {
                    AndroidFragment<ExplorerFragment>(modifier = Modifier.fillMaxSize()) { explorer ->
                        fragment = explorer
                        explorer.setStateListener { message -> failure = message }
                        explorer.setAppearance(appearance)
                    }
                }
            }
            failure?.let { message ->
                Surface(modifier = Modifier.fillMaxSize(), color = colors.surface) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                    ) {
                        Text("Explore could not open", style = MaterialTheme.typography.titleLarge)
                        Text(message, textAlign = TextAlign.Center, color = colors.onSurfaceVariant)
                        Button(onClick = {
                            fragment = null
                            failure = null
                            reloadGeneration += 1
                        }) { Text("Try again") }
                    }
                }
            }
        }
    }
}

private fun Color.cssColor(): String = String.format(Locale.ROOT, "#%06X", toArgb() and 0xFFFFFF)

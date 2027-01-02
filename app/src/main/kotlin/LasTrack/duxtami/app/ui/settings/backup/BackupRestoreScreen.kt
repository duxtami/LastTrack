@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package LasTrack.duxtami.app.ui.settings.backup

import LasTrack.duxtami.app.R
import LasTrack.duxtami.app.core.model.AppPreferences
import LasTrack.duxtami.app.core.model.PreferencesRepository
import LasTrack.duxtami.app.theme.GroupedItemShapes
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import LasTrack.duxtami.app.ui.glass.LastWaveIcon as Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BackupRestoreScreen(
    backupManager: BackupManager,
    preferencesRepository: PreferencesRepository,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs by preferencesRepository.preferences.collectAsStateWithLifecycle(initialValue = AppPreferences())
    var isBusy by remember { mutableStateOf(false) }
    var pendingArchive by remember { mutableStateOf<BackupArchiveResult?>(null) }

    val saveFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        val archive = pendingArchive
        pendingArchive = null
        if (uri != null && archive != null) {
            scope.launch {
                isBusy = true
                val ok = backupManager.writeArchiveToUri(archive, uri)
                runCatching { archive.file.delete() }
                isBusy = false
                if (ok) {
                    Toast.makeText(
                        context,
                        "Saved ZIP backup (${archive.routesCount} routes, ${archive.placesCount} places, ${archive.imagesCount} images)",
                        Toast.LENGTH_LONG,
                    ).show()
                } else {
                    Toast.makeText(context, "Failed to write backup file", Toast.LENGTH_LONG).show()
                }
            }
        } else if (archive != null) {
            runCatching { archive.file.delete() }
        }
    }

    val openFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isBusy = true
                val res = backupManager.restoreFromUri(uri)
                isBusy = false
                Toast.makeText(context, res.message, Toast.LENGTH_LONG).show()
            }
        }
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            scope.launch {
                preferencesRepository.update { it.copy(autoBackupTreeUri = treeUri.toString()) }
                Toast.makeText(context, "Auto-backup folder saved", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val lastBackupLabel = remember(prefs.lastAutoBackupAt) {
        if (prefs.lastAutoBackupAt <= 0L) {
            "Not run yet"
        } else {
            SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(prefs.lastAutoBackupAt))
        }
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text("Backup & Restore") },
                subtitle = { Text("Full ZIP backups with routes, places, photos & settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Surface(
                    shape = GroupedItemShapes.Single,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Automatic Daily Backup", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Runs daily via WorkManager (keeps latest 3 local ZIPs). Last: $lastBackupLabel",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = prefs.autoBackupEnabled,
                                onCheckedChange = { enabled ->
                                    AutoBackupWorker.setScheduled(context, enabled)
                                    scope.launch {
                                        preferencesRepository.update { it.copy(autoBackupEnabled = enabled) }
                                    }
                                },
                                thumbContent = {
                                    Icon(
                                        imageVector = if (prefs.autoBackupEnabled) Icons.Filled.Check else Icons.Filled.Close,
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize),
                                    )
                                },
                            )
                        }

                        OutlinedButton(
                            onClick = { folderPickerLauncher.launch(null) },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(8.dp))
                            Text(
                                if (prefs.autoBackupTreeUri.isBlank()) {
                                    "Choose Auto-Backup Folder (optional)"
                                } else {
                                    "Change Auto-Backup Folder"
                                },
                            )
                        }

                        FilledTonalButton(
                            onClick = {
                                scope.launch {
                                    isBusy = true
                                    val ok = backupManager.runAutoBackup()
                                    isBusy = false
                                    Toast.makeText(
                                        context,
                                        if (ok) "Automatic backup completed" else "Automatic backup failed",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Filled.Cloud, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(8.dp))
                            Text("Back Up Now")
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Surface(
                        shape = GroupedItemShapes.Top,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Text("Portable ZIP Backup", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Exports every route (original file + coordinates + reversed edits), saved places, photos, and non-secret settings to a single .zip archive. API keys are never exported.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )

                            Button(
                                onClick = {
                                    scope.launch {
                                        isBusy = true
                                        runCatching { backupManager.createBackupArchive() }
                                            .onSuccess { archive ->
                                                pendingArchive = archive
                                                saveFileLauncher.launch(archive.fileName)
                                            }
                                            .onFailure {
                                                Toast.makeText(context, "Failed to create backup archive", Toast.LENGTH_LONG).show()
                                            }
                                        isBusy = false
                                    }
                                },
                                enabled = !isBusy,
                                shape = RoundedCornerShape(24.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp),
                            ) {
                                if (isBusy) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                                Spacer(Modifier.size(8.dp))
                                Text(if (isBusy) "Working…" else "Export Full Backup (.zip)")
                            }

                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        isBusy = true
                                        runCatching {
                                            val shareDir = File(context.cacheDir, "share").apply { mkdirs() }
                                            val archive = backupManager.createBackupArchive(shareDir)
                                            val contentUri = FileProvider.getUriForFile(
                                                context,
                                                "${context.packageName}.fileprovider",
                                                archive.file,
                                            )
                                            val send = Intent(Intent.ACTION_SEND).apply {
                                                type = "application/zip"
                                                putExtra(Intent.EXTRA_STREAM, contentUri)
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                            context.startActivity(Intent.createChooser(send, "Share LastTrack Backup"))
                                        }.onFailure {
                                            Toast.makeText(context, "Could not share backup archive", Toast.LENGTH_LONG).show()
                                        }
                                        isBusy = false
                                    }
                                },
                                enabled = !isBusy,
                                shape = RoundedCornerShape(24.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(8.dp))
                                Text("Share Backup (.zip)")
                            }
                        }
                    }

                    Surface(
                        shape = GroupedItemShapes.Bottom,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text("Restore Backup", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Supports full LastTrack .zip backups (v2) and legacy .json place backups (v1).",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FilledTonalButton(
                                onClick = {
                                    openFileLauncher.launch(arrayOf("application/zip", "application/json", "*/*"))
                                },
                                enabled = !isBusy,
                                shape = RoundedCornerShape(24.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp),
                            ) {
                                Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(8.dp))
                                Text("Restore from File (.zip / .json)")
                            }
                        }
                    }
                }
            }
        }
    }
}

package LasTrack.duxtami.app.ui.settings.backup

import LasTrack.duxtami.app.core.data.db.RouteDao
import LasTrack.duxtami.app.core.data.db.RouteEntity
import LasTrack.duxtami.app.core.data.storage.RouteStorage
import LasTrack.duxtami.app.core.model.AppPreferences
import LasTrack.duxtami.app.core.model.ListPreviewMode
import LasTrack.duxtami.app.core.model.MapProviderId
import LasTrack.duxtami.app.core.model.NavBarStyle
import LasTrack.duxtami.app.core.model.PlaceCategory
import LasTrack.duxtami.app.core.model.PreferencesRepository
import LasTrack.duxtami.app.core.model.RouteColorMode
import LasTrack.duxtami.app.core.model.RouteLineStyle
import LasTrack.duxtami.app.core.model.RouteLineWidth
import LasTrack.duxtami.app.core.model.RouteSortOrder
import LasTrack.duxtami.app.core.model.SavedPlace
import LasTrack.duxtami.app.core.model.SavedPlacesRepository
import LasTrack.duxtami.app.core.model.SourceFormat
import LasTrack.duxtami.app.core.model.ThemeMode
import LasTrack.duxtami.app.core.model.EndMarkerStyle
import LasTrack.duxtami.app.core.model.ParkingMarkerStyle
import LasTrack.duxtami.app.core.model.StartMarkerStyle
import LasTrack.duxtami.app.core.model.WaypointMarkerStyle
import LasTrack.duxtami.app.ui.common.RouteImageStore
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton

data class BackupArchiveResult(
    val placesCount: Int,
    val routesCount: Int,
    val imagesCount: Int,
    val file: File,
    val fileName: String,
    val sizeBytes: Long,
)

data class RestoreResult(
    val placesRestored: Int,
    val routesRestored: Int = 0,
    val imagesRestored: Int = 0,
    val message: String,
)

/**
 * Full portable ZIP backup & restore (v2) containing:
 * - `manifest.json`: saved places (including customLabel, reminder, image filename), full route metadata & stats,
 *   and non-secret UI/map preferences (API keys are intentionally excluded).
 * - `routes/<id>/{original.<ext>, coordinates.ltk, modified.gpx}`
 * - `route_images/<file>` and `place_images/<file>`
 *
 * Also supports restoring legacy JSON (v1) backups with strict validation.
 */
@Singleton
class BackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val savedPlacesRepository: SavedPlacesRepository,
    private val routeDao: RouteDao,
    private val routeStorage: RouteStorage,
    private val preferencesRepository: PreferencesRepository,
) {
    companion object {
        private const val MANIFEST_ENTRY = "manifest.json"
        private const val MAX_JSON_BYTES = 16L * 1024L * 1024L
        private const val MAX_ZIP_ENTRIES = 10_000
        private const val MAX_ZIP_UNCOMPRESSED_BYTES = 512L * 1024L * 1024L
        private const val MAX_LOCAL_AUTO_BACKUPS = 3
    }

    suspend fun createBackupArchive(targetDir: File = File(context.cacheDir, "backups")): BackupArchiveResult =
        withContext(Dispatchers.IO) {
            targetDir.mkdirs()
            val places = savedPlacesRepository.observeAll().first()
            val routes = routeDao.observeAll().first()
            val prefs = preferencesRepository.preferences.first()

            val timeFormatted = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val fileName = "LastTrack_Backup_$timeFormatted.zip"
            val outFile = File(targetDir, fileName)
            val tmpFile = File(targetDir, "$fileName.tmp")
            var imagesIncluded = 0

            try {
                ZipOutputStream(BufferedOutputStream(FileOutputStream(tmpFile), 64 * 1024)).use { zip ->
                    val writtenEntries = HashSet<String>()

                    val placesArray = JSONArray()
                    places.forEach { p ->
                        val imageFile = p.imagePath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
                        val safeImageName = imageFile?.name?.let(::sanitizeEntrySegment)
                        if (imageFile != null && safeImageName != null) {
                            val entryPath = "place_images/$safeImageName"
                            if (writtenEntries.add(entryPath)) {
                                addFileEntry(zip, entryPath, imageFile)
                                imagesIncluded++
                            }
                        }
                        placesArray.put(
                            JSONObject().apply {
                                put("id", p.id)
                                put("name", p.name)
                                put("latitude", p.latitude)
                                put("longitude", p.longitude)
                                put("category", p.category.name)
                                p.customLabel?.let { put("customLabel", it) }
                                p.description?.let { put("description", it) }
                                put("isReminderActive", p.isReminderActive)
                                p.reminderNote?.let { put("reminderNote", it) }
                                put("createdAt", p.createdAt)
                                p.iconKey?.let { put("iconKey", it) }
                                p.iconColor?.let { put("iconColor", it) }
                                put("showOnMap", p.showOnMap)
                                safeImageName?.let { put("imageFile", it) }
                            }
                        )
                    }

                    val routesArray = JSONArray()
                    routes.forEach { r ->
                        val safeId = sanitizeRouteId(r.id) ?: return@forEach
                        val format = SourceFormat.entries.firstOrNull { it.name == r.format } ?: SourceFormat.GPX
                        val originalFile = File(r.originalPath).takeIf { it.exists() }
                        val coordsFile = File(r.coordinatesPath).takeIf { it.exists() }
                        val modifiedFile = routeStorage.modifiedGpxFile(safeId).takeIf { it.exists() }
                        val coverFile = RouteImageStore.imageFile(context, safeId).takeIf { it.exists() && it.length() > 0L }

                        val origEntryName = originalFile?.let { "routes/$safeId/original.${format.extension}" }
                        val coordsEntryName = coordsFile?.let { "routes/$safeId/coordinates.ltk" }
                        val modEntryName = modifiedFile?.let { "routes/$safeId/modified.gpx" }
                        val coverEntryName = coverFile?.let { "route_images/$safeId.jpg" }

                        if (originalFile != null && origEntryName != null && writtenEntries.add(origEntryName)) {
                            addFileEntry(zip, origEntryName, originalFile)
                        }
                        if (coordsFile != null && coordsEntryName != null && writtenEntries.add(coordsEntryName)) {
                            addFileEntry(zip, coordsEntryName, coordsFile)
                        }
                        if (modifiedFile != null && modEntryName != null && writtenEntries.add(modEntryName)) {
                            addFileEntry(zip, modEntryName, modifiedFile)
                        }
                        if (coverFile != null && coverEntryName != null && writtenEntries.add(coverEntryName)) {
                            addFileEntry(zip, coverEntryName, coverFile)
                            imagesIncluded++
                        }

                        routesArray.put(
                            JSONObject().apply {
                                put("id", safeId)
                                put("name", r.name)
                                put("fileName", r.fileName)
                                put("format", format.name)
                                put("fileSizeBytes", r.fileSizeBytes)
                                put("distanceMeters", r.distanceMeters)
                                r.durationMillis?.let { put("durationMillis", it) }
                                r.elevationGainMeters?.let { put("elevationGainMeters", it) }
                                r.elevationLossMeters?.let { put("elevationLossMeters", it) }
                                r.maxElevationMeters?.let { put("maxElevationMeters", it) }
                                r.minElevationMeters?.let { put("minElevationMeters", it) }
                                r.averageSpeedMps?.let { put("averageSpeedMps", it) }
                                put("pointCount", r.pointCount)
                                put("segmentCount", r.segmentCount)
                                put("waypointCount", r.waypointCount)
                                r.description?.let { put("description", it) }
                                put("importedAt", r.importedAt)
                                origEntryName?.let { put("originalEntry", it) }
                                coordsEntryName?.let { put("coordinatesEntry", it) }
                                modEntryName?.let { put("modifiedEntry", it) }
                                coverEntryName?.let { put("imageEntry", it) }
                            }
                        )
                    }

                    val manifest = JSONObject().apply {
                        put("version", 2)
                        put("appName", "LastTrack")
                        put("timestamp", System.currentTimeMillis())
                        put("savedPlaces", placesArray)
                        put("routes", routesArray)
                        put("preferences", encodeSafePreferences(prefs))
                    }

                    zip.putNextEntry(ZipEntry(MANIFEST_ENTRY))
                    zip.write(manifest.toString(2).toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                }

                if (!tmpFile.renameTo(outFile)) {
                    tmpFile.copyTo(outFile, overwrite = true)
                    tmpFile.delete()
                }
                BackupArchiveResult(
                    placesCount = places.size,
                    routesCount = routes.size,
                    imagesCount = imagesIncluded,
                    file = outFile,
                    fileName = fileName,
                    sizeBytes = outFile.length(),
                )
            } catch (e: Exception) {
                runCatching { tmpFile.delete() }
                runCatching { outFile.delete() }
                throw e
            }
        }

    suspend fun writeArchiveToUri(archive: BackupArchiveResult, destinationUri: Uri): Boolean =
        withContext(Dispatchers.IO) {
            try {
                val out = context.contentResolver.openOutputStream(destinationUri, "wt") ?: return@withContext false
                out.use { dst ->
                    FileInputStream(archive.file).use { src ->
                        src.copyTo(dst, bufferSize = 64 * 1024)
                    }
                }
                true
            } catch (_: Exception) {
                false
            }
        }

    suspend fun runAutoBackup(): Boolean = withContext(Dispatchers.IO) {
        val prefs = preferencesRepository.preferences.first()
        val localDir = File(context.filesDir, "backups").also { it.mkdirs() }
        val archive = runCatching { createBackupArchive(localDir) }.getOrNull() ?: return@withContext false

        // Keep only the most recent rolling backups locally.
        val existing = localDir.listFiles { f -> f.isFile && f.name.endsWith(".zip") }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()
        existing.drop(MAX_LOCAL_AUTO_BACKUPS).forEach { runCatching { it.delete() } }

        // Mirror to the user's chosen SAF folder (e.g., Google Drive / Downloads) if configured.
        val treeUriStr = prefs.autoBackupTreeUri
        if (treeUriStr.isNotBlank()) {
            val copied = runCatching { copyArchiveToTreeUri(archive.file, Uri.parse(treeUriStr), archive.fileName) }
                .getOrDefault(false)
            if (!copied) {
                preferencesRepository.update { it.copy(lastAutoBackupAt = System.currentTimeMillis()) }
                return@withContext true
            }
        }

        preferencesRepository.update { it.copy(lastAutoBackupAt = System.currentTimeMillis()) }
        true
    }

    private fun copyArchiveToTreeUri(sourceFile: File, treeUri: Uri, displayName: String): Boolean {
        val parentDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
        val targetUri = DocumentsContract.createDocument(
            context.contentResolver,
            parentUri,
            "application/zip",
            displayName,
        ) ?: return false
        val out = context.contentResolver.openOutputStream(targetUri, "wt") ?: return false
        out.use { dst ->
            FileInputStream(sourceFile).use { src -> src.copyTo(dst, bufferSize = 64 * 1024) }
        }
        return true
    }

    suspend fun restoreFromUri(uri: Uri): RestoreResult = withContext(Dispatchers.IO) {
        val head = ByteArray(4)
        val bytesRead = runCatching {
            context.contentResolver.openInputStream(uri)?.use { it.read(head) } ?: -1
        }.getOrDefault(-1)
        if (bytesRead <= 0) {
            return@withContext RestoreResult(0, 0, 0, "Unable to read backup file")
        }
        val isZip = bytesRead >= 2 && head[0] == 'P'.code.toByte() && head[1] == 'K'.code.toByte()
        if (isZip) {
            restoreFromZipUri(uri)
        } else {
            restoreFromJsonUri(uri)
        }
    }

    private suspend fun restoreFromZipUri(uri: Uri): RestoreResult {
        val workDir = File(context.cacheDir, "restore-${UUID.randomUUID()}").also { it.mkdirs() }
        try {
            val workRoot = workDir.canonicalPath + File.separator
            val input = context.contentResolver.openInputStream(uri)
                ?: return RestoreResult(0, 0, 0, "Unable to open backup archive")

            var entriesCount = 0
            var totalInflated = 0L
            input.use { raw ->
                ZipInputStream(BufferedInputStream(raw, 64 * 1024)).use { zis ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val entry = zis.nextEntry ?: break
                        entriesCount++
                        if (entriesCount > MAX_ZIP_ENTRIES) {
                            return RestoreResult(0, 0, 0, "Backup archive has too many entries")
                        }
                        if (entry.isDirectory) {
                            zis.closeEntry()
                            continue
                        }
                        val name = entry.name
                        if (!isSafeEntryPath(name)) {
                            zis.closeEntry()
                            return RestoreResult(0, 0, 0, "Backup archive rejected (unsafe entry path)")
                        }
                        val outFile = File(workDir, name)
                        if (!outFile.canonicalPath.startsWith(workRoot)) {
                            zis.closeEntry()
                            return RestoreResult(0, 0, 0, "Backup archive rejected (path traversal)")
                        }
                        outFile.parentFile?.mkdirs()
                        FileOutputStream(outFile).use { fos ->
                            while (true) {
                                val read = zis.read(buffer)
                                if (read <= 0) break
                                totalInflated += read
                                if (totalInflated > MAX_ZIP_UNCOMPRESSED_BYTES) {
                                    zis.closeEntry()
                                    return RestoreResult(0, 0, 0, "Backup archive exceeds maximum safe size")
                                }
                                fos.write(buffer, 0, read)
                            }
                        }
                        zis.closeEntry()
                    }
                }
            }

            val manifestFile = File(workDir, MANIFEST_ENTRY)
            if (!manifestFile.exists() || manifestFile.length() > MAX_JSON_BYTES) {
                return RestoreResult(0, 0, 0, "Invalid backup archive (manifest missing or too large)")
            }
            val root = runCatching { JSONObject(manifestFile.readText(Charsets.UTF_8)) }.getOrNull()
                ?: return RestoreResult(0, 0, 0, "Invalid backup manifest JSON")

            var restoredImages = 0
            val placeImagesDir = File(context.filesDir, "place_images").also { it.mkdirs() }
            val placesRestored = restorePlacesArray(root.optJSONArray("savedPlaces")) { imageFileName ->
                val src = File(workDir, "place_images/$imageFileName")
                if (src.exists() && src.length() > 0L) {
                    val dest = File(placeImagesDir, sanitizeEntrySegment(imageFileName) ?: return@restorePlacesArray null)
                    src.copyTo(dest, overwrite = true)
                    restoredImages++
                    dest.absolutePath
                } else {
                    null
                }
            }

            val routesRestored = restoreRoutesArray(root.optJSONArray("routes"), workDir) {
                restoredImages++
            }

            root.optJSONObject("preferences")?.let { prefObj ->
                restoreSafePreferences(prefObj)
            }

            val msg = buildString {
                append("Restored $placesRestored places, $routesRestored routes")
                if (restoredImages > 0) append(", $restoredImages images")
            }
            return RestoreResult(placesRestored, routesRestored, restoredImages, msg)
        } catch (_: Exception) {
            return RestoreResult(0, 0, 0, "Failed to restore backup archive")
        } finally {
            runCatching { workDir.deleteRecursively() }
        }
    }

    suspend fun restoreFromJsonUri(uri: Uri): RestoreResult = withContext(Dispatchers.IO) {
        val jsonText = try {
            val input = context.contentResolver.openInputStream(uri)
                ?: return@withContext RestoreResult(0, 0, 0, "Unable to read backup file")
            input.use { stream -> readCappedText(stream, MAX_JSON_BYTES) }
                ?: return@withContext RestoreResult(0, 0, 0, "Backup JSON file is too large")
        } catch (_: Exception) {
            return@withContext RestoreResult(0, 0, 0, "Unable to read backup file")
        }

        val root = runCatching { JSONObject(jsonText) }.getOrNull()
            ?: return@withContext RestoreResult(0, 0, 0, "Invalid backup file format")

        val placesArray = if (root.has("savedPlaces") && !root.isNull("savedPlaces")) {
            root.optJSONArray("savedPlaces")
                ?: return@withContext RestoreResult(0, 0, 0, "Invalid savedPlaces format in backup")
        } else {
            return@withContext RestoreResult(0, 0, 0, "Backup contains no saved places")
        }

        val restoredPlaces = restorePlacesArray(placesArray) { null }
        val routesNotice = if (root.optJSONArray("routes")?.length() ?: 0 > 0) {
            " (legacy JSON backups do not include route files)"
        } else {
            ""
        }
        RestoreResult(
            placesRestored = restoredPlaces,
            routesRestored = 0,
            imagesRestored = 0,
            message = "Restored $restoredPlaces saved places$routesNotice",
        )
    }

    private suspend fun restorePlacesArray(
        placesArray: JSONArray?,
        resolveImage: (fileName: String) -> String?,
    ): Int {
        if (placesArray == null) return 0
        var count = 0
        for (i in 0 until placesArray.length()) {
            val obj = placesArray.optJSONObject(i) ?: continue
            val lat = obj.optDouble("latitude", Double.NaN)
            val lon = obj.optDouble("longitude", Double.NaN)
            if (!lat.isFinite() || !lon.isFinite() || lat !in -90.0..90.0 || lon !in -180.0..180.0) continue

            val id = obj.nullableString("id")?.ifBlank { null } ?: UUID.randomUUID().toString()
            val existing = savedPlacesRepository.get(id)
            val name = obj.nullableString("name")?.ifBlank { null } ?: "Restored Place"
            val category = PlaceCategory.fromString(obj.nullableString("category"))
            val customLabel = obj.nullableString("customLabel")?.ifBlank { null }
            val description = obj.nullableString("description")?.ifBlank { null }
            val reminderNote = obj.nullableString("reminderNote")?.ifBlank { null } ?: existing?.reminderNote
            val isReminderActive = if (obj.has("isReminderActive") && !obj.isNull("isReminderActive")) {
                obj.optBoolean("isReminderActive", false)
            } else {
                existing?.isReminderActive ?: false
            }
            val createdAt = obj.optLong("createdAt", System.currentTimeMillis()).takeIf { it > 0L }
                ?: System.currentTimeMillis()
            val iconKey = obj.nullableString("iconKey")?.ifBlank { null }
            val iconColor = if (obj.has("iconColor") && !obj.isNull("iconColor")) obj.optInt("iconColor") else null
            val showOnMap = obj.optBoolean("showOnMap", true)
            val restoredImagePath = obj.nullableString("imageFile")
                ?.let(::sanitizeEntrySegment)
                ?.let(resolveImage)
                ?: existing?.imagePath

            savedPlacesRepository.savePlace(
                SavedPlace(
                    id = id,
                    name = name,
                    latitude = lat,
                    longitude = lon,
                    category = category,
                    customLabel = customLabel,
                    description = description,
                    imagePath = restoredImagePath,
                    isReminderActive = isReminderActive,
                    reminderNote = reminderNote,
                    createdAt = createdAt,
                    iconKey = iconKey,
                    iconColor = iconColor,
                    showOnMap = showOnMap,
                )
            )
            count++
        }
        return count
    }

    private suspend fun restoreRoutesArray(
        routesArray: JSONArray?,
        workDir: File,
        onImageRestored: () -> Unit,
    ): Int {
        if (routesArray == null) return 0
        var count = 0
        for (i in 0 until routesArray.length()) {
            val obj = routesArray.optJSONObject(i) ?: continue
            val safeId = sanitizeRouteId(obj.nullableString("id")) ?: continue
            val origEntry = obj.nullableString("originalEntry") ?: continue
            val coordsEntry = obj.nullableString("coordinatesEntry") ?: continue
            if (!isSafeEntryPath(origEntry) || !isSafeEntryPath(coordsEntry)) continue

            val srcOrig = File(workDir, origEntry)
            val srcCoords = File(workDir, coordsEntry)
            if (!srcOrig.exists() || !srcCoords.exists()) continue

            val format = SourceFormat.entries.firstOrNull { it.name == obj.nullableString("format") } ?: SourceFormat.GPX
            val dir = routeStorage.routeDir(safeId).also { it.mkdirs() }
            val destOrig = routeStorage.originalFile(safeId, format)
            val destCoords = routeStorage.coordinatesFile(safeId)

            runCatching {
                srcOrig.copyTo(destOrig, overwrite = true)
                srcCoords.copyTo(destCoords, overwrite = true)
                obj.nullableString("modifiedEntry")?.takeIf(::isSafeEntryPath)?.let { modEntry ->
                    val srcMod = File(workDir, modEntry)
                    if (srcMod.exists()) srcMod.copyTo(routeStorage.modifiedGpxFile(safeId), overwrite = true)
                }
                obj.nullableString("imageEntry")?.takeIf(::isSafeEntryPath)?.let { imgEntry ->
                    val srcImg = File(workDir, imgEntry)
                    if (srcImg.exists() && srcImg.length() > 0L) {
                        srcImg.copyTo(RouteImageStore.imageFile(context, safeId), overwrite = true)
                        RouteImageStore.notifyChanged()
                        onImageRestored()
                    }
                }
                check(dir.exists())
                val entity = RouteEntity(
                    id = safeId,
                    name = obj.nullableString("name")?.ifBlank { null } ?: "Restored Route",
                    fileName = obj.nullableString("fileName")?.ifBlank { null } ?: destOrig.name,
                    format = format.name,
                    fileSizeBytes = obj.optLong("fileSizeBytes", destOrig.length()).coerceAtLeast(0L),
                    distanceMeters = obj.optDouble("distanceMeters", 0.0).takeIf { it.isFinite() && it >= 0.0 } ?: 0.0,
                    durationMillis = obj.nullableLong("durationMillis"),
                    elevationGainMeters = obj.nullableDouble("elevationGainMeters"),
                    elevationLossMeters = obj.nullableDouble("elevationLossMeters"),
                    maxElevationMeters = obj.nullableDouble("maxElevationMeters"),
                    minElevationMeters = obj.nullableDouble("minElevationMeters"),
                    averageSpeedMps = obj.nullableDouble("averageSpeedMps"),
                    pointCount = obj.optInt("pointCount", 0).coerceAtLeast(0),
                    segmentCount = obj.optInt("segmentCount", 0).coerceAtLeast(0),
                    waypointCount = obj.optInt("waypointCount", 0).coerceAtLeast(0),
                    description = obj.nullableString("description"),
                    importedAt = obj.optLong("importedAt", System.currentTimeMillis()).takeIf { it > 0L }
                        ?: System.currentTimeMillis(),
                    coordinatesPath = destCoords.absolutePath,
                    originalPath = destOrig.absolutePath,
                )
                routeDao.insert(entity)
                count++
            }
        }
        return count
    }

    private fun encodeSafePreferences(prefs: AppPreferences): JSONObject = JSONObject().apply {
        put("themeMode", prefs.themeMode.name)
        put("navBarStyle", prefs.navBarStyle.name)
        put("dynamicColor", prefs.dynamicColor)
        put("amoled", prefs.amoled)
        put("mapProvider", prefs.mapProvider.name)
        put("basemapId", prefs.basemapId)
        put("providerBasemaps", JSONObject().apply {
            prefs.providerBasemaps.forEach { (k, v) -> put(k.name, v) }
        })
        put("showMapPlaces", prefs.showMapPlaces)
        put("showLiveTrains", prefs.showLiveTrains)
        put("autoFitRoute", prefs.autoFitRoute)
        put("showStartEndMarkers", prefs.showStartEndMarkers)
        put("showWaypoints", prefs.showWaypoints)
        put("showCompass", prefs.showCompass)
        put("showScale", prefs.showScale)
        put("routeLineWidth", prefs.routeLineWidth.name)
        put("routeLineStyle", prefs.routeLineStyle.name)
        put("routeColorMode", prefs.routeColorMode.name)
        put("routeLineColor", prefs.routeLineColor)
        put("parkingMarkerStyle", prefs.parkingMarkerStyle.name)
        put("startMarkerStyle", prefs.startMarkerStyle.name)
        put("endMarkerStyle", prefs.endMarkerStyle.name)
        put("waypointMarkerStyle", prefs.waypointMarkerStyle.name)
        put("placePreviewMode", prefs.placePreviewMode.name)
        put("hiddenPlaceCategories", JSONArray(prefs.hiddenPlaceCategories.toList()))
        put("customPlaceChips", JSONArray(prefs.customPlaceChips.toList()))
        put("autoOpenImported", prefs.autoOpenImported)
        put("routeSortOrder", prefs.routeSortOrder.name)
    }

    private suspend fun restoreSafePreferences(obj: JSONObject) {
        preferencesRepository.update { current ->
            val hiddenCats = obj.optJSONArray("hiddenPlaceCategories")?.toStringSet() ?: current.hiddenPlaceCategories
            val customChips = obj.optJSONArray("customPlaceChips")?.toStringSet() ?: current.customPlaceChips
            val providerMaps = obj.optJSONObject("providerBasemaps")?.let { mapObj ->
                buildMap {
                    MapProviderId.entries.forEach { id ->
                        mapObj.nullableString(id.name)?.ifBlank { null }?.let { put(id, it) }
                    }
                }
            } ?: current.providerBasemaps
            current.copy(
                themeMode = enumOrDefault(obj.nullableString("themeMode"), current.themeMode),
                navBarStyle = enumOrDefault(obj.nullableString("navBarStyle"), current.navBarStyle),
                dynamicColor = obj.optBoolean("dynamicColor", current.dynamicColor),
                amoled = obj.optBoolean("amoled", current.amoled),
                mapProvider = enumOrDefault(obj.nullableString("mapProvider"), current.mapProvider),
                basemapId = obj.nullableString("basemapId")?.ifBlank { null } ?: current.basemapId,
                providerBasemaps = providerMaps,
                showMapPlaces = obj.optBoolean("showMapPlaces", current.showMapPlaces),
                showLiveTrains = obj.optBoolean("showLiveTrains", current.showLiveTrains),
                autoFitRoute = obj.optBoolean("autoFitRoute", current.autoFitRoute),
                showStartEndMarkers = obj.optBoolean("showStartEndMarkers", current.showStartEndMarkers),
                showWaypoints = obj.optBoolean("showWaypoints", current.showWaypoints),
                showCompass = obj.optBoolean("showCompass", current.showCompass),
                showScale = obj.optBoolean("showScale", current.showScale),
                routeLineWidth = enumOrDefault(obj.nullableString("routeLineWidth"), current.routeLineWidth),
                routeLineStyle = enumOrDefault(obj.nullableString("routeLineStyle"), current.routeLineStyle),
                routeColorMode = enumOrDefault(obj.nullableString("routeColorMode"), current.routeColorMode),
                routeLineColor = if (obj.has("routeLineColor") && !obj.isNull("routeLineColor")) {
                    obj.optInt("routeLineColor", current.routeLineColor)
                } else {
                    current.routeLineColor
                },
                parkingMarkerStyle = enumOrDefault(obj.nullableString("parkingMarkerStyle"), current.parkingMarkerStyle),
                startMarkerStyle = enumOrDefault(obj.nullableString("startMarkerStyle"), current.startMarkerStyle),
                endMarkerStyle = enumOrDefault(obj.nullableString("endMarkerStyle"), current.endMarkerStyle),
                waypointMarkerStyle = enumOrDefault(obj.nullableString("waypointMarkerStyle"), current.waypointMarkerStyle),
                placePreviewMode = enumOrDefault(obj.nullableString("placePreviewMode"), current.placePreviewMode),
                hiddenPlaceCategories = hiddenCats,
                customPlaceChips = customChips,
                autoOpenImported = obj.optBoolean("autoOpenImported", current.autoOpenImported),
                routeSortOrder = enumOrDefault(obj.nullableString("routeSortOrder"), current.routeSortOrder),
            )
        }
    }

    private fun addFileEntry(zip: ZipOutputStream, entryName: String, file: File) {
        zip.putNextEntry(ZipEntry(entryName))
        BufferedInputStream(FileInputStream(file), 32 * 1024).use { src ->
            src.copyTo(zip, bufferSize = 32 * 1024)
        }
        zip.closeEntry()
    }

    private fun readCappedText(stream: java.io.InputStream, maxBytes: Long): String? {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0L
        while (true) {
            val read = stream.read(buf)
            if (read <= 0) break
            total += read
            if (total > maxBytes) return null
            out.write(buf, 0, read)
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private fun isSafeEntryPath(name: String): Boolean {
        if (name.isBlank() || name.startsWith("/") || name.contains('\\') || name.contains('\u0000')) return false
        if (Regex("^[A-Za-z]:").containsMatchIn(name)) return false
        return name.split('/').none { it == ".." || it.isEmpty() }
    }

    private fun sanitizeEntrySegment(name: String?): String? {
        if (name.isNullOrBlank()) return null
        val cleaned = File(name).name.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return cleaned.takeIf { it.isNotBlank() && it != "." && it != ".." }
    }

    private fun sanitizeRouteId(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        return raw.takeIf { it.all { ch -> ch.isLetterOrDigit() || ch == '-' } }
    }

    private fun JSONObject.nullableString(key: String): String? =
        if (!has(key) || isNull(key)) null else opt(key)?.toString()

    private fun JSONObject.nullableLong(key: String): Long? =
        if (!has(key) || isNull(key)) null else optLong(key)

    private fun JSONObject.nullableDouble(key: String): Double? =
        if (!has(key) || isNull(key)) null else optDouble(key).takeIf { it.isFinite() }

    private fun JSONArray.toStringSet(): Set<String> = buildSet {
        for (i in 0 until length()) {
            val value = optString(i).trim()
            if (value.isNotEmpty() && !isNull(i)) add(value)
        }
    }

    private inline fun <reified E : Enum<E>> enumOrDefault(name: String?, default: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: default
}

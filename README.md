# LastTrack

An Android app for importing, recording, storing and inspecting GPX, KML and KMZ routes.
Kotlin · Jetpack Compose · Material 3 / Material You · Hilt · Room · DataStore.

Routes and saved places are stored locally. Online maps include Google and ArcGIS raster layers,
an AMOLED OpenStreetMap style, and the native Mapbox Maps SDK. Live OpenStreetMap POIs, search
and detailed place cards work across providers. Recording filters stale fixes, poor accuracy,
duplicate locations, stationary drift and implausible jumps; pauses create separate GPX segments.

* Application ID / package: `LasTrack.duxtami.app`
* minSdk 26, compile/target SDK 35, Gradle Kotlin DSL, Java/Kotlin 17

## Build

Open the folder in a current Android Studio and sync (it downloads Gradle 8.9 from
`gradle/wrapper/gradle-wrapper.properties`; the wrapper JAR is not committed - run `gradle wrapper` once if you want
`./gradlew`). Run the `app` configuration, or:

```
./gradlew :app:assembleDebug
./gradlew test            # all JVM unit tests
```

Dependency versions are pinned in `gradle/libs.versions.toml`. They are deliberately conservative; bump them as you like.

## Architecture

```
:app            UI (Compose screens, ViewModels, navigation, theme) + Hilt wiring
:core:model     Pure Kotlin. GeoRoute/GeoSegment/GeoPoint/GeoWaypoint/RouteStats/SourceFormat,
                plus domain contracts: RouteRepository, PreferencesRepository, ImportProgress, RouteFilter
:core:parser    Pure Kotlin (JVM). RouteParser, GpxParser, KmlParser, KmzReader, SafeZipExtractor,
                RouteStatsCalculator, RouteBinaryCodec, FormatDetector
:core:data      Android library. Room, DataStore, file storage, RouteImporter, RouteRepositoryImpl
:core:map       Pure Kotlin. MapProvider, MapState, BasemapStyle, MapAvailability, MapProviderRegistry
:map:google     Google raster basemap definitions rendered with osmdroid
:map:arcgis     ArcGIS raster basemap definitions rendered with osmdroid
:app           Also contains OpenStreetMap and native Mapbox renderers
```

Dependency direction: `app -> data -> parser -> model`, `app -> map:* -> core:map -> model`.
`:core:model` knows nothing about Android, file formats or map SDKs. ViewModels call the `RouteRepository`
interface only; parsing lives in `:core:parser`; Room and files live in `:core:data`; Composables contain no
business logic.

### Import pipeline (`RouteImporter`, runs on `Dispatchers.IO`)

1. **Reading** - copy the picked file into app storage (size-capped at 512 MiB). This copy is kept as the original.
2. Format detection by content first (zip magic, `<gpx`, `<kml`), then by extension.
3. **Parsing** - streaming `XmlPullParser`; the XML is never fully in memory. Coordinates go into primitive
   `DoubleArray`s (`GeoSegment`), not per-point objects. Cancellation and progress are checked every 4096 points.
4. **Processing** - coordinates are written to a compact binary file (`RouteBinaryCodec`): ~8 bytes/point plus
   4 for elevation and 8 for timestamps only when present.
5. **Calculating Statistics**, 6. **Preparing** - metadata row inserted into Room.
7. **Completed** / **Failed(ImportError)**. On any failure or cancellation the partial files are deleted.

Progress is a `Flow<ImportProgress>`: Reading, Parsing, Processing, CalculatingStatistics, Preparing, Completed, Failed.

### Storage

`filesDir/routes/<id>/original.<ext>` (byte-for-byte original) and `coordinates.ltk` (binary coordinates).
Room (`routes` table) stores id, name, file name, format, file size, distance, duration, elevation stats, point /
segment / waypoint counts, import time and both file paths - never individual coordinates. Preferences live in
DataStore.

Export copies the original file, so nothing is lost; sharing copies it to `cache/share/` and exposes it through a
`FileProvider`.

### Statistics rules (never fabricated)

* Distance: haversine sum within segments (gaps between segments are not counted).
* If recorded tracks exist, planned GPX routes (`rte`) are ignored for statistics so a file that stores the same
  path twice is not double counted; routes-only files use the routes.
* Elevation gain/loss uses a 3 m hysteresis to suppress GPS noise (`RouteStatsCalculator.DEFAULT_ELEVATION_THRESHOLD_METERS`).
  Highest/lowest are exact.
* Duration: latest minus earliest timestamp per timestamped segment, summed. Average speed uses the same segments.
* Anything not computable from the file is `null` and is hidden in the UI, not shown as 0.
* KML altitude `0` on every point of a line is treated as "no elevation", since it is KML's placeholder value.

### KMZ safety (`SafeZipExtractor`)

Entry names containing `..` segments, absolute paths, backslashes, drive letters or NUL are rejected (zip slip).
Files are extracted only if they end in `.kml`, under random names inside a controlled cache directory (never the
entry name), with the canonical path re-checked. Limits: 5,000 entries, 512 MiB total inflated, 256 MiB per KML,
and a 200x compression-ratio check (after 16 MiB). Non-KML entries are inflated into the void and counted so a bomb
cannot hide there. Invalid/truncated archives and archives without a KML produce typed errors.

## Supported formats

| Format | Supported |
|---|---|
| GPX 1.0 / 1.1 | tracks, track segments, routes, waypoints, elevation, time |
| KML | Placemarks with Point, LineString (also in MultiGeometry), Google Earth `gx:Track`; Document/Folder names |
| KMZ | zip with `doc.kml` or any `.kml` (`doc.kml` preferred) |

Unsupported KML geometry (polygons, models, network links, overlays) is skipped, not fatal.

## Maps, sharing and recording

Home, Maps and Saved Places are the main navigation tabs. Settings persists the selected provider,
style and map controls. Saved places support custom icons, persistent marker colors and backups.
GPX/KML/KMZ files can be opened or shared into the app, including multiple shared attachments.
Shared Google Maps links resolve coordinates and can be inspected on the selected map or saved.

## Intentionally postponed

Offline region downloads, route editing, elevation charts, format conversion on export, and cloud sync.

## Satellite imagery
OpenStreetMap does not provide its own satellite photography. Its Satellite choices use EOX's independent Sentinel-2 cloudless 2024 Web Mercator tiles, with an optional transparent OSM-derived EOX label layer. EOX is provided as-is for non-commercial applications; the map shows attribution and links to [EOX Maps](https://maps.eox.at/) and [OSM contributors](https://www.openstreetmap.org/copyright). The imagery is a 10 m mosaic, not high-detail aerial photography; zooming in further does not add actual image detail. Labels are available from the EOX tile service through zoom 14, and LastTrack's existing OSM place overlays remain available at close zooms.

Mapbox uses its own native Satellite and Satellite Streets maps (the existing saved Satellite choice remains Satellite Streets). Rate limits no longer switch to ArcGIS imagery: retry the original provider or explicitly choose another provider.

## Mapbox and real 3D

Open **Settings → Mapbox & Studio** and enter your own public `pk.` access token.
Optionally enter a published `mapbox://styles/username/style-id` URI and select the Studio basemap.
The 3D control uses native camera pitch, DEM terrain and buildings with the Mapbox renderer.
Standard, Dark, Outdoors, Satellite and Satellite Streets styles are included. Mapbox requires network access
and a valid account token; it is not silently replaced with raster tiles when disconnected.

## GitHub builds

Pushes to `main` run model, parser, provider and app unit tests, then build the release APK on GitHub Actions.
Existing release signing secrets sign the APK and `apksigner` verifies it before artifact upload.
An optional `MAPBOX_ACCESS_TOKEN` repository secret can preconfigure a public token in the APK;
the in-app token field works without a build secret. No local Android build is required.

## Tests

* `:core:model` - search/filter logic, coordinate parsing and recording fix quality
* `:core:parser` - GPX, KML, gx:Track, KMZ extraction, invalid/empty/malformed files, zip slip, zip bombs, entry /
  size / ratio limits, distance, elevation, duration/speed, statistics, codec round-trip and corruption,
  120,000-point streaming + progress + cancellation
* `:core:map` - provider registry / basemap fallback
* `:app` - formatters

Parser tests use kxml2 on the JVM; on Android the platform pull parser is used.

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

Build APKs exclusively in GitHub Actions using `.github/workflows/build.yml`.
Push changes to `main`, or start **Build APK** from the repository's **Actions** tab.
To rebuild the current committed `main` version from the command line:

```sh
gh workflow run build.yml --repo duxtami/LastTrack --ref main
```

The workflow sets up JDK 17, Gradle 8.9 and Node.js 22, builds the bundled Explore
map from the pinned source and lockfile under `third_party/my-osm/`, runs native
and web tests, and assembles the release APK. Release signing uses repository
secrets. Download **LastTrack-Release-APK** from the completed run's artifacts; it
contains the APK, its SHA-256 checksum and the corresponding source archive.
Do not assemble or package APKs locally.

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
Apple Maps coordinate links and OpenStreetMap marker or map-view links also open offline, without
an account or an extra map SDK. Explicit markers take priority over the map camera; ambiguous
destinations are rejected instead of saving the wrong pin.

## Finding your way

* **Maps → Plan trip** selects a start and destination. Pick a recent or saved
  place, search, or use the map center. Tap either end of a journey leg to see
  that stop. Transitous receives your endpoints when you request an online
  plan. Availability varies. Earliest arrival sorts by arrival time. Comfort
  adds 15 minutes per change and 2 seconds per walking metre to the score,
  without changing the displayed times or claiming to know occupancy.
  [Transitous sources](https://transitous.org/sources/) and
  [OpenStreetMap attribution](https://www.openstreetmap.org/copyright).
* **Kolkata offline** uses an independent October 2026 community GTFS snapshot
  through 6 October 2027. Search for Behala Chowrasta and Salt Lake. The local
  planner searches up to two transfers within six hours on the selected service
  day. It uses a typical half-headway wait for frequency-based services. Walking
  gaps are straight-line estimates. Some stop coordinates and schedules are
  missing. Check official notices before travel.
* **Maps → Stops & roads** checks the map center for nearby public transport,
  traffic signals, parking, signed restrictions and public traffic offices.
  These are community map features, not a live feed of closures or personnel.
* Open a place and choose **Navigate from my location** to request a walking,
  cycling or car route from FOSSGIS. Turns and ETAs are estimates. A car
  profile cannot represent motorcycle restrictions. A temporary trip does
  not change the saved route. The alternative **Directions** action opens
  the selected pin in the bundled planner for voice guidance and advanced options.
* Choose **North up** for a flat view. Mapbox also offers **3D follow**,
  **Near** and **Far**. Drag to suspend follow. GPS accuracy and fix age are
  separate from camera interpolation. For saved paths, the optional network
  connection to the start requires consent. Route geometry is preserved.
* **Maps → layers → Offline maps** downloads a square around the center
  using Mapbox style packs and tile regions with the chosen zoom range.
  Select Wi-Fi only to require unmetered Wi-Fi. Choose the same style or
  use Open in the list. Keep the app running during download. This feature
  uses the existing public token and is subject to SDK and account limits.
  GPS capture works without data. Downloads do not supply offline road
  routing, train updates or global transit timetables.
* **Maps → Trains → select a service → I’m on this train** compares fresh phone
  GPS with station coordinates. The between-stop fraction is approximate.
  Leave this screen open for the proximity alert. Two recent accurate fixes
  within 650 m are required. No cell-tower database is used.

## Intentionally postponed

Native route editing and format conversion on export. Explore supports offline
map areas and its own optional server sync; its route calculation still needs a
connection.

## Explore: MY OSM

The **Maps → Explore layers** action opens MY OSM's actual React/MapLibre application locally,
including its original category symbols and menus. It is available without a
Mapbox token. It includes place search and details, category filtering, home/work
shortcuts, recent searches, opening hours, transit departures and journeys,
walking/cycling/driving directions, navigation with voice guidance, visit lists,
running history, offline area downloads, satellite/terrain/buildings, weather,
air quality, optional live layers, street photos and OpenStreetMap contributions.
Services retain their original coverage and optional key/account requirements.
The native bridge supplies app-private offline files, sensors, speech, media
controls and transit get-off alerts; Android grants the relevant permissions on
request. LastTrack's native Maps tab continues to provide its existing recording,
route replay, saved-place and Indian live-train features.

Choose **Settings → Appearance → Interface style** for Material You or the
iOS-inspired Liquid Glass treatment. The same choice updates Explore's surfaces,
colors and controls. Explore retains MY OSM's own local folders, trips, search
history, offline areas and optional service settings; native LastTrack routes and
Places use their existing storage. Back closes Explore's open panel before
returning to native navigation. The standalone MY OSM APK updater is disabled
inside LastTrack.

The complete imported application source, original licence and native plugin
sources are included under `third_party/my-osm/`; LastTrack-specific web
adaptations are isolated in `overrides/`. See `third_party/my-osm/README.md` for
the pinned revision, build procedure and redistribution details. GitHub build
artifacts include the corresponding repository source archive beside the APK.

## Journey replay and trains

Open a saved route and choose **Replay**, or use the play control on the map. Journey replay uses
the native Mapbox renderer with overhead, follow and orbit cameras, a seekable timeline, playback
speed controls and navigation, train, car, cycle and walking markers. Recorded timestamps preserve
the original timing when valid; routes without usable timing play as a visualization. Disconnected
track segments stay separate. Playback pauses while the app is in the background and does not
record a new GPS track. Mapbox needs your own public token in **Settings → Mapbox & Studio**.
The existing elevation profile remains available in route details.

Open **Search trains** below the Home filters. **Between stations** uses the date you board in
India and supports filtering both departure and arrival platforms when supplied. Check the station
codes: results may include nearby terminals, and platforms can change. **Number or name** uses
the date the train left its first station, which may be earlier than the boarding date.

**Live map** shows the network on Mapbox Satellite. Tap a train for its latest update and stops.
Choose **Track on live map** in a running train's details to see its route. While the map is visible,
the network refreshes about every five minutes and a running train's report about once a minute.
Movement between reports is an estimate, not continuous GPS. The detailed map uses route geometry
and expected arrival times when available. Missing or stale data does not create new movement.
Train information is provided by [Loko](https://loko.devh.in/)
under its [API terms](https://loko.devh.in/terms), with visible attribution on the train screens.
Third-party running information may be delayed or unavailable; confirm travel changes with the
railway.

The main **Maps** tab also shows live train reports across Mapbox and the raster providers. Tap a
train to inspect its latest report. Visible maps refresh reports about once a minute; movement
between reports is estimated, and stale reports stop moving. Turn the overlay on or off in
**Settings → Maps → Live moving trains**. The choice persists and is included in backups.

## Satellite imagery
OpenStreetMap does not supply satellite photos. Its independent Satellite / Aerial view uses [EOX Sentinel-2 cloudless 2024](https://maps.eox.at/) for regional context through zoom 13 (10 m mosaic, non-commercial use). At zoom 14–19 it shows [OpenAerialMap contributor imagery](https://docs.imagery.hotosm.org/usage/using-imagery/) over [OpenStreetMap streets](https://www.openstreetmap.org/copyright). High-resolution coverage is local. Where OpenAerialMap has no imagery, the attributed street map remains visible. Hybrid adds EOX labels through z14. The provider stays selected. No keys are borrowed from another provider.

Mapbox Satellite is the default for new installations. LastTrack remembers explicit provider and style choices. Native satellite styles skip lower-zoom prefetch. If Mapbox reports a rate limit, wait at least one minute before manually retrying. Check token or style permissions for authorization errors. The map stays on Mapbox. The provider's account limits and pricing still apply.

Mapbox shows loading progress and a retry action if a style stalls. Token setup accepts the bundled
public token when present, validates Studio URIs, and offers a show-token control. Cooldowns are
isolated by the full credential. A recovered map clears transient connection messages.

Liquid Glass captures the actual app background. On Mapbox it samples reduced-resolution native
map snapshots for the floating controls and navigation, while the screen is in the foreground.
Captures are bounded to four per second during camera movement and about one every 1.5 seconds
while stationary. Older Android versions and low-memory devices use readable tinted surfaces.

**Settings → Appearance → Interface style** switches between **Liquid Glass** and **Material**.
The choice applies to the bottom navigation and every floating map control, including location,
recording, parking, compass, 3D, replay, speedometer and zoom. The glass navigation uses a draggable
refractive selection lens with spring motion; Material uses solid controls.

## Route cards, parking and shared places

A saved route image takes precedence. Otherwise the Home card uses recorded geometry and an offline nearby city label when available. The city index is adapted from [GeoNames cities15000](https://download.geonames.org/export/dump/) under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/), retaining coordinates, population and name.

Parking uses existing Places rows and explicit parking marks made while recording are also stored as GPX waypoints. Dismissing the current reminder keeps the saved place and historical pins. Google Maps links can be shared as text or opened directly. LastTrack follows only allowlisted HTTPS map redirects and never reads the page HTML. For a named place without a pin, choose Save to Places to search by address and confirm a match. For an opaque ID or inaccessible short link, share the pin coordinates instead.

## Mapbox and real 3D

Open **Settings → Mapbox & Studio** and enter your own public `pk.` access token.
Optionally enter a published `mapbox://styles/username/style-id` URI and select the Studio basemap.
The 3D control uses native camera pitch, DEM terrain and buildings with the Mapbox renderer.
Terrain also works with the native Satellite and Satellite Streets styles when 3D is enabled.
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

Regression coverage also includes Home search and filters, Mapbox credentials/styles/cooldowns,
cross-map coordinate imports, train identity checks and stationary estimates for station-only reports.
Train details refresh running reports while visible; station fallback positions are always labeled
estimated and do not invent movement.

The offline cross-map import addition was informed by the user's starred GeoShare and VeloSpot
projects. Wayneedle and Loadstone were also reviewed for relevant trip and return-to-pin features.
The parser implementation is original and adds no new dependency.

Parser tests use kxml2 on the JVM; on Android the platform pull parser is used.

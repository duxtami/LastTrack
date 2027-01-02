# MY OSM in LastTrack

The Explore tab embeds the complete MY OSM map interface from upstream revision
`6999f7dbc2549a63dc541cbae2fca16dd8695446`, retaining its map symbols, menus,
search, place cards, routing, transit, visits, offline downloads, weather and
optional integrations. The original source and licence are in `upstream/`.
Capacitor App and Filesystem plugin sources are under `plugins/`, with their MIT
licences and pinned package metadata. Capacitor's Android runtime is a pinned
Maven dependency.

The web application runs locally inside LastTrack; it is not a remote website.
Network services still require connectivity and their own availability. Optional
service keys and OSM account sign-in are configured in Explore's existing menus.
Its saved folders, trips, history and downloaded areas use its own local storage;
LastTrack's native routes, Places and train overlays retain their native storage.
Offline downloads do not provide offline route calculation. Regional features
depend on coverage of the selected provider.

LastTrack changes are isolated in `overrides/` and the native Explore host. They
apply the selected Material You or iOS interface style, initialise the map over
India, and disable MY OSM's standalone APK updater inside LastTrack. No personal
API keys are bundled. MY OSM's existing Sources & licences menu remains intact.

Build assets with `node tools/build-my-osm.mjs` from the project root. The script
uses the committed lockfile, compiles TypeScript, builds the Android web target,
verifies that the MapLibre worker is packaged and that the service worker is not,
and generates `app/build/generated/myosm/public/`. Gradle invokes it before
building the app; Node.js 22.12 or newer and npm are required.

To restore the pinned upstream snapshot and native plugin sources, run
`node tools/sync-my-osm.mjs`. `--source /path/to/my-osm` can use a local checkout
containing the pinned commit. Native plugin downloads are SHA-512 verified.
The upstream source is GPL-3.0-or-later; retain its licence and provide the
corresponding source when redistributing that component.

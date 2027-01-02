# Third-party components

## MY OSM

Source: https://github.com/Gris-S/my-osm

Pinned revision: `6999f7dbc2549a63dc541cbae2fca16dd8695446`.
The imported source is licensed under GPL-3.0-or-later; the original licence
and application source are included in `third_party/my-osm/upstream/`.
LastTrack-specific web changes are in `third_party/my-osm/overrides/` and
`tools/build-my-osm.mjs`; the native host is in `feature/explore/`.
The embedded Sources & licences menu retains map, imagery, transport and
other service attribution. Their data licences and usage policies still apply.

## LastWave Cupertino interface

Source: https://github.com/Clash-Projects/LastWave-Native

Pinned revision: `d9d6b269cf4c5bd4dbc89d67c45c09665ce745d7`.
The iOS interface adaptation and Apple setting symbol follow the upstream
Cupertino icon treatment. Its GPL licence is in `third_party/lastwave-icons/`;
the retained Rapleify and Ionicons MIT notices are packaged under
`app/src/main/assets/licenses/`. The original XML vectors retain their names
under `app/src/main/res/drawable/ic_cupertino_*.xml`.

## Capacitor

The Android runtime is `com.capacitorjs:core:6.2.1`. Capacitor App 6.0.2 and
Filesystem 6.0.3 native plugin sources and MIT licences are preserved under
`third_party/my-osm/plugins/`. Source packages are pinned and SHA-512 verified
by `tools/sync-my-osm.mjs`. Other web dependencies retain their original
package metadata and exact versions in the imported npm lockfile.

The remaining LastTrack dependencies and data sources are listed in the app
About screen and `README.md`.

## LastWave floating tabs

The GPLv3 LastWave-Native revision 287d1996e281a7e0741f5c7848722fd401aaaa37
supplies LiquidBottomTabs, DampedDragAnimation, InteractiveHighlight and
ChromeCollapse. The LastTrack adaptation uses local icon, theme, gesture
and Kyant backdrop packages, compact mode and no music-player collapse.
See third_party/lastwave-icons/ for the licence and the included source archive.

## Calcutta Transport

app/src/main/assets/transit/kolkata.zip is the unmodified GTFS archive from
https://github.com/arkodeepg/calcutta-transport/tree/4f025eb221eb7d6e73726ea962a996df71454a25/gtfs
© Calcutta Transport and OpenStreetMap contributors, ODbL 1.0.
The archive contains LICENSE-DATA.txt, ATTRIBUTION.txt and attributions.txt.
The schedule is a community snapshot with estimated bus frequencies and
incomplete stop coverage. It is independent of the Transitous service.

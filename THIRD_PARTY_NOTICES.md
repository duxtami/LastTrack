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

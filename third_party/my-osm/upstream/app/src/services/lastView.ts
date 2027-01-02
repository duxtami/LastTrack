import type { LonLat } from "../types";

// ---------------------------------------------------------------------------
// La dernière vue de la carte, pour rouvrir l'application là où on l'a quittée.
// Clé `osm-local:*` dans `localStorage`, comme les autres réglages : elle ne
// quitte pas l'appareil.
// ---------------------------------------------------------------------------

const STORAGE_KEY = "osm-local:last-view";

export type MapViewpoint = LonLat & { zoom: number };

export function readLastView(): MapViewpoint | null {
  try {
    const { lon, lat, zoom } = JSON.parse(localStorage.getItem(STORAGE_KEY) ?? "{}") as Partial<MapViewpoint>;
    const valid = Number.isFinite(lon) && Number.isFinite(zoom) && Number.isFinite(lat) && Math.abs(lat as number) <= 90;
    return valid ? ({ lon, lat, zoom } as MapViewpoint) : null;
  } catch {
    return null; // stockage indisponible ou valeur abîmée : la vue d'ouverture
  }
}

export function saveLastView({ lon, lat, zoom }: MapViewpoint): void {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify({ lon, lat, zoom }));
  } catch {
    /* la carte s'ouvrira simplement sur la vue par défaut */
  }
}

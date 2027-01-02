import { useEffect, type RefObject } from "react";
import type { ExpressionSpecification, GeoJSONSource, Map as MLMap } from "maplibre-gl";
import { useLatest } from "../../hooks/useLatest";
import type { LonLat } from "../../types";
import { styleReady } from "./layers";

// ---------------------------------------------------------------------------
// Les traces que la carte dessine en plus de l'itinéraire : le fichier ouvert
// (GPX, KML, GeoJSON), les dossiers allumés, la course en cours.
//
// Chacune a **sa propre source**, mise à jour par `setData` — pas la prop
// `route`, dont chaque changement recadre la carte : un tracé de course qui
// s'allonge toutes les deux secondes ferait sauter la vue autant de fois.
// `setStyle` détruisant toutes les sources, elle est reposée après chaque
// changement de fond. C'était trois fois le même effet dans `MapView`, dont un
// seul avait reçu la correction du style pas encore prêt.
// ---------------------------------------------------------------------------

/** Le violet des fichiers ouverts : ni le bleu d'un itinéraire, ni l'orange d'une course. */
export const GEOFILE_COLOR = "#AF52DE";

export interface TraceStyle {
  source: string;
  line: string;
  /** Le liseré blanc dessous, trois pixels plus large ; absent pour les dossiers. */
  casing?: string;
  color: string | ExpressionSpecification;
  width: number;
  opacity?: number;
}

export const GEOFILE_TRACE: TraceStyle = { source: "geofile-source", casing: "geofile-casing", line: "geofile-layer", color: GEOFILE_COLOR, width: 4 };
/** À la couleur de chaque dossier. */
export const SAVED_TRACE: TraceStyle = { source: "saved-tracks-source", line: "saved-tracks-layer", color: ["get", "color"], width: 4, opacity: 0.85 };
/** Le tracé d'une course (`src/navigation/running/`), à la couleur qu'elle donne. */
export const runTrace = (color: string): TraceStyle => ({ source: "run-trace-source", casing: "run-trace-casing", line: "run-trace-layer", color, width: 5 });

/** Des traces, en une seule géométrie ; `properties` porte ce que le style lit (`color`). */
export function tracksFeature(tracks: LonLat[][], properties: GeoJSON.GeoJsonProperties = {}): GeoJSON.Feature {
  return {
    type: "Feature",
    properties,
    geometry: { type: "MultiLineString", coordinates: tracks.map((track) => track.map((p) => [p.lon, p.lat])) },
  };
}

/**
 * Pose la trace, la met à jour, ou la retire (`features` nul). Rend `false`
 * quand le style n'est pas encore prêt à la recevoir.
 */
export function applyTrace(map: MLMap, style: TraceStyle, features: GeoJSON.Feature[] | null): boolean {
  if (!features) {
    for (const id of [style.line, style.casing]) if (id && map.getLayer(id)) map.removeLayer(id);
    if (map.getSource(style.source)) map.removeSource(style.source);
    return true;
  }
  const data: GeoJSON.FeatureCollection = { type: "FeatureCollection", features };
  const source = map.getSource(style.source) as GeoJSONSource | undefined;
  if (source) {
    source.setData(data);
    return true;
  }
  if (!styleReady(map)) return false;
  map.addSource(style.source, { type: "geojson", data });
  const layout = { "line-cap": "round", "line-join": "round" } as const;
  if (style.casing) {
    map.addLayer({
      id: style.casing,
      type: "line",
      source: style.source,
      layout,
      paint: { "line-color": "#ffffff", "line-width": style.width + 3, "line-opacity": 0.85 },
    });
  }
  map.addLayer({
    id: style.line,
    type: "line",
    source: style.source,
    layout,
    paint: { "line-color": style.color, "line-width": style.width, "line-opacity": style.opacity ?? 1 },
  });
  return true;
}

/**
 * Garde une trace sur la carte : posée maintenant, reposée après chaque
 * changement de fond, et redemandée à l'accalmie quand le style n'était pas
 * prêt — `isStyleLoaded` reste faux tant que des tuiles arrivent, et un fichier
 * ouvert pendant le chargement n'était jamais dessiné.
 *
 * `features` doit garder son identité tant que rien n'a changé (`useMemo`).
 */
export function useTrace(mapRef: RefObject<MLMap | null>, style: TraceStyle, features: GeoJSON.Feature[] | null): void {
  const latest = useLatest({ style, features });
  useEffect(() => {
    const map = mapRef.current;
    if (!map) return;
    const apply = () => {
      if (!applyTrace(map, latest.current.style, latest.current.features)) map.once("idle", apply);
    };
    apply();
    map.on("style.load", apply);
    return () => {
      map.off("style.load", apply);
      map.off("idle", apply);
    };
  }, [mapRef, latest, features]);
}

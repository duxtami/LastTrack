import type { GeoJSONSource, Map as MLMap } from "maplibre-gl";
import { READ_BACK } from "../../utils/markerImage";
import { safeColor } from "../../utils/safe";

// ---------------------------------------------------------------------------
// Les lieux enregistrés et les points d'un fichier ouvert, dessinés par la carte.
//
// C'étaient des éléments HTML, un par lieu, que MapLibre replace un à un à
// chaque image d'un déplacement. Rien ne plafonne les points d'un fichier (un
// export de mille campings) : la carte ne suivait plus le doigt. Une couche
// coûte la même chose quel que soit leur nombre. Elle se repose après un
// changement de fond (`style.load`, dans `MapView`) : le style l'emporte avec lui.
// ---------------------------------------------------------------------------

export const SAVED_PINS_LAYER_ID = "saved-pins-layer";
const SOURCE_ID = "saved-pins-source";

/** Le galet, 34 × 44 comme `pinElement`, et la marge où tombe son ombre. */
const WIDTH = 34;
const HEIGHT = 44;
const MARGIN = 8;
const PIN = "M17 0C7.6 0 0 7.6 0 17c0 12.7 17 27 17 27s17-14.3 17-27C34 7.6 26.4 0 17 0z";

function pinImage(color: string, pixelRatio: number): ImageData {
  const canvas = document.createElement("canvas");
  canvas.width = Math.round((WIDTH + MARGIN * 2) * pixelRatio);
  canvas.height = Math.round((HEIGHT + MARGIN * 2) * pixelRatio);
  const ctx = canvas.getContext("2d", READ_BACK);
  if (!ctx) throw new Error("Canvas 2D indisponible");
  ctx.scale(pixelRatio, pixelRatio);
  ctx.translate(MARGIN, MARGIN);
  ctx.save();
  // L'ombre ne suit pas l'échelle du dessin : elle se compte en pixels de l'écran.
  ctx.shadowColor = "rgba(0, 0, 0, 0.35)";
  ctx.shadowBlur = 4 * pixelRatio;
  ctx.shadowOffsetY = 3 * pixelRatio;
  ctx.fillStyle = color;
  ctx.fill(new Path2D(PIN));
  ctx.restore();
  ctx.fillStyle = "#ffffff";
  ctx.beginPath();
  ctx.arc(17, 17, 6.5, 0, Math.PI * 2);
  ctx.fill();
  return ctx.getImageData(0, 0, canvas.width, canvas.height);
}

/** Pose les repères (ou les remplace), au-dessus de tout ce que la carte dessine. */
export function applySavedPins(map: MLMap, places: readonly { id: string; lon: number; lat: number; color: string }[]): void {
  const pixelRatio = Math.min(window.devicePixelRatio || 1, 3);
  const data: GeoJSON.FeatureCollection = {
    type: "FeatureCollection",
    features: places.map((place) => {
      // La couleur d'un dossier vient du stockage : elle est validée avant de nommer une image.
      const color = safeColor(place.color, "#FF3B30");
      const image = `saved-pin-${color}`;
      if (!map.hasImage(image)) map.addImage(image, pinImage(color, pixelRatio), { pixelRatio });
      return { type: "Feature", properties: { id: place.id, image }, geometry: { type: "Point", coordinates: [place.lon, place.lat] } };
    }),
  };
  const source = map.getSource(SOURCE_ID) as GeoJSONSource | undefined;
  if (source) source.setData(data);
  else {
    map.addSource(SOURCE_ID, { type: "geojson", data });
    map.addLayer({
      id: SAVED_PINS_LAYER_ID,
      type: "symbol",
      source: SOURCE_ID,
      layout: {
        "icon-image": ["get", "image"],
        // La pointe du galet sur le lieu : l'image porte une marge sous elle.
        "icon-anchor": "bottom",
        "icon-offset": [0, MARGIN],
        // Jamais masqués par un voisin ni par une étiquette : on les a posés soi-même.
        "icon-allow-overlap": true,
        "icon-ignore-placement": true,
      },
    });
  }
  map.moveLayer(SAVED_PINS_LAYER_ID);
}

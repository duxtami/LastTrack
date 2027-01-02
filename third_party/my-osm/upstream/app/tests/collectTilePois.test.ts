import { expect, it } from "vitest";
import type { Map as MLMap } from "maplibre-gl";
import { collectTilePois } from "../src/services/tilePois";

// Un lieu déjà lu dans les tuiles n'est pas reconverti à la lecture suivante
// (2 décembre 2026 : sa géométrie était redécodée à chaque déplacement).
it("reprend tel quel un lieu déjà lu, sans relire sa géométrie", () => {
  let decoded = 0;
  let rank = 3;
  const feature = (id: number, name: string, lon: number) => ({
    id,
    get properties() {
      return { name, class: "bakery", subclass: "bakery", rank };
    },
    get geometry() {
      decoded++;
      return { type: "Point", coordinates: [lon, 48.86] };
    },
  });
  // Identifiants de tuile : le dernier chiffre dit le type OSM (…1 = nœud).
  const features = [feature(11, "Maison Landemaine", 2.35), feature(21, "Du Pain et des Idées", 2.36)];
  const map = { getSource: () => ({}), querySourceFeatures: () => features } as unknown as MLMap;
  const options = { groups: ["foodshop" as const], showBusStops: true, bbox: [48, 2, 49, 3] as [number, number, number, number], limit: 100 };

  const first = collectTilePois(map, options);
  expect(first.map((place) => place.name).sort()).toEqual(["Du Pain et des Idées", "Maison Landemaine"]);
  expect(decoded).toBe(2);

  const second = collectTilePois(map, options);
  expect(decoded).toBe(2);
  expect(second.map((place) => place.id).sort()).toEqual(first.map((place) => place.id).sort());

  // Le rang dépend du zoom de la tuile lue : il suit la dernière lecture.
  rank = 1;
  const third = collectTilePois(map, options);
  expect(decoded).toBe(2);
  expect(third.map((place) => place.rank)).toEqual([1, 1]);
});

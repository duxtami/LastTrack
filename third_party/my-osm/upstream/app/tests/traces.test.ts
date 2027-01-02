import { describe, expect, it, vi } from "vitest";
import type { Map as MLMap } from "maplibre-gl";

// `layers.ts` charge MapLibre, qui veut un navigateur : seule `styleReady` sert ici.
vi.mock("../src/components/map/layers", () => ({ styleReady: (map: { ready: boolean }) => map.ready }));

import { applyTrace, GEOFILE_TRACE, SAVED_TRACE, tracksFeature } from "../src/components/map/traces";

function fakeMap(ready: boolean) {
  const layers: string[] = [];
  const sources = new Map<string, { setData: ReturnType<typeof vi.fn> }>();
  const map = {
    ready,
    getLayer: (id: string) => (layers.includes(id) ? {} : undefined),
    getSource: (id: string) => sources.get(id),
    addLayer: (layer: { id: string }) => layers.push(layer.id),
    addSource: (id: string) => sources.set(id, { setData: vi.fn() }),
    removeLayer: (id: string) => layers.splice(layers.indexOf(id), 1),
    removeSource: (id: string) => sources.delete(id),
  };
  return { map: map as unknown as MLMap, layers, sources };
}

const track = [tracksFeature([[{ lon: 2.3, lat: 48.8 }, { lon: 2.4, lat: 48.9 }]])];

describe("une trace sur sa propre source", () => {
  it("attend que le style soit prêt, et le dit", () => {
    const { map, layers, sources } = fakeMap(false);
    expect(applyTrace(map, GEOFILE_TRACE, track)).toBe(false);
    expect(layers).toEqual([]);
    expect(sources.size).toBe(0);
  });

  it("se pose, liseré dessous, puis se met à jour sans rien reposer", () => {
    const { map, layers, sources } = fakeMap(true);
    expect(applyTrace(map, GEOFILE_TRACE, track)).toBe(true);
    expect(layers).toEqual(["geofile-casing", "geofile-layer"]);
    expect(applyTrace(map, GEOFILE_TRACE, track)).toBe(true);
    expect(layers).toHaveLength(2);
    expect(sources.get("geofile-source")!.setData).toHaveBeenCalledTimes(1);
  });

  it("se retire en entier, avec ou sans liseré", () => {
    const { map, layers, sources } = fakeMap(true);
    applyTrace(map, GEOFILE_TRACE, track);
    applyTrace(map, SAVED_TRACE, track);
    expect(layers).toEqual(["geofile-casing", "geofile-layer", "saved-tracks-layer"]);
    applyTrace(map, GEOFILE_TRACE, null);
    applyTrace(map, SAVED_TRACE, null);
    expect(layers).toEqual([]);
    expect(sources.size).toBe(0);
  });
});

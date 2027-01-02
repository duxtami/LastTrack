import { afterEach, describe, expect, it, vi } from "vitest";
import type { Place } from "../src/types";
import { chainSites } from "../src/services/tilePois";
import { searchBrandPlaces } from "../src/services/overpass";

// « Afficher tous les … » (2 décembre 2026). Les coordonnées sont celles que le
// géocodeur a rendues ce jour-là.
const place = (name: string, group: Place["group"], lat: number, lon: number, id = `${name}/${lat},${lon}`): Place => ({ id, name, group, lat, lon });
const any = () => true;
const repeated = (places: Place[]) => [...chainSites(places, any)].filter(([, count]) => count >= 2).map(([name]) => name);

describe("ce qui se répète comme une enseigne", () => {
  it("un musée vu plusieurs fois n'en est pas une", () => {
    const orsay = [
      place("Musée d'Orsay", "culture", 48.8599, 2.3266),
      place("Musée d'Orsay", "culture", 48.8599, 2.3265),
      place("Musée d'Orsay", "transport", 48.8597, 2.3259), // la station de vélos à son nom
    ];
    expect(repeated(orsay)).toEqual([]);
  });

  it("ni des musées homonymes au bout du monde", () => {
    const army = [
      place("Musée de l'Armée", "culture", 48.857, 2.3119),
      place("Musée de l'Armée", "culture", 59.3348, 18.0803),
      place("Musée de l'Armée", "culture", 36.7418, 3.0705),
    ];
    expect(repeated(army)).toEqual([]);
  });

  it("ni un restaurant dessiné deux fois au même endroit", () => {
    const twice = [place("Le Petit Bistrot", "food", 48.8566, 2.3522, "node/1"), place("Le Petit Bistrot", "food", 48.85661, 2.35221, "way/2")];
    expect(repeated(twice)).toEqual([]);
  });

  it("une enseigne à deux adresses en est une, écrite de deux façons ou non", () => {
    const chain = [place("McDonald's", "food", 48.8566, 2.3522), place("Mcdonald's", "food", 48.8721, 2.3401)];
    expect(repeated(chain)).toEqual(["McDonald's"]);
  });

  it("une rue ou une adresse ne compte pas", () => {
    expect(repeated([place("Mcdonald's", null, 47.9, 2.7), place("Mcdonald's", null, 48.9, 2.3)])).toEqual([]);
  });
});

describe("afficher tous les lieux d'une catégorie", () => {
  afterEach(() => vi.unstubAllGlobals());

  it("cherche par étiquette, et garde les lieux quel que soit leur nom", async () => {
    let body = "";
    vi.stubGlobal("fetch", async (_url: string, init: { body: string }) => {
      body = init.body;
      return new Response(
        JSON.stringify({
          elements: [{ type: "node", id: 1, lat: 48.85, lon: 2.35, tags: { name: "Maison Landemaine", shop: "bakery" } }],
        }),
      );
    });
    const { places } = await searchBrandPlaces("boulangerie", [48.8, 2.3, 48.9, 2.4], undefined, { key: "shop", value: "bakery" });
    expect(body).toContain('nwr["shop"="bakery"]["name"]');
    expect(places.map((p) => p.name)).toEqual(["Maison Landemaine"]);
  });

  it("sans catégorie, cherche le nom — et lui seul", async () => {
    let body = "";
    vi.stubGlobal("fetch", async (_url: string, init: { body: string }) => {
      body = init.body;
      return new Response(
        JSON.stringify({
          elements: [
            { type: "node", id: 1, lat: 48.85, lon: 2.35, tags: { name: "Casino", shop: "supermarket" } },
            { type: "node", id: 2, lat: 48.86, lon: 2.36, tags: { name: "Casinotheque", shop: "books" } },
          ],
        }),
      );
    });
    const { places } = await searchBrandPlaces("Casino", [48.8, 2.3, 48.9, 2.4]);
    expect(body).toContain('nwr["name"~"^');
    expect(places.map((p) => p.name)).toEqual(["Casino"]);
  });
});

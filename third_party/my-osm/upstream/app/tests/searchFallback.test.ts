import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { CONFIG } from "../src/config";
import { searchPlacesDetailed } from "../src/services/geocode";

// 9 décembre 2026 : Photon mettait ~48 s par recherche, et la barre attendait
// d'autant — une adresse à Munich n'avait aucun repli (la BAN ne connaît que la
// France). Photon a désormais un délai, puis Nominatim prend le relais ; la
// touche Entrée va droit à Nominatim, et retombe sur le chemin habituel s'il échoue.

const MUNICH = { lon: 11.56, lat: 48.14 };
const nominatimAnswer = [
  {
    osm_type: "node",
    osm_id: 42,
    lat: "48.2000",
    lon: "11.5900",
    name: "",
    category: "place",
    type: "house",
    address: { house_number: "7", road: "Graslilienanger", postcode: "80937", city: "München" },
  },
];
const photonAnswer = {
  features: [{ geometry: { coordinates: [11.59, 48.2] }, properties: { osm_type: "N", osm_id: 1, name: "Photon" } }],
};

/** Un `fetch` qui répond selon l'hôte ; `hang` laisse un hôte sans réponse jusqu'à l'annulation. */
function network(handlers: Record<string, unknown | "hang" | "fail">) {
  const calls: string[] = [];
  const fetch = vi.fn((input: string | URL, init?: { signal?: AbortSignal }) => {
    const url = String(input);
    const host = new URL(url).host;
    calls.push(host);
    const answer = handlers[host];
    if (answer === "fail") return Promise.reject(new TypeError("Failed to fetch"));
    if (answer === "hang")
      return new Promise((_, reject) => init?.signal?.addEventListener("abort", () => reject(new DOMException("Délai", "TimeoutError"))));
    return Promise.resolve(new Response(JSON.stringify(answer ?? []), { status: 200, headers: { "Content-Type": "application/json" } }));
  });
  vi.stubGlobal("fetch", fetch);
  return calls;
}

describe("recherche — Photon trop lent, Nominatim en secours", () => {
  const saved = CONFIG.SEARCH_PHOTON_TIMEOUT_MS;
  beforeEach(() => {
    vi.stubGlobal("navigator", { onLine: true });
    vi.spyOn(console, "warn").mockImplementation(() => {});
    (CONFIG as { SEARCH_PHOTON_TIMEOUT_MS: number }).SEARCH_PHOTON_TIMEOUT_MS = 50;
  });
  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
    (CONFIG as { SEARCH_PHOTON_TIMEOUT_MS: number }).SEARCH_PHOTON_TIMEOUT_MS = saved;
  });

  it("abandonne Photon au délai et rend l'adresse de Nominatim", async () => {
    const calls = network({ "photon.komoot.io": "hang", "nominatim.openstreetmap.org": nominatimAnswer });
    const started = Date.now();
    const { places, degraded } = await searchPlacesDetailed("Graslilienanger 7, 80937 Munich", MUNICH);
    expect(Date.now() - started).toBeLessThan(2_500); // le délai, plus le tour de Nominatim (1 s au plus)
    expect(calls).toEqual(["photon.komoot.io", "nominatim.openstreetmap.org"]);
    expect(places[0]).toMatchObject({ id: "node/42", name: "7 Graslilienanger", address: "80937 München", lat: 48.2 });
    expect(degraded).toBe(false);
  });

  it("à la touche Entrée, Nominatim d'abord, sans Photon", async () => {
    const calls = network({ "nominatim.openstreetmap.org": nominatimAnswer, "photon.komoot.io": photonAnswer });
    const { places } = await searchPlacesDetailed("Graslilienanger 7", MUNICH, undefined, { direct: true });
    expect(calls).toEqual(["nominatim.openstreetmap.org"]);
    expect(places[0]?.name).toBe("7 Graslilienanger");
  });

  it("à la touche Entrée, Nominatim en échec : retour à Photon", async () => {
    const calls = network({ "nominatim.openstreetmap.org": "fail", "photon.komoot.io": photonAnswer });
    const { places } = await searchPlacesDetailed("Graslilienanger 7", MUNICH, undefined, { direct: true });
    expect(calls).toEqual(["nominatim.openstreetmap.org", "photon.komoot.io"]);
    expect(places[0]?.name).toBe("Photon");
  });
});

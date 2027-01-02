import { afterEach, describe, expect, it } from "vitest";
import { photonSearchUrl } from "../src/services/geocode";
import { readLastView, saveLastView } from "../src/services/lastView";
import { journeysFromNavitia, type NavitiaJourney } from "../src/services/transit";
import { setLang } from "../src/i18n";
import { formatClock, fromWallClock, isOtherClock, wallClock } from "../src/utils/clock";
import fixture from "./fixtures/navitia-chatelet-chatou.json";

describe("heure d'un lieu", () => {
  it("s'affiche dans le fuseau du lieu, pas dans celui du téléphone", () => {
    const departure = new Date("2026-12-24T19:23:00Z");
    expect(formatClock(departure, "Europe/Vienna")).toBe("20:23");
    expect(formatClock(departure, "America/Chicago")).toBe("13:23");
    expect(isOtherClock(departure)).toBe(false);
  });

  it("retombe sur l'heure du téléphone quand le fuseau est inconnu", () => {
    const departure = new Date("2026-12-24T19:23:00Z");
    expect(formatClock(departure, "Mars/Olympus")).toBe(formatClock(departure));
  });

  it("fait l'aller-retour, changements d'heure compris", () => {
    for (const iso of ["2026-07-01T10:00:00Z", "2026-03-29T00:59:00Z", "2026-03-29T01:01:00Z", "2026-10-25T02:30:00Z"]) {
      const instant = Date.parse(iso);
      expect(fromWallClock(wallClock(instant, "Europe/Paris"), "Europe/Paris")).toBe(instant);
    }
  });

  it("lit Navitia à l'heure de Paris, quel que soit le fuseau du téléphone", () => {
    const raw = (fixture as NavitiaJourney[])[0].departure_date_time as string;
    const [journey] = journeysFromNavitia(fixture as NavitiaJourney[]);
    expect(formatClock(journey.departure, journey.legs[0].fromZone)).toBe(`${raw.slice(9, 11)}:${raw.slice(11, 13)}`);
  });
});

describe("langue de la recherche", () => {
  afterEach(() => setLang("en"));
  it("suit celle de l'application", () => {
    const lang = () => new URL(photonSearchUrl("London", { lon: 10, lat: 30 })).searchParams.get("lang");
    setLang("en");
    expect(lang()).toBe("en");
    setLang("fr");
    expect(lang()).toBe("fr");
  });
});

describe("dernière vue", () => {
  it("se relit, et une valeur abîmée ne rend rien", () => {
    const store = new Map<string, string>();
    const previous = globalThis.localStorage;
    Object.defineProperty(globalThis, "localStorage", {
      configurable: true,
      value: { getItem: (k: string) => store.get(k) ?? null, setItem: (k: string, v: string) => void store.set(k, v) },
    });
    expect(readLastView()).toBeNull();
    saveLastView({ lon: 16.37, lat: 48.2, zoom: 13 });
    expect(readLastView()).toEqual({ lon: 16.37, lat: 48.2, zoom: 13 });
    for (const bad of ["{", "null", '{"lon":1,"lat":200,"zoom":3}', '{"lon":1}']) {
      store.set("osm-local:last-view", bad);
      expect(readLastView()).toBeNull();
    }
    Object.defineProperty(globalThis, "localStorage", { configurable: true, value: previous });
  });
});

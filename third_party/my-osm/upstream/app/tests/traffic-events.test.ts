import { describe, expect, it } from "vitest";
import { inEffect, trafficWhen } from "../src/services/traffic";

// Le 3 décembre 2026 à 10 h, heure de l'appareil.
const now = new Date(2026, 11, 3, 10, 0).getTime();
const HOUR = 3600_000;

describe("inEffect — un incident du calque Trafic a-t-il cours maintenant", () => {
  it("garde ce qui a commencé et n'est pas fini", () => {
    expect(inEffect("definedByValidityTimeSpec", now - HOUR, undefined, now)).toBe(true);
    expect(inEffect("definedByValidityTimeSpec", now - HOUR, now + HOUR, now)).toBe(true);
  });

  it("écarte un chantier qui ne commence que ce soir", () => {
    expect(inEffect("definedByValidityTimeSpec", now + 11 * HOUR, undefined, now)).toBe(false);
  });

  it("écarte ce qui est fini, et ce qui est suspendu", () => {
    expect(inEffect("definedByValidityTimeSpec", now - 5 * HOUR, now - HOUR, now)).toBe(false);
    expect(inEffect("suspended", now - HOUR, undefined, now)).toBe(false);
  });

  it("garde un enregistrement dont le début ne se lit pas", () => {
    expect(inEffect("definedByValidityTimeSpec", null, undefined, now)).toBe(true);
  });
});

describe("trafficWhen — l'heure aujourd'hui, la date sinon", () => {
  it("aujourd'hui : l'heure seule", () => {
    expect(trafficWhen(new Date(2026, 11, 3, 8, 5).getTime(), now, "fr-FR")).toBe("08:05");
  });

  it("un autre jour de l'année : le jour et le mois", () => {
    expect(trafficWhen(new Date(2026, 10, 12, 8, 5).getTime(), now, "fr-FR")).toBe("12 nov.");
  });

  it("une autre année : avec l'année (un chantier ouvert en 2023 était dans le flux)", () => {
    expect(trafficWhen(new Date(2023, 7, 14, 16, 55).getTime(), now, "fr-FR")).toBe("14 août 2023");
    expect(trafficWhen(new Date(2023, 7, 14, 16, 55).getTime(), now, "en-GB")).toBe("14 Aug 2023");
  });
});

// --- Les événements officiels sur un parcours (`car/incidents.ts`) -----------

import { eventsOnRoute, pathThrough, withoutKnown } from "../src/navigation/car/incidents";
import type { TrafficEvent } from "../src/services/traffic";

// Dix kilomètres vers l'est, un point tous les cent mètres environ.
const path = pathThrough(Array.from({ length: 101 }, (_, i) => ({ lon: 2 + i * 0.00137, lat: 48 })));
const KM = 0.0137;
const event = (over: Partial<TrafficEvent>): TrafficEvent => ({
  id: "e",
  severity: "medium",
  kind: "accident",
  description: "",
  road: "A13",
  lon: 2 + 3 * KM,
  lat: 48,
  since: now - HOUR,
  ...over,
});

describe("eventsOnRoute — ce que Bison Futé signale sur le trajet", () => {
  it("retient un accident récent posé sur le tracé, et dit où", () => {
    const [found] = eventsOnRoute([event({})], path, 0, now);
    expect(found.event.kind).toBe("accident");
    expect(found.atMeters / 1000).toBeCloseTo(3.06, 1);
  });

  it("écarte la rue d'à côté, et ce qui est derrière soi", () => {
    expect(eventsOnRoute([event({ lat: 48.002 })], path, 0, now)).toEqual([]);
    expect(eventsOnRoute([event({})], path, 5000, now)).toEqual([]);
  });

  it("écarte un arrêté ouvert depuis des semaines, sauf gravité forte", () => {
    const old = { kind: "roadworks" as const, since: now - 40 * 24 * HOUR };
    expect(eventsOnRoute([event(old)], path, 0, now)).toEqual([]);
    expect(eventsOnRoute([event({ ...old, severity: "high" })], path, 0, now)).toHaveLength(1);
  });

  it("laisse les bouchons au trafic de l'itinéraire, et les messages généraux de côté", () => {
    expect(eventsOnRoute([event({ kind: "jam" }), event({ kind: "other" })], path, 0, now)).toEqual([]);
  });

  it("écarte la chaussée d'en face : un tronçon qui remonte le parcours", () => {
    const start = { lon: 2 + 6 * KM, lat: 48 };
    expect(eventsOnRoute([event({ ...start, end: { lon: 2 + 4 * KM, lat: 48 } })], path, 0, now)).toEqual([]);
    expect(eventsOnRoute([event({ ...start, end: { lon: 2 + 8 * KM, lat: 48 } })], path, 0, now)).toHaveLength(1);
  });

  it("rend le plus proche d'abord", () => {
    const found = eventsOnRoute([event({ id: "loin", lon: 2 + 7 * KM }), event({ id: "près" })], path, 0, now);
    expect(found.map((f) => f.event.id)).toEqual(["près", "loin"]);
  });
});

describe("withoutKnown — deux sources, une seule alerte", () => {
  const at = (lon: number, kind: "accident" | "roadworks") => ({ lon, lat: 48, kind, label: "" });

  it("retire ce que l'autre source signale déjà au même endroit", () => {
    const known = [at(2, "accident")];
    // 0,004° de longitude à cette latitude : trois cents mètres.
    expect(withoutKnown(known, [at(2.004, "accident")])).toEqual([]);
    expect(withoutKnown(known, [at(2.004, "roadworks")])).toHaveLength(1);
    expect(withoutKnown(known, [at(2.02, "accident")])).toHaveLength(1);
  });
});

import { describe, expect, it } from "vitest";
import { alreadyThere, resumable, RESUME_MAX_AGE_MS } from "../src/navigation/resume";

const now = new Date(2026, 11, 3, 10, 0).getTime();
const place = { id: "p", name: "Gare de Lyon", group: null, lon: 2.3735, lat: 48.8443 };
const trip = { mode: "driving" as const, place, at: now - 20 * 60_000 };

describe("resumable — ce qui se propose au lancement", () => {
  it("un trajet coupé il y a vingt minutes se propose", () => {
    expect(resumable(trip, now)).toEqual(trip);
  });

  it("au-delà de deux heures, ce n'est plus le même trajet", () => {
    expect(resumable({ ...trip, at: now - RESUME_MAX_AGE_MS - 1 }, now)).toBeNull();
  });

  it("un relevé daté du futur est écarté (horloge changée)", () => {
    expect(resumable({ ...trip, at: now + 5 * 60_000 }, now)).toBeNull();
  });

  it("rien d'écrit, ou un relevé abîmé : rien à proposer", () => {
    expect(resumable(null, now)).toBeNull();
    expect(resumable("x", now)).toBeNull();
    expect(resumable({ mode: "driving", at: now }, now)).toBeNull();
    expect(resumable({ ...trip, place: { name: "sans position" } }, now)).toBeNull();
  });
});

describe("alreadyThere — fermée une fois garé, il n'y a rien à reprendre", () => {
  it("à cent mètres de la destination, on y est", () => {
    expect(alreadyThere(trip, { lon: place.lon, lat: place.lat + 0.0009 })).toBe(true);
  });

  it("à deux kilomètres, non", () => {
    expect(alreadyThere(trip, { lon: place.lon, lat: place.lat + 0.018 })).toBe(false);
  });
});

import { describe, expect, it, vi } from "vitest";
import type { CarRoute } from "../src/navigation/car/carRoute";

// Un radar au milieu d'une ligne droite, un autre à l'écart de la route.
vi.mock("../src/navigation/car/data/radars", () => ({
  RADARS: [
    [48.0, 2.045, "fixed", 130],
    [48.02, 2.045, "fixed", 80],
  ],
}));

const { radarsAlong } = await import("../src/navigation/car/radars");

// Le défaut du 2 décembre 2026 : chaque segment n'était rangé que dans la
// cellule de son départ. Sur une ligne droite d'autoroute, où deux sommets du
// tracé sont à des kilomètres l'un de l'autre, le radar posé plus loin n'était
// pas trouvé — donc pas annoncé.
describe("radars le long d'un itinéraire", () => {
  // Cinq kilomètres plein est, en deux sommets seulement.
  const straight = {
    points: [
      { lon: 2.0, lat: 48.0 },
      { lon: 2.07, lat: 48.0 },
    ],
    measures: [0, 5200],
  } as unknown as CarRoute;

  it("trouve le radar posé au milieu d'un long segment droit", async () => {
    const found = await radarsAlong(straight);
    expect(found).toHaveLength(1);
    expect(found[0].kmh).toBe(130);
    expect(found[0].atMeters).toBeGreaterThan(3200);
    expect(found[0].atMeters).toBeLessThan(3500);
  });
});

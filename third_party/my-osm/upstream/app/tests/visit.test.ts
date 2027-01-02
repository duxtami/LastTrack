import { describe, expect, it } from "vitest";
import { secondsToNextStop, tourLength, visitOrder } from "../src/visit/order";

const p = (name: string, lon: number, lat = 48.8) => ({ name, lon, lat });

describe("ordre de visite", () => {
  it("défait les croisements que laisse le plus proche d'abord", () => {
    // Un carré : le plus proche d'abord le traverse en diagonale ; le bon tour en fait le tour.
    const start = p("départ", 2.0, 48.8);
    const places = [p("a", 2.0, 48.81), p("b", 2.01, 48.8), p("c", 2.01, 48.81)];
    const order = visitOrder(start, places, "loop");
    const length = tourLength([start, ...order, start]);
    expect(length).toBeLessThanOrEqual(tourLength([start, p("a", 2.0, 48.81), p("c", 2.01, 48.81), p("b", 2.01, 48.8), start]) + 1);
    expect(order).toHaveLength(3);
  });

  it("finit près du lieu d'arrivée choisi", () => {
    // Sur une ligne : A juste à l'est, B un peu plus loin à l'ouest, l'hôtel loin à l'est.
    const start = p("départ", 2.0);
    const places = [p("A", 2.01), p("B", 1.988)];
    expect(visitOrder(start, places, "free").map((x) => x.name)).toEqual(["A", "B"]);
    expect(visitOrder(start, places, "end", p("hôtel", 2.05)).map((x) => x.name)).toEqual(["B", "A"]);
  });

  it("ne perd ni ne double aucun lieu", () => {
    const places = Array.from({ length: 30 }, (_, i) => p(`l${i}`, 2 + ((i * 37) % 30) / 300, 48.8 + ((i * 11) % 30) / 300));
    const order = visitOrder(p("d", 2.05, 48.85), places, "loop");
    expect(new Set(order.map((x) => x.name)).size).toBe(30);
  });
});

describe("temps jusqu'au prochain lieu", () => {
  const steps = [
    { atMeters: 0, maneuver: { waypoint: null } },
    { atMeters: 400, maneuver: { waypoint: 1 } },
    { atMeters: 1000, maneuver: { waypoint: null } },
  ];
  it("s'arrête à la prochaine arrivée intermédiaire", () => {
    // 1 000 m restants en 600 s ; le premier lieu est à 400 m.
    expect(secondsToNextStop(steps, 0, 600)).toBe(240);
  });
  it("vise la fin une fois le dernier lieu intermédiaire passé", () => {
    expect(secondsToNextStop(steps, 500, 300)).toBe(300);
  });
});

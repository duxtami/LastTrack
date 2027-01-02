import { describe, expect, it } from "vitest";
import { TILE_GAP_GROUPS } from "../src/services/tileGaps";

// Le défaut du 2 décembre 2026 : les commerces absents des tuiles étaient
// demandés à Overpass à chaque case traversée, même en voiture (aucune
// catégorie) ou avec les seuls transports cochés — pour ne rien dessiner.
describe("commerces hors tuiles — quand les demander", () => {
  it("jamais pour les transports ni la restauration, que les tuiles portent déjà", () => {
    expect(TILE_GAP_GROUPS.has("transport")).toBe(false);
    expect(TILE_GAP_GROUPS.has("food")).toBe(false);
  });

  it("pour les catégories de ces commerces", () => {
    expect(TILE_GAP_GROUPS.has("foodshop")).toBe(true); // fromageries, poissonneries
    expect(TILE_GAP_GROUPS.size).toBeGreaterThan(5);
  });
});

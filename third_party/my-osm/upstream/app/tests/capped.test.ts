import { expect, it } from "vitest";
import { setCapped } from "../src/utils/capped";

it("oublie les plus anciennes entrées au-delà du plafond, et garde celle qu'on vient de reposer", () => {
  const cache = new Map<string, number>();
  setCapped(cache, "a", 1, 2);
  setCapped(cache, "b", 2, 2);
  setCapped(cache, "a", 3, 2); // reposée : « b » devient la plus ancienne
  setCapped(cache, "c", 4, 2);
  expect([...cache]).toEqual([["a", 3], ["c", 4]]);
});

it("évince par lot : un dixième du plafond d'un coup, les plus anciennes d'abord", () => {
  const cache = new Map<string, number>();
  for (let i = 0; i <= 20; i++) setCapped(cache, `k${i}`, i, 20);
  expect(cache.size).toBe(18);
  expect(cache.has("k2")).toBe(false);
  expect(cache.has("k3")).toBe(true);
  expect(cache.has("k20")).toBe(true);
});

// Le défaut du 2 décembre 2026 : un parcours de la `Map` à chaque écriture
// rendait la relecture des lieux de la carte quadratique.
it("reste rapide quand les mêmes milliers de clés sont reposées en boucle", () => {
  const cache = new Map<string, number>();
  const start = performance.now();
  for (let turn = 0; turn < 5; turn++) for (let i = 0; i < 20_000; i++) setCapped(cache, `k${i}`, i, 20_000);
  expect(performance.now() - start).toBeLessThan(150); // 11 ms mesurés, 470 avant la correction
  expect(cache.size).toBe(20_000);
});

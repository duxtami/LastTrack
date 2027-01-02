import type { LonLat } from "../types";
import { distance } from "../navigation/geo";
import { nearestOrder } from "../services/geoFile";

/**
 * La forme d'un parcours de visite : revenir au départ, finir au dernier lieu
 * visité, ou finir à un lieu choisi (l'hôtel, la gare).
 */
export type VisitShape = "loop" | "free" | "end";

/**
 * L'ordre de visite le plus court qu'on trouve sans réseau : le plus proche
 * d'abord (`nearestOrder`), puis des croisements défaits (2-opt) tant qu'un
 * retournement raccourcit le tour. À vol d'oiseau : le panneau d'itinéraire
 * donne ensuite la vraie distance et la vraie durée, par la rue.
 *
 * `end` (forme « end ») n'est pas dans `places` : il ferme le tour, et l'ordre
 * rendu ne le contient pas.
 */
export function visitOrder<T extends LonLat>(start: LonLat, places: T[], shape: VisitShape, end?: LonLat): T[] {
  const order = nearestOrder(start, places);
  const finish = shape === "loop" ? start : shape === "end" ? end : undefined;
  const at = (rank: number): LonLat => (rank < 0 ? start : rank >= order.length ? finish! : order[rank]);
  const last = finish ? order.length : order.length - 1;
  // Retourner order[i..j] remplace les arêtes (i-1, i) et (j, j+1) par
  // (i-1, j) et (i, j+1) ; sans arrivée imposée, la dernière arête n'existe pas.
  let better = true;
  for (let round = 0; better && round < 50; round++) {
    better = false;
    for (let i = 0; i < order.length - 1; i++) {
      for (let j = i + 1; j < order.length; j++) {
        const before = distance(at(i - 1), at(i)) + (j < last ? distance(at(j), at(j + 1)) : 0);
        const after = distance(at(i - 1), at(j)) + (j < last ? distance(at(i), at(j + 1)) : 0);
        if (after < before - 0.01) {
          order.splice(i, j - i + 1, ...order.slice(i, j + 1).reverse());
          better = true;
        }
      }
    }
  }
  return order;
}

/** La longueur à vol d'oiseau d'un tour, départ et arrivée compris. */
export function tourLength(points: LonLat[]): number {
  let total = 0;
  for (let i = 1; i < points.length; i++) total += distance(points[i - 1], points[i]);
  return total;
}

/**
 * Le temps jusqu'au **prochain** lieu d'un trajet à plusieurs arrêts : le temps
 * restant de la navigation, au prorata de la distance jusqu'à la prochaine
 * arrivée intermédiaire (`maneuver.waypoint`), sinon jusqu'à la fin. Au
 * prorata parce que les étapes de la voiture n'ont pas de durée chacune.
 */
export function secondsToNextStop(
  steps: readonly { atMeters: number; maneuver: { waypoint: number | null } }[],
  traveledMeters: number,
  remainingSeconds: number,
): number {
  const end = steps.at(-1)?.atMeters ?? 0;
  const next = steps.find((step) => step.maneuver.waypoint !== null && step.atMeters > traveledMeters)?.atMeters ?? end;
  const left = end - traveledMeters;
  return left > 0 ? (remainingSeconds * Math.max(0, next - traveledMeters)) / left : remainingSeconds;
}

// Le cap de la carte, au degré près, pour l'aiguille de la boussole.
//
// Hors de l'état de `App` : pendant une navigation la caméra suit le cap, et
// un virage à angle droit redessinait quatre-vingt-dix fois toute
// l'application — boussole absente de l'écran comprise — sur le fil qui fait
// glisser la carte. Ici, seule la boussole se redessine.

let bearing = 0;
const listeners = new Set<() => void>();

export function setMapBearing(next: number): void {
  if (next === bearing) return;
  bearing = next;
  for (const listener of listeners) listener();
}

export function subscribeMapBearing(listener: () => void): () => void {
  listeners.add(listener);
  return () => void listeners.delete(listener);
}

export const getMapBearing = (): number => bearing;

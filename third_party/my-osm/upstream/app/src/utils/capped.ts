/**
 * Pose une entrée dans un cache en mémoire et oublie les plus anciennes au-delà
 * de `max`. Une `Map` garde l'ordre d'insertion : reposer une clé la remet en
 * fin de file, et la première est la plus anciennement écrite.
 *
 * Une dizaine de caches ne s'en servaient pas et ne rendaient jamais rien
 * (itinéraires de transports, météo, commerces hors tuiles) : chacun grossissait
 * jusqu'à la fermeture de l'application.
 *
 * **Aucun parcours tant que le plafond n'est pas dépassé, et l'éviction se fait
 * par lot** (un dixième du plafond). Parcourir une `Map` depuis le début, c'est
 * d'abord sauter toutes les places laissées vides par les entrées retirées :
 * fait à chaque écriture, sur les 20 000 lieux lus dans les tuiles, cela
 * coûtait 750 ms de fil principal à chaque démarrage (profil du 2 décembre 2026).
 */
export function setCapped<V>(cache: Map<string, V>, key: string, value: V, max: number): void {
  cache.delete(key);
  cache.set(key, value);
  if (cache.size <= max) return;
  let extra = cache.size - (max - Math.floor(max / 10));
  for (const oldest of cache.keys()) {
    if (extra-- <= 0) break;
    cache.delete(oldest);
  }
}

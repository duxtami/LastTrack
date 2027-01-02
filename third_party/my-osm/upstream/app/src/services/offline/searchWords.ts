// Comment l'index de recherche hors ligne lit un texte. **Une seule lecture**
// pour ce qu'on range (`download.ts`, `addresses.ts`) et pour ce qu'on cherche
// (`index.ts`) : écrite trois fois, une retouche d'un seul côté rendait des
// lieux introuvables sans qu'aucun test le dise.
//
// shortcut: un nom d'une seule lettre (« 森 ») ne donne aucun mot, comme en alphabet latin ; les zones téléchargées avant le 2 décembre 2026 ne gagnent les noms grecs, cyrilliques ou japonais qu'à leur prochaine mise à jour.

/** Sans accents ni majuscules. */
export function fold(value: string): string {
  return value
    .normalize("NFD")
    .replace(/[̀-ͯ]/g, "")
    .toLowerCase();
}

/**
 * Les mots d'un texte, de deux lettres au moins.
 *
 * Les mots d'un **autre alphabet** (grec, cyrillique, japonais) sont pris en
 * entier — ils ne donnaient aucun mot, et le lieu était introuvable hors
 * ligne. Ceux qui portent une lettre latine gardent le découpage sur a-z et
 * 0-9, **à ne pas « corriger »** : « Sacré-Cœur » est rangé « sacre », « ur »
 * dans les zones déjà téléchargées, et doit continuer de s'y trouver. Les
 * signes combinants (`\p{M}`) restent dans le mot : « が » est « か » suivi
 * d'un signe, et serait coupé à chaque syllabe voisée.
 */
export function searchWords(text: string): string[] {
  const folded = fold(text);
  const other = folded.split(/[^\p{L}\p{N}\p{M}]+/u).filter((word) => !/[a-z]/.test(word));
  return [...new Set([...folded.split(/[^a-z0-9]+/), ...other])].filter((word) => word.length > 1);
}

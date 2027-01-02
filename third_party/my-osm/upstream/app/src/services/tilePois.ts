import type { GeoJSONFeature, Map as MLMap } from "maplibre-gl";
import { FILTER_GROUPS, groupFromTags, type FilterGroupId } from "../filters";
import type { Place } from "../types";
import { distance as metersBetween } from "../navigation/geo";
import { normalizeText, normalizedTextScore } from "../search/textMatch";
import { setCapped } from "../utils/capped";

// ---------------------------------------------------------------------------
// Les commerces affichés sur la carte viennent des **tuiles vectorielles du
// fond de carte**, pas d'une requête réseau.
//
// Le schéma OpenMapTiles embarque une couche `poi` (nom, `class`, `subclass`,
// `rank`) dans les tuiles que MapLibre télécharge déjà pour dessiner la carte :
// les lire coûte zéro requête et quelques millisecondes, là où interroger
// Overpass pour la même zone demandait des dizaines de secondes. Les détails
// d'un lieu (horaires, téléphone, site) ne sont pas dans la tuile : ils sont
// demandés à Overpass à l'ouverture d'une fiche, pour ce seul lieu
// (voir `services/overpass.ts`).
// ---------------------------------------------------------------------------

/** Source vectorielle du fond de carte (schéma OpenMapTiles) et sa couche POI. */
export const VECTOR_SOURCE_ID = "openmaptiles";
export const POI_SOURCE_LAYER = "poi";

/**
 * Valeur de tag OSM -> clés qui la déclarent, dérivé de `FILTER_GROUPS`.
 *
 * La `subclass` d'une tuile est la valeur brute du tag (`restaurant`,
 * `supermarket`, `bus_stop`…) mais la tuile ne dit pas de quelle clé elle
 * vient. Comme les groupes énumèrent leurs valeurs, la table inverse rend la
 * clé : `restaurant` -> `amenity`, `supermarket` -> `shop`. Une catégorie
 * ajoutée dans `filters.ts` est donc reconnue ici sans rien changer.
 */
const KEYS_BY_VALUE = new Map<string, string[]>();
for (const group of FILTER_GROUPS) {
  for (const [key, values] of Object.entries(group.tags)) {
    for (const value of values) {
      const keys = KEYS_BY_VALUE.get(value);
      if (!keys) KEYS_BY_VALUE.set(value, [key]);
      else if (!keys.includes(key)) keys.push(key);
    }
  }
}

/** Classe OpenMapTiles -> groupe, pour les valeurs qu'aucun groupe n'énumère. */
const GROUP_BY_CLASS = new Map<string, FilterGroupId>();
for (const group of FILTER_GROUPS) {
  for (const cls of group.tileClasses ?? []) {
    if (!GROUP_BY_CLASS.has(cls)) GROUP_BY_CLASS.set(cls, group.id); // le premier groupe l'emporte
  }
}

/**
 * Type d'objet OSM tel que Planetiler l'encode dans l'identifiant d'entité :
 * `identifiant = id OSM × 10 + type`. C'est ce qui permet, à l'ouverture d'une
 * fiche, d'aller chercher les horaires du bon objet dans la base OSM.
 */
const OSM_TYPES: Record<number, string> = { 1: "node", 2: "way", 3: "relation" };

function osmRef(id: string | number | undefined): string | null {
  if (typeof id !== "number" || !Number.isFinite(id)) return null;
  const type = OSM_TYPES[id % 10];
  return type ? `${type}/${Math.floor(id / 10)}` : null;
}

/**
 * Classe un POI de tuile dans une catégorie de `filters.ts`.
 *
 * D'abord par la valeur du tag (`subclass`), qui est exacte ; à défaut par la
 * classe OpenMapTiles, plus grossière mais qui rattrape les valeurs non
 * énumérées. `null` = aucune catégorie ne le réclame : le POI n'est pas
 * affiché.
 */
function groupFromTile(cls: unknown, subclass: unknown): FilterGroupId | null {
  if (typeof subclass === "string") {
    const keys = KEYS_BY_VALUE.get(subclass);
    if (keys) {
      const group = groupFromTags(Object.fromEntries(keys.map((key) => [key, subclass])));
      if (group) return group;
    }
  }
  return (typeof cls === "string" ? GROUP_BY_CLASS.get(cls) : undefined) ?? null;
}

function featureToPlace(feature: GeoJSONFeature): Place | null {
  const props = feature.properties ?? {};
  const name = typeof props.name === "string" ? props.name : undefined;
  if (!name) return null; // POI anonyme : rien à afficher

  const group = groupFromTile(props.class, props.subclass);
  if (!group) return null;

  const geometry = feature.geometry;
  if (geometry.type !== "Point") return null;
  const [lon, lat] = geometry.coordinates;

  // Sans identifiant OSM exploitable, le lieu reste affichable et cliquable :
  // seule la recherche de ses horaires sera impossible.
  const ref = osmRef(feature.id);

  return {
    id: ref ?? `poi/${lon.toFixed(6)},${lat.toFixed(6)}`,
    name,
    group,
    rawType: typeof props.subclass === "string" ? props.subclass : undefined,
    lon,
    lat,
    // `rank` : importance calculée par OpenMapTiles, 1 = le plus important.
    // Elle sert ici à deux choses — retenir les mieux classés quand la vue en
    // contient plus que le plafond, et fixer l'ordre de placement des pastilles
    // sur la carte.
    rank: typeof props.rank === "number" ? props.rank : 999,
  };
}

/**
 * POI déjà rencontrés, par identifiant.
 *
 * Les tuiles ne portent la couche `poi` que jusqu'au zoom 14 : au-delà,
 * MapLibre réutilise la tuile de niveau 14 et, selon l'état de son cache, la
 * relecture peut ne plus rien rendre au moment précis où l'on zoome sur une
 * rue. Garder ce qu'on a déjà lu règle la question une fois pour toutes : les
 * commerces d'un quartier parcouru restent affichés quand on s'en approche,
 * et l'affichage ne clignote plus pendant qu'une tuile se recharge.
 */
const seen = new Map<string, { place: Place; rank: number }>();
// Assez large pour couvrir une vue dense au zoom 14 et l'historique du
// déplacement qui l'a précédée : c'est ce souvenir qui garde les commerces
// affichés quand on zoome sur une rue et que la relecture des tuiles ne rend
// rien pendant leur rechargement.
const SEEN_LIMIT = 20000;
/** À partir de là, un lieu relu est reposé en fin de file pour survivre à l'éviction. */
const SEEN_TOUCH_FROM = SEEN_LIMIT * 0.8;

function remember(id: string, entry: { place: Place; rank: number }) {
  // Une réinsertion remet l'entrée en fin de file : les POI revus survivent aux
  // POI oubliés depuis longtemps.
  setCapped(seen, id, entry, SEEN_LIMIT);
}

/**
 * Ajoute au souvenir des lieux venus d'ailleurs que des tuiles — ceux que le
 * schéma des tuiles ne transporte pas (`services/tileGaps.ts`). Ils sont alors
 * filtrés, triés et plafonnés exactement comme les autres.
 */
export function rememberPlaces(places: readonly Place[]): void {
  for (const place of places) remember(place.id, { place, rank: place.rank ?? 999 });
}

/**
 * Les lieux d'un type déjà lus dans les tuiles, **quelles que soient les
 * catégories cochées** : l'enseigne d'une station-service en direct vient de
 * là. Elle était prise parmi les lieux **dessinés**, donc absente dès que la
 * catégorie des stations (« Autres commerces & services ») n'était pas cochée.
 * shortcut: rien n'est lu des tuiles quand aucune catégorie n'est cochée
 * (guidage voiture) ; lire alors les seules stations si l'enseigne y manque.
 */
export function seenOfType(rawType: string): Place[] {
  const found: Place[] = [];
  for (const { place } of seen.values()) if (place.rawType === rawType) found.push(place);
  return found;
}

interface CollectOptions {
  /** Catégories cochées dans le menu de filtres. */
  groups: readonly FilterGroupId[];
  /** Faux en vue large : les arrêts de bus y sont trop nombreux pour être lisibles. */
  showBusStops: boolean;
  /** Emprise visible [sud, ouest, nord, est] : au-delà, inutile de dessiner. */
  bbox: [number, number, number, number];
  /** Plafond de POI retenus, les mieux classés d'abord. */
  limit: number;
}

/**
 * Lit les POI des tuiles chargées et les convertit en lieux affichables.
 *
 * `querySourceFeatures` interroge les tuiles déjà en mémoire : aucune requête
 * réseau, et le résultat est disponible immédiatement. Il renvoie en revanche
 * *toutes* les entités des tuiles couvrant la vue — en zoom rapproché, la tuile
 * parente déborde largement de l'écran — d'où le filtrage par emprise, puis le
 * plafond appliqué par `rank` (l'ordre d'importance calculé par OpenMapTiles,
 * 1 = le plus important) pour ne pas alimenter la carte avec des dizaines de
 * milliers de points en vue large.
 */
export function collectTilePois(map: MLMap, { groups, showBusStops, bbox, limit }: CollectOptions): Place[] {
  const wanted = new Set(groups);
  if (wanted.size === 0) return [];

  let features: GeoJSONFeature[] = [];
  if (map.getSource(VECTOR_SOURCE_ID)) {
    try {
      features = map.querySourceFeatures(VECTOR_SOURCE_ID, {
        sourceLayer: POI_SOURCE_LAYER,
        filter: ["has", "name"],
      });
    } catch {
      features = []; // source pas encore prête (changement de style en cours)
    }
  }

  const fresh = new Map<string, { place: Place; rank: number }>();
  for (const feature of features) {
    // Un lieu déjà lu se reprend tel quel. La même tuile est relue à chaque
    // déplacement et à chaque tuile reçue : reconvertir ses milliers de lieux
    // (géométrie décodée, catégorie cherchée) puis les reposer un à un dans le
    // souvenir coûtait autant que la lecture elle-même — 350 ms d'un bloc au
    // démarrage à Paris (profil du 2 décembre 2026).
    const ref = osmRef(feature.id);
    const known = ref ? seen.get(ref) : undefined;
    if (ref && known) {
      // Le rang, lui, suit la dernière lecture : il est calculé par tuile et
      // change donc avec le zoom de celle qu'on lit.
      const read = feature.properties?.rank;
      const rank = typeof read === "number" ? read : 999;
      const entry = rank === known.rank ? known : { place: { ...known.place, rank }, rank };
      fresh.set(ref, entry);
      // L'ordre du souvenir ne sert qu'à l'éviction : inutile loin du plafond.
      if (entry !== known || seen.size > SEEN_TOUCH_FROM) remember(ref, entry);
      continue;
    }
    const place = featureToPlace(feature);
    if (!place) continue;
    const entry = { place, rank: place.rank ?? 999 };
    fresh.set(place.id, entry);
    remember(place.id, entry);
  }

  // L'affichage réunit ce qui vient d'être lu et ce dont on se souvient. La
  // lecture courante passe en premier et sans condition : en zone dense elle
  // dépasse à elle seule le plafond du souvenir, et la faire transiter par lui
  // reviendrait à en perdre une partie au moment même où les tuiles viennent
  // de la fournir.
  const [south, west, north, east] = bbox;
  const visible: { place: Place; rank: number }[] = [];
  const keep = (entry: { place: Place; rank: number }) => {
    const { place } = entry;
    const inView = place.lat >= south && place.lat <= north && place.lon >= west && place.lon <= east;
    if (!inView) return false;

    if (!place.group || !wanted.has(place.group)) return false;
    if (!showBusStops && stopFamily(place.rawType) === "bus" && place.group === "transport") return false;
    return true;
  };

  for (const entry of fresh.values()) {
    if (keep(entry)) visible.push(entry);
  }
  for (const [id, entry] of seen) {
    if (!fresh.has(id) && keep(entry)) visible.push(entry);
  }

  // Tri par importance : quand deux pastilles se disputent la même place à
  // l'écran, MapLibre garde celle qui vient en premier.
  visible.sort((a, b) => a.rank - b.rank);
  return mergeNearbyStops(visible.map((entry) => entry.place)).slice(0, limit);
}

/** Nom normalisé de chaque lieu retenu, calculé une fois (la recherche instantanée en lit des milliers). */
const normalizedNames = new Map<string, string>();
function normalizedName(name: string): string {
  let n = normalizedNames.get(name);
  if (n === undefined) {
    n = normalizeText(name);
    if (normalizedNames.size > SEEN_LIMIT) normalizedNames.clear();
    normalizedNames.set(name, n);
  }
  return n;
}

/** Un lieu de la carte qui répond à la saisie : sa ressemblance au nom et sa distance. */
export interface SeenPoiMatch {
  place: Place;
  /** De 0 à 1 (`textScore`) ; 1 pour un lieu de la catégorie cherchée. */
  text: number;
  meters: number;
}

/**
 * Recherche **instantanée** parmi les lieux déjà lus dans les tuiles de la
 * carte (le souvenir `seen`) : aucune requête, quelques millisecondes, et donc
 * une réponse à chaque lettre pendant que Photon réfléchit encore. Par nom
 * (début de mots, fautes tolérées), ou par catégorie (`value`, la valeur du
 * tag : `pharmacy`) — on garde alors les plus proches du point regardé.
 * `categoryText` : ce que vaut un lieu de la catégorie quand on n'en a tapé
 * que le début (« boulang ») — moins qu'un nom qui répond mot pour mot.
 */
export function searchSeenPois(
  query: string,
  focus: { lon: number; lat: number },
  { category, categoryText = 1, maxMeters, limit = 30 }: { category?: string; categoryText?: number; maxMeters: number; limit?: number }
): SeenPoiMatch[] {
  const q = normalizeText(query);
  if (!q && !category) return [];
  const out: SeenPoiMatch[] = [];
  for (const { place } of seen.values()) {
    if (place.group === "transport" && category) continue;
    const named = normalizedTextScore(q, normalizedName(place.name));
    const text = category && place.rawType === category ? Math.max(categoryText, named) : named;
    if (text < 0.5) continue;
    const meters = metersBetween(focus, place);
    if (meters > maxMeters) continue;
    out.push({ place, text, meters });
  }
  // Les plus ressemblants d'abord, à ressemblance voisine les plus proches.
  out.sort((a, b) => b.text - a.text || a.meters - b.meters);
  return out.slice(0, limit);
}

/**
 * Enseignes suggérées à la saisie, tirées des lieux déjà croisés sur la carte.
 *
 * Les suggestions viennent des données elles-mêmes plutôt que d'une liste
 * tenue à la main : ce que la carte propose est ce qu'elle contient. Les
 * raccourcis d'usage — « macdo », « bk » — sont les seuls à demander une
 * table, les lettres n'y suffisant pas.
 */
const BRAND_SHORTCUTS: Record<string, string> = {
  macdo: "McDonald's",
  macdonald: "McDonald's",
  mcdo: "McDonald's",
  bk: "Burger King",
  burgerk: "Burger King",
  ce: "Caisse d'Épargne",
  bnp: "BNP Paribas",
  sg: "Société Générale",
  ldl: "Lidl",
  kfc: "KFC",
  gv: "Grand Frais",
};

/**
 * Les catégories dont les lieux ne forment pas une enseigne : un musée, un
 * monument, un parc, un arrêt portent leur propre nom. Les vraies chaînes de
 * ces catégories (cinémas) viennent du dictionnaire (`matchBrands`).
 */
const NEVER_A_CHAIN: ReadonlySet<FilterGroupId> = new Set<FilterGroupId>(["culture", "heritage", "outdoors", "transport"]);

/** En deçà, deux lieux du même nom sont le même endroit vu deux fois. */
const SAME_SITE_METERS = 300;

/**
 * Combien d'endroits **distincts** portent chaque nom, parmi les commerces.
 *
 * C'est ce qui fait une enseigne, et rien d'autre : « Afficher tous les … »
 * était proposé pour « Musée d'Orsay » (relevé du 2 décembre 2026 sur le
 * géocodeur : le bâtiment et son point, à dix mètres l'un de l'autre, plus
 * l'embarcadère et la station de vélos à son nom), pour « Musée de l'Armée »
 * (Paris, Stockholm, Alger) et pour un restaurant dessiné deux fois dans OSM.
 * Les noms sont comparés sans accents ni casse (« Mcdonald's », « McDonald's ») ;
 * la clé rendue est la première écriture rencontrée.
 */
export function chainSites(places: Iterable<Place>, matches: (name: string) => boolean): Map<string, number> {
  const sites = new Map<string, { name: string; at: Place[] }>();
  for (const place of places) {
    if (!place.group || NEVER_A_CHAIN.has(place.group) || !matches(place.name)) continue;
    const key = normalizeText(place.name);
    const known = sites.get(key);
    if (!known) sites.set(key, { name: place.name, at: [place] });
    else if (!known.at.some((other) => metersBetween(other, place) < SAME_SITE_METERS)) known.at.push(place);
  }
  return new Map([...sites.values()].map(({ name, at }) => [name, at.length]));
}

export function suggestBrands(query: string, limit = 3): string[] {
  const wanted = normalizeText(query);
  if (wanted.length < 2) return [];

  const shortcut = BRAND_SHORTCUTS[wanted];
  const terms = [wanted];
  if (shortcut) terms.push(normalizeText(shortcut));

  // Un nom d'enseigne revient à plusieurs endroits de la carte : ce décompte
  // fait remonter les vraies enseignes avant les commerces isolés. Un arrêt
  // n'en est pas une (les poteaux « Bastille »), un musée non plus (`chainSites`).
  const counts = chainSites(
    Array.from(seen.values(), ({ place }) => place),
    (placeName) => {
      const name = normalizeText(placeName);
      const compact = name.replace(/ /g, "");
      return terms.some((term) => name.startsWith(term) || compact.startsWith(term.replace(/ /g, "")));
    },
  );

  // Un nom qui ne revient qu'une fois est un commerce, pas une enseigne : la
  // proposition « afficher tous les… » n'aurait rien à afficher de plus.
  const found = [...counts]
    .filter(([, count]) => count >= 2)
    .sort((a, b) => b[1] - a[1] || a[0].localeCompare(b[0], "fr"))
    .slice(0, limit)
    .map(([name]) => name);

  // Le raccourci vaut même quand la carte n'a encore rien croisé — en vue
  // large, elle ne connaît aucun commerce.
  if (found.length === 0 && shortcut) return [shortcut];
  return found;
}

/** Rayon en deçà duquel deux arrêts de même nom sont le même lieu. */
const STOP_MERGE_RADIUS_M = 300;

/**
 * Le regroupement se fait à l'intérieur d'un même mode.
 *
 * Un poteau de bus « Châtelet » et la station de métro du même nom sont deux
 * points de montée distincts, desservis par des lignes différentes : les
 * confondre ferait disparaître les pastilles de bus de la carte. En revanche
 * les deux poteaux d'un même arrêt, de part et d'autre de la rue, méritent bien
 * une seule icône.
 */
function stopFamily(rawType: string | undefined): string {
  return rawType === "bus_stop" || rawType === "bus_station" ? "bus" : "rail";
}

/**
 * Réunit les arrêts d'une même gare en un seul point.
 *
 * OpenStreetMap décrit une grande gare par plusieurs objets — un par mode, par
 * quai ou par compagnie — et Châtelet finissait par afficher quatre fois la
 * même pastille. On ne garde donc que le premier de chaque groupe de même nom
 * situé à moins de 300 mètres ; comme la liste arrive triée par importance,
 * c'est l'objet le mieux classé qui représente la gare.
 *
 * La contrainte de distance est indispensable : « Mairie » ou « Église »
 * nomment des dizaines d'arrêts sans rapport dans toute la région.
 */
function mergeNearbyStops(places: Place[]): Place[] {
  const kept: Place[] = [];
  const stopsByName = new Map<string, Place[]>();

  for (const place of places) {
    if (place.group !== "transport") {
      kept.push(place);
      continue;
    }
    const name = `${stopFamily(place.rawType)}|${normalizeText(place.name)}`;
    const sameName = stopsByName.get(name);
    if (sameName?.some((other) => metersBetween(other, place) <= STOP_MERGE_RADIUS_M)) continue;

    if (sameName) sameName.push(place);
    else stopsByName.set(name, [place]);
    kept.push(place);
  }

  return kept;
}

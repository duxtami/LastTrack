import { CONFIG } from "../config";
import type { LonLat, Place } from "../types";
import { groupFromTags } from "../filters";
import { searchOffline } from "./offline";
import { currentLang, t } from "../i18n";
import { cleanAddress } from "./webPlace";
import { hasNativeRescue, osmFetch, rescuedFetch } from "./native";
import { nominatimTurn } from "./nominatim";
import { anySignal, timeoutSignal } from "../utils/signals";
import { normalizeText } from "../search/textMatch";

interface PhotonFeature {
  geometry: { coordinates: [number, number] };
  properties: {
    osm_id: number;
    osm_type?: string;
    name?: string;
    street?: string;
    housenumber?: string;
    postcode?: string;
    city?: string;
    state?: string;
    country?: string;
    osm_key?: string;
    osm_value?: string;
  };
}

interface PhotonResponse {
  features: PhotonFeature[];
}

/**
 * Photon désigne le type d'objet OSM par une initiale (`N`, `W`, `R`).
 * On le réécrit en toutes lettres pour obtenir la même forme `type/id` que les
 * POI venus des tuiles — c'est cette clé qui permet ensuite d'aller chercher
 * horaires et téléphone du lieu (voir `services/overpass.ts`).
 */
const OSM_TYPE_BY_INITIAL: Record<string, string> = { N: "node", W: "way", R: "relation" };

function osmRef(osmType: string | undefined, osmId: number): string {
  const type = OSM_TYPE_BY_INITIAL[(osmType ?? "N").toUpperCase()] ?? "node";
  return `${type}/${osmId}`;
}

/**
 * Les arrêts tels que Photon les rend. Les quais du métro arrivent en
 * `railway=stop`, les poteaux en `highway=bus_stop` : sans les reconnaître, une
 * recherche « Bastille » listait quatre « adresses » Bastille à côté de la
 * station, au lieu de les réunir sous elle (19 septembre 2026).
 */
const TRANSIT_TAGS: Record<string, string[]> = {
  // Les entrées aussi : six « Gare du Nord » sur vingt résultats en sont, et
  // elles se fondent dans la station.
  railway: ["station", "halt", "stop", "tram_stop", "platform", "train_station_entrance", "subway_entrance"],
  highway: ["bus_stop"],
  amenity: ["bus_station"],
  public_transport: ["station", "stop_position", "platform"],
  // Le bâtiment de la gare (« Gare de Lyon », « Gare Saint-Lazare »).
  building: ["train_station"],
};

/**
 * Le type d'arrêt que l'application connaît (`TRANSIT_FAMILIES`), pour ce que
 * Photon rend. Un quai ou un point d'arrêt n'a pas de famille à lui : il est
 * rangé avec les arrêts ferrés, et se fond de toute façon dans la station du
 * même nom (`groupStops`). « Opéra » rendait quatre quais listés comme des
 * adresses, qui prenaient la moitié des résultats (19 septembre 2026).
 */
function transitRawType(key: string, value: string): string {
  if (key === "public_transport") return value === "station" ? "station" : "stop";
  if (key === "building") return "station";
  if (value === "platform") return "stop";
  return value;
}

function toPlace(f: PhotonFeature): Place {
  const p = f.properties;
  const [lon, lat] = f.geometry.coordinates;
  const addressParts = [p.housenumber, p.street, p.postcode, p.city].filter(Boolean);
  // Une adresse sans nom : le numéro et la rue en titre, la ville dessous.
  // Sans cette coupe, « 56 Rue de la Roquette 75011 Paris » s'écrivait deux fois.
  const street = [p.housenumber, p.street].filter(Boolean).join(" ");
  const town = [p.postcode, p.city].filter(Boolean).join(" ");
  // Une ville n'est dans aucune ville : sans sa région et son pays, huit « London » se confondent.
  const region = p.city ? [] : [p.state, p.country].filter((part) => part && part !== p.name);
  const transit = !!p.osm_key && !!p.osm_value && (TRANSIT_TAGS[p.osm_key] ?? []).includes(p.osm_value);
  return {
    id: osmRef(p.osm_type, p.osm_id),
    name: p.name || street || addressParts.join(" ") || t("place.unnamed"),
    group: transit ? "transport" : p.osm_key && p.osm_value ? groupFromTags({ [p.osm_key]: p.osm_value }) : null,
    rawType: transit && p.osm_key && p.osm_value ? transitRawType(p.osm_key, p.osm_value) : p.osm_value,
    lon,
    lat,
    address: p.name || !street ? [addressParts.join(" "), ...region].filter(Boolean).join(", ") : town,
  };
}

/**
 * Le nom contient-il l'enseigne, mot pour mot ?
 *
 * La comparaison se fait mot entier contre mot entier : « BUT » reconnaît
 * « But » et « But Cuisines », mais pas « Buttes-Chaumont » ni « Rambuteau ».
 * Un début de mot ne suffisait pas — c'est précisément ce qui ramenait la
 * butte — et une simple inclusion encore moins.
 *
 * Les mots de l'enseigne doivent se suivre : « burger king » reconnaît
 * « Burger King Rivoli », pas « Burger et King ».
 */
export function matchesBrand(name: string, normalizedQuery: string): boolean {
  const nameWords = normalizeText(name).split(" ").filter(Boolean);
  const queryWords = normalizedQuery.split(" ").filter(Boolean);
  if (queryWords.length === 0) return false;

  for (let start = 0; start + queryWords.length <= nameWords.length; start++) {
    if (queryWords.every((word, offset) => nameWords[start + offset] === word)) return true;
  }
  return false;
}

interface NominatimItem {
  osm_type?: string;
  osm_id: number;
  lat: string;
  lon: string;
  name?: string;
  category?: string;
  type?: string;
  address?: Record<string, string | undefined>;
}

/**
 * Un résultat de Nominatim (`format=jsonv2`) mis à la forme de Photon : le même
 * `toPlace` le lit, et ses arrêts, catégories et identifiants OSM sont reconnus
 * comme les autres — une fiche ouverte depuis là retrouve ses horaires.
 */
export function nominatimToPlace(item: NominatimItem): Place {
  const a = item.address ?? {};
  return toPlace({
    geometry: { coordinates: [Number(item.lon), Number(item.lat)] },
    properties: {
      osm_id: item.osm_id,
      osm_type: item.osm_type?.[0],
      name: item.name || undefined,
      street: a.road ?? a.pedestrian ?? a.footway,
      housenumber: a.house_number,
      postcode: a.postcode,
      // Le nom d'une ville revient dans sa propre adresse : ce n'est pas elle qui la situe.
      city: [a.city, a.town, a.village, a.municipality].find((town) => town && town !== item.name),
      state: a.state,
      country: a.country,
      osm_key: item.category,
      osm_value: item.type,
    },
  });
}

/**
 * La recherche de secours, monde entier (9 décembre 2026 : Photon mettait
 * ~48 s, et une adresse à Munich n'avait aucun repli — la BAN ne connaît que la
 * France). **Une requête par saisie abandonnée ou validée, jamais par lettre** :
 * la politique de Nominatim interdit la recherche pendant la frappe. Passe par
 * `osmFetch`, qui nomme l'application dans l'APK.
 */
async function searchNominatim(query: string, near: LonLat, signal?: AbortSignal): Promise<Place[]> {
  const url = new URL(CONFIG.NOMINATIM_SEARCH_URL);
  url.searchParams.set("q", query);
  url.searchParams.set("format", "jsonv2");
  url.searchParams.set("addressdetails", "1");
  url.searchParams.set("limit", "10");
  url.searchParams.set("accept-language", currentLang());
  // Une préférence pour les alentours (±0,5°), pas une limite : `bounded` reste à 0.
  url.searchParams.set(
    "viewbox",
    [near.lon - 0.5, near.lat + 0.5, near.lon + 0.5, near.lat - 0.5].map((v) => v.toFixed(4)).join(",")
  );
  await nominatimTurn(signal);
  const res = await osmFetch(url, { signal: anySignal([signal, timeoutSignal(CONFIG.SEARCH_NOMINATIM_TIMEOUT_MS)]) });
  if (!res.ok) throw new Error(`Recherche Nominatim échouée (${res.status})`);
  return ((await res.json()) as NominatimItem[]).map(nominatimToPlace);
}

/** Nominatim, ou `null` s'il échoue ou ne trouve rien. Une annulation remonte telle quelle. */
async function tryNominatim(query: string, near: LonLat, signal?: AbortSignal): Promise<Place[] | null> {
  try {
    const places = await searchNominatim(query, near, signal);
    return places.length ? places : null;
  } catch (error) {
    if (signal?.aborted) throw error;
    console.warn("[recherche] Nominatim sans réponse :", error);
    return null;
  }
}

interface BanFeature {
  geometry: { coordinates: [number, number] };
  properties: { id?: string; label?: string; name?: string; postcode?: string; city?: string; type?: string; score?: number };
}

/** Adresse de la Base Adresse Nationale, ramenée à la forme commune. */
function banToPlace(feature: BanFeature): Place {
  const p = feature.properties;
  const [lon, lat] = feature.geometry.coordinates;
  const address = [p.postcode, p.city].filter(Boolean).join(" ");
  return {
    // Pas un identifiant OSM : la fiche n'ira donc pas chercher d'horaires,
    // ce qui est correct pour une adresse.
    id: `ban/${p.id ?? `${lon},${lat}`}`,
    name: p.name || p.label || t("place.address"),
    group: null,
    lon,
    lat,
    address: address || undefined,
  };
}

/**
 * Recherche de repli, quand le géocodeur principal ne répond pas.
 *
 * La Base Adresse Nationale couvre adresses, voies et communes — pas les
 * commerces par leur nom. Une recherche de lieu y perd donc en portée, mais la
 * barre continue de servir au lieu de ne rien rendre du tout.
 */
async function searchAddresses(query: string, near: LonLat): Promise<Place[]> {
  const url = new URL(CONFIG.BAN_URL);
  url.searchParams.set("q", query);
  url.searchParams.set("limit", "8");
  url.searchParams.set("lon", String(near.lon));
  url.searchParams.set("lat", String(near.lat));

  const res = await fetch(url);
  if (!res.ok) throw new Error(`Recherche échouée (${res.status})`);
  const data = (await res.json()) as { features?: BanFeature[] };
  return (data.features ?? []).map(banToPlace);
}

/**
 * Score minimal d'une réponse de la BAN pour une adresse lue sur le web. Mesuré :
 * l'adresse brute d'une fiche DuckDuckGo (abréviation, route nationale, code
 * pays) obtient 0,52 et c'est bien le bon numéro ; en dessous de 0,4, la BAN
 * rapproche des voies sans rapport.
 */
const BAN_MIN_SCORE = 0.4;

/**
 * Une adresse lue sur une page web (recherche sur le web, `services/webSearch.ts`).
 *
 * Photon d'abord, sur l'adresse nettoyée (`cleanAddress`), puis la BAN **quand
 * Photon ne rend rien** — et pas seulement quand il échoue, comme pour la barre.
 * Mesuré sur la fiche DuckDuckGo d'un McDonald's absent d'OSM : « 3 Rte de
 * Lalande Nationale 89, Montussan, FR 33450 » ne donnait rien à Photon, et la
 * BAN rend le numéro exact. La BAN n'est interrogée que pour une adresse à code
 * postal français, et **aucune position de l'appareil n'est envoyée** : une
 * adresse de page porte sa ville.
 */
export async function geocodeAddress(text: string): Promise<Place | null> {
  const cleaned = cleanAddress(text);
  if (!cleaned) return null;
  const found = await searchPlaces(cleaned, CONFIG.DEFAULT_CENTER).catch((): Place[] => []);
  if (found[0]) return found[0];
  if (!/\b\d{5}\b/.test(cleaned) || !navigator.onLine) return null;
  try {
    const url = new URL(CONFIG.BAN_URL);
    url.searchParams.set("q", cleaned);
    url.searchParams.set("limit", "1");
    const res = await fetch(url);
    if (!res.ok) return null;
    const best = ((await res.json()) as { features?: BanFeature[] }).features?.[0];
    return best && (best.properties.score ?? 0) >= BAN_MIN_SCORE ? banToPlace(best) : null;
  } catch {
    return null;
  }
}

/**
 * Recherche de lieux/adresses par texte libre, biaisée autour d'un point.
 * `signal` interrompt la requête, et une recherche interrompue ne se rabat pas
 * sur la BAN : c'est qu'une saisie plus récente l'a remplacée.
 */
export async function searchPlaces(query: string, near = CONFIG.DEFAULT_CENTER, signal?: AbortSignal): Promise<Place[]> {
  return (await searchPlacesDetailed(query, near, signal)).places;
}

/**
 * `degraded` : Photon n'a pas répondu, et ce qui est rendu vient d'un repli
 * qui **ne connaît pas les commerces** (la BAN : des adresses seulement ; ou
 * les zones téléchargées). La barre de recherche le dit — un « rien trouvé »
 * silencieux sur « Fromagerie Collet » passait pour une absence du lieu
 * (constaté le 30 septembre 2026).
 */
/** Ce qui oriente une recherche Photon : le zoom de la vue, et la catégorie tapée s'il y en a une. */
export interface SearchBias {
  /** Zoom de la carte regardée ; plus il est fort, plus la recherche reste près du centre. */
  zoom?: number;
  /** La saisie est une catégorie (« pharmacie ») : seuls ses lieux, les plus proches. */
  category?: { key: string; value: string } | null;
  /**
   * La saisie est validée (touche Entrée) : Nominatim d'abord, puis, s'il
   * échoue ou ne trouve rien, le chemin habituel (Photon, BAN, zones).
   */
  direct?: boolean;
}

/**
 * L'adresse de la recherche Photon (pure, testée dans `tests/searchBias.test.ts`).
 *
 * Mesuré le 3 novembre 2026 depuis le centre de Paris : sans `zoom` ni
 * `location_bias_scale`, « pharmacie » rendait le Kremlin-Bicêtre, Saint-Denis,
 * Noisy-le-Grand et des arrêts de bus « Pharmacie » ; avec un zoom de rue et
 * aucune prime à la notoriété, cinq pharmacies à 200–300 m. Mais sans
 * notoriété du tout, « tour eiffel » depuis Lyon trouvait la tour de Soing et
 * plus celle de Paris : un **nom** garde la prime par défaut (0,2), une
 * **catégorie** n'en a aucune et filtre sur son tag.
 */
export function photonSearchUrl(query: string, near: LonLat, bias: SearchBias = {}): string {
  const url = new URL(CONFIG.PHOTON_URL);
  url.searchParams.set("q", query);
  url.searchParams.set("lang", currentLang());
  // Plus qu'on n'en montre : une station arrive avec ses quais, son arrêt de
  // bus, ses points d'arrêt — cinq résultats sur huit pour « Opéra ». Réunis
  // (`groupStops`), ils laissent la place aux autres lieux du même nom.
  url.searchParams.set("limit", String(CONFIG.SEARCH_FETCH_RESULTS));
  const viewed = bias.zoom ?? CONFIG.DEFAULT_ZOOM;
  if (viewed >= CONFIG.SEARCH_WORLD_ZOOM) {
    url.searchParams.set("lat", near.lat.toFixed(5));
    url.searchParams.set("lon", near.lon.toFixed(5));
    const zoom = Math.round(Math.min(CONFIG.SEARCH_BIAS_MAX_ZOOM, Math.max(CONFIG.SEARCH_BIAS_MIN_ZOOM, viewed)));
    url.searchParams.set("zoom", String(zoom));
  }
  if (bias.category) {
    url.searchParams.set("location_bias_scale", "0");
    url.searchParams.set("osm_tag", `${bias.category.key}:${bias.category.value}`);
  } else {
    url.searchParams.set("location_bias_scale", String(CONFIG.SEARCH_NAME_PROMINENCE));
  }
  return url.toString();
}

export async function searchPlacesDetailed(
  query: string,
  near = CONFIG.DEFAULT_CENTER,
  signal?: AbortSignal,
  bias: SearchBias = {}
): Promise<{ places: Place[]; degraded: boolean }> {
  if (!query.trim()) return { places: [], degraded: false };
  const url = new URL(photonSearchUrl(query, near, bias));

  // Hors ligne déclaré par le navigateur : inutile d'attendre que trois
  // géocodeurs distants expirent l'un après l'autre, on va droit aux zones
  // téléchargées. Sauf dans l'APK, où Photon a un secours natif : le drapeau
  // peut y mentir (WebView coincée, voir `native.ts`).
  if (!navigator.onLine && !hasNativeRescue(url.toString())) {
    return { places: await searchOffline(query), degraded: false };
  }

  if (bias.direct) {
    const places = await tryNominatim(query, near, signal);
    if (places) return { places, degraded: false };
  }

  try {
    // Photon a `SEARCH_PHOTON_TIMEOUT_MS` : au-delà, on passe au secours.
    const res = await rescuedFetch(url.toString(), {
      signal: anySignal([signal, timeoutSignal(CONFIG.SEARCH_PHOTON_TIMEOUT_MS)]),
    });
    if (!res.ok) throw new Error(`Recherche échouée (${res.status})`);
    const data: PhotonResponse = await res.json();
    return { places: data.features.map(toPlace), degraded: false };
  } catch (error) {
    if (signal?.aborted) throw error;
    // Vraiment hors ligne (le secours natif a échoué aussi) : droit aux zones téléchargées.
    if (!navigator.onLine) return { places: await searchOffline(query), degraded: false };
    // Géocodeur injoignable : les adresses d'abord — c'est le repli d'origine,
    // et il vaut mieux qu'une zone partielle quand le réseau est là — puis les
    // zones téléchargées si la BAN ne répond pas non plus.
    console.warn("[recherche] Photon injoignable ou trop lent, repli :", error);
    // Nominatim connaît le monde entier et les commerces : il passe avant la BAN
    // (sauf s'il vient d'échouer, saisie validée).
    const found = bias.direct ? null : await tryNominatim(query, near, signal);
    if (found) return { places: found, degraded: false };
    const addresses = await searchAddresses(query, near);
    if (addresses.length) return { places: addresses, degraded: true };
    return { places: await searchOffline(query), degraded: true };
  }
}

/** Géocodage inverse : coordonnées -> adresse la plus proche. */
/**
 * Le lieu le plus proche d'un point, pour nommer un clic sur la carte.
 *
 * **Photon d'abord, la BAN en relais — pas en série.** L'instance publique de
 * Photon répond d'ordinaire en une centaine de millisecondes, mais pas
 * toujours : mesuré le 28 septembre 2026, 3,9 s pour un clic, pendant
 * lesquelles rien ne s'affichait. La BAN est donc lancée à son tour si Photon
 * n'a rien dit au bout de `REVERSE_GEOCODE_HEDGE_MS` (ou tout de suite s'il
 * échoue), et la première réponse utile l'emporte. Photon reste préféré quand
 * il répond à temps : il connaît les commerces, la BAN seulement les adresses.
 * Au-delà de `REVERSE_GEOCODE_TIMEOUT_MS`, on renonce : `null`.
 */
export async function reverseGeocode(lon: number, lat: number): Promise<Place | null> {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), CONFIG.REVERSE_GEOCODE_TIMEOUT_MS);
  const { signal } = controller;

  const photon = (async () => {
    const url = new URL(CONFIG.PHOTON_REVERSE_URL);
    url.searchParams.set("lon", String(lon));
    url.searchParams.set("lat", String(lat));
    const res = await fetch(url.toString(), { signal });
    if (!res.ok) throw new Error(`Géocodage inverse échoué (${res.status})`);
    const data: PhotonResponse = await res.json();
    return data.features[0] ? toPlace(data.features[0]) : null;
  })();

  const ban = async () => {
    const url = new URL(CONFIG.BAN_REVERSE_URL);
    url.searchParams.set("lon", String(lon));
    url.searchParams.set("lat", String(lat));
    const res = await fetch(url, { signal });
    if (!res.ok) return null;
    const data = (await res.json()) as { features?: BanFeature[] };
    return data.features?.[0] ? banToPlace(data.features[0]) : null;
  };

  try {
    return await new Promise<Place | null>((resolve) => {
      let pending = 1;
      let banStarted = false;
      const settle = (place: Place | null) => {
        if (place) {
          resolve(place);
          return;
        }
        pending -= 1;
        if (!banStarted) startBan();
        else if (pending === 0) resolve(null);
      };
      const startBan = () => {
        if (banStarted) return;
        banStarted = true;
        pending += 1;
        ban().then(settle, () => settle(null));
      };
      photon.then(settle, () => settle(null));
      setTimeout(startBan, CONFIG.REVERSE_GEOCODE_HEDGE_MS);
      signal.addEventListener("abort", () => resolve(null));
    });
  } finally {
    clearTimeout(timer);
    // La réponse est donnée : ce qui reste en vol ne sert plus.
    controller.abort();
  }
}

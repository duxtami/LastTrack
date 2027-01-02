import { useSyncExternalStore } from "react";
import { readFolders, writeFolders, DEFAULT_FOLDER_ID, type BookmarkFolder, type SavedPlace } from "../hooks/useBookmarks";
import { deleteTrips, listTrips, saveTrips, type Trip } from "../navigation/history";
import { retentionCutoff } from "../navigation/settings";
import { serverFetch } from "./native";
import { localSaved, remoteApplied } from "./syncEvents";

// ---------------------------------------------------------------------------
// La synchronisation avec un serveur MY OSM (version Docker, `docker/sync.js`).
//
// Chaque appareil garde **tout** chez lui et marche sans réseau ; le serveur
// tient la copie commune. Ce qui voyage, ce sont des éléments séparés — un
// dossier, un lieu, une étape de visite, un trajet : deux appareils qui
// ajoutent chacun un lieu les gardent tous les deux. Sur un même élément, la
// modification la plus récente l'emporte, suppressions comprises.
//
// Rien n'est noté au moment du geste : on compare le stockage à ce qui était
// connu au dernier passage (`known`). Les écrans n'ont donc rien à savoir de
// la synchronisation, sinon la prévenir (`syncEvents.ts`).
//
// Restent sur chaque appareil : cartes hors ligne, clés d'API, réglages,
// dossiers affichés ou non sur la carte.
// ---------------------------------------------------------------------------

const KEY = "osm-local:sync";
const HOME_WORK_KEY = "osm-local:home-work";
const VISIT_KEY = "osm-local:visit";
/** Taille visée d'un envoi, en caractères ; nginx refuse au-delà de 8 Mo. */
const BATCH_CHARS = 1_000_000;

/** Empreinte (vide : supprimé), heure de la modification, et 1 tant que le serveur ne l'a pas. */
export type Known = Record<string, [hash: string, t: number, dirty?: 1]>;
export type Items = Map<string, unknown>;

interface Link {
  /** Vide dans la version Docker : le serveur est celui de la page. */
  url: string;
  token: string;
  since: number;
  known: Known;
  /** Jusqu'à la fin du premier passage : les suppressions des autres n'effacent rien ici. */
  joining?: boolean;
  lastSync?: number;
}

// --- Calculs purs, testés ----------------------------------------------------

/** cyrb53 : une empreinte courte, sans `crypto.subtle` (absent en `http://`). */
function hashOf(value: unknown): string {
  const text = JSON.stringify(value);
  let a = 0xdeadbeef;
  let b = 0x41c6ce57;
  for (let i = 0; i < text.length; i++) {
    const code = text.charCodeAt(i);
    a = Math.imul(a ^ code, 2654435761);
    b = Math.imul(b ^ code, 1597334677);
  }
  a = Math.imul(a ^ (a >>> 16), 2246822507) ^ Math.imul(b ^ (b >>> 13), 3266489909);
  b = Math.imul(b ^ (b >>> 16), 2246822507) ^ Math.imul(a ^ (a >>> 13), 3266489909);
  return (4294967296 * (2097151 & b) + (a >>> 0)).toString(36);
}

/**
 * Ce qui a changé ici depuis le dernier passage. `gone` dit si une absence
 * est une suppression : un trajet effacé par la durée de conservation de cet
 * appareil, ou un stockage illisible, n'en sont pas.
 */
export function stamp(known: Known, local: Items, now: number, joining: boolean, gone: (key: string) => "deleted" | "forget" | "unknown"): Known {
  const next: Known = { ...known };
  for (const [key, value] of local) {
    const hash = hashOf(value);
    const was = known[key];
    // Au premier passage, l'heure 0 : ce que le serveur a déjà l'emporte.
    if (was?.[0] !== hash) next[key] = [hash, joining && !was ? 0 : Math.max(now, (was?.[1] ?? 0) + 1), 1];
  }
  for (const key of Object.keys(known)) {
    if (local.has(key) || known[key][0] === "") continue;
    const verdict = gone(key);
    if (verdict === "deleted") next[key] = ["", Math.max(now, known[key][1] + 1), 1];
    else if (verdict === "forget") delete next[key];
  }
  return next;
}

/** Ce qu'il faut prendre, parmi ce que le serveur envoie. Modifie `known` quand l'appareil garde sa version. */
export function pick(known: Known, local: Items, incoming: Map<string, [t: number, value: unknown]>, now: number, joining: boolean): Items {
  const take: Items = new Map();
  for (const [key, [t, value]] of incoming) {
    const was = known[key];
    const here = local.has(key) ? hashOf(local.get(key)) : "";
    // Changé pendant l'échange : le prochain passage l'enverra.
    if (here !== (was?.[0] ?? "")) continue;
    if (joining && value === null && here) {
      known[key] = [here, now, 1];
      continue;
    }
    // « Favoris » existe partout : celui du serveur n'efface pas la trace rangée ici.
    const mine = joining ? (local.get(key) as BookmarkFolder | undefined) : undefined;
    const theirs = value as BookmarkFolder;
    const kept = mine?.tracks?.filter((track) => !theirs.tracks?.some((other) => JSON.stringify(other) === JSON.stringify(track)));
    if (kept?.length) {
      const both = { ...theirs, tracks: [...(theirs.tracks ?? []), ...kept], guidance: [...(theirs.guidance ?? []), ...(mine?.guidance ?? [])] };
      take.set(key, both);
      known[key] = [hashOf(both), Math.max(now, t + 1), 1];
      continue;
    }
    if (was?.[2] && was[1] > t) continue;
    take.set(key, value);
    if (value === null) delete known[key];
    else known[key] = [hashOf(value), t];
  }
  return take;
}

/** Range les éléments reçus dans les dossiers. Un lieu dont le dossier n'existe plus va dans le dossier par défaut. */
export function mergeFolders(folders: BookmarkFolder[], take: Items): BookmarkFolder[] {
  const byId = new Map(folders.map((folder) => [folder.id, { ...folder, places: [] as SavedPlace[] }]));
  const places = new Map<string, SavedPlace & { folder: string }>();
  for (const folder of folders) for (const place of folder.places) places.set(place.id, { ...place, folder: folder.id });
  for (const [key, value] of take) {
    const id = key.slice(key.indexOf(":") + 1);
    if (key.startsWith("folder:")) {
      if (value) byId.set(id, { ...(value as BookmarkFolder), id, places: [] });
      else if (id !== DEFAULT_FOLDER_ID) byId.delete(id);
    } else if (key.startsWith("place:")) {
      if (value) places.set(id, value as SavedPlace & { folder: string });
      else places.delete(id);
    }
  }
  const all = [...byId.values()];
  const fallback = byId.get(DEFAULT_FOLDER_ID) ?? all[0];
  for (const { folder, ...place } of places.values()) (byId.get(folder) ?? fallback)?.places.push(place);
  // Les plus récents d'abord, comme à l'enregistrement.
  for (const folder of all) folder.places.sort((a, b) => b.savedAt - a.savedAt);
  return all;
}

export function flattenFolders(folders: BookmarkFolder[]): [string, unknown][] {
  return folders.flatMap(({ id, places, ...folder }) => [
    [`folder:${id}`, folder] as [string, unknown],
    ...places.map((place): [string, unknown] => [`place:${place.id}`, { ...place, folder: id }]),
  ]);
}

// --- Le stockage de l'appareil -------------------------------------------------

function readJson(key: string): Record<string, unknown> | null {
  try {
    const value: unknown = JSON.parse(localStorage.getItem(key) ?? "{}");
    return value && typeof value === "object" ? (value as Record<string, unknown>) : null;
  } catch {
    return null;
  }
}

type Progress = Record<string, { done: string[]; aside: string[] }>;

async function readLocal(): Promise<{ items: Items; readable: (key: string) => boolean }> {
  const items: Items = new Map();
  const folders = readFolders();
  if (folders) for (const [key, value] of flattenFolders(folders)) if (!items.has(key)) items.set(key, value);
  const homeWork = readJson(HOME_WORK_KEY);
  for (const role of ["home", "work"]) if (homeWork?.[role]) items.set(role, homeWork[role]);
  const visit = readJson(VISIT_KEY);
  for (const [folder, { done, aside }] of Object.entries((visit?.progress ?? {}) as Progress)) {
    for (const place of done) items.set(`visit:${JSON.stringify([folder, place])}`, "done");
    for (const place of aside) items.set(`visit:${JSON.stringify([folder, place])}`, "aside");
  }
  let trips: Trip[] | null = null;
  try {
    trips = await listTrips();
  } catch {
    /* base injoignable : les trajets attendront */
  }
  for (const trip of trips ?? []) items.set(`trip:${trip.id}`, trip);
  return {
    items,
    readable: (key) =>
      key.startsWith("trip:") ? trips !== null : key.startsWith("visit:") ? visit !== null : key === "home" || key === "work" ? homeWork !== null : folders !== null,
  };
}

/** Le début d'un trajet est dans son identifiant (`newTripId`). */
const tripExpired = (key: string) => {
  const cutoff = retentionCutoff();
  return cutoff !== null && key.startsWith("trip:") && Number.parseInt(key.slice(5), 10) < cutoff;
};

/** Écrit ce qui est reçu. Lève si le stockage est plein : rien n'est alors tenu pour acquis. */
async function writeLocal(take: Items): Promise<void> {
  const keys = [...take.keys()];
  if (keys.some((key) => key.startsWith("folder:") || key.startsWith("place:"))) {
    const folders = readFolders();
    if (!folders) throw new Error("Lieux enregistrés illisibles");
    writeFolders(mergeFolders(folders, take));
  }
  if (take.has("home") || take.has("work")) {
    const homeWork = { ...readJson(HOME_WORK_KEY) };
    for (const role of ["home", "work"]) if (take.has(role)) homeWork[role] = take.get(role) ?? undefined;
    localStorage.setItem(HOME_WORK_KEY, JSON.stringify(homeWork));
  }
  if (keys.some((key) => key.startsWith("visit:"))) {
    const visit = { folderId: null, plan: null, ...readJson(VISIT_KEY) } as { progress?: Progress };
    const progress: Progress = { ...visit.progress };
    for (const [key, value] of take) {
      if (!key.startsWith("visit:")) continue;
      const [folder, place] = JSON.parse(key.slice(6)) as [string, string];
      const was = progress[folder] ?? { done: [], aside: [] };
      progress[folder] = {
        done: was.done.filter((id) => id !== place).concat(value === "done" ? [place] : []),
        aside: was.aside.filter((id) => id !== place).concat(value === "aside" ? [place] : []),
      };
    }
    localStorage.setItem(VISIT_KEY, JSON.stringify({ ...visit, progress }));
  }
  const trips = [...take].filter(([key]) => key.startsWith("trip:"));
  await deleteTrips(trips.filter(([, value]) => value === null).map(([key]) => key.slice(5)));
  await saveTrips(trips.filter(([key, value]) => value !== null && !tripExpired(key)).map(([, value]) => value as Trip));
}

// --- L'état du lien --------------------------------------------------------------

/** `revoked` : retiré depuis un autre appareil. `outdated` : le serveur ne connaît pas la synchronisation. */
export type SyncError = "unreachable" | "revoked" | "outdated" | "full" | "code" | "server";

export interface SyncState {
  url: string | null;
  busy: boolean;
  error: SyncError | null;
  lastSync: number | null;
}

let link: Link | null = readJson(KEY)?.token ? (readJson(KEY) as unknown as Link) : null;
let state: SyncState = { url: link?.url ?? null, busy: false, error: null, lastSync: link?.lastSync ?? null };
const listeners = new Set<() => void>();

function setState(next: Partial<SyncState>) {
  state = { ...state, ...next };
  listeners.forEach((listener) => listener());
}

function keepLink(next: Link | null) {
  if (next) localStorage.setItem(KEY, JSON.stringify(next));
  else localStorage.removeItem(KEY);
  link = next;
}

export function useSync(): SyncState {
  return useSyncExternalStore(
    (listener) => {
      listeners.add(listener);
      return () => void listeners.delete(listener);
    },
    () => state
  );
}

class SyncFailure extends Error {
  readonly reason: SyncError;
  constructor(reason: SyncError) {
    super(reason);
    this.reason = reason;
  }
}

export const failureOf = (error: unknown): SyncError => (error instanceof SyncFailure ? error.reason : "server");

async function call<T>(url: string, action: string, body: unknown = {}, token = ""): Promise<T> {
  let res: Response;
  try {
    res = await serverFetch(`${url}/api/sync${action && `/${action}`}`, {
      method: "POST",
      headers: { "Content-Type": "application/json", ...(token ? { Authorization: `Bearer ${token}` } : {}) },
      body: JSON.stringify(body),
    });
  } catch {
    throw new SyncFailure("unreachable");
  }
  if (res.status === 401) throw new SyncFailure("revoked");
  if (res.status === 403) throw new SyncFailure("code");
  if (res.status === 404 || res.status === 405) throw new SyncFailure("outdated");
  if (!res.ok) throw new SyncFailure("server");
  return (await res.json()) as T;
}

// --- Le passage --------------------------------------------------------------------

type Page = { seq: number; more: boolean; items: [string, number, unknown][] };

/** Les dossiers avant leurs lieux, et leur suppression après : l'ordre où un autre appareil les relira. */
const order = (key: string, hash: string) => (key.startsWith("folder:") ? (hash ? 0 : 2) : 1);

async function pass(current: Link, onlyIfChanged: boolean): Promise<void> {
  const joining = current.joining === true;
  const before = await readLocal();
  const known = stamp(current.known, before.items, Date.now(), joining, (key) =>
    !before.readable(key) ? "unknown" : tripExpired(key) ? "forget" : "deleted"
  );
  // Noté avant d'essayer le réseau : l'heure est celle du changement, pas celle du retour en ligne.
  if (link !== current) return;
  current = { ...current, known };
  keepLink(current);
  const waiting = Object.keys(known).filter((key) => known[key][2]);
  if (onlyIfChanged && !waiting.length) return;
  waiting.sort((a, b) => order(a, known[a][0]) - order(b, known[b][0]));

  let since = current.since;
  let more = true;
  const incoming = new Map<string, [number, unknown]>();
  while (waiting.length || more) {
    const items: [string, number, unknown][] = [];
    for (let size = 0; waiting.length && size < BATCH_CHARS; ) {
      const key = waiting.shift()!;
      const [hash, t] = known[key];
      const value = hash === "" ? null : before.items.get(key);
      items.push([key, t, value]);
      size += value === null ? 0 : JSON.stringify(value).length;
    }
    const page = await call<Page>(current.url, "", { since, items }, current.token);
    // Le serveur a oublié (volume remis d'une sauvegarde) : tout se compare à nouveau.
    if (page.seq < current.since) {
      keepLink({ ...current, since: 0, known: {}, joining: true });
      again = true;
      return;
    }
    for (const [key] of items) {
      if (known[key][0] === "") delete known[key];
      else known[key] = [known[key][0], known[key][1]];
    }
    for (const [key, t, value] of page.items) incoming.set(key, [t, value]);
    ({ seq: since, more } = page);
  }

  const after = await readLocal();
  const take = pick(known, after.items, incoming, Date.now(), joining);
  if (link?.token !== current.token) return; // délié pendant l'échange
  if (take.size) {
    try {
      await writeLocal(take);
    } catch {
      throw new SyncFailure("full");
    }
    // Relu tel qu'il est vraiment rangé : c'est lui, le point de comparaison.
    const written = (await readLocal()).items;
    for (const key of take.keys()) if (known[key] && written.has(key)) known[key][0] = hashOf(written.get(key));
    remoteApplied.emit();
  }
  const lastSync = Date.now();
  keepLink({ ...current, since, known, joining: undefined, lastSync });
  setState({ lastSync });
}

let running = false;
let again = false;

/** Un passage complet, ou seulement l'envoi de ce qui a changé ici. Jamais deux à la fois. */
export async function syncNow(onlyIfChanged = false): Promise<void> {
  if (!link) return;
  if (running) {
    again = true;
    return;
  }
  running = true;
  if (!onlyIfChanged) setState({ busy: true });
  try {
    await pass(link, onlyIfChanged);
    if (link) setState({ error: null });
  } catch (error) {
    const reason = failureOf(error);
    if (reason === "revoked") {
      keepLink(null);
      setState({ url: null });
    }
    setState({ error: reason });
  } finally {
    running = false;
    setState({ busy: false });
  }
  if (again) {
    again = false;
    void syncNow(link?.joining !== true);
  }
}

let timer = 0;

/** À l'ouverture, au retour dans l'application, au retour du réseau, et peu après chaque enregistrement. */
export function startSync(): () => void {
  const onVisible = () => {
    if (document.visibilityState === "visible") void syncNow();
  };
  const onOnline = () => void syncNow();
  const stop = localSaved.on(() => {
    if (!link) return;
    window.clearTimeout(timer);
    timer = window.setTimeout(() => void syncNow(true), 2000);
  });
  document.addEventListener("visibilitychange", onVisible);
  window.addEventListener("online", onOnline);
  void syncNow();
  return () => {
    stop();
    window.clearTimeout(timer);
    document.removeEventListener("visibilitychange", onVisible);
    window.removeEventListener("online", onOnline);
  };
}

// --- Lier, délier ------------------------------------------------------------------

export interface SyncDevice {
  id: string;
  name: string;
  added: number;
  me: boolean;
}

/** Le nom sous lequel cet appareil paraît dans la liste des autres. */
function deviceName(): string {
  const agent = navigator.userAgent;
  if (__TARGET__ === "apk") return /Android [\d.]+; ([^;)]+?)(?: Build|\))/.exec(agent)?.[1] ?? "Android";
  const browser = /Firefox|Edg|OPR|Chrome|Safari/.exec(agent)?.[0] ?? "?";
  return `${browser === "Edg" ? "Edge" : browser === "OPR" ? "Opera" : browser} · ${/Android|Windows|Mac OS|Linux/.exec(agent)?.[0] ?? "?"}`;
}

/** Ce qui ne se joint que depuis le même réseau : adresses privées (Tailscale compris) et noms sans domaine public. */
const LOCAL_HOST =
  /^(10|192\.168|169\.254|172\.(1[6-9]|2\d|3[01])|100\.(6[4-9]|[7-9]\d|1[01]\d|12[0-7]))\.[\d.]+$|^\[(f[cd]|fe[89ab])|^[^.[]+$|\.(local|lan|home|internal|home\.arpa)$/;
const LOOPBACK = /^(localhost|.+\.localhost|127\.[\d.]+|0\.0\.0\.0|\[::1?\])$/;

const parseAddress = (text: string) => {
  try {
    return new URL(/^[a-z]+:\/\//i.test(text.trim()) ? text.trim() : `http://${text.trim()}`);
  } catch {
    return null;
  }
};

/** « localhost » : la machine où l'on se trouve, jamais le serveur vu d'un téléphone. */
export const isLoopback = (text: string) => LOOPBACK.test(parseAddress(text)?.hostname ?? "");

/**
 * L'adresse saisie, remise en forme ; `null` si l'on ne doit pas s'y lier.
 *
 * En clair (`http://`), **le réseau local seulement** : le manifeste Android
 * autorise le clair partout, faute de savoir nommer une plage d'adresses. C'est
 * donc ici que ça se refuse.
 */
export function serverAddress(text: string): string | null {
  const url = parseAddress(text);
  if (!url || LOOPBACK.test(url.hostname)) return null;
  const local = LOCAL_HOST.test(url.hostname);
  if (!/^[a-z]+:\/\//i.test(text.trim()) && !local) return parseAddress(`https://${text.trim()}`)?.origin ?? null;
  return url.protocol === "https:" || (url.protocol === "http:" && local) ? url.origin : null;
}

export const syncStatus = (url: string) => call<{ state: "off" | "new" | "ready" }>(url, "status").then((res) => res.state);

/** Lie cet appareil : sans code, le tout premier ; avec, les suivants. */
export async function linkDevice(url: string, code: string | null): Promise<void> {
  const { token } = await call<{ token: string }>(url, code === null ? "start" : "pair", { name: deviceName(), code });
  keepLink({ url, token, since: 0, known: {}, joining: true });
  setState({ url, error: null, lastSync: null });
  void syncNow();
}

const asLinked = <T>(action: string, body?: unknown) => {
  if (!link) throw new SyncFailure("revoked");
  return call<T>(link.url, action, body, link.token);
};

export const newPairingCode = async () => (await asLinked<{ code: string }>("code")).code;
export const syncDevices = async () => (await asLinked<{ devices: SyncDevice[] }>("devices")).devices;

/** Retire un appareil. Lui garde ses données ; seul le lien disparaît. */
export async function removeDevice(device: SyncDevice): Promise<void> {
  await asLinked("remove", { id: device.id });
  if (!device.me) return;
  keepLink(null);
  setState({ url: null, error: null });
}

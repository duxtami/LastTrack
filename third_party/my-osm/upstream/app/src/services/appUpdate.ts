import { useEffect, useState } from "react";
import { CONFIG } from "../config";
import { timeoutSignal } from "../utils/signals";
import { nativePlugin } from "./native";

// ---------------------------------------------------------------------------
// « Une version plus récente existe » (demande du 25 décembre 2026).
//
// L'application **prévient et ouvre le téléchargement dans le navigateur** ;
// elle n'installe rien : ni permission d'installer, ni contournement des
// contrôles de F-Droid. Posée par un magasin (F-Droid, Obtainium…), c'est lui
// qui la met à jour, et rien de ceci n'apparaît. GitHub n'est contacté qu'au
// bouton, ou à l'ouverture une fois par jour si on l'a demandé.
// ---------------------------------------------------------------------------

const DAILY_KEY = "osm-local:update-daily";
const CHECKED_KEY = "osm-local:update-checked";
const SKIPPED_KEY = "osm-local:update-skipped";
const DAY_MS = 24 * 3600_000;

export interface AppUpdate {
  version: string;
  url: string;
}

/** Le numéro d'une version, comparable ; une version finale passe devant toutes ses alphas. */
function rank(version: string): number | null {
  const m = /^v?(\d+)\.(\d+)\.(\d+)(?:-alpha\.(\d+))?$/.exec(version);
  return m && ((Number(m[1]) * 100 + Number(m[2])) * 100 + Number(m[3])) * 10_000 + (m[4] ? Number(m[4]) : 9999);
}

/** La plus récente des releases GitHub, si elle dépasse `current`. Pure, testée. */
export function newerRelease(releases: unknown, current: string, music: boolean): AppUpdate | null {
  let best: AppUpdate | null = null;
  let bestRank = rank(current) ?? Infinity;
  for (const release of Array.isArray(releases) ? (releases as Record<string, unknown>[]) : []) {
    const tag = typeof release?.tag_name === "string" ? release.tag_name : "";
    const tagRank = rank(tag);
    if (tagRank === null || tagRank <= bestRank) continue;
    const version = tag.replace(/^v/, "");
    const file = `MY-OSM-${version}${music ? "" : "-no-music"}.apk`;
    const assets = Array.isArray(release.assets) ? (release.assets as { name?: unknown }[]) : [];
    bestRank = tagRank;
    // Les adresses se construisent, elles ne se lisent pas dans la réponse. Sans l'APK de cette édition : la page de la version.
    best = {
      version,
      url: assets.some((asset) => asset?.name === file)
        ? `${CONFIG.PROJECT_URL}/releases/download/${tag}/${file}`
        : `${CONFIG.PROJECT_URL}/releases/tag/${tag}`,
    };
  }
  return best;
}

/** L'APK complet de cette même version, pour l'édition sans musique. */
export const FULL_EDITION_URL = `${CONFIG.PROJECT_URL}/releases/download/v${__APP_VERSION__}/MY-OSM-${__APP_VERSION__}.apk`;

/** Interroge GitHub. Lève si la réponse manque : « à jour » ne se dit pas sans savoir. */
export async function checkForUpdate(): Promise<AppUpdate | null> {
  const res = await fetch(CONFIG.RELEASES_API_URL, { signal: timeoutSignal(10_000) });
  if (!res.ok) throw new Error(`Versions indisponibles (${res.status})`);
  const update = newerRelease(await res.json(), __APP_VERSION__, __MUSIC__);
  store(CHECKED_KEY, String(Date.now()));
  return update;
}

/** Installée à la main (navigateur, câble) : personne d'autre ne la met à jour. */
export function installedByHand(installer: string | null): boolean {
  return installer === null || installer.endsWith("packageinstaller");
}

/** Vrai si l'application doit s'occuper elle-même de ses mises à jour. */
export function useHandlesUpdates(): boolean {
  const [handles, setHandles] = useState(false);
  useEffect(() => {
    const plugin = nativePlugin<{ getInstaller: () => unknown }>("AppSource");
    if (!plugin) return;
    void Promise.resolve(plugin.getInstaller()).then(
      (result) => setHandles(installedByHand((result as { installer?: string | null } | null)?.installer ?? null)),
      () => {} // origine inconnue : on se tait
    );
  }, []);
  return handles;
}

function read(key: string): string | null {
  try {
    return localStorage.getItem(key);
  } catch {
    return null;
  }
}

function store(key: string, value: string): void {
  try {
    localStorage.setItem(key, value);
  } catch {
    /* le réglage ne sera pas retenu */
  }
}

export const dailyCheckEnabled = () => read(DAILY_KEY) === "1";
export const setDailyCheck = (on: boolean) => store(DAILY_KEY, on ? "1" : "0");

/** À l'ouverture, une fois par jour, si on l'a demandé. Un échec ne dit rien. */
export function useDailyUpdate(): { offer: AppUpdate | null; dismiss: () => void } {
  const handles = useHandlesUpdates();
  const [offer, setOffer] = useState<AppUpdate | null>(null);
  useEffect(() => {
    if (!handles || !dailyCheckEnabled() || Date.now() - Number(read(CHECKED_KEY) ?? 0) < DAY_MS) return;
    checkForUpdate().then(
      (update) => update && update.version !== read(SKIPPED_KEY) && setOffer(update),
      () => {}
    );
  }, [handles]);
  return {
    offer,
    dismiss: () => {
      if (offer) store(SKIPPED_KEY, offer.version);
      setOffer(null);
    },
  };
}

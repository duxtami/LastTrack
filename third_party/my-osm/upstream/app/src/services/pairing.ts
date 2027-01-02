import { CONFIG } from "../config";
import { serverAddress } from "./sync";

// ---------------------------------------------------------------------------
// Relier un téléphone en scannant un QR code.
//
// Le QR code mène à la page du **serveur** (`http://…/#lier=CODE`), pas à une
// adresse propre à l'application : beaucoup d'appareils photo n'ouvrent que les
// liens web. Cette page propose alors d'ouvrir l'application (`myosm-sync:`),
// qui demande confirmation. Le code voyage après le `#` : le navigateur ne
// l'envoie pas au serveur, il ne traîne dans aucun journal.
// ---------------------------------------------------------------------------

export interface Pairing {
  url: string;
  code: string;
}

const CODE = /^[A-Z0-9]{4}-?[A-Z0-9]{4}$/i;

/** Ce que porte le QR code. */
export const pairingPage = ({ url, code }: Pairing) => `${url}/#lier=${code}`;

/** Le lien qui ouvre l'application Android ; sans elle, ou trop ancienne, la page de téléchargement. */
export function pairingAppLink({ url, code }: Pairing): string {
  const releases = encodeURIComponent(`${CONFIG.PROJECT_URL}/releases`);
  return `intent://lier?${new URLSearchParams({ url, code })}#Intent;scheme=myosm-sync;package=org.osmlocal.plans;S.browser_fallback_url=${releases};end`;
}

/** L'adresse et le code d'un lien `myosm-sync:` ; `null` si l'un des deux ne vaut rien. */
export function readPairingLink(link: string): Pairing | null {
  if (!link.startsWith("myosm-sync:")) return null;
  const query = new URLSearchParams(link.split("?")[1]);
  const url = serverAddress(query.get("url") ?? "");
  const code = query.get("code") ?? "";
  return url && CODE.test(code) ? { url, code } : null;
}

function fromPage(): Pairing | null {
  const code = window.location.hash.slice("#lier=".length);
  if (!window.location.hash.startsWith("#lier=") || !CODE.test(code)) return null;
  // Retiré tout de suite : recharger la page ne doit pas reproposer un code déjà servi.
  window.history.replaceState(null, "", window.location.pathname);
  return { url: window.location.origin, code };
}

/** Le code du QR par lequel on est arrivé sur la version Docker. */
export const pagePairing = __TARGET__ === "docker" ? fromPage() : null;

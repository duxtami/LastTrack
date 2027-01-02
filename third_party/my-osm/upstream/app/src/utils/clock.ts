import { currentLocale } from "../i18n";

// ---------------------------------------------------------------------------
// L'heure d'un lieu. Un départ de Vienne se lit à l'heure de Vienne, même sur
// un téléphone resté à celle de Chicago (relecture F-Droid du 24 décembre 2026).
// ---------------------------------------------------------------------------

const wallFormats = new Map<string, Intl.DateTimeFormat>();

/** L'heure affichée par l'horloge d'un fuseau à cet instant, en millisecondes comme si elle était en UTC. */
export function wallClock(instant: number, timeZone: string): number {
  let format = wallFormats.get(timeZone);
  if (!format) {
    format = new Intl.DateTimeFormat("en-US", {
      timeZone,
      hourCycle: "h23",
      year: "numeric",
      month: "numeric",
      day: "numeric",
      hour: "numeric",
      minute: "numeric",
      second: "numeric",
    });
    wallFormats.set(timeZone, format);
  }
  const parts: Record<string, number> = {};
  for (const { type, value } of format.formatToParts(instant)) parts[type] = Number(value);
  return Date.UTC(parts.year, parts.month - 1, parts.day, parts.hour, parts.minute, parts.second);
}

/** L'inverse : l'instant où l'horloge du fuseau affiche `wall`. */
export function fromWallClock(wall: number, timeZone: string): number {
  // Deux passes : le décalage lu à la première peut être celui d'avant un changement d'heure.
  const guess = wall - (wallClock(wall, timeZone) - wall);
  return wall - (wallClock(guess, timeZone) - guess);
}

/** « 20:23 », à l'heure du fuseau donné, sinon à celle du téléphone. */
export function formatClock(date: Date, timeZone?: string): string {
  const options = { hour: "2-digit", minute: "2-digit" } as const;
  try {
    return date.toLocaleTimeString(currentLocale(), { ...options, timeZone });
  } catch {
    // Fuseau inconnu d'une vieille WebView : l'heure du téléphone vaut mieux qu'une page cassée.
    return date.toLocaleTimeString(currentLocale(), options);
  }
}

/** Vrai si l'horloge du lieu ne dit pas la même heure que le téléphone : il faut alors le préciser. */
export function isOtherClock(date: Date, timeZone?: string): boolean {
  return formatClock(date, timeZone) !== formatClock(date);
}

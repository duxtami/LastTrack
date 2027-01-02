import { useCallback, useEffect, useState } from "react";
import type { TravelMode } from "../config";
import type { LonLat, Place } from "../types";
import { distance } from "./geo";

// ---------------------------------------------------------------------------
// Reprendre un trajet interrompu (demande du 3 décembre 2026).
//
// Android tue volontiers une application passée derrière une autre, et l'on
// ferme parfois la sienne d'un geste : au lancement suivant, la navigation
// avait disparu et il fallait tout rechercher. Pendant une navigation, son mode
// et sa destination sont donc tenus à jour dans le stockage de l'appareil ; ils
// en sont retirés quand elle s'arrête, l'application vivante. Ce qui s'y trouve
// encore au lancement est un trajet coupé en route, et il se propose — il ne
// repart pas tout seul (choix de l'utilisateur).
//
// Seule la destination est gardée : les étapes intermédiaires d'un parcours ne
// sont pas reprises.
// ---------------------------------------------------------------------------

const KEY = "osm-local:nav-resume";

/** Au-delà, ce n'est plus le même trajet : on ne propose rien. */
export const RESUME_MAX_AGE_MS = 2 * 3600 * 1000;

/** À moins de cela de la destination, on y est : rien à reprendre, en mètres. */
const ARRIVED_METERS = 150;

/** Cadence à laquelle l'heure du relevé est tenue à jour pendant la navigation. */
const BEAT_MS = 60_000;

export interface ResumeTrip {
  mode: TravelMode;
  place: Place;
  /** Dernier instant où la navigation était en cours, à une minute près. */
  at: number;
}

/** Ce qui se propose, d'après ce qui était écrit : fonction pure, testée. */
export function resumable(stored: unknown, now: number): ResumeTrip | null {
  const trip = stored as Partial<ResumeTrip> | null;
  if (!trip || typeof trip !== "object") return null;
  if (typeof trip.at !== "number" || typeof trip.mode !== "string") return null;
  if (!trip.place || typeof trip.place.lon !== "number" || typeof trip.place.lat !== "number") return null;
  // Une heure dans le futur n'est pas un relevé : l'horloge a été changée.
  if (trip.at > now || now - trip.at > RESUME_MAX_AGE_MS) return null;
  return trip as ResumeTrip;
}

/** Vrai si l'on est déjà à destination : l'appli fermée une fois garé, par exemple. */
export function alreadyThere(trip: ResumeTrip, position: LonLat): boolean {
  return distance(position, trip.place) < ARRIVED_METERS;
}

function read(): ResumeTrip | null {
  try {
    return resumable(JSON.parse(localStorage.getItem(KEY) ?? "null"), Date.now());
  } catch {
    return null;
  }
}

function forget() {
  try {
    localStorage.removeItem(KEY);
  } catch {
    // Stockage refusé : il n'y avait rien d'écrit non plus.
  }
}

/**
 * Tient le relevé pendant une navigation (`mode` et `place` non nuls), et rend
 * le trajet qui était en cours quand l'application s'est fermée.
 */
export function useResumeTrip(mode: TravelMode | null, place: Place | null): { offer: ResumeTrip | null; dismiss: () => void } {
  // Lu une fois, au montage : avant que la navigation suivante n'écrive le sien.
  const [offer, setOffer] = useState(read);

  useEffect(() => {
    if (!mode || !place) return;
    const write = () => {
      try {
        localStorage.setItem(KEY, JSON.stringify({ mode, place, at: Date.now() } satisfies ResumeTrip));
      } catch {
        // Stockage plein : pas de reprise cette fois, la navigation continue.
      }
    };
    write();
    const timer = window.setInterval(write, BEAT_MS);
    // En quittant l'écran : c'est là qu'Android tue l'application.
    document.addEventListener("visibilitychange", write);
    return () => {
      window.clearInterval(timer);
      document.removeEventListener("visibilitychange", write);
      // Arrêtée ou arrivée, l'application vivante : il n'y a rien à reprendre.
      forget();
    };
  }, [mode, place]);

  const dismiss = useCallback(() => {
    setOffer(null);
    forget();
  }, []);

  return { offer, dismiss };
}

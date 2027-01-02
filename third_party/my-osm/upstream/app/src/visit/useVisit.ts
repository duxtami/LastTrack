import { useCallback, useEffect, useState } from "react";
import type { TravelMode } from "../config";
import type { VisitShape } from "./order";
import { localSaved, remoteApplied } from "../services/syncEvents";

// ---------------------------------------------------------------------------
// Le mode Visite : un dossier de « Lieux enregistrés » devient une liste de
// visite, chaque lieu « à faire », « fait » ou « de côté ».
//
// L'avancement est gardé **par dossier** et d'une sortie à l'autre : on
// ferme la visite le soir, on la rouvre le lendemain là où on en était. Il ne
// tient que des identifiants de lieux : un lieu retiré du dossier sort de la
// visite sans rien laisser derrière lui qui compte.
// ---------------------------------------------------------------------------

export type VisitStatus = "todo" | "done" | "aside";

/**
 * Ce qui a été lancé depuis la visite, pour le recalculer quand on saute un
 * lieu : un seul lieu (« Point suivant », ou un lieu touché dans la liste) ou
 * le parcours optimisé, avec sa forme et son mode.
 */
export interface VisitPlan {
  kind: "next" | "tour";
  mode: TravelMode;
  shape: VisitShape;
  /** Le lieu d'arrivée de la forme « end ». */
  endId: string | null;
  /** Les lieux visés, dans l'ordre ; le premier qui reste est celui où l'on va. */
  order: string[];
  /** Sautés pendant cette sortie : toujours « à faire », mais plus visés. */
  skipped: string[];
}

interface Progress {
  done: string[];
  aside: string[];
}

interface Stored {
  folderId: string | null;
  plan: VisitPlan | null;
  progress: Record<string, Progress>;
}

const KEY = "osm-local:visit";
const EMPTY: Progress = { done: [], aside: [] };

function read(): Stored {
  try {
    const raw = JSON.parse(localStorage.getItem(KEY) ?? "null") as Partial<Stored> | null;
    if (raw && typeof raw === "object" && raw.progress && typeof raw.progress === "object") {
      return { folderId: typeof raw.folderId === "string" ? raw.folderId : null, plan: raw.plan ?? null, progress: raw.progress };
    }
  } catch {
    /* illisible ou indisponible : on repart d'une visite vierge */
  }
  return { folderId: null, plan: null, progress: {} };
}

export function useVisit() {
  const [stored, setStored] = useState<Stored>(read);
  useEffect(() => {
    try {
      localStorage.setItem(KEY, JSON.stringify(stored));
    } catch {
      /* stockage plein ou privé : l'avancement vaut pour cette session */
    }
    localSaved.emit();
  }, [stored]);
  useEffect(() => remoteApplied.on(() => setStored((current) => ({ ...current, progress: read().progress }))), []);

  const progress = (stored.folderId && stored.progress[stored.folderId]) || EMPTY;

  const statusOf = useCallback(
    (placeId: string): VisitStatus => (progress.done.includes(placeId) ? "done" : progress.aside.includes(placeId) ? "aside" : "todo"),
    [progress]
  );

  const setStatus = useCallback((placeId: string, status: VisitStatus) => {
    setStored((current) => {
      if (!current.folderId) return current;
      const was = current.progress[current.folderId] ?? EMPTY;
      const next: Progress = {
        done: was.done.filter((id) => id !== placeId).concat(status === "done" ? [placeId] : []),
        aside: was.aside.filter((id) => id !== placeId).concat(status === "aside" ? [placeId] : []),
      };
      return { ...current, progress: { ...current.progress, [current.folderId]: next } };
    });
  }, []);

  return {
    folderId: stored.folderId,
    plan: stored.plan,
    statusOf,
    setStatus,
    open: useCallback((folderId: string) => setStored((current) => ({ ...current, folderId, plan: null })), []),
    /** Ferme la visite ; ce qui est fait et mis de côté reste pour la prochaine fois. */
    close: useCallback(() => setStored((current) => ({ ...current, folderId: null, plan: null })), []),
    /** Tout redevient « à faire ». */
    reset: useCallback(
      () =>
        setStored((current) => {
          if (!current.folderId) return current;
          const { [current.folderId]: _dropped, ...rest } = current.progress;
          return { ...current, progress: rest, plan: null };
        }),
      []
    ),
    setPlan: useCallback((plan: VisitPlan | null) => setStored((current) => ({ ...current, plan })), []),
  };
}

export type Visit = ReturnType<typeof useVisit>;

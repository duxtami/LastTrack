import { useState } from "react";
import { ArrowLeft, Navigation, Route, X } from "lucide-react";
import type { BookmarkFolder, SavedPlace } from "../hooks/useBookmarks";
import type { TravelMode } from "../config";
import type { LonLat } from "../types";
import { useI18n } from "../i18n";
import { useBackClose } from "../hooks/useBackClose";
import { distance } from "../navigation/geo";
import { formatDistance } from "../utils/format";
import { tourLength, visitOrder, type VisitShape } from "./order";
import type { Visit, VisitStatus } from "./useVisit";

// ---------------------------------------------------------------------------
// Le panneau de la visite (maquette « Mode Visite » du 15 octobre 2026) : la
// liste des lieux du dossier, « Point suivant » — le plus proche des lieux à
// faire — et « Parcours optimisé », qui ouvre l'itinéraire par tous les lieux
// restants dans le meilleur ordre trouvé. Les distances de la liste sont à vol
// d'oiseau ; la vraie, par la rue, est celle du panneau d'itinéraire.
// ---------------------------------------------------------------------------

const MODES: TravelMode[] = ["walking", "cycling", "transit", "driving"];
const SHAPES: VisitShape[] = ["loop", "free", "end"];
/** L'ordre de la liste : à faire, puis fait, puis de côté. */
const RANK: Record<VisitStatus, number> = { todo: 0, done: 1, aside: 2 };

interface VisitPanelProps {
  folder: BookmarkFolder;
  visit: Visit;
  here: LonLat | null;
  /** Va vers un lieu ; sans identifiant, le plus proche des lieux à faire. */
  onGo: (placeId?: string) => void;
  onTour: (mode: TravelMode, shape: VisitShape, endId: string | null) => void;
  onClose: () => void;
}

export function VisitPanel({ folder, visit, here, onGo, onTour, onClose }: VisitPanelProps) {
  const { t, tp } = useI18n();
  const [tourOpen, setTourOpen] = useState(false);
  const [shape, setShape] = useState<VisitShape>("loop");
  const [mode, setMode] = useState<TravelMode>("walking");
  const [endId, setEndId] = useState<string | null>(null);
  useBackClose(true, tourOpen ? () => setTourOpen(false) : onClose);

  const rows = folder.places
    .map((place) => ({ place, status: visit.statusOf(place.id), meters: here ? distance(here, place) : null }))
    .sort((a, b) => RANK[a.status] - RANK[b.status] || (a.meters ?? 0) - (b.meters ?? 0));
  const todo = rows.filter((row) => row.status === "todo");
  const done = rows.filter((row) => row.status === "done").length;
  const aside = rows.filter((row) => row.status === "aside").length;
  const next = todo[0];

  // L'arrivée choisie : un lieu du dossier, même fait ou de côté (l'hôtel).
  const end = shape === "end" ? (folder.places.find((place) => place.id === endId) ?? folder.places[0]) : undefined;
  const preview = (() => {
    if (!tourOpen || !todo.length) return null;
    const places = todo.map((row) => row.place).filter((place) => place.id !== end?.id);
    const start = here ?? places[0] ?? end;
    if (!start) return null;
    const order = visitOrder<SavedPlace>(start, places, shape, end);
    const finish = shape === "loop" ? [start] : end ? [end] : [];
    return { order, meters: tourLength([start, ...order, ...finish]) };
  })();

  function cycle(place: SavedPlace, status: VisitStatus) {
    visit.setStatus(place.id, status === "todo" ? "aside" : "todo");
  }

  const summary = [
    tp("visit.todo", todo.length),
    done ? tp("visit.doneCount", done) : "",
    aside ? tp("visit.asideCount", aside) : "",
  ]
    .filter(Boolean)
    .join(" · ");

  return (
    <section className="visit-panel" aria-label={t("visit.title", { name: folder.name })}>
      <div className="visit-head">
        {tourOpen ? (
          <button className="visit-icon" onClick={() => setTourOpen(false)} aria-label={t("visit.back")}>
            <ArrowLeft size={18} />
          </button>
        ) : (
          <span className="visit-dot" style={{ background: folder.color }} />
        )}
        <div className="visit-title">
          <strong>{tourOpen ? t("visit.tour") : folder.name}</strong>
          <span>{summary}</span>
        </div>
        <button className="visit-icon" onClick={onClose} aria-label={t("visit.close")} title={t("visit.close")}>
          <X size={18} />
        </button>
      </div>

      {tourOpen ? (
        <div className="visit-tour">
          <div className="segmented visit-segmented" role="radiogroup" aria-label={t("visit.shape")}>
            {SHAPES.map((option) => (
              <button key={option} role="radio" aria-checked={shape === option} className={`segmented-option ${shape === option ? "is-active" : ""}`} onClick={() => setShape(option)}>
                {t(`visit.shape.${option}`)}
              </button>
            ))}
          </div>
          {shape === "end" && (
            <label className="visit-end">
              <span>{t("visit.endAt")}</span>
              <select value={end?.id ?? ""} onChange={(e) => setEndId(e.target.value)}>
                {folder.places.map((place) => (
                  <option key={place.id} value={place.id}>
                    {place.name}
                  </option>
                ))}
              </select>
            </label>
          )}
          <div className="visit-modes" role="radiogroup" aria-label={t("visit.mode")}>
            {MODES.map((option) => (
              <button key={option} role="radio" aria-checked={mode === option} className={`visit-chip ${mode === option ? "is-active" : ""}`} onClick={() => setMode(option)}>
                {t(`route.${option}`)}
              </button>
            ))}
          </div>
          {preview ? (
            <div className="visit-preview">
              <strong>{t("visit.previewLength", { count: preview.order.length, distance: formatDistance(preview.meters) })}</strong>
              <span>
                {[...preview.order.map((place) => place.name), shape === "loop" ? t("visit.backToStart") : (end?.name ?? "")]
                  .filter(Boolean)
                  .join(" → ")}
              </span>
            </div>
          ) : (
            <p className="visit-empty">{t("visit.nothingLeft")}</p>
          )}
          <button className="visit-primary" disabled={!preview?.order.length} onClick={() => onTour(mode, shape, shape === "end" ? (end?.id ?? null) : null)}>
            <Route size={17} />
            {t("visit.showTour")}
          </button>
        </div>
      ) : (
        <>
          <div className="visit-actions">
            <button className="visit-primary" disabled={!next} onClick={() => onGo()}>
              <Navigation size={16} />
              <span>
                {t("visit.next")}
                {next && <small>{next.meters === null ? next.place.name : `${next.place.name} · ${formatDistance(next.meters)}`}</small>}
              </span>
            </button>
            <button className="visit-secondary" disabled={!todo.length} onClick={() => setTourOpen(true)}>
              {t("visit.tour")}
            </button>
          </div>

          <ul className="visit-list">
            {rows.map(({ place, status, meters }) => (
              <li key={place.id} className={`visit-row is-${status}`}>
                <span className="visit-row-dot" />
                <button className="visit-row-name" onClick={() => onGo(place.id)} disabled={status !== "todo"} title={t("visit.goTo", { name: place.name })}>
                  <strong>{place.name}</strong>
                  <span>{status === "done" ? t("visit.visited") : status === "aside" ? t("visit.setAside") : meters === null ? "" : t("visit.at", { distance: formatDistance(meters) })}</span>
                </button>
                {/* « Fait » se pose tout seul en arrivant ; le toucher le défait. */}
                <button className="visit-row-chip" onClick={() => (status === "done" ? visit.setStatus(place.id, "todo") : cycle(place, status))}>
                  {t(`visit.chip.${status}`)}
                </button>
              </li>
            ))}
          </ul>

          {(done > 0 || aside > 0) && (
            <button className="visit-reset" onClick={visit.reset}>
              {t("visit.reset")}
            </button>
          )}
        </>
      )}
    </section>
  );
}

interface VisitBarProps {
  targetName: string | null;
  /** Le rang du lieu visé parmi ceux de la visite (hors « de côté »), et leur nombre. */
  step: { no: number; count: number } | null;
  /** Le temps jusqu'au lieu visé, en secondes ; `null` tant que la navigation ne le sait pas. */
  seconds: number | null;
  /** Les lieux d'après, dans l'ordre (deux au plus). */
  then: string[];
  /** La hauteur occupée par la barre du bas de la navigation, en pixels. */
  bottom: number;
  onSkip: () => void;
  onAside: () => void;
  onFinish: () => void;
}

/**
 * Pendant la navigation d'une visite, la carte « étape » de la maquette du
 * 15 octobre : rang, temps jusqu'au lieu visé, les suivants ; puis sauter le
 * lieu, le mettre de côté, ou finir. En bas : le bandeau du haut reste aux
 * consignes de direction (choix du 9 décembre 2026, proto `parcours/proto-etape`).
 */
export function VisitBar({ targetName, step, seconds, then, bottom, onSkip, onAside, onFinish }: VisitBarProps) {
  const { t } = useI18n();
  return (
    <div className="visit-bar" role="group" aria-label={t("visit.barLabel")} style={{ bottom }}>
      {targetName && (
        <div className="visit-bar-head">
          {step && (
            <div className="visit-bar-step">
              <small>{t("visit.step")}</small>
              <strong>
                {step.no}/{step.count}
              </strong>
            </div>
          )}
          <div className="visit-bar-text">
            <span className="visit-bar-target">
              {seconds !== null ? t("visit.minutesTo", { min: Math.max(1, Math.round(seconds / 60)), name: targetName }) : t("visit.heading", { name: targetName })}
            </span>
            {then.length > 0 && <span className="visit-bar-then">{t("visit.then", { names: then.join(", ") })}</span>}
          </div>
        </div>
      )}
      <div className="visit-bar-actions">
        <button onClick={onSkip}>{t("visit.skip")}</button>
        <button onClick={onAside}>{t("visit.aside")}</button>
        <button className="is-finish" onClick={onFinish}>
          {t("visit.finish")}
        </button>
      </div>
    </div>
  );
}

import { useLatest } from "../hooks/useLatest";
import { sameLineLabel, useFollowedBoarding, type FollowedBoarding } from "../transport/journeyFocus";
import { useEffect, useRef, useState } from "react";
import { ChevronDown, TrainFront } from "lucide-react";
import { CONFIG } from "../config";
import type { Departure, DepartureGroup, LineDepartures } from "../transport/departuresView";
import { NoProviderError } from "../transport/orchestrator";
import { sourceName } from "../transport/sources";
import { rememberStopLines } from "../transport/stopLinesStore";
import { loadDepartures, loadStationLines } from "../transport/stations";
import type { LineChip } from "../utils/markerImage";
import type { Place } from "../types";
import { t, tp, useI18n } from "../i18n";
import { formatClock } from "../utils/clock";

// ---------------------------------------------------------------------------
// Prochains passages à un arrêt ou dans une gare.
//
// Un encart par ligne ; déplié, il donne un encart par destination, tous modes
// confondus — le sens de circulation n'est pas fiable dans la source (voir
// `services/idfm.ts`). Chaque encart annonce le prochain passage, et se déplie
// à son tour sur ceux d'après.
// ---------------------------------------------------------------------------

/**
 * Vrai quand aucune source n'a été interrogée faute de clé : c'est une clé qui
 * manque, pas une panne, et la fiche le dit autrement.
 */
function missingKeyOnly(error: unknown): boolean {
  return (
    error instanceof NoProviderError &&
    error.attempts.some((attempt) => attempt.outcome === "skipped-key") &&
    error.attempts.every((attempt) => attempt.outcome === "skipped-key" || attempt.outcome === "unsupported")
  );
}

/** Lignes déclarées à l'arrêt dont aucune n'a rendu de passage. */
function silentLines(declared: LineChip[], withDepartures: LineDepartures[]): LineChip[] {
  const speaking = new Set(withDepartures.map((line) => line.label));
  return declared.filter((line) => !speaking.has(line.label));
}

/** « à quai », « dans 4 min », ou l'heure quand l'attente dépasse une heure. */
function formatWait(departure: Departure): string {
  if (departure.cancelled) return t("departures.cancelled");
  // « À quai » est un constat : un horaire théorique ne peut que le prévoir.
  if (departure.minutes <= 0) return t(departure.realtime ? "departures.atPlatform" : "departures.dueNow");
  if (departure.minutes < 60) return t("departures.inMinutes", { minutes: departure.minutes });
  return formatTime(departure);
}

function formatTime(departure: Pick<Departure, "at" | "timeZone">): string {
  return formatClock(departure.at, departure.timeZone);
}

/**
 * Temps réel ou horaire théorique. Un point plein pour ce que la source mesure,
 * un cercle pour ce qu'elle prévoit : São Paulo ne publie que des horaires
 * théoriques, et un « dans 3 min » ne doit pas y passer pour une mesure.
 */
function QualityMark({ departure }: { departure: Departure }) {
  const { t } = useI18n();
  const label = t(departure.realtime ? "departures.realtime" : "departures.scheduled");
  return (
    <span
      className={`departure-quality ${departure.realtime ? "is-live" : "is-scheduled"}`}
      role="img"
      aria-label={label}
      title={label}
    />
  );
}

function LineBadge({ line }: { line: LineDepartures }) {
  return (
    <span className="line-badge" style={{ background: line.color, color: line.textColor }}>
      {line.label}
    </span>
  );
}

/** À moins de deux minutes de l'heure du trajet, c'est le passage qu'on prend. */
const isFollowed = (departure: Departure | undefined, followed: FollowedBoarding | null | undefined) =>
  !!departure && !!followed && Math.abs(departure.at.getTime() - followed.departure.getTime()) <= 120_000;

function GroupCard({ group, followed }: { group: DepartureGroup; followed?: FollowedBoarding | null }) {
  const { t } = useI18n();
  // La direction qui porte le passage du trajet s'ouvre d'elle-même.
  const [open, setOpen] = useState(() => group.departures.slice(1).some((departure) => isFollowed(departure, followed)));
  const next = group.departures[0];
  // Le premier passage est déjà annoncé sur la ligne repliée : le dépli montre
  // ce qui vient **après**, sinon la première ligne du tableau ne dirait rien
  // de neuf.
  const rest = group.departures.slice(1, 1 + CONFIG.IDFM_MAX_DEPARTURES);

  return (
    <div className="departure-group">
      <button className="departure-summary" onClick={() => setOpen((prev) => !prev)} aria-expanded={open}>
        <span className="departure-direction">{group.label}</span>
        <span className={`departure-next ${next ? "" : "is-ended"} ${isFollowed(next, followed) ? "is-followed" : ""}`}>
          {next ? formatWait(next) : t("departures.ended")}
        </span>
        {next && !next.cancelled && <QualityMark departure={next} />}
        <ChevronDown size={16} className={`departure-chevron ${open ? "is-open" : ""}`} />
      </button>

      {open && rest.length === 0 && <p className="departure-none">{t("departures.noneAfter")}</p>}

      {open && rest.length > 0 && (
        <ul className="departure-list">
          {rest.map((departure, index) => (
            <li
              key={`${departure.at.toISOString()}-${index}`}
              className={`${departure.cancelled ? "is-cancelled" : ""} ${isFollowed(departure, followed) ? "is-followed" : ""}`}
            >
              <span className="departure-wait">{formatWait(departure)}</span>
              {!departure.cancelled && <QualityMark departure={departure} />}
              <span className="departure-time">{formatTime(departure)}</span>
              {departure.platform && (
                <span className="departure-platform">{t("departures.platform", { platform: departure.platform })}</span>
              )}
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}

/**
 * Une ligne et ses destinations.
 *
 * L'ouverture est tenue par le parent : une seule ligne reste dépliée à la
 * fois, sans quoi la fiche d'un arrêt bien desservi s'allongerait sur plusieurs
 * écrans. Les destinations d'une même ligne, elles, se déplient librement — on
 * compare volontiers deux directions du même bus. Replier une ligne démonte ses
 * destinations, qui repartent donc fermées à la réouverture.
 */
function LineCard({
  line,
  open,
  onToggle,
  followed,
}: {
  line: LineDepartures;
  open: boolean;
  onToggle: () => void;
  /** La montée du trajet suivi, si c'est par cette ligne (`journeyFocus.ts`). */
  followed?: FollowedBoarding | null;
}) {
  const { t } = useI18n();
  // Le passage le plus proche, toutes directions confondues : c'est ce que
  // l'encart annonce tant qu'il est replié.
  const next = line.groups.flatMap((group) => group.departures)[0];

  return (
    <div className={`line-card ${followed ? "is-followed" : ""}`}>
      {followed && (
        <p className="line-followed">
          {t("departures.yourJourney", { time: formatTime({ at: followed.departure, timeZone: followed.timeZone }) })}
        </p>
      )}
      <button className="line-summary" onClick={onToggle} aria-expanded={open}>
        <LineBadge line={line} />
        <span className={`departure-next ${next ? "" : "is-ended"}`}>
          {next ? formatWait(next) : t("departures.ended")}
        </span>
        {next && !next.cancelled && <QualityMark departure={next} />}
        <ChevronDown size={16} className={`departure-chevron ${open ? "is-open" : ""}`} />
      </button>

      {open && (
        <div className="line-groups">
          {line.groups.map((group) => (
            <GroupCard key={group.key} group={group} followed={followed} />
          ))}
        </div>
      )}
    </div>
  );
}

type State =
  | { status: "loading" }
  | { status: "done"; lines: LineDepartures[]; source: string }
  | { status: "noKey" }
  | { status: "error" };

/**
 * Une ligne desservant l'arrêt dont la source ne dit rien.
 *
 * Le référentiel et le temps réel ne couvrent pas le même périmètre : à
 * Châtelet-Les Halles, le premier annonce les RER A, B et D, le second ne
 * diffuse par moments que le A et le B. La ligne muette est donc affichée, en
 * retrait, plutôt que passée sous silence — sans quoi on la cherche en vain.
 */
function SilentLine({ line }: { line: LineChip }) {
  const { t } = useI18n();

  return (
    <div className="line-card is-silent">
      <div className="line-summary">
        <span className="line-badge" style={{ background: line.color, color: line.textColor }}>
          {line.label}
        </span>
        <span className="departure-next is-ended">{t("departures.silentLine")}</span>
      </div>
    </div>
  );
}

interface TransitDeparturesProps {
  place: Place;
  /** Prévient du dépli d'une ligne, pour que la carte en trace le parcours. */
  onLineFocus: (line: { lineId: string; color: string } | null) => void;
  /**
   * Change à chaque nouveau contact sur l'arrêt déjà ouvert : les passages sont
   * alors redemandés, sans passer par le cache.
   */
  refreshToken: number;
}

export function TransitDepartures({ place, onLineFocus, refreshToken }: TransitDeparturesProps) {
  const { t } = useI18n();
  // Le trajet suivi monte-t-il ici ? Sa ligne est alors mise en avant.
  const followed = useFollowedBoarding(place);
  const followedRef = useLatest(followed);
  // La phrase entoure un `<code>` : lue sans variable, elle se coupe sur `{file}`.
  const noKeyNote = t("departures.noKey").split("{file}");
  const [state, setState] = useState<State>({ status: "loading" });
  // Ligne dépliée, s'il y en a une : l'accordéon se joue à ce niveau.
  const [openLine, setOpenLine] = useState<string | null>(null);
  // Au-delà de `DEPARTURES_VISIBLE_LINES`, les lignes restent repliées derrière
  // un bouton : une grande gare en aligne seize, et la fiche passait l'écran.
  const [showAllLines, setShowAllLines] = useState(false);
  // Lignes déclarées à l'arrêt par le référentiel, pour repérer les muettes.
  const [stopLines, setStopLines] = useState<LineChip[]>([]);

  // Le composant est monté par arrêt (clé sur l'identifiant du lieu, côté
  // fiche) : l'état part donc de « chargement » sans avoir à le réinitialiser.
  // Le lieu est lu par une ref : seule son identité d'arrêt commande la
  // requête. Sans cela, le moindre rendu du parent relancerait la recherche et
  // refermerait la ligne dépliée.
  const placeRef = useRef(place);
  useEffect(() => {
    placeRef.current = place;
  }, [place]);

  useEffect(() => {
    const controller = new AbortController();
    let cancelled = false;
    // Le référentiel des lignes est interrogé en parallèle : il dit ce qui
    // dessert l'arrêt, le temps réel ce qui y passe. L'écart entre les deux est
    // précisément ce qu'on veut montrer.
    loadStationLines(placeRef.current, controller.signal)
      .then((lines) => {
        if (!cancelled) setStopLines(lines);
      })
      .catch(() => {
        /* sans cette liste, la fiche se contente des lignes qui répondent */
      });

    loadDepartures(placeRef.current, controller.signal)
      .then(({ lines, source }) => {
        if (cancelled) return;
        setState({ status: "done", lines, source });
        rememberStopLines(placeRef.current.id, lines);
        // Un arrêt qui ne voit passer qu'une ligne s'ouvre directement dessus.
        // Et celui où l'on va monter s'ouvre sur la ligne du trajet.
        const mine = followedRef.current;
        const wanted = mine ? lines.find((line) => sameLineLabel(line.label, mine.label)) : undefined;
        setOpenLine(wanted?.lineId ?? (lines.length === 1 ? lines[0].lineId : null));
      })
      .catch((error) => {
        if (!cancelled) setState({ status: missingKeyOnly(error) ? "noKey" : "error" });
      });
    return () => {
      cancelled = true;
      controller.abort();
    };
  }, [place.id, followedRef]);

  // Nouveau contact sur l'arrêt déjà ouvert : on redemande les passages. Les
  // précédents restent affichés, estompés, le temps de la réponse — la fiche ne
  // repasse pas par « Recherche… » — et la ligne dépliée le reste si elle passe
  // toujours. Le jeton du montage ne compte pas : l'effet ci-dessus vient de
  // lancer le chargement initial. On compare au jeton du montage, et non au
  // dernier vu, pour que le double montage de `StrictMode` relance bien la
  // requête qu'il vient d'annuler.
  const [refresh, setRefresh] = useState<"idle" | "running" | "failed">("idle");
  const mountTokenRef = useRef(refreshToken);
  useEffect(() => {
    if (refreshToken === mountTokenRef.current) return;
    const controller = new AbortController();
    let cancelled = false;
    setRefresh("running");
    loadDepartures(placeRef.current, controller.signal, { fresh: true })
      .then(({ lines, source }) => {
        if (cancelled) return;
        setState({ status: "done", lines, source });
        rememberStopLines(placeRef.current.id, lines);
        setOpenLine((current) => {
          if (current && lines.some((line) => line.lineId === current)) return current;
          return lines.length === 1 ? lines[0].lineId : null;
        });
        setRefresh("idle");
      })
      .catch(() => {
        if (!cancelled) setRefresh("failed");
      });
    return () => {
      cancelled = true;
      controller.abort();
    };
  }, [refreshToken]);

  // Le tracé suit la ligne dépliée, et s'efface avec elle — y compris quand la
  // fiche se ferme, qui démonte ce composant.
  useEffect(() => {
    const line = state.status === "done" ? state.lines.find((candidate) => candidate.lineId === openLine) : undefined;
    onLineFocus(line ? { lineId: line.lineId, color: line.color } : null);
    return () => onLineFocus(null);
  }, [openLine, state, onLineFocus]);

  // Seule source de la région et sans clé : autant le dire clairement plutôt
  // que de laisser un vide — la fonctionnalité existe, il lui manque une clé
  // personnelle et gratuite. Là où une autre source répond (Transitous), la
  // clé manquante ne se voit pas.
  // La ligne du trajet suivi passe en tête : sur un arrêt à dix lignes, elle
  // pouvait être cachée derrière « autres lignes ».
  const orderedLines =
    state.status === "done" && followed
      ? [...state.lines].sort(
          (a, b) => Number(sameLineLabel(b.label, followed.label)) - Number(sameLineLabel(a.label, followed.label)),
        )
      : state.status === "done"
        ? state.lines
        : [];

  if (state.status === "noKey") {
    return (
      <div className="departures">
        <div className="departures-title">
          <TrainFront size={16} />
          {t("departures.title")}
        </div>
        {/* La phrase entoure un élément mis en avant : on la coupe sur son
            propre marqueur plutôt que d'en faire deux clés. On y insère le
            chemin dans le menu — `.env.local` n'existe pas sur un téléphone. */}
        <p className="departures-note">
          {noKeyNote[0]}
          <strong>{t("apikeys.where")}</strong>
          {noKeyNote[1]}
        </p>
      </div>
    );
  }

  return (
    <div className={`departures ${refresh === "running" ? "is-refreshing" : ""}`} aria-busy={refresh === "running"}>
      <div className="departures-title">
        <TrainFront size={16} />
        {t("departures.title")}
      </div>

      {refresh === "failed" && state.status === "done" && (
        <p className="departures-note">{t("departures.refreshError")}</p>
      )}
      {state.status === "loading" && <p className="departures-note">{t("departures.loading")}</p>}
      {state.status === "error" && <p className="departures-note">{t("departures.error")}</p>}
      {state.status === "done" && state.lines.length === 0 && (
        <p className="departures-note">{t("departures.none")}</p>
      )}
      {state.status === "done" && silentLines(stopLines, state.lines).length > 0 && (
        <>
          {silentLines(stopLines, state.lines).map((line) => (
            <SilentLine key={`silent-${line.label}`} line={line} />
          ))}
          <p className="departures-note is-aside">{t("departures.silentNote")}</p>
        </>
      )}

      {state.status === "done" &&
        (showAllLines ? orderedLines : orderedLines.slice(0, CONFIG.DEPARTURES_VISIBLE_LINES)).map((line) => (
          <LineCard
            key={line.lineId}
            line={line}
            followed={followed && sameLineLabel(line.label, followed.label) ? followed : null}
            open={openLine === line.lineId}
            onToggle={() => setOpenLine((current) => (current === line.lineId ? null : line.lineId))}
          />
        ))}

      {state.status === "done" && state.lines.length > CONFIG.DEPARTURES_VISIBLE_LINES && (
        <button
          className="departures-more"
          aria-expanded={showAllLines}
          onClick={() => {
            // Replier les autres lignes replie aussi celle qui était dépliée parmi
            // elles : son tracé ne doit pas rester sur la carte, ligne invisible.
            if (showAllLines) {
              const hidden = orderedLines.slice(CONFIG.DEPARTURES_VISIBLE_LINES).map((line) => line.lineId);
              setOpenLine((current) => (current && hidden.includes(current) ? null : current));
            }
            setShowAllLines((all) => !all);
          }}
        >
          {showAllLines
            ? t("departures.fewerLines")
            : tp("departures.moreLines", state.lines.length - CONFIG.DEPARTURES_VISIBLE_LINES)}
          <ChevronDown size={15} className={`departure-chevron ${showAllLines ? "is-open" : ""}`} />
        </button>
      )}

      {/* D'où viennent ces horaires, et comment lire les deux marques. */}
      {state.status === "done" && state.lines.length > 0 && (
        <p className="departures-source">
          <span className="departures-legend">
            <span className="departure-quality is-live" aria-hidden="true" />
            {t("departures.realtime")}
          </span>
          <span className="departures-legend">
            <span className="departure-quality is-scheduled" aria-hidden="true" />
            {t("departures.scheduledShort")}
          </span>
          <span className="departures-source-name" title={t("departures.source", { source: sourceName(state.source) })}>
            {sourceName(state.source)}
          </span>
        </p>
      )}
    </div>
  );
}

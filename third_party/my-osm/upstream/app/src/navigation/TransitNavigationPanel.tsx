import { BellRing, ChevronLeft, ChevronRight, Flag, Footprints, Play, Square, X } from "lucide-react";
import { useEffect, useRef, type CSSProperties } from "react";
import type { StationExit } from "./exits";
import { useNavBannerRef, useNavDockRef } from "./dockClearance";
import { MusicCard } from "./music/MusicCard";
import type { TransitStep } from "./transitSteps";
import type { TransitLine, TransitStop } from "../transport/journeyView";
import { setGetOffAlertEnabled, useGetOffAlertEnabled, useTransitStationsEnabled } from "./settings";
import { formatClock, navPlural, useNav } from "./strings";
import { exitLabel, type TransitNavSession } from "./useTransitNavigation";
import { setTransitPanelCollapsed, useTransitPanelCollapsed } from "./transitPanel";

// ---------------------------------------------------------------------------
// Ce qu'on a sous les yeux dans le couloir.
//
// Deux blocs, comme le guidage à pied : le **geste à faire** en haut, là où le
// regard se porte, et **la suite du trajet** en bas, sous le pouce.
//
// La liste du bas ne montre que ce qui reste. Une action franchie disparaît —
// c'est la demande, et c'est aussi ce qui rend la liste lisible d'un coup d'œil
// dans une rame bondée : ce qui est encore écrit est ce qu'il reste à faire.
//
// Le geste du haut change avec l'action en cours, et c'est le découpage de
// `transitSteps.ts` qui le donne : marcher, monter, descendre, arriver. Dans le
// véhicule, c'est donc bien la station de descente qui s'affiche, et non la
// ligne qu'on vient de prendre.
// ---------------------------------------------------------------------------

/** Glissement minimal sur la poignée pour réduire ou rouvrir le panneau. */
const SWIPE_PX = 24;

export function TransitNavigationPanel({ session }: { session: TransitNavSession }) {
  const { nav } = useNav();
  // Hauteur de la colonne du bas, lue par `App` pour y ranger les boutons de droite.
  const dockRef = useNavDockRef();
  // Bas du bandeau, lu par la feuille de style pour y ranger le burger et la météo.
  const bannerRef = useNavBannerRef();
  const { current, upcoming, offset } = session;
  const stationList = useTransitStationsEnabled();
  // Réduit : la carte en grand, la musique et les commandes restent (voir `transitPanel.ts`).
  const collapsed = useTransitPanelCollapsed();
  // Chaque navigation repart le panneau ouvert. Sur `active`, pas sur le
  // trajet : celui-ci change d'identité à chaque recalage d'horaire (jusqu'à
  // deux fois par minute dans un train), et le panneau réduit se rouvrait seul.
  useEffect(() => setTransitPanelCollapsed(false), [session.active]);
  const swipe = useRef<{ y: number; swiped: boolean }>({ y: 0, swiped: false });

  if (!session.active || !current) return null;

  return (
    <>
      <div className="nav-banner" ref={bannerRef}>
        <Instruction
          step={current}
          next={session.upcoming[0] ?? null}
          stopsLeft={session.stopsLeft}
          exit={session.exit}
          connection={session.connection}
        />
        {/* Une étape regardée aux flèches se dit, avec le chemin du retour :
            sans cela, elle passerait pour celle où l'on est. */}
        {/* Retenu par la porte de la montée, ou en plein recalcul : le bandeau
            dit pourquoi il ne suit pas l'horaire (`transitGuide.ts`). */}
        {session.replanning ? (
          <p className="nav-banner-note">{nav("transit.replanning")}</p>
        ) : session.hold ? (
          <p className="nav-banner-note">{nav(session.hold === "waiting" ? "transit.holdWaiting" : "transit.holdWalking")}</p>
        ) : session.replanned ? (
          <p className="nav-banner-note">{nav("transit.replanned")}</p>
        ) : null}
        {offset !== 0 && (
          <p className="nav-banner-note">
            {nav(offset > 0 ? "transit.viewingAhead" : "transit.viewingBehind")}
            <button className="transit-resync" onClick={session.follow}>
              {nav("transit.resync")}
            </button>
          </p>
        )}
      </div>

      <div className="nav-dock" ref={dockRef}>
        {/* Musique en cours : l'encart n'existe que s'il y en a une (voir `music/`). */}
        <MusicCard mode="transit" />
        <div className={`nav-bar is-transit ${collapsed ? "is-collapsed" : ""}`}>
          {/* La poignée : un toucher bascule, un glissement vers le bas réduit,
              vers le haut rouvre. Sur elle seule — la liste du dessous défile. */}
          <button
            className="transit-handle"
            aria-expanded={!collapsed}
            aria-label={nav(collapsed ? "transit.expand" : "transit.collapse")}
            onPointerDown={(e) => {
              swipe.current = { y: e.clientY, swiped: false };
              e.currentTarget.setPointerCapture(e.pointerId);
            }}
            onPointerUp={(e) => {
              const dy = e.clientY - swipe.current.y;
              if (Math.abs(dy) < SWIPE_PX) return;
              swipe.current.swiped = true;
              setTransitPanelCollapsed(dy > 0);
            }}
            onClick={() => {
              if (swipe.current.swiped) swipe.current.swiped = false;
              else setTransitPanelCollapsed(!collapsed);
            }}
          >
            <span aria-hidden="true" />
          </button>
          {/* Les deux contenus restent montés et glissent l'un sur l'autre
              (`.transit-fold`, transition de hauteur) : basculer de l'un à
              l'autre d'un coup faisait sauter le panneau. */}
          <div className={`transit-fold is-summary ${collapsed ? "is-open" : ""}`} aria-hidden={!collapsed} inert={!collapsed}>
            <div>
              {upcoming[0] && (
                <p className="transit-summary">
                  <span className="transit-step-time">{formatClock(clockOf(upcoming[0]))}</span>
                  <Badge step={upcoming[0]} />
                  <span className="transit-step-text">{shortText(upcoming[0], nav)}</span>
                </p>
              )}
            </div>
          </div>
          <div className={`transit-fold is-list ${collapsed ? "" : "is-open"}`} aria-hidden={collapsed} inert={collapsed}>
            <div>
          <div className="transit-remaining">
            {stationList && session.rideStops.length > 1 && (
              <Stations stops={session.rideStops} fraction={session.rideFraction} color={current.line?.color} />
            )}
            {(current.kind === "board" || current.kind === "alight") && <GetOffSwitch />}
            <h3 className="transit-remaining-title">
              {upcoming.length ? nav("transit.remaining") : nav("transit.done")}
            </h3>
            <ol className="transit-steps">
              {upcoming.map((step, rank) => (
                <li key={`${step.legIndex}-${step.kind}-${rank}`} className="transit-step">
                  <span className="transit-step-time">{formatClock(clockOf(step))}</span>
                  <Badge step={step} />
                  <span className="transit-step-text">{shortText(step, nav)}</span>
                </li>
              ))}
            </ol>
          </div>
            </div>
          </div>

          <div className="nav-bar-main">
            {/* Deux flèches pour regarder les autres étapes, sans changer
                celle où l'on est. */}
            <div className="transit-nudge">
              <button onClick={session.back} aria-label={nav("transit.previous")}>
                <ChevronLeft size={16} />
              </button>
              <button onClick={session.advance} aria-label={nav("transit.next")}>
                <ChevronRight size={16} />
              </button>
            </div>

            {/* Comme pour la marche, la simulation n'existe qu'en
                développement : ici elle accélère l'horloge, seul moteur d'un
                trajet en transports. */}
            {import.meta.env.DEV && (
              <button
                className={`nav-sim ${session.simulating ? "is-on" : ""}`}
                onClick={session.toggleSimulation}
                aria-label={session.simulating ? nav("sim.stop") : nav("sim.start")}
                title={session.simulating ? nav("sim.stop") : nav("sim.start")}
              >
                {session.simulating ? <Square size={14} /> : <Play size={14} />}
              </button>
            )}

            <button className="nav-stop" onClick={session.stop}>
              <X size={16} />
              {nav("nav.stop")}
            </button>
          </div>
        </div>
      </div>
    </>
  );
}

/**
 * Les stations de la ligne en cours, comme sur le plan au-dessus des portes
 * (demande explicite, 13 octobre 2026 ; réglable dans « Modes ») : un trait à
 * la couleur de la ligne, un point par station, et la descente en gras au
 * bout. **Sans heure de passage** (demande explicite, 15 octobre 2026) : celle
 * du train prévu trompait quand on en avait pris un autre. Une station passée disparaît, comme les
 * actions de la liste : ce qui est écrit est ce qui reste.
 *
 * **Un point bleu dit où l'on est**, sans un mot (demande explicite) : posé sur
 * la première station tant qu'on y est, il glisse le long du trait vers la
 * suivante à mesure qu'on avance (`fraction`, de 0 à 1), puis la liste remonte
 * d'un cran et il repart du haut. Pas de point sur une étape regardée aux
 * flèches (`fraction` nul) : on n'y est pas.
 */
function Stations({ stops, fraction, color }: { stops: TransitStop[]; fraction: number | null; color: string | undefined }) {
  const { nav } = useNav();
  return (
    <>
      <h3 className="transit-remaining-title">{nav("transit.stations")}</h3>
      <ol className="transit-stations" style={{ "--step-color": color } as CSSProperties}>
        {stops.map((stop, rank) => {
          const last = rank === stops.length - 1;
          return (
            <li key={`${stop.name}-${stop.at.getTime()}`} className={`transit-station ${last ? "is-last" : ""}`}>
              <span className="transit-station-dot" aria-hidden="true">
                {rank === 0 && fraction !== null && (
                  <span className="transit-station-here" style={{ top: `${50 + Math.min(1, Math.max(0, fraction)) * 100}%` }} />
                )}
              </span>
              <span className="transit-station-name">
                {stop.name}
                {last && <em>{nav("transit.stationGetOff")}</em>}
              </span>
            </li>
          );
        })}
      </ol>
    </>
  );
}

/**
 * L'alerte de descente, sous la liste des stations, comme le « Get off alert »
 * de Citymapper : le même réglage que dans « Modes », à portée de pouce.
 */
function GetOffSwitch() {
  const { nav } = useNav();
  const on = useGetOffAlertEnabled();
  return (
    <button className="transit-getoff" onClick={() => setGetOffAlertEnabled(!on)} role="switch" aria-checked={on}>
      <BellRing size={15} />
      <span>{nav("transit.getOffAlert")}</span>
      <span className={`toggle-switch is-small ${on ? "is-on" : ""}`} aria-hidden="true">
        <span className="toggle-switch-knob" />
      </span>
    </button>
  );
}

/**
 * L'heure écrite en face d'une action : celle du **geste**, pas celle où
 * l'action devient courante. « Descendre à Auber » s'écrit à l'arrivée du
 * train, et non à son départ — l'heure où le guidage se met à
 * l'afficher. De même, « Prendre le A » s'écrit au départ du train.
 */
function clockOf(step: TransitStep): Date {
  return step.kind === "board" || step.kind === "alight" ? step.until : step.at;
}

/** La pastille d'une action : la ligne à ses couleurs, ou le pictogramme. */
function Badge({ step }: { step: TransitStep }) {
  if (step.kind === "walk") {
    return (
      <span className="transit-badge is-walk">
        <Footprints size={13} />
      </span>
    );
  }
  if (step.kind === "arrive") {
    return (
      <span className="transit-badge is-arrive">
        <Flag size={13} />
      </span>
    );
  }
  return (
    <span
      className="line-badge"
      style={{ background: step.line?.color, color: step.line?.textColor }}
    >
      {step.line?.label}
    </span>
  );
}

type Nav = ReturnType<typeof useNav>["nav"];

/** Le geste à faire, en grand. */
function Instruction({
  step,
  next,
  stopsLeft,
  exit,
  connection,
}: {
  step: TransitStep;
  /** L'action d'après : elle complète la marche qui mène à un arrêt. */
  next: TransitStep | null;
  stopsLeft: number | null;
  exit: StationExit | null;
  connection: TransitLine | null;
}) {
  const { nav } = useNav();
  const title = shortText(step, nav);

  // La ligne du dessous répond à « et ensuite ? » : la direction et l'heure de
  // départ avant de monter, ce qui reste à parcourir une fois dedans.
  const aside: string[] = [];
  // Une marche qui mène à un arrêt annonce **déjà la ligne**. Mesuré sur un
  // trajet réel : Navitia fait parfois arriver la marche à la seconde même du
  // départ, si bien que l'action « monter » ne dure rien et que le bandeau
  // passerait directement de « marcher » à « descendre » — on n'aurait jamais
  // lu quelle ligne prendre.
  if (step.kind === "walk" && next?.kind === "board") {
    if (next.line?.label) {
      aside.push(nav("transit.board", { line: next.line.label, place: next.place }));
    }
    if (next.direction) aside.push(nav("transit.direction", { direction: next.direction }));
  }
  if (step.kind === "board") {
    if (step.direction) aside.push(nav("transit.direction", { direction: step.direction }));
  }
  // **L'heure du prochain passage, dans sa capsule bleue** (demande explicite,
  // 13 octobre 2026) : c'est le seul chiffre qui presse — on court ou non —, et
  // noyé en gris au bout de la ligne de direction il ne se lisait pas en marchant.
  const departure = step.kind === "board" ? step.until : step.kind === "walk" && next?.kind === "board" ? next.until : null;
  if (step.kind === "alight") {
    if (stopsLeft !== null) aside.push(navPlural("transit.stopsLeft", stopsLeft));
    aside.push(nav("transit.arriveAt", { time: formatClock(step.until) }));
  }

  return (
    <div className="nav-maneuver" style={{ "--step-color": step.line?.color } as CSSProperties}>
      <span className={`nav-maneuver-icon is-${step.kind}`}>
        {step.kind === "walk" ? (
          <Footprints size={26} />
        ) : step.kind === "arrive" ? (
          <Flag size={26} />
        ) : (
          <span className="transit-icon-badge">{step.line?.label ?? "?"}</span>
        )}
      </span>
      <div className="nav-maneuver-text">
        <span className="nav-maneuver-instruction is-transit">{title}</span>
        {aside.length > 0 && <span className="transit-aside">{aside.join(" · ")}</span>}
        {departure && (
          <span className="transit-exit is-departure">{nav("transit.departsAt", { time: formatClock(departure) })}</span>
        )}
        {/* La sortie n'apparaît que sur une descente, et seulement là où la
            station en déclare une : un arrêt de bus n'en a pas. */}
        {step.kind === "alight" && exit && <span className="transit-exit">{exitLabel(exit, nav)}</span>}
        {/* Correspondance sans sortie : la ligne à chercher sur le fléchage. */}
        {step.kind === "alight" && !exit && connection && (
          <span className="transit-exit is-connection">
            {nav("transit.connection", { line: `${connection.mode} ${connection.label}`.trim() })}
          </span>
        )}
      </div>
    </div>
  );
}

/** Une action dans la liste du bas : une ligne, sans détail. */
function shortText(step: TransitStep, nav: Nav): string {
  const minutes = Math.max(1, Math.round((step.durationSeconds ?? 0) / 60));
  switch (step.kind) {
    case "walk":
      return step.place ? nav("transit.walkTo", { minutes, place: step.place }) : nav("transit.walk", { minutes });
    case "board":
      return step.line?.label
        ? nav("transit.board", { line: step.line.label, place: step.place })
        : nav("transit.boardPlain", { place: step.place });
    case "alight":
      return nav("transit.alight", { place: step.place });
    default:
      return step.place ? nav("transit.arrivedAt", { place: step.place }) : nav("transit.arrived");
  }
}


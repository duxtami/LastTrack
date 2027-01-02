import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { CONFIG, maxWaypoints, type TravelMode } from "../config";
import { getRoute } from "../services/routing";
import { journeyToRoute, type TransitJourney } from "../transport/journeyView";
import { loadJourneys } from "../transport/journeys";
import { isTransitStop } from "../services/idfm";
import { t } from "../i18n";
import { distance } from "../navigation/geo";
import type { LonLat, Place, RouteResult, RouteStop, RouteStopMarker, StopEdit, TripWhen } from "../types";

// ---------------------------------------------------------------------------
// L'itinéraire : les points du parcours, le mode, le calcul, les étapes et leurs
// repères sur la carte. Sorti d'`App` sans rien changer — `App` en reprend les
// mêmes noms. La position de l'appareil est passée d'en haut.
// ---------------------------------------------------------------------------

/** En deçà, un nouveau relevé ne refait pas le trajet : le GPS tremble d'une dizaine de mètres. */
const MOVED_METERS = 100;

export function useItinerary(devicePosition: LonLat | null, positionAt: number | null, locate: () => void) {
  // Le parcours entier, dans l'ordre : départ, étapes, arrivée. **Un seul
  // tableau**, et non trois états — le départ et l'arrivée se déplacent dans
  // l'ordre comme les étapes, ce qu'un départ et une arrivée tenus à part
  // rendraient impossible. Vide tant qu'aucun itinéraire n'est ouvert.
  //
  // L'ordre est un choix de l'utilisateur : aucun moteur ne le réarrange (voir
  // `services/routing.ts`).
  const [stops, setStops] = useState<RouteStop[]>([]);
  // La question posée par le panneau (« depuis quelle adresse ? »), s'il y en
  // a une. Elle est tenue ici et non dans le panneau parce qu'elle **arme la
  // carte** : tant qu'elle est ouverte, un clic sur la carte y répond.
  const [editingStop, setEditingStop] = useState<StopEdit | null>(null);
  const [routeMode, setRouteMode] = useState<TravelMode>("driving");
  // Deux moteurs, deux états : OSRM rend un tracé, Navitia rend des trajets
  // horaires parmi lesquels choisir. Le tracé passé à la carte est déduit de
  // l'un ou de l'autre selon le mode.
  const [roadRoute, setRoadRoute] = useState<RouteResult | null>(null);
  const [journeys, setJourneys] = useState<TransitJourney[] | null>(null);
  const [journeyIndex, setJourneyIndex] = useState(0);
  // « Partir plus tard » : l'heure de départ ou d'arrivée voulue, `null` pour maintenant.
  const [when, setWhen] = useState<TripWhen>(null);
  const [routeLoading, setRouteLoading] = useState(false);
  const [routeError, setRouteError] = useState<string | null>(null);

  // La question ouverte, relue **après** le géocodage inverse d'un clic : entre
  // le clic et le nom de l'endroit, l'utilisateur a pu refermer l'éditeur, et
  // on ne doit pas répondre à une question retirée.
  const editingStopRef = useRef(editingStop);
  editingStopRef.current = editingStop;

  const itineraryOpen = stops.length > 0;
  // Relu par le calcul, qui ne dépend que des coordonnées (`routeKey`).
  const stopsRef = useRef(stops);
  stopsRef.current = stops;

  // « Ma position » n'est prise que **fraîche**. La géolocalisation garde son
  // dernier relevé, même vieux de plusieurs heures et même quand un nouveau
  // échoue : un départ tiré de là proposait un trajet depuis un quartier
  // quitté depuis longtemps. Quand « Ma position » entre dans le
  // parcours, on retient l'instant, on redemande un relevé si le dernier est
  // trop vieux, et l'on n'accepte qu'une position relevée depuis — le panneau
  // attend, puis demande un départ si le GPS ne répond pas. Une fois le
  // parcours ouvert, la position ne se périme plus : le trajet affiché ne doit
  // pas disparaître parce que deux minutes ont passé.
  //
  // **Sauf quand on revient au panneau** (`refreshCurrentLocation`) : fin
  // d'une navigation, ou retour dans l'application. Le 15 octobre 2026, le
  // panneau ouvert à Ranelagh est resté dessous pendant une heure de
  // transports, et le trajet vélo calculé à l'arrivée partait encore de
  // Ranelagh — 20 km au lieu de quelques centaines de mètres. Le trajet
  // affiché reste le temps du nouveau relevé, et n'est refait que si l'on a
  // bougé de plus de `MOVED_METERS`.
  const hasCurrentStop = stops.some((stop) => stop.kind === "current");
  const [fixSince, setFixSince] = useState<number | null>(null);
  const latestFix = useRef({ positionAt, locate });
  latestFix.current = { positionAt, locate };
  useEffect(() => {
    if (!hasCurrentStop) {
      setFixSince(null);
      return;
    }
    const since = Date.now() - CONFIG.ROUTE_POSITION_MAX_AGE_MS;
    setFixSince(since);
    const { positionAt: at, locate: relocate } = latestFix.current;
    if (at === null || at < since) relocate();
  }, [hasCurrentStop]);
  const fresh =
    devicePosition && positionAt !== null && fixSince !== null && positionAt >= fixSince ? devicePosition : null;
  // Le point retenu pour le calcul : il ne suit un relevé frais que s'il a
  // bougé, et survit à une nouvelle demande le temps qu'elle aboutisse.
  // Mis à jour pendant le rendu, en comparant au point retenu (patron « valeur
  // du rendu précédent » de React).
  const [held, setHeld] = useState<LonLat | null>(null);
  const moved = fresh !== null && (held === null || distance(held, fresh) > MOVED_METERS);
  if (!hasCurrentStop && held) setHeld(null);
  else if (hasCurrentStop && moved) setHeld(fresh);
  const position = !hasCurrentStop ? null : moved ? fresh : held;

  const refreshCurrentLocation = useCallback(() => {
    if (!hasCurrentStop) return;
    const { positionAt: at, locate: relocate } = latestFix.current;
    if (at !== null && at >= Date.now() - CONFIG.ROUTE_POSITION_MAX_AGE_MS) return;
    setFixSince(Date.now());
    relocate();
  }, [hasCurrentStop]);

  // Retour dans l'application, parcours ouvert : on a pu changer de quartier.
  useEffect(() => {
    if (!hasCurrentStop) return;
    const onVisible = () => {
      if (document.visibilityState === "visible") refreshCurrentLocation();
    };
    document.addEventListener("visibilitychange", onVisible);
    return () => document.removeEventListener("visibilitychange", onVisible);
  }, [hasCurrentStop, refreshCurrentLocation]);

  /**
   * Les coordonnées de chaque point du parcours, dans l'ordre. `null` là où
   * elles ne sont pas encore connues — la position de l'appareil tant que la
   * géolocalisation n'a pas répondu.
   */
  const stopCoords: (LonLat | null)[] = stops.map((stop) =>
    stop.kind === "current" ? position : { lon: stop.place.lon, lat: stop.place.lat }
  );

  /** Vrai tant qu'un point du parcours attend la géolocalisation. */
  const awaitingLocation = stops.some((stop) => stop.kind === "current") && !position;

  function handleCloseItinerary() {
    setStops([]);
    setEditingStop(null);
    setRoadRoute(null);
    setJourneys(null);
    setRouteError(null);
    // Sans cela, l'itinéraire du lendemain partait à l'heure choisie la veille.
    setWhen(null);
  }

  /** Remplace un point du parcours par un lieu, sans changer son rang. */
  function handlePickStop(index: number, place: Place) {
    setStops((current) => current.map((stop, at) => (at === index ? { kind: "place", place } : stop)));
  }

  /**
   * Fait d'un point du parcours « ma position ». **Un seul point peut l'être** :
   * passer deux fois par soi-même n'aurait pas de sens, et les deux repères se
   * superposeraient sur la carte. Le refus est ici autant que dans l'interface
   * — qui n'offre alors pas le choix — pour qu'aucun appel ne puisse le
   * contourner.
   */
  function handleUseCurrentLocation(index: number) {
    setStops((current) =>
      current.some((stop, at) => at !== index && stop.kind === "current")
        ? current
        : current.map((stop, at) => (at === index ? { kind: "current" } : stop))
    );
  }

  /** Ajoute une étape à la fin du parcours, juste avant l'arrivée. */
  function handleAddStop(place: Place) {
    setStops((current) => {
      if (current.length - 2 >= maxWaypoints(routeMode)) return current;
      const next = [...current];
      next.splice(next.length - 1, 0, { kind: "place", place });
      return next;
    });
  }

  /**
   * Retire un point du parcours. Un parcours a besoin de deux points : le
   * refus est ici, et pas seulement dans l'interface, pour qu'aucun appel ne
   * puisse laisser un itinéraire sans arrivée.
   */
  function handleRemoveStop(index: number) {
    setStops((current) => (current.length <= 2 ? current : current.filter((_, at) => at !== index)));
    // La question désigne sa cible par son rang, et la suppression renumérote :
    // sans ce recalage, elle porterait sur le voisin.
    setEditingStop((current) => {
      if (typeof current !== "number") return current;
      if (current === index) return null;
      return current > index ? current - 1 : current;
    });
  }

  /**
   * Déplace un point d'un rang, vers le haut (`-1`) ou vers le bas (`+1`).
   * Le départ et l'arrivée se déplacent comme les étapes : descendre le départ
   * fait de la première étape le nouveau point de départ.
   */
  function handleMoveStop(index: number, delta: -1 | 1) {
    // Un échange de rangs ferait pointer la question sur le voisin : on
    // remplacerait un point en croyant en modifier un autre.
    setEditingStop(null);
    setStops((current) => {
      const target = index + delta;
      if (target < 0 || target >= current.length) return current;
      const next = [...current];
      [next[index], next[target]] = [next[target], next[index]];
      return next;
    });
  }

  // Le parcours complet, du départ à l'arrivée en passant par les étapes. C'est
  // cette liste que les deux moteurs reçoivent : OSRM l'enchaîne en un appel,
  // la source tronçon par tronçon (voir `transport/journeys.ts`). `null` tant qu'un
  // point manque — il n'y a pas de demi-parcours à calculer.
  const routePoints: LonLat[] | null =
    itineraryOpen && stopCoords.every((coords): coords is LonLat => coords !== null)
      ? (stopCoords as LonLat[])
      : null;

  // Ce qui, du parcours, justifie un recalcul : les coordonnées et leur ordre.
  // Renommer une étape ou remplacer un lieu par un autre au même point ne doit
  // pas coûter un appel — en transports, il est prélevé sur un quota.
  const routeKey = routePoints?.map((p) => `${p.lon},${p.lat}`).join(";") ?? null;
  const whenKey = when ? `${when.kind}@${when.at}` : "";

  // Calcule / recalcule l'itinéraire quand le parcours ou le mode changent. En
  // transports, c'est la source de la région qui répond, sur les horaires du moment (voir
  // `transport/journeys.ts`) ; ailleurs, OSRM.
  useEffect(() => {
    if (!routePoints) return;
    const points = routePoints;
    // En transports, chaque étape coûte un appel sur le quota partagé : un
    // parcours de cinquante lieux, bâti à pied, n'y passe pas.
    if (routeMode === "transit" && points.length - 2 > CONFIG.MAX_WAYPOINTS) {
      setJourneys(null);
      setRouteLoading(false);
      setRouteError(t("itinerary.transitTooMany", { count: CONFIG.MAX_WAYPOINTS }));
      return;
    }
    const controller = new AbortController();
    let cancelled = false;
    setRouteLoading(true);
    setRouteError(null);
    // Le résultat précédent s'efface : sans cela, le tracé d'un mode restait
    // sur la carte pendant qu'on en calculait un autre.
    if (routeMode === "transit") setJourneys(null);
    else setRoadRoute(null);

    const request =
      routeMode === "transit"
        ? loadJourneys(
            // Une station choisie comme point du parcours se désigne comme
            // telle : viser son seul point fait descendre à l'arrêt d'avant.
            points.map((point, index) => {
              const stop = stopsRef.current[index];
              return stop?.kind === "place" && isTransitStop(stop.place) ? { ...point, station: stop.place } : point;
            }),
            controller.signal,
            when
          ).then((list) => {
            if (cancelled) return;
            setJourneys(list);
            setJourneyIndex(0);
          })
        : getRoute(routeMode, points).then((r) => {
            if (!cancelled) setRoadRoute(r);
          });

    request
      .catch((e) => {
        if (cancelled || controller.signal.aborted) return;
        setRouteError(e instanceof Error ? e.message : t("error.unknown"));
      })
      .finally(() => {
        if (!cancelled) setRouteLoading(false);
      });
    return () => {
      cancelled = true;
      controller.abort();
    };
    // L'heure voulue ne recalcule que les transports : le tracé routier d'OSRM
    // n'en dépend pas, et l'estimation TomTom a son propre appel (`useCarEta`).
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [routeKey, routeMode, routeMode === "transit" ? whenKey : ""]);

  // Trajet en transports retenu, et tracé qui en découle : un tronçon par
  // étape, à la couleur de la ligne. Mémorisé, faute de quoi la carte
  // redessinerait le trajet à chaque rendu.
  const selectedJourney = routeMode === "transit" ? (journeys?.[journeyIndex] ?? null) : null;
  // Rien tant que « Ma position » attend son premier relevé : le tracé d'avant
  // partait d'un point qui n'est plus dans le parcours.
  const route = useMemo(
    () =>
      awaitingLocation ? null : routeMode === "transit" ? (selectedJourney ? journeyToRoute(selectedJourney) : null) : roadRoute,
    [awaitingLocation, routeMode, selectedJourney, roadRoute]
  );

  // Les repères du parcours sur la carte. Le rôle vient du **rang dans le
  // parcours entier**, pas de la place dans cette liste : un point dont on
  // ignore encore la position (la géolocalisation en vol) en est absent sans
  // que ses voisins changent de couleur pour autant.
  //
  // Mémorisé sur les seules positions : la carte retire et repose tous ses
  // repères quand la liste change d'identité, et la reconstruire à chaque rendu
  // les ferait clignoter à chaque frappe dans le champ de recherche.
  const stopMarkerKey = stops
    .map((stop, index) => {
      const coords = stopCoords[index];
      return `${stop.kind === "current" ? "@" : stop.place.id}:${coords ? `${coords.lon},${coords.lat}` : ""}`;
    })
    .join("|");
  const stopMarkers: RouteStopMarker[] = useMemo(
    () =>
      stops.flatMap((_, index) => {
        const coords = stopCoords[index];
        if (!coords) return [];
        const role: RouteStopMarker["role"] =
          index === 0 ? "origin" : index === stops.length - 1 ? "destination" : "step";
        return [{ ...coords, role, rank: index }];
      }),
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [stopMarkerKey]
  );

  /**
   * Répond, s'il y a une question ouverte, par le lieu désigné. Rend vrai
   * quand la réponse a été prise — l'appelant sait alors qu'il n'a rien
   * d'autre à faire du clic.
   *
   * La question est relue dans sa ref : entre un clic sur la carte et le nom
   * que le géocodage inverse lui donne, l'éditeur a pu être refermé.
   */
  function answerStopPicker(place: Place): boolean {
    const target = editingStopRef.current;
    if (target === null) return false;
    if (target === "new") handleAddStop(place);
    else handlePickStop(target, place);
    setEditingStop(null);
    return true;
  }

  return {
    refreshCurrentLocation,
    stops,
    setStops,
    editingStop,
    setEditingStop,
    routeMode,
    setRouteMode,
    journeys,
    journeyIndex,
    setJourneyIndex,
    when,
    setWhen,
    routeLoading,
    routeError,
    itineraryOpen,
    awaitingLocation,
    routePoints,
    selectedJourney,
    route,
    stopMarkers,
    answerStopPicker,
    handleCloseItinerary,
    handlePickStop,
    handleUseCurrentLocation,
    handleAddStop,
    handleRemoveStop,
    handleMoveStop,
  };
}

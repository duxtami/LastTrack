import { useEffect, useState } from "react";
import { getTrafficEvents } from "../../services/traffic";
import type { Path } from "../progress";
import { eventsOnRoute, type RouteEvent } from "./incidents";

/** Les événements, et l'instant de leur relevé : c'est lui qui dit si « 08:05 » est d'aujourd'hui. */
export interface RouteEvents {
  at: number;
  events: RouteEvent[];
}

const NONE: RouteEvents = { at: 0, events: [] };

/**
 * Les événements officiels sur l'itinéraire affiché, **avant de partir** : le
 * panneau les dit sous la durée. `path` doit garder son identité d'un rendu à
 * l'autre (un état ou un `useMemo`) : c'est lui qui relance la lecture.
 *
 * Rangés avec le tracé qui les a produits, comme `useCarEta` : changer de
 * destination ne laisse pas une seconde les alertes de l'ancienne.
 */
export function useRouteEvents(path: Path | null): RouteEvents {
  const [state, setState] = useState<{ path: Path; found: RouteEvents } | null>(null);

  useEffect(() => {
    if (!path) return;
    let cancelled = false;
    getTrafficEvents()
      .then((events) => {
        const at = Date.now();
        if (!cancelled) setState({ path, found: { at, events: eventsOnRoute(events, path, 0, at) } });
      })
      .catch(() => {
        // Flux injoignable : le panneau n'annonce rien, comme avant.
      });
    return () => {
      cancelled = true;
    };
  }, [path]);

  return path && state?.path === path ? state.found : NONE;
}

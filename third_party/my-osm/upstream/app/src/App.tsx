import { setFollowedJourney } from "./transport/journeyFocus";
import { lazy, Suspense, useCallback, useEffect, useMemo, useRef, useState } from "react";
import { MapView } from "./components/MapView";
import { SearchBar } from "./components/SearchBar";
import { PlaceSheet, type DetailsStatus } from "./components/PlaceSheet";
import { ItineraryPanel } from "./components/ItineraryPanel";
import { FirstRunNotice } from "./components/FirstRunNotice";
import { firstRunSeen } from "./services/firstRun";
import { pagePairing } from "./services/pairing";
import { LocateButton } from "./components/LocateButton";
import { AppMenu } from "./components/AppMenu";
import { MapOptionsMenu } from "./components/MapOptionsMenu";
import { FilterMenu } from "./components/FilterMenu";
import { MapStatus, type PoiStatus } from "./components/MapStatus";
import { WeatherCard } from "./components/WeatherCard";
import { CompassButton } from "./components/CompassButton";
import { BookmarksMenu } from "./components/BookmarksMenu";
import { StreetPhoto } from "./components/StreetPhoto";
import { SavePlaceDialog } from "./components/SavePlaceDialog";
import { BrandBanner } from "./components/BrandBanner";
import { useGeolocation, positionDejaObtenue } from "./hooks/useGeolocation";
import { useTheme } from "./hooks/useTheme";
import { useBasemap } from "./hooks/useBasemap";
import { useMap3D } from "./hooks/useMap3D";
import { useRelief } from "./hooks/useRelief";
import { useMapillary } from "./hooks/useMapillary";
import { useTraffic } from "./hooks/useTraffic";
import { usePlaceFilters } from "./hooks/usePlaceFilters";
import { useBookmarks, type SavedPlace } from "./hooks/useBookmarks";
import { getPlaceDetails, isOsmRef, type PlaceDetails } from "./services/overpass";
import { reverseGeocode } from "./services/geocode";
// Navigation guidée pas à pas — voir `src/navigation/README.md`. Tout tient
// dans ce dossier ; l'application ne fait que l'appeler, lui donner un parcours
// et passer deux valeurs à la carte.
import { CarNavigationPanel, NavigationPanel, TransitNavigationPanel, collapseTransitPanel, useCarEta, useRouteEvents, pathThrough, useCarNavigation, hasLiveEngine, withMargin, useNavigation, RunButton, RunPanel, useNavDockClearance, useNavBannerBottom, crampedLevel, useResumeTrip, alreadyThere, ResumePrompt, useRunModeEnabled, useRunSession, useTransitNavigation } from "./navigation";
import { CONFIG } from "./config";
import type { LonLat, Place, RouteStop } from "./types";
import "./App.css";
import { currentLang, t } from "./i18n";
import { UpdatePrompt } from "./components/AppUpdates";
import { useDailyUpdate } from "./services/appUpdate";
import { startSync } from "./services/sync";
import { lookupArea } from "./services/areaInfo";
import { getOfflineDetails } from "./services/offline";
import { useHomeWork } from "./hooks/useHomeWork";
import { useFreshnessWatch } from "./hooks/useFreshness";
import { useStreetPhoto } from "./hooks/useStreetPhoto";
import { useBrandSearch } from "./hooks/useBrandSearch";
import { useItinerary } from "./hooks/useItinerary";
import { useIncomingLinks } from "./hooks/useIncomingLinks";
import { useLatest } from "./hooks/useLatest";
import { useWideLayout, WIDE_COLUMN_PX } from "./hooks/useWideLayout";
import { openWebSearch } from "./services/webSearch";
import { groupFromTags } from "./filters";
import { OSM_CATEGORIES } from "./services/osmEdit";
import { joinTracks, parseGeoFile, thinTrack, type GeoFile, type GeoFilePoint } from "./services/geoFile";
import type { NavMode } from "./navigation/route";
import type { BookmarkFolder } from "./hooks/useBookmarks";
import { GeoFileCard } from "./components/GeoFileCard";
import { GEOFILE_COLOR } from "./components/map/traces";
// Le mode Visite (`src/visit/`) : un dossier de lieux devient une liste de visite.
import { useVisit } from "./visit/useVisit";
import { VisitBar, VisitPanel } from "./visit/VisitPanel";
import { secondsToNextStop, visitOrder, type VisitShape } from "./visit/order";
import { useNavPosition } from "./navigation/useNavPosition";
import { distance } from "./navigation/geo";
import { maxWaypoints, type TravelMode } from "./config";
import { LiveSheet, setChargersShown, setFuelLayerOn, type LiveItem, type LiveSearchRow } from "./live";

// « + OSM » ne sert qu'à qui contribue, option éteinte par défaut : la fenêtre
// est chargée à sa première ouverture, et le démarrage n'en porte rien.
const OsmContribDialog = lazy(() => import("./components/OsmContribDialog").then((m) => ({ default: m.OsmContribDialog })));

/** Ce que la carte reçoit à la place des calques pendant la navigation voiture. */
const NOTHING_ON_MAP: never[] = [];

export default function App() {
  const geolocation = useGeolocation();
  // Fraîcheur des zones hors ligne, vérifiée chaque semaine même fenêtre fermée.
  useFreshnessWatch();
  const { theme, setTheme, auto: autoTheme, autoSource, setAutoTheme } = useTheme();
  const { basemap, setBasemap } = useBasemap();
  const { is3D, toggle3D } = useMap3D();
  const { relief, toggleRelief } = useRelief();
  const { mapillary, toggleMapillary } = useMapillary();
  const { traffic, toggleTraffic } = useTraffic();
  const filters = usePlaceFilters();
  const bookmarks = useBookmarks();
  // Le guidage à pied. Il tient sa propre position (un `watchPosition`) et son
  // propre trajet — celui d'OSRM avec les manœuvres — parce qu'il le recalcule
  // quand on s'écarte du parcours.
  const navigation = useNavigation();
  const visit = useVisit();
  // Le guidage en transports est une session à part : un piéton avance dans
  // l'espace, un voyageur avance dans l'horaire, et sous terre il n'y a pas de
  // position à suivre. Les deux ne sont jamais actives ensemble.
  const transitNav = useTransitNavigation();
  const carNav = useCarNavigation();
  // Le mode course (`src/navigation/running/`) : chronomètre, tracé orange, fiche de fin.
  const run = useRunSession();
  // Le bouton de course peut être masqué depuis la fenêtre « Modes » du menu.
  const runModeEnabled = useRunModeEnabled();
  // Domicile et travail : deux destinations quotidiennes, offertes en tête des
  // champs d'itinéraire (voir `hooks/useHomeWork.ts`).
  const homeWork = useHomeWork();
  // Lieu en cours d'enregistrement : la fenêtre s'ouvre par-dessus la fiche.
  const [placeToSave, setPlaceToSave] = useState<Place | null>(null);
  const [placeToContribute, setPlaceToContribute] = useState<Place | null>(null);
  const [filterMenuOpen, setFilterMenuOpen] = useState(false);
  // Ouverture du menu des calques : son panneau se déploie sur le bouton des
  // catégories, qui s'efface le temps qu'il est ouvert.
  const [mapOptionsOpen, setMapOptionsOpen] = useState(false);
  // Hauteur réelle de la colonne météo/boussole, pour que les menus de droite
  // s'arrêtent juste dessous pendant une navigation (`--menu-top`,
  // `navigation.css`) — elle change quand la météo se déplie.
  const mapDockObserver = useRef<ResizeObserver | null>(null);
  const publishMapDockHeight = useCallback((dock: HTMLDivElement | null) => {
    mapDockObserver.current?.disconnect();
    mapDockObserver.current = null;
    if (!dock) return;
    const observer = new ResizeObserver(() =>
      document.documentElement.style.setProperty("--map-dock-height", `${Math.round(dock.getBoundingClientRect().height)}px`)
    );
    observer.observe(dock);
    mapDockObserver.current = observer;
  }, []);
  // navigation/ : ouvrir un menu de droite (catégories, calques — les signets
  // le font eux-mêmes) réduit le panneau des transports, qui ne se cogne plus
  // dessus. Sans navigation en transports, le magasin n'est lu par personne.
  useEffect(() => {
    if (filterMenuOpen || mapOptionsOpen) collapseTransitPanel();
  }, [filterMenuOpen, mapOptionsOpen]);

  // Orientation de la carte, arrondie au degré, et demande de remise au nord.
  const [northRequest, setNorthRequest] = useState<number | null>(null);

  const [poiStatus, setPoiStatus] = useState<PoiStatus>("idle");
  const [selectedPlace, setSelectedPlace] = useState<Place | null>(null);
  // Une station de vélos, une station-service ou une borne touchée (`src/live/`).
  // Elle a sa propre fiche ; ouvrir un lieu la referme, et inversement.
  const [liveItem, setLiveItem] = useState<LiveItem | null>(null);
  const handleLivePick = useCallback((item: LiveItem) => {
    setSelectedPlace(null);
    setLiveItem(item);
  }, []);
  // Le fichier GPX, KML ou GeoJSON ouvert (`services/geoFile.ts`) : depuis une
  // autre application, le menu, ou un glisser-déposer. `file` nul : illisible.
  const [opened, setOpened] = useState<{ name: string; file: GeoFile | null; savedIn: string | null } | null>(null);
  const openGeoFile = useCallback((name: string, file: GeoFile | null) => {
    setSelectedPlace(null);
    setOpened({ name, file, savedIn: null });
  }, []);
  const openGeoFileText = useCallback((name: string, text: string) => openGeoFile(name, parseGeoFile(name, text)), [openGeoFile]);
  // Nombre de contacts répétés sur le lieu ouvert : chaque hausse rafraîchit la fiche.
  const [sheetRefresh, setSheetRefresh] = useState(0);
  // Horaires, téléphone, site, adresse : absents des tuiles, cherchés à
  // l'ouverture d'une fiche et gardés ensuite (voir `services/overpass.ts`).
  // L'état est retenu avec la réponse : une information manquante et une source
  // injoignable ne se disent pas de la même façon dans la fiche.
  const [details, setDetails] = useState<Record<string, DetailsEntry>>({});
  const [flyTarget, setFlyTarget] = useState<(LonLat & { zoom?: number; initial?: boolean }) | null>(null);
  // Photo de rue (`hooks/useStreetPhoto.ts`).
  const { streetPhoto, setStreetPhoto, photoExpanded, setPhotoExpanded, streetPosition, closeStreetPhoto, handlePhotoPosition } = useStreetPhoto(mapillary, setFlyTarget);
  // Recherche d'enseigne (`hooks/useBrandSearch.ts`).
  const { brand, brandPlaces, brandComplete, brandFailed, brandStale, brandLoading, handleViewportChange, runBrandSearch, searchBrandHere, handleBrandStale, closeBrand } = useBrandSearch();

  // Ligne dont on consulte les horaires : son tracé s'affiche sur la carte.
  const [focusedLine, setFocusedLine] = useState<{ lineId: string; color: string } | null>(null);

  // La même ligne annoncée deux fois ne doit pas passer pour un changement :
  // la carte redessinerait un tracé qui pèse parfois des centaines de
  // kilo-octets.
  const handleLineFocus = useCallback((line: { lineId: string; color: string } | null) => {
    setFocusedLine((current) => (current?.lineId === line?.lineId ? current : line));
  }, []);

  // L'itinéraire (`hooks/useItinerary.ts`) : points, mode, calcul, étapes.
  const {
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
    refreshCurrentLocation,
  } = useItinerary(geolocation.position, geolocation.positionAt, geolocation.locate);

  // La durée annoncée **avant** de partir vient du même moteur que celle
  // annoncée **au** départ, dès qu'une clé TomTom permet de connaître le
  // trafic : le panneau promettait 10 min là où l'écran de choix en annonçait
  // 24, pour le même trajet à la même seconde (mesuré sur un Louvre → Bastille
  // de 2,8 km — les deux moteurs s'accordent sur la route vide, tout l'écart
  // était la circulation).
  //
  // Le calcul n'est pas ajouté, il est **avancé** : le départ réutilise ce
  // résultat par le cache de `navigation/car/carEta.ts`, et coûte donc toujours
  // ses trois appels.
  // Le trajet en transports suivi, ou retenu dans le panneau : la fiche d'un
  // arrêt met en avant le passage qu'on y prend (`transport/journeyFocus.ts`).
  const followedJourney = transitNav.active ? transitNav.journey : itineraryOpen ? selectedJourney : null;
  useEffect(() => {
    setFollowedJourney(followedJourney);
    return () => setFollowedJourney(null);
  }, [followedJourney]);

  const carEta = useCarEta(routePoints, itineraryOpen && routeMode === "driving" && !carNav.active, when);
  // Les événements officiels sur ce trajet (`useRouteEvents`), cherchés sur le
  // tracé que la navigation suivra — celui de TomTom dès qu'il est là, qui
  // contourne les bouchons —, sinon sur celui du panneau.
  const drivingPath = useMemo(
    () =>
      !itineraryOpen || routeMode !== "driving" || carNav.active
        ? null
        : (carEta ?? (route?.mode === "driving" ? pathThrough(route.segments.flatMap((segment) => segment.geometry.coordinates.map(([lon, lat]) => ({ lon, lat })))) : null)),
    [itineraryOpen, routeMode, carNav.active, carEta, route],
  );
  const routeEvents = useRouteEvents(drivingPath);

  const detailsRef = useRef(details);
  detailsRef.current = details;

  // Recentrer la carte quand une position est obtenue (bouton "me localiser").
  //
  // À l'ouverture, l'application demande d'elle-même la position, et la
  // première réponse pose la carte dessus — sans animation, au zoom par défaut,
  // et seulement si rien n'a pris la main entre-temps : un lieu ouvert, un
  // itinéraire, un guidage (`startupBusyRef`), ou un geste sur la carte, que
  // `MapView` repère lui-même (`flyTo.initial`). Le relevé GPS peut mettre
  // plusieurs secondes, et la carte ne doit pas partir sous les doigts de
  // quelqu'un qui a déjà commencé. Un refus ou une absence de signal ne dit
  // rien : la carte reste où elle est.
  const startupLocateRef = useRef(true);
  const startupBusyRef = useRef(false);
  const locate = geolocation.locate;
  // **Ne pas déclencher la demande d'autorisation au lancement.** Appeler
  // `locate()` d'emblée faisait surgir la boîte de dialogue d'Android avant que
  // l'utilisateur ait vu la carte ou compris pourquoi on la lui demandait — le
  // plus mauvais moment pour être refusé. On ne se localise donc tout seul que
  // si l'autorisation est **déjà** accordée ; sinon c'est le bouton de position
  // qui la demandera, dans un geste dont le sens est clair.
  //
  // Reste à savoir si l'autorisation est déjà là, et c'est le point délicat :
  // **l'API des permissions ne le dit pas dans l'APK**. Mesurée sur appareil,
  // elle répond « prompt » permission accordée comme retirée — elle décrit
  // l'origine web, pas l'autorisation du paquet. Exiger « granted » revenait
  // donc à supprimer le recentrage d'ouverture pour tout le monde, en silence :
  // permission accordée, position obtenue en 1,9 s au bouton, et la carte
  // restait pourtant au centre par défaut à chaque lancement.
  //
  // On ne se fie donc à cette API que lorsqu'elle tranche vraiment — « denied »
  // interdit, « granted » autorise — et l'on s'en remet sinon au souvenir d'une
  // position déjà obtenue, qui, lui, ne ment pas : elle n'a pu l'être qu'avec
  // l'accord de l'utilisateur.
  useEffect(() => {
    let cancelled = false;
    void (async () => {
      try {
        const status = await navigator.permissions?.query({ name: "geolocation" as PermissionName });
        if (status?.state === "denied") return;
        if (status?.state !== "granted" && !positionDejaObtenue()) return;
      } catch {
        /* API absente : le souvenir d'une position obtenue décide seul */
        if (!positionDejaObtenue()) return;
      }
      if (!cancelled) locate();
    })();
    return () => {
      cancelled = true;
    };
  }, [locate]);

  // Le refus de la position se dit, puis s'efface. Il se dit parce qu'un bouton
  // qui tourne dix secondes sans rien répondre a toutes les apparences d'une
  // panne ; il s'efface parce que la permission peut être accordée dans les
  // réglages du téléphone sans que l'application en soit prévenue, et qu'un
  // bandeau définitif mentirait dès cet instant.
  const clearGeoError = geolocation.clearError;
  useEffect(() => {
    if (!geolocation.error) return;
    const minuteur = setTimeout(clearGeoError, 8000);
    return () => clearTimeout(minuteur);
  }, [geolocation.error, clearGeoError]);

  useEffect(() => {
    if (!geolocation.position) return;
    const initial = startupLocateRef.current;
    startupLocateRef.current = false;
    if (!initial) setFlyTarget({ ...geolocation.position, zoom: 15 });
    else if (!startupBusyRef.current)
      setFlyTarget({ ...geolocation.position, zoom: CONFIG.LOCATE_ZOOM, initial: true });
  }, [geolocation.position]);

  /**
   * Le bouton de position : sa réponse recentre toujours, démarrage ou pas.
   * C'est aussi lui qui demande l'autorisation, le cas échéant (voir l'effet
   * d'ouverture plus haut).
   *
   * Mémoïsé : il descend jusqu'à un composant protégé par `memo`.
   */
  const handleLocate = useCallback(() => {
    startupLocateRef.current = false;
    locate();
  }, [locate]);

  // Détails du lieu ouvert. La fiche s'affiche immédiatement avec ce que la
  // tuile portait (nom, catégorie) ; les horaires s'y ajoutent dès qu'Overpass
  // a répondu pour ce lieu précis.
  const selectedId = selectedPlace?.id ?? null;
  useEffect(() => {
    if (!selectedId || !isOsmRef(selectedId)) return;
    // Déjà connu, ou déjà en route. Un échec, lui, mérite une nouvelle tentative
    // si l'utilisateur rouvre la fiche.
    const known = detailsRef.current[selectedId];
    if (known && known.status !== "error") return;

    const controller = new AbortController();
    let cancelled = false;
    setDetails((prev) => ({ ...prev, [selectedId]: { status: "loading" } }));
    getPlaceDetails(selectedId, controller.signal)
      .then((result) => {
        if (!cancelled) setDetails((prev) => ({ ...prev, [selectedId]: { status: "done", data: result ?? {} } }));
      })
      .catch(() => {
        // Aucune source n'a répondu : la fiche reste utilisable, et le dit.
        if (!cancelled) setDetails((prev) => ({ ...prev, [selectedId]: { status: "error" } }));
      });
    return () => {
      cancelled = true;
      controller.abort();
      // Abandonnée avant la réponse (fiche fermée, autre lieu touché) : l'entrée
      // « loading » resterait à jamais, et la fiche rouverte ne demanderait plus rien.
      setDetails((prev) => {
        if (prev[selectedId]?.status !== "loading") return prev;
        const next = { ...prev };
        delete next[selectedId];
        return next;
      });
    };
  }, [selectedId]);

  // Clic sur la carte hors d'un commerce : on nomme l'endroit par l'adresse la
  // plus proche, mais on garde **les coordonnées cliquées** — c'est ce point-là
  // que le marqueur montre et que le bouton « Partager » recopie, pas le
  // centroïde de l'adresse trouvée à quelques dizaines de mètres.
  //
  // La fiche s'ouvre donc partout ; c'est elle qui décide de ce qu'elle montre,
  // et un point sans catégorie n'a pas d'encart d'horaires (voir `PlaceSheet`).
  async function placeAtPoint(lonlat: LonLat): Promise<Place> {
    const nearby = await reverseGeocode(lonlat.lon, lonlat.lat);
    return {
      // L'identifiant reste celui de l'objet OSM quand le géocodage en trouve
      // un : c'est lui qui donne accès aux horaires du lieu.
      id: nearby?.id ?? `pin/${lonlat.lon},${lonlat.lat}`,
      name: nearby?.name ?? t("place.picked"),
      group: null,
      address: nearby?.address,
      ...lonlat,
    };
  }

  async function handleBackgroundClick(lonlat: LonLat) {
    // Une question ouverte attend une réponse : le clic la donne, au lieu
    // d'ouvrir une fiche. Elle attend le nom de l'endroit, qui sera écrit dans
    // le champ.
    if (editingStop !== null) {
      answerStopPicker(await placeAtPoint(lonlat));
      return;
    }
    // Sur le panneau des transports, la carte ne sert qu'à regarder le trajet :
    // une fiche s'y ouvrait par-dessus le détail (constaté sur appareil).
    if (transitPanelOpenRef.current) return;
    // Le repère et la fiche **tout de suite**, le nom quand il arrive. Ils
    // attendaient le géocodage inverse, qui a pris jusqu'à 3,9 s (mesuré sur
    // la version Docker) : on cliquait, et rien ne se passait.
    const pin: Place = { id: `pin/${lonlat.lon},${lonlat.lat}`, name: t("place.picked"), group: null, ...lonlat };
    setSelectedPlace(pin);
    const named = await placeAtPoint(lonlat);
    // Seulement si la fiche montre encore ce point : on a pu fermer, ou
    // cliquer ailleurs, entre-temps.
    setSelectedPlace((current) => (current?.id === pin.id ? named : current));
  }

  /**
   * Le nom d'une ville ou d'un quartier touché sur la carte : la fiche s'ouvre
   * tout de suite sous ce nom, puis se complète — chiffres, contour surligné,
   * résumé Wikipédia (`services/areaInfo.ts`). Hors ligne, Nominatim ne répond
   * pas : les références Wikipédia sont alors reprises de la zone téléchargée,
   * qui a gardé le nœud du lieu.
   */
  const areaLookupRef = useRef<AbortController | null>(null);
  function handleSelectArea(target: { osmNode: number; kind: string; name: string; lon: number; lat: number }) {
    if (transitPanelOpenRef.current) return;
    closeBrand();
    areaLookupRef.current?.abort();
    const controller = new AbortController();
    areaLookupRef.current = controller;
    const id = `area/${target.osmNode}`;
    const base: Place = { id, name: target.name, group: null, lon: target.lon, lat: target.lat, area: { kind: target.kind } };
    setSelectedPlace(base);
    const stillOpen = (current: Place | null) => current?.id === id;
    lookupArea(target, currentLang(), controller.signal)
      .then((found) => {
        setSelectedPlace((current) =>
          stillOpen(current) ? { ...base, area: found.area, wikidata: found.wikidata, wikipedia: found.wikipedia } : current
        );
      })
      .catch(async () => {
        if (controller.signal.aborted) return;
        const stored = await getOfflineDetails(`node/${target.osmNode}`);
        if (!stored?.wikidata && !stored?.wikipedia) return;
        setSelectedPlace((current) => (stillOpen(current) ? { ...base, wikidata: stored.wikidata, wikipedia: stored.wikipedia } : current));
      });
  }
  const selectAreaRef = useLatest(handleSelectArea);
  const handleMapSelectArea = useCallback(
    (target: { osmNode: number; kind: string; name: string; lon: number; lat: number }) => selectAreaRef.current(target),
    [selectAreaRef]
  );

  /**
   * La même chose, mais **stable d'un rendu à l'autre** : `MapView` est
   * protégée par `memo`, et une fonction recréée à chaque rendu l'annulerait
   * sans rien dire. Le corps est relu dans une ref (`useLatest`), si bien que
   * cette version appelle toujours la dernière — elle ferme sur l'état courant,
   * pas sur celui du premier rendu.
   */
  const backgroundClickRef = useLatest(handleBackgroundClick);
  const handleMapBackgroundClick = useCallback(
    (lonlat: LonLat) => void backgroundClickRef.current(lonlat),
    [backgroundClickRef]
  );

  /** Un signet rouvre son lieu : la carte s'y rend et la fiche s'ouvre. */
  function handleOpenSaved(saved: SavedPlace) {
    handleSelectFromSearchOrMap({
      id: saved.id,
      name: saved.name,
      group: saved.group,
      address: saved.address,
      lon: saved.lon,
      lat: saved.lat,
    });
  }

  /** Un lieu touché **sur la carte** : ignoré sous le panneau des transports. */
  function handleSelectFromMap(place: Place) {
    if (answerStopPicker(place)) return;
    if (transitPanelOpenRef.current) return;
    handleSelectFromSearchOrMap(place);
  }

  function handleSelectFromSearchOrMap(place: Place) {
    // Pendant qu'une question est posée, cliquer un commerce y répond : c'est
    // souvent lui qu'on visait — « chez le boulanger » vaut mieux que
    // l'adresse du trottoir d'en face.
    if (answerStopPicker(place)) return;
    // Choisir un lieu, c'est passer à autre chose : la sélection d'enseigne
    // n'a plus lieu d'être et la carte revient à ses catégories.
    closeBrand();
    // Toucher de nouveau le lieu déjà ouvert rafraîchit ce qui a une fraîcheur :
    // les prochains passages d'un arrêt (voir `TransitDepartures`).
    if (selectedPlace?.id === place.id) setSheetRefresh((count) => count + 1);
    setLiveItem(null);
    setSelectedPlace(place);
    setFlyTarget({ lon: place.lon, lat: place.lat, zoom: 16 });
  }

  /** Une station en direct devient un lieu ordinaire pour l'itinéraire. */
  function liveAsPlace(item: LiveItem): Place {
    if (item.kind === "charger") {
      const c = item.charger;
      return { id: `live/${c.id}`, name: c.address || c.name, group: null, lon: c.lon, lat: c.lat, address: c.address };
    }
    if (item.kind === "bike") {
      const s = item.station;
      return { id: `live/${s.id}`, name: s.name, group: null, lon: s.lon, lat: s.lat };
    }
    const s = item.station;
    const address = [s.address, s.city].filter(Boolean).join(", ");
    return { id: `live/${s.id}`, name: s.brand ?? s.address, group: null, lon: s.lon, lat: s.lat, address };
  }

  /** Une ligne des modes en direct choisie dans la recherche (`src/live/search.ts`). */
  function handleLiveAction(row: LiveSearchRow) {
    closeBrand();
    if (row.kind === "all") {
      if (row.target === "bikes") {
        // Les vélos s'affichent avec la catégorie Transports (demande explicite).
        if (!filters.isSelected("transport")) filters.toggle("transport");
      } else {
        setFuelLayerOn(true);
        setChargersShown(row.target === "chargers");
      }
    } else if (row.kind === "network") {
      // Un réseau d'une autre ville : la carte part sur elle (demande explicite).
      setFlyTarget({ lon: row.network.lon, lat: row.network.lat, zoom: 14 });
    } else if (row.kind === "item") {
      const at = row.item.kind === "charger" ? row.item.charger : row.item.station;
      handleLivePick(row.item);
      setFlyTarget({ lon: at.lon, lat: at.lat, zoom: 16 });
    }
  }

  /** Vrai pendant un guidage, à pied, en voiture comme en transports. */
  const guiding = navigation.active || carNav.active || transitNav.active || run.active;

  // Reprendre un trajet interrompu (`navigation/resume.ts`) : tant qu'une
  // navigation vers un lieu est en cours — pas arrivée, et pas une course ni
  // une trace suivie, qui n'ont pas de destination à retrouver —, son mode et
  // sa destination sont tenus à jour ; au lancement suivant, ils se proposent.
  const lastStop = stops[stops.length - 1];
  const underway =
    (carNav.active && carNav.status !== "arrived") || (navigation.active && navigation.status !== "arrived") || transitNav.active;
  const appUpdate = useDailyUpdate();
  useEffect(startSync, []);
  const resume = useResumeTrip(underway && lastStop?.kind === "place" ? routeMode : null, underway && lastStop?.kind === "place" ? lastStop.place : null);
  // « Reprendre » rouvre l'itinéraire, puis démarre dès que le parcours est
  // prêt — une minute au plus : sans réseau, on ne part pas par surprise plus tard.
  const resumeUntilRef = useRef(0);
  const startNavigationRef = useLatest(handleStartNavigation);
  useEffect(() => {
    if (Date.now() > resumeUntilRef.current) return;
    if (routeMode === "transit" ? !selectedJourney : !routePoints) return;
    resumeUntilRef.current = 0;
    // Une seconde de plus, le temps que la carte finisse de cadrer le parcours :
    // partir pendant ce cadrage télescopait deux animations de MapLibre
    // (« _onEaseFrame is not a function », mesuré en grand écran le
    // 9 décembre 2026 avec le départ du mode Visite). Pas de nettoyage : le
    // départ est déjà décidé, un nouveau rendu ne doit pas l'annuler.
    window.setTimeout(() => startNavigationRef.current(), 1000);
  }, [routeMode, routePoints, selectedJourney, startNavigationRef]);
  function handleResume() {
    const trip = resume.offer;
    if (!trip) return;
    resume.dismiss();
    resumeUntilRef.current = Date.now() + 60_000;
    setRouteMode(trip.mode);
    handleRouteTo(trip.place);
  }
  // Fin d'une navigation : le panneau d'itinéraire revient, et l'on n'est plus
  // là où « Ma position » avait été relevée (`refreshCurrentLocation`).
  const wasGuidingRef = useRef(guiding);
  useEffect(() => {
    if (wasGuidingRef.current && !guiding) refreshCurrentLocation();
    wasGuidingRef.current = guiding;
  }, [guiding, refreshCurrentLocation]);
  startupBusyRef.current = selectedPlace !== null || stops.length > 0 || guiding || opened !== null;

  /**
   * Vrai pendant le **choix** d'un itinéraire voiture, avant tout guidage.
   *
   * Il compte séparément parce que l'écran n'est pas le même : le choix se fait
   * sur la carte, qui doit rester entière et manipulable, et il n'y a pas encore
   * de bandeau de manœuvre en haut — la mise en page qui descend les menus sous
   * ce bandeau n'a donc rien à décaler (voir `src/navigation/`).
   */
  const choosingRoute = carNav.status === "choosing" || navigation.status === "choosing";

  /**
   * Vrai pendant un guidage **voiture**, une fois l'itinéraire retenu.
   *
   * Il efface toute la colonne de droite — météo, boussole, signets,
   * catégories, calques, bouton de position. C'est une exception assumée à la
   * règle du guidage piéton, qui garde ses menus : changer de fond de carte ou
   * rouvrir un signet en marchant est un geste ordinaire, au volant c'en est un
   * qu'on ne fait pas. Le bord droit est aussi le côté vers lequel le regard
   * part le moins volontiers en conduisant à droite ; ce qui compte — la
   * manœuvre, la vitesse, l'heure d'arrivée — occupe le haut, la gauche et le
   * bas. Le burger reste, à gauche : il ne coûte rien et il porte les réglages
   * du guidage lui-même.
   */
  const carGuiding = carNav.active && !choosingRoute;
  /** Le panneau d'itinéraire des transports, qui prend toute la hauteur. */
  const transitPanelOpen = itineraryOpen && !guiding && routeMode === "transit";
  const transitPanelOpenRef = useLatest(transitPanelOpen);

  // Stables, comme `handleMapBackgroundClick` : recréées à chaque rendu, elles
  // faisaient rejouer `MapView` à chaque rendu d'`App` (un par degré de rotation).
  const selectFromMapRef = useLatest(handleSelectFromMap);
  const handleMapSelectPlace = useCallback((place: Place) => selectFromMapRef.current(place), [selectFromMapRef]);
  const openSavedRef = useLatest(handleOpenSaved);
  const handleMapSelectSaved = useCallback(
    (saved: SavedPlace) => {
      if (!transitPanelOpenRef.current) openSavedRef.current(saved);
    },
    [openSavedRef, transitPanelOpenRef]
  );

  function handleStartItinerary() {
    if (!selectedPlace) return;
    handleRouteTo(selectedPlace);
  }

  /**
   * L'itinéraire depuis la position actuelle jusqu'à un lieu : le bouton de la
   * fiche, et les raccourcis Domicile et Travail de la barre de recherche.
   */
  function handleRouteTo(place: Place) {
    setStops([{ kind: "current" }, { kind: "place", place }]);
    setSelectedPlace(null);
    setLiveItem(null);
    // La position est redemandée par `useItinerary` si elle n'est pas fraîche.
  }

  /**
   * « Suivre la trace » : le guidage **sur la trace elle-même**
   * (`navigation/trackRoute.ts`), ses consignes dites à leur place s'il en a.
   * Le moteur ne calcule que l'approche, de ma position au début de la trace,
   * et le retour sur elle après un écart. Plusieurs traces se suivent bout à
   * bout, dans l'ordre du fichier.
   */
  function followTrack(tracks: LonLat[][], guidance: GeoFilePoint[], mode: NavMode, name: string) {
    const points = tracks.flat();
    if (points.length < 2) return;
    // Une position vieille de plus de deux minutes ne dit plus d'où l'on part :
    // le guidage partira du début de la trace et calculera l'approche au
    // premier relevé (`useNavigation`).
    const fresh =
      geolocation.position && geolocation.positionAt !== null && Date.now() - geolocation.positionAt < CONFIG.ROUTE_POSITION_MAX_AGE_MS
        ? geolocation.position
        : null;
    navigation.start([fresh ?? points[0], points[points.length - 1]], { to: name }, mode, undefined, { points, guidance });
    setSelectedPlace(null);
  }

  // Un lien de position ouvert depuis une autre application — « Itinéraire »
  // d'un site, adresse d'un message, texte partagé (voir `useIncomingLinks`).
  useIncomingLinks({
    onPlace: (place) => handleSelectFromSearchOrMap(place),
    onRoute: (place) => handleRouteTo(place),
    onUnresolved: (text) => openWebSearch(text, (place) => handleSelectFromSearchOrMap(place)),
    onFile: openGeoFile,
    onSync: (scanned) => {
      setFirstRunOpen(false); // reviendra au prochain lancement
      setPairing(scanned);
    },
  });

  // Les points du fichier, posés comme des signets violets : les toucher ouvre
  // leur fiche. Une fois enregistrés, ce sont les signets qui les montrent.
  const fileFile = opened?.file ?? null;
  const fileSaved = opened?.savedIn ?? null;
  const filePins = useMemo(
    () =>
      fileFile && !fileSaved
        ? fileFile.points.map((point, rank) => ({
            id: `web/${point.lat},${point.lon}`,
            name: point.name || t("geofile.point", { rank: rank + 1 }),
            lon: point.lon,
            lat: point.lat,
            group: null,
            savedAt: 0,
            color: GEOFILE_COLOR,
          }))
        : NOTHING_ON_MAP,
    [fileFile, fileSaved],
  );
  const mapSavedPlaces = useMemo(
    () => (filePins.length ? [...bookmarks.visiblePlaces, ...filePins] : bookmarks.visiblePlaces),
    [bookmarks.visiblePlaces, filePins],
  );

  /**
   * Range le fichier dans un dossier de « Lieux enregistrés », neuf ou déjà
   * là : ses points, et **sa trace s'il en a une** (allégée, `thinTrack`) —
   * jamais une ligne inventée entre des points. Fermé ou effacé ailleurs, le
   * fichier reste ainsi lançable depuis son dossier (▶). Un dossier qui a
   * déjà une trace ne prend la nouvelle que si l'une continue l'autre
   * (`joinTracks`) ; sinon, refus et son message.
   */
  const [fileToSave, setFileToSave] = useState(false);
  function saveFile(folderId: string): string | null {
    const folder = bookmarks.folders.find((candidate) => candidate.id === folderId);
    if (!fileFile || !folder) return null;
    let tracks = fileFile.tracks.map((track) => thinTrack(track)).filter((track) => track.length > 1);
    let guidance = fileFile.guidance;
    if (!filePins.length && !tracks.length) return null;
    if (tracks.length && folder.tracks?.length) {
      const side = joinTracks(folder.tracks, tracks, CONFIG.TRACK_JOIN_MAX_METERS);
      if (!side) return t("geofile.notJoined", { folder: folder.name });
      const oldGuidance = folder.guidance ?? [];
      tracks = side === "after" ? [...folder.tracks, ...tracks] : [...tracks, ...folder.tracks];
      guidance = side === "after" ? [...oldGuidance, ...guidance] : [...guidance, ...oldGuidance];
    }
    for (const pin of filePins) {
      bookmarks.savePlace(folderId, { id: pin.id, name: pin.name, group: null, lon: pin.lon, lat: pin.lat }, pin.name);
    }
    if (tracks.length) bookmarks.setFolderTracks(folderId, tracks, guidance);
    setOpened((current) => (current ? { ...current, savedIn: folder.name } : current));
    return null;
  }

  /**
   * ▶ sur un dossier de « Lieux enregistrés » : le long de sa trace s'il en a
   * une, sinon **le mode Visite** (`src/visit/`, demande du 9 décembre 2026,
   * d'après la maquette du 15 octobre) : la liste de ses lieux, « Point
   * suivant » et « Parcours optimisé ». Un parcours plus long que ce qu'un
   * itinéraire accepte garde les plus proches, et un mot le dit.
   */
  const [tourNotice, setTourNotice] = useState<string | null>(null);
  useEffect(() => {
    if (!tourNotice) return;
    const timer = window.setTimeout(() => setTourNotice(null), 7000);
    return () => window.clearTimeout(timer);
  }, [tourNotice]);
  function launchFolder(folder: BookmarkFolder) {
    // Une trace : sa carte s'ouvre, avec le choix « à pied » ou « à vélo ».
    if (folder.tracks?.length) {
      setSelectedPlace(null);
      setOpened({
        name: folder.name,
        file: { name: folder.name, tracks: folder.tracks, points: [], guidance: folder.guidance ?? [] },
        savedIn: folder.name,
      });
      return;
    }
    setSelectedPlace(null);
    setOpened(null);
    visit.open(folder.id);
  }

  // La visite ouverte, et où l'on est : la position de la navigation quand
  // elle tourne (elle porte aussi la simulation), sinon un suivi à part, ouvert
  // le temps de la visite — `useGeolocation` ne relève qu'à la demande.
  const visitFolder = visit.folderId ? (bookmarks.folders.find((folder) => folder.id === visit.folderId) ?? null) : null;
  const visitWatch = useNavPosition(!!visitFolder && !navigation.active);
  const visitHere: LonLat | null =
    (navigation.active ? navigation.fix : carNav.active ? (carNav.map?.position ?? null) : null) ?? visitWatch.fix ?? geolocation.position;
  // Un dossier supprimé ferme sa visite.
  useEffect(() => {
    if (visit.folderId && !visitFolder) visit.close();
  }, [visit, visitFolder]);

  /** Les lieux encore visés : à faire, et pas sautés pendant cette sortie. */
  function visitRemaining(skipped: string[]) {
    return (visitFolder?.places ?? []).filter((place) => visit.statusOf(place.id) === "todo" && !skipped.includes(place.id));
  }

  /**
   * Ouvre l'itinéraire de la visite : vers un lieu (« Point suivant », un lieu
   * touché dans la liste), ou par tous les lieux restants dans l'ordre de
   * `visitOrder`. Pendant une navigation (« Sauter », « De côté »), celle-ci
   * s'arrête et la nouvelle part dès que le parcours est prêt.
   */
  function launchVisit(kind: "next" | "tour", mode: TravelMode, shape: VisitShape, endId: string | null, skipped: string[], target?: string) {
    if (!visitFolder) return;
    const restart = guiding;
    const remaining = visitRemaining(skipped);
    const end = shape === "end" ? (visitFolder.places.find((place) => place.id === endId) ?? null) : null;
    let ordered: SavedPlace[];
    if (kind === "next") {
      const chosen = remaining.find((place) => place.id === target);
      const nearest = visitHere ? [...remaining].sort((a, b) => distance(visitHere, a) - distance(visitHere, b))[0] : remaining[0];
      ordered = chosen ? [chosen] : nearest ? [nearest] : [];
    } else {
      const places = remaining.filter((place) => place.id !== end?.id);
      ordered = visitOrder(visitHere ?? places[0] ?? visitFolder.places[0], places, shape, end ?? undefined);
    }
    if (!ordered.length) {
      visit.setPlan(null);
      if (restart) stopGuidance();
      return;
    }
    // Le retour au départ est un point fixé maintenant : « Ma position » en
    // arrivée suivrait le marcheur, et le tour finirait là où il est.
    const back = shape === "loop" && kind === "tour" && visitHere ? { id: "visit/start", name: t("visit.start"), group: null, lon: visitHere.lon, lat: visitHere.lat } : null;
    const finish = kind === "tour" ? (back ?? end) : null;
    const room = maxWaypoints(mode) + 1 - (finish ? 1 : 0);
    const kept = ordered.slice(0, room);
    setTourNotice(kept.length < ordered.length ? t("tour.trimmed", { count: kept.length, total: ordered.length, max: maxWaypoints(mode) }) : null);
    const asPlace = (place: { id: string; name: string; group: Place["group"]; address?: string; lon: number; lat: number }): RouteStop => ({
      kind: "place",
      place: { id: place.id, name: place.name, group: place.group, address: place.address, lon: place.lon, lat: place.lat },
    });
    visit.setPlan({ kind, mode, shape, endId, order: kept.map((place) => place.id), skipped });
    if (restart) stopGuidance();
    setRouteMode(mode);
    setStops([{ kind: "current" }, ...kept.map(asPlace), ...(finish ? [asPlace(finish)] : [])]);
    setSelectedPlace(null);
    // « Point suivant » part tout de suite, comme le recalcul en route ; le
    // parcours optimisé s'arrête au panneau, qui donne sa vraie durée.
    if (kind === "next" || restart) resumeUntilRef.current = Date.now() + 60_000;
  }

  function stopGuidance() {
    if (navigation.active) navigation.stop();
    if (carNav.active) carNav.stop();
    if (transitNav.active) transitNav.stop();
  }

  // Le lieu visé en ce moment : le premier du plan qui reste à faire.
  const visitTargetId = visit.plan?.order.find((id) => visit.statusOf(id) === "todo" && !visit.plan?.skipped.includes(id)) ?? null;
  const visitTarget = visitTargetId ? (visitFolder?.places.find((place) => place.id === visitTargetId) ?? null) : null;
  // La carte « étape » : le rang compte les lieux faits parmi ceux qui ne sont pas de côté.
  const visitCounted = (visitFolder?.places ?? []).filter((place) => visit.statusOf(place.id) !== "aside");
  const visitStep = visitTarget
    ? { no: visitCounted.filter((place) => visit.statusOf(place.id) === "done").length + 1, count: visitCounted.length }
    : null;
  // Les suivants : l'ordre du parcours optimisé, sinon les plus proches du lieu visé.
  const visitThen = !visitTarget || !visit.plan
    ? []
    : (visit.plan.kind === "tour"
        ? visit.plan.order.slice(visit.plan.order.indexOf(visitTarget.id) + 1).flatMap((id) => {
            const place = visitFolder?.places.find((candidate) => candidate.id === id);
            return place && visit.statusOf(id) === "todo" && !visit.plan!.skipped.includes(id) ? [place] : [];
          })
        : visitRemaining(visit.plan.skipped)
            .filter((place) => place.id !== visitTarget.id)
            .sort((a, b) => distance(visitTarget, a) - distance(visitTarget, b))
      )
        .slice(0, 2)
        .map((place) => place.name);
  const visitSeconds =
    navigation.active && navigation.route && navigation.progress
      ? secondsToNextStop(navigation.route.steps, navigation.progress.traveledMeters, navigation.progress.remainingSeconds)
      : carNav.active && carNav.route && carNav.progress
        ? secondsToNextStop(carNav.route.steps, carNav.progress.traveledMeters, carNav.progress.remainingSeconds)
        : null;

  // Arrivé à moins de `VISIT_DONE_METERS` d'un lieu à faire, en route : il
  // passe « fait » tout seul. Seulement une fois parti (un plan lancé) — ouvrir
  // la visite depuis l'hôtel, rangé dans le dossier, ne doit pas le cocher.
  useEffect(() => {
    if (!visitFolder || !visit.plan || !visitHere) return;
    for (const place of visitFolder.places) {
      if (visit.statusOf(place.id) === "todo" && distance(visitHere, place) <= CONFIG.VISIT_DONE_METERS) visit.setStatus(place.id, "done");
    }
  }, [visitFolder, visit, visitHere]);
  // Plus rien de visé : le plan est fini. L'itinéraire vers un lieu déjà
  // visité ne sert plus : il se referme à la fin de la navigation, et la visite
  // revient avec le lieu suivant.
  const closeAfterVisitRef = useRef(false);
  useEffect(() => {
    if (!visit.plan || visitTargetId) return;
    visit.setPlan(null);
    if (guiding) closeAfterVisitRef.current = true;
    else handleCloseItinerary();
  }, [visit, visitTargetId, guiding, handleCloseItinerary]);
  useEffect(() => {
    if (guiding || !closeAfterVisitRef.current) return;
    closeAfterVisitRef.current = false;
    handleCloseItinerary();
  }, [guiding, handleCloseItinerary]);

  const launchFolderRef = useLatest(launchFolder);
  const onLaunchFolder = useCallback((folder: BookmarkFolder) => launchFolderRef.current(folder), [launchFolderRef]);

  // Glisser-déposer un fichier sur la carte : la voie naturelle sur grand
  // écran (version Docker).
  const [dragging, setDragging] = useState(false);
  useEffect(() => {
    const hasFiles = (event: DragEvent) => !!event.dataTransfer?.types.includes("Files");
    const over = (event: DragEvent) => {
      if (!hasFiles(event)) return;
      event.preventDefault();
      setDragging(true);
    };
    const leave = (event: DragEvent) => {
      if (!event.relatedTarget) setDragging(false);
    };
    const drop = (event: DragEvent) => {
      if (!hasFiles(event)) return;
      event.preventDefault();
      setDragging(false);
      const file = event.dataTransfer?.files[0];
      if (file) void file.text().then((text) => openGeoFileText(file.name, text));
    };
    window.addEventListener("dragover", over);
    window.addEventListener("dragleave", leave);
    window.addEventListener("drop", drop);
    return () => {
      window.removeEventListener("dragover", over);
      window.removeEventListener("dragleave", leave);
      window.removeEventListener("drop", drop);
    };
  }, [openGeoFileText]);

  /**
   * Démarre le guidage sur le parcours en cours. Il reçoit **le parcours
   * entier**, étapes comprises : les moteurs routiers les enchaînent en un
   * appel, et un recalcul repartira de celles qui restent (voir
   * `src/navigation/`).
   */
  function handleStartNavigation() {
    // Un autre départ répond à la question « reprendre ? » : elle ne reviendra pas après lui.
    resume.dismiss();
    // En transports, c'est le trajet retenu qu'on suit — il porte ses horaires,
    // ses lignes et ses correspondances ; il n'y a pas de tracé à recalculer.
    if (routeMode === "transit") {
      if (selectedJourney) transitNav.start(selectedJourney);
      return;
    }
    if (!routePoints) return;
    // En voiture, « Démarrer » n'ouvre pas le guidage mais le **choix** de
    // l'itinéraire : sans péage, le plus rapide, ou moins cher. C'est la
    // fenêtre de choix qui lancera ensuite le parcours retenu.
    if (routeMode === "driving") {
      carNav.choose(routePoints, { to: stopName(stops[stops.length - 1]) });
      return;
    }
    // Les deux extrémités sont nommées : ce sont elles qui titrent le trajet
    // dans l'historique, longtemps après que le parcours a disparu.
    const names = { from: stopName(stops[0]), to: stopName(stops[stops.length - 1]) };
    // À vélo, comme en voiture, « Démarrer » ouvre d'abord le **choix** — plus
    // rapide ou plus sûr, sur la carte — puis la navigation, qui est celle de
    // la marche (voir `src/navigation/bikeChoice.ts`).
    if (routeMode === "cycling") {
      navigation.choose(routePoints, names);
      return;
    }
    navigation.start(routePoints, names, "walking");
  }

  // Hauteur libérée sous la colonne de boutons de droite. Pendant le guidage,
  // elle passe au-dessus de la barre de route repliée ; la fiche d'un lieu,
  // plus haute, l'emporte quand les deux sont ouvertes.
  // Hauteur réellement occupée par la fiche d'un lieu, publiée par elle. Le
  // décalage des boutons flottants s'y règle au lieu d'être écrit à la main :
  // une fiche porte tantôt une adresse seule, tantôt des horaires et des
  // prochains passages, et aucun nombre fixe ne couvre les deux (la moitié des
  // boutons passait dessous sur téléphone).
  const [sheetHeight, setSheetHeight] = useState(0);
  /**
   * Grand écran (`useWideLayout`) : la fiche et l'itinéraire vivent dans une
   * colonne à gauche. La colonne de boutons de droite n'a donc plus à monter
   * au-dessus de la fiche, ni à s'effacer pendant une recherche — il y a la
   * place pour tout.
   */
  const wide = useWideLayout();
  // La dernière panne signalée par MapLibre. Elle est **affichée**, et non
  // seulement journalisée : sur un téléphone il n'y a pas de console, et une
  // carte grise sans explication est indiagnosticable.
  const [mapError, setMapError] = useState<string | null>(null);

  // La fenêtre d'accueil, au tout premier lancement. Le stockage n'est lu
  // **qu'une fois**, à l'initialisation : la relire à chaque rendu la ferait
  // disparaître au moment même où elle s'enregistre comme vue.
  const [firstRunOpen, setFirstRunOpen] = useState(() => !firstRunSeen() && !pagePairing);
  const [pairing, setPairing] = useState(pagePairing);
  // Voir `AppMenuProps.openApiSignal` : un compteur, pas un booléen.
  const [openApiSignal, setOpenApiSignal] = useState(0);
  // Les crédits des sources de carte. Ils ne barrent plus le bas de l'écran :
  // ils vivent au bas du menu principal, et suivent les calques allumés.
  const [credits, setCredits] = useState<string[]>([]);

  // La hauteur réellement disponible. `visualViewport` la rend amputée du
  // clavier, ce que `innerHeight` ne fait pas sur Android : c'est précisément
  // la différence qui faisait déborder la colonne de boutons.
  const [viewportHeight, setViewportHeight] = useState(() =>
    typeof window === "undefined" ? 800 : (window.visualViewport?.height ?? window.innerHeight)
  );
  // Le clavier est-il déployé ? Il ampute l'écran de près de la moitié : la
  // hauteur visible tombe alors bien en dessous de celle de la fenêtre.
  const [keyboardOpen, setKeyboardOpen] = useState(false);
  useEffect(() => {
    const view = window.visualViewport;
    // La plus grande hauteur vue : selon la version d'Android, le clavier
    // réduit la fenêtre entière ou seulement sa partie visible. Comparer à la
    // hauteur d'origine marche dans les deux cas ; une rotation la remet à zéro.
    let tallest = view?.height ?? window.innerHeight;
    let width = window.innerWidth;
    const update = () => {
      const height = view?.height ?? window.innerHeight;
      if (window.innerWidth !== width) {
        width = window.innerWidth;
        tallest = height;
      }
      tallest = Math.max(tallest, height);
      setViewportHeight(height);
      // Et un champ a le focus : sans cela, rétrécir la fenêtre d'un navigateur
      // passait pour un clavier.
      setKeyboardOpen(tallest - height > 150 && document.activeElement?.matches("input, textarea") === true);
    };
    view?.addEventListener("resize", update);
    window.addEventListener("resize", update);
    return () => {
      view?.removeEventListener("resize", update);
      window.removeEventListener("resize", update);
    };
  }, []);
  /**
   * Vrai tant que la barre de recherche est ouverte — champ au premier plan,
   * suggestions à l'écran, clavier déployé.
   */
  const [searching, setSearching] = useState(false);

  /**
   * Décalage des boutons flottants du bord droit.
   *
   * Il suit la hauteur de la fiche, **mais sous plafond**. Sans ce plafond, une
   * fiche haute — ou simplement un clavier ouvert, qui ampute l'écran de
   * moitié — poussait les boutons au-delà du bord supérieur : ils s'empilaient
   * alors les uns sur les autres, par-dessus la barre d'état et l'encart météo
   * (constaté sur appareil). La colonne occupe environ 230 px au-dessus de ce
   * décalage, et il faut laisser la barre de recherche respirer : d'où la
   * réserve de 360 px.
   */
  const ceiling = Math.max(24, viewportHeight - 360);
  // Pendant une navigation, la colonne de droite se range au-dessus de ce que
  // la colonne du bas occupe **réellement** — barre, et encart de musique quand
  // il est là — mesuré par le module (`useNavDockClearance`). Le 96 d'avant
  // n'est plus qu'un repli, le temps de la première mesure.
  const navDockClearance = useNavDockClearance();
  // Et quand elle ne tient pas entre le bandeau et cette colonne, ses boutons
  // les moins utiles s'effacent (`crampedLevel`).
  const navBannerBottom = useNavBannerBottom();
  const cramped = guiding ? crampedLevel(viewportHeight, navBannerBottom, navDockClearance) : 0;
  // On tape dans le panneau d'itinéraire : clavier ouvert, panneau à l'écran.
  const typingInPanel = keyboardOpen && itineraryOpen && !guiding;
  const locateButtonOffset = sheetHeight && !wide
    ? Math.min(sheetHeight + 16, ceiling)
    : guiding
      ? navDockClearance
        ? navDockClearance + 12
        : 96
      : 24;

  // Lieu dont l'encart donne la météo : celui qu'on vient de chercher ou
  // d'ouvrir, sinon la position de l'utilisateur. À défaut des deux — la
  // géolocalisation n'est demandée qu'au bouton — pas de météo : la carte
  // s'ouvre sur le monde, qui n'en a pas une.
  // Mémorisé : l'encart météo et le menu sont protégés contre les rendus inutiles
  // (`memo`), et un nouvel objet à chaque rendu les redessinerait quand même.
  const weatherCoords: LonLat | null = useMemo(
    () =>
      selectedPlace
        ? { lon: selectedPlace.lon, lat: selectedPlace.lat }
        : geolocation.position,
    [selectedPlace, geolocation.position]
  );
  const requestNorth = useCallback(() => setNorthRequest(Date.now()), []);
  // Stable d'un rendu à l'autre, pour que le menu des signets (`memo`) ne se
  // redessine pas à chaque relevé GPS.
  const handleOpenSavedRef = useRef(handleOpenSaved);
  handleOpenSavedRef.current = handleOpenSaved;
  const openSaved = useCallback((saved: SavedPlace) => handleOpenSavedRef.current(saved), []);

  // Vers quoi biaiser la recherche d'un point du parcours : l'arrivée quand on
  // la connaît — chercher « gare » en modifiant un trajet pour Lille ne doit
  // pas rendre celle de Paris — sinon le lieu observé.
  const lastPoint = routePoints ? routePoints[routePoints.length - 1] : null;
  const searchNear: LonLat | null = lastPoint ?? weatherCoords;

  // Un résultat de recherche porte déjà une adresse : les champs rapportés
  // complètent la fiche sans effacer ce qu'on en savait.
  //
  // Le lieu enrichi est mémorisé : le reconstruire à chaque rendu en changeait
  // l'identité, ce qui relançait la recherche des prochains passages de la
  // fiche — et refermait au passage la ligne qu'on venait de déplier.
  const sheetEntry = selectedPlace ? details[selectedPlace.id] : undefined;
  const sheetPlace = useMemo(
    () => (selectedPlace ? withDetails(selectedPlace, sheetEntry?.data) : null),
    [selectedPlace, sheetEntry]
  );
  const savedEntry = bookmarks.findSaved(selectedPlace?.id);
  const sheetStatus: DetailsStatus = !selectedPlace
    ? "none"
    : !isOsmRef(selectedPlace.id)
      ? "none" // un point posé sur la carte n'a pas d'objet OSM à interroger
      : (sheetEntry?.status ?? "loading");

  return (
    // Tant qu'une question est posée, la carte est armée : le curseur le dit,
    // et le clic répond au lieu d'ouvrir une fiche.
    <div
      className={`app-shell ${editingStop !== null ? "is-picking" : ""} ${
        guiding && !choosingRoute ? "is-navigating" : ""
      } ${(sheetPlace || liveItem) && !photoExpanded && !searching ? "has-sheet" : ""} ${searching ? "is-searching" : ""} ${run.active ? "is-running" : ""} ${cramped ? `is-cramped-${cramped}` : ""}`}
    >
      {/* **Pendant la navigation voiture, aucun calque** (demande explicite) :
          ni POI (commerces, parkings, transports…), ni signets, ni relief,
          Mapillary, trafic du calque ou ligne surlignée. Restent le fond de
          carte, l'itinéraire, son trafic et ses incidents. Les réglages ne
          changent pas : tout revient à l'arrêt, et l'écran de choix garde les
          calques — on y regarde la carte. */}
      <MapView
        groups={carGuiding ? NOTHING_ON_MAP : filters.selected}
        focusedLine={carGuiding ? null : focusedLine}
        brandPlaces={carGuiding ? null : brandPlaces}
        onBrandStale={handleBrandStale}
        onViewportChange={handleViewportChange}
        savedPlaces={carGuiding ? NOTHING_ON_MAP : mapSavedPlaces}
        savedTracks={carGuiding ? NOTHING_ON_MAP : bookmarks.visibleTracks}
        // Pendant un guidage, la trace du fichier s'efface : elle recouvrait le
        // tracé suivi, dont la partie restante ne se voyait plus.
        geoFile={guiding ? null : fileFile}
        onSelectSaved={handleMapSelectSaved}
        selectedPlace={selectedPlace}
        // Pendant le guidage, la flèche orientée remplace le point de position :
        // c'est la direction de marche qui compte, et deux repères superposés
        // au même endroit ne diraient rien de plus.
        userLocation={navigation.active || carNav.active || run.active ? null : geolocation.position}
        routeStops={stopMarkers}
        picking={editingStop !== null}
        // Le trajet guidé prime : il peut avoir été recalculé en route, et
        // c'est celui-là qu'on suit. **Pendant le choix d'un trajet voiture,
        // rien d'autre que les propositions** : `carNav.mapRoute` y est nul, et
        // retomber sur l'itinéraire du panneau — calculé par OSRM, pas par
        // TomTom — superposait deux parcours différents du même bleu, qui
        // semblaient n'en faire qu'un, fourchu (constaté sur une capture).
        // Et, en voiture, c'est **le tracé de TomTom** qui est dessiné dès
        // qu'on l'a : sur le même Louvre → Bastille, OSRM proposait 3,87 km
        // quand TomTom en prenait 2,76 — deux routes différentes, pas deux
        // estimations de la même. Montrer l'une en annonçant la durée de
        // l'autre était l'incohérence la plus gênante des deux.
        route={
          navigation.mapRoute ??
          carNav.mapRoute ??
          // Pendant un choix (voiture ou vélo), seules les propositions sont tracées.
          (carNav.active || navigation.status === "choosing" ? null : (carEta?.result ?? route))
        }
        navigation={navigation.map ?? carNav.map ?? transitNav.map ?? run.map}
        onNavigationPan={carNav.active ? carNav.notifyPan : run.active ? run.notifyPan : navigation.notifyPan}
        live={!carGuiding}
        onLivePick={handleLivePick}
        theme={theme}
        // En voiture, le plan : l'imagerie noie le tracé. Le choix revient à l'arrêt.
        basemap={carGuiding ? "standard" : basemap}
        is3D={is3D}
        relief={relief && !carGuiding}
        mapillary={mapillary && !carGuiding}
        traffic={traffic && !carGuiding}
        streetPosition={carGuiding ? null : streetPosition}
        onSelectStreetPhoto={setStreetPhoto}
        flyTo={flyTarget}
        northRequest={northRequest}
        onSelectPlace={handleMapSelectPlace}
        onPoiStatusChange={setPoiStatus}
        onMapError={setMapError}
        onAttributionChange={setCredits}
        onBackgroundClick={handleMapBackgroundClick}
        onSelectArea={handleMapSelectArea}
        areaOutline={sheetPlace && !searching ? (sheetPlace.area?.outline ?? null) : null}
        insetLeft={wide && ((sheetPlace && !searching && !transitPanelOpen) || (itineraryOpen && !guiding)) ? WIDE_COLUMN_PX : 0}
      />

      {/* À pied et en transports, l'itinéraire est ouvert mais les menus restent :
          changer de fond de carte ou rouvrir un signet en marchant ne doit pas
          demander d'arrêter la navigation. La feuille de style les fait
          descendre sous le bandeau de manœuvre (`.is-navigating`).

          **En voiture, non** : toute la colonne de droite s'efface une fois
          l'itinéraire retenu (`carGuiding`). On ne règle pas des calques au
          volant, et l'écran doit se lire d'un regard. */}
      {(!itineraryOpen || guiding) && !photoExpanded && !carGuiding && (
        <>
          {/* La colonne du haut à droite : l'encart météo, puis la boussole.
              Ils sont empilés plutôt que posés chacun de son côté — la boussole
              doit rester sous la météo, y compris quand celle-ci se déplie et
              pousse tout vers le bas.

              Rien de tout cela pendant un trajet : le panneau d'itinéraire
              occupe déjà le haut de l'écran, et sur un téléphone son bouton de
              fermeture se trouve exactement là. L'heure d'arrivée prime sur le
              ciel comme sur le cap. */}
          {/* La colonne de droite s'efface pendant une recherche — et elle
              seule : la barre de recherche vit dans ce même bloc, la masquer
              avec le reste la ferait disparaître au moment où l'on tape
              dedans. */}
          {(!searching || wide) && (
          <div className="map-dock" ref={publishMapDockHeight}>
            {weatherCoords && <WeatherCard coords={weatherCoords} placeName={selectedPlace?.name ?? null} />}
            <CompassButton onClick={requestNorth} />
          </div>
          )}

          <AppMenu
            theme={theme}
            center={weatherCoords}
            credits={credits}
            auto={autoTheme}
            autoSource={autoSource}
            onThemeChange={setTheme}
            onAutoTheme={setAutoTheme}
            onOpenFile={openGeoFileText}
            openApiSignal={openApiSignal}
            pairing={pairing}
          />

          {/* Les signets et les catégories **restent pendant une recherche
              d'enseigne** (demande explicite) : les effacer faisait disparaître
              la moitié des boutons au moment où l'on explore la carte. Ils ne
              s'effacent que pendant la saisie, quand le clavier ampute l'écran. */}
          {(!searching || wide) && (
            <BookmarksMenu
              bookmarks={bookmarks}
              onOpenPlace={openSaved}
              onLaunch={onLaunchFolder}
              offsetBottom={locateButtonOffset + 168}
              covered={mapOptionsOpen || filterMenuOpen}
              onOpen={collapseTransitPanel}
            />
          )}
          {(!searching || wide) && (
            <FilterMenu
              open={filterMenuOpen}
              onOpenChange={setFilterMenuOpen}
              state={filters.state}
              isSelected={filters.isSelected}
              onToggle={filters.toggle}
              onToggleAll={filters.toggleAll}
              selectedCount={filters.selected.length}
              offsetBottom={locateButtonOffset + 112}
              covered={mapOptionsOpen}
            />
          )}

          {/* La barre de recherche est le seul élément qui ne revienne pas
              pendant le guidage : elle occupe exactement la ligne du bandeau de
              manœuvre, et chercher une adresse en marchant, c'est refaire un
              itinéraire — ce qui se fait après avoir terminé.

              Le bandeau d'enseigne se range **sous** la barre et ses résultats :
              posé par-dessus, il masquait les suggestions dès qu'on recommençait
              à taper. */}
          {!guiding && (
            <SearchBar
              onSelectPlace={handleSelectFromSearchOrMap}
              homeWork={homeWork}
              onRouteTo={handleRouteTo}
              onSearchBrand={runBrandSearch}
              onOpenChange={setSearching}
              near={weatherCoords}
              onLiveAction={handleLiveAction}
              // Vider la barre quitte la recherche d'enseigne et son bandeau.
              onClear={closeBrand}
            >
              {brand && (
                <BrandBanner
                  brand={brand}
                  count={brandPlaces?.length ?? 0}
                  complete={brandComplete}
                  loading={brandLoading}
                  failed={brandFailed}
                  stale={brandStale}
                  onSearchHere={searchBrandHere}
                />
              )}
            </SearchBar>
          )}
        </>
      )}

      {itineraryOpen && !photoExpanded && !guiding && (
        <ItineraryPanel
          stops={stops}
          near={searchNear}
          ready={!!routePoints}
          geolocating={awaitingLocation && geolocation.loading}
          mode={routeMode}
          onModeChange={setRouteMode}
          editing={editingStop}
          onEditingChange={setEditingStop}
          onPickStop={handlePickStop}
          onUseCurrentLocation={handleUseCurrentLocation}
          onAddStop={handleAddStop}
          onRemoveStop={handleRemoveStop}
          onMoveStop={handleMoveStop}
          route={route}
          routeEvents={routeEvents}
          // La durée en voiture porte sa marge (`withMargin`), que le calcul
          // vienne de TomTom ou, sans clé, d'OSRM.
          liveEta={
            carEta
              ? { durationSeconds: withMargin(carEta.durationSeconds), distanceMeters: carEta.distanceMeters }
              : routeMode === "driving" && route && route.distanceMeters !== null
                ? { durationSeconds: withMargin(route.durationSeconds), distanceMeters: route.distanceMeters }
                : null
          }
          when={when}
          onWhenChange={setWhen}
          // En transports, toujours ; une heure d'arrivée seulement sans étape
          // (les tronçons s'enchaînent vers l'avant). En voiture, seulement
          // avec TomTom, qui seul connaît le trafic habituel d'une heure donnée.
          whenChoices={
            routeMode === "transit"
              ? { depart: true, arrive: stops.length <= 2 }
              : routeMode === "driving" && hasLiveEngine()
                ? { depart: true, arrive: true }
                : { depart: false, arrive: false }
          }
          journeys={journeys}
          journeyIndex={journeyIndex}
          onSelectJourney={setJourneyIndex}
          loading={routeLoading}
          error={routeError}
          onClose={handleCloseItinerary}
          onStartNavigation={handleStartNavigation}
          homeWork={homeWork}
        />
      )}

      {/* Le guidage occupe le haut et le bas de l'écran : entre les deux, la
          carte reste entière. Tout le reste de l'interface s'efface — on suit
          une rue, on ne règle pas des calques. */}
      <NavigationPanel session={navigation} />
      <CarNavigationPanel session={carNav} />
      <TransitNavigationPanel session={transitNav} />
      {__RUN_MODE__ && <RunPanel session={run} />}

      {/* Le bouton de course, sous le burger : seulement quand rien d'autre
          n'occupe l'écran — ni navigation, ni itinéraire, ni saisie. Il reste
          pendant une recherche d'enseigne : la pastille de celle-ci est bornée
          en largeur pour ne jamais passer dessous (`brand-search.css`). */}
      {/* Pas de mode course dans la version Docker (`__RUN_MODE__`). */}
      {__RUN_MODE__ && runModeEnabled && !guiding && !itineraryOpen && !photoExpanded && !searching && (
        <RunButton
          onStart={() => {
            setSelectedPlace(null);
            run.start();
          }}
        />
      )}

      {opened && !photoExpanded && !guiding && !itineraryOpen && !selectedPlace && (
        <GeoFileCard
          file={opened.file}
          error={opened.file ? null : opened.name}
          savedIn={opened.savedIn}
          onSave={() => setFileToSave(true)}
          onFollow={
            opened.file?.tracks.length
              ? (mode) => followTrack(opened.file!.tracks, opened.file!.guidance, mode, opened.file!.name)
              : undefined
          }
          onClose={() => setOpened(null)}
        />
      )}
      {dragging && <div className="geofile-drop">{t("geofile.drop")}</div>}
      {tourNotice && itineraryOpen && (
        <p className="tour-notice" role="status">
          {tourNotice}
        </p>
      )}

      {visitFolder && !guiding && !itineraryOpen && !selectedPlace && !opened && !photoExpanded && (
        <VisitPanel
          folder={visitFolder}
          visit={visit}
          here={visitHere}
          onGo={(placeId) => launchVisit("next", "walking", "free", null, [], placeId)}
          onTour={(mode, shape, endId) => launchVisit("tour", mode, shape, endId, [])}
          onClose={visit.close}
        />
      )}
      {visitFolder && visit.plan && guiding && !run.active && (
        <VisitBar
          targetName={visitTarget?.name ?? null}
          step={visitStep}
          seconds={visitSeconds}
          then={visitThen}
          bottom={(navDockClearance || 96) + 12}
          onSkip={() => {
            const plan = visit.plan!;
            launchVisit(plan.kind, plan.mode, plan.shape, plan.endId, visitTargetId ? [...plan.skipped, visitTargetId] : plan.skipped);
          }}
          onAside={() => {
            const plan = visit.plan!;
            if (visitTargetId) visit.setStatus(visitTargetId, "aside");
            launchVisit(plan.kind, plan.mode, plan.shape, plan.endId, [...plan.skipped, ...(visitTargetId ? [visitTargetId] : [])]);
          }}
          onFinish={() => {
            stopGuidance();
            visit.close();
          }}
        />
      )}

      {resume.offer && !guiding && !itineraryOpen && !selectedPlace && geolocation.position && !alreadyThere(resume.offer, geolocation.position) && (
        <ResumePrompt name={resume.offer.place.name} onResume={handleResume} onDismiss={resume.dismiss} />
      )}
      {appUpdate.offer && !resume.offer && !guiding && !itineraryOpen && !selectedPlace && (
        <UpdatePrompt update={appUpdate.offer} onDismiss={appUpdate.dismiss} />
      )}

      {!photoExpanded && !guiding && (
        <MapStatus
          // L'état des catégories ne concerne que la carte qu'on explore : sur
          // un itinéraire ou un guidage, « aucune catégorie » se posait sur le
          // panneau sans rien lui apprendre.
          status={brand || itineraryOpen || guiding ? "idle" : poiStatus}
          mapError={mapError ?? (bookmarks.saveFailed ? t("bookmarks.saveFailed") : null)}
          locationError={geolocation.error}
          // Au-dessus de la fiche ou de la colonne du guidage, comme les
          // boutons de droite : posé en bas, il passait sous la fiche d'une
          // gare, et le message ne se voyait plus.
          offsetBottom={locateButtonOffset}
        />
      )}

      {/* Pas de bouton de position pendant un guidage voiture : la barre de
          route porte déjà son « Recentrer », et deux boutons qui ramènent au
          même endroit sur le même bord ne font qu'encombrer. */}
      {/* Ni position ni calques sur le panneau des transports : il occupe toute
          la hauteur, et les deux boutons se posaient sur le détail du trajet.
          En voiture et à pied, le panneau est court et les laisse libres. */}
      {/* Ni l'un ni l'autre quand on **tape** dans le panneau d'itinéraire :
          clavier ouvert, il ne reste que la moitié de l'écran, et les deux
          boutons remontaient sur « Démarrer » (capture du 3 octobre 2026).
          Même règle que pour la barre de recherche (`searching`). */}
      {!photoExpanded && !carGuiding && (wide || (!searching && !transitPanelOpen && !typingInPanel)) && (
        <LocateButton onClick={handleLocate} loading={geolocation.loading} offsetBottom={locateButtonOffset} />
      )}

      {!photoExpanded && !carGuiding && (wide || (!searching && !transitPanelOpen && !typingInPanel)) && (
      <MapOptionsMenu
        open={mapOptionsOpen}
        onOpenChange={setMapOptionsOpen}
        basemap={basemap}
        onBasemapChange={setBasemap}
        is3D={is3D}
        relief={relief}
        onToggleRelief={toggleRelief}
        onToggle3D={toggle3D}
        mapillary={mapillary}
        onToggleMapillary={toggleMapillary}
        traffic={traffic}
        onToggleTraffic={toggleTraffic}
        offsetBottom={locateButtonOffset + 56}
      />
      )}

      {/* La fiche s'efface aussi pendant une recherche. Elle occupe la moitié
          basse de l'écran et recouvrait la liste des résultats : on n'en voyait
          qu'un seul, sous le clavier. Elle n'est pas fermée pour autant — le
          lieu reste sélectionné, et refermer la recherche la ramène. */}
      {sheetPlace && !photoExpanded && !searching && !transitPanelOpen && (
        <PlaceSheet
          place={sheetPlace}
          detailsStatus={sheetStatus}
          onLineFocus={handleLineFocus}
          refreshToken={sheetRefresh}
          onClose={() => setSelectedPlace(null)}
          onStartItinerary={handleStartItinerary}
          savedIn={savedEntry ? { name: savedEntry.folder.name, color: savedEntry.folder.color } : null}
          onSave={() => setPlaceToSave(sheetPlace)}
          onUnsave={() => bookmarks.removePlace(sheetPlace.id)}
          onHeightChange={setSheetHeight}
          onContribute={() => setPlaceToContribute(sheetPlace)}
        />
      )}
      {liveItem && !sheetPlace && !photoExpanded && !searching && !transitPanelOpen && (
        <LiveSheet
          item={liveItem}
          onClose={() => setLiveItem(null)}
          onRoute={() => handleRouteTo(liveAsPlace(liveItem))}
          onHeightChange={setSheetHeight}
        />
      )}
      {streetPhoto && (
        <StreetPhoto
          photo={streetPhoto}
          expanded={photoExpanded}
          onToggleExpanded={() => setPhotoExpanded((prev) => !prev)}
          onPosition={handlePhotoPosition}
          onClose={closeStreetPhoto}
        />
      )}

      {placeToSave && (
        <SavePlaceDialog
          name={bookmarks.findSaved(placeToSave.id)?.place.name ?? placeToSave.name}
          savedFolderId={bookmarks.findSaved(placeToSave.id)?.folder.id}
          bookmarks={bookmarks}
          onSubmit={(folderId, name) => {
            bookmarks.savePlace(folderId, placeToSave, name);
            return null;
          }}
          onClose={() => setPlaceToSave(null)}
        />
      )}

      {fileToSave && fileFile && (
        <SavePlaceDialog
          name={null}
          newFolderName={fileFile.name}
          bookmarks={bookmarks}
          onSubmit={(folderId) => saveFile(folderId)}
          onClose={() => setFileToSave(false)}
        />
      )}

      {placeToContribute && (
        <Suspense fallback={null}>
          <OsmContribDialog
            place={placeToContribute}
            theme={theme}
            onClose={() => setPlaceToContribute(null)}
            onPublished={(published) => {
              setPlaceToContribute(null);
              // La fiche reprend ce qui vient d'être écrit, catégorie comprise ;
              // l'identifiant reste `web/…` : le point vient d'être créé, et les
              // copies d'OSM (Overpass) ne le connaissent pas encore.
              const category = OSM_CATEGORIES.find((c) => c.tag[1] === published.rawType);
              const group = category ? groupFromTags({ [category.tag[0]]: category.tag[1] }) : null;
              setSelectedPlace((current) => (current?.id === published.id ? { ...published, group } : current));
            }}
          />
        </Suspense>
      )}

      {/* La fenêtre d'accueil vit **hors** des conditions d'affichage de la
          carte : elle doit se montrer au premier lancement quoi que
          l'application ait par ailleurs à l'écran, et elle se pose sur le voile
          commun, comme les autres fenêtres. */}
      {firstRunOpen && (
        <FirstRunNotice
          onClose={() => setFirstRunOpen(false)}
          onAddKey={() => setOpenApiSignal((count) => count + 1)}
        />
      )}
    </div>
  );
}

/**
 * Le nom d'un point du parcours pour un historique, ou `null` quand il n'en a
 * pas : « ma position » est un rôle, pas un lieu, et le guidage lui trouvera
 * son adresse par géocodage inverse. Relu six mois plus tard, « Ma position »
 * ne dirait rien.
 */
function stopName(stop: RouteStop | undefined): string | null {
  if (!stop) return null;
  return stop.kind === "current" ? null : stop.place.name;
}

/** Ce qu'on sait des détails d'un lieu, et si la recherche a abouti. */
interface DetailsEntry {
  status: "loading" | "done" | "error";
  data?: PlaceDetails;
}

/** Complète un lieu avec les champs rapportés par la source, s'il y en a. */
function withDetails(place: Place, details: PlaceDetails | undefined): Place {
  if (!details) return place;
  return {
    ...place,
    address: details.address ?? place.address,
    openingHours: details.openingHours ?? place.openingHours,
    phone: details.phone ?? place.phone,
    website: details.website ?? place.website,
    wikidata: details.wikidata ?? place.wikidata,
    wikipedia: details.wikipedia ?? place.wikipedia,
  };
}

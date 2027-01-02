import { UpdateCheck } from "./AppUpdates";
import { lazy, Suspense, useEffect, useRef, useState, memo } from "react";
import { Coffee, Download, FolderOpen, History, KeyRound, MapPinPlus, Menu, Moon, RefreshCw, Scale, Settings, Sun, SunMoon, ToggleRight, TrainFront, X } from "lucide-react";
import type { AutoSource, Theme } from "../hooks/useTheme";
import { useI18n, useLangSetting, type Lang, type TranslationKey } from "../i18n";
import type { LonLat } from "../types";
import { CONFIG } from "../config";
import { GEO_FILE_ACCEPT } from "../services/geoFile";
// Navigation guidée — voir `src/navigation/README.md`. La section entière est
// fournie par le module ; la fenêtre ne fait que lui donner sa place.
import { ApiKeysSettings } from "./ApiKeysSettings";
import { OsmAccountSettings } from "./OsmAccountSettings";
import { setContribEnabled, useOsmContrib } from "../services/osmContrib";
import { HistoryPanel, ModesSettings, navText, NavigationSettings } from "../navigation";
import { LiveModesSettings } from "../live";
import { HomeWorkSettings } from "./HomeWorkSettings";
import { SyncSettings } from "./SyncSettings";
import type { Pairing } from "../services/pairing";
import { SourcesList } from "./SourcesList";
import { useBackClose } from "../hooks/useBackClose";
import { setStationsFirstEnabled, stationsFirstEnabled } from "../search/searchResults";

// Les fenêtres du menu ne servent qu'à leur ouverture : chargées à la demande,
// elles sortent du démarrage (la carte réduite, les contours, le téléchargement).
const DownloadPanel = lazy(() => import("./DownloadPanel").then((m) => ({ default: m.DownloadPanel })));

// ---------------------------------------------------------------------------
// Menu principal (bouton burger, en haut à gauche).
//
// Il rassemble ce qui règle l'application elle-même, par opposition au menu
// des calques — qui règle le rendu de la carte — et à celui des catégories,
// qui règle ce qu'elle montre.
//
// Deux temps : le burger découvre une courte liste d'entrées — « Paramètres »,
// « Téléchargement », « Historique », « Modes », « API », « Synchronisation », « Sources et licences » — et l'entrée choisie ouvre une **fenêtre au centre de
// l'écran**, posée sur un voile. Le menu reste ainsi une table des matières,
// que d'autres entrées pourront rejoindre, et les réglages eux-mêmes ne
// s'ajustent pas du coin de l'œil en regardant la carte.
// ---------------------------------------------------------------------------

/**
 * Choix du thème, à trois positions. « Automatique » n'est pas un troisième
 * thème mais l'absence de choix : l'application suit alors la lumière ambiante
 * (ou, sans capteur, l'appareil), et bascule en cours de route.
 */
const THEMES: { id: Theme | "auto"; label: TranslationKey; icon: typeof Sun }[] = [
  { id: "auto", label: "settings.theme.auto", icon: SunMoon },
  { id: "light", label: "settings.theme.light", icon: Sun },
  { id: "dark", label: "settings.theme.dark", icon: Moon },
];

/**
 * Choix de la langue, sur le même modèle. Les noms de langues restent dans
 * leur propre langue — « Français » ne se traduit pas pour qui cherche à
 * quitter une interface qu'il ne lit pas.
 */
const LANGS: { id: Lang | "system"; label: TranslationKey | string }[] = [
  { id: "system", label: "settings.language.system" },
  { id: "fr", label: "Français" },
  { id: "en", label: "English" },
];

interface AppMenuProps {
  theme: Theme;
  /**
   * Centre de la carte principale, pour ouvrir la carte de sélection du
   * téléchargement là où l'utilisateur regarde plutôt qu'à Paris.
   */
  center: LonLat | null;
  /**
   * Les crédits des sources de carte en vigueur, relevés par `MapView`.
   * Ils vivent au bas de ce menu depuis qu'ils ne barrent plus la carte.
   */
  credits: string[];
  /** Vrai tant que l'utilisateur n'a pas choisi de thème lui-même. */
  auto: boolean;
  /** Ce que suit le thème automatique : le capteur de lumière, ou l'appareil. */
  autoSource: AutoSource;
  onThemeChange: (theme: Theme) => void;
  onAutoTheme: () => void;
  /** Un fichier GPX, KML ou GeoJSON choisi par « Ouvrir un fichier ». */
  onOpenFile: (name: string, text: string) => void;
  /**
   * Compteur qu'on incrémente pour demander l'ouverture de l'écran des clés.
   *
   * Un nombre, et non un booléen : la fenêtre d'accueil doit pouvoir rouvrir
   * cet écran autant de fois qu'on le lui demande, or un booléen déjà à vrai ne
   * redéclencherait rien. `0` signifie « personne n'a rien demandé ».
   *
   * `apiOpen` reste **local à ce menu**. Le lever jusqu'à `App` pour un seul
   * appelant ferait traverser tout le rendu à un état qui ne regarde que le
   * menu, et le projet n'a délibérément pas de contexte pour l'y conduire.
   */
  openApiSignal?: number;
  /** Un QR code de synchronisation vient d'être scanné : ouvre la fenêtre, à confirmer. */
  pairing?: Pairing | null;
}

/**
 * Un crédit de source, rendu en éléments React.
 *
 * Ces chaînes viennent du style de carte, donc d'un tiers, et portent des
 * balises `<a>` vers les licences. Les injecter en HTML brut ferait confiance à
 * ce tiers pour tout le document ; on les analyse donc et on ne reconstruit
 * **que** du texte et des liens — tout le reste est ignoré. Les liens comptent :
 * une attribution qui ne mène pas à la licence ne vaut pas grand-chose.
 */
function renderCredit(html: string): React.ReactNode[] {
  const root = new DOMParser().parseFromString(html, "text/html").body;
  return [...root.childNodes].map((node, index) => {
    if (node.nodeType === Node.TEXT_NODE) return node.textContent;
    const element = node as HTMLElement;
    const href = element.tagName === "A" ? element.getAttribute("href") : null;
    // Seuls `http(s)` sont suivis : une URL `javascript:` venue d'un style
    // tiers n'a rien à faire dans un lien qu'on rend cliquable.
    if (href && /^https?:\/\//i.test(href)) {
      return (
        <a key={index} href={href} target="_blank" rel="noreferrer">
          {element.textContent}
        </a>
      );
    }
    return element.textContent;
  });
}

// Protégé contre les rendus inutiles (`memo`) : `App` se redessine à chaque
// relevé GPS d'une navigation, et ce composant n'a alors rien de neuf à montrer.
export const AppMenu = memo(function AppMenu({ theme, center, credits, auto, autoSource, onThemeChange, onAutoTheme, onOpenFile, openApiSignal, pairing = null }: AppMenuProps) {
  const { t } = useI18n();
  const language = useLangSetting();
  const [menuOpen, setMenuOpen] = useState(false);
  const [settingsOpen, setSettingsOpen] = useState(false);
  const [stationsFirst, setStationsFirst] = useState(stationsFirstEnabled);
  const osmContrib = useOsmContrib();
  // Les clés d'API ont leur propre fenêtre : longue, rarement ouverte, elle
  // noyait le thème et la langue au bas des paramètres.
  const [apiOpen, setApiOpen] = useState(false);
  // Les interrupteurs des modes : bouton de course, fiches de fin.
  const [modesOpen, setModesOpen] = useState(false);
  const [downloadOpen, setDownloadOpen] = useState(false);
  const [historyOpen, setHistoryOpen] = useState(false);
  // Lier l'appareil à la version Docker (demande explicite : hors des paramètres).
  const [syncOpen, setSyncOpen] = useState(false);
  // D'où viennent les données, et sous quelle licence (Transitous exige ce lien).
  const [sourcesOpen, setSourcesOpen] = useState(false);
  const wrapRef = useRef<HTMLDivElement>(null);
  const fileRef = useRef<HTMLInputElement>(null);
  const closeRef = useRef<HTMLButtonElement>(null);

  // Ouverture de l'écran des clés demandée du dehors (fenêtre d'accueil).
  //
  // L'ajustement se fait **pendant le rendu**, et non dans un effet : c'est le
  // patron que React prévoit pour réagir au changement d'une prop, et un effet
  // qui appelle `setState` déclenche un rendu de plus pour rien. Le menu se
  // referme au passage — la fenêtre des clés se pose par-dessus, et le laisser
  // ouvert derrière elle n'aurait aucun sens une fois qu'on la fermera.
  const [handledApiSignal, setHandledApiSignal] = useState(openApiSignal ?? 0);
  if ((openApiSignal ?? 0) !== handledApiSignal) {
    setHandledApiSignal(openApiSignal ?? 0);
    setMenuOpen(false);
    setApiOpen(true);
  }
  // Même patron. `scanned` s'oublie quand on rouvre la fenêtre par le menu : le code n'a servi qu'une fois.
  const [handledPairing, setHandledPairing] = useState<Pairing | null>(null);
  const [scanned, setScanned] = useState<Pairing | null>(null);
  if (pairing !== handledPairing) {
    setHandledPairing(pairing);
    setScanned(pairing);
    setMenuOpen(false);
    setSyncOpen(pairing !== null);
  }

  // Menu déroulé : fermeture au clic à l'extérieur et à Échap, comme les
  // autres menus flottants de l'application.
  useEffect(() => {
    if (!menuOpen) return;
    function onPointerDown(e: PointerEvent) {
      if (!wrapRef.current?.contains(e.target as Node)) setMenuOpen(false);
    }
    function onKeyDown(e: KeyboardEvent) {
      if (e.key === "Escape") setMenuOpen(false);
    }
    document.addEventListener("pointerdown", onPointerDown);
    document.addEventListener("keydown", onKeyDown);
    return () => {
      document.removeEventListener("pointerdown", onPointerDown);
      document.removeEventListener("keydown", onKeyDown);
    };
  }, [menuOpen]);

  // Fenêtres des paramètres et des clés d'API : Échap les ferme aussi. Le clic
  // à l'extérieur, lui, est porté par le voile — il couvre tout, il n'y a rien
  // à écouter sur le document. Une seule est ouverte à la fois, d'où un seul
  // bouton de fermeture à viser.
  const dialogOpen = settingsOpen || apiOpen || modesOpen || syncOpen || sourcesOpen;
  // Le geste retour ferme le menu déroulé, et les fenêtres des paramètres, des
  // modes et des clés d'API comme leur croix (`hooks/useBackClose.ts`).
  useBackClose(menuOpen, () => setMenuOpen(false));
  useBackClose(dialogOpen, () => {
    setSettingsOpen(false);
    setApiOpen(false);
    setModesOpen(false);
    setSyncOpen(false);
    setSourcesOpen(false);
  });
  useEffect(() => {
    if (!dialogOpen) return;
    function onKeyDown(e: KeyboardEvent) {
      if (e.key === "Escape") {
        setSettingsOpen(false);
        setApiOpen(false);
        setModesOpen(false);
        setSyncOpen(false);
        setSourcesOpen(false);
      }
    }
    document.addEventListener("keydown", onKeyDown);
    // Le clavier arrive dans la fenêtre plutôt que de rester sur la carte.
    closeRef.current?.focus();
    return () => document.removeEventListener("keydown", onKeyDown);
  }, [dialogOpen]);

  const current = auto ? "auto" : theme;

  return (
    <>
      <div className="app-menu" ref={wrapRef}>
        <input
          ref={fileRef}
          type="file"
          accept={GEO_FILE_ACCEPT}
          hidden
          onChange={(event) => {
            const file = event.target.files?.[0];
            event.target.value = "";
            setMenuOpen(false);
            if (file) void file.text().then((text) => onOpenFile(file.name, text));
          }}
        />
        <button
          className={`app-menu-button ${menuOpen ? "is-open" : ""}`}
          onClick={() => setMenuOpen((prev) => !prev)}
          aria-label={t("menu.aria")}
          aria-expanded={menuOpen}
          title={t("menu.title")}
        >
          {menuOpen ? <X size={20} /> : <Menu size={20} />}
        </button>

        {menuOpen && (
          <div className="app-menu-panel" role="menu">
            <button
              className="app-menu-item"
              role="menuitem"
              onClick={() => {
                setMenuOpen(false);
                setSettingsOpen(true);
              }}
            >
              <Settings size={17} />
              {t("menu.settings")}
            </button>
            <button
              className="app-menu-item"
              role="menuitem"
              onClick={() => {
                setMenuOpen(false);
                setDownloadOpen(true);
              }}
            >
              <Download size={17} />
              {t("menu.download")}
            </button>
            {/* Navigation guidée — voir `src/navigation/README.md`. L'entrée et
                son panneau viennent du module ; le menu ne fait que les
                référencer. */}
            <button
              className="app-menu-item"
              role="menuitem"
              onClick={() => {
                setMenuOpen(false);
                setHistoryOpen(true);
              }}
            >
              <History size={17} />
              {navText("menu.history")}
            </button>
            {/* « Modes » règle surtout la course, absente de la version Docker :
                l'entrée n'y a pas d'objet (demande explicite). */}
            {__RUN_MODE__ && (
              <button
                className="app-menu-item"
                role="menuitem"
                onClick={() => {
                  setMenuOpen(false);
                  setModesOpen(true);
                }}
              >
                <ToggleRight size={17} />
                {navText("menu.modes")}
              </button>
            )}
            {/* Une trace ou des points (GPX, KML, GeoJSON) : le même chemin que
                les fichiers ouverts depuis une autre application, et la seule
                voie dans la version Docker (avec le glisser-déposer). */}
            <button className="app-menu-item" role="menuitem" onClick={() => fileRef.current?.click()}>
              <FolderOpen size={17} />
              {t("menu.openFile")}
            </button>
            <button
              className="app-menu-item"
              role="menuitem"
              onClick={() => {
                setMenuOpen(false);
                setApiOpen(true);
              }}
            >
              <KeyRound size={17} />
              {t("menu.api")}
            </button>
            {/* La version web n'a pas de serveur avec qui se synchroniser. */}
            {__TARGET__ !== "web" && (
              <button
                className="app-menu-item"
                role="menuitem"
                onClick={() => {
                  setMenuOpen(false);
                  setScanned(null);
                  setSyncOpen(true);
                }}
              >
                <RefreshCw size={17} />
                {t("sync.title")}
              </button>
            )}
            <button
              className="app-menu-item"
              role="menuitem"
              onClick={() => {
                setMenuOpen(false);
                setSourcesOpen(true);
              }}
            >
              <Scale size={17} />
              {t("menu.sources")}
            </button>

            {/* Soutenir l'auteur : un lien, ouvert dans le navigateur, et non
                le bouton livré par Buy Me a Coffee — voir `CONFIG.SUPPORT_URL`.
                Il ferme le menu comme les autres entrées, pour ne pas le
                retrouver ouvert en revenant du navigateur. */}
            <a
              className="app-menu-coffee"
              role="menuitem"
              href={CONFIG.SUPPORT_URL}
              target="_blank"
              rel="noreferrer"
              onClick={() => setMenuOpen(false)}
            >
              <Coffee size={16} />
              {t("menu.coffee")}
            </a>

            {/* Les crédits des sources, au bas du menu.
                Ils étaient un bandeau pleine largeur posé sur la carte, qui
                recouvrait les boutons flottants sur un téléphone. La licence
                ODbL impose de les **conserver**, pas de les afficher en
                permanence par-dessus la carte : ils sont donc ici, à un geste,
                et suivent exactement les sources allumées. */}
            <div className="app-menu-credits">
              {credits.map((credit) => (
                <p key={credit}>{renderCredit(credit)}</p>
              ))}
              {/* La version, sous les crédits : `package.json`, injectée par
                  `vite.config.ts`. */}
              <p className="app-menu-version">{t("menu.version", { version: __APP_VERSION__ })}</p>
            </div>
          </div>
        )}
      </div>

      <Suspense fallback={null}>
        {downloadOpen && <DownloadPanel center={center} onClose={() => setDownloadOpen(false)} />}
        {historyOpen && <HistoryPanel onClose={() => setHistoryOpen(false)} />}
      </Suspense>


      {syncOpen && (
        <div className="modal-backdrop" onClick={() => setSyncOpen(false)}>
          <div
            className="settings-dialog"
            role="dialog"
            aria-modal="true"
            aria-labelledby="sync-title"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="settings-head">
              <h2 className="settings-title" id="sync-title">
                {t("sync.title")}
              </h2>
              <button ref={closeRef} className="settings-close" onClick={() => setSyncOpen(false)} aria-label={t("sync.close")}>
                <X size={18} />
              </button>
            </div>
            <SyncSettings key={scanned?.code} pairing={scanned} />
          </div>
        </div>
      )}

      {sourcesOpen && (
        <div className="modal-backdrop" onClick={() => setSourcesOpen(false)}>
          <div
            className="settings-dialog"
            role="dialog"
            aria-modal="true"
            aria-labelledby="sources-title"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="settings-head">
              <h2 className="settings-title" id="sources-title">
                {t("sources.title")}
              </h2>
              <button ref={closeRef} className="settings-close" onClick={() => setSourcesOpen(false)} aria-label={t("sources.close")}>
                <X size={18} />
              </button>
            </div>
            <SourcesList />
          </div>
        </div>
      )}

      {settingsOpen && (
        // Le voile ferme au clic ; l'arrêt de propagation sur la fenêtre évite
        // qu'un clic dans les réglages ne la referme aussitôt.
        <div className="modal-backdrop" onClick={() => setSettingsOpen(false)}>
          <div
            className="settings-dialog"
            role="dialog"
            aria-modal="true"
            aria-labelledby="settings-title"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="settings-head">
              <h2 className="settings-title" id="settings-title">
                {t("settings.title")}
              </h2>
              <button
                ref={closeRef}
                className="settings-close"
                onClick={() => setSettingsOpen(false)}
                aria-label={t("settings.close")}
              >
                <X size={18} />
              </button>
            </div>

            <div className="settings-field">
              <span className="settings-field-label">{t("settings.theme")}</span>
              <div className="segmented" role="radiogroup" aria-label={t("settings.theme")}>
                {THEMES.map(({ id, label, icon: Icon }) => (
                  <button
                    key={id}
                    className={`segmented-option ${current === id ? "is-active" : ""}`}
                    onClick={() => (id === "auto" ? onAutoTheme() : onThemeChange(id))}
                    role="radio"
                    aria-checked={current === id}
                  >
                    <Icon size={16} />
                    {t(label)}
                  </button>
                ))}
              </div>
              {auto && (
                <p className="settings-hint">
                  {t(autoSource === "sensor" ? "settings.theme.hintSensor" : "settings.theme.hintSystem")}
                </p>
              )}
            </div>

            <div className="settings-field">
              <span className="settings-field-label">{t("settings.language")}</span>
              <div className="segmented" role="radiogroup" aria-label={t("settings.language")}>
                {LANGS.map(({ id, label }) => {
                  const active = (language.followSystem ? "system" : language.lang) === id;
                  return (
                    <button
                      key={id}
                      className={`segmented-option ${active ? "is-active" : ""}`}
                      onClick={() => (id === "system" ? language.followSystemLang() : language.setLang(id))}
                      role="radio"
                      aria-checked={active}
                      lang={id === "system" ? undefined : id}
                    >
                      {id === "system" ? t(label as TranslationKey) : label}
                    </button>
                  );
                })}
              </div>
              {language.followSystem && <p className="settings-hint">{t("settings.language.hint")}</p>}
            </div>

            {/* Refonte de la recherche (demande explicite) : réglable, actif par
                défaut. Lu à chaque recherche, sans rien à propager. */}
            <button
              className="modes-row settings-switch-row"
              onClick={() => {
                setStationsFirstEnabled(!stationsFirst);
                setStationsFirst(!stationsFirst);
              }}
              role="switch"
              aria-checked={stationsFirst}
            >
              <span className="modes-row-text">
                <span className="modes-row-label">
                  <TrainFront size={16} />
                  {t("settings.stationsFirst")}
                </span>
                <span className="modes-row-hint">{t("settings.stationsFirst.hint")}</span>
              </span>
              <span className={`toggle-switch ${stationsFirst ? "is-on" : ""}`} aria-hidden="true">
                <span className="toggle-switch-knob" />
              </span>
            </button>

            <HomeWorkSettings />
            <NavigationSettings />
            <UpdateCheck />
          </div>
        </div>
      )}

      {modesOpen && (
        <div className="modal-backdrop" onClick={() => setModesOpen(false)}>
          <div
            className="settings-dialog"
            role="dialog"
            aria-modal="true"
            aria-labelledby="modes-title"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="settings-head">
              <h2 className="settings-title" id="modes-title">
                {navText("modes.title")}
              </h2>
              <button
                ref={closeRef}
                className="settings-close"
                onClick={() => setModesOpen(false)}
                aria-label={t("settings.close")}
              >
                <X size={18} />
              </button>
            </div>

            <ModesSettings />
            {/* Vélos en libre-service, carburants et recharge (`src/live/`). */}
            <LiveModesSettings />
            {/* « + OSM » sur la fiche d'un lieu trouvé sur le web, rangé dans
                « Modes » (demande explicite). Hors de `ModesSettings`, qui
                appartient au module de navigation et doit rester retirable
                d'un bloc ; même ligne, même style. Éteint par défaut : éteint,
                rien n'est chargé. */}
            <button
              className="modes-row"
              onClick={() => setContribEnabled(!osmContrib.enabled)}
              role="switch"
              aria-checked={osmContrib.enabled}
            >
              <span className="modes-row-text">
                <span className="modes-row-label">
                  <MapPinPlus size={16} />
                  {t("settings.osmContrib")}
                </span>
                <span className="modes-row-hint">{t("settings.osmContrib.hint")}</span>
              </span>
              <span className={`toggle-switch ${osmContrib.enabled ? "is-on" : ""}`} aria-hidden="true">
                <span className="toggle-switch-knob" />
              </span>
            </button>

          </div>
        </div>
      )}

      {apiOpen && (
        <div className="modal-backdrop" onClick={() => setApiOpen(false)}>
          <div
            className="settings-dialog"
            role="dialog"
            aria-modal="true"
            aria-labelledby="api-title"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="settings-head">
              <h2 className="settings-title" id="api-title">
                {t("apikeys.title")}
              </h2>
              <button
                ref={closeRef}
                className="settings-close"
                onClick={() => setApiOpen(false)}
                aria-label={t("settings.close")}
              >
                <X size={18} />
              </button>
            </div>

            <ApiKeysSettings />
            <OsmAccountSettings />
          </div>
        </div>
      )}
    </>
  );
});

import { lazy, Suspense, useEffect, useState } from "react";
import { useI18n } from "../i18n";
import { pairingAppLink, pairingPage, type Pairing } from "../services/pairing";
import {
  failureOf,
  isLoopback,
  linkDevice,
  newPairingCode,
  removeDevice,
  serverAddress,
  syncDevices,
  syncNow,
  syncStatus,
  useSync,
  type SyncDevice,
  type SyncError,
} from "../services/sync";

// ---------------------------------------------------------------------------
// « Synchronisation », dans le menu (`services/sync.ts`).
//
// La version Docker parle à son propre serveur ; l'application Android demande
// son adresse. Un code, affiché sur un appareil déjà lié, en fait entrer un
// autre : l'afficher, c'est donner son accord. Le même code, en QR
// (`services/pairing.ts`), évite de recopier : `pairing` est alors rempli.
// ---------------------------------------------------------------------------

const QrCode = lazy(() => import("./QrCode"));

export function SyncSettings({ pairing }: { pairing: Pairing | null }) {
  const { t } = useI18n();
  const { url } = useSync();
  // Le QR code scanné avec l'appareil photo ouvre la page du serveur : sur Android, elle passe la main à l'application.
  const [inBrowser, setInBrowser] = useState(false);
  if (__TARGET__ === "docker" && pairing && !inBrowser && /Android/.test(navigator.userAgent)) {
    return (
      <div className="settings-field sync-form">
        <p className="settings-hint">{t("sync.open")}</p>
        <a className="nav-settings-button" href={pairingAppLink(pairing)}>
          {t("sync.open.app")}
        </a>
        <div className="homework-actions">
          <button onClick={() => setInBrowser(true)}>{t("sync.open.here")}</button>
        </div>
      </div>
    );
  }
  return (
    <div className="settings-field">
      {url === null ? <LinkForm pairing={pairing} /> : <Linked url={url || window.location.origin} />}
    </div>
  );
}

function LinkForm({ pairing }: { pairing: Pairing | null }) {
  const { t } = useI18n();
  const { error: lastError } = useSync();
  const docker = __TARGET__ === "docker";
  const [server, setServer] = useState<"off" | "new" | "ready" | null>(docker ? null : "ready");
  const [address, setAddress] = useState(pairing?.url ?? "");
  const [code, setCode] = useState(pairing?.code ?? "");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<SyncError | "address" | "localhost" | "link" | null>(lastError);

  useEffect(() => {
    if (docker) syncStatus("").then(setServer, (reason: unknown) => setError(failureOf(reason)));
  }, [docker]);

  const link = async (withCode: string | null) => {
    const url = docker ? "" : serverAddress(address);
    if (url === null) return setError(isLoopback(address) ? "localhost" : "address");
    setBusy(true);
    setError(null);
    try {
      await linkDevice(url, withCode);
    } catch (reason) {
      const failure = failureOf(reason);
      setError(failure === "unreachable" ? "link" : failure);
      setBusy(false);
    }
  };

  return (
    <>
      <p className="settings-hint">
        {pairing && server === "ready"
          ? t("sync.confirm", { server: new URL(pairing.url).host })
          : t(server === "off" ? "sync.off" : server === "new" ? "sync.new" : docker ? "sync.join" : "sync.joinApp")}
      </p>
      {server === "new" && (
        <button className="nav-settings-button" onClick={() => void link(null)} disabled={busy}>
          {t("sync.start")}
        </button>
      )}
      {server === "ready" && (
        <form
          className="sync-form"
          onSubmit={(event) => {
            event.preventDefault();
            void link(code);
          }}
        >
          {!docker && !pairing && (
            <input
              className="homework-input"
              value={address}
              onChange={(event) => setAddress(event.target.value)}
              placeholder="192.168.1.20:8080"
              aria-label={t("sync.address")}
              inputMode="url"
              autoCapitalize="none"
              autoCorrect="off"
            />
          )}
          {!pairing && (
            <input
              className="homework-input"
              value={code}
              onChange={(event) => setCode(event.target.value)}
              placeholder={t("sync.code")}
              aria-label={t("sync.code")}
              autoCapitalize="characters"
              autoComplete="off"
            />
          )}
          <button className="nav-settings-button" disabled={busy || !code.trim()}>
            {t("sync.link")}
          </button>
        </form>
      )}
      {error && (
        <p className="settings-hint" role="alert">
          {t(`sync.error.${error}`)}
        </p>
      )}
    </>
  );
}

function Linked({ url }: { url: string }) {
  const { t, locale } = useI18n();
  const { busy, error, lastSync } = useSync();
  const [code, setCode] = useState<string | null>(null);
  const [devices, setDevices] = useState<SyncDevice[] | null>(null);
  const [failure, setFailure] = useState<SyncError | null>(null);
  const attempt = (action: Promise<unknown>) => action.then(() => setFailure(null), (reason: unknown) => setFailure(failureOf(reason)));

  // Relue après chaque passage : un appareil qui vient d'entrer paraît.
  useEffect(() => {
    syncDevices().then(setDevices, () => {});
  }, [lastSync]);

  // Le code affiché, on guette l'appareil qui s'en sert : le dire, puis aller chercher ce qu'il apporte.
  const count = devices?.length ?? 0;
  useEffect(() => {
    if (!code || !count) return;
    const timer = window.setInterval(() => {
      syncDevices().then(
        (all) => {
          if (all.length <= count) return;
          setDevices(all);
          setCode(null);
          window.setTimeout(() => void syncNow(), 3000);
        },
        () => {}
      );
    }, 3000);
    return () => window.clearInterval(timer);
  }, [code, count]);

  const shown = failure ?? error;
  return (
    <>
      <p className="settings-hint" role="status">
        {busy
          ? t("sync.busy")
          : lastSync
            ? t("sync.last", { server: new URL(url).host, date: new Date(lastSync).toLocaleString(locale, { dateStyle: "short", timeStyle: "short" }) })
            : t("sync.never", { server: new URL(url).host })}
      </p>
      {shown && (
        <p className="settings-hint" role="alert">
          {t(`sync.error.${shown}`)}
        </p>
      )}
      <div className="homework-actions sync-actions">
        <button onClick={() => void syncNow()} disabled={busy}>
          {t("sync.now")}
        </button>
        <button onClick={() => void attempt(newPairingCode().then(setCode))}>{t("sync.add")}</button>
      </div>
      {code && <PairingCode url={url} code={`${code.slice(0, 4)}-${code.slice(4)}`} />}
      {devices?.map((device) => (
        <div className="homework-row" key={device.id}>
          <div className="homework-text">
            <span className="homework-name">{device.name}</span>
            <span className="homework-address">
              {device.me ? t("sync.me") : t("sync.since", { date: new Date(device.added).toLocaleDateString(locale) })}
            </span>
          </div>
          <div className="homework-actions">
            <button onClick={() => void attempt(removeDevice(device).then(() => setDevices((all) => all?.filter(({ id }) => id !== device.id) ?? null)))}>
              {t(device.me ? "sync.unlink" : "sync.remove")}
            </button>
          </div>
        </div>
      ))}
      <p className="settings-hint">{t("sync.hint")}</p>
    </>
  );
}

/** Le code à scanner ou à recopier, avec une adresse que l'autre appareil peut joindre. */
function PairingCode({ url, code }: Pairing) {
  const { t } = useI18n();
  const [typed, setTyped] = useState("");
  const [address, setAddress] = useState(() => serverAddress(url));
  const [refused, setRefused] = useState(false);

  if (address) {
    return (
      <div className="sync-code">
        <p>{t(address.startsWith("https:") ? "sync.add.scan" : "sync.add.scanLocal")}</p>
        <Suspense fallback={null}>
          <QrCode text={pairingPage({ url: address, code })} label={t("sync.add.qr")} />
        </Suspense>
        <p>{t("sync.add.how")}</p>
        <strong>{address}</strong>
        <strong className="sync-code-value">{code}</strong>
        <p>{t("sync.add.expires")}</p>
      </div>
    );
  }
  if (!isLoopback(url)) return <p className="settings-hint">{t("sync.add.public")}</p>;
  // Ouverte en « localhost » : la page ignore l'adresse de sa machine sur le réseau, il faut la demander.
  const { port } = new URL(url);
  return (
    <form
      className="sync-code"
      onSubmit={(event) => {
        event.preventDefault();
        const host = typed.trim();
        const found = serverAddress(port && /^[\w.-]+$/.test(host) ? `${host}:${port}` : host);
        setAddress(found);
        setRefused(!found);
      }}
    >
      <p>{t("sync.add.localhost")}</p>
      <input
        className="homework-input"
        value={typed}
        onChange={(event) => setTyped(event.target.value)}
        placeholder="192.168.1.20"
        aria-label={t("sync.add.localAddress")}
        autoComplete="off"
      />
      <button className="nav-settings-button" disabled={!typed.trim()}>
        {t("sync.add.show")}
      </button>
      {refused && <p role="alert">{t("sync.error.address")}</p>}
    </form>
  );
}

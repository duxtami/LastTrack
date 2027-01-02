import { useState } from "react";
import { useI18n } from "../i18n";
import { checkForUpdate, dailyCheckEnabled, setDailyCheck, useHandlesUpdates, type AppUpdate } from "../services/appUpdate";

/** Au bas des paramètres : vérifier maintenant, ou une fois par jour. */
export function UpdateCheck() {
  const { t } = useI18n();
  const handles = useHandlesUpdates();
  const [state, setState] = useState<"idle" | "checking" | "latest" | "failed" | AppUpdate>("idle");
  const [daily, setDaily] = useState(dailyCheckEnabled);
  if (!handles) return null;

  const check = () => {
    setState("checking");
    checkForUpdate().then(
      (update) => setState(update ?? "latest"),
      () => setState("failed")
    );
  };

  return (
    <div className="settings-field">
      {typeof state === "object" ? (
        <a className="nav-settings-button" href={state.url} target="_blank" rel="noreferrer">
          {t("update.available", { version: state.version })} {t("update.download")}
        </a>
      ) : (
        <button className="nav-settings-button" onClick={check} disabled={state === "checking"}>
          {t("update.check")}
        </button>
      )}
      {typeof state === "string" && state !== "idle" && (
        <p className="settings-hint" role="status">
          {t(`update.${state}`)}
        </p>
      )}
      <button
        className="modes-row settings-switch-row"
        onClick={() => {
          setDaily(!daily);
          setDailyCheck(!daily);
        }}
        role="switch"
        aria-checked={daily}
      >
        <span className="modes-row-text">
          <span className="modes-row-label">{t("update.daily")}</span>
          <span className="modes-row-hint">{t("update.daily.hint")}</span>
        </span>
        <span className={`toggle-switch ${daily ? "is-on" : ""}`} aria-hidden="true">
          <span className="toggle-switch-knob" />
        </span>
      </button>
    </div>
  );
}

/** « La version … est disponible », à l'ouverture. Même encart que la reprise de navigation. */
export function UpdatePrompt({ update, onDismiss }: { update: AppUpdate; onDismiss: () => void }) {
  const { t } = useI18n();
  const message = t("update.available", { version: update.version });
  return (
    <div className="nav-resume" role="dialog" aria-label={message}>
      <p>{message}</p>
      <div className="nav-resume-actions">
        <button className="nav-resume-no" onClick={onDismiss}>
          {t("update.later")}
        </button>
        <a className="nav-resume-yes" href={update.url} target="_blank" rel="noreferrer" onClick={onDismiss}>
          {t("update.download")}
        </a>
      </div>
    </div>
  );
}

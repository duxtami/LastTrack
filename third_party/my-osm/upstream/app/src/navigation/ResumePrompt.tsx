import { useNav } from "./strings";

/**
 * « Reprendre la navigation vers … ? », au lancement qui suit une navigation
 * coupée en route (`resume.ts`). Une question, deux réponses : rien ne repart
 * sans qu'on l'ait dit.
 */
export function ResumePrompt({ name, onResume, onDismiss }: { name: string; onResume: () => void; onDismiss: () => void }) {
  const { nav } = useNav();
  const question = name ? nav("resume.question", { name }) : nav("resume.questionUnnamed");
  return (
    <div className="nav-resume" role="dialog" aria-label={question}>
      <p>{question}</p>
      <div className="nav-resume-actions">
        <button className="nav-resume-no" onClick={onDismiss}>
          {nav("resume.no")}
        </button>
        <button className="nav-resume-yes" onClick={onResume}>
          {nav("resume.yes")}
        </button>
      </div>
    </div>
  );
}

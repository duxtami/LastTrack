// Deux signaux entre ce qui enregistre (dossiers, visites, trajets) et la
// synchronisation (`sync.ts`), qui les importe : ici, pour ne pas boucler.

function signal() {
  const listeners = new Set<() => void>();
  return {
    emit: () => listeners.forEach((listener) => listener()),
    on: (listener: () => void) => {
      listeners.add(listener);
      return () => void listeners.delete(listener);
    },
  };
}

/** Quelque chose vient d'être enregistré sur cet appareil. */
export const localSaved = signal();
/** La synchronisation vient d'écrire : relire le stockage. */
export const remoteApplied = signal();

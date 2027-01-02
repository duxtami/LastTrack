import { goBack } from './hooks/useBackClose';
import { applyLastTrackTheme } from './hooks/useTheme';

interface HostAppearance {
  destination?: { lat: number; lon: number; name: string };
  accent: string;
  onAccent: string;
  surface: string;
  onSurface: string;
  surfaceVariant: string;
  outline: string;
  isDark: boolean;
  interfaceStyle: 'ios' | 'material';
}

declare global {
  interface Window {
    LastTrackAppearance?: HostAppearance;
    LastTrackGoBack?: () => boolean;
  }
}

function applyAppearance(): void {
  const appearance = window.LastTrackAppearance;
  if (!appearance) return;
  const root = document.documentElement;
  root.dataset.lasttrackInterface = appearance.interfaceStyle === 'material' ? 'material' : 'ios';
  const colors: Record<string, string> = {
    accent: appearance.accent,
    'on-accent': appearance.onAccent,
    surface: appearance.surface,
    text: appearance.onSurface,
    variant: appearance.surfaceVariant,
    outline: appearance.outline,
  };
  for (const [role, value] of Object.entries(colors)) {
    if (/^#[0-9a-f]{6,8}$/i.test(value)) root.style.setProperty(`--lasttrack-${role}`, value);
  }
  root.style.colorScheme = appearance.isDark ? 'dark' : 'light';
  applyLastTrackTheme(appearance.isDark);
}

window.LastTrackGoBack = goBack;
window.addEventListener('lasttrack:appearance', applyAppearance);
applyAppearance();

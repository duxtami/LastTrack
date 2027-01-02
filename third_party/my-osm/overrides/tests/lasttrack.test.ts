import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

vi.mock('../src/services/ambientLight', () => ({
  hasAmbientLightPlugin: () => false,
  watchBrightness: () => () => {},
}));

describe('LastTrack embedded map integration', () => {
  let events: Map<string, () => void>;
  let css: Map<string, string>;
  let root: { dataset: Record<string, string>; style: { colorScheme: string; setProperty: (name: string, value: string) => void } };
  let host: Record<string, unknown>;

  beforeEach(() => {
    vi.resetModules();
    events = new Map();
    css = new Map();
    root = {
      dataset: {},
      style: { colorScheme: '', setProperty: (name, value) => css.set(name, value) },
    };
    host = {
      addEventListener: (name: string, handler: () => void) => events.set(name, handler),
      removeEventListener: vi.fn(),
      matchMedia: () => ({ matches: false, addEventListener: vi.fn(), removeEventListener: vi.fn() }),
    };
    vi.stubGlobal('window', host);
    vi.stubGlobal('document', { documentElement: root });
    vi.stubGlobal('localStorage', { getItem: () => null, setItem: vi.fn(), removeItem: vi.fn() });
  });

  afterEach(() => vi.unstubAllGlobals());

  it('applies the Android theme supplied before the app loads', async () => {
    host.LastTrackAppearance = {
      accent: '#006B58', onAccent: '#FFFFFF', surface: '#101418', onSurface: '#F4F4F4',
      surfaceVariant: '#252A30', outline: '#B0B5BC', isDark: true, interfaceStyle: 'material',
    };
    await import('../src/lasttrack');
    expect(root.dataset.lasttrackInterface).toBe('material');
    expect(root.dataset.theme).toBe('dark');
    expect(root.style.colorScheme).toBe('dark');
    expect(css.get('--lasttrack-accent')).toBe('#006B58');
  });

  it('switches interface and map theme on a later native appearance event', async () => {
    await import('../src/lasttrack');
    host.LastTrackAppearance = {
      accent: '#0A84FF', onAccent: '#FFFFFF', surface: '#FFFFFF', onSurface: '#1C1C1E',
      surfaceVariant: '#F2F2F7', outline: '#636366', isDark: false, interfaceStyle: 'ios',
    };
    events.get('lasttrack:appearance')?.();
    expect(root.dataset.lasttrackInterface).toBe('ios');
    expect(root.dataset.theme).toBe('light');
    expect(root.style.colorScheme).toBe('light');
    expect(css.get('--lasttrack-surface')).toBe('#FFFFFF');
    expect((host.LastTrackGoBack as () => boolean)()).toBe(false);
  });

  it('disables the standalone upstream APK updater in the embedded application', async () => {
    const { useHandlesUpdates } = await import('../src/services/appUpdate');
    expect(useHandlesUpdates()).toBe(false);
  });
});

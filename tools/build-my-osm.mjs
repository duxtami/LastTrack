import { createHash } from 'node:crypto';
import { execFileSync } from 'node:child_process';
import { cpSync, existsSync, mkdirSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const projectRoot = resolve(dirname(fileURLToPath(import.meta.url)), '..');
const upstream = join(projectRoot, 'third_party/my-osm/upstream/app');
const overrides = join(projectRoot, 'third_party/my-osm/overrides');
const staging = process.env.LASTTRACK_WEB_BUILD_DIR
  ? resolve(process.env.LASTTRACK_WEB_BUILD_DIR)
  : join(projectRoot, 'build/my-osm-web');
const destination = join(projectRoot, 'app/build/generated/myosm/public');

if (!existsSync(join(upstream, 'package-lock.json'))) {
  throw new Error('Missing vendored source. Run node tools/sync-my-osm.mjs first.');
}

mkdirSync(staging, { recursive: true });
cpSync(upstream, staging, { recursive: true, filter: (source) => !source.split(/[\\/]/).some((part) => ['node_modules', 'dist', '.env.local', '.env.production.local'].includes(part)) });
cpSync(overrides, staging, { recursive: true });
cpSync(join(projectRoot, 'app/src/main/res/font/google_sans_flex.ttf'), join(staging, 'public/lasttrack-sans.ttf'));

function transformSource(relativePath, transform) {
  const path = join(staging, relativePath);
  const original = readFileSync(path, 'utf8');
  const updated = transform(original);
  if (updated === original) throw new Error(`Upstream integration did not apply: ${relativePath}`);
  writeFileSync(path, updated);
}

transformSource('src/main.tsx', (source) => source.replace(
  "import './index.css'", "import './index.css'\nimport './lasttrack.css'\nimport './lasttrack'",
));
transformSource('src/App.tsx', (source) => source.replace(
  '  function handleSelectFromSearchOrMap(place: Place) {',
  `
  const openedPin = useRef(false);
  useEffect(() => {
    const select = () => {
      const pin = window.LastTrackAppearance?.destination;
      if (!pin || openedPin.current || !Number.isFinite(pin.lat) || !Number.isFinite(pin.lon)) return;
      openedPin.current = true;
      handleSelectFromSearchOrMap({ ...pin, id: "pin/" + pin.lon + "," + pin.lat, group: null });
    };
    select();
    window.addEventListener("lasttrack:appearance", select);
    return () => window.removeEventListener("lasttrack:appearance", select);
  }, []);
  function handleSelectFromSearchOrMap(place: Place) {`,
));
transformSource('src/services/native.ts', (source) => source.replace(
  /return .MY-OSM\/.*?;/, 'return "LastTrack/0.5.0 (+https://github.com/duxtami/LastTrack)";',
));
transformSource('src/config.ts', (source) => source.replace(
  'DEFAULT_CENTER: { lon: 10, lat: 30 }', 'DEFAULT_CENTER: { lon: 78.9629, lat: 20.5937 }',
).replace('DEFAULT_ZOOM: 1,', 'DEFAULT_ZOOM: 5,'));
transformSource('src/services/pairing.ts', (source) => source.replace(
  'package=org.osmlocal.plans;', 'package=LasTrack.duxtami.app;',
));
transformSource('tests/sync.test.ts', (source) => source.replace(
  'scheme=myosm-sync;package=org.osmlocal.plans;', 'scheme=myosm-sync;package=LasTrack.duxtami.app;',
));
transformSource('src/hooks/useTheme.ts', (source) => source + `
export function applyLastTrackTheme(dark: boolean): void {
  const next: Theme = dark ? 'dark' : 'light';
  if (mode === next) return;
  mode = next;
  syncAuto();
  publish();
}
`);
transformSource('src/services/appUpdate.ts', (source) => {
  const withoutImport = source.replace('import { nativePlugin } from "./native";\n', '');
  const start = withoutImport.indexOf('export function useHandlesUpdates(): boolean {');
  const end = withoutImport.indexOf('\nfunction read(', start);
  if (start < 0 || end < 0) throw new Error('Cannot disable standalone MY OSM updater');
  return withoutImport.slice(0, start) + 'export function useHandlesUpdates(): boolean {\n  return false;\n}\n' + withoutImport.slice(end);
});

const lockHash = createHash('sha256').update(readFileSync(join(staging, 'package-lock.json'))).digest('hex');
const installStamp = join(staging, 'node_modules/.lasttrack-lock');
if (!existsSync(installStamp) || readFileSync(installStamp, 'utf8') !== lockHash) {
  execFileSync('npm', ['ci', '--no-bin-links', '--no-audit', '--no-fund'], { cwd: staging, stdio: 'inherit' });
  writeFileSync(installStamp, lockHash);
}

const environment = { ...process.env, OSM_TARGET: 'apk', MYOSM_DIAGNOSTICS: '0' };
for (const key of Object.keys(environment)) {
  if (key.startsWith('VITE_')) delete environment[key];
}
for (const key of ['VITE_TOMTOM_KEY', 'VITE_IDFM_API_KEY', 'VITE_MAPILLARY_TOKEN', 'VITE_METEOFRANCE_API_KEY']) environment[key] = '';
const runOptions = { cwd: staging, env: environment, stdio: 'inherit' };
execFileSync(process.execPath, ['node_modules/typescript/bin/tsc', '-b'], runOptions);
execFileSync(process.execPath, ['node_modules/vite/bin/vite.js', 'build', '--logLevel', 'warn'], runOptions);

const worker = join(staging, 'dist/assets/maplibre-gl-worker.mjs');
if (!existsSync(worker)) throw new Error('Missing MapLibre worker: refusing to package a blank map.');
if (existsSync(join(staging, 'dist/sw.js'))) throw new Error('Android bundle must not contain a service worker.');
rmSync(destination, { recursive: true, force: true });
mkdirSync(destination, { recursive: true });
cpSync(join(staging, 'dist'), destination, { recursive: true });
cpSync(join(projectRoot, 'third_party/my-osm/upstream/LICENSE'), join(destination, 'MY-OSM-LICENSE.txt'));
cpSync(join(projectRoot, 'third_party/my-osm/UPSTREAM.json'), join(destination, 'MY-OSM-SOURCE.json'));
console.log('LastTrack Explore assets ready, including MapLibre worker and source attribution.');

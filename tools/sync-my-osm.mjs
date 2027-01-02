import { createHash } from 'node:crypto';
import { execFileSync } from 'node:child_process';
import { existsSync, mkdirSync, writeFileSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const projectRoot = resolve(dirname(fileURLToPath(import.meta.url)), '..');
const vendorRoot = join(projectRoot, 'third_party/my-osm');
const revision = '6999f7dbc2549a63dc541cbae2fca16dd8695446';
const sourceIndex = process.argv.indexOf('--source');
const sourceDirectory = sourceIndex < 0 ? null : process.argv[sourceIndex + 1];
const upstreamDirectory = join(vendorRoot, 'upstream');

async function download(address) {
  const response = await fetch(address);
  if (!response.ok) throw new Error(`Download failed: ${response.status} ${address}`);
  return Buffer.from(await response.arrayBuffer());
}

mkdirSync(upstreamDirectory, { recursive: true });
if (!existsSync(join(upstreamDirectory, 'app/package.json'))) {
  if (sourceDirectory) {
    const archive = execFileSync('git', [
      '-c', 'safe.directory=*', '-C', resolve(sourceDirectory), 'archive', '--format=tar', revision,
      'app', 'apk', 'LICENSE', 'README.md', 'SECURITY.md',
    ], { maxBuffer: 50 * 1024 * 1024 });
    execFileSync('tar', ['-xf', '-', '-C', upstreamDirectory], { input: archive });
  } else {
    const archive = await download(`https://codeload.github.com/Gris-S/my-osm/tar.gz/${revision}`);
    execFileSync('tar', ['-xzf', '-', '--strip-components=1', '-C', upstreamDirectory], { input: archive });
  }
}

const plugins = [
  {
    name: 'app', version: '6.0.2',
    integrity: 'SiGTGgslK4TbWJVImCUL1odul7/YFkVfkYtAYS9AAEzQpxBECBeRnuN3FFBcfZ9eiN1XxFBFchhiwpxtx/c7yQ==',
  },
  {
    name: 'filesystem', version: '6.0.3',
    integrity: 'PdIP/yOGAbG1lq1wbFbSPhXQ9/5lpTpeiok2NneawJOk6UXvy9W7QZXRo7wXAP7J6FdzU7bKfOORRXpOJpgXyw==',
  },
];

for (const plugin of plugins) {
  const destination = join(vendorRoot, 'plugins', plugin.name);
  if (existsSync(join(destination, 'src/main/java'))) continue;
  const archive = await download(`https://registry.npmjs.org/@capacitor/${plugin.name}/-/${plugin.name}-${plugin.version}.tgz`);
  const actualIntegrity = createHash('sha512').update(archive).digest('base64');
  if (actualIntegrity !== plugin.integrity) throw new Error(`Integrity mismatch: ${plugin.name}`);
  mkdirSync(destination, { recursive: true });
  execFileSync('tar', [
    '-xzf', '-', '--strip-components=2', '-C', destination, 'package/android/src',
  ], { input: archive });
  const licenseDirectory = join(destination, 'license');
  mkdirSync(licenseDirectory, { recursive: true });
  execFileSync('tar', [
    '-xzf', '-', '--strip-components=1', '-C', licenseDirectory, 'package/LICENSE', 'package/package.json',
  ], { input: archive });
}

writeFileSync(join(vendorRoot, 'UPSTREAM.json'), JSON.stringify({
  project: 'MY OSM',
  repository: 'https://github.com/Gris-S/my-osm',
  revision,
  license: 'GPL-3.0-or-later',
  nativeRuntime: 'com.capacitorjs:core:6.2.1',
  nativePlugins: plugins.map(({ name, version, integrity }) => ({ name, version, integrity: `sha512-${integrity}` })),
}, null, 2) + '\n');
console.log(`MY OSM source pinned at ${revision}; native plugin sources verified.`);

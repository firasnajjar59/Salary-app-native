import fs from 'fs';
import path from 'path';

const rootDir = process.cwd();
const srcArg = process.argv[2] || process.env.SALARY_WEB_DIR || path.resolve(rootDir, '../Salary-app');
const destDir = path.resolve(rootDir, 'www');

const FILES_TO_COPY = [
  'index.html',
  'manifest.json',
  'dd.json',
  'version.json',
  'privacy.html',
  'icon-192.png',
  'icon-512.png',
  'badge-mono-96.png'
];

const DIRS_TO_COPY = [
  'css',
  'js'
];

if (!fs.existsSync(srcArg)) {
  console.error(`Source web directory not found: ${srcArg}`);
  process.exit(1);
}

fs.rmSync(destDir, { recursive: true, force: true });
fs.mkdirSync(destDir, { recursive: true });

for (const file of FILES_TO_COPY) {
  const from = path.join(srcArg, file);
  const to = path.join(destDir, file);
  if (fs.existsSync(from)) {
    fs.copyFileSync(from, to);
  }
}

for (const dir of DIRS_TO_COPY) {
  const from = path.join(srcArg, dir);
  const to = path.join(destDir, dir);
  if (fs.existsSync(from)) {
    fs.cpSync(from, to, { recursive: true });
  }
}

console.log(`Synced Salary-app web assets from ${srcArg} -> ${destDir}`);

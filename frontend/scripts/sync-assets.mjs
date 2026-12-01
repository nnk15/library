import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const frontendRoot = path.resolve(__dirname, '..');
const repoRoot = path.resolve(frontendRoot, '..');

const mappings = [
  {
    source: path.join(repoRoot, 'docs', 'design', 'design-tokens.css'),
    target: path.join(frontendRoot, 'src', 'styles', 'design-tokens.css'),
  },
  {
    source: path.join(repoRoot, 'content', 'system', 'pages-and-copy.json'),
    target: path.join(frontendRoot, 'src', 'content', 'pages-and-copy.json'),
  },
];

for (const { source, target } of mappings) {
  if (fs.existsSync(source)) {
    fs.mkdirSync(path.dirname(target), { recursive: true });
    fs.copyFileSync(source, target);
    console.log(`[sync-assets] Synced ${path.relative(repoRoot, source)} -> ${path.relative(repoRoot, target)}`);
  } else if (fs.existsSync(target)) {
    console.log(`[sync-assets] Parent source absent; keeping existing ${path.relative(frontendRoot, target)}`);
  } else {
    throw new Error(`[sync-assets] Missing both source (${source}) and target (${target})`);
  }
}

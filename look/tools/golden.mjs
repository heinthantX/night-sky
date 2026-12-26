// Runs the scene maths inside docs/preview.html and saves the results for SceneMathTest. Run: node look/tools/golden.mjs
import { mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';

const look = fileURLToPath(new URL('..', import.meta.url));
const html = readFileSync(look + '../docs/preview.html', 'utf8');
const from = html.indexOf('const C=['), to = html.indexOf('const fit=');
if (from < 0 || to < 0) throw new Error('scene code not found in preview.html');
const helpers = html.match(/TAU=Math\.PI\*2,rnd=.*?;\n/)[0];
const SC = new Function('const ' + helpers + html.slice(from, to) + 'return SC')();

const scenes = { STARS: 'stars', MOON: 'moon', BOAT: 'waves', RAIN: 'rain', PEAKS: 'peaks', PLANET: 'planet' };
// cols, height in widths, seconds, breath, moods (0 calm, 1 so-so, 2 heavy)
const cases = [[50, 2.2, 4, 0.3, '0102100'], [24, 1, 123.4, 1.2, ''], [32, 1.6, 977.7, 0, '210210210210']];
const out = [];
for (const [scene, key] of Object.entries(scenes)) for (const [cols, H, t, b, moods] of cases) {
  const q = 1 / cols, L = [...moods].map(Number), cells = [];
  for (let y = 0; y < Math.ceil(H * cols); y++) for (let x = 0; x < cols; x++) {
    const z = SC[key][1]((x + 0.5) * q, (y + 0.5) * q, H, x, y, t, b, L, q);
    if (Math.abs(z) > 1e-9) cells.push(x + ',' + y + ',' + z.toFixed(9));
  }
  out.push([scene, cols, H, t, b, moods, cells.join(' ')].join(';'));
}
mkdirSync(look + 'src/test/resources', { recursive: true });
writeFileSync(look + 'src/test/resources/scenes.txt', out.join('\n') + '\n');
console.log(out.length + ' cases');

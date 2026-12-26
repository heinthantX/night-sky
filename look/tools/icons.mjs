// Writes the icon pack and widget previews from the same dot art the app draws. Run: node look/tools/icons.mjs
import { existsSync, mkdirSync, readFileSync, readdirSync, rmSync, writeFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';

const look = fileURLToPath(new URL('..', import.meta.url));
const main = look + 'src/main/';
const read = (p) => readFileSync(p, 'utf8');

const local = look + 'local/';
const hasLocal = existsSync(local + 'components.txt');

const art = {}, glyphs = {}, byPackage = {}, letterByPackage = {};
const readArt = (file) => {
  const lines = read(file).split('\n');
  for (let i = 0; i < lines.length; ) {
    const line = lines[i++];
    const [name, ...rest] = line.slice(1).split(' ').filter(Boolean);
    if (line[0] === '=') {
      // Art follows only where a character is first defined; later lines just add packages.
      if (/^[.13oc]{13}$/.test(lines[i] ?? '')) {
        art[name] = lines.slice(i, i + 13);
        i += 13;
      }
      rest.forEach((p) => (byPackage[p] = name));
    } else if (line[0] === '*') glyphs[name] = rest[0];
    else if (line[0] === '+') rest.forEach((p) => (letterByPackage[p] = name));
  }
};
readArt(main + 'resources/app/nightsky/look/icons.txt');
if (hasLocal) readArt(local + 'icons.txt');

const nameFor = (pkg) => {
  if (byPackage[pkg]) return byPackage[pkg];
  if (letterByPackage[pkg]) return 'letter_' + letterByPackage[pkg].toLowerCase();
  throw new Error('no icon chosen for ' + pkg + ': add it to icons.txt');
};
const rows = (name) => {
  if (!name.startsWith('letter_')) return art[name];
  const bits = glyphs[name.at(-1).toUpperCase()];
  return art.disc.map((row, y) =>
    [...row].map((k, x) => (x >= 4 && x <= 8 && y >= 3 && y <= 9 && bits[(y - 3) * 5 + x - 4] === '1' ? '.' : k)).join(''));
};

// Same layout as AppIcon.dots(); IconPackTest compares every file with it.
const ZZZ = ['1111', '..1.', '.1..', '1111'];
const dots = (name, asleep) => {
  const out = [[29, 29, 29, '#1a1a1a']];
  const p = 40 / 13;
  const body = asleep ? '#c9c9c9' : '#ffffff';
  const colour = { 1: body, o: asleep ? body : null, c: asleep ? null : body, 3: '#6b6b6b' };
  rows(name).forEach((row, y) => [...row].forEach((k, x) => {
    if (colour[k]) out.push([9 + (x + 0.5) * p, 9 + (y + 0.5) * p, p * 0.44, colour[k]]);
  }));
  if (asleep) {
    out.push([46.5, 11.5, 11.5, '#000000']);
    const z = 13 / 4;
    ZZZ.forEach((row, y) => [...row].forEach((k, x) => {
      if (k === '1') out.push([40 + (x + 0.5) * z, 5 + (y + 0.5) * z, z * 0.44, '#ff3b30']);
    }));
  }
  return out;
};

const n = (v) => +v.toFixed(3);
const circle = ([x, y, r]) => `M${n(x - r)},${n(y)}a${n(r)},${n(r)} 0 1,0 ${n(2 * r)},0a${n(r)},${n(r)} 0 1,0 ${n(-2 * r)},0z`;
const vector = (list, size, dp) => {
  // Neighbouring dots of one colour share a path; the order of colours keeps the layering.
  const paths = [];
  for (const d of list) {
    if (paths.at(-1)?.colour !== d[3]) paths.push({ colour: d[3], data: '' });
    paths.at(-1).data += circle(d);
  }
  return `<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="${dp}dp"
    android:height="${dp}dp"
    android:viewportWidth="${size}"
    android:viewportHeight="${size}">
${paths.map((p) => `    <path android:fillColor="${p.colour}" android:pathData="${p.data}" />`).join('\n')}
</vector>
`;
};

// Sleeping or not follows core's Sleepy lists, plus the categories Android would report for these.
const sleepy = read(look + '../core/src/main/java/app/nightsky/core/Sleepy.kt');
const set = (name) => {
  const body = sleepy.match(new RegExp(`val ${name} = setOf\\(([\\s\\S]*?)\\)`));
  if (!body) throw new Error('Sleepy.' + name + ' not found');
  return new Set([...body[1].matchAll(/"([^"]+)"/g)].map((m) => m[1]));
};
const known = set('known'), messaging = set('messaging');
const dataLines = (file) => read(file).split('\n').map((l) => l.trim()).filter((l) => l && !l.startsWith('#'));
const readComponents = (file) => dataLines(file).map((l) => {
  const [pkg, cls] = l.split('/');
  return { pkg, cls: cls.startsWith('.') ? pkg + cls : cls };
});

const esc = (s) => s.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/"/g, '&quot;');
const xml = (body) => `<?xml version="1.0" encoding="utf-8"?>\n<resources>\n${body}\n</resources>\n`;

// Writes one pack under root. Drawables already in "have" are left out: the build merges both folders.
const writePack = (root, components, sleeping, have) => {
  const isAsleep = (pkg) => !messaging.has(pkg) && (known.has(pkg) || sleeping.has(pkg));
  const out = root + 'res/drawable/';
  mkdirSync(out, { recursive: true });
  mkdirSync(root + 'res/xml', { recursive: true });
  mkdirSync(root + 'assets', { recursive: true });
  // In the public pack every character is listed; letters only when a component needs one.
  const names = [...new Set([...Object.keys(art).filter((k) => k !== 'disc'), ...components.map((c) => nameFor(c.pkg))])];
  const drawables = [];
  for (const name of names) for (const asleep of [false, true]) {
    const id = 'ic_' + name + (asleep ? '_sleep' : '');
    drawables.push(id);
    if (!have.has(id)) writeFileSync(out + id + '.xml', vector(dots(name, asleep), 58, 192));
  }
  const appfilter = xml(components.map(({ pkg, cls }) =>
    `    <item component="ComponentInfo{${esc(pkg + '/' + cls)}}" drawable="ic_${nameFor(pkg)}${isAsleep(pkg) ? '_sleep' : ''}" />`).join('\n'));
  writeFileSync(root + 'res/xml/appfilter.xml', appfilter);
  writeFileSync(root + 'assets/appfilter.xml', appfilter);
  writeFileSync(root + 'res/xml/drawable.xml', xml(drawables.map((d) => `    <item drawable="${d}" />`).join('\n')));
  console.log(`${root.slice(look.length)}: ${names.length} characters, ${drawables.length} icons, ${components.length} components`);
  return drawables;
};

const out = main + 'res/drawable/';
mkdirSync(out, { recursive: true });
for (const f of readdirSync(out)) if (/^(ic_|look_preview_art_)/.test(f)) rmSync(out + f);
const components = readComponents(look + 'tools/components.txt');
const sleeping = dataLines(look + 'tools/sleeping.txt');
const published = new Set(writePack(main, components, new Set(sleeping), new Set()));

if (hasLocal) {
  rmSync(local + 'res', { recursive: true, force: true });
  rmSync(local + 'assets', { recursive: true, force: true });
  writePack(local, [...components, ...readComponents(local + 'components.txt')],
    new Set([...sleeping, ...dataLines(local + 'sleeping.txt')]), published);
  writeFileSync(local + 'assets/icons_local.txt', read(local + 'icons.txt'));
}

// Still pictures for the widget picker, on a 160 square.
const W = '#ffffff', OFF = '#666666', RED = '#ff3b30';
const preview = {};
preview.count = [];
for (let y = 0; y < 7; y++) for (let x = 0; x < 5; x++) {
  const on = glyphs['3'][y * 5 + x] === '1';
  preview.count.push([60 + x * 10, 30 + y * 10, on ? 4.3 : 1.2, on ? W : OFF]);
}
preview.week = [];
[3, 5, 2, 6, 4, 7, 3].forEach((v, i) => {
  for (let j = 0; j < 7; j++) preview.week.push([16 * (2 + i), 16 * (8 - j), j < v ? 5.8 : 1.8, j < v ? (i === 6 ? RED : W) : '#777777']);
});
const stars = [0.12, 0.42, 0.2, 0.28, 0.34, 0.2, 0.5, 0.22, 0.64, 0.32, 0.74, 0.45, 0.84, 0.34, 0.9, 0.2, 0.82, 0.55, 0.62, 0.64, 0.4, 0.64, 0.22, 0.56];
preview.sky = Array.from({ length: 12 }, (_, i) =>
  [160 * ((stars[2 * i] - 0.5) * 0.9 + 0.5), 160 * (stars[2 * i + 1] * 0.9 + 0.1), i < 7 ? 4 : 2, i === 3 ? RED : i < 7 ? W : OFF]);
preview.breathe = [];
for (let y = 0; y < 17; y++) for (let x = 0; x < 17; x++) {
  const d = Math.hypot(x - 8, y - 8);
  if (d < 7.6) preview.breathe.push([(x + 0.5) * 160 / 17, (y + 0.5) * 160 / 17, d < 4.5 ? 3.6 : 1.1, d < 4.5 ? W : OFF]);
}
preview.drawer = ['settings', 'files', 'calculator', 'clock'].flatMap((name, i) => {
  const s = (160 * 0.38) / 58, ox = 14.4 + (i % 2) * 70.4, oy = 14.4 + Math.floor(i / 2) * 70.4;
  return dots(name, false).map(([x, y, r, c], k) => [ox + x * s, oy + y * s, r * s, k === 0 ? '#2a2a2a' : c]);
});
for (const [k, list] of Object.entries(preview)) writeFileSync(out + 'look_preview_art_' + k + '.xml', vector(list, 160, 160));


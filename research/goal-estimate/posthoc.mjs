// AFTER THE FACT. Written once Control 3 had failed, to tell a bug from a real result.
// Nothing here may decide anything. Run: node posthoc.mjs <folder with the .xpt files>
import { loadCycle } from './load.mjs';

const folder = process.argv[2];
const F = loadCycle(folder, 'F').people, G = loadCycle(folder, 'G').people;

function rng(seed) {
  let a = seed >>> 0;
  return () => {
    a = (a + 0x6d2b79f5) >>> 0;
    let t = a;
    t = Math.imul(t ^ (t >>> 15), t | 1);
    t ^= t + Math.imul(t ^ (t >>> 7), t | 61);
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}
// A separate, simpler implementation: one slope, gradient of the likelihood by Newton steps.
function fit(list, x, y, w) {
  let a = 0, b = 0;
  for (let it = 0; it < 50; it++) {
    let g0 = 0, g1 = 0, h00 = 0, h01 = 0, h11 = 0;
    for (let i = 0; i < list.length; i++) {
      const p = 1 / (1 + Math.exp(-(a + b * x[i])));
      const r = w[i] * (y[i] - p), v = w[i] * p * (1 - p);
      g0 += r; g1 += r * x[i]; h00 += v; h01 += v * x[i]; h11 += v * x[i] * x[i];
    }
    const det = h00 * h11 - h01 * h01;
    a += (h11 * g0 - h01 * g1) / det; b += (h00 * g1 - h01 * g0) / det;
  }
  return [a, b];
}
const loss = (a, b, x, y, w) => {
  let s = 0, t = 0;
  for (let i = 0; i < x.length; i++) {
    const p = 1 / (1 + Math.exp(-(a + b * x[i])));
    s -= w[i] * Math.log(y[i] ? p : 1 - p); t += w[i];
  }
  return s / t;
};
function bootstrap(list) {
  const strata = new Map();
  list.forEach((p, i) => {
    const s = strata.get(p.stratum) ?? strata.set(p.stratum, new Map()).get(p.stratum);
    (s.get(p.psu) ?? s.set(p.psu, []).get(p.psu)).push(i);
  });
  const d = [...strata.values()].map((s) => [...s.values()]);
  return { d, single: d.filter((s) => s.length < 2).length, psus: d.reduce((n, s) => n + s.length, 0) };
}
const draw = (b, list, random) => {
  const w = new Float64Array(list.length);
  for (const psus of b.d) {
    const n = psus.length;
    if (n === 1) { for (const i of psus[0]) w[i] = list[i].w; continue; }
    for (let k = 0; k < n - 1; k++) for (const i of psus[Math.floor(random() * n)]) w[i] += list[i].w * n / (n - 1);
  }
  return w;
};
function gain(a, b, xOf, yOf, B = 600) {
  const xa = a.map(xOf), xb = b.map(xOf), ya = a.map(yOf), yb = b.map(yOf);
  const value = (wa, wb) => {
    const [i, s] = fit(a, xa, ya, wa);
    let p = 0, t = 0;
    for (let k = 0; k < ya.length; k++) { p += wa[k] * ya[k]; t += wa[k]; }
    const logit = Math.log(p / t / (1 - p / t));
    return { gain: loss(logit, 0, xb, yb, wb) - loss(i, s, xb, yb, wb), slope: s };
  };
  const point = value(a.map((p) => p.w), b.map((p) => p.w));
  const random = rng(7), da = bootstrap(a), db = bootstrap(b), draws = [];
  for (let r = 0; r < B; r++) draws.push(value(draw(da, a, random), draw(db, b, random)).gain);
  draws.sort((x, y) => x - y);
  const at = (q) => (draws[Math.floor(q * (B - 1))] * 1000).toFixed(2);
  return `gain x1000 ${(point.gain * 1000).toFixed(2)} [${at(0.025)}, ${at(0.975)}], slope ${point.slope.toFixed(2)}`;
}
const logDrinks = (p) => Math.log(p.drinks + 100);
const above = (p) => (p.osm > 500 ? 1 : 0);

for (const [n, l] of [['2009-10', F], ['2011-12', G]]) {
  const b = bootstrap(l);
  console.log(n, 'strata', b.d.length, 'clusters', b.psus, 'strata with one cluster', b.single);
}
console.log('\n1. Control 3 again, second implementation:', gain(F, G, logDrinks, above));
console.log('2. Cycles swapped:                        ', gain(G, F, logDrinks, above));
const men = (p) => p.male, women = (p) => !p.male;
console.log('3. Men only:                              ', gain(F.filter(men), G.filter(men), logDrinks, above));
console.log('   Women only:                            ', gain(F.filter(women), G.filter(women), logDrinks, above));
const random = rng(99);
const fake = (slope) => (p) => (random() < 1 / (1 + Math.exp(-(0.65 + slope * (logDrinks(p) - 7.6)))) ? 1 : 0);
console.log('4. Invented outcome, true slope -0.70:    ', gain(F, G, logDrinks, fake(-0.7)));
console.log('   Invented outcome, true slope 0:        ', gain(F, G, logDrinks, fake(0)));

const wm = (l, f, k = () => true) => { let s = 0, t = 0; for (const p of l) if (k(p)) { s += p.w * f(p); t += p.w; } return s / t; };
console.log('\nConfounding, both cycles: share above 500 and mean drinks');
for (const [n, k] of [['men', men], ['women', women], ['18-39', (p) => p.age < 40], ['40-60', (p) => p.age >= 40 && p.age <= 60], ['over 60', (p) => p.age > 60], ['under 65 kg', (p) => p.weight < 65], ['65-95 kg', (p) => p.weight >= 65 && p.weight < 95], ['95 kg and over', (p) => p.weight >= 95]]) {
  const all = [...F, ...G];
  console.log(`  ${n.padEnd(15)} ${(100 * wm(all, above, k)).toFixed(1)}%  ${Math.round(wm(all, (p) => p.drinks, k))} mL`);
}
const to50 = (x) => Math.round(x / 50) * 50;
const hse = (p) => to50(p.weight * (p.age <= 60 ? 35 : 30));
const older = (p) => p.age > 60;
console.log('\nOver 60s whose HSE goal is below EFSA\'s amount:', (100 * wm(G, (p) => (hse(p) < (p.male ? 2000 : 1600) ? 1 : 0), older)).toFixed(1) + '%');
console.log('Mean height used for Current - height: men', wm(F, (p) => p.height, men).toFixed(1), 'women', wm(F, (p) => p.height, women).toFixed(1));

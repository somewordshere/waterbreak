// Applies PASS-MARK.md. Run: node analyse.mjs <folder with the .xpt files> [resamples]
import { loadCycle, outcomeCounts } from './load.mjs';

const folder = process.argv[2];
const B = Number(process.argv[3] ?? 2000);
const expected = { F: [8179, 412], G: [7395, 426] };

const cycles = {};
for (const letter of ['F', 'G']) {
  cycles[letter] = loadCycle(folder, letter);
  const { valid, missing } = outcomeCounts(cycles[letter]);
  if (valid !== expected[letter][0] || missing !== expected[letter][1]) {
    throw new Error(`Control 1 failed for ${letter}: ${valid}/${missing}`);
  }
}
const train = cycles.F.people;
const test = cycles.G.people;
console.log(`Control 1 passed. Fit on ${train.length} adults, test on ${test.length}.`);

// ---------- candidates ----------
const mean = (list, value, keep = () => true) => {
  let s = 0, w = 0;
  for (const p of list) if (keep(p)) { s += p.w * value(p); w += p.w; }
  return s / w;
};
const means = {
  age: mean(train, (p) => p.age),
  height: { m: mean(train, (p) => p.height, (p) => p.male), f: mean(train, (p) => p.height, (p) => !p.male) },
  weight: { m: mean(train, (p) => p.weight, (p) => p.male), f: mean(train, (p) => p.weight, (p) => !p.male) }
};
const to50 = (x) => Math.round(x / 50) * 50;
const formula = (sexTerm, minimum, age, height, weight) =>
  to50(Math.max((10 * weight + 6.25 * height - 5 * age + sexTerm) * 1.6 * 0.8, minimum));
const sexTerm = (p) => (p.male ? 5 : -161);
const minimum = (p) => (p.male ? 2000 : 1600);
const candidates = {
  'Flat-1': { inputs: 0, goal: () => 1800 },
  'Flat-sex': { inputs: 1, goal: minimum },
  HSE: { inputs: 2, goal: (p) => to50(p.weight * (p.age <= 60 ? 35 : 30)) },
  Current: { inputs: 4, goal: (p) => formula(sexTerm(p), minimum(p), p.age, p.height, p.weight) },
  'Current - height': {
    inputs: 3,
    goal: (p) => formula(sexTerm(p), minimum(p), p.age, p.male ? means.height.m : means.height.f, p.weight)
  },
  'Current - weight': {
    inputs: 3,
    goal: (p) => formula(sexTerm(p), minimum(p), p.age, p.height, p.male ? means.weight.m : means.weight.f)
  },
  'Current - birth year': {
    inputs: 3,
    goal: (p) => formula(sexTerm(p), minimum(p), means.age, p.height, p.weight)
  },
  'Current - sex': { inputs: 3, goal: (p) => formula((5 - 161) / 2, 1800, p.age, p.height, p.weight) }
};

// ---------- models ----------
function solve(A, b) {
  const n = b.length;
  const M = A.map((row, i) => [...row, b[i]]);
  for (let i = 0; i < n; i++) {
    let pivot = i;
    for (let r = i + 1; r < n; r++) if (Math.abs(M[r][i]) > Math.abs(M[pivot][i])) pivot = r;
    [M[i], M[pivot]] = [M[pivot], M[i]];
    for (let r = 0; r < n; r++) {
      if (r === i) continue;
      const f = M[r][i] / M[i][i];
      for (let c = i; c <= n; c++) M[r][c] -= f * M[i][c];
    }
  }
  return M.map((row, i) => row[n] / row[i]);
}
function logistic(X, y, w, k) {
  const n = y.length;
  const beta = new Float64Array(k);
  for (let iteration = 0; iteration < 25; iteration++) {
    const g = new Float64Array(k);
    const H = Array.from({ length: k }, () => new Float64Array(k));
    for (let i = 0; i < n; i++) {
      if (w[i] === 0) continue;
      let eta = 0;
      for (let j = 0; j < k; j++) eta += beta[j] * X[i * k + j];
      const p = 1 / (1 + Math.exp(-eta));
      const r = w[i] * (y[i] - p);
      const v = w[i] * p * (1 - p);
      for (let j = 0; j < k; j++) {
        g[j] += r * X[i * k + j];
        for (let l = 0; l <= j; l++) H[j][l] += v * X[i * k + j] * X[i * k + l];
      }
    }
    for (let j = 0; j < k; j++) for (let l = j + 1; l < k; l++) H[j][l] = H[l][j];
    const step = solve(H.map((row) => [...row]), [...g]);
    let biggest = 0;
    for (let j = 0; j < k; j++) { beta[j] += step[j]; biggest = Math.max(biggest, Math.abs(step[j])); }
    if (biggest < 1e-8) break;
  }
  return beta;
}
function logLoss(beta, X, y, w, k) {
  let loss = 0, total = 0;
  for (let i = 0; i < y.length; i++) {
    if (w[i] === 0) continue;
    let eta = 0;
    for (let j = 0; j < k; j++) eta += beta[j] * X[i * k + j];
    // log(1 + e^eta) - y * eta, kept stable.
    loss += w[i] * ((eta > 0 ? eta + Math.log1p(Math.exp(-eta)) : Math.log1p(Math.exp(eta))) - y[i] * eta);
    total += w[i];
  }
  return loss / total;
}
function auc(score, y, w) {
  const order = [...score.keys()].sort((a, b) => score[a] - score[b]);
  let below = 0, pairs = 0, pos = 0;
  for (let i = 0; i < order.length;) {
    let j = i, tiePos = 0, tieNeg = 0;
    while (j < order.length && score[order[j]] === score[order[i]]) {
      if (y[order[j]]) tiePos += w[order[j]]; else tieNeg += w[order[j]];
      j++;
    }
    pairs += tiePos * (below + tieNeg / 2);
    below += tieNeg; pos += tiePos;
    i = j;
  }
  return pairs / (pos * below);
}
const matrix = (list, features) => {
  const k = features.length;
  const X = new Float64Array(list.length * k);
  list.forEach((p, i) => features.forEach((f, j) => { X[i * k + j] = f(p); }));
  return X;
};
const outcome = (list, limit = 500) => Uint8Array.from(list, (p) => (p.osm > limit ? 1 : 0));
const weights = (list) => Float64Array.from(list, (p) => p.w);

// ---------- cluster resampling ----------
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
function design(list) {
  const strata = new Map();
  list.forEach((p, i) => {
    if (!strata.has(p.stratum)) strata.set(p.stratum, new Map());
    const s = strata.get(p.stratum);
    if (!s.has(p.psu)) s.set(p.psu, []);
    s.get(p.psu).push(i);
  });
  return [...strata.values()].map((s) => [...s.values()]);
}
function resample(d, base, random) {
  const w = new Float64Array(base.length);
  for (const psus of d) {
    const n = psus.length;
    if (n === 1) { for (const i of psus[0]) w[i] = base[i]; continue; }
    for (let draw = 0; draw < n - 1; draw++) {
      for (const i of psus[Math.floor(random() * n)]) w[i] += base[i] * (n / (n - 1));
    }
  }
  return w;
}
const interval = (values) => {
  const s = [...values].sort((a, b) => a - b);
  return [s[Math.floor(0.025 * s.length)], s[Math.ceil(0.975 * s.length) - 1]];
};
const show = ([a, b]) => `[${(a * 1000).toFixed(2)}, ${(b * 1000).toFixed(2)}]`;

/** Test log loss for each named feature set: point value and resampled values. */
function score(models, limit = 500) {
  const yTrain = outcome(train, limit), yTest = outcome(test, limit);
  const wTrain = weights(train), wTest = weights(test);
  const built = Object.entries(models).map(([name, features]) => ({
    name, k: features.length, a: matrix(train, features), b: matrix(test, features)
  }));
  const result = {};
  for (const m of built) {
    const beta = logistic(m.a, yTrain, wTrain, m.k);
    const scores = Float64Array.from(yTest, (_, i) => {
      let eta = 0;
      for (let j = 0; j < m.k; j++) eta += beta[j] * m.b[i * m.k + j];
      return eta;
    });
    result[m.name] = {
      beta: [...beta], loss: logLoss(beta, m.b, yTest, wTest, m.k),
      auc: auc(scores, yTest, wTest), draws: new Float64Array(B)
    };
  }
  const random = rng(20261130);
  const dTrain = design(train), dTest = design(test);
  for (let r = 0; r < B; r++) {
    const wa = resample(dTrain, wTrain, random), wb = resample(dTest, wTest, random);
    for (const m of built) {
      const beta = logistic(m.a, yTrain, wa, m.k);
      result[m.name].draws[r] = logLoss(beta, m.b, yTest, wb, m.k);
    }
  }
  result.difference = (worse, better) => ({
    point: result[worse].loss - result[better].loss,
    ci: interval(result[worse].draws.map((v, i) => v - result[better].draws[i]))
  });
  return result;
}
const one = () => 1;
const ratio = (goal, drinks = (p) => p.drinks) => [one, (p) => Math.log((drinks(p) + 100) / goal(p))];
const shareOf = (list, keep, within = () => true) => {
  let a = 0, b = 0;
  for (const p of list) if (within(p)) { b += p.w; if (keep(p)) a += p.w; }
  return a / b;
};

// ---------- primary ----------
const primaryModels = {
  'no predictor': [one],
  'drinks only': [one, (p) => Math.log(p.drinks + 100)]
};
for (const [name, c] of Object.entries(candidates)) primaryModels[name] = ratio(c.goal);
const primary = score(primaryModels);

console.log(`\nShare above 500: fit ${shareOf(train, (p) => p.osm > 500).toFixed(3)}, test ${shareOf(test, (p) => p.osm > 500).toFixed(3)}`);
console.log(`Mean drinks, test: men ${Math.round(mean(test, (p) => p.drinks, (p) => p.male))} mL, women ${Math.round(mean(test, (p) => p.drinks, (p) => !p.male))} mL`);

const control = primary.difference('no predictor', 'drinks only');
console.log(`\nControl 3, drinks against no predictor (x1000, positive = drinks help): ${(control.point * 1000).toFixed(2)} ${show(control.ci)}`);
const controlPassed = control.ci[0] > 0;
console.log(controlPassed ? 'Control 3 passed.' : 'Control 3 FAILED: cannot tell. Change nothing.');

console.log('\nCandidate                test log loss   AUC     b      against Flat-sex x1000 (negative = better)');
for (const name of Object.keys(primaryModels)) {
  const m = primary[name];
  const d = primary.difference(name, 'Flat-sex');
  console.log(`${name.padEnd(24)} ${m.loss.toFixed(5)}        ${m.auc.toFixed(4)}  ${(m.beta[1] ?? 0).toFixed(2).padStart(5)}  ${(d.point * 1000).toFixed(2).padStart(7)} ${show(d.ci)}`);
}

console.log('\nRule 1. Input in the current formula: loss when removed x1000 (positive = removing hurts), and share of adults moved 100 mL or more');
const verdict = {};
for (const input of ['height', 'weight', 'birth year', 'sex']) {
  const without = `Current - ${input}`;
  const d = primary.difference(without, 'Current');
  const moved = shareOf(test, (p) => Math.abs(candidates[without].goal(p) - candidates.Current.goal(p)) >= 100);
  verdict[input] = { predicts: d.ci[0] > 0, moves: moved >= 0.25 };
  const stays = verdict[input].predicts && verdict[input].moves;
  console.log(`  ${input.padEnd(11)} ${(d.point * 1000).toFixed(2).padStart(6)} ${show(d.ci)}  predicts: ${verdict[input].predicts ? 'yes' : 'no '}  moved: ${(moved * 100).toFixed(1)}%  ${verdict[input].moves ? 'yes' : 'no '}  => ${stays ? 'STAYS' : 'GOES'}`);
}
{
  const d = primary.difference('Flat-1', 'Flat-sex');
  const moved = shareOf(test, (p) => Math.abs(candidates['Flat-sex'].goal(p) - 1800) >= 100);
  console.log(`Rule 2. Sex in a flat goal: ${(d.point * 1000).toFixed(2)} ${show(d.ci)}, moved ${(moved * 100).toFixed(1)}% => ${d.ci[0] > 0 && moved >= 0.25 ? 'STAYS' : 'GOES'}`);
}
const beats = Object.keys(candidates).filter((n) => n !== 'Flat-sex' && primary.difference(n, 'Flat-sex').ci[1] < 0);
console.log(`Rule 3. Beats Flat-sex: ${beats.join(', ') || 'none'}`);
if (beats.length) {
  const best = beats.reduce((a, b) => (primary[a].loss <= primary[b].loss ? a : b));
  const close = beats.filter((n) => n === best || primary.difference(n, best).ci[0] <= 0);
  close.sort((a, b) => candidates[a].inputs - candidates[b].inputs || primary[a].loss - primary[b].loss);
  console.log(`Rule 4. Best ${best}; not worse than it: ${close.join(', ')} => ship ${close[0]}`);
}

// ---------- reported, not decisive ----------
console.log('\nFree model (log drinks, sex, age, height, weight): loss when one is dropped x1000');
const free = {
  drinks: (p) => Math.log(p.drinks + 100), sex: (p) => (p.male ? 1 : 0),
  'birth year': (p) => (p.age - 45) / 15, height: (p) => (p.height - 168) / 10, weight: (p) => (p.weight - 80) / 20
};
const freeModels = { all: [one, ...Object.values(free)] };
for (const name of Object.keys(free)) {
  freeModels[`without ${name}`] = [one, ...Object.entries(free).filter(([n]) => n !== name).map(([, f]) => f)];
}
const freeScore = score(freeModels);
console.log(`  coefficients: ${['intercept', ...Object.keys(free)].map((n, i) => `${n} ${freeScore.all.beta[i].toFixed(3)}`).join(', ')}`);
for (const name of Object.keys(free)) {
  const d = freeScore.difference(`without ${name}`, 'all');
  console.log(`  ${name.padEnd(11)} ${(d.point * 1000).toFixed(2).padStart(7)} ${show(d.ci)}`);
}

console.log('\nShare above 500, test cycle: met goal / missed goal, and share of adults who meet it');
for (const [name, c] of Object.entries(candidates)) {
  const met = (p) => p.drinks >= c.goal(p);
  console.log(`  ${name.padEnd(22)} met ${(100 * shareOf(test, (p) => p.osm > 500, met)).toFixed(1)}%  missed ${(100 * shareOf(test, (p) => p.osm > 500, (p) => !met(p))).toFixed(1)}%  meets ${(100 * shareOf(test, met)).toFixed(1)}%`);
}

const yamada = (p) => 1076 * 1.6 + 14.34 * p.weight + 374.9 * (p.male ? 1 : 0) + 5.823 * 50 -
  0.3529 * p.age ** 2 + 24.78 * p.age + 1.865 * 400 - 19.66 * 20 - 713.1;
function rankCorrelation(list, f, g) {
  const ranks = (h) => {
    const v = list.map(h);
    const order = [...v.keys()].sort((a, b) => v[a] - v[b]);
    const r = new Float64Array(list.length);
    let seen = 0;
    for (let i = 0; i < order.length;) {
      let j = i, tie = 0;
      while (j < order.length && v[order[j]] === v[order[i]]) tie += list[order[j++]].w;
      for (let k = i; k < j; k++) r[order[k]] = seen + tie / 2;
      seen += tie; i = j;
    }
    return r;
  };
  const a = ranks(f), b = ranks(g);
  let w = 0, ma = 0, mb = 0;
  list.forEach((p, i) => { w += p.w; ma += p.w * a[i]; mb += p.w * b[i]; });
  ma /= w; mb /= w;
  let ab = 0, aa = 0, bb = 0;
  list.forEach((p, i) => { ab += p.w * (a[i] - ma) * (b[i] - mb); aa += p.w * (a[i] - ma) ** 2; bb += p.w * (b[i] - mb) ** 2; });
  return aa === 0 || bb === 0 ? NaN : ab / Math.sqrt(aa * bb);
}
console.log('\nRank correlation with Yamada equation 1: all / men / women');
for (const [name, c] of Object.entries(candidates)) {
  const r = [test, test.filter((p) => p.male), test.filter((p) => !p.male)].map((l) => rankCorrelation(l, c.goal, yamada));
  console.log(`  ${name.padEnd(22)} ${r.map((x) => (Number.isNaN(x) ? ' n/a' : x.toFixed(2))).join(' / ')}`);
}

console.log('\nSensitivity: loss against Flat-sex x1000 (negative = better), and effect of removing each input from Current (positive = removing hurts)');
const variants = {
  'threshold 400': [400, (c) => ratio(c.goal)],
  'threshold 600': [600, (c) => ratio(c.goal)],
  'drinks by grams': [500, (c) => ratio(c.goal, (p) => p.drinkGrams)],
  'additive shortfall': [500, (c) => [one, (p) => (p.drinks - c.goal(p)) / 1000]]
};
for (const [label, [limit, build]] of Object.entries(variants)) {
  const s = score(Object.fromEntries(Object.entries(candidates).map(([n, c]) => [n, build(c)])), limit);
  const line = (n, ref) => { const d = s.difference(n, ref); return `${(d.point * 1000).toFixed(2)} ${show(d.ci)}`; };
  console.log(`  ${label}`);
  console.log(`    vs Flat-sex: Flat-1 ${line('Flat-1', 'Flat-sex')}; HSE ${line('HSE', 'Flat-sex')}; Current ${line('Current', 'Flat-sex')}`);
  console.log(`    removing: ${['height', 'weight', 'birth year', 'sex'].map((i) => `${i} ${line(`Current - ${i}`, 'Current')}`).join('; ')}`);
}

// How often does the shipped formula say anything other than its minimum?
console.log(`\nAdults whose current goal is just the EFSA minimum: ${(100 * shareOf(test, (p) => candidates.Current.goal(p) === minimum(p))).toFixed(1)}%`);
console.log(`Outside the app's 1-3.5 L display limits: HSE ${(100 * shareOf(test, (p) => { const g = p.weight * (p.age <= 60 ? 35 : 30); return g < 1000 || g > 3500; })).toFixed(1)}%`);

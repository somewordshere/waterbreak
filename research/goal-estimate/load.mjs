// Reads NHANES SAS transport (XPORT v5) files and builds the study sample.
// Run: node load.mjs <folder with the .xpt files>   (prints the data controls)
import fs from 'node:fs';
import path from 'node:path';
import { pathToFileURL } from 'node:url';

function ibmToNumber(buf, offset, length) {
  const b = Buffer.alloc(8);
  buf.copy(b, 0, offset, offset + length);
  // Missing values are '.', '_' or 'A'-'Z' followed by zeros.
  if (b.readUInt32BE(4) === 0 && (b.readUInt32BE(0) & 0xffffff) === 0) {
    const c = b[0];
    if (c === 0x2e || c === 0x5f || (c >= 0x41 && c <= 0x5a)) return null;
    if (c === 0) return 0;
  }
  const sign = b[0] & 0x80 ? -1 : 1;
  const exponent = (b[0] & 0x7f) - 64;
  const mantissa =
    (b.readUInt32BE(0) & 0xffffff) * 2 ** -24 + b.readUInt32BE(4) * 2 ** -56;
  return sign * mantissa * 16 ** exponent;
}

export function readXpt(file, wanted) {
  const buf = fs.readFileSync(file);
  const at = buf.indexOf('HEADER RECORD*******NAMESTR HEADER RECORD');
  const count = Number(buf.toString('latin1', at + 54, at + 58));
  const member = buf.indexOf('HEADER RECORD*******MEMBER  HEADER RECORD');
  const size = Number(buf.toString('latin1', member + 74, member + 78));
  const start = at + 80;
  const variables = [];
  for (let i = 0; i < count; i++) {
    const o = start + i * size;
    variables.push({
      numeric: buf.readUInt16BE(o) === 1,
      length: buf.readUInt16BE(o + 4),
      name: buf.toString('latin1', o + 8, o + 16).trim(),
      position: buf.readUInt32BE(o + 84)
    });
  }
  const rowLength = variables.reduce((sum, v) => sum + v.length, 0);
  const header = buf.indexOf('HEADER RECORD*******OBS     HEADER RECORD', start);
  const first = header + 80;
  const picked = wanted.map((name) => {
    const v = variables.find((x) => x.name === name);
    if (!v) throw new Error(`${path.basename(file)} has no ${name}`);
    return v;
  });
  const rows = [];
  for (let o = first; o + rowLength <= buf.length; o += rowLength) {
    if (buf[o] === 0x20 && buf.subarray(o, o + rowLength).every((x) => x === 0x20)) break;
    const row = {};
    for (const v of picked) {
      row[v.name] = v.numeric
        ? ibmToNumber(buf, o + v.position, v.length)
        : buf.toString('latin1', o + v.position, o + v.position + v.length).trim();
    }
    rows.push(row);
  }
  return rows;
}

const beveragePrefixes = ['111', '113', '115', '116', '612', '641', '642', '743', '92', '93', '94', '95'];
export const isBeverage = (code) => beveragePrefixes.some((p) => String(code).startsWith(p));
const isPlainWater = (code) => String(code).startsWith('94');

export function loadCycle(folder, letter) {
  const read = (name, wanted) => readXpt(path.join(folder, `${name}_${letter}.xpt`), wanted);
  const bySeqn = (rows) => new Map(rows.map((r) => [r.SEQN, r]));
  const demo = read('DEMO', ['SEQN', 'RIAGENDR', 'RIDAGEYR', 'RIDEXPRG', 'SDMVPSU', 'SDMVSTRA']);
  const bmx = bySeqn(read('BMX', ['SEQN', 'BMXWT', 'BMXHT']));
  const tot = bySeqn(read('DR1TOT', ['SEQN', 'WTDRD1', 'DR1DRSTZ', 'DR1_320Z', 'DR1TMOIS']));
  const osmoRows = read('UCOSMO', ['SEQN', 'URXOAV']);
  const osmo = bySeqn(osmoRows);
  const kidney = bySeqn(read('KIQ_U', ['SEQN', 'KIQ022', 'KIQ025']));
  const repro = bySeqn(read('RHQ', ['SEQN', 'RHQ200']));
  const foods = read('DR1IFF', ['SEQN', 'DR1IFDCD', 'DR1IGRMS', 'DR1IMOIS']);
  const descriptions = new Map(
    read('DRXFCD', ['DRXFDCD', 'DRXFCSD']).map((r) => [r.DRXFDCD, r.DRXFCSD])
  );

  const drinks = new Map();
  const beverageCodes = new Map();
  let allMoisture = 0;
  let beverageMoisture = 0;
  for (const f of foods) {
    const d = drinks.get(f.SEQN) ?? { moisture: 0, grams: 0, water: 0 };
    const moisture = f.DR1IMOIS ?? 0;
    allMoisture += moisture;
    if (isBeverage(f.DR1IFDCD)) {
      d.moisture += moisture;
      d.grams += f.DR1IGRMS ?? 0;
      beverageMoisture += moisture;
      beverageCodes.set(f.DR1IFDCD, (beverageCodes.get(f.DR1IFDCD) ?? 0) + 1);
    }
    if (isPlainWater(f.DR1IFDCD)) d.water += f.DR1IGRMS ?? 0;
    drinks.set(f.SEQN, d);
  }

  const drop = { under18: 0, recall: 0, body: 0, outcome: 0, pregnant: 0, feeding: 0, kidney: 0 };
  const people = [];
  const waterCheck = [];
  for (const p of demo) {
    const t = tot.get(p.SEQN);
    const d = drinks.get(p.SEQN);
    if (t?.DR1DRSTZ === 1 && t.DR1_320Z != null && d) waterCheck.push([d.water, t.DR1_320Z]);
    if (p.RIDAGEYR < 18) { drop.under18++; continue; }
    if (!(t?.DR1DRSTZ === 1 && t.WTDRD1 > 0 && d)) { drop.recall++; continue; }
    const b = bmx.get(p.SEQN);
    if (!(b?.BMXWT > 0 && b?.BMXHT > 0)) { drop.body++; continue; }
    const o = osmo.get(p.SEQN)?.URXOAV;
    if (o == null) { drop.outcome++; continue; }
    if (p.RIDEXPRG === 1) { drop.pregnant++; continue; }
    if (repro.get(p.SEQN)?.RHQ200 === 1) { drop.feeding++; continue; }
    const k = kidney.get(p.SEQN);
    if (k?.KIQ022 === 1 || k?.KIQ025 === 1) { drop.kidney++; continue; }
    people.push({
      male: p.RIAGENDR === 1, age: p.RIDAGEYR, weight: b.BMXWT, height: b.BMXHT, osm: o,
      drinks: d.moisture, drinkGrams: d.grams, totalMoisture: t.DR1TMOIS,
      w: t.WTDRD1, stratum: p.SDMVSTRA, psu: p.SDMVPSU
    });
  }
  return {
    people, drop, osmoRows, waterCheck, beverageCodes, descriptions,
    beverageShare: beverageMoisture / allMoisture
  };
}

export function outcomeCounts(cycle) {
  const valid = cycle.osmoRows.filter((r) => r.URXOAV != null);
  return {
    valid: valid.length,
    missing: cycle.osmoRows.length - valid.length,
    min: Math.min(...valid.map((r) => r.URXOAV)),
    max: Math.max(...valid.map((r) => r.URXOAV))
  };
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  for (const letter of ['F', 'G']) {
    const c = loadCycle(process.argv[2], letter);
    console.log(letter, 'URXOAV', outcomeCounts(c));
    const diffs = c.waterCheck.map(([a, b]) => Math.abs(a - b));
    console.log(letter, 'plain water: n', diffs.length,
      'within 1 g', (diffs.filter((x) => x <= 1).length / diffs.length).toFixed(4),
      'within 30 g', (diffs.filter((x) => x <= 30).length / diffs.length).toFixed(4));
    console.log(letter, 'kept', c.people.length, 'dropped', JSON.stringify(c.drop),
      'beverage share of all moisture', c.beverageShare.toFixed(3));
  }
}

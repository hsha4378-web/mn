/* assemble people/families from page analyses */
(function () {
  const E = window.CardEngine;
  const A = {};
  const hamming = (a, b) => { let d = 0; for (let i = 0; i < Math.max(a.length, b.length); i++) if (a[i] !== b[i]) d++; return d; };
  const clean = s => (s || '').replace(/[\u200e\u200f\u202a-\u202e]/g, '').replace(/[|:\/\\\[\]{}()<>«»"'“”_*.,;!?،؛0-9٠-٩]/g, ' ').replace(/\s+/g, ' ').trim();
  const LABELS = /(الاسم|الأسم|ناو|الأب|الاب|باوك|باوک|بابير|بابیر|الجد|اللقب|نازناو|تازناو|الأم|الام|دايك|دابك|دایک)/g;
  function nm(t) { return clean((t || '').replace(LABELS, ' ')); }
  const famFix = s => s ? s.replace(/O/g, '0') : s;
  const famOK = s => /^\d{4}[A-Z][0-9A-Z]{13}$/.test(s || '');

  function issueFor(b) { // b: back record -> {issue, flag}
    const m = b.mrz || {}; const exp = m.expiry, birth = m.birth;
    const ocr = (b.dates || []).filter(d => d !== exp && d !== birth);
    if (!exp) return { issue: ocr[0] || '', flag: ocr[0] ? 'ok' : 'نییە' };
    const a10 = E.addDays(E.addYears(exp, -10), 1), a6 = E.addDays(E.addYears(exp, -6), 1);
    const cap = birth && E.addDays(E.addYears(birth, 12), -1) === exp;
    for (const d of ocr) if (d === a10 || d === a6) return { issue: d, flag: 'ok' };
    if (cap) { const c = ocr.find(d => d < exp); return c ? { issue: c, flag: 'ok' } : { issue: '', flag: 'پێویستی بە سکانە' }; }
    if (ocr.length) { const c = ocr.find(d => d < exp && d > '2015'); if (c) return { issue: c, flag: 'ڕێک نییە' }; }
    const d = (birth && birth > a10) ? a6 : a10;
    return { issue: d, flag: 'حیسابکراو' };
  }

  A.build = function (pages) {
    const backs = {}, fronts = [];
    for (const p of pages) {
      for (const b of p.backs) { const n = b.mrz && b.mrz.nid; if (n) (backs[n] = backs[n] || []).push(b); }
      for (const f of p.fronts) fronts.push(f);
    }
    const people = {};
    for (const nid in backs) {
      const b = backs[nid].sort((x, y) => (y.mrz.ok.birth + y.mrz.ok.exp) - (x.mrz.ok.birth + x.mrz.ok.exp))[0];
      const is = issueFor(b);
      people[nid] = { nid, birth: b.mrz.birth || '', sex: b.mrz.sex || '', expiry: b.mrz.expiry || '', issue: is.issue, issueFlag: is.flag,
        fam: famFix(b.fam) || '', mrzName: (b.mrz.name || '').replace(/<.*/, '').replace(/\s+/g, ' ').trim(),
        warn: [], hasBack: true, hasFront: false };
      if (!b.mrz.ok.birth) people[nid].warn.push('checksum لەدایکبوون');
      if (!b.mrz.ok.exp) people[nid].warn.push('checksum بەسەرچوون');
    }
    // attach fronts
    for (const f of fronts) {
      let key = people[f.nid] ? f.nid : null;
      if (!key) { const c = Object.keys(people).filter(k => hamming(k, f.nid) <= 2); if (c.length === 1) key = c[0]; }
      if (!key) { people[f.nid] = { nid: f.nid, birth: '', sex: '', expiry: '', issue: '', issueFlag: '', fam: '', mrzName: '', warn: ['کارتی پشتەوەی نەدۆزرایەوە'], hasBack: false, hasFront: false }; key = f.nid; }
      const p = people[key]; if (p.hasFront) continue;
      p.hasFront = true; p.name = nm(f.names.name); p.father = nm(f.names.father); p.grand = nm(f.names.grand); p.rawFront = f.text;
      if (key !== f.nid && !p.warn.includes('ژمارەی ڕووی کارت جیاوازە')) p.warn.push('ژمارەی ڕووی کارت جیاوازە');
    }
    const list = Object.values(people);
    for (const p of list) { if (!p.hasFront) p.warn.push('ڕووی کارت نەدۆزرایەوە (ناو نییە)'); }
    // family number vote
    const groups = {};
    for (const p of list) { const k = p.fam || '—'; (groups[k] = groups[k] || []).push(p); }
    // merge near-identical fam numbers (OCR noise) into the most common one
    const keys = Object.keys(groups).filter(k => k !== '—').sort((a, b) => groups[b].length - groups[a].length);
    for (const k of keys) {
      if (!groups[k]) continue;
      for (const k2 of keys) { if (k2 !== k && groups[k2] && groups[k2].length <= groups[k].length && k2.length === k.length && hamming(k, k2) <= 2) { for (const p of groups[k2]) { p.warn.push('ژ.خێزانی وەک ' + k + ' ڕاستکرایەوە'); p.fam = k; groups[k].push(p); } delete groups[k2]; } }
    }
    const fams = [];
    for (const k in groups) {
      const mem = groups[k];
      mem.forEach(p => { p.age = p.birth ? (new Date().getFullYear() - +p.birth.slice(0, 4)) : null; });
      // roles
      const adults = mem.filter(p => p.age != null && p.age >= 17);
      let pesh = adults.filter(p => p.sex === 'M').sort((a, b) => a.birth.localeCompare(b.birth))[0] || null;
      if (pesh && mem.some(p => p !== pesh && p.sex === 'M' && p.age >= 17 && p.father && pesh.name && p.father.split(' ')[0] === pesh.name.split(' ')[0] && p.birth > pesh.birth)) { /* has adult sons — fine */ }
      let wife = null;
      if (pesh) wife = mem.filter(p => p.sex === 'F' && p.age >= 16 && p.birth > E.addYears(pesh.birth, -12) && !(p.father && pesh.name && p.father.split(' ')[0] === pesh.name.split(' ')[0])).sort((a, b) => Math.abs(a.birth.slice(0, 4) - pesh.birth.slice(0, 4)) - Math.abs(b.birth.slice(0, 4) - pesh.birth.slice(0, 4)))[0] || null;
      mem.forEach(p => { p.role = p === pesh ? 's' : p === wife ? 'w' : 'c'; });
      mem.sort((a, b) => ({ s: 0, w: 1, c: 2 }[a.role] - { s: 0, w: 1, c: 2 }[b.role]) || (a.birth || '').localeCompare(b.birth || ''));
      fams.push({ fam: k, members: mem });
    }
    fams.sort((a, b) => b.members.length - a.members.length);
    return fams;
  };
  window.Assemble = A;
})();

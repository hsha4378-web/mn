/* Fawj3 card reader engine — offline. Exposes window.CardEngine */
(function () {
  const W = window;
  const E = {};

  /* ---------- helpers ---------- */
  const pad2 = n => String(n).padStart(2, '0');
  const iso = (y, m, d) => y + '-' + pad2(m) + '-' + pad2(d);
  function addYears(s, n) { // s = YYYY-MM-DD
    const [y, m, d] = s.split('-').map(Number);
    const dt = new Date(Date.UTC(y + n, m - 1, d));
    if (dt.getUTCMonth() !== m - 1) dt.setUTCDate(0); // 29 Feb
    return dt.toISOString().slice(0, 10);
  }
  function addDays(s, n) { const dt = new Date(s + 'T00:00:00Z'); dt.setUTCDate(dt.getUTCDate() + n); return dt.toISOString().slice(0, 10); }
  E.addYears = addYears; E.addDays = addDays;


  /* ---------- flat-field normalisation (fixes coloured card backgrounds) ---------- */
  E.normalize = function (cv, outW) {
    outW = outW || 1900;
    const sc = outW / cv.width, w = outW, h = Math.round(cv.height * sc);
    const c = document.createElement('canvas'); c.width = w; c.height = h;
    const g = c.getContext('2d', { willReadFrequently: true }); g.imageSmoothingQuality = 'high'; g.drawImage(cv, 0, 0, w, h);
    const im = g.getImageData(0, 0, w, h), d = im.data;
    const gray = new Float32Array(w * h);
    for (let i = 0; i < w * h; i++) gray[i] = 0.299 * d[i * 4] + 0.587 * d[i * 4 + 1] + 0.114 * d[i * 4 + 2];
    function blur(src, rad) {
      const t = new Float32Array(w * h), o = new Float32Array(w * h);
      for (let y = 0; y < h; y++) { // horizontal
        let acc = 0, cnt = 0; const row = y * w;
        for (let x = -rad; x < w; x++) {
          const a = x + rad, b = x - rad - 1;
          if (a < w) { acc += src[row + a]; cnt++; }
          if (b >= 0) { acc -= src[row + b]; cnt--; }
          if (x >= 0) t[row + x] = acc / cnt;
        }
      }
      for (let x = 0; x < w; x++) { // vertical
        let acc = 0, cnt = 0;
        for (let y = -rad; y < h; y++) {
          const a = y + rad, b = y - rad - 1;
          if (a < h) { acc += t[a * w + x]; cnt++; }
          if (b >= 0) { acc -= t[b * w + x]; cnt--; }
          if (y >= 0) o[y * w + x] = acc / cnt;
        }
      }
      return o;
    }
    // heavy blur on a quarter-size copy is cheaper: approximate with 2 passes of box blur
    let bg = blur(gray, 14); bg = blur(bg, 14);
    for (let i = 0; i < w * h; i++) {
      let v = gray[i] / (bg[i] + 1) * 238; if (v > 255) v = 255;
      d[i * 4] = d[i * 4 + 1] = d[i * 4 + 2] = v; d[i * 4 + 3] = 255;
    }
    g.putImageData(im, 0, 0);
    return c;
  };

  /* ---------- card segmentation ---------- */
  E.segment = function (canvas) {
    const W0 = canvas.width, H0 = canvas.height;
    const s = Math.min(1, 520 / W0);
    const w = Math.round(W0 * s), h = Math.round(H0 * s);
    const c = document.createElement('canvas'); c.width = w; c.height = h;
    const x = c.getContext('2d', { willReadFrequently: true });
    x.drawImage(canvas, 0, 0, w, h);
    const d = x.getImageData(0, 0, w, h).data;
    const m = new Uint8Array(w * h);
    for (let i = 0; i < w * h; i++) {
      const r = d[i * 4], g = d[i * 4 + 1], b = d[i * 4 + 2];
      const mx = Math.max(r, g, b), mn = Math.min(r, g, b);
      // paper = bright and nearly grey
      m[i] = (mn > 222 && mx - mn < 22) ? 0 : 1;
    }
    // erode then dilate (open) to remove specks / thin lines, then close gaps
    function morph(src, rad, dil) {
      const out = new Uint8Array(w * h);
      for (let yy = 0; yy < h; yy++) for (let xx = 0; xx < w; xx++) {
        let v = dil ? 0 : 1;
        for (let dy = -rad; dy <= rad && (dil ? !v : v); dy++) {
          const y2 = yy + dy; if (y2 < 0 || y2 >= h) { if (!dil) v = 0; continue; }
          for (let dx = -rad; dx <= rad; dx++) {
            const x2 = xx + dx; if (x2 < 0 || x2 >= w) { if (!dil) v = 0; break; }
            const q = src[y2 * w + x2];
            if (dil && q) { v = 1; break; }
            if (!dil && !q) { v = 0; break; }
          }
        }
        out[yy * w + xx] = v;
      }
      return out;
    }
    let mm = morph(m, 2, false); mm = morph(mm, 2, true); mm = morph(mm, 3, true); mm = morph(mm, 3, false);
    const lab = new Int32Array(w * h); const boxes = []; let n = 0;
    const stack = [];
    for (let i = 0; i < w * h; i++) {
      if (!mm[i] || lab[i]) continue;
      n++; let x0 = w, y0 = h, x1 = 0, y1 = 0, area = 0; stack.push(i); lab[i] = n;
      while (stack.length) {
        const p = stack.pop(); const px = p % w, py = (p / w) | 0; area++;
        if (px < x0) x0 = px; if (px > x1) x1 = px; if (py < y0) y0 = py; if (py > y1) y1 = py;
        for (const q of [p - 1, p + 1, p - w, p + w]) {
          if (q < 0 || q >= w * h) continue;
          if ((q === p - 1 && px === 0) || (q === p + 1 && px === w - 1)) continue;
          if (mm[q] && !lab[q]) { lab[q] = n; stack.push(q); }
        }
      }
      boxes.push({ x0, y0, x1, y1, area });
    }
    const out = []; E.lastBoxes = boxes.map(b => Object.assign({ s }, b));
    for (const b of boxes) {
      const bw = b.x1 - b.x0 + 1, bh = b.y1 - b.y0 + 1;
      if (bw < w * 0.18 || bh < h * 0.05) continue;
      if (b.area < bw * bh * 0.4) continue; // not a solid card
      const cols = bw > w * 0.6 ? 2 : 1;
      let cw = bw / cols, ch = cw / 1.6;
      let rows = Math.max(1, Math.round(bh / ch));
      // single wide card (aspect fits) => 1x1
      if (cols === 1 && bw / bh > 1.3 && bw / bh < 2.0) rows = 1;
      ch = bh / rows;
      for (let r = 0; r < rows; r++) for (let cc = 0; cc < cols; cc++) {
        out.push({
          x: Math.round((b.x0 + cc * cw) / s), y: Math.round((b.y0 + r * ch) / s),
          w: Math.round(cw / s), h: Math.round(ch / s)
        });
      }
    }
    out.sort((a, b) => (a.x > b.x + 100 ? 1 : a.x < b.x - 100 ? -1 : a.y - b.y));
    return out;
  };

  /* ---------- MRZ ---------- */
  const VAL = ch => /\d/.test(ch) ? +ch : ch === '<' ? 0 : ch.charCodeAt(0) - 55;
  function chk(str) { const w = [7, 3, 1]; let s = 0; for (let i = 0; i < str.length; i++) s += VAL(str[i]) * w[i % 3]; return s % 10; }
  const toDig = { O: '0', Q: '0', D: '0', I: '1', L: '1', Z: '2', S: '5', B: '8', G: '6', T: '7' };
  const fixDigits = s => s.split('').map(c => toDig[c] || c).join('');
  E.chk = chk;

  function candidates(str, check) { // try OCR single substitutions so checksum matches
    if (chk(str) === check) return str;
    const alts = { '0': 'O', O: '0', '1': 'I', I: '1', '5': 'S', S: '5', '8': 'B', B: '8', '2': 'Z', Z: '2', '6': 'G', G: '6', '7': 'T' };
    for (let i = 0; i < str.length; i++) {
      const a = alts[str[i]]; if (!a) continue;
      const t = str.slice(0, i) + a + str.slice(i + 1);
      if (chk(t) === check) return t;
    }
    return null;
  }

  // returns {nid, birth, sex, expiry, name, docno, ok:{...}} or null
  E.parseMRZ = function (text) {
    const lines = text.split('\n').map(l => l.replace(/[^A-Z0-9<]/g, '')).filter(l => l.length >= 18);
    let l1 = null, l2 = null, l3 = null;
    for (let i = 0; i < lines.length; i++) {
      const l = lines[i];
      if (/^I.?IRQ/.test(l) || /IRQ[A-Z0-9]{9}/.test(l.slice(0, 8))) {
        l1 = l; l2 = lines[i + 1] || null; l3 = lines[i + 2] || null; break;
      }
    }
    if (!l1) { // fall back: find line2 pattern
      for (let i = 0; i < lines.length; i++) if (/^\d{7}[MF]\d{7}IRQ/.test(fixDigits(lines[i].slice(0, 7)) + lines[i].slice(7))) { l2 = lines[i]; l3 = lines[i + 1] || null; l1 = lines[i - 1] || null; break; }
    }
    if (!l1 && !l2) return null;
    const res = { ok: {} };
    if (l1) {
      let s = l1; const k = s.indexOf('IRQ'); if (k >= 0 && k <= 3) s = s.slice(k + 3); else s = s.slice(5);
      // s = docno(9) + chk(1) + nid(12)
      const docno = s.slice(0, 9);
      const tail = s.replace(/<+.*$/, '');
      const nid = fixDigits(tail.slice(-12));
      res.docno = docno; res.nid = /^\d{12}$/.test(nid) ? nid : null;
      res.ok.doc = chk(docno) === +fixDigits(s[9] || 'x');
    }
    if (l2) {
      let s = l2.replace(/I?RQ.*/, m => m); // keep
      const b = fixDigits(s.slice(0, 7)), sex = s[7], e = fixDigits(s.slice(8, 15));
      const b6 = candidates(b.slice(0, 6), +b[6]) , e6 = candidates(e.slice(0, 6), +e[6]);
      res.ok.birth = !!b6; res.ok.exp = !!e6;
      const bb = b6 || b.slice(0, 6), ee = e6 || e.slice(0, 6);
      if (/^\d{6}$/.test(bb)) {
        const yy = +bb.slice(0, 2); const y = yy <= 26 ? 2000 + yy : 1900 + yy;
        res.birth = iso(y, +bb.slice(2, 4), +bb.slice(4, 6));
      }
      if (/^\d{6}$/.test(ee)) res.expiry = iso(2000 + +ee.slice(0, 2), +ee.slice(2, 4), +ee.slice(4, 6));
      res.sex = sex === 'M' ? 'M' : sex === 'F' ? 'F' : null;
    }
    if (l3) { const t = l3.replace(/^[<KLC]+/, ''); res.name = t.split(/<|[KLC<]{3,}/)[0].trim(); }
    return res;
  };

  /* ---------- date / famno from card back top ---------- */
  E.parseBackText = function (text) {
    const t = text.replace(/[Oo]/g, '0');
    const dates = [];
    const re = /(\d{4})\s*[\/\-.]\s*(\d{1,2})\s*[\/\-.]\s*(\d{1,2})/g; let m;
    while ((m = re.exec(t))) { const y = +m[1], mo = +m[2], d = +m[3]; if (y > 1900 && y < 2100 && mo >= 1 && mo <= 12 && d >= 1 && d <= 31) dates.push(iso(y, mo, d)); }
    let fam = null;
    const fr = /\b(\d{4}[A-Z][0-9A-Z]{13})\b/.exec(text.replace(/\s/g, '')) || /(\d{4}[A-Z][0-9A-Z]{13})/.exec(text.replace(/\s/g, ''));
    if (fr) fam = fr[1];
    return { dates, fam };
  };

  /* ---------- front parse (Arabic OCR) ---------- */
  E.parseFront = function (text) {
    const out = {};
    const lines = text.split('\n').map(l => l.trim()).filter(Boolean);
    const grab = (rx) => {
      for (const l of lines) { if (rx.test(l)) { let v = l.replace(rx, '').replace(/^[\s:：\/\-|]+/, '').trim(); v = v.replace(/[\/|:]+/g, ' ').replace(/\s+/g, ' ').trim(); if (v) return v; } }
      return '';
    };
    out.name = grab(/^.*?(?:الاسم|الأسم|الإسم|ناو)\s*[\/|]?\s*(?:ناو|نار)?/);
    out.father = grab(/^.*?(?:الأب|الاب|باوک|باوك)\s*[\/|]?\s*(?:باوک|باوك)?/);
    out.grand = grab(/^.*?(?:الجد|بابیر|بابير)\s*[\/|]?\s*(?:بابیر|بابير)?/);
    out.mother = grab(/^.*?(?:الأم|الام|دایک|دابك|دايك)\s*[\/|]?\s*(?:دایک|دابك|دايك)?/);
    out.sexAr = /(?:ذكر|ذکر)/.test(text) ? 'M' : /(?:انثى|أنثى|انثی)/.test(text) ? 'F' : null;
    const nid = /\b(\d{12})\b/.exec(text.replace(/[Oo]/g, '0'));
    out.nid = nid ? nid[1] : null;
    return out;
  };


  /* ---------- page analysis (anchor based, no card edges needed) ---------- */
  const NIDRX = /(?<!\d)\d{12}(?!\d)/;
  E.analyzePage = async function (cv0, wEng, wAra, onLog) {
    const cv = E.normalize(cv0, 1900);
    // 1. whole page OCR (sparse)
    await wEng.setParameters({ tessedit_pageseg_mode: '11', tessedit_char_whitelist: '' });
    const r = await wEng.recognize(cv, {}, { blocks: true });
    const lines = [];
    for (const b of r.data.blocks || []) for (const p of b.paragraphs) for (const l of p.lines)
      lines.push({ t: l.text.replace(/\n/g, ' ').trim(), x0: l.bbox.x0, y0: l.bbox.y0, x1: l.bbox.x1, y1: l.bbox.y1 });
    lines.sort((a, b) => a.y0 - b.y0);
    const up = s => s.toUpperCase().replace(/[^A-Z0-9<]/g, '');
    const backs = []; const used = new Set();
    // MRZ1 anchors
    lines.forEach((l, i) => {
      const u = up(l.t);
      if (/IDIRQ|IDIRO|I0IRQ/.test(u.slice(0, 8)) && u.length >= 24) {
        const near = (k, dy) => lines.find((q, j) => j !== i && !used.has(j) && Math.abs(q.x0 - l.x0) < 120 && q.y0 > l.y0 + dy[0] && q.y0 < l.y0 + dy[1] && k(up(q.t)));
        let j2 = -1, j3 = -1;
        lines.forEach((q, j) => { if (j2 < 0 && j !== i && Math.abs(q.x0 - l.x0) < 120 && q.y0 > l.y0 + 20 && q.y0 < l.y0 + 140 && /\d{6}.[MF]|IRQ|\d{6}\d?[MF]/.test(up(q.t))) j2 = j; });
        lines.forEach((q, j) => { if (j3 < 0 && j !== i && j !== j2 && Math.abs(q.x0 - l.x0) < 120 && q.y0 > l.y0 + 60 && q.y0 < l.y0 + 260 && /</.test(q.t)) j3 = j; });
        const txt = [l.t, j2 >= 0 ? lines[j2].t : '', j3 >= 0 ? lines[j3].t : ''].join('\n');
        const mrz = E.parseMRZ(txt);
        // date lines above, same column
        const dts = [];
        let fam = null;
        lines.forEach((q, j) => {
          if (Math.abs(q.x0 - l.x0) < 420 && q.y0 < l.y0 && q.y0 > l.y0 - 520) {
            const m = /(\d{4})\s*[\/\-.]\s*(\d{1,2})\s*[\/\-.]\s*(\d{1,2})/.exec(q.t.replace(/[Oo]/g, '0'));
            if (m && +m[1] > 1900 && +m[1] < 2100 && +m[2] >= 1 && +m[2] <= 12 && +m[3] >= 1 && +m[3] <= 31) dts.push({ d: iso(+m[1], +m[2], +m[3]), y: q.y0 });
            const fm = /(\d{4}[A-Z0][0-9A-Z]{13})/.exec(q.t.replace(/\s/g, '').toUpperCase());
            if (fm && !fam) fam = fm[1];
          }
        });
        dts.sort((a, b) => a.y - b.y);
        backs.push({ mrz, y: l.y0, x: l.x0, dates: dts.map(d => d.d), fam, mrzText: txt });
      }
    });
    // fronts: 12-digit NID tokens — second pass, digits only
    await wEng.setParameters({ tessedit_pageseg_mode: '11', tessedit_char_whitelist: '0123456789' });
    const r2 = await wEng.recognize(cv, {}, { blocks: true });
    const fronts = [];
    for (const b of r2.data.blocks || []) for (const p of b.paragraphs) for (const l of p.lines) {
      const t = l.text.replace(/\s/g, '');
      const m = NIDRX.exec(t);
      const bw = l.bbox.x1 - l.bbox.x0;
      if (m && /^[12]\d{11}$/.test(m[0]) && bw > 150 && bw < 560 && t.length <= 14)
        fronts.push({ nid: m[0], box: { x0: l.bbox.x0, y0: l.bbox.y0, x1: l.bbox.x1, y1: l.bbox.y1 } });
    }
    // names from front crops
    for (const f of fronts) {
      const nw = f.box.x1 - f.box.x0;
      const x0 = Math.max(0, f.box.x0 - 0.1 * nw), x1 = Math.min(cv.width, f.box.x1 + 1.3 * nw);
      const y0 = f.box.y1 + 0.02 * nw, y1 = Math.min(cv.height, f.box.y1 + 0.80 * nw);
      const sc = Math.min(3, 1100 / (x1 - x0));
      const c = document.createElement('canvas'); c.width = Math.round((x1 - x0) * sc); c.height = Math.round((y1 - y0) * sc);
      const g = c.getContext('2d'); g.imageSmoothingQuality = 'high'; g.drawImage(cv, x0, y0, x1 - x0, y1 - y0, 0, 0, c.width, c.height);
      await wAra.setParameters({ tessedit_pageseg_mode: '6' });
      const rr = await wAra.recognize(c);
      f.text = rr.data.text; f.names = E.parseFront(rr.data.text);
    }
    return { backs, fronts, nLines: lines.length };
  };

  E.chk = chk;
  W.CardEngine = E;
})();

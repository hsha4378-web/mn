// =====================================================================
//  شتە هاوبەشەکان: هەم سێرڤەر و هەم وێبگەڕ بەکاریان دەهێنن
//  (ڕێکخستنەکانی یاری، نەخشە، جووڵە و بەریەککەوتن)
// =====================================================================
(function (root) {
  'use strict';
  const S = {
    TICK_HZ: 30,          // چەند جار لە چرکەیەکدا سێرڤەر یارییەکە نوێ دەکاتەوە
    SNAP_EVERY: 2,        // هەر ٢ تیک جارێک دۆخی یاری دەنێردرێت (١٥ جار لە چرکەیەکدا)
    W: 2000, H: 2000,     // قەبارەی مەیدان
    PR: 18,               // نیوەتیرەی یاریزان
    SPEED: 230,           // خێرایی یاریزان (پیکسڵ لە چرکەیەکدا)
    HP: 100,
    BULLET_SPEED: 760, BULLET_LIFE: 0.85, BULLET_R: 4, DMG: 20, FIRE_CD: 0.17,
    RESPAWN: 3,           // چرکە بۆ گەڕانەوە دوای مردن
    PROTECT: 2,           // چرکە پاراستن دوای گەڕانەوە
    ROUND: 300,           // درێژی هەر گەڕێک (چرکە)
    ROUND_PAUSE: 10,
    MAX_HUMANS: 20,       // زۆرترین کەس لە هەر ژوورێکدا
    BOT_FILL: 4,          // ئەگەر کەس کەم بوو، بۆت زیاد دەکرێت هەتا ئەم ژمارەیە
    ITEMS: {
      hp:  { icon: '❤️', c: '#ff4d6d', name: 'تەندروستی' },
      tri: { icon: '🔱', c: '#ffd23f', dur: 8, name: 'تەقەی سێ‌لایی' },
      spd: { icon: '⚡', c: '#3dffb0', dur: 6, name: 'خێرایی' },
    },
    COLORS: ['#00e5ff', '#ff2bd6', '#ffd23f', '#3dff7a', '#ff8a3d', '#a46bff', '#ff4d6d', '#4d7cff'],
    EMOS: ['😂', '😎', '😡', '🤡', '😭', '🔥', '👋', '🐔'],
    walls: [], itemSpots: [],
  };
  const clamp = (v, a, b) => Math.max(a, Math.min(b, v));
  S.clamp = clamp;

  // ---- نەخشە: چوارگۆشەیەکی سەرەوەی چەپ دروست دەکەین و بۆ چوار لا ئاوێنەی دەکەین ----
  const base = [
    [300, 300, 260, 40], [300, 300, 40, 260], [650, 170, 60, 190], [170, 650, 190, 60],
    [520, 560, 90, 90], [760, 430, 150, 40], [430, 760, 40, 150],
  ];
  for (const [x, y, w, h] of base) {
    S.walls.push([x, y, w, h], [S.W - x - w, y, w, h], [x, S.H - y - h, w, h], [S.W - x - w, S.H - y - h, w, h]);
  }
  S.walls.push([970, 750, 60, 190], [970, 1060, 60, 190], [750, 970, 190, 60], [1060, 970, 190, 60]);
  for (const [x, y] of [[450, 450], [1000, 230], [230, 1000]]) {
    S.itemSpots.push([x, y], [S.W - x, y], [x, S.H - y], [S.W - x, S.H - y]);
  }
  S.itemSpots.push([1000, 1000]);

  // بازنە لەگەڵ چوارگۆشە: ئەگەر بەریەک کەوتن، بڕی دەرکردنەکە دەگەڕێنێتەوە
  S.circleRect = (x, y, r, w) => {
    const cx = clamp(x, w[0], w[0] + w[2]), cy = clamp(y, w[1], w[1] + w[3]);
    const dx = x - cx, dy = y - cy, d2 = dx * dx + dy * dy;
    if (d2 >= r * r) return null;
    if (d2 > 1e-6) { const d = Math.sqrt(d2); return [dx / d * (r - d), dy / d * (r - d)]; }
    const l = x - w[0], rr = w[0] + w[2] - x, t = y - w[1], b = w[1] + w[3] - y, m = Math.min(l, rr, t, b);
    if (m === l) return [-(l + r), 0];
    if (m === rr) return [rr + r, 0];
    if (m === t) return [0, -(t + r)];
    return [0, b + r];
  };
  S.collide = p => {
    for (let k = 0; k < 2; k++) for (const w of S.walls) { const o = S.circleRect(p.x, p.y, S.PR, w); if (o) { p.x += o[0]; p.y += o[1]; } }
    p.x = clamp(p.x, S.PR, S.W - S.PR); p.y = clamp(p.y, S.PR, S.H - S.PR);
  };
  // هەمان فەنکشن لە سێرڤەر و وێبگەڕدا بەکاردێت، بۆیە جووڵەی پێشبینیکراو وەک سێرڤەر دەبێت
  S.move = (p, mx, my, dt, mul) => {
    mx = +mx || 0; my = +my || 0;
    const l = Math.hypot(mx, my); if (l > 1) { mx /= l; my /= l; }
    p.x += mx * S.SPEED * mul * dt; p.y += my * S.SPEED * mul * dt;
    S.collide(p);
  };
  S.pointInWall = (x, y, pad = 0) => S.walls.some(w => x > w[0] - pad && x < w[0] + w[2] + pad && y > w[1] - pad && y < w[1] + w[3] + pad);
  // ئایا هێڵێک بە دیوارێکدا دەڕوات؟ (بۆ بینینی بۆتەکان)
  S.segHitsWall = (x1, y1, x2, y2) => {
    const dx = x2 - x1, dy = y2 - y1;
    for (const w of S.walls) {
      let t0 = 0, t1 = 1, ok = true;
      for (const [p, q] of [[-dx, x1 - w[0]], [dx, w[0] + w[2] - x1], [-dy, y1 - w[1]], [dy, w[1] + w[3] - y1]]) {
        if (p === 0) { if (q < 0) { ok = false; break; } continue; }
        const r = q / p;
        if (p < 0) { if (r > t1) { ok = false; break; } if (r > t0) t0 = r; }
        else { if (r < t0) { ok = false; break; } if (r < t1) t1 = r; }
      }
      if (ok) return true;
    }
    return false;
  };

  if (typeof module !== 'undefined' && module.exports) module.exports = S; else root.SHARED = S;
})(this);

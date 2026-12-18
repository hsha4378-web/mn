// =====================================================================
//  بەشی وێبگەڕ: پەیوەندی، کۆنترۆڵ، پێشبینی جووڵە و وێنەکێشان
// =====================================================================
(() => {
  'use strict';
  const S = window.SHARED;
  const $ = id => document.getElementById(id);
  const cv = $('c'), ctx = cv.getContext('2d');
  const clamp = S.clamp;
  const KU = n => String(n).replace(/\d/g, d => '٠١٢٣٤٥٦٧٨٩'[d]);
  const INTERP = 120;          // میلی چرکە: یاریزانانی تر کەمێک بە دواوە پیشان دەدرێن بۆ جووڵەی نەرم
  const DT = 1 / S.TICK_HZ;

  // ---------------- دۆخ ----------------
  let ws = null, myId = 0, joined = false;
  const roster = new Map();      // id -> {name,color,score,deaths,bot}
  let snaps = [];                // دوایین دۆخەکانی سێرڤەر
  let pending = [], seq = 0;     // ئەو جووڵانەی هێشتا سێرڤەر وەڵامی نەداونەتەوە
  const me = { x: 0, y: 0 }; let meAlive = false, myFlags = 0, errX = 0, errY = 0;
  const feed = [], parts = [], pops = [], emos = new Map();
  let banner = null, shake = 0, deadBy = '';

  // ---------------- دەنگ ----------------
  let ac = null;
  function initAudio() { try { ac = ac || new (window.AudioContext || window.webkitAudioContext)(); ac.resume(); } catch (e) {} }
  function beep(f, d, type = 'sine', v = .1, slide = 0, delay = 0) {
    if (!ac) return;
    try {
      const o = ac.createOscillator(), g = ac.createGain(), t = ac.currentTime + delay;
      o.type = type; o.frequency.setValueAtTime(f, t);
      if (slide) o.frequency.exponentialRampToValueAtTime(Math.max(30, f + slide), t + d);
      g.gain.setValueAtTime(v, t); g.gain.exponentialRampToValueAtTime(.0001, t + d);
      o.connect(g); g.connect(ac.destination); o.start(t); o.stop(t + d);
    } catch (e) {}
  }
  const vib = p => { try { navigator.vibrate && navigator.vibrate(p); } catch (e) {} };

  // ---------------- مێنووی دەستپێک ----------------
  let myColor = localStorage.getItem('na_color') || S.COLORS[Math.random() * S.COLORS.length | 0];
  $('name').value = localStorage.getItem('na_name') || '';
  function renderColors() {
    const box = $('colors'); box.innerHTML = '';
    for (const c of S.COLORS) {
      const b = document.createElement('button');
      b.style.background = c; b.style.color = c; b.className = c === myColor ? 'sel' : '';
      b.onclick = () => { myColor = c; localStorage.setItem('na_color', c); renderColors(); };
      box.appendChild(b);
    }
  }
  renderColors();
  $('playBtn').onclick = () => {
    initAudio();
    const name = $('name').value.trim().slice(0, 16) || 'یاریزان';
    localStorage.setItem('na_name', name);
    connect(name);
  };
  $('name').addEventListener('keydown', e => { if (e.key === 'Enter') $('playBtn').click(); });

  // ---------------- پەیوەندی ----------------
  function connect(name) {
    $('playBtn').disabled = true; $('status').textContent = '⏳ پەیوەندی دەکرێت...';
    const url = (location.protocol === 'https:' ? 'wss://' : 'ws://') + location.host;
    try { ws = new WebSocket(url); } catch (e) { fail('⚠️ پەیوەندی سەرنەکەوت'); return; }
    ws.onopen = () => ws.send(JSON.stringify({ t: 'join', name, color: myColor }));
    ws.onmessage = ev => { let m; try { m = JSON.parse(ev.data); } catch (e) { return; } onMsg(m); };
    ws.onclose = () => { if (joined) fail('⚠️ پەیوەندی لەگەڵ سێرڤەر پچڕا. دووبارە هەوڵ بدەرەوە.'); else fail('⚠️ ناتوانرێت بگاتە سێرڤەر. چەند چرکەیەکی تر هەوڵ بدەرەوە (لەوانەیە سێرڤەرەکە خەوتبێت و ئێستا هەڵبستێت).'); };
  }
  function fail(msg) {
    joined = false; ws = null; snaps = []; pending = []; roster.clear();
    $('start').classList.remove('hidden'); $('end').classList.add('hidden');
    $('emoBtn').classList.add('hidden'); $('emoBar').classList.add('hidden');
    $('playBtn').disabled = false; $('status').textContent = msg;
  }
  const send = o => { if (ws && ws.readyState === 1) ws.send(JSON.stringify(o)); };

  function onMsg(m) {
    if (m.t === 'welcome') {
      myId = m.id; joined = true; snaps = []; pending = [];
      $('start').classList.add('hidden'); $('emoBtn').classList.remove('hidden'); $('status').textContent = '';
    } else if (m.t === 'r') {
      roster.clear();
      for (const [id, name, color, score, deaths, bot] of m.l) roster.set(id, { name, color, score, deaths, bot });
    } else if (m.t === 's') {
      snaps.push({ rt: performance.now(), d: m });
      if (snaps.length > 40) snaps.shift();
      reconcile(m);
      for (const e of m.e) onEvent(e, m);
      if (m.ph === 0 && !$('end').classList.contains('hidden')) $('end').classList.add('hidden');
    } else if (m.t === 'emo') {
      emos.set(m.id, { e: m.e, t: performance.now() });
      beep(600 + Math.random() * 300, .1, 'sine', .06, 300);
    } else if (m.t === 'end') showEnd(m.rank);
  }
  const nameOf = id => (roster.get(id) || {}).name || '؟';
  const colorOf = id => (roster.get(id) || {}).color || '#ffffff';
  const findP = (m, id) => m.p.find(p => p[0] === id);

  // دۆخی خۆم لە سێرڤەرەوە وەردەگرم و ئەو جووڵانەی هێشتا نەگەیشتوون دووبارە دەکەمەوە
  function reconcile(m) {
    const p = findP(m, myId); if (!p) return;
    myFlags = p[5];
    const alive = !!(p[5] & 1);
    const oldX = me.x + errX, oldY = me.y + errY;
    pending = pending.filter(i => i.s > m.ack);
    me.x = p[1]; me.y = p[2];
    if (alive) for (const i of pending) S.move(me, i.mx, i.my, DT, myFlags & 8 ? 1.5 : 1);
    if (alive && meAlive) {
      errX = oldX - me.x; errY = oldY - me.y;
      if (Math.hypot(errX, errY) > 120) errX = errY = 0;
    } else errX = errY = 0;
    if (alive && !meAlive) deadBy = '';
    meAlive = alive;
  }

  // ---------------- ڕووداوەکان ----------------
  const KILL_MSGS = [
    (k, v) => k + ' ' + v + 'ی کرد بە پیتزا 🍕',
    (k, v) => k + ' ' + v + 'ی نارد بۆ ماڵەوە 🏠',
    (k, v) => v + ' لەلایەن ' + k + ' تەقێنرایەوە 💥',
    (k, v) => k + ' لە ' + v + 'ی دا، ئای! 🤕',
    (k, v) => v + ' نەیزانی چی ڕوویدا 😵 (' + k + ')',
    (k, v) => k + ' ' + v + 'ی کرد بە مریشکی سوورکراوە 🍗',
  ];
  function onEvent(e, m) {
    const k = e[0];
    if (k === 'k') {
      const [, kid, vid, r, x, y] = e;
      const kn = kid ? nameOf(kid) : '؟', vn = nameOf(vid);
      feed.push({ txt: KILL_MSGS[r % KILL_MSGS.length](kn, vn), t: performance.now(), me: kid === myId || vid === myId });
      if (feed.length > 5) feed.shift();
      burst(x, y, 40, [colorOf(vid), '#fff', '#ffd23f'], 7);
      if (near(x, y)) { beep(110, .4, 'sawtooth', .12, -60); shake = Math.max(shake, 8); }
      if (vid === myId) { deadBy = kn; vib(250); beep(300, .6, 'sawtooth', .1, -250); }
      if (kid === myId) { vib([30, 30, 30]); pops.push({ x, y: y - 30, txt: pick(['🎯 +١', 'بووم! 💥', 'ئاخ! 😂', '+١ 🔥']), t: 0, c: '#ffd23f' }); [523, 784].forEach((f, i) => beep(f, .12, 'square', .07, 0, i * .08)); }
    } else if (k === 'h') {
      const [, id, x, y] = e;
      burst(x, y, 8, [colorOf(id), '#fff'], 3);
      if (id === myId) { shake = Math.max(shake, 5); vib(30); beep(200, .08, 'square', .08, -80); }
      else if (near(x, y)) beep(500, .05, 'triangle', .05, -200);
    } else if (k === 'w') { if (near(e[1], e[2])) burst(e[1], e[2], 4, '#9aa4ff', 2); }
    else if (k === 'p') {
      const [, id, it, x, y] = e;
      burst(x, y, 20, S.ITEMS[it].c, 4);
      if (id === myId) { [660, 880, 1100].forEach((f, i) => beep(f, .08, 'sine', .07, 0, i * .05)); pops.push({ x, y: y - 30, txt: S.ITEMS[it].icon + ' ' + S.ITEMS[it].name, t: 0, c: S.ITEMS[it].c }); }
    } else if (k === 'ks') {
      const n = e[2], who = e[1] === myId ? 'تۆ' : nameOf(e[1]);
      banner = { txt: who + ': ' + KU(n) + ' کوشتن لە سەریەک! ' + (n >= 8 ? '👑' : n >= 5 ? '🤯' : '🔥'), t: 2.5, c: colorOf(e[1]) };
      beep(440, .1, 'square', .08); beep(660, .1, 'square', .08, 0, .1); beep(880, .25, 'square', .08, 0, .2);
    } else if (k === 'sp' && e[1] === myId) beep(700, .15, 'sine', .06, 400);
    else if (k === 'rs') { $('end').classList.add('hidden'); banner = { txt: 'گەڕی نوێ! ⚔️', t: 2, c: '#fff' }; }
  }
  const pick = a => a[Math.random() * a.length | 0];
  const near = (x, y) => Math.hypot(x - me.x, y - me.y) < 700;
  function burst(x, y, n, c, sp) {
    for (let i = 0; i < n; i++) {
      const a = Math.random() * Math.PI * 2, v = Math.random() * sp;
      parts.push({ x, y, vx: Math.cos(a) * v, vy: Math.sin(a) * v, l: 1, c: Array.isArray(c) ? c[i % c.length] : c, r: 1.5 + Math.random() * 2.5 });
    }
    if (parts.length > 600) parts.splice(0, parts.length - 600);
  }
  function showEnd(rank) {
    const ul = $('rank'); ul.innerHTML = '';
    rank.slice(0, 10).forEach(([id, sc, de], i) => {
      const li = document.createElement('li'); if (id === myId) li.className = 'me';
      const a = document.createElement('span'); a.textContent = (['🥇', '🥈', '🥉'][i] || KU(i + 1) + '.') + ' ' + nameOf(id); a.style.color = colorOf(id);
      const b = document.createElement('span'); b.textContent = '🎯 ' + KU(sc) + '  💀 ' + KU(de);
      li.append(a, b); ul.appendChild(li);
    });
    const w = rank[0];
    $('endTitle').textContent = w ? (w[0] === myId ? '🏆 تۆ بردتەوە!' : '🏆 ' + nameOf(w[0]) + ' بردییەوە!') : '🏆';
    $('end').classList.remove('hidden');
    if (w && w[0] === myId) [523, 659, 784, 1046].forEach((f, i) => beep(f, .2, 'square', .08, 0, i * .12));
  }

  // ---------------- ئیمۆجی ----------------
  for (const e of S.EMOS) {
    const b = document.createElement('button'); b.textContent = e;
    b.onclick = ev => { ev.stopPropagation(); send({ t: 'emo', e }); $('emoBar').classList.add('hidden'); };
    $('emoBar').appendChild(b);
  }
  $('emoBtn').onclick = ev => { ev.stopPropagation(); $('emoBar').classList.toggle('hidden'); };

  // ---------------- کۆنترۆڵ ----------------
  const keys = new Set();
  addEventListener('keydown', e => { if (e.target.tagName !== 'INPUT') keys.add(e.code); });
  addEventListener('keyup', e => keys.delete(e.code));
  addEventListener('blur', () => keys.clear());
  const sticks = { L: null, R: null };
  let mouse = { x: 0, y: 0, down: false, used: false };
  cv.addEventListener('pointerdown', e => {
    initAudio(); $('emoBar').classList.add('hidden');
    if (e.pointerType === 'mouse') { mouse.used = true; mouse.down = true; mouse.x = e.clientX; mouse.y = e.clientY; return; }
    const side = e.clientX < innerWidth / 2 ? 'L' : 'R';
    if (sticks[side]) return;
    sticks[side] = { id: e.pointerId, ox: e.clientX, oy: e.clientY, x: e.clientX, y: e.clientY };
    try { cv.setPointerCapture(e.pointerId); } catch (x) {}
  });
  cv.addEventListener('pointermove', e => {
    if (e.pointerType === 'mouse') { mouse.x = e.clientX; mouse.y = e.clientY; return; }
    for (const s of Object.values(sticks)) if (s && s.id === e.pointerId) { s.x = e.clientX; s.y = e.clientY; }
  });
  const up = e => {
    if (e.pointerType === 'mouse') { mouse.down = false; return; }
    for (const k of ['L', 'R']) if (sticks[k] && sticks[k].id === e.pointerId) sticks[k] = null;
  };
  cv.addEventListener('pointerup', up); cv.addEventListener('pointercancel', up);
  cv.addEventListener('contextmenu', e => e.preventDefault());
  const STICK_R = 60;
  function stickVec(s) {
    if (!s) return [0, 0, 0];
    let dx = s.x - s.ox, dy = s.y - s.oy; const d = Math.hypot(dx, dy);
    if (d > STICK_R) { s.ox = s.x - dx / d * STICK_R; s.oy = s.y - dy / d * STICK_R; dx = s.x - s.ox; dy = s.y - s.oy; }
    const m = Math.min(1, d / STICK_R);
    return d < 1 ? [0, 0, 0] : [dx / Math.hypot(dx, dy) * m, dy / Math.hypot(dx, dy) * m, m];
  }
  let aim = 0, lastFireFx = 0;
  // ٣٠ جار لە چرکەیەکدا جووڵەکەم دەنێرم و یەکسەر لای خۆم جێبەجێی دەکەم
  setInterval(() => {
    if (!joined) return;
    let mx = 0, my = 0, f = false;
    if (keys.has('KeyW') || keys.has('ArrowUp')) my -= 1;
    if (keys.has('KeyS') || keys.has('ArrowDown')) my += 1;
    if (keys.has('KeyA') || keys.has('ArrowLeft')) mx -= 1;
    if (keys.has('KeyD') || keys.has('ArrowRight')) mx += 1;
    const L = stickVec(sticks.L), R = stickVec(sticks.R);
    if (L[2]) { mx = L[0]; my = L[1]; }
    if (R[2] > .25) { aim = Math.atan2(R[1], R[0]); f = R[2] > .45; }
    if (mouse.used) {
      const sp = toScreen(me.x + errX, me.y + errY);
      aim = Math.atan2(mouse.y - sp[1], mouse.x - sp[0]); f = f || mouse.down;
    }
    if (keys.has('Space')) f = true;
    const inp = { t: 'i', s: ++seq, mx: +mx.toFixed(2), my: +my.toFixed(2), a: +aim.toFixed(2), f: f ? 1 : 0 };
    if (meAlive) {
      S.move(me, inp.mx, inp.my, DT, myFlags & 8 ? 1.5 : 1);
      pending.push(inp); if (pending.length > 90) pending.shift();
      if (f && performance.now() - lastFireFx > S.FIRE_CD * 1000) { lastFireFx = performance.now(); beep(900, .06, 'square', .04, -500); }
    }
    send(inp);
  }, 1000 / S.TICK_HZ);

  // ---------------- قەبارە و کامێرا ----------------
  let dpr = 1, scale = 1, camX = S.W / 2, camY = S.H / 2;
  function resize() {
    dpr = Math.min(window.devicePixelRatio || 1, 2);
    cv.width = Math.round(innerWidth * dpr); cv.height = Math.round(innerHeight * dpr);
    scale = Math.max(innerWidth, innerHeight) / 1050;
  }
  addEventListener('resize', resize); resize();
  const toScreen = (x, y) => [(x - camX) * scale + innerWidth / 2, (y - camY) * scale + innerHeight / 2];

  // دۆخی یاریزانانی تر لە ڕابردوودا (INTERP) دەدۆزمەوە و لە نێوانیاندا نەرم دەیکەم
  function interpState(now) {
    if (!snaps.length) return null;
    const rt = now - INTERP;
    let a = snaps[0], b = snaps[snaps.length - 1];
    for (let i = snaps.length - 1; i > 0; i--) if (snaps[i - 1].rt <= rt) { a = snaps[i - 1]; b = snaps[i]; break; }
    const f = b.rt === a.rt ? 1 : clamp((rt - a.rt) / (b.rt - a.rt), 0, 1);
    const pa = new Map(a.d.p.map(p => [p[0], p])), ba = new Map(a.d.b.map(q => [q[0], q]));
    const players = b.d.p.map(p => {
      const o = pa.get(p[0]);
      if (!o || Math.hypot(o[1] - p[1], o[2] - p[2]) > 150) return { id: p[0], x: p[1], y: p[2], a: p[3] / 100, hp: p[4], fl: p[5], rs: p[6] };
      let da = p[3] / 100 - o[3] / 100; while (da > Math.PI) da -= Math.PI * 2; while (da < -Math.PI) da += Math.PI * 2;
      return { id: p[0], x: o[1] + (p[1] - o[1]) * f, y: o[2] + (p[2] - o[2]) * f, a: o[3] / 100 + da * f, hp: p[4], fl: p[5], rs: p[6] };
    });
    const bullets = b.d.b.map(q => { const o = ba.get(q[0]); return o ? [o[1] + (q[1] - o[1]) * f, o[2] + (q[2] - o[2]) * f, q[3]] : [q[1], q[2], q[3]]; });
    return { players, bullets, items: b.d.it, tl: b.d.tl, ph: b.d.ph };
  }

  // ---------------- وێنەکێشان ----------------
  let last = performance.now();
  function frame(now) {
    const dt = Math.min(.1, (now - last) / 1000); last = now;
    errX *= .85; errY *= .85;
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    ctx.fillStyle = '#05060f'; ctx.fillRect(0, 0, innerWidth, innerHeight);
    const st = joined ? interpState(now) : null;
    const mine = st && st.players.find(p => p.id === myId);
    let fx = S.W / 2, fy = S.H / 2;
    if (mine) { if (meAlive) { fx = me.x + errX; fy = me.y + errY; } else { fx = mine.x; fy = mine.y; } }
    else if (!joined) { fx = S.W / 2 + Math.cos(now / 4000) * 400; fy = S.H / 2 + Math.sin(now / 4000) * 400; }
    const ck = !joined ? .02 : (mine && meAlive) ? 1 : .12;
    camX += (fx - camX) * ck; camY += (fy - camY) * ck;

    ctx.save();
    if (shake > .3) { ctx.translate((Math.random() - .5) * shake, (Math.random() - .5) * shake); shake *= .88; }
    ctx.translate(innerWidth / 2, innerHeight / 2); ctx.scale(scale, scale); ctx.translate(-camX, -camY);
    drawWorld(now);
    if (st) {
      for (const [, k, x, y] of st.items) drawItem(k, x, y, now);
      for (const [x, y, o] of st.bullets) { ctx.fillStyle = colorOf(o); ctx.shadowColor = colorOf(o); ctx.shadowBlur = 12; circle(x, y, S.BULLET_R + 1); }
      ctx.shadowBlur = 0;
      for (const p of st.players) {
        if (!(p.fl & 1)) continue;
        const isMe = p.id === myId && meAlive;
        drawPlayer(isMe ? me.x + errX : p.x, isMe ? me.y + errY : p.y, isMe ? aim : p.a, p, now, isMe);
      }
    }
    for (let i = parts.length - 1; i >= 0; i--) {
      const q = parts[i]; q.x += q.vx; q.y += q.vy; q.vx *= .93; q.vy *= .93; q.l -= dt * 1.5;
      if (q.l <= 0) { parts.splice(i, 1); continue; }
      ctx.globalAlpha = q.l; ctx.fillStyle = q.c; circle(q.x, q.y, q.r);
    }
    ctx.globalAlpha = 1;
    ctx.textAlign = 'center'; ctx.textBaseline = 'middle';
    for (let i = pops.length - 1; i >= 0; i--) {
      const q = pops[i]; q.t += dt; if (q.t > 1.2) { pops.splice(i, 1); continue; }
      ctx.globalAlpha = Math.min(1, (1.2 - q.t) * 2.5); ctx.font = 'bold 22px Tahoma, sans-serif'; ctx.fillStyle = q.c;
      ctx.fillText(q.txt, q.x, q.y - q.t * 35);
    }
    ctx.globalAlpha = 1;
    ctx.restore();
    if (joined && st) drawHud(st, mine, now, dt);
    requestAnimationFrame(frame);
  }
  function circle(x, y, r) { ctx.beginPath(); ctx.arc(x, y, r, 0, Math.PI * 2); ctx.fill(); }
  function drawWorld(now) {
    const vw = innerWidth / scale / 2 + 120, vh = innerHeight / scale / 2 + 120;
    ctx.fillStyle = '#0a0d24'; ctx.fillRect(0, 0, S.W, S.H);
    ctx.strokeStyle = '#ffffff0d'; ctx.lineWidth = 1; ctx.beginPath();
    for (let x = Math.max(0, Math.floor((camX - vw) / 100) * 100); x <= Math.min(S.W, camX + vw); x += 100) { ctx.moveTo(x, Math.max(0, camY - vh)); ctx.lineTo(x, Math.min(S.H, camY + vh)); }
    for (let y = Math.max(0, Math.floor((camY - vh) / 100) * 100); y <= Math.min(S.H, camY + vh); y += 100) { ctx.moveTo(Math.max(0, camX - vw), y); ctx.lineTo(Math.min(S.W, camX + vw), y); }
    ctx.stroke();
    ctx.strokeStyle = '#7f8cff'; ctx.lineWidth = 6; ctx.shadowColor = '#7f8cff'; ctx.shadowBlur = 20; ctx.strokeRect(-3, -3, S.W + 6, S.H + 6);
    for (const w of S.walls) {
      if (w[0] > camX + vw || w[0] + w[2] < camX - vw || w[1] > camY + vh || w[1] + w[3] < camY - vh) continue;
      ctx.fillStyle = '#161c4d'; ctx.shadowBlur = 0; ctx.fillRect(w[0], w[1], w[2], w[3]);
      ctx.strokeStyle = '#a46bff'; ctx.lineWidth = 3; ctx.shadowColor = '#a46bff'; ctx.shadowBlur = 14; ctx.strokeRect(w[0], w[1], w[2], w[3]);
    }
    ctx.shadowBlur = 0;
  }
  function drawItem(k, x, y, now) {
    const t = S.ITEMS[k]; if (!t) return;
    const pulse = 1 + Math.sin(now / 180) * .12;
    ctx.fillStyle = t.c + '33'; ctx.shadowColor = t.c; ctx.shadowBlur = 22; circle(x, y, 18 * pulse); ctx.shadowBlur = 0;
    ctx.strokeStyle = t.c; ctx.lineWidth = 3; ctx.beginPath(); ctx.arc(x, y, 18 * pulse, 0, Math.PI * 2); ctx.stroke();
    ctx.fillStyle = '#fff'; ctx.font = '20px sans-serif'; ctx.textAlign = 'center'; ctx.textBaseline = 'middle'; ctx.fillText(t.icon, x, y + 1);
  }
  function drawPlayer(x, y, a, p, now, isMe) {
    const c = colorOf(p.id), R = S.PR;
    if (p.fl & 2 && Math.floor(now / 120) % 2) ctx.globalAlpha = .45;
    if (p.fl & 8) { ctx.fillStyle = '#3dffb033'; circle(x - Math.cos(a) * 14, y - Math.sin(a) * 14, R * .9); }
    // لوولەی چەک
    ctx.save(); ctx.translate(x, y); ctx.rotate(a);
    ctx.fillStyle = p.fl & 4 ? '#ffd23f' : '#d8dcff';
    ctx.fillRect(R - 4, -5, 18, 10);
    if (p.fl & 4) { ctx.fillRect(R - 6, -13, 14, 6); ctx.fillRect(R - 6, 7, 14, 6); }
    ctx.restore();
    // لاشە
    const g = ctx.createRadialGradient(x - 6, y - 6, 3, x, y, R);
    g.addColorStop(0, '#ffffff'); g.addColorStop(.4, c); g.addColorStop(1, c + '99');
    ctx.fillStyle = g; ctx.shadowColor = c; ctx.shadowBlur = isMe ? 26 : 16; circle(x, y, R); ctx.shadowBlur = 0;
    // چاوەکان بەرەو ئاراستەی نیشانە
    const ex = Math.cos(a), ey = Math.sin(a), px = -ey, py = ex;
    for (const s of [-1, 1]) {
      const cx = x + ex * 6 + px * 6 * s, cy = y + ey * 6 + py * 6 * s;
      ctx.fillStyle = '#fff'; circle(cx, cy, 4.6); ctx.fillStyle = '#05060f'; circle(cx + ex * 1.8, cy + ey * 1.8, 2.3);
    }
    ctx.globalAlpha = 1;
    if (p.fl & 2) { ctx.strokeStyle = '#ffffffaa'; ctx.lineWidth = 2; ctx.beginPath(); ctx.arc(x, y, R + 6, 0, Math.PI * 2); ctx.stroke(); }
    // ناو و تەندروستی
    ctx.textAlign = 'center'; ctx.textBaseline = 'middle';
    ctx.font = 'bold 13px Tahoma, sans-serif'; ctx.fillStyle = c; ctx.fillText(nameOf(p.id), x, y - R - 22);
    ctx.fillStyle = '#00000088'; ctx.fillRect(x - 20, y - R - 12, 40, 5);
    ctx.fillStyle = p.hp > 50 ? '#3dff7a' : p.hp > 25 ? '#ffd23f' : '#ff4d6d'; ctx.fillRect(x - 20, y - R - 12, 40 * p.hp / S.HP, 5);
    const em = emos.get(p.id);
    if (em) {
      const age = (now - em.t) / 1000;
      if (age > 2.5) emos.delete(p.id);
      else { ctx.globalAlpha = Math.min(1, (2.5 - age) * 2); ctx.font = Math.round(34 + Math.min(age, .15) * 60) + 'px sans-serif'; ctx.fillStyle = '#fff'; ctx.fillText(em.e, x, y - R - 50 - Math.sin(age * 6) * 3); ctx.globalAlpha = 1; }
    }
  }
  function drawHud(st, mine, now, dt) {
    const W = innerWidth, H = innerHeight;
    ctx.textBaseline = 'middle';
    // کات
    const tl = st.tl, mm = Math.floor(tl / 60), ss = tl % 60;
    ctx.font = 'bold 20px Tahoma, sans-serif'; ctx.textAlign = 'center';
    ctx.fillStyle = '#05060fbb'; rr(W / 2 - 50, 10, 100, 32, 16); ctx.fill();
    ctx.fillStyle = tl <= 30 ? '#ff4d6d' : '#fff'; ctx.fillText('⏱ ' + KU(mm) + ':' + KU(String(ss).padStart(2, '0')), W / 2, 27);
    // لیستی خاڵەکان (سەرەوەی ڕاست)
    const list = [...roster.entries()].sort((a, b) => b[1].score - a[1].score || a[1].deaths - b[1].deaths);
    const top = list.slice(0, 5); const myRank = list.findIndex(e => e[0] === myId);
    if (myRank >= 5) top.push(list[myRank]);
    const narrow = W < 640, ly = narrow ? 52 : 10;
    ctx.fillStyle = '#05060f99'; rr(W - 190, ly, 180, 14 + top.length * 22, 12); ctx.fill();
    ctx.font = 'bold 13px Tahoma, sans-serif';
    top.forEach(([id, r], i) => {
      const y = ly + 18 + i * 22, rank = list.findIndex(e => e[0] === id) + 1;
      ctx.fillStyle = r.color; ctx.textAlign = 'right'; ctx.fillText((id === myId ? '➤ ' : '') + KU(rank) + '. ' + r.name, W - 20, y);
      ctx.textAlign = 'left'; ctx.fillStyle = '#fff'; ctx.fillText('🎯' + KU(r.score), W - 182, y);
    });
    // هەواڵی کوشتن (سەرەوەی چەپ)
    ctx.font = 'bold 13px Tahoma, sans-serif'; ctx.textAlign = 'left';
    let fy = W < 640 ? 64 + (Math.min(roster.size, 5) + 1) * 22 + 14 : 22;
    for (let i = feed.length - 1; i >= 0; i--) {
      const f = feed[i], age = (now - f.t) / 1000; if (age > 6) { feed.splice(i, 1); continue; }
      ctx.globalAlpha = Math.min(1, (6 - age) * 2);
      const w = Math.min(ctx.measureText(f.txt).width + 16, W < 640 ? W - 20 : W / 2 - 70);
      ctx.fillStyle = f.me ? '#ff2bd655' : '#05060f99'; rr(10, fy - 12, w, 24, 10); ctx.fill();
      ctx.fillStyle = '#fff'; ctx.save(); ctx.beginPath(); ctx.rect(10, fy - 12, w, 24); ctx.clip(); ctx.direction = 'rtl'; ctx.textAlign = 'right'; ctx.fillText(f.txt, 10 + w - 8, fy); ctx.restore();
      fy += 28;
    }
    ctx.globalAlpha = 1;
    // تەندروستی خۆم
    if (mine && meAlive) {
      const bw = Math.min(260, W * .5), bx = W / 2 - bw / 2, by = H - 92;
      ctx.fillStyle = '#05060fbb'; rr(bx - 4, by - 4, bw + 8, 20, 10); ctx.fill();
      ctx.fillStyle = mine.hp > 50 ? '#3dff7a' : mine.hp > 25 ? '#ffd23f' : '#ff4d6d'; rr(bx, by, bw * mine.hp / S.HP, 12, 6); ctx.fill();
      let fx = '';
      if (myFlags & 4) fx += ' 🔱'; if (myFlags & 8) fx += ' ⚡'; if (myFlags & 2) fx += ' 🛡️';
      if (fx) { ctx.font = '18px sans-serif'; ctx.textAlign = 'center'; ctx.fillStyle = '#fff'; ctx.fillText(fx, W / 2, by - 16); }
    }
    // مردن
    if (mine && !meAlive && st.ph === 0) {
      ctx.fillStyle = '#05060f88'; ctx.fillRect(0, 0, W, H);
      ctx.textAlign = 'center'; ctx.fillStyle = '#ff4d6d'; ctx.font = 'bold 30px Tahoma, sans-serif';
      ctx.fillText('😵 کوژرایت!', W / 2, H / 2 - 40);
      ctx.fillStyle = '#fff'; ctx.font = 'bold 18px Tahoma, sans-serif';
      if (deadBy) ctx.fillText('لەلایەن ' + deadBy, W / 2, H / 2);
      ctx.fillText('گەڕانەوە لە ' + KU(Math.max(1, mine.rs)) + ' چرکە...', W / 2, H / 2 + 34);
    }
    // جۆیستیکەکان
    for (const k of ['L', 'R']) {
      const s = sticks[k]; if (!s) continue;
      ctx.strokeStyle = k === 'L' ? '#00e5ff88' : '#ff2bd688'; ctx.lineWidth = 3;
      ctx.beginPath(); ctx.arc(s.ox, s.oy, STICK_R, 0, Math.PI * 2); ctx.stroke();
      ctx.fillStyle = k === 'L' ? '#00e5ff55' : '#ff2bd655'; circle(s.x, s.y, 26);
    }
    if (!sticks.L && !sticks.R && !mouse.used && 'ontouchstart' in window && meAlive) {
      ctx.globalAlpha = .35; ctx.font = 'bold 14px Tahoma, sans-serif'; ctx.textAlign = 'center'; ctx.fillStyle = '#fff';
      ctx.fillText('🕹️ جووڵە', W * .25, H - 40); ctx.fillText('🎯 تەقە', W * .75, H - 40); ctx.globalAlpha = 1;
    }
    // ئاگادارکردنەوە
    if (banner) {
      banner.t -= dt;
      ctx.globalAlpha = Math.min(1, banner.t); ctx.textAlign = 'center'; ctx.font = 'bold 26px Tahoma, sans-serif';
      ctx.fillStyle = banner.c; ctx.shadowColor = banner.c; ctx.shadowBlur = 20; ctx.fillText(banner.txt, W / 2, H * .28);
      ctx.shadowBlur = 0; ctx.globalAlpha = 1;
      if (banner.t <= 0) banner = null;
    }
  }
  function rr(x, y, w, h, r) {
    r = Math.max(0, Math.min(r, w / 2, h / 2));
    ctx.beginPath(); ctx.moveTo(x + r, y); ctx.arcTo(x + w, y, x + w, y + h, r); ctx.arcTo(x + w, y + h, x, y + h, r);
    ctx.arcTo(x, y + h, x, y, r); ctx.arcTo(x, y, x + w, y, r); ctx.closePath();
  }
  requestAnimationFrame(frame);
})();

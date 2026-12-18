// =====================================================================
//  یاری: ژوورەکان، یاریزانان، تەقە، هێزەکان و بۆتەکان
//  هەموو بڕیارێک لێرە دەدرێت (سێرڤەر ئاغایە)، بۆیە کەس ناتوانێت فێڵ بکات.
// =====================================================================
'use strict';
const S = require('../public/shared.js');

const DT = 1 / S.TICK_HZ;
const BOT_NAMES = ['🤖 بۆتی تووڕە', '🐔 مریشکە', '🍕 کاکە پیتزا', '😴 نینجای خەواڵوو', '🥔 پەتاتە', '🦆 مراوی شێت', '🧦 گۆرەوی'];
const rnd = (a, b) => a + Math.random() * (b - a);
const pick = a => a[Math.random() * a.length | 0];

function cleanName(n) {
  n = String(n || '').replace(/[\u0000-\u001f<>]/g, '').trim().slice(0, 16);
  return n || 'یاریزان';
}

class Room {
  constructor(id) {
    this.id = id;
    this.players = new Map();
    this.bullets = [];
    this.items = S.itemSpots.map((s, i) => ({ id: i, x: s[0], y: s[1], k: null, at: rnd(1, 6) }));
    this.time = 0; this.tick = 0; this.nextId = 1; this.nextBullet = 1;
    this.phase = 'play'; this.timeLeft = S.ROUND; this.pauseLeft = 0;
    this.events = []; this.rosterDirty = true;
    this.timer = setInterval(() => this.step(), 1000 / S.TICK_HZ);
  }
  get humans() { let n = 0; for (const p of this.players.values()) if (!p.bot) n++; return n; }
  destroy() { clearInterval(this.timer); }

  // ---------------- یاریزانان ----------------
  addPlayer(opts) {
    const p = {
      id: this.nextId++, name: cleanName(opts.name), color: S.COLORS.includes(opts.color) ? opts.color : pick(S.COLORS),
      bot: !!opts.bot, ws: opts.ws || null, x: 0, y: 0, a: 0, hp: S.HP, alive: false, respawnAt: 0, protect: 0, cd: 0,
      tri: 0, spd: 0, score: 0, deaths: 0, streak: 0, q: [], last: { mx: 0, my: 0, a: 0, f: 0 }, ack: 0, emoAt: 0, ai: {},
    };
    // ئەگەر ڕەنگەکە گیرابوو، ڕەنگێکی بەتاڵ هەڵدەبژێرین
    const used = new Set([...this.players.values()].map(o => o.color));
    if (used.has(p.color)) { const free = S.COLORS.filter(c => !used.has(c)); if (free.length) p.color = pick(free); }
    this.players.set(p.id, p);
    this.spawn(p);
    this.rosterDirty = true;
    this.fillBots();
    return p;
  }
  removePlayer(p) {
    this.players.delete(p.id);
    this.rosterDirty = true;
    this.fillBots();
  }
  // کاتێک کەس کەمە، بۆت زیاد دەکات؛ کاتێک خەڵک هات، بۆتەکان دەڕۆن
  fillBots() {
    const humans = this.humans;
    const bots = [...this.players.values()].filter(p => p.bot);
    const want = humans === 0 ? 0 : Math.max(0, S.BOT_FILL - humans);
    for (let i = bots.length; i < want; i++) {
      const used = new Set(bots.map(b => b.name));
      const name = BOT_NAMES.find(n => !used.has(n)) || '🤖 بۆت';
      bots.push(this.addPlayerRaw({ name, bot: true }));
    }
    while (bots.length > want) { const b = bots.pop(); this.players.delete(b.id); this.rosterDirty = true; }
  }
  addPlayerRaw(o) {
    // وەک addPlayer بەڵام بێ fillBots، بۆ ئەوەی نەچێتە ناو خولێکی بێکۆتا
    const save = this.fillBots; this.fillBots = () => {};
    const p = this.addPlayer(o); this.fillBots = save; return p;
  }
  spawn(p) {
    let best = null, bd = -1;
    for (let t = 0; t < 25; t++) {
      const x = rnd(60, S.W - 60), y = rnd(60, S.H - 60);
      if (S.pointInWall(x, y, S.PR + 8)) continue;
      let md = 1e9;
      for (const o of this.players.values()) if (o !== p && o.alive) md = Math.min(md, Math.hypot(o.x - x, o.y - y));
      if (md > bd) { bd = md; best = [x, y]; }
    }
    if (!best) best = [S.W / 2, 120];
    p.x = best[0]; p.y = best[1]; p.hp = S.HP; p.alive = true; p.protect = S.PROTECT; p.tri = 0; p.spd = 0; p.q = []; p.cd = .3;
    this.events.push(['sp', p.id]);
  }

  // ---------------- نامەکانی یاریزان ----------------
  handle(p, m) {
    if (m.t === 'i') {
      const inp = { s: m.s | 0, mx: S.clamp(+m.mx || 0, -1, 1), my: S.clamp(+m.my || 0, -1, 1), a: +m.a || 0, f: m.f ? 1 : 0 };
      if (!Number.isFinite(inp.a)) inp.a = 0;
      p.q.push(inp);
      if (p.q.length > 6) p.q.splice(0, p.q.length - 6);
    } else if (m.t === 'emo') {
      if (!S.EMOS.includes(m.e) || this.time - p.emoAt < .8) return;
      p.emoAt = this.time;
      this.broadcast(JSON.stringify({ t: 'emo', id: p.id, e: m.e }));
    }
  }

  // ---------------- خولی یاری ----------------
  step() {
    this.time += DT; this.tick++;
    if (this.phase === 'pause') {
      this.pauseLeft -= DT;
      if (this.pauseLeft <= 0) this.newRound();
    } else {
      this.timeLeft -= DT;
      if (this.timeLeft <= 0) this.endRound();
    }
    for (const p of this.players.values()) {
      if (!p.alive) { if (this.time >= p.respawnAt && this.phase === 'play') this.spawn(p); continue; }
      let inp;
      if (p.bot) inp = this.botThink(p);
      else if (p.q.length) { inp = p.q.shift(); p.ack = inp.s; p.last = inp; }
      else inp = { mx: p.last.mx, my: p.last.my, a: p.last.a, f: p.last.f };
      S.move(p, inp.mx, inp.my, DT, p.spd > 0 ? 1.5 : 1);
      p.a = inp.a;
      p.cd -= DT; if (p.protect > 0) p.protect -= DT; if (p.tri > 0) p.tri -= DT; if (p.spd > 0) p.spd -= DT;
      if (inp.f && p.cd <= 0 && this.phase === 'play') this.fire(p);
    }
    this.moveBullets();
    this.updateItems();
    if (this.tick % S.SNAP_EVERY === 0) this.sendSnapshot();
    if (this.rosterDirty) this.sendRoster();
  }
  fire(p) {
    p.cd = S.FIRE_CD * (p.bot ? 1.8 : 1);
    if (p.protect > 0) p.protect = 0; // کە تەقەت کرد، پاراستنەکەت لادەچێت
    const angs = p.tri > 0 ? [p.a - .17, p.a, p.a + .17] : [p.a];
    for (const a of angs) {
      const c = Math.cos(a), s = Math.sin(a);
      this.bullets.push({ id: this.nextBullet++, o: p.id, x: p.x + c * (S.PR + 6), y: p.y + s * (S.PR + 6), vx: c * S.BULLET_SPEED, vy: s * S.BULLET_SPEED, life: S.BULLET_LIFE });
    }
    if (this.nextBullet > 60000) this.nextBullet = 1;
  }
  moveBullets() {
    const out = [];
    for (const b of this.bullets) {
      b.x += b.vx * DT; b.y += b.vy * DT; b.life -= DT;
      if (b.life <= 0) continue;
      if (b.x < 0 || b.y < 0 || b.x > S.W || b.y > S.H || S.pointInWall(b.x, b.y)) { this.events.push(['w', b.x | 0, b.y | 0]); continue; }
      let hit = null;
      for (const p of this.players.values()) {
        if (!p.alive || p.id === b.o) continue;
        if (Math.hypot(p.x - b.x, p.y - b.y) < S.PR + S.BULLET_R) { hit = p; break; }
      }
      if (!hit) { out.push(b); continue; }
      if (hit.protect > 0) { this.events.push(['w', b.x | 0, b.y | 0]); continue; }
      hit.hp -= S.DMG;
      this.events.push(['h', hit.id, b.x | 0, b.y | 0]);
      if (hit.hp <= 0) this.kill(this.players.get(b.o), hit);
    }
    this.bullets = out;
  }
  kill(k, v) {
    v.alive = false; v.hp = 0; v.respawnAt = this.time + S.RESPAWN; v.deaths++; v.streak = 0; v.q = [];
    if (k) { k.score++; k.streak++; }
    this.events.push(['k', k ? k.id : 0, v.id, Math.random() * 1000 | 0, v.x | 0, v.y | 0]);
    if (k && (k.streak === 3 || k.streak === 5 || k.streak === 8)) this.events.push(['ks', k.id, k.streak]);
    this.rosterDirty = true;
  }
  updateItems() {
    const keys = Object.keys(S.ITEMS);
    for (const it of this.items) {
      if (!it.k) { it.at -= DT; if (it.at <= 0) it.k = pick(keys); continue; }
      for (const p of this.players.values()) {
        if (!p.alive || Math.hypot(p.x - it.x, p.y - it.y) > S.PR + 16) continue;
        if (it.k === 'hp') { if (p.hp >= S.HP) continue; p.hp = Math.min(S.HP, p.hp + 40); }
        else p[it.k] = S.ITEMS[it.k].dur;
        this.events.push(['p', p.id, it.k, it.x, it.y]);
        it.k = null; it.at = rnd(8, 15);
        break;
      }
    }
  }
  endRound() {
    this.phase = 'pause'; this.pauseLeft = S.ROUND_PAUSE; this.bullets = [];
    const rank = [...this.players.values()].sort((a, b) => b.score - a.score || a.deaths - b.deaths).map(p => [p.id, p.score, p.deaths]);
    this.broadcast(JSON.stringify({ t: 'end', rank }));
  }
  newRound() {
    this.phase = 'play'; this.timeLeft = S.ROUND;
    for (const it of this.items) { it.k = null; it.at = rnd(1, 6); }
    for (const p of this.players.values()) { p.score = 0; p.deaths = 0; p.streak = 0; this.spawn(p); }
    this.events.push(['rs']); this.rosterDirty = true;
  }

  // ---------------- بۆتەکان ----------------
  botThink(p) {
    const ai = p.ai;
    let tgt = null, td = 650;
    for (const o of this.players.values()) {
      if (o === p || !o.alive) continue;
      const d = Math.hypot(o.x - p.x, o.y - p.y);
      if (d < td && !S.segHitsWall(p.x, p.y, o.x, o.y)) { td = d; tgt = o; }
    }
    if (!ai.wx || Math.hypot(ai.wx - p.x, ai.wy - p.y) < 40 || this.time > ai.until) {
      do { ai.wx = rnd(80, S.W - 80); ai.wy = rnd(80, S.H - 80); } while (S.pointInWall(ai.wx, ai.wy, 30));
      ai.until = this.time + rnd(3, 7);
    }
    // کۆکردنەوەی هێز ئەگەر نزیک بوو
    for (const it of this.items) if (it.k && Math.hypot(it.x - p.x, it.y - p.y) < 250 && (it.k !== 'hp' || p.hp < 60)) { ai.wx = it.x; ai.wy = it.y; }
    let mx, my, a = p.a, f = 0;
    if (tgt) {
      const dx = tgt.x - p.x, dy = tgt.y - p.y;
      if (ai.tgt !== tgt.id) { ai.tgt = tgt.id; ai.seen = this.time; }
      a = Math.atan2(dy, dx) + rnd(-.22, .22);
      f = td < 520 && this.time - ai.seen > .45 ? 1 : 0;
      if (!ai.strafe || this.time > ai.strafeT) { ai.strafe = Math.random() < .5 ? 1 : -1; ai.strafeT = this.time + rnd(.6, 1.6); }
      const want = td > 300 ? 1 : td < 170 ? -1 : 0;
      mx = dx / td * want - dy / td * ai.strafe * .8; my = dy / td * want + dx / td * ai.strafe * .8;
      if (p.hp < 30 && Math.random() < .5) { mx = -dx / td; my = -dy / td; }
    } else {
      ai.tgt = 0;
      const dx = ai.wx - p.x, dy = ai.wy - p.y, d = Math.hypot(dx, dy) || 1;
      mx = dx / d; my = dy / d; a = Math.atan2(dy, dx);
    }
    // ئەگەر لە دیوار گیرا، ئاراستە بگۆڕە
    if (ai.px !== undefined && Math.hypot(p.x - ai.px, p.y - ai.py) < 1 && (mx || my)) { ai.until = 0; ai.stuck = (ai.stuck || 0) + 1; }
    else ai.stuck = 0;
    if (ai.stuck > 3) { const t = mx; mx = -my; my = t; }
    ai.px = p.x; ai.py = p.y;
    return { mx, my, a, f };
  }

  // ---------------- ناردن ----------------
  sendSnapshot() {
    const ps = [];
    for (const p of this.players.values()) {
      const fl = (p.alive ? 1 : 0) | (p.protect > 0 ? 2 : 0) | (p.tri > 0 ? 4 : 0) | (p.spd > 0 ? 8 : 0);
      ps.push([p.id, Math.round(p.x), Math.round(p.y), Math.round(p.a * 100), Math.max(0, p.hp), fl, p.alive ? 0 : Math.max(0, Math.ceil(p.respawnAt - this.time))]);
    }
    const base = JSON.stringify({
      t: 's', tl: Math.max(0, Math.ceil(this.timeLeft)), ph: this.phase === 'play' ? 0 : 1,
      p: ps, b: this.bullets.map(b => [b.id, Math.round(b.x), Math.round(b.y), b.o]),
      it: this.items.filter(i => i.k).map(i => [i.id, i.k, i.x, i.y]), e: this.events,
    });
    this.events = [];
    for (const p of this.players.values()) {
      if (p.ws && p.ws.readyState === 1) p.ws.send('{"ack":' + p.ack + ',' + base.slice(1));
    }
  }
  sendRoster() {
    this.rosterDirty = false;
    const l = [...this.players.values()].map(p => [p.id, p.name, p.color, p.score, p.deaths, p.bot ? 1 : 0]);
    this.broadcast(JSON.stringify({ t: 'r', l }));
  }
  broadcast(str) { for (const p of this.players.values()) if (p.ws && p.ws.readyState === 1) p.ws.send(str); }
}

// ---------------- بەڕێوەبەری ژوورەکان ----------------
class Lobby {
  constructor() { this.rooms = []; this.nextRoom = 1; }
  join(ws, msg) {
    let room = this.rooms.find(r => r.humans < S.MAX_HUMANS);
    if (!room) { room = new Room(this.nextRoom++); this.rooms.push(room); }
    const p = room.addPlayer({ ws, name: msg.name, color: msg.color });
    p.room = room;
    ws.send(JSON.stringify({ t: 'welcome', id: p.id, room: room.id }));
    return p;
  }
  leave(p) {
    const r = p.room; if (!r) return;
    r.removePlayer(p);
    if (r.humans === 0) { r.destroy(); this.rooms = this.rooms.filter(x => x !== r); }
  }
  stats() { return { rooms: this.rooms.length, players: this.rooms.reduce((n, r) => n + r.humans, 0) }; }
}

module.exports = { Lobby, Room };

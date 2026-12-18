// هۆکی نیۆن - سێرڤەری یاری دوونەفەری لەسەر تۆڕی ناوخۆیی (LAN)
// هیچ پاکێجێکی دەرەکی پێویست نییە: تەنها Node.js
// بەکارهێنان:  node server.js   (یان PORT=8080 node server.js)

const http = require('http');
const fs = require('fs');
const path = require('path');
const crypto = require('crypto');
const os = require('os');

const PORT = Number(process.env.PORT) || 3000;

// ---------- یاسا و ئەندازەکانی یاری ----------
const W = 400, H = 700;      // قەبارەی مەیدان
const PR = 30;               // نیوەتیرەی دەستەک (paddle)
const BR = 18;               // نیوەتیرەی تۆپ (puck)
const GOAL = 150;            // پانی گۆڵ
const MAXV = 24;             // خێرایی زۆرینەی تۆپ (لە هەر تیکێکدا)
const MAXPAD = 45;           // زۆرترین جووڵەی دەستەک لە هەر تیکێکدا
const FRICTION = 0.996;
const WIN = 7;               // یەکەم کەس بگاتە ٧ دەیبەتەوە
const SUB = 4;               // هەنگاوی ناوەکی بۆ ڕێگری لە تێپەڕینی تۆپ

// ---------- HTTP ----------
const server = http.createServer((req, res) => {
  const url = req.url.split('?')[0];
  if (url === '/' || url === '/index.html') {
    fs.readFile(path.join(__dirname, 'public', 'index.html'), (err, data) => {
      if (err) { res.writeHead(500); return res.end('index.html not found'); }
      res.writeHead(200, { 'Content-Type': 'text/html; charset=utf-8', 'Cache-Control': 'no-cache' });
      res.end(data);
    });
  } else {
    res.writeHead(404); res.end('404');
  }
});

// ---------- WebSocket (بێ پاکێج) ----------
const clients = new Set();

function frame(data, op = 1) {
  const len = data.length;
  let head;
  if (len < 126) head = Buffer.from([0x80 | op, len]);
  else if (len < 65536) { head = Buffer.alloc(4); head[0] = 0x80 | op; head[1] = 126; head.writeUInt16BE(len, 2); }
  else { head = Buffer.alloc(10); head[0] = 0x80 | op; head[1] = 127; head.writeBigUInt64BE(BigInt(len), 2); }
  return Buffer.concat([head, data]);
}

server.on('upgrade', (req, socket) => {
  const key = req.headers['sec-websocket-key'];
  if (!key || (req.headers.upgrade || '').toLowerCase() !== 'websocket') { socket.destroy(); return; }
  const accept = crypto.createHash('sha1').update(key + '258EAFA5-E914-47DA-95CA-C5AB0DC85B11').digest('base64');
  socket.write('HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n' +
    'Sec-WebSocket-Accept: ' + accept + '\r\n\r\n');
  socket.setNoDelay(true);

  const c = {
    socket, buf: Buffer.alloc(0), slot: -1, joined: false, name: '',
    send(obj) {
      if (!socket.writable || socket.writableLength > 256 * 1024) return;
      socket.write(frame(Buffer.from(JSON.stringify(obj))));
    }
  };
  clients.add(c);

  socket.on('data', d => { c.buf = Buffer.concat([c.buf, d]); parse(c); });
  socket.on('close', () => leave(c));
  socket.on('end', () => leave(c));
  socket.on('error', () => leave(c));
});

function parse(c) {
  while (c.buf.length >= 2) {
    const op = c.buf[0] & 0x0f;
    const masked = c.buf[1] & 0x80;
    let len = c.buf[1] & 0x7f, off = 2;
    if (len === 126) { if (c.buf.length < 4) return; len = c.buf.readUInt16BE(2); off = 4; }
    else if (len === 127) { if (c.buf.length < 10) return; len = Number(c.buf.readBigUInt64BE(2)); off = 10; }
    if (len > 1 << 20) { c.socket.destroy(); return; }
    const maskOff = off;
    if (masked) off += 4;
    if (c.buf.length < off + len) return;
    let payload = Buffer.from(c.buf.subarray(off, off + len));
    if (masked) for (let i = 0; i < payload.length; i++) payload[i] ^= c.buf[maskOff + (i & 3)];
    c.buf = c.buf.subarray(off + len);
    if (op === 8) { try { c.socket.end(frame(Buffer.alloc(0), 8)); } catch (e) {} leave(c); return; }
    if (op === 9) { c.socket.write(frame(payload, 0xA)); continue; }
    if (op === 1) { let m; try { m = JSON.parse(payload.toString()); } catch (e) { continue; } onMsg(c, m); }
  }
}

function broadcast(obj) {
  const f = frame(Buffer.from(JSON.stringify(obj)));
  for (const c of clients) if (c.socket.writable && c.socket.writableLength < 256 * 1024) c.socket.write(f);
}

function lanIPs() {
  const out = [];
  for (const list of Object.values(os.networkInterfaces()))
    for (const a of list || []) if (a.family === 'IPv4' && !a.internal) out.push(a.address);
  return out;
}

// ---------- دۆخی یاری ----------
const players = [null, null];          // 0 = خوارەوە (شین)، 1 = سەرەوە (پەمەیی)
let phase = 'wait';                    // wait | countdown | play | goal | over
let timer = 0;
let score = [0, 0];
let rematch = [false, false];
let events = [];
const puck = { x: W / 2, y: H / 2, vx: 0, vy: 0 };
const pads = [
  { x: W / 2, y: H - 90, tx: W / 2, ty: H - 90, vx: 0, vy: 0 },
  { x: W / 2, y: 90, tx: W / 2, ty: 90, vx: 0, vy: 0 },
];

const clamp = (v, a, b) => Math.max(a, Math.min(b, v));

function onMsg(c, m) {
  if (!m || typeof m !== 'object') return;
  if (m.t === 'join' && !c.joined) {
    c.joined = true;
    c.name = String(m.name || '').trim().slice(0, 14) || 'یاریزان';
    const i = players.indexOf(null);
    if (i >= 0) { players[i] = c; c.slot = i; }
    welcome(c);
    if (players[0] && players[1] && phase === 'wait') newMatch();
    lobby();
  } else if (m.t === 'm' && c.slot >= 0) {
    if (Number.isFinite(m.x) && Number.isFinite(m.y)) { pads[c.slot].tx = m.x; pads[c.slot].ty = m.y; }
  } else if (m.t === 'rematch' && c.slot >= 0 && phase === 'over') {
    rematch[c.slot] = true;
    if (rematch[0] && rematch[1]) newMatch();
    lobby();
  }
}

function welcome(c) {
  c.send({ t: 'welcome', slot: c.slot, ips: lanIPs(), port: PORT, W, H, PR, BR, GOAL, WIN });
}

function leave(c) {
  if (!clients.has(c)) return;
  clients.delete(c);
  if (c.slot >= 0 && players[c.slot] === c) {
    const s = c.slot;
    players[s] = null;
    phase = 'wait';
    score = [0, 0];
    rematch = [false, false];
    resetPuck(-1);
    // یەکێک لە بینەرەکان دەبێتە یاریزان
    for (const o of clients) if (o.joined && o.slot < 0) { o.slot = s; players[s] = o; welcome(o); break; }
    if (players[0] && players[1]) newMatch();
  }
  lobby();
}

function lobby() {
  broadcast({
    t: 'lobby', names: players.map(p => p ? p.name : null), rematch, phase,
    spect: [...clients].filter(c => c.joined && c.slot < 0).length,
  });
}

function resetPuck(conceder) {
  puck.x = W / 2; puck.vx = 0; puck.vy = 0;
  puck.y = conceder === 0 ? H * 0.72 : conceder === 1 ? H * 0.28 : H / 2;
}

function newMatch() {
  score = [0, 0];
  rematch = [false, false];
  resetPuck(-1);
  pads.forEach((p, i) => { p.x = p.tx = W / 2; p.y = p.ty = i === 0 ? H - 90 : 90; p.vx = p.vy = 0; });
  phase = 'countdown';
  timer = 180;
}

function goal(scorer) {
  score[scorer]++;
  events.push(['g', scorer]);
  phase = 'goal';
  timer = 100;
  resetPuck(1 - scorer);
}

function capSpeed() {
  const s = Math.hypot(puck.vx, puck.vy);
  if (s > MAXV) { puck.vx *= MAXV / s; puck.vy *= MAXV / s; }
}

function walls() {
  const inMouth = Math.abs(puck.x - W / 2) < GOAL / 2;
  if (puck.x < BR) { puck.x = BR; puck.vx = Math.abs(puck.vx) * 0.92; events.push(['w']); }
  if (puck.x > W - BR) { puck.x = W - BR; puck.vx = -Math.abs(puck.vx) * 0.92; events.push(['w']); }
  if (puck.y < BR) {
    if (inMouth) { if (puck.y < -BR) return goal(0); }
    else { puck.y = BR; puck.vy = Math.abs(puck.vy) * 0.92; events.push(['w']); }
  }
  if (puck.y > H - BR) {
    if (inMouth) { if (puck.y > H + BR) return goal(1); }
    else { puck.y = H - BR; puck.vy = -Math.abs(puck.vy) * 0.92; events.push(['w']); }
  }
}

function collide(p) {
  const dx = puck.x - p.x, dy = puck.y - p.y;
  const d = Math.hypot(dx, dy), min = PR + BR;
  if (d >= min) return;
  let nx, ny;
  if (d < 0.001) { nx = 0; ny = p.y > H / 2 ? -1 : 1; } else { nx = dx / d; ny = dy / d; }
  puck.x = p.x + nx * min;
  puck.y = p.y + ny * min;
  const rvx = puck.vx - p.vx * SUB, rvy = puck.vy - p.vy * SUB;
  const vn = rvx * nx + rvy * ny;
  if (vn < 0) {
    puck.vx -= 1.85 * vn * nx;
    puck.vy -= 1.85 * vn * ny;
    capSpeed();
    if (vn < -1.5) events.push(['h', Math.round(puck.x), Math.round(puck.y), Math.min(1, -vn / MAXV)]);
  }
}

function tick() {
  if (phase === 'countdown') { if (--timer <= 0) phase = 'play'; }
  else if (phase === 'goal') {
    if (--timer <= 0) {
      if (score[0] >= WIN || score[1] >= WIN) { phase = 'over'; lobby(); }
      else phase = 'play';
    }
  }

  const prev = pads.map(p => ({ x: p.x, y: p.y }));
  for (let i = 0; i < 2; i++) {
    const p = pads[i];
    let tx = clamp(p.tx, PR, W - PR);
    let ty = i === 0 ? clamp(p.ty, H / 2, H - PR) : clamp(p.ty, PR, H / 2);
    const dx = tx - p.x, dy = ty - p.y, dist = Math.hypot(dx, dy);
    if (dist > MAXPAD) { tx = p.x + dx * MAXPAD / dist; ty = p.y + dy * MAXPAD / dist; }
    p.nx = tx; p.ny = ty;
  }

  for (let s = 1; s <= SUB; s++) {
    for (let i = 0; i < 2; i++) {
      const p = pads[i];
      const x = prev[i].x + (p.nx - prev[i].x) * s / SUB;
      const y = prev[i].y + (p.ny - prev[i].y) * s / SUB;
      p.vx = x - p.x; p.vy = y - p.y; p.x = x; p.y = y;
    }
    if (phase === 'play') {
      puck.x += puck.vx / SUB;
      puck.y += puck.vy / SUB;
      walls();
      if (phase !== 'play') break;
      collide(pads[0]);
      collide(pads[1]);
    }
  }
  if (phase === 'play') { puck.vx *= FRICTION; puck.vy *= FRICTION; }

  if (clients.size) {
    const r = v => Math.round(v * 10) / 10;
    broadcast({
      t: 's', k: [r(puck.x), r(puck.y), r(pads[0].x), r(pads[0].y), r(pads[1].x), r(pads[1].y)],
      sc: score, ph: phase, tm: timer, ev: events,
    });
  }
  events = [];
}

setInterval(tick, 1000 / 60);

server.listen(PORT, '0.0.0.0', () => {
  console.log('\n  🏒  هۆکی نیۆن ئامادەیە!\n');
  console.log('  لەسەر ئەم کۆمپیوتەرە:  http://localhost:' + PORT);
  for (const ip of lanIPs()) console.log('  بۆ هاوڕێکەت (هەمان وای‌فای):  http://' + ip + ':' + PORT);
  console.log('\n  بۆ ڕاگرتن: Ctrl + C\n');
});

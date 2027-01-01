/* Open rooms: open/<code> {host,name,n,who,t} is kept fresh by the one who made the room, so that anybody can come in with one touch (quick).
   Playing together, up to ten: the phones talk to each other directly (WebRTC: where everybody is, and the voice). Firestore is only the place where they find each other:
   rooms/<code> {host}, rooms/<code>/join/<who> {sdp,name,n} written by the one who comes, rooms/<code>/ans/<who> {sdp,n} by the one who made the room. Once there is one line to him,
   the rest of the introductions go over it. Who may write what: firestore.rules. Everything that arrives from another phone is checked before it is used. */
import {T} from './gfx.js';
import {places} from './rider.js';
import {PUNCH} from './fight.js';
export const MAX=10;
const STUN=[{urls:['stun:stun.l.google.com:19302','stun:stun.cloudflare.com:3478']}],STALE=42e3,BEAT=15e3,/* a phone that says nothing for so long has gone */GONE=2e4,sleep=ms=>new Promise(r=>setTimeout(r,ms)),fail=e=>{throw{net:e}};
const num=(v,d=0)=>Number.isFinite(v)?v:d,clean=s=>String(s||'').replace(/[\u0000-\u001f\u200b-\u200f\u202a-\u202e\u2066-\u2069]/g,'').trim().slice(0,14)||'یاریزان',hex=s=>/^#[0-9a-f]{6}$/i.test(s)?s:'#888888';
export class Net{
  constructor(h){this.h=h;this.p=new Map;this.on=false;this.host=false;this.code='';this.mic=null;this.gen=0;this.v=new T.Vector3;this.Q1=new T.Quaternion;this.Q2=new T.Quaternion}
  get count(){return this.on?1+[...this.p.values()].filter(p=>p.open).length:0}
  list(){return[...this.p.values()].filter(p=>p.open)}
  /* the rounds (js/games.js): the one who made the room has a line to everybody, the others speak only with him */
  all(d){if(this.host)for(const p of this.p.values())if(!p.via)this.send(p,{t:'g',d})}
  up(d){const h=this.p.get(this.hostId);if(h)this.send(h,{t:'g',d})}
  /* ——— coming and going ——— */
  async create(name,pub=false){this.leave();const g=this.gen,C=this.h.cloud,id=await C.id();this.name=clean(name);
    let code='';for(let i=0;i<4&&!code;i++){const c=String(10000+crypto.getRandomValues(new Uint32Array(1))[0]%90000);try{await C.set('rooms/'+c,{host:id,t:Date.now()});code=c}catch(e){if(e.cloud!=='deny'||i===3)throw e}}
    if(g!==this.gen)return;this.me=id;this.code=code;this.host=true;this.on=true;this.seen=new Set;if(pub)try{await this.shout();if(g!==this.gen)return;this.pub=true}catch(e){if(g===this.gen)this.leave();throw e}this.start();this.watch(g)}
  /* the sheet of an open room */
  async shout(){this.shT=Date.now();this.shN=this.count;await this.h.cloud.set('open/'+this.code,{host:this.me,name:this.name,n:this.count,who:[this.name,...this.list().map(p=>p.name)].join('،').slice(0,160),t:this.h.cloud.now()})}
  /* the open rooms of this moment with a place free, the fuller ones first */
  async rooms(){const C=this.h.cloud,id=await C.id(),L=await C.list('open','?pageSize=30&orderBy='+encodeURIComponent('t desc')),now=C.now();return L.filter(q=>now-q.at<STALE&&q.host!==id&&/^\d{5}$/.test(q.id)).map(q=>({code:q.id,n:Math.max(1,Math.min(MAX,num(q.n,1))),name:clean(q.name),who:String(q.who||'').split('،').slice(0,MAX).map(clean)}))}
  /* one touch: into any room with a place free, and if there is none, into a new one which waits for others */
  async quick(name){const at=await this.rooms(),L=at.filter(r=>r.n<MAX).map(r=>[r,Math.random()+(r.n>1?1:0)]).sort((a,b)=>b[1]-a[1]).slice(0,2);for(const[r]of L)try{await this.join(r.code,name,true);if(this.on)return}catch(e){if(!e.net)throw e}await this.create(name,true)}
  /* two who touched at the same moment are each alone in a room: the one with the higher number goes over to the other */
  async meet(g){if(this.p.size||this.h.lock())return false;/* all of them choose the same one, and that one stays where it is */const o=(await this.rooms()).filter(r=>r.n<MAX&&(r.n>1||r.code<this.code)).sort((a,b)=>(b.n>1)-(a.n>1)||(a.code<b.code?-1:1))[0];if(!o||g!==this.gen||this.p.size)return false;const nm=this.name;try{await this.join(o.code,nm,true);if(this.on)this.h.met()}catch(e){if(!this.on)await this.create(nm,true).catch(()=>this.h.change())}return true}
  async watch(g){const C=this.h.cloud;while(g===this.gen){await sleep(3000);if(g!==this.gen)return;if(document.hidden)continue;
    try{if(this.pub&&(this.count!==this.shN||Date.now()-this.shT>BEAT)){await this.shout();if(this.count===1&&await this.meet(g))return}
      /* one who wants to come in and whose answer got lost on the way is answered anew the next time round, and never holds up the others */
      await Promise.all((await C.list('rooms/'+this.code+'/join')).map(async q=>{const key=q.id+'|'+q.n;if(g!==this.gen||this.seen.has(key))return;this.seen.add(key);this.drop(q.id);try{
        if(this.p.size>=MAX-1){await C.set('rooms/'+this.code+'/ans/'+q.id,{sdp:'full',n:q.n});await C.del('rooms/'+this.code+'/join/'+q.id);return}
        const p=this.peer(q.id,q.name),sdp=await this.answer(p,q.sdp);await C.set('rooms/'+this.code+'/ans/'+q.id,{sdp,n:q.n});this.patience(p);await C.del('rooms/'+this.code+'/join/'+q.id).catch(()=>{})}catch(e){this.seen.delete(key);this.drop(q.id);throw e}}))}catch(e){this.h.log('room '+(e.cloud||e))}}}
  async join(code,name,pub=false){this.leave();const g=this.gen,C=this.h.cloud,id=await C.id();this.name=clean(name);code=String(code).replace(/[٠-٩]/g,c=>c.charCodeAt(0)-0x660).replace(/[۰-۹]/g,c=>c.charCodeAt(0)-0x6f0).replace(/\D/g,'');
    if(code.length!==5)fail('noroom');const r=await C.read('rooms/'+code);if(!r)fail('noroom');if(g!==this.gen)return;
    this.me=id;this.code=code;this.host=false;this.hostId=r.host===id?null:r.host;if(!this.hostId)fail('self');
    const p=this.peer(this.hostId,''),n=Date.now();try{const sdp=await this.offer(p);await C.set('rooms/'+code+'/join/'+id,{sdp,name:this.name,n});
      let a=null;for(let i=0;i<(pub?12:22)&&g===this.gen;i++){await sleep(1400);/* a short break in the connection is no reason to give up */let q=null;try{q=await C.read('rooms/'+code+'/ans/'+id)}catch(e){if(e.cloud!=='net')throw e}if(q&&q.n===n){a=q;break}}
      if(g!==this.gen)return;if(!a)fail('noans');if(a.sdp==='full')fail('full');await p.pc.setRemoteDescription({type:'answer',sdp:a.sdp});
      for(let i=0;i<(pub?24:40)&&!p.open&&g===this.gen;i++)await sleep(500);if(g!==this.gen)return;if(!p.open)fail('nat')}catch(e){if(g===this.gen)this.leave();throw e}
    this.pub=pub;this.on=true;this.start();this.h.change()}
  leave(){this.gen++;for(const p of this.p.values())this.send(p,{t:'bye'});for(const id of[...this.p.keys()])this.drop(id,true);if(this.on&&this.host){const C=this.h.cloud,c=this.code;(this.pub?C.del('open/'+c):Promise.resolve()).catch(()=>{}).then(()=>C.del('rooms/'+c)).catch(()=>{})}this.on=this.host=this.pub=false;this.code='';clearInterval(this.iv);this.iv=0;this.micOff();this.h.change()}
  start(){clearInterval(this.iv);this.iv=setInterval(()=>this.tell(),100);this.h.change()}
  /* ——— one line to one player ——— */
  peer(id,name){const pc=new RTCPeerConnection({iceServers:this.h.cloud.cfg.ice||STUN}),p={id,name:clean(name),pc,dc:null,open:false,last:0,a:null,b:null,s:null,S:[],dl:150,v:0,x:0,y:0,z:0,yaw:0,who:null,car:null,el:null,au:null,snd:null,no:new Set,mute:false,bm:null};this.p.set(id,p);p.tg={mate:p,p:null,w:{get x(){return p.x},get y(){return p.y},get z(){return p.z},get st(){return p.s&&p.s.dn?'down':'foot'}}};
    pc.ontrack=e=>{const a=p.au||(p.au=new Audio());a.autoplay=true;a.muted=p.mute;a.srcObject=new MediaStream([e.track]);a.play().catch(()=>{})};
    pc.onconnectionstatechange=()=>{if(pc.connectionState==='failed'||pc.connectionState==='closed')this.lost(p)};return p}
  wire(p,dc){p.dc=dc;dc.onopen=()=>{p.open=true;p.last=performance.now();if(this.host){this.send(p,{t:'hi',name:this.name,peers:this.list().filter(q=>q!==p).map(q=>({id:q.id,name:q.name}))});this.h.join(p.name)}this.h.change()};dc.onclose=()=>this.lost(p);dc.onmessage=e=>{let m;try{m=JSON.parse(e.data)}catch(x){return}if(e.data.length<30000&&m)this.got(p,m)};
    /* where everybody is goes over a second line on which nothing is sent twice: what got lost is old by then and must not hold up the newer news. Older versions do not open it and keep to the first line */
    try{const f=p.pos=p.pc.createDataChannel('pos',{negotiated:true,id:900,ordered:true,maxRetransmits:0});f.onmessage=dc.onmessage}catch(e){}}
  async gathered(pc){if(pc.iceGatheringState==='complete')return;await Promise.race([new Promise(r=>pc.addEventListener('icegatheringstatechange',()=>pc.iceGatheringState==='complete'&&r())),sleep(2500),/* the address seen from outside is there: the rest would only take time */new Promise(r=>pc.addEventListener('icecandidate',e=>{if(e.candidate&&/ typ srflx/.test(e.candidate.candidate))setTimeout(r,500)}))])}
  async offer(p){const tr=p.pc.addTransceiver('audio',{direction:'sendrecv'});p.snd=tr.sender;if(this.mic)await p.snd.replaceTrack(this.mic);this.wire(p,p.pc.createDataChannel('game'));await p.pc.setLocalDescription(await p.pc.createOffer());await this.gathered(p.pc);return p.pc.localDescription.sdp}
  async answer(p,sdp){p.pc.ondatachannel=e=>this.wire(p,e.channel);await p.pc.setRemoteDescription({type:'offer',sdp});const tr=p.pc.getTransceivers()[0];if(tr){tr.direction='sendrecv';p.snd=tr.sender;if(this.mic)await p.snd.replaceTrack(this.mic)}await p.pc.setLocalDescription(await p.pc.createAnswer());await this.gathered(p.pc);return p.pc.localDescription.sdp}
  /* a line that does not open in time is given up */
  patience(p){const g=this.gen;setTimeout(()=>{if(g===this.gen&&this.p.get(p.id)===p&&!p.open)this.drop(p.id)},25000)}
  lost(p,bye){if(this.p.get(p.id)!==p)return;const was=p.open;this.drop(p.id);if(was&&!bye&&!this.host&&p.id===this.hostId){this.again();return}if(was){this.h.gone(p.name);if(!this.host&&p.id===this.hostId)this.h.hostGone()}this.h.change()}
  /* the line to the one who made the room broke off (another mast, the phone was away for a moment): back into the same room, two times */
  async again(){const c=this.code,nm=this.name,pub=this.pub,g0=this.gen;this.h.again(0);for(let i=0;i<2;i++){const g=this.gen;if(i?g!==this.ag:g!==g0)return;try{const j=this.join(c,nm,pub);this.ag=this.gen;await j;if(this.on)this.h.again(1);return}catch(e){if(this.on)return;this.ag=this.gen;if(e&&e.net==='noroom')break;await sleep(2500)}}if(!this.on&&this.gen===this.ag){this.pub=pub;this.h.hostGone()}}
  drop(id,silent){const p=this.p.get(id);if(!p)return;this.p.delete(id);p.open=false;this.hide(p);if(p.el)p.el.remove();if(p.au){p.au.srcObject=null}try{p.dc&&p.dc.close()}catch(e){}try{p.pc.close()}catch(e){}if(!silent)this.h.change()}
  send(p,m){if(p.dc&&p.dc.readyState==='open')try{p.dc.send(JSON.stringify(m))}catch(e){}}
  async got(p,m){p.last=performance.now();const host=!this.host&&p.id===this.hostId;
    if(m.t==='s'){if(m.f)p.fast=true;return this.state(p,m)}
    if(m.t==='bye')return this.lost(p,true);
    if(m.t==='g')return this.h.game(p,m.d);
    if(m.t==='h'){if(this.host&&m.to){const q=this.p.get(m.to);if(q)this.send(q,{...m,to:undefined,from:p.id});return}const q=host&&m.from?this.p.get(m.from):p;if(q)this.h.struck(q,m);return}
    if(m.t==='w'){if(this.host&&m.to){const q=this.p.get(m.to);if(q)this.send(q,{...m,to:undefined,from:p.id});return}const q=host&&m.from?this.p.get(m.from):p;if(q)this.h.world(q,m);return}
    if(m.t==='r'&&host){const q=this.p.get(m.from);if(q&&m.s){q.last=p.last;q.open=true;this.state(q,m.s)}return}
    if(m.t==='hi'&&host){p.name=clean(m.name);this.h.change();for(const q of(m.peers||[]).slice(0,MAX)){if(q.id===this.me||this.p.has(q.id))continue;const n=this.peer(String(q.id),q.name);this.send(p,{t:'sig',to:n.id,name:this.name,sdp:await this.offer(n)});this.patience(n);
        /* no direct line after a while: the one who made the room passes the news on */setTimeout(()=>{if(this.on&&this.p.get(n.id)!==n&&this.p.get(this.hostId)===p){const r=this.p.get(n.id)||this.peer(n.id,n.name);r.open=true;r.via=true;r.last=performance.now();this.send(p,{t:'nolink',id:n.id});this.h.change()}},26000)}return}
    if(m.t==='sig'){if(this.host){const q=this.p.get(m.to);if(q)this.send(q,{...m,from:p.id,to:undefined});return}if(!host)return;const id=String(m.from);
      if(m.sdp&&this.p.size<MAX){this.drop(id,true);const n=this.peer(id,m.name);this.send(p,{t:'sig',to:id,ans:await this.answer(n,m.sdp)});this.patience(n)}
      else if(m.ans){const n=this.p.get(id);if(n)n.pc.setRemoteDescription({type:'answer',sdp:m.ans}).catch(()=>{})}return}
    if(m.t==='nolink'&&this.host){p.no.add(m.id);const q=this.p.get(m.id);if(q)q.no.add(p.id)}}
  /* T: when he was there, by his own clock. The quickest news tells how the two clocks differ, so that a late one does not make him jump */
  state(p,m){const now=performance.now(),T_=num(m.T);let at=now;if(T_){const d=now-T_;if(p.off===undefined||Math.abs(d-p.off)>3000){p.off=d;p.S.length=0;p.lt=0}else p.off=Math.min(d,p.off+.02);p.lt=Math.max(d-p.off,(p.lt||0)*.985);at=T_+p.off;if(p.b&&p.b.T===T_&&p.S.length)return}else p.lt=40;
    const s={at,T:T_,x:num(m.x),y:num(m.y),z:num(m.z),yaw:num(m.yaw),v:Math.min(90,Math.abs(num(m.v))),car:!!m.car,q:Array.isArray(m.q)&&m.q.length===4&&m.q.every(Number.isFinite)?m.q:null,k:this.h.who(m.k),c:this.h.kind(m.c),col:hex(m.col),mic:!!m.mic,si:!!m.si,bi:!!m.bi,pu:PUNCH[m.pu]?m.pu:'',pn:num(m.pn)|0,gu:!!m.gu,dn:Math.max(0,Math.min(2,num(m.dn)|0)),da:Math.max(0,Math.min(9,num(m.da))),rd:!m.car&&typeof m.rd==='string'?m.rd.slice(0,64):'',sn:Math.max(0,Math.min(20,num(m.sn)|0)),wx:Array.isArray(m.wx)&&m.wx.length===6&&m.wx.every(Number.isFinite)?m.wx:null,pg:Math.min(12,num(m.pg)|0),...this.h.look(m)};
    if(p.b&&s.ms&&s.ms!==p.b.ms){const t=this.h.said(s.ms);if(t){p.say=t;p.sayT=now+6000;this.h.heard(p,t)}}if(s.rd&&s.rd===this.me&&(!p.b||p.b.rd!==s.rd))this.h.aboard(p);
    p.a=p.b||s;p.b=s;const L=p.S;if(L.length&&at<=L[L.length-1].at)L.length=0;L.push(s);if(L.length>9)L.shift()}
  /* ten times a second: where I am */
  tell(){if(!this.on)return;const s={t:'s',f:1,...this.h.me(),mic:!!this.mic},now=performance.now();
    for(const p of this.p.values()){if(p.via)continue;/* now and then also over the sure line */const f=p.fast&&p.pos&&p.pos.readyState==='open'&&(this.tn=(this.tn||0)+1)%20;if(f){if(p.pos.bufferedAmount<8e3)try{p.pos.send(JSON.stringify(s))}catch(e){}}else this.send(p,s)}
    if(this.host)for(const p of this.p.values())if(p.no.size)for(const id of p.no){const q=this.p.get(id);if(q&&q.b)this.send(p,{t:'r',from:id,s:{...q.b,at:undefined}})}
    for(const p of[...this.p.values()])if(p.open&&now-p.last>GONE)this.lost(p)}
  /* ——— the voice ——— */
  async micOn(){if(this.mic)return;let s;try{s=await navigator.mediaDevices.getUserMedia({audio:{echoCancellation:true,noiseSuppression:true,autoGainControl:true}})}catch(e){fail('mic')}if(!this.on){s.getTracks().forEach(t=>t.stop());return}
    this.mic=s.getAudioTracks()[0];for(const p of this.p.values())if(p.snd)p.snd.replaceTrack(this.mic).catch(()=>{});this.h.change()}
  micOff(){if(!this.mic)return;for(const p of this.p.values())if(p.snd)p.snd.replaceTrack(null).catch(()=>{});this.mic.stop();this.mic=null;this.h.change()}
  hush(id){const p=this.p.get(id);if(!p)return;p.mute=!p.mute;if(p.au)p.au.muted=p.mute;this.h.change()}
  /* ——— what is seen: called before the people are drawn ——— */
  park(p){if(p.rd){p.rd.stand();p.rd=null}if(p.bk){this.h.unbike(p.bk);p.bk=null}}
  hide(p){this.park(p);if(p.house){p.house.remove();p.house=null}if(p.who){this.h.PP.del(p.who);p.who=null}if(p.car){this.unseat(p.car);this.h.scene.remove(p.car.o);p.car.dispose();p.car=null}}
  /* where he was a moment ago: between two of his news on a smooth curve, a little beyond the last one if the next is late */
  at(p,dt){const L=p.S,n=L.length;if(!n)return false;p.dl+=(140+Math.min(260,p.lt||0)-p.dl)*Math.min(1,dt*2);const t=performance.now()-p.dl;let i=n-1;while(i>0&&L[i].at>t)i--;const a=L[i],b=L[i+1],G=p.g||(p.g=[0,0,0]);
    const vel=(j,c)=>{const q=L[j-1],r=L[j+1];const e=q&&Math.hypot(L[j].x-q.x,L[j].z-q.z)<30?q:L[j],f=r&&Math.hypot(L[j].x-r.x,L[j].z-r.z)<30?r:L[j];return f.at>e.at?(f[c]-e[c])/(f.at-e.at):0};
    if(!b||t<=a.at){const e=b?0:Math.min(250,Math.max(0,t-a.at));p.s=a;p.x=a.x+vel(i,'x')*e;p.y=a.y+vel(i,'y')*e;p.z=a.z+vel(i,'z')*e;p.yaw=a.yaw;p.q=a.q;p.v=a.v;return true}
    const h=b.at-a.at,u=(t-a.at)/h;p.s=b.car===a.car&&b.c===a.c?b:a;const w=b.yaw-a.yaw,q=Math.atan2(Math.sin(w),Math.cos(w));p.yaw=a.yaw+q*u;p.v=a.v+(b.v-a.v)*u;
    if(Math.hypot(b.x-a.x,b.z-a.z)>30){p.x=b.x;p.y=b.y;p.z=b.z}else{const u2=u*u,u3=u2*u,A=2*u3-3*u2+1,B=(u3-2*u2+u)*h,C=3*u2-2*u3,D=(u3-u2)*h;for(const c of['x','y','z'])p[c]=A*a[c]+B*vel(i,c)+C*b[c]+D*vel(i+1,c)}
    if(a.q&&b.q){const r=this.Q1.set(...a.q).normalize().slerp(this.Q2.set(...b.q).normalize(),u);p.q=p.q_||(p.q_=[0,0,0,1]);p.q[0]=r.x;p.q[1]=r.y;p.q[2]=r.z;p.q[3]=r.w}else p.q=b.q||a.q;return true}
  /* first their vehicles: who rides along moves with them */
  move(dt){if(!this.p.size)return;for(const p of this.p.values()){if(!p.open||!this.at(p,dt))continue;const b=p.s;this.moved=true;if(!b.car){if(p.car){this.unseat(p.car);this.h.scene.remove(p.car.o);p.car.dispose();p.car=null}continue}
      if(p.car&&(p.car.kk!==b.c||p.car.cc!==b.col)){this.unseat(p.car);this.h.scene.remove(p.car.o);p.car.dispose();p.car=null}
      if(!p.car){p.car=this.h.car(b.c,b.col);p.car.kk=b.c;p.car.cc=b.col;p.py=null}const c=p.car,o=c.o;/* solid for the one who drives near */this.h.solid(p,dt);o.position.set(p.x,p.y,p.z);this.h.under(c,b.gl);this.h.plate(c,b.pl);if(p.q)o.quaternion.set(...p.q);else o.rotation.set(0,p.yaw,0);
      /* the wheels turn and steer as he moves */const w=p.py===null||dt<=0?0:Math.atan2(Math.sin(p.yaw-p.py),Math.cos(p.yaw-p.py))/dt;p.py=p.yaw;p.st=(p.st||0)+((p.v>.5?Math.max(-.6,Math.min(.6,Math.atan(w*2.7/Math.max(p.v,1.5)))):0)-(p.st||0))*Math.min(1,dt*7);this.h.wheels(c,p.v,p.st,dt)}}
  /* nobody stays bound to a vehicle that goes */
  unseat(c){for(const p of this.p.values())if(p.car===c&&p.bm){p.bm.drop();p.bm=null}for(const p of this.p.values())if(p.rd&&p.rd.car===c)this.park(p)}
  /* the body of a friend; his kind of person is fetched when it is first needed */
  body(p,b){const PP=this.h.PP;if(p.who&&p.who.k!==b.k){this.park(p);PP.del(p.who);p.who=null}if(p.who)return p.who;if(!PP.t[b.k]){if(!this.loading){this.loading=true;PP.load([b.k]).catch(()=>{}).finally(()=>this.loading=false)}return null}p.who=PP.add(b.k,p.x,p.y,p.z,p.yaw);if(p.who&&b.k[0]==='w')p.who.gait=['walkw','jog','run'];return p.who}
  /* his fists: the blow he struck, his guard */
  fists(p,w,b,dt){if(p.pn===undefined)p.pn=b.pn;if(b.pn!==p.pn){p.pn=b.pn;if(b.pu)p.hb={k:b.pu,...PUNCH[b.pu],t:0,T:PUNCH[b.pu].t,l:!!PUNCH[b.pu].l};p.gt=1.6}p.gt=Math.max(0,(p.gt||0)-dt);const g=p.gg=Math.max(0,Math.min(1,(p.gg||0)+(b.gu||p.gt>0?dt*8:-dt*5)));if(!p.hb&&g<=0){if(p.fr){p.fr.clear();p.fr=null}return}
    if(!p.fr||p.fr.p!==w||w.ik[0]!==p.fr.L)p.fr=this.h.rider(w);const S=this.h.soc(),q=p.hb;if(q){q.t+=dt;S.punch(w,w.ik,q,g);if(q.t>q.T)p.hb=null}else S.guard(w,w.ik,g,performance.now()/1e3)}
  /* a blow of mine that landed on him; without a line of our own the one who made the room passes it on */
  strike(p,d){const m={t:'h',...d};if(p.via){const h=this.p.get(this.hostId);if(h)this.send(h,{...m,to:p.id})}else this.send(p,m)}
  /* what is on the streets near him (js/share.js), the same way */
  world(p,d){const m={t:'w',...d};if(p.via){const h=this.p.get(this.hostId);if(h)this.send(h,{...m,to:p.id})}else this.send(p,m)}
  gone(p){this.park(p);if(p.who){this.h.PP.del(p.who);p.who=null}}
  step(dt){if(!this.p.size)return;if(!this.moved)this.move(dt);this.moved=false;const PP=this.h.PP,cp=this.h.cam.position;
    for(const p of this.p.values()){const b=p.s;if(!p.open||!b){if(p.el)p.el.hidden=true;continue}const{x,y,z,yaw}=p;
      /* in a vehicle: his own, or the one of the friend he rides with */const his=!b.car&&b.rd?b.rd===this.me?this.h.mine():(q=>q&&q.car)(this.p.get(b.rd)):null,c=b.car?p.car:his,seat=his?places(his)[b.sn]:null;
      if(b.car||b.rd){if(!c||his&&!seat||Math.hypot(x-cp.x,z-cp.z)>(this.h.low()?22:55))this.gone(p);
        else{const w=this.body(p,b);if(w){if(p.bk)this.park(p);if(!p.rd||p.rd.p!==w||p.rd.car!==c||p.rd.seat!==seat){const from=p.rd||!seat||w.cur==='sit'?0:1;if(p.rd)p.rd.stand();p.rd=this.h.rider(w);from?p.rd.board(c,seat,null,()=>{}):p.rd.sit(c,seat)}p.rd.rot=(p.st||0)*4;p.rd.thr=p.v>1?.4:0;p.rd.steer=p.st||0;p.rd.slow=p.v<1;p.rd.update(dt);this.h.style(w,b)}}}
      else{if(p.rd&&!p.bk)this.park(p);const w=this.body(p,b);if(w){w.x=x;w.y=y;w.z=z;w.yaw=yaw;w.q=null;/* walking backwards */{const f=(p.b.x-p.a.x)*Math.sin(yaw)+(p.b.z-p.a.z)*Math.cos(yaw);if(Math.abs(f)>.03)w.rv=f<0&&b.v<2.3?-1:1}if(b.bi){/* on a bicycle */if(!p.bk){p.bk=this.h.bike();this.h.scene.add(p.bk.o)}const v=b.v*2;p.bk.o.position.set(x,y,z);p.bk.o.rotation.set(0,yaw+Math.PI,0);this.h.roll(p.bk,v*dt,v>.3);p.bk.o.updateMatrixWorld(true);if(!p.rd||p.rd.p!==w)p.rd=this.h.seat(w,p.bk);this.h.feet(p.rd.car.sp,p.bk.a);p.rd.update(dt)}else if(b.si){if(w.cur!=='floor')PP.play(w,'floor',.2)}else if(b.dn){const n=b.dn>1?'upb':'up',a=PP.play(w,n,.18,{t:b.da,sp:0});a.t+=(p.b.da-a.t)*Math.min(1,dt*8)}else PP.go(w,p.v);if(!b.bi)this.fists(p,w,b,dt);if(p.bk&&!b.bi){this.park(p);w.x=x;w.y=y;w.z=z;w.yaw=yaw}this.h.style(w,b)}}
      this.label(p,x,y,z,b)}}
  /* the name over a friend; when he is out of sight it waits at the edge of the screen on his side */
  home(p,h){const c=this.h.cam;if(!h){if(p.house)p.house.hidden=true;return}if(!p.house){p.house=document.createElement('div');this.h.names.append(p.house)}const v=this.v.set(h[0],this.h.ground(h[0],h[1])+6,h[1]).applyMatrix4(c.matrixWorldInverse),near=v.z<0&&-v.z<110;p.house.hidden=!near;if(!near)return;v.applyMatrix4(c.projectionMatrix);const t='🏠 ماڵی '+p.name;if(p.house.textContent!==t)p.house.textContent=t;p.house.style.transform=`translate(${(v.x+1)/2*innerWidth}px,${(1-v.y)/2*innerHeight}px) translate(-50%,-100%)`}
  label(p,x,y,z,b){this.home(p,b.h);/* those in the same vehicle know each other */if(this.h.unseen(p)||this.h.with(p)&&!(p.sayT>performance.now())){if(p.el)p.el.hidden=true;return}const c=this.h.cam,v=this.v.set(x,y+(b.car||b.rd?2.1:2.05),z).applyMatrix4(c.matrixWorldInverse),behind=v.z>0;v.applyMatrix4(c.projectionMatrix);const W=innerWidth,H=innerHeight;
    let sx=(v.x*(behind?-1:1)+1)/2*W,sy=behind?H:(1-v.y)/2*H;sx=Math.max(64,Math.min(W-64,sx));sy=Math.max(56,Math.min(H*.6,sy));if(b.rd)sy-=18*(b.sn+1);
    if(!p.el){p.el=document.createElement('div');this.h.names.append(p.el)}const d=Math.round(Math.hypot(x-c.position.x,z-c.position.z));p.el.hidden=false;const t=(b.mic?'🎤 ':'')+this.h.badge(b.bd)+(b.tm?'['+b.tm+'] ':'')+p.name+(p.sayT>performance.now()?': '+p.say:d>25?' · '+d+' م':'');if(p.el.textContent!==t)p.el.textContent=t;p.el.style.transform=`translate(${sx}px,${sy}px) translate(-50%,-100%)`}
}

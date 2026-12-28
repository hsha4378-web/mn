/* Open rooms: open/<code> {host,name,n,who,t} is kept fresh by the one who made the room, so that anybody can come in with one touch (quick).
   Playing together, up to ten: the phones talk to each other directly (WebRTC: where everybody is, and the voice). Firestore is only the place where they find each other:
   rooms/<code> {host}, rooms/<code>/join/<who> {sdp,name,n} written by the one who comes, rooms/<code>/ans/<who> {sdp,n} by the one who made the room. Once there is one line to him,
   the rest of the introductions go over it. Who may write what: firestore.rules. Everything that arrives from another phone is checked before it is used. */
import {T} from './gfx.js';
export const MAX=10;
const STUN=[{urls:['stun:stun.l.google.com:19302','stun:stun1.l.google.com:19302']}],STALE=42e3,BEAT=15e3,sleep=ms=>new Promise(r=>setTimeout(r,ms)),fail=e=>{throw{net:e}};
const num=(v,d=0)=>Number.isFinite(v)?v:d,clean=s=>String(s||'').replace(/[\u0000-\u001f\u200b-\u200f\u202a-\u202e\u2066-\u2069]/g,'').trim().slice(0,14)||'یاریزان',hex=s=>/^#[0-9a-f]{6}$/i.test(s)?s:'#888888';
export class Net{
  constructor(h){this.h=h;this.p=new Map;this.on=false;this.host=false;this.code='';this.mic=null;this.gen=0;this.v=new T.Vector3}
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
  async watch(g){const C=this.h.cloud;while(g===this.gen){await sleep(4000);if(g!==this.gen)return;if(document.hidden)continue;
    try{if(this.pub&&(this.count!==this.shN||Date.now()-this.shT>BEAT)){await this.shout();if(this.count===1&&await this.meet(g))return}
      for(const q of await C.list('rooms/'+this.code+'/join')){if(g!==this.gen)return;const key=q.id+'|'+q.n;if(this.seen.has(key))continue;this.seen.add(key);this.drop(q.id);
      if(this.p.size>=MAX-1){await C.set('rooms/'+this.code+'/ans/'+q.id,{sdp:'full',n:q.n});await C.del('rooms/'+this.code+'/join/'+q.id);continue}
      const p=this.peer(q.id,q.name),sdp=await this.answer(p,q.sdp);await C.set('rooms/'+this.code+'/ans/'+q.id,{sdp,n:q.n});await C.del('rooms/'+this.code+'/join/'+q.id);this.patience(p)}}catch(e){this.h.log('room '+(e.cloud||e))}}}
  async join(code,name,pub=false){this.leave();const g=this.gen,C=this.h.cloud,id=await C.id();this.name=clean(name);code=String(code).replace(/[٠-٩]/g,c=>c.charCodeAt(0)-0x660).replace(/[۰-۹]/g,c=>c.charCodeAt(0)-0x6f0).replace(/\D/g,'');
    if(code.length!==5)fail('noroom');const r=await C.read('rooms/'+code);if(!r)fail('noroom');if(g!==this.gen)return;
    this.me=id;this.code=code;this.host=false;this.hostId=r.host===id?null:r.host;if(!this.hostId)fail('self');
    const p=this.peer(this.hostId,''),n=Date.now();try{const sdp=await this.offer(p);await C.set('rooms/'+code+'/join/'+id,{sdp,name:this.name,n});
      let a=null;for(let i=0;i<(pub?6:15)&&g===this.gen;i++){await sleep(2000);const q=await C.read('rooms/'+code+'/ans/'+id);if(q&&q.n===n){a=q;break}}
      if(g!==this.gen)return;if(!a)fail('noans');if(a.sdp==='full')fail('full');await p.pc.setRemoteDescription({type:'answer',sdp:a.sdp});
      for(let i=0;i<(pub?20:40)&&!p.open&&g===this.gen;i++)await sleep(500);if(g!==this.gen)return;if(!p.open)fail('nat')}catch(e){if(g===this.gen)this.leave();throw e}
    this.pub=pub;this.on=true;this.start();this.h.change()}
  leave(){this.gen++;for(const id of[...this.p.keys()])this.drop(id,true);if(this.on&&this.host){const C=this.h.cloud,c=this.code;(this.pub?C.del('open/'+c):Promise.resolve()).catch(()=>{}).then(()=>C.del('rooms/'+c)).catch(()=>{})}this.on=this.host=this.pub=false;this.code='';clearInterval(this.iv);this.iv=0;this.micOff();this.h.change()}
  start(){clearInterval(this.iv);this.iv=setInterval(()=>this.tell(),100);this.h.change()}
  /* ——— one line to one player ——— */
  peer(id,name){const pc=new RTCPeerConnection({iceServers:this.h.cloud.cfg.ice||STUN}),p={id,name:clean(name),pc,dc:null,open:false,last:0,a:null,b:null,who:null,car:null,el:null,au:null,snd:null,no:new Set,mute:false};this.p.set(id,p);
    pc.ontrack=e=>{const a=p.au||(p.au=new Audio());a.autoplay=true;a.muted=p.mute;a.srcObject=new MediaStream([e.track]);a.play().catch(()=>{})};
    pc.onconnectionstatechange=()=>{if(pc.connectionState==='failed'||pc.connectionState==='closed')this.lost(p)};return p}
  wire(p,dc){p.dc=dc;dc.onopen=()=>{p.open=true;p.last=performance.now();if(this.host){this.send(p,{t:'hi',name:this.name,peers:this.list().filter(q=>q!==p).map(q=>({id:q.id,name:q.name}))});this.h.join(p.name)}this.h.change()};dc.onclose=()=>this.lost(p);dc.onmessage=e=>{let m;try{m=JSON.parse(e.data)}catch(x){return}if(e.data.length<30000&&m)this.got(p,m)}}
  async gathered(pc){if(pc.iceGatheringState==='complete')return;await Promise.race([new Promise(r=>pc.addEventListener('icegatheringstatechange',()=>pc.iceGatheringState==='complete'&&r())),sleep(2500)])}
  async offer(p){const tr=p.pc.addTransceiver('audio',{direction:'sendrecv'});p.snd=tr.sender;if(this.mic)await p.snd.replaceTrack(this.mic);this.wire(p,p.pc.createDataChannel('game'));await p.pc.setLocalDescription(await p.pc.createOffer());await this.gathered(p.pc);return p.pc.localDescription.sdp}
  async answer(p,sdp){p.pc.ondatachannel=e=>this.wire(p,e.channel);await p.pc.setRemoteDescription({type:'offer',sdp});const tr=p.pc.getTransceivers()[0];if(tr){tr.direction='sendrecv';p.snd=tr.sender;if(this.mic)await p.snd.replaceTrack(this.mic)}await p.pc.setLocalDescription(await p.pc.createAnswer());await this.gathered(p.pc);return p.pc.localDescription.sdp}
  /* a line that does not open in time is given up */
  patience(p){const g=this.gen;setTimeout(()=>{if(g===this.gen&&this.p.get(p.id)===p&&!p.open)this.drop(p.id)},25000)}
  lost(p){if(this.p.get(p.id)!==p)return;const was=p.open;this.drop(p.id);if(was){this.h.gone(p.name);if(!this.host&&p.id===this.hostId)this.h.hostGone()}this.h.change()}
  drop(id,silent){const p=this.p.get(id);if(!p)return;this.p.delete(id);p.open=false;this.hide(p);if(p.el)p.el.remove();if(p.au){p.au.srcObject=null}try{p.dc&&p.dc.close()}catch(e){}try{p.pc.close()}catch(e){}if(!silent)this.h.change()}
  send(p,m){if(p.dc&&p.dc.readyState==='open')try{p.dc.send(JSON.stringify(m))}catch(e){}}
  async got(p,m){p.last=performance.now();const host=!this.host&&p.id===this.hostId;
    if(m.t==='s')return this.state(p,m);
    if(m.t==='g')return this.h.game(p,m.d);
    if(m.t==='r'&&host){const q=this.p.get(m.from);if(q&&m.s){q.last=p.last;q.open=true;this.state(q,m.s)}return}
    if(m.t==='hi'&&host){p.name=clean(m.name);this.h.change();for(const q of(m.peers||[]).slice(0,MAX)){if(q.id===this.me||this.p.has(q.id))continue;const n=this.peer(String(q.id),q.name);this.send(p,{t:'sig',to:n.id,name:this.name,sdp:await this.offer(n)});this.patience(n);
        /* no direct line after a while: the one who made the room passes the news on */setTimeout(()=>{if(this.on&&this.p.get(n.id)!==n&&this.p.get(this.hostId)===p){const r=this.p.get(n.id)||this.peer(n.id,n.name);r.open=true;r.via=true;r.last=performance.now();this.send(p,{t:'nolink',id:n.id});this.h.change()}},26000)}return}
    if(m.t==='sig'){if(this.host){const q=this.p.get(m.to);if(q)this.send(q,{...m,from:p.id,to:undefined});return}if(!host)return;const id=String(m.from);
      if(m.sdp&&this.p.size<MAX){this.drop(id,true);const n=this.peer(id,m.name);this.send(p,{t:'sig',to:id,ans:await this.answer(n,m.sdp)});this.patience(n)}
      else if(m.ans){const n=this.p.get(id);if(n)n.pc.setRemoteDescription({type:'answer',sdp:m.ans}).catch(()=>{})}return}
    if(m.t==='nolink'&&this.host){p.no.add(m.id);const q=this.p.get(m.id);if(q)q.no.add(p.id)}}
  state(p,m){const s={at:performance.now(),x:num(m.x),y:num(m.y),z:num(m.z),yaw:num(m.yaw),v:Math.min(90,Math.abs(num(m.v))),car:!!m.car,q:Array.isArray(m.q)&&m.q.length===4&&m.q.every(Number.isFinite)?m.q:null,k:this.h.who(m.k),c:this.h.kind(m.c),col:hex(m.col),mic:!!m.mic,si:!!m.si,bi:!!m.bi,pg:Math.min(12,num(m.pg)|0),...this.h.look(m)};
    if(p.b&&s.ms&&s.ms!==p.b.ms){const t=this.h.said(s.ms);if(t){p.say=t;p.sayT=s.at+6000;this.h.heard(p,t)}}p.a=p.b||s;p.b=s}
  /* ten times a second: where I am */
  tell(){if(!this.on)return;const s={t:'s',...this.h.me(),mic:!!this.mic},now=performance.now();
    for(const p of this.p.values()){if(p.via)continue;this.send(p,s)}
    if(this.host)for(const p of this.p.values())if(p.no.size)for(const id of p.no){const q=this.p.get(id);if(q&&q.b)this.send(p,{t:'r',from:id,s:{...q.b,at:undefined}})}
    for(const p of[...this.p.values()])if(p.open&&now-p.last>12000)this.lost(p)}
  /* ——— the voice ——— */
  async micOn(){if(this.mic)return;let s;try{s=await navigator.mediaDevices.getUserMedia({audio:{echoCancellation:true,noiseSuppression:true,autoGainControl:true}})}catch(e){fail('mic')}if(!this.on){s.getTracks().forEach(t=>t.stop());return}
    this.mic=s.getAudioTracks()[0];for(const p of this.p.values())if(p.snd)p.snd.replaceTrack(this.mic).catch(()=>{});this.h.change()}
  micOff(){if(!this.mic)return;for(const p of this.p.values())if(p.snd)p.snd.replaceTrack(null).catch(()=>{});this.mic.stop();this.mic=null;this.h.change()}
  hush(id){const p=this.p.get(id);if(!p)return;p.mute=!p.mute;if(p.au)p.au.muted=p.mute;this.h.change()}
  /* ——— what is seen: called before the people are drawn ——— */
  park(p){if(p.rd){p.rd.stand();p.rd=null}if(p.bk){this.h.unbike(p.bk);p.bk=null}}
  hide(p){this.park(p);if(p.house){p.house.remove();p.house=null}if(p.who){this.h.PP.del(p.who);p.who=null}if(p.car){this.h.scene.remove(p.car.o);p.car.dispose();p.car=null}}
  step(dt){if(!this.p.size)return;const now=performance.now()-130,PP=this.h.PP;
    for(const p of this.p.values()){const a=p.a,b=p.b;if(!p.open||!b){if(p.el)p.el.hidden=true;continue}
      const u=b.at>a.at?Math.max(0,Math.min(1.4,(now-a.at)/(b.at-a.at))):1,far=Math.hypot(b.x-a.x,b.z-a.z)>30,L=(q,r)=>far?r:q+(r-q)*u,x=L(a.x,b.x),y=L(a.y,b.y),z=L(a.z,b.z),d=Math.atan2(Math.sin(b.yaw-a.yaw),Math.cos(b.yaw-a.yaw)),yaw=b.yaw-d*(1-Math.min(1,u));
      p.x=x;p.y=y;p.z=z;
      if(b.car){this.park(p);if(p.who){PP.del(p.who);p.who=null}if(p.car&&(p.car.kk!==b.c||p.car.cc!==b.col)){this.h.scene.remove(p.car.o);p.car.dispose();p.car=null}
        if(!p.car){p.car=this.h.car(b.c,b.col);p.car.kk=b.c;p.car.cc=b.col}const o=p.car.o;o.position.set(x,y,z);this.h.under(p.car,b.gl);this.h.plate(p.car,b.pl);if(b.q){const q=o.quaternion.set(...b.q).normalize();if(a.q)q.slerp(new T.Quaternion(...a.q).normalize(),Math.max(0,1-u))}else o.rotation.set(0,yaw,0)}
      else{if(p.car){this.h.scene.remove(p.car.o);p.car.dispose();p.car=null}if(p.who&&p.who.k!==b.k){PP.del(p.who);p.who=null}
        if(!p.who){if(!PP.t[b.k]){if(!this.loading){this.loading=true;PP.load([b.k]).catch(()=>{}).finally(()=>this.loading=false)}}else{p.who=PP.add(b.k,x,y,z,yaw);if(p.who&&b.k[0]==='w')p.who.gait=['walkw','jog','run']}}
        const w=p.who;if(w){w.x=x;w.y=y;w.z=z;w.yaw=yaw;w.q=null;/* walking backwards */{const f=(b.x-a.x)*Math.sin(yaw)+(b.z-a.z)*Math.cos(yaw);if(Math.abs(f)>.03)w.rv=f<0&&b.v<2.3?-1:1}if(b.bi){/* on a bicycle */if(!p.bk){p.bk=this.h.bike();this.h.scene.add(p.bk.o)}const v=b.v*2;p.bk.o.position.set(x,y,z);p.bk.o.rotation.set(0,yaw+Math.PI,0);this.h.roll(p.bk,v*dt,v>.3);p.bk.o.updateMatrixWorld(true);if(!p.rd||p.rd.p!==w)p.rd=this.h.seat(w,p.bk);this.h.feet(p.rd.car.sp,p.bk.a);p.rd.update(dt)}else if(b.si){if(w.cur!=='floor')PP.play(w,'floor',.2)}else PP.go(w,b.v);if(p.bk&&!b.bi){this.park(p);w.x=x;w.y=y;w.z=z;w.yaw=yaw}this.h.style(w,b)}}
      this.label(p,x,y,z,b)}}
  /* the name over a friend; when he is out of sight it waits at the edge of the screen on his side */
  home(p,h){const c=this.h.cam;if(!h){if(p.house)p.house.hidden=true;return}if(!p.house){p.house=document.createElement('div');this.h.names.append(p.house)}const v=this.v.set(h[0],this.h.ground(h[0],h[1])+6,h[1]).applyMatrix4(c.matrixWorldInverse),near=v.z<0&&-v.z<110;p.house.hidden=!near;if(!near)return;v.applyMatrix4(c.projectionMatrix);const t='🏠 ماڵی '+p.name;if(p.house.textContent!==t)p.house.textContent=t;p.house.style.transform=`translate(${(v.x+1)/2*innerWidth}px,${(1-v.y)/2*innerHeight}px) translate(-50%,-100%)`}
  label(p,x,y,z,b){this.home(p,b.h);if(this.h.unseen(p)){if(p.el)p.el.hidden=true;return}const c=this.h.cam,v=this.v.set(x,y+(b.car?2.1:2.05),z).applyMatrix4(c.matrixWorldInverse),behind=v.z>0;v.applyMatrix4(c.projectionMatrix);const W=innerWidth,H=innerHeight;
    let sx=(v.x*(behind?-1:1)+1)/2*W,sy=behind?H:(1-v.y)/2*H;sx=Math.max(64,Math.min(W-64,sx));sy=Math.max(56,Math.min(H*.6,sy));
    if(!p.el){p.el=document.createElement('div');this.h.names.append(p.el)}const d=Math.round(Math.hypot(x-c.position.x,z-c.position.z));p.el.hidden=false;const t=(b.mic?'🎤 ':'')+this.h.badge(b.bd)+(b.tm?'['+b.tm+'] ':'')+p.name+(p.sayT>performance.now()?': '+p.say:d>25?' · '+d+' م':'');if(p.el.textContent!==t)p.el.textContent=t;p.el.style.transform=`translate(${sx}px,${sy}px) translate(-50%,-100%)`}
}

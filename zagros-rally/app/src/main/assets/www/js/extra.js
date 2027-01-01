/* What the owner has added from the control app (src/coins, tab زیادکردن) without an update of the game: cars for the garage, houses and people at a place of the map.
   extra/list {v, d: all of them as JSON}, one reading every half an hour; extrab/<file>_<n> {b} the models in pieces, fetched once and kept on the phone. Only the owner can write them
   (firestore.rules), anybody may read them. Everything is checked again here, and a model that is missing or broken never stops the game: the car then looks like the one it is built on. */
import * as T from './three.module.min.js';
import {unpack} from './model.js';
import {SKIN,plateTex} from './cars.js';
import {skinMat,guess} from './skin.js';
let PLATE=null;const plate=()=>{if(!PLATE){const g=new T.PlaneGeometry(.5,.125),m=new T.MeshStandardMaterial({map:plateTex(),roughness:.45,metalness:.1,polygonOffset:true,polygonOffsetFactor:-2});g.userData.shared=1;PLATE=[g,m]}const e=new T.Mesh(...PLATE);e.userData.keep=1;e.receiveShadow=true;return e};
const K='zr-extra',ID=/^[a-z0-9]{6,12}$/,num=(v,a,b,d)=>Number.isFinite(+v)?Math.max(a,Math.min(b,+v)):d,txt=(s,n)=>String(s||'').replace(/[<>&"\u0000-\u001f\u200b-\u200f\u202a-\u202e\u2066-\u2069]/g,' ').trim().slice(0,n);
/* the kinds of car one can be built on (keys of CARS in main.js) */
export const BASE=['sedan','hatch','old','coupe','gt','sport','racer','suv','hyper','jeep','pick','ute','bus'];
export function check(q){if(!q||!ID.test(q.id))return null;const o={id:q.id,t:q.t,n:txt(q.n,24)||'بێ ناو',on:q.on?1:0,f:ID.test(q.f)?q.f:'',c:num(q.c,0,12,0)|0};if(!o.f||!o.c)o.f='';
  if(q.t==='car'){if(!BASE.includes(q.b))return null;return{...o,b:q.b,d:txt(q.d,60),p:Math.round(num(q.p,0,1e7,5000)),v:num(q.v,30,400,160),w:num(q.w,20,1500,150),col:/^#[0-9a-f]{6}$/i.test(q.col)?q.col:'#e9ecef'}}
  if(q.t!=='house'&&q.t!=='man'||!o.f)return null;const x=+q.x,z=+q.z;if(!Number.isFinite(x)||!Number.isFinite(z)||Math.abs(x)>4e4||Math.abs(z)>4e4)return null;Object.assign(o,{x,z,a:num(q.a,0,360,0)});
  return q.t==='house'?{...o,R:num(q.R,1,40,5)}:{...o,g:q.g==='w'?'w':'m',say:(Array.isArray(q.say)?q.say:[]).map(s=>txt(s,90)).filter(Boolean).slice(0,8)}}
/* the files on the phone */
const DB={db:null,open(){return this.db||(this.db=new Promise((y,n)=>{const r=indexedDB.open('zr-extra',1);r.onupgradeneeded=()=>r.result.createObjectStore('f');r.onsuccess=()=>y(r.result);r.onerror=()=>n(r.error)}))},
  async do(w,f){const d=await this.open();return new Promise((y,n)=>{const r=f(d.transaction('f',w?'readwrite':'readonly').objectStore('f'));r.onsuccess=()=>y(r.result);r.onerror=()=>n(r.error)})}};
/* where the number plates go: straight lines from before and behind, at the height where a car has them, until they meet the body */
function plates(r,b){const h=b[4]-b[1],x=(b[0]+b[3])/2,R=new T.Raycaster,o=new T.Group,O=[];/* one that is painted with pictures all over has its own plates on them */{let t=0,n=0;for(const q of r.prims)if(q.w<0&&!(q.q.o<1)){const c=q.hi.index.count;n+=c;if(q.q.t>=0)t+=c}if(t>n*.5)return O}for(const q of r.prims)if(q.w<0&&!(q.q.o<1)){const e=new T.Mesh(q.hi,new T.MeshBasicMaterial({side:T.DoubleSide}));o.add(e)}o.updateMatrixWorld(true);
  for(const[s,L]of[[-1,[.27,.3,.24,.34]],[1,[.42,.46,.38,.5,.34]]]){let best=null;for(const f of L){const y=b[1]+h*f,Z=[];for(const[dx,dy]of[[0,0],[-.2,0],[.2,0],[0,.05],[0,-.05]]){R.set(new T.Vector3(x+dx,y+dy,s<0?b[2]-1:b[5]+1),new T.Vector3(0,0,-s));const q=R.intersectObject(o,true)[0];if(q)Z.push(q.point.z)}if(Z.length<5)continue;const d=Math.max(...Z)-Math.min(...Z);/* the flattest of these places */if(!best||d<best.d-.015)best={d,y,z:s<0?Math.min(...Z):Math.max(...Z),t:Math.atan2((Z[3]-Z[4])*s,.1)}}if(best&&best.d<.16)O.push({p:[x,best.y,best.z+s*.012],y:s<0?Math.PI:0,r:-Math.max(-.35,Math.min(.35,best.t))*-1})}return O}
export class Extra{
  /* h: what main.js lends: cloud, S, scene, log, cars(item, was there before), gone(items), map(), P, foot(), say, toast, solid, unsolid, floor, home(), full */
  constructor(h){this.h=h;this.L=[];this.v=0;this.M=new Map;this.ang={};this.keep=new Set;this.O=new Map;this.ct=0;this.T=0;this.nt=0;try{const o=JSON.parse(localStorage.getItem(K));if(o)this.take(o.v,o.d)}catch(e){}
    SKIN.of=k=>{const q=k[0]==='x'&&this.L.find(q=>q.t==='car'&&'x'+q.id===k);return q?{b:h.body(q.b),f:q.f,q}:null};SKIN.dress=(c,s,lite)=>this.dress(c,s,lite)}
  take(v,d){this.v=+v||0;this.L=(Array.isArray(d)?d:[]).slice(0,200).map(check).filter(Boolean)}
  /* houses of the map that stand where a new one goes: called with the list of a town before it is built. The player's own house always stays */
  clear(H){const home=this.h.home();for(const q of this.L){if(q.t!=='house'||!q.on)continue;const hit=[];for(let i=0;i<H.length;i++){const h=H[i];if(!h||Math.abs(h[0]-q.x)>60||Math.abs(h[1]-q.z)>60)continue;const c=Math.cos(h[2]),s=Math.sin(h[2]),in_=(x,z,m)=>{const dx=x-h[0],dz=z-h[1],u=dx*c+dz*s,v=-dx*s+dz*c;return h[3]>0&&Math.abs(u)<h[3]/2+m&&Math.abs(v)<h[4]/2+m||Math.abs(u-(h[10]||0))<h[5]/2+m&&Math.abs(v-h[7])<h[6]/2+m};
      const bx=h[0]+c*(h[10]||0)-s*h[7],bz=h[1]+s*(h[10]||0)+c*h[7];if(in_(q.x,q.z,0)||Math.hypot(bx-q.x,bz-q.z)<q.R){if(home&&in_(home[0],home[1],1)){this.keep.add(q.id);hit.length=0;break}hit.push(i)}}
      for(const i of hit){if(this.ang[q.id]===undefined)this.ang[q.id]=-H[i][2];H[i]=null}}}
  /* ── the net ── */
  url(p){const c=this.h.cloud.cfg;return'https://firestore.googleapis.com/v1/projects/'+c.project+'/databases/(default)/documents/'+p+'?key='+c.key}
  async look(){const C=this.h.cloud;await C.ready;if(!C.cfg||this.busy)return;this.busy=1;try{const r=await fetch(this.url('extra/list'));if(r.status===404||r.status===403){this.busy=0;return}if(!r.ok)throw Error('list '+r.status);const f=(await r.json()).fields||{},v=+(f.v&&f.v.integerValue)||0;
      if(v&&v!==this.v){const old=this.L;this.take(v,JSON.parse(f.d.stringValue));try{localStorage.setItem(K,JSON.stringify({v,d:this.L}))}catch(e){}this.h.news(old,this.L);this.h.log('extra '+v+': '+this.L.length);for(const k of[...this.O.keys()])this.take_(k)}
      await this.stock()}catch(e){this.h.log('extra '+(e&&e.message||e))}this.busy=0}
  /* brings what is still missing, and lets go of what nobody needs any more */
  async stock(){const F=new Set(this.L.filter(q=>q.f).map(q=>q.f));try{for(const k of await DB.do(0,s=>s.getAllKeys()))if(!F.has(k))await DB.do(1,s=>s.delete(k))}catch(e){}for(const q of this.L)if(q.f&&(q.on||this.h.S.own.includes('x'+q.id)))try{await this.file(q,1)}catch(e){this.h.log('extra '+q.id+' '+(e&&e.message||e))}}
  async file(q,only){try{if(only){if(await DB.do(0,s=>s.count(q.f)))return}else{const b=await DB.do(0,s=>s.get(q.f));if(b)return b}}catch(e){if(only)return}
    await this.h.cloud.ready;if(!this.h.cloud.cfg)throw Error('no cloud');const L=[];let n=0;for(let i=0;i<q.c;i++){const r=await fetch(this.url('extrab/'+q.f+'_'+i));if(!r.ok)throw Error('file '+r.status);const s=atob((await r.json()).fields.b.bytesValue),a=new Uint8Array(s.length);for(let j=0;j<s.length;j++)a[j]=s.charCodeAt(j);L.push(a);n+=a.length}
    const b=new Uint8Array(n);let o=0;for(const a of L){b.set(a,o);o+=a.length}try{await DB.do(1,s=>s.put(b.buffer,q.f))}catch(e){}return b.buffer}
  /* a model, read once; whoever asks for one that failed gets it again after a while */
  model(q){let m=this.M.get(q.f);if(m&&!(m.no&&performance.now()>m.no))return m;m={at:performance.now()};this.M.set(q.f,m);m.p=this.file(q).then(unpack).then(r=>{m.r=r;return r},e=>{m.no=performance.now()+6e4;this.h.log('model '+q.id+' '+(e&&e.message||e));return null});return m}
  /* ── cars ── */
  dress(c,s,lite){if(!s.f||!c.body)return;const m=this.model(s.q),on=r=>{if(!r||c.gone)return;const u=c.g.userData,B=u.s,H=r.H,W=H.wheels,b=H.box,f=W.filter(w=>w[2]<0),e=W.filter(w=>w[2]>=0),mid=L=>L.reduce((a,w)=>a+w[2],0)/L.length;let k=u.hl*2/(b[5]-b[2]),oz=-(b[2]+b[5])/2*k,y0=b[1];
      if(f.length&&e.length){const q=(B.wr-B.wf)/(mid(e)-mid(f));k=Math.max(k*.94,Math.min(k*1.07,q));oz=(B.wf+B.wr)/2-(mid(e)+mid(f))/2*k;y0=W.reduce((a,w)=>a+w[1]-w[3],0)/W.length}
      if(!r.ready){r.ready=1;const L=r.prims.map(p=>({q:p.q,w:p.w,cl:p.cl,P:p.F[0].array,I:p.hi.index.array}));guess(L,b);/* what the name said counts, the colour only for the rest */const A=r.prims.map(p=>p.aR.array),named=H.ro&&A.some(a=>a.includes(1));L.forEach((e,i)=>{const a=A[i];for(let j=0;j<a.length;j++)if(!H.ro||a[j]===15||e.r[j]===3&&a[j]!==5&&a[j]!==6)a[j]=named&&e.r[j]===1&&!(e.q.t>=0)?0:e.r[j];/* lamps at the back are red ones */const zr=b[5]-(b[5]-b[2])*.28;for(let j=0;j<a.length;j++)if(a[j]===4&&e.P[j*3+2]>zr)a[j]=5});r.pl=plates(r,b)}
      const mt=H.mats.map(q=>skinMat(q,q.t>=0?r.tex[q.t]:null,c.u,b)),o=r.make(lite,mt),G=o.o;for(const q of r.pl){const e=plate();e.position.set(...q.p);e.scale.setScalar(1/k);e.rotation.set(q.r,q.y,0,'YXZ');G.add(e)}G.scale.setScalar(k);G.position.set(-(b[0]+b[3])/2*k,-y0*k,oz);c.body.add(G);const base=[c.mesh,c.in,c.glass,c.sw,c.dr];
      o.W.forEach((w,i)=>{const q=W[i],x=(q[0]-(b[0]+b[3])/2)*k,t=c.w.find(t=>t.f===(q[2]<0)&&t.h.position.x<0===x<0);if(!t||t.sk){w.position.set(q[0],q[1],q[2]);G.add(w);return}const a=new T.Group();a.position.set(x-t.h.position.x,(q[1]-y0)*k-B.wy,q[2]*k+oz-t.h.position.z);w.scale.setScalar(k);t.h.add(a);a.add(w);t.sk=1;t.m.visible=false;t.m=w});
      /* a body without wheels gets those of the car it is built on, and stands as high as that one */if(H.nw){const bot=Math.min(...B.bot.map(q=>q[1]));G.position.y+=bot*.8}else for(const t of c.w)if(!t.sk)t.m.visible=false;
      /* seen from the driver's seat it is the car it is built on, with its wheel and dials */c.sk={mats:mt,glass:r.mats.some(m=>m.opacity<1),in:null,show(v){if(this.in===v)return;this.in=v;for(const q of base)if(q)q.visible=v;G.visible=!v}};c.sk.show(false)};if(m.r)on(m.r);else m.p.then(on)}
  /* ── houses and people ── */
  take_(k){const o=this.O.get(k);if(!o)return;this.O.delete(k);if(o.o)this.h.scene.remove(o.o.o);if(o.pl){o.pl.geometry.dispose();o.pl.material.dispose();this.h.scene.remove(o.pl)}this.soft(o)}
  soft(o){if(o.sol){for(const t of o.sol)this.h.unsolid(t);o.sol=null}}
  put(q,r){const m=this.h.map(),o={q,r};if(q.t==='house'){const b=r.H.box;let w=this.ang[q.id];if(w===undefined){const n=m.nearestRoad(q.x,q.z);w=Math.atan2(m.R[n.i*4]-q.x,m.R[n.i*4+1]-q.z);w=this.ang[q.id]=w}o.a=w+q.a*Math.PI/180;const c=Math.cos(o.a),s=Math.sin(o.a),W=(u,v)=>[q.x+c*u+s*v,q.z-s*u+c*v];let lo=1e9,hi=-1e9;for(const[u,v]of[[0,0],[b[0],b[2]],[b[3],b[2]],[b[0],b[5]],[b[3],b[5]]]){const y=m.ground(...W(u,v));lo=Math.min(lo,y);hi=Math.max(hi,y)}o.y=hi+.03;o.W=W;
      /* on a slope it stands on a base of concrete */if(hi-lo>.12){const e=o.pl=new T.Mesh(new T.BoxGeometry(b[3]-b[0],hi-lo+.5,b[5]-b[2]).translate((b[0]+b[3])/2,-(hi-lo+.5)/2,(b[2]+b[5])/2),new T.MeshStandardMaterial({color:0x8d877c,roughness:.95}));e.receiveShadow=true;e.position.set(q.x,o.y-.02,q.z);e.rotation.y=o.a;this.h.scene.add(e)}}
    else{const n=m.nearestRoad(q.x,q.z);o.a=Math.atan2(m.R[n.i*4]-q.x,m.R[n.i*4+1]-q.z)+q.a*Math.PI/180;o.a0=o.a;o.y=this.h.floor(q.x,q.z);o.p={k:q.g==='w'?'w1':'m1',x:q.x,y:o.y,z:q.z};o.t=0}
    o.o=r.make(1);o.o.l=1;o.o.o.position.set(q.x,o.y,q.z);o.o.o.rotation.y=o.a;this.h.scene.add(o.o.o);return o}
  update(dt,x,z,foot,qual,indoors){this.T+=dt;if((this.ct-=dt)<0){this.ct=.5;for(const q of this.L){if(q.t==='car'||!q.on||this.keep.has(q.id))continue;const d=Math.hypot(q.x-x,q.z-z),far=(q.t==='house'?[170,260,340,420]:[45,70,95,120])[qual],o=this.O.get(q.id);
        if(o){if(d>far*1.15){this.take_(q.id);continue}o.d=d;o.o.lod(d>(q.t==='house'?[18,32,48,70]:[6,10,16,24])[qual]?1:0);if(q.t==='house')if(d<90&&!o.sol)o.sol=o.r.H.solid.map(([a,b,c,e,f,g])=>{const[X,Z]=o.W((a+c)/2,(b+e)/2);return this.h.solid([[X,Z,(c-a)/2,(e-b)/2,Math.cos(o.a),Math.sin(o.a),o.y+f,o.y+g]],o.a)});else if(d>120)this.soft(o)}
        else if(d<far){const m=this.model(q);if(m.r)this.O.set(q.id,this.put(q,m.r))}}
      /* models nobody has seen for two minutes make room */const now=performance.now();for(const[f,m]of this.M){const i=this.L.find(q=>q.f===f);if(i&&(i.t==='car'||this.O.has(i.id)))m.at=now;else if(m.r&&now-m.at>12e4){m.r.free();this.M.delete(f)}}}
    for(const o of this.O.values()){if(indoors!==o.hid){o.hid=indoors;o.o.o.visible=!indoors;if(o.pl)o.pl.visible=!indoors}if(o.q.t!=='man'||indoors)continue;const d=Math.hypot(o.q.x-x,o.q.z-z);if(d<40)o.r.play(this.T);const near=foot&&d<4.5,to=near?Math.atan2(x-o.q.x,z-o.q.z):o.a0,e=Math.atan2(Math.sin(to-o.a),Math.cos(to-o.a));o.a+=e*Math.min(1,dt*3);o.o.o.rotation.y=o.a;
      o.t-=dt;if(near&&d<3.2&&o.t<0&&o.q.say.length){o.n=((o.n??-1)+1)%o.q.say.length;o.t=9;this.h.say({p:o.p,nm:o.q.n},o.q.say[o.n],4)}}
    if((this.nt-=dt)<0&&!document.hidden){this.nt=1800;this.look()}}
}

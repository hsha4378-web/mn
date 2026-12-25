// The three-wheeled carriers («کەریمکابە») that wait beside the park of Pirane, opposite the weekly bazaar: people come out of the bazaar with what they have bought, tell a
// driver where it has to go, put it into the back; he takes it to their door and comes back to his place.
// The vehicles are ordinary ones of the traffic (tr in main.js, marked pt), the people ordinary ones of the town. h: what main.js lends (see POR there).
import {T,clamp} from './gfx.js';
import {MEN} from './town.js';
const hyp=Math.hypot,rnd=(a,b)=>a+Math.random()*(b-a),pick=a=>a[Math.random()*a.length|0];
/* the frame of the crossing (js/cross.js): u to the right, v down the main street */
const AX=.46952,AZ=.88292,to=(u,v)=>[-231+u*AZ+v*AX,-151-u*AX+v*AZ],HOME=to(25.6,0);
/* where they stand, the door of the bazaar, the way from there over the zebra crossing */
const AT=[19.6,25.8,32],KERB=-2.5,DOOR=[-199.31,-148.98,-2.65285],WAY=[to(26.6,14.9),to(14,14.2),to(13.6,5.4),to(13.9,-2.2),to(17.4,-3.9)];
const COL=['#a3161c','#1b4f96','#c98a12'];
const SAY={ask:['ئەمانەم بۆ ببە بۆ ماڵەوە','بێ زەحمەت، ئەمە بگەیەنە ماڵمان','ئەم کەلوپەلەم بۆ ببەرەوە ماڵ'],yes:['بەڵێ، بە چاوان','باشە مامە، ئێستا دەیبەم','بە سەر چاو، ماڵت لە کوێیە؟'],bye:['دەستت خۆش بێت','هێواش بڕۆ، هێلکەی تێدایە!','سوپاس، خوا لەگەڵت'],got:['دەستت خۆش بێت','زۆر سوپاس']};
/* what they carry: shopping bags or a carton. Few triangles, one material */
const M_={},mat=c=>M_[c]||(M_[c]=new T.MeshStandardMaterial({color:c,roughness:.62}));
const BAG=(()=>{const g=new T.LatheGeometry([[.001,0],[.1,.01],[.135,.09],[.12,.2],[.06,.27],[.025,.31]].map(p=>new T.Vector2(...p)),9).scale(1,1,.72).translate(0,-.36,0);return g})(),HANDLE=new T.TorusGeometry(.05,.006,4,10).translate(0,-.045,0),BOX=new T.BoxGeometry(.44,.3,.34),TAPE=new T.BoxGeometry(.445,.302,.06);
const mesh=(g,c)=>{const m=new T.Mesh(g,mat(c));m.castShadow=true;return m},bag=c=>{const o=new T.Group();o.add(mesh(BAG,c),mesh(HANDLE,c));return o},carton=()=>{const o=new T.Group();o.add(mesh(BOX,'#a9824f'),mesh(TAPE,'#d8c39a'));return o};
export class Porters{
  constructor(h){this.h=h;this.S=AT.map((u,i)=>({i,u,t:null,wait:0,st:'free',load:null}));this.C=[];this.next=4;this.on=false;this.cl=0}
  /* ── the vehicles ── */
  stand(s){const h=this.h,p=to(s.u,KERB);if(s.n===undefined){const n=h.map().nearestRoad(...p);s.n=n&&n.d<9?{e:n.e,s:n.s}:null}if(!s.n)return;const t=h.make(s.i,s.n,KERB_(h.map(),s.n,p),COL[s.i]);if(!t)return;s.t=t;s.st='free';s.kb=t.lo}
  lose(s,wait){const t=s.t;if(t){t.kb=undefined;s.t=null}if(s.load){this.h.scene.remove(s.load);s.load=null}s.wait=wait;s.st='free';for(const c of this.C)if(c.s===s){c.s=null}}
  clear(){for(const s of this.S){const t=s.t;this.lose(s,0);if(t&&t.on&&!t.wreck)this.h.free(t)}for(const c of[...this.C])this.end(c,true);this.on=false}
  /* the way on to a place, only in the direction it is driving in and never against a one-way street: the streets to come, or false */
  go(s,g){const t=s.t;if(t.c||t.wreck)return false;s.g=g;const r=this.path(t.e,t.dir,t.s,g);if(!r)return false;t.rt=r.L;t.nextE=null;return r}
  path(e0,dir0,s0,g){const m=this.h.map();if(e0===g.e&&(g.s-s0)*dir0>1)return{L:[],d:0,dir:dir0};
    const D=new Map(),F=new Map(),Q=[],k0=e0.i*2+(dir0>0?1:0);D.set(k0,0);Q.push([0,k0,e0,dir0]);
    while(Q.length){let j=0;for(let i=1;i<Q.length;i++)if(Q[i][0]<Q[j][0])j=i;const[d,k,e,dir]=Q[j];Q[j]=Q[Q.length-1];Q.pop();if(d>D.get(k))continue;if(d>1500)break;
      if(e===g.e&&(k!==k0||F.has(k))){const L=[];let q=k;do{L.unshift(m.E[q>>1]);q=F.get(q)}while(q!==undefined&&q!==k0);return{L,d,dir}}
      const n=dir>0?e.b:e.a;for(const i of m.N[n].e){const f=m.E[i];if(f===e||f.np||f.one&&f.a!==n||f.bl&&f.bl!==(f.a===n?1:-1))continue;const v=f.a===n?1:-1,c=i*2+(v>0?1:0),w=d+f.len*(f.k<2?1.25:1);if(c===k0?!F.has(k0):w<(D.get(c)??1e9)){if(c!==k0)D.set(c,w);F.set(c,k);Q.push([c===k0?w:w,c,f,v]);if(c===k0)D.set(k0,w)}}}
    return false}
  /* called by the traffic for each of them: how fast it may go so that it stops where it should */
  slow(t){const s=this.S.find(q=>q.t===t);if(!s||!s.g||s.st!=='go'&&s.st!=='back')return 99;const g=s.g;if(t.c||t.e!==g.e)return 99;const r=(g.s-t.s)*t.dir;if(r<-1.5){s.re=1;return 99}if(r<13)t.kb=s.st==='back'?s.kb:g.kb;if(r<.5||r<1.6&&t.sp<.35){s.here=1;return 0}return Math.sqrt(2.6*Math.max(0,r-.2))+.25}
  /* somebody's door, and the point of the road before it */
  door(s){const h=this.h,m=h.map(),L=[];h.gates({x:HOME[0],z:HOME[1]},330,(x,z)=>{const d=hyp(x-HOME[0],z-HOME[1]);if(d>85&&d<330)L.push([x,z])});for(let i=0;i<14&&L.length;i++){const[x,z]=L.splice(Math.random()*L.length|0,1)[0],n=m.nearestRoad(x,z);if(!n||n.d>13||n.e.np||n.e.k>3||m.N[n.e.a].e.length<2||m.N[n.e.b].e.length<2)continue;const g={e:n.e,s:clamp(n.s,Math.min(9,n.e.len*.45),Math.max(n.e.len-9,n.e.len*.55)),kb:Math.max(.5,n.e.hw-.95),x,z},l=this.go(s,g);if(l&&l.d<700&&this.path(g.e,l.dir,g.s,s.n))return g}return null}
  /* ── what is carried ── */
  goods(c){c.box=Math.random()<.45;c.G=c.box?[carton()]:[bag(pick(['#e9e9e4','#2c6fb3','#d9d4c2'])),bag(pick(['#e9e9e4','#1f8a55','#c23a34']))];for(const o of c.G)this.h.scene.add(o);const a=c.a,p=a.p;if(c.box){this.h.soc.arms(a,true)}else p.after=(p,P)=>{for(const[i,b]of[[0,9],[1,13]]){P.at(b,A3);c.G[i].position.set(A3[0],A3[1]-.05,A3[2]);c.G[i].rotation.y=p.yaw}}}
  carry(c){if(!c.G)return;const p=c.a.p;for(const o of c.G)o.visible=p.vis&&(p.d||0)<70;if(c.box){const s=Math.sin(p.yaw),q=Math.cos(p.yaw),o=c.G[0];o.position.set(p.x+s*.4,p.y+1.08,p.z+q*.4);o.rotation.y=p.yaw;if(p.ik){this.h.soc.arm(p,p.ik,.21,1.0,.4,1);this.h.soc.arm(p,p.ik,-.21,1.0,.4,1)}}}
  drop(c){if(!c.G)return;for(const o of c.G)this.h.scene.remove(o);c.G=null;if(c.box)this.h.soc.arms(c.a,false);else c.a.p.after=null}
  put(s,c){const g=s.load=new T.Group();if(c.box){const o=carton();o.position.set(-.12,.8,1.28);g.add(o);const b=bag('#e9e9e4');b.position.set(.36,1.0,1.3);g.add(b)}else c.G.forEach((o,i)=>{const b=bag('#'+o.children[0].material.color.getHexString());b.position.set(i?.26:-.24,1.0,1.36);g.add(b)});this.h.scene.add(g)}
  /* ── the people ── */
  client(s){const h=this.h,m=h.map(),q=Math.sin(DOOR[2]),k=Math.cos(DOOR[2]),x=DOOR[0]-q*3.6,z=DOOR[1]-k*3.6,a=h.person(x,z,DOOR[2]);if(!a)return;const c={a,s,i:0,st:'walk',t:0,W:[[DOOR[0]+q*1.9,DOOR[1]+k*1.9],...WAY,to(s.u-.5,-3.95)]};s.st='client';this.C.push(c);this.goods(c);this.plan(c)}
  plan(c){const a=c.a;a.keep=1;a.st='walk';a.act=()=>this.act(c)}
  end(c,gone){this.drop(c);const i=this.C.indexOf(c);if(i>=0)this.C.splice(i,1);const a=c.a;a.act=null;a.keep=0;if(c.s&&c.s.st==='client')c.s.st='free';c.s=null;if(gone)this.h.town.drop(a);else if(this.h.town.L.includes(a)){a.st='walk';a.next=25;this.h.town.join(a)}}
  driver(s,L){const d=s.t&&s.t.dr;if(d)this.h.soc.say({p:d.p,seat:1},L,3)}
  act(c){const h=this.h,a=c.a,s=c.s,soc=h.soc,dt=this.dt;if(!s||!s.t){this.end(c);return null}
    if(c.st==='walk'){const p=c.W[c.i],r=soc.to(a,p[0],p[1],c.i===c.W.length-1?.35:.7);if(r)return r;if(++c.i<c.W.length)return[Math.sin(a.w.yaw),Math.cos(a.w.yaw),.45,false];c.st='talk';c.t=0}
    if(c.st==='talk'){const t0=c.t;c.t+=dt;if(t0<=.5&&c.t>.5)soc.say(a,SAY.ask,3);if(t0<=2.9&&c.t>2.9)this.driver(s,SAY.yes);if(c.t>4.6){c.st='rear';c.t=0}return soc.stand(a,s.t.x,s.t.z,c.box?'idle':'talk',dt)}
    if(c.st==='rear'){c.t+=dt;const t=s.t,q=to(s.u+2.15,-3.2),r=c.t<9?soc.to(a,q[0],q[1],.3):null;if(r)return r;c.st='put';c.t=0}
    if(c.st==='put'){const t=s.t;c.t+=dt;a.p.sp=Math.sin(clamp(c.t/1.4,0,1)*Math.PI)*.55;if(c.G&&c.t>.75){this.put(s,c);this.drop(c);h.sfx('close',.35)}if(c.t>1.5){a.p.sp=0;soc.say(a,SAY.bye,3);s.st='loaded';s.w=1.6;c.s=null;this.end(c);return null}return soc.stand(a,t.x-t.hx*.9,t.z-t.hz*.9,'idle',dt)}
    return null}
  /* at the door: somebody comes out and fetches it */
  fetch(s){const g=s.g,a=this.h.person(g.x,g.z,Math.atan2(s.t.x-g.x,s.t.z-g.z));if(!a)return null;const c={a,s,st:'come',t:0};this.C.push(c);a.keep=1;a.st='walk';a.act=()=>{const t=s.t,soc=this.h.soc,dt=this.dt;c.t+=dt;if(!t||c.t>40){this.end(c);return null}if(c.st==='come'){const r=soc.to(a,t.x-t.hx*2.15,t.z-t.hz*2.15,.45);if(r)return r;c.st='take';c.t=0}
      if(c.st==='take'){a.p.sp=Math.sin(clamp(c.t/1.3,0,1)*Math.PI)*.5;if(!c.G&&c.t>.7){this.unload(s);this.goods(c)}if(c.t>1.4){a.p.sp=0;soc.say(a,SAY.got,2.6);c.st='home';c.t=0;s.w=2}else return soc.stand(a,t.x,t.z,'idle',dt)}
      const r=soc.to(a,g.x,g.z,.8);if(r&&c.t<25)return r;c.s=null;this.end(c,true);return null};return c}
  unload(s){if(s.load){this.h.scene.remove(s.load);s.load=null}}
  /* ── every frame ── me: {x,z}, night: the bazaar is shut */
  update(dt,me,city,night,wet){this.dt=dt;const h=this.h,D=city?hyp(me.x-HOME[0],me.z-HOME[1]):1e9;if(D>(this.on?290:240)){if(this.on)this.clear();return}if(!this.on||hyp(me.x-this.px,me.z-this.pz)>40){this.on=this.first=true;for(const s of this.S)if(!s.t||!s.t.on){if(s.t)this.lose(s,0);s.wait=0}}this.px=me.x;this.pz=me.z;
    for(const s of this.S){const t=s.t;if(!t){s.wait-=dt;if(s.wait<=0){const p=to(s.u,KERB);if(hyp(me.x-p[0],me.z-p[1])>(this.first?5:32))this.stand(s);if(!s.t)s.wait=2}continue}
      if(!t.on||t.wreck||t.gone||t.car){this.lose(s,100);continue}
      if(s.load){s.load.position.copy(t.o.position);s.load.quaternion.copy(t.o.quaternion);s.load.visible=hyp(t.x-me.x,t.z-me.z)<70}
      if(s.st==='loaded'){if((s.w-=dt)<0){if(this.door(s)){s.st='go';s.here=s.re=0;s.t0=0;t.halt=0;t.kb=undefined;if(hyp(t.x-me.x,t.z-me.z)<40)h.sfx('start')}else s.w=5}}
      else if(s.st==='go'||s.st==='back'){s.t0+=dt;if(s.re&&!t.c){s.re=0;this.go(s,s.g)}if(s.here){s.here=0;t.halt=1;t.sp=0;t.rt=null;if(s.st==='back'){s.st='free';s.g=null}else{s.st='drop';s.w=9;s.f=night?null:hyp(t.x-me.x,t.z-me.z)<75?this.fetch(s):null;if(s.f)s.w=45}}else if(s.t0>280){const p=hyp(t.x-me.x,t.z-me.z);if(p>60){h.free(t);this.lose(s,5)}}}
      else if(s.st==='drop'){if((s.w-=dt)<0){this.unload(s);s.f=null;if(this.go(s,s.n)){s.st='back';s.here=s.re=0;s.t0=0;t.halt=0;t.kb=undefined}else if(hyp(t.x-me.x,t.z-me.z)>60){h.free(t);this.lose(s,4)}else s.w=3}}}
    if((this.next-=dt)<0){this.next=rnd(12,26);const F=this.S.filter(s=>s.t&&s.st==='free');if(F.length&&!night&&wet<.6&&this.C.length<2&&D<105&&h.town.on)this.client(pick(F))}
    this.first=false}
  late(){for(const c of this.C)this.carry(c)}
}
const A3=[0,0,0];
/* how far to the right of the middle of the road a point lies, for the way the road is driven */
function KERB_(m,n,p){const o={};m.along(n.e,n.s,o);const d=n.e.one?1:-1;n.dir=d;return(p[0]-o.x)*-o.tz*d+(p[1]-o.z)*o.tx*d}

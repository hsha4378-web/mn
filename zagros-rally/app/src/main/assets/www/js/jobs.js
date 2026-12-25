// Work with a vehicle that belongs to somebody else: the town's bus, parcels for the houses, the ambulance. Taken in the panel «کارەکانم», begun where the vehicle stands.
// Every job is marked like the others (js/career.js): how gently one drives, how fast, how carefully. h: what main.js lends (see DU there).
import {T,clamp} from './gfx.js';
import {MEN,WOMEN} from './town.js';
const hyp=Math.hypot,fa=n=>String(Math.round(n)).replace(/\d/g,d=>'٠١٢٣٤٥٦٧٨٩'[d]),pick=a=>a[Math.random()*a.length|0],LEAN=8.5;
/* id: name, vehicle, trust needed, pay, where it stands */
export const JOB={bus:{n:'شۆفێری پاس',s:'خەڵک لە وێستگەکان هەڵبگرە و بە هێواشی بیانگەیەنە',car:'bus',need:35,pay:150,at:['گەراجی سیروان',-249,-112.9],b:'پاسەکە وەربگرە'},
  post:{n:'گەیاندنی کەلوپەل',s:'کارتۆنەکان ببە بۆ ماڵەکان، ئاگات لێیان بێت نەشکێن',car:'van',need:20,pay:140,at:['کۆگای گەیاندن',-197.7,-157.9],b:'ڤانەکە بار بکە'},
  amb:{n:'ئەمبولانس',s:'بگەرە نەخۆشەکە، چارەسەری سەرەتایی بکە و بیبە بۆ نەخۆشخانە',car:'amb',need:50,pay:190,at:['نەخۆشخانەی شەھید ئەمجەد',541.9,722.5],b:'ئەمبولانسەکە وەربگرە'}};
/* the line of the bus, from the north-west to the south-east; it starts in the middle */
const LINE=[['بەنزینخانەی سیروان',-597.9,-718.5],['قوتابخانەی ڕەنگینی',-501.64,-678.37],['سەرۆکایەتی شارەوانی',-469.2,-629.4],['مزگەوتی جان جان',-261.5,-401.2],['گەراجی سیروان',-249,-112.9],['کتێبخانەی گشتی',-122.8,67.8],['مزگەوتی سەلاحەدین',229.1,189.1],['قوتابخانەی ھەرێز',464.8,620],['نەخۆشخانەی شەھید ئەمجەد',541.9,722.5]],MID=4;
const SAY={up:['سڵاو مامە!','دەستت خۆش بێت','بەیانیت باش'],soft:['ئەرێ هێواش!','وریا بە، خەریک بوو بکەوم!','ئەمە پاسە، ئۆتۆمبێلی پێشبڕکێ نییە!'],got:['دەستت خۆش بێت!','زۆر سوپاس، چاوەڕێم بوو','خوا بتپارێزێت'],broke:['ئەوە بۆ شکاوە؟','کارتۆنەکە تێکچووە!'],sick:['سەرم دەسووڕێتەوە…','پشوودانم زەحمەتە…','قاچم زۆر دێشێت…'],help:['زوو وەرە، لێرەیە!'],ok:['زۆر سوپاس، باشترم']};
const mat=(c,o={})=>new T.MeshStandardMaterial({color:c,roughness:o.r??.7,metalness:o.m??0,...(o.e?{emissive:o.e,emissiveIntensity:0}:{})});
const drop=o=>{if(o.parent)o.parent.remove(o);o.traverse(q=>{if(q.geometry){q.geometry.dispose();if(q.material.map)q.material.map.dispose();q.material.dispose()}})};
export class Duty{
  constructor(h){this.h=h;this.W=null;this.dt=.016;this.end_=null}
  /* the siren is on: the cars ahead make room */
  get wail(){const W=this.W;return!!(W&&W.id==='amb'&&(W.st==='go'||W.st==='back')&&W.v>2)}
  /* ── take it, begin, give it up ── */
  take(id){const h=this.h,J=JOB[id];if(this.W)return;if(h.busy()){h.sfx('no');return h.toast('ئێستا ناکرێت','سەرەتا کارەکەت تەواو بکە')}const no=h.cr.shut(id,J.need);if(no){h.sfx('no');return h.toast('ئەم کارەت پێ نادەن',no)}this.end_=null;this.W={id,st:'to',t:0,re:0,A:[]};this.aim(J.at.slice());h.toast(J.n,'بڕۆ بۆ '+J.at[0])}
  aim(D){const W=this.W,h=this.h;if(W.D)h.endNav(W.D);W.D=D;W.re=4;h.nav(D)}
  begin(){const W=this.W,h=this.h,J=JOB[W.id],k=h.car();if(!this.plan(W)){this.over();return h.toast('ئێستا کار نییە','دواتر وەرەوە')}W.old=k.k===J.car?h.own():k.k;h.mount(J.car,J.at[1],J.at[2]);W.car=h.car();W.dm=h.dmg();W.v=W.ac=0;W.sy=0;W.hap=1;W.t=0;if(W.id==='amb')this.dress(W);h.sfx('start');this.next(1)}
  /* everything the job needs is chosen before it begins; false: nothing to do at present */
  plan(W){const h=this.h,at=JOB[W.id].at;if(W.id==='bus'){const d=Math.random()<.5?-1:1;W.L=[];let p=LINE[MID];for(let i=MID+d;i>=0&&i<LINE.length;i+=d){W.L.push(this.kerb(LINE[i],p));p=LINE[i]}W.i=0;W.n=2+(Math.random()*3|0);W.done=0;W.max=0;return true}
    const G=[];h.gates({x:at[1],z:at[2]},W.id==='amb'?640:560,(x,z)=>{const d=hyp(x-at[1],z-at[2]);if(d>(W.id==='amb'?170:70)&&d<(W.id==='amb'?750:480)&&h.road(x,z)[2]<24)G.push([x,z])});if(!G.length)return false;
    if(W.id==='amb'){W.g=pick(G);W.sc=[];W.ill=pick(SAY.sick);return true}
    W.L=[];for(let i=0;i<200&&W.L.length<4;i++){const g=pick(G);if(!W.L.some(q=>hyp(q[0]-g[0],q[1]-g[1])<55))W.L.push(g)}/* one after the other, always the nearest */let x=at[1],z=at[2];const O=[],R=W.L.slice();while(R.length){R.sort((a,b)=>hyp(a[0]-x,a[1]-z)-hyp(b[0]-x,b[1]-z));const g=R.shift();O.push(g);[x,z]=g}W.L=O;W.i=0;W.good=[];return true}
  /* the side of the road a bus coming from p stops at: road point, its direction there, half width, name */
  kerb(s,p){const m=this.h.map(),dx=s[1]-p[1],dz=s[2]-p[2];let b=null;for(const[a,c]of[[0,0],[16,0],[-16,0],[0,16],[0,-16]]){const n=m.nearestRoad(s[1]+a,s[2]+c),i=n.i;let tx=m.TX[i],tz=m.TZ[i];if(tx*dx+tz*dz<0){if(n.e.one)continue;tx=-tx;tz=-tz}const X=m.R[i*4],Z=m.R[i*4+1],q=hyp(X-s[1],Z-s[2])-n.e.k*2;if(n.e.np||b&&b.q<=q)continue;b={q,x:X-tz*n.e.hw,z:Z+tx*n.e.hw,tx,tz,w:m.walk(n.e)}}if(!b){const n=m.nearestRoad(s[1],s[2]),i=n.i;b={x:s[1],z:s[2],tx:m.TX[i],tz:m.TZ[i],w:1}}b.n=s[0];return b}
  /* on to the next place */
  next(first){const W=this.W,h=this.h;W.t0=W.t;if(W.id==='bus'){const S=W.L[W.i];W.st='go';this.aim([S.n,S.x,S.z]);h.toast('وێستگەی '+fa(W.i+1)+'/'+fa(W.L.length),S.n+' · '+fa(W.n)+' نەفەر')}
    else if(W.id==='post'){const g=W.L[W.i];W.st='go';const o=h.who(...g);this.aim([o||'ماڵی '+fa(W.i+1),g[0],g[1]]);h.toast('کارتۆنی '+fa(W.i+1)+'/'+fa(W.L.length),o?'بۆ '+o:first?'ببە بۆ ماڵەکە':'بڕۆ بۆ ماڵی دواتر')}
    else{W.st='go';const o=h.who(...W.g);this.aim([o||'نەخۆشەکە',W.g[0],W.g[1]]);h.toast(o?o+' ئەمبولانسیان دەوێت':'بانگەواز بۆ ئەمبولانس','نەخۆشێک چاوەڕێتە، زوو بگەرێ')}W.max=(W.max||0)+(h.left()||400)/8+(W.id==='amb'?25:40)}
  /* clears away whoever and whatever belongs to it */
  over(){const W=this.W,h=this.h;if(!W)return;this.W=null;if(W.D)h.endNav(W.D);for(const a of W.A)if(h.town.L.includes(a)){a.keep=0;h.soc.free(a);h.town.join(a)}if(W.box){drop(W.box);this.rest()}if(W.lamp)W.lamp=null}
  quit(){const W=this.W,h=this.h;if(!W)return;const id=W.id,st=W.st,o=W.old;this.over();if(st==='to')return h.toast('وازت لێ هێنا','');h.cr.finish(id,.1,0,{who:JOB[id].n,left:1});if(o)this.end_={id,old:o}}
  finish(q,parts,base){const W=this.W,id=W.id,o=W.old;this.over();this.h.cr.finish(id,q,base??JOB[id].pay,{who:JOB[id].n,parts});this.end_={id,old:o}}
  do(k){const h=this.h,W=this.W,q=k.split(':');if(q[1]==='take')this.take(q[2]);else if(q[1]==='quit')this.quit();else if(q[1]==='home'){const e=this.end_;this.end_=null;if(e&&!h.me().foot){const m=h.me();h.mount(e.old,m.x,m.z,m.yaw);h.toast('ئۆتۆمبێلەکەت گەڕایەوە','')}}
    else if(q[1]==='again'){const e=this.end_;if(e)this.take(e.id)}else if(!W)return;else if(q[1]==='begin'&&W.st==='to')this.begin();
    else if(q[1]==='lift'){W.has=1;this.carton(W);h.sfx('step');h.toast('کارتۆنەکەت هەڵگرت','بیبە بۆ بەردەرگاکە')}
    else if(q[1]==='give')this.give(W);
    else if(q[1]==='aid'&&!h.cr.sk){const S=['پشکنینی بۆ دەکەیت','چارەسەری دەکەیت'];h.cr.fine(['پشکنینی بۆ بکە','چارەسەری بکە'][W.sc.length],W.sc.length,v=>{if(this.W!==W)return;h.hands(S[W.sc.length],2.4,()=>{if(this.W!==W)return;W.sc.push(v);if(W.sc.length>1)this.load(W)},[W.p[0],W.p[1]])})}}
  /* ── driving with others aboard ── */
  soft(W,dt,m,hard){const acc=Math.abs(m.v-W.v)/Math.max(dt,.004);W.v=m.v;W.ac+=(acc-W.ac)*Math.min(1,dt*6);let bad=W.ac>LEAN?dt*.2*hard:m.v>24?dt*.03*hard:0;const d=this.h.dmg();if(d>W.dm+.004){bad+=(.1+(d-W.dm))*hard;W.hit=1}W.dm=d;W.hap=clamp(W.hap-bad,0,1);W.sy-=dt;return bad>0&&W.sy<0?(W.sy=6,true):false}
  late(W){return clamp(1.25-Math.max(0,W.t-W.max)/W.max,0,1)}
  /* ── the bus ── */
  door(m){const o=m.hw+.6,f=m.hl*.3;return[m.x-m.lx*o+m.fx*f,m.z-m.lz*o+m.fz*f]}
  wait(W,S,m){const h=this.h,n=W.i===W.L.length-1?0:2+(Math.random()*3|0);S.in=n;for(let i=0;i<n;i++){const o=Math.min(1.5,.5+S.w*.4),l=(i-n/2)*1.1+3,x=S.x+S.tx*l-S.tz*o,z=S.z+S.tz*l+S.tx*o,a=h.town.add(pick(Math.random()<.65?MEN:WOMEN),x,h.foot(x,z),z,Math.atan2(S.tz,-S.tx));if(!a)continue;a.keep=1;W.A.push(a);h.soc.take(a,()=>{if(!a.go)return h.soc.stand(a,S.x+S.tz*3,S.z-S.tx*3,'idle',this.dt);const q=h.me(),p=this.door(q);const g=h.soc.to(a,p[0],p[1],.55,true);if(g&&(a.gt=(a.gt||0)+this.dt)<9)return g;this.gone(W,a);W.n++;h.sfx('step');return null})}}
  gone(W,a){const i=W.A.indexOf(a);if(i>=0)W.A.splice(i,1);this.h.town.drop(a)}
  bus(W,dt,m){const h=this.h,S=W.L[W.i],d=hyp(m.x-S.x,m.z-S.z),last=W.i===W.L.length-1;if(this.soft(W,dt,m,W.n?.8:.2)&&W.n)h.toast(pick(SAY.soft),'نەفەرەکان ناڕازین');
    if(W.st==='go'){if(S.in===undefined&&d<80)this.wait(W,S,m);if(d<11&&m.v<.6){W.st='open';W.dt=0;W.out=last?W.n:Math.min(W.n,1+(Math.random()*2|0));W.nx=.6;h.sfx('open');for(const a of W.A)a.go=1;if(W.A[0])h.soc.say(W.A[0],SAY.up,2.5);W.in0=W.A.length}return d<26&&m.v>.6?['لە وێستگەکە ڕابگرە',[]]:null}
    W.dt+=dt;if(m.v>1.6){/* drove off with the door open */W.hap=clamp(W.hap-.15,0,1);h.toast('دەرگاکە هێشتا کراوەیە!','چاوەڕێ بکە تا هەموو سوار دەبن');for(const a of[...W.A]){a.go=0;a.keep=0;h.soc.free(a);h.town.join(a)}W.A=[];return this.on_(W)}
    if((W.nx-=dt)<0&&W.out>0){W.nx=1.1;W.out--;W.n--;W.done++;const p=this.door(m),a=h.town.add(pick(Math.random()<.65?MEN:WOMEN),p[0],h.foot(p[0],p[1]),p[1],Math.atan2(-m.lx,-m.lz));if(a)h.town.join(a);h.sfx('step')}
    if(W.dt>2.2&&!W.out&&!W.A.length||W.dt>15){W.n+=Math.max(0,(S.in||0)-W.in0);for(const a of[...W.A]){this.gone(W,a);W.n++}while(W.out>0){W.out--;W.n--;W.done++}h.sfx('close');return this.on_(W)}
    return['نەفەرەکان '+(W.out?'دادەبەزن':'سوار دەبن')+'… چاوەڕێ بکە',[]]}
  on_(W){if(W.i<W.L.length-1){W.i++;this.next();return null}const t=this.late(W);this.finish(W.hap*.7+t*.3,[['لێخوڕینی ئارام',W.hap],['لە کاتی خۆیدا',t]],JOB.bus.pay+W.done*4);return null}
  /* ── parcels ── */
  rear(W){const o=W.car.o,q=o.quaternion,v=new T.Vector3(0,0,W.car.g.userData.hl+.7).applyQuaternion(q);return[o.position.x+v.x,o.position.z+v.z]}
  carton(W){if(W.box)return;const g=W.box=new T.Group(),b=new T.Mesh(new T.BoxGeometry(.46,.34,.36),mat(0xb08a5a,{r:.92})),t=new T.Mesh(new T.BoxGeometry(.07,.344,.364),mat(0xd9c9a2,{r:.45}));b.castShadow=true;g.add(b,t);this.h.scene.add(g)}
  rest(){const ik=this.h.body().ik;if(ik)for(const k of ik)k.w=0}
  hold(W){const p=this.h.body(),s=Math.sin(p.yaw),c=Math.cos(p.yaw);W.box.position.set(p.x+s*.42,p.y+1.08,p.z+c*.42);W.box.rotation.y=p.yaw;if(p.ik){this.h.soc.arm(p,p.ik,.21,1,.42,1);this.h.soc.arm(p,p.ik,-.21,1,.42,1)}}
  give(W){const h=this.h,g=W.L[W.i],m=h.me(),p=h.road(g[0],g[1]),y=Math.atan2(p[0]-g[0],p[1]-g[1]),x=g[0]+Math.sin(y)*.5,z=g[1]+Math.cos(y)*.5,ok=clamp(W.hap,0,1);W.good.push(ok);W.has=0;drop(W.box);W.box=null;this.rest();h.sfx('coin');const a=h.town.add(pick(Math.random()<.5?MEN:WOMEN),x,h.foot(x,z),z,Math.atan2(m.x-x,m.z-z));if(a){a.keep=0;let t=4;h.soc.take(a,()=>{if((t-=this.dt)<0){h.town.drop(a);return null}return h.soc.stand(a,m.x,m.z,'talk',this.dt)});h.soc.say(a,ok>.6?SAY.got:SAY.broke,3)}W.hap=1;
    if(++W.i<W.L.length)this.next();else{const c=W.good.reduce((a,b)=>a+b)/W.good.length,t=this.late(W);this.finish(c*.65+t*.35,[['کارتۆنەکان ساغن',c],['لە کاتی خۆیدا',t]])}}
  post(W,dt,m){const h=this.h,g=W.L[W.i],D=hyp(m.x-g[0],m.z-g[1]);if(!m.foot){if(W.has){W.has=0;drop(W.box);W.box=null}if(this.soft(W,dt,m,.7)&&W.hit){W.hit=0;h.toast('کارتۆنەکان بەر یەک کەوتن!','بە هێواشی لێخوڕە')}return D<28?[m.v<1?'دابەزە و کارتۆنەکە لە پشتی ڤانەکە هەڵبگرە':'لێرە ڕابگرە',[]]:null}
    W.v=0;if(W.has){this.hold(W);return D<3.4?['',[['d:give','بیدە بە خاوەن ماڵ']]]:['کارتۆنەکە ببە بۆ بەردەرگاکە · '+fa(D)+' م',[]]}const r=this.rear(W),d=hyp(m.x-r[0],m.z-r[1]);return D>60?['سواری ڤانەکە ببە و بڕۆ بۆ '+W.D[0],[]]:d<2.6?['',[['d:lift','کارتۆنەکە هەڵبگرە']]]:['بڕۆ پشتی ڤانەکە بۆ کارتۆنەکە',[]]}
  /* ── the ambulance ── */
  dress(W){const c=W.car,g=new T.Group(),G=c.g.userData,s=G.s,R=s.cab.roof.reduce((a,b)=>a[1]>b[1]?a:b),L=[];for(const q of[-1,1]){const b=new T.Mesh(new T.BoxGeometry(.42,.13,.24),mat(q<0?0x1a4fd0:0xd01a1a,{r:.25,e:q<0?0x2a6bff:0xff2020}));b.position.set(q*.3,R[1]+.1,s.cab.z0+1.05);g.add(b);L.push(b.material)}const base=new T.Mesh(new T.BoxGeometry(1.1,.05,.3),mat(0x16181b,{r:.5}));base.position.set(0,R[1]+.03,s.cab.z0+1.05);g.add(base);
    const v=document.createElement('canvas');v.width=512;v.height=128;const x=v.getContext('2d');x.fillStyle='#ffffff';x.font='800 84px Vazirmatn,sans-serif';x.textAlign='center';x.textBaseline='middle';x.fillText('ئەمبولانس',256,68);const t=new T.CanvasTexture(v);t.anisotropy=8;t.colorSpace=T.SRGBColorSpace;const hz=s.L*.16;for(const q of[-1,1]){const e=new T.Mesh(new T.PlaneGeometry(1.15,.2875),new T.MeshStandardMaterial({map:t,transparent:true,roughness:.4,polygonOffset:true,polygonOffsetFactor:-2}));e.position.set(q*(G.w(hz)+.03),s.top[3][1]*.66,hz);e.rotation.y=q*Math.PI/2;g.add(e)}c.body.add(g);W.lamp=L}
  sick(W){const h=this.h,g=W.g,p=h.road(g[0],g[1]),y=Math.atan2(p[0]-g[0],p[1]-g[1]),x=g[0]+Math.sin(y)*1.2,z=g[1]+Math.cos(y)*1.2,a=h.town.add(pick(['m4','m1','w2','m5'].filter(k=>h.has(k))),x,h.foot(x,z),z,y),X=x+Math.cos(y)*1.5,Z=z-Math.sin(y)*1.5,b=h.town.add(pick(MEN.concat(WOMEN).filter(k=>h.has(k))),X,h.foot(X,Z),Z,y);W.p=[x,z];W.seen=1;
    const act=(q,f)=>{if(!q)return;q.keep=1;W.A.push(q);h.soc.take(q,()=>{if(q.go){const r=this.rear(W),n=h.soc.to(q,r[0],r[1],.8);if(n&&(q.gt=(q.gt||0)+this.dt)<14)return n;this.gone(W,q);return null}const m=h.me();return f(m)})};act(a,()=>h.soc.stand(a,p[0],p[1],'floor',this.dt));act(b,m=>h.soc.stand(b,m.x,m.z,hyp(m.x-X,m.z-Z)>9?'wave':'listen',this.dt));W.a=a;W.b=b}
  load(W){const h=this.h;W.st='in';W.lt=0;if(W.a&&h.town.L.includes(W.a))h.soc.say(W.a,SAY.ok,2.5);for(const a of W.A)a.go=1;h.sfx('door')}
  amb(W,dt,m){const h=this.h;W.bl=(W.bl||0)+dt;const on=this.wail,f=W.bl*2.2%1;W.lamp&&W.lamp.forEach((l,i)=>l.emissiveIntensity=W.st!=='to'&&(f<.5)===!i?14:.15);if(!m.foot){if(this.soft(W,dt,m,W.st==='back'?1:0)&&W.st==='back')h.toast('هێواشتر، نەخۆشەکە ئازاری هەیە!','')}else W.v=0;if(on&&(W.sn=(W.sn||0)-dt)<0){W.sn=1.15;h.sfx('siren',.3)}
    if(W.st==='go'){const d=hyp(m.x-W.g[0],m.z-W.g[1]);if(d<80&&!W.seen&&h.town.on){this.sick(W)}if(!W.seen)return null;if(d<30&&!W.hi&&W.b){W.hi=1;h.soc.say(W.b,SAY.help,3)}if(!m.foot)return d<28?[m.v<1?'دابەزە لای نەخۆشەکە':'لێرە ڕابگرە',[]]:null;const e=hyp(m.x-W.p[0],m.z-W.p[1]);if(e<3.2&&!W.w1&&W.a){W.w1=1;h.soc.say(W.a,[W.ill],3)}return e<3.2?['',[['d:aid',['پشکنینی بۆ بکە','چارەسەری بکە'][W.sc.length]+' '+fa(W.sc.length+1)+'/٢']]]:d<60?['بڕۆ لای نەخۆشەکە',[]]:null}
    if(W.st==='in'){W.lt+=dt;if(!W.A.length||W.lt>16){for(const a of[...W.A])this.gone(W,a);W.st='back';W.hap=1;this.aim(JOB.amb.at.slice());W.max+=(h.left()||500)/9+20;h.sfx('close');h.toast('نەخۆشەکە لەناو ئەمبولانسەکەیە','بە خێرایی و بە ئارامی بیبە بۆ نەخۆشخانە');return null}return['نەخۆشەکە سوار دەبێت…',[]]}
    if(m.foot)return['سواری ئەمبولانسەکە ببەرەوە',[]];const D=JOB.amb.at,d=hyp(m.x-D[1],m.z-D[2]);if(d<20){if(m.v<.7){const s=(W.sc[0]+W.sc[1])/2,t=this.late(W);this.finish(s*.35+W.hap*.3+t*.35,[['چارەسەری سەرەتایی',s],['لێخوڕینی ئارام',W.hap],['لە کاتی خۆیدا',t]]);return null}return['لەبەردەم نەخۆشخانە ڕابگرە',[]]}return null}
  /* ── every frame; returns [text, buttons] for the box, or null ── */
  update(dt,m,city){this.dt=dt;const W=this.W,h=this.h;if(!W){const e=this.end_;if(!e||!city||h.hand())return null;if(m.foot||h.car().k!==JOB[e.id].car){this.end_=null;return null}return m.v<1.5?['',[['d:again','جارێکی تر'],['d:home','ئۆتۆمبێلەکەم بگەڕێنەوە']]]:null}
    if(!city||m.dead){const go=W.st==='to';if(go||!city)this.over();else this.quit();return null}W.t+=dt;if(!h.nav_(W.D)&&(W.re-=dt)<0){W.re=5;if(hyp(m.x-W.D[1],m.z-W.D[2])>24)h.nav(W.D)}
    if(W.st==='to'){const d=hyp(m.x-W.D[1],m.z-W.D[2]);if(h.hand())return null;return d<16&&m.v<3?['',[['d:begin',JOB[W.id].b],['d:quit','وازی لێ بهێنە']]]:null}
    if(!m.foot&&h.car()!==W.car||m.foot&&hyp(m.x-W.car.o.position.x,m.z-W.car.o.position.z)>170){h.toast('کارەکەت بەجێهێشت','');this.quit();return null}
    if(W.t>W.max*3+240){h.toast('زۆر درەنگ بوو','');this.quit();return null}
    if(m.foot&&W.id==='bus')return['بگەڕێوە ناو پاسەکە',[]];const r=this[W.id](W,dt,m);return h.hand()?null:r}
  /* rows for the panel of jobs */
  list(){const W=this.W,ku=this.h.ku,cr=this.h.cr;if(W)return[['',JOB[W.id].n,W.st==='to'?'بڕۆ بۆ '+JOB[W.id].at[0]:'کارەکە بەردەوامە',[['d:quit','وازی لێ بهێنە']]]];return Object.keys(JOB).map(id=>{const J=JOB[id],no=cr.shut(id,J.need);return['',J.n,(no||J.s)+' · '+ku(cr.fee(id,J.pay)),no?[]:[['d:take:'+id,'وەریبگرە']]]})}
}

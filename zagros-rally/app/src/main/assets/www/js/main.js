import {T,Gfx,THEMES,U,clamp,lerp,smooth,hash} from './gfx.js';
import {World,LANES,HALF} from './world.js';
import {Car,carGeo,truckGeo,carMat,shadowMat} from './cars.js';
import * as au from './audio.js';

const $=i=>document.getElementById(i),ku=n=>String(Math.floor(n)).replace(/\B(?=(\d{3})+$)/g,'٬').replace(/\d/g,d=>'٠١٢٣٤٥٦٧٨٩'[d]),rnd=(a,b)=>a+Math.random()*(b-a),pick=a=>a[Math.random()*a.length|0];
/* ── content ── */
const CARS=[
 {k:'coupe',n:'شاهۆ',d:'کوپێی وەرزشی، هاوسەنگ لە هەموو شتێکدا',cost:0,v:66,a:15,h:.62,nos:.5},
 {k:'sedan',n:'بابان',d:'سێدانی هێمن و دامەزراو بۆ ڕێگای درێژ',cost:900,v:69,a:14.5,h:.72,nos:.55},
 {k:'suv',n:'هەڵگورد',d:'بەهێزی چیا، بەرگەی لێدان دەگرێت',cost:2500,v:71,a:16.5,h:.6,nos:.6,tough:.5},
 {k:'gt',n:'زاگرۆس GT',d:'ئۆتۆمبێلی سوپەر بە بزوێنەری پشتەوە',cost:7000,v:82,a:20,h:.84,nos:.75},
 {k:'hyper',n:'نەورۆز X',d:'خێراترین ئۆتۆمبێلی چیاکان',cost:18000,v:93,a:25,h:.95,nos:1}];
const COLS=['#c8102e','#f2a900','#0b4fb3','#0c7a4b','#e9ecef','#16181d','#5d2a91','#d9541e'];
const MODES=[{k:'one',n:'ڕێگای بێکۆتایی',d:'لە نێوان ئۆتۆمبێلەکاندا تێپەڕە و دوور بڕۆ'},{k:'two',n:'دوو ئاراستە',d:'بەرامبەرت دێن! خاڵەکان دوو هێندەن'},{k:'time',n:'پێشبڕکێی کات',d:'پێش تەواوبوونی کات بگە خاڵی پشکنین'}];
const UPS=[{k:'e',n:'بزوێنەر'},{k:'h',n:'فەرمان'},{k:'n',n:'نایترۆ'}];
const KEY='zagros-rally-1';let S={coins:300,own:['coupe'],car:'coupe',col:{},up:{},best:{},mode:'one',theme:-1,ctl:'btn',snd:true,mus:true,q:-1,runs:0};
try{const o=JSON.parse(localStorage.getItem(KEY));if(o)Object.assign(S,o)}catch(e){}
const save=()=>{try{localStorage.setItem(KEY,JSON.stringify(S))}catch(e){}};
au.snd.on=S.snd;au.snd.music=S.mus;
const spec=k=>{const c=CARS.find(c=>c.k===k),u=S.up[k]||{};return{...c,v:c.v*(1+.03*(u.e||0)),a:c.a*(1+.06*(u.e||0)),h:Math.min(1.15,c.h+.06*(u.h||0)),nos:c.nos+.14*(u.n||0)}};

/* ── boot ── */
const g=new Gfx($('c')),w=new World(g),cam=g.cam,V=new T.Vector3(),V2=new T.Vector3(),UPV=new T.Vector3(0,1,0);
let qual=S.q>=0?S.q:2,autoS=1;g.quality(qual);
function resize(){const W=innerWidth||1,H=innerHeight||1,cap=[620,860,1080][qual];g.scale=S.q<0?autoS:1;g.size(W,H,Math.min(devicePixelRatio||1,cap/Math.min(W,H)));document.body.classList.toggle('port',H>W)}
addEventListener('resize',resize);resize();

let car,mode='menu',P,time=0,themeNow=0,tunT=0,expo=1,showCar=0;
function setTheme(i){themeNow=i;g.theme(i)}
function mountCar(k){if(car){g.scene.remove(car.o);car.dispose()}car=new Car(k,S.col[k]||COLS[CARS.findIndex(c=>c.k===k)]);g.scene.add(car.o)}

/* ── particles ── */
class Pts{constructor(n,add){this.n=n;this.i=0;this.d=[];const G=this.G=new T.BufferGeometry();this.p=new Float32Array(n*3);this.c=new Float32Array(n*4);this.s=new Float32Array(n);G.setAttribute('position',new T.BufferAttribute(this.p,3));G.setAttribute('aC',new T.BufferAttribute(this.c,4));G.setAttribute('aS',new T.BufferAttribute(this.s,1));
  this.m=new T.Points(G,new T.ShaderMaterial({transparent:true,depthWrite:false,blending:add?T.AdditiveBlending:T.NormalBlending,uniforms:{uH:{value:500}},vertexShader:'attribute vec4 aC;attribute float aS;varying vec4 v;uniform float uH;void main(){v=aC;vec4 p=modelViewMatrix*vec4(position,1.);gl_Position=projectionMatrix*p;gl_PointSize=min(aS*uH/max(-p.z,.1),220.);}',fragmentShader:'varying vec4 v;void main(){float d=length(gl_PointCoord-.5)*2.;float a=smoothstep(1.,'+(add?'.2':'.0')+',d);if(a*v.a<.004)discard;gl_FragColor=vec4(v.rgb,v.a*a);}'}));this.m.frustumCulled=false;g.scene.add(this.m);for(let i=0;i<n;i++)this.d.push({l:0})}
  add(x,y,z,vx,vy,vz,l,s,gr,c,a,gv=0){Object.assign(this.d[this.i],{x,y,z,vx,vy,vz,l,m:l,s,gr,c,a,gv});this.i=(this.i+1)%this.n}
  up(dt){const o=this.org=car?car.o.position:V.set(0,0,0);this.m.position.copy(o);this.m.material.uniforms.uH.value=g.rt.height*1.1;this.d.forEach((q,i)=>{if(q.l<=0){this.s[i]=0;this.c[i*4+3]=0;return}q.l-=dt;q.vy-=q.gv*dt;q.x+=q.vx*dt;q.y+=q.vy*dt;q.z+=q.vz*dt;const t=Math.max(q.l/q.m,0);this.p[i*3]=q.x-o.x;this.p[i*3+1]=q.y-o.y;this.p[i*3+2]=q.z-o.z;this.s[i]=q.s+q.gr*(1-t);this.c[i*4]=q.c[0];this.c[i*4+1]=q.c[1];this.c[i*4+2]=q.c[2];this.c[i*4+3]=q.a*t});for(const k in this.G.attributes)this.G.attributes[k].needsUpdate=true}}
const smoke=new Pts(140,false),sparks=new Pts(200,true);
/* rain streaks and snowflakes, wrapped around the camera on the GPU */
const wx=(n,line)=>{const p=[],e=[];for(let i=0;i<n;i++){const a=[Math.random(),Math.random(),Math.random()];for(let k=0;k<(line?2:1);k++){p.push(...a);e.push(k)}}const G=new T.BufferGeometry();G.setAttribute('position',new T.Float32BufferAttribute(p,3));G.setAttribute('e',new T.Float32BufferAttribute(e,1));
  const m=new T.ShaderMaterial({transparent:true,depthWrite:false,uniforms:{o:{value:new T.Vector3()},vl:{value:new T.Vector3()},uTime:U.uTime,uH:{value:500}},vertexShader:`attribute float e;uniform vec3 o,vl;uniform float uTime,uH;varying float a;void main(){vec3 B=vec3(34.,18.,34.);vec3 q=position*B+vec3(0.,-${line?'19.':'2.6'}*uTime,0.)*(.8+.4*position.x);${line?'':'q.xz+=sin(uTime*1.3+position.yx*40.)*.6;'}q=mod(q-o,B)-B*.5;vec3 w=o+q;${line?'w+=e*(vec3(0.,19.,0.)+vl)*.017;':''}vec4 p=viewMatrix*vec4(w,1.);gl_Position=projectionMatrix*p;a=smoothstep(17.,8.,length(q))*smoothstep(.6,2.5,-p.z);${line?'':'gl_PointSize=uH*.055/max(-p.z,.5);'}}`,fragmentShader:line?'varying float a;void main(){gl_FragColor=vec4(.75,.82,.9,a*.34);}':'varying float a;void main(){float d=length(gl_PointCoord-.5)*2.;gl_FragColor=vec4(1.1,1.12,1.18,a*smoothstep(1.,.3,d)*.9);}'});
  const o=line?new T.LineSegments(G,m):new T.Points(G,m);o.frustumCulled=false;o.visible=false;g.scene.add(o);return o};
const rain=wx(1100,1),snow=wx(1100,0);

/* ── traffic ── */
const TT=[['sedan',3],['hatch',3],['suv',2],['pick',1.5],['van',1],['truck',1.4],['taxi',1.6]],TG={},TC=['#d8dade','#9aa0a6','#20242a','#7a1420','#1f3f77','#e6e1d3','#4c5a4a','#b9b4a8'];
const tgeo=k=>TG[k]||(TG[k]=k==='truck'?truckGeo():carGeo(k,0,true));
let tr=[];
function makeTraffic(){for(const[k,n]of TT){for(let i=0;i<Math.ceil(n*1.35);i++){const t=k==='taxi'?'sedan':k,G=tgeo(t),m=carMat(G,t,k==='taxi'?'#f2a80c':pick(TC),k==='taxi'?1:0);const o=new T.Group(),e=new T.Mesh(G,m);e.castShadow=true;e.receiveShadow=true;o.add(e);const s=new T.Mesh(new T.PlaneGeometry(G.userData.hw*2.8,G.userData.hl*2.4).rotateX(-Math.PI/2),shadowMat);s.position.y=.025;s.renderOrder=2;o.add(s);o.visible=false;g.scene.add(o);tr.push({o,m,u:m.userData.u,hw:G.userData.hw,hl:G.userData.hl,k,on:false})}}}
makeTraffic();
function spawn(s,li,dir){const f=tr.filter(t=>!t.on);if(!f.length)return;for(const t of tr)if(t.on&&t.li===li&&Math.abs(t.s-s)<t.hl+11)return;const t=pick(f);t.on=true;t.s=s;t.li=li;t.x=LANES[li];t.dir=dir;t.v=(dir>0?[30,27,24.5,21.5][li]:27)*(t.k==='truck'?.86:1)+rnd(-1.5,1.5);t.near=0;t.ind=0;t.lc=rnd(4,14);t.fly=0;t.bump=0;t.o.visible=true;t.o.rotation.set(0,0,0);t.passed=dir>0?s<P.s:false;t.u.uInd.value=0;t.u.uCol.value.set(t.k==='taxi'?'#f2a80c':pick(TC))}
/* ── coins & checkpoint gate ── */
const coinG=(()=>{const a=new T.CylinderGeometry(.42,.42,.09,28).rotateX(Math.PI/2);return a})(),coinM=new T.MeshStandardMaterial({color:0xffb31a,metalness:1,roughness:.22,emissive:0xff9a00,emissiveIntensity:.45});
const coins=new T.InstancedMesh(coinG,coinM,60);coins.frustumCulled=false;coins.castShadow=true;g.scene.add(coins);let cl=[];
const gate=new T.Group();{const m=new T.MeshStandardMaterial({color:0x101418,emissive:0x18e0c0,emissiveIntensity:3}),b=(w,h,d,x,y)=>{const e=new T.Mesh(new T.BoxGeometry(w,h,d),m);e.position.set(x,y,0);gate.add(e)};b(.3,7,.3,-9.1,3.5);b(.3,7,.3,9.1,3.5);b(18.5,.3,.3,0,7);b(18.5,.12,.3,0,5.6);gate.visible=false;g.scene.add(gate)}

/* ── run state ── */
function newRun(){
  const c=spec(S.car);P={s:0,u:1.8,uc:1.8,v:16,st:0,yaw:0,c,nos:.5,nosOn:false,score:0,combo:0,ct:0,coins:0,near:0,best:0,top:0,hurt:0,sh:0,t:0,spawnS:170,coinS:260,crash:0,spin:0,hop:0,vy:0,rev:0,inv:0,time:48,cp:1,over:false,br:0,gear:1,count:3.2,skid:0,pitch:0,ci:0,tf:null,dist:0};
  for(const t of tr){t.on=false;t.o.visible=false}cl=[];coins.count=0;U.uTwo.value=S.mode==='two'?1:0;
  car.u.uHurt.value=0;gate.visible=S.mode==='time';gate.s=1000;
}
const inp={l:0,r:0,b:0,n:0,tilt:0};
function drive(dt){
  P.t+=dt;const c=P.c,two=S.mode==='two';
  if(P.count>-1){const a=Math.ceil(P.count);P.count-=dt;if(P.count>-.5&&Math.ceil(P.count)!==a)au.sfx(P.count<=0?'go':'tick')}
  let si=inp.r-inp.l;if(S.ctl==='tilt')si=clamp(si+inp.tilt,-1,1);
  P.st+=(si-P.st)*(1-Math.exp(-dt*(si?6.5:9)*(.75+c.h*.5)));
  const grip=1-U.uWet.value*.12-(U.uSnow.value?.14:0);
  if(P.nosOn&&(!inp.n||P.nos<=0))P.nosOn=false;if(inp.n&&P.nos>.12&&!P.nosOn){P.nosOn=true;buzz(20)}
  const vm=c.v*(P.nosOn?1.24:1),ac=(P.nosOn?c.a*1.5+8:c.a)*(1-(P.v/vm)**2);
  P.br+=((inp.b?1:0)-P.br)*(1-Math.exp(-dt*14));
  P.v+=(ac*(1-P.br)-34*grip*P.br-(P.v>vm?6:0))*dt;P.v=Math.max(P.v,9);
  if(P.nosOn)P.nos=Math.max(0,P.nos-dt*.26/(.55+c.nos*.6));else P.nos=Math.min(1,P.nos+dt*.018);
  const a=w.at(P.s),lat=P.st*(7.5+P.v*.085)*(.72+c.h*.42)*grip*Math.min(1,P.v/22);
  P.u+=(lat-a.k*P.v*P.v*.24)*dt;P.s+=P.v*dt;P.yaw+=((lat/Math.max(P.v,14))*1.05-P.yaw)*(1-Math.exp(-dt*9));P.skid=Math.max(0,Math.abs(P.st)*P.v/70-.45)+P.br*(P.v>25?.8:0);
  const lim=HALF-P.hw+.25;if(Math.abs(P.u)>lim){const sd=Math.sign(P.u);P.u=sd*lim;P.st*=.3;P.v*=1-.55*dt;P.sh=Math.max(P.sh,.25);P.hurt+=dt*.12*(1-(c.tough||0));for(let i=0;i<2;i++)spark(sd*P.hw,.5);if(time-(P.scr||0)>.22){P.scr=time;au.sfx('scrape');buzz(25);P.combo=0}}
  P.top=Math.max(P.top,P.v);P.dist=P.s;P.score+=P.v*dt*.28*(P.v>c.v*.8?1.6:1)*(two?2:1);P.hurt=Math.max(0,P.hurt-dt*.012);P.ct-=dt;if(P.ct<=0)P.combo=0;P.inv-=dt;
  /* a tunnel hides the change of weather and time of day */
  const f=w.inTun(P.s);if(f&&P.tf!==f.id&&P.s>f.s0+f.s1*.0+(f.s1-f.s0)*.5){P.tf=f.id;let n;do n=Math.random()*THEMES.length|0;while(n===themeNow);setTheme(n);toast(THEMES[n].n)}
  if(S.mode==='time'&&P.count<=0){const o=Math.ceil(P.time);P.time-=dt;if(P.time<6&&Math.ceil(P.time)!==o)au.sfx('tick');if(P.s>gate.s){P.cp++;gate.s+=1000;const b=Math.max(12.5,19.5-P.cp*.45);P.time+=b;P.score+=300;toast('خاڵی پشکنین','+'+ku(b)+' چرکە');au.sfx('check')}if(P.time<=0){P.time=0;finish()}}
  if(P.hurt>=1)crash(null);
  /* spawn */
  while(P.spawnS<P.s+620){const d=clamp(P.s/9000,0,1),s=P.spawnS,n=Math.random()<.26+d*.3?2:1,ls=[0,1,2,3].sort(()=>Math.random()-.5).slice(0,n);for(const l of ls)spawn(s+rnd(-8,8),l,two&&l<2?-1:1);P.spawnS+=lerp(84,38,d)*(S.mode==='time'?1.25:1)*rnd(.75,1.3)}
  while(P.coinS<P.s+420){const l=pick(LANES),n=5+(Math.random()*4|0);for(let i=0;i<n;i++)if(cl.length<60)cl.push({s:P.coinS+i*7,u:l});P.coinS+=150+Math.random()*170}
}
function spark(x,y){const a=car.o.rotation.y,c=Math.cos(a),s=Math.sin(a),z=rnd(-1.6,1.6),o=car.o.position,fx=-s,fz=-c,v=P.v*rnd(.5,.95);sparks.add(o.x+c*x+s*z*-1,o.y+y,o.z-s*x+c*z*-1,fx*v+rnd(-3,3),rnd(1,6),fz*v+rnd(-3,3),rnd(.25,.6),rnd(.05,.13),0,[4,rnd(1.4,2.4),.5],1,14)}
function traffic(dt){
  for(const t of tr){if(!t.on)continue;
    if(t.fly>0){t.fly+=dt;t.y=Math.max(0,t.y+t.vy*dt);t.vy-=18*dt;if(t.y===0){t.vy*=-.3;t.v*=1-2*dt;t.rx*=.94}t.r+=t.rx*dt;t.x=clamp(t.x+t.vx*dt,-8,8)}
    else{
      for(const o of tr)if(o!==t&&o.on&&o.dir===t.dir&&Math.abs(o.x-t.x)<2.2){const d=(o.s-t.s)*t.dir;if(d>0&&d<o.hl+t.hl+9)t.v+=(Math.min(t.v,o.v-.5)-t.v)*Math.min(1,dt*3)}
      t.lc-=dt;if(t.lc<1.3&&!t.ind&&t.dir>0&&t.k!=='truck'){const n=t.li+(Math.random()<.5?-1:1),lo=S.mode==='two'?2:0;t.lc=rnd(6,16);if(n>=lo&&n<4&&(!tr.some(o=>o!==t&&o.on&&o.li===n&&Math.abs(o.s-t.s)<18))&&(t.s-P.s>55||t.s<P.s-15)){t.ind=Math.sign(n-t.li);t.li=n;t.wait=.9}}
      if(t.ind){t.wait-=dt;if(t.wait<0){const d=LANES[t.li]-t.x;t.x+=clamp(d,-1.9*dt,1.9*dt);if(Math.abs(d)<.05)t.ind=0}}
      t.u.uInd.value=t.ind&&(time*2.6%1<.5)?t.ind:0;
      t.x+=t.bump*dt;t.bump*=1-3*dt;if(!t.ind)t.x+=(LANES[t.li]-t.x)*dt*.8;
    }
    t.s+=t.v*t.dir*dt;
    const ds=t.s-P.s;if(ds<-60||ds>760){t.on=false;t.o.visible=false;continue}
    const a=w.at(t.s),h=a.h+(t.dir<0?Math.PI:0),yw=t.ind&&t.wait<0?Math.sign(LANES[t.li]-t.x)*.05:0;w.pos(t.s,t.x,(t.fly?t.y:0),t.o.position);t.o.rotation.set(Math.atan(a.g)*t.dir,-h-yw-(t.r||0)*(t.fly?1:0),t.fly?t.r*.8:0,'YXZ');
    t.u.uLite.value=U.uNight.value>.4||w.inTun(t.s)?1:0;t.u.uBrake.value=t.fly?1:0;
    if(mode!=='run'||P.over||t.fly)continue;
    const du=P.u-t.x,gap=Math.abs(du)-P.hw-t.hw;
    if(!t.passed&&ds*1<0&&(t.dir<0||P.v>t.v)){t.passed=true;if(gap<1.35&&gap>-.1&&P.v>30){P.near++;P.combo=Math.min(P.combo+1,20);P.ct=4.2;const q=50*P.combo*(t.dir<0?2:1);P.score+=q;P.nos=Math.min(1,P.nos+.13);pop(P.combo,q);au.sfx('near',Math.min(P.combo,12));if(Math.random()<.25)au.sfx('horn');buzz(15)}else if(gap<5)au.sfx('pass')}
    if(Math.abs(ds)<P.hl+t.hl-.2&&gap<-.06&&P.inv<=0){
      const rel=P.v-t.v*t.dir,pen=-gap,ln=P.hl+t.hl-Math.abs(ds);
      if(pen<.62&&ln>.5||rel<7&&ln>1.2){const sd=Math.sign(du)||1;P.u+=sd*(pen+.05);P.st=sd*.35;P.v*=.93;t.bump=-sd*4;P.hurt+=.16*(1-(P.c.tough||0));P.sh=.6;for(let i=0;i<14;i++)spark(-sd*P.hw,.6);au.sfx('scrape');buzz(60);P.combo=0}
      else if(rel<9){P.v=Math.max(9,t.v*t.dir-3);P.hurt+=.14;P.sh=.5;au.sfx('scrape');buzz(50)}
      else if(S.mode==='time'){fling(t,rel);P.v=Math.max(12,P.v*.3);P.sh=1.1;P.inv=1.6;P.combo=0;P.hurt=Math.min(.8,P.hurt+.2);au.sfx('crash');buzz(160)}
      else crash(t,rel)}
  }
}
function fling(t,rel){t.fly=.01;t.y=.05;t.vy=3+rel*.07;t.vx=(Math.sign(t.x-P.u)||1)*rnd(1,4);t.rx=rnd(-3,3)+Math.sign(t.x-P.u)*2;t.r=0;t.v=Math.abs(t.v*t.dir+rel*.65);t.dir=1;const o=car.o.position,a=w.at(P.s);for(let i=0;i<46;i++){const z=-P.hl;sparks.add(o.x+Math.sin(a.h)*P.hl+rnd(-1,1),o.y+rnd(.3,1),o.z-Math.cos(a.h)*P.hl+rnd(-1,1),Math.sin(a.h)*P.v*rnd(.2,.9)+rnd(-7,7),rnd(1,9),-Math.cos(a.h)*P.v*rnd(.2,.9)+rnd(-7,7),rnd(.4,1.2),rnd(.05,.16),0,i%3?[4,2,.6]:[1.4,1.6,1.8],1,14)}for(let i=0;i<14;i++)smoke.add(o.x+rnd(-1,1),o.y+.6,o.z+rnd(-1,1),rnd(-2,2)+Math.sin(a.h)*P.v*.3,rnd(.5,2.5),rnd(-2,2)-Math.cos(a.h)*P.v*.3,rnd(.8,1.8),1,4,[.25,.25,.27],.5)}
function crash(t,rel=20){if(P.over)return;P.over=true;P.crash=.001;P.hurt=1;P.sh=1.6;P.vy=2.5+rel*.045;P.spin=(Math.random()<.5?-1:1)*rnd(1.6,3.4);if(t)fling(t,rel);P.v*=.62;P.nosOn=false;au.sfx('crash');buzz(320);$('flash').className='on';setTimeout(()=>$('flash').className='',60)}
function finish(){P.over=true;P.crash=.001;P.soft=1;au.sfx('no')}
const buzz=n=>{try{navigator.vibrate&&navigator.vibrate(n)}catch(e){}};

/* ── placing the car and the camera ── */
const look=new T.Vector3(),eye=new T.Vector3();let fov=60;
function place(dt){
  const a=w.at(P.s);w.pos(P.s,P.u,P.hop,car.o.position);
  car.o.rotation.set(Math.atan(a.g),-a.h-P.yaw-(P.rot||0),0,'YXZ');
  const acc=P.nosOn?.016:0,b=car.body;b.rotation.x+=((P.br*-.022+acc)-b.rotation.x)*Math.min(1,dt*7);b.rotation.z+=(P.st*.034*(P.over?0:1)-b.rotation.z)*Math.min(1,dt*7);b.position.y=Math.sin(time*31)*.0022*P.v/40;
  for(const k of car.w){k.m.rotation.x-=P.v*dt/.34;if(k.f)k.h.rotation.y=-P.st*.3}
  car.sh.material.opacity=1;car.u.uBrake.value=P.br>.2?1:0;car.u.uLite.value=U.uNight.value>.4||tunT>.4?1:0;car.u.uHurt.value=clamp(P.hurt*1.1-.15,0,.9);
}
function camera(dt){
  P.uc+=(P.u-P.uc)*(1-Math.exp(-dt*6.5));P.sh*=Math.exp(-dt*3.6);const q=P.v/90,back=6.1-q*.5+(P.nosOn?1.1:0);P.bk=lerp(P.bk??back,back,Math.min(1,dt*3));
  if(P.over&&!P.soft){const t=P.crash;w.pos(P.s-lerp(6,4.5,smooth(0,2,t)),P.uc+Math.sin(t*.8)*4.4,2.1+t*.5,eye);const y=w.at(P.s-5).y;look.copy(car.o.position).y+=.7}
  else{w.pos(P.s-P.bk,P.uc*.96,2.12-q*.28,eye);w.pos(P.s+13,P.uc*.9+P.st*.5,1.05,look)}
  const r=P.sh*.16+Math.max(0,q-.45)*.02+(P.nosOn?.012:0);eye.x+=Math.sin(time*47)*r;eye.y+=Math.sin(time*59+1)*r*.8;eye.z+=Math.sin(time*53+2)*r;
  cam.position.copy(eye);cam.up.set(0,1,0);cam.lookAt(look);cam.rotateZ(-P.st*.022-P.yaw*.12);
  const ff=(innerHeight>innerWidth?76:56)+q*17+(P.nosOn?9:0);fov+=(ff-fov)*Math.min(1,dt*4);cam.fov=fov;cam.updateProjectionMatrix();
  g.cu.uBlur.value+=((P.nosOn?1:smooth(.55,1.05,q)*.42)-g.cu.uBlur.value)*Math.min(1,dt*4);
}
let orb=.6,drag=0,orbV=.14;
function menuCam(dt){
  if(!drag)orb+=dt*orbV;const a=w.at(P.s),L=innerWidth/innerHeight>1.2,r=L?6.2:9.4,h=.85+.3*Math.sin(orb*.7+1);w.pos(P.s,P.u,.0,V);const th=a.h+orb;eye.set(V.x+Math.sin(th)*r,V.y+h,V.z-Math.cos(th)*r);look.set(V.x,V.y+(L?.86:.1),V.z);
  if(L){V2.subVectors(look,eye).cross(UPV).normalize();const k=1.25;look.addScaledVector(V2,k);eye.addScaledVector(V2,k)}
  cam.position.copy(eye);cam.up.set(0,1,0);cam.lookAt(look);cam.fov=L?40:46;cam.updateProjectionMatrix();g.cu.uBlur.value=0;
}
function lights(dt){
  const inM=mode==='menu'||mode==='set',t=g.t,s=g.sun,p=car.o.position,a=w.at(P.s);V.set(p.x+Math.sin(a.h)*24*(mode==='menu'?0:1),p.y,p.z-Math.cos(a.h)*24*(mode==='menu'?0:1));
  /* snap to shadow texels so that edges do not crawl */
  const tx=76/s.shadow.mapSize.x,r=V2.crossVectors(UPV,t.dir).normalize(),rx=V.dot(r),d=rx-Math.round(rx/tx)*tx;V.addScaledVector(r,-d);
  s.target.position.copy(V);s.position.copy(V).addScaledVector(t.dir,190);
  const it=w.inTun(P.s)?1:0;tunT+=(it-tunT)*Math.min(1,dt*7);U.uTun.value=tunT*.86;s.intensity=t.sun*(1-tunT*.9);expo+=(t.exp*(1-tunT*.12)-expo)*Math.min(1,dt*3);g.cu.uExp.value=expo;g.scene.environmentIntensity=t.env*(1-tunT*.35);
  g.spot.position.copy(p);g.spot.position.y+=.75;V.set(Math.sin(a.h+P.yaw),a.g-.035,-Math.cos(a.h+P.yaw));g.spot.position.addScaledVector(V,1.9);g.spot.target.position.copy(g.spot.position).addScaledVector(V,30);g.spot.intensity=t.night>.8?260:t.night>.3?90:tunT*60;if(inM){g.spot.position.copy(cam.position).y+=1.6;g.spot.target.position.copy(p);g.spot.intensity=t.night>.3?34:0}
  const rn=t.wet>.5&&!it,sn=t.snow>0&&!it;rain.visible=rn;snow.visible=sn;const m=(rn?rain:snow).material.uniforms;m.o.value.copy(cam.position);m.vl.value.set(-Math.sin(a.h)*P.v,0,Math.cos(a.h)*P.v).multiplyScalar(mode==='run'?.55:0);m.uH.value=g.rt.height;
  if(mode==='run'){m.o.value.x+=Math.sin(a.h)*6;m.o.value.z-=Math.cos(a.h)*6}
}
const M4=new T.Matrix4(),Q=new T.Quaternion(),ONE=new T.Vector3(1,1,1);
function coinsUp(dt){
  for(let i=cl.length-1;i>=0;i--){const c=cl[i],d=c.s-P.s;if(d<-12){cl.splice(i,1);continue}if(!P.over&&Math.abs(d)<P.hl+.7&&Math.abs(c.u-P.u)<P.hw+.75){cl.splice(i,1);P.coins+=10;P.ci=time-(P.cT||0)<.8?P.ci+1:0;P.cT=time;au.sfx('coin',Math.min(P.ci,9));const p=car.o.position;for(let k=0;k<5;k++)sparks.add(p.x+rnd(-1,1),p.y+rnd(.4,1.4),p.z+rnd(-1,1),rnd(-3,3),rnd(1,5),rnd(-3,3),.35,.055,0,[3,1.8,.3],1,6)}}
  coins.count=cl.length;Q.setFromAxisAngle(UPV,time*3.4);cl.forEach((c,i)=>{w.pos(c.s,c.u,.85,V);M4.compose(V,Q,ONE);coins.setMatrixAt(i,M4)});coins.instanceMatrix.needsUpdate=true;
  if(gate.visible){const a=w.at(gate.s);w.pos(gate.s,0,0,gate.position);gate.rotation.y=-a.h}
}
function trails(dt){
  if(mode!=='run')return;const p=car.o.position,a=car.o.rotation.y,fx=-Math.sin(a),fz=-Math.cos(a),rx=Math.cos(a),rz=-Math.sin(a),hl=P.hl;
  if(P.nosOn&&Math.random()<dt*110)for(const q of[-.42,.42])sparks.add(p.x-fx*hl+rx*q,p.y+.38,p.z-fz*hl+rz*q,fx*P.v*.86,rnd(-.2,.4),fz*P.v*.86,.14,.34,-.2,[.35,1.1,4.2],.9);
  const wet=U.uWet.value>.5||U.uSnow.value>0;if(!w.inTun(P.s)&&wet&&Math.random()<dt*P.v*.7||P.skid>.5&&Math.random()<dt*40)for(const q of[-.75,.75])smoke.add(p.x-fx*1.7+rx*q,p.y+.15,p.z-fz*1.7+rz*q,fx*P.v*.55+rnd(-1,1),rnd(.6,1.9),fz*P.v*.55+rnd(-1,1),rnd(.3,.6),.25,wet?1.5:1.7,U.uSnow.value?[.8,.84,.9]:[.55,.58,.62],wet?.15:.13);
}

/* ── HUD ── */
const L={},put=(id,v)=>{if(L[id]!==v){L[id]=v;$(id).textContent=v}};
const sp=$('sp'),sk=sp.getContext('2d');
function gauge(){
  const k=sk,W=sp.width,R=W*.43,c=W/2,f=clamp(P.v*3.6/360,0,1),a0=Math.PI*.78,a1=Math.PI*2.22;k.clearRect(0,0,W,W);k.lineCap='butt';
  k.lineWidth=W*.055;k.strokeStyle='rgba(6,10,16,.55)';k.beginPath();k.arc(c,c,R,a0,a1);k.stroke();
  k.strokeStyle=P.nosOn?'#49b8ff':'#fff';k.beginPath();k.arc(c,c,R,a0,lerp(a0,a1,f));k.stroke();k.strokeStyle='#e5262f';k.lineWidth=W*.018;k.beginPath();k.arc(c,c,R*1.1,lerp(a0,a1,.8),a1);k.stroke();
  k.fillStyle='#fff';for(let i=0;i<=9;i++){const a=lerp(a0,a1,i/9);k.save();k.translate(c,c);k.rotate(a);k.fillRect(R*.83,-1.5,R*.07,3);k.restore()}
  k.lineWidth=W*.028;k.strokeStyle='rgba(6,10,16,.55)';k.beginPath();k.arc(c,c,R*.74,a0,a1);k.stroke();k.strokeStyle='#49b8ff';k.beginPath();k.arc(c,c,R*.74,a0,lerp(a0,a1,P.nos));k.stroke();
}
function hud(){
  put('kmh',ku(P.v*3.6));put('sc',ku(P.score));put('ds',P.dist<1000?ku(P.dist)+' م':ku(P.dist/1000)+'٫'+ku(P.dist/100%10)+' کم');put('cn',ku(P.coins));put('gr',ku(P.gear));gauge();if(tipT&&P.count<-.6){if(tipT===1)$('tip').hidden=false;tipT+=.0166;if(tipT>6){tipT=0;$('tip').hidden=true}}
  $('hb').style.transform=`scaleX(${clamp(1-P.hurt,0,1).toFixed(3)})`;const n=P.nos>.12;if(L.n!==n){L.n=n;$('bn').classList.toggle('full',n)}
  const c=P.count>0?ku(Math.ceil(P.count)>3?3:Math.ceil(P.count)):P.count>-.7?'بڕۆ!':'';put('cd',c);
  if(S.mode==='time'){put('tm',ku(Math.ceil(P.time)));$('tw').classList.toggle('low',P.time<8)}
}
let tipT=0;
function pop(n,q){const e=$('pop');e.innerHTML=`<b></b><i></i>`;e.firstChild.textContent=n>1?`زۆر نزیک ×${ku(n)}`:'زۆر نزیک!';e.lastChild.textContent='+'+ku(q);e.classList.remove('a');void e.offsetWidth;e.classList.add('a')}
function toast(a,b=''){const e=$('toast');e.innerHTML='<b></b><i></i>';e.firstChild.textContent=a;e.lastChild.textContent=b;e.classList.remove('a');void e.offsetWidth;e.classList.add('a')}

/* ── menu ── */
let vi=Math.max(0,CARS.findIndex(c=>c.k===S.car)),tab='car';
const price=(k,u)=>[250,600,1300,2800,6000][(S.up[k]||{})[u]||0]*(1+CARS.findIndex(c=>c.k===k)*.35)|0;
function menuUI(){
  const c=CARS[vi],own=S.own.includes(c.k),s=spec(c.k),up=S.up[c.k]||{};$('cn0').textContent=c.n;$('cd0').textContent=c.d;$('mcoin').textContent=ku(S.coins);
  $('stats').innerHTML=[['خێرایی',s.v/106,ku(s.v*3.6*1.05)+' کم/ک','e'],['تاودان',s.a/32.5,'','e'],['فەرمان',s.h/1.15,'','h'],['نایترۆ',s.nos/1.7,'','n']].map(([n,v,x])=>`<li><span>${n}</span><i style="--v:${clamp(v,0,1)*100|0}%"></i><em>${x}</em></li>`).join('');
  $('cols').innerHTML=COLS.map((q,i)=>`<button style="--c:${q}" data-c="${q}" aria-label="ڕەنگ ${ku(i+1)}" aria-pressed="${(S.col[c.k]||COLS[vi])===q}"></button>`).join('');
  $('ups').innerHTML=UPS.map(u=>{const l=up[u.k]||0,p=price(c.k,u.k);return`<button data-u="${u.k}" ${own&&l<5?'':'disabled'}><span>${u.n}</span><b>${[0,1,2,3,4].map(i=>`<s class="${i<l?'f':''}"></s>`).join('')}</b><em class="${S.coins<p?'no':''}">${l>4?'تەواو':ku(p)}</em></button>`}).join('');$('ups').hidden=!own;
  $('go').hidden=!own;$('buy').hidden=own;$('buy').textContent=`بیکڕە بە ${ku(c.cost)}`;$('buy').classList.toggle('no',S.coins<c.cost);
  $('modes').innerHTML=MODES.map(m=>`<button data-m="${m.k}" aria-pressed="${S.mode===m.k}"><b>${m.n}</b><small>${S.best[m.k]?'باشترین: '+ku(S.best[m.k]):m.d}</small></button>`).join('');
  $('dots').innerHTML=CARS.map((q,i)=>`<i class="${i===vi?'on':''}"></i>`).join('');
}
function view(d){vi=(vi+d+CARS.length)%CARS.length;const c=CARS[vi];mountCar(c.k);P.hw=car.g.userData.hw;P.hl=car.g.userData.hl;if(S.own.includes(c.k)){S.car=c.k;save()}au.sfx('tap');orb=.62;menuUI()}
function toMenu(){
  mode='menu';w.reset(Math.random()*1e9|0,1500);const i=S.theme>=0?S.theme:[0,0,1,4,2][Math.random()*5|0];setTheme(i);expo=g.t.exp;mountCar(CARS[vi].k);newRun();P.s=70;P.u=2.4;P.v=0;P.hw=car.g.userData.hw;P.hl=car.g.userData.hl;gate.visible=false;orb=.62;
  w.update(P.s,cam,true);screen('menu');menuUI();au.setMood(0);au.engine({rpm:0,load:0,v:0,skid:0,nos:0,rain:0,tun:0,on:0})
}
function start(){
  au.init();au.sfx('tap');S.car=CARS[vi].k;save();w.reset(Math.random()*1e9|0,1300);setTheme(S.theme>=0?S.theme:[0,1,2,3,4,0,1][Math.random()*7|0]);expo=g.t.exp;newRun();P.hw=car.g.userData.hw;P.hl=car.g.userData.hl;car.o.rotation.set(0,0,0);w.update(0,cam,true);fov=60;P.bk=9;
  mode='run';screen('hud');$('tw').hidden=S.mode!=='time';document.body.classList.toggle('tilt',S.ctl==='tilt');toast(MODES.find(m=>m.k===S.mode).n,THEMES[themeNow].n);au.setMood(1);inp.l=inp.r=inp.b=inp.n=0;warm=0;
  tipT=S.runs<3?1:0;S.runs++;save()
}
function result(){
  mode='over';const sc=Math.floor(P.score),nb=sc>(S.best[S.mode]||0),bonus=Math.floor(P.dist/18)+P.near*4-(P.bp||0),tot=P.coins+bonus;if(nb)S.best[S.mode]=sc;S.coins+=tot;save();
  $('rt').textContent=P.soft?'کات تەواو بوو':'پێکدادان!';$('rs').textContent=ku(sc);$('rb').hidden=!nb;$('rl').innerHTML=[['دووری',ku(P.dist)+' م'],['بەرزترین خێرایی',ku(P.top*3.6)],['تێپەڕینی نزیک',ku(P.near)],['دراو','+'+ku(tot)]].map(([a,b])=>`<div><dt>${a}</dt><dd>${b}</dd></div>`).join('');
  $('rv').hidden=!!P.soft||P.rev>0||S.coins<200;screen('over');au.setMood(0)
}
function revive(){S.coins-=200;save();P.bp=Math.floor(P.dist/18)+P.near*4;P.rev++;P.coins=0;P.over=false;P.crash=0;P.hurt=0;P.hop=0;P.rot=0;P.v=26;P.u=clamp(P.u,-5.4,5.4);P.inv=2.2;P.uc=P.u;P.nos=1;for(const t of tr)if(t.on&&t.s>P.s-20&&t.s<P.s+130){t.on=false;t.o.visible=false}mode='run';screen('hud');au.setMood(1)}
function screen(n){for(const i of['menu','hud','over','pause','set'])$(i).hidden=i!==n&&!(n==='pause'&&i==='hud');$('tip').hidden=true}
function pause(){if(mode!=='run'||P.over)return;mode='pause';screen('pause');au.pause(true)}
function resume(){mode='run';screen('hud');au.pause(false);inp.l=inp.r=inp.b=inp.n=0}
function setUI(){for(const[id,k,o]of[['s-ctl','ctl',[['btn','دوگمە'],['tilt','لارکردنەوەی مۆبایل']]],['s-q','q',[[-1,'خۆکار'],[0,'نزم'],[1,'مامناوەند'],[2,'بەرز']]],['s-th','theme',[[-1,'ڕاندۆم'],...THEMES.map((t,i)=>[i,t.n])]],['s-snd','snd',[[true,'کراوە'],[false,'داخراو']]],['s-mus','mus',[[true,'کراوە'],[false,'داخراو']]]]){const e=$(id);e.innerHTML=o.map(([v,n],i)=>`<button data-i="${i}" aria-pressed="${S[k]===v}">${n}</button>`).join('');e.onclick=ev=>{const b=ev.target.closest('button');if(!b)return;S[k]=o[b.dataset.i][0];save();au.init();au.snd.on=S.snd;au.snd.music=S.mus;au.apply();au.sfx('tap');if(k==='q'){qual=S.q<0?2:S.q;autoS=1;g.quality(qual);resize()}if(k==='theme'&&S.theme>=0){setTheme(S.theme)}setUI()}}}

/* ── input ── */
const hold=(id,k)=>{const e=$(id),on=v=>ev=>{ev.preventDefault();inp[k]=v;e.classList.toggle('on',!!v);if(v)try{e.setPointerCapture(ev.pointerId)}catch(q){}};e.addEventListener('pointerdown',on(1));for(const n of['pointerup','pointercancel','lostpointercapture'])e.addEventListener(n,on(0))};
hold('bl','l');hold('br','r');hold('bb','b');hold('bn','n');
const KM={ArrowLeft:'l',KeyA:'l',ArrowRight:'r',KeyD:'r',ArrowDown:'b',KeyS:'b',Space:'n',ShiftLeft:'n',ArrowUp:'n'};
addEventListener('keydown',e=>{if(e.code==='Escape')return back();if(mode==='run'&&KM[e.code]){inp[KM[e.code]]=1;e.preventDefault()}});addEventListener('keyup',e=>{if(KM[e.code])inp[KM[e.code]]=0});
addEventListener('devicemotion',e=>{const q=e.accelerationIncludingGravity;if(!q||q.x==null)return;const a=(screen_angle()+360)%360,v=a===90?q.y:a===270?-q.y:a===180?q.x:-q.x,t=clamp((Math.abs(v)-.35)/3.6,0,1)*Math.sign(v);inp.tilt+=(t-inp.tilt)*.35});
const screen_angle=()=>window.screen&&window.screen.orientation?window.screen.orientation.angle:window.orientation||0;
$('c').addEventListener('pointerdown',e=>{if(mode==='menu'){drag=1;drag=e.clientX+1e-6}});addEventListener('pointermove',e=>{if(mode==='menu'&&drag){orb-=(e.clientX-drag)*.008;drag=e.clientX+1e-6}});addEventListener('pointerup',()=>drag=0);addEventListener('contextmenu',e=>e.preventDefault());
$('pv').onclick=()=>view(-1);$('nx').onclick=()=>view(1);$('go').onclick=start;$('again').onclick=start;$('home').onclick=$('quit').onclick=()=>{au.pause(false);toMenu()};$('rv').onclick=revive;$('bp').onclick=pause;$('res').onclick=resume;$('gear').onclick=()=>{au.init();au.sfx('tap');setUI();screen('set');mode='set'};$('sx').onclick=()=>{mode='menu';screen('menu');menuUI()};
$('buy').onclick=()=>{au.init();const c=CARS[vi];if(S.coins<c.cost){au.sfx('no');return}S.coins-=c.cost;S.own.push(c.k);S.car=c.k;save();au.sfx('buy');menuUI()};
$('cols').onclick=e=>{const b=e.target.closest('button');if(!b)return;au.init();S.col[CARS[vi].k]=b.dataset.c;car.color(b.dataset.c);save();au.sfx('tap');menuUI()};
$('ups').onclick=e=>{const b=e.target.closest('button');if(!b)return;au.init();const k=CARS[vi].k,u=b.dataset.u,p=price(k,u);if(S.coins<p){au.sfx('no');return}S.coins-=p;(S.up[k]=S.up[k]||{})[u]=((S.up[k]||{})[u]||0)+1;save();au.sfx('buy');menuUI()};
$('modes').onclick=e=>{const b=e.target.closest('button');if(!b)return;au.init();S.mode=b.dataset.m;save();au.sfx('tap');menuUI()};
function back(){if(mode==='run'){pause();return true}if(mode==='pause'){resume();return true}if(mode==='set'){$('sx').onclick();return true}if(mode==='over'){toMenu();return true}return false}
window.onAndroidBack=back;window.onAndroidPause=()=>{pause();au.pause(true)};window.onAndroidResume=()=>{if(mode!=='pause')au.pause(false)};document.addEventListener('visibilitychange',()=>{if(document.hidden){pause();au.pause(true)}else if(mode!=='pause')au.pause(false)});

/* ── loop ── */
let last=0,warm=0,ft=16,ftN=0;
function tick(dt){
  time+=dt;U.uTime.value=time%2000;
  if(mode==='run'){
    let d=dt;
    if(P.over){P.crash+=dt;d=dt*(P.soft?1:P.crash<1.5?.32:.7);if(P.soft){P.v*=1-1.4*dt;P.s+=P.v*dt}else{P.v*=1-1.1*d;P.s+=P.v*d;P.vy-=16*d;P.hop=Math.max(0,P.hop+P.vy*d);if(P.hop===0&&P.vy<0)P.vy*=-.28;P.rot=(P.rot||0)+P.spin*d;P.spin*=1-.8*d;P.u=clamp(P.u,-8,8);const p=car.o.position;if(Math.random()<dt*26)smoke.add(p.x+rnd(-.6,.6),p.y+.9,p.z+rnd(-.6,.6),rnd(-.6,.6),rnd(1.2,2.8),rnd(-.6,.6),rnd(1,2),.7,3.4,[.12,.12,.13],.4)}
      P.st*=.95;if(P.crash>(P.soft?1.3:2.7)){result()}}
    else drive(dt);
    traffic(d);
    const gv=P.c.v*1.24/6,gn=clamp(1+Math.floor(P.v/gv*1.02),1,6);P.gear=gn;const rpm=clamp(.28+.72*((P.v-(gn-1)*gv*.72)/(gv*1.28*(1+(gn-1)*.0)+(gn-1)*gv*.28)),.12,1);P.rpm=lerp(P.rpm||.3,rpm,Math.min(1,dt*10));
    au.engine({rpm:P.over?.1:P.rpm,load:P.br>.3||P.over?0:1,v:P.v/95,skid:clamp(P.skid,0,1),nos:P.nosOn,rain:g.t.wet>.5&&tunT<.5,tun:tunT,on:1});
  }else if(mode==='over'){traffic(dt*.5);P.crash+=dt;P.v*=1-2*dt}
  if(mode==='pause')return;
  place(dt);coinsUp(dt);trails(dt);if(mode==='menu'||mode==='set')menuCam(dt);else camera(P.over&&!P.soft?dt*.6:dt);
  lights(dt);smoke.up(dt);sparks.up(dt);w.update(P.s,cam,false);
  if(mode==='run')hud();
}
function perf(ms){if(S.q>=0||mode!=='run')return;if(++warm<50)return;ft=lerp(ft,ms,.04);if(++ftN<110)return;if(ft>24&&autoS>.55){autoS=Math.max(.55,autoS-.14);if(autoS<.75&&qual>0){qual--;g.quality(qual)}resize();ftN=0;warm=20;ft=16}}
function loop(t){requestAnimationFrame(loop);const ms=t-last;last=t;const dt=Math.min(ms/1000,.05);if(!(dt>0))return;tick(dt);g.render();perf(ms)}
window.Z={get P(){return P},g,w,S,tick,start,toMenu,view,setTheme,U,THEMES,inp,tr,cam,get mode(){return mode},get car(){return car},result,revive,resize};
(async()=>{try{await Promise.all(['700 20px Marhey','500 20px Vazirmatn','800 20px Vazirmatn'].map(f=>document.fonts.load(f,'ڕێگا')))}catch(e){}
  toMenu();tick(.016);
  /* compile every shader before the first frame that matters */
  for(const t of tr)t.o.visible=true;gate.visible=true;rain.visible=snow.visible=true;coins.count=1;g.render();for(const t of tr)t.o.visible=false;gate.visible=false;
  $('load').classList.add('off');setTimeout(()=>$('load').remove(),700);if(!window.NOLOOP)requestAnimationFrame(t=>{last=t;requestAnimationFrame(loop)})})();

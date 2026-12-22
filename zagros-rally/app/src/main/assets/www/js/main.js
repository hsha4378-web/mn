// Free driving across the map of Kurdistan: garage, driving, traffic, navigation, money and menus.
import {T,Gfx,THEMES,U,clamp,lerp,smooth} from './gfx.js';
import {World,shopNames} from './world.js';
import {Car,carGeo,truckGeo,carMat,shadowMat,dent,smoothBody} from './cars.js';
import {Phys,Vehicle,Plane,rotate,unrot,R as RP} from './phys.js';
import * as au from './audio.js';

const $=i=>document.getElementById(i),kd=s=>String(s).replace(/\d/g,d=>'٠١٢٣٤٥٦٧٨٩'[d]),ku=n=>kd(String(Math.floor(n)).replace(/\B(?=(\d{3})+$)/g,'٬')),rnd=(a,b)=>a+Math.random()*(b-a),pick=a=>a[Math.random()*a.length|0],km=m=>m<950?ku(Math.round(m/10)*10)+' م':kd((m/1000).toFixed(1).replace('.','٫'))+' کم';
/* ── cars: m kg, P kW, v top speed m/s, dr driven wheels, gr grip, off grip off the road ── */
const CARS=[
 {k:'coupe',n:'شاهۆ',d:'کوپێی وەرزشی، بزواندنی پشتەوە',cost:0,m:1350,P:215,v:66,dr:'r',h:1,gr:1,off:.95,nos:1,df:.25},
 {k:'sedan',n:'بابان',d:'سێدانی هێمن و دامەزراو بۆ ڕێگای درێژ',cost:900,m:1520,P:225,v:69,dr:'f',h:1,gr:1.02,off:1,nos:1.1,tough:.15},
 {k:'suv',n:'هەڵگورد',d:'چوار تایە بزوێن، بۆ چیا و دەرەوەی جادە',cost:2500,m:2080,P:290,v:65,dr:'a',h:.95,gr:1,off:1.35,nos:1.2,tough:.5,stiff:78},
 {k:'gt',n:'زاگرۆس GT',d:'سوپەرکار بە بزوێنەری ناوەڕاست',cost:7000,m:1430,P:430,v:86,dr:'r',h:1.08,gr:1.12,off:.85,nos:1.3,df:.8,cz:.12,stiff:120},
 {k:'hyper',n:'نەورۆز X',d:'خێراترین ئۆتۆمبێلی کوردستان',cost:18000,m:1480,P:760,v:98,dr:'a',h:1.12,gr:1.18,off:.9,nos:1.6,df:1.2,cz:.1,stiff:130},
 {k:'moto',n:'باز',d:'ماتۆڕسکیلی خێرا، بەناو ئۆتۆمبێلەکاندا تێپەڕە',cost:0,m:235,P:78,v:76,dr:'r',h:1.15,gr:1.02,off:1.05,nos:1.1,cd:.36,stiff:100,bike:1,tough:-.2},
 {k:'plane',n:'هەڵۆ',d:'فڕۆکەی بچووک، بەسەر چیاکاندا بفڕە',cost:0,m:950,P:190,v:80,dr:'r',h:1,gr:1,off:1,nos:1.2,plane:1}];
const COLS=['#c8102e','#f2a900','#0b4fb3','#0c7a4b','#e9ecef','#16181d','#5d2a91','#d9541e'],DC=k=>k==='moto'?'#d9541e':k==='plane'?'#c8102e':COLS[CARS.findIndex(c=>c.k===k)],UPS=[{k:'e',n:'بزوێنەر'},{k:'h',n:'فەرمان'},{k:'n',n:'نایترۆ'}];
const KEY='zagros-rally-1',S={coins:300,own:['coupe','moto','plane'],car:'coupe',col:{},up:{},theme:-1,ctl:'btn',help:true,aq:1,as:1,fl:0,snd:true,mus:true,q:-1,cam:0,seen:{},pos:null,odo:0,runs2:0,trips:0,map:'',cpos:{},test:true,tup:{},tst:{tr:2,dmg:true,nos:false,pow:1,grip:1}};
try{const o=JSON.parse(localStorage.getItem(KEY));if(o)for(const k in S)if(k in o)S[k]=o[k]}catch(e){}for(const k of['moto','plane'])if(!S.own.includes(k))S.own.push(k);
const own=k=>S.test||S.own.includes(k),ups=()=>S.test?S.tup:S.up,MAPS={sirwan:{n:'سیروان',x:11922.9,z:6898.6}},nearMap=()=>!m.city&&Object.keys(MAPS).find(k=>Math.hypot(MAPS[k].x-P.x,MAPS[k].z-P.z)<340),mapOf=n=>Object.keys(MAPS).find(k=>MAPS[k].n===n);if(!MAPS[S.map])S.map='';
const save=()=>{try{localStorage.setItem(KEY,JSON.stringify(S))}catch(e){}};au.snd.on=S.snd;au.snd.music=S.mus;
const spec=k=>{const c=CARS.find(c=>c.k===k),u=ups()[k]||{},p=S.test?S.tst.pow:1,g=S.test?S.tst.grip:1;return{...c,P:c.P*(c.plane||c.bike?1:1.45)*(1+.08*(u.e||0))*p,v:c.v*(1+.025*(u.e||0))*(1+(p-1)*.25),gr:c.gr*(1+.025*(u.h||0))*g,h:c.h*(1+.03*(u.h||0)),nos:c.nos*(1+.25*(u.n||0))}};

const g=new Gfx($('c')),w=new World(g),cam=g.cam,V=new T.Vector3(),V2=new T.Vector3(),UPV=new T.Vector3(0,1,0),Q=new T.Quaternion(),Q2=new T.Quaternion(),M4=new T.Matrix4(),ONE=new T.Vector3(1,1,1);
let qual=S.q>=0?S.q:S.aq,autoS=S.as,ph,m,car,veh,P,mode='load',time=0,expo=1;
function quality(){g.quality(qual);w.R=[600,820,1080][qual];w.dt=[.52,.72,1][qual];w.nr=[[0,330],[150,400],[235,430]][qual];w.dr=[105,150,210][qual];if(w.gr)w.gr.visible=qual>0}
function resize(){const W=innerWidth||1,H=innerHeight||1,cap=[620,860,1080][qual];g.scale=S.q<0?autoS:1;g.size(W,H,Math.min(devicePixelRatio||1,cap/Math.min(W,H)));document.body.classList.toggle('port',H>W)}
addEventListener('resize',resize);quality();resize();

/* ── light and weather: on automatic it drifts from one to the next ── */
const th={i:1,to:1,t:1,next:260};
function setTheme(i){th.i=th.to=i;th.t=1;g.theme(i);expo=g.t.exp}
function weather(dt){if(th.t<1){th.t=Math.min(1,th.t+dt/14);if(th.t>=1){th.i=th.to;g.theme(th.i)}else g.blend(th.i,th.to,smooth(0,1,th.t));w.gk&&th.t>=1&&w.gk.fill(1e9)}else if(S.theme<0&&mode==='run'&&(th.next-=dt)<0){th.next=rnd(200,330);const c=[0,1,2,3,4].filter(i=>i!==th.i&&(i!==4||w.m.base(P.x,P.z)>95));th.to=pick(c.concat(1,0).filter(i=>i!==th.i));th.t=0;toast(THEMES[th.to].n)}
  ph.wet=U.uWet.value;ph.snow=U.uSnow.value}

/* ── particles, tyre marks ── */
class Pts{constructor(n,add){this.n=n;this.i=0;this.d=[];const G=this.G=new T.BufferGeometry();this.p=new Float32Array(n*3);this.c=new Float32Array(n*4);this.s=new Float32Array(n);G.setAttribute('position',new T.BufferAttribute(this.p,3));G.setAttribute('aC',new T.BufferAttribute(this.c,4));G.setAttribute('aS',new T.BufferAttribute(this.s,1));
  this.m=new T.Points(G,new T.ShaderMaterial({transparent:true,depthWrite:false,blending:add?T.AdditiveBlending:T.NormalBlending,uniforms:{uH:{value:500},tN:U.tN},vertexShader:'attribute vec4 aC;attribute float aS;varying vec4 v;varying float r;uniform float uH;void main(){v=aC;r=aS+position.x;vec4 p=modelViewMatrix*vec4(position,1.);gl_Position=projectionMatrix*p;gl_PointSize=min(aS*uH/max(-p.z,.1),260.);}',fragmentShader:'varying vec4 v;varying float r;uniform sampler2D tN;void main(){float d=length(gl_PointCoord-.5)*2.;float a=smoothstep(1.,'+(add?'.2':'.0')+',d);'+(add?'':'a*=.45+.9*texture2D(tN,gl_PointCoord*.3+r*.37).r;')+'if(a*v.a<.004)discard;gl_FragColor=vec4(v.rgb,v.a*min(a,1.));}'}));this.m.frustumCulled=false;g.scene.add(this.m);for(let i=0;i<n;i++)this.d.push({l:0})}
  add(x,y,z,vx,vy,vz,l,s,gr,c,a,gv=0){Object.assign(this.d[this.i],{x,y,z,vx,vy,vz,l,m:l,s,gr,c,a,gv});this.i=(this.i+1)%this.n}
  up(dt){const o=car?car.o.position:V.set(0,0,0);this.m.position.copy(o);this.m.material.uniforms.uH.value=g.rt.height*1.1;this.d.forEach((q,i)=>{if(q.l<=0){this.s[i]=0;this.c[i*4+3]=0;return}q.l-=dt;q.vy-=q.gv*dt;if(!q.gv){q.vx*=1-1.5*dt;q.vz*=1-1.5*dt}q.x+=q.vx*dt;q.y+=q.vy*dt;q.z+=q.vz*dt;const t=Math.max(q.l/q.m,0);this.p[i*3]=q.x-o.x;this.p[i*3+1]=q.y-o.y;this.p[i*3+2]=q.z-o.z;this.s[i]=q.s+q.gr*(1-t);this.c[i*4]=q.c[0];this.c[i*4+1]=q.c[1];this.c[i*4+2]=q.c[2];this.c[i*4+3]=q.a*t});for(const k in this.G.attributes)this.G.attributes[k].needsUpdate=true}}
const smoke=new Pts(220,false),sparks=new Pts(260,true);
class Marks{constructor(){const n=this.n=900,G=this.G=new T.BufferGeometry(),I=[];this.p=new Float32Array(n*12);this.a=new Float32Array(n*4);this.i=0;this.l=[];for(let i=0;i<n;i++)I.push(i*4,i*4+1,i*4+2,i*4+1,i*4+3,i*4+2);G.setAttribute('position',new T.BufferAttribute(this.p,3));G.setAttribute('aA',new T.BufferAttribute(this.a,1));G.setIndex(I);this.o={x:0,z:0};
  this.m=new T.Mesh(G,new T.ShaderMaterial({transparent:true,depthWrite:false,side:T.DoubleSide,polygonOffset:true,polygonOffsetFactor:-4,polygonOffsetUnits:-4,uniforms:{uFog:U.uFog},vertexShader:'attribute float aA;varying float a;void main(){a=aA;gl_Position=projectionMatrix*modelViewMatrix*vec4(position,1.);}',fragmentShader:'varying float a;void main(){gl_FragColor=vec4(.012,.012,.013,a);}'}));this.m.frustumCulled=false;this.m.renderOrder=1;g.scene.add(this.m)}
  add(i,x,y,z,rx,rz,a){const q=this.l[i];if(q&&Math.hypot(q[0]-x,q[2]-z)<.22)return;if(Math.abs(x-this.o.x)>900||Math.abs(z-this.o.z)>900){this.o={x,z};this.a.fill(0);this.m.position.set(x,0,z);this.l=[];return}const W=.115,o=this.o;if(q&&a>.03&&Math.hypot(q[0]-x,q[2]-z)<3){const k=this.i*12;[[q[0]-q[3]*W,q[1],q[2]-q[4]*W],[q[0]+q[3]*W,q[1],q[2]+q[4]*W],[x-rx*W,y,z-rz*W],[x+rx*W,y,z+rz*W]].forEach((v,j)=>{this.p[k+j*3]=v[0]-o.x;this.p[k+j*3+1]=v[1]+.02;this.p[k+j*3+2]=v[2]-o.z});this.a[this.i*4]=this.a[this.i*4+1]=q[5];this.a[this.i*4+2]=this.a[this.i*4+3]=a;this.i=(this.i+1)%this.n;this.G.attributes.position.needsUpdate=this.G.attributes.aA.needsUpdate=true}this.l[i]=[x,y,z,rx,rz,a]}
  off(i){this.l[i]=null}}
const marks=new Marks();
const wx=(n,line)=>{const p=[],e=[];for(let i=0;i<n;i++){const a=[Math.random(),Math.random(),Math.random()];for(let k=0;k<(line?2:1);k++){p.push(...a);e.push(k)}}const G=new T.BufferGeometry();G.setAttribute('position',new T.Float32BufferAttribute(p,3));G.setAttribute('e',new T.Float32BufferAttribute(e,1));
  const mt=new T.ShaderMaterial({transparent:true,depthWrite:false,uniforms:{o:{value:new T.Vector3()},vl:{value:new T.Vector3()},uTime:U.uTime,uH:{value:500},uK:{value:1}},vertexShader:`attribute float e;uniform vec3 o,vl;uniform float uTime,uH,uK;varying float a;void main(){vec3 B=vec3(34.,18.,34.);vec3 q=position*B+vec3(0.,-${line?'19.':'2.6'}*uTime,0.)*(.8+.4*position.x);${line?'':'q.xz+=sin(uTime*1.3+position.yx*40.)*.6;'}q=mod(q-o,B)-B*.5;vec3 w=o+q;${line?'w+=e*(vec3(0.,19.,0.)+vl)*.017;':''}vec4 p=viewMatrix*vec4(w,1.);gl_Position=projectionMatrix*p;a=smoothstep(17.,8.,length(q))*smoothstep(.6,2.5,-p.z)*uK;${line?'':'gl_PointSize=uH*.055/max(-p.z,.5);'}}`,fragmentShader:line?'varying float a;void main(){gl_FragColor=vec4(.75,.82,.9,a*.34);}':'varying float a;void main(){float d=length(gl_PointCoord-.5)*2.;gl_FragColor=vec4(1.1,1.12,1.18,a*smoothstep(1.,.3,d)*.9);}'});
  const o=line?new T.LineSegments(G,mt):new T.Points(G,mt);o.frustumCulled=false;o.visible=false;g.scene.add(o);return o};
const rain=wx(1100,1),snow=wx(1100,0);

/* ── the player's car ── */
function mount(k,x,y,z,yaw){
  if(car){g.scene.remove(car.o);car.dispose();ph.del(veh)}
  car=new Car(k,S.col[k]||DC(k));g.scene.add(car.o);const G=car.g.userData,c=spec(k);c.tw=c.bike?()=>.07:z=>G.w(z)+G.s.fb*.5-G.s.wW*.52;
  document.body.classList.toggle('fly',!!c.plane);veh=new(c.plane?Plane:Vehicle)(ph,G.s,G.hw,G.hl,c,x,y+.12,z,yaw);car.o.position.set(x,y+.1,z);car.o.quaternion.setFromAxisAngle(UPV,yaw);
  P={x,z,y,yaw,c,flip:0,wet:0,sh:0,t:0,bump:0,kick:0};ph.patch(x,z);
}
function putAt(x,y,z,yaw,keep){const b=veh.b;b.setTranslation({x,y:y+.15,z},true);b.setRotation({x:0,y:Math.sin(yaw/2),z:0,w:Math.cos(yaw/2)},true);b.setLinvel({x:0,y:0,z:0},true);b.setAngvel({x:0,y:0,z:0},true);veh.p0=null;for(const q of veh.w)q.o=0;veh.st=0;P.flip=P.wet=0;P.x=x;P.y=y;P.z=z;ph.pt.x=1e9;ph.patch(x,z);camS=null;if(!keep)for(const t of tr)if(t.on&&Math.hypot(t.x-x,t.z-z)<14)freeT(t)}
/* the right-hand lane of the closest road, facing along it */
function lane(x,z,yaw0){const n=m.nearestRoad(x,z),i=n.i;let dx=m.TX[i],dz=m.TZ[i];if(yaw0!==undefined&&dx*-Math.sin(yaw0)+dz*-Math.cos(yaw0)<0){dx=-dx;dz=-dz}if(n.e.one){dx=m.TX[i];dz=m.TZ[i]}const o=m.city?laneO(n.e,1):n.e.k===4?5.4:2.3,X=m.R[i*4]-dz*o,Z=m.R[i*4+1]+dx*o;return[X,m.surface(X,Z,1e4).h,Z,Math.atan2(-dx,-dz)]}
const inside=(x,z,e)=>[clamp(x,m.X0+e,m.X1-e),clamp(z,m.Z0+e,m.Z1-e)];
/* aeroplanes start in the air, high enough above everything in front of them */
function skyAt(x,z,yaw){[x,z]=inside(x,z,900);let h=-1e9;for(let i=0;i<9;i++)h=Math.max(h,m.base(x-Math.sin(yaw)*i*70,z-Math.cos(yaw)*i*70));putAt(x,h+105,z,yaw,true);veh.launch(50);veh.dead=0}
const toRoad=()=>P.c.plane?skyAt(P.x,P.z,P.x<m.X0+900?-Math.PI/2:P.x>m.X1-900?Math.PI/2:P.z<m.Z0+900?Math.PI:P.z>m.Z1-900?0:P.yaw):putAt(...lane(P.x,P.z,P.yaw));
function repair(free){const c=free||S.test?0:Math.min(S.coins,Math.ceil(veh.dmg*160));S.coins-=c;veh.dmg=0;car.fix();save();au.sfx('buy');if(c)toast('چاک کرایەوە','−'+ku(c))}

/* ── crashes ── */
const deb=[],dG=new T.BoxGeometry(1,1,1),dM={};
function scrap(p,v,col,n){for(let i=0;i<n;i++){const s=[rnd(.04,.2),rnd(.012,.035),rnd(.05,.3)],mt=i%3===2?(dM.b=dM.b||new T.MeshStandardMaterial({color:0x111214,roughness:.6})):(dM[col]=dM[col]||new T.MeshStandardMaterial({color:col,roughness:.35,metalness:.4})),e=new T.Mesh(dG,mt);e.scale.set(s[0]*2,s[1]*2,s[2]*2);e.castShadow=true;g.scene.add(e);const b=ph.box(p.x+rnd(-.4,.4),p.y+rnd(.1,.5),p.z+rnd(-.4,.4),{x:0,y:Math.sin(i),z:0,w:Math.cos(i)},...s,3,{x:v.x*.7+rnd(-3,3),y:rnd(1.5,4.5),z:v.z*.7+rnd(-3,3)},{x:rnd(-9,9),y:rnd(-9,9),z:rnd(-9,9)});deb.push({e,b,t:0,o:0});if(deb.length>34)kill(deb.shift())}}
const kill=d=>{if(d.g)d.g.dispose();g.scene.remove(d.e);ph.w.removeRigidBody(d.b)};
const Lp={x:0,y:0,z:0},Ld={x:0,y:0,z:0};
function onHit(c,J,p,n,other){
  const me=c===veh,gnd=other.t==='ground',dv=Math.min(J/c.M,(c.v+(other.car?other.car.v:0))*1.4);/* leaning on a wall is not a crash */if(dv<.12)return;const t=c.b.translation(),q=c.b.rotation(),v=c.b.linvel(),sp=Math.hypot(v.x,v.y,v.z);
  let s=-1;if(-n.x*(t.x-p.x)-n.y*(t.y+.6-p.y)-n.z*(t.z-p.z)<0)s=1;unrot(q,p.x-t.x,p.y-t.y,p.z-t.z,Lp);unrot(q,n.x*s,n.y*s,n.z*s,Ld);
  if(me&&S.test&&!S.tst.dmg){P.sh=Math.min(1.5,P.sh+dv*.16);c.imp=(c.imp||0)+dv;c.at={x:p.x,y:p.y,z:p.z};return}const mesh=me?car.mesh:c.t&&c.t.mesh,far=Math.hypot(p.x-P.x,p.z-P.z);
  if(dv>.28&&mesh){dent(mesh,Lp,Ld,clamp(dv*.05*(gnd?.45:1)*(1-(c.c.tough||0)*.5),0,.26),clamp(.34+dv*.09,.3,1.05));c.dmg=Math.min(1,c.dmg+dv*(gnd?.006:.017)*(1-(c.c.tough||0)));
    const u=(me?car.u:c.t.u);u.uHurt.value=clamp(c.dmg*1.25-.05,0,1);if(dv>.7&&Math.abs(Lp.z)>c.hl*.62){const b=u.uBrk.value,k=Lp.z<0?(Lp.x<0?'x':'y'):(Lp.x<0?'z':'w');b[k]=1;if(Math.abs(Lp.x)<.35){if(Lp.z<0)b.x=b.y=1;else b.z=b.w=1}}}
  c.imp=(c.imp||0)+dv;if(far<70){const k=Math.min(6,1+sp*dv*.4);if(!gnd||sp>6)for(let i=0;i<k;i++)sparks.add(p.x,p.y+.05,p.z,v.x*rnd(.4,.9)+rnd(-3,3),rnd(.5,5),v.z*rnd(.4,.9)+rnd(-3,3),rnd(.2,.6),rnd(.03,.09),0,[4,rnd(1.4,2.4),.5],1,14);c.at={x:p.x,y:p.y,z:p.z}}
  if(me&&veh.plane&&!veh.dead&&(veh.dmg>.8||dv>9)){veh.dead=3.2;veh.dmg=1;toast('فڕۆکەکە تێکشکا');for(let i=0;i<26;i++)smoke.add(p.x+rnd(-1,1),p.y+rnd(0,1),p.z+rnd(-1,1),rnd(-3,3),rnd(1,5),rnd(-3,3),rnd(1.2,3),1,5,i%2?[.9,.42,.1]:[.12,.12,.12],.6)}
  if(me&&P.c.bike&&!veh.down&&dv>4.6)fallOff(v);
  if(me){P.sh=Math.min(1.5,P.sh+dv*.16);P.kick=1}
}
/* a hard knock throws the rider off; both get up again a moment later */
function fallOff(v){veh.down=2.7;if(!car.rider||!car.rider.visible)return;car.rider.visible=false;const e=new T.Group(),r=new T.Mesh(car.rider.geometry.clone(),car.m),q=car.o.quaternion,o=car.o.position;r.castShadow=true;r.position.y=-1.1;e.add(r);e.position.set(o.x,o.y+1.1,o.z);e.quaternion.copy(q);g.scene.add(e);later.push(()=>{const b=ph.box(o.x,o.y+1.5,o.z,q,.24,.5,.26,75,{x:v.x*.8,y:3.4,z:v.z*.8},{x:rnd(-5,5),y:rnd(-3,3),z:rnd(-5,5)});falls.push({e,b,t:0,o:0,max:7,g:r.geometry})})}
const later=[];
/* once per frame: one sound and one burst for everything that happened */
function impacts(){while(later.length)later.pop()();for(const c of ph.cars){if(!c.imp)continue;const dv=c.imp,me=c===veh;c.imp=0;const mesh=me?car.mesh:c.t&&c.t.mesh;if(mesh)smoothBody(mesh);const d=Math.hypot(c.b.translation().x-P.x,c.b.translation().z-P.z);if(d>80)continue;
    if(time-(c.sn||-1)>.13&&dv>.25){c.sn=time;au.sfx('hit',clamp((dv-.2)/6,0,1)*(me?1:clamp(1-d/80,0,1)));if(me)buzz(clamp(dv*30,15,250))}
    if(dv>2.2&&c.at&&time-(c.sc||-9)>.5){c.sc=time;const v=c.b.linvel();scrap(c.at,v,'#'+(me?car.u:c.t.u).uCol.value.getHexString(),Math.min(7,2+dv|0));for(let i=0;i<16;i++)sparks.add(c.at.x,c.at.y+.4,c.at.z,v.x*.5+rnd(-5,5),rnd(1,6),v.z*.5+rnd(-5,5),rnd(.5,1.1),rnd(.03,.07),0,[1.3,1.5,1.7],.9,14);for(let i=0;i<7;i++)smoke.add(c.at.x,c.at.y+.3,c.at.z,rnd(-2,2),rnd(.4,1.6),rnd(-2,2),rnd(.6,1.4),.6,2.4,[.42,.4,.37],.35)}}}
/* lamp posts, poles and boards give way when hit hard enough */
const falls=[];
function breakables(dt){const v=veh.v;if(v<5.5)return;const q=veh.b.rotation(),t=veh.b.translation(),lv=veh.b.linvel();for(const[k,c]of ph.fix){if(k[8]!==2||k.gone)continue;unrot(q,k[0]-t.x,0,k[2]-t.z,Lp);const ah=.35+v*dt*1.5;if(Math.abs(Lp.x)>veh.hw+k[3]+.12||Math.abs(Lp.z)>veh.hl+ah)continue;
    k.gone=true;const o=ph.own.get(c.handle).o,L=o.r.lamps,Pp=o.r.poles;let part=null,j=-1,im=null;for(let i=0;i<L.length;i+=4)if(Math.hypot(L[i]-k[0],L[i+2]-k[2])<.3){part='lamp';j=i/4;im=o.lm}if(j<0)for(let i=0;i<Pp.length;i+=7)if(Math.hypot(Pp[i]-k[0],Pp[i+2]-k[2])<.3){part='pole';j=i/7;im=o.pm;if(o.wire)o.wire.visible=false}
    let e,h;if(j>=0&&im){im.getMatrixAt(j,M4);M4.decompose(V,Q,V2);im.setMatrixAt(j,M4.makeScale(0,0,0));im.instanceMatrix.needsUpdate=true;const[G,mt]=w.parts()[part];const inner=new T.Mesh(G,mt);inner.castShadow=true;h=3.9;inner.position.y=-h;e=new T.Group();e.add(inner);e.position.set(V.x+o.r.X,V.y+h,V.z+o.r.Z);e.quaternion.copy(Q)}
    else{const s=o.sg.find(s=>Math.hypot(s.x-k[0],s.z-k[2])<.4&&s.s.visible);if(!s)continue;s.s.visible=false;const c2=s.s.clone();c2.visible=true;h=1.3;e=new T.Group();c2.position.set(0,-h,0);c2.rotation.set(0,0,0);c2.traverse(q=>q.matrixAutoUpdate=true);e.add(c2);e.position.set(s.x,s.s.position.y+h,s.z);e.quaternion.copy(s.s.quaternion)}
    g.scene.add(e);const m0=part?170:60,b=ph.box(e.position.x,e.position.y+.1,e.position.z,{x:e.quaternion.x,y:e.quaternion.y,z:e.quaternion.z,w:e.quaternion.w},part?.1:1,h,part?.1:.06,m0,{x:lv.x*.45,y:1.2,z:lv.z*.45},{x:-lv.z*-.09,y:rnd(-1,1),z:lv.x*-.09});falls.push({e,b,t:0,o:0});if(falls.length>10)kill(falls.shift());
    const loss=m0/(veh.M+m0)*1.1;veh.b.setLinvel({x:lv.x*(1-loss),y:lv.y,z:lv.z*(1-loss)},true);rotate(q,Lp.x,.6,clamp(Lp.z,-veh.hl,veh.hl),V);onHit(veh,veh.M*v*loss*.9,{x:t.x+V.x,y:t.y+V.y,z:t.z+V.z},{x:-lv.x/v,y:0,z:-lv.z/v},{t:'fix'})}}
function bits(dt){for(const L of[deb,falls])for(let i=L.length-1;i>=0;i--){const d=L[i],p=d.b.translation(),q=d.b.rotation();d.t+=dt;if(d.t>(d.max||(L===deb?16:40))||p.y<P.y-60||Math.hypot(p.x-P.x,p.z-P.z)>150){kill(d);L.splice(i,1);continue}d.e.position.set(p.x,p.y,p.z);d.e.quaternion.set(q.x,q.y,q.z,q.w)}}

/* ── traffic follows the real roads ── */
const TT=['sedan','hatch','suv','pick','van','truck','taxi','sedan','hatch','taxi','pick','suv','sedan','truck','hatch','van'],TG={},TC=['#d8dade','#9aa0a6','#20242a','#7a1420','#1f3f77','#e6e1d3','#4c5a4a','#b9b4a8'],TM={sedan:1450,hatch:1150,suv:2000,pick:2050,van:2100,truck:7500,taxi:1450};
const tgeo=k=>TG[k]||(TG[k]=k==='truck'?truckGeo():carGeo(k,0,true)),tr=[];
function makeTraffic(){[...TT,'sedan','hatch','taxi','pick','sedan','suv','hatch','van','taxi','sedan'].forEach((k,n)=>{const t=k==='taxi'?'sedan':k,G=tgeo(t),mt=carMat(G,t,k==='taxi'?'#f2a80c':pick(TC),k==='taxi'?1:0),o=new T.Group(),mesh=new T.Mesh(G,mt);mesh.castShadow=mesh.receiveShadow=true;o.add(mesh);const s=new T.Mesh(new T.PlaneGeometry(G.userData.hw*2.8,G.userData.hl*2.4).rotateX(-Math.PI/2),shadowMat);s.position.y=.03;s.renderOrder=2;o.add(s);o.visible=false;g.scene.add(o);tr.push({k,o,mesh,G,m:mt,u:mt.userData.u,hw:G.userData.hw,hl:G.userData.hl,on:false,x:0,z:0,y:0});if(n>=TT.length){tr[n].pk=true;PK.push(tr[n])}})}
function freeT(t){t.on=false;t.o.visible=false;if(t.v){ph.del(t.v);t.v=null}if(t.mesh.geometry!==t.G){t.mesh.geometry.dispose();t.mesh.geometry=t.G}t.u.uHurt.value=0;t.u.uBrk.value.set(0,0,0,0)}
const A={},B={};
/* is the player about to touch this car? */
function touch(t,dx,dz,pt,pv,pfx,pfz){const rv=Math.hypot(pv.x-dx*t.sp,pv.z-dz*t.sp),pad=.3+rv*.035;if(rv<=.7||Math.abs(pt.y-t.y)>=2.5)return false;for(const a of[-1,-.5,0,.5,1])for(const b of[-1,1]){const x=pt.x+pfx*a*veh.hl-pfz*b*veh.hw-t.x,z=pt.z+pfz*a*veh.hl+pfx*b*veh.hw-t.z,f=x*dx+z*dz,s=-x*dz+z*dx;if(Math.abs(f)<t.hl+pad&&Math.abs(s)<t.hw+pad)return true}return false}
/* cars that stand at the kerb: the closest places get a real car */
const PK=[],pkGone=new Map();let pkT=0;
function standAt(t,x,z,yaw){const dx=-Math.sin(yaw),dz=-Math.cos(yaw);t.x=x;t.z=z;t.y=m.surface(x,z,1e4).h;t.sp=0;t.on=true;t.wreck=0;t.c=null;t.nextE=null;t.e=null;t.o.visible=true;t.u.uInd.value=0;t.v=new Vehicle(ph,t.G.userData.s,t.hw,t.hl,{m:TM[t.k],stiff:90,gr:.95},x,t.y+.05,z,0,false);t.v.t=t;placeT(t,dx,dz)}
function parked(dt){if((pkT-=dt)>0)return;pkT=.4;const L=[],R=[70,95,130][qual];for(const o of w.tiles.values()){const p=o.r.park;if(!p||!p.length||P.x<o.r.X-R||P.z<o.r.Z-R||P.x>o.r.X+256+R||P.z>o.r.Z+256+R)continue;for(let i=0;i<p.length;i+=5){const d=Math.hypot(p[i]-P.x,p[i+2]-P.z),id=o.r.key+'_'+i;if(d<R&&time-(pkGone.get(id)??-1e3)>150)L.push([d,id,p[i],p[i+2],p[i+3],p[i+4]])}}
  const have=new Set(PK.filter(t=>t.on).map(t=>t.id));L.sort((a,b)=>a[0]-b[0]);for(const[d,id,x,z,yaw,k]of L.slice(0,PK.length)){if(have.has(id))continue;let t=PK.find(t=>!t.on&&(t.k==='taxi')===!!k)||PK.find(t=>!t.on);if(!t){t=PK.filter(t=>t.on&&!t.wreck).sort((a,b)=>Math.hypot(b.x-P.x,b.z-P.z)-Math.hypot(a.x-P.x,a.z-P.z))[0];if(!t||Math.hypot(t.x-P.x,t.z-P.z)<d+12)break;freeT(t)}if(d<7||tr.some(o=>o.on&&Math.hypot(o.x-x,o.z-z)<4.6))continue;t.id=id;if(t.k!=='taxi')t.u.uCol.value.set(TC[Math.floor(m.h2(x|0,z|0,9)*TC.length)]);standAt(t,x,z,yaw)}
  for(const t of PK)if(t.on&&t.wreck)pkGone.set(t.id,time)}
const laneO=(e,l)=>m.city?e.hw*(e.one?(l?.46:-.46):e.k>2?.47:.36):e.k===4?(l?5.5:2.1):e.hw*.47;
function pose(t,s,out){m.along(t.e,s,out);const dx=out.tx*t.dir,dz=out.tz*t.dir,o=t.lo;out.X=out.x-dz*o;out.Z=out.z+dx*o;out.dx=dx;out.dz=dz;return out}
function spawnT(near){const t=pick(tr.filter(t=>!t.on&&!t.pk));if(!t)return;const a=rnd(0,6.283),lead=veh.v>8?clamp(veh.v*7,0,240):0,d=near?rnd(70,330):rnd(230,400),n=m.nearestRoad(P.x-Math.sin(P.yaw)*lead+Math.cos(a)*d,P.z-Math.cos(P.yaw)*lead+Math.sin(a)*d);if(!n||n.d>70||n.e.len<(m.city?26:60)||m.city&&n.e.k<3&&Math.random()<.45)return;const X=m.R[n.i*4],Z=m.R[n.i*4+1],pd=Math.hypot(X-P.x,Z-P.z);if(pd<(near?45:190)||pd>470)return;
  t.e=n.e;if(m.city&&t.e.k<3&&t.k==='truck')return;t.dir=t.e.one?1:Math.random()<.5?1:-1;t.ln=Math.random()<.65?1:0;t.lo=laneO(t.e,t.ln);{const c=Math.min(12,n.e.len*.35);t.s=clamp(n.s,c,n.e.len-c)}t.c=null;pose(t,t.s,A);for(const o of tr)if(o.on&&Math.hypot(o.x-A.X,o.z-A.Z)<24)return;
  t.x=A.X;t.z=A.Z;t.y=A.y;t.sp=0;t.sp=want(t)*.8;t.on=true;t.wreck=0;t.o.visible=true;t.hon=0;t.q=rnd(.85,1.12);t.nextE=null;if(t.k!=='taxi')t.u.uCol.value.set(pick(TC));t.v=new Vehicle(ph,t.G.userData.s,t.hw,t.hl,{m:TM[t.k],stiff:t.k==='truck'?70:90,gr:.95},t.x,t.y+.05,t.z,0,false);t.v.t=t;t.u.uInd.value=0;placeT(t,A.dx,A.dz)}
const want=t=>(m.city?[0,8,11,19,27]:[0,9,14,18,24])[t.e.k]*(m.urban(t.x,t.z)>.42?.62:1)*(t.q||1)*(t.k==='truck'?.82:1)*(U.uSnow.value>.5?.7:1);
function placeT(t,dx,dz){const L=t.hl*.7,a=m.surface(t.x+dx*L,t.z+dz*L,t.y+3).h,b=m.surface(t.x-dx*L,t.z-dz*L,t.y+3).h;t.y=(a+b)/2;t.o.position.set(t.x,t.y,t.z);t.hx=dx;t.hz=dz;t.o.rotation.set(Math.atan2(a-b,L*2),Math.atan2(-dx,-dz),0,'YXZ');const q=t.o.quaternion;t.v.b.setTranslation(t.o.position,false);t.v.b.setRotation({x:q.x,y:q.y,z:q.z,w:q.w},false)}
function chooseNext(t){const n=t.dir>0?t.e.b:t.e.a,L=m.N[n].e.filter(i=>i!==t.e.i&&!(m.E[i].one&&m.E[i].a!==n));if(!L.length)return null;let e=m.E[pick(L)];if(m.city&&t.k!=='taxi'){const b=m.E[pick(L)];if(b.k>e.k)e=b;if(t.k==='truck'&&e.k<3)e=L.map(i=>m.E[i]).sort((a,b)=>b.k-a.k)[0]}return{e,dir:e.a===n?1:-1,n}}
function wreckT(t,v){t.wreck=.01;t.v.dyn(v||{x:t.hx*t.sp,y:0,z:t.hz*t.sp});for(const k of t.v.w)k.o=t.sp/k.R;t.v.in.br=.35;t.u.uBrake.value=1}
function traffic(dt){
  const lite=U.uNight.value>.35?1:0,pq=veh.b.rotation(),pt=veh.b.translation(),pv=veh.b.linvel();rotate(pq,0,0,-1,V);const pfx=V.x,pfz=V.z;
  for(const t of tr){if(!t.on)continue;const D=Math.hypot(t.x-P.x,t.z-P.z);t.u.uLite.value=lite;
    if(t.wreck){t.wreck+=dt;const p=t.v.b.translation(),q=t.v.b.rotation();t.x=p.x;t.y=p.y;t.z=p.z;t.o.position.set(p.x,p.y,p.z);t.o.quaternion.set(q.x,q.y,q.z,q.w);t.u.uInd.value=0;if(t.v.dmg>.4&&D<140&&Math.random()<dt*9)smoke.add(t.x-0,t.y+.9,t.z,rnd(-.4,.4),rnd(.8,1.8),rnd(-.4,.4),rnd(1,2.2),.4,2.6,[.2,.2,.21],.3);
      /* light bumps: straighten up and drive on */
      if(!t.pk&&t.v.dmg<.2&&t.wreck>2.2&&t.v.v<1.2&&t.v.up>.95&&D>t.hl+veh.hl+1){const n=m.nearestRoad(t.x,t.z);if(n.d<9){const h=q;rotate(h,0,0,-1,V);t.e=n.e;t.dir=m.TX[n.i]*V.x+m.TZ[n.i]*V.z>0?1:-1;t.s=clamp(n.s,2,n.e.len-2);t.sp=0;pose(t,t.s,A);if(A.dx*V.x+A.dz*V.z>.9){t.lo=clamp((t.x-A.x)*-A.dz+(t.z-A.z)*A.dx,.5,t.e.hw-1.1);t.c=null;t.wreck=0;t.v.b.setBodyType(RP.RigidBodyType.KinematicPositionBased,true);t.nextE=null}}}
      const bh=(t.x-P.x)*pfx+(t.z-P.z)*pfz<0;if(D>330||t.wreck>12&&(D>70||bh&&D>16)||t.wreck>28&&D>12)freeT(t);continue}
    if(t.pk){t.u.uLite.value=0;t.u.uBrake.value=0;if(D>230){freeT(t);continue}if(D<24&&touch(t,t.hx,t.hz,pt,pv,pfx,pfz))wreckT(t);for(const o of tr)if(!t.wreck&&o!==t&&o.on&&o.wreck&&o.v.v>1.5&&Math.hypot(o.x-t.x,o.z-t.z)<t.hl+o.hl*.8)wreckT(t);continue}
    if(D>520){freeT(t);continue}
    let wv=want(t),dx=t.hx,dz=t.hz;
    /* slow for bends and junctions, keep clear of whoever is ahead */
    if(!t.c){m.along(t.e,t.s+t.dir*22,B);m.along(t.e,t.s,A);const bend=1-(A.tx*B.tx+A.tz*B.tz);wv=Math.min(wv,lerp(wv,6,clamp(bend*3.2,0,1)));const rem=t.dir>0?t.e.len-t.s:t.s;if(rem<34&&m.N[t.dir>0?t.e.b:t.e.a].e.length>1)wv=Math.min(wv,6+rem*.35)}else wv=Math.min(wv,t.c.v);
    const see=(x,z,v,hl)=>{const ex=x-t.x,ez=z-t.z,f=ex*dx+ez*dz,s=Math.abs(-ex*dz+ez*dx);if(f>0&&f<9+t.sp*1.5+hl&&s<2.05+f*.02){const gap=f-t.hl-hl-1.6;wv=Math.min(wv,Math.max(0,v+gap*.75));return gap}return 99};
    for(const o of tr)if(o!==t&&o.on&&!o.pk&&Math.abs(o.x-t.x)<70&&Math.abs(o.z-t.z)<70){const al=o.wreck?0:o.hx*dx+o.hz*dz;if(al>-.5||o.wreck)see(o.x,o.z,al>.3?o.sp*al:0,o.hl)}
    const gp=see(pt.x,pt.z,Math.max(0,pv.x*dx+pv.z*dz),veh.hl);if(gp<3&&t.sp<2&&(t.hon-=dt)<0){t.hon=rnd(4,9);if(D<60)au.sfx('horn')}
    const ac=clamp((wv-t.sp)*1.6,-9,2.4);t.sp=Math.max(0,t.sp+ac*dt);t.u.uBrake.value=ac<-1.2||t.sp<.2?1:0;
    if(t.c){const c=t.c;c.t+=t.sp*dt/c.L;if(c.t>=1){t.e=c.e;t.dir=c.dir;t.s=c.s;t.lo=c.lo;t.c=null;t.u.uInd.value=0}else{const q=c.t,i=1-q;t.x=i*i*c.a[0]+2*i*q*c.b[0]+q*q*c.d[0];t.z=i*i*c.a[1]+2*i*q*c.b[1]+q*q*c.d[1];let x=2*i*(c.b[0]-c.a[0])+2*q*(c.d[0]-c.b[0]),z=2*i*(c.b[1]-c.a[1])+2*q*(c.d[1]-c.b[1]);const l=Math.hypot(x,z)||1;dx=x/l;dz=z/l}}
    if(!t.c){t.s+=t.dir*t.sp*dt;const lo=laneO(t.e,t.ln);t.lo+=clamp(lo-t.lo,-dt,dt);const rem=t.dir>0?t.e.len-t.s:t.s,nd=t.dir>0?t.e.b:t.e.a;if(!t.nextE&&rem<45)t.nextE=chooseNext(t)||{};pose(t,t.s,A);t.x=A.X;t.z=A.Z;dx=A.dx;dz=A.dz;
      if(rem<Math.min(m.N[nd].hw+4,t.e.len*.4)){const n=t.nextE;if(!n||!n.e){freeT(t);continue}const cl=Math.min(m.N[nd].hw+4,n.e.len*.4),s=n.dir>0?cl:n.e.len-cl,nt={e:n.e,dir:n.dir,lo:laneO(n.e,t.ln)};pose(nt,s,B);const cr=dx*B.dz-dz*B.dx,d=Math.hypot(B.X-t.x,B.Z-t.z);let bx,bz;if(Math.abs(cr)>.12){const k=((B.X-t.x)*B.dz-(B.Z-t.z)*B.dx)/cr;const kk=clamp(k,d*.2,d);bx=t.x+dx*kk;bz=t.z+dz*kk}else{bx=(t.x+B.X)/2;bz=(t.z+B.Z)/2}t.c={a:[t.x,t.z],b:[bx,bz],d:[B.X,B.Z],L:Math.max(3,(d+Math.hypot(bx-t.x,bz-t.z)+Math.hypot(B.X-bx,B.Z-bz))/2),t:0,e:n.e,dir:n.dir,s,lo:nt.lo,v:Math.abs(cr)>.4?6.5:12};t.nextE=null}
      else if(rem<45&&t.nextE&&t.nextE.e){pose({e:t.nextE.e,dir:t.nextE.dir,lo:0},t.nextE.dir>0?9:t.nextE.e.len-9,B);const cr=dx*B.dz-dz*B.dx;t.u.uInd.value=Math.abs(cr)>.35&&time*2.6%1<.5?Math.sign(cr):0}}
    placeT(t,dx,dz);
    /* hand over to the physics just before contact */
    if(D<22&&touch(t,dx,dz,pt,pv,pfx,pfz))wreckT(t);
    for(const o of tr)if(!t.wreck&&o.on&&o.wreck&&o.v.v>1.5&&Math.hypot(o.x-t.x,o.z-t.z)<t.hl+o.hl*.8)wreckT(t);
  }
  const N=S.test?[0,6,[9,13,16][qual],16][S.tst.tr]:[9,13,16][qual];let n=0;for(const t of tr)if(t.on&&!t.pk)n++;if(m.city)parked(dt);if(n<N&&Math.random()<dt*9)spawnT(false)
}

/* ── money on the road, towns, trips ── */
const coinM=new T.InstancedMesh(new T.CylinderGeometry(.42,.42,.09,28).rotateX(Math.PI/2),new T.MeshStandardMaterial({color:0xffb31a,metalness:1,roughness:.22,emissive:0xff9a00,emissiveIntensity:.45}),160);coinM.frustumCulled=false;coinM.castShadow=true;g.scene.add(coinM);
const got=new Map();let coinN=0,coinT=-9;
function coins(){Q.setFromAxisAngle(UPV,time*3.4);let n=0;const t=car.o.position;for(const o of w.tiles.values()){if(!o.coins.length||Math.abs(o.r.X+128-P.x)>400||Math.abs(o.r.Z+128-P.z)>400)continue;for(const c of o.coins){const g0=got.get(c.id);if(g0&&time-g0<600)continue;const dx=c.x-t.x,dz=c.z-t.z,d=dx*dx+dz*dz;if(d>90000)continue;if(mode==='run'&&d<5.6&&Math.abs(c.y-t.y)<2.2){got.set(c.id,time);coinN=time-coinT<1.2?coinN+1:0;coinT=time;S.coins+=20;P.cash=(P.cash||0)+20;au.sfx('coin',Math.min(coinN,9));for(let k=0;k<5;k++)sparks.add(c.x+rnd(-.5,.5),c.y+rnd(-.2,.5),c.z+rnd(-.5,.5),rnd(-3,3)+veh.b.linvel().x*.6,rnd(1,5),rnd(-3,3)+veh.b.linvel().z*.6,.35,.055,0,[3,1.8,.3],1,6);continue}if(n<160)coinM.setMatrixAt(n++,M4.compose(V.set(c.x,c.y,c.z),Q,ONE))}}coinM.count=n;coinM.instanceMatrix.needsUpdate=true}
let inTown=null,nav=null;
function places(){const a=m.townAt(P.x,P.z),t=a&&a.d<.8?a.t:null;if(t&&t!==inTown){const nw=!S.seen[t[0]];if(nw){const c=[40,120,400,1000][t[3]];S.seen[t[0]]=1;S.coins+=c;toast(t[0],'شاری نوێ! +'+ku(c));au.sfx('check');save()}else toast(t[0])}inTown=t||(a?inTown:null)}
function setNav(t){const r=m.route(m.nearestRoad(P.x,P.z),m.nearestRoad(t[1],t[2]));if(!r)return;nav={t,len:r.len,pay:Math.round((60+r.len/1000*130)/10)*10,start:r.len,re:0};path(r);$('nav').hidden=false;$('tip').hidden=true}
function path(r){const L=[],n=m.R;for(const q of r.p){const d=Math.sign(q.t-q.f)||1,e=q.e;for(let i=d>0?e.o:e.o+e.n-1;d>0?i<e.o+e.n:i>=e.o;i+=d){const s=m.RS[i];if((s-q.f)*d>=-.1&&(q.t-s)*d>=-.1){const x=n[i*4],z=n[i*4+1],k=L.length;if(!k||Math.hypot(x-L[k-2],z-L[k-1])>.8)L.push(x,z)}}}nav.p=L;const c=nav.cum=[0];for(let i=2;i<L.length;i+=2)c.push(c[i/2-1]+Math.hypot(L[i]-L[i-2],L[i+1]-L[i-1]));nav.i=0;nav.len=c[c.length-1]}
function navUp(dt){if(!nav)return;const L=nav.p;let b=1e9,bi=nav.i;for(let i=Math.max(0,nav.i-8);i<Math.min(nav.i+50,L.length/2);i++){const d=(L[i*2]-P.x)**2+(L[i*2+1]-P.z)**2;if(d<b){b=d;bi=i}}nav.i=bi;nav.left=nav.len-nav.cum[bi];nav.re-=dt;if(b>(P.c.plane?1e6:4900)&&nav.re<0){nav.re=2.5;const r=m.route(m.nearestRoad(P.x,P.z),m.nearestRoad(nav.t[1],nav.t[2]));if(r)path(r)}
  if(Math.hypot(P.x-nav.t[1],P.z-nav.t[2])<(P.c.plane?160:34)||nav.left<16){const c=nav.start>600?nav.pay:0;S.coins+=c;S.trips++;save();toast('گەیشتیتە '+nav.t[0],c?'+'+ku(c):'');au.sfx('check');nav=null;$('nav').hidden=true}}

/* golden hoops in the sky for pilots */
const hoopM=new T.InstancedMesh(new T.TorusGeometry(9,.55,10,44),coinM.material,40),hg=new Map();hoopM.frustumCulled=false;hoopM.visible=false;g.scene.add(hoopM);
function hoops(){hoopM.visible=true;let n=0;const c=800,ci=Math.floor(P.x/c),cj=Math.floor(P.z/c),o=car.o.position;for(let j=-3;j<=3;j++)for(let i=-3;i<=3;i++){const a=ci+i,b=cj+j,k=a+'_'+b;if(m.h2(a,b,71)<.35||time-(hg.get(k)??-1e3)<240)continue;const x=(a+.2+.6*m.h2(a,b,72))*c,z=(b+.2+.6*m.h2(a,b,73))*c;if(x<m.X0+300||z<m.Z0+300||x>m.X1-300||z>m.Z1-300)continue;const y=m.base(x,z)+70+80*m.h2(a,b,74),d=Math.hypot(x-o.x,y-o.y,z-o.z);if(d<11.5&&mode==='run'){hg.set(k,time);S.coins+=100;au.sfx('check');toast('+'+ku(100));continue}if(n<40)hoopM.setMatrixAt(n++,M4.compose(V.set(x,y,z),Q.setFromAxisAngle(UPV,Math.atan2(o.x-x,o.z-z)),ONE))}hoopM.count=n;hoopM.instanceMatrix.needsUpdate=true}

/* ── cameras ── */
let camS=null,lookX=0,lookT=0,fov=60,orb=.6,drag=0;const eye=new T.Vector3(),look=new T.Vector3();
function camera(dt){
  const o=car.o,v=veh.b.linvel(),sp=veh.v,q=clamp(sp/85,0,1.1);P.sh*=Math.exp(-dt*4.2);rotate(o.quaternion,0,0,-1,V);let hd=Math.atan2(-V.x,-V.z);const vy=sp>4&&!veh.rev?Math.atan2(-v.x,-v.z):hd,dy=Math.atan2(Math.sin(vy-hd),Math.cos(vy-hd));hd+=clamp(dy,-1,1)*.55*smooth(4,12,sp);
  if(!camS)camS={y:hd,h:o.position.y,d:6,b:0};const e=Math.atan2(Math.sin(hd-camS.y),Math.cos(hd-camS.y));camS.y+=e*(1-Math.exp(-dt*(4.6+q*3.4)));camS.h+=(o.position.y-camS.h)*(1-Math.exp(-dt*11));lookT-=dt;if(lookT<0&&!drag)lookX*=Math.exp(-dt*3);
  if(veh.plane&&S.cam!==2){const far=S.cam===1,yw=camS.y+lookX,d=far?19:12.5;rotate(o.quaternion,0,0,-1,V);P.pt_=lerp(P.pt_||0,V.y,Math.min(1,dt*3.5));const sx=Math.sin(yw),sz=Math.cos(yw),k=Math.sqrt(1-P.pt_*P.pt_*.7);eye.set(o.position.x+sx*d*k,o.position.y+(far?5.6:4)-P.pt_*d*.75,o.position.z+sz*d*k);eye.y=Math.max(eye.y,m.surface(eye.x,eye.z,1e4).h+1);look.set(o.position.x-sx*14,o.position.y+1.5+P.pt_*13,o.position.z-sz*14);rotate(o.quaternion,0,1,0,V2);cam.up.set(V2.x*.3,1,V2.z*.3).normalize()}
  else if(S.cam===2){rotate(o.quaternion,0,(car.g.userData.s.cab.roof[1][1]+.16),car.g.userData.s.cab.z0+.42,V);eye.set(o.position.x+V.x,o.position.y+V.y,o.position.z+V.z);rotate(o.quaternion,-Math.sin(lookX)*30,-.8,-Math.cos(lookX)*30,V);look.copy(eye).add(V);rotate(o.quaternion,0,1,0,V2);cam.up.copy(V2)}
  else{const far=S.cam===1,bk=(far?8.6:P.c.bike?4.4:5.7)+car.g.userData.hl*.35+q*1.1,ht=(far?3.1:1.95)+car.g.userData.s.cab.roof[3][1]*.25,yw=camS.y+lookX;camS.d+=(bk-camS.d)*Math.min(1,dt*5);const sx=Math.sin(yw),sz=Math.cos(yw);V.set(o.position.x,camS.h+1.15,o.position.z);let d=camS.d;const hit=ph.w.castRay(new RP.Ray({x:V.x,y:V.y,z:V.z},{x:sx,y:.12,z:sz}),d+.5,true,undefined,(0xffff<<16)|4);if(hit)d=Math.max(2.4,hit.timeOfImpact-.45);
    eye.set(o.position.x+sx*d,camS.h+ht*(.55+.45*d/camS.d),o.position.z+sz*d);eye.y=Math.max(eye.y,m.surface(eye.x,eye.z,eye.y+1.5).h+.75);look.set(o.position.x-sx*7,camS.h+(far?.8:1.0),o.position.z-sz*7);cam.up.set(0,1,0)}
  const r=P.sh*.13+Math.max(0,q-.5)*.018+(veh.nosOn?.014:0)+(P.rough||0)*.02;eye.x+=Math.sin(time*47)*r;eye.y+=Math.sin(time*59+1)*r*.8;eye.z+=Math.sin(time*53+2)*r;cam.position.copy(eye);cam.lookAt(look);
  const ff=(S.cam===2?64:57)+q*17+(veh.nosOn?8:0);fov+=(ff-fov)*Math.min(1,dt*4);cam.fov=fov;cam.updateProjectionMatrix();g.cu.uBlur.value+=((veh.nosOn?.85:smooth(.5,1.05,q)*.45)-g.cu.uBlur.value)*Math.min(1,dt*4)}
function menuCam(dt){if(!drag)orb+=dt*.13;const L=innerWidth/innerHeight>1.2,r=(L?6.4:9.4)*(P.c.plane?1.95:P.c.bike?.62:1),p=car.o.position,th_=orb+P.yaw;V.set(p.x,p.y,p.z);eye.set(V.x-Math.sin(th_)*r,V.y+.95+.35*Math.sin(orb*.7+1),V.z-Math.cos(th_)*r);look.set(V.x,V.y+(L?.8:.1),V.z);if(L){V2.subVectors(look,eye).cross(UPV).normalize();V2.multiplyScalar(r/6.4*1.3);look.add(V2);eye.add(V2)}eye.y=Math.max(eye.y,m.surface(eye.x,eye.z,eye.y+2).h+.45);cam.position.copy(eye);cam.up.set(0,1,0);cam.lookAt(look);cam.fov=L?40:46;cam.updateProjectionMatrix();g.cu.uBlur.value=0}

function place(dt){
  const b=veh.b,t=b.translation(),q=b.rotation(),a=clamp(ph.acc*120,0,1);
  if(veh.p0){const p=veh.p0;car.o.position.set(lerp(p.x,t.x,a),lerp(p.y,t.y,a),lerp(p.z,t.z,a));Q.set(veh.q0.x,veh.q0.y,veh.q0.z,veh.q0.w);Q2.set(q.x,q.y,q.z,q.w);car.o.quaternion.copy(Q).slerp(Q2,a)}else{car.o.position.set(t.x,t.y,t.z);car.o.quaternion.set(q.x,q.y,q.z,q.w)}
  P.x=t.x;P.y=t.y;P.z=t.z;rotate(q,0,0,-1,V);P.yaw=Math.atan2(-V.x,-V.z);
  if(car.tilt&&P.c.bike){const L=veh.down?0:veh.lean||0;car.tilt.rotation.z=L;if(car.rider){car.rider.rotation.z=L*.16;if(!veh.down)car.rider.visible=true}}
  if(car.prop){car.prop.rotation.z=-veh.spin;const f=mode==='menu'?0:clamp((veh.fly||0)*1.6,0,1);car.disc.material.opacity=f*.2;car.prop.scale.setScalar(f>.55?.97:1)}
  car.w.forEach((k,i)=>{const h=veh.w[k.vi===undefined?i:k.vi];k.sm=k.sm===undefined?h.len:k.sm+(h.len-k.sm)*Math.min(1,dt*28);k.h.position.y=h.y-k.sm;k.m.rotation.x=-h.a%(Math.PI*2);k.h.rotation.y=h.f?veh.st:0;k.h.rotation.z=veh.dmg>.6?(i%2?-1:1)*.07*(i===0||i===3?1:.3):0});
  car.sh.visible=veh.onW>(veh.plane?1:2);car.u.uBrake.value=mode==='run'&&(veh.brk>.05||veh.in.hb)?1:0;car.u.uLite.value=U.uNight.value>.35?1:0;
}
function lights(dt){
  const t=g.t,s=g.sun,p=car.o.position,inM=mode==='menu'||mode==='set',ah=inM?0:30;V.set(p.x-Math.sin(camS?camS.y:P.yaw)*ah,p.y,p.z-Math.cos(camS?camS.y:P.yaw)*ah);const tx=104/s.shadow.mapSize.x,r=V2.crossVectors(UPV,t.dir).normalize(),rx=V.dot(r);V.addScaledVector(r,Math.round(rx/tx)*tx-rx);s.target.position.copy(V);s.position.copy(V).addScaledVector(t.dir,300);s.intensity=t.sun;
  expo+=(t.exp-expo)*Math.min(1,dt*2);g.cu.uExp.value=expo*(t.dip||1);g.scene.environmentIntensity=t.env;
  rotate(car.o.quaternion,0,.72,-car.g.userData.hl-.1,V);g.spot.position.copy(p).add(V);rotate(car.o.quaternion,0,-1.6,-30,V);g.spot.target.position.copy(g.spot.position).add(V);const bk=car.u.uBrk.value;g.spot.intensity=(t.night>.35?lerp(60,260,smooth(.35,.9,t.night)):0)*(1-(bk.x+bk.y)*.45);if(inM){g.spot.position.copy(cam.position).y+=1.6;g.spot.target.position.copy(p);g.spot.intensity=t.night>.35?34:0}
  const rn=t.wet>.45&&t.snow<.5,sn=t.snow>.3;rain.visible=rn;snow.visible=sn;const u=(rn?rain:snow).material.uniforms,v=veh.b.linvel();u.o.value.copy(cam.position);u.vl.value.set(v.x,0,v.z).multiplyScalar(mode==='run'?-.55:0);u.uH.value=g.rt.height;u.uK.value=rn?smooth(.45,.9,t.wet):smooth(.3,.8,t.snow)}
function trails(dt){
  const v=veh.b.linvel(),sp=veh.v,wet=U.uWet.value>.5,sno=U.uSnow.value>.5;rotate(car.o.quaternion,1,0,0,V2);const rx=V2.x,rz=V2.z;let rough=0;
  veh.w.forEach((k,i)=>{if(P.c.bike&&i%2)return;if(!k.on){marks.off(i);return}const s=k.sl;if(k.k===0&&!wet&&!sno)marks.add(i,k.px,k.py,k.pz,rx,rz,clamp(s*.8,0,.75));else if(k.k===2&&sp>2)marks.add(i,k.px,k.py,k.pz,rx,rz,.16+s*.2);else marks.off(i);if(k.k)rough=Math.max(rough,Math.min(1,sp/25));
    if(k.k===0&&!wet&&s>.25&&Math.random()<dt*46*s)smoke.add(k.px,k.py+.15,k.pz,v.x*.25+rnd(-.6,.6),rnd(.3,1),v.z*.25+rnd(-.6,.6),rnd(.6,1.4),.35,2.6,[.72,.73,.75],.3*s+.06);
    if(k.k&&!wet&&sp>5&&Math.random()<dt*(sp*.9+s*40))smoke.add(k.px,k.py+.1,k.pz,v.x*.3+rnd(-1,1),rnd(.5,1.8),v.z*.3+rnd(-1,1),rnd(.7,1.8),.35,k.k===2?3:2,sno?[.85,.88,.94]:[.42,.34,.24],.3);
    if(k.k===2&&sp>9&&Math.random()<dt*20)sparks.add(k.px,k.py+.1,k.pz,v.x*.2+rnd(-2,2),rnd(2,5),v.z*.2+rnd(-2,2),.6,.06,0,sno?[.5,.52,.55]:[.09,.07,.045],1,12);
    if((wet||sno)&&sp>8&&k.k===0&&Math.random()<dt*sp*.55)smoke.add(k.px,k.py+.12,k.pz,v.x*.5+rnd(-1,1),rnd(.6,1.9),v.z*.5+rnd(-1,1),rnd(.3,.65),.25,1.5,[.62,.65,.69],.15)});P.rough=rough;
  const hl=car.g.userData.hl;if(veh.nosOn&&Math.random()<dt*110)for(const q of P.c.plane?[-.22,.22]:P.c.bike?[.18]:[-.42,.42]){rotate(car.o.quaternion,q,P.c.plane?.75:P.c.bike?.5:.36,P.c.plane?-2.2:hl,V);sparks.add(P.x+V.x,car.o.position.y+V.y,P.z+V.z,v.x*.86,rnd(-.2,.4),v.z*.86,.14,.34,-.2,[.35,1.1,4.2],.9)}
  if(veh.dmg>.45&&Math.random()<dt*(4+veh.dmg*22)){rotate(car.o.quaternion,rnd(-.4,.4),.85,veh.c.cz>0?hl*.6:-hl*.7,V);const k=veh.dmg>.8?.08:.4;smoke.add(P.x+V.x,car.o.position.y+V.y,P.z+V.z,v.x*.5+rnd(-.4,.4),rnd(.8,2),v.z*.5+rnd(-.4,.4),rnd(.8,1.8),.4,2.8,[k,k,k],.2+veh.dmg*.25)}
}

/* ── one step of driving ── */
const inp={l:0,r:0,g:0,b:0,h:0,n:0,tilt:0,sx:0,sy:0,u:0,d:0};
/* a quiet helper: holds the lane while you do not steer, and eases off before a bend that is too tight for the speed */
const hs={},hE={};
/* the road ahead: along the blue line when there is one, else straight on over the junctions */
function ahead(){
  if(nav){const L=nav.p,i=Math.min(nav.i,L.length/2-2),d=Math.hypot(L[i*2]-P.x,L[i*2+1]-P.z);if(d<13){let j=i;const tx=L[i*2+2]-L[i*2],tz=L[i*2+3]-L[i*2+1],t0=nav.cum[i]+clamp(((P.x-L[i*2])*tx+(P.z-L[i*2+1])*tz)/(Math.hypot(tx,tz)||1),-6,8);return(a,o)=>{const t=Math.max(0,t0+a);while(j>i&&nav.cum[j]>t)j--;while(j<L.length/2-2&&nav.cum[j+1]<t)j++;const x=L[j*2],z=L[j*2+1],X=L[j*2+2]-x,Z=L[j*2+3]-z,l=Math.hypot(X,Z)||1,q=Math.min(t-nav.cum[j],l);o.x=x+X/l*q;o.z=z+Z/l*q;o.tx=X/l;o.tz=Z/l;return true}}}
  const n=m.nearestRoad(P.x,P.z);if(!n||n.d>n.e.hw+1.5)return null;m.along(n.e,n.s,hs);const fx=-Math.sin(P.yaw),fz=-Math.cos(P.yaw);const seg=[{e:n.e,s:n.s,dir:hs.tx*fx+hs.tz*fz>0?1:-1,a:0}];
  return(a,o)=>{for(let k=0;k<6;k++){const g=seg[k],room=g.dir>0?g.e.len-g.s:g.s;if(a-g.a<=room){m.along(g.e,g.s+g.dir*(a-g.a),o);o.tx*=g.dir;o.tz*=g.dir;return true}
      if(!seg[k+1]){m.along(g.e,g.dir>0?g.e.len:0,hE);const tx=hE.tx*g.dir,tz=hE.tz*g.dir,nd=g.dir>0?g.e.b:g.e.a;let b=null,bd=.45;for(const i of m.N[nd].e){const e=m.E[i];if(e===g.e)continue;const dir=e.a===nd?1:-1;if(e.one&&dir<0)continue;m.along(e,dir>0?Math.min(8,e.len):Math.max(0,e.len-8),hE);const c=(hE.tx*tx+hE.tz*tz)*dir;if(c>bd){bd=c;b={e,dir,s:dir>0?0:e.len,a:g.a+room}}}if(!b){o.end=g.a+room;return false}seg.push(b)}}return false}}
function helper(s){const h={st:0,br:0};if(!S.help||P.c.plane||veh.down||veh.v<4||veh.vz<2)return h;const at=ahead();if(!at||!at(0,hs))return h;const al=hs.tx*-Math.sin(P.yaw)+hs.tz*-Math.cos(P.yaw);if(al<(nav?.1:.6))return h;
  const X0=hs.x,Z0=hs.z,tx=hs.tx,tz=hs.tz;let off=(P.x-X0)*-tz+(P.z-Z0)*tx,vm=1e3,px=tx,pz=tz;const gr=10.5*(P.c.gr||1)*(1-.2*ph.wet-.38*ph.snow),far=veh.v*.6+veh.v*veh.v/17;
  for(let a=7;a<far+7;a+=7){if(!at(a,hE)){if(hE.end!==undefined)vm=Math.min(vm,Math.sqrt(80+2*8.5*Math.max(0,hE.end-14)));break}const c=Math.acos(clamp(hE.tx*px+hE.tz*pz,-1,1));px=hE.tx;pz=hE.tz;if(c>.035)vm=Math.min(vm,Math.sqrt(gr*7/c+2*8.5*Math.max(0,a-5)))}hE.end=undefined;
  if(veh.v>vm*1.03&&!inp.n)h.br=clamp((veh.v-vm)/2.5,.15,1);
  if(Math.abs(s)<.08){const a=Math.max(6.5,veh.v*.42);if(at(a,hs)){const lim=Math.max(1,(m.nearestRoad(P.x,P.z).e.hw)-1.6);off=clamp(off,-lim,lim);const X=hs.x-hs.tz*off,Z=hs.z+hs.tx*off,er=Math.atan2(-(X-P.x),-(Z-P.z))-P.yaw,q=Math.atan2(Math.sin(er),Math.cos(er)),lk=Math.atan(2*veh.wb*Math.sin(q)/a),mx=Math.min(.6,.05+(P.c.h||1)*veh.wb*17/Math.max(veh.v**2,14));h.st=clamp(-lk*(1+veh.v**2*.0011)/mx,-1,1)}}
  return h}
function drive(dt){
  const I=veh.in;if(S.test&&S.tst.nos)veh.nos=1;let s=clamp(inp.r-inp.l+inp.sx,-1,1);if(S.ctl==='tilt')s=clamp(s+inp.tilt,-1,1);P.t+=dt;const hp=helper(s),s1=s+hp.st;I.st+=(s1-I.st)*Math.min(1,dt*(Math.abs(s1)>Math.abs(I.st)?12:18));I.pi=clamp(inp.sy+inp.u-inp.d,-1,1);I.th+=((inp.g||inp.n?1:0)-I.th)*Math.min(1,dt*9);I.br+=((inp.b?1:hp.br)-I.br)*Math.min(1,dt*10);if(hp.br&&!inp.b)I.th=Math.min(I.th,.05);if(I.th<.02)I.th=0;if(I.br<.02)I.br=0;I.hb=inp.h||veh.down?1:0;if(veh.down)I.th=I.br=0;I.n=inp.n&&(veh.nosOn||veh.nos>.12)?1:0;
  const low=!veh.plane||veh.alt<70,wd=veh.down,dd=veh.dead;if(low){ph.patch(P.x,P.z);ph.solids(w.tiles.values(),P.x,P.z);breakables(dt)}ph.step(dt);if(wd&&!veh.down){const q=veh.b.translation(),k=lane(q.x,q.z,P.yaw),fr=Math.hypot(k[0]-q.x,k[2]-q.z)>14||veh.deep;fr?putAt(...k):putAt(q.x,m.surface(q.x,q.z,q.y+2).h,q.z,P.yaw)}if(dd>0){veh.dead=Math.max(0,dd-dt);if(!veh.dead){repair(true);toRoad();return}}S.odo+=veh.v*dt;
  if(veh.up<.5&&veh.v<2.5)P.flip+=dt;else P.flip=0;if(veh.deep)P.wet+=dt;else P.wet=0;const out=P.x<m.X0+120||P.z<m.Z0+120||P.x>m.X1-120||P.z>m.Z1-120;
  if(out&&m.city){leave();return}
  P.stk=veh.v<.9&&(inp.g||inp.b&&!P.c.plane)&&!veh.down&&!veh.dead?(P.stk||0)+dt:0;if(P.stk>3.5){P.stk=0;toRoad();toast('گەڕایتەوە سەر جادە');return}if(P.flip>1.8||P.wet>1.6||out||P.y<m.surface(P.x,P.z,1e4).h-8){const w_=P.wet>1.6;toRoad();if(w_)toast('ئۆتۆمبێلەکە لە ئاو دەرهێنرا')}
}
const buzz=n=>{try{navigator.vibrate&&navigator.vibrate(n)}catch(e){}};

/* ── HUD ── */
const L={},put=(id,v)=>{if(L[id]!==v){L[id]=v;$(id).textContent=v}};const sk=$('sp').getContext('2d'),mk=$('mini').getContext('2d');
function gauge(){const k=sk,W=$('sp').width,R=W*.43,c=W/2,f=clamp(veh.rpm/7500,0,1),a0=Math.PI*.78,a1=Math.PI*2.22;k.clearRect(0,0,W,W);k.lineWidth=W*.055;k.strokeStyle='rgba(6,10,16,.55)';k.beginPath();k.arc(c,c,R,a0,a1);k.stroke();k.strokeStyle=f>.89?'#ff5a4e':'#fff';k.beginPath();k.arc(c,c,R,a0,lerp(a0,a1,f));k.stroke();k.strokeStyle='#e5262f';k.lineWidth=W*.018;k.beginPath();k.arc(c,c,R*1.1,lerp(a0,a1,.89),a1);k.stroke();k.fillStyle='#fff';for(let i=0;i<=7;i++){const a=lerp(a0,a1,i/7.5);k.save();k.translate(c,c);k.rotate(a);k.fillRect(R*.83,-1.5,R*.07,3);k.restore()}
  k.lineWidth=W*.028;k.strokeStyle='rgba(6,10,16,.55)';k.beginPath();k.arc(c,c,R*.74,a0,a1);k.stroke();k.strokeStyle='#49b8ff';k.beginPath();k.arc(c,c,R*.74,a0,lerp(a0,a1,veh.nos));k.stroke()}
const RC=['','#9aa3ad','#c9d0d8','#e6e9ee','#ffd36b'];
function edgeBox(){for(const e of m.E){let a=1e9,b=1e9,c=-1e9,d=-1e9;for(let i=e.o;i<e.o+e.n;i++){const x=m.R[i*4],z=m.R[i*4+1];a=Math.min(a,x);b=Math.min(b,z);c=Math.max(c,x);d=Math.max(d,z)}e.bb=[a,b,c,d]}}
function strokeRoads(k,X0,Z0,X1,Z1,st,wd){for(let c=1;c<=4;c++){k.strokeStyle=RC[c];k.lineWidth=wd(c);k.beginPath();for(const e of m.E){if(e.k!==c||e.bb[0]>X1||e.bb[2]<X0||e.bb[1]>Z1||e.bb[3]<Z0)continue;const q=e.o+e.n-1;for(let i=e.o;;i=Math.min(q,i+st)){i===e.o?k.moveTo(m.R[i*4],m.R[i*4+1]):k.lineTo(m.R[i*4],m.R[i*4+1]);if(i===q)break}}k.stroke()}}
function mini(){const k=mk,W=$('mini').width,z=W/(clamp(veh.v*7,190,420)*2);k.setTransform(1,0,0,1,0,0);k.clearRect(0,0,W,W);k.save();k.beginPath();k.arc(W/2,W/2,W/2-3,0,7);k.clip();k.fillStyle='#1a222bdd';k.fillRect(0,0,W,W);k.translate(W/2,W*.62);k.rotate(P.yaw);k.scale(z,z);k.translate(-P.x,-P.z);const r=W/z*.8;for(const l of m.lakes)if(l.b[0]<P.x+r&&l.b[2]>P.x-r&&l.b[1]<P.z+r&&l.b[3]>P.z-r){k.fillStyle='#2f6f9e';k.beginPath();l.r.forEach(([x,y])=>k.lineTo(x,y));k.fill()}k.lineJoin=k.lineCap='round';strokeRoads(k,P.x-r,P.z-r,P.x+r,P.z+r,2,c=>[0,8,10,11,17][c]);
  if(nav){k.strokeStyle='#35b6ff';k.lineWidth=13;k.beginPath();const p=nav.p;for(let i=Math.max(0,nav.i-3);i<Math.min(nav.i+90,p.length/2);i++)k.lineTo(p[i*2],p[i*2+1]);k.stroke()}k.restore();
  k.save();k.translate(W/2,W*.62);k.fillStyle='#e5262f';k.strokeStyle='#fff';k.lineWidth=3;k.beginPath();k.moveTo(0,-15);k.lineTo(11,12);k.lineTo(0,6);k.lineTo(-11,12);k.closePath();k.fill();k.stroke();k.restore();const nx=W/2+Math.sin(P.yaw)*(W/2-15),ny=W/2-Math.cos(P.yaw)*(W/2-15);k.fillStyle='#fff';k.beginPath();k.arc(nx,ny,11,0,7);k.fill();k.fillStyle='#e5262f';k.font='800 15px Vazirmatn';k.textAlign='center';k.fillText('N',nx,ny+5);k.strokeStyle='#ffffff55';k.lineWidth=3;k.beginPath();k.arc(W/2,W/2,W/2-2,0,7);k.stroke()}
let hf=0;
function hud(dt){hf++;put('kmh',ku(veh.v*3.6));put('gr',veh.plane?ku(Math.max(0,veh.alt-.6||0))+' م':veh.rev&&veh.vz<.5?'R':ku(veh.g));put('cn',S.test?'∞':ku(S.coins));if(hf%6===0&&m.city)put('loc',`کۆد ${ku((P.x-m.X0)/10).padStart(3,'٠')}-${ku((P.z-m.Z0)/10).padStart(3,'٠')}`);if(hf%12===0){const t=nearMap();if(L.ent!==t){L.ent=t;$('ent').hidden=!t;if(t)$('ent').textContent=`بچۆ ناو ${MAPS[t].n}`}}if(hf%2)gauge();if(hf%3===0)mini();$('hb').style.transform=`scaleX(${(1-veh.dmg).toFixed(3)})`;const n=veh.nos>.12;if(L.n!==n){L.n=n;$('bn').classList.toggle('full',n)}const rp=veh.dmg>.12;if(L.rp!==rp){L.rp=rp;$('fix').hidden=!rp}
  if(nav&&hf%4===0){put('nt',nav.t[0]);put('nd',km(nav.left||nav.len));const i=Math.min(nav.p.length/2-1,nav.i+5),dx=nav.p[i*2]-P.x,dz=nav.p[i*2+1]-P.z;$('na').style.transform=`rotate(${(P.yaw-Math.atan2(-dx,-dz))}rad)`}
  if(tipT>0){tipT-=dt;if(tipT<=0)$('tip').hidden=true}}
let tipT=0;
function toast(a,b=''){const e=$('toast');e.innerHTML='<b></b><i></i>';e.firstChild.textContent=a;e.lastChild.textContent=b;e.classList.remove('a');void e.offsetWidth;e.classList.add('a')}

/* ── the big map ── */
const mc=$('mapc'),mx=mc.getContext('2d'),mv={x:0,z:0,s:.05};let sel=null;const ptr=new Map();let moved=0;
function mapOpen(from){mapFrom=from;screen('map');mode='map';au.pause(true);const d=Math.min(devicePixelRatio||1,2);mc.width=innerWidth*d;mc.height=innerHeight*d;mv.d=d;mv.min=m.city?Math.max(mc.width,mc.height)/8192:Math.min(mc.width/31500,mc.height/27500)*.95;$('mb').hidden=!m.city;$('mh').textContent=m.city?'دەست لە هەر شوێنێکی سیروان بدە':'دەست لە شارێک یان هەر شوێنێک بدە';mv.x=P.x;mv.z=P.z;mv.s=mv.min*(m.city?3:3.4);pickTown(nav?nav.t:null);mapDraw()}
let mapFrom='run';
function mapClamp(){if(m.city){mv.s=clamp(mv.s,mv.min,5*mv.d);const a=Math.max(0,4096-mc.width/2/mv.s),b=Math.max(0,4096-mc.height/2/mv.s);mv.x=clamp(mv.x,-a,a);mv.z=clamp(mv.z,-b,b);return}mv.s=clamp(mv.s,mv.min,.9*mv.d);mv.x=clamp(mv.x,-15500,15500);mv.z=clamp(mv.z,-13200,14000);if(mv.s<=mv.min*1.02){mv.x=sel?mc.width*.2/mv.s:0;mv.z=350}}
function mapDraw(){mapClamp();const k=mx,W=mc.width,H=mc.height,s=mv.s,me=w.meta;k.setTransform(1,0,0,1,0,0);k.fillStyle='#0b0f15';k.fillRect(0,0,W,H);k.setTransform(s,0,0,s,W/2-mv.x*s,H/2-mv.z*s);k.imageSmoothingEnabled=true;k.drawImage(w.img,me.x0,me.z0,me.W*me.C,me.H*me.C);
  k.fillStyle='#0b0f15a8';k.beginPath();k.rect(-40000,-40000,80000,80000);const rg=me.region;k.moveTo(...rg[0]);for(const p of rg)k.lineTo(...p);k.closePath();k.fill('evenodd');k.lineJoin=k.lineCap='round';k.strokeStyle='#ffc21a';k.lineWidth=3*mv.d/s;k.beginPath();for(const p of rg)k.lineTo(...p);k.closePath();k.stroke();
  const hw=W/2/s,hh=H/2/s;k.fillStyle='#2f86bd';for(const l of m.lakes){k.beginPath();l.r.forEach(([x,y])=>k.lineTo(x,y));k.fill()}const st=s<.06?6:s<.15?3:1;const px=mv.d/s,b=clamp(s/.05,1,2.4);if(m.city)cityMap(k,s,hw,hh,px);else strokeRoads(k,mv.x-hw,mv.z-hh,mv.x+hw,mv.z+hh,st,c=>[0,.9,1.2,1.6,2.4][c]*b*px);
  if(nav){k.strokeStyle='#35b6ff';k.lineWidth=5*px;k.beginPath();for(let i=nav.i;i<nav.p.length/2;i++)k.lineTo(nav.p[i*2],nav.p[i*2+1]);k.stroke()}
  k.setTransform(1,0,0,1,0,0);k.textAlign='center';k.direction='rtl';const used=[];for(const t of m.towns){const x=(t[1]-mv.x)*s+W/2,y=(t[2]-mv.z)*s+H/2;if(x<-40||y<-30||x>W+40||y>H+30)continue;if(t[5]==='p'&&s<.16*mv.d)continue;const big=t[3],on=sel===t,sn=S.seen[t[0]],fs=(big===3?17:big===2?15:13)*mv.d;k.fillStyle=on?'#35b6ff':sn?'#ffc21a':'#fff';k.strokeStyle='#0b0f15';k.lineWidth=2*mv.d;k.beginPath();k.arc(x,y,(on?8:big===3?6.5:big===2?5:3.6)*mv.d,0,7);k.fill();k.stroke();
    k.font=`800 ${fs}px Vazirmatn`;const tw=k.measureText(t[0]).width/2+4,r=[x-tw,y-fs*1.75,x+tw,y-fs*.45];if(!on&&used.some(u=>u[0]<r[2]&&u[2]>r[0]&&u[1]<r[3]&&u[3]>r[1]))continue;used.push(r);k.lineWidth=4*mv.d;k.strokeStyle='#0b0f15cc';k.strokeText(t[0],x,y-fs*.68);k.fillStyle='#fff';k.fillText(t[0],x,y-fs*.68)}
  if(sel&&sel[4]==='pt'){const x=(sel[1]-mv.x)*s+W/2,y=(sel[2]-mv.z)*s+H/2,q=mv.d;k.fillStyle='#35b6ff';k.strokeStyle='#fff';k.lineWidth=2.5*q;k.beginPath();k.arc(x,y-20*q,10*q,Math.PI*.85,Math.PI*2.15);k.lineTo(x,y);k.closePath();k.fill();k.stroke()}
  const x=(P.x-mv.x)*s+W/2,y=(P.z-mv.z)*s+H/2,d=mv.d;k.save();k.translate(x,y);k.rotate(-P.yaw);k.scale(d,d);k.fillStyle='#e5262f';k.strokeStyle='#fff';k.lineWidth=2.5;k.beginPath();k.moveTo(0,-15);k.lineTo(11,12);k.lineTo(0,6);k.lineTo(-11,12);k.closePath();k.fill();k.stroke();k.restore()}
function cityMap(k,s,hw,hh,px){const x0=mv.x-hw-20,x1=mv.x+hw+20,z0=mv.z-hh-20,z1=mv.z+hh+20,far=s<.3*mv.d;k.fillStyle='#0b0f1573';k.fillRect(x0,z0,x1-x0,z1-z0);const pg=(p,c)=>{k.fillStyle=c;k.beginPath();for(const q of p)k.lineTo(...q);k.fill()};for(const p of m.city.orch)pg(p,'#4f7a3a66');for(const[,p]of m.city.parks)pg(p,'#3f9a4e');for(const[,p]of m.city.pitch)pg(p,'#46b257');k.fillStyle='#2f86bd';for(const l of m.lakes){k.beginPath();l.r.forEach(([x,y])=>k.lineTo(x,y));k.fill()}
  strokeRoads(k,x0,z0,x1,z1,far?3:1,c=>Math.max([0,4.5,6,8,9][c],[0,.8,1,1.8,2][c]*px));if(!far)for(const h of w.houses){if(h[0]<x0||h[0]>x1||h[1]<z0||h[1]>z1)continue;k.save();k.translate(h[0],h[1]);k.rotate(h[2]);if(h[3]){k.fillStyle='#d9c9a455';k.fillRect(-h[3]/2,-h[4]/2,h[3],h[4])}k.fillStyle=h[9]===1?'#e8963e':h[9]===2?'#c3a7e0':'#cbb18f';k.fillRect(h[10]-h[5]/2,h[7]-h[6]/2,h[5],h[6]);k.restore()}
  k.strokeStyle='#fff9';k.lineWidth=Math.max(.8,px);k.setLineDash([3,2]);for(const p of m.city.paths){k.beginPath();for(const q of p)k.lineTo(...q);k.stroke()}k.setLineDash([])}
function pickTown(t){sel=t;$('mc').hidden=!t;$('mh').hidden=!!t;if(!t)return;$('mt').textContent=t[0];const r=m.route(m.nearestRoad(P.x,P.z),m.nearestRoad(t[1],t[2])),ln=r?r.len:0;$('md').textContent=`${km(ln)} لێرەوە`+(ln>600?` · پاداشتی گەیشتن: ${ku(Math.round((60+ln/1000*130)/10)*10)}`:'');if(!m.city&&mapOf(t[0]))$('md').textContent='بە قەبارەی ڕاستەقینە، کۆڵان بە کۆڵان';$('mg').textContent=nav&&nav.t===t?'ڕێنیشاندەر لاببە':'ڕێگام پیشان بدە';$('mj').textContent=!m.city&&mapOf(t[0])?'بچۆ ناوی':'ڕاستەوخۆ بچۆ'}
function mapClose(){au.pause(false);sel=null;if(mapFrom==='menu'){mode='menu';screen('menu');menuUI()}else{mode='run';screen('hud')}}
mc.addEventListener('pointerdown',e=>{ptr.set(e.pointerId,[e.clientX,e.clientY]);moved=0;try{mc.setPointerCapture(e.pointerId)}catch(q){}});
mc.addEventListener('pointermove',e=>{const o=ptr.get(e.pointerId);if(!o)return;const n=[e.clientX,e.clientY],d=mv.d;if(ptr.size===1){mv.x-=(n[0]-o[0])*d/mv.s;mv.z-=(n[1]-o[1])*d/mv.s;moved+=Math.hypot(n[0]-o[0],n[1]-o[1])}else{const q=[...ptr.entries()].find(([i])=>i!==e.pointerId)[1],a=Math.hypot(o[0]-q[0],o[1]-q[1]),b=Math.hypot(n[0]-q[0],n[1]-q[1]);zoom(b/Math.max(a,1),(n[0]+q[0])/2,(n[1]+q[1])/2);moved+=9}ptr.set(e.pointerId,n);mapDraw()});
const zoom=(f,cx,cy)=>{const d=mv.d,s0=mv.s,wx=mv.x+(cx*d-mc.width/2)/s0,wz=mv.z+(cy*d-mc.height/2)/s0;mv.s=clamp(s0*f,mv.min,(m.city?5:.9)*d);mv.x=wx-(cx*d-mc.width/2)/mv.s;mv.z=wz-(cy*d-mc.height/2)/mv.s};
const mup=e=>{if(!ptr.delete(e.pointerId))return;if(moved<9&&e.type==='pointerup'){let b=null,bd=34;for(const t of m.towns){const d=Math.hypot((t[1]-mv.x)*mv.s/mv.d+innerWidth/2-e.clientX,(t[2]-mv.z)*mv.s/mv.d+innerHeight/2-e.clientY)-t[3]*3;if(d<bd){bd=d;b=t}}if(!b){const[x,z]=inside(mv.x+(e.clientX-innerWidth/2)*mv.d/mv.s,mv.z+(e.clientY-innerHeight/2)*mv.d/mv.s,200),l=m.nearestRoad(x,z);b=['ئەم شوێنە',m.R[l.i*4],m.R[l.i*4+1],0,'pt']}pickTown(b);mapDraw()}};mc.addEventListener('pointerup',mup);mc.addEventListener('pointercancel',mup);mc.addEventListener('wheel',e=>{zoom(Math.exp(-e.deltaY*.0014),e.clientX,e.clientY);mapDraw()},{passive:true});
$('mz1').onclick=()=>{zoom(1.6,innerWidth/2,innerHeight/2);mapDraw()};$('mz0').onclick=()=>{zoom(1/1.6,innerWidth/2,innerHeight/2);mapDraw()};$('mx').onclick=mapClose;
$('mg').onclick=()=>{const t=sel;if(nav&&nav.t===t){nav=null;$('nav').hidden=true;pickTown(t);mapDraw();return}setNav(t);if(mapFrom==='menu'){au.pause(false);start()}else mapClose()};
$('mj').onclick=()=>{const t=sel;if(!t)return;nav=null;$('nav').hidden=true;const k=!m.city&&mapOf(t[0]);if(k){enter(k);return}travel(t);if(mapFrom==='menu'){au.pause(false);start()}else mapClose()};
/* ── two scales: the whole land at 1:12, and towns at full size ── */
let busyMap=false;
async function switchMap(k,at){if(busyMap)return;busyMap=true;const go=mode==='run'||mapFrom==='run'&&mode==='map';$('veil').textContent=k?`بەرەو ${MAPS[k].n}…`:'نەخشەی کوردستان…';$('veil').className='on';mode='load';keep();nav=null;$('nav').hidden=true;sel=null;await new Promise(y=>setTimeout(y,60));
  try{for(const q of tr)if(q.on)freeT(q);for(const L of[deb,falls])while(L.length)kill(L.pop());await w.load(()=>{},k?k+'/':'')}catch(e){$('veil').textContent='نەخشەکە نەکرایەوە';busyMap=false;throw e}
  for(const c of ph.fix.values()){ph.own.delete(c.handle);ph.w.removeCollider(c,false)}ph.fix.clear();m=w.m;ph.m=m;S.map=k;edgeBox();got.clear();hg.clear();pkGone.clear();inTown=null;for(const i in L)delete L[i];cityUI();
  const p=at||start0();mount(S.car,...lane(p[0],p[1],p[2]));if(P.c.plane&&go)skyAt(P.x,P.z,P.yaw);w.near=1;hold_=1;keep();busyMap=false;au.pause(false);if(go){mode='run';screen('hud')}else if(mapFrom==='menu'&&at!==undefined)start();else toMenu();P.fresh=1}
const start0=()=>{const p=m.city?S.cpos[S.map]:S.pos;if(p&&p[0]>m.X0+150&&p[0]<m.X1-150&&p[1]>m.Z0+150&&p[1]<m.Z1-150)return p;return m.city?[m.towns[0][1],m.towns[0][2]]:[m.CIT.x+60,m.CIT.z]};
const enter=k=>switchMap(k,ENTER[k]),ENTER={sirwan:[-215,-385,2.65]};
/* out over the edge of the town: back onto the big map, on the same side */
function leave(){const c=MAPS[S.map],d=Math.hypot(P.x,P.z)||1;toast('نەخشەی کوردستان');return switchMap('',[c.x+P.x/d*260,c.z+P.z/d*260,P.yaw])}
const cityUI=()=>{document.body.classList.toggle('city',!!m.city);$('loc').hidden=!m.city||!S.test;$('ent').hidden=true;$('tb').hidden=!S.test};
function travel(t){for(const q of tr)if(q.on)freeT(q);const l=lane(t[1],t[2]);P.c.plane?skyAt(l[0],l[2],l[3]):putAt(...l);inTown=t;$('veil').textContent=t[3]?`بەرەو ${t[0]}…`:'بەرەو شوێنەکە…';w.near=1;hold_=1;$('veil').className='on'}
let hold_=0; // wait behind a curtain until the new place has been built

/* ── garage and menus ── */
let vi=Math.max(0,CARS.findIndex(c=>c.k===S.car));const price=(k,u)=>[250,600,1300,2800,6000][(ups()[k]||{})[u]||0]*(S.test?0:1)*(1+CARS.findIndex(c=>c.k===k)%5*.35)|0;
function menuUI(){const c=CARS[vi],own_=own(c.k),s=spec(c.k),up=ups()[c.k]||{};$('cn0').textContent=c.n;$('cd0').textContent=c.d;$('mcoin').textContent=S.test?'∞':ku(S.coins);$('tm').hidden=!S.test;
  $('stats').innerHTML=[['خێرایی',s.v/112,ku(s.v*3.6)+' کم/ک'],['هێز',s.P/(s.bike?150:s.plane?300:1200),ku(s.P*1.36)+' ئەسپ'],['پێچکردنەوە',(s.h*s.gr-.7)/.75,'']].concat(s.plane?[]:[['دەرەوەی جادە',(s.off-.6)/.8,'']]).map(([n,v,x])=>`<li><span>${n}</span><i style="--v:${clamp(v,.05,1)*100|0}%"></i><em>${x}</em></li>`).join('');
  $('cols').innerHTML=COLS.map((q,i)=>`<button style="--c:${q}" data-c="${q}" aria-label="ڕەنگ ${ku(i+1)}" aria-pressed="${(S.col[c.k]||DC(c.k))===q}"></button>`).join('');
  $('ups').innerHTML=UPS.map(u=>{const l=up[u.k]||0,p=price(c.k,u.k);return`<button data-u="${u.k}" ${own_&&l<5?'':'disabled'}><span>${u.n}</span><b>${[0,1,2,3,4].map(i=>`<s class="${i<l?'f':''}"></s>`).join('')}</b><em class="${S.coins<p?'no':''}">${l>4?'تەواو':S.test?'+':ku(p)}</em></button>`}).join('');$('ups').hidden=!own_;$('go').hidden=!own_;$('buy').hidden=own_;$('buy').textContent=`بیکڕە بە ${ku(c.cost)}`;$('buy').classList.toggle('no',S.coins<c.cost);
  $('dots').innerHTML=CARS.map((q,i)=>`<i class="${i===vi?'on':''}"></i>`).join('');const t=m.townAt(P.x,P.z);$('inf').innerHTML='';for(const[a,b]of[['شوێن',t?t.t[0]:'ڕێگا'],['شارە بینراوەکان',`${ku(m.towns.filter(t=>t[5]!=='p'&&S.seen[t[0]]).length)} لە ${ku(m.towns.filter(t=>t[5]!=='p').length)}`],['کیلۆمەتر لێخوڕراوە',ku(S.odo/1000)]]){const d=document.createElement('div');d.innerHTML='<small></small><b></b>';d.firstChild.textContent=a;d.lastChild.textContent=b;$('inf').append(d)}}
function swap(k){const t=car.o.position,y=P.yaw;mount(k,t.x,m.surface(t.x,t.z,t.y+2).h,t.z,y)}
function view(d){vi=(vi+d+CARS.length)%CARS.length;const c=CARS[vi];swap(c.k);if(own(c.k)){S.car=c.k;save()}au.sfx('tap');orb=.62;menuUI()}
function keep(){const p=[Math.round(P.x),Math.round(P.z),+P.yaw.toFixed(2)];if(m.city)S.cpos[S.map]=p;else S.pos=p;save()}
function toMenu(){mode='menu';vi=Math.max(0,CARS.findIndex(c=>c.k===S.car));const l=lane(P.x,P.z,P.yaw);mount(S.car,...l);for(const t of tr)if(t.on&&Math.hypot(t.x-l[0],t.z-l[2])<26)freeT(t);keep();orb=.62;camS=null;screen('menu');menuUI();au.setMood(0);au.engine({rpm:0,load:0,v:0,skid:0,nos:0,rain:0,tun:0,on:0});release()}
const release=()=>{for(const k in inp)inp[k]=0;document.querySelectorAll('.ct.on').forEach(e=>e.classList.remove('on'))};
function start(){au.init();au.sfx('tap');if(S.car!==CARS[vi].k){S.car=CARS[vi].k}save();release();mode='run';screen('hud');ctlUI();au.setMood(1);camS=null;fov=60;warm=0;if(P.c.plane&&!hold_)toRoad();$('nav').hidden=!nav;if(P.c.plane&&S.fl<2){S.fl++;$('tip').innerHTML='بازنەکە بۆ سەرەوە ڕابکێشە: بەرز دەبیتەوە. بۆ خوارەوە: دادەبەزیت.<br>بۆ چەپ و ڕاست ڕایبکێشە بۆ پێچکردنەوە.';$('tip').hidden=false;tipT=9}else if(S.runs2<2&&!nav&&!P.c.plane){$('tip').hidden=false;tipT=9}S.runs2++;save();for(let i=0;i<30;i++)spawnT(true)}
function screen(n){for(const i of['menu','hud','pause','set','map','test'])$(i).hidden=i!==n&&!(n==='pause'&&i==='hud');$('tip').hidden=true}
function pause(){if(mode!=='run')return;mode='pause';screen('pause');$('ptest').hidden=!S.test;keep();au.pause(true);release()}
function resume(){mode='run';screen('hud');au.pause(false);release()}
const ctlUI=()=>{document.body.classList.toggle('tilt',S.ctl==='tilt');document.body.classList.toggle('stick',S.ctl==='stick')};let setFrom='menu';
function setUI(){for(const[id,k,o]of[['s-ctl','ctl',[['btn','دوگمە'],['stick','بازنەی سوکان'],['tilt','لارکردنەوە']]],['s-help','help',[[true,'کراوە'],[false,'داخراو']]],['s-q','q',[[-1,'خۆکار'],[0,'نزم'],[1,'مامناوەند'],[2,'بەرز']]],['s-th','theme',[[-1,'خۆی دەگۆڕێت'],...THEMES.map((t,i)=>[i,t.n])]],['s-snd','snd',[[true,'کراوە'],[false,'داخراو']]],['s-mus','mus',[[true,'کراوە'],[false,'داخراو']]],['s-test','test',[[true,'کراوە'],[false,'داخراو']]]]){const e=$(id);e.innerHTML=o.map(([v,n],i)=>`<button data-i="${i}" aria-pressed="${S[k]===v}">${n}</button>`).join('');e.onclick=ev=>{const b=ev.target.closest('button');if(!b)return;S[k]=o[b.dataset.i][0];save();au.init();au.snd.on=S.snd;au.snd.music=S.mus;au.apply();au.sfx('tap');if(k==='q'){qual=S.q<0?S.aq:S.q;autoS=S.q<0?S.as:1;quality();resize()}if(k==='theme'&&S.theme>=0){setTheme(S.theme);w.gk.fill(1e9)}if(k==='ctl')ctlUI();if(k==='test')testMode();setUI()}}}

/* test mode: everything is open and every rule can be changed; real money and upgrades stay as they were */
function testMode(){if(!own(S.car)){S.car='coupe';vi=0}remount();cityUI();for(const i in L)delete L[i];save()}
function remount(){const v=veh.b.linvel(),t=veh.b.translation(),q=veh.b.rotation(),pl=P.c.plane;rotate(q,0,0,-1,V);const y=Math.atan2(-V.x,-V.z),c=CARS.find(c=>c.k===S.car);mount(S.car,t.x,m.surface(t.x,t.z,t.y+2).h,t.z,y);vi=CARS.indexOf(c);camS=null;if(c.plane&&setFrom!=='menu')skyAt(t.x,t.z,y);else if(pl)putAt(...lane(t.x,t.z,y));else if(!c.plane)veh.b.setLinvel({x:v.x,y:0,z:v.z},true)}
function testUI(){const row=(id,o,cur)=>{$(id).innerHTML=o.map(([v,n])=>`<button data-v="${v}" aria-pressed="${String(v)===String(cur)}">${n}</button>`).join('')},t=S.tst;
  row('t-car',CARS.map(c=>[c.k,c.n]),S.car);row('t-th',[[-1,'خۆکار'],...THEMES.map((t,i)=>[i,t.n])],S.theme);row('t-tr',[[0,'هیچ'],[1,'کەم'],[2,'ئاسایی'],[3,'زۆر']],t.tr);row('t-dmg',[[true,'کراوە'],[false,'داخراو']],t.dmg);row('t-nos',[[false,'ئاسایی'],[true,'بێکۆتایی']],t.nos);row('t-pow',[[.6,'کەم'],[1,'ئاسایی'],[1.6,'زۆر'],[2.5,'زۆر زۆر']],t.pow);row('t-grip',[[.6,'خلیسک'],[1,'ئاسایی'],[1.4,'بەهێز']],t.grip);
  row('t-go',(m.city?[['','نەخشەی کوردستان']]:[['sirwan','سیروان']]).concat(['هەولێر','سلێمانی','دهۆک','کەرکووک','هەڵەبجە'].map(n=>[n,n])),'-');row('t-do',[['fix','چاککردنەوە'],['road','بیخە سەر جادە'],['car','ئۆتۆمبێلێک دابنێ لە پێشم'],['up','هەموو بەهێزکردنەکان'],['up0','بێ بەهێزکردن']],'-')}
function testOpen(){if(mode!=='run')return;pause();mode='pause';setFrom='pause';screen('test');testUI()}
$('test').onclick=e=>{const b=e.target.closest('button[data-v]');if(!b)return;const id=b.parentNode.id,v=b.dataset.v,t=S.tst;au.sfx('tap');
  if(id==='t-car'){S.car=v;remount()}else if(id==='t-th'){S.theme=+v;if(S.theme>=0){setTheme(S.theme);w.gk.fill(1e9)}}else if(id==='t-tr'){t.tr=+v;let n=0;const N=[0,6,13,16][t.tr];for(const q of tr)if(q.on&&!q.pk&&!q.wreck&&++n>N)freeT(q);if(m.nearestRoad(P.x,P.z))for(let i=0;i<30&&t.tr>1;i++)if(tr.filter(q=>q.on&&!q.pk).length<N)spawnT(true)}else if(id==='t-dmg'){t.dmg=v==='true';if(!t.dmg)repair(true)}else if(id==='t-nos')t.nos=v==='true';else if(id==='t-pow'||id==='t-grip'){t[id.slice(2)]=+v;remount()}
  else if(id==='t-go'){resume();if(v==='sirwan')enter(v);else if(v==='')leave();else goTown(v);return}
  else if(v==='fix')repair(true);else if(v==='road'){toRoad();resume();return}else if(v==='car'){resume();dummy();return}else if(v==='up'||v==='up0'){S.tup[S.car]=v==='up'?{e:5,h:5,n:5}:{};remount()}save();testUI()};
async function goTown(n){if(m.city)await switchMap('',[MAPS[S.map].x,MAPS[S.map].z]);const t=m.towns.find(t=>t[0].replace(/ھ/g,'ه')===n);if(t)travel(t)}
/* a car to crash into */
function dummy(){const t=PK.find(t=>!t.on)||PK[0];if(t.on)freeT(t);if(P.c.plane)return;const n=m.nearestRoad(P.x,P.z),d=22+veh.v*1.6;m.along(n.e,n.s,A);const q=A.tx*-Math.sin(P.yaw)+A.tz*-Math.cos(P.yaw)>0?1:-1,s=n.s+q*d;let x,z,y;if(s>0&&s<n.e.len){m.along(n.e,s,A);const o=laneO(n.e,1);x=A.x-A.tz*q*o;z=A.z+A.tx*q*o;y=Math.atan2(-A.tx*q,-A.tz*q)}else{x=P.x-Math.sin(P.yaw)*d;z=P.z-Math.cos(P.yaw)*d;y=P.yaw}t.id='dummy';standAt(t,x,z,y)}

/* ── input ── */
const hold=(id,k)=>{const e=$(id),on=v=>ev=>{ev.preventDefault();inp[k]=v;e.classList.toggle('on',!!v);if(v)try{e.setPointerCapture(ev.pointerId)}catch(q){}};e.addEventListener('pointerdown',on(1));for(const n of['pointerup','pointercancel','lostpointercapture'])e.addEventListener(n,on(0))};
hold('bl','l');hold('br','r');hold('bb','b');hold('bg','g');hold('bh','h');hold('bn','n');
{const e=$('st'),kn=e.firstElementChild;let id=null;const mv_=ev=>{const r=e.getBoundingClientRect(),R=r.width/2;let x=(ev.clientX-r.left-R)/(R*.72),y=(ev.clientY-r.top-R)/(R*.72);const l=Math.hypot(x,y);if(l>1){x/=l;y/=l}kn.style.transform=`translate(${x*R*.55}px,${y*R*.55}px)`;const f=v=>Math.sign(v)*Math.max(0,(Math.abs(v)-.07)/.93)**1.25;inp.sx=f(x);inp.sy=-f(y)},end=ev=>{if(ev.pointerId!==id)return;id=null;inp.sx=inp.sy=0;kn.style.transform=''};
 e.addEventListener('pointerdown',ev=>{ev.preventDefault();id=ev.pointerId;try{e.setPointerCapture(id)}catch(q){}mv_(ev)});e.addEventListener('pointermove',ev=>{if(ev.pointerId===id)mv_(ev)});for(const n of['pointerup','pointercancel','lostpointercapture'])e.addEventListener(n,end)}
const KM={ArrowLeft:'l',KeyA:'l',ArrowRight:'r',KeyD:'r',ArrowDown:'b',KeyS:'b',ArrowUp:'g',KeyW:'g',Space:'h',ShiftLeft:'n'};
addEventListener('keydown',e=>{if(e.code==='Escape')return back();if(e.repeat)return;if(mode==='run'){if(P.c.plane&&(e.code==='ArrowUp'||e.code==='ArrowDown')){inp[e.code==='ArrowUp'?'u':'d']=1;e.preventDefault();return}if(KM[e.code]){inp[KM[e.code]]=1;e.preventDefault()}if(e.code==='KeyC')$('bc').onclick();if(e.code==='KeyM')mapOpen('run');if(e.code==='KeyT'&&S.test)testOpen()}});addEventListener('keyup',e=>{if(e.code==='ArrowUp')inp.u=0;if(e.code==='ArrowDown')inp.d=0;if(KM[e.code])inp[KM[e.code]]=0});
addEventListener('devicemotion',e=>{const q=e.accelerationIncludingGravity;if(!q||q.x==null)return;const a=((window.screen&&window.screen.orientation?window.screen.orientation.angle:window.orientation||0)+360)%360,v=a===90?q.y:a===270?-q.y:a===180?q.x:-q.x,t=clamp((Math.abs(v)-.35)/3.8,0,1)*Math.sign(v);inp.tilt+=(t-inp.tilt)*.35});
$('c').addEventListener('pointerdown',e=>{drag=e.clientX+1e-6});addEventListener('pointermove',e=>{if(!drag)return;if(mode==='menu')orb-=(e.clientX-drag)*.008;else if(mode==='run'){lookX=clamp(lookX-(e.clientX-drag)*.007,-3.1,3.1);lookT=1.6}else return;drag=e.clientX+1e-6});for(const n of['pointerup','pointercancel'])addEventListener(n,e=>{if(e.target===$('c'))drag=0});addEventListener('contextmenu',e=>e.preventDefault());
const tap=(id,f)=>$(id).onclick=()=>{au.init();au.sfx('tap');f()};
$('pv').onclick=()=>view(-1);$('nx').onclick=()=>view(1);$('go').onclick=start;$('bp').onclick=pause;$('res').onclick=resume;tap('mapb',()=>mapOpen('menu'));$('mini').onclick=()=>mapOpen('run');$('bc').onclick=()=>{S.cam=(S.cam+1)%3;save();camS=null;au.sfx('tap')};$('fix').onclick=()=>repair();$('tb').onclick=testOpen;$('tx').onclick=resume;$('ptest').onclick=()=>{mode='run';testOpen()};$('ent').onclick=()=>{const k=nearMap();if(k)enter(k)};$('mb').onclick=()=>{const c=MAPS[S.map],f=mapFrom;switchMap('',[c.x,c.z]).then(()=>{mapOpen(f)})};
$('quit').onclick=()=>{au.pause(false);toMenu()};$('unst').onclick=()=>{toRoad();resume()};tap('gear',()=>{setFrom='menu';setUI();screen('set');mode='set'});$('pset').onclick=()=>{setFrom='pause';setUI();screen('set');mode='set'};$('sx').onclick=()=>{if(setFrom==='pause'){mode='pause';screen('pause')}else{mode='menu';screen('menu');menuUI()}};
$('buy').onclick=()=>{au.init();const c=CARS[vi];if(S.coins<c.cost){au.sfx('no');return}S.coins-=c.cost;S.own.push(c.k);S.car=c.k;save();au.sfx('buy');menuUI()};
$('cols').onclick=e=>{const b=e.target.closest('button');if(!b)return;au.init();S.col[CARS[vi].k]=b.dataset.c;car.color(b.dataset.c);save();au.sfx('tap');menuUI()};
$('ups').onclick=e=>{const b=e.target.closest('button');if(!b)return;au.init();const k=CARS[vi].k,u=b.dataset.u,p=price(k,u);if(S.coins<p){au.sfx('no');return}S.coins-=p;const q=ups();(q[k]=q[k]||{})[u]=((q[k]||{})[u]||0)+1;save();au.sfx('buy');swap(k);menuUI()};
function back(){if(mode==='run'){pause();return true}if(mode==='pause'){resume();return true}if(mode==='set'){$('sx').onclick();return true}if(mode==='map'){mapClose();return true}return false}
window.onAndroidBack=back;window.onAndroidPause=()=>{pause();if(P&&!busyMap)keep();au.pause(true)};window.onAndroidResume=()=>{if(mode!=='pause'&&mode!=='map')au.pause(false)};document.addEventListener('visibilitychange',()=>document.hidden?window.onAndroidPause():window.onAndroidResume());

/* ── loop ── */
let last=0,warm=0,ft=16,ftN=0,sv=0;
function tick(dt){
  if(mode==='pause'||mode==='map'||mode==='load'||busyMap)return;time+=dt;U.uTime.value=time%2000;weather(dt);
  if(hold_){w.update(P.x,P.z,true);hold_+=dt;if(hold_>1.5&&!w.near&&w.want.length<14||hold_>8){hold_=0;$('veil').className='';for(let i=0;i<30;i++)spawnT(true)}else{if(!veh.plane)ph.step(dt);place(dt);camera(dt);lights(dt);return}}
  if(mode==='run')drive(dt);else{veh.in.hb=1;veh.in.th=veh.in.br=veh.in.st=0;ph.patch(P.x,P.z);ph.step(dt)}
  place(dt);traffic(dt);impacts();bits(dt);coins();
  if(mode==='run'){trails(dt);places();navUp(dt);camera(dt);hud(dt);if((sv+=dt)>12){sv=0;keep()}
    au.engine({rpm:clamp((veh.rpm-600)/6700,0,1),load:veh.thr||0,v:clamp(veh.v/85,0,1),skid:clamp(veh.slip*(veh.w[2].k?.5:1)+(P.rough||0)*.25,0,1),nos:veh.nosOn,rain:U.uWet.value>.5&&U.uSnow.value<.5,tun:0,on:1,p:P.c.bike?1.35:P.c.plane?.72:1});if(P.c.plane)hoops()}else{menuCam(dt);hoopM.visible=false}
  lights(dt);smoke.up(dt);sparks.up(dt);w.update(P.x,P.z,false)}
function perf(ms){if(S.q>=0||mode!=='run')return;if(++warm<30)return;if(ms>250)return;ft=lerp(ft,ms,.07);if(++ftN<45)return;let c=0;if(ft>21&&(autoS>.55||qual>0)){if(autoS>.75||!qual)autoS=Math.max(.55,autoS-(ft>32?.25:.13));else{qual--;autoS=.85}c=1;P.up=(P.up||0)+1}else if(ft<17.6&&ftN>420&&(P.up||0)<3&&(autoS<1||qual<2)){if(autoS<1)autoS=Math.min(1,autoS+.13);else{qual++;autoS=.85}c=1}if(c){S.aq=qual;S.as=autoS;quality();resize();save();ftN=0;warm=0;ft=18}}
function loop(t){requestAnimationFrame(loop);const ms=t-last;last=t;const dt=Math.min(ms/1000,.1);if(!(dt>0))return;tick(dt);if(mode!=='map'&&!busyMap)g.render();perf(ms)}
(async()=>{const bar=v=>$('lb').style.transform=`scaleX(${v})`;
  try{const f=Promise.all(['700 20px Marhey','500 20px Vazirmatn','800 20px Vazirmatn'].map(f=>document.fonts.load(f,'ڕێگا'))).catch(()=>{});
    await w.load(v=>bar(v*.45),S.map?S.map+'/':'');m=w.m;ph=await Phys.make(m);ph.onHit=onHit;await f;shopNames();bar(.55);edgeBox();makeTraffic();setTheme(S.theme>=0?S.theme:[1,0,1][Math.random()*3|0]);
    cityUI();const p=start0();if(!own(S.car))S.car='coupe';mount(S.car,...lane(p[0],p[1],p[2]));quality();
    for(let i=0;i<260;i++){w.update(P.x,P.z,true);const n=w.left||0;bar(.55+.4*clamp(1-n/60,0,1));if(i>4&&w.ready()&&!w.pend.size)break;await new Promise(r=>setTimeout(r,25))}w.gr.visible=qual>0;
    toMenu();tick(.016);for(const t of tr)t.o.visible=true;rain.visible=snow.visible=true;g.render();for(const t of tr)t.o.visible=t.on;$('load').classList.add('off');setTimeout(()=>$('load').remove(),700);if(!window.NOLOOP)requestAnimationFrame(t=>{last=t;requestAnimationFrame(loop)})}
  catch(e){const q=$('load').querySelector('p');q.textContent='هەڵە: '+(e&&e.message||e);throw e}})();
window.Z={get P(){return P},get veh(){return veh},get car(){return car},get mode(){return mode},get nav(){return nav},get ph(){return ph},get m(){return m},get sel(){return sel},get qual(){return qual},g,w,S,tick,start,toMenu,view,setTheme,setNav,travel,putAt,lane,mapOpen,mapDraw,mv,pickTown,U,THEMES,inp,tr,cam,deb,falls,marks,smoke,th,resize,repair,save,skyAt,toRoad,helper,setQ(q){qual=q;quality();resize()},get fps(){return[ft,qual,autoS]},perf,wreckT,spawnT,switchMap,enter,leave,testOpen,dummy,PK,get busy(){return busyMap||hold_}};

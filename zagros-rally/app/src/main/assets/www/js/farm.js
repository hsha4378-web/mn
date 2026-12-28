// Ploughing and farming. A field is a grid of 1 m squares; the tractor works the squares its implement passes over.
// The own field goes plough → sow → water → grow (thirsty once more half way) → harvest → sell in the bazaar; the neighbours pay for ploughing.
// h: what main.js lends (see FARM there). The state is kept in S.farm; growing goes on by the clock, also while the game is closed.
import {T,clamp,lerp,patch,noise2} from './gfx.js';
import {Build} from './cars.js';
import {GOODS} from './ranch.js';
/* [id, x, z of the middle, width along x, length along z]; open level ground beside a road, away from houses, trees and orchards */
const PLACE={sirwan:{market:['بازاڕی سیروان',-180,-172],garden:[-325,-1426,50],F:[['own',-342,-1316,28,44],['own2',-316,-1270,44,28],['n1',-300,-956,28,44],['n2',-336,94,28,44],['n3',-24,-644,28,44]]}};
export const CROP={wheat:{n:'گەنم',cost:20,kg:800,pay:.6,grow:80,h:.95,c0:'#5f8f2c',c1:'#d9b04a'},maize:{n:'گەنمەشامی',cost:40,kg:1000,pay:.75,grow:140,h:2.1,c0:'#4f8a2a',c1:'#b9a24a'},
  tomato:{n:'تەماتە',cost:60,kg:1200,pay:.8,grow:160,h:.85,c0:'#7fae62',c1:'#ffffff'},melon:{n:'شووتی',cost:70,kg:1800,pay:.65,grow:200,h:.5,c0:'#7fae62',c1:'#ffffff'},sun:{n:'گوڵەبەڕۆژە',cost:50,kg:700,pay:1.4,grow:180,h:1.7,c0:'#7fae62',c1:'#ffffff'}},GRAN={n:'هەنار',pay:1.5};
const LAND2=500,MANURE=30,SPRAY=20,PICKS=20,APIECE=12,REGROW=480e3;
/* prices go up and down every ten minutes */
const price=k=>{const c=k==='gran'?GRAN:CROP[k]||GOODS[k];let h=Math.floor(Date.now()/6e5)*31+k.length*7+k.charCodeAt(0);h=Math.imul(h^h>>>13,1274126177)>>>0;return c.pay*(.8+(h%41)/100)},nameOf=k=>k==='gran'?GRAN.n:(CROP[k]||GOODS[k]).n;
export const HALF=1.95,ENOUGH=.86;const FAST=8,REST=600e3,/* what the neighbours pay, and how far they must trust the player */NB={n1:[120,0],n2:[140,40],n3:[170,60]},FULL=.97,fa=n=>String(Math.round(n)).replace(/\d/g,d=>'٠١٢٣٤٥٦٧٨٩'[d]);
/* steps of the own field */
const PLOUGH=0,CHOOSE=1,SOW=2,DRY=3,GROW=4,THIRST=5,GROW2=6,RIPE=7;export const GO={PLOUGH,CHOOSE,SOW,DRY,GROW,THIRST,GROW2,RIPE};
const TOOL={[PLOUGH]:'plough',[SOW]:'seeder',[RIPE]:'reaper'},DOING={[PLOUGH]:'جووتکردن',[SOW]:'تۆوکردن',[RIPE]:'دروێنە'};
/* ── what hangs behind the tractor (metres; the ground is 0, behind is +z) ── */
const P_={blue:0x1c4f9c,red:0xa3231c,steel:0x8c8f92,dark:0x2a2c2e,sack:0xcdbb93,green:0x2c6b35};
export function tool(k,big){const g=new T.Group(),L={},b=c=>L[c]||(L[c]=new Build()),box=(c,...a)=>b(c).box(...a),m=big?1.7:1;
  for(const q of[-1,1])box('dark',.06,.07,.75,q*.36,.62,.35);box('dark',.8,.09,.09,0,.62,.68);
  if(big&&k!=='load')for(const q of[-1,1]){box('dark',.16,.6,.6,q*1.86*m,.3,1.3,.78);box('red',.1,.1,1.5,q*1.2,.95,.9);box('steel',.06,.5,.06,q*1.2,1.15,.6,-.5)}
  if(k==='plough'){const n=big?15:9;box('blue',3.7*m,.13,.13,0,.72,.8);box('blue',3.7*m,.11,.11,0,.72,1.35);for(const q of[-1.2,0,1.2])box('blue',.1,.1,.6,q*m,.74,1.08);for(let i=0;i<n;i++){const x=(-1.72+i*3.44/(n-1))*m,z=i%2?.8:1.35;box('dark',.06,.62,.09,x,.42,z,.25);box('steel',.26,.24,.05,x+.05,.13,z+.1,-.5,.5)}}
  else if(k==='seeder'){const n=big?24:14;box('red',3.5*m,.5,.55,0,1.0,1.0);box('dark',3.54*m,.05,.6,0,1.27,1.0);box('red',3.6*m,.1,.1,0,.5,.95);for(let i=0;i<n;i++){const x=(-1.62+i*3.25/(n-1))*m;box('dark',.035,.62,.035,x,.46,1.12,-.25);box('steel',.03,.26,.26,x,.14,1.25,.78)}for(const q of[-1,1])box('dark',.14,.62,.62,q*1.84*m,.31,1.0,.78)}
  else if(k==='reaper'){const n=big?41:24;box('green',3.7*m,.75,.9,0,.72,1.15);box('dark',3.8*m,.1,.35,0,.3,.72);for(let i=0;i<n;i++)box('steel',.03,.03,.26,(-1.75+i*3.5/(n-1))*m,.2,.55);for(const q of[-1,1])box('dark',.12,.56,.56,q*1.92*m,.28,1.3,.78);box('green',.9,.5,.5,.9,1.3,1.2)}
  else{box('dark',1.9,.08,1.25,0,.72,1.25);for(const z of[.65,1.85])box('blue',1.9,.3,.05,0,.9,z);for(const[x,y,z]of[[-.6,.92,1],[0,.92,1],[.6,.92,1],[-.6,.92,1.5],[0,.92,1.5],[.6,.92,1.5],[-.3,1.22,1.25],[.3,1.22,1.25]])b('sack').geo(new T.SphereGeometry(1,12,8),0,new T.Matrix4().makeScale(.29,.17,.36).setPosition(x,y,z))}
  for(const c in L){const m=new T.Mesh(L[c].done(),new T.MeshStandardMaterial({color:P_[c],roughness:c==='steel'?.4:.75,metalness:c==='steel'?.6:.1}));m.castShadow=true;g.add(m)}g.position.z=1.9;return g}
export const drop=o=>{o.parent&&o.parent.remove(o);o.traverse(q=>{if(q.geometry){q.geometry.dispose();q.material.dispose()}})};
/* a bunch of stalks, drawn once: grey, the colour comes from the ripeness */
const PIC={};function pic(k){if(PIC[k])return PIC[k];const c=document.createElement('canvas');c.width=c.height=256;const x=c.getContext('2d');let s=7;const r=()=>(s=s*16807%2147483647)/2147483647;x.lineCap='round';const line=(w,g,...p)=>{x.strokeStyle=`rgb(${g},${g},${g})`;x.lineWidth=w;x.beginPath();x.moveTo(p[0],p[1]);x.quadraticCurveTo(p[2],p[3],p[4],p[5]);x.stroke()};
  if(k==='wheat')for(let i=0;i<34;i++){const a=8+r()*240,t=a+(r()-.5)*30,y=14+r()*50,g=150+r()*90|0;line(3.4,g*.8|0,a,256,a,140,t,y+20);line(9,g,t,y+34,t,y+16,t+(r()-.5)*8,y);if(i%2)line(4,g*.7|0,a,210,a+(r()-.5)*40,160,a+(r()-.5)*70,150+r()*40)}
  else if(k==='tomato'||k==='melon'||k==='sun'){const G=()=>`rgb(${40+r()*50|0},${95+r()*70|0},${25+r()*30|0})`,ball=(a,y,q,c)=>{x.fillStyle=c;x.beginPath();x.arc(a,y,q,0,7);x.fill()},leaf=(a,y,q,t)=>{x.fillStyle=G();x.beginPath();x.ellipse(a,y,q,q*.5,t,0,7);x.fill()};
    if(k==='sun')for(let i=0;i<4;i++){const a=34+i*62+(r()-.5)*14,y=44+r()*26;x.strokeStyle='#4d7a2c';x.lineWidth=8;x.beginPath();x.moveTo(a,256);x.lineTo(a,y);x.stroke();for(let j=0;j<5;j++)leaf(a+(j%2?20:-20),230-j*32,22,j%2?-.5:.5);for(let j=0;j<14;j++){const t=j/14*6.283;x.fillStyle=j%2?'#f2b50f':'#ffcf2a';x.beginPath();x.ellipse(a+Math.cos(t)*22,y+Math.sin(t)*22,12,6,t,0,7);x.fill()}ball(a,y,16,'#4a2c12')}
    else{for(let i=0;i<130;i++){const y=k==='melon'?120+r()*130:30+r()*220;leaf(14+r()*228,y,15+r()*12,r()*3)}if(k==='tomato')for(let i=0;i<22;i++)ball(24+r()*208,60+r()*180,10+r()*4,r()<.8?'#d3261a':'#e8842a');else for(let i=0;i<3;i++){const a=50+i*76,y=200+r()*14;x.save();x.beginPath();x.ellipse(a,y,38,30,0,0,7);x.fillStyle='#2f6b2a';x.fill();x.clip();for(let j=-3;j<4;j++){x.strokeStyle='#8fbf62';x.lineWidth=5;x.beginPath();x.moveTo(a+j*13,y-34);x.quadraticCurveTo(a+j*17,y,a+j*13,y+34);x.stroke()}x.restore()}}}
  else for(let i=0;i<5;i++){const a=30+i*49+(r()-.5)*18,g=170+r()*60|0;line(8,g*.75|0,a,256,a,120,a,20);for(let j=0;j<7;j++){const q=j%2?1:-1,y=215-j*28;line(9,g*(.7+r()*.3)|0,a,y,a+q*26,y-40,a+q*48,y+4+r()*16)}line(9,240,a+5,128,a+9,110,a+9,96)}
  const t=new T.CanvasTexture(c);t.colorSpace=T.SRGBColorSpace;t.anisotropy=4;return PIC[k]=t}
class Field{
  constructor(d,h){[this.id,this.x,this.z,this.w,this.l]=d;this.h=h;this.X=this.x-this.w/2;this.Z=this.z-this.l/2;this.n=this.w*this.l;this.g=new Uint8Array(this.n);this.c=0;this.own=this.id.startsWith('own')}
  /* the second field has to be bought first, in the public game every one */
  get mine(){return this.own&&(this.id==='own'&&!this.h.pub||!!this.o.b)}
  load(o){this.o=o;o.st=o.st|0;this.g.fill(0);if(o.g)try{const b=atob(o.g);for(let i=0;i<this.n;i++)this.g[i]=b.charCodeAt(i>>3)>>(i&7)&1}catch(e){}this.count()}
  count(){let c=0;for(const v of this.g)c+=v;this.c=c}
  keep(){if(!this.c){delete this.o.g;return}const b=new Uint8Array(Math.ceil(this.n/8));for(let i=0;i<this.n;i++)if(this.g[i])b[i>>3]|=1<<(i&7);this.o.g=btoa(String.fromCharCode(...b))}
  step(st){this.o.st=st;this.g.fill(0);this.c=0;delete this.o.g;this.look=1}
  dist(x,z){return Math.hypot(Math.max(0,Math.abs(x-this.x)-this.w/2),Math.max(0,Math.abs(z-this.z)-this.l/2))}
  /* the squares under a bar of 2 × HALF m at x, z across the direction of travel; returns how many are new */
  work(x,z,fx,fz,hf=HALF){let n=0;const R=Math.ceil(hf+1);for(let j=Math.max(0,Math.floor(z-this.Z)-R);j<=Math.min(this.l-1,Math.floor(z-this.Z)+R);j++)for(let i=Math.max(0,Math.floor(x-this.X)-R);i<=Math.min(this.w-1,Math.floor(x-this.X)+R);i++){const k=j*this.w+i;if(this.g[k])continue;const ex=this.X+i+.5-x,ez=this.Z+j+.5-z;if(Math.abs(ex*fx+ez*fz)<.8&&Math.abs(-ex*fz+ez*fx)<hf+.2){this.g[k]=1;n++;if(this.crop&&this.o.st===RIPE)this.cut(k)}}this.c+=n;if(n)this.paint();return n}
  /* ── on the screen ── */
  show(){if(this.m)return;/* the ground is drawn as flat triangles on a 4 m net: the field stays above them */const K=new Map(),kn=(i,j)=>{const k=i+'_'+j;let v=K.get(k);if(v===undefined)K.set(k,v=this.h.ground(i*4,j*4));return v},net=(x,z)=>{const i=Math.floor(x/4),j=Math.floor(z/4),u=x/4-i,v=z/4-j,a=kn(i,j),b=kn(i+1,j),c=kn(i,j+1),d=kn(i+1,j+1);return(i+j)%2?u+v<1?a+(b-a)*u+(c-a)*v:d+(c-d)*(1-u)+(b-d)*(1-v):u>v?a+(b-a)*u+(d-b)*v:a+(d-c)*u+(c-a)*v};const N=[this.w,this.l],sx=N[0]+2,sz=N[1]+2,g=new T.PlaneGeometry(sx,sz,sx,sz).rotateX(-Math.PI/2),p=g.attributes.position;for(let i=0;i<p.count;i++){const x=p.getX(i)+this.x,z=p.getZ(i)+this.z;p.setXYZ(i,x,Math.max(this.h.ground(x,z),net(x,z))+.05,z)}g.computeVertexNormals();
    this.d=new Uint8Array(this.n*4);const t=this.t=new T.DataTexture(this.d,this.w,this.l);t.magFilter=t.minFilter=T.LinearFilter;
    const m=new T.MeshStandardMaterial({roughness:1,metalness:0,transparent:true,depthWrite:false,polygonOffset:true,polygonOffsetFactor:-3,polygonOffsetUnits:-6});m.userData.u={tF:{value:t},uF:{value:new T.Vector4(this.X,this.Z,1/this.w,1/this.l)}};
    patch(m,{key:'field1',head:'uniform sampler2D tF;uniform vec4 uF;vec4 fT;float fr,fn;',color:`{vec2 q=(vWp.xz-uF.xy)*uF.zw;float e=texture2D(tN,vWp.xz*.31).b,b=texture2D(tN,vWp.xz*.07).g,f=texture2D(tN,vWp.xz*1.7).b;fT=texture2D(tF,q);fT.r=smoothstep(.3,.7,fT.r+(e-.5)*.4);
 float ds=length(cameraPosition-vWp);fn=smoothstep(70.,14.,ds);fr=vWp.x*mix(15.7,25.1,fT.b);float s=.5+.5*sin(fr+e*1.2);
 vec3 st=mix(vec3(.36,.27,.13),vec3(.55,.43,.22),f)*(.75+.5*b),so=mix(vec3(.085,.052,.03),vec3(.2,.13,.08),s*.55+f*.45)*(.8+.5*b);so=mix(so,vec3(.25,.175,.115)*(.8+.4*f),fT.b*.55);
 diffuseColor.rgb=mix(st,so,fT.r)*mix(1.,.5,fT.g);vec2 w=min(q,1.-q)/uF.zw;float k=min(w.x,w.y);diffuseColor.a=smoothstep(-.7,.5,k+(e-.5)*1.1+(b-.5));}`,
      rough:'roughnessFactor=mix(1.,.62,fT.g);',normal:'normal=normalize(normal+(viewMatrix*vec4(cos(fr)*mix(.12,.7,fT.r*(1.-fT.b*.6))*fn,0.,0.,0.)).xyz);'});
    this.m=new T.Mesh(g,m);this.m.receiveShadow=true;this.m.renderOrder=1;this.h.scene.add(this.m);this.wet=this.wet||0;this.look=1;this.post()}
  /* a board at the corner that is nearest to the road */
  post(){const G=this.g_=new T.Group(),c=document.createElement('canvas');c.width=512;c.height=224;const x=c.getContext('2d');x.fillStyle=this.own?this.mine?'#1c6b3a':'#a3401c':'#6b4a1c';x.fillRect(0,0,512,224);x.strokeStyle='#fff';x.lineWidth=10;x.strokeRect(12,12,488,200);x.fillStyle='#fff';x.textAlign='center';x.direction='rtl';x.font='800 78px Vazirmatn';x.fillText(this.own?this.mine?'کێڵگەی من':'بۆ فرۆشتن':'زەویی دراوسێ',256,104);x.font='700 46px Vazirmatn';x.fillText(this.own?this.mine?'کشتوکاڵ':'زەوی · '+this.h.ku(LAND2):'جووتکردن بە پارە',256,172);const t=new T.CanvasTexture(c);t.colorSpace=T.SRGBColorSpace;
    let b=1e9,p=[0,0,0];for(const[i,j]of[[-1,-1],[1,-1],[-1,1],[1,1]]){const X=this.x+i*(this.w/2+.8),Z=this.z+j*(this.l/2+.8),r=this.h.road(X,Z);if(r[2]<b){b=r[2];p=[X,Z,Math.atan2(r[0]-X,r[1]-Z)]}}const y=this.h.ground(p[0],p[1]),bd=new T.Mesh(new T.PlaneGeometry(2.3,1),new T.MeshStandardMaterial({map:t,roughness:.6,side:T.DoubleSide})),pl=new T.Mesh(new T.BoxGeometry(.09,2.6,.09),new T.MeshStandardMaterial({color:0x4a4d50,roughness:.6}));bd.position.set(0,2.1,.06);pl.position.y=1.2;bd.castShadow=pl.castShadow=true;G.add(bd,pl);G.position.set(p[0],y,p[1]);G.rotation.y=p[2];this.h.scene.add(G)}
  hide(){if(this.m){drop(this.m);this.t.dispose();this.m=null}if(this.g_){this.g_.children[0].material.map.dispose();drop(this.g_);this.g_=null}this.bare()}
  bare(){if(this.crop){this.h.scene.remove(this.crop);this.crop.geometry.dispose();this.crop.material.dispose();this.crop.dispose();this.crop=null}}
  paint(){if(!this.m)return;const s=this.o.st,o=this.own;for(let i=0;i<this.n;i++){const g=this.g[i],k=i*4;this.d[k]=(o?s===PLOUGH?g:s===RIPE?1-g:1:s?1:g)*255;this.d[k+1]=o&&s>SOW&&s<RIPE?this.wet*255:0;this.d[k+2]=(o?s===SOW?g:s>SOW?1:0:0)*255}this.t.needsUpdate=true}
  /* how far it has grown, 0 … 1, or -1 when there is nothing to see */
  grown(){const s=this.o.st;if(!this.own||s<GROW)return-1;if(s===RIPE)return 1;if(s===THIRST)return.5;const q=clamp((Date.now()-this.o.t)/1000/CROP[this.o.k].grow,0,1);return s===GROW?q*.5:.5+q*.5}
  plant(q){const C=CROP[this.o.k],N=this.n*2;if(this.crop&&this.crop.k!==this.o.k)this.bare();if(!this.crop){const p=[],u=[],n=[],I=[];for(let i=0;i<3;i++){const a=i*Math.PI/3+.3,x=Math.cos(a)*.52,z=Math.sin(a)*.52,o=p.length/3;p.push(-x,0,-z,x,0,z,x,1,z,-x,1,-z);u.push(0,0,1,0,1,1,0,1);n.push(0,1,0,0,1,0,0,1,0,0,1,0);I.push(o,o+1,o+2,o,o+2,o+3)}const g=new T.BufferGeometry();g.setAttribute('position',new T.Float32BufferAttribute(p,3));g.setAttribute('normal',new T.Float32BufferAttribute(n,3));g.setAttribute('uv',new T.Float32BufferAttribute(u,2));g.setIndex(I);
      const m=patch(new T.MeshStandardMaterial({map:pic(this.o.k),alphaTest:.4,side:T.DoubleSide,roughness:.9}),{key:'crop1',vpos:'transformed.x+=sin(uTime*1.7+instanceMatrix[3].x*.35+instanceMatrix[3].z*.22)*.07*position.y;',normal:'normal=normalize((viewMatrix*vec4(0.,1.,0.,0.)).xyz);'});this.crop=new T.InstancedMesh(g,m,N);this.crop.k=this.o.k;this.crop.frustumCulled=false;this.crop.receiveShadow=true;this.h.scene.add(this.crop)}
    const M=new T.Matrix4(),h=Math.max(.06,C.h*Math.pow(q,.8)),w=lerp(.45,1,Math.min(1,q*2)),hs=(a,b)=>noise2(a*7.31+.5,b*5.77+.5,3);this.crop.material.color.set(C.c0).lerp(new T.Color(C.c1),clamp(q*2.4-1.4,0,1));for(let i=0;i<this.n;i++)for(let j=0;j<2;j++){const x=this.X+i%this.w+.25+j*.5,z=this.Z+(i/this.w|0)+.25+hs(i,j)*.5,s=this.o.st===RIPE&&this.g[i]?0:1,a=hs(j+9,i)*6.28;M.makeRotationY(a);M.scale(new T.Vector3(w*s,h*(.82+.36*hs(i+4,j))*s,w*s));M.setPosition(x,this.h.ground(x,z)+.03,z);this.crop.setMatrixAt(i*2+j,M)}this.crop.instanceMatrix.needsUpdate=true}
  cut(k){const M=new T.Matrix4().makeScale(0,0,0);this.crop.setMatrixAt(k*2,M);this.crop.setMatrixAt(k*2+1,M);this.crop.instanceMatrix.needsUpdate=true}
}
export class Farm{
  constructor(h){this.h=h;this.F=[];this.t=0;this.sv=0;this.tick_=0;this.box=document.getElementById('fm');this.box.onpointerdown=e=>{const b=e.target.closest('button');if(b){e.preventDefault();e.stopPropagation();this.do(b.dataset.k)}}}
  /* the town has changed */
  open(map){if(map===this.map)return;this.shut();this.map=map;const p=PLACE[map];this.D=p||null;if(!p)return;const S=this.h.S;S.farm=S.farm||{};for(const d of p.F){const f=new Field(d,this.h);f.load(S.farm[f.id]=S.farm[f.id]||{st:0});this.F.push(f)}}
  shut(){this.keep();this.h.tech().shut();for(const f of this.F)f.hide();this.F=[];this.hang(null);this.ui('',[])}
  keep(){for(const f of this.F)f.keep()}
  price(k){return price(k)}
  nameOf(k){return nameOf(k)}
  get own(){return this.F.find(f=>f.own)}
  get(id){return this.F.find(f=>f.id===id)||this.own}
  /* no wild grass on a field */
  on(x,z){for(const f of this.F)if(Math.abs(x-f.x)<f.w/2+.3&&Math.abs(z-f.z)<f.l/2+.3)return true;return false}
  go(id){if(id==='market'){this.h.nav(this.D.market);return true}if(id==='garden'){const g=this.D.garden;this.h.nav(['باخی هەنار',g[0],g[1]]);return true}const f=this.get(id);if(!f)return false;this.h.nav([f.own&&!f.mine?'زەوی بۆ فرۆشتن':'کێڵگەکەت',f.x,f.z]);return true}
  ui(t,L){const k=t+L.join();if(k===this.k_)return;this.k_=k;this.box.hidden=!k;this.box.innerHTML=(t?`<span>${t}</span>`:'')+L.map(([k,t,c])=>`<button data-k="${k}" class="${c||''}">${t}</button>`).join('')}
  hang(k,o){const bg=this.h.tech().has('big');if(k===this.hk&&(!k||o===this.ho&&bg===this.hb))return;this.hb=bg;if(this.tl)drop(this.tl);this.tl=null;this.hk=k;this.ho=o;if(k){this.tl=tool(k,bg);this.up=.3;o.add(this.tl)}}
  worth(L){let v=L.v||0;for(const k in L.i||{})v+=L.i[k]*price(k);return Math.round(v/10)*10}
  put(k,kg){const S=this.h.S.farm,L=S.load||(S.load={kg:0,v:0});L.i=L.i||{};L.i[k]=(L.i[k]||0)+kg;L.kg+=kg}
  /* the tractor waits at the edge of the field nearest to x, z, looking in */
  bring(f,x,z){if(f.w>f.l){const q=x<f.x?-1:1;this.h.mount(f.x+q*(f.w/2+3.5),clamp(z,f.Z+3,f.Z+f.l-3),q<0?-Math.PI/2:Math.PI/2)}else{const s=z<f.z?-1:1;this.h.mount(clamp(x,f.X+3,f.X+f.w-3),f.z+s*(f.l/2+3.5),s<0?Math.PI:0)}}
  /* what the farm panel shows: [id, title, state, ...buttons] */
  /* ── work for a neighbour: how much is ploughed, how straight; handed over or left ── */
  cover(f){return Math.min(1,f.c/f.n/FULL)}
  neat(f){const j=f.o.j;return j&&j.a>2?clamp(j.s/j.a*1.15,0,1):1}
  no(f){return this.h.cr.shut(f.id,NB[f.id][1])}
  settle(f,left){const o=f.o,c=this.cover(f),n=this.neat(f);delete o.j;this.h.cr.finish('farm',c*(.8+.2*n),NB[f.id][0],{who:'زەویی دراوسێ '+fa(f.id.slice(1)),id:f.id,left:left||c<.5,parts:[['زەویی کێڵراو',c],['ڕێکیی هێڵەکان',n]]});if(c>=.9){f.step(1);o.t=Date.now()}else o.w=1;this.keep();this.h.save()}
  list(){const h_=this.h;const S=this.h.S.farm,ku=this.h.ku,L=[];if(!this.D)return L;for(const f of this.F){const s=f.o.st;if(f.own){const t=f.id==='own'?'کێڵگەی یەکەم':'کێڵگەی دووەم';L.push([f.id,t,!f.mine?'هێشتا نەکڕدراوە · '+ku(LAND2):s===CHOOSE?'جووت کراوە، تۆو هەڵبژێرە':s===DRY||s===THIRST?CROP[f.o.k].n+' · ئاوی دەوێت':s===GROW||s===GROW2?CROP[f.o.k].n+' · گەشە دەکات '+fa(f.grown()*100)+'٪':s===RIPE?CROP[f.o.k].n+' · پێگەیشتووە، کاتی دروێنەیە':DOING[s]+' '+fa(Math.min(100,f.c/f.n*100/ENOUGH))+'٪',this.h.tech().crops(f)])}else L.push([f.id,'زەویی دراوسێ '+fa(f.id.slice(1)),s?'جووت کراوە':this.no(f)||(f.o.j?'دەستت پێ کردووە '+fa(this.cover(f)*100)+'٪ · ':'جووتکردن · ')+ku(h_.cr.fee('farm',NB[f.id][0]))])}
    L.push(['garden',this.gdn?'باخی هەنارەکەم':'باخی هەنار',!this.gdn?'هێشتا نەکڕدراوە · '+ku(LAND2):this.left()?'هەنار پێگەیشتووە، بە پێ لێی بکەرەوە':'هەنارەکان گەشە دەکەن']);L.push(['market','بازاڕ',S.load?Object.keys(S.load.i||{}).map(k=>nameOf(k)+' '+fa(S.load.i[k])).join('، ')+' · '+ku(this.worth(S.load)):'نرخی ١٠٠ کیلۆ: '+Object.keys(CROP).concat('gran').map(k=>nameOf(k)+' '+fa(price(k)*100)).join(' · ')]);return L}
  /* the pomegranates: picked by hand, one tree after the other */
  get gdn(){return!this.h.pub||!!this.h.S.farm.gd}
  left(){const S=this.h.S.farm;if(S.gt&&Date.now()-S.gt>REGROW){S.gt=0;S.gp=[]}return PICKS-(S.gp||[]).length/2}
  pick_(){const S=this.h.S.farm,m=this.me,P=S.gp||(S.gp=[]);if(this.left()<=0)return null;for(let i=0;i<P.length;i+=2)if(Math.hypot(P[i]-m.x,P[i+1]-m.z)<4)return false;return true}
  do(k){if(k==='finish'){const f=this.f;if(f&&!f.own&&f.o.j){if(this.cover(f)<.9&&!(this.t-this.sure<5)){this.sure=this.t;this.h.toast('هێشتا '+fa(100-this.cover(f)*100)+'٪ی ماوە','بۆ جێهێشتن جارێکی تر دایبگرە');return}this.sure=-9;this.settle(f)}return}/* a letter and a colon: a button of another part of the game (see more in js/main.js) */if(/^[a-z]:/.test(k)){this.h.more(k);return}const f=this.f,h=this.h,L=h.S.farm.load;
    if(k==='gbuy'){if(this.gdn||!h.pay(LAND2))return h.sfx('no');h.S.farm.gd=1;h.sfx('buy');h.save();h.toast('پیرۆزە! باخەکە هی تۆیە','هەنارەکان لێ بکەرەوە');return}
    if(k==='gran'){if(!this.gdn||!this.pick_())return;const S=h.S.farm;S.gp.push(+this.me.x.toFixed(1),+this.me.z.toFixed(1));this.put('gran',APIECE);h.cr.count('gran',APIECE);h.sfx('step');h.sfx('coin');if(this.left()<=0)S.gt=Date.now();h.toast('+'+fa(APIECE)+' کیلۆ هەنار',this.left()>0?'بڕۆ بۆ دارێکی تر':'هەموویت لێکردەوە، بیبە بۆ بازاڕ');h.save();return}if(k==='market'){if(L)h.nav(this.D.market);return}if(!f)return;const o=f.o;
    if(k==='tractor'){this.bring(f,this.me.x,this.me.z);return}
    if(k==='buy'){if(!f.own||f.mine)return;if(!h.pay(LAND2)){h.sfx('no');return}o.b=1;f.hide();h.save();h.toast('پیرۆزە! ئەم زەوییە هی تۆیە','ئێستا جووتی بکە');return}
    if(k==='manure'&&!o.fz){if(!h.pay(MANURE)){h.sfx('no');return}o.fz=1;h.save();h.toast('پەین درا','بەرهەم زیاد دەکات');return}
    if(k==='spray'&&o.wd){if(!h.pay(SPRAY)){h.sfx('no');return}o.wd=0;h.save();h.toast('دەرمان درا','گژوگیاکە نەما');return}
    if(CROP[k]&&o.st===CHOOSE){if(!h.pay(CROP[k].cost)){h.sfx('no');return}o.k=k;f.step(SOW);h.save();h.toast(CROP[k].n,'بە تراکتۆرەکە تۆوەکە بچێنە')}
    else if(k==='water'&&(o.st===DRY||o.st===THIRST)&&!f.pour){f.pour=.01;h.sfx('tap')}}
  /* what a field gives; returns the kilos */
  reap(f){const o=f.o,C=CROP[o.k],kg=C?Math.round(C.kg*(o.fz?1.3:1)*(o.wd?.7:1)/10)*10:0;if(kg)this.put(o.k,kg);f.step(PLOUGH);delete o.k;delete o.fz;delete o.wd;f.wet=0;f.bare();return kg}
  done(f){const o=f.o,h=this.h,S=h.S;h.sfx('check');if(!f.own){this.settle(f);return}
    if(o.st===PLOUGH){f.step(CHOOSE);h.toast('زەوییەکە جووت کرا','تۆوێک هەڵبژێرە')}else if(o.st===SOW){f.step(DRY);h.toast('تۆوەکە چێنرا',(this.h.tech().has('pump')&&f.own?'خۆی ئاو دەدرێت':'ئێستا ئاوی بدە'))}
    else if(o.st===RIPE){const C=CROP[o.k],kg=this.reap(f);h.cr.xp('farm',25);h.cr.count('crop',1);h.toast(fa(kg)+' کیلۆ '+C.n,'بیبە بۆ بازاڕ و بیفرۆشە')}h.save()}
  /* growing goes on wherever the player is */
  clock(dt){for(const f of this.F){const o=f.o,n=Date.now();if(!f.own){if(o.st&&!(n-o.t<REST))f.step(0);/* a badly done field stays as it was left until the neighbour has calmed down */if(o.w&&!this.h.cr.shut(f.id)){delete o.w;f.step(0)}
      if(o.j&&this.me){if(f.dist(this.me.x,this.me.z)>110){if(!o.j.w)this.h.toast('زەوییەکەی دراوسێ تەواو نەبووە','بگەڕێوە، یان پارەی کەمتر وەردەگریت');o.j.w=(o.j.w||0)+dt;if(o.j.w>40)this.settle(f,1)}else o.j.w=0}continue}
      if(f.pour){f.pour+=dt/(this.h.tech().has('pump')?11:6);f.wet=Math.min(1,f.pour);f.look=1;if(f.pour>=1){f.pour=0;o.t=n;f.step(o.st===DRY?GROW:GROW2);this.h.save();this.h.toast('زەوییەکە ئاودرا','چاوەڕێ بکە تا گەشە بکات')}}
      if((o.st===GROW||o.st===GROW2)&&!CROP[o.k])f.step(PLOUGH);else if((o.st===GROW||o.st===GROW2)&&n-o.t>=CROP[o.k].grow*1000){const r=o.st===GROW2;f.step(r?RIPE:THIRST);f.wet=0;if(!r&&Math.random()<.5)o.wd=1;this.h.save();this.h.toast(CROP[o.k].n+(r?' پێگەیشت':' ئاوی دەوێت'),r?'کاتی دروێنەیە':o.wd?'گژوگیاشی لێ هاتووە':(this.h.tech().has('pump')&&f.own?'خۆی ئاو دەدرێت':'جارێکی تر ئاوی بدە'));this.h.sfx('check')}
      else if(o.st===GROW||o.st===GROW2)f.wet=1-clamp((n-o.t)/1000/CROP[o.k].grow,0,1)*.8}}
  update(dt,me){this.me=me;if(!this.D)return;this.t+=dt;const S=this.h.S;this.clock(dt);const TE=this.h.tech();TE.farm(dt,me);let f=null,bd=1e9;for(const q of this.F){const d=q.dist(me.x,me.z);if(d<bd){bd=d;f=q}if(d<200)q.show();else if(d>240)q.hide();if(q.m&&(q.look||(q.slow=(q.slow||0)+dt)>4)){if(q.look||q.o.st===GROW||q.o.st===GROW2){q.paint();const g=q.grown();if(g>=0)q.plant(g);else q.bare()}q.look=0;q.slow=0}}
    this.f=bd<40?f:null;const L=S.farm.load,tr=me.tractor;
    /* the sale */
    if(L&&!me.foot&&me.v<4&&Math.hypot(me.x-this.D.market[1],me.z-this.D.market[2])<34){const v=this.worth(L);delete S.farm.load;this.h.earn(v);this.h.cr.count('sell',v);this.h.toast('بەرهەمەکەت فرۆشرا','+'+this.h.ku(v));this.h.sfx('coin');this.h.endNav(this.D.market)}
    f=this.f;const st=f?f.o.st:-1,no=f&&!f.own&&!st?f.o.w?this.no(f)||'…':this.no(f):'',k=f?f.own?f.mine?TOOL[st]:null:st||no?null:'plough':null,lv=this.h.cr.lv('farm'),skill=k==='plough'&&lv>=3?lv>=5?1.6:1.32:1,wide=TE.has('big')?Math.max(1.7,skill*1.2):skill,sl=!!(k&&tr&&f.dist(me.x,me.z)<5);if(sl&&!this.slow&&!(this.t-this.told<240)){this.told=this.t;this.h.toast('خێرایی کێڵان: '+(TE.has('trac')?'٢٠':'١٣')+' کم/ک','دەست لەسەر گاز دابنێ، خۆی ڕایدەگرێت')}/* main.js holds the tractor at 13 km/h here */this.slow=sl;if(this.tl)this.tl.scale.x=k?wide/(TE.has('big')?1.7:1):1;
    this.hang(tr?k||(S.farm.load?'load':null):null,me.car);
    let msg='',B=[];
    if(k&&tr){const C=1/f.n*100,bx=me.x-me.fx*3.1,bz=me.z-me.fz*3.1,on=me.y-this.h.ground(me.x,me.z)<2.5&&f.dist(bx,bz)<.6,mv=me.v>.4&&me.dir>0;this.up=lerp(this.up,on?0:.3,1-Math.exp(-dt*5));this.tl.position.y=this.up;msg=(f.own?'':'زەویی دراوسێ · ')+DOING[f.own?st:PLOUGH]+' '+fa(f.own?Math.min(100,f.c*C/ENOUGH):this.cover(f)*100)+'٪'+(f.own||!f.o.j?'':' · ڕێکی '+fa(this.neat(f)*100)+'٪');/* done and paid: nothing more to say */if(!f.own&&!f.o.j&&this.cover(f)>=.9)msg='';
      if(on&&mv){if(me.v>FAST)msg='هێواشتر بڕۆ';else if(f.work(bx,bz,me.fx,me.fz,HALF*wide)){if(!f.own){const j=f.o.j=f.o.j||{a:0,s:0};j.a+=dt;if(Math.max(Math.abs(me.fx),Math.abs(me.fz))>.96)j.s+=dt}this.sv=1;if(Math.random()<dt*22)this.h.dust(bx+(Math.random()-.5)*3.4,this.h.ground(bx,bz)+.2,bz)}if(f.c>=f.n*(f.own?ENOUGH:FULL))this.done(f)}if(!f.own&&f.o.j)B=[['finish',this.cover(f)>=.9?'ڕادەستی بکە':'بەم شێوەیە جێی بهێڵە',this.cover(f)>=.9?'':'r']]}
    else if(f&&!me.fly){if(k&&f.own&&TE.works(f)){msg='تراکتۆری خۆکار: '+(f.o.st===RIPE&&TE.full()?'کۆگا پڕە، بەرهەمەکە بفرۆشە':DOING[st]+' '+fa(Math.min(100,f.c/f.n*100))+'٪');B=[['t:on','ڕایبگرە']]}else if(k){msg=f.own?'کێڵگەکەت: '+DOING[st]:'جووتکردن بۆ دراوسێ: '+this.h.ku(this.h.cr.fee('farm',NB[f.id][0]));B=[['tractor','تراکتۆر بهێنە']]}
      else if(!f.own)msg=!me.foot?'':no?'دراوسێ: '+no:'زەویی دراوسێ جووت کراوە';
      else if(!f.mine){msg='زەوی بۆ فرۆشتن';B=[['buy','بیکڕە · '+this.h.ku(LAND2)]]}
      else if(st===CHOOSE&&TE.works(f))msg='تراکتۆری خۆکار تۆو ئامادە دەکات: '+CROP[TE.crop(f)].n;
      else if(st===CHOOSE)B=Object.keys(CROP).map(q=>[q,CROP[q].n+' · '+this.h.ku(CROP[q].cost)]);
      else if(st===DRY||st===THIRST){if(f.pour)msg='ئاو دەدرێت '+fa(f.pour*100)+'٪';else B=[['water','ئاوی بدە']]}
      else msg=CROP[f.o.k].n+' گەشە دەکات '+fa(f.grown()*100)+'٪';
      if(f.mine&&st>=DRY&&st<RIPE&&!f.pour){if(!f.o.fz)B.push(['manure','پەین بدە · '+this.h.ku(MANURE)]);if(f.o.wd)B.push(['spray','دەرمان بدە · '+this.h.ku(SPRAY)])}}
    const gd=this.D.garden;if(!f&&gd&&me.foot&&Math.hypot(me.x-gd[0],me.z-gd[1])<gd[2]){const q=this.gdn&&this.pick_();if(!this.gdn){msg='باخی هەنار بۆ فرۆشتن';B=[['gbuy','بیکڕە · '+this.h.ku(LAND2)]]}else if(q)B=[['gran','هەنار لێبکەرەوە']];else msg=q===null?'هەنارەکان لێکرانەوە، دوایی دووبارە دێنەوە':'بڕۆ بۆ دارێکی تر'}
    if(S.farm.load&&!B.length&&!(k&&tr)&&bd<60)B=[['market','بیبە بۆ بازاڕ · '+this.h.ku(this.worth(S.farm.load))]];
    /* js/ranch.js has something to say */const X=me.extra;if(X&&(!f||me.foot&&!B.length)&&(X[0]||X[1].length)){msg=X[0];B=X[1].length?X[1]:X[0]?[]:B}
    if(!me.busy)this.ui(msg,B);else this.ui('',[]);
    if(this.sv&&(this.tick_+=dt)>3){this.tick_=this.sv=0;this.keep()}}
}

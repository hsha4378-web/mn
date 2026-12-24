// Ploughing and farming. A field is a grid of 1 m squares; the tractor works the squares its implement passes over.
// The own field goes plough → sow → water → grow (thirsty once more half way) → harvest → sell in the bazaar; the neighbours pay for ploughing.
// h: what main.js lends (see FARM there). The state is kept in S.farm; growing goes on by the clock, also while the game is closed.
import {T,clamp,lerp,patch,noise2} from './gfx.js';
import {Build} from './cars.js';
/* [id, x, z of the middle, width along x, length along z]; open level ground beside a road, away from houses, trees and orchards */
const PLACE={sirwan:{market:['بازاڕی سیروان',-180,-172],F:[['own',-342,-1316,28,44],['n1',-300,-956,28,44],['n2',-336,94,28,44],['n3',-24,-644,28,44]]}};
const CROP={wheat:{n:'گەنم',cost:20,kg:800,pay:.6,grow:80,h:.95,c0:'#5f8f2c',c1:'#d9b04a'},maize:{n:'گەنمەشامی',cost:40,kg:1000,pay:.75,grow:140,h:2.1,c0:'#4f8a2a',c1:'#b9a24a'}};
const HALF=1.95,FAST=8,ENOUGH=.86,REST=600e3,NB=120,fa=n=>String(Math.round(n)).replace(/\d/g,d=>'٠١٢٣٤٥٦٧٨٩'[d]);
/* steps of the own field */
const PLOUGH=0,CHOOSE=1,SOW=2,DRY=3,GROW=4,THIRST=5,GROW2=6,RIPE=7;
const TOOL={[PLOUGH]:'plough',[SOW]:'seeder',[RIPE]:'reaper'},DOING={[PLOUGH]:'جووتکردن',[SOW]:'تۆوکردن',[RIPE]:'دروێنە'};
/* ── what hangs behind the tractor (metres; the ground is 0, behind is +z) ── */
const P_={blue:0x1c4f9c,red:0xa3231c,steel:0x8c8f92,dark:0x2a2c2e,sack:0xcdbb93,green:0x2c6b35};
function tool(k){const g=new T.Group(),L={},b=c=>L[c]||(L[c]=new Build()),box=(c,...a)=>b(c).box(...a);
  for(const q of[-1,1])box('dark',.06,.07,.75,q*.36,.62,.35);box('dark',.8,.09,.09,0,.62,.68);
  if(k==='plough'){box('blue',3.7,.13,.13,0,.72,.8);box('blue',3.7,.11,.11,0,.72,1.35);for(const q of[-1.2,0,1.2])box('blue',.1,.1,.6,q,.74,1.08);for(let i=0;i<9;i++){const x=-1.72+i*.43,z=i%2?.8:1.35;box('dark',.06,.62,.09,x,.42,z,.25);box('steel',.26,.24,.05,x+.05,.13,z+.1,-.5,.5)}}
  else if(k==='seeder'){box('red',3.5,.5,.55,0,1.0,1.0);box('dark',3.54,.05,.6,0,1.27,1.0);box('red',3.6,.1,.1,0,.5,.95);for(let i=0;i<14;i++){const x=-1.62+i*.25;box('dark',.035,.62,.035,x,.46,1.12,-.25);box('steel',.03,.26,.26,x,.14,1.25,.78)}for(const q of[-1,1])box('dark',.14,.62,.62,q*1.84,.31,1.0,.78)}
  else if(k==='reaper'){box('green',3.7,.75,.9,0,.72,1.15);box('dark',3.8,.1,.35,0,.3,.72);for(let i=0;i<24;i++)box('steel',.03,.03,.26,-1.75+i*.152,.2,.55);for(const q of[-1,1])box('dark',.12,.56,.56,q*1.92,.28,1.3,.78);box('green',.9,.5,.5,.9,1.3,1.2)}
  else{box('dark',1.9,.08,1.25,0,.72,1.25);for(const z of[.65,1.85])box('blue',1.9,.3,.05,0,.9,z);for(const[x,y,z]of[[-.6,.92,1],[0,.92,1],[.6,.92,1],[-.6,.92,1.5],[0,.92,1.5],[.6,.92,1.5],[-.3,1.22,1.25],[.3,1.22,1.25]])b('sack').geo(new T.SphereGeometry(1,12,8),0,new T.Matrix4().makeScale(.29,.17,.36).setPosition(x,y,z))}
  for(const c in L){const m=new T.Mesh(L[c].done(),new T.MeshStandardMaterial({color:P_[c],roughness:c==='steel'?.4:.75,metalness:c==='steel'?.6:.1}));m.castShadow=true;g.add(m)}g.position.z=1.9;return g}
const drop=o=>{o.parent&&o.parent.remove(o);o.traverse(q=>{if(q.geometry){q.geometry.dispose();q.material.dispose()}})};
/* a bunch of stalks, drawn once: grey, the colour comes from the ripeness */
const PIC={};function pic(k){if(PIC[k])return PIC[k];const c=document.createElement('canvas');c.width=c.height=256;const x=c.getContext('2d');let s=7;const r=()=>(s=s*16807%2147483647)/2147483647;x.lineCap='round';const line=(w,g,...p)=>{x.strokeStyle=`rgb(${g},${g},${g})`;x.lineWidth=w;x.beginPath();x.moveTo(p[0],p[1]);x.quadraticCurveTo(p[2],p[3],p[4],p[5]);x.stroke()};
  if(k==='wheat')for(let i=0;i<34;i++){const a=8+r()*240,t=a+(r()-.5)*30,y=14+r()*50,g=150+r()*90|0;line(3.4,g*.8|0,a,256,a,140,t,y+20);line(9,g,t,y+34,t,y+16,t+(r()-.5)*8,y);if(i%2)line(4,g*.7|0,a,210,a+(r()-.5)*40,160,a+(r()-.5)*70,150+r()*40)}
  else for(let i=0;i<5;i++){const a=30+i*49+(r()-.5)*18,g=170+r()*60|0;line(8,g*.75|0,a,256,a,120,a,20);for(let j=0;j<7;j++){const q=j%2?1:-1,y=215-j*28;line(9,g*(.7+r()*.3)|0,a,y,a+q*26,y-40,a+q*48,y+4+r()*16)}line(9,240,a+5,128,a+9,110,a+9,96)}
  const t=new T.CanvasTexture(c);t.colorSpace=T.SRGBColorSpace;t.anisotropy=4;return PIC[k]=t}
class Field{
  constructor(d,h){[this.id,this.x,this.z,this.w,this.l]=d;this.h=h;this.X=this.x-this.w/2;this.Z=this.z-this.l/2;this.n=this.w*this.l;this.g=new Uint8Array(this.n);this.c=0;this.own=this.id==='own'}
  load(o){this.o=o;o.st=o.st|0;this.g.fill(0);if(o.g)try{const b=atob(o.g);for(let i=0;i<this.n;i++)this.g[i]=b.charCodeAt(i>>3)>>(i&7)&1}catch(e){}this.count()}
  count(){let c=0;for(const v of this.g)c+=v;this.c=c}
  keep(){if(!this.c){delete this.o.g;return}const b=new Uint8Array(Math.ceil(this.n/8));for(let i=0;i<this.n;i++)if(this.g[i])b[i>>3]|=1<<(i&7);this.o.g=btoa(String.fromCharCode(...b))}
  step(st){this.o.st=st;this.g.fill(0);this.c=0;delete this.o.g;this.look=1}
  dist(x,z){return Math.hypot(Math.max(0,Math.abs(x-this.x)-this.w/2),Math.max(0,Math.abs(z-this.z)-this.l/2))}
  /* the squares under a bar of 2 × HALF m at x, z across the direction of travel; returns how many are new */
  work(x,z,fx,fz){let n=0;const R=3;for(let j=Math.max(0,Math.floor(z-this.Z)-R);j<=Math.min(this.l-1,Math.floor(z-this.Z)+R);j++)for(let i=Math.max(0,Math.floor(x-this.X)-R);i<=Math.min(this.w-1,Math.floor(x-this.X)+R);i++){const k=j*this.w+i;if(this.g[k])continue;const ex=this.X+i+.5-x,ez=this.Z+j+.5-z;if(Math.abs(ex*fx+ez*fz)<.8&&Math.abs(-ex*fz+ez*fx)<HALF+.2){this.g[k]=1;n++;if(this.crop&&this.o.st===RIPE)this.cut(k)}}this.c+=n;if(n)this.paint();return n}
  /* ── on the screen ── */
  show(){if(this.m)return;const N=[this.w,this.l],sx=N[0]+2,sz=N[1]+2,g=new T.PlaneGeometry(sx,sz,sx,sz).rotateX(-Math.PI/2),p=g.attributes.position;for(let i=0;i<p.count;i++){const x=p.getX(i)+this.x,z=p.getZ(i)+this.z;p.setXYZ(i,x,this.h.ground(x,z)+.05,z)}g.computeVertexNormals();
    this.d=new Uint8Array(this.n*4);const t=this.t=new T.DataTexture(this.d,this.w,this.l);t.magFilter=t.minFilter=T.LinearFilter;
    const m=new T.MeshStandardMaterial({roughness:1,metalness:0,transparent:true,depthWrite:false,polygonOffset:true,polygonOffsetFactor:-3,polygonOffsetUnits:-6});m.userData.u={tF:{value:t},uF:{value:new T.Vector4(this.X,this.Z,1/this.w,1/this.l)}};
    patch(m,{key:'field1',head:'uniform sampler2D tF;uniform vec4 uF;vec4 fT;float fr,fn;',color:`{vec2 q=(vWp.xz-uF.xy)*uF.zw;float e=texture2D(tN,vWp.xz*.31).b,b=texture2D(tN,vWp.xz*.07).g,f=texture2D(tN,vWp.xz*1.7).b;fT=texture2D(tF,q);fT.r=smoothstep(.3,.7,fT.r+(e-.5)*.4);
 float ds=length(cameraPosition-vWp);fn=smoothstep(70.,14.,ds);fr=vWp.x*mix(15.7,25.1,fT.b);float s=.5+.5*sin(fr+e*1.2);
 vec3 st=mix(vec3(.36,.27,.13),vec3(.55,.43,.22),f)*(.75+.5*b),so=mix(vec3(.085,.052,.03),vec3(.2,.13,.08),s*.55+f*.45)*(.8+.5*b);so=mix(so,vec3(.25,.175,.115)*(.8+.4*f),fT.b*.55);
 diffuseColor.rgb=mix(st,so,fT.r)*mix(1.,.5,fT.g);vec2 w=min(q,1.-q)/uF.zw;float k=min(w.x,w.y);diffuseColor.a=smoothstep(-.7,.5,k+(e-.5)*1.1+(b-.5));}`,
      rough:'roughnessFactor=mix(1.,.62,fT.g);',normal:'normal=normalize(normal+(viewMatrix*vec4(cos(fr)*mix(.12,.7,fT.r*(1.-fT.b*.6))*fn,0.,0.,0.)).xyz);'});
    this.m=new T.Mesh(g,m);this.m.receiveShadow=true;this.m.renderOrder=1;this.h.scene.add(this.m);this.wet=this.wet||0;this.look=1}
  hide(){if(this.m){drop(this.m);this.t.dispose();this.m=null}this.bare()}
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
  shut(){this.keep();for(const f of this.F)f.hide();this.F=[];this.hang(null);this.ui('',[])}
  keep(){for(const f of this.F)f.keep()}
  get own(){return this.F.find(f=>f.own)}
  /* no wild grass on a field */
  on(x,z){for(const f of this.F)if(Math.abs(x-f.x)<f.w/2+.3&&Math.abs(z-f.z)<f.l/2+.3)return true;return false}
  go(){const f=this.own;if(!f)return false;this.h.nav(['کێڵگەکەت',f.x,f.z]);return true}
  ui(t,L){const k=t+L.join();if(k===this.k_)return;this.k_=k;this.box.hidden=!k;this.box.innerHTML=(t?`<span>${t}</span>`:'')+L.map(([k,t,c])=>`<button data-k="${k}" class="${c||''}">${t}</button>`).join('')}
  hang(k,o){if(k===this.hk&&(!k||o===this.ho))return;if(this.tl)drop(this.tl);this.tl=null;this.hk=k;this.ho=o;if(k){this.tl=tool(k);this.up=.3;o.add(this.tl)}}
  do(k){const f=this.f,h=this.h,L=h.S.farm.load;if(k==='market'){if(L)h.nav(this.D.market);return}if(!f)return;const o=f.o;
    if(k==='tractor'){/* at the edge nearest to the player, looking into the field */const m=this.me,x=clamp(m.x,f.X+3,f.X+f.w-3),s=m.z<f.z?-1:1,z=f.z+s*(f.l/2+3.5);h.mount(x,z,s<0?Math.PI:0);return}
    if(CROP[k]&&o.st===CHOOSE){if(!h.pay(CROP[k].cost)){h.sfx('no');return}o.k=k;f.step(SOW);h.save();h.toast(CROP[k].n,'بە تراکتۆرەکە تۆوەکە بچێنە')}
    else if(k==='water'&&(o.st===DRY||o.st===THIRST)&&!f.pour){f.pour=.01;h.sfx('tap')}}
  done(f){const o=f.o,h=this.h,S=h.S;h.sfx('check');if(!f.own){f.step(1);o.t=Date.now();h.earn(NB);h.toast('دەستخۆش! زەوییەکەی جووت کرد','+'+h.ku(NB));return}
    if(o.st===PLOUGH){f.step(CHOOSE);h.toast('زەوییەکە جووت کرا','تۆوێک هەڵبژێرە')}else if(o.st===SOW){f.step(DRY);h.toast('تۆوەکە چێنرا','ئێستا ئاوی بدە')}
    else if(o.st===RIPE){const C=CROP[o.k],L=S.farm.load||(S.farm.load={kg:0,v:0});L.kg+=C.kg;L.v+=Math.round(C.kg*C.pay/10)*10;f.step(PLOUGH);delete o.k;f.wet=0;f.bare();h.toast(fa(C.kg)+' کیلۆ '+C.n,'بیبە بۆ بازاڕ و بیفرۆشە')}h.save()}
  /* growing goes on wherever the player is */
  clock(dt){for(const f of this.F){const o=f.o,n=Date.now();if(!f.own){if(o.st&&!(n-o.t<REST))f.step(0);continue}
      if(f.pour){f.pour+=dt/6;f.wet=Math.min(1,f.pour);f.look=1;if(f.pour>=1){f.pour=0;o.t=n;f.step(o.st===DRY?GROW:GROW2);this.h.save();this.h.toast('زەوییەکە ئاودرا','چاوەڕێ بکە تا گەشە بکات')}}
      if((o.st===GROW||o.st===GROW2)&&!CROP[o.k])f.step(PLOUGH);else if((o.st===GROW||o.st===GROW2)&&n-o.t>=CROP[o.k].grow*1000){const r=o.st===GROW2;f.step(r?RIPE:THIRST);f.wet=0;this.h.save();this.h.toast(CROP[o.k].n+(r?'ەکەت پێگەیشت':'ەکەت تینوویەتی'),r?'کاتی دروێنەیە':'جارێکی تر ئاوی بدە');this.h.sfx('check')}
      else if(o.st===GROW||o.st===GROW2)f.wet=1-clamp((n-o.t)/1000/CROP[o.k].grow,0,1)*.8}}
  update(dt,me){this.me=me;if(!this.D)return;this.t+=dt;const S=this.h.S;this.clock(dt);let f=null,bd=1e9;for(const q of this.F){const d=q.dist(me.x,me.z);if(d<bd){bd=d;f=q}if(d<200)q.show();else if(d>240)q.hide();if(q.m&&(q.look||(q.slow=(q.slow||0)+dt)>4)){if(q.look||q.o.st===GROW||q.o.st===GROW2){q.paint();const g=q.grown();if(g>=0)q.plant(g);else q.bare()}q.look=0;q.slow=0}}
    this.f=bd<40?f:null;const L=S.farm.load,tr=me.tractor;
    /* the sale */
    if(L&&!me.foot&&me.v<4&&Math.hypot(me.x-this.D.market[1],me.z-this.D.market[2])<34){delete S.farm.load;this.h.earn(L.v);this.h.toast('بەرهەمەکەت فرۆشرا','+'+this.h.ku(L.v));this.h.sfx('coin');this.h.endNav(this.D.market)}
    f=this.f;const st=f?f.o.st:-1,k=f?f.own?TOOL[st]:st?null:'plough':null;
    this.hang(tr?k||(S.farm.load?'load':null):null,me.car);
    let msg='',B=[];
    if(k&&tr){const C=1/f.n*100,bx=me.x-me.fx*3.1,bz=me.z-me.fz*3.1,on=me.y-this.h.ground(me.x,me.z)<2.5&&f.dist(bx,bz)<.6,mv=me.v>.4&&me.dir>0;this.up=lerp(this.up,on?0:.3,1-Math.exp(-dt*5));this.tl.position.y=this.up;msg=(f.own?'':'زەویی دراوسێ · ')+DOING[f.own?st:PLOUGH]+' '+fa(Math.min(100,f.c*C/ENOUGH))+'٪';
      if(on&&mv){if(me.v>FAST)msg='هێواشتر بڕۆ';else if(f.work(bx,bz,me.fx,me.fz)){this.sv=1;if(Math.random()<dt*22)this.h.dust(bx+(Math.random()-.5)*3.4,this.h.ground(bx,bz)+.2,bz)}if(f.c>=f.n*ENOUGH)this.done(f)}}
    else if(f&&!me.fly){if(k){msg=f.own?'کێڵگەکەت: '+DOING[st]:'جووتکردن بۆ دراوسێ: '+this.h.ku(NB);B=[['tractor','تراکتۆر بهێنە']]}
      else if(!f.own)msg='زەویی دراوسێ جووت کراوە';
      else if(st===CHOOSE)B=Object.keys(CROP).map(q=>[q,CROP[q].n+' بچێنە · '+this.h.ku(CROP[q].cost)]);
      else if(st===DRY||st===THIRST){if(f.pour)msg='ئاو دەدرێت '+fa(f.pour*100)+'٪';else B=[['water','ئاوی بدە']]}
      else msg=CROP[f.o.k].n+' گەشە دەکات '+fa(f.grown()*100)+'٪'}
    if(S.farm.load&&!B.length&&!(k&&tr)&&bd<60)B=[['market','بیبە بۆ بازاڕ · '+fa(S.farm.load.kg)+' کیلۆ']];
    if(!me.busy)this.ui(msg,B);else this.ui('',[]);
    if(this.sv&&(this.tick_+=dt)>3){this.tick_=this.sv=0;this.keep()}}
}

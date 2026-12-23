// The boards over shops, schools, mosques … : every name is painted once into one shared picture, each tile gets one small mesh of its boards.
import * as T from './three.module.min.js';
import {SIGNS,BUILT} from './mats.js';
const S=2048,CW=512,CH=128,MAX=63,FN='Vazirmatn';
/* boards of shops whose name nobody has told us yet carry one of these plain words */
export const PLAIN=['مارکێت','خواردەمەنی','فرۆشگا','سەوزە و میوە','کەلوپەلی ناوماڵ','دوکان','پێداویستی ماڵ'];
/* ground from left to right, writing, edge of the letters, strip */
const LOOK=[['#a80f12','#d9271c','#ffe04a','#4d0505','#ffffff'],['#0c5b2c','#138a45','#ffffff','#053417','#ffd23c'],['#0c2f7a','#1a56b8','#ffffff','#06183f','#ffd23c'],['#f4b90c','#ffd741','#b30d10','#fff6cf','#b30d10'],['#f3f1ea','#ffffff','#12398a','#ffffff','#c9181b'],['#17181b','#2c2e33','#f1c65a','#000000','#c08a22'],['#d85c0c','#f38a1c','#ffffff','#6b2604','#ffffff'],['#0b5f68','#12909a','#ffffff','#04343a','#ffe07a']];
const KIND={school:['#0b3f86','#155cb8','#ffffff','#06224a','#ffffff'],library:['#4a2a12','#6d4320','#ffe9bd','#2a1606','#e4b35c'],hospital:['#eef3f5','#ffffff','#b01318','#ffffff','#b01318'],police:['#0a2358','#123a86','#ffffff','#050f2b','#f3c338'],mosque:['#06402a','#0a5f3e','#ffdf83','#03231a','#ffdf83'],fuel:['#c4141a','#e12a26','#ffffff','#5d0508','#ffffff'],gov:['#f2f0e8','#ffffff','#0b3f86','#ffffff','#0a7a3c'],office:['#22384c','#345672','#ffffff','#101d29','#8fd0ff'],hall:['#4c1038','#7a1e5a','#ffe3a6','#2a061e','#ffe3a6'],park:['#1c5c1f','#2f8a35','#ffffff','#0c330e','#f7e36a'],place:['#5b3512','#84541f','#ffffff','#331c06','#ffffff'],garage:['#f1b80e','#ffd640','#1b1b1b','#fff3bd','#1b1b1b'],sport:['#0a5b34','#0f8d50','#ffffff','#043320','#ffffff'],hotel:['#19140f','#352b20','#f3cd74','#000000','#f3cd74'],tea:['#5a1a0a','#8b2f12','#ffe6b0','#2e0a02','#ffc65c'],bread:['#c9731a','#eba33e','#4a1c04','#ffedc4','#4a1c04'],barber:['#101a2e','#1f3157','#ffffff','#04070e','#e0242a'],phone:['#0b57c4','#2b8cf2','#ffffff','#052a63','#ffffff'],farm:['#2a6b16','#56a029','#ffffff','#123805','#ffe25c'],market:['#b11116','#e53a22','#ffffff','#560508','#ffe04a'],fun:['#6d1fa0','#e0379a','#ffffff','#36094f','#ffe04a'],yard:['#5b5f63','#7d8287','#ffffff','#2a2d30','#ffffff']};
const rnd=s=>{s=Math.imul(s^s>>>15,2246822519);s=Math.imul(s^s>>>13,3266489917);return((s^s>>>16)>>>0)/4294967296},hash=t=>{let h=7;for(let i=0;i<t.length;i++)h=Math.imul(h,31)+t.charCodeAt(i)|0;return h>>>0};

/* small pictures at the edge of a board: k canvas, middle at 0,0, about 84 high */
const ICON={
  crescent(k,c,g){k.fillStyle=c;k.beginPath();k.arc(0,0,34,0,7);k.fill();k.fillStyle=g;k.beginPath();k.arc(11,-3,28,0,7);k.fill()},
  school(k,c){k.fillStyle=c;k.beginPath();k.moveTo(-42,-10);k.lineTo(0,-30);k.lineTo(42,-10);k.lineTo(0,10);k.fill();k.beginPath();k.moveTo(-24,4);k.lineTo(-24,22);k.quadraticCurveTo(0,38,24,22);k.lineTo(24,4);k.lineTo(0,16);k.fill();k.lineWidth=4;k.strokeStyle=c;k.beginPath();k.moveTo(38,-8);k.lineTo(38,20);k.stroke()},
  library(k,c){k.fillStyle=c;for(const s of[-1,1]){k.beginPath();k.moveTo(s*3,-20);k.quadraticCurveTo(s*22,-32,s*42,-22);k.lineTo(s*42,22);k.quadraticCurveTo(s*22,12,s*3,24);k.fill()}},
  police(k,c){k.fillStyle=c;k.beginPath();k.moveTo(0,-40);k.quadraticCurveTo(20,-26,36,-28);k.quadraticCurveTo(36,22,0,42);k.quadraticCurveTo(-36,22,-36,-28);k.quadraticCurveTo(-20,-26,0,-40);k.fill();k.fillStyle='#0a2358';star(k,0,-2,20,5,.42)},
  mosque(k,c,g){k.fillStyle=c;k.beginPath();k.moveTo(-34,38);k.lineTo(-34,8);k.quadraticCurveTo(-34,-14,0,-30);k.quadraticCurveTo(34,-14,34,8);k.lineTo(34,38);k.fill();k.fillStyle=g;k.beginPath();k.moveTo(-10,38);k.lineTo(-10,18);k.quadraticCurveTo(0,4,10,18);k.lineTo(10,38);k.fill();k.strokeStyle=c;k.lineWidth=4;k.beginPath();k.arc(0,-40,8,.9,5.4);k.stroke()},
  fuel(k,c,g){k.fillStyle=c;k.fillRect(-28,-36,38,74);k.fillStyle=g;k.fillRect(-21,-28,24,20);k.strokeStyle=c;k.lineWidth=6;k.beginPath();k.moveTo(10,0);k.quadraticCurveTo(24,0,24,14);k.quadraticCurveTo(24,30,34,24);k.lineTo(34,-14);k.lineTo(22,-28);k.stroke()},
  gov(k,c){k.fillStyle=c;k.fillRect(-40,-26,80,54);k.fillStyle='#fff';k.beginPath();k.arc(-19,-6,10,0,7);k.fill();k.fillRect(-32,8,26,12);for(const y of[-14,-1,12])k.fillRect(4,y,28,6)},
  bread(k,c){k.fillStyle=c;for(const y of[-22,4,28]){k.beginPath();k.ellipse(0,y,38,11,-.08,0,7);k.fill()}},
  barber(k,c){k.strokeStyle=c;k.lineWidth=6;for(const s of[-1,1]){k.beginPath();k.arc(-24,s*17,11,0,7);k.stroke();k.beginPath();k.moveTo(-14,s*11);k.lineTo(40,-s*20);k.stroke()}},
  phone(k,c,g){k.fillStyle=c;k.beginPath();k.roundRect(-22,-42,44,84,8);k.fill();k.fillStyle=g;k.fillRect(-17,-33,34,58);k.beginPath();k.arc(0,33,4,0,7);k.fill()},
  farm(k,c){k.fillStyle=c;k.strokeStyle=c;k.lineWidth=4;k.beginPath();k.moveTo(0,40);k.lineTo(0,-30);k.stroke();for(let i=0;i<4;i++)for(const s of[-1,1]){k.beginPath();k.ellipse(s*13,-26+i*17,15,6.5,s*-.7,0,7);k.fill()}k.beginPath();k.ellipse(0,-36,6,13,0,0,7);k.fill()},
  tea(k,c){k.fillStyle=c;k.beginPath();k.moveTo(-20,-26);k.quadraticCurveTo(-10,2,-18,28);k.lineTo(18,28);k.quadraticCurveTo(10,2,20,-26);k.fill();k.beginPath();k.ellipse(0,35,34,6,0,0,7);k.fill();k.strokeStyle=c;k.lineWidth=4;for(const x of[-8,8]){k.beginPath();k.moveTo(x,-32);k.quadraticCurveTo(x+7,-38,x,-44);k.stroke()}},
  market(k,c){k.strokeStyle=c;k.fillStyle=c;k.lineWidth=5;k.beginPath();k.moveTo(-42,-28);k.lineTo(-30,-28);k.lineTo(-18,14);k.lineTo(28,14);k.lineTo(38,-16);k.lineTo(-26,-16);k.stroke();for(const x of[-12,22]){k.beginPath();k.arc(x,28,7,0,7);k.fill()}},
  hotel(k,c){k.fillStyle=c;for(const[x,y]of[[-22,14],[0,-12],[22,14]])star(k,x,y,17,5,.42)},
  park(k,c){k.fillStyle=c;k.fillRect(-5,10,10,30);for(const[x,y,r]of[[0,-20,20],[-17,-2,17],[17,-2,17]]){k.beginPath();k.arc(x,y,r,0,7);k.fill()}},
  sport(k,c,g){k.fillStyle=c;k.beginPath();k.arc(0,0,36,0,7);k.fill();k.fillStyle=g;poly(k,0,0,13,5,-1.57);for(let i=0;i<5;i++){const a=-1.57+i*1.2566;poly(k,Math.cos(a)*32,Math.sin(a)*32,9,5,a+3.14)}},
  garage(k,c,g){k.fillStyle=c;k.beginPath();k.roundRect(-42,-28,84,48,8);k.fill();k.fillStyle=g;for(let i=0;i<4;i++)k.fillRect(-35+i*18,-20,14,15);k.fillStyle=c;for(const x of[-24,24]){k.beginPath();k.arc(x,23,10,0,7);k.fill()}},
  fun(k,c){k.fillStyle=c;k.strokeStyle=c;k.lineWidth=3;for(const[x,y]of[[-22,-12],[0,-24],[22,-10]]){k.beginPath();k.ellipse(x,y,13,17,0,0,7);k.fill();k.beginPath();k.moveTo(x,y+16);k.lineTo(0,40);k.stroke()}},
  office(k,c,g){k.fillStyle=c;k.beginPath();k.moveTo(0,-40);k.lineTo(42,-4);k.lineTo(30,-4);k.lineTo(30,36);k.lineTo(-30,36);k.lineTo(-30,-4);k.lineTo(-42,-4);k.fill();k.fillStyle=g;k.fillRect(-9,8,18,28)},
  hall(k,c){k.strokeStyle=c;k.lineWidth=5;for(const x of[-13,13]){k.beginPath();k.arc(x,4,22,0,7);k.stroke()}k.fillStyle=c;star(k,0,-30,10,4,.4)}
};
function star(k,x,y,r,n,q){k.beginPath();for(let i=0;i<n*2;i++){const a=-1.5708+i*Math.PI/n,d=i%2?r*q:r;k.lineTo(x+Math.cos(a)*d,y+Math.sin(a)*d)}k.fill()}
function poly(k,x,y,r,n,o){k.beginPath();for(let i=0;i<n;i++){const a=o+i*6.2832/n;k.lineTo(x+Math.cos(a)*r,y+Math.sin(a)*r)}k.fill()}

/* a public place on the map: a round mark in the colours of its board */
export function badge(k,kind,x,y,r,on){const c=KIND[{silo:'yard',nursery:'park',store:'yard',office:'office'}[kind]||kind]||KIND.place,ic=ICON[{hospital:'crescent',yard:'office',nursery:'park',silo:'office',place:'none'}[kind]||kind];k.save();k.translate(x,y);k.beginPath();k.arc(0,0,r,0,7);k.fillStyle=on?'#35b6ff':c[1];k.fill();k.lineWidth=r*.18;k.strokeStyle=on||kind==='hospital'?'#12202e':'#fff';k.stroke();if(ic){k.scale(r/66,r/66);ic(k,on?'#fff':c[2],on?'#35b6ff':c[1])}k.restore()}
export class Signs{
  constructor(g){this.g=g;this.at=new Map();this.n=0;const c=this.c=document.createElement('canvas');c.width=c.height=S;this.k=c.getContext('2d');this.k.fillStyle='#777';this.k.fillRect(0,0,S,S);this.flag()}
  /* all names of a town, painted before the first tile comes */
  async make(meta,houses){try{await Promise.race([Promise.all([document.fonts.load('800 60px '+FN,'ڕێ'),document.fonts.load('700 60px Marhey','ڕێ')]),new Promise(r=>setTimeout(r,2500))])}catch(e){}
    this.k.direction='rtl';this.k.textAlign='center';this.k.textBaseline='middle';const C=meta.city;
    for(const q of C.places||[])if(q.name){this.cell(q.name,q.k,1);if(q.k==='fuel')this.cell(q.name,q.k,1,1)}for(const q of C.parks)if(q[2]&&q[0])this.cell(q[0],'park',1);for(const q of C.names||[])this.cell(q[3],q[4],1);
    for(const h of houses)if(h&&h[13])for(const s of h[13])if(s)this.cell(s.n,s.k,1);this.cell('بەنزین','fuel',1);
    this.g0=this.n;for(let i=0;this.n<MAX;i++)this.paint(this.n++,PLAIN[i%PLAIN.length],'',LOOK[(i*3+(i/8|0))%8],i*77+5,4.2);
    const t=this.t=new T.CanvasTexture(this.c);t.colorSpace=T.SRGBColorSpace;t.anisotropy=Math.min(8,this.g.r.capabilities.getMaxAnisotropy());SIGNS.value=t}
  free(){if(this.t){this.t.dispose();if(SIGNS.value===this.t)SIGNS.value=null}}
  cell(t,k,real,wide=0){const id=t+'|'+k+'|'+wide;let i=this.at.get(id);if(i===undefined){if(this.n>=MAX||this.t)return -1;i=this.n++;this.at.set(id,i);this.paint(i,t,k,KIND[k]||LOOK[hash(t)%8],hash(id),wide?6.2:4.25)}return i}
  paint(i,text,kind,[a,b,ink,rim,strip],seed,asp){const k=this.k,X=i%4*CW,Y=(i>>2)*CH,r=j=>rnd(seed+j*131);k.save();k.beginPath();k.rect(X,Y,CW,CH);k.clip();k.translate(X,Y);const sx=4/asp,W=CW/sx,H=CH;k.scale(sx,1);
    let g=k.createLinearGradient(0,0,W,H*.6);g.addColorStop(0,a);g.addColorStop(.5,b);g.addColorStop(1,a);k.fillStyle=g;k.fillRect(0,0,W,H);
    const plain=!kind;if(plain||'market phone fun bread barber farm tea'.includes(kind)){/* printed sheets have some pattern behind the letters */k.globalAlpha=.13;k.fillStyle=strip;const m=r(1);if(m<.35)for(let x=-40;x<W+80;x+=46){k.beginPath();k.moveTo(x,0);k.lineTo(x+20,0);k.lineTo(x-28,H);k.lineTo(x-48,H);k.fill()}else if(m<.7)for(let j=0;j<7;j++){k.beginPath();k.arc(r(j+2)*W,r(j+12)*H,18+r(j+22)*46,0,7);k.fill()}else{k.beginPath();k.moveTo(0,H);k.quadraticCurveTo(W*.35,H*.2,W,H*.72);k.lineTo(W,H);k.fill()}k.globalAlpha=1}
    k.strokeStyle=strip;k.lineWidth=5;if(kind==='school'||kind==='gov'||kind==='hospital'||kind==='police'||kind==='library'||kind==='place'||kind==='sport')k.strokeRect(9,9,W-18,H-18);else if(kind==='mosque'||kind==='hotel'||kind==='hall'){k.strokeRect(9,9,W-18,H-18);k.lineWidth=2;k.strokeRect(16,16,W-32,H-32)}else{k.fillStyle=strip;k.fillRect(0,H-13,W,6);if(r(3)<.5)k.fillRect(0,7,W,4)}
    let x0=20,x1=W-20;const ic=ICON[{hospital:'crescent',yard:'office',place:'none',gov:'gov'}[kind]||kind];
    if(ic){const both=kind==='mosque'||kind==='hospital';for(const s of both?[1,0]:[1]){const x=s?W-58:58;k.save();k.translate(x,H/2);k.scale(.92,.92);ic(k,kind==='hospital'?'#c4161c':ink,b);k.restore()}x1=W-108;if(both)x0=108}
    if(kind==='school'||kind==='gov'||kind==='library'||kind==='police'){/* the flag at the other end */this.kfl(20,H/2-23,69,46);x0=100}
    /* one line, or two when the name is long */
    const F=kind==='tea'||kind==='fun'||plain&&r(5)<.35?'700 %px Marhey':'800 %px '+FN,mx=x1-x0,fit=(t,max,w)=>{let f=max;do k.font=F.replace('%',f);while(k.measureText(t).width>w&&(f-=2)>14);return f};let L=[text],f=fit(text,plain?78:70,mx);
    if(f<50&&text.includes(' ')){const w=text.split(' ');let best=null;for(let j=1;j<w.length;j++){const q=[w.slice(0,j).join(' '),w.slice(j).join(' ')],m=Math.max(...q.map(t=>{k.font=F.replace('%',50);return k.measureText(t).width}))+(w[j]==='بۆ'||w[j]==='-'?-60:0);if(!best||m<best.m)best={m,q}}const fs=best.q.map(t=>fit(t.replace(/^- /,''),50,mx));if(Math.min(...fs)>f*1.04){L=best.q.map(t=>t.replace(/^- /,''));f=0;L.f=[Math.min(fs[0],50),Math.min(fs[1],46)]}}
    const put=(t,y,s)=>{k.font=F.replace('%',s);k.lineJoin='round';k.lineWidth=Math.max(4,s*.13);k.strokeStyle=rim;const x=(x0+x1)/2;k.globalAlpha=.9;k.strokeText(t,x,y);k.globalAlpha=1;k.fillStyle=ink;k.fillText(t,x,y)};if(L.f){put(L[0],H*.33,L.f[0]);put(L[1],H*.69,L.f[1])}else put(L[0],H*.52,f);
    /* sun and dust */
    k.globalAlpha=.05+r(6)*.09;k.fillStyle='#e8dcc2';k.fillRect(0,0,W,H);for(let j=0;j<12;j++){k.globalAlpha=.03+r(j+40)*.06;k.fillStyle=r(j+60)<.6?'#3a2d1c':'#efe6d2';k.fillRect(r(j+80)*W,r(j+90)<.6?0:H*.5*r(j+95),2+r(j+70)*7,H)}k.globalAlpha=.22;g=k.createLinearGradient(0,H*.72,0,H);g.addColorStop(0,'rgba(70,55,35,0)');g.addColorStop(1,'rgba(70,55,35,1)');k.fillStyle=g;k.fillRect(0,0,W,H);k.globalAlpha=1;k.restore()}
  /* the flag of Kurdistan: red, white and green with a sun of 21 rays */
  kfl(x,y,w,h,q=1){const k=this.k;k.fillStyle='#e01e26';k.fillRect(x,y,w,h/3);k.fillStyle='#ffffff';k.fillRect(x,y+h/3,w,h/3);k.fillStyle='#1f8f3f';k.fillRect(x,y+h*2/3,w,h/3);k.fillStyle='#fcc419';k.save();k.translate(x+w/2,y+h/2);k.scale(q,1);star(k,0,0,h*.25,21,.62);k.restore()}
  flag(){this.kfl(1792,1920,256,128,1.33)}
  /* one mesh with the boards of a tile */
  mesh(names,X,Z){const n=names.length;if(!n||!this.t)return null;const P=new Float32Array(n*12),N=new Float32Array(n*12),V=new Float32Array(n*8),C=new Uint8Array(n*16),K=new Uint8Array(n*16),I=new Uint16Array(n*6);
    names.forEach(([x,y,z,yaw,w,h,t,real,kind],q)=>{const c=Math.cos(yaw),s=Math.sin(yaw),i=real||t==='*3'?this.cell(t==='*3'?'بەنزین':t,kind,1,w/h>5.2?1:0):-1,j=i<0?this.g0+(+t.slice(1)||hash(t))%(MAX-this.g0):i,u=j%4/4,v=1-((j>>2)+1)/16,e=.7/S;for(let a=0;a<4;a++){const lx=(a===0||a===3?-.5:.5)*w,ly=(a<2?-.5:.5)*h,o=q*4+a;P.set([x-X+c*lx,y+ly,z-Z-s*lx],o*3);N.set([s,0,c],o*3);V.set([u+(lx<0?e:.25-e),v+(ly<0?e:.0625-e)],o*2);C.set([kind==='school'||kind==='gov'||kind==='library'||kind==='place'||kind==='park'?18:235,0,0,3],o*4);K.set([3,0,0,0],o*4)}I.set([0,1,2,0,2,3].map(a=>a+q*4),q*6)});
    const g=new T.BufferGeometry();g.setAttribute('position',new T.BufferAttribute(P,3));g.setAttribute('normal',new T.BufferAttribute(N,3));g.setAttribute('aU',new T.BufferAttribute(V,2));g.setAttribute('aC',new T.BufferAttribute(C,4,true));g.setAttribute('aX',new T.BufferAttribute(K,4,true));g.setIndex(new T.BufferAttribute(I,1));g.computeBoundingSphere();const m=new T.Mesh(g,BUILT);m.receiveShadow=true;m.castShadow=false;return m}
}

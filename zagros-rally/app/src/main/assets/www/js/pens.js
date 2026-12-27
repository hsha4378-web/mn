// Rows of cattle sheds and coops along an alley, wall to wall (tools/sirwan/fix40.py: city.pens = [x, z, yaw, length, depth]). Local: x along the alley, +z looks at it, z 0 is
// the front, y 0 the floor of the shed. Built near the player only; the animals belong to js/zoo.js (ZOO.pens).
import {T} from './gfx.js';
import {mat,out} from './stead.js';
/* kind, width; repeated until the row is full */
const PLAN=[['cow',9,'#24507a'],['coop',5.5],['shed',8,'#5b2f1f'],['cow',8.5,'#2f5e3c'],['hay',6],['fold',8,'#6b6f72'],['cow',9.5,'#7a3a22'],['coop',5],['shed',7.5,'#28505a'],['cow',9,'#4a4e52']],HI=2.55,PAINT={};
const mt=k=>k[0]!=='#'?mat(k):PAINT[k]||(PAINT[k]=new T.MeshStandardMaterial({color:k,roughness:.55,metalness:.4}));
/* the units of a row: [kind, from, to, colour of the gate] */
const plan=(n,len)=>{const L=[];let w=0;for(let i=n;w<len-4;i++){const p=PLAN[i%PLAN.length];L.push([...p]);w+=p[1]}const k=len/w;let x=-len/2;return L.map(p=>{const a=x;x+=p[1]*k;return[p[0],a,x,p[2]]})};
export class Pens{
  constructor(h){this.h=h;this.B=[];this.t=0}
  rows(m){return m&&m.city&&m.city.pens||[]}
  /* the floor of every unit: the highest ground in it */
  units(m,o,i){const k=o.join();if(!this.U||this.U.m!==m)this.U={m};return this.U[k]||(this.U[k]=plan(i,o[3]).map(u=>{let y=-1e9,lo=1e9;for(let a=0;a<=4;a++)for(let b=0;b<=5;b++){const g=m.ground(...out(o,u[1]+(u[2]-u[1])*a/4,-o[4]*b/5));y=Math.max(y,g);lo=Math.min(lo,g)}return[...u,y+.03,y-lo+.3]}))}
  /* for js/zoo.js: cows in their places, sheep and hens inside their walls */
  beasts(m){const L=[];this.rows(m).forEach((o,i)=>{for(const[k,a,b,,y]of this.units(m,o,i)){const D=o[4],c=(a+b)/2,cow=(x,z,w,t)=>L.push(['cows',...out(o,x,z),1,1,y,o[2]+w,t]),box=(x0,x1,z0,z1)=>()=>{const p=out(o,x0+Math.random()*(x1-x0),z0+Math.random()*(z1-z0));return[p[0],y,p[1]]};
      if(k==='cow'){const n=b-a>8.6?3:2;for(let j=0;j<n;j++)cow(a+(b-a)*(j+.5)/n,-D+2.2,Math.PI,j%3);if(n<3)cow(c-1.6,-3.6,1.2+(c%1),2)}
      else if(k==='shed')cow(c+1.4,-D+2.9,.6,1);
      else if(k==='fold')L.push(['fold',...out(o,c,-D/2),3,2,box(a+1,b-1,-D+4.2,-2)],['goats',...out(o,c,-D/2),1,2,box(a+1,b-1,-D+4.2,-2)]);
      else if(k==='coop')L.push(['flock',...out(o,c,-1.8),5,1,box(a+.7,b-.7,-2.7,-.8)])}});return this.h.low()?L.filter((q,i)=>q[0]!=='cows'||i%2):L}
  build(m,o,i){let L={};const S=[],W=[],e=new T.Euler,q=new T.Quaternion,one=new T.Vector3(1,1,1),D=o[4];let Y=0;const base=this.units(m,o,i)[0][4];
    const b=(k,X,Yh,Z,x,y,z,rx=0,ry=0,rz=0)=>{const g=new T.BoxGeometry(X,Yh,Z),u=g.attributes.uv,F=[[Z,Yh],[Z,Yh],[X,Z],[X,Z],[X,Yh],[X,Yh]];for(let j=0;j<24;j++){const f=F[j>>2],s=((x*7.3+z*3.1)%1+1)%1;u.setXY(j,u.getX(j)*f[0]+s,u.getY(j)*f[1])}g.applyMatrix4(new T.Matrix4().compose(new T.Vector3(x,y+Y,z),q.setFromEuler(e.set(rx,ry,rz)),one));(L[k]||(L[k]=[])).push(g)};
    const sol=(x,z,X,Z,h,lo=0)=>S.push([x,z,X/2,Z/2,Y-base-lo,Y-base+h]);
    let low=.4;const wall=(x,z,X,Z,h,k='block')=>{b(k,X,h+low,Z,x,(h-low)/2,z);sol(x,z,X,Z,h,low)},post=(x,z,h,t=.1)=>b('wood',t,h+.1,t,x,(h-.1)/2,z);
    /* roof of corrugated iron from z0 (height h0) to z1 (height h1), stones on it against the wind */
    const roof=(a,c,z0,z1,h0,h1)=>{const l=Math.hypot(z1-z0,h1-h0),r=-Math.atan2(h1-h0,z1-z0),w=c-a;b('iron',w+.12,.035,l+.5,(a+c)/2,(h0+h1)/2+.06,(z0+z1)/2,r);for(const t of[.12,.5,.88])b('wood',w,.09,.09,(a+c)/2,h0+(h1-h0)*t-.02,z0+(z1-z0)*t,r);for(let j=0;j<w/1.7;j++){const t=.2+.6*((j*.618)%1);b('block',.34,.17,.18,a+.8+j*1.7,h0+(h1-h0)*t+.17,z0+(z1-z0)*t,r,j)}},
    /* one wing that turns about the line x = X; f draws it as if that line were x = 0 */
    leaf=(X,z,t,f)=>{const K=L;L={};f();W.push([X,z,t,L]);L=K},
    /* gate of bars in a painted frame: two wings that open when somebody comes (update) */
    gate=(x,w,h,k,z=-.08)=>{for(const s of[-1,1])leaf(x+s*w/2,z,-s*1.75,()=>{const z=0,c=-s*w/4,W=w/2-.05;for(const y of[.14,h*.5,h-.03])b(k,W,.06,.045,c,y,z);for(const u of[-1,1])b(k,.06,h,.05,c+u*(W/2-.03),h/2+.06,z);for(let j=1;j<W/.16;j++)b(k,.018,h-.1,.018,c-W/2+j*.16,h/2+.06,z);b(k,W-.06,.5,.02,c,.4,z)})};
    const bales=(x,z,n,k)=>{for(let y=0;y<k;y++)for(let j=0;j<n-(y>>1);j++)b('straw',.92,.4,.5,x+j*.96+(y%2)*.12,.22+y*.41,z+(j*7+y)%3*.02,0,((j*5+y*3)%5-2)*.02)};
    this.units(m,o,i).forEach(([k,a,c,col,y,dl],n,A)=>{Y=y;low=dl;const w=c-a,x=(a+c)/2,f=n%2?1:-1;
      b('soil',w,.03,D,x,-.005,-D/2);sol(x,-D/2,w-.3,D-.5,.01,dl);
      /* walls to the neighbour, to the field, and at the very end */
      const side=X=>{wall(X,-D/2,.2,D,1.9);b('block',.2,.75,3.9,X,2.2,-D+1.95);sol(X,-D+1.95,.2,3.9,2.6)};side(a+.1);if(n===A.length-1)side(c-.1);wall(x,-D+.1,w,.2,2.15);
      if(k==='cow'||k==='fold'){const gw=k==='cow'?2.9:2.3,gx=x+f*(w/2-gw/2-.9),l=gx-gw/2-a,r=c-gx-gw/2,h=k==='cow'?1.75:1.45;wall(a+l/2,-.1,l,.2,h);wall(c-r/2,-.1,r,.2,h);for(const s of[-1,1])wall(gx+s*(gw/2+.12),-.1,.28,.3,h+.25);gate(gx,gw,h-.05,col);
        roof(a,c,-D,-D+4,2.2,HI);for(let j=0;j<=3;j++)post(a+.3+(w-.6)*j/3,-D+3.85,HI-.05,.14);b('wood',w,.14,.12,x,HI-.1,-D+3.85);
        /* the manger with straw along the back, a trough in the yard */wall(x,-D+1.05,w-.6,.09,.62);b('straw',w-.7,.3,.75,x,.38,-D+.62);
        const tx=x-f*(w/2-1.5);for(const s of[-1,1]){b('block',1.7,.5,.1,tx,.25,-2.2+s*.32);b('block',.1,.5,.64,tx+s*.85,.25,-2.2)}b('#3f6674',1.55,.02,.55,tx,.4,-2.2);sol(tx,-2.2,1.8,.75,.5);if(k==='fold')bales(tx-.8,-D+4.9,3,2)}
      else if(k==='shed'){/* stands right at the alley: a wall with a door of iron and two small openings */const dx=x+f*(w/2-1.7),dw=1.9,h=2.25;const l=dx-dw/2-a,r=c-dx-dw/2,big=l>r?[a,a+l]:[c-r,c],s_=l>r?[c-r,c]:[a,a+l];wall((s_[0]+s_[1])/2,-.1,s_[1]-s_[0],.2,h);
        const W=big[1]-big[0],m_=(big[0]+big[1])/2;wall(m_,-.1,W,.2,1.35);b('block',W,h-1.95,.2,m_,(h+1.95)/2,-.1);for(const u of[-1,0,1])b('block',u?W*.3:W*.16,.62,.2,m_+u*(W*.35),1.65,-.1);for(const u of[-1,1])for(let j=0;j<4;j++)b('wood',.03,.62,.03,m_+u*W*.14-.18+j*.12,1.65,-.1);sol(m_,-.1,W,.2,h);b('block',dw,h-2.02,.2,dx,(h+2.02)/2,-.1);
        for(const s of[-1,1])leaf(dx+s*dw/2,-.06,-s*1.7,()=>{const c=-s*dw/4;b(col,dw/2-.02,1.98,.05,c,1.02,0);for(const y_ of[.25,1,1.8])b(col,dw/2-.05,.07,.09,c,y_,.01);b(col,.05,1.95,.09,-s*(dw/2-.04),1.02,.01);if(s>0)b('#c9b46a',.05,.16,.12,-s*(dw/2-.14),1.05,.02)});roof(a,c,-5.2,.35,2.75,h+.06);for(const s of[a+.4,x,c-.4])post(s,-5.1,2.7,.14);roof(a,c,-D,-D+4,2.2,HI);for(const s of[a+.4,x,c-.4])post(s,-D+3.85,HI-.05,.14);bales(a+.8,-4.4,Math.floor(w/1.1)-1,3)}
      else if(k==='coop'){/* a low wall with wire above it, hens behind */const z1=-3.2;wall(x,-.1,w,.18,.62);wall(x,z1,w,.18,2.05);for(let j=0;j<=4;j++)post(a+.2+(w-.4)*j/4,-.1,1.98,.08);b('wood',w,.08,.09,x,1.96,-.1);const g=new T.PlaneGeometry(w-.2,1.36),u=g.attributes.uv;for(let j=0;j<4;j++)u.setXY(j,u.getX(j)*w*2,u.getY(j)*2.7);(L.wire||(L.wire=[])).push(g.translate(x,1.28+Y,-.1));sol(x,-.1,w,.18,2);roof(a,c,z1,.3,2.15,2.02);b('straw',w-.4,.05,2.9,x,.03,-1.65);for(const s of[.5,.95])b('wood',w-.8,.05,.05,x,s,-2.6+s*.4);b('#a8331f',.34,.1,.34,x+.8,.1,-1);bales(a+.8,-D+.9,Math.floor(w/1.1),2)}
      else{/* straw and fodder under a roof, rails before it */roof(a,c,-6.5,.2,2.95,2.5);for(let j=0;j<=2;j++){post(a+.3+(w-.6)*j/2,-.15,2.45,.15);post(a+.3+(w-.6)*j/2,-6.4,2.9,.15)}for(const y_ of[.45,.85,1.2])b('wood',w-.3,.1,.05,x,y_,-.12);sol(x,-.12,w,.12,1.25);for(let r=0;r<3;r++)bales(a+.8,-1.9-r*.62-r,Math.floor(w/1.0)-1,3+r);sol(x,-3.4,w-.8,3.4,1.6)}
      /* dung heap against the back of the yard */if(k==='cow'){const g=new T.SphereGeometry(1,12,6,0,6.2832,0,1.5708).scale(1.1,.45,.8).translate(c-1.5,Y,-D+5.4);(L.soil||(L.soil=[])).push(g)}});
    const into=(G,L)=>{for(const k in L){const p=[],n=[],u=[],I=[];for(const g of L[k]){const s=p.length/3,A=g.attributes;for(const v of A.position.array)p.push(v);for(const v of A.normal.array)n.push(v);for(const v of A.uv.array)u.push(v);for(const v of g.index.array)I.push(s+v);g.dispose()}const g=new T.BufferGeometry();g.setAttribute('position',new T.Float32BufferAttribute(p,3));g.setAttribute('normal',new T.Float32BufferAttribute(n,3));g.setAttribute('uv',new T.Float32BufferAttribute(u,2));g.setIndex(I);const M=new T.Mesh(g,mt(k));M.castShadow=k!=='wire'&&k!=='soil';M.receiveShadow=true;G.add(M)}return G},G=into(new T.Group(),L);
    /* heights are counted from the sea in the parts, so that far away numbers stay small only x and z are moved */G.position.set(o[0],0,o[1]);G.rotation.y=o[2];const C=Math.cos(o[2]),s=Math.sin(o[2]),D_=W.map(([X,z,t,l])=>{const g=into(new T.Group(),l);g.position.set(X,0,z);G.add(g);return{g,t,a:0,p:out(o,X,z)}});return{G,D:D_,S:S.map(q=>[...out(o,q[0],q[1]),q[2],q[3],C,s,base+q[4],base+q[5]])}}
  /* the walls go into the tile when it is made (world.js onTile), so that people, cars and animals all know them */
  tile(o,m){const r=o.r,S=[];this.rows(m).forEach((p,i)=>{if(Math.hypot(r.X+128-p[0],r.Z+128-p[1])>190+p[3])return;if(!this.W||this.W.m!==m)this.W={m};if(!this.W[i]){const b=this.build(m,p,i);this.free(b.G);this.W[i]=b.S}for(const q of this.W[i])if(q[0]>=r.X&&q[1]>=r.Z&&q[0]<r.X+256&&q[1]<r.Z+256){S.push(...q);if(r.cl)r.cl.push([q[0],(q[6]+q[7])/2,q[1],q[2],(q[7]-q[6])/2,q[3],q[4],q[5],0])}});if(!S.length)return;const n=r.fs?r.fs.length:0,a=new(r.fs?r.fs.constructor:Float32Array)(n+S.length);if(n)a.set(r.fs);a.set(S,n);r.fs=a;o.fg=null}
  free(G){G.traverse(q=>q.geometry&&q.geometry.dispose())}
  drop(k){const b=this.B[k];if(!b)return;this.h.scene.remove(b.G);this.free(b.G);this.B[k]=null}
  /* the gates near the player open, and fall shut behind him */
  swing(dt,x,z){for(const b of this.B)if(b)for(const d of b.D){const q=Math.hypot(x-d.p[0],z-d.p[1]),w=q<3.4?1:0;if(d.a===w)continue;if(w&&!d.a&&d.t>0)this.h.sfx('open',.5);d.a=Math.max(0,Math.min(1,d.a+(w?1:-1)*dt*1.7));d.g.rotation.y=d.t*(d.a*d.a*(3-2*d.a))}}
  update(dt,m,x,z){this.swing(dt,x,z);if((this.t-=dt)>0)return;this.t=.5;const R=this.rows(m);if(this.m!==m){this.B.forEach((_,i)=>this.drop(i));this.B=[];this.m=m}R.forEach((o,i)=>{const d=Math.hypot(x-o[0],z-o[1])-o[3]/2;if(d<240&&!this.B[i]){const b=this.B[i]=this.build(m,o,i);this.h.scene.add(b.G)}else if(d>300)this.drop(i)})}
}

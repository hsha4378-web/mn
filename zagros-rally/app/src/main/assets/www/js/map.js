// The map itself: real elevation, roads, rivers and towns of Kurdistan at 1:12. No three.js here,
// because the same code also runs inside a worker that builds terrain and scenery in the background.
import {makeHomes} from './homes.js';
export function makeMap(D){
  const {W,H,C,x0,z0,nodes,edges,rivers,lakes,towns}=D.meta,Q=D.h,CV=D.cover,R=D.roads,RV=D.rivers;
  const clamp=(v,a,b)=>v<a?a:v>b?b:v,lerp=(a,b,t)=>a+(b-a)*t,smooth=(a,b,v)=>{const t=clamp((v-a)/(b-a),0,1);return t*t*(3-2*t)};
  const hash=n=>{let x=Math.imul(n|0,374761393)+668265263|0;x=Math.imul(x^x>>>13,1274126177);return((x^x>>>16)>>>0)/4294967296},h2=(x,y,s)=>hash(Math.imul(x,73856093)^Math.imul(y,19349663)^s*83492791);
  const noise=(x,y,s)=>{const i=Math.floor(x),j=Math.floor(y);let u=x-i,v=y-j;u=u*u*(3-2*u);v=v*v*(3-2*v);return lerp(lerp(h2(i,j,s),h2(i+1,j,s),u),lerp(h2(i,j+1,s),h2(i+1,j+1,s),u),v)*2-1};
  const CITY=D.meta.city||null,HW=[0,4.3,5.2,5.6,9],X1=x0+W*C,Z1=z0+H*C;
  /* roads: samples about 8 m apart, [x,z,height,bridge] */
  let o=0;const E=edges.map(([a,b,k,n,hw,one],i)=>{const e={i,a,b,k,n,o,hw:hw||HW[k],one:one||0,len:0};o+=n;return e}),NS=o,EI=new Uint16Array(NS),RS=new Float32Array(NS),TX=new Float32Array(NS),TZ=new Float32Array(NS);
  const N=nodes.map(([x,z,y])=>({x,z,y,e:[],hw:0}));
  for(const e of E){let s=0;for(let i=e.o;i<e.o+e.n;i++){EI[i]=e.i;if(i>e.o)s+=Math.hypot(R[i*4]-R[i*4-4],R[i*4+1]-R[i*4-3]);RS[i]=s;const p=Math.max(e.o,i-1),q=Math.min(e.o+e.n-1,i+1),x=R[q*4]-R[p*4],z=R[q*4+1]-R[p*4+1],l=Math.hypot(x,z)||1;TX[i]=x/l;TZ[i]=z/l}e.len=s;for(const q of[e.a,e.b]){N[q].e.push(e.i);N[q].hw=Math.max(N[q].hw,e.hw)}}
  let ro=0;const RW=[],RE=[];rivers.forEach(([w,n],i)=>{for(let k=0;k<n;k++){RW.push(w);RE.push(k<n-1?1:0)}ro+=n});
  /* spatial index of road and river pieces */
  const GC=64,GW=Math.ceil((X1-x0)/GC),GH=Math.ceil((Z1-z0)/GC);
  function index(n,X,ok,rad){const cnt=new Uint32Array(GW*GH+1),each=f=>{for(let i=0;i<n;i++){if(!ok(i))continue;const[ax,az]=X(i),[bx,bz]=X(i+1),a=clamp(Math.floor((Math.min(ax,bx)-rad-x0)/GC),0,GW-1),b=clamp(Math.floor((Math.max(ax,bx)+rad-x0)/GC),0,GW-1),c=clamp(Math.floor((Math.min(az,bz)-rad-z0)/GC),0,GH-1),d=clamp(Math.floor((Math.max(az,bz)+rad-z0)/GC),0,GH-1);for(let z=c;z<=d;z++)for(let x=a;x<=b;x++)f(z*GW+x,i)}};
    each(c=>cnt[c+1]++);for(let i=0;i<GW*GH;i++)cnt[i+1]+=cnt[i];const at=cnt.slice(),L=new Uint32Array(cnt[GW*GH]);each((c,i)=>L[at[c]++]=i);return{s:cnt,L}}
  const RI=index(NS,i=>[R[i*4],R[i*4+1]],i=>i+1<NS&&EI[i]===EI[i+1],62),VI=index(ro,i=>[RV[i*3],RV[i*3+1]],i=>RE[i],46);
  const cell=(x,z)=>{const i=Math.floor((x-x0)/GC),j=Math.floor((z-z0)/GC);return i<0||j<0||i>=GW||j>=GH?-1:j*GW+i};
  const cover=(x,z,c)=>{const i=clamp((x-x0)/C/2|0,0,W/2-1),j=clamp((z-z0)/C/2|0,0,H/2-1);return CV[(j*(W/2)+i)*3+c]/255};
  /* the citadel of Hewlêr stands on its own mound */
  const CIT=CITY?{x:1e7,z:1e7,r:1,h:0,b:0}:{x:-2559,z:-1764,r:44,h:11};
  const base=(x,z)=>{
    const fx=clamp((x-x0)/C-.5,1,W-2.01),fz=clamp((z-z0)/C-.5,1,H-2.01),i=Math.round(fx),j=Math.round(fz),t=fx-i,u=fz-j,a0=.5*(.5-t)*(.5-t),a1=.75-t*t,a2=.5*(.5+t)*(.5+t),b0=.5*(.5-u)*(.5-u),b1=.75-u*u,b2=.5*(.5+u)*(.5+u),k=j*W+i;
    const r0=Q[k-W-1]*a0+Q[k-W]*a1+Q[k-W+1]*a2,r1=Q[k-1]*a0+Q[k]*a1+Q[k+1]*a2,r2=Q[k+W-1]*a0+Q[k+W]*a1+Q[k+W+1]*a2;
    const g=Math.min(1.2,(Math.abs(r1-(r0+r2)*.5)*.3+Math.hypot(Q[k+1]-Q[k-1],Q[k+W]-Q[k-W]))*.05/(2*C)),h=(r0*b0+r1*b1+r2*b2)*.05,A=.3+g*7.5;
    return h+noise(x/41,z/41,3)*A+noise(x/13,z/13,4)*A*.32+(g>.12?(1-Math.abs(noise(x/78,z/78,5)))*g*13-g*7:0)};
  /* nearest road, one entry per road that is close */
  const nE=new Int32Array(160),nD=new Float64Array(160),nH=new Float64Array(160),nB=new Float64Array(160),nI=new Int32Array(160),nT=new Float64Array(160);let nn=0;
  function near(x,z){nn=0;const c=cell(x,z);if(c<0)return 0;for(let q=RI.s[c],e=RI.s[c+1];q<e;q++){const i=RI.L[q],k=i*4,ax=R[k],az=R[k+1],dx=R[k+4]-ax,dz=R[k+5]-az,t=clamp(((x-ax)*dx+(z-az)*dz)/(dx*dx+dz*dz),0,1),px=ax+dx*t-x,pz=az+dz*t-z,d=px*px+pz*pz;if(d>3900)continue;const id=EI[i];let j=0;while(j<nn&&nE[j]!==id)j++;if(j===nn){if(nn>159)continue;nE[nn]=id;nD[nn++]=1e9}if(d<nD[j]){nD[j]=d;nH[j]=R[k+2]+(R[k+6]-R[k+2])*t;nB[j]=R[k+3]+(R[k+7]-R[k+3])*t;nI[j]=i;nT[j]=t}}
    for(let j=0;j<nn;j++)nD[j]=Math.sqrt(nD[j]);return nn}
  const river={d:1e9,h:0,w:0};
  function nearR(x,z){river.d=1e9;const c=cell(x,z);if(c<0)return river;let b=1e9;for(let q=VI.s[c],e=VI.s[c+1];q<e;q++){const i=VI.L[q],k=i*3,ax=RV[k],az=RV[k+1],dx=RV[k+3]-ax,dz=RV[k+4]-az,t=clamp(((x-ax)*dx+(z-az)*dz)/(dx*dx+dz*dz),0,1),d=Math.hypot(ax+dx*t-x,az+dz*t-z)-RW[i];if(d<b){b=d;river.d=d;river.h=RV[k+2]+(RV[k+5]-RV[k+2])*t;river.w=RW[i]}}return river}
  /* height of the ground. After the call: G.d distance to the edge of the nearest road, G.deck bridge deck height or −1e9 */
  const G={d:99,deck:-1e9,i:-1,t:0,u:0,hw:0,riv:99};
  function ground(x,z){
    let h=base(x,z);const cd=Math.hypot(x-CIT.x,(z-CIT.z)*1.1);if(cd<90)h=lerp(h,CIT.b!==undefined?CIT.b+CIT.h*(1-smooth(CIT.r-7,CIT.r+7,cd)):h,1-smooth(CIT.r+9,88,cd));
    const r=nearR(x,z);G.riv=r.d;if(r.d<40){const a=r.d<0?r.h-.5-2.4*(1-(1+r.d/r.w)**2):lerp(r.h-.5,Math.max(h,r.h+.5),smooth(0,26,r.d));h=r.d<0?Math.min(h,a):a}
    G.d=99;G.deck=-1e9;G.i=-1;if(!near(x,z))return h;
    let ws=0,hs=0,T=0;for(let j=0;j<nn;j++){const e=E[nE[j]],d=Math.max(0,nD[j]-e.hw),w=1/((d+.35)*(d+.35)*(d+.35));ws+=w;hs+=w*nH[j];const bw=clamp(Math.abs(nH[j]-h)*1.7,9,48),t=(1-smooth(6,6+bw,d))*(1-nB[j]);if(t>T)T=t;
      if(d<G.d||d===0&&nD[j]<G.u){G.d=d;G.u=nD[j];G.i=nI[j];G.t=nT[j];G.hw=e.hw}if(nB[j]>.02&&nD[j]<e.hw+.35)G.deck=Math.max(G.deck,nH[j])}
    return lerp(h,hs/ws,T)}
  /* the mound takes the most open spot near the real place */
  if(!CITY){{let bx=CIT.x,bz=CIT.z,b=0;for(let j=-8;j<=8;j++)for(let i=-8;i<=8;i++){const x=CIT.x+i*14,z=CIT.z+j*14;ground(x,z);const v=G.d-Math.hypot(i,j)*1.2;if(v>b){b=v;bx=x;bz=z}}CIT.x=bx;CIT.z=bz;ground(bx,bz);CIT.r=clamp(G.d-14,22,42)}
  CIT.b=undefined;{let s=0;for(let i=0;i<12;i++)s+=ground(CIT.x+Math.cos(i)*60,CIT.z+Math.sin(i)*60);CIT.b=s/12}}
  /* what a wheel at height y rests on: road, bridge or open ground */
  const S={h:0,k:0};
  function surface(x,z,y){const h=ground(x,z);S.h=h;S.k=G.i>=0&&G.d<=.05&&!(G.deck>-1e8&&y<G.deck-2.2)?0:G.i>=0&&G.d<3?1:2;if(S.k===0)S.h=G.deck>-1e8?Math.max(h,G.deck)+.05:h+.05;return S}
  /* what a shoe rests on: also pavements, lawns and garden paths */
  const PV=new Uint8Array(NS),paved=i=>{if(!PV[i]){const e=E[EI[i]],a=N[e.a].e.length>1?RS[i]-N[e.a].hw-1.6:99,b=N[e.b].e.length>1?e.len-RS[i]-N[e.b].hw-1.6:99;PV[i]=urban(R[i*4],R[i*4+1])>.42&&Math.min(a,b)>-1?2:1}return PV[i]>1};
  function foot(x,z,y=1e4){const h=ground(x,z),i=G.i;if(i>=0&&G.d<=.05&&!(G.deck>-1e8&&y<G.deck-2.2))return G.deck>-1e8?Math.max(h,G.deck)+.05:h+.05;if(!CITY)return h;if(i>=0&&G.d<2.4&&G.d<(SF[i]>.5?.17:walk(E[EI[i]]))&&paved(i))return h+.21;
    for(const q of PARK)if(inP(q,x,z)){for(const p of CITY.paths)for(let k=0;k<p.length-1;k++)if(segD(x,z,p[k],p[k+1])<1.12)return h+.11;return h+.07}for(const q of PITCH)if(inP(q,x,z))return h+.07;return h}
  const pip=(p,x,z)=>{let c=false;for(let i=0,j=p.length-1;i<p.length;j=i++)if((p[i][1]>z)!==(p[j][1]>z)&&x<(p[j][0]-p[i][0])*(z-p[i][1])/(p[j][1]-p[i][1])+p[i][0])c=!c;return c};
  for(const l of lakes){l.b=[1e9,1e9,-1e9,-1e9];for(const[x,z]of l.r){l.b[0]=Math.min(l.b[0],x);l.b[1]=Math.min(l.b[1],z);l.b[2]=Math.max(l.b[2],x);l.b[3]=Math.max(l.b[3],z)}}
  const water=(x,z)=>{for(const l of lakes)if(x>l.b[0]&&x<l.b[2]&&z>l.b[1]&&z<l.b[3]&&pip(l.r,x,z)&&!l.i.some(q=>pip(q,x,z)))return l.h;const r=nearR(x,z);return r.d<2?r.h:-1e9};
  const townAt=(x,z)=>{let b=null,bd=1e9;for(const t of towns){const d=Math.hypot(t[1]-x,t[2]-z)/(t[4]||[0,190,340,900][t[3]]);if(t[5]!=='p'&&d<bd){bd=d;b=t}}return bd<1?{t:b,d:bd}:null};
  /* how built-up a place is, 0…1 */
  const UB=CITY?CITY.urban.map(p=>{const b=[1e9,1e9,-1e9,-1e9];for(const[x,z]of p){b[0]=Math.min(b[0],x);b[1]=Math.min(b[1],z);b[2]=Math.max(b[2],x);b[3]=Math.max(b[3],z)}return{p,b}}):null,inP=(q,x,z)=>x>q.b[0]&&x<q.b[2]&&z>q.b[1]&&z<q.b[3]&&pip(q.p,x,z);
  const urban=(x,z)=>{if(CITY){for(const q of UB)if(inP(q,x,z))return .9;return cover(x,z,1)*.35}const b=cover(x,z,1),t=townAt(x,z);return clamp(b*1.25+(t?(1-t.d)*.55*(t.t[3]>1?.8:1.1):0),0,1)};

  /* 0 paved … 1 bare soil, for every sample of the roads */
  const SF=new Float32Array(NS);if(CITY&&CITY.sf)for(let i=0;i<NS;i++)SF[i]=(CITY.sf.charCodeAt(i)-48)/9;else if(!CITY)for(let i=0;i<NS;i++)SF[i]=0;

  /* ── terrain chunk: n×n cells, with a skirt that hides the cracks between levels ── */
  function chunk(cx,cz,size,n){
    const st=size/n,M=n+3,hs=new Float32Array(M*M),rd=new Float32Array(M*M),lod=st>5;let lo=1e9,hi=-1e9;
    for(let j=0;j<M;j++)for(let i=0;i<M;i++){const x=cx+(i-1)*st,z=cz+(j-1)*st;let h=ground(x,z);const d=G.i>=0?G.d:99;if(lod&&d<st)h-=Math.min(st*.22,3.2);hs[j*M+i]=h;rd[j*M+i]=d;if(h<lo)lo=h;if(h>hi)hi=h}
    const V=(n+1)*(n+1)+4*(n+1),P=new Float32Array(V*3),A=new Int8Array(V*4);let v=0;const put=(i,j,dy)=>{const k=(j+1)*M+i+1,nx=hs[k-1]-hs[k+1],nz=hs[k-M]-hs[k+M],ny=2*st,l=Math.hypot(nx,ny,nz);P[v*3]=i*st;P[v*3+1]=hs[k]-lo+dy;P[v*3+2]=j*st;A[v*4]=nx/l*127;A[v*4+1]=ny/l*127;A[v*4+2]=nz/l*127;A[v*4+3]=clamp(rd[k]*8,0,127);v++};
    for(let j=0;j<=n;j++)for(let i=0;i<=n;i++)put(i,j,0);const sk=-st*.9-1;for(let i=0;i<=n;i++)put(i,0,sk);for(let i=0;i<=n;i++)put(i,n,sk);for(let i=0;i<=n;i++)put(0,i,sk);for(let i=0;i<=n;i++)put(n,i,sk);
    return{P,A,lo,hi}}

  /* ── scenery tile ── */
  function mesh(w){return{p:[],n:[],a:[],i:[],w}}
  const quad=(m,A,B,C_,D_,nx,ny,nz,a)=>{if(m.v2)return HB.quad(m,A,B,C_,D_,nx,ny,nz,a);const o=m.p.length/3;m.p.push(...A,...B,...C_,...D_);for(let k=0;k<4;k++){m.n.push(nx,ny,nz);m.a.push(...a[k])}m.i.push(o,o+1,o+2,o,o+2,o+3)};
  /* box turned by (c,s): front looks along +f. ab = bays and floors for windows, kd = kind of surface */
  function box(m,x,y,z,w,h,d,c,s,id,kd,bays,floors,top=1){if(m.v2)return HB.box(m,x,y,z,w,h,d,c,s,id,kd,bays,floors,top);
    const P=(a,b,e)=>[x+c*a+s*b,y+e,z-s*a+c*b],X=w/2,Z=d/2,b2=Math.max(1,Math.round(bays*d/w)),f=(p,q,nx,nz,b)=>quad(m,[...P(...p,0)],[...P(...q,0)],[...P(...q,h)],[...P(...p,h)],c*nx+s*nz,0,-s*nx+c*nz,[[0,0,id,kd],[b,0,id,kd],[b,floors,id,kd],[0,floors,id,kd]]);
    f([-X,Z],[X,Z],0,1,bays);f([X,-Z],[-X,-Z],0,-1,bays);f([X,Z],[X,-Z],1,0,b2);f([-X,-Z],[-X,Z],-1,0,b2);if(top)quad(m,P(-X,Z,h),P(X,Z,h),P(X,-Z,h),P(-X,-Z,h),0,1,0,[[0,0,id,top===1?1:top],[w,0,id,top===1?1:top],[w,d,id,top===1?1:top],[0,d,id,top===1?1:top]])}
  function lathe(m,x,y,z,pr,id,kd,n=12){if(m.v2)return HB.lathe(m,x,y,z,pr,id,kd,n);for(let k=0;k<pr.length-1;k++){const[r0,y0]=pr[k],[r1,y1]=pr[k+1],l=Math.hypot(y1-y0,r1-r0)||1,nr=(y1-y0)/l,ny=(r0-r1)/l;for(let i=0;i<n;i++){const a=i/n*6.28319,b=(i+1)/n*6.28319,o=m.p.length/3;for(const[r,q,g]of[[r0,y0,a],[r0,y0,b],[r1,y1,b],[r1,y1,a]]){m.p.push(x+Math.sin(g)*r,y+q,z+Math.cos(g)*r);m.n.push(Math.sin(g)*nr,ny,Math.cos(g)*nr);m.a.push(g*2,q,id,kd)}m.i.push(o,o+1,o+2,o,o+2,o+3)}}}
  function house(B,cl,x,z,w,d,c,s,U,id,tank){
    let lo=1e9,hi=-1e9;for(const a of[-1,1])for(const b of[-1,1]){const h=ground(x+c*a*w/2+s*b*d/2,z-s*a*w/2+c*b*d/2);lo=Math.min(lo,h);hi=Math.max(hi,h)}if(hi-lo>5.5)return false;
    const tw=townAt(x,z),rk=tw?tw.t[3]:0,big=U>.72&&rk>1&&h2(id,3,1)<(rk>2?.36:.2),fl=tw&&tw.t[0]==='سیروان'?1:big?3+Math.floor(h2(id,1,1)**3*(rk>2?(U>.93?12:5):3)):1+(h2(id,2,1)<.62?1:0)+(U>.6&&h2(id,5,1)<.4?1:0),h=fl*3.2+.5,y=hi+.05,q=(id%997)/997,shop=U>.5&&h2(id,7,1)<.7?.5:0,bay=Math.max(2,Math.round(w/2.7));
    if(hi-lo>.15)box(B,x,lo-.4,z,w+.1,hi-lo+.5,d+.1,c,s,q,3,1,1,0);
    box(B,x,y,z,w,h,d,c,s,q,shop+(fl>8&&h2(id,4,1)<.5?10:0),bay,fl+.156);
    /* parapet, stair house, water tank */
    for(const[a,b,ww,dd]of[[0,d/2-.1,w,.2],[0,-d/2+.1,w,.2],[w/2-.1,0,.2,d-.4],[-w/2+.1,0,.2,d-.4]])box(B,x+c*a+s*b,y+h,z-s*a+c*b,ww,.85,dd,c,s,q,3,1,1,3);
    if(h2(id,8,1)<.75)box(B,x+c*w*.25-s*d*.2,y+h,z-s*w*.25-c*d*.2,2.8,2.4,2.8,c,s,q,3,1,1,1);
    for(let k=0;k<(big?3:1);k++){const a=-w*.28+k*2.2,b=-d*.25;const tx=x+c*a+s*b,tz=z-s*a+c*b,r=.62;box(B,tx,y+h,tz,1.3,.7,1.3,c,s,q,6,1,1,0);lathe(B,tx,y+h+.7,tz,[[0,0],[r,0],[r,1.35],[r*.6,1.62],[.01,1.68]],h2(id,k,2),2,10)}
    if(!shop&&fl<4&&h2(id,9,1)<.6)box(B,x+s*(d/2+.7),y+3.05,z+c*(d/2+.7),w*.7,.22,1.5,c,s,q,3,1,1,3);
    cl.push([x,y+h/2,z,w/2,h/2+1,d/2,c,s,0]);return true}
  function mosque(B,cl,x,z,c,s,id){const y=ground(x,z)+.3,q=.93;box(B,x,y-2,z,15,8.6,15,c,s,q,12,5,2,1);for(const[a,b,ww,dd]of[[0,7.4,15,.3],[0,-7.4,15,.3],[7.4,0,.3,14.6],[-7.4,0,.3,14.6]])box(B,x+c*a+s*b,y+6.6,z-s*a+c*b,ww,.9,dd,c,s,q,12,1,1,12);
    lathe(B,x,y+6.6,z,[[4.6,0],[4.6,1.6],[4.75,1.7],[4.7,2.8],[4.1,4.4],[2.9,5.7],[1.4,6.6],[.2,7.1],[.12,8.4],[.01,8.6]],id,5,24);const mx=x+c*9.6+s*6,mz=z-s*9.6+c*6,g=ground(mx,mz);
    box(B,mx,g-1,mz,2.6,6,2.6,c,s,q,12,1,1,12);lathe(B,mx,g+5,mz,[[1.05,0],[.95,12],[1.6,12.6],[1.6,13.6],[.8,13.7],[.75,16.5],[1,16.7],[.5,18.6],[.08,20],[.05,21.4],[.01,21.5]],id,7,14);cl.push([x,y+3,z,7.6,5,7.6,c,s,0],[mx,g+8,mz,1.2,9,1.2,c,s,0])}
  function tile(tx,tz,T){
    const X=tx*T,Z=tz*T,DT=CITY?HB.mesh2():mesh(4),park=[],wires=[],B=CITY?HB.mesh2():mesh(4),BN=CITY?HB.mesh2():null,BF=CITY?HB.mesh2():null,pr=[],names=[],sp=[],RS_=[],RD=mesh(4),WT=mesh(1),RL=mesh(3),cl=[],FS=[],tr={},lamps=[],signs=[],coins=[],poles=[],inT=(x,z)=>x>=X&&x<X+T&&z>=Z&&z<Z+T,seen=[],kinds=['oak','pine','poplar','bush','rock'];for(const k of kinds)tr[k]=[];
    /* roads whose samples start in this tile */
    const ids=new Set();for(let z=Z-32;z<=Z+T+32;z+=64)for(let x=X-32;x<=X+T+32;x+=64){const c=cell(clamp(x,X,X+T-1),clamp(z,Z,Z+T-1));if(c>=0)for(let q=RI.s[c];q<RI.s[c+1];q++)ids.add(RI.L[q])}
    const list=[...ids].filter(i=>inT(R[i*4],R[i*4+1])).sort((a,b)=>a-b);
    const cache={},row=i=>{if(cache[i])return cache[i];const e=E[EI[i]],x=R[i*4],z=R[i*4+1],br=R[i*4+3],nx=-TZ[i],nz=TX[i],ys=[],U=[-1,-.5,0,.5,1];for(const u of U){const h=ground(x+nx*u*e.hw,z+nz*u*e.hw);ys.push(Math.max(h,br>.02?R[i*4+2]:-1e9)+.05)}
      const jr=CITY?1.6:4.5,a=N[e.a].e.length>1?RS[i]-N[e.a].hw-jr:99,b=N[e.b].e.length>1?e.len-RS[i]-N[e.b].hw-jr:99;return cache[i]={x,z,nx,nz,ys,br,U,dn:clamp(Math.min(a,b),-20,60),city:urban(x,z)}};
    for(const i of list){
      const e=E[EI[i]],A=row(i),Bb=row(i+1),s0=RS[i],s1=RS[i+1],hw=e.hw,sl=(Bb.ys[2]-A.ys[2])/(s1-s0),nl=Math.hypot(1,sl),o=RD.p.length/3,dx=-TX[i]*sl/nl,dz=-TZ[i]*sl/nl;
      for(const[r,s]of[[A,s0],[Bb,s1]])r.U.forEach((u,k)=>{RD.p.push(r.x+r.nx*u*hw,r.ys[k],r.z+r.nz*u*hw);RD.n.push(dx,1/nl,dz);RD.a.push(u*hw,s,hw+(r.city>.42?100:0)+(CITY?400+(e.k<3?200:0):0),r.dn);RS_.push(SF[s===s0?i:i+1])});for(let k=0;k<4;k++)RD.i.push(o+k,o+k+1,o+k+5,o+k+1,o+k+6,o+k+5);
      const br=A.br>.3||Bb.br>.3;
      for(const q of[-1,1]){const P=(r,u,dy)=>{const k=q>0?4:0;return[r.x+r.nx*q*(hw+u),r.ys[k]+dy,r.z+r.nz*q*(hw+u)]},nX=A.nx*q,nZ=A.nz*q;
        const side=(u0,y0,u1,y1,col,m=RL)=>{const l=Math.hypot(u1-u0,y1-y0)||1,nu=(y1-y0)/l,ny=-(u1-u0)/l,p=[P(A,u0,y0),P(Bb,u0,y0),P(Bb,u1,y1),P(A,u1,y1)];q>0?quad(m,p[0],p[1],p[2],p[3],nX*-nu,-ny,nZ*-nu,[col,col,col,col]):quad(m,p[1],p[0],p[3],p[2],nX*-nu,-ny,nZ*-nu,[col,col,col,col])};
        if(br&&A.dn<0){const cc=[-.55,.52,.47];side(.02,-.03,.02,-1.3,cc);side(.02,-1.3,-hw*.9,-2.1,cc)}else if(br){const cc=[-.55,.52,.47];side(-.05,0,-.05,.55,cc);side(-.05,.55,.35,.55,cc);side(.35,.55,.35,-1.3,cc);side(.35,-1.3,-hw*.9,-2.1,cc);side(-.05,.55,-.05,0,cc);const st=[.6,.63,.66];side(.15,.85,.15,1.05,st);side(.15,1.05,.15,.85,st)}
        else if(CITY&&A.city>.42&&A.dn>-1&&Bb.dn>-1){/* kerbstones, and a pavement where there is room for one */const w=SF[i]>.5?.16:walk(e),K=(u0,y0,u1,y1,t)=>{const l=Math.hypot(u1-u0,y1-y0)||1,nu=(y1-y0)/l,ny=-(u1-u0)/l,p=[P(A,u0,y0),P(Bb,u0,y0),P(Bb,u1,y1),P(A,u1,y1)],uv=[[s0,0],[s1,0],[s1,l],[s0,l]];q>0?HB.quad2(B,p[0],p[1],p[2],p[3],nX*-nu,-ny,nZ*-nu,...uv,t):HB.quad2(B,p[1],p[0],p[3],p[2],nX*-nu,-ny,nZ*-nu,uv[1],uv[0],uv[3],uv[2],t)},id=h2(e.i,3,5),kb=HB.MT(2,e.k>2?[.60,.585,.54]:[.42,.40,.35],0,.75,id),pv=w<.5?kb:e.k>2||e.hw>3.3?HB.MT(8,null,0,.45,id):HB.MT(2,[.36,.34,.29],0,.7,id);K(0,-.05,.015,.16,kb);K(.015,.16,Math.min(w,.17),.16,kb);if(w>.2)K(.17,.16,w,.16,pv);K(w,.16,w,-.5,kb)}
        else if(!CITY&&A.city>.42&&A.dn>-1&&Bb.dn>-1){const cc=[-.6,.57,.52],w=CITY?walk(e):2.3;side(0,-.05,0,.16,[-.75,.73,.68]);side(0,.16,w,.16,cc);side(w,.16,w,-.5,cc)}
        /* guard rail where the ground falls away */
        const gx=A.x+A.nx*q*(hw+11),gz=A.z+A.nz*q*(hw+11),drop=A.ys[2]-ground(gx,gz);let rail=br&&A.dn>=0;
        if(!br&&drop>2.6&&A.city<.42&&A.dn>4&&Bb.dn>4&&G.d>2){rail=true;const st=[.6,.63,.66];for(const[a,b,c_,d]of[[1,.4,.93,.5],[.93,.5,.99,.58],[.99,.58,.93,.68],[.93,.68,1,.78]]){side(a,b,c_,d,st);side(c_,d,a,b,st)}const p=P(A,1.06,-.3);box(RL,p[0],p[1],p[2],.12,1,.12,1,0,.5,.52,1,1,0);RL.a.length=RL.p.length;for(let k=RL.p.length-48;k<RL.p.length;k++)RL.a[k]=.5}
        if(rail){const L=s1-s0;cl.push([(A.x+Bb.x)/2+A.nx*q*(hw+(br?.2:1.05)),(A.ys[2]+Bb.ys[2])/2+.55,(A.z+Bb.z)/2+A.nz*q*(hw+(br?.2:1.05)),.14,.7,L/2+.15,TX[i]===undefined?1:TZ[i],TX[i],1,Math.atan(sl)])}
        /* piers */
        if(br&&q>0&&(i-e.o)%5===2){const y=R[i*4+2]-1.6,g=ground(A.x,A.z);if(y-g>2){for(const v of[-.55,.55])box(RL,A.x+A.nx*v*hw,g-2,A.z+A.nz*v*hw,1.5,y-g+2,1.5,TZ[i],TX[i],.5,.5,1,1,0);const n0=RL.a.length;RL.a.length=RL.p.length;for(let k=RL.p.length-96;k<RL.p.length;k+=3){RL.a[k]=-.5;RL.a[k+1]=.47;RL.a[k+2]=.43}}}
        /* lamps in town, wooden poles in the country */
        const sN=Math.floor(s0/34)!==Math.floor(s1/34);
        if(!br&&A.city>.42&&A.dn>(CITY?1:3)&&sN&&(CITY?e.k>2&&(e.one?q<0:Math.floor(s1/34)%2===(q>0?0:1)):Math.floor(s1/34)%2===(q>0?0:1))){const p=P(A,1.1,.1);lamps.push(p[0],p[1],p[2],Math.atan2(-nX,-nZ));cl.push([p[0],p[1]+3,p[2],.14,3,.14,1,0,2])}
        if(!br&&(CITY?e.k<3&&e.hw>2.4||A.city<=.42&&e.k===3&&!e.one:A.city<=.42&&e.k<4)&&q>0&&Math.floor(s0/46)!==Math.floor(s1/46)){const po=CITY?A.city>.42?hw+.45:hw+3:hw+7.5,pm=CITY?.2:5.5,x=A.x+A.nx*po,z=A.z+A.nz*po,g=ground(x,z);if(G.d>pm){let j=i+1;while(j<e.o+e.n-2&&Math.floor(RS[j]/46)===Math.floor(RS[j+1]/46))j++;const x2=R[j*4]-TZ[j]*po,z2=R[j*4+1]+TX[j]*po,g2=ground(x2,z2),ok=j<e.o+e.n-2&&G.d>pm&&R[j*4+3]<.3&&(CITY||urban(R[j*4],R[j*4+1])<=.42);poles.push(x,g,z,Math.atan2(A.nx,A.nz),ok?x2:1e9,g2,z2);cl.push([x,g+3,z,.16,3,.16,1,0,2])}}
      }
      /* houses along the street, in rows that follow the real built-up area */
      if(A.city>.2&&!CITY)for(const q of[-1,1])for(let r=0;r<6;r++){const id=(i*12+(q>0?6:0)+r)*7+1,sp=15;if(Math.floor(s0/sp)===Math.floor(s1/sp))continue;const w=9+h2(id,1,9)*4.5,d=9+h2(id,2,9)*3,off=hw+(A.city>.42?3.4:7)+d/2+r*16.5+h2(id,3,9)*2,x=A.x+A.nx*q*off,z=A.z+A.nz*q*off,U=urban(x,z);if(U<.24||h2(id,4,9)>U*1.9-.1-(r?0:-.2))continue;
        ground(x,z);if(G.i<0||EI[G.i]!==e.i||G.riv<16||water(x,z)>-1e8||Math.hypot(x-CIT.x,z-CIT.z)<CIT.r+20)continue;let bad=false;for(const a of[-1,1])for(const b of[-1,1]){ground(x+A.nx*a*(d/2+.5)+TX[i]*b*w/2,z+A.nz*a*(d/2+.5)+TZ[i]*b*w/2);if(G.i>=0&&G.d<2.6)bad=true}if(bad||A.dn<2&&r===0)continue;
        for(const v of seen)if((v[0]-x)**2+(v[1]-z)**2<((v[2]+Math.hypot(w,d))*.43)**2){bad=true;break}if(bad)continue;const c=-q*A.nz,s=-q*A.nx;if(house(B,cl,x,z,w,d,c,s,U,id))seen.push([x,z,Math.hypot(w,d)])}
    }
    /* junction pads */
    for(const n of N)if(n.e.length>1&&inT(n.x,n.z)){const o=RD.p.length/3,r=n.hw*1.12,h0=ground(n.x,n.z);RD.p.push(n.x,Math.max(h0,G.deck)+.045,n.z);RD.n.push(0,1,0);const cd=CITY?600:0;RD.a.push(0,0,n.hw+cd,-20);for(let k=0;k<=18;k++){const a=k/18*6.28319,x=n.x+Math.cos(a)*r,z=n.z+Math.sin(a)*r;const h=ground(x,z);RD.p.push(x,Math.max(h,G.deck)+.045,z);RD.n.push(0,1,0);RD.a.push(0,0,n.hw+cd,-20);if(k)RD.i.push(o,o+k+1,o+k)}}
    /* towns: mosque and name board */
    if(CITY)cityTileOf({tx,tz,T,X,Z,B,BN,BF,DT,RD,RL,cl,FS,tr,lamps,signs,park,wires,list,inT,pr,names,sp,RS_});else for(const t of towns){if(Math.abs(t[1]-X-T/2)<T+400&&Math.abs(t[2]-Z-T/2)<T+400){for(let k=0;k<26;k++){const a=k*2.4,r=30+k*7,x=t[1]+Math.cos(a)*r,z=t[2]+Math.sin(a)*r;ground(x,z);if(G.i>=0&&G.d>13&&G.riv>26&&water(x,z)<-1e8&&Math.abs(base(x+8,z)-base(x-8,z))+Math.abs(base(x,z+8)-base(x,z-8))<4){if(inT(x,z)){const i=G.i,s=TX[i],c=TZ[i];for(let q=cl.length-1;q>=0;q--)if(cl[q][8]===0&&Math.hypot(cl[q][0]-x,cl[q][2]-z)<19){const h=cl[q];cl.splice(q,1);h.dead=1;cut(B,h[0],h[2],Math.hypot(h[3],h[5])+.4)}mosque(B,cl,x,z,c,s,h2(k,t[1]|0,3))}break}}}}
    if(CIT.x>=X-60&&CIT.x<X+T+60&&CIT.z>=Z-60&&CIT.z<Z+T+60){for(let k=0;k<30;k++){const a=k/30*6.28319,r=CIT.r-10,x=CIT.x+Math.cos(a)*r,z=CIT.z+Math.sin(a)*r/1.1;if(!inT(x,z))continue;const c=Math.sin(a),s=Math.cos(a),h=6+h2(k,1,4)*2.6,y=ground(x,z);box(B,x,y-2.5,z,7.6,h+2.5,6,c,s,.31,11,3,2,1);box(B,x+s*2.9,y+h,z+c*2.9,7.6,.8,.3,c,s,.31,3,1,1,3);cl.push([x,y+h/2,z,3.8,h/2,3,c,s,0])}
      for(let k=0;k<9;k++){const a=k*2.4,r=4+k*2.1,x=CIT.x+Math.cos(a)*r,z=CIT.z+Math.sin(a)*r;if(inT(x,z)&&k!==4){const y=ground(x,z);box(B,x,y-.5,z,6,4.6+h2(k,2,4)*2,5.5,Math.cos(k),Math.sin(k),.33,11,2,1,1)}}}
    /* welcome boards where the road enters a town */
    for(const i of list){const e=E[EI[i]];if(e.k<2)continue;const a=townAt(R[i*4],R[i*4+1]),b=townAt(R[i*4+4],R[i*4+5]);if(!a!==!b){const t=(a||b).t;let f=b?1:-1,tx_=t[0];if(e.one&&f<0){f=1;if(e.k===4&&t[3]===3)tx_='>'+CITY.boards[R[i*4+1]>0?'s':'n'].join(' - ');else continue}const x=R[i*4]-TZ[i]*(e.hw+3)*f,z=R[i*4+1]+TX[i]*(e.hw+3)*f,y=ground(x,z);if(G.d>1.5){signs.push([x,y,z,Math.atan2(-TX[i]*f,-TZ[i]*f),tx_,0]);cl.push([x,y+1.5,z,1.2,1.6,.12,-TZ[i],-TX[i],2])}}}
    /* trees from the real forest map */
    const st=12.8,n=T/st|0;
    for(let j=0;j<n;j++)for(let i=0;i<n;i++){const id=h2(tx*n+i,tz*n+j,7)*1e6|0,x=X+(i+.1+h2(id,1,2)*.8)*st,z=Z+(j+.1+h2(id,2,2)*.8)*st,tf=cover(x,z,0),cr=cover(x,z,2),U=urban(x,z),p=h2(id,3,2),cl2=noise(x/90,z/90,11);let k=null;const y=ground(x,z);if(G.d<4.5||G.riv<2||CITY&&(U>.5||G.riv>14&&p>tf*.8+.012+(cl2>.3?.05:0)||busy(x,z)||inG(x,z)))continue;const rv=G.riv,rdD=G.i>=0?G.d:99;
      if(p<tf*1.25+.02+(cl2>.25?.05:0))k=y>225?'pine':h2(id,4,2)<.8?'oak':'pine';else if(rv<22&&p<.5)k=h2(id,4,2)<.6?'poplar':'bush';else if(U>.25&&p<.16)k=h2(id,4,2)<.4?'poplar':h2(id,4,2)<.8?'oak':'pine';else if(rdD<14&&rdD>6&&U<.4&&noise(x/170,z/170,12)>.25&&p<.8)k='poplar';else if(p>.86-(cr>.5?-.08:0)*1)k=h2(id,5,2)<.6?'bush':'rock';
      if(!k||water(x,z)>-1e8)continue;if(U>.2||Math.hypot(x-CIT.x,z-CIT.z)<CIT.r+12){let bad=Math.hypot(x-CIT.x,z-CIT.z)<CIT.r+12;for(const v of cl)if(v[8]===0&&Math.hypot(v[0]-x,v[2]-z)<Math.hypot(v[3],v[5])+1.6){bad=true;break}if(bad)continue}
      const sc=(k==='rock'?.35+h2(id,6,2)**2*1.6:k==='bush'?.6+h2(id,6,2)*.7:.75+h2(id,6,2)*.75)*(k==='poplar'?.85:1);tr[k].push(x-X,y-.12*sc,z-Z,sc,h2(id,7,2)*6.283);if(k!=='bush'&&(k!=='rock'||sc>.9))cl.push([x,y+1.5,z,k==='rock'?sc*.9:.24*sc,k==='rock'?sc*.7:2,k==='rock'?sc*.9:.24*sc,1,0,k==='rock'?3:4])}
    /* rivers */
    const rs=new Set();for(let z=Z+32;z<Z+T;z+=64)for(let x=X+32;x<X+T;x+=64){const c=cell(x,z);if(c>=0)for(let q=VI.s[c];q<VI.s[c+1];q++)rs.add(VI.L[q])}
    for(const i of rs){if(!inT(RV[i*3],RV[i*3+1]))continue;const f=j=>{const a=j>0&&RE[j-1]?j-1:j,b=RE[j]?j+1:j,x=RV[b*3]-RV[a*3],z=RV[b*3+1]-RV[a*3+1],l=Math.hypot(x,z)||1,w=RW[j]+3;return[[RV[j*3]-z/l*w,RV[j*3+2],RV[j*3+1]+x/l*w],[RV[j*3]+z/l*w,RV[j*3+2],RV[j*3+1]-x/l*w]]},A=f(i),B_=f(i+1);quad(WT,A[0],B_[0],B_[1],A[1],0,1,0,[[0],[0],[0],[0]])}
    /* money on the road */
    for(const i of list){const e=E[EI[i]],g=Math.floor(RS[i]/230);if(e.len>120&&Math.floor((RS[i+1])/230)!==g&&h2(e.i,g,21)<.75){const lane=(h2(e.i,g,22)<.5?-1:1)*(e.k===4&&h2(e.i,g,23)<.5?5.6:2.1);for(let k=0;k<5&&i+k<e.o+e.n-1;k++){const j=i+k,x=R[j*4]-TZ[j]*lane,z=R[j*4+1]+TX[j]*lane,s=surface(x,z,1e4);coins.push(x,s.h+.75,z)}}}
    /* the small things are kept in four quarters so that only the nearest are drawn */
    const split=m=>{if(!m)return m;const Q_=[[],[],[],[]];for(let k=0;k<m.i.length;k+=3){const v=m.i[k]*3;Q_[(m.p[v]>T/2?1:0)+(m.p[v+2]>T/2?2:0)].push(m.i[k],m.i[k+1],m.i[k+2])}m.q=Q_.map(q=>q.length);let o=0;for(const q of Q_){m.i.set(q,o);o+=q.length}return m};
    const pk=m=>{const P=new Float32Array(m.p);for(let i=0;i<P.length;i+=3){P[i]-=X;P[i+2]-=Z}return m.i.length?{p:P,n:new Float32Array(m.n),a:new Float32Array(m.a),i:new Uint32Array(m.i),w:m.w}:null};
    for(const k of kinds)tr[k]=new Float32Array(tr[k]);
    /* the same solid things for people on foot: [x,z,half x,half z,c,s,bottom,top]; c = 2 means round */
    for(const k of cl){if(k.own||k.dead)continue;const rd=k[8]>2||k[8]===2&&k[3]<.4;FS.push(k[0],k[2],rd?Math.max(k[3],.1):k[3],rd?0:k[8]===2?k[5]:k[5],rd?2:k[6],rd?0:k[7],k[1]-k[4],k[1]+k[4])}
    return{tx,tz,X,Z,d:CITY?null:split(pk(DT)),park:new Float32Array(park),pw:new Float32Array(wires),b:CITY?null:pk(B),...(CITY?{c0:pk2(B,X,Z,T),d0:pk2(DT,X,Z,T,1),f0:pk2(BF,X,Z,T),names,sp:new Float32Array(sp)}:{}),r:pk(RD),rs:new Float32Array(RS_),w:pk(WT),l:pk(RL),tr,cl,fs:new Float32Array(FS),lamps:new Float32Array(lamps),poles:new Float32Array(poles),signs,coins}}

  /* ── towns at full size: every plot comes from the town's own list ── */
  const walk=e=>e.one||e.hw>3.9?2.3:e.hw>2.7?1:.35,poly=p=>{const b=[1e9,1e9,-1e9,-1e9];for(const[x,z]of p){b[0]=Math.min(b[0],x);b[1]=Math.min(b[1],z);b[2]=Math.max(b[2],x);b[3]=Math.max(b[3],z)}return{p,b}};
  const ORCH=CITY?CITY.orch.map(poly):[],PARK=CITY?CITY.parks.map(q=>poly(q[1])):[],PITCH=CITY?CITY.pitch.map(q=>poly(q[1])):[],busy=(x,z)=>ORCH.some(q=>inP(q,x,z))||PARK.some(q=>inP(q,x,z))||PITCH.some(q=>inP(q,x,z)),HT=new Map();
  if(CITY)D.houses.forEach((h,i)=>{const k=Math.floor(h[0]/256)+'_'+Math.floor(h[1]/256);HT.has(k)?HT.get(k).push(i):HT.set(k,[i])});
  const GB=CITY&&CITY.green,inG=(x,z)=>!!GB&&x>GB[0]&&x<GB[2]&&z>GB[1]&&z<GB[3],TRM=new Map();if(GB)for(let i=0;i<CITY.trees.length;i+=3){const k=Math.floor(CITY.trees[i]/256)+'_'+Math.floor(CITY.trees[i+1]/256);TRM.has(k)?TRM.get(k).push(i):TRM.set(k,[i])}
  const HB=CITY?makeHomes({ground,G,h2,clamp,lerp,inG}):null;
  /* a straight bar between two points */
  function bar(m,a,b,r,at){if(m.v2)return HB.bar(m,a,b,r,at);const d=[b[0]-a[0],b[1]-a[1],b[2]-a[2]],l=Math.hypot(...d)||1;d[0]/=l;d[1]/=l;d[2]/=l;const u=Math.abs(d[1])>.9?[1,0,0]:[-d[2],0,d[0]],k=u[0]*d[0]+u[1]*d[1]+u[2]*d[2];for(let i=0;i<3;i++)u[i]-=d[i]*k;const n=Math.hypot(...u);for(let i=0;i<3;i++)u[i]/=n;const v=[d[1]*u[2]-d[2]*u[1],d[2]*u[0]-d[0]*u[2],d[0]*u[1]-d[1]*u[0]],P=(e,p,q)=>[e[0]+(u[0]*p+v[0]*q)*r,e[1]+(u[1]*p+v[1]*q)*r,e[2]+(u[2]*p+v[2]*q)*r];
    for(const[p,q,s,t,nx]of[[1,-1,1,1,u],[1,1,-1,1,v],[-1,1,-1,-1,u.map(q=>-q)],[-1,-1,1,-1,v.map(q=>-q)]])quad(m,P(a,p,q),P(a,s,t),P(b,s,t),P(b,p,q),...nx,[at,at,at,at])}
  /* the town's own meshes: small whole numbers, 160 to the metre, counted from the middle of the tile, in four quarters */
  const pk2=(m,X,Z,T,sp)=>{const n=m.p.length/3;if(!n)return null;let lo=1e9;for(let i=1;i<m.p.length;i+=3)lo=Math.min(lo,m.p[i]);lo=Math.floor(lo);const P=new Int16Array(n*4),N=new Int8Array(n*4);for(let i=0;i<n;i++){P[i*4]=Math.round((m.p[i*3]-X-T/2)*160);P[i*4+1]=Math.round((m.p[i*3+1]-lo-100)*160);P[i*4+2]=Math.round((m.p[i*3+2]-Z-T/2)*160);N[i*4]=m.n[i*3]*127;N[i*4+1]=m.n[i*3+1]*127;N[i*4+2]=m.n[i*3+2]*127}
    let I=m.I;if(sp){I=[[],[],[],[]];const a=m.I[0];for(let k=0;k<a.length;k+=3){const v=a[k]*3;I[(m.p[v]>X+T/2?1:0)+(m.p[v+2]>Z+T/2?2:0)].push(a[k],a[k+1],a[k+2])}}const L=I.reduce((s,a)=>s+a.length,0),i=n>65535?new Uint32Array(L):new Uint16Array(L),y=[];let o=0;for(const a of I){i.set(a,o);o+=a.length;let l=1e9,h=-1e9;for(const v of a){const q=m.p[v*3+1];if(q<l)l=q;if(q>h)h=q}y.push(l,h)}return{p:P,n:N,u:new Float32Array(m.u),c:new Uint8Array(m.c),x:new Uint8Array(m.x),i,q:I.map(a=>a.length),y,lo}};
  const homesOf=(tx,tz,T,o)=>{for(const i of HT.get(tx+'_'+tz)||[]){const h=D.houses[i],q=(h[0]>tx*T+T/2?1:0)+(h[1]>tz*T+T/2?2:0);o.B.i=o.B.I[q];o.BF.i=o.BF.I[q];HB.home(h,i,o)}};
  /* what only matters from close by: walls with their openings, and the list of loose things */
  function near2(tx,tz,T){const X=tx*T,Z=tz*T,o={B:HB.mesh2(),BF:HB.mesh2(),X,Z,pr:[],cl:[],FS:[],park:[],names:[],sp:[],tr:{oak:[],poplar:[],bush:[]}};homesOf(tx,tz,T,o);return{tx,tz,n0:pk2(o.B,X,Z,T),pr:new Float32Array(o.pr)}}
  function cityTileOf(o){const{tx,tz,T,X,Z,B,BN,BF,DT,RD,RL,cl,tr,lamps,park,wires,list,inT}=o,oh={...o,B:BN};homesOf(tx,tz,T,oh);
    /* trees where the picture shows them */
    for(const i of TRM.get(tx+'_'+tz)||[]){const x=CITY.trees[i]+h2(i,1,9)*.8-.4,z=CITY.trees[i+1]+h2(i,2,9)*.8-.4,s=CITY.trees[i+2]/100,q=h2(i,3,9);if(!inT(x,z)||PITCH.some(p=>inP(p,x,z)))continue;const y=ground(x,z);if(G.d<1||G.riv<1.5||water(x,z)>-1e8)continue;const k=s<.6&&q<.75?'bush':q<.66?'oak':q<.9?'poplar':'pine',sc=k==='bush'?.6+s*.75:k==='oak'?.28+s*.42:k==='poplar'?.3+s*.36:.3+s*.42;tr[k].push(x-X,y-.06,z-Z,sc,h2(i,4,9)*6.283);if(k!=='bush')cl.push([x,y+1.2,z,.2*sc+.04,1.5,.2*sc+.04,1,0,4])}
    /* lawns: small squares laid over the ground inside the outline */
    const lawn=(q,st,kd,al)=>{const c=Math.cos(al),s=Math.sin(al),mx=(q.b[0]+q.b[2])/2,mz=(q.b[1]+q.b[3])/2,r=Math.ceil(Math.hypot(q.b[2]-q.b[0],q.b[3]-q.b[1])/2/st);for(let j=-r;j<r;j++)for(let i=-r;i<r;i++){const u=(i+.5)*st,v=(j+.5)*st,x=mx+c*u-s*v,z=mz+s*u+c*v;if(!inT(x,z)||!inP(q,x,z))continue;const P=(a,b)=>{const px=mx+c*a-s*b,pz=mz+s*a+c*b;return[px,ground(px,pz)+.07,pz]},A=P(u-st/2,v+st/2),B_=P(u+st/2,v+st/2),C_=P(u+st/2,v-st/2),D_=P(u-st/2,v-st/2);quad(B,A,B_,C_,D_,0,1,0,[[u-st/2,v+st/2,.5,kd],[u+st/2,v+st/2,.5,kd],[u+st/2,v-st/2,.5,kd],[u-st/2,v-st/2,.5,kd]])}};
    PARK.forEach((q,n)=>{if(q.b[2]<X||q.b[0]>X+T||q.b[3]<Z||q.b[1]>Z+T)return;lawn(q,3,23,0);for(let z=q.b[1]+3;z<q.b[3];z+=6.5)for(let x=q.b[0]+3;x<q.b[2];x+=6.5){const id=(x*13+z*7)|0,a=x+h2(id,1,8)*3,b=z+h2(id,2,8)*3;if(!inT(a,b)||!inP(q,a,b)||h2(id,3,8)<.42)continue;let pd=99;for(const p of CITY.paths)for(let k=0;k<p.length-1;k++)pd=Math.min(pd,segD(a,b,p[k],p[k+1]));if(pd<2.6)continue;const kd=h2(id,4,8),y=ground(a,b),k=kd<.35?'oak':kd<.6?'poplar':kd<.75?'pine':'bush',sc=k==='bush'?.7:.6+h2(id,5,8)*.4;tr[k].push(a-X,y-.05,b-Z,sc,kd*40);if(k!=='bush')cl.push([a,y+1.5,b,.2,2,.2,1,0,4])}
      /* low fence with a gap at the corners */
      for(let i=0;i<q.p.length;i++){const a=q.p[i],b=q.p[(i+1)%q.p.length],l=Math.hypot(b[0]-a[0],b[1]-a[1]),n=Math.floor((l-4)/2.4);for(let k=0;k<=n;k++){const t=(2+k*2.4)/l,x=a[0]+(b[0]-a[0])*t,z=a[1]+(b[1]-a[1])*t;if(!inT(x,z)||l<6)continue;const y=ground(x,z);if(G.d<1)continue;box(DT,x,y-.2,z,.07,1.15,.07,1,0,.5,25,1,1);if(k<n){const u=(2+(k+1)*2.4)/l,X2=a[0]+(b[0]-a[0])*u,Z2=a[1]+(b[1]-a[1])*u,y2=ground(X2,Z2);for(const h of[.45,.9])bar(DT,[x,y+h,z],[X2,y2+h,Z2],.022,[0,0,.5,25])}}}});
    for(const p of CITY.paths)for(let k=0;k<p.length-1;k++){const a=p[k],b=p[k+1],l=Math.hypot(b[0]-a[0],b[1]-a[1]),n=Math.max(1,Math.round(l/3)),nx=-(b[1]-a[1])/l*1.1,nz=(b[0]-a[0])/l*1.1;if(!inT(a[0],a[1])||l<.2)continue;for(let q=0;q<n;q++){const P=(t,s)=>{const x=a[0]+(b[0]-a[0])*t+nx*s,z=a[1]+(b[1]-a[1])*t+nz*s;return[x,ground(x,z)+.11,z]},u=q/n,v=(q+1)/n;quad(B,P(u,1),P(v,1),P(v,-1),P(u,-1),0,1,0,[[u*l,2.2,.4,20],[v*l,2.2,.4,20],[v*l,0,.4,20],[u*l,0,.4,20]])}
      if(l>9){const x=(a[0]+b[0])/2+nx*1.5,z=(a[1]+b[1])/2+nz*1.5,L=Math.hypot(nx,nz);bench(DT,x,ground(x,z),z,nz/L,nx/L);lamps.push(a[0]+nx*1.4,ground(a[0]+nx*1.4,a[1]+nz*1.4),a[1]+nz*1.4,Math.atan2(-nx,-nz))}}
    PITCH.forEach((q,n)=>{if(q.b[2]<X||q.b[0]>X+T||q.b[3]<Z||q.b[1]>Z+T)return;const p=q.p;let a=p[0],b=p[1],c=p[2];const l1=Math.hypot(b[0]-a[0],b[1]-a[1]),l2=Math.hypot(c[0]-b[0],c[1]-b[1]),al=l1>l2?Math.atan2(b[1]-a[1],b[0]-a[0]):Math.atan2(c[1]-b[1],c[0]-b[0]),L=Math.max(l1,l2)/2-3,Wd=Math.min(l1,l2)/2-3,mx=(q.b[0]+q.b[2])/2,mz=(q.b[1]+q.b[3])/2,cs=Math.cos(al),sn=Math.sin(al),at=(u,v)=>[mx+cs*u-sn*v,mz+sn*u+cs*v];lawn(q,5,24,al);
      const ln=(u0,v0,u1,v1)=>{const l=Math.hypot(u1-u0,v1-v0),n=Math.ceil(l/5),nu=-(v1-v0)/l*.07,nv=(u1-u0)/l*.07;for(let i=0;i<n;i++){const f=(t,s)=>{const[x,z]=at(u0+(u1-u0)*t+nu*s,v0+(v1-v0)*t+nv*s);return[x,ground(x,z)+.1,z]},c0=at((u0+u1)/2,(v0+v1)/2);if(!inT(mx,mz))return;quad(DT,f(i/n,1),f((i+1)/n,1),f((i+1)/n,-1),f(i/n,-1),0,1,0,[[0,0,.5,26],[0,0,.5,26],[0,0,.5,26],[0,0,.5,26]])}};
      ln(-L,-Wd,L,-Wd);ln(-L,Wd,L,Wd);ln(-L,-Wd,-L,Wd);ln(L,-Wd,L,Wd);ln(0,-Wd,0,Wd);const R0=Math.min(9.15,Wd*.35);for(let k=0;k<20;k++)ln(Math.cos(k*.31416)*R0,Math.sin(k*.31416)*R0,Math.cos((k+1)*.31416)*R0,Math.sin((k+1)*.31416)*R0);
      for(const e of[-1,1]){const bw=Math.min(20,Wd*.7),bd=Math.min(16,L*.35);ln(e*L,-bw,e*(L-bd),-bw);ln(e*(L-bd),-bw,e*(L-bd),bw);ln(e*(L-bd),bw,e*L,bw);if(inT(mx,mz)){const g=v=>{const[x,z]=at(e*L,v),y=ground(x,z);return[x,y,z]},P=g(-3.66),Q_=g(3.66);bar(DT,P,[P[0],P[1]+2.44,P[2]],.06,[0,0,.5,26]);bar(DT,Q_,[Q_[0],Q_[1]+2.44,Q_[2]],.06,[0,0,.5,26]);bar(DT,[P[0],P[1]+2.44,P[2]],[Q_[0],Q_[1]+2.44,Q_[2]],.06,[0,0,.5,26]);cl.push([P[0],P[1]+1.2,P[2],.08,1.2,.08,1,0,4],[Q_[0],Q_[1]+1.2,Q_[2],.08,1.2,.08,1,0,4]);
          const bk=v=>{const[x,z]=at(e*(L+1.8),v);return[x,ground(x,z),z]},P2=bk(-3.66),Q2=bk(3.66);const net=(a,b,c,d,w,h)=>{const at_=[[0,0,.5,27],[w,0,.5,27],[w,h,.5,27],[0,h,.5,27]];quad(DT,a,b,c,d,0,.7,.7,at_);quad(DT,b,a,d,c,0,.7,.7,at_)},up=(p,h)=>[p[0],p[1]+h,p[2]];net(P2,Q2,up(Q_,2.44),up(P,2.44),7.3,3);net(P,P2,P2,up(P,2.44),1.8,2.4);net(Q_,Q2,Q2,up(Q_,2.44),1.8,2.4)}}
      if(inT(mx,mz)&&L>30){/* floodlights and a small stand */for(const[u,v]of[[-L*.6,-Wd-4],[L*.6,-Wd-4],[-L*.6,Wd+4],[L*.6,Wd+4]]){const[x,z]=at(u,v),y=ground(x,z);if(G.d<1.5)continue;lathe(DT,x,y-.3,z,[[.2,0],[.11,13]],.5,25,8);const s=v>0?-1:1;box(DT,x-sn*.2*s,y+12.4,z+cs*.2*s,2.6,1.2,.3,cs,-sn,.5,28,4,2,25);cl.push([x,y+5,z,.2,5,.2,1,0,4])}}});
    /* the town garage */
    for(const[n,x,z]of CITY.parking){if(!inT(x,z)||!n)continue;const r=nearestRoad(x,z),al=Math.atan2(TZ[r.i],TX[r.i]),c=Math.cos(al),s=Math.sin(al),at=(u,v)=>[x+c*u-s*v,z+s*u+c*v];
      for(let j=-3;j<3;j++)for(let i=-3;i<3;i++){const P=(u,v)=>{const[a,b]=at(u*4.6,v*4.2);return[a,ground(a,b)+.06,b]};quad(B,P(i,j+1),P(i+1,j+1),P(i+1,j),P(i,j),0,1,0,[[i*4.6,j*4.2+4.2,.3,29],[i*4.6+4.6,j*4.2+4.2,.3,29],[i*4.6+4.6,j*4.2,.3,29],[i*4.6,j*4.2,.3,29]])}
      const y=ground(x,z);for(const u of[-9,-3,3,9])for(const v of[-7.5,-12]){const[a,b]=at(u,v);bar(DT,[a,ground(a,b)-.2,b],[a,y+3.1,b],.06,[0,0,.5,25]);cl.push([a,y+1.5,b,.08,1.5,.08,1,0,4])}{const[a,b]=at(0,-9.7);box(B,a,y+3.1,b,20,.16,5.6,c,-s,.4,18,20,1,18)}
      for(let k=0;k<6;k++){const[a,b]=at(-8+k*3.2,-9.7);if(k%4!==3)park.push(a,ground(a,b),b,Math.atan2(-s,c)+(k%2)*Math.PI,1)}for(let k=0;k<4;k++){const[a,b]=at(-7+k*4.4,5);park.push(a,ground(a,b),b,Math.atan2(-s,c),k%2)}o.signs.push([...(p=>[p[0],ground(p[0],p[1]),p[1]])(at(11,-6)),Math.atan2(-s,c),'='+n,0])}
    for(const[x,z]of CITY.mosque)if(inT(x,z)){const r=nearestRoad(x,z);mosque(B,cl,x,z,TZ[r.i],TX[r.i],.4)}
    for(let[x,z]of CITY.art)if(inT(x,z)){let y=ground(x,z);if(G.d<3){const r=nearestRoad(x,z),nx=-TZ[r.i],nz=TX[r.i],q=(x-R[r.i*4])*nx+(z-R[r.i*4+1])*nz<0?-1:1,o=(r.e.hw+4)*q;x=R[r.i*4]+nx*o;z=R[r.i*4+1]+nz*o;y=ground(x,z)}box(B,x,y-.3,z,3.4,.6,3.4,1,0,.3,20,2,1,20);box(B,x,y+.3,z,2.2,.5,2.2,1,0,.3,26,1,1,26);lathe(B,x,y+.8,z,[[.62,0],[.5,.3],[.42,3.6],[.62,3.9],[.62,4.1],[.05,4.2]],.3,26,16);lathe(B,x,y+4.9,z,[[.05,-.75],[.5,-.55],[.75,0],[.5,.55],[.05,.75]],.3,30,18);cl.push([x,y+1,z,1.7,1.3,1.7,1,0,0])}
    /* zebra crossings where they really are */
    for(const[ei,s]of CITY.cross){const e=E[ei],q={};along(e,s,q);if(!inT(q.x,q.z))continue;const nx=-q.tz,nz=q.tx,K=RD.p.length/3,U=[-1,-.5,0,.5,1];for(const[ds,dn]of[[-1.5,-3.55],[1.5,-.85]])for(const u of U){const x=q.x+q.tx*ds+nx*u*(e.hw-.2),z=q.z+q.tz*ds+nz*u*(e.hw-.2),sf=surface(x,z,1e4).h;RD.p.push(x,sf+.022,z);RD.n.push(0,1,0);RD.a.push(u*e.hw,s+ds,e.hw+100,dn);o.RS_.push(0)}for(let k=0;k<4;k++)RD.i.push(K+k,K+k+1,K+k+5,K+k+1,K+k+6,K+k+5)}
    /* orchards: rows of young trees */
    for(const q of ORCH){if(q.b[2]<X||q.b[0]>X+T||q.b[3]<Z||q.b[1]>Z+T)continue;const st=7.6;for(let z=Math.ceil(Math.max(q.b[1],Z)/st)*st;z<Math.min(q.b[3],Z+T);z+=st)for(let x=Math.ceil(Math.max(q.b[0],X)/st)*st;x<Math.min(q.b[2],X+T);x+=st){const id=(x*31+z*17)|0,a=x+h2(id,1,6)*1.3,b=z+h2(id,2,6)*1.3;if(!inT(a,b)||!inP(q,a,b)||h2(id,3,6)<.1||inG(a,b))continue;const y=ground(a,b);if(G.d<2.5||G.riv<2.5)continue;const sc=.42+h2(id,4,6)*.2;tr.oak.push(a-X,y-.06,b-Z,sc,h2(id,5,6)*6.283);cl.push([a,y+1,b,.12,1.4,.12,1,0,4])}}
    /* water basins get a rim */
    for(const l of lakes){const[p0,p1]=l.r[0];if(!inT(p0,p1))continue;for(let i=0;i<l.r.length;i++){const a=l.r[i],b=l.r[(i+1)%l.r.length],L=Math.hypot(b[0]-a[0],b[1]-a[1]),x=(a[0]+b[0])/2,z=(a[1]+b[1])/2,c=(b[0]-a[0])/L,s=-(b[1]-a[1])/L,g=Math.min(ground(a[0],a[1]),ground(b[0],b[1]));if(L<.3)continue;box(B,x,g-.4,z,L+.3,l.h+.25-g+.4,.35,c,s,.5,19,1,1,19);cl.push([x,(g+l.h)/2,z,L/2+.15,(l.h-g)/2+.3,.2,c,s,0])}}
    /* trees and flowers between the two carriageways */
    for(const i of list){const e=E[EI[i]];if(!e.one||e.len<20||urban(R[i*4],R[i*4+1])<.42)continue;if(Math.floor(RS[i]/11)===Math.floor(RS[i+1]/11)||RS[i]<9||e.len-RS[i]<12)continue;const o_=e.hw+1.55,x=R[i*4]+TZ[i]*o_,z=R[i*4+1]-TX[i]*o_,y=ground(x,z);if(G.d<1)continue;const k=Math.floor(RS[i]/11)%3===0?'poplar':'bush';tr[k].push(x-X,y+.1,z-Z,k==='bush'?.75:.55,i);if(k!=='bush')cl.push([x,y+1.5,z,.14,2,.14,1,0,4])}
    /* cars left at the kerb */
    for(const i of list){const e=E[EI[i]];if(e.k!==2||e.hw<2.75||urban(R[i*4],R[i*4+1])<.42)continue;const g=Math.floor(RS[i]/19);if(g===Math.floor(RS[i+1]/19)||h2(e.i,g,51)>.34||RS[i]<10||e.len-RS[i]<10)continue;const q=h2(e.i,g,52)<.5?-1:1,o_=(e.hw-.05)*q,x=R[i*4]-TZ[i]*o_,z=R[i*4+1]+TX[i]*o_;park.push(x,surface(x,z,1e4).h,z,Math.atan2(-TX[i]*q,-TZ[i]*q),0)}
    /* power line on steel towers */
    CITY.pylons.forEach(([x,z],n)=>{const w=CITY.wires.find(w=>w[0]===n||w[1]===n);let dx=1,dz=0;if(w){const q=CITY.pylons[w[0]===n?w[1]:w[0]],l=Math.hypot(q[0]-x,q[1]-z);dx=(q[0]-x)/l;dz=(q[1]-z)/l}const nx=-dz,nz=dx,y=ground(x,z),at=(u,h,v)=>[x+nx*u+dx*v,y+h,z+nz*u+dz*v],H=27;
      if(inT(x,z)){const st=[.62,.65,.68],W=h=>lerp(2.7,.55,Math.min(1,h/20)),hs=[0,4.6,8.8,12.6,16,19,22,H];for(let k=0;k<hs.length-1;k++){const a=hs[k],b=hs[k+1],p=W(a),q=W(b),C4=[[1,1],[1,-1],[-1,-1],[-1,1]];C4.forEach(([u,v],i)=>{const[s,t]=C4[(i+1)%4];bar(RL,at(u*p,a-(k?0:.5),v*p),at(u*q,b,v*q),.075,st);bar(RL,at(u*p,a,v*p),at(s*q,b,t*q),.04,st);bar(RL,at(u*q,b,v*q),at(s*q,b,t*q),.035,st)})}for(const[h,l]of[[19,4.6],[22.5,3.9],[26,3.2]])for(const q of[-1,1]){bar(RL,at(q*.5,h,0),at(q*l,h+.1,0),.06,st);bar(RL,at(q*.5,h+1.1,0),at(q*l,h+.1,0),.045,st);bar(RL,at(q*l,h+.1,0),at(q*l,h-1.3,0),.07,[.3,.16,.1])}cl.push([x,y+3,z,2.4,3.5,2.4,Math.cos(Math.atan2(-dz,dx)),Math.sin(Math.atan2(-dz,dx)),0]);
        for(const e of CITY.wires)if(e[0]===n){const[x2,z2]=CITY.pylons[e[1]],l=Math.hypot(x2-x,z2-z),ax=-(z2-z)/l,az=(x2-x)/l,y2=ground(x2,z2);for(const[h,r]of[[17.8,4.6],[21.3,3.9],[24.8,3.2]])for(const q of[-1,1]){let p=null;for(let k=0;k<=10;k++){const t=k/10,c=[x+(x2-x)*t+ax*q*r,y+(y2-y)*t+h-4*t*(1-t)*l*.022,z+(z2-z)*t+az*q*r];if(p)wires.push(...p,...c);p=c}}}}});
  }
  const segD=(x,z,a,b)=>{const dx=b[0]-a[0],dz=b[1]-a[1],t=clamp(((x-a[0])*dx+(z-a[1])*dz)/(dx*dx+dz*dz||1),0,1);return Math.hypot(a[0]+dx*t-x,a[1]+dz*t-z)};
  function bench(m,x,y,z,c,s){box(m,x,y+.42,z,1.6,.06,.45,c,s,.5,17,1,1,17);box(m,x+s*-.22,y+.5,z+c*-.22,1.6,.4,.05,c,s,.5,17,1,1,17);for(const a of[-.65,.65])box(m,x+c*a,y,z-s*a,.07,.44,.4,c,s,.5,25,1,1,0)}
  const FH=3.15;
  /* one plot: walls and gate, the house, and the small things that make it a home */
  function plot(h,id,o){const[x,z,t,pw,pd,w,d,dz,fl,kind,dx=0]=h,{B,DT,cl,FS,tr,X,Z}=o,so=(p,ww,dd,y0,y1)=>FS.push(p[0],p[p.length-1],ww/2,dd/2,c,s,y0,y1),own=a=>{a.own=1;return a},c=Math.cos(t),s=-Math.sin(t),q=(id*37%997)/997,r=k=>h2(id,k,61),L=(a,b)=>[x+c*a+s*b,z-s*a+c*b];
    const hx=x+s*dz+c*dx,hz=z+c*dz-s*dx;let lo=1e9,hi=-1e9;for(const a of[-1,0,1])for(const b of[-1,1]){const g=ground(hx+c*a*w/2+s*b*d/2,hz-s*a*w/2+c*b*d/2);lo=Math.min(lo,g);hi=Math.max(hi,g)}
    const y=hi+(kind===1?.12:.25+r(80)*.4),shop=kind===1,H=fl*FH,bay=shop?Math.max(1,Math.round(w/3.7)):Math.max(2,Math.round(w/(kind===2?3.2:3.4))),f=d/2,P=(a,b,e)=>{const p=[hx+c*a+s*b,y+e,hz-s*a+c*b];return p},row=pw>0,side=row&&pw-w>.8,kf=shop?.5:0,wall=(a0,b0,a1,b1,k,n)=>{const l=Math.hypot(a1-a0,b1-b0),nx=(b1-b0)/l,nz=-(a1-a0)/l;quad(B,P(a0,b0,0),P(a1,b1,0),P(a1,b1,H),P(a0,b0,H),c*-nx+s*-nz,0,-s*-nx+c*-nz,[[0,0,q,k],[n,0,q,k],[n,fl,q,k],[0,fl,q,k]])};
    const X2=w/2;wall(-X2,f,X2,f,kf,bay);const nb=Math.max(1,Math.round(d/3.6));wall(X2,-f,-X2,-f,0,bay);wall(X2,f,X2,-f,row&&pw/2-dx-w/2<1?3:0,nb);wall(-X2,-f,-X2,f,row&&pw/2+dx-w/2<1?3:0,nb);
    quad(B,P(-X2,f,H),P(X2,f,H),P(X2,-f,H),P(-X2,-f,H),0,1,0,[[0,0,q,1],[w,0,q,1],[w,d,q,1],[0,d,q,1]]);
    box(B,hx,lo-.4,hz,w+.06,y-lo+.4,d+.06,c,s,q,19,1,1,0);
    /* parapet */
    const ph=.55+r(1)*.45,T_=.17,rim=(a,b,ww,dd)=>{const p=P(a,b,0);box(B,p[0],y+H,p[2],ww,ph,dd,c,s,q,3,1,1,3);so(p,ww,dd,y+H,y+H+ph)};rim(0,f-T_/2,w,T_);rim(0,-f+T_/2,w,T_);rim(X2-T_/2,0,T_,d-2*T_);rim(-X2+T_/2,0,T_,d-2*T_);
    cl.push(own([hx,y+H/2,hz,X2,H/2+1,f,c,s,0]));so([hx,hz],w,d,lo-1,y+H);
    /* roof: stair house, tank, dish */
    if(w>6&&d>6&&r(2)<(fl>1?.8:.3)){const p=P(X2-1.7,-f+1.9,0);box(B,p[0],y+H,p[2],2.8,2.35,3.1,c,s,q,3,1,1,1);so(p,2.8,3.1,y+H,y+H+2.35);const e=P(X2-1.7,-f+3.47,0);box(DT,e[0],y+H,e[2],.95,2,.05,c,s,q,17,1,1,0)}
    for(let k=0;k<(kind===2?3:r(3)<.35?2:1);k++){const p=P(-X2+1.3+k*1.7,-f+1.4,0),cu=r(4)<.45,tk=r(5)<.4?31:r(5)<.7?32:26;so(p,1.15,1.15,y+H,y+H+2);for(const a of[-.45,.45])for(const b of[-.45,.45])box(DT,p[0]+c*a+s*b,y+H,p[2]-s*a+c*b,.06,.75,.06,c,s,q,25,1,1,0);if(cu)box(DT,p[0],y+H+.75,p[2],1.25,1.15,1.25,c,s,q,tk,2,2,tk);else lathe(DT,p[0],y+H+.75,p[2],[[.01,0],[.62,0],[.62,1.15],[.4,1.35],[.22,1.38],[.2,1.5],[.01,1.5]],q,tk,12)}
    if(r(6)<.7){const p=P(X2-1.1-r(7)*2,f-1.2,H+1.15);bar(DT,[p[0],p[1]-1.15,p[2]],p,.03,[0,0,q,25]);const u=[.55,0,.0],v=[0,.42,-.36],e=(a,b)=>[p[0]+u[0]*a+v[0]*b,p[1]+v[1]*b,p[2]+v[2]*b],at=[[-1,-1,q,33],[1,-1,q,33],[1,1,q,33],[-1,1,q,33]];quad(DT,e(-1,-1),e(1,-1),e(1,1),e(-1,1),0,.65,.75,at);quad(DT,e(1,-1),e(-1,-1),e(-1,1),e(1,1),0,-.65,-.75,[at[1],at[0],at[3],at[2]])}
    /* split air conditioners */
    for(let k=0;k<fl*2;k++)if(r(10+k)<.42){const a=(k%2?.5:-.5)*w*(.55+r(20+k)*.3),p=P(a,f+.2,0);if(shop&&k<2)continue;box(DT,p[0],y+(k>>1)*FH+FH*.8-(k<2?.1:0),p[2],.85,.6,.32,c,s,q,34,1,1,26)}
    /* a ledge over every floor and sills under the upper windows */
    for(let k=1;k<=fl;k++){const p=P(0,f+.09,0);box(DT,p[0],y+k*FH-.16,p[2],w+(k===fl?.1:0),.16,.2,c,s,q,k===fl?26:3,1,1,3)}
    for(let k=shop?1:0;k<fl;k++)for(let i=0;i<bay;i++){if(k===0)continue;const p=P(-X2+(i+.5)*w/bay,f+.08,0);box(DT,p[0],y+(k+.24)*FH-.03,p[2],w/bay*.6,.07,.22,c,s,q,26,1,1,26)}
    if(shop){/* awning, crates of fruit, sacks */for(let i=0;i<bay;i++){const a0=-X2+i*w/bay+.12,a1=a0+w/bay-.24,dp=1.1+r(30+i)*.5;if(r(40+i)<.62){const at=[[0,0,r(50+i),21],[a1-a0,0,r(50+i),21],[a1-a0,1,r(50+i),21],[0,1,r(50+i),21]];quad(DT,P(a0,f+dp,2.12),P(a1,f+dp,2.12),P(a1,f+.03,2.4),P(a0,f+.03,2.4),s*.25,.97,c*.25,at);quad(DT,P(a1,f+dp,2.11),P(a0,f+dp,2.11),P(a0,f+.03,2.39),P(a1,f+.03,2.39),0,-1,0,[at[1],at[0],at[3],at[2]]);quad(DT,P(a0,f+dp,1.92),P(a1,f+dp,1.92),P(a1,f+dp,2.12),P(a0,f+dp,2.12),s,0,c,at)}
        if(r(60+i)<.4)for(let k=0;k<4;k++){const p=P(a0+.4+k*.62,f+.5,0);if(a0+.4+k*.62>a1-.2)break;box(DT,p[0],y-.1,p[2],.55,.42,.45,c,s,r(70+i*5+k),22,1,1,35)}}return}
    if(kind===2){const p=P(0,f+1.5,0);box(B,p[0],y+2.9,p[2],Math.min(7,w*.4),.25,3,c,s,q,26,1,1,26);so(p,Math.min(7,w*.4),3,y+2.9,y+3.15);for(const a of[-1,1]){const e=P(a*Math.min(3,w*.17),f+2.6,0);lathe(DT,e[0],y-.5,e[2],[[.2,0],[.2,3.4]],q,26,10)}for(let k=0;k<3;k++){const e=P(0,f+.5+k*.35,0);box(DT,e[0],lo-.2,e[2],3.6,y-lo+.2-k*.12,.36+.0,c,s,q,20,1,1,20)}return}
    /* front: door, porch with columns, or a balcony above the street */
    const free=row?pd/2-dz-f:9,da=(r(8)-.5)*w*.35;{const p=P(da,f+.03,0);box(DT,p[0],y,p[2],1.15,2.25,.07,c,s,q,17,1,1,0);box(DT,p[0]+s*.03,y+2.25,p[2]+c*.03,1.35,.12,.12,c,s,q,26,1,1,26)}
    if(free>3.2&&r(9)<.72&&w>7){const pwd=w*(.45+r(31)*.4),dp=Math.min(2.5,free-1.6),a0=clamp(da,-X2+pwd/2+.1,X2-pwd/2-.1),p=P(a0,f+dp/2,0);box(B,p[0],lo-.2,p[2],pwd,y-lo+.2,dp,c,s,q,20,1,1,20);so(p,pwd,dp,lo-1,y);box(B,p[0],y+FH-.32,p[2],pwd+.25,.26,dp+.12,c,s,q,3,1,1,1);so(p,pwd+.25,dp+.12,y+FH-.32,y+FH-.06);const n=pwd>6?3:2;for(let k=0;k<n;k++){const e=P(a0-pwd/2+.3+k*(pwd-.6)/(n-1),f+dp-.25,0);lathe(DT,e[0],y,e[2],[[.24,0],[.24,.22],[.15,.32],[.13,FH-.7],[.22,FH-.48],[.22,FH-.32]],q,26,10);cl.push([e[0],y+1.4,e[2],.18,1.4,.18,1,0,4])}
      if(fl>1)for(const[a,b,e,g,ww]of[[-pwd/2,dp,pwd/2,dp,pwd],[-pwd/2,.02,-pwd/2,dp,dp],[pwd/2,dp,pwd/2,.02,dp]]){const y0=FH-.06,at=[[0,0,q,14],[ww,0,q,14],[ww,1,q,14],[0,1,q,14]],A=P(a0+a,f+b,y0),C_=P(a0+e,f+g,y0),u=p=>[p[0],p[1]+.95,p[2]],nn=a===e?[c*Math.sign(a),0,-s*Math.sign(a)]:[s,0,c];quad(DT,A,C_,u(C_),u(A),...nn,at);quad(DT,C_,A,u(A),u(C_),-nn[0],0,-nn[2],[at[1],at[0],at[3],at[2]])}}
    if(!row)return;
    /* yard */
    const W2=pw/2-.12,D2=pd/2-.12,WH=1.9+r(11)*.55;let g0=-1e9,g1=1e9;for(const a of[-1,1])for(const b of[-1,1]){const g=ground(...L(a*W2,b*D2));g0=Math.max(g0,g);g1=Math.min(g1,g)}
    /* the yard is whatever the house leaves free; a gate where there is room in front, otherwise the wall closes the gaps beside the house */
    const fg=pd/2-dz-f,rg=pd/2+dz-f,back=fg>1.3,yl=Math.max(fg,rg);if(yl<1.2&&!side)return;const yc=fg>=rg?pd/2-fg/2:-pd/2+rg/2,yy=Math.max(g0,back?hi:g0)+.05;{const p=L(0,0);box(B,p[0],g1-.5,p[1],pw-.1,yy-g1+.5,pd-.1,c,s,q,20,1,1,20);so(p,pw-.1,pd-.1,g1-.5,yy)}
    const wl=(a,b,ww,dd)=>{const p=L(a,b),g=ground(p[0],p[1]);box(B,p[0],g-.6,p[1],ww,WH+.6+(yy-g),dd,c,s,q,16,ww,WH,26);cl.push(own([p[0],yy+WH/2,p[1],ww/2,WH/2+.4,dd/2,c,s,0]));so(p,ww,dd,g-1,yy+WH)};
    wl(-W2,0,.2,pd-.24);wl(W2,0,.2,pd-.24);if(rg>.7)wl(0,-D2,pw-.24,.2);const gs=r(12)<.5?-1:1;
    if(back){const gw=3.3,ga=gs*(W2-gw/2-.55),l0=-W2,l1=ga-gw/2,r0=ga+gw/2,r1=W2;if(l1-l0>.3)wl((l0+l1)/2,D2,l1-l0,.2);if(r1-r0>.3)wl((r0+r1)/2,D2,r1-r0,.2);const p=L(ga,D2);box(B,p[0],yy-.05,p[1],gw-.1,WH+.25,.08,c,s,q,15,2,1,25);cl.push(own([p[0],yy+WH/2,p[1],gw/2,WH/2+.2,.1,c,s,0]));so(p,gw,.1,yy-1,yy+WH+.2);for(const e of[-1,1]){const k=L(ga+e*(gw/2+.12),D2);box(DT,k[0],yy-.5,k[1],.36,WH+1,.36,c,s,q,36,1,2,26);lathe(DT,k[0],yy+WH+.5,k[1],[[.02,0],[.17,.05],[.2,.2],[.13,.34],[.01,.38]],q,r(13)<.5?26:28,10)}
      /* step down to the street */const e=L(ga,pd/2+.3),ge=ground(e[0],e[1]);box(DT,e[0],ge-.3,e[1],gw,Math.max(.32,yy-ge+.2),.8,c,s,q,19,1,1,19);so(e,gw,.8,ge-1,ge-.3+Math.max(.32,yy-ge+.2))}
    else for(const[a,b]of[[-W2,dx-X2],[dx+X2,W2]])if(b-a>.5)wl((a+b)/2,Math.min(D2,dz+f-.12),b-a,.2);
    /* something green */
    if(yl>4&&r(14)<.62&&!inG(x,z)){const p=L(-gs*(W2-1.3),yc),k=r(15)<.7?'oak':r(15)<.85?'poplar':'bush',sc=k==='oak'?.42+r(16)*.22:.6;tr[k].push(p[0]-X,yy-.05,p[1]-Z,sc,r(17)*6.28)}
    if(r(18)<.3&&yl>4){const p=L(gs*(W2-2.2)*.2,yc);box(DT,p[0],yy,p[1],.5,.5,.5,c,s,q,36,1,1,35)}
  }
  /* take a house out again when a mosque needs the plot */
  function cut(m,x,z,r){const keep=[];for(let q=0;q<m.i.length;q+=3){const a=m.i[q]*3,b=m.i[q+1]*3,c=m.i[q+2]*3,cx=(m.p[a]+m.p[b]+m.p[c])/3,cz=(m.p[a+2]+m.p[b+2]+m.p[c+2])/3;if(Math.hypot(cx-x,cz-z)>r)keep.push(m.i[q],m.i[q+1],m.i[q+2])}m.i=keep}

  /* ── the road graph: positions along an edge and shortest routes ── */
  function along(e,s,out){let a=e.o,b=e.o+e.n-1;s=clamp(s,0,e.len);while(b-a>1){const m=a+b>>1;RS[m]<=s?a=m:b=m}const t=(s-RS[a])/(RS[a+1]-RS[a]||1),k=a*4;out.x=R[k]+(R[k+4]-R[k])*t;out.z=R[k+1]+(R[k+5]-R[k+1])*t;out.y=R[k+2]+(R[k+6]-R[k+2])*t;const x=TX[a]+(TX[a+1]-TX[a])*t,z=TZ[a]+(TZ[a+1]-TZ[a])*t,l=Math.hypot(x,z)||1;out.tx=x/l;out.tz=z/l;out.i=a;return out}
  function nearestRoad(x,z){for(let r=0;r<40;r++){let b=null,bd=1e9;for(let j=-r;j<=r;j++)for(let i=-r;i<=r;i++){if(r&&Math.max(Math.abs(i),Math.abs(j))!==r)continue;const c=cell(x+i*GC,z+j*GC);if(c<0)continue;for(let q=RI.s[c];q<RI.s[c+1];q++){const k=RI.L[q],d=(R[k*4]-x)**2+(R[k*4+1]-z)**2;if(d<bd){bd=d;b=k}}}if(b!==null)return{e:E[EI[b]],s:RS[b],d:Math.sqrt(bd),i:b}}let b=0,bd=1e18;for(let k=0;k<NS;k+=6){const d=(R[k*4]-x)**2+(R[k*4+1]-z)**2;if(d<bd){bd=d;b=k}}return{e:E[EI[b]],s:RS[b],d:Math.sqrt(bd),i:b}}
  /* from (edge,s) to (edge,s): list of {e,dir,from,to} */
  function route(A,B){if(A.e===B.e)return{len:Math.abs(A.s-B.s),p:[{e:A.e,f:A.s,t:B.s}]};const D_=new Float64Array(N.length).fill(1e12),P=new Int32Array(N.length).fill(-1),Hq=[];const push=(d,n)=>{let i=Hq.length;Hq.push([d,n]);while(i){const p=i-1>>1;if(Hq[p][0]<=Hq[i][0])break;[Hq[p],Hq[i]]=[Hq[i],Hq[p]];i=p}},pop=()=>{const r=Hq[0],l=Hq.pop();if(Hq.length){Hq[0]=l;let i=0;for(;;){let c=i*2+1;if(c>=Hq.length)break;if(c+1<Hq.length&&Hq[c+1][0]<Hq[c][0])c++;if(Hq[i][0]<=Hq[c][0])break;[Hq[c],Hq[i]]=[Hq[i],Hq[c]];i=c}}return r};
    const cost=(e,n)=>e.len*[0,1.4,1.2,1.05,1][e.k]*(e.one&&e.b===n?9:1);for(const[n,s]of[[A.e.a,A.s],[A.e.b,A.e.len-A.s]])if(s<D_[n]){D_[n]=s;push(s,n)}
    while(Hq.length){const[d,n]=pop();if(d>D_[n])continue;for(const i of N[n].e){const e=E[i],m=e.a===n?e.b:e.a,q=d+cost(e,n);if(q<D_[m]){D_[m]=q;P[m]=i;push(q,m)}}}
    let n=D_[B.e.a]+B.s<D_[B.e.b]+B.e.len-B.s?B.e.a:B.e.b;if(D_[n]>1e11)return null;const L=[{e:B.e,f:n===B.e.a?0:B.e.len,t:B.s}];while(P[n]>=0){const e=E[P[n]],m=e.a===n?e.b:e.a;L.unshift({e,f:m===e.a?0:e.len,t:n===e.a?0:e.len});n=m}L.unshift({e:A.e,f:A.s,t:n===A.e.a?0:A.e.len});return{len:L.reduce((s,q)=>s+Math.abs(q.t-q.f),0),p:L}}
  return{city:CITY,trim:(x,z)=>PARK.some(q=>inP(q,x,z))||PITCH.some(q=>inP(q,x,z))||CITY.parking.some(p=>Math.abs(p[1]-x)<16&&Math.abs(p[2]-z)<16),ground,surface,foot,paved,walk,water,base,G,E,N,R,RS,TX,TZ,EI,towns,lakes,CIT,X0:x0,Z0:z0,X1,Z1,W,H,C,Q,cover,urban,townAt,chunk,tile,near2,along,nearestRoad,route,hash,h2,near}
}

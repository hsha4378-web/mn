// The map itself: real elevation, roads, rivers and towns of Kurdistan at 1:12. No three.js here,
// because the same code also runs inside a worker that builds terrain and scenery in the background.
export function makeMap(D){
  const {W,H,C,x0,z0,nodes,edges,rivers,lakes,towns}=D.meta,Q=D.h,CV=D.cover,R=D.roads,RV=D.rivers;
  const clamp=(v,a,b)=>v<a?a:v>b?b:v,lerp=(a,b,t)=>a+(b-a)*t,smooth=(a,b,v)=>{const t=clamp((v-a)/(b-a),0,1);return t*t*(3-2*t)};
  const hash=n=>{let x=Math.imul(n|0,374761393)+668265263|0;x=Math.imul(x^x>>>13,1274126177);return((x^x>>>16)>>>0)/4294967296},h2=(x,y,s)=>hash(Math.imul(x,73856093)^Math.imul(y,19349663)^s*83492791);
  const noise=(x,y,s)=>{const i=Math.floor(x),j=Math.floor(y);let u=x-i,v=y-j;u=u*u*(3-2*u);v=v*v*(3-2*v);return lerp(lerp(h2(i,j,s),h2(i+1,j,s),u),lerp(h2(i,j+1,s),h2(i+1,j+1,s),u),v)*2-1};
  const HW=[0,4.3,5.2,5.6,9],X1=x0+W*C,Z1=z0+H*C;
  /* roads: samples about 8 m apart, [x,z,height,bridge] */
  let o=0;const E=edges.map(([a,b,k,n],i)=>{const e={i,a,b,k,n,o,hw:HW[k],len:0};o+=n;return e}),NS=o,EI=new Uint16Array(NS),RS=new Float32Array(NS),TX=new Float32Array(NS),TZ=new Float32Array(NS);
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
  const CIT={x:-2559,z:-1764,r:44,h:11};
  const base=(x,z)=>{
    const fx=clamp((x-x0)/C-.5,1,W-2.01),fz=clamp((z-z0)/C-.5,1,H-2.01),i=Math.round(fx),j=Math.round(fz),t=fx-i,u=fz-j,a0=.5*(.5-t)*(.5-t),a1=.75-t*t,a2=.5*(.5+t)*(.5+t),b0=.5*(.5-u)*(.5-u),b1=.75-u*u,b2=.5*(.5+u)*(.5+u),k=j*W+i;
    const r0=Q[k-W-1]*a0+Q[k-W]*a1+Q[k-W+1]*a2,r1=Q[k-1]*a0+Q[k]*a1+Q[k+1]*a2,r2=Q[k+W-1]*a0+Q[k+W]*a1+Q[k+W+1]*a2;
    const g=Math.min(1.2,(Math.abs(r1-(r0+r2)*.5)*.3+Math.hypot(Q[k+1]-Q[k-1],Q[k+W]-Q[k-W]))*.05/(2*C)),h=(r0*b0+r1*b1+r2*b2)*.05,A=.3+g*7.5;
    return h+noise(x/41,z/41,3)*A+noise(x/13,z/13,4)*A*.32+(g>.12?(1-Math.abs(noise(x/78,z/78,5)))*g*13-g*7:0)};
  /* nearest road, one entry per road that is close */
  const nE=new Int32Array(48),nD=new Float64Array(48),nH=new Float64Array(48),nB=new Float64Array(48),nI=new Int32Array(48),nT=new Float64Array(48);let nn=0;
  function near(x,z){nn=0;const c=cell(x,z);if(c<0)return 0;for(let q=RI.s[c],e=RI.s[c+1];q<e;q++){const i=RI.L[q],k=i*4,ax=R[k],az=R[k+1],dx=R[k+4]-ax,dz=R[k+5]-az,t=clamp(((x-ax)*dx+(z-az)*dz)/(dx*dx+dz*dz),0,1),px=ax+dx*t-x,pz=az+dz*t-z,d=px*px+pz*pz;if(d>3900)continue;const id=EI[i];let j=0;while(j<nn&&nE[j]!==id)j++;if(j===nn){if(nn>47)continue;nE[nn]=id;nD[nn++]=1e9}if(d<nD[j]){nD[j]=d;nH[j]=R[k+2]+(R[k+6]-R[k+2])*t;nB[j]=R[k+3]+(R[k+7]-R[k+3])*t;nI[j]=i;nT[j]=t}}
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
  {let bx=CIT.x,bz=CIT.z,b=0;for(let j=-8;j<=8;j++)for(let i=-8;i<=8;i++){const x=CIT.x+i*14,z=CIT.z+j*14;ground(x,z);const v=G.d-Math.hypot(i,j)*1.2;if(v>b){b=v;bx=x;bz=z}}CIT.x=bx;CIT.z=bz;ground(bx,bz);CIT.r=clamp(G.d-14,22,42)}
  CIT.b=undefined;{let s=0;for(let i=0;i<12;i++)s+=ground(CIT.x+Math.cos(i)*60,CIT.z+Math.sin(i)*60);CIT.b=s/12}
  /* what a wheel at height y rests on: road, bridge or open ground */
  const S={h:0,k:0};
  function surface(x,z,y){const h=ground(x,z);S.h=h;S.k=G.i>=0&&G.d<=.05&&!(G.deck>-1e8&&y<G.deck-2.2)?0:G.i>=0&&G.d<3?1:2;if(S.k===0)S.h=G.deck>-1e8?Math.max(h,G.deck)+.05:h+.05;return S}
  const pip=(p,x,z)=>{let c=false;for(let i=0,j=p.length-1;i<p.length;j=i++)if((p[i][1]>z)!==(p[j][1]>z)&&x<(p[j][0]-p[i][0])*(z-p[i][1])/(p[j][1]-p[i][1])+p[i][0])c=!c;return c};
  for(const l of lakes){l.b=[1e9,1e9,-1e9,-1e9];for(const[x,z]of l.r){l.b[0]=Math.min(l.b[0],x);l.b[1]=Math.min(l.b[1],z);l.b[2]=Math.max(l.b[2],x);l.b[3]=Math.max(l.b[3],z)}}
  const water=(x,z)=>{for(const l of lakes)if(x>l.b[0]&&x<l.b[2]&&z>l.b[1]&&z<l.b[3]&&pip(l.r,x,z)&&!l.i.some(q=>pip(q,x,z)))return l.h;const r=nearR(x,z);return r.d<2?r.h:-1e9};
  const townAt=(x,z)=>{let b=null,bd=1e9;for(const t of towns){const d=Math.hypot(t[1]-x,t[2]-z)/[0,190,340,900][t[3]];if(d<bd){bd=d;b=t}}return bd<1?{t:b,d:bd}:null};
  /* how built-up a place is, 0…1 */
  const urban=(x,z)=>{const b=cover(x,z,1),t=townAt(x,z);return clamp(b*1.25+(t?(1-t.d)*.55*(t.t[3]>1?.8:1.1):0),0,1)};

  /* ── terrain chunk: n×n cells, with a skirt that hides the cracks between levels ── */
  function chunk(cx,cz,size,n){
    const st=size/n,M=n+3,hs=new Float32Array(M*M),rd=new Float32Array(M*M),lod=st>5;let lo=1e9,hi=-1e9;
    for(let j=0;j<M;j++)for(let i=0;i<M;i++){const x=cx+(i-1)*st,z=cz+(j-1)*st;let h=ground(x,z);const d=G.i>=0?G.d:99;if(lod&&d<st)h-=Math.min(st*.22,3.2);hs[j*M+i]=h;rd[j*M+i]=d;if(h<lo)lo=h;if(h>hi)hi=h}
    const V=(n+1)*(n+1)+4*(n+1),P=new Float32Array(V*3),A=new Int8Array(V*4);let v=0;const put=(i,j,dy)=>{const k=(j+1)*M+i+1,nx=hs[k-1]-hs[k+1],nz=hs[k-M]-hs[k+M],ny=2*st,l=Math.hypot(nx,ny,nz);P[v*3]=i*st;P[v*3+1]=hs[k]-lo+dy;P[v*3+2]=j*st;A[v*4]=nx/l*127;A[v*4+1]=ny/l*127;A[v*4+2]=nz/l*127;A[v*4+3]=clamp(rd[k]*8,0,127);v++};
    for(let j=0;j<=n;j++)for(let i=0;i<=n;i++)put(i,j,0);const sk=-st*.9-1;for(let i=0;i<=n;i++)put(i,0,sk);for(let i=0;i<=n;i++)put(i,n,sk);for(let i=0;i<=n;i++)put(0,i,sk);for(let i=0;i<=n;i++)put(n,i,sk);
    return{P,A,lo,hi}}

  /* ── scenery tile ── */
  function mesh(w){return{p:[],n:[],a:[],i:[],w}}
  const quad=(m,A,B,C_,D_,nx,ny,nz,a)=>{const o=m.p.length/3;m.p.push(...A,...B,...C_,...D_);for(let k=0;k<4;k++){m.n.push(nx,ny,nz);m.a.push(...a[k])}m.i.push(o,o+1,o+2,o,o+2,o+3)};
  /* box turned by (c,s): front looks along +f. ab = bays and floors for windows, kd = kind of surface */
  function box(m,x,y,z,w,h,d,c,s,id,kd,bays,floors,top=1){
    const P=(a,b,e)=>[x+c*a+s*b,y+e,z-s*a+c*b],X=w/2,Z=d/2,b2=Math.max(1,Math.round(bays*d/w)),f=(p,q,nx,nz,b)=>quad(m,[...P(...p,0)],[...P(...q,0)],[...P(...q,h)],[...P(...p,h)],c*nx+s*nz,0,-s*nx+c*nz,[[0,0,id,kd],[b,0,id,kd],[b,floors,id,kd],[0,floors,id,kd]]);
    f([-X,Z],[X,Z],0,1,bays);f([X,-Z],[-X,-Z],0,-1,bays);f([X,Z],[X,-Z],1,0,b2);f([-X,-Z],[-X,Z],-1,0,b2);if(top)quad(m,P(-X,Z,h),P(X,Z,h),P(X,-Z,h),P(-X,-Z,h),0,1,0,[[0,0,id,top===1?1:top],[w,0,id,top===1?1:top],[w,d,id,top===1?1:top],[0,d,id,top===1?1:top]])}
  function lathe(m,x,y,z,pr,id,kd,n=12){for(let k=0;k<pr.length-1;k++){const[r0,y0]=pr[k],[r1,y1]=pr[k+1],l=Math.hypot(y1-y0,r1-r0)||1,nr=(y1-y0)/l,ny=(r0-r1)/l;for(let i=0;i<n;i++){const a=i/n*6.28319,b=(i+1)/n*6.28319,o=m.p.length/3;for(const[r,q,g]of[[r0,y0,a],[r0,y0,b],[r1,y1,b],[r1,y1,a]]){m.p.push(x+Math.sin(g)*r,y+q,z+Math.cos(g)*r);m.n.push(Math.sin(g)*nr,ny,Math.cos(g)*nr);m.a.push(g*2,q,id,kd)}m.i.push(o,o+1,o+2,o,o+2,o+3)}}}
  function house(B,cl,x,z,w,d,c,s,U,id,tank){
    let lo=1e9,hi=-1e9;for(const a of[-1,1])for(const b of[-1,1]){const h=ground(x+c*a*w/2+s*b*d/2,z-s*a*w/2+c*b*d/2);lo=Math.min(lo,h);hi=Math.max(hi,h)}if(hi-lo>5.5)return false;
    const tw=townAt(x,z),rk=tw?tw.t[3]:0,big=U>.72&&rk>1&&h2(id,3,1)<(rk>2?.36:.2),fl=big?3+Math.floor(h2(id,1,1)**3*(rk>2?(U>.93?12:5):3)):1+(h2(id,2,1)<.62?1:0)+(U>.6&&h2(id,5,1)<.4?1:0),h=fl*3.2+.5,y=hi+.05,q=(id%997)/997,shop=U>.5&&h2(id,7,1)<.7?.5:0,bay=Math.max(2,Math.round(w/2.7));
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
    const X=tx*T,Z=tz*T,B=mesh(4),RD=mesh(4),WT=mesh(1),RL=mesh(3),cl=[],tr={},lamps=[],signs=[],coins=[],poles=[],inT=(x,z)=>x>=X&&x<X+T&&z>=Z&&z<Z+T,seen=[];
    /* roads whose samples start in this tile */
    const ids=new Set();for(let z=Z-32;z<=Z+T+32;z+=64)for(let x=X-32;x<=X+T+32;x+=64){const c=cell(clamp(x,X,X+T-1),clamp(z,Z,Z+T-1));if(c>=0)for(let q=RI.s[c];q<RI.s[c+1];q++)ids.add(RI.L[q])}
    const list=[...ids].filter(i=>inT(R[i*4],R[i*4+1])).sort((a,b)=>a-b);
    const cache={},row=i=>{if(cache[i])return cache[i];const e=E[EI[i]],x=R[i*4],z=R[i*4+1],br=R[i*4+3],nx=-TZ[i],nz=TX[i],ys=[],U=[-1,-.5,0,.5,1];for(const u of U){const h=ground(x+nx*u*e.hw,z+nz*u*e.hw);ys.push(Math.max(h,br>.02?R[i*4+2]:-1e9)+.05)}
      const a=N[e.a].e.length>1?RS[i]-N[e.a].hw-4.5:99,b=N[e.b].e.length>1?e.len-RS[i]-N[e.b].hw-4.5:99;return cache[i]={x,z,nx,nz,ys,br,U,dn:clamp(Math.min(a,b),-20,60),city:urban(x,z)}};
    for(const i of list){
      const e=E[EI[i]],A=row(i),Bb=row(i+1),s0=RS[i],s1=RS[i+1],hw=e.hw,sl=(Bb.ys[2]-A.ys[2])/(s1-s0),nl=Math.hypot(1,sl),o=RD.p.length/3,dx=-TX[i]*sl/nl,dz=-TZ[i]*sl/nl;
      for(const[r,s]of[[A,s0],[Bb,s1]])r.U.forEach((u,k)=>{RD.p.push(r.x+r.nx*u*hw,r.ys[k],r.z+r.nz*u*hw);RD.n.push(dx,1/nl,dz);RD.a.push(u*hw,s,hw+(r.city>.42?100:0),r.dn)});for(let k=0;k<4;k++)RD.i.push(o+k,o+k+1,o+k+5,o+k+1,o+k+6,o+k+5);
      const br=A.br>.3||Bb.br>.3;
      for(const q of[-1,1]){const P=(r,u,dy)=>{const k=q>0?4:0;return[r.x+r.nx*q*(hw+u),r.ys[k]+dy,r.z+r.nz*q*(hw+u)]},nX=A.nx*q,nZ=A.nz*q;
        const side=(u0,y0,u1,y1,col,m=RL)=>{const l=Math.hypot(u1-u0,y1-y0)||1,nu=(y1-y0)/l,ny=-(u1-u0)/l,p=[P(A,u0,y0),P(Bb,u0,y0),P(Bb,u1,y1),P(A,u1,y1)];q>0?quad(m,p[0],p[1],p[2],p[3],nX*-nu,-ny,nZ*-nu,[col,col,col,col]):quad(m,p[1],p[0],p[3],p[2],nX*-nu,-ny,nZ*-nu,[col,col,col,col])};
        if(br&&A.dn<0){const cc=[-.55,.52,.47];side(.02,-.03,.02,-1.3,cc);side(.02,-1.3,-hw*.9,-2.1,cc)}else if(br){const cc=[-.55,.52,.47];side(-.05,0,-.05,.55,cc);side(-.05,.55,.35,.55,cc);side(.35,.55,.35,-1.3,cc);side(.35,-1.3,-hw*.9,-2.1,cc);side(-.05,.55,-.05,0,cc);const st=[.6,.63,.66];side(.15,.85,.15,1.05,st);side(.15,1.05,.15,.85,st)}
        else if(A.city>.42&&A.dn>-1&&Bb.dn>-1){const cc=[-.6,.57,.52];side(0,-.05,0,.16,[-.75,.73,.68]);side(0,.16,2.3,.16,cc);side(2.3,.16,2.3,-.5,cc)}
        /* guard rail where the ground falls away */
        const gx=A.x+A.nx*q*(hw+11),gz=A.z+A.nz*q*(hw+11),drop=A.ys[2]-ground(gx,gz);let rail=br&&A.dn>=0;
        if(!br&&drop>2.6&&A.city<.42&&A.dn>4&&Bb.dn>4&&G.d>2){rail=true;const st=[.6,.63,.66];for(const[a,b,c_,d]of[[1,.4,.93,.5],[.93,.5,.99,.58],[.99,.58,.93,.68],[.93,.68,1,.78]]){side(a,b,c_,d,st);side(c_,d,a,b,st)}const p=P(A,1.06,-.3);box(RL,p[0],p[1],p[2],.12,1,.12,1,0,.5,.52,1,1,0);RL.a.length=RL.p.length;for(let k=RL.p.length-48;k<RL.p.length;k++)RL.a[k]=.5}
        if(rail){const L=s1-s0;cl.push([(A.x+Bb.x)/2+A.nx*q*(hw+(br?.2:1.05)),(A.ys[2]+Bb.ys[2])/2+.55,(A.z+Bb.z)/2+A.nz*q*(hw+(br?.2:1.05)),.14,.7,L/2+.15,TX[i]===undefined?1:TZ[i],TX[i],1,Math.atan(sl)])}
        /* piers */
        if(br&&q>0&&(i-e.o)%5===2){const y=R[i*4+2]-1.6,g=ground(A.x,A.z);if(y-g>2){for(const v of[-.55,.55])box(RL,A.x+A.nx*v*hw,g-2,A.z+A.nz*v*hw,1.5,y-g+2,1.5,TZ[i],TX[i],.5,.5,1,1,0);const n0=RL.a.length;RL.a.length=RL.p.length;for(let k=RL.p.length-96;k<RL.p.length;k+=3){RL.a[k]=-.5;RL.a[k+1]=.47;RL.a[k+2]=.43}}}
        /* lamps in town, wooden poles in the country */
        const sN=Math.floor(s0/34)!==Math.floor(s1/34);
        if(!br&&A.city>.42&&A.dn>3&&sN&&(Math.floor(s1/34)%2===(q>0?0:1))){const p=P(A,1.1,.1);lamps.push(p[0],p[1],p[2],Math.atan2(-nX,-nZ));cl.push([p[0],p[1]+3,p[2],.14,3,.14,1,0,2])}
        if(!br&&A.city<=.42&&e.k<4&&q>0&&Math.floor(s0/46)!==Math.floor(s1/46)){const x=A.x+A.nx*(hw+7.5),z=A.z+A.nz*(hw+7.5),g=ground(x,z);if(G.d>5.5){let j=i+1;while(j<e.o+e.n-2&&Math.floor(RS[j]/46)===Math.floor(RS[j+1]/46))j++;const x2=R[j*4]-TZ[j]*(hw+7.5),z2=R[j*4+1]+TX[j]*(hw+7.5),g2=ground(x2,z2),ok=j<e.o+e.n-2&&G.d>5.5&&R[j*4+3]<.3&&urban(R[j*4],R[j*4+1])<=.42;poles.push(x,g,z,Math.atan2(A.nx,A.nz),ok?x2:1e9,g2,z2);cl.push([x,g+3,z,.16,3,.16,1,0,2])}}
      }
      /* houses along the street, in rows that follow the real built-up area */
      if(A.city>.2)for(const q of[-1,1])for(let r=0;r<6;r++){const id=(i*12+(q>0?6:0)+r)*7+1,sp=15;if(Math.floor(s0/sp)===Math.floor(s1/sp))continue;const w=9+h2(id,1,9)*4.5,d=9+h2(id,2,9)*3,off=hw+(A.city>.42?3.4:7)+d/2+r*16.5+h2(id,3,9)*2,x=A.x+A.nx*q*off,z=A.z+A.nz*q*off,U=urban(x,z);if(U<.24||h2(id,4,9)>U*1.9-.1-(r?0:-.2))continue;
        ground(x,z);if(G.i<0||EI[G.i]!==e.i||G.riv<16||water(x,z)>-1e8||Math.hypot(x-CIT.x,z-CIT.z)<CIT.r+20)continue;let bad=false;for(const a of[-1,1])for(const b of[-1,1]){ground(x+A.nx*a*(d/2+.5)+TX[i]*b*w/2,z+A.nz*a*(d/2+.5)+TZ[i]*b*w/2);if(G.i>=0&&G.d<2.6)bad=true}if(bad||A.dn<2&&r===0)continue;
        for(const v of seen)if((v[0]-x)**2+(v[1]-z)**2<((v[2]+Math.hypot(w,d))*.43)**2){bad=true;break}if(bad)continue;const c=-q*A.nz,s=-q*A.nx;if(house(B,cl,x,z,w,d,c,s,U,id))seen.push([x,z,Math.hypot(w,d)])}
    }
    /* junction pads */
    for(const n of N)if(n.e.length>1&&inT(n.x,n.z)){const o=RD.p.length/3,r=n.hw*1.12,h0=ground(n.x,n.z);RD.p.push(n.x,Math.max(h0,G.deck)+.045,n.z);RD.n.push(0,1,0);RD.a.push(0,0,n.hw,-20);for(let k=0;k<=18;k++){const a=k/18*6.28319,x=n.x+Math.cos(a)*r,z=n.z+Math.sin(a)*r;const h=ground(x,z);RD.p.push(x,Math.max(h,G.deck)+.045,z);RD.n.push(0,1,0);RD.a.push(0,0,n.hw,-20);if(k)RD.i.push(o,o+k+1,o+k)}}
    /* towns: mosque and name board */
    for(const t of towns){if(Math.abs(t[1]-X-T/2)<T+400&&Math.abs(t[2]-Z-T/2)<T+400){for(let k=0;k<26;k++){const a=k*2.4,r=30+k*7,x=t[1]+Math.cos(a)*r,z=t[2]+Math.sin(a)*r;ground(x,z);if(G.i>=0&&G.d>13&&G.riv>26&&water(x,z)<-1e8&&Math.abs(base(x+8,z)-base(x-8,z))+Math.abs(base(x,z+8)-base(x,z-8))<4){if(inT(x,z)){const i=G.i,s=TX[i],c=TZ[i];for(let q=cl.length-1;q>=0;q--)if(cl[q][8]===0&&Math.hypot(cl[q][0]-x,cl[q][2]-z)<19){const h=cl[q];cl.splice(q,1);h.dead=1;cut(B,h[0],h[2],Math.hypot(h[3],h[5])+.4)}mosque(B,cl,x,z,c,s,h2(k,t[1]|0,3))}break}}}}
    if(CIT.x>=X-60&&CIT.x<X+T+60&&CIT.z>=Z-60&&CIT.z<Z+T+60){for(let k=0;k<30;k++){const a=k/30*6.28319,r=CIT.r-10,x=CIT.x+Math.cos(a)*r,z=CIT.z+Math.sin(a)*r/1.1;if(!inT(x,z))continue;const c=Math.sin(a),s=Math.cos(a),h=6+h2(k,1,4)*2.6,y=ground(x,z);box(B,x,y-2.5,z,7.6,h+2.5,6,c,s,.31,11,3,2,1);box(B,x+s*2.9,y+h,z+c*2.9,7.6,.8,.3,c,s,.31,3,1,1,3);cl.push([x,y+h/2,z,3.8,h/2,3,c,s,0])}
      for(let k=0;k<9;k++){const a=k*2.4,r=4+k*2.1,x=CIT.x+Math.cos(a)*r,z=CIT.z+Math.sin(a)*r;if(inT(x,z)&&k!==4){const y=ground(x,z);box(B,x,y-.5,z,6,4.6+h2(k,2,4)*2,5.5,Math.cos(k),Math.sin(k),.33,11,2,1,1)}}}
    /* welcome boards where the road enters a town */
    for(const i of list){const e=E[EI[i]];if(e.k<2)continue;const a=townAt(R[i*4],R[i*4+1]),b=townAt(R[i*4+4],R[i*4+5]);if(!a!==!b){const t=(a||b).t,f=b?1:-1,x=R[i*4]-TZ[i]*(e.hw+3)*f,z=R[i*4+1]+TX[i]*(e.hw+3)*f,y=ground(x,z);if(G.d>1.5){signs.push([x,y,z,Math.atan2(-TX[i]*f,-TZ[i]*f),t[0],0]);cl.push([x,y+1.5,z,1.2,1.6,.12,-TZ[i],-TX[i],2])}}}
    /* trees from the real forest map */
    const kinds=['oak','pine','poplar','bush','rock'];for(const k of kinds)tr[k]=[];const st=12.8,n=T/st|0;
    for(let j=0;j<n;j++)for(let i=0;i<n;i++){const id=h2(tx*n+i,tz*n+j,7)*1e6|0,x=X+(i+.1+h2(id,1,2)*.8)*st,z=Z+(j+.1+h2(id,2,2)*.8)*st,tf=cover(x,z,0),cr=cover(x,z,2),U=urban(x,z),p=h2(id,3,2),cl2=noise(x/90,z/90,11);let k=null;const y=ground(x,z);if(G.d<4.5||G.riv<2)continue;const rv=G.riv,rdD=G.i>=0?G.d:99;
      if(p<tf*1.25+.02+(cl2>.25?.05:0))k=y>225?'pine':h2(id,4,2)<.8?'oak':'pine';else if(rv<22&&p<.5)k=h2(id,4,2)<.6?'poplar':'bush';else if(U>.25&&p<.16)k=h2(id,4,2)<.4?'poplar':h2(id,4,2)<.8?'oak':'pine';else if(rdD<14&&rdD>6&&U<.4&&noise(x/170,z/170,12)>.25&&p<.8)k='poplar';else if(p>.86-(cr>.5?-.08:0)*1)k=h2(id,5,2)<.6?'bush':'rock';
      if(!k||water(x,z)>-1e8)continue;if(U>.2||Math.hypot(x-CIT.x,z-CIT.z)<CIT.r+12){let bad=Math.hypot(x-CIT.x,z-CIT.z)<CIT.r+12;for(const v of cl)if(v[8]===0&&Math.hypot(v[0]-x,v[2]-z)<Math.hypot(v[3],v[5])+1.6){bad=true;break}if(bad)continue}
      const sc=(k==='rock'?.35+h2(id,6,2)**2*1.6:k==='bush'?.6+h2(id,6,2)*.7:.75+h2(id,6,2)*.75)*(k==='poplar'?.85:1);tr[k].push(x-X,y-.12*sc,z-Z,sc,h2(id,7,2)*6.283);if(k!=='bush'&&(k!=='rock'||sc>.9))cl.push([x,y+1.5,z,k==='rock'?sc*.9:.24*sc,k==='rock'?sc*.7:2,k==='rock'?sc*.9:.24*sc,1,0,k==='rock'?3:4])}
    /* rivers */
    const rs=new Set();for(let z=Z+32;z<Z+T;z+=64)for(let x=X+32;x<X+T;x+=64){const c=cell(x,z);if(c>=0)for(let q=VI.s[c];q<VI.s[c+1];q++)rs.add(VI.L[q])}
    for(const i of rs){if(!inT(RV[i*3],RV[i*3+1]))continue;const f=j=>{const a=j>0&&RE[j-1]?j-1:j,b=RE[j]?j+1:j,x=RV[b*3]-RV[a*3],z=RV[b*3+1]-RV[a*3+1],l=Math.hypot(x,z)||1,w=RW[j]+3;return[[RV[j*3]-z/l*w,RV[j*3+2],RV[j*3+1]+x/l*w],[RV[j*3]+z/l*w,RV[j*3+2],RV[j*3+1]-x/l*w]]},A=f(i),B_=f(i+1);quad(WT,A[0],B_[0],B_[1],A[1],0,1,0,[[0],[0],[0],[0]])}
    /* money on the road */
    for(const i of list){const e=E[EI[i]],g=Math.floor(RS[i]/230);if(e.len>120&&Math.floor((RS[i+1])/230)!==g&&h2(e.i,g,21)<.75){const lane=(h2(e.i,g,22)<.5?-1:1)*(e.k===4&&h2(e.i,g,23)<.5?5.6:2.1);for(let k=0;k<5&&i+k<e.o+e.n-1;k++){const j=i+k,x=R[j*4]-TZ[j]*lane,z=R[j*4+1]+TX[j]*lane,s=surface(x,z,1e4);coins.push(x,s.h+.75,z)}}}
    const pk=m=>{const P=new Float32Array(m.p);for(let i=0;i<P.length;i+=3){P[i]-=X;P[i+2]-=Z}return m.i.length?{p:P,n:new Float32Array(m.n),a:new Float32Array(m.a),i:new Uint32Array(m.i),w:m.w}:null};
    for(const k of kinds)tr[k]=new Float32Array(tr[k]);
    return{tx,tz,X,Z,b:pk(B),r:pk(RD),w:pk(WT),l:pk(RL),tr,cl,lamps:new Float32Array(lamps),poles:new Float32Array(poles),signs,coins}}
  /* take a house out again when a mosque needs the plot */
  function cut(m,x,z,r){const keep=[];for(let q=0;q<m.i.length;q+=3){const a=m.i[q]*3,b=m.i[q+1]*3,c=m.i[q+2]*3,cx=(m.p[a]+m.p[b]+m.p[c])/3,cz=(m.p[a+2]+m.p[b+2]+m.p[c+2])/3;if(Math.hypot(cx-x,cz-z)>r)keep.push(m.i[q],m.i[q+1],m.i[q+2])}m.i=keep}

  /* ── the road graph: positions along an edge and shortest routes ── */
  function along(e,s,out){let a=e.o,b=e.o+e.n-1;s=clamp(s,0,e.len);while(b-a>1){const m=a+b>>1;RS[m]<=s?a=m:b=m}const t=(s-RS[a])/(RS[a+1]-RS[a]||1),k=a*4;out.x=R[k]+(R[k+4]-R[k])*t;out.z=R[k+1]+(R[k+5]-R[k+1])*t;out.y=R[k+2]+(R[k+6]-R[k+2])*t;const x=TX[a]+(TX[a+1]-TX[a])*t,z=TZ[a]+(TZ[a+1]-TZ[a])*t,l=Math.hypot(x,z)||1;out.tx=x/l;out.tz=z/l;out.i=a;return out}
  function nearestRoad(x,z){for(let r=0;r<40;r++){let b=null,bd=1e9;for(let j=-r;j<=r;j++)for(let i=-r;i<=r;i++){if(r&&Math.max(Math.abs(i),Math.abs(j))!==r)continue;const c=cell(x+i*GC,z+j*GC);if(c<0)continue;for(let q=RI.s[c];q<RI.s[c+1];q++){const k=RI.L[q],d=(R[k*4]-x)**2+(R[k*4+1]-z)**2;if(d<bd){bd=d;b=k}}}if(b!==null)return{e:E[EI[b]],s:RS[b],d:Math.sqrt(bd),i:b}}let b=0,bd=1e18;for(let k=0;k<NS;k+=6){const d=(R[k*4]-x)**2+(R[k*4+1]-z)**2;if(d<bd){bd=d;b=k}}return{e:E[EI[b]],s:RS[b],d:Math.sqrt(bd),i:b}}
  /* from (edge,s) to (edge,s): list of {e,dir,from,to} */
  function route(A,B){if(A.e===B.e)return{len:Math.abs(A.s-B.s),p:[{e:A.e,f:A.s,t:B.s}]};const D_=new Float64Array(N.length).fill(1e12),P=new Int32Array(N.length).fill(-1),Hq=[];const push=(d,n)=>{let i=Hq.length;Hq.push([d,n]);while(i){const p=i-1>>1;if(Hq[p][0]<=Hq[i][0])break;[Hq[p],Hq[i]]=[Hq[i],Hq[p]];i=p}},pop=()=>{const r=Hq[0],l=Hq.pop();if(Hq.length){Hq[0]=l;let i=0;for(;;){let c=i*2+1;if(c>=Hq.length)break;if(c+1<Hq.length&&Hq[c+1][0]<Hq[c][0])c++;if(Hq[i][0]<=Hq[c][0])break;[Hq[c],Hq[i]]=[Hq[i],Hq[c]];i=c}}return r};
    const cost=e=>e.len*[0,1.4,1.2,1.05,1][e.k];for(const[n,s]of[[A.e.a,A.s],[A.e.b,A.e.len-A.s]])if(s<D_[n]){D_[n]=s;push(s,n)}
    while(Hq.length){const[d,n]=pop();if(d>D_[n])continue;for(const i of N[n].e){const e=E[i],m=e.a===n?e.b:e.a,q=d+cost(e);if(q<D_[m]){D_[m]=q;P[m]=i;push(q,m)}}}
    let n=D_[B.e.a]+B.s<D_[B.e.b]+B.e.len-B.s?B.e.a:B.e.b;if(D_[n]>1e11)return null;const L=[{e:B.e,f:n===B.e.a?0:B.e.len,t:B.s}];while(P[n]>=0){const e=E[P[n]],m=e.a===n?e.b:e.a;L.unshift({e,f:m===e.a?0:e.len,t:n===e.a?0:e.len});n=m}L.unshift({e:A.e,f:A.s,t:n===A.e.a?0:A.e.len});return{len:L.reduce((s,q)=>s+Math.abs(q.t-q.f),0),p:L}}
  return{ground,surface,water,base,G,E,N,R,RS,TX,TZ,EI,towns,lakes,CIT,X0:x0,Z0:z0,X1,Z1,W,H,C,Q,cover,urban,townAt,chunk,tile,along,nearestRoad,route,hash,h2,near}
}

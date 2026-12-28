// The Gate of Halabja: a horseshoe of concrete round a dual carriageway that bridges both lanes, with two tall frames over its middle, blades, a long basin and a ring road with bays.
// Runs inside the scenery worker together with map.js, so nothing here may touch three.js. All outlines are in metres in the frame of the gate: u to the right, v away from the town.
export function gateShapes(g){
  const l=Math.hypot(...g.a),ax=g.a[0]/l,az=g.a[1]/l,to=(u,v)=>[g.x+u*az+v*ax,g.z-u*ax+v*az],arc=(cu,cv,r,a,b,n)=>Array.from({length:n+1},(_,i)=>{const p=(a+(b-a)*i/n)*Math.PI/180;return[cu+Math.sin(p)*r,cv+Math.cos(p)*r]});
  /* raised paving: islands and pavements */
  const S={mid:[[.6,-85.5],[-.6,-84.6],[-1.2,-82],[-2.4,-60],[-4,-38],[-4.9,-18],[-5.1,4],[-4.1,18],[-2.3,31],[-1.3,45],[-1.2,62],[-1.1,88],[.8,92.2],[4.3,94],[7.8,92.2],[9.8,88],[9.9,64],[9.2,42],[8.4,24],[8,4],[7.2,-18],[5.6,-38],[4.3,-60],[2.3,-82],[1.7,-84.6]],
    west:[[-14.8,-41.8],[-18.6,-39.4],[-22,-36.2],[-28.7,-28.1],[-34.3,-18.7],[-37.3,-8],[-37.9,1],[-36.6,9.8],[-33,18.8],[-26.9,27.3],[-19.8,33.9],[-13,39.6],[-11.4,37],[-11.7,31],[-13.6,18],[-14.7,4],[-14.5,-12],[-14.5,-30]],
    east:[[16.4,-44.8],[20.6,-42.4],[25.4,-38.3],[32.9,-30.3],[38.5,-22],[41.7,-12.9],[42.8,-3.2],[42,4.2],[38.6,13.3],[32.8,22.9],[25.4,31.8],[19.4,39.6],[18.3,36],[17.9,24],[17.4,4],[17,-18],[16.2,-36]],
    nw:[[-12.4,-98],[-12.5,-80],[-12.8,-64],[-15.3,-55.8],[-21,-49],[-28.2,-41.8],[-32.5,-42.5],[-26.5,-49],[-21.5,-55],[-20,-62],[-19.3,-70],[-17.8,-77],[-14.2,-80],[-13.9,-98]],
    ne:[[12.8,-98],[13.3,-80],[14.3,-64],[16.9,-58.7],[22.9,-51.5],[30.8,-44.6],[36,-44.5],[29,-50.5],[23,-55],[20.6,-61],[20.3,-70],[19.6,-76],[15,-79.5],[14.3,-98]],
    sw:[[-25.4,40],[-18.8,46.2],[-13.6,53.8],[-10.7,62.5],[-10.6,88],[-14.6,88],[-16,80],[-16.6,70],[-18.5,62],[-19.3,54],[-22.5,49],[-28.5,43.5]],
    se:[[31.6,37.2],[25.2,45.6],[20.8,55.2],[19.3,64],[19.3,72],[19.7,90],[24.5,90],[25.5,75],[26.5,64],[27.5,55],[30.5,48.5],[36.5,41]]};
  /* kerb round the bays */
  S.kw=[...arc(0,0,50.5,-34,-139,34),...arc(0,0,51.3,-139,-34,34)];S.ke=[...arc(4,-2,51.5,38,142,34),...arc(4,-2,52.3,142,38,34)];
  const A=[[[-5,-66],[7,-66],[7,62],[-5,62]],[[-12.7,-100],[13.2,-100],[14.4,-64],[-13,-64]],[[-10.9,60],[19.6,60],[19.9,92],[-10.9,92]],[[-7.2,-136],[4.6,-136],[4.6,-84],[-3.6,-84]],[[-4,-66],[-12,-66],[-20,-55],...arc(0,0,50.6,-139,-34,34),[-14,54],[-10.4,66],[-3,66]],[[5,-66],[14,-66],[22,-55],...arc(4,-2,51.6,142,38,34),[22,55],[19.2,66],[11,66]]];
  /* the deck: r0…r1 from the middle, down to the ground at ±f1 degrees, a ramp of fr degrees before each end, level within ±fl, the rows of seats between t0 and t1 outside r 30 */
  const D={r0:26,r1:36,f1:133,fl:47,fr:6,h:7.4,t0:-44,t1:64};let y0,ft=null;
  /* height of the deck under a point, for wheels and shoes; h = the ground there */
  const top=(x,z,h,ground)=>{const X=x-g.x,Z=z-g.z,r=Math.hypot(X,Z);if(r<D.r0||r>D.r1)return-1e9;const f=Math.atan2(X*az-Z*ax,X*ax+Z*az)*180/Math.PI,a=Math.abs(f);if(a>D.f1+D.fr)return-1e9;
    if(!ft){const gy=(f,r)=>ground(...to(Math.sin(f*Math.PI/180)*r,Math.cos(f*Math.PI/180)*r));y0=gy(0,0)+.15;ft=[-D.f1,D.f1].map(f=>gy(f,31)+.32)}
    const e=ft[f<0?0:1];if(a>D.f1){const t=(a-D.f1)/D.fr;return e+(h+.02-e)*t}const t=Math.min(1,Math.max(0,(a-D.fl)/(D.f1-D.fl)));return y0+D.h+(e-y0-D.h)*t*t*(3-2*t)+(f>D.t0&&f<D.t1&&r>30?Math.min(3,Math.floor((r-28)/2))*.42:0)};
  return{ax,az,to,arc,S,D,top,slabs:Object.values(S).map(p=>p.map(q=>to(...q))),asph:A.map(p=>p.map(q=>to(...q)))}}

export function makeGate(HB,HP,K){
  const{L,MT,PK,quad2,bx,turn,bar2,prop}=HB,{ground,h2,clamp,lerp}=K,D2=Math.PI/180;
  return function(g,o){
    const G=g.sh,{ax,az,to,arc,S}=G,th=Math.atan2(ax,az),{B,BF,C:BC,cl}=o,here=(x,z)=>{const k=(x>o.X+128?1:0)+(z>o.Z+128?2:0);B.i=B.I[k];BF.i=BF.I[k];if(BC)BC.i=BC.I[k]};
    const PAVE=MT(L.paving,[.50,.475,.43],12,.25,.2),KERB=MT(L.plaster,[.60,.575,.52],0,.35,.4),BAY=MT(L.plaster,[.47,.44,.385],0,.35,.6),DECK=MT(L.tiles,[.40,.415,.43],0,.12,.3),WALL=MT(L.plaster,[.47,.47,.46],0,.35,.5),EDGE=MT(L.plaster,[.62,.62,.61],0,.15,.7),TOWER=MT(L.marble,[.36,.36,.355],0,.12,.3),JOINT=MT(L.paint,[.20,.20,.20],0,.2,.3),WHITE=MT(L.paint,[.70,.69,.66],0,.35,.2),GRASS=MT(L.grass,[.10,.19,.05],0,.05,.4),RAIL=MT(L.metal,[.55,.57,.58],0,.1,.4),POOL=MT(L.tiles,[.05,.30,.33],0,0,.5),WATER=MT(L.metal,[.05,.30,.32],5,0,.5),JET=MT(L.paint,[.75,.80,.82],0,0,.5);
    const W=(u,v,y)=>{const p=to(u,v);return[p[0],y,p[1]]},gy=(u,v)=>ground(...to(u,v)),pol=(f,r)=>[Math.sin(f*D2)*r,Math.cos(f*D2)*r];
    /* four corners in any order round, seen from the side the normal points to */
    const q4=(m,a,b,c,d,n,t,uv)=>{if(!m)return;const e=[b[0]-a[0],b[1]-a[1],b[2]-a[2]],f=[d[0]-a[0],d[1]-a[1],d[2]-a[2]],k=(e[1]*f[2]-e[2]*f[1])*n[0]+(e[2]*f[0]-e[0]*f[2])*n[1]+(e[0]*f[1]-e[1]*f[0])*n[2],l=Math.hypot(...e),h=Math.hypot(...f);uv=uv||[[0,0],[l,0],[l,h],[0,h]];k>=0?quad2(m,a,b,c,d,...n,...uv,t):quad2(m,a,d,c,b,...n,uv[0],uv[3],uv[2],uv[1],t)};
    const dirW=(u,v)=>[u*az+v*ax,0,-u*ax+v*az],UP=[0,1,0];
    /* a box in the frame of the gate, turned by f degrees */
    const box=(u,v,y,w,h,d,f,t,top=t,ms=[B,BF],fc=13)=>{const p=to(u,v),c=Math.cos(th+f*D2),s=Math.sin(th+f*D2);for(const m of ms)bx(m,p[0],y,p[1],w,h,d,c,s,t,top,fc)},solid=(u,v,y,w,h,d,f)=>{const p=to(u,v);cl.push([p[0],y+h/2,p[1],w/2,h/2,d/2,Math.cos(th+f*D2),Math.sin(th+f*D2),0])};
    here(g.x,g.z);
    /* ── asphalt between the lanes; the road itself lies a little higher ── */
    for(const p of G.asph)HP.drape(BC,p,.03,MT(L.asphalt,[.30,.29,.28],0,.1,.4));
    /* ── islands and pavements ── */
    for(const n in S){const k=n[0]==='k',p=HP.round(S[n].map(q=>to(...q)));for(const m of k?[]:[BC])HP.drape(m,p,.15,PAVE,th);if(k)HP.drape(BC,p,.15,KERB,th);
      p.forEach((a,i)=>{const b=p[(i+1)%p.length],l=HP.len(a,b),N=Math.max(1,Math.round(l/4)),nx=-(b[1]-a[1])/l,nz=(b[0]-a[0])/l;for(let j=0;j<N;j++){const e=t=>{const x=lerp(a[0],b[0],t),z=lerp(a[1],b[1],t);return[x,ground(x,z),z]},A=e(j/N),Q=e((j+1)/N),up=(p,h,i=0)=>[p[0]-nx*i,p[1]+h,p[2]-nz*i];q4(BC,up(A,-.3),up(Q,-.3),up(Q,.165),up(A,.165),[nx,0,nz],KERB);if(!k)q4(BC,up(A,.165),up(Q,.165),up(Q,.165,.2),up(A,.165,.2),UP,KERB)}})}
    /* bays with white lines */
    for(const[cu,cv,r0,r1,a,b]of[[0,0,46.2,50.5,-46,-134],[4,-2,47.1,51.5,50,131]]){const N=30,I=arc(cu,cv,r0,a,b,N),O=arc(cu,cv,r1,a,b,N);for(let i=0;i<N;i++)HP.drape(BC,[I[i],I[i+1],O[i+1],O[i]].map(q=>to(...q)),.052,BAY);const n=Math.round(Math.abs(b-a)*D2*r1/2.75);for(let i=0;i<=n;i++){const f=a+(b-a)*i/n,p=pol(f,r0+.1),q=pol(f,r1-.05);HP.drape(BC,HP.line(to(cu+p[0],cv+p[1]),to(cu+q[0],cv+q[1]),.13),.062,WHITE)}
      for(let i=1;i<n;i++){const s=h2(i,a+200,41);if(s<.17){const f=a+(b-a)*(i+.5)/n,p=pol(f,(r0+r1)/2-.1),q=to(cu+p[0],cv+p[1]),d=dirW(...pol(f,1));o.park.push(q[0],ground(...q)+.06,q[1],Math.atan2(-d[0],-d[2])+(s<.05?Math.PI:0),i%3?0:1)}}}
    /* painted lines before the opening in the median */
    for(let i=0;i<9;i++){const v=-129+i*3.4,e=[-6.6+i*.28,3.9-i*.02];HP.drape(BC,HP.line(to(e[0],v+3.2),to(e[1],v-3.2),.42),.055,WHITE)}for(const[a,b]of[[[-6.9,-134],[-4.6,-99]],[[4.1,-134],[3.9,-99]]])HP.drape(BC,HP.line(to(...a),to(...b),.16),.055,WHITE);

    /* ── the horseshoe ── */
    const R0=G.D.r0,R1=G.D.r1,F1=G.D.f1,FL_=G.D.fl,y0=gy(0,0)+.15,HH=G.D.h,TK=1.45,SO=y0+HH-TK,U=[-15.2,-1.9,8.1,18.6],hole=u=>u>U[0]&&u<U[1]||u>U[2]&&u<U[3],foot=[-F1,F1].map(f=>gy(...pol(f,31))+.32),Y=f=>{const a=Math.abs(f),t=clamp((a-FL_)/(F1-FL_),0,1);return lerp(y0+HH,foot[f<0?0:1],t*t*(3-2*t))};
    const T0=G.D.t0,T1=G.D.t1,RR=[26,30,32,34,36],terr=(f,k)=>f>T0&&f<T1?k*.42:0,cuts=[-F1,F1,T0,T1];for(const u of U)for(const r of RR)cuts.push(Math.asin(u/r)/D2);
    let F=[...cuts];for(let f=-F1;f<=F1;f+=3)F.push(f);F.sort((a,b)=>a-b);F=F.filter((f,i)=>!i||f-F[i-1]>.02);
    const P=(f,r,y)=>W(...pol(f,r),y);
    for(let i=0;i<F.length-1;i++){const a=F[i],b=F[i+1],m=(a+b)/2,ya=Y(a),yb=Y(b),n=dirW(...pol(m,1)),nn=n.map(v=>-v),sl=(yb-ya)/((b-a)*D2*31),tg=dirW(Math.cos(m*D2),-Math.sin(m*D2)),l=Math.hypot(1,sl),up=[-tg[0]*sl/l,1/l,-tg[2]*sl/l],on=m>T0&&m<T1,uv=(r,q)=>[[a*D2*31,r],[b*D2*31,r],[b*D2*31,q],[a*D2*31,q]];
      if(on)for(let k=0;k<4;k++){const h=k*.42;q4(B,P(a,RR[k],ya+h),P(b,RR[k],yb+h),P(b,RR[k+1],yb+h),P(a,RR[k+1],ya+h),up,DECK,uv(RR[k],RR[k+1]));if(k){q4(B,P(a,RR[k],ya+h-.42),P(b,RR[k],yb+h-.42),P(b,RR[k],yb+h),P(a,RR[k],ya+h),nn,EDGE)}}
      else q4(B,P(a,R0,ya),P(b,R0,yb),P(b,R1,yb),P(a,R1,ya),up,DECK,uv(R0,R1));
      q4(BF,P(a,R0,ya),P(b,R0,yb),P(b,R1,yb),P(a,R1,ya),up,DECK);
      const t=on?3*.42:0;for(const[r,N_,ex,d]of[[R0,nn,0,.3],[R1,n,t,-.3]]){const op=hole(pol(m,r)[0]),lo=op?SO:y0-2.2;q4(B,P(a,r,lo),P(b,r,lo),P(b,r,yb+ex),P(a,r,ya+ex),N_,WALL);q4(BF,P(a,r,lo),P(b,r,lo),P(b,r,yb+ex),P(a,r,ya+ex),N_,WALL);
        /* the rim, a hand higher than the deck, and a dark joint below it */const h=.36;q4(B,P(a,r,ya+ex),P(b,r,yb+ex),P(b,r,yb+ex+h),P(a,r,ya+ex+h),N_,EDGE);q4(B,P(a,r+d,ya+ex),P(b,r+d,yb+ex),P(b,r+d,yb+ex+h),P(a,r+d,ya+ex+h),N_.map(v=>-v),EDGE);q4(B,P(a,r,ya+ex+h),P(b,r,yb+ex+h),P(b,r+d,yb+ex+h),P(a,r+d,ya+ex+h),UP,EDGE)}}
    for(const[f,s]of[[-F1,-1],[F1,1]]){const y=Y(f),n=dirW(Math.cos(f*D2)*s,-Math.sin(f*D2)*s);q4(B,P(f,R0,y-2),P(f,R1,y-2),P(f,R1,y+.05),P(f,R0,y+.05),n,WALL);
      /* a ramp for cars up to the deck */const N=3,A=(k,r)=>{const e=f+s*G.D.fr*k/N,p=pol(e,r),h=gy(...p);return W(...p,lerp(y,h+.02,k/N)+.012)};for(let k=0;k<N;k++)for(let j=0;j<4;j++){const a=A(k,RR[j]),b=A(k+1,RR[j]),c=A(k+1,RR[j+1]),d=A(k,RR[j+1]);for(const m of[B,BF])q4(m,a,b,c,d,UP,DECK);for(const[p,q,t]of j===0?[[a,b,-1]]:j===3?[[d,c,1]]:[])q4(B,[p[0],p[1]-1,p[2]],[q[0],q[1]-1,q[2]],q,p,dirW(Math.sin(f*D2)*t,Math.cos(f*D2)*t),WALL)}}
    /* rails on both rims: nobody drives over the edge */
    for(const[r,s]of[[R0+.15,0],[R1-.15,1]])for(let f=-F1+3;f<F1-3;f+=4){const e=Math.min(F1-3,f+4),m=(f+e)/2,x=f=>s&&f>T0&&f<T1?1.26:0,ex=x(m),p=pol(m,r),a=P(f,r,Y(f)+ex+.92),b=P(e,r,Y(e)+ex+.92),l=(e-f)*D2*r;solid(p[0],p[1],Y(m)+ex-.5,l+.05,1.45,.16,m);bar2(B,a,b,.035,RAIL);bar2(B,[a[0],a[1]-.28,a[2]],[b[0],b[1]-.28,b[2]],.022,RAIL);bar2(B,[a[0],a[1]-.6,a[2]],a,.03,RAIL)}
    for(const f of[T0,T1])for(let k=1;k<4;k++){const y=Y(f),s=f<0?-1:1;q4(B,P(f,RR[k],y),P(f,RR[k+1],y),P(f,RR[k+1],y+k*.42),P(f,RR[k],y+k*.42),dirW(Math.cos(f*D2)*s,-Math.sin(f*D2)*s),EDGE);/* two steps up to every row */for(let j=1;j<k*2;j++){const w=.42,e=f+s*(k*2-j-.5)*w/(RR[k]+1)/D2,p=pol(e,RR[k]+1),h=j*.21;box(p[0],p[1],Y(e)-.1,w,h+.1,1.96,e,EDGE,DECK,[B]);solid(p[0],p[1],Y(e)-.1,w,h+.1,1.96,e)}}
    /* under the bridge: soffit with lamps, and the walls beside the lanes */
    const V=(u,r)=>Math.sqrt(r*r-u*u);for(const[a,b]of[[U[0],U[1]],[U[2],U[3]]]){const n=10;for(let i=0;i<n;i++){const u=lerp(a,b,i/n),w=lerp(a,b,(i+1)/n);for(const m of[B,BF])q4(m,W(u,V(u,R0),SO),W(w,V(w,R0),SO),W(w,V(w,R1),SO),W(u,V(u,R1),SO),[0,-1,0],WALL)}for(const[u,s]of[[a,1],[b,-1]])for(const m of[B,BF])q4(m,W(u,V(u,R0),y0-2),W(u,V(u,R1),y0-2),W(u,V(u,R1),SO),W(u,V(u,R0),SO),dirW(s,0),WALL);
      for(const v of[.28,.72]){const u=(a+b)/2;box(u,lerp(V(u,R0),V(u,R1),v),SO-.05,.5,.05,1.5,0,MT(L.paint,[1,.93,.78],2,0,.5),undefined,[B],15)}}
    /* what holds: one piece across the ring outside the bridge, four over it */
    for(let f=-F1;f<F1-.01;){const a=Math.abs(f+.8),st=a<FL_?2.9:Math.abs(f+.95)<100?1.72:2.1,e=Math.min(F1,f+st),m=(f+e)/2,y=Y(m),on=m>T0-1&&m<T1+1,wd=r=>(e-f)*D2*r+.06;
      if(Math.abs(m)>FL_+2&&!on){const p=pol(m,31);/* the wheels stand on the deck itself (top in gateShapes): the solid part stays below it, so that the floor of a car does not catch on its steps */solid(p[0],p[1],y0-3,wd(31.6),y-y0+2.6,10,m)}
      else for(let k=0;k<4;k++){const r=(RR[k]+RR[k+1])/2,p=pol(m,r),h=y+(k&&terr(m,k)||-.4),lo=hole(p[0])||hole(p[0]+wd(r)*.4)||hole(p[0]-wd(r)*.4)?SO:y0-2;solid(p[0],p[1],lo,wd(RR[k+1]),h-lo,RR[k+1]-RR[k],m)}
      f=e}
    /* lines of shade on the walls: joints of the shuttering */
    for(let f=-126;f<=126;f+=6)for(const[r,s]of[[R0-.012,-1],[R1+.012,1]]){const u=pol(f,r)[0],lo=hole(u)?SO:y0,h=Y(f)+(s>0&&f>T0&&f<T1?1.26:0)-lo;if(h<.5)continue;const p=pol(f,r);box(p[0],p[1],lo,.035,h,.02,f,JOINT,undefined,[B])}

    /* ── two tall frames that ride over the ring ── */
    const HT=22.4;for(const u of[1.05,5.2]){for(const v of[23.9,38.1]){const y=gy(u,v)-.4;box(u,v,y,2.5,HT+.4+y0-y,2.6,0,TOWER);solid(u,v,y,2.5,HT+.4+y0-y,2.6,0);box(u,v,gy(u,v)+.1,2.8,.5,2.9,0,WALL,undefined,[B]);for(let h=2.4;h<HT-1;h+=2.4)box(u,v,y0+h,2.53,.03,2.63,0,JOINT,undefined,[B],15)}
      box(u,31,y0+HT-3.3,2.5,3.3,16.8,0,TOWER,EDGE,[B,BF],15);solid(u,31,y0+HT-3.3,2.5,3.3,16.8,0);for(let v=25.2;v<37;v+=2.95)for(const s of[-1,1])box(u+s*1.255,v,y0+HT-3.3,.012,3.3,.03,0,JOINT,undefined,[B]);for(const s of[-1,1])box(u+s*1.255,31,y0+HT-1.65,.012,.03,16.8,0,JOINT,undefined,[B])}
    for(const v of[23.9,38.1])for(const h of[8.6,14.2])box(3.12,v,y0+h,1.7,.7,1.2,0,TOWER,EDGE,[B,BF],15);

    /* ── blades that rise towards the frames, and the basin before them ── */
    const v0=-17.4,v1=11,yb=gy(1.2,-3)+.12;for(let i=0;i<6;i++){const u=-3+i*1.5,w=.27,h0=.35,h1=4.3,E=(s,v,y)=>W(u+s*w,v,y),n=8;for(const m of[B,BF]){for(const s of[-1,1])q4(m,E(s,v0,yb-.4),E(s,v1,yb-.4),E(s,v1,yb+h1),E(s,v0,yb+h0),dirW(s,0),WALL);q4(m,E(-1,v0,yb+h0),E(1,v0,yb+h0),E(1,v1,yb+h1),E(-1,v1,yb+h1),[0,1,0],EDGE);q4(m,E(-1,v1,yb-.4),E(1,v1,yb-.4),E(1,v1,yb+h1),E(-1,v1,yb+h1),dirW(0,1),WALL);q4(m,E(-1,v0,yb-.4),E(1,v0,yb-.4),E(1,v0,yb+h0),E(-1,v0,yb+h0),dirW(0,-1),WALL)}for(let k=0;k<n;k++){const a=lerp(v0,v1,k/n),b=lerp(v0,v1,(k+1)/n),h=lerp(h0,h1,(k+.6)/n);solid(u,(a+b)/2,yb-.4,w*2,h+.4,b-a,0)}}
    const pu=.75,pw=8.2,p0=-39.4,p1=-18.2,yp=Math.max(gy(pu,p0),gy(pu,p1))+.15;HP.drape(BC,[[pu-pw/2,p0],[pu+pw/2,p0],[pu+pw/2,p1],[pu-pw/2,p1]].map(q=>to(...q)),.17,POOL);
    {const m=(p0+p1)/2,d=p1-p0;for(const[u,v,w,e]of[[pu-pw/2,m,.42,d+.42],[pu+pw/2,m,.42,d+.42],[pu,p0,pw,.42],[pu,p1,pw,.42]]){box(u,v,yp-.5,w,1.0,e,0,WALL,EDGE);solid(u,v,yp-.5,w,1.0,e,0)}
      const y=yp+.33;for(let j=0;j<5;j++)for(const m_ of[B])q4(m_,W(pu-pw/2+.2,lerp(p0,p1,j/5),y),W(pu+pw/2-.2,lerp(p0,p1,j/5),y),W(pu+pw/2-.2,lerp(p0,p1,(j+1)/5),y),W(pu-pw/2+.2,lerp(p0,p1,(j+1)/5),y),UP,WATER);box(pu,m,yp,pw-.4,.33,d-.4,0,WATER,WATER,[BF],1);
      for(let i=0;i<7;i++){const p=to(pu,p0+2+i*(d-4)/6);turn(B,p[0],y-.05,p[1],[[.05,0],[.028,.1],[.02,1.3],[.035,1.75],[.001,1.9]],JET,6);for(let k=0;k<7;k++){const a=k*.8976,c=Math.cos(a),e=Math.sin(a);let z=null;for(let j=0;j<=6;j++){const t=j/6,q=[p[0]+c*t*.62,y+1.7*(1-(1-2*t*.98)**2)*(t<.5?1:1),p[1]+e*t*.62];if(z)bar2(B,z,q,.011,JET);z=q}}turn(B,p[0],y+.012,p[1],[[.34,0],[.2,.015],[.001,.02]],JET,10)}}

    /* ── green crescents inside the ring, bollards along the lanes ── */
    const crescent=(f0,f1,r0,r1,um)=>{const n=16,I=[],O=[];for(let i=0;i<=n;i++){const f=lerp(f0,f1,i/n),t=Math.sin(Math.PI*i/n)**.6,p=pol(f,r1),q=pol(f,lerp(r1-.6,r0,t));O.push(p);I.push(um(q))}const p=[...O,...I.reverse()];HP.drape(BC,p.map(q=>to(...q)),.2,GRASS);let k=0;for(let i=0;i<=22;i++)for(let j=0;j<5;j++){const r=h2(i,j+f0,43),f=lerp(f0+4,f1-4,(i+r*.8)/22.8),t=Math.sin(Math.PI*clamp((f-f0)/(f1-f0),0,1))**.6,a=pol(f,lerp(r1-.7,r0+.6,(j+h2(j,i,44)*.7)/4.7)),b=um(a);if(b!==a&&(b[0]-a[0])**2>.04||(1-t)*4>4-j&&j>1)continue;const y=gy(...a)+.16,s=.55+.7*r,c=to(...a);if((i*5+j)%4===0)o.tr.ole.push(c[0]-o.X,y,c[1]-o.Z,.24+r*.16,k++);else{o.tr.bush.push(c[0]-o.X,y-.05,c[1]-o.Z,.34+s*.22,r*40)}}
      /* its low wall towards the lanes */const w=I;for(let i=0;i<w.length-1;i++){const a=w[i],b=w[i+1],l=Math.hypot(b[0]-a[0],b[1]-a[1]);if(l<.1)continue;const u=(a[0]+b[0])/2,v=(a[1]+b[1])/2,f=-Math.atan2(b[1]-a[1],b[0]-a[0])/D2,y=gy(u,v);box(u,v,y-.2,l+.06,.72,.3,f,WALL,EDGE,[B]);solid(u,v,y-.2,l+.06,.72,.3,f)}};
    crescent(-124,-50,15,25.6,q=>q[0]>-17.6?[-17.6,q[1]]:q);crescent(52,124,15,25.6,q=>q[0]<20.2?[20.2,q[1]]:q);
    /* on the outer side a planted strip behind a low wall */
    for(const[f0,f1,r]of[[70,136,39.2]]){let p=null;const O=arc(0,0,r,f0,f1,22),I=arc(0,0,36.3,f0,f1,22);HP.drape(BC,[...O,...I.reverse()].map(q=>to(...q)),.2,GRASS);O.forEach((q,i)=>{if(p){const l=Math.hypot(q[0]-p[0],q[1]-p[1]),u=(p[0]+q[0])/2,v=(p[1]+q[1])/2,f=-Math.atan2(q[1]-p[1],q[0]-p[0])/D2,y=gy(u,v);box(u,v,y-.2,l+.06,.85,.3,f,WALL,EDGE,[B]);solid(u,v,y-.2,l+.06,.85,.3,f);for(let j=0;j<2;j++){const a=pol(lerp(f0,f1,(i-.7+j*.5)/22),37.4+h2(i,j,45)*.9),c=to(...a),s=.6+.5*h2(i,j,46);o.tr.bush.push(c[0]-o.X,gy(...a)+.12,c[1]-o.Z,.34+s*.2,s*40)}}p=q})}
    for(const[u0,u1,a,b,n]of[[-15.3,-15.3,-12,19,12],[18.1,18.6,-12,21,12]]/* the first metres stay free: there cars turn off to the ramp */)for(let i=0;i<n;i++){const u=lerp(u0,u1,i/n),v=lerp(a,b,i/(n-1)),p=to(u,v),y=ground(...p)+.15;prop(o,PK.bollard,[p[0],y,p[1]],0,1,.9,1,[1,1,1],0);cl.push([p[0],y+.4,p[1],.1,.42,.1,1,0,4])}
    /* ── lamps: round the ring road, double ones in the median ── */
    const lamp=(u,v,du,dv)=>{const p=to(u,v),d=dirW(du,dv),y=ground(...p)+.14;o.lamps.push(p[0],y,p[1],Math.atan2(d[0],d[2]));cl.push([p[0],y+3,p[1],.14,3,.14,1,0,2])};
    for(let f=-40;f>=-138;f-=24.5){const p=pol(f,50.9);lamp(p[0],p[1],-p[0],-p[1])}for(let f=44;f<=140;f+=24){const p=pol(f,51.9);lamp(4+p[0],-2+p[1],-p[0],-p[1])}
    for(const v of[-72,-48,52,76]){const u=v<0?lerp(.8,1,.5):4.3;for(const s of[-1,1])lamp(u+s*.05,v,s,0)}for(const[u,v,s]of[[-14.6,-74,1],[16,-74,-1],[-13.8,66,1],[22,68,-1]])lamp(u,v,s,0)}}

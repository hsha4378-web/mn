// What makes the front of a dwelling: the edge of the roof that comes forward over the wall, straight, waved, stepped or in blocks, roofs over doors and windows, bays of glass, a round roof on
// two columns over the gate, rails, beds. The shapes are those of the owner's own street (js/spots.js 'row') and of the street pictures of Sirwan. Runs inside the scenery worker, so no three.js.
export function makeFacade(HB){
  const{L,MT,quad2,bx,bar2,turn}=HB;
  /* P: a to the right, b towards the street, y. A strip that stands on a line of points [a, b, height] from left to right */
  const band=(m,P,c,s,p,y0,th,t,cap)=>{let u=0,b0=null;const low=(A,E,ea,eb)=>quad2(m,P(A[0]-ea*th,A[1]-eb*th,y0),P(E[0]-ea*th,E[1]-eb*th,y0),P(E[0],E[1],y0),P(A[0],A[1],y0),0,-1,0,[0,0],[1,0],[1,th],[0,th],t);
      for(let i=0;i<p.length-1;i++){const A=p[i],E=p[i+1],l=Math.hypot(E[0]-A[0],E[1]-A[1]);if(l<.004){/* the end of the higher part */const lo=Math.min(A[2],E[2]),hi=Math.max(A[2],E[2]);if(hi-lo>.02){const q=P(A[0],A[1]-th/2,0);bx(m,q[0],y0+lo,q[2],.02,hi-lo,th,c,s,t,cap,13)}continue}
        const na=-(E[1]-A[1])/l,nb=(E[0]-A[0])/l,x=c*na+s*nb,z=-s*na+c*nb,I=(q,h)=>P(q[0]-na*th,q[1]-nb*th,y0+h),O=(q,h)=>P(q[0],q[1],y0+h),v=u+l;
        quad2(m,O(A,0),O(E,0),O(E,E[2]),O(A,A[2]),x,0,z,[u,0],[v,0],[v,E[2]],[u,A[2]],t);quad2(m,I(E,0),I(A,0),I(A,A[2]),I(E,E[2]),-x,0,-z,[v,0],[u,0],[u,A[2]],[v,E[2]],t);quad2(m,O(A,A[2]),O(E,E[2]),I(E,E[2]),I(A,A[2]),0,1,0,[u,0],[v,0],[v,th],[u,th],cap);
        /* one piece of underside for all that lies in one direction */if(b0&&Math.abs(b0[1]-na)<.01&&Math.abs(b0[2]-nb)<.01)b0[3]=E;else{if(b0)low(b0[0],b0[3],b0[1],b0[2]);b0=[A,na,nb,E]}u=v}
      if(b0)low(b0[0],b0[3],b0[1],b0[2])},
    curve=(ac,hw,b0,dep,e,n)=>Array.from({length:n+1},(_,i)=>{const a=Math.PI*(1-i/n),C=Math.cos(a),S=Math.sin(a);return[ac+hw*Math.sign(C)*Math.abs(C)**(2/e),b0+dep*Math.max(0,S)**(2/e)]}),
    lid=(m,P,p,mid,y,up,t)=>{for(let i=0;i<p.length-1;i++){const[A,E]=up>0?[p[i],p[i+1]]:[p[i+1],p[i]];quad2(m,P(mid[0],mid[1],y),P(A[0],A[1],y),P(E[0],E[1],y),P(mid[0],mid[1],y),0,up,0,[mid[0],mid[1]],[A[0],A[1]],[E[0],E[1]],[mid[0],mid[1]],t)}};
  /* the edge of the roof. q: P, c, s, X2 half the width, v how far forward, f the wall, y its lower edge, h its height, k 0…1 which form, r random numbers */
  /* the thick band of the housing estates: it comes far forward, its foot rises in low arches from post to post */
  function thick(o,q,t,cap){const{P,c,s,X2,v,f,y,h}=q,{B,BF}=o,n=Math.max(2,Math.round(X2*2/3.4)),N=n*8,V=v+.22,w=X2*2,H=h+.18,yb=y-.5,F=i=>{const e=i/8%1;return e===0?0:.4*Math.pow(Math.sin(e*Math.PI),.55)};
    for(let i=0;i<N;i++){const a=-X2+w*i/N,b=-X2+w*(i+1)/N,l=F(i),m=F(i+1);for(const[z,S]of[[V,1],[V-.24,-1]]){const A=P(a,z,yb+l),E=P(b,z,yb+m),D=P(b,z,S>0?y+H:y),C=P(a,z,S>0?y+H:y);S>0?quad2(B,A,E,D,C,s,0,c,[a,l],[b,m],[b,H+.5],[a,H+.5],t):quad2(B,E,A,C,D,-s,0,-c,[b,m],[a,l],[a,.5],[b,.5],t)}quad2(B,P(a,V-.24,yb+l),P(b,V-.24,yb+m),P(b,V,yb+m),P(a,V,yb+l),0,-1,0,[a,0],[b,0],[b,.24],[a,.24],t)}
    const bk=P(0,V-.09,0),sd=P(0,(f+V)/2,0),e=P(0,V+.03,0);bx(B,bk[0],y,bk[2],w-.02,H-.01,.16,c,s,t,cap,14);for(const S of[-1,1]){const p=P(S*(X2-.08),(f+V)/2,0);bx(B,p[0],yb,p[2],.17,H+.5,V-f,c,s,t,cap,15)}bx(B,sd[0],y-.02,sd[2],w-.3,.05,V-f-.2,c,s,cap,cap,15);bx(B,e[0],y+H-.16,e[2],w+.06,.1,.08,c,s,cap,cap,15);bx(B,e[0],y+.1,e[2],w+.06,.07,.05,c,s,cap,cap,15);bx(BF,sd[0],y-.25,sd[2],w,H+.25,V-f,c,s,t,cap,15)}
  function edge(o,q,t,cap){if(q.k>1)return thick(o,q,t,cap);const{P,c,s,X2,v,f,y,h,k,r}=q,{B,BF}=o,p=[[-X2,f-.05,h],[-X2,v,h]],w=X2*2,run=(n,g)=>{for(let i=1;i<n;i++)p.push([-X2+w*i/n,v,h+g(i/n)])},slab=(a0,a1,e)=>{const g=P((a0+a1)/2,v+e/2-.02,0);bx(B,g[0],y,g[2],a1-a0,.18,e,c,s,t,cap,15)};
    const hill=(t,m,b)=>Math.exp(-(((t-m)/b)**2));
    if(k<.17);
    else if(k<.33)run(16,t=>.24*hill(t,.5,.13)+.06*hill(t,.12,.06)+.06*hill(t,.88,.06));
    else if(k<.49)run(20,t=>.2*hill(t,.27,.075)+.2*hill(t,.73,.075));
    else if(k<.67){/* one or two blocks that stand forward and higher */const e=.4,u=.28;for(const[a,b]of w>8?[[-X2+.25,-X2+w*.34],[X2-w*.34,X2-.25]]:r(402)<.5?[[-X2+.2,-X2+w*.45]]:[[X2-w*.45,X2-.2]]){p.push([a,v,h],[a,v,h+u],[a,v+e,h+u],[b,v+e,h+u],[b,v,h+u],[b,v,h]);slab(a+.02,b-.02,e)}}
    else if(k<.80){/* sagging between small posts */const n=Math.max(2,Math.round(w/2.6));run(n*6,t=>{const e=t*n%1;return e<.02||e>.98?.16:.13-.22*Math.sin(e*Math.PI)});p[1][2]+=.16;}
    else if(k<.91){const a=w*.2;p.push([-a*1.5,v,h],[-a*1.5,v,h+.16],[-a,v,h+.16],[-a,v,h+.32],[a,v,h+.32],[a,v,h+.16],[a*1.5,v,h+.16],[a*1.5,v,h])}
    else{/* a round belly in the middle */const hw=Math.min(2.2,X2*.55),g=curve(r(403)<.5?0:X2*.3,hw,v,.75,2.4,12);for(const e of g)p.push([e[0],e[1],h+.12]);lid(B,P,g,[(g[0][0]+g[12][0])/2,v-.02],y+.02,-1,cap)}
    p.push([X2,v,k>=.67&&k<.80?h+.16:h],[X2,f-.05,h]);band(B,P,c,s,p,y,.13,t,cap);const g=P(0,(f+v)/2,0);bx(BF,g[0],y,g[2],w,h,v-f,c,s,t,cap,15);
    /* a rib along its foot, the pipes for the rain */const e=P(0,v+.02,0);if(k<.49||k>=.67&&k<.91)bx(B,e[0],y-.03,e[2],w+.05,.09,.07,c,s,cap,cap,15);const pm=MT(L.paint,[.55,.55,.53],0,.4,.3);for(const a of r(404)<.5?[-X2*.55,X2*.6]:[X2*.1])bar2(B,P(a,v-.1,y+.28),P(a,v+.24,y+.24),.03,pm)}
  /* over a door or a window. a its middle, w its width, y its lower edge */
  function hood(o,P,f,a,w,y,k,t){const{B}=o,q=(A,E,F,H,n)=>{quad2(B,A,E,F,H,0,1,0,[0,0],[w,0],[w,.9],[0,.9],n);quad2(B,E,A,H,F,0,-1,0,[w,0],[0,0],[0,.9],[w,.9],n)};
    if(k<.55){/* bent sheet in a white frame */const n=5,dp=.85,W=MT(L.paint,[.70,.70,.68],0,.2,.3),sh=MT(L.paint,k<.2?[.30,.34,.38]:k<.38?[.52,.56,.58]:[.22,.30,.42],5,.2,.4),g=(j,b,e)=>{const x=j/n*2-1;return P(a+x*w/2,b,y+.3*(1-x*x)+e)};for(let j=0;j<n;j++){q(g(j,f+dp,-.06),g(j+1,f+dp,-.06),g(j+1,f,.03),g(j,f,.03),sh);bar2(B,g(j,f+dp,-.06),g(j+1,f+dp,-.06),.022,W)}for(const j of[0,n]){bar2(B,g(j,f,.02),g(j,f+dp,-.06),.022,W);bar2(B,g(j,f,-.4),g(j,f+dp*.8,-.05),.014,W)}}
    else{/* a sheet of iron on two rods */const dp=.9,S=MT(L.corr,k<.7?[.50,.50,.46]:k<.85?[.55,.42,.12]:[.10,.22,.40],0,.4,.3);q(P(a-w/2,f+dp,y-.1),P(a+w/2,f+dp,y-.1),P(a+w/2,f,y+.24),P(a-w/2,f,y+.24),S);for(const e of[-1,1])bar2(B,P(a+e*(w/2-.08),f,y-.35),P(a+e*(w/2-.08),f+dp-.06,y-.1),.014,t)}}
  /* a bay of glass over all storeys */
  function bay(o,P,c,s,f,a,hw,dp,y0,F,wall,fr,gl,cap){const{B,BF}=o,p=curve(a,hw,f-.02,dp,2.6,10),top=F[F.length-1][1]+.35;band(B,P,c,s,p.map(e=>[...e,top-y0]),y0,.12,wall,cap);lid(B,P,p,[a,f],top-.01,1,cap);const g=P(a,f+dp*.45,0);bx(BF,g[0],y0,g[2],hw*1.9,top-y0,dp*.9,c,s,wall,cap);
    const D=curve(a,hw+.03,f,dp+.03,2.6,10),R=curve(a,hw+.05,f,dp+.05,2.6,10);for(const[y,z]of F){band(B,P,c,s,D.slice(1,-1).map(e=>[...e,z-y]),y,.02,gl,gl);bx(BF,g[0],y,g[2],hw*1.7,z-y,dp*1.0,c,s,gl,gl);for(let i=1;i<10;i++)if(i%2||i===1)bar2(B,P(...R[i],y),P(...R[i],z),.035,fr);for(const e of[y,y+(z-y)*.72,z])for(let i=1;i<9;i++)bar2(B,P(...R[i],e),P(...R[i+1],e),.035,fr)}
    o.FS.push(g[0],g[2],hw*.9,dp*.45,c,s,y0,top);o.cl.push(Object.assign([g[0],(y0+top)/2,g[2],hw*.9,(top-y0)/2,dp*.45,c,s,0],{own:1}))}
  /* the round roof over the gate on two columns; a, hw: its middle and half width; b0 to b1 from the house to beyond the wall; bp where the columns stand, yb their foot */
  function porte(o,P,c,s,a,hw,b0,b1,bp,yb,y,t,cap,k){const{B,BF,cl,FS}=o,p=curve(a,hw,b0,b1-b0,3.2,16),h=t=>.78+.1*Math.abs(Math.sin(t*Math.PI*(k<.5?5:3)))+(k<.5?.2*Math.exp(-(((t-.5)/.1)**2)):0);band(B,P,c,s,p.map((e,i)=>[...e,h(i/16)]),y,.14,t,cap);lid(B,P,p,[a,b0],y+.02,-1,cap);lid(B,P,p,[a,b0],y+.34,1,cap);const g=P(a,(b0+b1)/2,0);bx(BF,g[0],y,g[2],hw*1.9,.85,b1-b0,c,s,t,cap,15);FS.push(g[0],g[2],hw*.95,(b1-b0)/2,c,s,y,y+.34);
    const H=y-yb+.03;for(const e of[-1,1]){const q=P(a+e*(hw-.42),bp,0),R=[[.2,0],[.2,H-.8],[.24,H-.62],[.36,H-.3],[.62,H]];turn(B,q[0],yb,q[2],R,t,12);turn(BF,q[0],yb,q[2],[[.2,0],[.2,H-.5],[.6,H]],t,5);FS.push(q[0],q[2],.2,.2,c,s,yb-1,y);cl.push([q[0],yb+H/2,q[2],.2,H/2,.2,1,0,4])}}
  /* iron rails on a low wall, between two points of its top */
  function rails(o,A,E,h,c,s,t){const l=Math.hypot(E[0]-A[0],E[2]-A[2]),n=Math.round(l/.2);if(n<3)return;const X=(A[0]+E[0])/2,Z=(A[2]+E[2])/2;for(const v of[.08,h-.1])bx(o.B,X,A[1]+v,Z,l,.035,.035,c,s,t,t,15);for(let i=0;i<=n;i++)bx(o.B,A[0]+(E[0]-A[0])*i/n,A[1],A[2]+(E[2]-A[2])*i/n,.022,h,.022,c,s,t,t,12);bx(o.BF,X,A[1]+h-.1,Z,l,.05,.03,c,s,t,t,13)}
  return{band,edge,hood,bay,porte,rails}}

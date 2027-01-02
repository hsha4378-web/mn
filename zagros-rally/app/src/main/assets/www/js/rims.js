/* Rims as real cars have them: a cast face with openings between its spokes, a polished front and dark sides, nuts, a cap, the brake behind it.
   Drawn flat as an outline with holes, given depth with bevelled edges and bent into a dish. Measures in parts of the wheel's radius R and width W. */
import * as T from './three.module.min.js';
/* n spokes; w half width of one at the hub and at the rim; two: [distance between the pair at the hub, at the rim]; tw: twist of a turbine; d: dark between the spokes; nut: how many; r: where the openings begin and end */
export const RIMS={
  twin:{n:5,w:[.05,.034],two:[.055,.15],nut:5,r:[.2,.63],d:1},
  ten:{n:10,w:[.036,.03],nut:5,r:[.2,.63]},
  star:{n:5,w:[.1,.075],nut:5,r:[.2,.62],d:1},
  seven:{n:7,w:[.06,.042],nut:5,r:[.2,.63]},
  vee:{n:7,w:[.038,.026],two:[.018,.1],nut:5,r:[.19,.635],d:1},
  six:{n:6,w:[.07,.055],nut:6,r:[.24,.61]},
  sixtwin:{n:6,w:[.042,.034],two:[.05,.105],nut:6,r:[.24,.62],d:1},
  turbine:{n:9,w:[.045,.04],tw:.42,nut:5,r:[.2,.62]},
  cover:{holes:[14,.5,.085,.03],nut:0,dome:1},
  steel:{holes:[10,.47,.05,.05],nut:5,plain:1}};
/* which one a car of the game has; a car the owner has added: by the beginning of its name, else like the car it is built on */
const OWN={sedan:'ten',crown:'twin',camry:'seven',suv:'star',prado:'six',jeep:'sixtwin',pick:'six',ute:'steel',old:'cover',hatch:'cover',van:'steel',bus:'steel'},ADD={krkolla:'cover',krsunny:'turbine',krsport:'twin',kraltim:'seven',krmalib:'ten',krpassa:'vee',kroptim:'twin',krbmwx5:'star',krsubur:'sixtwin',krlandc:'sixtwin',krsclas:'vee',krrange:'vee',krchero:'twin',krtucso:'star'};
export const rimOf=(type,id)=>{if(id)for(const k in ADD)if(id.startsWith(k))return ADD[k];return OWN[type]||'ten'};
const round=P=>{for(let k=0;k<2;k++){const o=[];P.forEach((a,i)=>{const b=P[(i+1)%P.length];o.push([a[0]*.78+b[0]*.22,a[1]*.78+b[1]*.22],[a[0]*.22+b[0]*.78,a[1]*.22+b[1]*.78])});P=o}return P};
/* outlines of the openings */
function openings(q,lite){const H=[],L=[],pol=(r,a)=>[Math.cos(a)*r,Math.sin(a)*r];if(q.holes){const[n,r,h,w]=q.holes,m=lite?8:14;for(let i=0;i<n;i++){const a=i/n*Math.PI*2,c=pol(r,a);H.push([...Array(m)].map((_,j)=>{const t=j/m*Math.PI*2,u=Math.cos(t)*w,v=Math.sin(t)*h*(q.dome?.62:1);return[c[0]+u*Math.cos(a)-v*Math.sin(a),c[1]+u*Math.sin(a)+v*Math.cos(a)]}))}return H}
  const[r0,r1]=q.r,mix=(a,t)=>a[0]+(a[1]-a[0])*t;for(let i=0;i<q.n;i++)for(const e of q.two?[-1,1]:[0])L.push([i/q.n*Math.PI*2+Math.PI/2,e]);
  const edge=(s,r,f)=>{const t=(r-r0)/(r1-r0);return s[0]+(q.tw||0)*t*t+Math.asin(Math.min(.95,(s[1]*(q.two?mix(q.two,t):0)+f*mix(q.w,t))/r))},N=lite?4:7;
  for(let i=0;i<L.length;i++){const a=L[i],b=L[(i+1)%L.length],turn=i===L.length-1?Math.PI*2:0,A=[],B=[];for(let j=0;j<=N;j++){const r=r0+(r1-r0)*j/N,u=edge(a,r,1),v=edge(b,r,-1)+turn;if((v-u)*r<.028)continue;A.push(pol(r,u));B.push(pol(r,v));if(j===N)for(let k=1;k<4;k++)A.push(pol(r,u+(v-u)*k/4))}if(A.length>4)H.push(lite?[...A,...B.reverse()]:round([...A,...B.reverse()]))}return H}
/* b: the collector of js/cars.js, K its kinds of surface; side −1 left, +1 right */
export function rim(b,K,R,W,side,name,lite){const q=RIMS[name]||RIMS.ten,S=new T.Shape,D=.06,X=r=>q.dome?.5-.1*(r/.68)**2+(r<.2?.03:0):q.plain?.2+.14*Math.max(0,1-Math.abs(r-.4)/.18):.3+.17*(r/.68)**2.2;S.absarc(0,0,.69,0,Math.PI*2);for(const h of openings(q,lite)){const p=new T.Path;p.setFromPoints(h.map(v=>new T.Vector2(...v)));S.holes.push(p)}
  const g=new T.ExtrudeGeometry(S,{depth:D,curveSegments:lite?20:44,bevelEnabled:!lite,bevelSize:.008,bevelThickness:.01,bevelSegments:2}),P=g.attributes.position,N=g.attributes.normal,n=P.count,face=new Float32Array(n);
  for(let i=0;i<n;i++){const u=P.getX(i),v=P.getY(i),z=P.getZ(i),r=Math.hypot(u,v)||1e-4,nx=N.getX(i),ny=N.getY(i),nz=N.getZ(i),x=X(r)*W/R+z-D,s=-(X(r+.01)-X(r-.01))/.02*W/R*nz,a=nx+u/r*s,c=ny+v/r*s,l=Math.hypot(a,c,nz)||1;face[i]=nz>.35?1:0;P.setXYZ(i,side*x*R,v*R,-side*u*R);N.setXYZ(i,side*nz/l,c/l,-side*a/l)}
  const o=b.k.length;b.geo(g,K.rim);if(q.d)for(let i=0;i<n;i+=3)if(face[i]+face[i+1]+face[i+2]<1.5)for(let j=0;j<3;j++)b.k[o+i+j]=K.trim;g.dispose();
  const ax=new T.Matrix4().makeRotationZ(-Math.PI/2*side),put=(k,r,t,x,y=0,z=0,m=20)=>b.geo(new T.CylinderGeometry(r*R*.92,r*R,t,m),k,ax.clone().setPosition(side*x,y*R,z*R)),hub=X(.1)*W;
  if(!q.dome){put(K.chrome,.098,.012,hub+.006,0,0,lite?12:28);put(K.trim,.085,.014,hub+.009,0,0,lite?12:28);for(let i=0;i<q.nut;i++){const a=i/q.nut*Math.PI*2+Math.PI/2,r=q.nut>5?.165:.15;put(K.trim,.034,.006,X(r)*W+.003,Math.sin(a)*r,Math.cos(a)*r,10);put(K.chrome,.022,.016,X(r)*W+.008,Math.sin(a)*r,Math.cos(a)*r,6)}}else put(K.chrome,.07,.01,X(.05)*W+.002,0,0,lite?12:28);
  /* the brake: disc with its bell, darkness behind */const x0=W*.02;put(K.disc,.5,.018,x0,0,0,lite?16:36);put(K.trim,.24,.03,x0+.015,0,0,lite?12:24);put(K.trim,.655,.012,-W*.12,0,0,lite?16:30)}

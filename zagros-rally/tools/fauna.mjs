// Builds the animals of the town: rounded shapes melted together, turned into meshes and bound to small skeletons.
// node fauna.mjs <folder of the npm package meshoptimizer> <www/fauna.bin>
// Animals look along +z, stand on y = 0, sizes in metres. The file: length, JSON, then the arrays it names.
import fs from 'fs';import path from 'path';import {pathToFileURL} from 'url';
const [,,MO,OUT,ONLY]=process.argv;
const {MeshoptSimplifier:MS}=await import(pathToFileURL(path.resolve(MO,'meshopt_simplifier.js')));await MS.ready;
const {abs,min,max,sqrt,hypot,sin,cos,exp,round,floor,sign}=Math,clamp=(v,a,b)=>v<a?a:v>b?b:v;
/* ── noise ── */
const hs=(x,y,z)=>{let h=Math.imul(x,374761393)^Math.imul(y,668265263)^Math.imul(z,2147483647);h=Math.imul(h^h>>>13,1274126177);return((h^h>>>16)>>>0)/4294967296};
function noise(x,y,z){const i=floor(x),j=floor(y),k=floor(z),f=t=>t*t*(3-2*t),u=f(x-i),v=f(y-j),w=f(z-k),L=(a,b,t)=>a+(b-a)*t;return L(L(L(hs(i,j,k),hs(i+1,j,k),u),L(hs(i,j+1,k),hs(i+1,j+1,k),u),v),L(L(hs(i,j,k+1),hs(i+1,j,k+1),u),L(hs(i,j+1,k+1),hs(i+1,j+1,k+1),u),v),w)*2-1}
/* locks of wool: distance to scattered points */
function cells(x,y,z){const i=floor(x),j=floor(y),k=floor(z);let a=9;for(let c=-1;c<2;c++)for(let b=-1;b<2;b++)for(let e=-1;e<2;e++){const X=i+e,Y=j+b,Z=k+c,d=hypot(X+hs(X,Y,Z)-x,Y+hs(X+57,Y,Z)-y,Z+hs(X,Y+91,Z)-z);if(d<a)a=d}return a}
/* ── shapes ── */
const smin=(a,b,k)=>{if(k<=0)return min(a,b);const h=max(k-abs(a-b),0)/k;return min(a,b)-h*h*k*.25};
/* a cone with round ends; sx squeezes it sideways */
function cone(a,b,r1,r2,sx=1){const cx=(a[0]+b[0])/2,A=[(a[0]-cx)/sx,a[1],a[2]],B=[(b[0]-cx)/sx,b[1],b[2]],ba=[B[0]-A[0],B[1]-A[1],B[2]-A[2]],l2=ba[0]**2+ba[1]**2+ba[2]**2,rr=r1-r2,a2=l2-rr*rr,il=1/l2,m=min(1,sx);
  return(x,y,z)=>{const px=(x-cx)/sx-A[0],py=y-A[1],pz=z-A[2],q=px*ba[0]+py*ba[1]+pz*ba[2],w=q-l2,ex=px*l2-ba[0]*q,ey=py*l2-ba[1]*q,ez=pz*l2-ba[2]*q,x2=ex*ex+ey*ey+ez*ez,y2=q*q*l2,z2=w*w*l2,k=sign(rr)*rr*rr*x2;if(sign(w)*a2*z2>k)return(sqrt(x2+z2)*il-r2)*m;if(sign(q)*a2*y2<k)return(sqrt(x2+y2)*il-r1)*m;return((sqrt(x2*a2*il)+q*rr)*il-r1)*m}}
/* an egg; pitch turns it about x, roll about z, yaw about y */
function egg(c,r,pitch=0,roll=0,yaw=0){const cp=cos(pitch),sp=sin(pitch),cr=cos(roll),sr=sin(roll),cy=cos(yaw),sy=sin(yaw);return(x,y,z)=>{let X=x-c[0],Y=y-c[1],Z=z-c[2],t;t=cy*X-sy*Z;Z=sy*X+cy*Z;X=t;t=cr*X+sr*Y;Y=-sr*X+cr*Y;X=t;t=cp*Y+sp*Z;Z=-sp*Y+cp*Z;Y=t;const a=hypot(X/r[0],Y/r[1],Z/r[2]),b=hypot(X/r[0]**2,Y/r[1]**2,Z/r[2]**2);return b<1e-9?-min(...r):a*(a-1)/b}}
const nrm=v=>{const l=hypot(...v)||1;return v.map(q=>q/l)},crs=(a,b)=>[a[1]*b[2]-a[2]*b[1],a[2]*b[0]-a[0]*b[2],a[0]*b[1]-a[1]*b[0]];
/* ── what a surface is made of: [red,green,blue] of its own, or a share of the coat: A = main colour, B = second, C = third ── */
const srgb=h=>{const n=parseInt(h.slice(1),16),f=v=>{v/=255;return v<.04045?v/12.92:((v+.055)/1.055)**2.4};return[f(n>>16),f(n>>8&255),f(n&255)]};
const M={A:{s:[1,0,0]},B:{s:[0,1,0]},C:{s:[0,0,1]},nose:{c:srgb('#1a1412'),g:.6},hoof:{c:srgb('#2b2420'),g:.35},eye:{c:srgb('#120a05'),g:1},amber:{c:srgb('#8a5a14'),g:1},pink:{c:srgb('#b98a7a'),g:.25},horn:{c:srgb('#4b4136'),g:.4},comb:{c:srgb('#b3120d'),g:.35},beak:{c:srgb('#b98f3c'),g:.45},leg:{c:srgb('#b8923e'),g:.35},bill:{c:srgb('#2e2b2a'),g:.45},cere:{c:srgb('#d9d3cb'),g:.2},coral:{c:srgb('#a8322a'),g:.3},orange:{c:srgb('#c2551a'),g:1},claw:{c:srgb('#2a211b'),g:.4},hole:{c:srgb('#0c0706'),g:.25},brown:{c:srgb('#4a2a12'),g:1},gold:{c:srgb('#7d5a22'),g:1},green:{c:srgb('#7c7a30'),g:1},hazel:{c:srgb('#6e451b'),g:1},skin:{c:srgb('#2a1d17'),g:.3},rose:{c:srgb('#9c6257'),g:.35},pale:{c:srgb('#cfc3b2'),g:.05},cream:{c:srgb('#e6dcc8'),g:.05},mais:{c:srgb('#c79a2e'),g:.45},bar:{c:srgb('#3a2018'),g:.05}};

class Body{
  constructor(n,o){Object.assign(this,{n,sh:[],tubes:[],ex:[],J:[],par:[],h:.02,soft:.012,lod:[2400,800,240],hF:p=>p,hk:1},o)}
  /* a joint: name, parent, place */
  joint(...L){this.id={};L.forEach(([n,p,at],i)=>{this.id[n]=i;this.par.push(p===null?-1:this.id[p]);this.J.push(at)})}
  /* the head as a whole a little nearer and smaller: [right, up, forward, size] */
  headAt(dx,dy,dz,s){const j=this.J[this.id.head],o=[...j],n=[j[0]+dx,j[1]+dy,j[2]+dz],F=p=>[(p[0]-o[0])*s+n[0],(p[1]-o[1])*s+n[1],(p[2]-o[2])*s+n[2]];this.hF=F;this.hk=s;for(const q of this.sh)if(q.b===this.id.head||this.par[q.b]===this.id.head){const f=q.f;q.f=(x,y,z)=>f((x-n[0])/s+o[0],(y-n[1])/s+o[1],(z-n[2])/s+o[2])*s;q.k*=s}for(const i of['head','earL','earR'])if(this.id[i]!==undefined)this.J[this.id[i]]=F(this.J[this.id[i]])}
  add(b,m,f,k=.03,s){this.sh.push({b:this.id[b],m:M[m],f,k,s:s||this.soft});return this}
  /* the same on both sides; b without L/R */
  two(b,m,mk,k,s){for(const q of[1,-1])this.add(this.id[b+'L']===undefined?b:b+(q>0?'L':'R'),m,mk(q),k,s);return this}
  /* thin round things of their own: toes, shanks, beaks */
  /* flat = how thick a feather is across, compared with its width */
  tube(m,pts,sides=6,flat=0){this.tubes.push({flat,m:M[m],pts:pts.map(([x,y,z,r,b,b2,w])=>({p:b==='head'?()=>this.hF([x,y,z]):[x,y,z],r,b:this.id[b],b2:b2===undefined?this.id[b]:this.id[b2],w:w||0})),sides});return this}
  tubes2(m,mk,sides){for(const q of[1,-1])this.tube(m,mk(q,q>0?'L':'R'),sides);return this}
  /* small sharp things on the skin of the head, made only for the near bodies: they find the skin by themselves */
  skin(p,d){const q=p.map((v,i)=>v+d[i]*this.tall*.25);for(let i=0;i<90;i++){const D=this.d(...q);if(D<this.tall*2e-4)break;for(let k=0;k<3;k++)q[k]-=d[k]*max(D*.8,this.tall*1e-4)}return q}
  onto(p){p=[...p];for(let i=0;i<8;i++){const D=this.d(...p),g=this.grad(...p);for(let k=0;k<3;k++)p[k]-=g[k]*D}return p}
  part(b,m,ao=.95){const g={P:[],N:[],C:[],X:[]};g.v=(p,n,mm=m,a=ao)=>{g.P.push(...p);g.N.push(...n);g.C.push({b:[this.id[b],0,0,0],w:[1,0,0,0],c:mm.c?[...mm.c,1,0,0,mm.g]:[0,0,0,0,mm.s[1],mm.s[2],0],ao:a});return g.P.length/3-1};return g}
  /* eyes: place, looking direction, size; o = iris colour, pupil half width and height as angles, lid material */
  eyes(c,d,r,o={}){for(const q of[1,-1])this.ex.push(l=>{if(l>1)return null;const D=nrm([d[0]*q,d[1],d[2]]),R=r*this.hk,s=this.skin(this.hF([c[0]*q,c[1],c[2]]),D),e=s.map((v,i)=>v-D[i]*R*(o.deep??.6)),w=nrm(crs([0,1,0],D)),u=crs(D,w),g=this.part('head',M.eye,1),at=(a,f)=>{const n=[0,1,2].map(i=>D[i]*cos(a)+sin(a)*(cos(f)*w[i]+sin(f)*u[i]));return[e.map((v,i)=>v+n[i]*R),n]},K=l?7:14,[pw,ph]=o.pupil||[.45,.45],iris=o.iris||M.amber,rings=l?[[0,l&&o.pale?iris:M.eye],[.8,o.pale?iris:M.eye],[1.75,M.eye]]:[[0,M.eye],[f=>1/hypot(cos(f)/pw,sin(f)/ph),M.eye],[f=>1/hypot(cos(f)/pw,sin(f)/ph)+.03,iris],[.98,iris],[1.03,M.eye],[1.8,M.eye]];
      rings.forEach(([a,m],i)=>{for(let j=0;j<K;j++){const f=j/K*6.283185;g.v(...at(typeof a==='number'?a:a(f),f),m)}if(i)for(let j=0;j<K;j++){const A=(i-1)*K+j,B=(i-1)*K+(j+1)%K;g.X.push(A,A+K,B,B,A+K,B+K)}});
      /* lids */if(!l){const m=o.lid||M.nose,S=5,o0=g.P.length/3,th=o.th??.2;for(let j=0;j<K;j++){const f=j/K*6.283185,up=max(0,sin(f)),a=(o.open??1.32)-.42*up,[p,n]=at(a,f),t=[0,1,2].map(i=>-sin(a)*D[i]+cos(a)*(cos(f)*w[i]+sin(f)*u[i])),k=R*(th+.12*up);for(let i=0;i<S;i++){const b=i/S*6.283185,N=[0,1,2].map(x=>n[x]*cos(b)+t[x]*sin(b));g.v(p.map((v,x)=>v+N[x]*k),N,m,.8)}}for(let j=0;j<K;j++)for(let i=0;i<S;i++){const A=o0+j*S+i,B=o0+j*S+(i+1)%S,C=o0+(j+1)%K*S+i,E=o0+(j+1)%K*S+(i+1)%S;g.X.push(A,C,B,B,C,E)}}
      return g});return this}
  /* a flat spot such as a nostril: place, direction, half width, half height, turn */
  spot(m,c,d,rx,ry,t=0){for(const q of[1,-1])this.ex.push(l=>{if(l)return null;const D=nrm([d[0]*q,d[1],d[2]]),w=nrm(crs([0,1,0],D)),u=crs(D,w),o=this.hF([c[0]*q,c[1],c[2]]),g=this.part('head',M[m],.8),put=(x,y)=>{const a=x*cos(t*q)-y*sin(t*q),b=x*sin(t*q)+y*cos(t*q),p=this.skin(o.map((v,i)=>v+w[i]*a*this.hk+u[i]*b*this.hk),D),n=this.grad(...p);return g.v(p.map((v,i)=>v+n[i]*this.tall*9e-4),n)};put(0,0);for(let j=0;j<9;j++)put(cos(j/9*6.283)*rx,sin(j/9*6.283)*ry);for(let j=0;j<9;j++)g.X.push(0,1+j,1+(j+1)%9);return g});return this}
  /* a thin dark line such as a mouth */
  line(m,L,w,both=1){for(const q of both?[1,-1]:[1])this.ex.push(l=>{if(l)return null;const P=[];for(let i=0;i<L.length-1;i++)for(let k=0;k<3;k++)P.push(L[i].map((v,x)=>v+(L[i+1][x]-v)*k/3));P.push(L[L.length-1]);const Q=P.map(p=>this.onto(this.hF([p[0]*q,p[1],p[2]]))),g=this.part('head',M[m],.8);Q.forEach((p,i)=>{const a=Q[max(0,i-1)],b=Q[min(Q.length-1,i+1)],n=this.grad(...p),s=nrm(crs(n,nrm(b.map((v,x)=>v-a[x])))),k=w*this.hk*(i===0||i===Q.length-1?.25:1);for(const e of[1,-1])g.v(p.map((v,x)=>v+s[x]*k*e+n[x]*this.tall*8e-4),n);if(i){const A=(i-1)*2;g.X.push(A,A+2,A+1,A+1,A+2,A+3)}});return g});return this}
  /* a smooth lump with a border of its own: the leather of a nose */
  ball(m,c,r,pitch=0){this.ex.push(l=>{if(l>1)return null;const g=this.part('head',M[m],.95),A=l?4:7,K=l?6:12,o=this.hF(c),k=this.hk;for(let i=0;i<=A;i++)for(let j=0;j<K;j++){const a=i/A*3.14159,f=j/K*6.283185,x=sin(a)*cos(f),y=cos(a),z=sin(a)*sin(f),Y=y*r[1],Z=z*r[2],ny=y/r[1],nz=z/r[2],cp=cos(pitch),sp=sin(pitch);g.v([o[0]+x*r[0]*k,o[1]+(cp*Y-sp*Z)*k,o[2]+(sp*Y+cp*Z)*k],nrm([x/r[0],cp*ny-sp*nz,sp*ny+cp*nz]));if(i<A){const a0=i*K+j,b0=i*K+(j+1)%K;g.X.push(a0,b0,a0+K,b0,b0+K,a0+K)}}return g});return this}
  d(x,y,z){let D=1e9;for(const s of this.sh)D=smin(D,s.f(x,y,z),s.k);return this.rough?D-this.rough(x,y,z,this):D}
  grad(x,y,z,e=this.h*.35){const a=this.d(x+e,y,z)-this.d(x-e,y,z),b=this.d(x,y+e,z)-this.d(x,y-e,z),c=this.d(x,y,z+e)-this.d(x,y,z-e),l=hypot(a,b,c)||1;return[a/l,b/l,c/l]}
  /* surface nets */
  mesh(){
    const h=this.h,[x0,y0,z0,x1,y1,z1]=this.box,nx=round((x1-x0)/h)+1,ny=round((y1-y0)/h)+1,nz=round((z1-z0)/h)+1,F=new Float32Array(nx*ny*nz),id=(i,j,k)=>(k*ny+j)*nx+i;
    /* coarse first: far from the skin nothing needs to be exact */const S=4;for(let k=0;k<nz;k+=S)for(let j=0;j<ny;j+=S)for(let i=0;i<nx;i+=S){const v=this.d(x0+(i+1.5)*h,y0+(j+1.5)*h,z0+(k+1.5)*h),far=abs(v)>h*S*1.6;for(let c=k;c<min(k+S,nz);c++)for(let b=j;b<min(j+S,ny);b++)for(let a=i;a<min(i+S,nx);a++)F[id(a,b,c)]=far?v:this.d(x0+a*h,y0+b*h,z0+c*h)}
    const V=[],vi=new Int32Array(nx*ny*nz).fill(-1),I=[];
    for(let k=0;k<nz-1;k++)for(let j=0;j<ny-1;j++)for(let i=0;i<nx-1;i++){let m=0;const g=[];for(let c=0;c<8;c++){const v=F[id(i+(c&1),j+(c>>1&1),k+(c>>2))];g.push(v);if(v<0)m|=1<<c}if(m===0||m===255)continue;let n=0,X=0,Y=0,Z=0;for(const[a,b]of[[0,1],[2,3],[4,5],[6,7],[0,2],[1,3],[4,6],[5,7],[0,4],[1,5],[2,6],[3,7]]){if((g[a]<0)===(g[b]<0))continue;const t=g[a]/(g[a]-g[b]);X+=(a&1)+((b&1)-(a&1))*t;Y+=(a>>1&1)+((b>>1&1)-(a>>1&1))*t;Z+=(a>>2)+((b>>2)-(a>>2))*t;n++}vi[id(i,j,k)]=V.length/3;V.push(x0+(i+X/n)*h,y0+(j+Y/n)*h,z0+(k+Z/n)*h)}
    const Q=(a,b,c,d,f)=>{if(a<0||b<0||c<0||d<0)return;f?I.push(a,b,c,a,c,d):I.push(a,c,b,a,d,c)};
    for(let k=1;k<nz-1;k++)for(let j=1;j<ny-1;j++)for(let i=1;i<nx-1;i++){const a=F[id(i,j,k)]<0;if(a!==F[id(i+1,j,k)]<0)Q(vi[id(i,j-1,k-1)],vi[id(i,j,k-1)],vi[id(i,j,k)],vi[id(i,j-1,k)],a);if(a!==F[id(i,j+1,k)]<0)Q(vi[id(i-1,j,k-1)],vi[id(i-1,j,k)],vi[id(i,j,k)],vi[id(i,j,k-1)],a);if(a!==F[id(i,j,k+1)]<0)Q(vi[id(i-1,j-1,k)],vi[id(i,j-1,k)],vi[id(i,j,k)],vi[id(i-1,j,k)],a)}
    /* onto the skin */for(let v=0;v<V.length;v+=3)for(let q=0;q<4;q++){const x=V[v],y=V[v+1],z=V[v+2],D=this.d(x,y,z);if(abs(D)<h*.004)break;const g=this.grad(x,y,z);const s=clamp(D,-h*.6,h*.6);V[v]-=g[0]*s;V[v+1]-=g[1]*s;V[v+2]-=g[2]*s}
    return{V:new Float32Array(V),I:new Uint32Array(I)}}
  /* everything a corner of the mesh needs to know */
  corner(p,n){const D=[];let lo=1e9;for(const s of this.sh){const d=s.f(...p);D.push(d);if(d<lo)lo=d}const W=new Map(),c=[0,0,0,0,0,0,0],o={};let t=0;this.sh.forEach((s,i)=>{const w=exp(-(D[i]-lo)/s.s);if(w>.02)W.set(s.b,max(W.get(s.b)||0,w));const e=exp(-(D[i]-lo)/(s.m.c?this.h*.12:this.h*.35));if(e<1e-4)return;t+=e;const m=s.m;if(m.c){c[0]+=m.c[0]*e;c[1]+=m.c[1]*e;c[2]+=m.c[2]*e;c[3]+=e;c[6]+=m.g*e}else{c[4]+=m.s[1]*e;c[5]+=m.s[2]*e}});for(let i=0;i<7;i++)c[i]/=t;if(c[3]>.01){c[0]/=c[3];c[1]/=c[3];c[2]/=c[3]}
    let L=[...W].sort((a,b)=>b[1]-a[1]).slice(0,4);const S=L.reduce((a,b)=>a+b[1],0);L=L.map(([b,w])=>[b,w/S]);while(L.length<4)L.push([0,0]);
    /* how open the place is */let ao=1;for(const[q,k]of[[1.5,.3],[4,.3],[9,.25]]){const h=this.h*q,d=this.d(p[0]+n[0]*h,p[1]+n[1]*h,p[2]+n[2]*h);ao-=k*clamp(1-d/h,0,1)}ao*=.72+.28*clamp(p[1]/(this.tall*.45),0,1)*1;ao*=1-.18*max(0,-n[1]);
    if(this.paint)this.paint(p,n,c);return{b:L.map(q=>q[0]),w:L.map(q=>q[1]),c,ao:clamp(ao,.12,1)}}
  build(){
    const t0=Date.now(),{V,I}=this.mesh(),L=[];const N=new Float32Array(V.length);for(let v=0;v<V.length;v+=3)N.set(this.grad(V[v],V[v+1],V[v+2]),v);
    /* colour borders and eyes must survive the thinning */const At=new Float32Array(V.length/3*4);for(let v=0;v<V.length/3;v++){const q=this.corner([V[v*3],V[v*3+1],V[v*3+2]],[N[v*3],N[v*3+1],N[v*3+2]]);At[v*4]=q.c[3];At[v*4+1]=q.c[4];At[v*4+2]=q.c[5];At[v*4+3]=q.c[0]*2}
    this.lod.forEach((T,l)=>{let tr=0;const tb=[];for(const t of this.tubes){for(const q of t.pts)if(typeof q.p==='function')q.p=q.p();if(l===2&&t.pts.length>2&&t.pts[0].r<.004||l>0&&t.pts[0].r<.001)continue;tb.push(t)}const [ix,er]=MS.simplifyWithAttributes(I,V,3,At,4,[.05,.05,.05,.03].map(q=>q*(l?.6:1)),null,min(T*3,I.length),1,[]);
      const map=new Map(),P=[],Nn=[],X=[],add=v=>{let i=map.get(v);if(i===undefined){map.set(v,i=P.length/3);P.push(V[v*3],V[v*3+1],V[v*3+2]);Nn.push(N[v*3],N[v*3+1],N[v*3+2])}return i};for(const v of ix)X.push(add(v));
      const C=[];for(let v=0;v<P.length/3;v++)C.push(this.corner(P.slice(v*3,v*3+3),Nn.slice(v*3,v*3+3)));
      for(const t of tb){const s=l===0?t.sides:l===1?max(3,t.sides-2):3,o=P.length/3,K=t.pts;for(let i=0;i<K.length;i++){const a=K[max(0,i-1)].p,b=K[min(K.length-1,i+1)].p,d=[b[0]-a[0],b[1]-a[1],b[2]-a[2]],q=hypot(...d);d.forEach((_,e)=>d[e]/=q);let u=t.flat?[1,0,0]:abs(d[1])>.8?[1,0,0]:[0,1,0];let w=[d[1]*u[2]-d[2]*u[1],d[2]*u[0]-d[0]*u[2],d[0]*u[1]-d[1]*u[0]],m=hypot(...w);w=w.map(e=>e/m);u=[w[1]*d[2]-w[2]*d[1],w[2]*d[0]-w[0]*d[2],w[0]*d[1]-w[1]*d[0]];
          for(let j=0;j<s;j++){const e=j/s*6.283185,fl=t.flat||1,o3=[0,1,2].map(q=>w[q]*cos(e)+u[q]*sin(e)*fl),n=t.flat?nrm([0,1,2].map(q=>w[q]*cos(e)*fl+u[q]*sin(e))):o3;P.push(...K[i].p.map((v,q)=>v+o3[q]*K[i].r));Nn.push(...n);const m=t.m;C.push({b:[K[i].b,K[i].b2,0,0],w:[1-K[i].w,K[i].w,0,0],c:m.c?[...m.c,1,0,0,m.g]:[0,0,0,0,m.s[1],m.s[2],0],ao:.85})}}
        for(let i=0;i<K.length-1;i++)for(let j=0;j<s;j++){const a=o+i*s+j,b=o+i*s+(j+1)%s;X.push(a,b,a+s,b,b+s,a+s)}}
      L.push({P,N:Nn,C,X,er})});
    console.log(this.n.padEnd(8),'grid',V.length/3,'→',L.map(l=>l.X.length/3+' tris/'+l.P.length/3+' v').join(', '),((Date.now()-t0)/1000).toFixed(1)+' s');return L}
}
/* legs that take the skeleton's joints: [hip,knee,hock,foot] on the left side */
function quad(B,j){const m=p=>[-p[0],p[1],p[2]];B.joint(['pel',null,j.pel],['chest','pel',j.mid],['neck','chest',j.neck],['head','neck',j.head],['t1','pel',j.t1],['t2','t1',j.t2],...['L','R'].flatMap(s=>{const f=s==='L'?p=>p:m;return[['fa'+s,'chest',f(j.f[0])],['fb'+s,'fa'+s,f(j.f[1])],['fc'+s,'fb'+s,f(j.f[2])],['ha'+s,'pel',f(j.h[0])],['hb'+s,'ha'+s,f(j.h[1])],['hc'+s,'hb'+s,f(j.h[2])]]}),['earL','head',j.ear],['earR','head',m(j.ear)]);B.ft=[j.f[3],j.h[3]]}
const X=(q,p)=>[p[0]*q,p[1],p[2]],A_={};const make=(n,o)=>A_[n]=new Body(n,o);

/* ── the fat-tailed sheep of the region: white wool, dark face and legs, long hanging ears ── */
{const b=make('sheep',{box:[-.3,-.02,-.66,.3,1.02,.88],h:.0088,tall:.95,soft:.02,lod:[7000,1700,320]});
 const F=[[.095,.47,.235],[.1,.36,.165],[.088,.2,.2],[.088,0,.215]],H=[[.09,.53,-.29],[.105,.41,-.2],[.09,.245,-.365],[.09,0,-.33]];
 quad(b,{pel:[0,.62,-.25],mid:[0,.6,.02],neck:[0,.64,.3],head:[0,.8,.47],t1:[0,.62,-.42],t2:[0,.5,-.49],f:F,h:H,ear:[.05,.83,.47]});
 b.add('pel','A',egg([0,.555,-.24],[.195,.205,.23]),.05,.06).add('chest','A',egg([0,.53,.02],[.21,.225,.29]),.06,.06).add('chest','A',egg([0,.53,.21],[.175,.205,.18]),.06,.05).add('neck','A',cone([0,.61,.27],[0,.72,.39],.125,.085),.07,.04);
 b.add('t1','A',egg([0,.52,-.475],[.115,.14,.065],-.15),.05,.03).add('t2','A',egg([0,.41,-.475],[.06,.075,.035]),.03,.03);
 b.two('ha','A',q=>cone(X(q,[.1,.52,-.26]),X(q,H[1]),.105,.05),.05).two('hb','C',q=>cone(X(q,H[1]),X(q,H[2]),.046,.024),.03).two('hc','C',q=>cone(X(q,H[2]),X(q,[.09,.05,-.34]),.023,.019),.015).two('hc','hoof',q=>cone(X(q,[.09,.028,-.332]),X(q,[.09,.012,-.31]),.024,.02,1.05),.006);
 b.two('fa','A',q=>cone(X(q,F[0]),X(q,F[1]),.085,.045),.05).two('fb','C',q=>cone(X(q,F[1]),X(q,F[2]),.04,.024),.03).two('fc','C',q=>cone(X(q,F[2]),X(q,[.088,.05,.2]),.0235,.018),.015).two('fc','hoof',q=>cone(X(q,[.088,.028,.21]),X(q,[.088,.012,.232]),.0235,.02,1.05),.006);
 b.two('fb','C',q=>egg(X(q,F[2]),[.025,.031,.027]),.012).two('hb','C',q=>egg(X(q,[.09,.25,-.372]),[.0225,.033,.029]),.012).two('fc','C',q=>egg(X(q,[.088,.07,.203]),[.0215,.022,.023]),.01).two('hc','C',q=>egg(X(q,[.09,.07,-.338]),[.0215,.022,.023]),.01);
 b.add('head','B',egg([0,.815,.5],[.06,.07,.085],.5),.035,.02).add('head','B',cone([0,.8,.54],[0,.7,.665],.05,.036,.86),.03).add('head','B',egg([0,.79,.595],[.03,.034,.08],.72),.02).add('head','B',cone([0,.75,.53],[0,.67,.645],.04,.024,.8),.02).two('head','B',q=>egg(X(q,[.026,.765,.535]),[.028,.042,.05],.5),.02).add('head','B',egg([0,.694,.683],[.034,.026,.028],.6),.012).add('head','B',egg([0,.664,.652],[.022,.015,.024],.7),.008).two('head','B',q=>egg(X(q,[.041,.82,.548]),[.017,.018,.026],.4),.014).add('head','A',egg([0,.875,.455],[.055,.04,.06]),.03,.02);
 b.two('ear','B',q=>cone(X(q,[.056,.84,.472]),X(q,[.098,.775,.482]),.016,.028,.5),.012).two('ear','B',q=>cone(X(q,[.098,.775,.482]),X(q,[.112,.7,.5]),.028,.011,.5),.012);
 b.eyes([.03,.817,.549],[.9,.1,.42],.0142,{iris:M.gold,pupil:[.66,.24],lid:M.skin}).spot('hole',[.013,.692,.69],[.42,-.12,.88],.0075,.0034,.75).line('hole',[[0,.676,.702],[.018,.679,.687],[.028,.69,.655],[.03,.701,.622]],.0016);
 b.headAt(0,-.015,-.03,.96);
 b.rough=(x,y,z,s)=>{/* wool stands off in locks where the coat is A */const f=clamp((y-.36)/.1,0,1)*clamp((z<.4?1:0)+(y-.84)/.05*(z<.52?1:0),0,1),g=max(clamp((.4-z)/.05,0,1),(y>.86&&z<.5)?1:0)*f;return g>0?g*(.013-.022*cells(x*17,y*17,z*17)+.004*noise(x*40,y*40,z*40)):0}}

/* ── black goat with long ears, beard and horns laid back ── */
{const b=make('goat',{box:[-.24,-.02,-.62,.24,1.14,.86],h:.0084,tall:.95,soft:.018,lod:[7000,1700,320]});
 const F=[[.075,.5,.235],[.08,.385,.165],[.075,.21,.2],[.075,0,.215]],H=[[.075,.56,-.27],[.09,.43,-.19],[.075,.265,-.355],[.075,0,-.32]];
 quad(b,{pel:[0,.63,-.25],mid:[0,.62,0],neck:[0,.67,.29],head:[0,.87,.47],t1:[0,.68,-.38],t2:[0,.74,-.45],f:F,h:H,ear:[.045,.89,.46]});
 b.add('pel','A',egg([0,.575,-.24],[.115,.135,.17]),.05,.05).add('pel','A',cone([0,.56,-.2],[0,.545,.02],.125,.145,.92),.05,.06).add('chest','A',egg([0,.55,.1],[.13,.17,.21]),.05,.05).add('chest','A',cone([0,.685,.2],[0,.69,-.24],.04,.04),.06,.05).add('neck','A',cone([0,.6,.27],[0,.82,.44],.095,.056,.8),.06,.035);
 b.add('t1','A',cone([0,.675,-.39],[0,.735,-.44],.024,.022),.02).add('t2','A',cone([0,.735,-.44],[0,.79,-.465],.022,.01),.01);
 b.two('ha','A',q=>cone(X(q,[.07,.56,-.25]),X(q,H[1]),.085,.045),.05).two('hb','A',q=>cone(X(q,H[1]),X(q,H[2]),.042,.023),.03).two('hc','B',q=>cone(X(q,H[2]),X(q,[.075,.05,-.33]),.022,.0185),.015).two('hc','hoof',q=>cone(X(q,[.075,.028,-.322]),X(q,[.075,.012,-.3]),.0225,.019,1.05),.006);
 b.two('fa','A',q=>cone(X(q,F[0]),X(q,F[1]),.07,.042),.05).two('fb','A',q=>cone(X(q,F[1]),X(q,F[2]),.038,.0235),.03).two('fc','B',q=>cone(X(q,F[2]),X(q,[.075,.05,.2]),.023,.018),.015).two('fc','hoof',q=>cone(X(q,[.075,.028,.21]),X(q,[.075,.012,.232]),.0225,.019,1.05),.006);
 b.two('fb','A',q=>egg(X(q,F[2]),[.024,.03,.026]),.012).two('hb','A',q=>egg(X(q,[.075,.27,-.362]),[.0215,.032,.028]),.012).two('fc','B',q=>egg(X(q,[.075,.07,.203]),[.0205,.022,.022]),.01).two('hc','B',q=>egg(X(q,[.075,.07,-.328]),[.0205,.022,.022]),.01);
 b.add('head','A',egg([0,.885,.5],[.053,.06,.078],.45),.03,.02).add('head','A',cone([0,.87,.54],[0,.79,.665],.044,.032,.86),.03).add('head','A',cone([0,.825,.53],[0,.757,.645],.035,.022,.8),.02).two('head','A',q=>egg(X(q,[.021,.838,.532]),[.026,.038,.046],.5),.018).add('head','A',egg([0,.785,.681],[.03,.024,.026],.6),.012).add('head','A',egg([0,.757,.652],[.02,.014,.022],.7),.008).two('head','A',q=>egg(X(q,[.036,.893,.545]),[.0155,.016,.024],.4),.013).add('head','A',cone([0,.735,.635],[0,.645,.615],.018,.004,.7),.012);
 b.two('head','horn',q=>cone(X(q,[.022,.93,.48]),X(q,[.034,1.0,.43]),.0175,.015,.85),.006).two('head','horn',q=>cone(X(q,[.034,1.0,.43]),X(q,[.055,1.035,.36]),.015,.0115,.85),.004).two('head','horn',q=>cone(X(q,[.055,1.035,.36]),X(q,[.082,1.03,.285]),.0115,.0045,.85),.004);
 b.two('ear','B',q=>cone(X(q,[.05,.902,.465]),X(q,[.085,.83,.478]),.014,.025,.45),.01).two('ear','B',q=>cone(X(q,[.085,.83,.478]),X(q,[.1,.75,.495]),.025,.01,.45),.01);
 b.eyes([.026,.89,.545],[.9,.12,.42],.0138,{iris:M.gold,pupil:[.66,.22],lid:M.skin}).spot('hole',[.011,.787,.692],[.42,-.12,.88],.007,.0032,.75).line('hole',[[0,.767,.7],[.016,.77,.685],[.025,.781,.654],[.027,.792,.622]],.0015);
 b.rough=(x,y,z)=>{/* long hair hangs in strands */const g=clamp((y-.3)/.12,0,1)*clamp((.36-z)/.1,0,1);return g*(.007*noise(x*30,y*7,z*42)+.004*noise(x*60,y*16,z*80))}}

/* ── village cow ── */
{const b=make('cow',{box:[-.5,-.02,-1.2,.5,1.62,1.62],h:.0145,tall:1.35,soft:.035,lod:[7600,1800,340]});
 const F=[[.2,.9,.52],[.21,.69,.4],[.19,.385,.455],[.19,0,.48]],H=[[.19,1.02,-.6],[.23,.76,-.42],[.19,.5,-.735],[.19,0,-.67]];
 quad(b,{pel:[0,1.16,-.55],mid:[0,1.12,0],neck:[0,1.14,.62],head:[0,1.33,1.02],t1:[0,1.2,-.86],t2:[0,.82,-.94],f:F,h:H,ear:[.115,1.37,1.03]});
 b.add('pel','A',egg([0,1.05,-.58],[.25,.24,.3]),.1,.1).add('pel','A',cone([0,.95,-.35],[0,.93,.05],.3,.33,.98),.12,.12).add('chest','A',egg([0,.94,.28],[.3,.35,.38]),.12,.1).add('chest','A',egg([0,.88,.58],[.19,.27,.2]),.1,.08).add('chest','A',cone([0,1.24,.48],[0,1.22,-.6],.075,.07),.12,.1).two('pel','A',q=>egg(X(q,[.2,1.17,-.52]),[.055,.05,.08]),.1,.06).add('neck','A',cone([0,1.08,.64],[0,1.27,1.0],.21,.125,.62),.12,.07).add('neck','A',cone([0,.88,.72],[0,1.1,1.02],.05,.04,.5),.1,.06);
 b.add('pel','pink',egg([0,.62,-.44],[.13,.1,.15]),.05,.04).two('pel','pink',q=>cone(X(q,[.055,.56,-.4]),X(q,[.06,.49,-.4]),.02,.013),.02);
 b.add('t1','A',cone([0,1.2,-.88],[0,.84,-.955],.036,.022),.03,.03).add('t2','A',cone([0,.84,-.955],[0,.56,-.95],.02,.016),.02).add('t2','B',cone([0,.56,-.95],[0,.38,-.945],.03,.02),.03);
 b.two('ha','A',q=>cone(X(q,[.17,1.0,-.56]),X(q,H[1]),.2,.1),.1,.05).two('hb','A',q=>cone(X(q,H[1]),X(q,H[2]),.092,.05),.06).two('hc','B',q=>cone(X(q,H[2]),X(q,[.19,.13,-.695]),.048,.036),.03).two('hc','B',q=>cone(X(q,[.19,.13,-.695]),X(q,[.19,.075,-.67]),.042,.042),.02).two('hc','hoof',q=>cone(X(q,[.19,.055,-.66]),X(q,[.19,.028,-.63]),.05,.042,1.08),.01);
 b.two('fa','A',q=>cone(X(q,F[0]),X(q,F[1]),.15,.085),.09,.05).two('fb','A',q=>cone(X(q,F[1]),X(q,F[2]),.078,.05),.05).two('fc','B',q=>cone(X(q,F[2]),X(q,[.19,.13,.455]),.048,.035),.03).two('fc','B',q=>cone(X(q,[.19,.13,.455]),X(q,[.19,.075,.475]),.042,.042),.02).two('fc','hoof',q=>cone(X(q,[.19,.055,.485]),X(q,[.19,.028,.515]),.05,.042,1.08),.01);
 b.two('fb','A',q=>egg(X(q,F[2]),[.053,.066,.056]),.03).two('hb','A',q=>egg(X(q,[.19,.51,-.745]),[.046,.072,.056]),.03);
 b.add('head','A',egg([0,1.35,1.06],[.112,.118,.15],.45),.06,.04).add('head','A',cone([0,1.33,1.14],[0,1.14,1.385],.1,.074,.92),.05).add('head','A',cone([0,1.24,1.1],[0,1.08,1.34],.075,.05,.8),.04).two('head','A',q=>egg(X(q,[.055,1.255,1.125]),[.05,.08,.09],.45),.04).add('head','pink',egg([0,1.112,1.432],[.077,.055,.044],.6),.022).add('head','pink',egg([0,1.066,1.395],[.052,.028,.045],.6),.018).two('head','A',q=>egg(X(q,[.083,1.35,1.15]),[.035,.034,.046],.4),.026).add('head','A',egg([0,1.455,1.055],[.055,.03,.05]),.03);
 b.two('head','horn',q=>cone(X(q,[.075,1.45,1.02]),X(q,[.145,1.5,1.03]),.024,.019),.01).two('head','horn',q=>cone(X(q,[.145,1.5,1.03]),X(q,[.17,1.565,1.075]),.019,.0075),.006).two('ear','B',q=>egg(X(q,[.185,1.368,1.0]),[.088,.043,.019],0,-q*.18),.02).two('ear','pale',q=>egg(X(q,[.195,1.368,1.013]),[.062,.026,.011],0,-q*.18),.002);
 b.eyes([.062,1.346,1.152],[.89,.1,.44],.0265,{iris:M.brown,pupil:[.7,.42],lid:M.skin}).spot('hole',[.036,1.13,1.465],[.5,.05,.86],.0145,.0078,.75).line('hole',[[0,1.077,1.462],[.04,1.079,1.44],[.064,1.092,1.395],[.07,1.112,1.345]],.0034)}

/* ── donkey ── */
{const b=make('donkey',{box:[-.36,-.02,-.9,.36,1.52,1.36],h:.0125,tall:1.15,soft:.03,lod:[7000,1700,320]});
 const F=[[.13,.74,.4],[.14,.6,.31],[.125,.34,.35],[.125,0,.375]],H=[[.13,.86,-.42],[.15,.64,-.3],[.125,.42,-.54],[.125,0,-.49]];
 quad(b,{pel:[0,.96,-.4],mid:[0,.93,0],neck:[0,.94,.44],head:[0,1.2,.8],t1:[0,.98,-.62],t2:[0,.74,-.72],f:F,h:H,ear:[.05,1.28,.78]});
 b.add('pel','A',egg([0,.87,-.4],[.18,.185,.24]),.08,.08).add('pel','A',cone([0,.82,-.24],[0,.79,.06],.2,.215,.92),.1,.1).add('chest','A',egg([0,.79,.24],[.19,.24,.25]),.1,.08).add('chest','A',cone([0,.99,.3],[0,.97,-.42],.05,.055),.08,.08).add('neck','A',cone([0,.86,.42],[0,1.17,.76],.165,.095,.62),.1,.06).add('neck','B',cone([0,1.02,.36],[0,1.29,.74],.035,.03,.45),.03,.05);
 b.add('t1','A',cone([0,.97,-.62],[0,.76,-.715],.026,.018),.03,.03).add('t2','A',cone([0,.76,-.715],[0,.58,-.73],.017,.013),.02).add('t2','B',cone([0,.58,-.73],[0,.38,-.725],.026,.018),.02);
 b.two('ha','A',q=>cone(X(q,[.115,.84,-.39]),X(q,H[1]),.15,.075),.08,.04).two('hb','A',q=>cone(X(q,H[1]),X(q,H[2]),.068,.037),.05).two('hc','C',q=>cone(X(q,H[2]),X(q,[.125,.1,-.51]),.036,.027),.02).two('hc','hoof',q=>cone(X(q,[.125,.05,-.49]),X(q,[.125,.02,-.465]),.037,.034),.012);
 b.two('fa','A',q=>cone(X(q,F[0]),X(q,F[1]),.11,.065),.08,.04).two('fb','A',q=>cone(X(q,F[1]),X(q,F[2]),.058,.037),.04).two('fc','C',q=>cone(X(q,F[2]),X(q,[.125,.1,.355]),.036,.027),.02).two('fc','hoof',q=>cone(X(q,[.125,.05,.375]),X(q,[.125,.02,.4]),.037,.034),.012);
 b.two('fb','A',q=>egg(X(q,F[2]),[.039,.05,.041]),.02).two('hb','A',q=>egg(X(q,[.125,.43,-.55]),[.034,.053,.043]),.02).two('fc','C',q=>egg(X(q,[.125,.13,.355]),[.033,.035,.036]),.015).two('hc','C',q=>egg(X(q,[.125,.13,-.512]),[.033,.035,.036]),.015);
 b.add('head','A',egg([0,1.2,.84],[.078,.098,.12],.6),.05,.03).add('head','A',cone([0,1.17,.9],[0,.985,1.1],.078,.056,.85),.04).add('head','A',cone([0,1.1,.86],[0,.94,1.06],.055,.038,.8),.03).two('head','A',q=>egg(X(q,[.038,1.105,.9]),[.036,.072,.078],.6),.03).add('head','C',egg([0,.955,1.133],[.053,.05,.045],.6),.03).add('head','C',egg([0,.912,1.095],[.035,.024,.036],.7),.014).two('head','C',q=>egg(X(q,[.059,1.192,.925]),[.028,.03,.036],.5),.014);
 b.two('ear','A',q=>cone(X(q,[.045,1.26,.79]),X(q,[.07,1.37,.765]),.023,.036,.72),.015).two('ear','A',q=>cone(X(q,[.07,1.37,.765]),X(q,[.09,1.475,.76]),.036,.012,.72),.015).two('ear','B',q=>egg(X(q,[.0925,1.485,.76]),[.014,.02,.014]),.01).two('ear','pale',q=>cone(X(q,[.056,1.3,.803]),X(q,[.084,1.43,.785]),.013,.007,.7),.002);
 b.eyes([.046,1.19,.93],[.9,.1,.42],.0215,{iris:M.brown,pupil:[.68,.42],lid:M.skin}).spot('hole',[.025,.972,1.165],[.55,.08,.83],.0145,.0075,.95).line('hole',[[0,.925,1.165],[.028,.927,1.15],[.046,.94,1.105],[.051,.96,1.06]],.0026)}

/* ── horse: long legs and neck, small ears, a mane that hangs to one side and a full tail ── */
{const b=make('horse',{box:[-.46,-.02,-1.2,.46,2.02,1.62],h:.0155,tall:1.5,soft:.035,lod:[7500,1800,340]});
 const F=[[.17,.98,.52],[.18,.8,.41],[.16,.46,.455],[.16,0,.485]],H=[[.17,1.12,-.56],[.19,.85,-.4],[.16,.56,-.7],[.16,0,-.64]];
 quad(b,{pel:[0,1.25,-.52],mid:[0,1.21,0],neck:[0,1.24,.58],head:[0,1.68,1.0],t1:[0,1.3,-.8],t2:[0,1.02,-.93],f:F,h:H,ear:[.055,1.77,.97]});
 b.add('pel','A',egg([0,1.15,-.53],[.245,.245,.32]),.1,.1).add('pel','A',cone([0,1.09,-.3],[0,1.05,.1],.245,.27,.92),.12,.12).add('chest','A',egg([0,1.04,.32],[.24,.31,.33]),.12,.1).add('chest','A',cone([0,1.3,.38],[0,1.27,-.5],.065,.075),.1,.1).add('neck','A',cone([0,1.14,.56],[0,1.62,.95],.225,.12,.58),.13,.08);
 b.add('neck','B',cone([.012,1.38,.5],[.012,1.76,.9],.05,.04,.5),.03,.05).add('neck','B',cone([.075,1.3,.58],[.062,1.64,.93],.085,.065,.32),.03,.05).add('head','B',cone([.004,1.76,1.0],[.004,1.62,1.13],.034,.016,.8),.02);
 b.add('t1','B',cone([0,1.29,-.79],[0,1.0,-.94],.045,.075),.03,.03).add('t2','B',cone([0,1.0,-.94],[0,.5,-.98],.08,.035,.85),.03);
 b.two('ha','A',q=>cone(X(q,[.15,1.1,-.54]),X(q,H[1]),.205,.1),.1,.05).two('hb','A',q=>cone(X(q,H[1]),X(q,H[2]),.092,.047),.06).two('hc','C',q=>cone(X(q,H[2]),X(q,[.16,.13,-.665]),.045,.033),.025).two('hc','hoof',q=>cone(X(q,[.16,.065,-.64]),X(q,[.16,.026,-.605]),.047,.046),.014);
 b.two('fa','A',q=>cone(X(q,F[0]),X(q,F[1]),.145,.085),.1,.05).two('fb','A',q=>cone(X(q,F[1]),X(q,F[2]),.074,.046),.05).two('fc','C',q=>cone(X(q,F[2]),X(q,[.16,.13,.46]),.044,.033),.025).two('fc','hoof',q=>cone(X(q,[.16,.065,.485]),X(q,[.16,.026,.52]),.047,.046),.014);
 b.two('fb','A',q=>egg(X(q,F[2]),[.048,.062,.051]),.025).two('hb','A',q=>egg(X(q,[.16,.57,-.71]),[.042,.066,.054]),.025).two('fc','C',q=>egg(X(q,[.16,.165,.46]),[.041,.043,.045]),.018).two('hc','C',q=>egg(X(q,[.16,.165,-.667]),[.041,.043,.045]),.018);
 b.add('head','A',egg([0,1.66,1.05],[.088,.115,.14],.6),.06,.04).add('head','A',cone([0,1.62,1.12],[0,1.33,1.4],.09,.06,.82),.045).add('head','A',cone([0,1.54,1.07],[0,1.29,1.35],.07,.044,.76),.035).two('head','A',q=>egg(X(q,[.042,1.55,1.11]),[.042,.09,.095],.6),.035).add('head','A',egg([0,1.3,1.435],[.06,.056,.052],.6),.035).add('head','C',egg([0,1.25,1.4],[.042,.03,.042],.7),.018);
 b.two('ear','A',q=>cone(X(q,[.052,1.75,.98]),X(q,[.062,1.83,.975]),.024,.026,.7),.015).two('ear','A',q=>cone(X(q,[.062,1.83,.975]),X(q,[.06,1.9,.985]),.026,.009,.7),.015);
 b.eyes([.054,1.64,1.15],[.9,.1,.42],.025,{iris:M.brown,pupil:[.68,.42],lid:M.skin}).spot('hole',[.03,1.315,1.475],[.55,.08,.83],.017,.0085,.95).line('hole',[[0,1.262,1.47],[.032,1.264,1.452],[.052,1.28,1.4],[.058,1.302,1.35]],.003)}

/* ── street dog ── */
{const b=make('dog',{box:[-.22,-.015,-.76,.22,.82,.68],h:.0062,tall:.65,soft:.014,lod:[7000,1600,300]});
 const F=[[.075,.455,.235],[.082,.325,.15],[.075,.115,.165],[.075,0,.185]],H=[[.075,.495,-.265],[.085,.335,-.175],[.075,.17,-.335],[.075,0,-.285]];
 quad(b,{pel:[0,.52,-.24],mid:[0,.51,0],neck:[0,.53,.27],head:[0,.67,.4],t1:[0,.54,-.36],t2:[0,.485,-.5],f:F,h:H,ear:[.045,.735,.395]});
 b.add('pel','A',egg([0,.475,-.25],[.092,.1,.13]),.04,.04).add('pel','A',cone([0,.468,-.2],[0,.455,.0],.09,.103,.95),.05,.05).add('chest','A',egg([0,.43,.115],[.108,.152,.19]),.05,.04).add('chest','C',egg([0,.4,.235],[.07,.1,.08]),.04,.03).add('chest','A',cone([0,.565,.19],[0,.545,-.22],.034,.034),.06,.04).add('neck','A',cone([0,.49,.23],[0,.645,.345],.1,.071,.92),.06,.03);
 b.add('t1','A',cone([0,.535,-.36],[0,.48,-.5],.03,.027),.03,.02).add('t2','A',cone([0,.48,-.5],[0,.52,-.62],.026,.018),.02).add('t2','C',cone([0,.52,-.62],[0,.555,-.665],.017,.007),.012);
 b.two('ha','A',q=>cone(X(q,[.066,.48,-.25]),X(q,H[1]),.085,.045),.05,.02).two('hb','A',q=>cone(X(q,H[1]),X(q,H[2]),.042,.0215),.03).two('hc','A',q=>cone(X(q,H[2]),X(q,[.075,.045,-.3]),.021,.0195),.015).two('hc','C',q=>egg(X(q,[.075,.021,-.272]),[.029,.021,.043]),.016).two('hc','C',q=>egg(X(q,[.063,.015,-.237]),[.0125,.0145,.017]),.006).two('hc','C',q=>egg(X(q,[.087,.015,-.237]),[.0125,.0145,.017]),.006);
 b.two('fa','A',q=>cone(X(q,[.067,.455,.225]),X(q,F[1]),.056,.038),.05,.02).two('fb','A',q=>cone(X(q,F[1]),X(q,F[2]),.036,.0225),.03).two('fc','A',q=>cone(X(q,F[2]),X(q,[.075,.045,.175]),.022,.0205),.015).two('fc','C',q=>egg(X(q,[.075,.021,.195]),[.029,.021,.04]),.016).two('fc','C',q=>egg(X(q,[.063,.015,.23]),[.0125,.0145,.017]),.006).two('fc','C',q=>egg(X(q,[.087,.015,.23]),[.0125,.0145,.017]),.006);
 b.two('hb','A',q=>egg(X(q,[.075,.178,-.343]),[.019,.031,.0245]),.012).two('fb','A',q=>egg(X(q,F[2]),[.0235,.024,.0235]),.01);
 b.add('head','A',egg([0,.71,.42],[.066,.063,.078]),.035,.02).two('head','A',q=>egg(X(q,[.036,.69,.44]),[.033,.036,.045]),.03).add('head','B',cone([0,.694,.475],[0,.679,.582],.04,.0275,.94),.03).add('head','B',cone([0,.655,.465],[0,.646,.558],.029,.0175,.9),.012).two('head','B',q=>egg(X(q,[.0185,.664,.545]),[.0165,.0235,.045],.05),.014).two('head','A',q=>egg(X(q,[.027,.741,.467]),[.02,.0125,.02]),.018).two('head','B',q=>egg(X(q,[.029,.72,.474]),[.0145,.014,.014]),.01);
 b.two('ear','B',q=>cone(X(q,[.042,.765,.4]),X(q,[.072,.742,.42]),.019,.028,.42),.014).two('ear','B',q=>cone(X(q,[.072,.742,.42]),X(q,[.086,.685,.442]),.028,.009,.42),.012);
 b.eyes([.022,.7225,.472],[.5,.1,.86],.0118,{iris:M.hazel,pupil:[.5,.5],lid:M.skin}).ball('nose',[0,.694,.606],[.0178,.0142,.0132],.15).spot('hole',[.0085,.6925,.616],[.4,-.08,.92],.0042,.0028).line('hole',[[0,.664,.6],[.015,.657,.588],[.029,.65,.552],[.035,.653,.512],[.038,.664,.482]],.0018,1).line('hole',[[0,.683,.615],[0,.664,.602]],.0011,0);
 b.headAt(0,-.02,-.045,.93);
 b.rough=(x,y,z)=>.0028*noise(x*70,y*60,z*26)*clamp((y-.2)/.2,0,1)}

/* ── cat ── */
{const b=make('cat',{box:[-.1,-.01,-.54,.1,.4,.34],h:.0034,tall:.3,soft:.007,lod:[6400,1400,260]});
 const F=[[.034,.2,.115],[.038,.14,.075],[.034,.05,.085],[.034,0,.094]],H=[[.036,.215,-.135],[.042,.145,-.09],[.035,.072,-.165],[.035,0,-.135]];
 quad(b,{pel:[0,.232,-.12],mid:[0,.228,0],neck:[0,.232,.135],head:[0,.29,.195],t1:[0,.236,-.185],t2:[0,.2,-.31],f:F,h:H,ear:[.024,.333,.2]});
 b.add('pel','A',egg([0,.205,-.125],[.047,.051,.068]),.02,.02).add('pel','A',cone([0,.2,-.1],[0,.196,.01],.045,.047,.95),.025,.025).add('chest','A',egg([0,.193,.065],[.047,.06,.082]),.025,.02).add('chest','C',egg([0,.183,.12],[.032,.042,.036]),.02,.012).add('neck','A',cone([0,.215,.115],[0,.27,.16],.045,.036),.03,.014);
 b.add('t1','A',cone([0,.232,-.185],[0,.2,-.31],.0165,.0145),.014,.012).add('t2','A',cone([0,.2,-.31],[0,.232,-.44],.0145,.0115),.01,.012).add('t2','B',cone([0,.232,-.44],[0,.272,-.5],.012,.007),.008);
 b.two('ha','A',q=>cone(X(q,[.03,.205,-.125]),X(q,H[1]),.042,.024),.025,.01).two('hb','A',q=>cone(X(q,H[1]),X(q,H[2]),.022,.0115),.015).two('hc','A',q=>cone(X(q,H[2]),X(q,[.035,.02,-.145]),.0112,.0105),.008).two('hc','C',q=>egg(X(q,[.035,.0105,-.126]),[.0145,.0105,.0215]),.008).two('hc','C',q=>egg(X(q,[.035,.0085,-.108]),[.0125,.0085,.009]),.004);
 b.two('fa','A',q=>cone(X(q,[.029,.2,.11]),X(q,F[1]),.026,.0185),.025,.01).two('fb','A',q=>cone(X(q,F[1]),X(q,F[2]),.0185,.0122),.015).two('fc','A',q=>cone(X(q,F[2]),X(q,[.034,.02,.09]),.012,.011),.008).two('fc','C',q=>egg(X(q,[.034,.0105,.099]),[.0145,.0105,.0195]),.008).two('fc','C',q=>egg(X(q,[.034,.0085,.116]),[.0125,.0085,.009]),.004);
 b.two('hb','A',q=>egg(X(q,[.035,.076,-.168]),[.0105,.0155,.0125]),.006);
 b.add('head','A',egg([0,.305,.212],[.041,.037,.042]),.018,.01).two('head','A',q=>egg(X(q,[.018,.293,.222]),[.021,.02,.024]),.014).two('head','C',q=>egg(X(q,[.0088,.2875,.2495]),[.0118,.0098,.0115]),.007).add('head','A',cone([0,.31,.238],[0,.2985,.256],.0115,.0072),.012).add('head','C',egg([0,.279,.2445],[.0112,.0082,.0105]),.006);
 b.eyes([.0135,.3095,.235],[.42,.1,.9],.0098,{iris:M.green,pupil:[.2,.66],lid:M.skin,th:.12,open:1.36,deep:.78}).ball('rose',[0,.2968,.2618],[.0054,.004,.0038],.3).line('hole',[[0,.2935,.264],[0,.288,.263]],.0006,0).line('hole',[[0,.288,.263],[.006,.2842,.2595],[.0125,.2848,.2515]],.0006);
 for(const[y,z,Y,Z]of[[.2895,.256,.3,.243],[.287,.255,.286,.24],[.2845,.254,.272,.24]])b.tubes2('pale',q=>[[.0125*q,y,z,.0004,'head'],[.034*q,(y+Y)/2+.002,(z+Z)/2+.004,.00032,'head'],[.062*q,Y,Z,.00015,'head']],3);
 b.two('ear','A',q=>cone(X(q,[.0225,.331,.203]),X(q,[.033,.368,.198]),.0145,.003,.95),.007).two('ear','pink',q=>cone(X(q,[.0235,.335,.2115]),X(q,[.0325,.36,.2045]),.0085,.0015,.9),.001);
 b.headAt(0,-.013,-.026,1);
 b.rough=(x,y,z)=>.0013*noise(x*150,y*120,z*60)*clamp((y-.08)/.08,0,1)}

/* birds: body, neck, head, tail, two legs of three pieces, two wings of two pieces */
function bird(B,j){const m=p=>[-p[0],p[1],p[2]];B.joint(['body',null,j.body],['neck','body',j.neck],['head','neck',j.head],['tail','body',j.tail],...['L','R'].flatMap(s=>{const f=s==='L'?p=>p:m;return[['la'+s,'body',f(j.l[0])],['lb'+s,'la'+s,f(j.l[1])],['lc'+s,'lb'+s,f(j.l[2])]]}),...['L','R'].flatMap(s=>{const f=s==='L'?p=>p:m;return[['wa'+s,'body',f(j.w[0])],['wb'+s,'wa'+s,f(j.w[1])]]}));B.ft=[j.l[2]]}
const toes=(b,m,a,L,r)=>b.tubes2(m,(q,s)=>[[a[0]*q,a[1],a[2],r*1.15,'lb'+s],[a[0]*q,a[1]*.5,a[2]+a[3]*.5,r,'lb'+s],[a[0]*q,r,a[2]+a[3],r*1.1,'lb'+s,'lc'+s,.6]],6).tubes2(m,(q,s)=>[[a[0]*q,r*.9,a[2]+a[3],r*.95,'lc'+s],[a[0]*q,r*.7,a[2]+a[3]+L*.6,r*.75,'lc'+s],[a[0]*q,r*.4,a[2]+a[3]+L,r*.25,'lc'+s]],5).tubes2(m,(q,s)=>[[a[0]*q,r*.9,a[2]+a[3],r*.9,'lc'+s],[a[0]*q+L*.5*.9,r*.6,a[2]+a[3]+L*.62,r*.7,'lc'+s],[a[0]*q+L*.55*.9+L*.12,r*.4,a[2]+a[3]+L*.84,r*.25,'lc'+s]],5).tubes2(m,(q,s)=>[[a[0]*q,r*.9,a[2]+a[3],r*.9,'lc'+s],[a[0]*q-L*.5*.9,r*.6,a[2]+a[3]+L*.62,r*.7,'lc'+s],[a[0]*q-L*.55*.9-L*.12,r*.4,a[2]+a[3]+L*.84,r*.25,'lc'+s]],5).tubes2(m,(q,s)=>[[a[0]*q,r*.9,a[2]+a[3],r*.85,'lc'+s],[a[0]*q,r*.5,a[2]+a[3]-L*.42,r*.3,'lc'+s]],4);

for(const cock of[0,1]){const b=make(cock?'cock':'hen',{box:[-.12,.02,-.42,.12,.54,.24],h:.0038,tall:.36,soft:.008,lod:[6000,1500,280]});
 bird(b,{body:[0,.2,0],neck:[0,.235,.075],head:[0,cock?.36:.338,.12],tail:[0,.235,-.1],l:[[.035,.15,.005],[.036,.095,.018],[.036,.006,.012]],w:[[.055,.225,.05],[.066,.21,-.05]]});
 b.add('body','A',egg([0,.198,-.012],[.074,.08,.122],.16),.03,.02).add('body','A',egg([0,.19,.045],[.069,.074,.072]),.03,.02).add('body','A',egg([0,.17,-.06],[.055,.055,.07]),.03,.02).add('neck','B',cone([0,.225,.062],[0,cock?.335:.318,.112],cock?.052:.046,cock?.03:.0235),.035,.014).add('head','B',egg([0,cock?.368:.346,.124],[.0215,.0225,.028]),.012,.006);
 const hy=cock?.022:0;b.eyes([.01,.3515+hy,.1335],[.97,.1,.2],.0056,{iris:M.orange,pupil:[.5,.5],lid:M.comb,th:.12,open:1.35}).two('head','comb',q=>egg(X(q,[.0155,.343+hy,.138]),[.0085,.0095,.012]),.003);b.tube('beak',[[0,.3465+hy,.143,.0085,'head'],[0,.345+hy,.154,.0072,'head'],[0,.341+hy,.166,.0045,'head'],[0,.3345+hy,.1755,.0008,'head']],8).tube('beak',[[0,.3385+hy,.145,.0065,'head'],[0,.3372+hy,.157,.0045,'head'],[0,.3362+hy,.1685,.001,'head']],6);
 /* comb and wattles */for(const[z,y,r]of cock?[[.143,.405,.011],[.13,.417,.0125],[.115,.42,.0125],[.1,.412,.011],[.12,.4,.015]]:[[.138,.373,.0062],[.127,.377,.0068],[.116,.375,.006],[.126,.37,.008]])b.add('head','comb',egg([0,y+.001,z],[cock?.0042:.0032,r*1.2,r]),cock?.004:.0025);b.two('head','comb',q=>egg(X(q,[.0085,(cock?.337:.321),.145]),[.0048,cock?.019:.011,cock?.011:.0075]),.003);
 b.two('wa','A',q=>egg(X(q,[.066,.205,.02]),[.0165,.046,.06],.2,-q*.12),.012,.01).two('wb','C',q=>egg(X(q,[.067,.195,-.055]),[.0125,.04,.075],.28,-q*.1),.01,.01);
 if(cock){/* sickle feathers over the short straight ones */b.add('tail','C',egg([0,.255,-.125],[.03,.045,.05],.55),.03,.02).add('body','B',egg([0,.262,-.055],[.05,.03,.06],.2),.02,.015);
  for(const[x,h,l,r]of[[.004,1,1,.0155],[-.005,.95,1.06,.0155],[.011,.86,.97,.015],[-.012,.83,1.03,.015],[.018,.72,.9,.0145],[-.019,.69,.95,.0145],[.024,.56,.82,.0135],[-.025,.53,.86,.0135],[.028,.38,.72,.0125],[-.028,.36,.75,.0125]])b.tube('C',[[x*.5,.25,-.1,r*.45,'tail'],[x*.9,.25+.085*h,-.14,r*.85,'tail'],[x*1.2,.25+.14*h,-.195*l,r,'tail'],[x*1.45,.25+.145*h,-.26*l,r,'tail'],[x*1.6,.25+.09*h,-.325*l,r*.8,'tail'],[x*1.6,.25+.01*h,-.355*l,r*.45,'tail'],[x*1.5,.25-.045*h,-.36*l,.001,'tail']],6,.16);
  for(let i=-3;i<=3;i++)b.tube('C',[[i*.004,.255,-.12,.008,'tail'],[i*.0065,.305-abs(i)*.006,-.165,.0145,'tail'],[i*.0085,.345-abs(i)*.012,-.2,.0135,'tail'],[i*.009,.36-abs(i)*.014,-.212,.003,'tail']],6,.16)}
 else{b.add('tail','A',egg([0,.248,-.118],[.036,.046,.052],.5),.03,.02);for(let i=-4;i<=4;i++){const k=abs(i);b.tube('C',[[i*.0035,.25,-.12,.009,'tail'],[i*.0065,.292-k*.005,-.158,.0165,'tail'],[i*.009,.328-k*.009,-.19,.0165,'tail'],[i*.0098,.342-k*.011,-.202,.004,'tail']],6,.15)}}
 b.two('la','A',q=>cone(X(q,[.036,.155,.0]),X(q,[.036,.1,.017]),.034,.0125),.02,.01);toes(b,'leg',[.036,.105,.018,-.006],.052,.0062);
 b.rough=(x,y,z)=>.0012*noise(x*160,y*130,z*70)}

/* pigeon on its feet */
{const b=make('pigeon',{box:[-.075,.02,-.235,.075,.235,.135],h:.0025,tall:.2,soft:.005,lod:[4200,1100,190]});
 bird(b,{body:[0,.108,-.005],neck:[0,.135,.045],head:[0,.19,.072],tail:[0,.09,-.1],l:[[.019,.075,.0],[.02,.05,.012],[.02,.004,.004]],w:[[.032,.125,.03],[.042,.115,-.03]]});
 b.add('body','A',egg([0,.106,-.02],[.045,.046,.085],-.22),.02,.012).add('body','B',egg([0,.112,.034],[.043,.047,.047]),.02,.01).add('neck','B',cone([0,.128,.042],[0,.183,.068],.033,.0185),.018,.007).add('head','A',egg([0,.1955,.0745],[.0163,.0165,.021]),.008,.004);b.tube('bill',[[0,.194,.09,.0042,'head'],[0,.1925,.099,.0032,'head'],[0,.1905,.1075,.0022,'head'],[0,.187,.1135,.0006,'head']],7).ball('cere',[0,.1966,.0938],[.0031,.0024,.0044],.45);
 b.eyes([.008,.199,.0808],[.96,.08,.26],.0044,{iris:M.orange,pupil:[.5,.5],lid:M.pale,th:.13,open:1.35});
 b.two('wa','A',q=>egg(X(q,[.039,.114,.0]),[.0115,.034,.045],-.28,-q*.1),.008,.006).two('wb','A',q=>egg(X(q,[.0385,.102,-.05]),[.009,.026,.062],-.25,-q*.1),.007,.006).two('wb','C',q=>cone(X(q,[.027,.093,-.09]),X(q,[.011,.082,-.158]),.0115,.0045,.5),.005,.006);
 b.add('tail','A',egg([0,.078,-.125],[.0235,.0085,.058],-.2),.012,.008).add('tail','C',egg([0,.0672,-.178],[.0225,.006,.02],-.2),.006,.008);
 b.two('la','A',q=>cone(X(q,[.019,.082,.0]),X(q,[.02,.055,.011]),.018,.0075),.01,.005);toes(b,'coral',[.02,.055,.012,-.008],.024,.0033)}

/* pigeon in the air: the wings are sheets of their own, added below */
{const b=make('pigeonF',{box:[-.075,-.07,-.19,.075,.07,.19],h:.003,tall:.01,soft:.006,lod:[1500,420,60]});
 bird(b,{body:[0,0,0],neck:[0,.008,.065],head:[0,.016,.11],tail:[0,-.002,-.09],l:[[.015,-.03,-.03],[.015,-.03,-.06],[.015,-.03,-.09]],w:[[.03,.02,.035],[.15,.02,.05]]});
 b.add('body','A',egg([0,0,-.01],[.042,.04,.092],-.06),.02,.012).add('body','B',egg([0,-.001,.045],[.039,.04,.045]),.02,.01).add('neck','B',cone([0,.004,.06],[0,.014,.105],.032,.019),.018,.007).add('head','A',egg([0,.0175,.122],[.0163,.0165,.021]),.008,.004).two('head','eye',q=>egg(X(q,[.0148,.0205,.1295]),[.0036,.0036,.0036]),0).add('tail','A',egg([0,-.003,-.1],[.024,.012,.05]),.012,.008).two('body','coral',q=>egg(X(q,[.014,-.036,-.06]),[.005,.005,.022]),.004);
 b.tube('bill',[[0,.016,.138,.0042,'head'],[0,.0145,.147,.0032,'head'],[0,.0115,.1605,.0008,'head']],6);
 b.sheet=l=>{/* wing and tail: [x along, z front, z back] with the bone's share */const O=[],T=[[.022,.058,-.045,0],[.06,.066,-.062,0],[.1,.07,-.066,.12],[.15,.068,-.06,.5],[.19,.056,-.056,.9],[.235,.034,-.062,1],[.28,.004,-.066,1],[.318,-.03,-.07,1],[.336,-.056,-.072,1]],K=l===0?T:l===1?T.filter((_,i)=>i%2===0):[T[0],T[3],T[6],T[8]],n=l===0?4:2;
  for(const s of['L','R']){const q=s==='L'?1:-1,g={P:[],N:[],C:[],X:[]};K.forEach(([x,a,c,w])=>{for(let i=0;i<=n;i++){const t=i/n,z=a+(c-a)*t,y=.022+.011*sin(t*2.6)*(1-w*.4)-.004*t;g.P.push(x*q,y,z);g.N.push(0,1,.12*(.5-t));const bar=(abs(t-.62)<.09||t>.9&&w<.6)&&w<.95?1:0,tip=clamp((x-.24)/.07,0,1)*(t>.3?1:.5);g.C.push({b:[b.id['wa'+s],b.id['wb'+s],0,0],w:[1-w,w,0,0],c:[0,0,0,0,0,max(bar*.95,tip),0],ao:1})}});for(let i=0;i<K.length-1;i++)for(let j=0;j<n;j++){const a=i*(n+1)+j,e=a+n+1;q>0?g.X.push(a,e,a+1,e,e+1,a+1):g.X.push(a,a+1,e,e,a+1,e+1)}O.push(g)}
  const g={P:[],N:[],C:[],X:[]},m=l===2?2:6;for(let i=0;i<=m;i++){const a=(i/m-.5)*.95;for(const[r,k]of[[.03,0],[.095,0],[.122,1]]){g.P.push(sin(a)*r,-.002+.004*cos(a*3),-.085-cos(a)*r);g.N.push(0,1,0);g.C.push({b:[b.id.tail,0,0,0],w:[1,0,0,0],c:[0,0,0,0,0,k,0],ao:1})}}for(let i=0;i<m;i++)for(let j=0;j<2;j++){const a=i*3+j,e=a+3;g.X.push(a,a+1,e,e,a+1,e+1)}O.push(g);return O}}

/* ── game for the hunter (js/hunt.js), in a file of their own: node fauna.mjs <meshoptimizer> <www/hunt.bin> hare,keklik,duck ── */
/* hare: long hind legs folded under it, long ears with dark tips, a short tail */
if(ONLY){const b=make('hare',{box:[-.1,-.01,-.3,.1,.46,.34],h:.0034,tall:.3,soft:.007,lod:[3600,900,200]});
 const F=[[.03,.18,.115],[.034,.125,.085],[.031,.05,.1],[.031,0,.108]],H=[[.038,.205,-.115],[.05,.125,-.035],[.04,.05,-.165],[.04,0,-.06]];
 quad(b,{pel:[0,.215,-.1],mid:[0,.2,.01],neck:[0,.212,.13],head:[0,.262,.19],t1:[0,.2,-.18],t2:[0,.205,-.205],f:F,h:H,ear:[.014,.305,.172]});
 b.add('pel','A',egg([0,.19,-.1],[.061,.068,.084]),.03,.02).add('pel','A',cone([0,.19,-.08],[0,.178,.03],.056,.049,.95),.03,.025).add('chest','A',egg([0,.172,.07],[.046,.056,.078]),.025,.02).add('chest','C',egg([0,.137,.04],[.034,.03,.09]),.02,.012).add('neck','A',cone([0,.19,.11],[0,.245,.165],.041,.032),.025,.014);
 b.add('t1','C',egg([0,.196,-.19],[.017,.02,.022]),.01,.008).add('t2','nose',egg([0,.21,-.2],[.01,.012,.014]),.006);
 b.two('ha','A',q=>cone(X(q,[.034,.185,-.1]),X(q,H[1]),.05,.03),.025,.01).two('hb','A',q=>cone(X(q,H[1]),X(q,H[2]),.026,.0125),.015).two('hc','A',q=>cone(X(q,H[2]),X(q,[.04,.014,-.12]),.0125,.012),.01).two('hc','A',q=>cone(X(q,[.04,.012,-.14]),X(q,[.04,.009,-.045]),.0115,.0095),.01);
 b.two('fa','A',q=>cone(X(q,[.026,.175,.108]),X(q,F[1]),.024,.016),.02,.01).two('fb','A',q=>cone(X(q,F[1]),X(q,F[2]),.0155,.0105),.012).two('fc','A',q=>cone(X(q,F[2]),X(q,[.031,.014,.106]),.0105,.0095),.008).two('fc','C',q=>egg(X(q,[.031,.0085,.114]),[.011,.0085,.019]),.006);
 b.add('head','A',egg([0,.272,.208],[.031,.034,.044],.25),.016,.01).add('head','A',cone([0,.266,.225],[0,.252,.258],.024,.0155),.014).two('head','C',q=>egg(X(q,[.008,.246,.256]),[.0105,.0095,.0105]),.006).two('head','A',q=>egg(X(q,[.016,.262,.222]),[.0175,.02,.024]),.012);
 b.eyes([.022,.282,.216],[.95,.14,.28],.0092,{iris:M.amber,pupil:[.62,.62],lid:M.pale,th:.15,open:1.34,deep:.7}).ball('rose',[0,.2595,.2685],[.0052,.0038,.0036],.3).line('hole',[[0,.255,.2695],[0,.248,.267]],.0006,0);
 for(const[y,z,Y,Z]of[[.252,.262,.262,.245],[.249,.261,.248,.243]])b.tubes2('pale',q=>[[.012*q,y,z,.0004,'head'],[.03*q,(y+Y)/2+.002,(z+Z)/2+.004,.0003,'head'],[.056*q,Y,Z,.00015,'head']],3);
 b.two('ear','A',q=>cone(X(q,[.0125,.298,.176]),X(q,[.019,.36,.147]),.0105,.0135,.72),.008,.004).two('ear','A',q=>cone(X(q,[.019,.36,.147]),X(q,[.023,.414,.122]),.0135,.0045,.7),.008,.004).two('ear','nose',q=>egg(X(q,[.0232,.414,.1215]),[.0056,.011,.0062],-.4),.003).two('ear','pink',q=>cone(X(q,[.0165,.31,.18]),X(q,[.0225,.39,.1415]),.0062,.0048,.6),.001);
 b.rough=(x,y,z)=>.0013*noise(x*150,y*120,z*60)*clamp((y-.07)/.07,0,1)}
/* rock partridge, the kew of the mountains: round body, pale throat with a black collar, red bill and legs, barred flanks */
if(ONLY){const b=make('keklik',{box:[-.085,.008,-.2,.085,.33,.15],h:.0029,tall:.26,soft:.006,lod:[3000,900,200]});
 bird(b,{body:[0,.135,0],neck:[0,.165,.05],head:[0,.235,.072],tail:[0,.14,-.08],l:[[.023,.095,.002],[.024,.058,.013],[.024,.004,.006]],w:[[.042,.155,.035],[.05,.142,-.035]]});
 b.add('body','A',egg([0,.135,-.012],[.061,.061,.09],.2),.025,.014).add('body','B',egg([0,.135,.035],[.054,.056,.052]),.025,.014).add('body','A',egg([0,.118,-.04],[.047,.043,.055]),.025,.014).add('neck','B',cone([0,.16,.044],[0,.222,.066],.037,.0215),.022,.009).add('head','B',egg([0,.24,.074],[.0185,.0188,.0235]),.01,.005);
 b.add('neck','nose',cone([0,.199,.0715],[0,.2045,.06],.0225,.0228),.003).add('head','cream',egg([0,.2195,.0785],[.0158,.0168,.0155]),.004).two('head','nose',q=>cone(X(q,[.0148,.2435,.088]),X(q,[.0175,.2275,.064]),.0036,.0042),.002);
 b.eyes([.0098,.2452,.0815],[.96,.1,.24],.0049,{iris:M.orange,pupil:[.55,.55],lid:M.coral,th:.2,open:1.3});b.tube('coral',[[0,.2405,.093,.0062,'head'],[0,.2392,.102,.0052,'head'],[0,.236,.1095,.003,'head'],[0,.2315,.1138,.0006,'head']],8);
 b.two('wa','A',q=>egg(X(q,[.0505,.142,.012]),[.013,.036,.046],.2,-q*.12),.01,.008).two('wb','A',q=>egg(X(q,[.05,.134,-.042]),[.01,.03,.056],.26,-q*.1),.008,.008);
 for(let i=0;i<5;i++)b.two('body','bar',q=>cone(X(q,[.0515-i*.0022,.126,.024-i*.0165]),X(q,[.041-i*.0025,.094,.014-i*.0165]),.0036,.0026),.002);
 b.add('tail','C',egg([0,.126,-.115],[.024,.011,.048],.28),.016,.01);b.two('la','A',q=>cone(X(q,[.024,.1,.0]),X(q,[.024,.064,.011]),.0235,.0085),.014,.007);toes(b,'coral',[.024,.066,.012,-.006],.033,.0043);
 b.rough=(x,y,z)=>.0009*noise(x*190,y*150,z*80)}
/* duck; larger and grey it is the wild goose */
if(ONLY){const b=make('duck',{box:[-.1,.006,-.26,.1,.36,.25],h:.0034,tall:.3,soft:.007,lod:[3200,900,200]});
 bird(b,{body:[0,.13,-.01],neck:[0,.165,.09],head:[0,.275,.125],tail:[0,.15,-.14],l:[[.03,.085,-.005],[.031,.048,.008],[.031,.004,.0]],w:[[.055,.165,.045],[.062,.155,-.05]]});
 b.add('body','A',egg([0,.13,-.015],[.073,.062,.135],.06),.03,.016).add('body','A',egg([0,.135,.075],[.056,.055,.062]),.03,.014).add('neck','B',cone([0,.16,.085],[0,.255,.112],.033,.0205),.025,.01).add('neck','cream',cone([0,.198,.097],[0,.2035,.0985],.0272,.0268),.002).add('head','B',egg([0,.281,.131],[.0235,.0248,.0335]),.012,.006).add('neck','B',cone([0,.212,.1],[0,.262,.118],.0242,.0212),.008,.005);
 b.eyes([.0125,.29,.142],[.95,.12,.28],.0052,{iris:M.hazel,pupil:[.7,.7],lid:M.nose,th:.1,open:1.36});b.tube('mais',[[0,.276,.158,.0115,'head'],[0,.2725,.175,.0105,'head'],[0,.2685,.194,.0112,'head'],[0,.2655,.206,.0085,'head'],[0,.264,.212,.001,'head']],9,.5);
 b.two('wa','A',q=>egg(X(q,[.063,.15,.01]),[.0135,.04,.068],.04,-q*.14),.012,.009).two('wb','A',q=>egg(X(q,[.058,.146,-.075]),[.01,.031,.072],.05,-q*.12),.01,.009).two('wb','C',q=>cone(X(q,[.042,.158,-.12]),X(q,[.018,.172,-.19]),.013,.005,.5),.006,.007);
 b.add('tail','C',egg([0,.155,-.165],[.027,.011,.045],-.22),.016,.01).two('la','A',q=>cone(X(q,[.03,.09,-.004]),X(q,[.031,.055,.006]),.021,.0095),.014,.007);toes(b,'orange',[.031,.055,.006,-.006],.04,.005);
 b.two('lc','orange',q=>egg(X(q,[.031,.0045,.026]),[.018,.0026,.022]),.003);
 b.rough=(x,y,z)=>.0009*noise(x*170,y*140,z*80)}

/* ── write ── */
const parts=[],head={k:{}};let off=0;const put=a=>{const u=new Uint8Array(a.buffer,a.byteOffset,a.byteLength),o=off;parts.push(u);off+=u.length;const pad=(4-off%4)%4;if(pad){parts.push(new Uint8Array(pad));off+=pad}return o};
for(const n in A_){if(ONLY&&!ONLY.split(',').includes(n))continue;const b=A_[n],L=b.build();L.forEach((l,i)=>{for(const g of[...(b.sheet?b.sheet(i):[]),...b.ex.map(f=>f(i)).filter(q=>q)]){const o=l.P.length/3;l.P.push(...g.P);l.N.push(...g.N);l.C.push(...g.C);l.X.push(...g.X.map(v=>v+o))}});
  const lo=[1e9,1e9,1e9],hi=[-1e9,-1e9,-1e9];for(const l of L)for(let i=0;i<l.P.length;i++){lo[i%3]=min(lo[i%3],l.P[i]);hi[i%3]=max(hi[i%3],l.P[i])}
  const sc=hi.map((h,i)=>h-lo[i]);head.k[n]={par:b.par,J:b.J.map(p=>p.map(v=>+v.toFixed(4))),ft:b.ft,lo,sc,tall:b.tall,lod:L.map(l=>{const v=l.P.length/3,P=new Uint16Array(v*4),N=new Int8Array(v*4),C=new Uint8Array(v*4),E=new Uint8Array(v*4),B=new Uint8Array(v*4),W=new Uint8Array(v*4);
    for(let i=0;i<v;i++){for(let k=0;k<3;k++){P[i*4+k]=round((l.P[i*3+k]-lo[k])/sc[k]*65535);N[i*4+k]=round(clamp(l.N[i*3+k],-1,1)*127)}const q=l.C[i];for(let k=0;k<3;k++)C[i*4+k]=round(255*sqrt(clamp(q.c[k],0,1)));C[i*4+3]=round(255*clamp(q.c[3],0,1));E[i*4]=round(255*clamp(q.c[4],0,1));E[i*4+1]=round(255*clamp(q.c[5],0,1));E[i*4+2]=round(255*clamp(q.c[6],0,1));E[i*4+3]=round(255*q.ao);let s=0;for(let k=0;k<4;k++){B[i*4+k]=q.b[k];W[i*4+k]=round(255*q.w[k]);s+=W[i*4+k]}W[i*4]+=255-s}
    return{v,i:l.X.length,p:put(P),n:put(N),c:put(C),e:put(E),b:put(B),w:put(W),x:put(new Uint16Array(l.X))}})}}
let j=Buffer.from(JSON.stringify(head));while((j.length+4)%4)j=Buffer.concat([j,Buffer.from(' ')]);const n=Buffer.alloc(4);n.writeUInt32LE(j.length);fs.writeFileSync(OUT,Buffer.concat([n,j,...parts.map(p=>Buffer.from(p))]));console.log(OUT,(fs.statSync(OUT).size/1024).toFixed(0)+' KB');

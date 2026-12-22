// Every car is lofted from a few profile curves; lamps, seams, glass and grilles are drawn by the shader.
import {T,U,patch,clamp,lerp,smooth,noise2} from './gfx.js';

/* geometry collector: one mesh, each part tagged with a surface kind */
export const K={paint:0,cabin:1,trim:2,rim:5,tyre:6,plate:7,cargo:8,disc:9,chrome:10,red:11};
export class Build{
  constructor(){this.p=[];this.n=[];this.k=[];this.i=[]}
  grid(R,C,f,k,flip=false,wrap=false){ // R rows × C cols of points, smooth normals
    const o=this.p.length/3,P=[];
    for(let r=0;r<R;r++)for(let c=0;c<C;c++){const v=f(r,c);P.push(v);this.p.push(...v);this.k.push(k)}
    const g=(r,c)=>P[clamp(r,0,R-1)*C+(wrap?(c%(C-1)+C-1)%(C-1):clamp(c,0,C-1))],s=flip?-1:1;
    for(let r=0;r<R;r++)for(let c=0;c<C;c++){const a=g(r+1,c),b=g(r-1,c),d=g(r,c+1),e=g(r,c-1),x=a[0]-b[0],y=a[1]-b[1],z=a[2]-b[2],u=d[0]-e[0],v=d[1]-e[1],w=d[2]-e[2];
      let nx=(y*w-z*v)*s,ny=(z*u-x*w)*s,nz=(x*v-y*u)*s,l=Math.hypot(nx,ny,nz);if(l<1e-9){nz=r<R/2?-1:1;nx=ny=0;l=1}this.n.push(nx/l,ny/l,nz/l)}
    for(let r=0;r<R-1;r++)for(let c=0;c<C-1;c++){const a=o+r*C+c,b=a+C;flip?this.i.push(a,a+1,b,b,a+1,b+1):this.i.push(a,b,a+1,b,b+1,a+1)}
    return this;
  }
  geo(g,k,m){ // append a three geometry
    if(m)g=g.clone().applyMatrix4(m);const o=this.p.length/3,p=g.attributes.position,n=g.attributes.normal;
    for(let i=0;i<p.count;i++){this.p.push(p.getX(i),p.getY(i),p.getZ(i));this.n.push(n.getX(i),n.getY(i),n.getZ(i));this.k.push(k)}
    if(g.index)for(const i of g.index.array)this.i.push(o+i);else for(let i=0;i<p.count;i++)this.i.push(o+i);return this;
  }
  box(w,h,d,x,y,z,k,rx=0,ry=0,rz=0){return this.geo(new T.BoxGeometry(w,h,d),k,new T.Matrix4().compose(new T.Vector3(x,y,z),new T.Quaternion().setFromEuler(new T.Euler(rx,ry,rz)),new T.Vector3(1,1,1)))}
  done(){const g=new T.BufferGeometry();const P=new T.Float32BufferAttribute(this.p,3),N=new T.Float32BufferAttribute(this.n,3);g.setAttribute('position',P);g.setAttribute('normal',N);if(this.car){g.setAttribute('aO',P);g.setAttribute('aN',N)}g.setAttribute('aK',new T.Float32BufferAttribute(this.k,1));g.setIndex(this.i);g.computeBoundingSphere();return g}
}
/* smooth curve through [x,y] knots */
function curve(k){return x=>{let i=0;while(i<k.length-2&&x>k[i+1][0])i++;const a=k[Math.max(0,i-1)],b=k[i],c=k[i+1],d=k[Math.min(k.length-1,i+2)],h=c[0]-b[0],t=clamp((x-b[0])/h,0,1);
  const lim=(m,s)=>m*s<=0?0:Math.sign(s)*Math.min(Math.abs(m),3*Math.abs(s)),s=(c[1]-b[1])/h,m0=lim(i?(c[1]-a[1])/(c[0]-a[0]):s,s),m1=lim(i<k.length-2?(d[1]-b[1])/(d[0]-b[0]):s,s),t2=t*t,t3=t2*t;
  return(2*t3-3*t2+1)*b[1]+(t3-2*t2+t)*h*m0+(-2*t3+3*t2)*c[1]+(t3-t2)*h*m1}}

/* ── body shapes (metres; front is −z) ── */
const B={
 coupe:{L:4.5,w:[[-2.25,.8],[-1.9,.92],[-1.35,.97],[-.2,.93],[.7,.94],[1.4,1],[2,.96],[2.25,.88]],top:[[-2.25,.56],[-1.95,.68],[-1.3,.8],[-.75,.89],[.3,.94],[1.4,.99],[2.05,1.01],[2.25,.95]],bot:[[-2.25,.2],[-1.6,.17],[1.5,.18],[2.25,.32]],
   cab:{z0:-1.0,z1:1.95,y:.8,roof:[[-1,.84],[-.62,1.02],[-.1,1.24],[.3,1.29],[.8,1.24],[1.4,1.1],[1.95,.98]],w:[[-1,.74],[-.3,.79],[.6,.8],[1.4,.72],[1.95,.6]],tw:.74,r0:-.12,r1:.72,bp:.42},wf:-1.38,wr:1.36,wy:.34,wR:.345,wW:.27,n:3.1,fb:.055},
 gt:{L:4.6,w:[[-2.3,.82],[-1.9,.95],[-1.35,1],[-.2,.94],[.5,.95],[1.35,1.04],[2,1.01],[2.3,.93]],top:[[-2.3,.46],[-1.9,.6],[-1.35,.72],[-.8,.8],[.3,.92],[1.3,.98],[2,.99],[2.3,.93]],bot:[[-2.3,.15],[-1.6,.13],[1.5,.14],[2.3,.34]],
   cab:{z0:-1.3,z1:1.75,y:.7,roof:[[-1.3,.72],[-.85,.94],[-.3,1.13],[.05,1.17],[.6,1.13],[1.2,1.03],[1.75,.96]],w:[[-1.3,.78],[-.4,.81],[.4,.8],[1.2,.66],[1.75,.5]],tw:.7,r0:-.32,r1:.42,bp:.36},wf:-1.42,wr:1.36,wy:.345,wR:.35,wW:.31,n:2.9,fb:.075},
 sedan:{L:4.7,w:[[-2.35,.78],[-1.95,.88],[-1.4,.92],[0,.92],[1.4,.93],[2,.9],[2.35,.82]],top:[[-2.35,.66],[-2.05,.78],[-1.4,.88],[-.85,.96],[.3,.98],[1.5,1.02],[2.1,1.03],[2.35,.96]],bot:[[-2.35,.26],[-1.6,.22],[1.6,.22],[2.35,.32]],
   cab:{z0:-1.05,z1:1.8,y:.88,roof:[[-1.05,.92],[-.6,1.15],[-.15,1.38],[.3,1.44],[.9,1.41],[1.35,1.25],[1.8,1.03]],w:[[-1.05,.74],[0,.8],[1,.8],[1.8,.66]],tw:.76,r0:-.15,r1:.95,bp:.38},wf:-1.42,wr:1.4,wy:.33,wR:.335,wW:.23,n:3.3,fb:.03},
 suv:{L:4.75,w:[[-2.37,.84],[-2,.95],[-1.4,.98],[0,.96],[1.4,.98],[2,.96],[2.37,.9]],top:[[-2.37,.92],[-2.1,1.03],[-1.4,1.1],[-.9,1.14],[.3,1.16],[1.6,1.18],[2.2,1.18],[2.37,1.1]],bot:[[-2.37,.4],[-1.6,.34],[1.6,.34],[2.37,.45]],
   cab:{z0:-1.15,z1:2.3,y:1.04,roof:[[-1.15,1.1],[-.8,1.35],[-.45,1.66],[0,1.76],[1.2,1.78],[1.9,1.72],[2.14,1.5],[2.3,1.18]],w:[[-1.15,.8],[0,.86],[1.6,.86],[2.3,.8]],tw:.82,r0:-.38,r1:1.95,bp:.3},wf:-1.45,wr:1.42,wy:.41,wR:.415,wW:.28,n:4,fb:.05,arch:1},
 hatch:{L:4.0,w:[[-2,.76],[-1.7,.86],[-1.2,.9],[0,.89],[1.3,.91],[1.8,.88],[2,.82]],top:[[-2,.7],[-1.75,.83],[-1.2,.93],[-.75,1],[.3,1.02],[1.5,1.05],[1.85,1.05],[2,.98]],bot:[[-2,.27],[-1.4,.23],[1.4,.23],[2,.32]],
   cab:{z0:-.98,z1:1.95,y:.92,roof:[[-.98,.97],[-.6,1.22],[-.2,1.44],[.3,1.5],[1.1,1.48],[1.6,1.38],[1.82,1.2],[1.95,1.04]],w:[[-.98,.74],[0,.79],[1.2,.78],[1.95,.7]],tw:.78,r0:-.18,r1:1.55,bp:.34},wf:-1.25,wr:1.22,wy:.32,wR:.325,wW:.22,n:3.5,fb:.03},
 van:{L:5,w:[[-2.5,.8],[-2.2,.92],[-1.5,.95],[2,.95],[2.5,.9]],top:[[-2.5,.95],[-2.25,1.1],[-1.7,1.22],[0,1.25],[2.4,1.25],[2.5,1.2]],bot:[[-2.5,.32],[2.5,.34]],
   cab:{z0:-2.0,z1:2.46,y:1.1,roof:[[-2,1.16],[-1.6,1.6],[-1.2,1.95],[-.6,2.08],[2,2.08],[2.36,2],[2.46,1.3]],w:[[-2,.8],[-1,.88],[2,.88],[2.46,.84]],tw:.86,r0:-1.15,r1:2.2,bp:-.5},wf:-1.6,wr:1.6,wy:.35,wR:.355,wW:.24,n:5,fb:.02}};
B.hyper=JSON.parse(JSON.stringify(B.gt));Object.assign(B.hyper,{top:[[-2.3,.4],[-1.9,.56],[-1.35,.7],[-.85,.76],[.3,.9],[1.3,.99],[2,.97],[2.3,.86]],fb:.1,hyper:1});B.hyper.cab.r1=.3;
B.pick=JSON.parse(JSON.stringify(B.suv));Object.assign(B.pick,{L:5.3,w:B.suv.w.map(([z,w])=>[z*1.115,w]),top:[[-2.65,.92],[-2.3,1.05],[-1.5,1.12],[-.9,1.15],[.5,1.16],[2.65,1.16]],bot:[[-2.65,.42],[2.65,.46]],wf:-1.65,wr:1.65,pick:1});
Object.assign(B.pick.cab,{z0:-1.15,z1:.95,roof:[[-1.15,1.1],[-.8,1.35],[-.45,1.66],[0,1.74],[.6,1.73],[.82,1.6],[.95,1.18]],r1:.72,bp:.2,w:[[-1.15,.8],[0,.86],[.95,.84]]});

function wheelGeo(b,s,side,sport){ // centred on its axle; side −1 left, +1 right
  const R=s.wR,W=s.wW,g=new T.LatheGeometry([[.62,-.5],[.7,-.5],[.93,-.47],[.99,-.38],[1,-.2],[1,.2],[.99,.38],[.93,.47],[.7,.5],[.62,.5]].map(([r,x])=>new T.Vector2(r*R,x*W)),30),rot=new T.Matrix4().makeRotationZ(-Math.PI/2);
  b.geo(g,K.tyre,rot);
  b.geo(new T.LatheGeometry([[.7,.44],[.67,.46],[.64,.4],[.62,.1],[.6,-.45]].map(([r,x])=>new T.Vector2(r*R,x*W*side)),30),K.rim,rot);
  const N=sport?10:6;for(let i=0;i<N;i++){const a=i/N*Math.PI*2+(sport?(i%2?.13:-.13):0),m=new T.Matrix4().makeRotationX(a).multiply(new T.Matrix4().makeTranslation(side*W*.36,R*.36,0)).multiply(new T.Matrix4().makeRotationZ(side*.12));b.geo(new T.BoxGeometry(.03,R*.62,sport?.026:.06),K.rim,m)}
  b.geo(new T.CylinderGeometry(R*.14,R*.17,.05,14),K.rim,rot.clone().setPosition(side*W*.4,0,0));
  b.geo(new T.CylinderGeometry(R*.52,R*.52,.02,24),K.disc,rot.clone().setPosition(side*W*.12,0,0));
}
const I=new T.Matrix4();
export function carGeo(type,detail=1,wheels=false){
  const s=B[type],b=new Build();b.car=1;const w=curve(s.w),top=curve(s.top),bot=curve(s.bot),hl=s.L/2,NR=detail?116:40,NC=detail?69:29;
  const cap=(z,d)=>{const e=clamp((hl-Math.abs(z))/d,0,1);return Math.sqrt(Math.max(0,1-(1-e)**2))};
  const rows=[];for(let r=0;r<NR;r++){const t=r/(NR-1)*2-1;rows.push(hl*Math.sign(t)*(1-(1-Math.abs(t))**1.35))}rows[0]=-hl;rows[NR-1]=hl;
  b.grid(NR,NC,(r,c)=>{
    const z=rows[r],k=cap(z,.2),W=w(z),Y1=top(z),Y0=bot(z),ym=lerp(Y0,Y1,.56),a=c/(NC-1)*Math.PI*2-Math.PI/2,ca=Math.cos(a),sa=Math.sin(a),n=sa>0?s.n:s.n+1.5,q=(Math.abs(ca)**n+Math.abs(sa)**n)**(-1/n);
    let x=ca*q*W,y=ym+sa*q*(sa>0?Y1-ym:ym-Y0);
    const f=Math.exp(-(((z-s.wf)/.42)**2))+Math.exp(-(((z-s.wr)/.46)**2)),e=smooth(.55,.95,Math.abs(ca*q));
    x+=Math.sign(ca)*e*f*s.fb*.8*smooth(-.9,.3,sa);y+=sa>0?f*s.fb*smooth(.45,.85,Math.abs(ca*q))*smooth(0,.5,sa):0;
    x*=1-.055*smooth(.1,-.9,sa); // sills tuck in
    if(s.pick&&z>1.02&&z<2.55&&sa>0&&Math.abs(x)<.8)y-=.5*smooth(1.02,1.08,z)*smooth(2.55,2.49,z);
    return[x*lerp(.86,1,k),lerp(ym-.03,y,lerp(.62,1,k)),z];
  },K.paint,true,true);
  /* close the ends */
  for(const e of[0,NR-1]){const o=b.p.length/3,z=e?1:-1,src=e*NC;let y=0;for(let c=0;c<NC-1;c++)y+=b.p[(src+c)*3+1];b.p.push(0,y/(NC-1),rows[e]);b.n.push(0,0,z);b.k.push(0);for(let c=0;c<NC;c++){b.p.push(...b.p.slice((src+c)*3,(src+c)*3+3));b.n.push(0,0,z);b.k.push(0)}for(let c=0;c<NC-1;c++)e?b.i.push(o,o+1+c,o+2+c):b.i.push(o,o+2+c,o+1+c);
    if(b.triFix===undefined)b.triFix=1}
  const C=s.cab,roof=curve(C.roof),cw=curve(C.w),MR=detail?100:22,MC=detail?77:19;
  b.grid(MR,MC,(r,c)=>{const z=lerp(C.z0,C.z1,r/(MR-1)),W=cw(z),a=c/(MC-1)*Math.PI,ca=Math.cos(a),sa=Math.sin(a),n=3.6,q=(Math.abs(ca)**n+sa**n)**(-1/n),h=Math.max(roof(z)-C.y,.01),v=clamp(sa*q,0,1);
    return[ca*q*lerp(W,W*C.tw,v)*(1-.03*v*v),C.y+v*h-.02+.012*(1-ca*ca)*v,z]},K.cabin,true);
  /* dark core behind the wheel openings */
  const cw2=(s.w[2][1]-s.wW-.06)*2;b.box(cw2,.3,(s.wr-s.wf)+s.wR*2.1,0,s.wy+.06,(s.wr+s.wf)/2,K.trim);
  /* dark liners inside the wheel openings */
  for(const z of[s.wf,s.wr])for(const q of[-1,1]){const x1=w(z)+s.fb*.9,x0=x1-s.wW-.1,R=s.wR*1.135,L=(r,c)=>{const a=-.35+r/14*(Math.PI+.7);return[q*lerp(x0,x1-.035,c),s.wy+Math.sin(a)*R,z+Math.cos(a)*R]};b.grid(15,2,L,K.trim,false);b.grid(15,2,L,K.trim,true);b.geo(new T.CircleGeometry(R,20),K.trim,new T.Matrix4().makeRotationY(q*Math.PI/2).setPosition(q*x0,s.wy,z))}
  /* mirrors */
  const mz=C.z0+.62,mx=w(mz);for(const q of[-1,1]){const m=new T.Matrix4().compose(new T.Vector3(q*(mx+.05),C.y+.13,mz),new T.Quaternion(),new T.Vector3(.11,.065,.075));b.geo(new T.SphereGeometry(1,14,10),K.paint+20,m);b.box(.14,.025,.05,q*(mx-.04),C.y+.09,mz,K.trim)}
  const rz=hl,ry=bot(hl);
  if(type==='coupe'||type==='gt'||type==='hyper'){
    const W=w(hl-.2);b.box(W*1.5,.035,.34,0,ry-.05,rz-.12,K.trim,-.18);for(let i=-3;i<=3;i++)b.box(.022,.15,.36,i*W*.19,ry-.03,rz-.1,K.trim);
    for(const q of type==='coupe'?[-.52,-.4,.4,.52]:[-.13,.13]){b.geo(new T.CylinderGeometry(.052,.048,.18,18,1,true),K.chrome,new T.Matrix4().makeRotationX(Math.PI/2).setPosition(q,type==='coupe'?ry+.03:ry+.17,rz-.02));b.geo(new T.CircleGeometry(.05,18),K.trim,new T.Matrix4().makeTranslation(q,type==='coupe'?ry+.03:ry+.17,rz+.045))}
    b.box(w(-hl+.2)*1.86,.03,.3,0,bot(-hl)-.035,-hl+.18,K.trim);
    for(const q of[-1,1])b.box(.05,.06,2,q*(w(0)-.02),bot(0)+.0,0,K.trim);
    const sy=top(hl-.25)+(s.hyper?.3:type==='gt'?.24:.1),sw=w(hl-.25);
    b.grid(9,2,(r,c)=>{const t=r/8*Math.PI*2;return[(c*2-1)*sw*.93,sy+Math.sin(t)*.022+(Math.cos(t))*.02,hl-.2+Math.cos(t)*.16]},K.paint+20,true,false);
    for(const q of[-1,1]){b.box(.02,s.hyper?.2:.13,.4,q*sw*.93,sy,hl-.2,K.trim);b.box(.03,sy-top(hl-.3)+.06,.12,q*sw*.55,(sy+top(hl-.3))/2-.02,hl-.22,K.trim)}
  }else if(type==='suv'){for(const q of[-1,1])b.box(.05,.05,2,q*.62,1.81,.75,K.chrome);b.box(1.3,.05,.22,0,1.75,2.08,K.paint+20,.1)}
  if(type==='sedan'||type==='hatch'||type==='suv'||type==='pick'||type==='van')b.box(w(hl-.1)*1.5,.1,.05,0,ry+.06,rz-.02,K.trim);
  b.box(.46,.11,.012,0,lerp(bot(hl),top(hl),.42),hl+.012,K.plate);
  if(wheels)for(const z of[s.wf,s.wr])for(const q of[-1,1]){const t=new Build();wheelGeo(t,s,q,false);b.geo(t.done(),0,I);const n=t.k.length,o=b.k.length-n;for(let i=0;i<n;i++){b.k[o+i]=t.k[i];b.p[(o+i)*3]+=q*(w(z)-s.wW*.52);b.p[(o+i)*3+1]+=s.wy;b.p[(o+i)*3+2]+=z}}
  const g=b.done();g.userData={s,w,hl,hw:Math.max(...s.w.map(q=>q[1]))};return g;
}
export function truckGeo(){
  const b=new Build(),s={wR:.5,wW:.34};b.car=1;
  b.grid(14,29,(r,c)=>{const z=lerp(-4.6,-2.5,r/13),a=c/28*Math.PI*2-Math.PI/2,n=7,ca=Math.cos(a),sa=Math.sin(a),q=(Math.abs(ca)**n+Math.abs(sa)**n)**(-1/n),k=Math.sqrt(1-(1-clamp((z+4.6)/.25,.25,1))**2),lean=smooth(1.6,3.1,1.8+sa*q*1.25)*.34*smooth(-3.6,-4.6,z);return[ca*q*1.2*lerp(.93,1,k),1.8+sa*q*1.25*lerp(.95,1,k),z+lean]},22,true,true);
  b.box(2.3,2.4,.05,0,1.8,-4.42,22);b.box(2.5,2.75,6.9,0,2.5,1.1,K.cargo);b.box(2.2,.25,9,0,.95,0,K.trim);b.box(2.4,.5,.1,0,.75,4.5,K.trim);b.box(.46,.11,.02,0,.86,4.56,K.plate);
  for(const q of[-1,1]){b.box(.34,.14,.05,q*.95,.86,4.56,K.red);b.box(.16,.5,.12,q*1.36,2.3,-4.2,K.trim);b.box(.08,.5,3.4,q*1.18,.75,.2,K.trim)}
  for(const z of[-3.6,2.1,3.3])for(const q of[-1,1]){const t=new Build();wheelGeo(t,s,q,false);const o=b.k.length;b.geo(t.done(),0);for(let i=0;i<t.k.length;i++){b.k[o+i]=t.k[i];b.p[(o+i)*3]+=q*1.05;b.p[(o+i)*3+1]+=.5;b.p[(o+i)*3+2]+=z}}
  const g=b.done();g.userData={s:{wf:-99,wr:-99,wy:0,wR:0,cab:{z0:0,z1:0,y:0,r0:0,r1:0,bp:0},truck:1},hl:4.6,hw:1.28};return g;
}

/* ── surface shader ── */
const HEAD=`varying float vK;uniform vec4 uWh;uniform vec4 uCab;uniform vec4 uDim;uniform float uSt,uBrake,uTaxi,uLite,uInd,uHurt;uniform vec3 uCol;uniform vec4 uBrk;uniform sampler2D tPlate;
float bx(vec2 p,vec2 b,float r){vec2 q=abs(p)-b+r;return length(max(q,0.))+min(max(q.x,q.y),0.)-r;}
float ln(float d,float w){float f=fwidth(d);return 1.-smoothstep(w,w+f*1.2,abs(d));}
float kr,km;vec3 ke;float kc;`;
const COLOR=`{
 vec3 p=vOp,n=normalize(vOn);float ax=abs(p.x),k=vK+.5;kr=.32;km=.35;ke=vec3(0.);kc=1.;vec3 c=uCol;float hl=uDim.x,W=uDim.y;
 bool body=k<1.;if(k>20.){k-=20.;}
 float fl=texture2D(tN,p.zy*9.+p.x*5.).b;c*=.94+.12*fl;
 if(k<1.){
  if(body){
   vec2 a=p.zy-uWh.xz,b=p.zy-uWh.yz;float d=min(length(a),length(b)),R=uWh.w;
   if(ax>W-.36&&d<R*1.13&&p.y<uWh.z+R*1.2)discard;
   float side=smoothstep(.45,.7,abs(n.x));
   if(uSt<.5){c*=1.-.75*side*smoothstep(R*1.2,R*1.14,d);}else if(d<R*1.33&&ax>W-.4){c=vec3(.012);kr=.75;km=0.;kc=0.;}
   float s0=uDim.z;
   if(p.y<s0+.1&&n.y<.6){c=vec3(.01);kr=.5;km=0.;kc=.2;}
   /* doors, bonnet, boot, fuel cap */
   float z0=uCab.x+.5,z1=uCab.w+.62;float seam=0.;
   seam=max(seam,ln(bx(vec2(p.z-(z0+z1)*.5,p.y-(s0+uDim.w)*.5-.1),vec2((z1-z0)*.5,(uDim.w-s0)*.5+.06),.09),.004)*side);
   if(uSt>.5||uSt<-.5)seam=max(seam,ln(bx(vec2(p.z-z1-.42,p.y-(s0+uDim.w)*.5-.1),vec2(.42,(uDim.w-s0)*.5+.06),.09),.004)*side);
   float up=smoothstep(.5,.8,n.y);
   seam=max(seam,ln(bx(vec2(p.x,p.z-(uCab.x-hl)*.5-.02),vec2(W*.76,(uCab.x+hl)*.5-.12),.12),.005)*up*step(p.z,uCab.x));
   seam=max(seam,ln(bx(vec2(p.x,p.z-(uCab.y+hl)*.5),vec2(W*.72,max(hl-uCab.y,.1)*.5+.06),.06),.005)*up*step(uCab.y,p.z));
   c*=1.-.88*seam;kr=mix(kr,.8,seam);
   float hd=bx(vec2(p.z-z1+.2,p.y-uDim.w+.12),vec2(.09,.014),.012);if(side>.5&&hd<0.){c=mix(c*.6,vec3(.5),.3);km=.8;}
   /* nose */
   if(p.z<-hl+.6&&n.z<-.12){
    float gy=mix(s0,uDim.w,.24);float g=bx(vec2(p.x,p.y-gy-.02),vec2(W*(uSt<0.?.62:.5),uSt>.5?.17:.085),.05);
    float g2=bx(vec2(ax-W*.74,p.y-gy),vec2(.12,.07),.03);
    if(uSt>.5)g=min(g,bx(vec2(p.x,p.y-mix(s0,uDim.w,.63)),vec2(W*.46,.1),.05));
    if(min(g,g2)<0.){float m=step(.5,fract(p.x*26.+floor(p.y*34.)*.5))*step(.35,fract(p.y*34.));c=vec3(.008+.03*m);kr=.4;km=.3;kc=0.;}
    else if(min(g,g2)<.012){c=vec3(.015);kr=.25;}
    float hy=mix(s0,uDim.w,uSt>.5?.7:.68)+(ax-W*.6)*.2;vec2 h=vec2(ax-W*.71,p.y-hy);float L=bx(h,vec2(.17,uSt>.5?.06:.05),.035);
    if(L<0.){c=vec3(.02);kr=.06;km=.4;kc=1.;float dr=bx(h-vec2(0.,.03),vec2(.155,.007),.004);float e1=length(h-vec2(-.07,-.008)),e2=length(h-vec2(.06,-.008));
      ke=vec3(1.,.96,.88)*(step(dr,0.)*(2.6+uLite*2.)+(smoothstep(.032,.02,e1)+smoothstep(.032,.02,e2))*(.35+uLite*7.));}
   }
   /* tail */
   if(p.z>hl-.4&&n.z>.1){
    float ty=mix(s0,uDim.w,.74);float L=bx(vec2(ax-W*.66,p.y-ty),vec2(W*.3,.05),.03),bar=bx(vec2(p.x,p.y-ty),vec2(W*.9,uSt<0.?.02:.009),.008);
    if(uSt<0.)L=bx(vec2(ax-W*.6,p.y-ty),vec2(W*.36,.034),.02);
    if(L<.012){c=vec3(.03,.002,.002);kr=.08;km=.1;}
    if(min(L,bar)<0.){float in1=smoothstep(0.,-.012,bx(vec2(ax-W*.66,p.y-ty),vec2(W*.27,.032),.02));float strip=step(.25,fract(p.x*30.));
      ke=vec3(1.,.025,.012)*((uSt<0.?step(L,-.008)*(.75+.25*strip):in1*strip)*(1.1+uLite*1.3+uBrake*6.)+step(bar,0.)*(.7+uLite+uBrake*3.));
      ke+=vec3(1.,.42,.02)*6.*uInd*step(.0,p.x*uInd)*step(ax,W*.95)*step(W*.72,ax)*step(L,0.)*sign(uInd);}
    float pr=bx(vec2(p.x,p.y-mix(s0,uDim.w,.42)),vec2(.3,.085),.03);if(pr<0.){c=vec3(.012);kr=.5;kc=0.;}
    if(uSt<0.&&p.y<mix(s0,uDim.w,.24)){c=vec3(.012);kr=.45;kc=.2;}
   }
   if(uTaxi>.5&&side>.5){float q=step(.5,fract(p.z*4.+step(.5,fract(p.y*8.))*.5));if(abs(p.y-uDim.w*.76)<.0625)c=mix(vec3(.01),c,q);}
   float dirt=smoothstep(s0+.42,s0,p.y)*texture2D(tN,p.zy*.7).r;c=mix(c,vec3(.16,.12,.08),dirt*.3*(1.-uSnow*.5));kr=mix(kr,.7,dirt*.35);
   if(uHurt>0.){float q=texture2D(tN,p.zy*1.7+p.x).g;float h=smoothstep(.75-uHurt*.3,.8-uHurt*.3,q);c=mix(c,vec3(.2),h*.6);kr=mix(kr,.8,h);kc*=1.-h;}
  }
 }else if(k<2.){ /* greenhouse */
  float sd=abs(n.x);bool roof=n.y>.72&&p.z>uCab.z&&p.z<uCab.w;
  float pil=smoothstep(.02,0.,abs(sd-.5)-.13)*step(.12,abs(n.x));bool front=p.z<uCab.z+.1,back=p.z>uCab.w-.02;
  bool bp=sd>.6&&abs(p.z-uWh.x*0.-uDim2.x)<.035;bool cp=sd>.55&&p.z>uDim2.y;bool belt=p.y<uDim2.z+.045;
  if(roof){kr=.3;float e=bx(vec2(p.x,p.z-(uCab.z+uCab.w)*.5),vec2(.4,(uCab.w-uCab.z)*.36),.08);if(e<0.&&uSt<.5&&uTaxi<.5){c=vec3(.006);kr=.05;km=.0;}}
  else if(uTaxi>.5&&roof){}
  else if((pil>.5&&(front||back))||cp){}
  else if(bp||belt){c=vec3(.01);kr=.25;km=0.;}
  else{c=vec3(.007,.009,.011);kr=.035;km=.0;kc=1.;if(uHurt>.3){vec2 q=vec2(p.x+p.z*.8,p.y)*5.;float v=abs(texture2D(tN,q*.06).g-.5),v2=abs(texture2D(tN,q*.15).b-.5);float cr=smoothstep(.02,0.,v)+smoothstep(.03,0.,v2)*.7;cr*=smoothstep(.3,.6,uHurt);c=mix(c,vec3(.62,.68,.7),clamp(cr,0.,1.)*.8);kr=mix(kr,.5,cr);}if(back&&n.z>.1){float h=step(.86,fract(p.y*28.));c+=h*.02;}}
 }else if(k<3.){c=vec3(.012);kr=.55;km=.1;kc=.1;}
 else if(k<6.){c=vec3(.42,.43,.46);kr=.24;km=.95;kc=.4;}
 else if(k<7.){c=vec3(.014);kr=.88;km=0.;kc=0.;}
 else if(k<8.){vec2 q=vec2(p.x/.46+.5,(p.y-uDim2.w)/.11+.5);c=n.z>.5?texture2D(tPlate,q).rgb:vec3(.02);kr=.4;km=0.;ke=c*uLite*.25;}
 else if(k<9.){float r=step(.86,fract(p.z*2.6+.2));c=mix(uCol,vec3(.7),.55)*(1.-r*.12);if(abs(p.y-1.75)<.22)c=vec3(.5,.06,.05);if(abs(p.y-1.98)<.03)c=vec3(.8,.5,.08);kr=.6;km=0.;kc=0.;if(n.z>.5&&abs(p.x)<.012)c*=.2;}
 else if(k<10.){c=vec3(.25);kr=.35;km=1.;kc=0.;}
 else if(k<11.){c=vec3(.6);kr=.14;km=1.;}
 else if(k<12.){c=vec3(.1,0.,0.);ke=vec3(1.,.03,.01)*(1.+uLite*1.5+uBrake*5.);}
 else{ /* lorry cab */
  bool f=n.z<-.6;if(f&&p.y>1.95&&p.y<2.75&&ax<1.08||sd2(n)&&p.y>1.95&&p.y<2.65&&p.z<-3.3&&p.z>-4.2){c=vec3(.008);kr=.05;km=0.;}
  if(f&&p.y<1.6&&p.y>1.&&ax<.75){c=vec3(.02)*(1.+step(.5,fract(p.y*9.)));kr=.5;}
  if(f&&abs(p.y-.92)<.1&&abs(ax-.9)<.2)ke=vec3(1.,.95,.85)*(1.+uLite*7.);
 }
 if(body){float bk=p.z<0.?(p.x<0.?uBrk.x:uBrk.y):(p.x<0.?uBrk.z:uBrk.w);if(bk>.5&&max(ke.r,ke.b)>0.){ke*=.02;c=mix(c,vec3(.1),.6);kr=.6;}}
 float sn=uSnow*step(.0,p.y)*smoothstep(.72,.95,n.y)*step(k,2.)*smoothstep(.45,.7,texture2D(tN,p.xz*.8).r)*.5;c=mix(c,vec3(.85,.88,.92),sn);kr=mix(kr,.9,sn);kc*=1.-sn;
 diffuseColor.rgb=c;}`;
export function plateTex(){const c=document.createElement('canvas');c.width=256;c.height=64;const k=c.getContext('2d');k.fillStyle='#f4f4ef';k.fillRect(0,0,256,64);k.fillStyle='#15479e';k.fillRect(0,0,40,64);k.fillStyle='#fff';k.font='700 22px Vazirmatn,sans-serif';k.textAlign='center';k.fillText('KR',20,40);k.fillStyle='#111';k.font='800 42px Vazirmatn,sans-serif';k.fillText('٢١ ز ٧٠٣',148,47);k.strokeStyle='#222';k.lineWidth=4;k.strokeRect(2,2,252,60);const t=new T.CanvasTexture(c);t.colorSpace=T.SRGBColorSpace;t.anisotropy=8;return t}
let PLATE;
export function carMat(g,type,col,taxi=0){
  PLATE=PLATE||plateTex();const s=g.userData.s,C=s.cab,t=s.top?curve(s.top):()=>0,bo=s.bot?curve(s.bot):()=>0,hl=g.userData.hl;
  const st=['coupe','gt','hyper'].includes(type)?-1*(type==='coupe'?.4:1):s.arch?1:0;
  const m=new T.MeshPhysicalMaterial({clearcoat:1,clearcoatRoughness:.04,roughness:.3,metalness:.4,envMapIntensity:1.15});
  const u=m.userData.u={uWh:{value:new T.Vector4(s.wf,s.wr,s.wy,s.wR)},uCab:{value:new T.Vector4(C.z0,C.z1,C.r0,C.r1)},uDim:{value:new T.Vector4(hl,s.w?Math.max(...s.w.map(q=>q[1])):1.2,s.bot?bo(0):.5,s.top?t(0):1.2)},uDim2:{value:new T.Vector4(C.bp,lerp(C.r1,C.z1,.32),C.y,s.top?lerp(bo(hl),t(hl),.42):.86)},
    uSt:{value:st},uBrake:{value:0},uLite:{value:0},uInd:{value:0},uTaxi:{value:taxi},uHurt:{value:0},uBrk:{value:new T.Vector4()},uCol:{value:new T.Color(col)},tPlate:{value:PLATE}};
  return patch(m,{key:'car',vhead:'attribute float aK;attribute vec3 aO,aN;varying float vK;\n',vpos:'vK=aK;vOp=aO;vOn=aN;',head:HEAD+'uniform vec4 uDim2;bool sd2(vec3 n){return abs(n.x)>.7;}\n',color:COLOR,rough:'roughnessFactor=mix(kr,.12,uWet*.4*kc);metalnessFactor=km;',emis:'totalEmissiveRadiance+=ke;',out:'outgoingLight=mix(outgoingLight,outgoingLight*.3+diffuseColor.rgb*vec3(.55,.34,.16)*max(normalize(vOn).y,.12)*1.4+ke*.7,uTun);'});
}
/* depth pass must respect wheel cut-outs only visually; plain geometry is fine for shadows */
export class Car{ // the player's detailed car
  constructor(type,col){
    this.type=type;this.o=new T.Group();this.body=new T.Group();this.o.add(this.body);
    const g=this.g=carGeo(type,1);this.m=carMat(g,type,col);this.u=this.m.userData.u;this.mesh=new T.Mesh(g,this.m);this.mesh.castShadow=true;this.mesh.receiveShadow=true;this.body.add(this.mesh);
    const s=g.userData.s;this.w=[];
    for(const z of[s.wf,s.wr])for(const q of[-1,1]){const b=new Build();b.car=1;wheelGeo(b,s,q,true);const wg=b.done(),h=new T.Group(),m=new T.Mesh(wg,this.m);m.castShadow=true;h.add(m);h.position.set(q*(g.userData.w(z)+s.fb*.5-s.wW*.52),s.wy,z);this.o.add(h);this.w.push({h,m,f:z<0});}
    this.o.traverse(m=>{});this.sh=new T.Mesh(new T.PlaneGeometry(g.userData.hw*2.9,g.userData.hl*2.5).rotateX(-Math.PI/2),shadowMat);this.sh.position.y=.025;this.sh.renderOrder=2;this.o.add(this.sh);
  }
  color(c){this.u.uCol.value.set(c)}
  fix(){if(this.mesh.geometry!==this.g){this.mesh.geometry.dispose();this.mesh.geometry=this.g}this.u.uHurt.value=0;this.u.uBrk.value.set(0,0,0,0)}
  dispose(){this.mesh.geometry.dispose();this.g.dispose();for(const w of this.w)w.m.geometry.dispose()}
}
/* push the body in around a point (p and d are in the car's own frame); the paint keeps its original coordinates */
export function dent(mesh,p,d,depth,rad){
  let g=mesh.geometry;if(!g.userData.own){const u=g.userData,o=g.attributes;g=new T.BufferGeometry();g.setAttribute('position',o.position.clone());g.setAttribute('normal',o.normal.clone());for(const k of['aO','aN','aK'])g.setAttribute(k,o[k]);g.setIndex(mesh.geometry.index);g.boundingSphere=mesh.geometry.boundingSphere.clone();g.boundingSphere.radius+=.4;g.userData={...u,own:true};mesh.geometry=g}
  const P=g.attributes.position.array,O=g.attributes.aO.array,r2=rad*rad;let n=0;
  for(let i=0;i<P.length;i+=3){const x=P[i]-p.x,y=(P[i+1]-p.y)*.8,z=P[i+2]-p.z,q=x*x+y*y+z*z;if(q>r2)continue;const k=(1-q/r2)**1.5,w=k*depth*(1+.75*noise2(O[i]*7+O[i+1]*5,O[i+2]*7-O[i+1]*4,6));let a=P[i]+d.x*w,b=P[i+1]+d.y*w-w*.12,c=P[i+2]+d.z*w,ex=a-O[i],ey=b-O[i+1],ez=c-O[i+2],l=Math.hypot(ex,ey,ez),m=.42;if(l>m){a=O[i]+ex/l*m;b=O[i+1]+ey/l*m;c=O[i+2]+ez/l*m}P[i]=a;P[i+1]=b;P[i+2]=c;n++}
  if(n){g.attributes.position.needsUpdate=true;g.userData.dirty=true}return n}
export function smoothBody(mesh){const g=mesh.geometry;if(g.userData.dirty){g.userData.dirty=false;g.computeVertexNormals();g.attributes.normal.needsUpdate=true}}
/* soft contact shadow */
export const shadowMat=(()=>{const N=64,d=new Uint8Array(N*N*4);for(let y=0;y<N;y++)for(let x=0;x<N;x++){const u=Math.abs(x/(N-1)*2-1),v=Math.abs(y/(N-1)*2-1),q=(1-smooth(.35,.98,u))*(1-smooth(.5,.98,v));d[(y*N+x)*4+3]=q*215}const t=new T.DataTexture(d,N,N);t.magFilter=t.minFilter=T.LinearFilter;t.needsUpdate=true;return new T.MeshBasicMaterial({map:t,transparent:true,depthWrite:false,color:0,polygonOffset:true,polygonOffsetFactor:-2})})();

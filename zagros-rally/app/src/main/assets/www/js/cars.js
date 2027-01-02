// Every car is lofted from a few profile curves; lamps, seams, glass and grilles are drawn by the shader.
import {T,U,patch,clamp,lerp,smooth,noise2} from './gfx.js';
import {rim,rimOf} from './rims.js';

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
/* w half width, top bonnet–belt–boot, bot floor line; sec: shoulder drop, shoulder inset, top edge inset, crease depth, crown */
const B={
 coupe:{L:4.5,w:[[-2.25,.84],[-1.9,.92],[-1.35,.95],[-.2,.93],[.7,.94],[1.4,.985],[2,.95],[2.25,.87]],top:[[-2.25,.63],[-1.95,.73],[-1.3,.84],[-.75,.91],[.3,.95],[1.4,1],[2.05,1.02],[2.25,.96]],bot:[[-2.25,.2],[-1.6,.17],[1.5,.18],[2.25,.3]],sec:[.1,.075,.2,.016,.03],cap:[.84,.7,.17],bow:.24,
   cab:{z0:-1.0,z1:1.95,y:.82,roof:[[-1,.86],[-.62,1.04],[-.1,1.25],[.3,1.3],[.8,1.25],[1.4,1.11],[1.95,.99]],w:[[-1,.78],[-.3,.82],[.6,.83],[1.4,.76],[1.95,.64]],tw:.74,r0:-.1,r1:.74,bp:.62},wf:-1.38,wr:1.36,wy:.34,wR:.345,wW:.25,fb:.045},
 gt:{L:4.6,w:[[-2.3,.86],[-1.9,.95],[-1.35,.985],[-.2,.93],[.5,.95],[1.35,1.03],[2,1],[2.3,.93]],top:[[-2.3,.5],[-1.9,.62],[-1.35,.73],[-.8,.81],[.3,.93],[1.3,.985],[2,.99],[2.3,.93]],bot:[[-2.3,.15],[-1.6,.13],[1.5,.14],[2.3,.32]],sec:[.1,.09,.26,.02,.02],cap:[.84,.6,.2],bow:.3,
   cab:{z0:-1.3,z1:1.75,y:.72,roof:[[-1.3,.74],[-.85,.95],[-.3,1.14],[.05,1.18],[.6,1.14],[1.2,1.04],[1.75,.97]],w:[[-1.3,.8],[-.4,.83],[.4,.82],[1.2,.68],[1.75,.52]],tw:.7,r0:-.3,r1:.44,bp:.54},wf:-1.42,wr:1.36,wy:.34,wR:.345,wW:.3,fb:.05},
 sedan:{L:4.65,w:[[-2.325,.83],[-1.95,.885],[-1.4,.905],[0,.905],[1.4,.91],[2,.89],[2.325,.83]],top:[[-2.325,.74],[-2.08,.835],[-1.4,.92],[-.85,.975],[.3,1],[1.5,1.04],[2.1,1.065],[2.325,1.02]],bot:[[-2.325,.24],[-1.6,.2],[1.6,.2],[2.325,.3]],sec:[.075,.05,.12,.022,.028],cap:[.88,.8,.15],bow:.2,
   cab:{z0:-1.05,z1:1.82,y:.9,roof:[[-1.05,.94],[-.6,1.17],[-.15,1.4],[.3,1.455],[.9,1.42],[1.35,1.27],[1.82,1.055]],w:[[-1.05,.8],[0,.845],[1,.845],[1.82,.74]],tw:.75,r0:-.12,r1:.95,bp:.38},wf:-1.4,wr:1.32,wy:.325,wR:.33,wW:.215,fb:.018},
 suv:{L:4.7,w:[[-2.35,.86],[-2,.93],[-1.4,.95],[0,.95],[1.4,.95],[2,.93],[2.35,.88]],top:[[-2.35,.97],[-2.12,1.06],[-1.4,1.13],[-.9,1.16],[.3,1.18],[1.6,1.2],[2.2,1.2],[2.35,1.12]],bot:[[-2.35,.38],[-1.6,.33],[1.6,.33],[2.35,.43]],sec:[.07,.04,.1,.026,.03],cap:[.9,.86,.15],bow:.17,
   cab:{z0:-1.15,z1:2.28,y:1.06,roof:[[-1.15,1.12],[-.8,1.36],[-.45,1.66],[0,1.76],[1.2,1.785],[1.85,1.74],[2.1,1.53],[2.28,1.2]],w:[[-1.15,.85],[0,.89],[1.6,.89],[2.28,.84]],tw:.82,r0:-.35,r1:1.92,bp:.3},wf:-1.42,wr:1.38,wy:.4,wR:.405,wW:.265,fb:.03,arch:1},
 hatch:{L:4.0,w:[[-2,.8],[-1.7,.865],[-1.2,.885],[0,.885],[1.3,.895],[1.8,.87],[2,.82]],top:[[-2,.78],[-1.78,.88],[-1.2,.96],[-.75,1.02],[.3,1.04],[1.5,1.07],[1.85,1.07],[2,1]],bot:[[-2,.25],[-1.4,.21],[1.4,.21],[2,.3]],sec:[.07,.045,.12,.02,.03],cap:[.88,.82,.15],bow:.2,
   cab:{z0:-.98,z1:1.94,y:.94,roof:[[-.98,.99],[-.6,1.24],[-.2,1.46],[.3,1.52],[1.1,1.5],[1.6,1.41],[1.8,1.24],[1.94,1.06]],w:[[-.98,.78],[0,.825],[1.2,.82],[1.94,.75]],tw:.78,r0:-.15,r1:1.55,bp:.34},wf:-1.25,wr:1.22,wy:.315,wR:.32,wW:.205,fb:.02},
 van:{L:5,w:[[-2.5,.84],[-2.2,.92],[-1.5,.94],[2,.94],[2.5,.9]],top:[[-2.5,1],[-2.28,1.12],[-1.7,1.22],[0,1.25],[2.4,1.25],[2.5,1.2]],bot:[[-2.5,.32],[2.5,.34]],sec:[.06,.03,.08,.018,.03],cap:[.9,.86,.13],bow:.16,
   cab:{z0:-2.02,z1:2.46,y:1.12,roof:[[-2.02,1.18],[-1.6,1.6],[-1.2,1.94],[-.6,2.07],[2,2.08],[2.36,2],[2.46,1.3]],w:[[-2.02,.84],[-1,.905],[2,.905],[2.46,.87]],tw:.87,r0:-1.12,r1:2.2,bp:-.5},wf:-1.6,wr:1.6,wy:.345,wR:.35,wW:.22,fb:.015}};
B.hyper=JSON.parse(JSON.stringify(B.gt));Object.assign(B.hyper,{top:[[-2.3,.46],[-1.9,.58],[-1.35,.71],[-.85,.78],[.3,.9],[1.3,.99],[2,.97],[2.3,.86]],fb:.07,hyper:1});B.hyper.cab.r1=.3;
B.pick=JSON.parse(JSON.stringify(B.suv));Object.assign(B.pick,{L:5.3,w:B.suv.w.map(([z,w])=>[z*1.128,w]),top:[[-2.65,.98],[-2.38,1.08],[-1.5,1.14],[-.9,1.17],[.5,1.18],[2.65,1.18]],bot:[[-2.65,.42],[2.65,.46]],wf:-1.65,wr:1.65,pick:1});
Object.assign(B.pick.cab,{z0:-1.15,z1:.95,roof:[[-1.15,1.12],[-.8,1.36],[-.45,1.66],[0,1.75],[.6,1.74],[.82,1.61],[.95,1.2]],r1:.72,bp:.2,w:[[-1.15,.85],[0,.89],[.95,.88]]});

/* restyled: the saloon is longer and lower, with one band of light across nose and tail */
Object.assign(B.sedan,{L:4.86,w:[[-2.43,.84],[-2.05,.9],[-1.45,.92],[0,.915],[1.4,.925],[2.05,.9],[2.43,.83]],top:[[-2.43,.7],[-2.16,.8],[-1.45,.9],[-.9,.96],[.3,1],[1.5,1.05],[2.2,1.085],[2.43,1.03]],bot:[[-2.43,.22],[-1.7,.185],[1.7,.185],[2.43,.3]],wf:-1.47,wr:1.4,wy:.34,wR:.345,wW:.225,fc:3});
Object.assign(B.sedan.cab,{z0:-1.1,z1:2,roof:[[-1.1,.93],[-.62,1.17],[-.15,1.39],[.3,1.445],[.9,1.415],[1.45,1.26],[2,1.075]],w:[[-1.1,.8],[0,.85],[1,.85],[2,.74]],r1:1.02});
B.pick.fc=2;B.van.fc=2;B.hatch.cab.roof=B.hatch.cab.roof.map(([z,y])=>[z,y>1.1?y+.03:y]);
/* f: the older shape whose inside, seat and door it shares */
const like=(k,o,c)=>{const q=JSON.parse(JSON.stringify(B[k]));Object.assign(q,{f:k},o);Object.assign(q.cab,c);return q};
B.old=like('sedan',{fc:1,L:4.45,w:[[-2.225,.8],[-2,.835],[-1.4,.845],[0,.845],[1.4,.845],[2,.835],[2.225,.8]],top:[[-2.225,.8],[-2.1,.855],[-1.4,.895],[-.9,.925],[.3,.945],[1.5,.965],[2.1,.955],[2.225,.9]],bot:[[-2.225,.27],[-1.6,.235],[1.6,.235],[2.225,.29]],sec:[.045,.03,.06,.03,.014],cap:[.955,.91,.07],bow:.06,wf:-1.3,wr:1.25,wy:.305,wR:.31,wW:.19,fb:.006},
  {z0:-.95,z1:1.64,y:.855,roof:[[-.95,.9],[-.6,1.19],[-.3,1.375],[.1,1.42],[.8,1.41],[1.15,1.335],[1.64,.955]],w:[[-.95,.755],[0,.785],[1,.785],[1.64,.72]],tw:.82,r0:-.32,r1:1.06,bp:.36});
B.jeep=like('suv',{fc:2,L:4.95,w:B.suv.w.map(([z,w])=>[z*1.0532,w*1.035]),top:[[-2.475,1.04],[-2.3,1.12],[-1.5,1.17],[-.95,1.195],[.3,1.21],[1.6,1.22],[2.35,1.22],[2.475,1.15]],bot:[[-2.475,.42],[-1.7,.37],[1.7,.37],[2.475,.46]],cap:[.94,.91,.09],bow:.1,wf:-1.5,wr:1.44,wy:.425,wR:.43,wW:.28},
  {z0:-1.22,z1:2.42,y:1.09,roof:[[-1.22,1.15],[-.92,1.43],[-.6,1.73],[-.2,1.875],[1,1.905],[2.05,1.885],[2.27,1.72],[2.42,1.24]],w:[[-1.22,.88],[0,.915],[1.8,.915],[2.42,.88]],tw:.87,r0:-.48,r1:2.12,bp:.3});
B.ute=like('pick',{fc:2,L:5.1,tz:.52,w:B.suv.w.map(([z,w])=>[z*1.0851,w*.94]),top:[[-2.55,.96],[-2.3,1.05],[-1.5,1.11],[-.9,1.14],[.5,1.15],[2.55,1.15]],bot:[[-2.55,.42],[2.55,.46]],cap:[.92,.88,.12],bow:.12,wf:-1.6,wr:1.6,wy:.37,wR:.375,wW:.23},
  {z0:-1.15,z1:.44,y:1.03,roof:[[-1.15,1.09],[-.82,1.38],[-.5,1.64],[-.1,1.73],[.14,1.72],[.32,1.58],[.44,1.18]],w:[[-1.15,.8],[0,.835],[.44,.83]],r1:.24,bp:.08});
B.bus=like('van',{fc:4,L:5.5,w:[[-2.75,.88],[-2.4,.95],[-1.6,.975],[2.2,.975],[2.75,.94]],top:[[-2.75,1.04],[-2.5,1.16],[-1.9,1.25],[0,1.28],[2.6,1.28],[2.75,1.23]],bot:[[-2.75,.33],[2.75,.35]],wf:-1.78,wr:1.78,wy:.355,wR:.36},
  {z0:-2.24,z1:2.7,y:1.16,roof:[[-2.24,1.22],[-1.82,1.7],[-1.42,2.14],[-.9,2.4],[0,2.46],[2.3,2.46],[2.6,2.36],[2.7,1.4]],w:[[-2.24,.87],[-1.2,.935],[2.2,.935],[2.7,.9]],r0:-1.3,r1:2.42,bp:-.7});
/* the cars people here really drive: a long rear-driven saloon with a fine grille, a plainer family one, a middle-sized off-roader; the saloon of the town is short and upright */
Object.assign(B.sedan,{fc:5,L:4.56,w:[[-2.28,.79],[-2.02,.855],[-1.4,.88],[0,.88],[1.4,.88],[1.98,.865],[2.28,.8]],top:[[-2.28,.73],[-2.05,.85],[-1.4,.945],[-.9,1],[.3,1.02],[1.5,1.065],[2.05,1.095],[2.28,1.04]],bot:[[-2.28,.25],[-1.6,.21],[1.6,.21],[2.28,.31]],wf:-1.34,wr:1.26,wy:.318,wR:.323,wW:.205,fb:.014});
Object.assign(B.sedan.cab,{z0:-1.08,z1:1.8,y:.92,roof:[[-1.08,.96],[-.62,1.2],[-.18,1.42],[.3,1.49],[.85,1.47],[1.3,1.33],[1.8,1.085]],w:[[-1.08,.77],[0,.815],[1,.815],[1.8,.72]],r1:.96});
B.crown=like('sedan',{fc:5.5,L:4.87,w:[[-2.435,.82],[-2.15,.88],[-1.5,.9],[0,.9],[1.4,.9],[2.1,.885],[2.435,.82]],top:[[-2.435,.76],[-2.2,.86],[-1.5,.935],[-.95,.985],[.3,1.005],[1.5,1.05],[2.2,1.075],[2.435,1.02]],bot:[[-2.435,.23],[-1.7,.19],[1.7,.19],[2.435,.3]],cap:[.92,.86,.12],bow:.14,wf:-1.52,wr:1.36,wy:.335,wR:.34,wW:.22,fb:.018},
  {z0:-1.06,z1:1.98,y:.9,roof:[[-1.06,.95],[-.6,1.185],[-.14,1.405],[.35,1.465],[1,1.44],[1.48,1.3],[1.98,1.075]],w:[[-1.06,.79],[0,.835],[1,.835],[1.98,.74]],r1:1.12});
B.camry=like('sedan',{fc:5,L:4.8,w:[[-2.4,.82],[-2.1,.885],[-1.45,.91],[0,.91],[1.4,.91],[2.05,.89],[2.4,.82]],top:[[-2.4,.72],[-2.14,.83],[-1.45,.93],[-.9,.985],[.3,1.02],[1.5,1.075],[2.15,1.11],[2.4,1.05]],bot:[[-2.4,.22],[-1.7,.185],[1.7,.185],[2.4,.31]],bow:.22,wf:-1.42,wr:1.36,wy:.335,wR:.34,wW:.22,fb:.018},
  {z0:-1.14,z1:1.94,y:.92,roof:[[-1.14,.95],[-.66,1.2],[-.18,1.405],[.3,1.465],[.95,1.435],[1.42,1.29],[1.94,1.1]],w:[[-1.14,.79],[0,.845],[1,.845],[1.94,.74]],r1:1.06});
B.prado=like('suv',{fc:2,L:4.76,w:B.suv.w.map(([z,w])=>[z*1.013,w*.99]),top:[[-2.38,1.02],[-2.18,1.1],[-1.45,1.15],[-.92,1.175],[.3,1.19],[1.6,1.2],[2.25,1.2],[2.38,1.13]],bot:[[-2.38,.42],[-1.65,.37],[1.65,.37],[2.38,.46]],cap:[.92,.88,.12],bow:.14,wf:-1.42,wr:1.37,wy:.4,wR:.405,wW:.265},
  {z0:-1.18,z1:2.32,y:1.07,roof:[[-1.18,1.13],[-.85,1.4],[-.52,1.7],[-.1,1.835],[1,1.865],[1.95,1.835],[2.17,1.67],[2.32,1.22]],w:[[-1.18,.85],[0,.895],[1.7,.895],[2.32,.86]],tw:.85,r1:2,bp:.3});
B.suv.fc=B.hatch.fc=5;
/* tauter sheet metal: crisper shoulders, blunter noses and tails, flatter flanks */
for(const[k,q]of Object.entries({sedan:{sec:[.05,.07,.115,.024,.018],cap:[.935,.88,.12],bow:.17},crown:{sec:[.05,.075,.12,.024,.018],cap:[.95,.9,.1],bow:.13},camry:{sec:[.05,.075,.12,.026,.018],cap:[.93,.87,.13],bow:.19},prado:{sec:[.045,.055,.09,.03,.02],cap:[.95,.92,.09],bow:.12},jeep:{sec:[.045,.055,.09,.03,.02],cap:[.96,.93,.08],bow:.09},ute:{sec:[.045,.05,.09,.03,.018],cap:[.95,.92,.09],bow:.1},pick:{sec:[.045,.055,.09,.03,.02],cap:[.95,.92,.09],bow:.12},suv:{sec:[.05,.055,.1,.028,.02],cap:[.94,.9,.11],bow:.15},hatch:{sec:[.05,.06,.115,.024,.02],cap:[.93,.88,.12],bow:.18}}))Object.assign(B[k],q);
for(const[k,d]of[['suv',.075],['prado',.075],['jeep',.075],['pick',.02],['hatch',.05],['van',.06],['bus',.08]]){const c=B[k].cab;c.w=c.w.map(([z,w],i)=>[z,i===c.w.length-1?w-d:w])}
export const fam=t=>B[t]?B[t].f||t:t==='tipper'?'truck':t,TWO=['coupe','gt','hyper','ute'];

function wheelGeo(b,s,side,sport,n0=40,style=''){ // centred on its axle; side −1 left, +1 right
  const R=s.wR,W=s.wW,rot=new T.Matrix4().makeRotationZ(-Math.PI/2),L=(P,k,n=n0)=>{let g=new T.LatheGeometry(P.map(([r,x])=>new T.Vector2(r*R,x*W)),n);b.geo(g,k,rot)};
  L([[.66,-.5],[.7,-.505],[.8,-.515],[.92,-.49],[.965,-.44],[.99,-.37],[1,-.24],[1,-.235],[.985,-.225],[.985,-.205],[1,-.195],[1,-.03],[.985,-.02],[.985,.02],[1,.03],[1,.195],[.985,.205],[.985,.225],[1,.235],[1,.24],[.99,.37],[.965,.44],[.92,.49],[.8,.515],[.7,.505],[.66,.5]],K.tyre);
  const q=side;L((q>0?[[.725,.5],[.7,.525],[.675,.52],[.655,.47],[.64,.2],[.6,-.42]]:[[.6,.42],[.64,-.2],[.655,-.47],[.675,-.52],[.7,-.525],[.725,-.5]]),K.rim);
  if(style){rim(b,K,R,W,side,style,n0<30);return}
  /* spokes: tapered, dished, with a rounded back */
  const N=sport?10:s.arch?6:5,tw=sport?.1:0;for(let i=0;i<N;i++){const a=i/N*Math.PI*2+(sport?(i%2?tw:-tw)*1.5:0),ca=Math.cos(a),sa=Math.sin(a),w0=sport?.03:.075,w1=sport?.024:.05,P=[[-.5,-.05],[-.46,-.012],[-.22,0],[.22,0],[.46,-.012],[.5,-.05]];
    b.grid(7,6,(r,c)=>{const t=r/6,h=R*lerp(.1,.665,t),wd=lerp(w0,w1,t)*(1+.35*(1-t)**3+.3*t**6),x=q*(W*lerp(.33,.43,t*t)+P[c][1]*(1+.4*(1-t))),u=P[c][0]*wd;return[x,ca*h-sa*u,sa*h+ca*u]},K.rim,q<0)}
  b.geo(new T.CylinderGeometry(R*.2,R*.24,.05,24),K.rim,new T.Matrix4().makeRotationZ(-Math.PI/2*q).setPosition(q*(W*.33-.02),0,0));b.geo(new T.CylinderGeometry(R*.085,R*.1,.02,20),K.trim,new T.Matrix4().makeRotationZ(-Math.PI/2*q).setPosition(q*(W*.33+.012),0,0));
  for(let i=0;i<5;i++){const a=i/5*Math.PI*2+.3;b.geo(new T.CylinderGeometry(.009,.01,.014,6),K.chrome,new T.Matrix4().makeRotationZ(-Math.PI/2*q).setPosition(q*(W*.33+.01),Math.cos(a)*R*.155,Math.sin(a)*R*.155))}
  b.geo(new T.CylinderGeometry(R*.52,R*.52,.02,30),K.disc,rot.clone().setPosition(q*W*.08,0,0));
}
/* smooth curve through points at uneven distances (keeps close pairs as a crease) */
function spline(P,N){const n=P.length,at=i=>i<0?[-P[-i][0],P[-i][1]]:i>=n?[-P[2*n-2-i][0],P[2*n-2-i][1]]:P[i],o=[];
  for(let i=0;i<n-1;i++){const a=at(i-1),b=at(i),c=at(i+1),d=at(i+2),D=(p,q)=>Math.max(Math.hypot(p[0]-q[0],p[1]-q[1])**.5,1e-4),t1=D(a,b),t2=t1+D(b,c),t3=t2+D(c,d);
    for(let k=0;k<N[i];k++){const t=lerp(t1,t2,k/N[i]),L=(p,q,x,y)=>{const u=(y-t)/(y-x),v=(t-x)/(y-x);return[p[0]*u+q[0]*v,p[1]*u+q[1]*v]},A=L(a,b,0,t1),B_=L(b,c,t1,t2),C=L(c,d,t2,t3),E=L(A,B_,0,t2),F=L(B_,C,t1,t3);o.push(L(E,F,t1,t2))}}
  o.push(P[n-1]);return o}
const SEG=[[1,1,1,2,2,1,2,2,1,1],[2,2,3,4,4,2,4,5,4,4],[1,1,1,1,1,1,1,1,1,1]];
const I=new T.Matrix4();
/* detail 1 = the player's, 0 = traffic, -1 = seen from afar (2 000 instead of 17 000 triangles) */
export function carGeo(type,detail=1,wheels=false,inside=null){const lod=detail<0;if(lod)detail=0;
  const s=B[type],F_=fam(type),b=new Build();b.car=1;const w=curve(s.w),top=curve(s.top),bot=curve(s.bot),C=s.cab,roof=curve(C.roof),cw=curve(C.w),hl=s.L/2,[sd,si,te,cr,cn]=s.sec,[cx,cy,rf]=s.cap,seg=SEG[lod?2:detail?1:0],HN=seg.reduce((a,b)=>a+b),NC=HN*2+1,CN=detail?9:lod?2:3,MN=detail?96:lod?18:30;
  const bell=z=>[Math.exp(-(((z-s.wf)/.42)**2)),Math.exp(-(((z-s.wr)/.46)**2))],need=s.wy+s.wR*1.13+.085,lf=Math.max(0,need-(top(s.wf)-sd)),lr=Math.max(0,need-(top(s.wr)-sd));
  /* half cross-section, floor's middle to bonnet's middle */
  const half=z=>{const W=w(z),Y0=bot(z),Y1=top(z),H=Y1-Y0,[f,g]=bell(z),f2=f+g,X=W+f2*s.fb,up=f*lf+g*lr,tray=s.pick?smooth(s.tz||1.02,(s.tz||1.02)+.06,z)*smooth(hl-.1,hl-.16,z):0,ys=Y1-sd+up;
    return[[0,Y0],[W*.86,Y0],[W*.952,Y0+.03],[lerp(W,X,.6)*.982,Y0+.14*H+.02],[X,Y0+.45*H],[X-.004,Y0+.7*H],[X-.004-cr,Y0+.7*H+.03],[W-si+f2*s.fb*.7,ys],[W-te,Y1-.014+up*.55],tray?[lerp(W*.5,.79,tray),Y1+cn*.7-.49*tray]:[W*.5,Y1+cn*.7+up*.1],[0,Y1+cn-.52*tray]]};
  const Zs=[];for(let i=0;i<CN;i++){const a=i/CN*Math.PI/2;Zs.push([-hl+rf*(1-Math.cos(a)),Math.sin(a)])}for(let i=0;i<=MN;i++)Zs.push([lerp(-hl+rf,hl-rf,i/MN),1]);for(let i=CN-1;i>=0;i--){const a=i/CN*Math.PI/2;Zs.push([hl-rf*(1-Math.cos(a)),Math.sin(a)])}
  const NR=Zs.length,secs=Zs.map(([z])=>spline(half(z),seg)),put=(r,c,sc=1)=>{const[z,k]=Zs[r],h=c-HN,P=secs[r][Math.abs(h)],Y0=bot(z),Y1=top(z),ym=lerp(Y0,Y1,.5),W=w(z);let x=Math.sign(h)*P[0]*lerp(cx,1,k)*sc,y=lerp(ym,P[1],lerp(cy,1,k)*sc),Z=z;
    const u=Math.min(1.1,Math.abs(x)/W),v=(y-ym)/Math.max(P[1]>ym?Y1-ym:ym-Y0,.05);if(z<0){const e=1-smooth(-hl+.25,-hl+1.05,z),d=1-smooth(-hl+.1,-hl+.55,z);Z+=s.bow*u**2.6*e+(v>0?.085*v*v:.05*v*v)*d}else{const e=1-smooth(hl-.2,hl-.8,z),d=1-smooth(hl-.1,hl-.5,z);Z-=s.bow*.6*u**2.6*e+(v>0?.05*v*v:.06*v*v)*d}
    return[x,y,Z]};
  b.grid(NR,NC,put,K.paint,true,true);
  /* close both ends with rings that follow the same curve */
  for(const e of[0,NR-1])b.grid(detail?7:lod?3:4,NC,(r,c)=>put(e,c,Math.max(1-r/(detail?6:lod?2:3),.001)),K.paint,!!e,true);
  /* height of the body's upper skin at a point */const skinY=(x,z)=>{const h=half(z);x=Math.abs(x);for(let i=h.length-1;i>6;i--)if(x<=h[i-1][0]&&x>=h[i][0])return lerp(h[i][1],h[i-1][1],(x-h[i][0])/Math.max(h[i-1][0]-h[i][0],1e-4));return h[7][1]-.03};
  if(inside){/* take away the skin that would cover the seats: how far each point lies inside the opening goes into its kind (.25 = on the edge), so that the edge is a clean line and not the outline of triangles */const q=[],P=b.p,rf=curve(s.cab.roof),ins=i=>{const x=Math.abs(P[i*3]),y=P[i*3+1],z=P[i*3+2],W=cw(clamp(z,s.cab.z0,s.cab.z1)),v=clamp((y-s.cab.y+.02)/Math.max(rf(z)-s.cab.y,.01),0,1);return Math.min(z-s.cab.z0-.01,inside.zs-z,y-lerp(bot(z),top(z),.6),Math.max(v<1?(1-v**3.6)**(1/3.6)*lerp(W,W*s.cab.tw,v)-.004-x:-1,Math.min(z-s.cab.z0-.16,W-.012-x)))},I=b.k.map((_,i)=>ins(i));I.forEach((f,i)=>b.k[i]=clamp(.25+f*.5,.01,.49));for(let i=0;i<b.i.length;i+=3)if(!(I[b.i[i]]>0&&I[b.i[i+1]]>0&&I[b.i[i+2]]>0))q.push(b.i[i],b.i[i+1],b.i[i+2]);b.i=q}
  /* cabin: the kind carries the distance from the roof's corner line, so pillars and window edges can be drawn to size */
  const MR=detail?100:lod?15:26,MC=detail?77:lod?13:21,cab=(z,c)=>{const W=cw(z),a=c/(MC-1)*Math.PI,ca=Math.cos(a),sa=Math.sin(a),n=3.8,q=(Math.abs(ca)**n+sa**n)**(-1/n),h=Math.max(roof(z)-C.y,.01),v=clamp(sa*q,0,1);return[ca*q*lerp(W,W*C.tw,v)*(1-.03*v*v),C.y+v*h-.02+.014*(1-ca*ca)*v,z]};
  b.grid(MR,MC,(r,c)=>cab(lerp(C.z0,C.z1,r/(MR-1)),c),K.cabin,true);{const o=b.k.length-MR*MC,m=(MC-1)/4;for(let r=0;r<MR;r++){const at=c=>(o+r*MC+c)*3,D=[0];for(let c=1;c<MC;c++){const i=at(c),j=at(c-1);D.push(D[c-1]+Math.hypot(b.p[i]-b.p[j],b.p[i+1]-b.p[j+1]))}for(let c=0;c<MC;c++){const e=c<=(MC-1)/2?D[c]-D[m]:D[MC-1-m]-D[c];b.k[o+r*MC+c]=1+clamp(e,-1.15,1.15)*.4}}}
  /* dark core behind the wheel openings */
  const cw2=(s.w[2][1]-s.wW-.06)*2;if(!inside)b.box(cw2,.3,(s.wr-s.wf)+s.wR*2.1,0,s.wy+.06,(s.wr+s.wf)/2,K.trim);else{const a=s.wf-s.wR,c=s.cab.z0+.26,d=inside.zs,e=s.wr+s.wR;const bx=(p,q)=>{const y1=Math.min(s.wy+.33,top(p)-.07,top(q)-.07),y0=s.wy-.09;b.box(cw2,y1-y0,q-p,0,(y0+y1)/2,(p+q)/2,K.trim)};bx(a,c);if(e>d)bx(d,e);b.box(cw2,.05,d-c+.1,0,inside.fl-.03,(c+d)/2,33)}
  /* dark liners inside the wheel openings */
  if(!lod)for(const z of[s.wf,s.wr])for(const q of[-1,1]){const x1=w(z)+s.fb*.9,x0=x1-s.wW-.1,R=s.wR*1.135,L=(r,c)=>{const a=-.35+r/14*(Math.PI+.7);const Zz=z+Math.cos(a)*R,X=lerp(x0,Math.min(x1,w(Zz)+(z<0&&Zz<z?-.03:.0))-.035,c);return[q*X,Math.max(bot(Zz)+.015,Math.min(s.wy+Math.sin(a)*R,skinY(X,Zz)-.02)),Zz]};b.grid(15,2,L,K.trim,false);b.grid(15,2,L,K.trim,true);for(const f of[false,true])b.grid(15,2,(r,c)=>{const p=L(r,0);return c?[p[0],bot(p[2])+.015,p[2]]:p},K.trim,f)}
  /* mirrors */
  const mz=C.z0+.62,mx=cw(mz)+.13;if(lod)for(const q of[-1,1])b.box(.2,.13,.1,q*mx,C.y+.125,mz,K.paint+20);else for(const q of[-1,1]){b.grid(9,21,(r,c)=>{const t=r/8,a=c/20*Math.PI*2,ca=Math.cos(a),sa=Math.sin(a),e=(Math.abs(ca)**3.2+Math.abs(sa)**3.2)**(-1/3.2),k=r?Math.sqrt(1-(1-Math.min(1,t*1.25+.08))**2):.001;return[q*(mx+ca*e*.105*k-.012*(1-k)),C.y+.125+sa*e*(.066+.008*ca)*k,mz-.075+t*.125]},K.paint+20,q>0,true);/* a dark rim, and the glass a little behind it */const rim=(k,z,c)=>{const a=c/20*Math.PI*2,ca=Math.cos(a),sa=Math.sin(a),e=(Math.abs(ca)**3.2+Math.abs(sa)**3.2)**(-1/3.2)*k;return[q*(mx+ca*e*.105),C.y+.125+sa*e*(.066+.008*ca),mz+z]};b.grid(4,21,(r,c)=>rim([1.005,.985,.925,.915][r],[.049,.053,.052,.043][r],c),K.trim,q>0,true);b.grid(3,21,(r,c)=>rim([.93,.5,.001][r],.0445,c),39,q>0,true);b.box(.13,.03,.055,q*(mx-.1),C.y+.07,mz-.01,K.trim,0,0,q*.35)}
  const rz=hl,ry=bot(hl);
  if(type==='coupe'||type==='gt'||type==='hyper'){
    const W=w(hl-.2);b.box(W*1.5,.035,.34,0,ry-.05,rz-.12,K.trim,-.18);for(let i=-3;i<=3;i++)b.box(.022,.15,.36,i*W*.19,ry-.03,rz-.1,K.trim);
    for(const q of type==='coupe'?[-.52,-.4,.4,.52]:[-.13,.13]){b.geo(new T.CylinderGeometry(.052,.048,.18,18,1,true),K.chrome,new T.Matrix4().makeRotationX(Math.PI/2).setPosition(q,type==='coupe'?ry+.03:ry+.17,rz-.02));b.geo(new T.CircleGeometry(.05,18),K.trim,new T.Matrix4().makeTranslation(q,type==='coupe'?ry+.03:ry+.17,rz+.045))}
    b.grid(5,25,(r,c)=>{const u=c/12-1,q=[[0,0],[0,.022],[.34,.022],[.34,0],[0,0]][r];return[u*w(-hl+.25)*.97,bot(-hl)-.03+q[1],-hl-.05+s.bow*Math.abs(u)**2.6+q[0]]},K.trim,true);
    for(const q of[-1,1])b.box(.05,.06,2,q*(w(0)-.02),bot(0)+.0,0,K.trim);
    const sy=top(hl-.25)+(s.hyper?.3:type==='gt'?.24:.1),sw=w(hl-.25);
    b.grid(9,2,(r,c)=>{const t=r/8*Math.PI*2;return[(c*2-1)*sw*.93,sy+Math.sin(t)*.022+(Math.cos(t))*.02,hl-.2+Math.cos(t)*.16]},K.paint+20,true,false);
    for(const q of[-1,1]){b.box(.02,s.hyper?.2:.13,.4,q*sw*.93,sy,hl-.2,K.trim);b.box(.03,sy-top(hl-.3)+.06,.12,q*sw*.55,(sy+top(hl-.3))/2-.02,hl-.22,K.trim)}
  }else if(F_==='suv'){const k_=type==='jeep';if(k_){for(const q of[-1,1]){b.box(.17,.035,1.72,q*(w(0)+.03),bot(0)+.0,-.02,K.trim);b.box(.03,.012,1.6,q*(w(0)+.07),bot(0)+.024,-.02,K.chrome);for(const z of[-.35,.75,1.75])b.box(.03,.05,.08,q*.72,1.9,z,K.trim);tube(b,[q*.72,1.935,-.45],[q*.72,1.93,1.95],.016,.016,K.chrome,8)}}else{for(const q of[-1,1]){tube(b,[q*.655,1.79,-.05],[q*.655,1.8,1.65],.015,.015,K.chrome,10);for(const z of[0,.8,1.6])b.box(.03,.07,.09,q*.655,1.765,z,K.trim)}b.grid(7,15,(r,c)=>{const u=c/7-1,a=r/6*Math.PI*2;return[u*.66,1.75-.03*u*u+Math.sin(a)*.02,2-.05*u*u+Math.cos(a)*.13]},K.paint+20,true)}}
  extras(b,s,type,{w,top,bot,roof,cw,hl,lod,detail});
  if(['sedan','hatch','suv','pick','van'].includes(F_))b.grid(5,21,(r,c)=>{const u=c/10-1,q=[[-.06,-.01],[.012,.01],[.012,.085],[-.05,.1],[-.06,-.01]][r];return[u*w(hl-.12)*.86,ry+q[1]+.02,rz-s.bow*.6*Math.abs(u*.9)**2.6+q[0]]},K.trim,false);
  b.box(.46,.11,.012,0,lerp(bot(hl),top(hl),.42),hl+.012,K.plate);if(!lod&&type!=='old')b.box(.46,.11,.014,0,lerp(bot(-hl),top(-hl),.36),-hl-.012,K.plate);
  handles(b,s,type,half,top,lod);
  if(wheels)for(const z of[s.wf,s.wr])for(const q of[-1,1]){if(lod){const R=s.wR,W=s.wW,x=q*(w(z)-W*.52);b.geo(new T.LatheGeometry([[.66,-.46],[.94,-.48],[1,-.3],[1,.3],[.94,.48],[.66,.46]].map(([r,x])=>new T.Vector2(r*R,x*W)),14),K.tyre,new T.Matrix4().makeRotationZ(-Math.PI/2).setPosition(x,s.wy,z));b.geo(new T.CircleGeometry(R*.68,12).rotateY(q*Math.PI/2),K.rim,new T.Matrix4().makeTranslation(x+q*W*.36,s.wy,z));continue}const t=new Build();wheelGeo(t,s,q,false);b.geo(t.done(),0,I);const n=t.k.length,o=b.k.length-n;for(let i=0;i<n;i++){b.k[o+i]=t.k[i];b.p[(o+i)*3]+=q*(w(z)-s.wW*.52);b.p[(o+i)*3+1]+=s.wy;b.p[(o+i)*3+2]+=z}}
  const g=b.done();g.userData={s,w,hl,hw:Math.max(...s.w.map(q=>q[1])),side:z=>spline(half(z),SEG[1])};return g;
}
/* door handles, one for each door */
function handles(b,s,type,half,top,lod){if(lod||['coupe','gt','hyper'].includes(type))return;const C=s.cab,F=fam(type),z1=s.pick?C.z1-.02:C.r1+(F==='van'?-.9:F==='sedan'?.42:F==='suv'?C.bp+1.02-C.r1:F==='hatch'?C.bp+.92-C.r1:.5),y=top(0)-.115,D=[z1-.2];if(C.bp<z1-.4)D.push(C.bp-.17);
  for(const z of D){const P=spline(half(z),SEG[1]);let x=0;for(let i=1;i<P.length;i++)if(P[i][0]>.5&&P[i][1]>=y&&P[i-1][1]<y){x=lerp(P[i-1][0],P[i][0],(y-P[i-1][1])/(P[i][1]-P[i-1][1]));break}if(!x)continue;
    for(const q of[-1,1])b.grid(9,11,(r,c)=>{const t=r/8*2-1,a=c/10*Math.PI*2,k=Math.sqrt(Math.max(1-t**6,.001)),bow=.022*(1-t**4);return[q*(x+bow+Math.cos(a)*.0075*k),y+.004+Math.sin(a)*.0125*k,z+t*.088]},type==='old'?K.chrome:K.paint+20,q>0,true)}}
/* things bolted on: bumpers, wipers, aerial, the rack of a pick-up and the cage of a small lorry */
function extras(b,s,type,{w,top,bot,roof,cw,hl,lod}){const C=s.cab,F=fam(type);
  if(!lod&&!['gt','hyper'].includes(type))for(const x of[-.52,.12]){const z=C.z0+.1,y=roof(z)+.012;tube(b,[x-.06,y-.02,z-.06],[x+.4,roof(z+.05)+.012,z+.07],.007,.005,K.trim,5)}
  if(!lod&&['sedan','hatch','jeep','suv','crown','camry','prado'].includes(type)){const z=C.r1-.12;b.grid(5,7,(r,c)=>{const t=r/4,a=c/6*Math.PI*2;return[Math.cos(a)*.028*(1-t*.7),roof(z)+t*.065-.012,z+t*.07+Math.sin(a)*.09*(1-t)]},K.paint+20,true,true)}
  if(!lod&&F!=='van')for(const q of[-1,1])tube(b,[q*.42,bot(hl)-.0,hl-.35],[q*.42,bot(hl)-.02,hl+.0],.03,.03,K.chrome,10);
  /* flaps behind the wheels, a hook to be towed by, washers on the bonnet */if(!lod&&!['gt','hyper','bus'].includes(type)){for(const q of[-1,1])for(const z of[s.wf,s.wr])b.box(.17,.2,.014,q*(w(z)-.13),s.wy-.09,z+s.wR+.07,K.trim,.1);const y=bot(hl-.2)+.03,z=hl-.12;b.grid(9,6,(r,c)=>{const a=r/8*Math.PI*2,e=c/5*Math.PI*2,R=.034+Math.cos(e)*.008;return[.3+Math.sin(e)*.008,y-.03+Math.cos(a)*R,z+Math.sin(a)*R]},K.trim,true,true);if(F!=='van')for(const x of[-.3,.3])b.box(.035,.014,.028,x,top(C.z0-.14)+.004,C.z0-.14,K.trim)}
  if(type==='old')for(const q of[-1,1]){const y=lerp(bot(q*hl),top(q*hl),.33),W=w(q*(hl-.1));b.box(W*1.98,.1,.09,0,y,q*(hl+.035),K.trim);b.box(W*1.98,.028,.095,0,y+.04,q*(hl+.037),K.chrome);for(const e of[-1,1])b.box(.07,.1,.3,e*(W-.01),y,q*(hl-.12),K.trim)}
  if(type==='pick'){const z=C.z1+.16,y=top(z);for(const q of[-1,1]){tube(b,[q*.74,y-.02,z],[q*.62,y+.52,z+.06],.032,.032,K.chrome,10);tube(b,[q*.62,y+.52,z+.06],[q*.74,y+.0,z+.75],.026,.026,K.chrome,10)}tube(b,[-.63,y+.52,z+.06],[.63,y+.52,z+.06],.032,.032,K.chrome,10);b.box(1.7,.09,.16,0,bot(hl)+.12,hl+.07,K.chrome);for(const q of[-1,1])b.box(.12,.03,1.9,q*(w(0)+.01),bot(0)+.01,-.05,K.trim)}
  if(type==='ute'){/* bars round the load, boards low down, a blue sheet over it */const z0=C.z1+.12,z1=hl-.06,X=.84,y=top(1.6),h=.86,n=lod?3:6;for(const q of[-1,1]){for(let i=0;i<=n;i++)b.box(.035,h,.035,q*X,y+h/2,lerp(z0,z1,i/n),K.trim);for(const e of lod?[1]:[.35,.7,1])b.box(.03,.03,z1-z0,q*X,y+h*e,(z0+z1)/2,K.trim);b.box(.018,.24,z1-z0,q*(X-.02),y+.12,(z0+z1)/2,43)}for(const z of[z0,z1]){for(const e of lod?[1]:[.35,.7,1])b.box(X*2,.03,.03,0,y+h*e,z,K.trim);if(!lod)for(const x of[-.42,0,.42])b.box(.03,h,.03,x,y+h/2,z,K.trim)}
    b.grid(lod?3:9,lod?5:15,(r,c)=>{const u=c/(lod?4:14)*2-1,t=r/(lod?2:8);return[u*(X+.02),y+h+.03+.1*(1-u*u)+.03*Math.sin(t*19+u*2)*(1-u*u)-(Math.abs(u)>.99?.24:0),lerp(z0-.02,lerp(z0,z1,.62),t)]},42,true);b.box(1.5,.09,.14,0,bot(hl)+.1,hl+.06,K.trim);
    if(!lod)for(const[x,z,a]of[[-.4,1.95,.2],[.36,2.05,-.3],[0,1.6,.1]])b.box(.55,.4,.42,x,y-.24,z,43,0,a)}
  if(type==='bus'){for(const q of[-1,1])b.box(.03,.06,3.4,q*(w(0)+.006),lerp(bot(0),top(0),.45),0,K.trim);if(!lod){b.box(1.1,.16,.9,0,2.5,.6,K.paint+20);for(const q of[-1,1])tube(b,[q*.2+.45,.9,hl+.05],[q*.2+.45,2.3,hl+.0],.014,.014,K.chrome,6);for(let i=0;i<5;i++)b.box(.4,.02,.02,.45,1+i*.3,hl+.04-i*.008,K.chrome)}}
}
/* where people sit and what they hold; metres in the car's frame */
const SEAT={old:.215,coupe:.22,gt:.17,hyper:.16,sedan:.27,suv:.33,hatch:.29,van:.38,pick:.33};
export function layout(type){
  const F=fam(type);if(F==='truck')return{fl:1.2,x:-.62,y:1.72,z:-3.25,rec:.1,wy:2.08,wz:-3.6,tilt:.9,wr:.225,zs:-2.55,sc:1};
  const s=B[type],C=s.cab,sp=['gt','hyper'].includes(type),fl=curve(s.bot)(0)+.07,z=C.bp-(type==='coupe'?.4:sp?.38:.23),y=fl+(SEAT[type]??SEAT[F]);
  return{fl,x:-.37,y,z,rec:sp?.52:type==='coupe'?.42:F==='van'?.14:F==='suv'||F==='pick'?.22:.3,wy:y+(F==='van'?.33:.36),wz:z-(F==='van'?.35:sp?.33:.36),tilt:F==='van'?.75:.4,wr:.183,zs:{coupe:z+.62,gt:z+.44,hyper:z+.44,sedan:z+1.18,hatch:C.z1-.22,suv:C.z1-.24,pick:C.z1-.1,van:C.z1-.2}[F],sc:sp?.95:.98}}
/* soft padded shape along a path of [y,z,half width,half thickness,turn] */
const pad=(b,x,P,k,n=4,M=19)=>b.grid(P.length,M,(r,c)=>{const[y,z,a,t,u]=P[r],e=c/(M-1)*Math.PI*2,ca=Math.cos(e),sa=Math.sin(e),q=(Math.abs(ca)**n+Math.abs(sa)**n)**(-1/n),d=sa*q*t;return[x+ca*q*a,y+Math.cos(u)*d,z+Math.sin(u)*d]},k,true,true);
function seat(b,x,y,z,rec,W,head=true){
  const sy=y-.1;pad(b,x,[[sy-.02,z-.5,W*.7,.012,-.9],[sy+.0,z-.49,W*.93,.05,-.5],[sy+.012,z-.42,W,.07,-.12],[sy-.004,z-.2,W,.072,.06],[sy-.02,z+.02,W,.07,.1],[sy-.02,z+.14,W*.96,.05,.2]],31);
  for(const q of[-1,1])pad(b,x+q*(W-.03),[[sy+.02,z-.44,.02,.02,0],[sy+.03,z-.38,.042,.055,0],[sy+.02,z-.1,.045,.06,0],[sy+.02,z+.08,.03,.05,0]],32,3,13);
  const c=Math.cos(rec),d=Math.sin(rec),at=(u,v)=>[y-.09+u*c-v*d*-0-v*d,z+.15+u*d+v*c],pt=(u,a,t,v=0)=>{const[Y,Z]=at(u,v);return[Y,Z,a,t,Math.PI/2-rec]};
  pad(b,x,[pt(-.03,W*.8,.03),pt(.02,W*.96,.065),pt(.14,W,.075,.01),pt(.36,W*.97,.068,.0),pt(.52,W*.86,.06,-.005),pt(.6,W*.7,.045),pt(.63,W*.5,.012)],31);
  for(const q of[-1,1])pad(b,x+q*(W-.035),[pt(.02,.02,.03,-.05),pt(.08,.042,.05,-.055),pt(.3,.045,.055,-.05),pt(.46,.035,.04,-.04),pt(.52,.012,.015,-.03)],32,3,13);
  if(head){pad(b,x,[pt(.665,.07,.02,-.01),pt(.69,.115,.045,-.015),pt(.76,.125,.05,-.02),pt(.82,.11,.04,-.015),pt(.845,.06,.012,-.01)],31,4,19);for(const q of[-1,1]){const[Y,Z]=at(.63,0);b.box(.012,.09,.012,x+q*.06,Y+.02,Z,34,rec)}}
}
/* where the others sit, beside the driver and behind him: [x, y, z, recline, half width] */
export function seatsOf(type,L){const F=fam(type),r=[[-L.x,L.y,L.z,L.rec+.06,.25]];if(F==='truck'||TWO.includes(type))return r;const C=B[type].cab,cw=curve(C.w);for(const d of type==='bus'?[.95,1.8,2.65]:F==='van'?[.88,1.7]:[F==='pick'?.52:.82]){const w=cw(clamp(L.z+d,C.z0,C.z1))-.12;for(const q of[-1,1,0])r.push([q*w*.66,L.y-.01,L.z+d,F==='pick'?.1:.28,w*.32,q||F==='van'])}return r}
export function insideGeo(type,L,ud){
  const F_=fam(type);if(F_==='truck'){const b=new Build();b.car=1;b.box(2.2,.06,2,0,L.fl-.03,-3.5,33);b.box(2.2,1.9,.05,0,2.1,-2.54,30);b.box(2.2,1,.04,0,1.7,-4.36,30);pad(b,0,[[1.86,-4.3,1.08,.1,0],[1.9,-4.05,1.08,.13,0],[1.84,-3.82,1.06,.12,0],[1.7,-3.76,1.0,.08,0]],30,6,25);b.box(.31,.13,.012,L.x,2.02,-3.785,36);b.box(.26,.15,.02,.05,2,-3.79,35,-.15);b.box(.5,.4,.9,0,1.36,-3.5,30);tube(b,[-.12,1.5,-3.6],[-.18,1.95,-3.5],.012,.012,34,10);ball(b,[-.18,1.97,-3.5],[.03,.035,.03],37,0,14);seat(b,L.x,L.y,L.z,L.rec+.05,.26);seat(b,-L.x,L.y,L.z,L.rec+.05,.26);tube(b,[L.x,L.wy-.03,L.wz-.01],[L.x,1.5,-4],.035,.05,30,14);for(const q of[-1,1])tube(b,[L.x+q*.04,L.wy-.03,L.wz-.05],[L.x+q*.2,L.wy+.01,L.wz-.05],.008,.01,30,8);for(const[x,w]of[[.17,.055],[.03,.11],[-.13,.07]])b.box(w,.1,.015,L.x+x,1.32,-4.08,38,-.4);b.box(.05,1.5,1.9,1.1,1.8,-3.5,30);return b.done()}
  const s=B[type],C=s.cab,b=new Build(),cw=curve(C.w);b.car=1;const zf=L.wz-.15,W=cw(zf)-.03,z0=C.z0,Y=C.y,roof=curve(C.roof),two=TWO.includes(type);
  /* dashboard: one profile swept across the car, its face falls towards the knees */
  const pr=[[Y-.03,z0+.06],[Y+.03,z0+.3],[Y+.045,lerp(z0,zf,.6)],[Y+.035,zf-.03],[Y+.01,zf],[Y-.05,zf+.012],[Y-.17,zf-.015],[Y-.3,zf-.09],[L.fl+.24,zf-.2],[L.fl+.2,zf-.34]];
  b.grid(pr.length,21,(r,c)=>{const u=c/20*2-1,e=1-.12*Math.abs(u)**6;return[u*(cw(clamp(pr[r][1],z0,9))-.03),pr[r][0]-.02*Math.abs(u)**5,pr[r][1]-.05*Math.abs(u)**4*e]},30,true);
  b.grid(4,21,(r,c)=>{const z=lerp(z0-.03,z0+.34,r/3),u=c/20*2-1;return[u*(cw(clamp(z,z0,9))+.01),Y-.012+.0*r,z+.0]},30,true);
  /* dials under a small roof, screen, vents, silver line */
  const hx=L.x,hy=Y+.045;b.grid(9,15,(r,c)=>{const a=c/14*Math.PI,t=r/8,k=1-.25*t;return[hx+Math.cos(a)*.185*k,hy-.03+Math.sin(a)*.085*k,zf+.055-t*.24]},30,false);b.box(.31,.115,.012,hx,hy-.012,zf-.012,36);
  b.box(.25,.145,.02,.02,Y+.075,zf-.02,35,-.12);b.box(.265,.16,.016,.02,Y+.075,zf-.032,30,-.12);for(const x of[-W+.12,-.16,.2,W-.12])b.box(.13,.045,.02,x,Y-.035,zf+.004,30),b.box(.12,.006,.022,x,Y-.035,zf+.007,34);b.box(W*1.86,.008,.012,0,Y-.075,zf+.012,34);b.box(.24,.11,.05,.02,Y-.16,zf-.02,30,.15);for(const q of[-.06,.02,.1])b.geo(new T.CylinderGeometry(.021,.021,.03,18),34,new T.Matrix4().makeRotationX(Math.PI/2+.15).setPosition(q,Y-.165,zf+.012));
  /* console with gear lever and handbrake */
  const cz=L.z-.22,ct=L.y-.05;pad(b,0,[[L.fl+.1,zf-.2,.1,.12,0],[ct-.13,zf-.1,.1,.13,0],[ct-.14,cz,.1,.13,0],[ct-.1,L.z+.02,.1,.16,0],[ct-.1,L.z+.26,.095,.16,0],[ct-.12,L.z+.3,.08,.13,0]],30,6,21);tube(b,[0,ct-.02,cz-.02],[-.015,ct+.13,cz+.03],.009,.008,34,10);ball(b,[-.016,ct+.145,cz+.034],[.026,.03,.026],37,0,14);tube(b,[.045,ct+.01,cz+.2],[.045,ct+.06,cz-.0],.013,.012,37,10);for(const z of[cz+.12,cz+.2])b.geo(new T.CylinderGeometry(.036,.036,.01,20),30,new T.Matrix4().makeTranslation(-.04,ct+.0,z));
  /* pedals, column, firewall */
  const pz=L.z-.86,py=L.fl+.13;b.box(cw(z0+.3)*1.9,Y-L.fl,.03,0,(Y+L.fl)/2,z0+.27,33);b.box(.055,.13,.015,L.x+.17,py,pz-.0,38,-.5);b.box(.11,.075,.015,L.x+.03,py+.02,pz,38,-.4);b.box(.07,.075,.015,L.x-.12,py+.02,pz,38,-.4);
  tube(b,[L.x,L.wy-.02,L.wz+.02],[L.x,L.wy-.2,L.wz-.36],.034,.045,30,14);for(const q of[-1,1])tube(b,[L.x+q*.04,L.wy-.03,L.wz-.05],[L.x+q*.19,L.wy+.02,L.wz-.045],.008,.01,30,8);
  /* seats */
  seat(b,L.x,L.y,L.z,L.rec+.06,.25);for(const q of seatsOf(type,L))seat(b,...q);
  if(two)b.box(cw(L.zs-.1)*1.8,Y-L.fl-.05,.04,0,(Y+L.fl)/2,L.zs-.02,33,-.2)
  /* side cards behind the driver's door and on the other side, sills */
  for(const q of[-1,1]){const z1=L.zs,za=q<0?C.bp+.02:z0+.3;b.grid(6,14,(r,c)=>{const z=lerp(za,z1,c/13),t=r/5;return[q*(cw(clamp(z,z0,C.z1))-.03-.05*Math.sin(t*Math.PI)*(t<.7?1:.6)),lerp(L.fl-.02,Y+.03,t),z]},30,q>0);if(q>0||!two)b.box(.05,.035,.34,q*(cw(L.z)-.09),L.y+.17,q<0?L.z+.72:L.z-.2,32);b.box(.12,.08,L.zs-z0-.3,q*(cw(0)-.07),L.fl+.0,(L.zs+z0+.3)/2,30)}
  /* the frame the driver's door closes into, and the sill */
  {const[d0,d1,ys]=doorBox({userData:{s}},type),F0=flank(ud,d0,cw(d0)),F1=flank(ud,d1,cw(d1)),t1=Math.max(Y+.03,F1.y-.004);jamb(b,-1,F1,d1+.006,over(s,ys-.03,d1),t1,y=>{const t=clamp((y-L.fl+.02)/(Y+.05-L.fl),0,1);return cw(d1)-.03-.05*Math.sin(t*Math.PI)*(t<.7?1:.6)},-1);jamb(b,-1,F0,d0-.006,over(s,ys-.03,d0),Math.max(Y+.02,F0.y-.004),()=>cw(d0)-.09,1);const a=Math.max(d0-.004,s.wf+s.wR*1.13+.03);b.grid(14,3,(r,c)=>{const z=lerp(a,d1+.004,r/13),F=flank(ud,z,cw(z));return[-(c>1?cw(0)-.135:c?cw(0)-.015:F.x(ys-.01)-.004),ys+(c?.013:-.01),z]},41,false)}
  /* mirror and sun visors */
  const rz=z0+(two?.62:.66),ry=roof(rz)-.1;{const c=Math.cos(-.17),d=Math.sin(-.17),P=(z,i,a)=>{const ca=Math.cos(a),sa=Math.sin(a),q=(Math.abs(ca)**4.4+Math.abs(sa)**4.4)**(-1/4.4),x=ca*q*(.124-i);return[x*c+z*d,ry+sa*q*(.036-i),rz-x*d+z*c]},R=[[-.02,.036],[-.02,.018],[-.013,.005],[0,0],[.016,0],[.0215,.0015],[.0235,.004],[.022,.0065]];
    b.grid(R.length,33,(r,k)=>P(...R[r],k/32*Math.PI*2),30,true,true);b.grid(2,33,(r,k)=>P(.022,r?.036:.0065,k/32*Math.PI*2),39,true,true);tube(b,[0,ry+.02,rz-.012],[0,ry+.086,rz-.05],.008,.011,30,10);b.box(.034,.012,.055,0,ry+.09,rz-.052,30,.5)}
  /* sun visors under the front edge of the roof, a lamp between them, grab handles over the doors */
  const drop=(z,x)=>{const W=cw(z),X=v=>(1-v**3.8)**(1/3.8)*lerp(W,W*C.tw,v)*(1-.03*v*v);let a=.4,e=1;for(let i=0;i<14;i++){const m=(a+e)/2;X(m)>x?a=m:e=m}return(a-1)*(roof(z)-C.y)}/* how much lower the roof is beside its middle */;const vz=C.r0+.09,vd=.075,n0=b.p.length;if(!two&&type!=='old')/* a low roof has no room for them */for(const q of[-1,1]){const y0=roof(vz-vd)-.045,y1=roof(vz+vd)-.04;pad(b,q*.36,[[y0,vz-vd,.12,.004,0],[y0+.001,vz-vd+.006,.15,.009,0],[lerp(y0,y1,.5),vz,.16,.011,0],[y1-.001,vz+vd-.006,.15,.009,0],[y1,vz+vd,.12,.004,0]],40,6,21);tube(b,[q*.2,y0+.004,vz-vd+.012],[q*.52,y0+.002,vz-vd+.012],.005,.005,30,6)}for(let i=n0;i<b.p.length;i+=3)b.p[i+1]+=drop(b.p[i+2],Math.abs(b.p[i])+.02);
  {const z=vz+.13,y=roof(z)-.035;b.box(.17,.022,.11,0,y,z,40);for(const q of[-1,1])b.box(.05,.006,.06,q*.045,y-.012,z,34)}
  return b.done()}
/* how far out the skin is at a height, and where its shoulder meets the window */
function flank(ud,z,cw){const P=ud.side(z);return{x:y=>{for(let i=1;i<P.length;i++)if(P[i][0]>.5&&P[i][1]>=y&&P[i-1][1]<y)return lerp(P[i-1][0],P[i][0],(y-P[i-1][1])/(P[i][1]-P[i-1][1]));return P[P.length-1][0]},y:(()=>{for(let i=P.length-1;i>0;i--)if(P[i-1][0]>=cw-.012)return lerp(P[i][1],P[i-1][1],(cw-.012-P[i][0])/Math.max(P[i-1][0]-P[i][0],1e-4));return P[0][1]})()}}
/* the lower edge of the door: the sill, or the wheel opening where the door reaches over it */
const over=(s,ys,z)=>{const R=s.wR*1.13+.03;let y=ys;for(const w of[s.wf,s.wr])if(Math.abs(z-w)<R)y=Math.max(y,s.wy+Math.sqrt(R*R-(z-w)**2));return y};
/* painted edges that close the gap between skin and inner panel; q = side, a..b along the car's length or one place, d = which way they look */
function jamb(b,q,F,z,y0,y1,xi,d){const n=12,at=r=>lerp(y0,y1,r/(n-1)),o=y=>F.x(Math.min(y,F.y-.004))-.004,m=y=>lerp(o(y),xi(y),.62),fl=(q<0)===(d>0);
  b.grid(n,2,(r,c)=>{const y=at(r);return[q*(c?m(y):o(y)),y,z+d*(c?.0:-.004)]},41,fl);b.grid(n,3,(r,c)=>{const y=at(r);return[q*(c?xi(y)-(c>1?.006:0):m(y)),y,z-d*(c>1?.03:c*.004)]},30,fl)}
/* wheel in the driver's hands, centred on its hub, facing +z */
export function steerGeo(R){const b=new Build();b.car=1;b.geo(new T.TorusGeometry(R,.0155,12,44),37);b.geo(new T.SphereGeometry(1,20,12),30,new T.Matrix4().makeScale(.072,.062,.03));for(const a of[0,Math.PI,-Math.PI/2])b.geo(new T.BoxGeometry(R-.05,.034,.014),30,new T.Matrix4().makeRotationZ(a).multiply(new T.Matrix4().makeTranslation(R*.5+.02,0,-.004)));b.geo(new T.TorusGeometry(.024,.003,8,24),34,new T.Matrix4().makeTranslation(0,0,.029));for(const q of[-1,1]){b.box(.034,.02,.006,q*.098,0,.006,38);for(const v of[-1,0,1])b.box(.008,.007,.004,q*.098+v*.0105,0,.0095,34)}return b.done()}
/* the inner side of the driver's door */
export function cardGeo(type,L,ud){const b=new Build();b.car=1;if(fam(type)==='truck'){b.box(.05,.85,1.02,-1.12,1.49,-3.62,30);b.box(.06,.05,.34,-1.07,1.9,-3.5,32);b.box(.072,1.735,.016,-1.141,1.898,-3.05,41);b.box(.04,.84,.07,-1.125,2.33,-3.085,30);b.box(.072,.88,.016,-1.141,1.47,-4.17,41);b.box(.066,.86,.016,-1.136,2.32,-4.07,41,.22);b.box(.04,.84,.07,-1.12,2.31,-4.03,30,.22);b.box(.075,.016,1.14,-1.143,1.035,-3.62,41);b.box(.06,.09,.95,-1.125,2.72,-3.53,30);b.box(.03,.07,.012,-1.13,1.7,-3.04,34);return b.done()}const s=B[type],C=s.cab,cw=curve(C.w),[z0,z1,ys]=doorBox({userData:{s}},type),Fs=new Map(),F=z=>{const k=Math.round(z*50);if(!Fs.has(k))Fs.set(k,flank(ud,z,cw(z)));return Fs.get(k)},yo=z=>over(s,ys,z),hi=z=>Math.max(C.y+.035,F(z).y-.004),ci=(z,y)=>{const l=yo(z)+.02,t=clamp((y-l)/(hi(z)-l),0,1);return cw(z)-.035-.055*Math.sin(t*Math.PI)*(t<.7?1:.6)};
  b.grid(9,14,(r,c)=>{const z=lerp(z0+.03,z1-.03,c/13),y=lerp(yo(z)+.02,hi(z),r/8);return[-ci(z,y),y,z]},30,false);
  /* its own thickness: rear and front edge, below, and the slot of the window */
  jamb(b,-1,F(z1-.006),z1-.006,yo(z1)+.004,hi(z1),y=>ci(z1-.03,y),1);jamb(b,-1,F(z0+.006),z0+.006,yo(z0)+.004,hi(z0),y=>ci(z0+.03,y),-1);b.grid(20,2,(r,c)=>{const z=lerp(z0+.01,z1-.01,r/19),y=yo(z);return[-(c?ci(z,y+.02):F(z).x(y+.004)-.004),y+(c?.02:.004),z]},41,true);b.grid(14,2,(r,c)=>{const z=lerp(z0+.03,z1-.01,r/13);return[-(c?cw(z)-.036:cw(z)-.006),hi(z)+(c?0:.003),z]},37,false);b.box(.034,.075,.012,-(cw(z1)-.03),C.y-.16,z1-.004,34);
  b.box(.055,.04,.36,-(cw(L.z-.2)-.1),L.y+.18,L.z-.24,32);b.box(.02,.025,.12,-(cw(z0+.3)-.085),C.y-.06,z0+.3,34);b.geo(new T.CylinderGeometry(.075,.075,.012,22),30,new T.Matrix4().makeRotationZ(Math.PI/2).setPosition(-(cw(z0+.3)-.075),L.fl+.22,z0+.28));return b.done()}
export function truckGeo(inside=false,tip=false){
  const b=new Build(),s={wR:.5,wW:.34};b.car=1;
  const cut=(z,a,k,sc=1)=>{const n=9,ca=Math.cos(a),sa=Math.sin(a),q=(Math.abs(ca)**n+Math.abs(sa)**n)**(-1/n),y=1.8+sa*q*1.25*lerp(.93,1,k)*sc,x=ca*q*1.2*lerp(.93,1,k)*sc,u=Math.abs(x)/1.2,f=smooth(-3.7,-4.6,z);return[x,y,z+(smooth(1.75,3.1,y)*.36+.1*u**3)*f]};
  b.grid(24,61,(r,c)=>{const t=r/23,z=t<.3?-4.6+.22*(1-Math.cos(t/.3*Math.PI/2)):lerp(-4.38,-2.5,(t-.3)/.7);return cut(z,c/60*Math.PI*2-Math.PI/2,t<.3?Math.sin(t/.3*Math.PI/2):1)},22,true,true);b.grid(12,61,(r,c)=>cut(-4.6,c/60*Math.PI*2-Math.PI/2,0,Math.max(1-r/11,.001)),22,false,true);
  if(!tip)b.box(2.5,2.75,6.9,0,2.5,1.1,K.cargo);else{/* a tipping body with ribs, a load of gravel in it, the ram behind the cab */b.box(2.3,.14,6.3,0,1.3,1.3,K.trim);for(const q of[-1,1]){b.box(.07,1.25,6.4,q*1.2,1.95,1.3,20);for(let i=0;i<8;i++)b.box(.09,1.25,.1,q*1.265,1.95,-1.8+i*.885,20);b.box(.16,.1,6.5,q*1.22,2.6,1.3,20)}b.box(2.4,1.7,.08,0,2.2,-1.92,20);b.box(2.4,.08,.9,0,3.08,-2.3,20);b.box(2.44,1.2,.08,0,1.94,4.5,20);for(const x of[-.7,0,.7])b.box(.1,1.2,.06,x,1.94,4.56,20);b.grid(9,13,(r,c)=>{const u=c/12*2-1,t=r/8*2-1;return[u*1.17,2.2+.55*(1-u*u)*(1-t*t*.8)+.05*Math.sin(u*9+t*13),1.3+t*3.14]},43,true);b.geo(new T.CylinderGeometry(.12,.12,1.5,12),K.chrome,new T.Matrix4().makeTranslation(0,2,-2.18))}b.box(2.2,.25,9,0,.95,0,K.trim);b.box(2.4,.5,.1,0,.75,4.5,K.trim);b.box(.46,.11,.02,0,.86,4.56,K.plate);
  for(const q of[-1,1]){b.box(.34,.14,.05,q*.95,.86,4.56,K.red);b.box(.16,.5,.12,q*1.36,2.3,-4.2,K.trim);b.geo(new T.PlaneGeometry(.14,.46),39,new T.Matrix4().makeTranslation(q*1.36,2.3,-4.136));b.box(.08,.5,3.4,q*1.18,.75,.2,K.trim)}
  if(!inside)for(const z of[-3.6,2.1,3.3])for(const q of[-1,1]){const t=new Build();wheelGeo(t,s,q,false);const o=b.k.length;b.geo(t.done(),0);for(let i=0;i<t.k.length;i++){b.k[o+i]=t.k[i];b.p[(o+i)*3]+=q*1.05;b.p[(o+i)*3+1]+=.5;b.p[(o+i)*3+2]+=z}}
  const g=b.done();g.userData={s:{wf:-99,wr:-99,wy:inside?.5:0,wR:.5,wW:.34,fb:0,cab:{z0:-4.55,z1:-2.5,y:1.95,r0:0,r1:0,bp:0,roof:[[-4.5,3],[-4,3.02],[-3.4,3.05],[-2.5,3.05]]},truck:1},hl:4.6,hw:1.28};return g;
}

/* ── surface shader ── */
const HEAD=`varying float vK,vDn;uniform vec4 uWh;uniform vec4 uCab;uniform vec4 uDim;uniform float uFc,uSt,uBrake,uTaxi,uLite,uInd,uRev,uHurt;uniform vec3 uCol;uniform vec4 uBrk,uDr;uniform float uDoor,uPart,uGl;uniform vec4 uX;uniform vec3 uSeat,uIn,uLn;uniform vec4 uScr;uniform vec2 uGa;uniform sampler2D tPlate,tGps,tDial;
float bx(vec2 p,vec2 b,float r){vec2 q=abs(p)-b+r;return length(max(q,0.))+min(max(q.x,q.y),0.)-r;}
float ln(float d,float w){float f=fwidth(d);return 1.-smoothstep(w,w+f*1.2,abs(d));}
float kr,km;vec3 ke;float kc,kg,kh;uniform float uPl;
/* the driver's door: uDr = front edge, rear edge, sill, inner width; uDoor = side −1 or 1 while it is open */
bool dor(vec3 p,vec3 n,float k){float x=-p.x;return p.z>uDr.x&&p.z<uDr.y&&(k<1.||k>2.?p.y>uDr.z&&x>uDr.w&&(uDr.w<1.||p.y<2.78):x>.3&&(k-1.5)/.4<.012);}`;
const COLOR=`{
 vec3 p=vOp,n=normalize(vOn);float ax=abs(p.x),k=vK+.5;kg=0.;if(uPart>.5||uDoor>0.){bool d=(k<2.||k>20.&&k<23.||k>13.&&k<14.||k>39.&&k<40.||k<3.&&p.y>uDim2.z)&&dor(p,n,k);if(uPart>.5?!d:d)discard;}kr=.32;km=.35;ke=vec3(0.);kc=1.;kh=0.;vec3 c=uCol;float hl=uDim.x,W=uDim.y;
 /* which side blinks: uInd −1 left, 1 right, 2 both */float ind=p.x>0.?step(.5,uInd):max(step(uInd,-.5),step(1.5,uInd));
 bool body=k<1.;if(body&&k>.75)discard;/* the opening of the cabin */if(k>20.&&k<22.){k-=20.;}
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
   float z0=uCab.x+.5,z1=uX.x;float seam=0.;
   seam=max(seam,ln(bx(vec2(p.z-(z0+z1)*.5,p.y-(s0+uDim.w)*.5-.1),vec2((z1-z0)*.5,(uDim.w-s0)*.5+.06),.09),.004)*side);
   if(uSt>-.3)seam=max(seam,ln(p.z-uDim2.x-.03,.004)*side*step(s0+.12,p.y)*step(p.y,uDim.w+.02)*step(uDim2.x,z1-.4));if(uX.w>.5&&uX.w<1.5)seam=max(seam,ln(p.z-uDim2.x-.9,.005)*side);
   float up=smoothstep(.5,.8,n.y);
   seam=max(seam,ln(bx(vec2(p.x,p.z-(uCab.x-hl)*.5-.02),vec2(W*.76,(uCab.x+hl)*.5-.12),.12),.005)*up*step(p.z,uCab.x));
   seam=max(seam,ln(bx(vec2(p.x,p.z-(uCab.y+hl)*.5),vec2(W*.72,max(hl-uCab.y,.1)*.5+.06),.06),.005)*up*step(uCab.y,p.z));
   if(uSt>-.3){float bl=mix(s0,uDim.w,.5),wf=uWh.x-R*1.13,wr=uWh.y+R*1.13,fr=smoothstep(wf+.02,wf-.05,p.z),re=smoothstep(wr-.02,wr+.05,p.z);bool old=uFc>.5&&uFc<1.5;
    kh+=.011*smoothstep(.006,-.03,p.y-mix(s0,uDim.w,.76)-.022*p.z)*side*step(.5,1.5-step(uFc,1.5)*step(.5,uFc));
    float t=smoothstep(uWh.x+R*1.25,uWh.x+R*1.25+.5,p.z)*smoothstep(uWh.y-R*1.2,uWh.y-R*1.2-.35,p.z),yd=mix(s0,uDim.w,.25)+.05*(p.z-uWh.x)/(uWh.y-uWh.x);{float e=(p.y-yd)/(p.y>yd?.07:.028);kh-=.02*exp(-e*e)*t*side;}/* pow() of a number below nothing is no number on some phones */
    kh+=.008*smoothstep(R*1.26,R*1.2,d)*side;
    if(!old){seam=max(seam,ln(p.y-bl,.003)*side*max(fr,re));kh+=.006*smoothstep(.006,-.008,p.y-bl)*side*max(fr,re);
     float ry=mix(s0,uDim.w,.35);seam=max(seam,ln(p.y-ry,.003)*step(hl-.35,p.z)*smoothstep(.5,.2,abs(n.x))*step(n.y,.5));kh+=.008*smoothstep(.008,-.012,p.y-ry)*step(hl-.35,p.z)*(1.-side);}}
   c*=1.-.88*seam;kr=mix(kr,.8,seam);kh-=.0012*seam;
   float hd=bx(vec2(p.z-z1+.2,p.y-uDim.w+.12),vec2(.075,.024),.022);if(abs(uDim2.x+.03-z1)>.4&&uDim2.x<z1)hd=min(hd,bx(vec2(p.z-uDim2.x+.17,p.y-uDim.w+.12),vec2(.075,.024),.022));if(side>.5&&hd<.0){c*=.45;kh-=.01*smoothstep(0.,-.02,hd);}
   /* nose */
   if(uX.w>.5&&uX.w<1.5&&side>.5&&uSt>-.3&&p.y>s0+.12){float q=p.y-mix(s0,uDim.w,.5)-.035*p.z;if(abs(q)<.022||abs(q-.055)<.009)c=mix(c,vec3(.09,.1,.11),.9);}
   if(uFc>.5&&p.z<-hl+.6&&n.z<-.12){
    float T=uFc>4.5?2.2:uFc>3.5?2.:uFc,y=(p.y-s0)/(uDim.w-s0),hy=mix(s0,uDim.w,T<1.5?.7:T<2.5?.68:.66)+(T>2.5?(ax-W*.6)*.12:0.);
    vec2 h=vec2(ax-W*(T<1.5?.74:.77),p.y-hy);if(T>1.5&&T<2.5){h.x+=.6*max(0.,p.z+hl-.24);h.y-=.13*h.x;}float L=bx(h,T<1.5?vec2(.135,.062):T>2.1&&T<2.5?vec2(.165,.056):T<2.5?vec2(.13,.088):vec2(.155,.034),T<1.5?.012:.03);
    vec2 gq=vec2(p.x,p.y-(T>2.5?mix(s0,uDim.w,.3):hy));float g=bx(gq,T<1.5?vec2(W*.74-.15,.058):T>2.1&&T<2.5?vec2(W*(uFc>5.2?.44:.36),uFc>5.2?.105:.062):T<2.5?vec2(W*.77-.16,.115):vec2(W*.6,.115),T<2.5?.015:.05),g2=T>2.5?1.:bx(vec2(p.x,p.y-mix(s0,uDim.w,.2)),vec2(W*.55,.05),.03);
    if(g2<0.){c=vec3(.006+.03*step(.42,fract(p.y*46.)));kr=.5;kc=0.;}if(T>1.5&&T<2.5){float fg=bx(vec2(ax-W*.74,p.y-mix(s0,uDim.w,.21)),vec2(.085,.05),.03),fo=length(vec2(ax-W*.74,p.y-mix(s0,uDim.w,.21)));if(fg<0.){c=vec3(.012);kr=.5;kc=0.;kh-=.006;if(fo<.036){c=vec3(.6);kr=.12;km=1.;kc=1.;}if(fo<.03){c=vec3(.16)*(.8+.4*step(.5,fract(p.x*60.)));ke=vec3(1.,.95,.85)*uLite*2.5;}}}
    if(g<.016&&T<2.5){c=vec3(.6);kr=.16;km=1.;}if(g<0.){c=vec3(.01);kr=.45;km=.3;kc=0.;if(T<1.5){if(fract(gq.y*52.)>.62){c=vec3(.5);kr=.2;km=1.;}}else if(T<2.5){if(abs(fract(gq.y*13.+.5)-.5)<.13){c=vec3(.6);kr=.18;km=1.;}else c*=.5+step(.4,fract(p.x*40.));}else c*=.5+2.5*step(.5,fract(p.x*24.+floor(p.y*30.)*.5))*step(.35,fract(p.y*30.));}
    if(T<2.5){float em=length(vec2(p.x,gq.y*1.3));if(em<.05){c=em>.039||abs(p.x)<.007?vec3(.7):vec3(.02);kr=.12;km=1.;kc=1.;}}
    if(L<.006&&T<2.5){c=vec3(.02);kr=.3;km=.2;kh-=.004;}
    if(min(L,g)<.02)kh=0.;if(L<0.){c=T<1.5?vec3(.3,.31,.32)*(.7+.5*step(.5,fract(p.x*36.))):vec3(.03);kr=.07;km=.5;kc=1.;float e1=length(h-vec2(-.05,0.)),e2=length(h-vec2(.055,0.));
     if(T<1.5)ke=vec3(1.,.92,.75)*smoothstep(.055,.02,e1)*(.25+uLite*6.);else{/* reflector, two lenses in chrome rings, a strip of light below */
      float hh=T>2.1?.0:.02;vec2 a1=h-vec2(-.075,hh),a2=h-vec2(.018,hh);e1=length(a1);e2=length(a2);float e=min(e1,e2),q=smoothstep(-.006,-.016,L);vec2 a=e1<e2?a1:a2;
      c=mix(vec3(.015),vec3(.17,.175,.185)*(.75+.5*step(.5,fract(h.x*42.+h.y*9.))),q);km=.85*q;kr=.16;
      if(e<.041){c=vec3(.72);km=1.;kr=.1;}if(e<.034){c=vec3(.012,.016,.022)+vec3(.35,.4,.45)*smoothstep(.013,.004,length(a-vec2(-.011,.012)))+vec3(.05,.06,.08)*smoothstep(.034,.026,e)*step(.028,e);km=.1;kr=.03;ke=vec3(1.,.96,.88)*smoothstep(.034,.012,e)*(.06+uLite*8.);}
      float st=bx(h-vec2(-.03,T>2.1?-.043:-.055),vec2(.095,.0045),.004);if(st<0.){c=vec3(.6);ke=vec3(1.,.97,.92)*(.9+uLite*2.);}}
     if(h.x>(T<1.5?.085:T>2.1?.13:.103)){c=vec3(.42,.16,.012)*(.75+.5*step(.5,fract(h.y*70.)));km=.2;ke=vec3(1.,.4,.02)*9.*ind;}}
    if(T>2.5&&abs(p.y-hy-.055)<.0075&&ax<W*.93){c=vec3(.6);ke=vec3(1.,.97,.92)*(2.4+uLite*2.);}
   }else if(p.z<-hl+.6&&n.z<-.12){
    float gy=mix(s0,uDim.w,.24);float g=bx(vec2(p.x,p.y-gy-.02),vec2(W*(uSt<0.?.62:.5),uSt>.5?.17:.085),.05);
    float g2=bx(vec2(ax-W*.74,p.y-gy),vec2(.12,.07),.03);
    if(uSt>.5)g=min(g,bx(vec2(p.x,p.y-mix(s0,uDim.w,.63)),vec2(W*.46,.1),.05));
    if(min(g,g2)<0.){float m=step(.5,fract(p.x*26.+floor(p.y*34.)*.5))*step(.35,fract(p.y*34.));c=vec3(.008+.03*m);kr=.4;km=.3;kc=0.;}
    else if(min(g,g2)<.012){c=vec3(.015);kr=.25;}
    float hy=mix(s0,uDim.w,uSt>.5?.7:.68)+(ax-W*.6)*.2;vec2 h=vec2(ax-W*.71,p.y-hy);float L=bx(h,vec2(.17,uSt>.5?.06:.05),.035);
    if(L<0.){c=vec3(.02);kr=.06;km=.4;kc=1.;float dr=bx(h-vec2(0.,.03),vec2(.155,.007),.004);float e1=length(h-vec2(-.07,-.008)),e2=length(h-vec2(.06,-.008));
      ke=vec3(1.,.96,.88)*(step(dr,0.)*(2.6+uLite*2.)+(smoothstep(.032,.02,e1)+smoothstep(.032,.02,e2))*(.35+uLite*7.));ke=mix(ke,vec3(1.,.4,.02)*9.,ind*step(W*.71+.07,ax));}
   }
   /* tail */
   if(p.z>hl-.4&&(n.z>.1||uFc>1.5&&uFc<3.5&&side>.5||uFc>4.5&&side>.5)){
    float ty=mix(s0,uDim.w,.74);
    if(uFc>.5){float T=uFc>4.5?1.2:uFc>3.5?2.:uFc;vec2 h=T<1.5?vec2(T>1.1?min(ax,W*.91)-W*.71+.5*max(0.,hl-.17-p.z):ax-W*.72,p.y-ty+.02):T<2.5?vec2(min(ax,W-.075)-W+.115+.5*max(0.,hl-.12-p.z),p.y-ty+.03):vec2(p.x,p.y-ty);float L=bx(h,T<1.5?vec2(W*(T>1.1?.27:.21),T>1.1?.074:.058):T<2.5?vec2(.052,.15):vec2(W*.9,.026),.012),u=T<1.5?h.x/(W*(T>1.1?.27:.21)):T<2.5?h.y/.15:ax/W*1.12-.05;
     if(L<.01){c=vec3(.03,.004,.004);kr=.08;km=.1;}
     if(L<0.){bool nw=T>1.1&&T<1.5;float a=nw?step(u,-.32)*step(.0,h.y):T>2.5?step(.72,u):step(-.35,-abs(u+.02)),wh=nw?step(u,-.32)*step(h.y,0.):T>2.5?step(.42,u)*step(u,.56):step(u,-.4),rd=max(0.,1.-(T>2.5?wh:a+wh));c=T>2.5?vec3(.12,.004,.004):mix(mix(vec3(.3,.006,.006),vec3(.42,.15,.01),a),vec3(.5),wh);
      ke=vec3(1.,.025,.012)*rd*(T>2.5?.9+uLite*1.2+uBrake*4.:.12+uLite*1.1+uBrake*4.);ke=mix(ke,vec3(1.,.4,.02)*7.5,ind*a);ke=mix(ke,vec3(1.,.97,.9)*6.,uRev*wh);if(T<2.5){/* ribs of the glass, round lamps behind it, a dark joint */float rb=.7+.6*step(.5,fract((T<1.5?h.x:h.y)*62.));c*=rb;ke*=.8+.4*rb;if(nw){vec2 e=h-vec2(W*.045,0.);float q=length(e);if(q<.052){c*=q>.043?.35:1.35;ke*=q>.043?.5:1.5;}if(abs(u+.32)<.022||u<-.32&&abs(h.y)<.003){c=vec3(.02,.002,.002);ke*=.0;}}kh-=.0;}}
     if(T>1.1&&T<1.5&&n.z>.3){if(bx(vec2(p.x,p.y-mix(s0,uDim.w,.585)),vec2(.33,.013),.008)<0.){c=vec3(.62);kr=.13;km=1.;}if(bx(vec2(ax-W*.7,p.y-mix(s0,uDim.w,.2)),vec2(.075,.016),.008)<0.){c=vec3(.3,.006,.006);kr=.1;ke=vec3(1.,.02,.01)*uLite*.25;}}
     float pr=bx(vec2(p.x,p.y-mix(s0,uDim.w,.42)),vec2(.3,.085),.03);if(pr<0.){c=vec3(.012);kr=.5;kc=0.;}
    }else{float L=bx(vec2(ax-W*.66,p.y-ty),vec2(W*.3,.05),.03),bar=bx(vec2(p.x,p.y-ty),vec2(W*.9,uSt<0.?.02:.009),.008);
    if(uSt<0.)L=bx(vec2(ax-W*.6,p.y-ty),vec2(W*.36,.034),.02);
    if(L<.012){c=vec3(.03,.002,.002);kr=.08;km=.1;}
    if(min(L,bar)<0.){float in1=smoothstep(0.,-.012,bx(vec2(ax-W*.66,p.y-ty),vec2(W*.27,.032),.02));float strip=step(.25,fract(p.x*30.));
      ke=vec3(1.,.025,.012)*((uSt<0.?step(L,-.008)*(.75+.25*strip):in1*strip)*(1.1+uLite*1.3+uBrake*4.)+step(bar,0.)*(.7+uLite+uBrake*3.));
      ke=mix(ke,vec3(1.,.4,.02)*7.5,ind*step(ax,W*.95)*step(W*.72,ax)*step(L,0.));ke=mix(ke,vec3(1.,.97,.9)*7.,uRev*step(W*(uSt<0.?.27:.39),ax)*step(ax,W*(uSt<0.?.4:.52))*step(L,-.004));}
    float pr=bx(vec2(p.x,p.y-mix(s0,uDim.w,.42)),vec2(.3,.085),.03);if(pr<0.){c=vec3(.012);kr=.5;kc=0.;}
    if(uSt<0.&&p.y<mix(s0,uDim.w,.24)){c=vec3(.012);kr=.45;kc=.2;}}
   }
   if(abs(km-.35)>.001){}else if(uTaxi>4.5){/* the car of the month: two stripes over it from end to end, one along the side */vec3 z=dot(uCol,vec3(.33))>.16?vec3(.012):vec3(.85,.55,.09);if(side<.5?abs(abs(p.x)-.2)<.115:abs(p.y-uDim.w*.52)<.035)c=z;}else if(uTaxi>3.5){/* the ambulance: a broad red band and a thin one below it */if(side>.5){float b=p.y-uDim.w*.66;if(abs(b)<.125||abs(b+.18)<.018)c=vec3(.55,.012,.014);}}else if(uTaxi>2.5){/* the police: dark blue below the windows, a white band along it */if(side>.5&&p.y<uDim.w*.98){c=vec3(.012,.035,.16);if(abs(p.y-uDim.w*.72)<.05)c=vec3(.8);}else if(p.z<z0-.35&&p.y>uDim.w*.86)c=vec3(.012,.035,.16);}else if(uTaxi>1.5){/* the older livery: orange wings, white between */if(p.z<z0-.02||p.z>uDim2.x+.98)c=vec3(.75,.2,.015)*(.94+.12*fl);}else if(uTaxi>.5&&side>.5){float q=step(.5,fract(p.z*4.+step(.5,fract(p.y*8.))*.5));if(abs(p.y-uDim.w*.76)<.0625)c=mix(vec3(.01),c,q);}
   float dirt=smoothstep(s0+.42,s0,p.y)*texture2D(tN,p.zy*.7).r;/* one is washed, the next has come from the fields: how dusty follows from its colour */float dus=fract(dot(uCol,vec3(17.3,31.7,23.1)));dus*=dus*step(uTaxi,.5);float lay=smoothstep(.35,.9,texture2D(tN,p.xz*.9+.3).g)*smoothstep(.5,.95,n.y)*dus;c=mix(c,vec3(.16,.12,.08),dirt*(.22+.38*dus)*(1.-uSnow*.5)+lay*.3);kr=mix(kr,.7,dirt*(.3+.3*dus)+lay*.4);
   /* paint comes off only where the sheet metal has been pushed in */if(vDn>.012){float dn=smoothstep(.012,.2,vDn),q=texture2D(tN,p.zy*1.7+p.x).g,q2=texture2D(tN,vec2(p.x*.9+p.z*.35,p.y*7.)).b;float h=smoothstep(.76-dn*.22,.79-dn*.22,q),sc=smoothstep(.66-dn*.14,.7-dn*.14,q2)*min(1.,dn*2.5);c=mix(c,vec3(.16,.155,.15),h*.7);c=mix(c,vec3(.34),sc*.45*(1.-h));c*=1.-.28*dn;kr=mix(kr,.75,max(h,sc*.6));km=mix(km,.7,h*.6);kc*=(1.-h)*(1.-dn*.5);}
  }
 }else if(k<2.){ /* greenhouse: dc = metres from the corner between roof and side */
  float dc=(vK-1.)/.4,yb=p.y-uDim2.z;bool side=dc<0.,front=p.z<uCab.z,back=p.z>uCab.w,roof=!side&&!front&&!back;
  float ap=front?smoothstep(.04,.036,abs(dc)):0.,cl=uDim2.y-(yb-.1)*(uSt>.5?.0:.45);bool cp=side&&(p.z>cl-.03||uFc>3.5&&yb>.66),rail=side&&dc>-.05;
  if(roof){kr=.3;float e=bx(vec2(p.x,p.z-(uCab.z+uCab.w)*.5),vec2(.38,(uCab.w-uCab.z)*.36),.08);if(e<0.&&uSt<.5&&uSt>-.9&&uTaxi<.5){c=vec3(.006);kr=.05;km=.0;}c*=1.-.8*ln(dc-.05,.004);}
  else if(ap>.5||cp||rail||back&&abs(dc)<.06){}
  else if(side&&(abs(p.z-uDim2.x)<.034||p.z>cl-.05||dc>-.066)||yb<.04||!side&&(front&&(dc<.07||p.z>uCab.z-.05)||back&&(dc<.085||p.z<uCab.w+.04))){c=vec3(.012);kr=.22;km=0.;kc=.6;if(side&&abs(yb-.033)<.006){c=vec3(.5);kr=.2;km=1.;}}
  else{kg=1.;c=vec3(.007,.009,.011);kr=.035;km=.0;kc=1.;if(uHurt>.3){vec2 q=vec2(p.x+p.z*.8,p.y)*5.;float v=abs(texture2D(tN,q*.06).g-.5),v2=abs(texture2D(tN,q*.15).b-.5);float cr=smoothstep(.02,0.,v)+smoothstep(.03,0.,v2)*.7;cr*=smoothstep(.3,.6,uHurt);c=mix(c,vec3(.62,.68,.7),clamp(cr,0.,1.)*.8);kr=mix(kr,.5,cr);kg=1.-.6*cr;}if(back&&n.z>.1){float h=step(.86,fract(p.y*28.));c+=h*.02;}}
 }else if(k<3.){c=vec3(.012);kr=.55;km=.1;kc=.1;}
 else if(k<6.){c=vec3(.42,.43,.46);kr=.24;km=.95;kc=.4;}
 else if(k<7.){c=vec3(.014);kr=.88;km=0.;kc=0.;vec2 q=p.zy;if(length(q)>uWh.w*1.06)q=p.zy-(p.z<0.?uWh.xz:uWh.yz);float r=length(q)/uWh.w,a=atan(q.y,q.x)/6.2831853;if(r<1.03){if(r>.955){float b=fract(a*(abs(fract(p.x*13.)-.5)>.25?46.:58.)+p.x*3.);c*=mix(.35,1.,smoothstep(.1,.2,b)*smoothstep(.98,.9,b));}else{float t=step(.5,fract(a*96.))*step(.3,fract(a*4.))*step(.80,r)*step(r,.86);c+=.012*t+.008*step(abs(r-.77),.006)+.007*step(abs(r-.9),.006);}}c=mix(c,vec3(.12,.095,.07),.22*texture2D(tN,q*2.).r);}
 else if(k<8.){vec2 q=p.z<0.?vec2(.5-p.x/.46,(p.y-uPl)/.11+.5):vec2(p.x/.46+.5,(p.y-uDim2.w)/.11+.5);c=abs(n.z)>.5?texture2D(tPlate,q).rgb:vec3(.02);kr=.4;km=0.;ke=c*uLite*.25;}
 else if(k<9.){float r=step(.86,fract(p.z*2.6+.2));c=mix(uCol,vec3(.7),.55)*(1.-r*.12);if(abs(p.y-1.75)<.22)c=vec3(.5,.06,.05);if(abs(p.y-1.98)<.03)c=vec3(.8,.5,.08);kr=.6;km=0.;kc=0.;if(n.z>.5&&abs(p.x)<.012)c*=.2;}
 else if(k<10.){c=vec3(.25);kr=.35;km=1.;kc=0.;}
 else if(k<11.){c=vec3(.6);kr=.14;km=1.;}
 else if(k<12.){c=vec3(.1,0.,0.);ke=vec3(1.,.03,.01)*(1.+uLite*1.5+uBrake*5.);if(p.z>4.){/* lorry: the outer half blinks, the inner end is white in reverse */ke=mix(ke,vec3(1.,.4,.02)*7.,ind*step(.98,ax));ke=mix(ke,vec3(1.,.97,.9)*6.,uRev*step(ax,.86));}}
 else if(k<14.){c=vec3(.006,.009,.012);kr=.03;km=0.;if(uHurt>.3){float v=abs(texture2D(tN,vec2(p.x+p.z,p.y)*.3).g-.5);c=mix(c,vec3(.6),smoothstep(.02,0.,v)*.8);}}
 else if(k<15.){c=vec3(.82,.8,.74)*(.95+.1*fl);}
 else if(k<16.){c=vec3(.028,.03,.036)*(.7+.7*texture2D(tN,p.zy*3.).r);kr=.72;km=0.;kc=.1;}
 else if(k<17.){c=vec3(.05,.075,.13)*(.7+.6*texture2D(tN,p.zy*5.).r);kr=.85;km=0.;kc=0.;}
 else if(k<18.){c=vec3(.7);kr=.08;ke=vec3(1.,.96,.88)*(1.6+uLite*7.);}
 else if(k<19.){c=vec3(.5,.2,.01);kr=.25;ke=vec3(1.,.4,.02)*(.12+8.*ind);}
 else if(k>30.){ /* inside: plastic, seat cloth, seat edge, carpet, metal, screen, dials, leather rim, pedal rubber */
  float gr=texture2D(tN,p.xz*7.+p.y*5.).r;km=0.;kc=0.;
  if(k<31.){c=vec3(.026,.026,.028)*(.75+.5*gr);kr=.62;}
  else if(k<32.){vec2 q=vec2(p.x,p.y*.8+p.z)*vec2(70.,70.);float wv=.82+.18*sin(q.x)*sin(q.y);c=uSeat*wv*(.85+.3*gr);kr=.92;}
  else if(k<33.){c=uSeat*.42*(.85+.3*gr);kr=.6;}
  else if(k<34.){c=vec3(.03,.029,.028)*(.5+gr);kr=1.;}
  else if(k<35.){c=vec3(.42);kr=.3;km=1.;}
  else if(k<36.){vec2 q=(p.xy-uScr.xy)/uScr.zw+.5;c=vec3(.004);kr=.14;if(n.z>.5&&q.x>.0&&q.x<1.&&q.y>0.&&q.y<1.){ke=texture2D(tGps,q).rgb*(.62-min(uLite,1.)*.28);if(uRev>.5&&uMir>.5){/* reversing: the camera at the tail, with lines that show the width and the distance */ke=texture2D(tMir,vec2(.5-(q.x-.5)*.6,q.y)).rgb*.9;float y=q.y,h=.2+(.68-y)*.36,d=abs(abs(q.x-.5)-h),w=.008;if(y<.66){vec3 g=y<.24?vec3(1.,.08,.05):y<.44?vec3(1.,.75,.05):vec3(.1,.95,.3);if(d<w||(abs(y-.24)<.008||abs(y-.44)<.007||abs(y-.655)<.006)&&abs(q.x-.5)<h)ke=mix(ke,g,.85);}}}}
  else if(k<37.){vec2 q=vec2(abs(p.x-uIn.x)-.075,p.y-uIn.y);c=vec3(.004);kr=.2;if(n.z>.5){vec2 t=(p.xy-uIn.xy)/vec2(.31,.115)+.5;ke=texture2D(tDial,t).rgb*(.5+min(uLite,1.)*.3);/* arrows between the dials */{vec2 a=vec2(abs(p.x-uIn.x),p.y-uIn.y-.036);float s=p.x>uIn.x?step(.5,uInd):max(step(uInd,-.5),step(1.5,uInd));if(a.x>.004&&a.x<.02&&abs(a.y)<(a.x<.011?.0028:(.02-a.x)*.8))ke=mix(ke,vec3(.05,1.,.25)*1.6,.06+.94*s);}q=vec2(p.x-uIn.x-(p.x<uIn.x?-.0751:.0751),p.y-uIn.y);float a=radians(225.-270.*(p.x<uIn.x?uGa.x:uGa.y)),u=q.x*cos(a)+q.y*sin(a),v=abs(q.y*cos(a)-q.x*sin(a)),f=fwidth(v)+.0002,nd=(1.-smoothstep(.0011,.0011+f,v))*step(-.009,u)*step(u,.043);ke=mix(ke,vec3(1.,.13,.04)*(.75+uLite*.3),nd);if(length(q)<.0075)ke=vec3(.012);}}
  else if(k<38.){c=vec3(.016)*(.8+.5*gr);kr=.5;kc=.15;}
  else if(k<39.){c=vec3(.012)*(1.+step(.5,fract(p.x*60.)));kr=.8;}
  else if(k<40.){c=vec3(.86,.9,.92);kr=.02;km=1.;if(uMir>.5){float s=sign(p.x);vec2 q=ax<.2?vec2(.5-p.x*1.98,.52+(p.y-uMi.x)*6.3):vec2(.5-s*.36-(p.x-s*uMi.y)*1.08,.46+(p.y-uMi.z)*3.5);ke=texture2D(tMir,q).rgb*vec3(.86,.9,.92);c=vec3(.0);kr=.35;km=0.;}}
  else if(k<41.){c=uLn*(.8+.4*texture2D(tN,p.xz*6.+p.y*4.).b);kr=.95;}
  else if(k<42.){c=uCol*(.8+.12*gr);kr=.34;km=.35;kc=.5;}
  else if(k<43.){c=vec3(.02,.10,.36)*(.7+.6*texture2D(tN,p.xz*2.3).g);kr=.6;}
  else if(k<44.){c=mix(vec3(.2,.15,.1),vec3(.33,.28,.21),texture2D(tN,p.xz*3.1+p.y).g)*(.7+.6*gr);kr=.95;}
  else{c=vec3(.02,.021,.022);kr=.55;}
  if(k<39.||k>40.&&k<41.)c*=mix(.4,1.,smoothstep(uIn.z,uIn.z+.75,p.y));
 }
 else{ /* lorry cab */
  bool f=n.z<-.5;float ws=f?bx(vec2(p.x,p.y-2.33),vec2(1.05,.43),.09):sd2(n)?bx(vec2(p.z+3.6,p.y-2.3),vec2(.52,.36),.07):1.;if(ws<0.){c=vec3(.008);kr=.05;km=0.;kc=1.;if(ws<-.035)kg=1.;else{c=vec3(.012);kr=.3;}}if(!f&&sd2(n)&&p.y>1.05){float d=abs(bx(vec2(p.z+3.62,p.y-1.9),vec2(.58,.88),.08));c*=1.-.85*(1.-smoothstep(.004,.009,d));}if(f&&abs(p.y-2.93)<.05&&abs(ax-.45)<.12)ke=vec3(1.,.55,.1)*(.3+uLite);
  if(f&&bx(vec2(p.x,p.y-1.4),vec2(.78,.3),.06)<0.){c=vec3(.014)*(1.+2.*step(.55,fract(p.y*11.)));kr=.4;kc=0.;}
  if(f&&abs(p.y-.92)<.1&&abs(ax-.9)<.2)ke=mix(vec3(1.,.95,.85)*(1.+uLite*7.),vec3(1.,.4,.02)*9.,ind*step(1.,ax));
 }
 if(body){float bk=p.z<0.?(p.x<0.?uBrk.x:uBrk.y):(p.x<0.?uBrk.z:uBrk.w);if(bk>.5&&max(ke.r,ke.b)>0.){ke*=.02;c=mix(c,vec3(.1),.6);kr=.6;}}
 float sn=uSnow*step(.0,p.y)*smoothstep(.72,.95,n.y)*step(k,2.)*smoothstep(.45,.7,texture2D(tN,p.xz*.8).r)*.5;c=mix(c,vec3(.85,.88,.92),sn);kr=mix(kr,.9,sn);kc*=1.-sn;
 if(uGl>.5){if(uGl>1.5){if(kg<.01)discard;c*=.5;diffuseColor.a=mix(1.,.36,kg);}else if(kg>.01)discard;}
 if(!gl_FrontFacing){bool hd=k>1.&&k<2.;float up=smoothstep(.3,.75,n.y);c=hd?mix(uLn*.42,uLn,up)*(.8+.4*texture2D(tN,p.xz*6.+p.y*4.).b)*mix(.4,1.,smoothstep(uCab.z+1.,uCab.z-.1,p.z))*mix(1.,.62,smoothstep(.25,.72,ax)*up):vec3(.024,.023,.022)*(.8+.4*fl);kr=hd?.95:.7;km=0.;kc=0.;ke=vec3(0.);}
 diffuseColor.rgb=c;}`;
export function plateTex(txt='٢١ ز ٧٠٣'){const c=document.createElement('canvas');c.width=256;c.height=64;const k=c.getContext('2d');k.fillStyle='#f4f4ef';k.fillRect(0,0,256,64);k.fillStyle='#15479e';k.fillRect(0,0,40,64);k.fillStyle='#fff';k.font='700 22px Vazirmatn,sans-serif';k.textAlign='center';k.fillText('KR',20,40);k.fillStyle='#111';k.font='800 42px Vazirmatn,sans-serif';k.fillText(txt,148,47,200);k.strokeStyle='#222';k.lineWidth=4;k.strokeRect(2,2,252,60);const t=new T.CanvasTexture(c);t.colorSpace=T.SRGBColorSpace;t.anisotropy=8;return t}
/* front edge, rear edge, sill and inner width of the driver's door */
export function doorBox(g,type){const u=g.userData,s=u.s,C=s.cab;if(s.truck)return[-4.2,-3.04,1.02,1.02];if(!s.top)return[1,-1,0,9];const z0=C.z0+.5,z1=C.bp+.03;const cw=curve(C.w);return[z0,z1,curve(s.bot)(0)+.1,Math.min(cw(z0),cw((z0+z1)/2),cw(z1))-.05]}
const SC={sedan:'#8b7a62',suv:'#3a3b3f',coupe:'#26272b',gt:'#5a1512',hyper:'#2a2b31',hatch:'#3f4349',van:'#4a4f58',pick:'#5d564b',truck:'#4b4a46'};
const LN={sedan:'#a49a89',suv:'#77757a',coupe:'#3a3a3d',gt:'#2a2628',hyper:'#26272a',hatch:'#8d8c88',van:'#98989a',pick:'#8f8a80',truck:'#85827c'};
let PLATE,DIAL;
/* the screen in the middle of the dashboard: whatever is painted on this canvas is what the driver sees */
export const GPS=(()=>{const c=document.createElement('canvas');c.width=384;c.height=224;const k=c.getContext('2d');k.fillStyle='#0c1118';k.fillRect(0,0,384,224);const t=new T.CanvasTexture(c);t.colorSpace=T.SRGBColorSpace;t.generateMipmaps=false;t.minFilter=T.LinearFilter;return{c,k,t}})();
/* two dials with their numbers; the needles are drawn by the shader */
function dialTex(){const c=document.createElement('canvas');c.width=512;c.height=190;const k=c.getContext('2d');k.fillStyle='#05070a';k.fillRect(0,0,512,190);k.textAlign='center';k.textBaseline='middle';for(const[x,n,st,un,red]of[[132,240,20,'km/h',9e9],[380,8,1,'x1000',6.6]]){const y=95,R=78;const at=v=>(135+v/n*270)*Math.PI/180;k.lineCap='butt';k.strokeStyle='#39424d';k.lineWidth=2;k.beginPath();k.arc(x,y,R+6,0,7);k.stroke();for(let v=0;v<=n+1e-6;v+=st/2){const a=at(v),b=Math.abs(v/st-Math.round(v/st))<1e-6,h=v>=red;k.strokeStyle=h?'#ff3b30':b?'#eef3f8':'#8b97a5';k.lineWidth=b?3.4:1.8;k.beginPath();k.moveTo(x+Math.cos(a)*R,y+Math.sin(a)*R);k.lineTo(x+Math.cos(a)*(R-(b?12:7)),y+Math.sin(a)*(R-(b?12:7)));k.stroke();if(b&&(n<20||v%40===0)){k.fillStyle=h?'#ff5a4e':'#eef3f8';k.font=`700 ${n<20?19:16}px Vazirmatn,sans-serif`;k.fillText(String(Math.round(v)),x+Math.cos(a)*(R-(n<20?25:28)),y+Math.sin(a)*(R-(n<20?25:26))+1)}}k.fillStyle='#8b97a5';k.font='600 12px Vazirmatn,sans-serif';k.fillText(un,x,y+44)}const t=new T.CanvasTexture(c);t.colorSpace=T.SRGBColorSpace;t.anisotropy=8;return t}
export function carMat(g,type,col,taxi=0){
  PLATE=PLATE||plateTex();DIAL=DIAL||dialTex();const s=g.userData.s,C=s.cab,t=s.top?curve(s.top):()=>0,bo=s.bot?curve(s.bot):()=>0,hl=g.userData.hl;
  const F=fam(type),st=['coupe','gt','hyper'].includes(type)?-1*(type==='coupe'?.4:1):s.arch?1:0;
  const m=new T.MeshPhysicalMaterial({clearcoat:1,clearcoatRoughness:.04,roughness:.3,metalness:.4,envMapIntensity:1.15});
  const u=m.userData.u={uWh:{value:new T.Vector4(s.wf,s.wr,s.wy,s.wR)},uCab:{value:new T.Vector4(C.z0,C.z1,C.r0,C.r1)},uDim:{value:new T.Vector4(hl,s.w?Math.max(...s.w.map(q=>q[1])):1.2,s.bot?bo(0):.5,s.top?t(0):1.2)},uDim2:{value:new T.Vector4(C.bp,lerp(C.r1,C.z1,.32),C.y,s.top?lerp(bo(hl),t(hl),.42):.86)},
    uPl:{value:s.bot?lerp(bo(-hl),t(-hl),.36):-9},uSt:{value:st},uFc:{value:s.fc||0},uBrake:{value:0},uLite:{value:0},uInd:{value:0},uRev:{value:0},uTaxi:{value:taxi},uHurt:{value:0},uBrk:{value:new T.Vector4(0,0,0,0)},uCol:{value:new T.Color(col)},uX:{value:new T.Vector4(s.pick?C.z1-.02:['coupe','gt','hyper'].includes(type)?C.bp+.03:C.r1+(F==='van'?-.9:F==='sedan'?.42:F==='suv'?C.bp+1.02-C.r1:F==='hatch'?C.bp+.92-C.r1:.5),F==='van'?.62:type==='hatch'?.72:s.arch?.74:.7,['coupe','gt','hyper'].includes(type)?.5:.56,s.pick?1:F==='van'?2:0)},tPlate:{value:PLATE},uDoor:{value:0},uPart:{value:0},uGl:{value:0},uDr:{value:new T.Vector4(...doorBox(g,type))},uSeat:{value:new T.Color(SC[F]||'#2b2c30')},uIn:{value:new T.Vector3(-.37,C.y+.03,s.bot?bo(0)+.05:.4)},uLn:{value:new T.Color(LN[F]||'#6d6a64')},uScr:{value:s.truck?new T.Vector4(.05,2,.26,.15):new T.Vector4(.02,C.y+.075,.25,.145)},uMi:{value:s.truck?new T.Vector3(-9,1.36,2.3):new T.Vector3(curve(C.roof)(C.z0+(['coupe','gt','hyper'].includes(type)?.62:.66))-.1,curve(C.w)(C.z0+.62)+.13,C.y+.125)},uGa:{value:new T.Vector2(0,0)},tGps:{value:GPS.t},tDial:{value:DIAL}};
  return paintPatch(m)}
/* many standing cars in one go: the paint comes with each one */
export function carMatI(g,type,taxi=0){return paintPatch(carMat(g,type,'#fff',taxi),1)}
const RELIEF=`if(kh!=0.||fwidth(kh)>0.){vec3 a=dFdx(-vViewPosition),b=dFdy(-vViewPosition),r1=cross(b,normal),r2=cross(normal,a);float q=dot(a,r1),f=1.-smoothstep(.012,.04,length(a)+length(b));vec2 h=vec2(clamp(dFdx(kh),-.45*length(a),.45*length(a)),clamp(dFdy(kh),-.45*length(b),.45*length(b)))*f;normal=normalize(abs(q)*normal-sign(q)*(h.x*r1+h.y*r2));nonPerturbedNormal=normal;}`;
const paintPatch=(m,many)=>patch(m,{normal:RELIEF,key:many?'carI':'car',vhead:'attribute float aK;attribute vec3 aO,aN;varying float vK,vDn;\n',vpos:'vK=aK;vDn=distance(position,aO);vOp=aO;vOn=aN;',head:HEAD+'uniform samplerCube tRef;uniform float uRef,uMir;uniform sampler2D tMir;uniform vec3 uMi;uniform vec4 uDim2;bool sd2(vec3 n){return abs(n.x)>.7;}\n',color:many?COLOR.replace(/\buCol\b/g,'vColor'):COLOR,rough:'roughnessFactor=mix(kr,.12,uWet*.4*kc);metalnessFactor=km;',emis:'totalEmissiveRadiance+=ke;',out:'outgoingLight=mix(outgoingLight,outgoingLight*.3+diffuseColor.rgb*vec3(.55,.34,.16)*max(normalize(vOn).y,.12)*1.4+ke*.7,uTun);if(uRef>0.){vec3 rv=inverseTransformDirection(reflect(-geometryViewDir,geometryClearcoatNormal),viewMatrix);outgoingLight+=(min(textureLod(tRef,rv,0.).rgb,vec3(9.))*Fcc-clearcoatSpecularIndirect)*material.clearcoat*uRef;}'});
/* depth pass must respect wheel cut-outs only visually; plain geometry is fine for shadows */
/* ── motorcycle with its rider, and the aeroplane ── */
const Y0=new T.Vector3(0,1,0),tube=(b,a,c,r0,r1,k,n=12)=>{const A=new T.Vector3(...a),C=new T.Vector3(...c),d=C.clone().sub(A),l=d.length();b.geo(new T.CylinderGeometry(r1,r0,l,n,1),k,new T.Matrix4().compose(A.add(C).multiplyScalar(.5),new T.Quaternion().setFromUnitVectors(Y0,d.normalize()),new T.Vector3(1,1,1)))},ball=(b,p,s,k,rx=0,n=20)=>b.geo(new T.SphereGeometry(1,n,n*.7|0),k,new T.Matrix4().compose(new T.Vector3(...p),new T.Quaternion().setFromEuler(new T.Euler(rx,0,0)),new T.Vector3(...s)));
/* scaled spheres need their normals put right */
const P20=20,flat=(L,W,t)=>[[-L,W],[-L/2,W],[L/2,W],[L,W]];
function bikeGeo(){
  const s={L:2.15,w:[[-1.07,.36],[1.07,.36]],top:[[-1.07,.8],[-.5,.84],[0,.84],[1.07,.84]],bot:[[-1.07,.2],[-.5,.2],[1.07,.2]],cab:{z0:-.85,z1:.75,y:.9,roof:[[-.85,.95],[-.5,1.12],[0,1.4],[.75,1.2]],w:[[-1,.3],[1,.3]],tw:.8,r0:-.3,r1:.3,bp:0},wf:-.74,wr:.7,wy:.31,wR:.315,wW:.15,bike:1},b=new Build();b.car=1;
  /* engine and frame */
  b.box(.3,.3,.42,0,.47,-.06,K.trim,.1);for(let i=0;i<5;i++)b.box(.36,.012,.3,0,.42+i*.05,-.1,K.disc,.1);b.geo(new T.CylinderGeometry(.105,.105,.38,20).rotateZ(Math.PI/2),K.disc,new T.Matrix4().makeTranslation(0,.42,.06));
  for(const q of[-1,1]){tube(b,[q*.1,.92,-.5],[q*.15,.62,.12],.026,.026,K.chrome);tube(b,[q*.15,.62,.12],[q*.13,.34,.2],.03,.03,K.chrome);tube(b,[q*.12,.36,.18],[q*.12,.31,.7],.03,.024,K.chrome);tube(b,[q*.11,.98,-.46],[q*.11,.31,-.74],.028,.034,K.rim);tube(b,[q*.09,.8,.1],[q*.07,.86,.62],.018,.018,K.trim);tube(b,[q*.05,1.0,-.45],[q*.34,1.03,-.37],.014,.014,K.trim);tube(b,[q*.27,1.022,-.39],[q*.38,1.036,-.355],.021,.021,K.trim);tube(b,[q*.2,.33,.18],[q*.3,.33,.18],.014,.014,K.trim);
    tube(b,[q*.24,1.06,-.5],[q*.36,1.17,-.53],.009,.009,K.trim);b.box(.11,.06,.02,q*.38,1.19,-.53,K.trim)}
  tube(b,[0,.3,-.2],[.13,.27,.25],.035,.04,K.chrome);tube(b,[.15,.3,.25],[.2,.5,.86],.055,.062,K.chrome,18);tube(b,[.199,.497,.85],[.201,.503,.872],.048,.048,K.trim,18);
  tube(b,[0,.38,.3],[0,.72,.36],.045,.045,K.chrome,14);
  /* tank, fairing, tail */
  ball(b,[0,.88,-.16],[.17,.145,.31],P20,.12,28);ball(b,[0,.93,-.62],[.155,.155,.27],P20,.22,28);ball(b,[0,.62,-.3],[.2,.24,.3],P20,.2,24);
  b.grid(10,12,(i,j)=>{const a=(j/11-.5)*2.1,t=i/9;return[Math.sin(a)*.19*(1-t*.2),.98+t*.2-.03*Math.abs(a),-.77+t*.3+(1-Math.cos(a))*.2]},13,true);b.grid(10,12,(i,j)=>{const a=(j/11-.5)*2.1,t=i/9;return[Math.sin(a)*.188*(1-t*.2),.979+t*.2-.03*Math.abs(a),-.768+t*.3+(1-Math.cos(a))*.2]},13,false);
  for(const q of[-1,1])ball(b,[q*.062,.885,-.845],[.05,.026,.045],17,.2,14);
  b.grid(12,17,(i,j)=>{const t=i/11,a=j/16*Math.PI*2,W=lerp(.15,.045,t**1.3),h=lerp(.075,.035,t);return[Math.cos(a)*W,.8+t*.2+Math.sin(a)*h,.1+t*.82]},P20,true,true);b.box(.2,.05,.4,0,.885,.24,K.trim,-.16);b.box(.15,.05,.2,0,.98,.52,K.trim,-.2);
  b.box(.1,.035,.03,0,.985,.93,K.red);for(const q of[-1,1]){tube(b,[q*.05,.93,.8],[q*.15,.925,.83],.008,.008,K.trim,8);ball(b,[q*.165,.925,.835],[.024,.018,.018],18,0,10);tube(b,[q*.12,.9,-.7],[q*.2,.9,-.71],.008,.008,K.trim,8);ball(b,[q*.215,.9,-.715],[.024,.018,.018],18,0,10)}b.box(.02,.16,.03,0,.92,.86,K.trim);b.box(.2,.06,.012,0,.86,.885,K.trim);
  const mud=(z,a0,a1)=>{for(const f of[false,true])b.grid(12,5,(i,j)=>{const a=lerp(a0,a1,i/11),u=j/4*2-1,R=.35-u*u*.03;return[u*.095,.31+Math.sin(a)*R,z+Math.cos(a)*R]},P20,f)};mud(-.74,.5,2.5);mud(.7,1.1,2.4);
  const g=b.done();g.userData={s,w:()=>.3,hl:1.07,hw:.36};return g}
/* helmet, centred on the joint of the head, face towards +z */
export function helmetGeo(){const b=new Build();b.car=1;const f=(r,c,o)=>{const a=r/20*Math.PI,t=c/32*Math.PI*2,y=-Math.cos(a),s_=Math.sin(a)**.92,z=Math.sin(t)*s_,x=Math.cos(t)*s_,ch=y<-.25&&z>.3?.012:0;return[x*(.128+o),.04+y*(.142+o),.018+z*(.154+o+ch)]};b.grid(21,33,(r,c)=>f(r,c,0),P20,false,true);b.grid(8,17,(r,c)=>{const a=(.44+r/7*.2)*Math.PI,t=(.14+c/16*.72)*Math.PI,s_=Math.sin(a)**.92;return[Math.cos(t)*s_*.1335,.05-Math.cos(a)*.1475,.018+Math.sin(t)*s_*.161]},13,false);return b.done()}
function planeGeo(){
  const s={L:7.2,w:[[-3.6,.62],[3.6,.62]],top:[[-3.6,1.6],[-2,1.7],[0,1.75],[3.6,1.6]],bot:[[-3.6,.85],[-2,.75],[3.6,.9]],cab:{z0:-1.35,z1:1.1,y:1.5,roof:[[-1.35,1.6],[-.7,1.78],[0,2.05],[1.1,1.9]],w:[[-1.4,.6],[1.1,.6]],tw:.8,r0:-.7,r1:.6,bp:-.3},wf:-2.1,wr:.45,wy:.3,wR:.29,wW:.17,wing:2.2,wz:-.35},b=new Build();b.car=1;
  const H=curve([[-3.05,.36],[-2.6,.5],[-1.5,.58],[-.7,.62],[.6,.6],[1.6,.42],[3,.22],[3.6,.12]]),Wd=curve([[-3.05,.38],[-2.6,.52],[-1.5,.58],[.4,.6],[1.6,.4],[3,.16],[3.6,.05]]),C=curve([[-3.05,1.28],[-1.5,1.3],[.5,1.36],[1.8,1.46],[3.6,1.62]]);
  const body=(z0,z1,n,k,x=0)=>b.grid(n,33,(r,c)=>{const z=lerp(z0,z1,r/(n-1)),a=c/32*Math.PI*2-Math.PI/2,ca=Math.cos(a),sa=Math.sin(a),q=(Math.abs(ca)**2.7+Math.abs(sa)**2.7)**(-1/2.7);return[ca*q*(Wd(z)+x),C(z)+sa*q*(H(z)+x),z]},k,true,true);
  body(-3.05,3.6,56,14);body(-3.04,-1.5,12,P20,.006);
  /* coloured line down the side */
  for(const q of[-1,1])b.grid(34,3,(r,c)=>{const z=lerp(-1.5,3.3,r/33),h=C(z)-.06+(c-1)*.1*lerp(1.5,.5,r/33),a=Math.asin(clamp((h-C(z))/H(z),-1,1)),ca=Math.cos(a),sa=Math.sin(a),n=(Math.abs(ca)**2.7+Math.abs(sa)**2.7)**(-1/2.7);return[q*ca*n*(Wd(z)+.007),C(z)+sa*n*(H(z)+.007),z]},P20,q>0);
  b.geo(new T.CircleGeometry(.36,28).rotateY(Math.PI),K.trim,new T.Matrix4().makeTranslation(0,1.28,-3.052));for(const q of[-1,1]){b.box(.2,.12,.03,q*.2,1.33,-3.06,K.trim);tube(b,[q*.22,.84,-2.6],[q*.24,.74,-2.35],.035,.035,K.chrome)}ball(b,[0,1.28,-3.14],[.13,.13,.24],K.chrome);
  /* cabin */
  const cb=curve([[-1.55,1.72],[-1.1,1.98],[-.85,2.14],[.5,2.15],[1.25,1.9],[1.7,1.76]]);b.grid(26,29,(r,c)=>{const z=lerp(-1.55,1.7,r/25),a=c/28*Math.PI,ca=Math.cos(a),sa=Math.sin(a),n=3.4,q=(Math.abs(ca)**n+sa**n)**(-1/n),v=sa*q;return[ca*q*Wd(z)*lerp(1.005,.86,v),1.5+v*(cb(z)-1.5),z]},13,true);
  for(const z of[-.82,.08,.75])b.grid(3,29,(r,c)=>{const Z=z+(r-1)*.045,a=c/28*Math.PI,ca=Math.cos(a),sa=Math.sin(a),n=3.4,q=(Math.abs(ca)**n+sa**n)**(-1/n),v=sa*q;return[ca*q*(Wd(Z)*lerp(1.005,.86,v)+.008),1.5+v*(cb(Z)-1.5+.008),Z]},14,true);
  b.box(1.0,.05,1.3,0,2.15,-.2,14);
  /* wings: an aerofoil swept along the span */
  const foil=(cx,cy,cz,ch,th,span,k,x0,x1,up=0,vert=0,taper=.12)=>{const n=21;b.grid(9,n*2-1,(r,c)=>{const t=lerp(x0,x1,r/8),u=Math.abs(c-(n-1))/(n-1),s_=c<n-1?1:-1,cc=ch*(1-taper*Math.abs(t)),xx=u*u*(3-2*u)*.6+u*.4,y=th*5*cc*(.2969*Math.sqrt(xx)-.126*xx-.3516*xx*xx+.2843*xx**3-.1036*xx**4),d=(xx-.3)*cc;const sw=vert?t*.5*ch*.7:0;return vert?[cx+s_*y,cy+t*span,cz+d+sw]:[cx+t*span,cy+s_*y*(s_<0?.5:1)+Math.abs(t)*up,cz+d]},k,!vert,false)};
  foil(0,2.2,-.35,1.36,.13,4.45,14,-.8,.8,.14);for(const q of[-1,1]){foil(0,2.2,-.35,1.36,.13,4.45,P20,q<0?-1:.8,q<0?-.8:1,.14);ball(b,[q*4.45,2.34,-.42],[.07,.075,.5],P20);b.box(.05,.05,.1,q*4.53,2.34,-.7,q<0?K.red:17);tube(b,[q*.52,.98,-.3],[q*2.5,2.24,-.35],.032,.028,14,10);tube(b,[q*.52,1,.05],[q*2.4,2.24,.15],.022,.02,14,8);b.box(1.5,.012,.012,q*3.2,2.3,.45,K.trim)}
  foil(0,1.68,3.25,.95,.1,1.6,14,-1,1,.02);foil(0,1.62,3.1,1.15,.1,1.25,P20,0,1,0,1,.35);
  /* undercarriage */
  for(const q of[-1,1]){tube(b,[q*.42,.86,.4],[q*1.05,.36,.45],.045,.032,14,10);ball(b,[q*1.05,.42,.42],[.14,.17,.42],P20)}tube(b,[0,.85,-2.05],[0,.36,-2.1],.04,.035,K.chrome,10);ball(b,[0,.43,-2.12],[.12,.15,.38],P20);b.box(.03,.3,.02,0,2.42,.2,K.trim,-.4);ball(b,[0,2.93,3.72],[.03,.04,.03],K.red,0,8);
  const g=b.done(),pr=new Build();pr.car=1;for(const q of[-1,1])pr.grid(10,3,(r,c)=>{const t=r/9,w=.085*Math.sin(.5+t*2.2),tw=lerp(.95,.3,t);return[q*(.08+t*.86),(c-1)*w*Math.cos(tw)*q,(c-1)*w*Math.sin(tw)]},K.trim,false),pr.grid(10,3,(r,c)=>{const t=r/9,w=.085*Math.sin(.5+t*2.2),tw=lerp(.95,.3,t);return[q*(.08+t*.86),(c-1)*w*Math.cos(tw)*q,(c-1)*w*Math.sin(tw)]},K.trim,true);
  g.userData={s,w:()=>1.05,hl:3.5,hw:.75,prop:pr.done()};return g}
/* a jet: a slim body, a clear canopy, air intakes, swept wings and two leaning fins. Wings are plates from root A to tip B: {x,y,z0,z1} */
function jetGeo(){
  const s={L:11.4,w:[[-6,.5],[5,.9]],top:[[-6,1.6],[-2,1.9],[0,2],[5,1.9]],bot:[[-6,1.3],[-2,.95],[5,1.05]],cab:{z0:-3.7,z1:-.9,y:1.75,roof:[[-3.7,1.75],[-3,2.12],[-2.3,2.3],[-.9,2]],w:[[-3.7,.45],[-.9,.5]],tw:.8,r0:-3,r1:-1.5,bp:-2.4},wf:-3.3,wr:1.3,wy:.3,wR:.3,wW:.18,wing:1.35,wz:2.4,span:3.7},b=new Build();b.car=1;
  const H=curve([[-6.2,.02],[-5.8,.13],[-4.6,.34],[-3,.48],[0,.56],[3,.54],[4.9,.46]]),W=curve([[-6.2,.02],[-5.8,.13],[-4.6,.36],[-3,.5],[0,.62],[3,.66],[4.9,.5]]),C=curve([[-6.2,1.34],[-4,1.42],[0,1.5],[4.9,1.5]]);
  const body=(z0,z1,n,k,g=0,x0=0,sw=1,sh=1)=>b.grid(n,33,(r,c)=>{const z=lerp(z0,z1,r/(n-1)),a=c/32*Math.PI*2-Math.PI/2,ca=Math.cos(a),sa=Math.sin(a),q=(Math.abs(ca)**2.4+Math.abs(sa)**2.4)**(-1/2.4);return[x0+ca*q*(W(z)*sw+g),C(z)+sa*q*(H(z)*sh+g),z]},k,true,true);
  body(-6.2,4.9,60,14);body(-6.2,-5.1,12,P20,.006);body(-.55,-.35,4,P20,.008);
  /* canopy with its frame */
  const cb=curve([[-3.75,1.72],[-3.3,2],[-2.5,2.3],[-1.7,2.26],[-.6,1.96]]),cw=curve([[-3.75,.2],[-3.2,.36],[-2.4,.42],[-1.5,.4],[-.6,.22]]),can=(z0,z1,n,k,g)=>b.grid(n,25,(r,c)=>{const z=lerp(z0,z1,r/(n-1)),a=c/24*Math.PI;return[Math.cos(a)*(cw(z)+g),1.68+Math.sin(a)*(cb(z)-1.68+g),z]},k,true);
  can(-3.75,-.6,26,13,0);can(-3.02,-2.94,3,14,.012);can(-1.5,-1.4,3,14,.012);
  const plate=(A,B,th,k,t0=0,t1=1)=>{const S=[B.x-A.x,B.y-A.y],l=Math.hypot(...S),n=[-S[1]/l,S[0]/l],M=15,f=(r,c)=>{const e=r>9,t=lerp(t0,t1,Math.min(r,9)/9),u=Math.abs(c-(M-1))/(M-1),sd=c<M-1?1:-1,v=Math.sin(Math.PI*Math.sqrt(u))*.5*th*(1-.55*t)*(e&&t1>.99?0:1),x=lerp(A.x,B.x,t),y=lerp(A.y,B.y,t),z0=lerp(A.z0,B.z0,t),z1=lerp(A.z1,B.z1,t);return[x+n[0]*v*sd,y+n[1]*v*sd,lerp(z0,z1,u)]};
    /* whichever way round the outside looks outwards */const p=f(4,4),q=f(5,4),w=f(4,5),a=[q[0]-p[0],q[1]-p[1],q[2]-p[2]],d=[w[0]-p[0],w[1]-p[1],w[2]-p[2]],nx=a[1]*d[2]-a[2]*d[1],ny=a[2]*d[0]-a[0]*d[2];b.grid(11,M*2-1,f,k,nx*n[0]+ny*n[1]<0)};
  for(const q of[-1,1]){const w=[{x:q*.55,y:1.42,z0:-.9,z1:3.7},{x:q*4.2,y:1.34,z0:2.7,z1:3.95}];plate(...w,.17,14,0,.86);plate(...w,.17,P20,.86,1);plate({x:q*.4,y:1.6,z0:-3.1,z1:.9},{x:q*.95,y:1.5,z0:-1,z1:.9},.07,14);
    plate({x:q*.5,y:1.42,z0:3.5,z1:5.05},{x:q*2.15,y:1.38,z0:4.75,z1:5.6},.1,14);const fn=[{x:q*.55,y:1.85,z0:2.3,z1:4.7},{x:q*1.2,y:3.35,z0:4.2,z1:5.3}];plate(...fn,.12,14,0,.55);plate(...fn,.12,P20,.55,1);
    /* intakes beside the body */b.grid(16,25,(r,c)=>{const t=r/15,z=lerp(-1.5,3.4,t),a=c/24*Math.PI*2-Math.PI/2,ca=Math.cos(a),sa=Math.sin(a),k=(Math.abs(ca)**4+Math.abs(sa)**4)**(-1/4);return[q*lerp(.78,.5,t*t)+ca*k*.27,1.38+sa*k*lerp(.36,.4,t),z]},14,true,true);b.box(.46,.62,.03,q*.78,1.38,-1.46,K.trim);
    /* legs and lamps */tube(b,[q*.55,1.05,1.2],[q*1.05,.36,1.3],.06,.045,K.chrome,10);b.box(.03,.42,.7,q*.72,.86,1.3,14,0,0,q*.35);ball(b,[q*4.2,1.34,3.1],[.05,.05,.16],q<0?K.red:17,0,8);b.box(.012,.012,1.4,q*2.4,1.47,3,K.trim)}
  tube(b,[0,1.05,-3.25],[0,.36,-3.3],.055,.045,K.chrome,10);b.box(.03,.4,.6,.2,.82,-3.2,14);ball(b,[0,.72,-3.36],[.06,.06,.04],17,0,10);tube(b,[0,1.34,-6.15],[0,1.34,-6.75],.018,.008,K.chrome,8);
  /* nozzle */b.grid(6,33,(r,c)=>{const t=r/5,a=c/32*Math.PI*2,R=lerp(.49,.4,t);return[Math.cos(a)*R,1.5+Math.sin(a)*R,4.8+t*.55]},K.chrome,true,true);b.grid(4,33,(r,c)=>{const t=r/3,a=c/32*Math.PI*2,R=lerp(.4,.34,t);return[Math.cos(a)*R,1.5+Math.sin(a)*R,5.35-t*.6]},K.trim,true,true);b.geo(new T.CircleGeometry(.36,28),K.trim,new T.Matrix4().makeTranslation(0,1.5,4.8));
  const g=b.done();g.userData={s,w:()=>1.05,hl:5.7,hw:.95};return g}
/* a cargo tricycle: the front of a motorcycle, a sheet-metal bed under a blue cover behind it */
function trikeGeo(){
  const s={L:3.3,w:[[-1.65,.5],[1.65,.6]],top:[[-1.65,.9],[-.9,.95],[0,.95],[1.65,1.0]],bot:[[-1.65,.3],[-.5,.3],[1.65,.35]],cab:{z0:-1.2,z1:1.6,y:.95,roof:[[-1.2,1],[-.5,1.1],[0,1.35],[1.6,1.5]],w:[[-1,.5],[1,.6]],tw:.8,r0:-.3,r1:.3,bp:0},wf:-1.32,wr:.92,wy:.29,wR:.29,wW:.13,fb:0,open:1},b=new Build();b.car=1;const D=-.4;
  for(const q of[-1,1]){tube(b,[q*.1,1,D-.5],[q*.1,.29,-1.32],.026,.032,K.rim);tube(b,[q*.05,1.0,D-.45],[q*.34,1.03,D-.37],.014,.014,K.trim);tube(b,[q*.27,1.022,D-.39],[q*.38,1.036,D-.355],.021,.021,K.trim);tube(b,[q*.24,1.03,D-.44],[q*.4,1.24,D-.5],.008,.008,K.chrome,8);b.box(.14,.09,.02,q*.42,1.27,D-.5,K.trim);tube(b,[q*.12,.33,D+.2],[q*.31,.36,D+.2],.018,.018,K.trim);tube(b,[q*.1,.88,D-.4],[q*.14,.42,D+.1],.024,.024,K.trim);tube(b,[q*.22,.44,D+.1],[q*.45,.44,1.5],.035,.035,K.trim)}
  ball(b,[0,.86,D-.14],[.15,.13,.29],P20,.1,22);pad(b,0,[[.9,D+.08,.09,.02,0],[.93,D+.14,.13,.045,0],[.92,D+.35,.15,.05,0],[.93,D+.62,.14,.045,0],[.92,D+.68,.1,.02,0]],K.trim,4,19);
  b.box(.3,.32,.4,0,.46,D-.02,K.trim);for(let i=0;i<4;i++)b.box(.35,.012,.28,0,.42+i*.05,D-.06,K.disc);tube(b,[.14,.3,D+.1],[.24,.3,D+.95],.035,.04,K.chrome,12);
  b.geo(new T.CylinderGeometry(.1,.085,.13,20).rotateX(Math.PI/2),K.trim,new T.Matrix4().makeTranslation(0,.93,D-.56));b.geo(new T.CircleGeometry(.088,20).rotateY(Math.PI),17,new T.Matrix4().makeTranslation(0,.93,D-.627));for(const q of[-1,1])ball(b,[q*.18,.9,D-.55],[.03,.03,.04],18,0,10);
  for(const f of[false,true])b.grid(12,5,(i,j)=>{const a=lerp(.4,2.6,i/11),u=j/4*2-1,R=.335-u*u*.03;return[u*.085,.29+Math.sin(a)*R,-1.32+Math.cos(a)*R]},P20,f);
  /* leg shield, bed, its cover on hoops */
  b.box(.62,.42,.03,0,.62,D-.42,P20,-.25);const z0=.2,z1=1.62,X=.6;b.box(X*2,.05,z1-z0,0,.62,(z0+z1)/2,P20);for(const q of[-1,1]){b.box(.035,.36,z1-z0,q*X,.82,(z0+z1)/2,P20);for(let i=0;i<4;i++)b.box(.05,.36,.04,q*(X+.012),.82,lerp(z0+.05,z1-.05,i/3),P20);for(const f of[false,true])b.grid(9,2,(i,j)=>{const a=lerp(.1,Math.PI-.1,i/8);return[q*(X+(j?.14:0)),.33+Math.sin(a)*.33,.92+Math.cos(a)*.36]},K.trim,f);b.box(.1,.07,.03,q*.5,.68,z1+.03,K.red);ball(b,[q*.38,.68,z1+.02],[.035,.03,.02],18,0,8)}for(const z of[z0,z1])b.box(X*2,.36,.035,0,.82,z,P20);
  for(const f of[false,true])b.grid(9,15,(i,j)=>{const a=j/14*Math.PI,ca=Math.cos(a),sa=Math.sin(a),q=(Math.abs(ca)**3.4+sa**3.4)**(-1/3.4);return[ca*q*(X+.015),1+sa*q*.5+.012*Math.sin(i*2.7),lerp(z0,z1,i/8)]},42,f);b.box(.34,.1,.012,0,.8,z1+.03,K.plate);b.box(.9,.05,.05,0,.29,.92,K.trim);
  const g=b.done();g.userData={s,w:()=>.55,hl:1.65,hw:.66,wh:[[0,-1.32,0,.29,.13],[-.53,.92,2,.29,.15],[.53,.92,3,.29,.15]]};return g}
/* a farm tractor: narrow bonnet, tall rear wheels under round wings, a seat in the open below a small roof */
function tractorGeo(){
  const s={L:3.7,w:[[-1.85,.7],[1.85,.95]],top:[[-1.85,1.3],[-1,1.35],[0,1.35],[1.85,1.3]],bot:[[-1.85,.45],[-.5,.45],[1.85,.5]],cab:{z0:-.3,z1:1.5,y:1.3,roof:[[-.3,1.4],[0,2.2],[.5,2.38],[1.5,2.38]],w:[[-.3,.7],[1.5,.8]],tw:.9,r0:0,r1:1,bp:.6},wf:-1.25,wr:.85,wy:.5,wR:.5,wW:.3,fb:0,open:1},b=new Build();b.car=1;
  const H=curve([[-1.75,.27],[-1.55,.31],[-.6,.33],[-.1,.34]]),Y=curve([[-1.75,1.2],[-1.55,1.3],[-.6,1.4],[-.1,1.43]]);b.grid(18,21,(r,c)=>{const z=lerp(-1.75,-.1,r/17),a=c/20*Math.PI,ca=Math.cos(a),sa=Math.sin(a),q=(Math.abs(ca)**5+sa**5)**(-1/5);return[ca*q*H(z),.86+sa*q*(Y(z)-.86),z]},P20,true);b.box(.54,.42,.04,0,1.02,-1.75,K.trim);for(let i=0;i<6;i++)b.box(.5,.014,.02,0,.86+i*.065,-1.775,K.chrome);for(const q of[-1,1]){b.geo(new T.CircleGeometry(.075,18).rotateY(Math.PI),17,new T.Matrix4().makeTranslation(q*.2,1.18,-1.782));for(let i=0;i<7;i++)b.box(.008,.16,.05,q*.337,1.06,-1.35+i*.09,K.trim)}
  b.box(.42,.5,1.7,0,.66,-.75,K.trim);b.box(.5,.55,1.1,0,.68,.55,K.trim);b.box(1.1,.09,.12,0,.42,-1.25,K.trim);b.box(1.36,.2,.22,0,.72,.85,K.trim);b.box(.5,.14,.14,0,.6,-1.82,K.trim);
  tube(b,[.24,1.38,-.95],[.24,2.05,-.95],.035,.035,K.trim,12);tube(b,[.24,1.6,-.95],[.24,1.9,-.95],.055,.055,K.chrome,12);
  /* floor, wings, seat, dash */
  b.box(1.2,.05,.75,0,.86,.1,K.trim);b.box(.44,.42,.1,0,1.22,-.05,P20,-.15);b.box(.34,.14,.02,0,1.36,.0,36,-.35);for(const q of[-1,1]){for(const f of[false,true])b.grid(14,5,(i,j)=>{const a=lerp(.15,Math.PI-.25,i/13),u=j/4;return[q*lerp(.42,.98,u),.72+Math.sin(a)*(.83-u*u*.03),.85+Math.cos(a)*.83]},P20,f);b.box(.03,.6,1.2,q*.42,1.15,.85,P20);b.box(.12,.09,.05,q*.8,1.3,1.62,K.red);ball(b,[q*.8,1.42,1.55],[.05,.03,.03],18,0,8);for(const z of[-.12+.12,1.5])tube(b,[q*.5,1.2,z],[q*.52,2.32,z*.95+.03],.022,.022,K.trim,8);b.box(.3,.04,.2,q*.55,.62,.0,K.trim)}
  seat(b,0,1.17,.62,.18,.24,false);b.box(1.3,.05,1.75,0,2.35,.74,P20);b.box(1.36,.02,1.8,0,2.325,.74,K.trim);b.box(.16,.1,.4,0,.62,1.6,K.trim);for(const q of[-1,1])tube(b,[q*.18,.55,1.4],[q*.36,.5,1.95],.03,.03,K.trim,8);b.box(.34,.1,.012,0,1.0,1.68,K.plate);
  const g=b.done();g.userData={s,w:()=>.78,hl:1.88,hw:1.0,wh:[[-.62,-1.25,0,.38,.22,1],[.62,-1.25,1,.38,.22,1],[-.76,.85,2,.7,.4,1],[.76,.85,3,.7,.4,1]],st:[0,1.5,.16,.6,.2]};return g}
/* wheel for these: a plain rim, and lugs on the tractor's */
function sideWheel(R,W,q,lug,n=22){const b=new Build();b.car=1;wheelGeo(b,{wR:R,wW:W,arch:1},q,false,n);if(lug){const N=R>.5?20:16;for(let i=0;i<N;i++)for(const e of[-1,1]){const a=(i+(e>0?.5:0))/N*Math.PI*2;b.geo(new T.BoxGeometry(W*.52,.05,.045),K.tyre,new T.Matrix4().makeRotationX(a).multiply(new T.Matrix4().compose(new T.Vector3(e*W*.24,R*.99,0),new T.Quaternion().setFromEuler(new T.Euler(0,e*.6,0)),new T.Vector3(1,1,1))))}}return b.done()}
/* those with their wheels on, as one piece, for traffic and for standing about */
export function openGeo(type,man=0){const g=shape(type,SPECIAL[type]),u=g.userData,b=new Build();b.car=1;const put=(q,x,y,z)=>{const o=b.k.length;b.geo(q,0);const k=q.attributes.aK.array;for(let i=0;i<k.length;i++){b.k[o+i]=k[i];b.p[(o+i)*3]+=x;b.p[(o+i)*3+1]+=y;b.p[(o+i)*3+2]+=z}};put(g,0,0,0);for(const[x,z,,R,W,l]of u.wh)put(sideWheel(R,W,x<0?-1:1,l,14),x,R,z);if(u.st){const q=steerGeo(u.st[4]),o=b.k.length;const h=q.clone().applyMatrix4(new T.Matrix4().makeRotationX(-u.st[3]));put(h,...u.st)}if(man){/* somebody on it, seen from afar */const[y,z,l]=type==='trike'?[.95,-.2,-.16]:[1.2,.6,.02];ball(b,[0,y+.33,z+l],[.2,.31,.14],15,type==='trike'?-.3:0,10);ball(b,[0,y+.76,z+l*2],[.09,.125,.1],43,0,10);ball(b,[0,y+.81,z+l*2+.02],[.1,.1,.105],15,0,10);for(const q of[-1,1]){tube(b,[q*.2,y+.5,z+l*1.5],[q*.3,y+.26,z-.32],.05,.04,15,7);tube(b,[q*.11,y+.03,z],[q*.2,y-.02,z-.4],.075,.06,16,7);tube(b,[q*.2,y-.02,z-.4],[q*.23,y-.46,z-.1],.06,.045,16,7)}}const e=b.done();e.userData=u;return e}
export const OPEN=['trike','tractor'];
const SPECIAL={moto:bikeGeo,plane:planeGeo,jet:jetGeo,trike:trikeGeo,tractor:tractorGeo};
/* every shape is made once and used by all cars of its kind; dents are made on a copy */
const SHAPES={},shape=(k,f)=>{let g=SHAPES[k];if(!g){g=SHAPES[k]=f();g.userData.shared=1}return g};
/* only those triangles of the skin that can hold glass, for the see-through pass */
function glassIndex(g){const K_=g.attributes.aK.array,I_=g.index.array,o=[],is=k=>k>.5&&k<1.5||k>12.5&&k<13.5||k>21.5&&k<22.5;for(let i=0;i<I_.length;i+=3)if(is(K_[I_[i]])||is(K_[I_[i+1]])||is(K_[I_[i+2]]))o.push(I_[i],I_[i+1],I_[i+2]);return new T.BufferAttribute(g.attributes.position.count>65535?new Uint32Array(o):new Uint16Array(o),1)}
function glassGeo(q,ix,to=new T.BufferGeometry()){for(const k of['position','normal','aO','aN','aK'])to.setAttribute(k,q.attributes[k]);to.setIndex(ix);to.boundingSphere=q.boundingSphere||(q.computeBoundingSphere(),q.boundingSphere);return to}
/* get the shapes of a car ready before they are needed */
export function warm(type,lite=0){new Car(type,'#888',0,lite).dispose()}
/* cars the owner has added (js/extra.js): of(type) says on which car it is built, dress puts its own model over it */
export const SKIN={of:null,dress:null};
/* the wheels of an added car: made here like those of the others, in the size that its model has; type: the car it is built on */
export function rimGeo(type,side,style,lite){return shape(type+(lite?'~':'')+'r'+side+style,()=>{const b=new Build();b.car=1;wheelGeo(b,B[type],side,false,lite?24:48,style);return b.done()})}
export class Car{ // a complete car with an inside; lite = 1: fewer triangles, for those that stand or drive close by
  constructor(type,col,taxi=0,lite=0){const sk_=SKIN.of&&SKIN.of(type);if(sk_)type=sk_.b;this.type=type;this.taxi=taxi;this.open=0;this.lite=lite;if(SPECIAL[type]){this.special(type,col);return}
    this.o=new T.Group();this.body=new T.Group();this.o.add(this.body);const L=this.L=layout(type),truck=fam(type)==='truck';
    const T_=type+(lite?'~':''),g=this.g=shape(T_,()=>truck?truckGeo(true,type==='tipper'):carGeo(type,lite?0:1,false,L));this.m=carMat(g,type,col,taxi);this.m.side=T.DoubleSide;const u=this.u=this.m.userData.u;u.uGl.value=1;u.uIn.value.set(L.x,truck?2.02:g.userData.s.cab.y+.033,L.fl);
    /* the same skin once more: glass you can see through, the door, and the door's glass */
    const skin=(part,gl)=>{const m=carMat(g,type,col,taxi);m.userData.u={...u,uPart:{value:part},uGl:{value:gl}};if(gl>1){m.transparent=true;m.depthWrite=false;m.blending=T.CustomBlending;m.blendSrc=T.OneFactor;m.blendDst=T.OneMinusSrcAlphaFactor}else m.side=T.DoubleSide;const e=new T.Mesh(g,m);e.castShadow=gl<2;e.receiveShadow=true;if(gl>1)e.renderOrder=3;return e},plain=q=>{const e=new T.Mesh(q,this.m);e.receiveShadow=true;return e};
    this.mesh=new T.Mesh(g,this.m);this.mesh.castShadow=true;this.mesh.receiveShadow=true;this.glass=skin(0,2);this.gl=this.glass.geometry=shape(T_+'g',()=>glassGeo(g,glassIndex(g)));this.in=plain(shape(type+'i',()=>insideGeo(type,L,g.userData)));this.body.add(this.mesh,this.in,this.glass);
    const S_=this.sw=new T.Group();S_.position.set(L.x,L.wy,L.wz);S_.rotation.x=-L.tilt;S_.add(this.st=plain(shape(type+'s',()=>steerGeo(L.wr))));this.body.add(S_);
    const D=u.uDr.value,H=this.dr=new T.Group(),hx=this.hx=truck?-1.19:-g.userData.w(D.x)-.0;H.position.set(hx,0,D.x);this.dm=[skin(1,1),skin(1,2)];const cd=plain(shape(type+'c',()=>cardGeo(type,L,g.userData)));for(const e of[...this.dm,cd]){e.position.set(-hx,0,-D.x);H.add(e)}this.card=cd;cd.castShadow=true;for(const e of this.dm){e.visible=false;e.castShadow=false}this.body.add(H);
    const s=g.userData.s;this.w=[];const wheel=(q,x,z,vi)=>{const wg=shape(T_+'w'+q,()=>{const b=new Build();b.car=1;wheelGeo(b,s,q,!truck&&!lite,lite?24:48,truck?'':rimOf(type));return b.done()}),h=new T.Group(),m=new T.Mesh(wg,this.m);m.castShadow=true;h.add(m);h.position.set(x,s.wy,z);this.o.add(h);this.w.push({h,m,f:z<0,vi})};
    if(truck)for(const[z,v]of[[-3.6,0],[2.1,2],[3.3,2]])for(const q of[-1,1])wheel(q,q*1.05,z,v+(q>0?1:0));else for(const z of[s.wf,s.wr])for(const q of[-1,1])wheel(q,q*(g.userData.w(z)+s.fb*.5-s.wW*.52),z);
    this.sh=new T.Mesh(shape(type+'h',()=>new T.PlaneGeometry(g.userData.hw*2.9,g.userData.hl*2.5).rotateX(-Math.PI/2)),shadowMat);this.sh.position.y=.025;this.sh.renderOrder=2;this.o.add(this.sh);if(sk_)SKIN.dress(this,sk_,lite);
  }
  /* 0 closed … 1 wide open */
  door(v){if(!this.dr)return;this.open=v;const o=v>.002;this.u.uDoor.value=o?1:0;this.dr.rotation.y=-v*1.12;for(const e of this.dm)e.visible=o}
  /* dents live in the body's own copy of the shape: the door and the glass share it */
  sync(st=0){if(!this.dr){if(this.st)this.st.rotation.z=st;return}const q=this.mesh.geometry;if(this.src!==q){this.src=q;this.glass.geometry=q===this.g?this.gl:glassGeo(q,this.gl.index,this.gd=this.gd||new T.BufferGeometry());for(const e of this.dm)e.geometry=q}this.st.rotation.z=st}
  special(type,col){
    this.o=new T.Group();this.tilt=new T.Group();this.o.add(this.tilt);const g=this.g=OPEN.includes(type)?shape(type,SPECIAL[type]):SPECIAL[type](),u=g.userData,s=u.s;this.m=carMat(g,type,col);this.u=this.m.userData.u;const add=(q,to=this.tilt)=>{const m=new T.Mesh(q,this.m);m.castShadow=m.receiveShadow=true;to.add(m);return m};this.mesh=add(g);this.w=[];this.xg=[];
    const wheel=(x,z,vi,sides)=>{const b=new Build();b.car=1;for(const q of sides)wheelGeo(b,s,q,type==='moto');const h=new T.Group(),m=add(b.done(),h);h.position.set(x,s.wy,z);this.tilt.add(h);this.w.push({h,m,f:z<0,vi})};
    if(u.wh){for(const[x,z,vi,R,W,l]of u.wh){const q=x<0?-1:1,h=new T.Group(),m=add(shape(type+'w'+x+z,()=>sideWheel(R,W,q,l)),h);h.position.set(x,R,z);this.tilt.add(h);this.w.push({h,m,f:z<0,vi,dy:R-s.wy,rr:s.wR/R})}
      if(u.st){const S=this.sw=new T.Group();S.position.set(u.st[0],u.st[1],u.st[2]);S.rotation.x=-u.st[3];S.add(this.st=add(shape(type+'s',()=>steerGeo(u.st[4])),S));this.tilt.add(S)}}
    else if(type==='moto'){const hg=helmetGeo();this.helmet=add(hg);this.helmet.visible=false;this.helmet.matrixAutoUpdate=false;this.xg.push(hg);wheel(0,s.wf,0,[-1,1]);wheel(0,s.wr,2,[-1,1])}
    else if(type==='jet'){wheel(0,s.wf,0,[1]);wheel(-1.05,s.wr,1,[-1]);wheel(1.05,s.wr,2,[1]);/* the fire behind it, two cones, seen only while it pushes */const G=this.fire=new T.Group();G.position.set(0,1.5,5.2);for(const[r,l,c,o]of[[.33,2.6,0x3f7bff,.4],[.2,1.7,0xffc27a,.75]]){const q=new T.ConeGeometry(r,l,20,1,true).rotateX(Math.PI/2).translate(0,0,l/2),e=new T.Mesh(q,new T.MeshBasicMaterial({color:c,transparent:true,opacity:o,blending:T.AdditiveBlending,depthWrite:false,side:T.DoubleSide}));this.xg.push(q);G.add(e)}G.visible=false;this.tilt.add(G)}
    else{wheel(0,s.wf,0,[1]);wheel(-1.05,s.wr,1,[-1]);wheel(1.05,s.wr,2,[1]);const p=this.prop=new T.Group();p.position.set(0,1.28,-3.2);add(u.prop,p);this.xg.push(u.prop);const d=this.disc=new T.Mesh(new T.CircleGeometry(.96,40),new T.MeshBasicMaterial({color:0x20242a,transparent:true,opacity:.0,side:T.DoubleSide,depthWrite:false}));d.position.copy(p.position);this.xg.push(d.geometry);this.tilt.add(p,d)}
    this.sh=new T.Mesh(new T.PlaneGeometry(u.hw*(type==='moto'?2.6:3.4),u.hl*2.4).rotateX(-Math.PI/2),shadowMat);this.sh.position.y=.025;this.sh.renderOrder=2;this.o.add(this.sh)}
  color(c){this.u.uCol.value.set(c)}
  /* what stands inside gives way too, and the wheels at that end are pushed in and stand crooked */
  crush(p,d,A){if(this.in){this.in0=this.in0||this.in.geometry;crush(this.in,p,d,A*.85,1);smoothBody(this.in)}const l=Math.hypot(d.x,d.z)||1,L=A*2.7+.45;for(const k of this.w){const h=k.h.position;k.p0=k.p0||[h.x,h.z];const s=Math.max(0,((h.x-p.x)*d.x+(h.z-p.z)*d.z)/l),q=Math.abs((h.x-p.x)*d.z-(h.z-p.z)*d.x)/l;if(s>L||q>1.9)continue;const m=A*.8*(1-s/L)**1.2;h.x=clamp(h.x+d.x/l*m,k.p0[0]-.3,k.p0[0]+.3);h.z=clamp(h.z+d.z/l*m,k.p0[1]-.55,k.p0[1]+.55);k.bend=clamp((k.bend||0)+m*.75,0,.42)}}
  fix(){for(const k of this.w)if(k.p0){k.h.position.x=k.p0[0];k.h.position.z=k.p0[1];k.bend=0}if(this.in0){this.in.geometry.dispose();this.in.geometry=this.in0;this.in0=null}if(this.mesh.geometry!==this.g){this.mesh.geometry.dispose();this.mesh.geometry=this.g}this.u.uHurt.value=0;this.u.uBrk.value.set(0,0,0,0);if(this.u.col0){this.u.uCol.value.copy(this.u.col0);this.u.col0=null}}
  dispose(){this.gone=1;if(this.sk)for(const m of this.sk.mats)m.dispose();this.o.traverse(e=>{if(e.isMesh&&!e.userData.keep){if(!e.geometry.userData.shared)e.geometry.dispose();if(e.material!==shadowMat)e.material.dispose()}});if(!this.g.userData.shared)this.g.dispose();if(this.gd)this.gd.dispose();for(const g of this.xg||[])g.dispose()}
}
/* push the body in around a point (p and d are in the car's own frame); the paint keeps its original coordinates */
/* a hard crash: the whole end that was hit is pushed together, far into the car, and folds like paper */
export function crush(mesh,p,d,A,own){
  let g=mesh.geometry;if(own&&!g.userData.own){const u=g.userData;g=g.clone();g.userData={...u,own:true,shared:0};mesh.geometry=g}
  const l=Math.hypot(d.x,d.z)||1,ax=d.x/l,az=d.z/l,sd=Math.abs(ax)>.75;if(sd)A=Math.min(A,.6);const P=g.attributes.position.array,O=(g.attributes.aO||g.attributes.position).array,L=A*2.7+.45,R=.75+A*1.1,lim=sd?.75:1.45;let n=0;
  for(let i=0;i<P.length;i+=3){const x=P[i]-p.x,z=P[i+2]-p.z,s=Math.max(0,x*ax+z*az),q=Math.abs(-x*az+z*ax);if(s>=L||q>R*1.7)continue;const f=(1-s/L)**1.5,k=f*(1-smooth(R*.7,R*1.7,q)),e=(noise2(O[i]*3.6+O[i+1]*2,O[i+2]*3.6-O[i+1]*2,8)-.15)*.8,b=noise2(O[i]*7,O[i+2]*7+O[i+1]*6,9)*.62,m=A*k*(1+e*.45);let a=P[i]+ax*m-az*b*A*k*.34,y=P[i+1]+A*k*(P[i+1]>1.02?-.1+e*.22:P[i+1]>.55?.13+e*.4:-.03+b*.1),c=P[i+2]+az*m+ax*b*A*k*.34;const ex=a-O[i],ez=c-O[i+2],h=Math.hypot(ex,ez);if(g.attributes.aO&&h>lim){a=O[i]+ex/h*lim;c=O[i+2]+ez/h*lim}P[i]=a;P[i+1]=Math.max(y,Math.min(P[i+1],.16));P[i+2]=c;n++}
  if(n){g.attributes.position.needsUpdate=true;g.userData.dirty=true}return n}
export function dent(mesh,p,d,depth,rad){
  let g=mesh.geometry;if(!g.userData.own){const u=g.userData,o=g.attributes;g=new T.BufferGeometry();g.setAttribute('position',o.position.clone());g.setAttribute('normal',o.normal.clone());for(const k of['aO','aN','aK'])g.setAttribute(k,o[k]);g.setIndex(mesh.geometry.index);g.boundingSphere=mesh.geometry.boundingSphere.clone();g.boundingSphere.radius+=.4;g.userData={...u,own:true,shared:0};mesh.geometry=g}if(rad<0)return crush(mesh,p,d,depth);
  const P=g.attributes.position.array,O=g.attributes.aO.array,r2=rad*rad;let n=0;
  for(let i=0;i<P.length;i+=3){const x=P[i]-p.x,y=(P[i+1]-p.y)*.8,z=P[i+2]-p.z,q=x*x+y*y+z*z;if(q>r2)continue;const k=(1-q/r2)**1.5,w=k*depth*(1+.75*noise2(O[i]*7+O[i+1]*5,O[i+2]*7-O[i+1]*4,6));let a=P[i]+d.x*w,b=P[i+1]+d.y*w-w*.12,c=P[i+2]+d.z*w,ex=a-O[i],ey=b-O[i+1],ez=c-O[i+2],l=Math.hypot(ex,ey,ez),m=Math.max(.42,Math.hypot(P[i]-O[i],P[i+1]-O[i+1],P[i+2]-O[i+2]));if(l>m){a=O[i]+ex/l*m;b=O[i+1]+ey/l*m;c=O[i+2]+ez/l*m}P[i]=a;P[i+1]=b;P[i+2]=c;n++}
  if(n){g.attributes.position.needsUpdate=true;g.userData.dirty=true}return n}
export function smoothBody(mesh){const g=mesh.geometry;if(g.userData.dirty){g.userData.dirty=false;g.computeVertexNormals();g.attributes.normal.needsUpdate=true}}
/* soft contact shadow */
export const shadowMat=(()=>{const N=64,d=new Uint8Array(N*N*4);for(let y=0;y<N;y++)for(let x=0;x<N;x++){const u=Math.abs(x/(N-1)*2-1),v=Math.abs(y/(N-1)*2-1),q=(1-smooth(.35,.98,u))*(1-smooth(.5,.98,v));d[(y*N+x)*4+3]=q*215}const t=new T.DataTexture(d,N,N);t.magFilter=t.minFilter=T.LinearFilter;t.needsUpdate=true;return new T.MeshBasicMaterial({map:t,transparent:true,depthWrite:false,color:0,polygonOffset:true,polygonOffsetFactor:-2})})();

// Rigid bodies (Rapier) plus a proper car: sprung wheels, tyres that slip, gears, weight transfer, damage.
import R from './rapier.js';
import {clamp,lerp,smooth} from './gfx.js';
export {R};
const cross=(a,b,o)=>{o.x=a.y*b.z-a.z*b.y;o.y=a.z*b.x-a.x*b.z;o.z=a.x*b.y-a.y*b.x;return o};
const rot=(q,x,y,z,o)=>{const a=2*(q.y*z-q.z*y),b=2*(q.z*x-q.x*z),c=2*(q.x*y-q.y*x);o.x=x+q.w*a+q.y*c-q.z*b;o.y=y+q.w*b+q.z*a-q.x*c;o.z=z+q.w*c+q.x*b-q.y*a;return o};
export const rotate=rot,unrot=(q,x,y,z,o)=>rot({x:-q.x,y:-q.y,z:-q.z,w:q.w},x,y,z,o);
export const G_CAR=0x0001,G_GND=0x0002,G_FIX=0x0004,G_DEB=0x0008,grp=(m,f)=>(m<<16)|f;
const DT=1/120,GR=9.81;
/* the player's tyres hold better than real ones: the roads are twelve times shorter, so their bends are tight */
const HOLD=1.75,LAT=15.5;
/* how hard a machine brakes with the pedal right down, m/s2: a car about 1.2 g, a motorcycle a little less, a lorry clearly less */
export const brakeOf=c=>c.bike?10:c.m>5000?8:12;
/* the faster, the harder: from any speed it stands after a short way (100 km/h: some 16 m, 150: 30 m) */
export const brakeAt=(c,v)=>brakeOf(c)*1.3+v*(c.bike?.36:c.m>5000?.3:.5);
/* most the front wheels may turn at a speed: a little more than the tyres can use, so that the nose runs wide instead of snapping round */
export const lock=(c,wb,v)=>Math.min(.66,.04+(c.h||1)*wb*LAT*(c.m>5000?.78:1)*lerp(.72,1,smooth(8,16,v))/Math.max(v*v,14));
/* what the ground does to a tyre: asphalt, gravel shoulder, open ground */
const MU=[1.16,.95,.88],ROLL=[.012,.05,.09];

export class Phys{
  static async make(map){await R.init();return new Phys(map)}
  constructor(map){this.m=map;const w=this.w=new R.World({x:0,y:-GR,z:0});w.timestep=DT;w.integrationParameters.numSolverIterations=6;this.eq=new R.EventQueue(true);this.cars=new Set();this.own=new Map();this.acc=0;this.wet=0;this.snow=0;this.fix=new Map();this.hits=[];
    this.pt={x:1e9,z:1e9,c:null};this.gb=w.createRigidBody(R.RigidBodyDesc.fixed())}
  /* solid ground under the car, for bodies that roll over or leave the road */
  patch(x,z){const p=this.pt;if(Math.hypot(x-p.x,z-p.z)<26)return;const st=4,n=30,X=Math.round(x/st)*st,Z=Math.round(z/st)*st,h=new Float32Array((n+1)*(n+1));for(let i=0;i<=n;i++)for(let j=0;j<=n;j++){const a=X+(i-n/2)*st,b=Z+(j-n/2)*st;h[i*(n+1)+j]=this.m.surface(a,b,1e4,1).h-.04}
    if(p.c)this.w.removeCollider(p.c,false);p.c=this.w.createCollider(R.ColliderDesc.heightfield(n,n,h,{x:n*st,y:1,z:n*st}).setTranslation(X,0,Z).setFriction(.7).setCollisionGroups(grp(G_GND,0xffff)),this.gb);p.x=X;p.z=Z;this.own.set(p.c.handle,{t:'ground'})}
  /* walls, rails, trees and rocks near the car */
  solids(tiles,x,z){const RR=70;for(const[k,c]of this.fix)if(Math.hypot(k[0]-x,k[2]-z)>(k[8]===5?32:RR+35)||k.gone){this.own.delete(c.handle);this.w.removeCollider(c,false);this.fix.delete(k)}
    for(const o of tiles){if(x<o.r.X-RR||z<o.r.Z-RR||x>o.r.X+256+RR||z>o.r.Z+256+RR)continue;for(const k of o.r.cl){if(k.gone||this.fix.has(k)||Math.abs(k[0]-x)>RR||Math.abs(k[2]-z)>RR)continue;const kd=k[8],a=Math.atan2(k[7],k[6]),p=k[9]||0,cy=Math.cos(a/2),sy=Math.sin(a/2),cx=Math.cos(-p/2),sx=Math.sin(-p/2);
      const d=(kd===3?R.ColliderDesc.ball(Math.max(k[3],.3)).setTranslation(k[0],k[1]-1.3,k[2]):kd===4||kd===2?R.ColliderDesc.cylinder(k[4],k[3]).setTranslation(k[0],k[1],k[2]):R.ColliderDesc.cuboid(k[3],k[4],k[5]).setTranslation(k[0],k[1],k[2]).setRotation({x:cy*sx,y:sy*cx,z:-sy*sx,w:cy*cx})).setFriction(kd===1?.12:.45).setRestitution(kd===1?.15:.05).setCollisionGroups(grp(G_FIX,0xffff));
      const c=this.w.createCollider(d,this.gb);this.fix.set(k,c);this.own.set(c.handle,{t:'fix',k,o})}
      /* the many trees of an orchard: only those right beside the car; pomegranates are bushes and give way (main.js, shrubs) */const q=o.r.or,lx=x-o.r.X,lz=z-o.r.Z;if(q)for(let i=0;i<q.length;i+=5){if(!q[i+4]||q[i]-lx>20||lx-q[i]>20||q[i+2]-lz>20||lz-q[i+2]>20)continue;const m=o.r.ok||(o.r.ok={}),k=m[i]||(m[i]=[q[i]+o.r.X,q[i+1]+1,q[i+2]+o.r.Z,.05+.06*q[i+3],1.1,0,1,0,5]);if(this.fix.has(k))continue;const c=this.w.createCollider(R.ColliderDesc.cylinder(k[4],k[3]).setTranslation(k[0],k[1],k[2]).setFriction(.45).setRestitution(.05).setCollisionGroups(grp(G_FIX,0xffff)),this.gb);this.fix.set(k,c);this.own.set(c.handle,{t:'fix',k,o})}}}
  step(dt,pre){this.acc=Math.min(this.acc+dt,.05);let n=0;while(this.acc>=DT){this.acc-=DT;n++;if(pre)pre(DT);for(const c of this.cars){if(c.b.isDynamic()){c.p0=c.b.translation();c.q0=c.b.rotation()}c.step(DT,this);if(c.drv&&!c.plane&&c.b.isDynamic())c.vy0=c.b.linvel().y}this.w.step(this.eq);for(const c of this.cars)if(c.drv&&!c.plane&&c.p0&&c.b.isDynamic()){this.keep(c);this.shove(c)}this.eq.drainContactForceEvents(e=>this.contact(e));this.eq.drainCollisionEvents(()=>{})}
    return n}
  /* is this car leaning on another one, nose or tail first? Then its engine may only creep (Vehicle.step): in a real crash the driver is off the pedal, and what the other car gets is the blow, not a ride */
  shove(c){if(c.push>0)c.push-=DT;const q=c.b.rotation();rot(q,0,0,-1,V);for(const k of c.cols)this.w.contactPairsWith(k,o=>{const a=this.own.get(o.handle);if(!a||!a.car||a.car===c)return;this.w.contactPair(k,o,(m,fl)=>{if(!m.numSolverContacts())return;const n=m.normal(),d=(n.x*V.x+n.z*V.z)*(fl?-1:1);if(Math.abs(d)>.45){c.push=.3;c.pd=Math.sign(d);c.pm=(c.rev?/* backwards one gets out of a tight spot: the other gives way */6:1.5)*clamp(c.M/a.car.M,.6,2);if(c.rev&&a.car.in&&a.car.drv&&!a.car.plane)a.car.in.br=Math.min(a.car.in.br,.04)}})})}
  /* at very high speed: no way through walls, and no speed left in a car that something holds fast */
  keep(c){const b=c.b,p=c.p0,t=b.translation(),v=b.linvel(),sp=Math.hypot(v.x,v.y,v.z);let dx=t.x-p.x,dy=t.y-p.y,dz=t.z-p.z,d=Math.hypot(dx,dy,dz);
    /* a crash never throws a car over a wall */if(c.bump>0){c.bump-=DT;let ch=v.y>.9;if(ch)v.y=.9;/* and it neither floats nor whirls like a top: the wreck comes down and grinds to a halt */if(c.onW<2&&!c.deep){v.y-=GR*.9*DT;ch=true}else if(sp>3){const k=1-DT*2.2;v.x*=k;v.z*=k;ch=true}if(ch)b.setLinvel(v,true);
      const w=b.angvel(),a=clamp(w.y,-2.6,2.6)*(1-DT*2.4),L=1.7;if(w.y!==a||Math.abs(w.x)>L||Math.abs(w.z)>L)b.setAngvel({x:clamp(w.x,-L,L),y:a,z:clamp(w.z,-L,L)},true)}else if(c.up>.3&&v.y-c.vy0>2.5&&v.y>2.5){v.y=Math.max(c.vy0,0)+2.5;b.setLinvel(v,true)}
    if(sp>14&&d>.02){const h=c.cy+.35,hit=this.w.castRay(new R.Ray({x:p.x,y:p.y+h,z:p.z},{x:dx/d,y:dy/d,z:dz/d}),d,true,undefined,undefined,undefined,b,q=>{const o=this.own.get(q.handle);return !!(o&&o.t==='fix'&&![2,4,5].includes(o.k[8])&&o.k[4]>.3)});
      if(hit&&hit.timeOfImpact>1e-3){b.setTranslation(p,true);b.setLinvel({x:-v.x*.06,y:Math.min(v.y,0),z:-v.z*.06},true);const w=b.angvel();b.setAngvel({x:w.x*.3,y:w.y*.4,z:w.z*.3},true);c.hit(c.M*Math.min(sp,45)*.9,{x:p.x+dx/d*c.hl,y:p.y+h,z:p.z+dz/d*c.hl},{x:-dx/d,y:0,z:-dz/d},this.own.get(hit.collider.handle));c.held=0;return}}
    if(sp>8&&d<sp*DT*.4){if((c.held=(c.held||0)+1)>2){const k=.25;b.setLinvel({x:lerp(dx/DT,v.x,k),y:lerp(dy/DT,v.y,k),z:lerp(dz/DT,v.z,k)},true);for(const q of c.w)q.o*=.8}}else c.held=0}
  contact(e){const a=this.own.get(e.collider1()),b=this.own.get(e.collider2());if(!a||!b)return;const f=e.totalForceMagnitude();for(const[p,q,s]of[[a,b,1],[b,a,-1]])if(p.car){const A=this.w.getCollider(e.collider1()),B=this.w.getCollider(e.collider2());let pt=null,nm=null;this.w.contactPair(A,B,(m,fl)=>{const n=m.numSolverContacts();if(n){const c={x:0,y:0,z:0};for(let i=0;i<n;i++){const v=m.solverContactPoint(i);c.x+=v.x/n;c.y+=v.y/n;c.z+=v.z/n}pt=c}const v=m.normal();const g=(fl?-1:1);nm={x:v.x*g*s,y:v.y*g*s,z:v.z*g*s}});if(!pt)continue;p.car.hit(f*DT,pt,nm,q)}}
  del(c){this.cars.delete(c);for(const k of c.cols)this.own.delete(k.handle);this.w.removeRigidBody(c.b)}
  box(x,y,z,q,hx,hy,hz,m,v,w){const b=this.w.createRigidBody(R.RigidBodyDesc.dynamic().setTranslation(x,y,z).setRotation(q).setLinvel(v.x,v.y,v.z).setAngvel(w).setAngularDamping(.4));this.w.createCollider(R.ColliderDesc.cuboid(hx,hy,hz).setMass(m).setFriction(.6).setRestitution(.2).setCollisionGroups(grp(G_DEB,G_GND|G_FIX|G_CAR)),b);return b}
}
const v0={x:0,y:0,z:0},v1={x:0,y:0,z:0},v2={x:0,y:0,z:0},up={x:0,y:1,z:0},fw={x:0,y:0,z:-1},rt={x:1,y:0,z:0},com={x:0,y:0,z:0},A={x:0,y:0,z:0},V={x:0,y:0,z:0},r={x:0,y:0,z:0},tq={x:0,y:0,z:0};
/* s = shape numbers of the car, c = its engine and chassis */
export class Vehicle{
  constructor(ph,s,hw,hl,c,x,y,z,yaw,dyn=true){
    this.ph=ph;this.s=s;this.c=c;this.hw=hw;this.hl=hl;const m=this.M=c.m;
    this.b=ph.w.createRigidBody((dyn?R.RigidBodyDesc.dynamic():R.RigidBodyDesc.kinematicPositionBased()).setTranslation(x,y,z).setRotation({x:0,y:Math.sin(yaw/2),z:0,w:Math.cos(yaw/2)}).setCcdEnabled(dyn).setCanSleep(false));
    const W=hw*2,L=hl*2,Hh=1.15,I={x:m/12*(Hh*Hh+L*L)*.92,y:m/12*(W*W+L*L)*.98,z:m/12*(W*W+Hh*Hh)*1.05};this.cy=c.cy??(s.wy+.13);this.cz=c.cz??-.04;this.I=I;
    this.b.setAdditionalMassProperties(m,{x:0,y:this.cy,z:this.cz},I,{x:0,y:0,z:0,w:1},true);
    const bot=s.truck?.75:s.bot?s.bot[1][1]+.12:.3,mid=s.truck?1.6:s.top[3][1]*.97,rf=s.truck?3.7:Math.max(...s.cab.roof.map(q=>q[1])),z0=s.truck?-4.4:s.cab.z0+.55,z1=s.truck?4.4:s.cab.z1-.35;
    const cd=(hx,hy,hz,y,z)=>R.ColliderDesc.cuboid(hx,hy,hz).setTranslation(0,y,z).setDensity(0).setFriction(.32).setRestitution(.08).setCollisionGroups(grp(G_CAR,0xffff)).setActiveEvents(R.ActiveEvents.CONTACT_FORCE_EVENTS).setContactForceEventThreshold(m*14);this.gc=true;
    this.cols=[cd(hw*.96,(mid-bot)/2,hl*.86,(mid+bot)/2,0),cd(hw*.78,(mid-bot)*.4,hl*.99,(mid+bot)/2-.03,0),cd(hw*.74,(rf-mid)/2,(z1-z0)/2,(rf+mid)/2,(z0+z1)/2)].map(d=>ph.w.createCollider(d,this.b));for(const k of this.cols)ph.own.set(k.handle,{t:'car',car:this});
    const k=m*(c.stiff||92)/4,sag=m*GR/4/k,T=.24;this.k=k;this.d=2*.42*Math.sqrt(k*m/4);this.L0=T+sag;this.top=T;const xw=q=>s.truck?1.02:c.tw?c.tw(q):hw-.14,zf=s.truck?-3.6:s.wf,zr=s.truck?2.7:s.wr,Rw=s.wR||.5,wy=s.truck?.5:s.wy;
    this.w=[[-1,zf],[1,zf],[-1,zr],[1,zr]].map(([q,z],i)=>({x:q*xw(z),y:wy+T,z,R:Rw,f:i<2,o:0,a:0,len:T,c:0,on:false,sl:0,k:0,st:0,fz:0,toe:0}));this.wb=zr-zf;this.wI=c.bike?.32:.9+m*.00045;
    this.in={th:0,br:0,st:0,hb:0,n:0};this.st=0;this.g=1;this.rpm=900;this.sh=0;this.dmg=0;this.nos=1;this.air=0;this.v=0;this.vz=0;this.slip=0;this.on=true;this.roll=0;this.drv=!!c.P;
    if(this.drv){const top=6500*Math.PI/30/(c.v/Rw),lo=6900*Math.PI/30/(15.5/Rw),n=6;this.rt=[...Array(n)].map((_,i)=>lo*(top/lo)**((i/(n-1))**.86));this.Tm=c.P*1000/(5600*Math.PI/30)/this.tc(5600)}
    ph.cars.add(this)}
  tc(n){return clamp(1.02-((n-4500)/5600)**2*.85,.1,1.02)}
  /* the floor of the car ignores the ground while the wheels carry it, so that crests and kerbs never snag it */
  belly(on){if(this.gc===on)return;this.gc=on;for(const k of this.cols)k.setCollisionGroups(grp(G_CAR,on?0xffff:0xffff&~G_GND))}
  dyn(v,w){this.b.setBodyType(R.RigidBodyType.Dynamic,true);this.b.enableCcd(true);this.b.setLinvel(v,true);this.b.setAngvel(w||{x:0,y:0,z:0},true)}
  hit(J,p,n,q){/* a blow against another car takes the foot off the pedal for a moment */if(this.drv&&!this.plane&&q&&q.car&&J>this.M*.8)this.daze=Math.max(this.daze||0,clamp(J/this.M*.16,.35,1));if(q&&(q.t==='fix'||q.car)&&J>this.M*2)this.bump=clamp(.4+J/this.M*.05,.5,1.4);if(this.plane&&J>this.M*.6)this.jolt=.5;if(this.ph.onHit)this.ph.onHit(this,J,p,n,q)}
  step(dt,ph){
    const b=this.b;if(!b.isDynamic())return;const t=b.translation(),q=b.rotation(),v=b.linvel(),w=b.angvel(),m=this.M,c=this.c,I=this.in,map=ph.m;rot(q,0,1,0,up);rot(q,0,0,-1,fw);rot(q,1,0,0,rt);rot(q,0,this.cy,this.cz,com);
    const vf=v.x*fw.x+v.y*fw.y+v.z*fw.z,vs=v.x*rt.x+v.y*rt.y+v.z*rt.z,sp=Math.hypot(v.x,v.y,v.z);this.v=sp;this.vz=vf;this.up=up.y;let Fx=0,Fy=0,Fz=0,Tx=0,Ty=0,Tz=0;
    const add=(fx,fy,fz,rx,ry,rz)=>{Fx+=fx;Fy+=fy;Fz+=fz;Tx+=ry*fz-rz*fy;Ty+=rz*fx-rx*fz;Tz+=rx*fy-ry*fx};
    /* steering: less lock at speed, and a hand that helps to catch a slide */
    if(this.drv){const lim=lock(c,this.wb,sp)*(I.hb&&!c.bike?1.9:1)*(1-.5*I.br*smooth(3,10,vf)),sa=vf>6?clamp(Math.atan2(vs,vf),-.6,.6):0,slide=Math.sign(sa)*Math.max(0,Math.abs(sa)-.07),tg=clamp(-I.st*lim-slide*(I.hb?.35:.75)*smooth(6,14,vf),-.7,.7);const rate=dt*7;this.st+=clamp(tg-this.st,-rate,rate)}
    /* gearbox */
    let Td=0,brk=I.br,thr=I.th,dir=1;const wd=c.dr==='a'?[1,1,1,1]:c.dr==='f'?[1,1,0,0]:[0,0,1,1],nd=c.dr==='a'?4:2;
    if(this.drv){if(I.dir===undefined){/* automatic: braking at a standstill goes backwards *//* braking ends in a stop: backwards only when the pedal is pressed anew */if(I.br<.05)this.bk=false;else if(vf>1.2)this.bk=!I.re;/* the pedal kept down for a moment (.3 s) after the stop means backwards too */this.sb=I.br>.05&&Math.abs(vf)<.5?(this.sb||0)+dt:0;if(this.sb>.3)this.bk=false;if(I.br>.05&&I.th<.05&&vf<1.2&&!this.bk)this.rev=true;else if(I.th>.05)this.rev=false;if(this.rev){thr=I.br*(c.m>5000?1:.75)*(c.bike?1-smooth(1.8,3,-vf):1-smooth(7,10.5,-vf));brk=I.th;dir=-1;if(vf>1.5){brk=1;thr=0}}else if(vf<-1.5&&I.th>.05){brk=1;thr=0}}
      else{/* the driver's own lever: the pedal always drives the way it points, after stopping first */this.rev=I.dir<0;dir=I.dir;if(this.rev)thr*=.6*(1-smooth(7,10.5,-vf));if(thr>.05&&vf*dir<-1.5){brk=1;thr=0}}
      let wa=0;this.w.forEach((k,i)=>wa+=k.o*wd[i]/nd);const rt_=this.rev?this.rt[0]:this.rt[this.g-1],n=Math.abs(wa)*rt_*30/Math.PI;this.sh-=dt;
      if(!this.rev&&this.sh<=0){const ro=g=>Math.abs(vf)/this.w[0].R*this.rt[g-1]*30/Math.PI;/* by road speed: a spinning wheel must not fool the gearbox */if(ro(this.g)>6500&&this.g<6&&thr>.1){this.g++;this.sh=c.sh||.1;this.shift=1}else if(this.g>1&&ro(this.g-1)<(thr>.7?5400:3000)){this.g--;this.sh=.07}}
      if(this.rev)this.g=1;const fr=dir?clamp(n,1150+thr*1600*(sp<6?1:0),7300):950+I.th*5400;this.rpm+=(fr-this.rpm)*Math.min(1,dt*18);const hurt=this.dmg>.985?0:1-clamp(this.dmg-.45,0,.55)*.75;
      this.nosOn=!!(I.n&&this.nos>0&&thr>.2&&dir>0);if(this.nosOn)this.nos=Math.max(0,this.nos-dt*.17/(c.nos||1));else this.nos=Math.min(1,this.nos+dt*.022);
      if(this.sh<=0&&n<7700&&this.on)Td=this.Tm*this.tc(fr)*thr*rt_*dir*hurt*(this.nosOn?1.55:1)*.92/nd*(I.hb||this.rev?1:1-.8*smooth(.07,.3,Math.abs(vf>5?Math.atan2(vs,vf):0)));if(this.daze>0){this.daze-=dt;if(!this.rev){Td=0;this.nosOn=false}}if(this.push>0&&Td*this.pd>0){Td*=(1-smooth(this.pm*.5,this.pm,vf*this.pd))*.6;this.nosOn=false}if(dir&&thr<.03&&!brk&&Math.abs(vf)>1)Td=-Math.sign(vf)*this.Tm*.09*rt_/nd;this.thr=thr;this.brk=brk}
    /* wheels */const stick=this.drv&&!c.bike,fast=smooth(12,34,sp),arm=c.bike?.72:(c.roll??.12)*(stick?1-.65*fast:1);
    /* the slope of the ground without its kerbs: those are felt by each wheel */const nh=map.surface(t.x,t.z,t.y+1.2,1).h,e=.9,ha=map.surface(t.x+e,t.z,t.y+1.2,1).h,hb=map.surface(t.x,t.z+e,t.y+1.2,1).h;let nx=nh-ha,ny=e,nz=nh-hb,nl=Math.hypot(nx,ny,nz);nx/=nl;ny/=nl;nz/=nl;let on=0,sm=0,steep=0,more=0;const wt=map.water(t.x,t.z);this.deep=wt>t.y+.35;
    for(let i=0;i<4;i++){const k=this.w[i];rot(q,k.x,k.y,k.z,A);const ax=t.x+A.x,ay=t.y+A.y,az=t.z+A.z,S=map.surface(ax,az,ay+.6),h=S.h;let len=up.y>.25?(ay-h)/up.y*ny-k.R:9;const L0=this.L0;k.on=len<L0;k.px=ax;k.pz=az;k.py=h;
      if(!k.on||up.y<.25){k.len+=(L0-k.len)*Math.min(1,dt*20);k.c=0;k.fz=0;k.sl=0;k.o+=dt*(Td*wd[i]/this.wI);k.o*=1-dt*(brk||I.hb&&!k.f?20:.4);k.a+=k.o*dt;continue}
      on++;const cp=Math.min(L0-len,L0+.12),ot=this.w[i^1],rate=(cp-k.c)/dt;k.c=cp;k.len=Math.max(len,.03);let fz=this.k*cp+clamp(rate,-3,3)*this.d*(rate>0?.8:1.15)+(cp-(ot.on?ot.c:0))*this.k*(k.f?.34:.22);if(cp>L0-.04)fz+=(cp-L0+.04)*this.k*9;fz=clamp(fz,0,m*GR*2.6);k.fz=fz;if(ny<.8)steep=1;
      /* tyre */
      const rx=A.x-com.x,rz=A.z-com.z,ry=h-t.y-com.y,sa=k.f&&this.drv?this.st:0,cs=Math.cos(sa+k.toe),sn=Math.sin(sa+k.toe);let dx=fw.x*cs-rt.x*sn,dy=fw.y*cs-rt.y*sn,dz=fw.z*cs-rt.z*sn,dn=dx*nx+dy*ny+dz*nz;dx-=nx*dn;dy-=ny*dn;dz-=nz*dn;const dl=Math.hypot(dx,dy,dz)||1;dx/=dl;dy/=dl;dz/=dl;const lx=ny*dz-nz*dy,ly=nz*dx-nx*dz,lz=nx*dy-ny*dx; // left of the wheel
      const cx=v.x+w.y*rz-w.z*ry,cy=v.y+w.z*rx-w.x*rz,cz=v.z+w.x*ry-w.y*rx,vx=cx*dx+cy*dy+cz*dz,vy=cx*lx+cy*ly+cz*lz;
      const sk=S.k;k.k=sk;let mu=MU[sk]*(c.gr||1)*(sk?(c.off||1):1)*(this.drv?HOLD:1)*(stick?1+.32*fast:1);mu*=1-ph.wet*(sk?.22:.2)-ph.snow*.38;const load=clamp(1.12-.12*fz/(m*GR/4),.7,1.1);const Fm=mu*fz*load,den=Math.max(Math.abs(vx),1.6),I_=this.wI;
      let td=Td*wd[i];/* the engine never gives a tyre more than it can hold (the handbrake is for sliding) */if(this.drv&&td&&!I.hb){const hold=(c.tc?.85:.78)*Fm*k.R,q=clamp(td,-hold,hold);more+=(td-q)/k.R;td=q}const ks=(k.o*k.R-vx)/den;if(td*Math.sign(vx||1)>0&&ks*Math.sign(td)>(c.tc||.12))td*=.35;let tb=(brk*(k.f?.62:.38)*m*GR*(this.drv?brakeOf(c)/GR*.9:1.25)*k.R*.5+ROLL[sk]*fz*k.R*(1+this.dmg));if(ks*Math.sign(vx)<-.16&&Math.abs(vx)>4)tb*=.25;if(I.hb&&!k.f)tb+=m*GR*.5*k.R;
      let o=k.o+dt/I_*td;o=Math.sign(o)*Math.max(0,Math.abs(o)-tb*dt/I_);const K=17*Fm/den;let os=(I_*o/dt+K*k.R*vx)/(I_/dt+K*k.R*k.R),fl=K*(os*k.R-vx),fs=-13.5*Fm*vy/den;const rh=Math.hypot(fl,fs)/(Fm+1e-3),sat=rh<1.5?rh-rh*rh*rh*4/27:lerp(1,.8,smooth(2,7,rh));if(rh>1e-4){fl*=sat/rh;fs*=sat/rh}k.o=clamp(o-dt/I_*fl*k.R,-400,400);k.a+=k.o*dt;k.sl=smooth(1.7,5,rh)*smooth(1.5,6,Math.hypot(k.o*k.R-vx,vy));k.sg=rh;sm=Math.max(sm,k.sl);
      add(nx*fz+lx*fs,ny*fz+ly*fs,nz*fz+lz*fs,rx,ry+this.cy*(this.drv?arm:.25),rz);add(dx*fl,dy*fl,dz*fl,rx,ry+this.cy*(c.bike?.75:this.drv?0:.1),rz)}
    this.belly(on<3||up.y<.8||steep>0);this.slip=sm;this.air=on?0:this.air+dt;this.onW=on;
    /* air, water, and a little help to stay straight */
    const da=.5*1.2*(c.cd||.7)*sp;Fx-=v.x*da;Fy-=v.y*da;Fz-=v.z*da;if(on&&c.df){const d=c.df*sp*sp;Fx-=up.x*d;Fy-=up.y*d;Fz-=up.z*d}
    if(this.deep){Fx-=v.x*m*1.6;Fz-=v.z*m*1.6;Fy-=v.y*m*2.4;Fy+=m*GR*.55}
    if(this.drv&&on>2&&!I.hb&&sp>5){const want=vf*Math.tan(this.st)/this.wb/(1+sp*sp*.0011),er=clamp(want-w.y,-1.2,1.2),sd=Math.abs(Math.atan2(vs,Math.abs(vf)));/* light while the car follows, firm once it really slides */Ty+=er*this.I.y*lerp(4.6+1.6*smooth(20,45,sp),9,smooth(.09,.26,sd))*(c.esc??1)}
    if(c.bike){ // a motorcycle: the machine stays up by itself, the lean is shown on the model
      const k=Tx*fw.x+Ty*fw.y+Tz*fw.z,wr=w.x*fw.x+w.y*fw.y+w.z*fw.z,wp=w.x*rt.x+w.y*rt.y+w.z*rt.z;this.down=Math.max(0,(this.down||0)-dt);const a=this.down?0:this.I.z*(clamp(nx*rt.x+ny*rt.y+nz*rt.z,-.7,.7)*(on?95:30)-wr*15)-k,p=on>2||this.down?0:-this.I.x*wp*4;Tx+=fw.x*a+rt.x*p;Ty+=fw.y*a+rt.y*p;Tz+=fw.z*a+rt.z*p;
      const lt=this.down?0:on?clamp(Math.atan(w.y*vf/GR*.8),-.92,.92):(this.lean||0)*.9;this.lean=(this.lean||0)+(lt-(this.lean||0))*Math.min(1,dt*9)}
    /* a car keeps to the road: what would throw it up or tip it over at speed is taken away, most of all when a wheel has left the ground */
    if(stick&&up.y>.25&&sp>4&&!this.deep&&t.y-nh<14){const g=smooth(4,14,sp),off=4-on,sy=ny>.6?-(nx*v.x+nz*v.z)/ny:0,vr=v.y-sy;if(off)Fy-=m*GR*g*(on?.3*off:1.3);if(vr>1.1)Fy-=m*Math.min((vr-1.1)/dt*.35,220)*g;
      const ax=up.y*nz-up.z*ny,ay=up.z*nx-up.x*nz,az=up.x*ny-up.y*nx,wn=w.x*nx+w.y*ny+w.z*nz,k=(on===4?6:46)*g,d=(on===4?1.5:11)*g,I=this.I.x*.8;Tx+=(ax*k-(w.x-nx*wn)*d)*I;Ty+=(ay*k-(w.y-ny*wn)*d)*I;Tz+=(az*k-(w.z-nz*wn)*d)*I}
    /* never into the road: where it rises faster than the springs can follow (at 400 km/h a gentle ramp is a blow), or the air presses the car down, the stops of the springs carry it along with the ground, and what has sunk in comes up again */
    if(!this.plane&&on>2&&up.y>.5&&ny>.8&&!this.deep){const sy=-(nx*v.x+nz*v.z)/ny,dip=nh-(c.bike?.1:.04)-t.y;if(dip>0){const wy=sy+Math.min(dip*12,3);if(v.y+Fy/m*dt<wy)Fy=(wy-v.y)*m/dt}}
    if(!on){Tx-=w.x*this.I.x*.5;Ty-=w.y*this.I.y*.5;Tz-=w.z*this.I.z*.6}
    /* what the driven tyres could not take: the other wheels help to pull away, so the car goes instead of spinning */
    if(more&&on>2&&!c.bike){const x=clamp(more*.6,-m*GR*.32,m*GR*.32);Fx+=fw.x*x;Fy+=fw.y*x;Fz+=fw.z*x}
    /* the foot brake: what the tyres leave open up to a short, firm stop is added at the centre of the car, so that nothing tips or slides */
    /* the hand brake with the wheel straight stops like the pedal, with the wheel turned it is for sliding; without gas the car slows down by itself */const bk=!this.drv?0:brk>.05?brk:I.hb&&!c.bike&&I.th<.1&&Math.abs(I.st)<.3?.7:0,cst=this.drv&&!bk&&I.th<.03&&!I.hb&&dir&&Math.abs(vf)>1.5&&!this.rev;if(cst){const x=1.7*m;Fx-=fw.x*x;Fy-=fw.y*x;Fz-=fw.z*x}
    if(this.drv&&on>1&&bk>.05&&!this.plane&&!this.down&&Math.abs(vf)>.05){const sg=Math.sign(vf),k=this.w[0].k,want=Math.min(bk*brakeAt(c,Math.abs(vf))*(k===0?1:.86)*/* the last metre is let go gently, without a jerk */lerp(.4,1,smooth(0,2.6,Math.abs(vf)))*(1-ph.wet*.1-ph.snow*.3),Math.abs(vf)/dt),has=-sg*((Fx*fw.x+Fy*fw.y+Fz*fw.z)/m-GR*fw.y),x=clamp(want-has,0,60)*m*sg;Fx-=fw.x*x;Fy-=fw.y*x;Fz-=fw.z*x}
    b.applyImpulse({x:Fx*dt,y:Fy*dt,z:Fz*dt},true);b.applyTorqueImpulse({x:Tx*dt,y:Ty*dt,z:Tz*dt},true);
    if(on>2&&sp<.35&&!thr&&(brk||I.hb||!this.drv||I.br<.05)){const a=b.linvel(),e=b.angvel();b.setLinvel({x:a.x*.8,y:a.y,z:a.z*.8},true);b.setAngvel({x:e.x,y:e.y*.8,z:e.z},true)}
  }
}
/* A light aeroplane. The nose goes where the stick points and the machine follows it: easy to fly, still has weight, stalls when slow. */
export class Plane extends Vehicle{
  constructor(ph,s,hw,hl,c,x,y,z,yaw){super(ph,s,hw,hl,c,x,y,z,yaw);this.plane=true;this.fly=0;this.in.pi=0;this.spin=0;
    const wing=R.ColliderDesc.cuboid(s.span||4.3,.09,s.span?1.1:.62).setTranslation(0,s.wing,s.wz).setDensity(0).setFriction(.3).setRestitution(.1).setCollisionGroups(grp(G_CAR,0xffff)).setActiveEvents(R.ActiveEvents.CONTACT_FORCE_EVENTS).setContactForceEventThreshold(c.m*14),k=ph.w.createCollider(wing,this.b);this.cols.push(k);ph.own.set(k.handle,{t:'car',car:this});
    this.w=[[0,s.wf],[-1.05,s.wr],[1.05,s.wr]].map(([x,z],i)=>({x,y:s.wy+.24,z,R:s.wR,f:!i,o:0,a:0,len:.24,c:0,on:false,sl:0,k:0,fz:0}))}
  belly(){}
  launch(v){rot(this.b.rotation(),0,0,-1,fw);this.b.setLinvel({x:fw.x*v,y:0,z:fw.z*v},true);this.b.setAngvel({x:0,y:0,z:0},true);this.fly=.6;this.alt=99}
  step(dt,ph){
    const b=this.b;if(!b.isDynamic())return;const t=b.translation(),q=b.rotation(),v=b.linvel(),w=b.angvel(),m=this.M,c=this.c,I=this.in,map=ph.m;rot(q,0,1,0,up);rot(q,0,0,-1,fw);rot(q,1,0,0,rt);rot(q,0,this.cy,this.cz,com);
    const vf=v.x*fw.x+v.y*fw.y+v.z*fw.z,sp=Math.hypot(v.x,v.y,v.z),dead=this.dead>0;this.v=sp;this.vz=vf;this.up=up.y;let Fx=0,Fy=0,Fz=0,Tx=0,Ty=0,Tz=0;
    const gy=map.surface(t.x,t.z,1e4).h,wt=map.water(t.x,t.z);this.alt=t.y-Math.max(gy,wt);this.deep=wt>t.y+.2;let on=0;
    /* undercarriage */
    if(this.alt<6)for(const k of this.w){rot(q,k.x,k.y,k.z,A);const ax=t.x+A.x,ay=t.y+A.y,az=t.z+A.z,S=map.surface(ax,az,ay+.6),h=S.h,L0=this.L0,len=up.y>.4?(ay-h)/up.y-k.R:9;k.k=S.k;k.px=ax;k.pz=az;k.py=h;k.on=len<L0;if(!k.on){k.len+=(L0-k.len)*Math.min(1,dt*20);k.c=0;k.o*=1-dt*.5;k.a+=k.o*dt;continue}
      on++;const cp=Math.min(L0-len,L0+.15),r_=clamp((cp-k.c)/dt,-4,4);k.c=cp;k.len=Math.max(len,.03);const K_=m*62/3,fz=clamp(K_*cp+r_*2*.7*Math.sqrt(K_*m/3)+Math.max(0,cp-L0)*K_*8,0,m*GR*3),rx=A.x-com.x,ry=h-t.y-com.y,rz=A.z-com.z,cx=v.x+w.y*rz-w.z*ry,cz=v.z+w.x*ry-w.y*rx,fl=Math.hypot(fw.x,fw.z)||1,dx=fw.x/fl,dz=fw.z/fl,vx=cx*dx+cz*dz,vy=-cx*dz+cz*dx,mx=fz*.8,fy=clamp(-vy*m*2.2,-mx,mx),br=(I.br&&vf>-.5||!I.th&&sp<2.5?.55:this.ez&&!I.th?.3:0)+(I.th?.012:.09)+(S.k?.03:0),fx=-Math.sign(vx)*Math.min(Math.abs(vx)*m*2,fz*br);
      k.o=vx/k.R;k.a+=k.o*dt;const f=[fx*dx-fy*dz,fz,fx*dz+fy*dx];Fx+=f[0];Fy+=f[1];Fz+=f[2];Tx+=ry*.3*f[2]-rz*f[1];Ty+=rz*f[0]-rx*f[2];Tz+=rx*f[1]-ry*.3*f[0]}
    else for(const k of this.w){k.on=false;k.len=this.L0}
    this.onW=on;this.air=on?0:this.air+dt;
    /* engine: it cruises by itself in the air, the pedals push it up or down */
    /* straight up out of an orchard or a narrow street: branches, posts and wires let it pass */const hv=!!(this.cmd&&this.cmd.hov);if(hv!==!!this.hv){this.hv=hv;for(const k of this.cols)k.setCollisionGroups(grp(G_CAR,hv?0xffff&~G_FIX:0xffff))}
    const C=this.cmd,want=dead?0:C?clamp(.35+(C.v-26)/70,.3,1):on&&this.alt<4?I.th:I.th?1:I.br?.12:.62;this.fly+=(want-this.fly)*Math.min(1,dt*2.2);this.nosOn=!!(I.n&&this.nos>0&&!dead);this.nos=clamp(this.nos+(this.nosOn?-dt*.15/(c.nos||1):dt*.03),0,1);
    this.rpm=900+this.fly*5600+(this.nosOn?700:0);this.thr=this.fly;this.brk=on?I.br:0;this.spin+=dt*(12+this.fly*50);
    this.jolt=Math.max(0,(this.jolt||0)-dt);
    if(C&&!dead&&!this.deep&&up.y>.1&&(C.hov||!(this.jolt>0))&&(!on||C.up)){/* easy flying (fly.js): it says how fast to turn, to climb and to fly, and the machine does just that */
      const h0=Math.hypot(v.x,v.z),yb=Math.atan2(-fw.x,-fw.z),V=clamp(sp,8,260),J=c.jet,V1=V+clamp((C.v-V)*.9,J?-34:-7,J?38:10)*dt,vy=v.y+clamp((C.c-v.y)*2.6,J?-55:-11,J?70:15)*dt,D=a=>Math.atan2(Math.sin(a),Math.cos(a));this.tw=(this.tw||0)+(C.w-(this.tw||0))*(1-Math.exp(-dt*(J?7:3.6)));
      const y=(h0>5?Math.atan2(-v.x,-v.z):yb)+this.tw*dt,h=C.hov?Math.max(0,h0-dt*12):Math.sqrt(Math.max(V1*V1-vy*vy,V1*V1*.3));b.setLinvel({x:-Math.sin(y)*h,y:vy+GR*dt,z:-Math.cos(y)*h},true);
      const bank=Math.atan2(-rt.y,up.y),pitch=Math.asin(clamp(fw.y,-1,1)),fl=Math.hypot(fw.x,fw.z)||1,hx=-fw.z/fl,hz=fw.x/fl,bT=on?0:J?clamp(-Math.atan(this.tw*V/GR)*.85,-1.25,1.25):clamp(-Math.atan(this.tw*V/GR)*.62,-.7,.7),pT=C.hov?.06:Math.atan2(vy,h)*.9+(on?.05:.02),wr=clamp((bT-bank)*(J?6:3.6),J?-5:-2.4,J?5:2.4),wp=clamp((pT-pitch)*3,-1.4,1.4),wy=this.tw+clamp(D(y-yb)*3,-1.5,1.5),k=1-Math.exp(-dt*10),e=b.angvel(),X=fw.x*wr+hx*wp,Y=fw.y*wr+wy,Z=fw.z*wr+hz*wp;b.setAngvel({x:e.x+(X-e.x)*k,y:e.y+(Y-e.y)*k,z:e.z+(Z-e.z)*k},true);this.slip=0;return}
    this.tw=0;
    const A0=c.P/(c.jet?140:22),th=m*A0*this.fly*(this.nosOn?1.7:1),dr=m*A0/(c.v*c.v)*sp*(I.br&&!I.th?2.6:1);Fx+=fw.x*th-v.x*dr;Fy+=fw.y*th-v.y*dr;Fz+=fw.z*th-v.z*dr;if(on&&I.br&&!I.th&&vf<2){Fx-=fw.x*m*1.6;Fz-=fw.z*m*1.6}
    /* wings */
    const au=dead?.25:smooth(15,27,sp)*(on&&!I.th&&(I.br||this.ez)?.2:1);Fy+=m*GR*au;const sl=2.6*au*m,px=v.x-fw.x*vf,py=v.y-fw.y*vf,pz=v.z-fw.z*vf;Fx-=px*sl;Fy-=(on?Math.min(py,0)*.5:py)*sl;Fz-=pz*sl;/* a turn trades direction, not speed */if(vf>8&&!on){const k=sl*(px*px+py*py+pz*pz)/vf*.86;Fx+=fw.x*k;Fy+=fw.y*k;Fz+=fw.z*k}const g_=m*GR*.55*fw.y*au;Fx-=fw.x*g_;Fz-=fw.z*g_;Fy-=fw.y*g_;
    if(this.deep){Fx-=v.x*m*2;Fz-=v.z*m*2;Fy-=v.y*m*2.4;Fy+=m*GR*.6}
    const ctl=smooth(12,26,sp)*(this.jolt?.15:1);let e=b.angvel();
    if(!dead&&up.y>-.2){
      const bank=Math.atan2(-rt.y,up.y),pitch=Math.asin(clamp(fw.y,-1,1)),fl=Math.hypot(fw.x,fw.z)||1,hx=-fw.z/fl,hz=fw.x/fl,ag=c.h||1;
      if(!on||sp>24&&(I.pi>.05||I.th&&sp>31)){let pT=I.pi*(I.pi>0?.62:.7);if(on||this.alt<16&&I.th&&I.pi>-.05)pT=Math.max(pT,.16);if(this.alt>620)pT=Math.min(pT,(700-this.alt)/250);if(sp<25)pT=Math.min(pT,-.4*(1-sp/25));if(!on&&this.alt<9&&I.pi>-.3)pT=Math.max(pT,I.br?-.03:.0);
        const bT=clamp(I.st*1.08*ag,-1.25,1.25),wr=clamp((bT-bank)*3.4,-2.8,2.8)*ag,wp=clamp((pT-pitch)*2.6,-1.4,1.4),wy=-GR*Math.tan(clamp(bank,-1.2,1.2))/Math.max(sp,20)*2*(c.jet?clamp(sp/40,1,4):1),k=1-Math.exp(-dt*9*ctl);
        const X=fw.x*wr+hx*wp,Y=fw.y*wr+wy,Z=fw.z*wr+hz*wp;b.setAngvel({x:e.x+(X-e.x)*k,y:e.y+(Y-e.y)*k,z:e.z+(Z-e.z)*k},true)}
      else if(on){const wy=-I.st*clamp(vf,-6,10)/10*1.3;Ty+=(wy-w.y)*this.I.y*7;Tx-=w.x*this.I.x*2;Tz-=w.z*this.I.z*2}}
    b.applyImpulse({x:Fx*dt,y:Fy*dt,z:Fz*dt},true);b.applyTorqueImpulse({x:Tx*dt,y:Ty*dt,z:Tz*dt},true);this.slip=0;
    if(on>1&&sp<.4&&!I.th&&!I.br){const a=b.linvel();b.setLinvel({x:a.x*.85,y:a.y,z:a.z*.85},true)}
  }
}

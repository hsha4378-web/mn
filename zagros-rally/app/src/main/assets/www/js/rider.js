// One person and one vehicle: opening the door, sitting down, holding the wheel, riding, getting out again.
// The same timeline moves the player and everybody else.
import {T,clamp,lerp,smooth} from './gfx.js';
import {BN} from './people.js';
import {seatsOf} from './cars.js';
const V=new T.Vector3(),V2=new T.Vector3(),Q=new T.Quaternion(),Q2=new T.Quaternion(),QY=new T.Quaternion().setFromAxisAngle(new T.Vector3(0,1,0),Math.PI),UP=new T.Vector3(0,1,0),M=new T.Matrix4(),M2=new T.Matrix4(),A0=new T.Quaternion(),A1=new T.Quaternion(),PI=Math.PI;
const ease=t=>{t=clamp(t,0,1);return t*t*(3-2*t)},ang=a=>Math.atan2(Math.sin(a),Math.cos(a));
/* where things are on each vehicle, metres in its own frame (front −z, left −x) */
export function spots(car){
  if(car.sp)return car.sp;const u=car.g.userData,s=u.s;
  if(car.type==='moto')return car.sp={k:'moto',hip:[0,.965,.2],rec:-.52,stand:[-.62,.18],step:[-.42,.2],yaw:-PI/2,peg:[.235,.42,.2],grip:[.325,1.035,-.375],sc:1};
  if(car.type==='trike')return car.sp={k:'moto',tri:1,dz:-.4,hip:[0,.965,-.2],rec:-.4,stand:[-.75,-.22],step:[-.5,-.2],yaw:-PI/2,peg:[.25,.42,-.2],grip:[.325,1.035,-.775],sc:1};
  if(car.type==='tractor')return car.sp={k:'car',nd:1,hip:[0,1.17,.62],rec:.02,stand:[-1.45,.05],step:[-1.05,.1],yaw:-PI/2,w:1,z0:-.4,len:.6,hy:1.3,hx:-.8,wheel:[0,1.5,.16],tilt:.6,R:.2,gas:[.2,.95,-.05],rest:[-.2,.95,-.05],climb:1,sc:.98};
  if(car.type==='jet')return car.sp={k:'plane',hip:[0,1.45,-2.2],rec:.25,stand:[-1.35,-2.2],step:[-.8,-2.2],yaw:-PI/2,climb:1,sc:.96};
  if(car.type==='plane')return car.sp={k:'plane',hip:[-.27,1.2,-.1],rec:.2,stand:[-1.25,.35],step:[-.8,.1],yaw:-PI/2,sc:.96};
  const L=car.L,D=car.u.uDr.value,truck=!!s.truck,w=truck?1.2:u.w((D.x+D.y)/2),by=truck?1.75:s.cab.y-.09;
  return car.sp={k:'car',hip:[L.x,L.y,L.z],rec:L.rec-.18,stand:[-w-.46,D.y+.1],step:[-w-.3,lerp(D.x,D.y,.78)],yaw:-PI/2,w,z0:D.x,len:D.y-D.x,hy:by,hx:car.hx,wheel:[L.x,L.wy,L.wz],tilt:L.tilt,R:L.wr,gas:[L.x+.17,L.fl+.115,L.z-.75],rest:[L.x-.13,L.fl+.105,L.z-.72],climb:truck?1:0,sc:L.sc}}
/* the places of those who ride along, in the same words as the driver's */
export function places(car){if(car.pl)return car.pl;const T_=car.type,hw=car.g.userData.hw,L=T_==='moto'?[[0,1.03,.56,-.22]]:T_==='plane'?[[.27,1.2,-.1,.2]]:car.L?seatsOf(T_,car.L):[];
  return car.pl=L.map(([x,y,z,rec],i)=>{const q=x<0||T_==='moto'?-1:1,b=T_==='moto';return{k:'pas',b,hid:T_==='plane',hip:[x,y,z],rec:b?rec:rec-.18,stand:[q*(hw+.55),z],step:[q*(hw+.12),z],side:q,fl:b?0:car.L?car.L.fl:0,fz:i||b?-.44:-.66,sc:.97,climb:car.L&&car.L.fl>1?1:0}})}
/* hand frame: fingers point along f, the palm looks along p */
const f0=V.clone().set(.43,-.47,.77).normalize(),hB=q=>{const f=new T.Vector3(.43*q,-.47,.77).normalize(),p=new T.Vector3(-.62*q,-.78,-.13);p.addScaledVector(f,-p.dot(f)).normalize();return new T.Quaternion().setFromRotationMatrix(new T.Matrix4().makeBasis(f,p,new T.Vector3().crossVectors(f,p))).invert()},HL=hB(1),HR=hB(-1);
const fv=new T.Vector3(),pv=new T.Vector3(),cv=new T.Vector3(),hq=new T.Quaternion();
export class Rider{
  constructor(P,p){this.P=P;this.p=p;this.st='foot';this.sw=0;this.car=null;this.t=0;this.rot=0;this.stop=0;this.fp=new T.Vector3();this.fq=new T.Quaternion();
    const k=b=>({b,p:[0,0,0],d:[0,0,0],w:0,q:null,h:[0,0,0,1],c:0,g:0});this.L=k(7);this.R=k(11);this.F=k(14);this.G=k(18);p.ik=[this.L,this.R,this.F,this.G];p.mod=(p,A,R)=>this.mod(A,R);p.after=(p,P)=>this.after(P)}
  get sp(){return this.seat||spots(this.car)}
  /* the helmet follows the head */
  after(P){const h=this.car&&!this.seat&&this.car.helmet;if(!h)return;const on=this.sw>.5&&this.p.vis;h.visible=on&&!this.p.nohead;if(!on)return;const g=P.gq,x=P.gp;M.compose(V.set(x[15],x[16],x[17]),Q.set(g[20],g[21],g[22],g[23]),V2.set(1,1,1));h.parent.updateWorldMatrix(true,false);h.matrix.copy(M2.copy(h.parent.matrixWorld).invert()).multiply(M);h.matrixWorldNeedsUpdate=true}
  frame(){const c=this.car,o=c.o;this.fp.copy(o.position);this.fq.copy(o.quaternion);if(c.tilt){Q.copy(c.tilt.quaternion);this.fq.multiply(Q)}}
  W(x,y,z,o){V.set(x,y,z).applyQuaternion(this.fq).add(this.fp);o[0]=V.x;o[1]=V.y;o[2]=V.z;return o}
  D(x,y,z,o){V.set(x,y,z).applyQuaternion(this.fq);o[0]=V.x;o[1]=V.y;o[2]=V.z;return o}
  /* turn a hand: directions in the vehicle's frame */
  hand(k,f,p){fv.set(...f).applyQuaternion(this.fq).normalize();pv.set(...p).applyQuaternion(this.fq);pv.addScaledVector(fv,-pv.dot(fv)).normalize();cv.crossVectors(fv,pv);hq.setFromRotationMatrix(M.makeBasis(fv,pv,cv)).multiply(k===this.L?HL:HR);k.h[0]=hq.x;k.h[1]=hq.y;k.h[2]=hq.z;k.h[3]=hq.w;k.q=k.h}
  /* the pose of the whole body between standing (0) and sitting (1) */
  mod(A,R){const p=this.p,w=this.sw;for(const[k,b,q]of[[this.L,22,1],[this.R,23,-1]]){k.c+=(k.g-k.c)*.22;if(k.c>.01){const a=k.c*.72,s=Math.sin(a);tc[0]=.66*s;tc[1]=-.42*q*s;tc[2]=-.63*q*s;tc[3]=Math.cos(a);A.set(tc,b*4)}}if(!this.car||w<=0&&this.st==='foot'){p.q=p.lie||null;return}const s=this.sp,J=p.t.J,lg=p.t.leg;
    Q.setFromAxisAngle(UP,p.yaw);V.set(J[0]+R[0]*lg,J[1]+R[1]*lg,J[2]+R[2]*lg).applyQuaternion(Q);V.x+=p.x;V.y+=p.y;V.z+=p.z;/* pelvis when standing */
    V2.set(s.hip[0],s.hip[1],s.hip[2]).applyQuaternion(this.fq).add(this.fp);const up=Math.sin(PI*w)*(s.k==='moto'?.22:s.climb?.25:.03),k=s.climb?ease(w*1.5-.5):w,ky=s.climb?ease(w*1.6):w;V.set(lerp(V.x,V2.x,k),lerp(V.y,V2.y,ky)+up,lerp(V.z,V2.z,k));
    Q2.copy(this.fq).multiply(QY);Q.slerp(Q2,w);p.q=p.q_||(p.q_=[0,0,0,1]);p.q[0]=Q.x;p.q[1]=Q.y;p.q[2]=Q.z;p.q[3]=Q.w;
    V.x-=p.x;V.y-=p.y;V.z-=p.z;V.multiplyScalar(1/p.sc).applyQuaternion(Q2.copy(Q).invert());R[0]=(V.x-J[0])/lg;R[1]=(V.y-J[1])/lg;R[2]=(V.z-J[2])/lg;
    /* pelvis leans back into the seat, the spine follows, the head stays level; ducking under the roof on the way in */
    const rx=(b,a)=>{const h=a/2,s_=Math.sin(h),c=Math.cos(h),i=b*4,x=A[i],y=A[i+1],z=A[i+2],v=A[i+3];A[i]=c*x+s_*v;A[i+1]=c*y-s_*z;A[i+2]=c*z+s_*y;A[i+3]=c*v-s_*x};
    const rz=(b,a)=>{const h=a/2,s_=Math.sin(h),c=Math.cos(h),i=b*4,x=A[i],y=A[i+1],z=A[i+2],v=A[i+3];A[i]=c*x-s_*y;A[i+1]=c*y+s_*x;A[i+2]=c*z+s_*v;A[i+3]=c*v-s_*z};
    const dk=Math.sin(PI*w)*(s.k==='car'?.5:.1);rx(0,-s.rec*w);for(const b of[1,2,3])rx(b,(s.k==='moto'?.1:.03)*w+dk*.36);const lk=(s.rec-(s.k==='moto'?.36:.06))*w;rx(4,lk*.45-dk*.3);rx(5,lk*.45-dk*.3);const sw=clamp(this.sway||0,-1,1)*w;rz(1,sw*.05);rz(3,sw*.05);rz(4,-sw*.05)}
  /* targets for hands and feet */
  wheel(k,q,w){const s=this.sp,rc=clamp(this.rot,-1.35,1.35)*.85,a=q<0?PI-.12+rc:.12+rc,ca=Math.cos(a),sa=Math.sin(a),ct=Math.cos(s.tilt),st=Math.sin(s.tilt),R=s.R,[X,Y,Z]=s.wheel;
    const x=X+ca*(R+.028),y=Y+sa*ct*(R+.01)+st*.03-.012,z=Z-sa*st*(R+.01)+ct*.03;this.put(k,x,y,z,w);this.D(q*.55,-1,.15,k.d);if(w>.3){this.hand(k,[-ca*.2,.36,-.9],[-ca,-sa*ct*.6-.2,-.2]);k.g=w}}
  put(k,x,y,z,w){this.W(x,y,z,V3);const u=k.w<=0?1:clamp(w/(k.w+w+1e-6),0,1);if(k.n){for(let i=0;i<3;i++)k.p[i]=lerp(k.p[i],V3[i],w/(k.n+w))}else for(let i=0;i<3;i++)k.p[i]=V3[i];k.n=(k.n||0)+w;k.w=Math.min(1,k.n)}
  clear(){for(const k of[this.L,this.R,this.F,this.G]){k.n=0;k.w=0;k.q=null;k.g=0}}
  /* the outside handle, or the inner pull, while the door swings */
  handle(k,q,open,inner,w){const s=this.sp;if(s.nd)return;const l=s.len-(inner?.2:.13),a=-1.12*open,c=Math.cos(a),d=Math.sin(a),i=inner?.2:-.07,x=s.hx+l*d+i*c,z=s.z0+l*c-i*d;this.put(k,x,s.hy-(inner?.1:.02),z,w);this.D(-.4,-1,.5,k.d);if(inner){if(w>.25)this.hand(k,[-d*.95-c*.12,-.2,-c*.95+d*.12],[-c,-.25,d])/* fingers along the door, palm against it */}else if(w>.5)this.hand(k,[.85,.1,-.35],[.2,-.9,.1]);k.g=w*.8}
  feet(w1,w2){const s=this.sp,b=this.brk||0;if(w1>0){this.put(this.G,lerp(s.gas[0],s.gas[0]-.13,b),s.gas[1]+(b?.0:-.012*(this.thr||0)),s.gas[2]-(this.thr||0)*.02,w1);this.D(.12,1,-.55,this.G.d);this.sole(this.G,.62)}if(w2>0){this.put(this.F,...s.rest,w2);this.D(-.2,1,-.55,this.F.d);this.sole(this.F,.5)}}
  sole(k,a){Q.copy(this.fq).multiply(QY).multiply(Q2.setFromAxisAngle(V.set(1,0,0),-a));k.h[0]=Q.x;k.h[1]=Q.y;k.h[2]=Q.z;k.h[3]=Q.w;k.q=k.h}
  /* sit at once, without the way in */
  sit(car,seat=null){this.car=car;this.seat=seat;this.st='drive';this.sw=1;this.t=9;this.P.play(this.p,'sit',0,{t:0});this.p.sc=this.sp.sc;if(!seat&&car.door)car.door(0);this.p.hy=this.p.hp=0}
  /* into a place beside or behind the driver, from where he stands */
  board(car,seat,done,snd){this.enter(car,done,snd);this.seat=seat;this.frame();V.set(this.p.x,this.p.y,this.p.z).sub(this.fp).applyQuaternion(Q.copy(this.fq).invert());this.from=[V.x,V.z];this.y0=this.p.yaw}
  enter(car,done,snd){this.car=car;this.seat=null;this.st='in';this.t=0;this.done=done;this.snd=snd||(()=>{});this.sw=0;this.v0=null;this.p.v=0}
  leave(done,snd){this.st='out';this.t=0;this.done=done;this.snd=snd||(()=>{});this.v0=null}
  stand(){this.p.vis=true;if(this.car&&!this.seat&&this.car.helmet)this.car.helmet.visible=false;this.clear();this.seat=null;this.sw=0;this.st='foot';this.car=null;this.p.q=null;this.p.sc=1;this.p.hy=0;this.p.lean=0}
  /* where the timeline wants the feet to be, on the ground beside the vehicle */
  spot(a,o){this.W(a[0],0,a[1],o);return o}
  update(dt){
    const p=this.p,c=this.car;if(!c)return;this.frame();const s=this.sp,t=this.t+=dt;this.clear();
    rotv.set(0,0,-1).applyQuaternion(this.fq);const cy=Math.atan2(rotv.x,rotv.z)/* people look along +z */;
    const at=(a,b,m)=>{this.spot(a,S1);this.spot(b,S2);p.x=lerp(S1[0],S2[0],m);p.z=lerp(S1[2],S2[2],m);if(this.gy)p.y=this.gy(p.x,p.z,p.y)},ev=(x,n)=>{if(t>=x&&t-dt<x)this.snd(n)};
    p.vis=!((s.k==='plane'||s.hid)&&this.st==='drive');if(this.st==='drive'){this.sw=1;p.x=this.fp.x;p.y=this.fp.y;p.z=this.fp.z;this.ride(1);return}
    if(s.k==='pas'){const i=this.st==='in';if(i){at(this.from,s.step,ease(t/.5));this.sw=ease((t-.34)/.56);p.yaw=this.y0+ang(cy-this.y0)*ease(t/.6);if(t-dt<.34&&t>=.34)this.P.play(p,'sit',.45,{t:0});ev(.2,'open');ev(.85,'close')}else{this.sw=1-ease(t/.6);at(s.step,s.stand,ease((t-.3)/.45));p.yaw=cy;if(t-dt<.12&&t>=.12)this.P.play(p,'idle',.5);ev(.05,'open');ev(.7,'close')}
      p.sc=lerp(1,s.sc,this.sw);this.lap(i?smooth(.5,.9,t):1-smooth(0,.35,t));if(t>.95){if(i)this.st='drive';const d=this.done;this.done=null;if(!i)this.stand();d&&d()}return}
    if(s.k==='car'){
      if(this.st==='in'){const op=ease((t-.32)/.5),cl=ease((t-1.86)/.36);c.door(op*(1-cl));const m=ease((t-.78)/.34);at(s.stand,s.step,m);p.yaw=cy-PI/2+m*.75+ease((t-1)/.4)*.6;this.sw=ease((t-1.02)/(s.climb?.95:.78));p.hy=.35*(1-m);
        if(t-dt<.95&&t>=.95)this.P.play(p,'sit',.5,{t:0});p.sc=lerp(1,s.sc,this.sw);
        const w1=smooth(0,.26,t)*(1-smooth(.74,.98,t)),w2=smooth(1.6,1.84,t)*(1-smooth(2.24,2.4,t)),w3=smooth(2.3,2.6,t);if(w1>0)this.handle(this.L,-1,op,false,w1);if(w2>0)this.handle(this.L,-1,op*(1-cl),true,w2);if(w3>0)this.wheel(this.L,-1,w3);const w4=smooth(1.5,1.95,t);if(w4>0)this.wheel(this.R,1,w4);this.feet(smooth(1.2,1.6,t),smooth(1.5,1.95,t));
        if(!s.nd){ev(.32,'open');ev(2.2,'close')}else ev(.9,'step');if(t>2.62){this.st='drive';this.done&&this.done()}}
      else if(this.st==='out'){const op=ease((t-.12)/.42),cl=ease((t-1.62)/.36);c.door(op*(1-cl));this.sw=1-ease((t-.42)/.74);const m=ease((t-1.02)/.42);at(s.step,s.stand,m);p.yaw=cy-lerp(PI/2-.35,PI*.62,ease((t-.5)/.6))+m*.9;if(this.sw>.35)this.rot*=1-dt*4;if(t-dt<.5&&t>=.5)this.P.play(p,'idle',.55);p.sc=lerp(1,s.sc,this.sw);p.hy=.4*smooth(0,.3,t)*(1-smooth(.8,1.2,t));
        const w1=smooth(0,.18,t)*(1-smooth(.5,.72,t)),w2=smooth(1.32,1.6,t)*(1-smooth(1.96,2.15,t));this.wheel(this.R,1,1-smooth(.2,.55,t));if(w1<.05&&t<.2)this.wheel(this.L,-1,1);if(w1>0)this.handle(this.L,-1,op,true,w1);if(w2>0)this.handle(this.L,-1,op*(1-cl),false,w2);this.feet(1-smooth(.75,1.05,t),1-smooth(.42,.75,t));
        if(!s.nd){ev(.12,'open');ev(1.96,'close')}else ev(.9,'step');if(t>2.05){c.door(0);const d=this.done;this.stand();d&&d()}}}
    else if(s.k==='moto'){const e=this.st==='in'?ease(t/.85):1-ease(t/.8);this.sw=this.st==='in'?ease((t-.12)/.75):1-ease((t-.05)/.75);at(s.stand,s.step,e);p.yaw=cy;const a=Math.sin(PI*clamp(e,0,1));if(t-dt<.05)this.P.play(p,this.st==='in'?'sit':'idle',.6,{t:0});
      this.put(this.G,lerp(-.7,s.peg[0],e),lerp(.09,s.peg[1],e)+a*.95,lerp(.35+(s.dz||0),s.peg[2],e)+a*.5,smooth(0,.12,t)*(this.st==='in'?1:1-smooth(.7,.8,t)));this.D(.6,1,-.6,this.G.d);this.grips(this.st==='in'?smooth(.0,.35,t):1-smooth(.4,.75,t));this.put(this.F,-.34,.09,.12+(s.dz||0),this.st==='in'?smooth(.3,.7,t):1-smooth(.5,.8,t));this.D(-.4,1,-.6,this.F.d);
      ev(.1,'step');if(t>.9){if(this.st==='in'){this.st='drive';this.done&&this.done()}else{const d=this.done;this.stand();d&&d()}}}
    else{const e=this.st==='in'?ease(t/1):1-ease(t/1);this.sw=e;at(s.stand,s.step,e);p.yaw=cy-PI/2*(1-e);if(t-dt<.05)this.P.play(p,this.st==='in'?'sit':'idle',.7,{t:0});ev(.1,'open');ev(.95,'close');if(t>1.05){if(this.st==='in'){this.st='drive';this.done&&this.done()}else{const d=this.done;this.stand();d&&d()}}}
  }
  grips(w){if(w<=0)return;const g=this.sp.grip,t=this.steer||0;for(const[k,q]of[[this.L,-1],[this.R,1]]){this.put(k,q*(g[0]+.015),g[1]+.05,g[2]+.085+q*t*.05,w);this.D(q*.9,-.55,.35,k.d);if(w>.4)this.hand(k,[-q*.12,-.12,-1],[0,-1,.15]);k.g=w}}
  /* hands and feet while driving */
  /* riding along: hands on the knees, or on the one in front */
  lap(w){if(w<=0)return;const s=this.sp,[x,y,z]=s.hip;for(const[k,f,q]of[[this.L,this.F,-1],[this.R,this.G,1]]){this.put(k,x+q*(s.b?.17:.15),y+(s.b?.13:.17),z-(s.b?.3:.33),w);this.D(q*.8,-.6,.4,k.d);if(w>.3)this.hand(k,[-q*.3,-.25,-1],s.b?[-q,-.2,0]:[0,-1,.1]);k.g=s.b?w*.5:w*.15;this.put(f,x+q*(s.b?.22:.12),s.b?.47:s.fl+.105,z+(s.b?-.1:s.fz),w);this.D(q*.15,1,-.6,f.d);this.sole(f,.08)}}
  ride(w){const s=this.sp,p=this.p;if(s.k==='pas')this.lap(w);else if(s.k==='car'){this.wheel(this.L,-1,w);this.wheel(this.R,1,w);this.feet(w,w);p.hy+=(clamp(this.rot*.16,-.4,.4)-p.hy)*.12;p.hp=0}
    else if(s.k==='moto'){this.grips(w);const f=this.stop=lerp(this.stop,this.slow&&!s.tri?1:0,.12),g=s.peg;this.put(this.G,...g,w);this.D(.35,1,-.7,this.G.d);this.sole(this.G,.05);const G2=s.peg2||g;this.put(this.F,lerp(-g[0],-.4,f),lerp(G2[1],.09,f),lerp(G2[2],-.02,f),w);this.D(-.35,1,-.7,this.F.d);if(f<.5)this.sole(this.F,.05);p.hy+=((this.steer||0)*.3-p.hy)*.12}}
  /* eyes, for the view from inside */
  eye(o){const s=this.sp,r=s.k==='moto'?-.42:s.rec*.55,c=this.car.type,lo=c==='gt'||c==='hyper'?1:c==='coupe'?.6:0;/* under a low roof one leans forward a little to see out */this.W(s.hip[0],s.hip[1]+Math.cos(r)*.69-.07*lo,s.hip[2]+Math.sin(r)*.69-.13-.12*lo,o);return o}
}
const tc=[0,0,0,1],V3=[0,0,0],S1=[0,0,0],S2=[0,0,0],rotv=new T.Vector3();

// People on foot: what they stand on and bump into, walking, running, jumping, climbing over walls, being knocked down.
import {clamp,lerp,smooth} from './gfx.js';
export const RAD=.27,TALL=1.7,STEP=.44;const GRAV=13.5,CELL=6;
const ang=a=>Math.atan2(Math.sin(a),Math.cos(a)),ease=t=>{t=clamp(t,0,1);return t*t*(3-2*t)},key=(i,j)=>(i+4096)*8192+j+4096;
/* Solid things are upright boxes [x,z,half x,half z,c,s,bottom,top]; c = 2 means round. The tiles bring them, cars add their own. */
export class Feet{
  constructor(w){this.w=w;this.q=new Float64Array(8*260);this.n=0;this.cars=[];this.k=0;this.nx=this.nz=0}
  grid(o){if(o.fg)return o.fg;const F=o.r.fs,g=o.fg=new Map();for(let i=0;i<F.length;i+=8){const c=F[i+4],s=F[i+5],rd=c>1.5,a=(rd?F[i+2]:Math.abs(c)*F[i+2]+Math.abs(s)*F[i+3])+1.6,b=(rd?F[i+2]:Math.abs(s)*F[i+2]+Math.abs(c)*F[i+3])+1.6,x0=Math.floor((F[i]-a)/CELL),x1=Math.floor((F[i]+a)/CELL),z0=Math.floor((F[i+1]-b)/CELL),z1=Math.floor((F[i+1]+b)/CELL);for(let z=z0;z<=z1;z++)for(let x=x0;x<=x1;x++){const k=key(x,z),l=g.get(k);l?l.push(i):g.set(k,[i])}}return g}
  /* gather everything within a step or two of a point */
  at(x,z){const q=this.q;let n=0;const k=key(Math.floor(x/CELL),Math.floor(z/CELL));for(const o of this.w.tiles.values()){const r=o.r;if(!r.fs||x<r.X-34||z<r.Z-34||x>r.X+290||z>r.Z+290)continue;const l=this.grid(o).get(k),F=r.fs;if(l)for(const i of l){if(n>=250)break;q.set(F.subarray(i,i+8),n*8);n++}}
    for(const c of this.cars){if(Math.abs(c[0]-x)>7||Math.abs(c[1]-z)>7||n>=258)continue;q.set(c,n*8);n++}this.n=n}
  in(i,x,z,m){const q=this.q,dx=x-q[i],dz=z-q[i+1],c=q[i+4],s=q[i+5];if(c>1.5)return Math.hypot(dx,dz)<q[i+2]+m;return Math.abs(c*dx-s*dz)<q[i+2]+m&&Math.abs(s*dx+c*dz)<q[i+3]+m}
  /* is there room for a car on this spot? (its box against everything solid that is higher than a kerb) */
  room(x,z,yaw,hw,hl,y){const c=Math.cos(yaw),s=Math.sin(yaw),q=this.q;for(const e of[-.9,0,.9]){this.at(x+s*e*hl,z+c*e*hl);for(let k=0;k<this.n;k++){const i=k*8;if(q[i+7]<y+.13||q[i+6]>y+1.6)continue;const dx=q[i]-x,dz=q[i+1]-z,u=c*dx-s*dz,v=s*dx+c*dz;
      if(q[i+4]>1.5){if(Math.hypot(u-clamp(u,-hw,hw),v-clamp(v,-hl,hl))<q[i+2])return false;continue}
      const C=q[i+4],S=q[i+5],a=Math.abs(c*C+s*S),b=Math.abs(c*S-s*C),X=q[i+2],Z=q[i+3];if(Math.abs(u)<hw+a*X+b*Z&&Math.abs(v)<hl+b*X+a*Z&&Math.abs(C*dx-S*dz)<X+a*hw+b*hl&&Math.abs(S*dx+C*dz)<Z+b*hw+a*hl)return false}}return true}
  /* highest thing under a point that can be stood on */
  floor(x,z,y,up=STEP){let h=this.w.m.foot(x,z,y+1);const q=this.q;for(let k=0;k<this.n;k++){const i=k*8;if(q[i+7]<=y+up&&q[i+7]>h&&this.in(i,x,z,.1))h=q[i+7]}return h}
  /* lowest thing above the head */
  roof(x,z,y){let h=1e9;const q=this.q;for(let k=0;k<this.n;k++){const i=k*8;if(q[i+6]>y+1&&q[i+6]<h&&this.in(i,x,z,.1))h=q[i+6]}return h}
  /* top of whatever is stacked in the way at a point */
  top(x,z,y,m=0){let t=y+STEP,go=true;const q=this.q;while(go){go=false;for(let k=0;k<this.n;k++){const i=k*8;if(q[i+6]<t+.25&&q[i+7]>t+.001&&this.in(i,x,z,m)){t=q[i+7];go=true}}}return t}
  /* how far a line runs before it meets something solid */
  ray(x,y,z,dx,dy,dz,L){let t=L;for(let e=0;e<2;e++){this.at(x+dx*L*e,z+dz*L*e);const q=this.q;for(let k=0;k<this.n;k++){const i=k*8,rd=q[i+4]>1.5,c=rd?1:q[i+4],s=rd?0:q[i+5],X=q[i+2]*(rd?.8:1)+.06,Z=(rd?q[i+2]*.8:q[i+3])+.06,ox=x-q[i],oz=z-q[i+1],u=c*ox-s*oz,v=s*ox+c*oz,du=c*dx-s*dz,dv=s*dx+c*dz;if(rd&&q[i+2]<.3)continue;let a=0,b=t;const sl=(p,d,lo,hi)=>{if(Math.abs(d)<1e-6){if(p<lo||p>hi)b=-1;return}let m=(lo-p)/d,n=(hi-p)/d;if(m>n){const w=m;m=n;n=w}if(m>a)a=m;if(n<b)b=n};sl(u,du,-X,X);if(b<a)continue;sl(v,dv,-Z,Z);if(b<a)continue;sl(y,dy,q[i+6]-.06,q[i+7]+.06);if(b<a)continue;if(a<t)t=a}}return t}
  /* slide out of walls; true when something was touched */
  push(o,y,up=STEP,r=RAD,tall=TALL){let hit=false;const q=this.q;for(let it=0;it<4;it++){let any=false;for(let k=0;k<this.n;k++){const i=k*8;if(q[i+7]<=y+up||q[i+6]>=y+tall)continue;const dx=o.x-q[i],dz=o.z-q[i+1],c=q[i+4],s=q[i+5];let nx,nz,p;
      if(c>1.5){const d=Math.hypot(dx,dz)||1e-6;p=q[i+2]+r-d;if(p<=0)continue;nx=dx/d;nz=dz/d}
      else{const u=c*dx-s*dz,v=s*dx+c*dz,X=q[i+2],Z=q[i+3],eu=u-clamp(u,-X,X),ev=v-clamp(v,-Z,Z),d=Math.hypot(eu,ev);if(d>=r)continue;let nu,nv;if(d>1e-6){nu=eu/d;nv=ev/d;p=r-d}else if(X-Math.abs(u)<Z-Math.abs(v)){nu=u<0?-1:1;nv=0;p=X-Math.abs(u)+r}else{nu=0;nv=v<0?-1:1;p=Z-Math.abs(v)+r}nx=c*nu+s*nv;nz=-s*nu+c*nv}
      o.x+=nx*p;o.z+=nz*p;this.nx=nx;this.nz=nz;hit=any=true}if(!any)break}return hit}
}
/* a car as two boxes: the body, and the cabin on top of it */
export function carBoxes(x,y,z,yaw,hw,hl,s){const c=Math.cos(yaw),n=Math.sin(yaw);if(s.truck)return[[x,z,hw,hl,c,n,y+.5,y+3.3]];if(s.bike)return[[x,z,.3,1,c,n,y+.1,y+.95]];if(s.wing)return[[x,z,.6,3.4,c,n,y+.7,y+1.75],[x+n*s.wz,z+c*s.wz,4.4,.6,c,n,y+2.1,y+2.3],[x+c*1.05+n*s.wr,z-n*1.05+c*s.wr,.2,.5,c,n,y,y+.62],[x-c*1.05+n*s.wr,z+n*1.05+c*s.wr,.2,.5,c,n,y,y+.62],[x+n*s.wf,z+c*s.wf,.18,.45,c,n,y,y+.8]];const C=s.cab,m=(C.z0+.5+C.z1-.3)/2,l=(C.z1-.3-C.z0-.5)/2;return[[x,z,hw-.04,hl-.05,c,n,y+.25,y+s.top[3][1]-.02],[x+n*m,z+c*m,hw-.22,l,c,n,y+.5,y+Math.max(...C.roof.map(q=>q[1]))]]}

export class Walker{
  constructor(P,p,rd,F){this.P=P;this.p=p;this.stn=0;this.rd=rd;this.F=F;this.x=this.y=this.z=this.yaw=0;this.v=0;this.vx=this.vz=this.vy=0;this.air=0;this.st='foot';this.t=0;this.sy=0;this.snd=()=>{};this.turn=0;this.dead=this.weak=false;this.hurt=()=>{};this.ph0=0;this.o={x:0,z:0}}
  put(x,y,z,yaw){this.stn=0;this.x=x;this.z=z;this.yaw=yaw;this.v=this.vy=this.vx=this.vz=this.sy=this.air=0;this.st='foot';this.F.at(x,z);this.y=Math.max(y,this.F.floor(x,z,y,.6));this.P.play(this.p,'idle',0);this.show(0)}
  /* take over from where the body stands now */
  here(){const p=this.p;this.x=p.x;this.y=p.y;this.z=p.z;this.yaw=ang(p.yaw);this.v=this.vx=this.vz=this.vy=this.air=this.sy=0;this.st='foot';this.F.at(p.x,p.z)}
  show(dt){const p=this.p;this.sy*=Math.exp(-dt*13);if(this.fast)this.low(dt);p.x=this.x;p.y=this.y+this.sy;p.z=this.z;p.yaw=this.yaw;p.q=null}
  /* 0 standing, 1 crouching, 2 lying: the body follows; without a weapon the arms pull him along the ground */
  low(dt){const p=this.p,ok=this.st==='foot'&&!this.air,go=(k,t,v)=>p[k]=Math.max(0,Math.min(1,(p[k]||0)+clamp(t-(p[k]||0),-v*dt,v*dt)));if(!ok&&this.st!=='foot')this.stn=0;const l=ok&&this.stn===2;go('pr',l?1:0,this.st==='down'?9:1.7);go('cr',ok&&(this.stn===1||p.pr>.02&&p.pr<.98)?1:0,5);
    if(p.pr>.01){p.cw=((p.cw||0)+this.v*dt*.9)%1;const f=this.F,s=Math.sin(this.yaw),c=Math.cos(this.yaw),m=f.w.m,a=m.surface(this.x+s*.8,this.z+c*.8,this.y+.6).h,b=m.surface(this.x-s*.8,this.z-c*.8,this.y+.6).h;p.sl=lerp(p.sl||0,Math.abs(a-this.y)<.7&&Math.abs(b-this.y)<.7?-Math.atan((a-b)/1.6):0,Math.min(1,dt*6))}
    const free=p.pr>.35&&!this.busy;if(free){const s=Math.sin(this.yaw),c=Math.cos(this.yaw),q=Math.sin((p.cw||0)*6.283)*.16;for(const[k,g]of[[this.rd.L,1],[this.rd.R,-1]]){const f=.86+q*g,x=.24*g;k.p[0]=this.x+s*f+c*x;k.p[2]=this.z+c*f-s*x;k.p[1]=this.y+.05-Math.sin(p.sl||0)*f;k.d[0]=c*g;k.d[1]=.1;k.d[2]=-s*g;k.w=smooth(.35,.8,p.pr);k.n=0;k.q=null}this.arm=1}else if(this.arm){this.arm=0;if(!this.busy)this.rd.clear()}}
  /* try to move by (dx,dz), in short steps so that thin walls hold */
  move(dx,dz,up){const l=Math.hypot(dx,dz),n=Math.max(1,Math.ceil(l/.12)),o=this.o;let hit=false;for(let i=0;i<n;i++){const x0=this.x,z0=this.z;o.x=x0+dx/n;o.z=z0+dz/n;this.F.at(o.x,o.z);if(this.F.push(o,this.y,up))hit=true;const m=this.F.w.m,w=m.water(o.x,o.z);if(w>-1e8&&w-m.ground(o.x,o.z)>1.05){hit=true;break}this.x=o.x;this.z=o.z}return hit}
  /* one step; (dx,dz) = where to go, mag 0…1 = how far the stick is pushed, run = sprint */
  step(dt,dx,dz,mag,run){
    if(this.st==='climb')return this.climb(dt);if(this.st==='down')return this.fallen(dt);
    const P=this.P,p=this.p,F=this.F;if(this.weak)run=false;if(run&&mag>.3&&this.stn)this.stn=0;let want=mag<.08?0:run?lerp(3.6,6.4,smooth(.3,.9,mag)):mag<.62?lerp(.7,1.65,(mag-.08)/.54):lerp(1.65,3.5,(mag-.62)/.33);want=Math.min(want,run?6.4:this.weak||this.slow?2.1:3.5)*(this.fast||1);if(this.limp)want=Math.min(want,1.15);if(this.stn)want=Math.min(want,this.stn>1?.85:2.1);const fc=this.face,v0=this.v;
    if(this.air){const k=2.2*dt;if(mag>.1){this.vx+=dx*k;this.vz+=dz*k}}
    else if(fc!=null){/* he keeps looking one way and steps in any direction */const e=ang(fc-this.yaw);this.yaw=ang(this.yaw+clamp(e,-15*dt,15*dt));want=Math.min(want,3.1);const u=Math.min(1,dt*11);this.vx+=(dx*want-this.vx)*u;this.vz+=(dz*want-this.vz)*u;this.v=Math.hypot(this.vx,this.vz);this.turn=0;if(this.v<.05)this.v=this.vx=this.vz=0}
    else{const old=this.yaw;if(want>0){const e=ang(Math.atan2(dx,dz)-this.yaw),r=(this.v>4.5?6.5:this.v>.4?9.5:13)*dt;this.yaw=ang(this.yaw+clamp(e,-r,r));want*=Math.max(.0,Math.cos(clamp(e*.85,-1.57,1.57)))}const a=(want>this.v?(this.v<1.6?9:7):13)*dt;this.v+=clamp(want-this.v,-a,a);this.turn=lerp(this.turn,ang(this.yaw-old)/Math.max(dt,1e-3),Math.min(1,dt*8));this.vx=Math.sin(this.yaw)*this.v;this.vz=Math.cos(this.yaw)*this.v}
    const x0=this.x,z0=this.z,hit=this.move(this.vx*dt,this.vz*dt,this.air?.12:STEP);if(dt>0&&hit&&!this.air)this.v=Math.min(this.v,Math.max(.0,Math.hypot(this.x-x0,this.z-z0)/dt+.35));
    F.at(this.x,this.z);const f=F.floor(this.x,this.z,this.y,this.air?.12:STEP);
    if(this.air){this.air+=dt;this.vy-=GRAV*dt;if(this.vy>0&&this.y+TALL+this.vy*dt>F.roof(this.x,this.z,this.y))this.vy=0;this.y+=this.vy*dt;if(this.y<=f&&this.vy<=0){const v=-this.vy;this.y=f;this.air=0;this.v=Math.min(Math.hypot(this.vx,this.vz),6.4*(this.fast||1));this.snd('land',clamp(v/9,.2,1));if(v>8.2)this.hurt(v);if(v>9.4){this.knock(this.vx*.5,this.vz*.5,0,true);return}this.v*=.75;this.ld=.16}}
    else if(f>=this.y-STEP){this.sy+=this.y-f;this.sy=clamp(this.sy,-.5,.5);this.y=f}else{this.air=dt;this.vy=0;P.play(p,'leap',.25,{t:.32,sp:.45,again:!p.cur||p.cur==='go'||p.cur==='idle'})}
    if(!this.air){this.ld=Math.max(0,(this.ld||0)-dt);p.fd=.18;P.go(p,p.pr>.3?0:this.v,run||this.v>4?['walk','jog','run']:undefined);p.lean=clamp(-this.turn*this.v*.011,-.2,.2);if(this.limp&&this.v>.1)p.lean+=.13*Math.sin((p.ph||0)*6.283);
      if(this.fast){let t=0;if(fc!=null&&this.v>.25){t=ang(Math.atan2(this.vx,this.vz)-this.yaw);if(Math.abs(t)>1.75){t=ang(t-Math.PI);p.v=-this.v}t=clamp(t,-1.25,1.25)}
      /* turning on the spot: the feet wait, then take a step */if(fc!=null&&this.v<.05&&!this.stn){if(this.ly==null)this.ly=this.yaw;let d=ang(this.ly-this.yaw);if(Math.abs(d)>.85)this.tn=.42;if(this.tn>0){this.tn-=dt;this.ly=ang(this.ly-d*Math.min(1,dt*8));P.go(p,.75);p.v=.75;d=ang(this.ly-this.yaw)}t=clamp(d,-1.1,1.1);if(!this.tn||this.tn<=0)p.br=((p.br||0)+dt*1.5)%6.283}else this.ly=null;const u=Math.min(1,dt*9);p.tw=Math.abs(t)+Math.abs(p.tw||0)<.01?0:lerp(p.tw||0,t,u);/* leans into the start, back when he stops */const ac=dt>0?clamp((this.v-v0)/dt,-12,12):0;this.ac=lerp(this.ac||0,ac,Math.min(1,dt*7));p.sp=lerp(p.sp||0,(p.cr||0)*.3*(1-(p.pr||0))+(p.pr>.2?0:fc!=null?.06:this.ac*.02+smooth(3.5,7.5,this.v)*.16+(this.ld>0?.3:0))+(this.v<.3?Math.sin(p.br||0)*.012:0),Math.min(1,dt*8))}const h=p.ph||0;if(this.v>.5&&(Math.floor(h*2)!==Math.floor(this.ph0*2)))this.snd('step',clamp(this.v/6,.15,1));this.ph0=h}
    this.show(dt)}
  /* a wall in front: how high, and is there room to stand on it? */
  ledge(max=2.85){const F=this.F,s=Math.sin(this.yaw),c=Math.cos(this.yaw),y=this.y;F.at(this.x+s*.6,this.z+c*.6);let D=0,top=0;for(let d=.3;d<=.95;d+=.09){const t=F.top(this.x+s*d,this.z+c*d,y);if(t>y+STEP+.02){D=d;top=t;break}}if(!D||top-y>max)return null;
    /* the top may rise a little further in (a rim on a roof counts) */let E=0;for(let d=D+.1;d<=D+1.3;d+=.1){const x=this.x+s*d,z=this.z+c*d;F.at(x,z);const t=F.top(x,z,y);if(t>top+.3)return null;if(t<top-.35){E=d;break}}
    F.at(this.x+s*(D+.3),this.z+c*(D+.3));if(F.roof(this.x+s*(D+.3),this.z+c*(D+.3),top-.6)<top+1.25)return null;return{D,top,h:top-y,over:E>0&&E-D<.95?E+.3:0}}
  jump(){if(this.st!=='foot'||this.air)return false;if(this.stn||this.p.pr>.1){this.stn=0;return true}const l=this.ledge();this.can=false;if(l){this.st='climb';this.t=0;const low=l.h<1.25;this.c={...l,x:this.x,y:this.y,z:this.z,s:Math.sin(this.yaw),c:Math.cos(this.yaw),low,T:low?.62+l.h*.12:.82+(l.h-1.2)*.3,end:l.over||l.D+.42};this.P.play(this.p,low?'leap':'jump',.12,{t:low?.18:.3,sp:low?.7:.35,again:true});this.snd('jump',.5);return true}
    const r=this.v>1.2;this.air=1e-3;this.vy=r?4.5:4.7;this.P.play(this.p,r?'leap':'jump',.1,{t:r?.2:.42,sp:r?.8:.85,again:true});this.snd('jump',.4);return true}
  climb(dt){const c=this.c,p=this.p,u=Math.min(1,(this.t+=dt)/c.T),R=this.rd;const st=c.low?0:ease((u-.0)/.22)*(c.D-.4),fw=st+(c.end-st)*(c.low?ease(u*1.05):ease((u-.5)/.5)),y=c.low?c.y+c.h*ease(u/.55)*(u<.62||!c.over?1:1):c.y+c.h*(.16*ease(u/.2)+.84*ease((u-.18)/.6));this.x=c.x+c.s*fw;this.z=c.z+c.c*fw;this.y=y;
    /* hands on the edge */const w=smooth(0,.14,u)*(1-smooth(c.low?.55:.74,c.low?.8:.92,u)),rx=c.c,rz=-c.s;R.clear();if(w>0)for(const[k,q]of[[R.L,1],[R.R,-1]]){if(c.low&&q<0)continue;k.p[0]=c.x+c.s*(c.D+.05)+rx*q*.24;k.p[1]=c.top+.045;k.p[2]=c.z+c.c*(c.D+.05)+rz*q*.24;k.w=w;k.d[0]=rx*q*.8-c.s*.5;k.d[1]=u<.45?-.9:.35;k.d[2]=rz*q*.8-c.c*.5}
    if(!c.low&&u>.3&&u<.86){const v=smooth(.3,.42,u)*(1-smooth(.7,.86,u));for(const[k,q,o]of[[R.F,1,.0],[R.G,-1,.28]]){k.p[0]=c.x+c.s*(c.D-.16)+rx*q*.13;k.p[2]=c.z+c.c*(c.D-.16)+rz*q*.13;k.p[1]=lerp(c.y+.15+o,c.top-.35+o*.6,smooth(.3,.75,u));k.w=v;k.d[0]=c.s*.6+rx*q*.8;k.d[1]=.4;k.d[2]=c.c*.6+rz*q*.8}}
    if(!c.low&&u>.42&&!c.s1){c.s1=1;this.P.play(p,'sit',.22,{t:0})}if(!c.low&&u>.8&&!c.s2){c.s2=1;this.P.play(p,'idle',.25)}
    if(u>=1){R.clear();this.st='foot';this.v=c.low?2.2:0;this.vx=c.s*(c.over?1.6:.4);this.vz=c.c*(c.over?1.6:.4);this.vy=0;this.sy=0;this.F.at(this.x,this.z);const f=this.F.floor(this.x,this.z,this.y,.3);if(f<this.y-.3){this.air=1e-3;this.P.play(p,'leap',.2,{t:.35,sp:.4,again:true})}else this.y=f}
    p.lean=0;this.show(dt)}
  /* thrown by a car or a fall: fly, lie, get up again */
  knock(vx,vz,up,front=true,fade=.18){if(this.st==='down')return;this.rd.clear();this.st='down';this.t=0;this.rest=0;this.vx=vx;this.vz=vz;this.vy=up;this.air=1e-3;this.v=0;const n=front?'upb':'up';this.cl=this.P.clip[n];this.a=this.P.play(this.p,n,fade,{t:0,sp:0,again:true});this.p.lean=0;this.p.tw=this.p.sp=0;this.snd('fall',.8)}
  fallen(dt){this.t+=dt;const p=this.p;if(this.rest>0){this.rest+=dt;if(this.rest>1.1+(this.stay||0)&&!this.dead){const c=this.cl,a=this.a,k=Math.min(c.f-1,a.t/c.d*(c.f-1)),i=Math.floor(k),j=Math.min(i+1,c.f-1),u=k-i,mx=lerp(c.M[i*2],c.M[j*2],u)*p.t.leg,mz=lerp(c.M[i*2+1],c.M[j*2+1],u)*p.t.leg;if(!a.sp){a.sp=1.35;this.m0=[mx,mz]}const ex=mx-this.m0[0],ez=mz-this.m0[1];this.m0=[mx,mz];const s=Math.sin(this.yaw),q=Math.cos(this.yaw);this.move(ex*q+ez*s,-ex*s+ez*q,STEP);this.F.at(this.x,this.z);this.y=this.F.floor(this.x,this.z,this.y);if(a.t>=c.d-.05){this.st='foot';this.stay=0;this.v=0;this.P.go(p,0);p.fd=.35}}}
    else{const l=Math.hypot(this.vx,this.vz);if(this.move(this.vx*dt,this.vz*dt,.12)){this.vx*=.4;this.vz*=.4}this.F.at(this.x,this.z);const f=this.F.floor(this.x,this.z,this.y,.12);if(this.air){this.vy-=GRAV*dt;this.y+=this.vy*dt;if(this.y<=f&&this.vy<=0){this.y=f;if(this.vy<-4.5){this.vy*=-.25;this.snd('fall',.5)}else this.air=0}}else{if(f<this.y-STEP)this.air=1e-3;else this.y=f;const k=Math.max(0,l-9*dt)/(l||1);this.vx*=k;this.vz*=k;if(l<.3)this.rest=dt}}
    this.show(dt)}
}

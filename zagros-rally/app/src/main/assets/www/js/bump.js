// The vehicle of a friend (online) as a solid body: one can crash into it. It follows what his phone tells; a blow pushes it aside for a moment, then it comes back to where he really is.
// Each phone reckons the damage of its own vehicle; what is seen on the other one is only the picture.
import {R,G_CAR,grp} from './phys.js';
const hyp=Math.hypot;
export class Bump{
  /* m = mass; hit(J, point, direction, other) = what to show on him */
  constructor(ph,car,m,x,y,z,hit){this.ph=ph;this.M=m;this.mate=true;this.onHit=hit;this.v=0;this.k=0;this.l=null;const u=car.g.userData,s=u.s,hw=this.hw=u.hw,hl=this.hl=u.hl,W=hw*2,L=hl*2;
    this.b=ph.w.createRigidBody(R.RigidBodyDesc.dynamic().setTranslation(x,y,z).setGravityScale(0).setCanSleep(false));this.b.setAdditionalMassProperties(m,{x:0,y:.5,z:0},{x:m/12*(1.3+L*L),y:m/12*(W*W+L*L),z:m/12*(W*W+1.3)},{x:0,y:0,z:0,w:1},true);
    const bot=s.truck?.75:s.bot?s.bot[1][1]+.12:.3,mid=s.truck?1.6:s.top?s.top[3][1]*.97:1,rf=s.truck?3.7:s.cab?Math.max(...s.cab.roof.map(q=>q[1])):1.5,z0=s.truck?-4.4:s.cab?s.cab.z0+.55:-.5,z1=s.truck?4.4:s.cab?Math.max(s.cab.z1-.35,z0+.2):.5;
    const cd=(hx,hy,hz,y,z)=>R.ColliderDesc.cuboid(hx,hy,hz).setTranslation(0,y,z).setDensity(0).setFriction(.32).setRestitution(.08).setCollisionGroups(grp(G_CAR,G_CAR)).setActiveEvents(R.ActiveEvents.CONTACT_FORCE_EVENTS).setContactForceEventThreshold(m*14);
    this.cols=[cd(hw*.96,(mid-bot)/2,hl*.94,(mid+bot)/2,0),cd(hw*.74,Math.max(.05,(rf-mid)/2),(z1-z0)/2,(rf+mid)/2,(z0+z1)/2)].map(d=>ph.w.createCollider(d,this.b));for(const k of this.cols)ph.own.set(k.handle,{t:'car',car:this})}
  hit(J,p,n,q){this.k=1;this.onHit(J,p,n,q)}
  /* before the bodies move: on towards the place where he is; o gets how far the picture stands beside it */
  step(dt,p,o){const t=this.b.translation(),l=this.l,h=Math.max(dt,.004);let vx=0,vz=0,vy=0;if(l){vx=(p.x-l[0])/h;vy=(p.y-l[1])/h;vz=(p.z-l[2])/h}this.l=[p.x,p.y,p.z];const ex=p.x-t.x,ey=p.y-t.y,ez=p.z-t.z,d=hyp(ex,ey,ez);
    if(hyp(vx,vz)>120||d>6){this.b.setTranslation({x:p.x,y:p.y,z:p.z},true);vx=vy=vz=0;this.k=0}else{const s=this.k>.35?2.5:9;vx+=ex*s;vy+=ey*9;vz+=ez*s}
    this.b.setLinvel({x:vx,y:vy,z:vz},true);this.b.setAngvel({x:0,y:0,z:0},true);if(p.q)this.b.setRotation({x:p.q[0],y:p.q[1],z:p.q[2],w:p.q[3]},true);this.v=p.v;this.k*=Math.exp(-dt*1.3);if(this.k<.02)this.k=0;o.x=-ex*this.k;o.z=-ez*this.k}
  drop(){for(const k of this.cols)this.ph.own.delete(k.handle);this.ph.w.removeRigidBody(this.b)}
}

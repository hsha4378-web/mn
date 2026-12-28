// The car that finds its way by itself. Two things in one:
//  help  – the player drives; as long as he does not steer the car keeps to its lane, follows the bends and slows down for them
//  auto  – a button: the car also gives gas and brakes, keeps its distance, goes round what stands in the way, follows the blue line and stops at its end
// The player's hand always comes first: while he steers it lets go, the brake pedal ends it.
import {clamp,lerp,smooth} from './gfx.js';
import {lock} from './phys.js';
const hyp=Math.hypot,A={},B={},ang=a=>Math.atan2(Math.sin(a),Math.cos(a));
/* metres per second on lanes, streets, main roads, highways; how hard it may lean into bends and brake */
export const AUTO={v:[8,9,12.5,18,25],bz:7,side:7.5,brake:5,gap:2.6};
export class Auto{
  /* h: P, veh, ahead(), road(x,z), things(), nav(), grip(), speed(road), msg(text), ui(), back() */
  constructor(h){this.h=h;this.on=false;this.off()}
  off(why){const was=this.on;this.on=false;this.a=0;this.t=9;this.sc=0;this.free=null;this.o=undefined;this.st=0;this.nv=null;this.stop=false;if(was){this.h.ui();if(why)this.h.msg(why)}}
  start(){const at=this.h.ahead();if(!at||!at(0,A)){this.h.msg('سەرەتا بچۆ سەر شەقام');return false}this.off();this.on=true;this.a=.01;this.h.ui();return true}
  /* how far to turn the wheel to come to `off` metres beside the middle of the road, `a` metres ahead */
  aim(at,off,a){const P=this.h.P,v=this.h.veh();if(!at(a,A))return null;const X=A.x-A.tz*off,Z=A.z+A.tx*off,q=ang(Math.atan2(-(X-P.x),-(Z-P.z))-P.yaw),lk=Math.atan(2*v.wb*Math.sin(q)/a);return clamp(-lk*(1+v.v**2*.0011)/lock(P.c,v.wb,v.v),-1,1)}
  /* the highest speed from which the bends ahead can still be taken; e = where the road ends */
  bends(at,side,brake){const v=this.h.veh(),far=v.v*.6+v.v*v.v/(brake*1.6)+14;let vm=1e3,px=null,pz=0;this.end=null;for(let a=0;a<far;a+=6){B.end=undefined;if(!at(a,B)){this.end=B.end??a;break}if(px!==null){const c=Math.acos(clamp(B.tx*px+B.tz*pz,-1,1));if(c>.04)vm=Math.min(vm,Math.sqrt(side*6/c+2*brake*Math.max(0,a-7)))}px=B.tx;pz=B.tz}return vm}
  /* how far the way at `off` is free, and how fast the one ahead goes */
  look(at,L,off){const P=this.h.P,v=this.h.veh();let gap=70,sp=99;for(const o of L){if(o.al>70)continue;if(!at(Math.max(0,o.al),B))continue;const lat=(o.x-B.x)*-B.tz+(o.z-B.z)*B.tx;if(Math.abs(lat-off)>v.hw+o.w+.45)continue;const u=(o.vx||0)*B.tx+(o.vz||0)*B.tz,g=o.al-v.hl-o.r-(u<-1?-u*3:0);if(g<gap){gap=g;sp=Math.max(0,u)}}return[gap,sp]}
  /* every frame; s = the player's own steering. Gives {k: how much it steers, st: where to, th, br} */
  step(dt,s,help,brake){const h=this.h,P=h.P,v=h.veh(),r=this.r||(this.r={});r.k=0;r.st=0;r.th=r.br=null;if(this.on&&brake){this.off('خۆی ناڕوات، تۆ لێدەخوڕیت');return r}
    if(Math.abs(s)>.04){this.t=0;this.a=0;this.o=undefined}else this.t+=dt;if(!this.on&&(!help||v.v<4||v.vz<2)){this.a=0;return r}
    const at=h.ahead();if(!at||!at(0,A)){this.a=0;if(this.on)this.off('شەقامەکە کۆتایی هات');return r}
    const e=h.road(P.x,P.z),al=A.tx*-Math.sin(P.yaw)-A.tz*Math.cos(P.yaw),here=(P.x-A.x)*-A.tz+(P.z-A.z)*A.tx,hi=Math.max(.3,e.hw-1.35),lo=e.one?-hi:Math.min(.2,hi-1.1),g=h.grip();
    if(this.on||this.t>.25&&al>(this.a>.3?.25:.93))this.a=Math.min(1,this.a+dt*2.5);else this.a=Math.max(0,this.a-dt*4);if(this.on&&this.t<.35)this.a=0;
    /* the lane: on his own way the player keeps the place he has chosen, by itself it drives in the middle of the right half */
    let base=this.on?e.one?clamp(this.o??here,-hi*.55,hi*.55):clamp(e.hw*.5,lo,hi):clamp(this.o??here,Math.max(-hi,-e.hw+1.6),hi);if(this.o===undefined)this.o=here;
    if(this.on){if((this.sc-=dt)<=0){this.sc=.12;const fx=-Math.sin(P.yaw),fz=-Math.cos(P.yaw),L=[];for(const o of h.things()){const dx=o.x-P.x,dz=o.z-P.z,a=dx*fx+dz*fz;if(a>.5&&a<75&&Math.abs(dx*fz-dz*fx)<16+a*.5)L.push({...o,al:a})}
        let b=this.look(at,L,base),q=base;/* something stands there: past it, if there is room */if(b[1]<1.6&&b[0]<34){for(const d of[-1.6,1.6,-2.9,2.9,-4.2]){const x=clamp(base+d,-hi,hi),c=this.look(at,L,x);if(c[0]>b[0]+9){b=c;q=x}}}
        this.side=q;this.free=b}
      base=this.side??base}
    this.o+=clamp(base-this.o,-dt*2.6,dt*2.6);const w=this.aim(at,this.on||this.t<2?this.o:clamp(this.o,Math.max(-hi,-e.hw+1.6),hi),Math.max(7,v.v*.62));if(w!==null){r.k=this.a;r.st=w}
    if(!this.on){const vm=this.bends(at,9.5*g,9);if(this.a>.2&&v.v>vm*1.05){r.br=clamp((v.v-vm)/5,.08,.75);r.th=0}return r}
    /* its own speed */
    let vt=Math.min(h.speed(e),this.bends(at,AUTO.side*g,AUTO.brake*g));const n=h.nav();if(n){this.nv=n;vt=Math.min(vt,Math.sqrt(2*AUTO.brake*Math.max(0,n-7)))}else if(this.nv!==null){if(this.nv<60)this.stop=true;this.nv=null}
    if(this.end!==null)vt=Math.min(vt,Math.sqrt(2*AUTO.brake*Math.max(0,this.end-9)));if(this.stop)vt=0;const f=this.free,gap=f?f[0]-AUTO.gap:70;if(f)vt=Math.min(vt,gap<.4?Math.max(0,f[1]-1.5):f[1]+Math.sqrt(2*AUTO.brake*gap)*.85);if(al<.5)vt=Math.min(vt,4);
    if(v.v<.5&&vt<.6){if(this.stop||n&&n<12||this.end!==null&&this.end<14){this.off(this.stop||n?'گەیشتیت':'کۆتایی شەقامەکەیە');return r}}
    r.th=clamp((vt-v.v)*.45+(vt>1?.08:0),0,1);r.br=v.v>vt+.8?clamp((v.v-vt)/5,.1,1):vt<.6&&v.v>.3?.3:0;r.hold=vt<.6&&v.v<.6;if(r.hold)r.th=r.br=0;
    /* pushing against something it does not see */this.st=vt>3&&v.v<.5?this.st+dt:0;if(this.st>5){this.st=0;h.back()}return r}
}

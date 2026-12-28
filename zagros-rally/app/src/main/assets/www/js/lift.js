// Riding along in a friend's vehicle (online): as many as it has places. Who sits where is told with everything else of him (js/net.js: rd = the driver, sn = the place).
import {places} from './rider.js';
export class Lift{
  /* h: net() the room; me, rd, wk: the player, his body in a vehicle, his feet; free(x,z,y) can one stand there; floor(x,z,y); put(x,y,z,yaw); toast, sfx, ui(); here(); time() */
  constructor(h){this.h=h;this.id='';this.n=-1;this.y=0;this.ask=-9}
  get on(){return!!this.id}
  get mate(){const N=this.h.net();return N&&N.on&&this.id?N.p.get(this.id):null}
  /* the vehicle he sits in */
  get car(){const p=this.mate;return p&&p.open&&p.s&&p.s.car&&p.car||null}
  get v(){const p=this.mate;return p&&p.v||0}
  /* the places of a friend's vehicle that nobody has */
  taken(id,below){const N=this.h.net(),S=new Set;for(const p of N.list())if(p.b&&p.b.rd===id&&(!below||p.id<N.me))S.add(p.b.sn);return S}
  free(p){const T=this.taken(p.id);return places(p.car).map((s,i)=>i).filter(i=>!T.has(i))}
  /* a friend's vehicle standing beside him; d = how far, for the one who compares */
  near(x,y,z){const N=this.h.net();let b=null,bd=1.9;if(!N||!N.on||this.on)return null;for(const p of N.list()){if(!p.car||!p.s||!p.s.car||p.v>1.5||Math.abs(p.y-y)>1.9)continue;const all=places(p.car).length;if(!all)continue;const u=p.car.g.userData,c=Math.cos(p.yaw),s=Math.sin(p.yaw),dx=x-p.x,dz=z-p.z,d=Math.hypot(Math.max(0,Math.abs(dx*s+dz*c)-u.hl),Math.max(0,Math.abs(dx*c-dz*s)-u.hw));if(d<bd){bd=d;b={mate:p,on:true,d,all:all+1,free:this.free(p).length}}}return b}
  /* into the free place closest to where he stands */
  get(p){const F=this.free(p);if(!F.length){this.h.toast('شوێنی بەتاڵی نییە',p.name);this.h.sfx('no');return}const o=p.car.o,L=places(p.car),w=this.h.me(),V=o.worldToLocal(o.position.clone().set(w.x,w.y,w.z)),at=i=>Math.hypot(L[i].stand[0]-V.x,L[i].stand[1]-V.z);F.sort((a,b)=>at(a)-at(b));
    this.id=p.id;this.n=F[0];this.k=p.car.kk;this.y=p.yaw;this.ask=-9;this.h.rd().board(p.car,L[F[0]],null,n=>this.h.snd(n));this.h.ui()}
  /* every frame, after the friends' vehicles have moved */
  step(dt){const c=this.car,r=this.h.rd(),w=this.h.me();if(!c||c.kk!==this.k){this.off();return}
    if(r.car!==c&&r.st!=='foot')r.sit(c,places(c)[this.n]);
    /* two took the same place: one keeps it, the other moves on */if(r.st==='drive'&&this.taken(this.id,true).has(this.n)){const F=this.free(this.mate);if(!F.length){this.h.toast('شوێنەکە گیرا','');this.off();return}this.n=F[0];r.sit(c,places(c)[this.n])}
    c.o.updateMatrixWorld(true);r.update(dt);if(!this.on)return;const p=this.mate;this.h.here(p.x,p.y,p.z,p.yaw)}
  /* the button: while it drives it takes a second touch */
  out(){const r=this.h.rd();if(!this.on||r.st!=='drive')return;if(this.v>3&&this.h.time()-this.ask>4){this.ask=this.h.time();this.h.toast('ئۆتۆمبێلەکە دەڕوات','بۆ دابەزین جارێکی تر دابگرە');this.h.sfx('no');return}
    const s=places(this.car)[this.n],a=[0,0,0];r.frame();r.spot(s.stand,a);const y=this.mate.y;if(this.v<1.5&&!s.hid&&this.h.free(a[0],a[2],y)){r.leave(()=>{this.id='';this.h.wk().here();this.h.ui()},n=>this.h.snd(n));return}this.off()}
  /* at once: beside the vehicle where there is room, and on the ground */
  off(quiet){if(!this.on)return;const r=this.h.rd(),c=r.car,w=this.h.wk(),L=[[0,0]],x=w.x,z=w.z,y=w.y;if(c){const u=c.g.userData,s=r.sp;L.length=0;r.frame();for(const q of[s.stand||[u.hw+.5,0],[-u.hw-.6,0],[u.hw+.6,0],[0,u.hl+.8],[0,-u.hl-.8]]){const a=[0,0,0];r.spot(q,a);L.push([a[0]-x,a[2]-z])}}
    this.id='';r.stand();if(!quiet){const q=L.find(q=>this.h.free(x+q[0],z+q[1],y))||L[0];this.h.put(x+q[0],y,z+q[1],this.y+Math.PI)}this.h.ui()}
}

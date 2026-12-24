// A few rough men who wander about the town and throw stones at whoever they see: passers-by, the player on foot (it costs him some blood) or his car.
// They walk along the streets like everybody else (js/town.js) until somebody comes near. The police can be called: js/law.js takes over the men then (a.law).
// h: soc, town, scene, ground, foot, sfx, spot(a,b), see(from,to), wound(part,vx,vz), blood(x,y,z,vx,vz), call() = somebody calls the police.
import {T,clamp} from './gfx.js';
const rnd=(a,b)=>a+Math.random()*(b-a),hyp=Math.hypot,pick=a=>a[Math.random()*a.length|0],WHO=['m1','m3','k1','k2','m5'],COL=['#2a2d33','#4a3a2c','#5a2020','#33402f'];
const W={go:['ها، بگرە!','بۆ کوێ دەچیت؟','ئەم بەردەش بۆ تۆ!','لێرە بڕۆ!','ئەوە گەڕەکی ئێمەیە!'],ouch:['ئای! سەرم!','ئای پشتم!','بەردم تێدەگرن!','یا خوا! ڕاکەن!'],end:['جارێکی تر نەیەیتەوە ئێرە!','ها ها، ڕای کرد!']};
export class Stones{
  constructor(h){this.h=h;this.G=[];this.S=[];this.time=0;this.sp=8;this.mc=40;this.hits=0;this.hot=-9;const g=new T.IcosahedronGeometry(.075,0),m=new T.MeshStandardMaterial({color:0x8d867a,roughness:.95,flatShading:true});for(let i=0;i<16;i++){const o=new T.Mesh(g,m);o.visible=false;o.castShadow=true;o.scale.set(1,.75,rnd(.8,1.2));h.scene.add(o);this.S.push({o,t:0,v:[0,0,0],on:0})}}
  has(a){return!!a&&this.h.town.L.includes(a)}
  /* where the one is at whom they throw, and how he moves */
  goal(g){const m=this.me;if(g!=='me')return this.has(g)?{x:g.w.x,y:g.w.y,z:g.w.z,vx:Math.sin(g.w.yaw)*g.w.v,vz:Math.cos(g.w.yaw)*g.w.v}:null;return this.quiet||m.fly||m.dead?null:{x:m.x,y:m.y,z:m.z,vx:m.foot?m.wk.vx||0:0,vz:m.foot?m.wk.vz||0:0}}
  /* two at a time, on some pavement out of the way */
  spawn(n=2,near){const q=this.h.spot(near?14:42,near?24:80);if(!q)return 0;let c=0;for(let i=0;i<n;i++){const x=q[0]+q[2]*i*1.3,z=q[1]+q[3]*i*1.3,a=this.h.town.add(pick(WHO),x,this.h.foot(x,z),z,Math.atan2(q[2],q[3]));if(!a)continue;this.h.town.P.tint(a.p,pick(COL),'#23262c');a.keep=a.ev=a.gang=1;a.cd=rnd(1,4);a.tk_=rnd(0,.5);this.h.town.join(a);this.G.push(a);c++}return c}
  /* those near the player who can be handed to the police, the ones who are throwing first */
  near(r=60){const m=this.me;return m?this.G.filter(a=>!a.law&&this.has(a)&&a.w.st==='foot'&&hyp(a.w.x-m.x,a.w.z-m.z)<r).sort((a,b)=>(b.g?1:0)-(a.g?1:0)||hyp(a.w.x-m.x,a.w.z-m.z)-hyp(b.w.x-m.x,b.w.z-m.z)):[]}
  get active(){return this.time-this.hot<10&&this.near(45).length>0}
  attack(a,g){const s=this.h.soc;a.g=g;a.at=0;a.sh=rnd(0,.8);a.th=rnd(.5,1.2);a.b=null;s.take(a,a.sa=()=>this.act(a))}
  stop(a,say){const s=this.h.soc;if(a.g==='me')this.mc=Math.max(this.mc,rnd(35,60));if(say)s.say(a,W.end,2.4);a.g=a.b=null;a.sa=null;a.cd=rnd(9,18);s.free(a)}
  act(a){const s=this.h.soc,dt=this.dt,p=a.p,q=this.goal(a.g);if(!q){this.stop(a);return null}const d=hyp(q.x-a.w.x,q.z-a.w.z);a.at+=dt;if(a.at>(a.g==='me'?15:9)||d>30){this.stop(a,d>14);return null}
    if((a.sh-=dt)<0){a.sh=rnd(3.5,6);s.say(a,W.go,2.2)}
    if(a.b){const b=a.b;b.t+=dt;s.arms(a,true);if(a.rk){/* the arm goes back over the shoulder, then forward */const u=clamp(b.t/.3,0,1),f=clamp((b.t-.3)/.16,0,1),l=clamp((b.t-.55)/.25,0,1);s.arm(p,p.ik,.3-.16*f,1.32+.42*u-.42*f*f,.1-.32*u+.86*f,Math.min(1,u*2)*(1-l));s.arm(p,p.ik,-.2,1.25,.3,.7*(1-l))}
      if(!b.done&&b.t>.38){b.done=1;this.fly(a,q,d)}if(b.t>.8){a.b=null;if(a.rk)for(const k of p.ik)k.w=0}return s.stand(a,q.x,q.z,'arms',dt)}
    if((a.th-=dt)<0&&d<17){a.th=rnd(1.6,3);if(this.h.see(a.w,q)){a.b={t:0};return s.stand(a,q.x,q.z,'arms',dt)}}
    return d>6.5?s.to(a,q.x,q.z,5.5,true):s.stand(a,q.x,q.z,'talk',dt)}
  fly(a,q,d){const e=this.S.find(e=>!e.on);if(!e)return;const s=Math.sin(a.w.yaw),c=Math.cos(a.w.yaw),t=clamp(d/11,.22,1.5),x=a.p.x+s*.55-c*.15,y=a.p.y+1.62,z=a.p.z+c*.55+s*.15,r=.1+d*.05;e.on=1;e.t=e.hit=0;e.g=a.g;e.mine=a.mine;e.o.position.set(x,y,z);e.o.visible=true;e.v=[(q.x+q.vx*t*.8+rnd(-r,r)-x)/t,(q.y+rnd(.7,1.5)-y)/t+4.9*t,(q.z+q.vz*t*.8+rnd(-r,r)-z)/t];if(a.g==='me')this.hot=this.time;this.h.sfx('jump',.6);
    if(!a.mine&&a.g!=='me'&&this.has(a.g)&&a.g.st!=='flee'&&!a.g.act){const b=a.g,s=this.h.soc;s.take(b,null);s.free(b,true);b.t=7}}
  stones(dt){const m=this.me,h=this.h;for(const e of this.S){if(!e.on)continue;const o=e.o.position,v=e.v;if((e.t+=dt)>7){e.on=0;e.o.visible=false;continue}if(e.on===2)continue;v[1]-=9.8*dt;o.x+=v[0]*dt;o.y+=v[1]*dt;o.z+=v[2]*dt;e.o.rotation.x+=dt*9;e.o.rotation.z+=dt*7;
      if(!e.hit){const l=hyp(v[0],v[2])||1,ux=v[0]/l,uz=v[2]/l,back=()=>{e.hit=1;v[0]*=-.2;v[2]*=-.2;v[1]=1};
        if(e.mine);else if(m.foot){if(!this.quiet&&!m.dead&&hyp(o.x-m.x,o.z-m.z)<.42&&o.y>m.y&&o.y<m.y+1.8){if(m.wk.st==='foot')h.soc.h.nudge(ux*.2,uz*.2);h.wound(.035,ux*3,uz*3);h.sfx('hit',.25);this.hits++;back()}}
        else if(!m.fly){const x=o.x-m.x,z=o.z-m.z;if(Math.abs(x*m.fx+z*m.fz)<m.hl&&Math.abs(x*m.lx+z*m.lz)<m.hw&&o.y<m.y+1.5&&o.y>m.y){h.soc.h.shake(.12);h.sfx('hit',.3);back()}}
        if(e.mine){if(!e.hit)for(const b of h.town.L)if(!b.kid&&!b.w.dead&&hyp(o.x-b.w.x,o.z-b.w.z)<.48&&o.y>b.w.y&&o.y<b.w.y+(b.w.st==='down'?.6:1.85)){h.struck(b,ux,uz);back();break}}
        const g=e.g;if(!e.mine&&!e.hit&&g!=='me'&&this.has(g)&&hyp(o.x-g.w.x,o.z-g.w.z)<.45&&o.y>g.w.y&&o.y<g.w.y+1.8){h.soc.say(g,W.ouch,2);h.sfx('hit',.15);h.blood(o.x,o.y,o.z,ux,uz);back()}}
      const y=h.ground(o.x,o.z)+.05;if(o.y<y){o.y=y;if(v[1]<-1.6){v[1]*=-.32;v[0]*=.5;v[2]*=.5;e.hit=1}else e.on=2}}}
  update(dt,me,city,quiet){this.dt=dt;this.me=me;this.quiet=quiet;this.time+=dt;this.G=this.G.filter(a=>this.has(a));if(!city)return;this.stones(dt);const s=this.h.soc,L=this.h.town.L;if(!quiet)this.mc-=dt;
    if((this.sp-=dt)<0){this.sp=9;if(this.G.length<4&&!me.fly&&!me.dead)this.spawn()}
    for(const a of this.G){if(a.law||a.act||a.w.st!=='foot')continue;a.g=null;if((a.cd-=dt)>0||(a.tk_-=dt)>0)continue;a.tk_=.5;let b=null,bd=20;
      if(this.mc<0||this.G.some(b=>b.g==='me')){const d=hyp(me.x-a.w.x,me.z-a.w.z);if(d<21&&Math.abs(me.y-a.w.y)<3&&(me.foot||me.v<9)&&this.G.filter(b=>b.g==='me').length<2&&this.goal('me')&&this.h.see(a.w,me)){this.attack(a,'me');continue}}
      for(const q of L){if(q.ev||q.cop||q.gang||!s.calm(q))continue;const d=hyp(q.w.x-a.w.x,q.w.z-a.w.z);if(d<bd){bd=d;b=q}}if(b&&this.h.see(a.w,b.w)){this.attack(a,b);continue}
      /* they roam where there is something to see: now and then they turn towards the player's part of the town */if(a.e&&a.st==='walk'&&(a.rm=(a.rm||0)-.5)<0){a.rm=rnd(6,14);const x=me.x-a.w.x,z=me.z-a.w.z;if(hyp(x,z)>24&&x*(a.gx||0)+z*(a.gz||0)<0)a.dir=-a.dir}}
    /* hit again and again: somebody calls the police for him */
    if(this.hits>=6&&this.active){this.hits=0;this.h.call()}if(this.time-this.hot>40)this.hits=0}
}

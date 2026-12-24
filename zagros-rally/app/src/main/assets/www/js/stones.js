// The woman of the player's own house: whoever comes to the gate – a passer-by, the player, a car that stops there – is driven off with small stones.
// She wears a long red dress. Nobody is wounded: a stone gives a start and a push. h: soc (js/social.js), town, scene, ground, at(map) = the gate, home() = the player is indoors.
import {T,clamp} from './gfx.js';
const rnd=(a,b)=>a+Math.random()*(b-a),hyp=Math.hypot,WHO='w1',RED='#b0121e',OUT=[-.452,-.892];
const W={come:['بڕۆ لەبەر دەرگاکەمان!','ئەوە کێیە لەبەر دەرگاکەیە؟','ڕاوەستە، ئێستا پیشانت دەدەم!'],go:['بڕۆ! دوور بکەوەوە!','ها، ئەم بەردەش بۆ تۆ!','جارێکی تر نەیەیتەوە ئێرە!','هێشتا نەڕۆیشتیت؟'],end:['جارێکی تر بێیت، بەردی گەورەترم هەیە!','ئۆخەی، ڕۆیشت!'],ouch:['ئای! سەرم!','ئای پشتم!','باشە باشە، دەڕۆم!','یا خوا! بەرد دەهاوێژێت!'],knock:['کەس لە ماڵە؟','ئەهلی ماڵ!','مێوان دەوێت؟']};
export class Stones{
  constructor(h){this.h=h;this.a=null;this.v=null;this.S=[];this.in=true;this.near=0;this.nv=12;this.time=0;const g=new T.IcosahedronGeometry(.075,0),m=new T.MeshStandardMaterial({color:0x8d867a,roughness:.95,flatShading:true});for(let i=0;i<12;i++){const o=new T.Mesh(g,m);o.visible=false;o.castShadow=true;o.scale.set(1,.75,rnd(.8,1.2));h.scene.add(o);this.S.push({o,t:0,v:[0,0,0],on:0})}}
  has(a){return!!a&&this.h.town.L.includes(a)}
  /* who is driven off, where he stands and how he moves */
  goal(){const m=this.me,g=this.g;if(g!=='me')return this.has(g)?{x:g.w.x,y:g.w.y,z:g.w.z,vx:Math.sin(g.w.yaw)*g.w.v,vz:Math.cos(g.w.yaw)*g.w.v}:null;return this.h.home()||m.fly||m.dead?null:{x:m.x,y:m.y,z:m.z,vx:m.foot?m.wk.vx||0:0,vz:m.foot?m.wk.vz||0:0}}
  come(g){const t=this.h.town,D=this.D;if(!t.P.t[WHO]){if(!this.ld){this.ld=1;t.P.load([WHO]).catch(()=>{}).then(()=>this.ld=0)}return}
    /* not on top of somebody who stands right at the gate */let x=D[0],z=D[1];const taken=(x,z)=>hyp(this.me.x-x,this.me.z-z)<1||t.L.some(b=>hyp(b.w.x-x,b.w.z-z)<.8);for(const s of[0,1.2,-1.2])if(!taken(D[0]-OUT[1]*s,D[1]+OUT[0]*s)){x=D[0]-OUT[1]*s;z=D[1]+OUT[0]*s;break}
    t.F.at(x,z);const a=t.add(WHO,x,this.h.foot(x,z),z,Math.atan2(OUT[0],OUT[1]));if(!a)return;t.P.tint(a.p,RED,RED);a.keep=1;a.ev=1;this.a=a;this.g=g;this.st='out';this.t=0;this.cd=.9;this.b=null;this.sh=3;a.act=()=>this.act(a);this.h.sfx('open',.6);this.h.soc.say(a,W.come,2.6)}
  stop(){this.st='back';this.t=0;this.b=null;if(this.a){this.h.soc.arms(this.a,false);this.h.soc.say(this.a,W.end,3)}}
  gone(){if(this.has(this.a)){this.h.soc.arms(this.a,false);this.h.town.drop(this.a);if(hyp(this.me.x-this.D[0],this.me.z-this.D[1])<40)this.h.sfx('close',.6)}this.a=null;this.b=null}
  act(a){const s=this.h.soc,D=this.D,dt=this.dt,p=a.p;
    const ax=a.w.x-D[0],az=a.w.z-D[1],fr=ax*OUT[0]+az*OUT[1],sd=Math.abs(ax*OUT[1]-az*OUT[0]),X=D[0]+OUT[0]*2.4,Z=D[1]+OUT[1]*2.4;/* round the bench beside the gate */if(this.st==='back')return(sd>.8&&fr<9?s.to(a,X,Z,.6,false):0)||s.to(a,D[0],D[1],.7,false)||(this.st='in',null);if(this.st==='in')return null;
    const q=this.goal();if(!q)return s.stand(a,D[0]+OUT[0]*9,D[1]+OUT[1]*9,'arms',dt);const d=hyp(q.x-a.w.x,q.z-a.w.z);
    if(this.b){const b=this.b;b.t+=dt;s.arms(a,true);if(a.rk){/* the arm goes back over the shoulder, then forward */const u=clamp(b.t/.3,0,1),f=clamp((b.t-.3)/.16,0,1),l=clamp((b.t-.55)/.25,0,1);s.arm(p,p.ik,.3-.16*f,1.32+.42*u-.42*f*f,.1-.32*u+.86*f,Math.min(1,u*2)*(1-l));s.arm(p,p.ik,-.2,1.25,.3,.7*(1-l))}
      if(!b.done&&b.t>.38){b.done=1;this.fly(a,q,d)}if(b.t>.8){this.b=null;if(a.rk)for(const k of p.ik)k.w=0}return s.stand(a,q.x,q.z,'arms',dt)}
    if(fr<1.9&&sd<1.6&&!this.b){const g=d>3?s.to(a,X,Z,.4,true):null;if(g){this.cd-=dt;return g}}if((this.cd-=dt)<0&&d<15&&this.S.some(e=>!e.on)){this.cd=d>7?rnd(1.6,2.6):rnd(.8,1.5);this.b={t:0};return s.stand(a,q.x,q.z,'arms',dt)}
    return d>5?s.to(a,q.x,q.z,4,true):s.stand(a,q.x,q.z,'talk',dt)}
  fly(a,q,d){const e=this.S.find(e=>!e.on);if(!e)return;const s=Math.sin(a.w.yaw),c=Math.cos(a.w.yaw),t=clamp(d/11,.22,1.3),x=a.p.x+s*.55-c*.15,y=a.p.y+1.62,z=a.p.z+c*.55+s*.15,r=.12+d*.035;e.on=1;e.t=0;e.hit=0;e.o.position.set(x,y,z);e.o.visible=true;e.v=[(q.x+q.vx*t*.8+rnd(-r,r)-x)/t,(q.y+rnd(.7,1.35)-y)/t+4.9*t,(q.z+q.vz*t*.8+rnd(-r,r)-z)/t];this.h.sfx('jump',.6)}
  stones(dt){const m=this.me;for(const e of this.S){if(!e.on)continue;const o=e.o.position,v=e.v;if((e.t+=dt)>7){e.on=0;e.o.visible=false;continue}if(e.on===2)continue;v[1]-=9.8*dt;o.x+=v[0]*dt;o.y+=v[1]*dt;o.z+=v[2]*dt;e.o.rotation.x+=dt*9;e.o.rotation.z+=dt*7;
      if(!e.hit){const l=hyp(v[0],v[2])||1,back=()=>{e.hit=1;v[0]*=-.2;v[2]*=-.2;v[1]=1};
        if(m.foot){if(!this.h.home()&&hyp(o.x-m.x,o.z-m.z)<.42&&o.y>m.y&&o.y<m.y+1.8){this.h.soc.h.nudge(v[0]/l*.22,v[2]/l*.22);this.h.soc.h.shake(.28);this.h.sfx('hit',.22);back()}}
        else if(!m.fly){const x=o.x-m.x,z=o.z-m.z;if(Math.abs(x*m.fx+z*m.fz)<m.hl&&Math.abs(x*m.lx+z*m.lz)<m.hw&&o.y<m.y+1.5&&o.y>m.y){this.h.soc.h.shake(.12);this.h.sfx('hit',.3);back()}}
        const g=this.g;if(!e.hit&&g!=='me'&&this.has(g)&&hyp(o.x-g.w.x,o.z-g.w.z)<.45&&o.y>g.w.y&&o.y<g.w.y+1.8){this.h.soc.say(g,W.ouch,2);this.h.sfx('hit',.15);back()}}
      const y=this.h.ground(o.x,o.z)+.05;if(o.y<y){o.y=y;if(v[1]<-1.6){v[1]*=-.32;v[0]*=.5;v[2]*=.5;e.hit=1}else e.on=2}}}
  /* a passer-by who comes to the gate and calls */
  visit(dt){const s=this.h.soc,t=this.h.town,D=this.D,v=this.v;if(v){const a=v.a;v.t+=dt;if(!this.has(a)||a.w.st==='down'||v.t>60||v.no>4){if(this.has(a)&&a.act===v.act)s.free(a);this.v=null;this.nv=8;return}if((v.pt=(v.pt||0)+dt)>1){v.pt=0;v.no=!v.w&&hyp(a.w.x-(v.x||0),a.w.z-(v.z||0))<.3?(v.no||0)+1:0;v.x=a.w.x;v.z=a.w.z}return}
    if(this.a||(this.nv-=dt)>0)return;this.nv=5;let b=null,bd=48;for(const a of t.L){if(!s.calm(a)||a.st==='spot'||a.keep||a.mate)continue;/* only from the street before the house: behind it there are walls */const x=a.w.x-D[0],z=a.w.z-D[1],f=x*OUT[0]+z*OUT[1],d=hyp(x,z);if(f<.8||f>14)continue;if(d<bd){bd=d;b=a}}if(!b){t.spawn({x:D[0],z:D[1]},true);this.nv=1.5;return}
    const X=D[0]+OUT[0]*1.9,Z=D[1]+OUT[1]*1.9,q=this.v={a:b,t:0,w:0};q.act=()=>{const g=s.to(b,X,Z,.7,false);if(g&&!q.w)return g;if(!q.w)s.say(b,W.knock,2.4);if((q.w+=this.dt)>1.8&&!this.a)this.come(b);if(q.w>3&&this.a&&this.g===b){this.v=null;this.nv=rnd(25,60);s.free(b,true);b.t=11}return s.stand(b,D[0],D[1],'wave',this.dt)};s.take(b,q.act)}
  update(dt,me,map,busy){this.dt=dt;this.me=me;this.time+=dt;const D=this.h.at(map);if(!D){if(this.a)this.gone();this.D=null;return}this.D=D;this.stones(dt);
    const d=hyp(me.x-D[0],me.z-D[1]),a=this.a;if(a){if(!this.has(a)){this.a=null;return}this.t+=dt;if(a.w.st==='down')return;
      if(this.st==='in'||this.st==='back'&&this.t>25||hyp(a.w.x-me.x,a.w.z-me.z)>150){this.gone();return}if(this.st!=='back'){if(this.st==='out'&&this.t>.6)this.st='run';if((this.sh-=dt)<0){this.sh=rnd(3,5);this.h.soc.say(a,W.go,2.3)}const q=this.goal();if(!q||busy||this.t>28||hyp(q.x-D[0],q.z-D[1])>(this.g==='me'?23:15)||hyp(a.w.x-D[0],a.w.z-D[1])>19)this.stop()}}
    /* the player: comes from further away and stays a moment */
    if(this.h.home()){this.in=true;this.near=0}else if(d>(me.foot?10:14))this.in=false;else if(!this.in&&!busy&&!me.fly&&!me.dead&&(me.foot?d<5:d<8&&me.v<1.5)&&Math.abs(me.y-this.h.ground(me.x,me.z))<2){if((this.near+=dt)>(me.foot?.7:1.6)&&(!this.a||this.st==='back')){this.near=0;if(this.a){this.g='me';this.st='run';this.t=0;this.cd=.5;this.in=true}else{this.come('me');if(this.a)this.in=true}}}else this.near=0;
    if(d<85&&!busy)this.visit(dt)}
}

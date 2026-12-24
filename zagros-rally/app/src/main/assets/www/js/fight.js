// What the player can do to others on foot: strike, throw a stone, take the pistol of a policeman who is down and shoot with it. Whoever loses all his strength is dead;
// js/law.js answers. Children can neither be aimed at nor hurt. h: soc, town, law, guns, stones, lf (js/life.js), S, body, screen, see, view() = yaw of the view, ready(), save, toast, sfx, buzz, pay in.
import {clamp} from './gfx.js';
const rnd=(a,b)=>a+Math.random()*(b-a),hyp=Math.hypot,pick=a=>a[Math.random()*a.length|0],$=i=>document.getElementById(i),fa=n=>String(Math.round(n)).replace(/\d/g,d=>'٠١٢٣٤٥٦٧٨٩'[d]);
const W={ouch:['ئای!','چی دەکەیت؟!','بەسە!','یارمەتیم بدەن!'],back:['ئێستا پیشانت دەدەم!','تۆ لێم دەدەیت؟!'],cop:['ڕاوەستە! تۆ دەستگیر کرایت!','هێرشی کردە سەر پۆلیس!']};
const CLIP=12;
export class Fight{
  constructor(h){this.h=h;this.time=0;this.b=null;this.cd=0;this.out=false;this.me_={p:null,am:0,self:1};this.loot=[];this.D=[];this.cc=-99;this.k_='';
    const on=(id,f)=>$(id).addEventListener('pointerdown',e=>{e.preventDefault();e.stopPropagation();f()});on('fa',()=>this.out?this.shoot():this.strike());on('fs',()=>this.stone());on('fw',()=>this.draw(!this.out));this.hold=0;$('fa').addEventListener('pointerdown',()=>this.hold=1);for(const n of['pointerup','pointercancel','pointerleave'])$('fa').addEventListener(n,()=>this.hold=0)}
  get n(){return this.h.S.gun|0}
  get armed(){return this.h.S.gun!==undefined&&this.h.S.gun!==null}
  cop(a){return!!a.cop||a.clip==='police'}
  can(a){return!a.kid&&a.st!=='out'&&!a.seat&&!(a.w.dead)}
  /* the one in front of the player: near the middle of the view, nothing in between */
  find(r,ang,down){const m=this.me,y=this.h.view(),vx=-Math.sin(y),vz=-Math.cos(y);let b=null,bs=1e9;for(const a of this.h.town.L){if(!this.can(a)||!down&&a.w.st==='down')continue;const x=a.w.x-m.x,z=a.w.z-m.z,d=hyp(x,z);if(d>r||d<.05||Math.abs(a.w.y-m.y)>4)continue;const e=Math.acos(clamp((x*vx+z*vz)/d,-1,1));if(e>ang&&d>1.3)continue;const s=d*(1+e*3)+(a.w.st==='down'?r*.4:0);if(s<bs&&(d<2||this.h.see(m,a.w))){bs=s;b=a}}return b}
  free_(){const m=this.me;return m&&m.foot&&!m.dead&&m.wk.st==='foot'&&this.h.ready()}
  face(a){const m=this.me,y=a?Math.atan2(a.w.x-m.x,a.w.z-m.z):this.h.view()+Math.PI;if(m.wk.v<.6||a)m.wk.yaw=y;return y}
  strike(){if(!this.free_()||this.b||this.cd>0)return;const a=this.find(1.75,1.2,true);if(a)this.face(a);this.b={k:'fist',t:0,l:this.lr=!this.lr,a,low:a&&a.w.st==='down'}}
  stone(){if(!this.free_()||this.b||this.cd>0)return;if(this.out)this.draw(false);const a=this.find(20,.6);this.face(a);this.b={k:'stone',t:0,a}}
  draw(v){if(v&&!this.armed)return;this.out=v;this.h.sfx('tap');if(!v){this.me_.am=0;this.rest()}this.ui()}
  rest(){const ik=this.me&&this.me.rd.p.ik;if(ik){ik[0].w=ik[1].w=0}}
  shoot(){if(!this.free_()||this.cd>0||this.b)return;if(!this.n){this.h.sfx('tap');this.cd=.3;this.h.toast('فیشەکت نەما','دەمانچەی پۆلیسێکی تر هەڵبگرە');return}
    const m=this.me,h=this.h,a=this.find(34,.42,true),y=this.face(a);this.cd=.42;h.S.gun--;this.sv=1;m.wk.yaw=y;this.me_.am=1;h.guns.shot(this.me_);h.soc.h.shake(.16);h.buzz(35);this.ui();const L=h.law;L.alarm(14);
    if(a){const x=a.w.x-m.x,z=a.w.z-m.z,d=hyp(x,z)||1;if(Math.random()<clamp(1.02-d*.02,.3,.96)*(m.wk.v>2?.7:1))this.hurt(a,3,x/d,z/d,'shot')}if(!L.w)this.crime(1,'تەقەت کرد')}
  crime(n,t){if(this.time-this.cc<4&&n<2)return;this.cc=this.time;this.h.law.crime(n,t)}
  /* somebody is hit; how: fist, stone, shot */
  hurt(a,v,ux,uz,how){if(!this.can(a))return;const h=this.h,s=h.soc,w=a.w,cop=this.cop(a),f=s.f;a.hp=(a.hp??(cop?7:5))-v;h.sfx('hit',how==='shot'?.4:.35);h.buzz(25);if(how!=='fist'||a.hp<3)h.lf.spray(w.x,w.y+(w.st==='down'?.3:1.2),w.z,ux*1.6,.5,uz*1.6,how==='shot'?12:5,h.now());h.town.P.stain(a.p,clamp(1-a.hp/(cop?7:5),0,.8));
    if(s.hail===a)s.hail=null;if(a.hp<=0){this.kill(a,ux,uz,cop);return}s.say(a,W.ouch,1.8);
    if(w.st==='foot'){if(a.spot&&!a.act){s.take(a,null)}const fr=Math.sin(w.yaw)*ux+Math.cos(w.yaw)*uz<0;if(how==='shot'||a.hp<=2){if(a.rk)for(const k of a.p.ik)k.w=0;w.knock(ux*2,uz*2,1.2,fr)}else{h.town.F.at(w.x,w.z);const o={x:w.x+ux*.2,z:w.z+uz*.2};h.town.F.push(o,w.y);w.x=o.x;w.z=o.z}}
    if(cop){h.law.alarm(20);h.law.join_(a);if(!(a.hc>this.time)){a.hc=this.time+9;this.h.law.crime(2,'لە پۆلیسێکت دا');s.say(a,W.cop,2.6)}return}
    if(a.gang)return;/* his quarrel with the player */if(f&&f.a===a){if(!f.fists)f.t0=s.time;f.fists++;f.next=Math.min(f.next,.9);if(w.st==='down'){f.cop=f.cop||s.time+rnd(6,10);s.over(f,'won')}return}
    const E=h.law.ev;if(E&&E.L.includes(a))return;s.rep(-.3);if(w.st==='down'){this.crime(1,how==='shot'?'تەقەت لە کەسێک کرد':'کەسێکت خستە زەوی');return}
    if(a.act&&!s.calm(a))return;if(!f&&how==='fist'&&a.k[0]!=='w'&&Math.random()<.55){s.begin(a,W.back,{fists:1,need:60});s.f.t0=s.time;s.f.next=.6}else{s.take(a,null);s.free(a,true);a.t=9;if(how==='stone'||Math.random()<.5)this.crime(1,'لە کەسێکت دا')}}
  kill(a,ux,uz,cop){const h=this.h,s=h.soc,L=h.law,w=a.w,f=s.f;if(f&&(f.a===a||f.W.includes(a))){f.how='';s.close(f)}if(L.ev&&L.ev.L.includes(a))L.end();L.fallen(a);if(a.mate||a.spot)s.take(a,null);s.arms(a,false);a.act=a.sa=a.g=a.b=null;a.gang=a.law=a.res=a.keep=a.ev=0;a.st='dead';w.st==='down'||w.knock(ux*2.2,uz*2.2,1.2,Math.sin(w.yaw)*ux+Math.cos(w.yaw)*uz<0);w.dead=true;a.dt_=this.time;this.D.push(a);s.say_=s.say_.filter(q=>q.a!==a);
    if(cop){const G=h.guns.drop(a);if(G)this.loot.push({G,x:0,z:0,a,t:0});a.cop=0;a.clip=null;L.kills=(L.kills||0)+1;L.crime(3,'پۆلیسێکت کوشت');L.alarm(40);h.toast('پۆلیسێکت کوشت','دەمانچەکەی لە تەنیشتیەتی')}else{L.kills=(L.kills||0)+1;s.rep(-1);L.crime(2,'کەسێکت کوشت')}
    for(const b of h.town.L)if(s.calm(b)&&!this.cop(b)&&!b.ev&&hyp(b.w.x-w.x,b.w.z-w.z)<18){s.take(b,null);s.free(b,true);b.t=6}}
  /* a pistol on the ground, or the pockets of somebody who is down */
  near_(){const m=this.me;if(!m||!this.free_())return null;for(const q of this.loot)if(q.x&&hyp(q.x-m.x,q.z-m.z)<2)return['gun',q];for(const a of this.h.town.L)if(a.w.st==='down'&&!a.rob&&!a.kid&&hyp(a.w.x-m.x,a.w.z-m.z)<1.7)return['rob',a];return null}
  buttons(){const q=this.near_();return q?[q[0]==='gun'?['l:pick','دەمانچەکە هەڵبگرە']:['l:rob','گیرفانی بگەڕێ']]:[]}
  do(k){const q=this.near_(),h=this.h;if(!q)return;if(q[0]==='gun'&&k==='pick'){const o=q[1];h.guns.scrap(o.G);this.loot.splice(this.loot.indexOf(o),1);h.S.gun=(this.n)+CLIP;this.sv=1;h.sfx('check');h.toast('دەمانچەت پێیە','فیشەک: '+fa(this.n));this.draw(true)}
    else if(q[0]==='rob'){const a=q[1],c=Math.round(rnd(1,7))*10;a.rob=1;h.soc.h.earn(c);h.sfx('coin');h.toast('+'+h.ku(c),'پارەی ناو گیرفانی');if(!a.w.dead)this.crime(1,'دزیت لە کەسێک کرد');h.law.trust(-2)}}
  /* arrested or dead: the pistol is gone */
  disarm(){if(!this.armed)return;this.h.S.gun=null;this.out=false;this.me_.am=0;this.rest();this.h.guns.take(this.me_);this.sv=1;this.ui()}
  ui(){const k=[this.out,this.n,this.armed].join();if(k===this.k_)return;this.k_=k;$('fw').hidden=!this.armed;$('fw').classList.toggle('on',this.out);$('fw').innerHTML='دەمانچە<b>'+fa(this.n)+'</b>';$('fa').textContent=this.out?'تەقە':'لێبدە';$('fa').classList.toggle('gun',this.out)}
  update(dt,me){this.me=me;this.time+=dt;this.cd-=dt;const h=this.h,b=this.b,p=me.rd.p,ik=p.ik,s=h.soc,G=h.guns,M=this.me_;this.ui();
    if(this.sv&&(this.st_=(this.st_||0)-dt)<0){this.st_=2;this.sv=0;h.save()}if(me.dead)this.disarm();
    if(this.armed){if(M.p!==p){G.take(M);M.p=p;G.give(M)}}
    const ok=this.free_();$('fk').hidden=!(me.foot&&h.ready());if(!ok){if(b)this.b=null;if(this.out&&M.am){M.am=0;if(!me.dead)this.rest()}}
    if(ok&&ik&&b){b.t+=dt;const a=b.a;if(b.k==='stone'){const u=clamp(b.t/.3,0,1),f=clamp((b.t-.3)/.16,0,1),l=clamp((b.t-.55)/.2,0,1);s.arm(p,ik,.3-.16*f,1.32+.42*u-.42*f*f,.1-.32*u+.86*f,Math.min(1,u*2)*(1-l));if(!b.done&&b.t>.38){b.done=1;const y=me.wk.yaw,q=a&&this.can(a)&&h.town.L.includes(a)?{x:a.w.x,y:a.w.y,z:a.w.z,vx:Math.sin(a.w.yaw)*a.w.v,vz:Math.cos(a.w.yaw)*a.w.v}:{x:me.x+Math.sin(y)*14,y:me.y,z:me.z+Math.cos(y)*14,vx:0,vz:0};h.stones.fly({w:me.wk,p,g:a||0,mine:1},q,hyp(q.x-me.x,q.z-me.z))}if(b.t>.75){this.b=null;this.rest();this.cd=.25}}
      else{if(b.low){const r=Math.sin(clamp(b.t/.42,0,1)*Math.PI);s.arm(p,ik,b.l?-.12:.12,1-.25*r,.25+.4*r,Math.min(1,r*2))}else s.blow(p,ik,b);if(!b.done&&b.t>.2){b.done=1;if(a&&this.can(a)&&h.town.L.includes(a)){const x=a.w.x-me.x,z=a.w.z-me.z,d=hyp(x,z)||1;if(d<1.8)this.hurt(a,1,x/d,z/d,'fist')}else h.sfx('jump',.5)}if(b.t>.45){this.b=null;this.rest()}}}
    else if(ok&&ik&&this.out){M.am=1;const a=this.tg;if(me.wk.v<.4){const y=a&&h.town.L.includes(a)?Math.atan2(a.w.x-me.x,a.w.z-me.z):h.view()+Math.PI,e=Math.atan2(Math.sin(y-me.wk.yaw),Math.cos(y-me.wk.yaw));me.wk.yaw+=clamp(e,-9*dt,9*dt)}s.arm(p,ik,.05,1.42,.46,1);s.arm(p,ik,-.05,1.38,.43,1);if(this.hold&&this.cd<-.05&&this.n)this.shoot()}
    /* a mark on the one who is aimed at */if((this.ft=(this.ft||0)-dt)<0){this.ft=.12;this.tg=ok&&this.out?this.find(34,.42,true):null}const e=$('aim'),t=this.tg,q=t&&t.p.vis&&h.screen(t.p.x,t.p.y+1.25,t.p.z);if(e.hidden===!!q)e.hidden=!q;if(q)e.style.transform=`translate(${q[0]|0}px,${q[1]|0}px) translate(-50%,-50%)`;
    for(let i=this.loot.length-1;i>=0;i--){const o=this.loot[i];o.t+=dt;if(!o.x&&o.t>.7){const w=o.a.w;o.x=w.x+.55;o.z=w.z+.35;o.G.position.set(o.x,h.ground(o.x,o.z)+.03,o.z);o.G.rotation.set(0,rnd(0,6),Math.PI/2)}if(o.t>240||hyp(o.G.position.x-me.x,o.G.position.z-me.z)>130){G.scrap(o.G);this.loot.splice(i,1)}}
    /* blood under the dead; after a while they are taken away */for(let i=this.D.length-1;i>=0;i--){const a=this.D[i];if(!h.town.L.includes(a)){this.D.splice(i,1);continue}if(!a.pl&&a.w.rest>.1){a.pl=1;h.lf.mark(a.w.x,a.w.z,a.w.y,.15,0,1.1,.26)}const d=hyp(a.w.x-me.x,a.w.z-me.z);if((this.time-a.dt_>70||this.D.length>6)&&d>30||this.time-a.dt_>240){h.town.drop(a);this.D.splice(i,1)}}}
}

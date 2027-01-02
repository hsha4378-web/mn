// Boxing: the player's fists. A tap strikes; taps in a row make a series (left straight, right straight, hook, uppercut), the other button holds the guard up.
// Nobody dies of it: whoever has had enough goes down, stays there a while and gets up again. Weapons are for hunting only (js/hunt.js) and never work on people.
// h: what main.js lends (see FGT there); the arms themselves are moved by js/social.js.
import {more} from './jokes.js';
import {clamp} from './gfx.js';
const rnd=(a,b)=>a+Math.random()*(b-a),hyp=Math.hypot,$=i=>document.getElementById(i);
const W={ouch:['ئای!','بەسە!','چی دەکەیت؟'],back:['ئەوە بۆ تۆ!','وەرە!','ئێستا پیشانت دەدەم!'],cop:['ڕاوەستە! لە پۆلیس دەدەیت؟','دەستگیر کرایت!']};
more(W,{ouch:'ouch',back:'back'});
/* t = length, hit = the moment it lands, v = how hard, l = left hand. SER: series of blows; each new one begins differently, so that single taps vary too */
export const PUNCH={jab:{t:.36,hit:.14,v:.8,l:1},cross:{t:.44,hit:.18,v:1.1},hook:{t:.5,hit:.21,v:1.4,l:1},rhook:{k:'hook',t:.52,hit:.22,v:1.5},upper:{t:.54,hit:.24,v:1.7},body:{t:.48,hit:.2,v:1.2,l:1},over:{t:.56,hit:.25,v:1.6}};
const SER=[['jab','cross','hook','upper'],['cross','hook','over'],['body','rhook','jab','cross'],['jab','jab','cross','body','upper'],['hook','cross','body','over'],['upper','hook','rhook']];
export class Fight{
  constructor(h){this.h=h;this.time=0;this.b=null;this.cd=0;this.n=0;this.sr=0;this.r=0;this.lt=-9;this.q=0;this.guard=0;this.g=0;this.cc=-99;this.no=0;this.kd='';
    const on=(id,f,up)=>{const e=$(id);let p=null;e.addEventListener('pointerdown',q=>{q.preventDefault();q.stopPropagation();p=q.pointerId;try{e.setPointerCapture(p)}catch(z){}e.classList.add('on');f()});for(const n of['pointerup','pointercancel','lostpointercapture'])e.addEventListener(n,()=>{if(p===null)return;p=null;e.classList.remove('on');up&&up()})};
    on('fa',()=>this.strike());on('fa2',()=>{if(!this.h.play(2))this.guard=1},()=>{this.guard=0})}
  /* his hands are up: a blow does little */
  get safe(){return this.g>.6&&!this.b}
  cop(a){return!!a.cop||a.clip==='police'}
  can(a){return!a.kid&&a.st!=='out'&&!a.seat}
  /* the one in front of the player: near the middle of the view, nothing in between */
  find(r,ang){const m=this.me,y=this.h.view(),vx=-Math.sin(y),vz=-Math.cos(y);let b=null,bs=1e9;for(const a of[...this.h.town.L,...this.h.mates()]){if(!this.can(a)||a.w.st==='down')continue;const x=a.w.x-m.x,z=a.w.z-m.z,d=hyp(x,z);if(d>r||d<.05||Math.abs(a.w.y-m.y)>1.5)continue;const e=Math.acos(clamp((x*vx+z*vz)/d,-1,1));if(e>ang&&d>1.3)continue;const s=d*(1+e);if(s<bs){bs=s;b=a}}return b}
  free_(){const m=this.me;return!!m&&m.foot&&!m.dead&&m.wk.st==='foot'&&this.h.ready()}
  strike(){if(this.h.play(1))return;if(!this.free_())return;if(this.b){if(this.b.t>.1)this.q=1;return}if(this.cd>0)return;
    const a=this.find(2.3,1.2),m=this.me,y=a?Math.atan2(a.w.x-m.x,a.w.z-m.z):this.h.view()+Math.PI;if(m.wk.v<.6||a)m.wk.yaw=y;
    if(this.time-this.lt<1&&this.n+1<SER[this.sr].length)this.n++;else{this.n=0;this.sr=(this.sr+1+Math.floor(Math.random()*(SER.length-1)))%SER.length}this.lt=this.time;const k=SER[this.sr][this.n],P=PUNCH[k];
    /* he steps in when the other is an arm's length too far */const d=a?hyp(a.w.x-m.x,a.w.z-m.z):0;this.no++;this.kd=k;this.b={k,...P,t:0,T:P.t,l:!!P.l,a,mv:a?clamp(d-1.02,0,.7):.1,yw:y};this.h.sfx('jump',.18)}
  crime(n,t){if(this.time-this.cc<4&&n<2)return;this.cc=this.time;this.h.law.crime(n,t)}
  /* somebody is hit by a fist */
  hurt(a,v,ux,uz,b){if(!this.can(a)||a.w.st==='down')return;if(a.mate){/* a friend online: his own phone decides what it does to him */const p=a.p,h=this.h;if(p&&b){p.jo=b.k==='body'?.5:b.k==='upper'?-.5:b.k==='hook'?-.14:-.32;p.ct=b.k==='hook'?(b.l?-.8:.8):(b.l?-.25:.25)}h.sfx('hit',.25+v*.1);h.buzz(18+v*12);h.shake(.05+v*.05);h.duel(a.mate,{k:b?b.k:'jab',l:b&&b.l?1:0,v,x:ux,z:uz});return}const h=this.h,s=h.soc,w=a.w,cop=this.cop(a),f=s.f,full=cop?9:6;if(a.gd&&f&&f.a===a){/* into his guard */h.sfx('hit',.14);h.buzz(12);a.gd=0;f.next=Math.min(f.next,.5);return}a.hp=Math.min(full,(a.ht===undefined?full:a.hp+(this.time-a.ht)*.12))-v;a.ht=this.time;if(b){/* the head flies back, to the side, or he bends over */a.p.jo=b.k==='body'?.5:b.k==='upper'?-.5:b.k==='hook'?-.14:-.32;a.p.ct=b.k==='hook'?(b.l?-.8:.8):(b.l?-.25:.25)}h.wrong(a);h.sfx('hit',.25+v*.1);h.buzz(18+v*12);h.shake(.05+v*.05);
    if(s.hail===a)s.hail=null;s.say(a,W.ouch,1.6);if(a.spot&&!a.act)s.take(a,null);const out=a.hp<=0;
    if(out){a.hp=full*.6;if(a.rk)for(const k of a.p.ik)k.w=0;w.stay=rnd(3,6);w.knock(ux*2,uz*2,1.1,Math.sin(w.yaw)*ux+Math.cos(w.yaw)*uz<0);h.shake(.3)}
    else{/* a step back */h.town.F.at(w.x,w.z);const o={x:w.x+ux*.13*v,z:w.z+uz*.13*v};h.town.F.push(o,w.y);w.x=o.x;w.z=o.z;w.sg=1}
    if(cop){h.law.alarm(20);h.law.join_(a);if(!(a.hc>this.time)){a.hc=this.time+9;h.law.crime(2,'لە پۆلیسێکت دا');s.say(a,W.cop,2.6)}return}
    if(f&&f.a===a){if(!f.fists)f.t0=s.time;f.fists++;f.next=Math.min(f.next,.9);if(!f.bully)s.rep(-.2);if(out){f.cop=f.cop||s.time+rnd(6,10);s.over(f,'won')}return}
    const E=h.law.ev;if(E&&E.L.includes(a))return;s.rep(-.3);if(out){this.crime(1,'کەسێکت خستە زەوی');return}if(a.act&&!s.calm(a))return;
    if(!f&&(a.k||'m')[0]!=='w'&&Math.random()<.6){s.begin(a,W.back,{fists:1,need:60});if(s.f){s.f.t0=s.time;s.f.next=.6}}else{s.take(a,null);s.free(a,true);a.t=9;if(Math.random()<.5)this.crime(1,'لە کەسێکت دا')}}
  rest(){const rd=this.me&&this.me.rd;if(rd)rd.clear()}
  update(dt,me){this.me=me;this.time+=dt;this.cd-=dt;const h=this.h,p=me.rd.p,s=h.soc,ok=this.free_(),hid=!(me.foot&&h.ready());if($('fk').hidden!==hid)$('fk').hidden=hid;
    if(!ok){if((this.b||this.g>0||this.r>0)&&me.foot&&!me.dead&&me.wk.st!=='climb')this.rest();this.b=null;this.g=this.r=0;this.q=0;p.pb=null;return}
    const b=this.b;this.g=clamp(this.g+(this.guard?dt:-dt)*6,0,1);/* after a blow the fists stay up for a moment */this.r=clamp(this.r+(this.time-this.lt<1.7&&me.wk.v<2.6?dt*12:-dt*4),0,1);const g=Math.max(this.g,this.r);
    if(b){b.t+=dt;if(b.mv&&b.t<b.hit+.04){const q=b.mv*dt/(b.hit+.04);me.wk.move(Math.sin(b.yw)*q,Math.cos(b.yw)*q,.44)}s.punch(p,p.ik,b,g);if(!b.done&&b.t>b.hit){b.done=1;const a=b.a&&(b.a.mate?h.mates().includes(b.a):h.town.L.includes(b.a))?b.a:this.find(1.7,.9);if(a){const x=a.w.x-me.x,z=a.w.z-me.z,d=hyp(x,z)||1;if(d<1.75)this.hurt(a,b.v,x/d,z/d,b)}}
      if(b.t>b.T){this.b=null;this.cd=b.v>1.55?.06:.02;s.guard(p,p.ik,g,this.time);if(this.q){this.q=0;this.strike()}}}
    else if(g>0){s.guard(p,p.ik,g,this.time);if(g<=.02)this.rest()}
    else if(this.wg)this.rest();this.wg=g>0}
}

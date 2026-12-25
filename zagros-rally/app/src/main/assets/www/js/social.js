// What people think of the player: they get angry when a car comes too close, others gather round, it can end in an apology or in pushing and fists; and taxi passengers.
// Only people of town.js near the player are used. The fists of the player: js/fight.js. h: what main.js lends (see SOC there).
import {clamp,lerp} from './gfx.js';
import {Walker} from './walk.js';
import {Rider,spots} from './rider.js';
import {said,voice} from './audio.js';
import {JOKES,EXTRA,WOMEN,ALT,turn,more} from './jokes.js';
/* the voices of snd/voice.bin: five men, two women, a policeman */
const MEN_=['m1','m2','m3','m4','m5'],WOM=['f1','f2'],OWN=new WeakMap();
const rnd=(a,b)=>a+Math.random()*(b-a),pick=a=>a[Math.random()*a.length|0],hyp=Math.hypot;
const T={near:['هێواش! ئاگات لە خەڵک بێت!','کوێر نیت؟ ئێمە لێرەین!','وەرە خوارەوە فێری لێخوڕینت بکەم!','ئەمە شەقامە، پێشبڕکێ نییە!'],come:['دابەزە با قسە بکەین!','ئەوە چی دەکەیت؟','خەریک بوو بمکوژیت!'],hit:['ئای! لێت دام!','بە سەیارە لە خەڵک دەدەیت؟'],crowd:['چی بووە؟','ئەمە کێیە وا لێدەخوڕێت؟','بەسە، شەڕ مەکەن!','هەموو ڕۆژێک وایە','وەرن بزانن چی بووە'],ok:['باشە، ئەم جارە لێت خۆش بووم','قەیناکە، بەڵام ئاگات لە خۆت بێت'],no:['لێبوردن بەس نییە!','نا، وا بە ئاسانی نابێت!'],paid:['باشە، تەواو. خوا لەگەڵت بێت'],mid:['بەسە! نەفرەت لە شەیتان بکەن!','ئێوە هەموو خەڵکی یەک شارن، بەسە!'],away:['ڕای کرد! بزانە!','جارێکی تر بتبینمەوە!'],lost:['بەسە، بەسە!'],hello:['سڵاو!','سڵاو، چۆنیت؟','ماندوو نەبیت!'],bad:['ئەوە هەمان شۆفێرەکەیە…','ئاگات لەوە بێت'],hail:['تەکسی!','تەکسی! ڕاوەستە!'],soft:['هێواشتر تکایە!','ئۆقرەت هەبێت، پەلەمان نییە','دڵم تێک چوو!'],in:['سڵاو، بمبە بۆ '],bye:['دەستت خۆش بێت!','زۆر سوپاس، خوا لەگەڵت بێت'],nopay:['پارەت نادەمێ، خەریک بوو بمانکوژیت!']};
more(T,{near:'near',come:'come',hit:'hit',crowd:'crowd',ok:'ok',no:'no',paid:'paid',mid:'mid',away:'away',lost:'lost'});for(const k in EXTRA)if(T[k]||k==='chat'||k==='bazaar')T[k]=[...(T[k]||[]),...EXTRA[k]];for(const k in WOMEN)if(T[k])ALT.set(T[k],WOMEN[k]);ALT.set(JOKES.car,WOMEN.car);
export class Social{
  constructor(town,h){this.t=town;this.h=h;this.time=0;this.f=null;this.ride=null;this.hail=null;this.ht=4;this.B=[];this.say_=[];this.cool=0;this.hi=5;this.box=document.getElementById('soc');for(let i=0;i<4;i++){const e=document.createElement('span');e.className='say';e.hidden=true;document.getElementById('hud').appendChild(e);this.B.push(e)}
    this.box.onpointerdown=e=>{const b=e.target.closest('button');if(b){e.preventDefault();e.stopPropagation();this.do(b.dataset.k)}}}
  /* ── words over a head ── */
  say(a,L,t=2.6,s=''){const p=a.p||a,w=/^w/.test(p.k||a.k||'');if(w)L=ALT.get(L)||L;if(!p.vc)p.vc=[pick(w?WOM:MEN_),rnd(.94,1.06)];let who=a.cop?'p':p.vc[0];
    if(typeof L!=='string'){/* rather one that is recorded in his own voice */let o=OWN.get(L);if(!o||o.n!==L.length)OWN.set(L,o={n:L.length});const q=o[who]||said(L[0])&&(o[who]=L.filter(x=>said(x,who)));L=turn(q&&q.length?q:L)}
    if(!said(L,who)){const q=(said(L)||[]).filter(k=>(k[0]==='f')===w);who=q[0]}
    let n=0;if(who&&!a.kid){const[d,e]=this.h.ear(p.x,p.y+1.6,p.z);n=voice(p,L,who,a.seat?.9:Math.min(1,6/(d+1))*clamp((60-d)/25,0,1),a.seat?.25:e,p.vc[1])}
    t=Math.max(t,1.3+L.length*.055,n+.4);/* long enough to be read and heard */this.say_=this.say_.filter(q=>q.a!==a);if(this.say_.length>3)this.say_.shift();this.say_.push({a,x:L+s,t})}
  /* the sellers of the bazaar call out now and then */
  market(dt,m){if((this.mk=(this.mk||6)-dt)>0)return;this.mk=2;if(this.f||this.t.late||this.t.w.m.bz(m.x,m.z)<.3)return;const L=this.t.L.filter(a=>this.calm(a)&&a.st==='spot'&&!a.cop&&!/^w/.test(a.p.k)&&hyp(a.w.x-m.x,a.w.z-m.z)<24);if(!L.length)return;this.mk=rnd(11,22);this.say(pick(L),T.bazaar,2.4)}
  words(dt){let i=0;for(const q of this.say_){q.t-=dt;if(q.t<=0)continue;const p=q.a.p,s=this.h.screen(p.x,p.y+(q.a.seat?1.25:2.0),p.z),e=this.B[i];if(!s||!p.vis&&!q.a.seat)continue;i++;if(e.hidden)e.hidden=false;if(e.textContent!==q.x)e.textContent=q.x;e.style.transform=`translate(${s[0]|0}px,${s[1]|0}px) translate(-50%,-100%) scale(${clamp(1.25-s[2]*.014,.62,1.1).toFixed(2)})`}for(;i<4;i++)if(!this.B[i].hidden)this.B[i].hidden=true;this.say_=this.say_.filter(q=>q.t>0)}
  ui(L){const k=L.map(q=>q[0]).join();if(k===this.k_)return;this.k_=k;this.box.hidden=!L.length;this.box.innerHTML=L.map(([k,t,c])=>`<button data-k="${k}" class="${c||''}">${t}</button>`).join('')}
  /* ── arms: a target for the right or left hand, before the chest (+z), beside it (x to the right) and up ── */
  arm(p,ik,x,y,z,w){const s=Math.sin(p.yaw),c=Math.cos(p.yaw),k=x>=0?ik[1]:ik[0];k.p[0]=p.x-c*x+s*z;k.p[1]=p.y+y;k.p[2]=p.z+s*x+c*z;k.d[0]=-c*(x>=0?.6:-.6);k.d[1]=-1;k.d[2]=s*(x>=0?.6:-.6);k.w=w;k.q=null;k.n=0}
  arms(a,on){const p=a.p;if(on&&!p.ik)a.rk=new Rider(this.t.P,p);else if(!on&&a.rk){p.ik=p.mod=p.after=null;a.rk=null}}
  /* a blow or a push: q runs from 0 to 1 */
  blow(p,ik,b){const e=b.t/.42,r=Math.sin(clamp(e,0,1)*Math.PI);if(b.k==='push'){this.arm(p,ik,.17,1.28,.2+.42*r,Math.min(1,r*2));this.arm(p,ik,-.17,1.28,.2+.42*r,Math.min(1,r*2));p.sp=r*.22}else this.punch(p,ik,{k:b.kd||(b.kd=pick(['jab','cross','hook'])),t:b.t,T:.45,hit:.2,l:b.l},0)}
  /* one punch: fast out, slower back; the chest turns with it, the other hand stays before the chin */
  punch(p,ik,b,g){p.fi=1;const q=b.l?-1:1,u=b.t<b.hit?b.t/b.hit:clamp(1-(b.t-b.hit)/(b.T-b.hit),0,1),r=b.t<b.hit?u*u*(3-2*u):u*u*(3-2*u),w=Math.min(1,b.t/.05,(b.T-b.t)/.08+(g||0));
    if(b.k==='hook')this.arm(p,ik,(.42-.4*r)*q,1.36+.08*r,.2+.38*r,w);else if(b.k==='upper')this.arm(p,ik,(.2-.12*r)*q,1.02+.5*r,.22+.3*r,w);else this.arm(p,ik,(.15-.11*r)*q,1.42+.04*r,.22+.52*r,w);
    this.arm(p,ik,-.12*q,1.42,.24,w);p.ct=q*(b.k==='jab'?.32:b.k==='cross'?.55:.62)*r*w}
  /* both fists before the face */
  guard(p,ik,w,t){p.fi=1;const y=.012*Math.sin(t*7);this.arm(p,ik,.1,1.46+y,.25,w);this.arm(p,ik,-.1,1.48-y,.27,w)}
  /* ── who takes part ── */
  take(a,act){if(a.mate){a.mate.mate=null;a.mate.st='walk';a.mate=null}if(a.spot){this.t.used.delete(a.spot);a.spot=null;a.sit=0;a.home=null}a.st='walk';a.dt=0;a.act=act}
  free(a,flee){a.act=null;this.arms(a,false);a.p.hy=0;a.gd=0;a.cl_='';if(a.w.st!=='down'){a.st=flee?'flee':'walk';a.t=2.5}a.e=null;a.ang=0}
  calm(a){return!a.act&&!a.kid&&a.w.st==='foot'&&a.st!=='out'&&a.st!=='flee'&&!(a.sit&&a.st==='spot')}
  /* stand still, look at a point, with a clip */
  stand(a,x,z,clip,dt){const w=a.w,e=Math.atan2(Math.sin(Math.atan2(x-w.x,z-w.z)-w.yaw),Math.cos(Math.atan2(x-w.x,z-w.z)-w.yaw));if(Math.abs(e)>(a.trn?.08:.4)&&w.st==='foot'){/* he turns with small steps */a.trn=1;a.cl_='';w.yaw+=clamp(e,-3.4*dt,3.4*dt);this.t.P.go(a.p,.5);return null}a.trn=0;w.yaw+=clamp(e,-1.5*dt,1.5*dt);if(a.cl_!==clip){a.cl_=clip;this.t.P.play(a.p,clip,.3)}return null}
  to(a,x,z,near,run){const ex=x-a.w.x,ez=z-a.w.z,l=hyp(ex,ez);if(l<near)return null;a.cl_='';return[ex/l,ez/l,run&&l>near+1.5?.9:.5,run]}
  /* a car that comes too close, or a horn */
  cars(dt,me){if(me.foot||me.fly||this.cool>this.time)return;const bx=me.x,bz=me.z;for(const a of this.t.L){if(!this.calm(a))continue;const ex=a.w.x-bx,ez=a.w.z-bz;if(Math.abs(ex)+Math.abs(ez)>12||Math.abs(a.p.y-me.y)>2)continue;const f=ex*me.hx+ez*me.hz,s=-ex*me.hz+ez*me.hx,d=hyp(Math.max(0,Math.abs(f)-me.hl),Math.max(0,Math.abs(s)-me.hw));if(a.hot>this.time)continue;
      if(d<1.15&&me.v>4.5){a.hot=this.time+2.5;a.ang=(a.ang||0)+.35+me.v*.03}else if(d<.8&&me.v>.4&&f*me.dir>0){a.hot=this.time+1.6;a.ang=(a.ang||0)+.4}else continue;
      if(a.ang>=.95)this.begin(a,T.come);else{this.take(a,()=>{a.sh-=dt_;if(a.sh<0){const q=a.ang;this.free(a);a.ang=q;return null}const m=this.me;this.arms(a,true);if(a.rk)this.arm(a.p,a.p.ik,.34,1.62+.1*Math.sin(this.time*17),.3,1);return this.stand(a,m.x,m.z,'talk',dt_)});a.sh=2.6;this.say(a,T.near)}}}
  honk(){const m=this.me;if(!m||m.foot)return;for(const a of this.t.L)if(this.calm(a)&&hyp(a.w.x-m.x,a.w.z-m.z)<9&&Math.random()<.35)a.ang=(a.ang||0)+.25}
  /* knocked down by the player's car */
  hit(a,v){this.rep(-.6);this.h.law.trust(-4);if(a.kid||a.cop||a.ev){this.h.law.crime(a.kid?2:1,a.cop?'لە پۆلیسێکت دا':'لە کەسێکت دا');return}if(this.f&&this.f.a!==a){return}if(!this.f)this.begin(a,T.hit);this.f.hurt=v;this.f.need=v>7?120:60;this.f.cop=v>7?this.time+rnd(9,14):0}
  rep(d){const S=this.h.S;S.rep=clamp((S.rep||0)+d,-5,5)}
  begin(a,words,o){if(this.f)return;this.arms(a,false);const f=this.f={a,t:0,st:'come',W:[],hp:3,me:4,need:40,next:3,calls:0,cop:0,fists:0,...o};this.take(a,()=>this.angry(a,f));this.say(a,words,3.2);
    /* those who are near come and look */const m=this.me;f.more=.8;f.N=[3,4,6,8][m.q]}
  gather(f,dt){const m=this.me,a=f.a;f.more-=dt;if(f.more<0&&f.W.length<f.N&&f.st!=='end'){f.more=.7;let b=null,bd=34;for(const q of this.t.L){if(q===a||!this.calm(q))continue;const d=hyp(q.w.x-a.w.x,q.w.z-a.w.z);if(d<bd){bd=d;b=q}}if(!b&&f.calls++<14)this.t.spawn({x:a.w.x,z:a.w.z},true);if(b){const i=f.W.length;f.W.push(b);b.ph=i*2.4+rnd(-.2,.2);b.cr=rnd(2.9,4.2);b.lk=rnd(2,7);this.take(b,()=>this.watch(b,f));if(i<2||Math.random()<.4)this.say(b,T.crowd,2.4)}}}
  watch(b,f){const a=f.a,m=this.me,X=(a.w.x+m.x)/2,Z=(a.w.z+m.z)/2,R=b.cr+(m.foot?0:m.hw+.8);if(b.mid){const g=this.to(b,X,Z,.55,true);if(g)return g;this.arms(b,true);if(b.rk){this.arm(b.p,b.p.ik,.6,1.3,.12,1);this.arm(b.p,b.p.ik,-.6,1.3,.12,1)}return this.stand(b,m.x,m.z,'talk',dt_)}
    const g=this.to(b,X+Math.cos(b.ph)*R,Z+Math.sin(b.ph)*R,b.near?1.6:.5,true);if(g){b.near=0;return g}b.near=1;if((b.lk-=dt_)<0){b.lk=rnd(4,9);b.cn=pick(['look','arms','phone','talk','listen']);if(Math.random()<.4)this.say(b,T.crowd,2.2)}return this.stand(b,a.w.x,a.w.z,b.cn||'look',dt_)}
  /* the angry one */
  angry(a,f){const m=this.me,p=a.p;if(f.st==='end')return this.stand(a,m.x,m.z,'arms',dt_);const d=hyp(m.x-a.w.x,m.z-a.w.z),reach=m.foot?1.0:m.hw+.75;let tx=m.x,tz=m.z;
    if(!m.foot){/* beside the driver's door; round the front of the car when he is on the other side */tx=m.x+m.lx*(m.hw+.7);tz=m.z+m.lz*(m.hw+.7);const side=(a.w.x-m.x)*m.lx+(a.w.z-m.z)*m.lz;if(side<m.hw*.6&&Math.abs((a.w.x-m.x)*m.fx+(a.w.z-m.z)*m.fz)<m.hl+.5){tx=m.x+m.fx*(m.hl+.9)+m.lx*Math.min(side+1.5,m.hw+.8);tz=m.z+m.fz*(m.hl+.9)+m.lz*Math.min(side+1.5,m.hw+.8)}}
    const far=m.foot?d:hyp(tx-a.w.x,tz-a.w.z);f.far=far;f.d=d;
    if(f.b){/* his own blow */a.gd=0;f.b.t+=dt_;this.arms(a,true);if(a.rk)this.blow(p,p.ik,f.b);if(!f.b.done&&f.b.t>.2){f.b.done=1;if(m.foot&&d<1.35&&m.wk.st==='foot'&&this.h.law.h.fight().safe){/* caught with the guard */this.h.sfx('hit',.14);this.h.shake(.1)}else if(m.foot&&d<1.35&&m.wk.st==='foot'){this.h.sfx('hit',.35);this.h.shake(.35);const n=hyp(m.x-a.w.x,m.z-a.w.z)||1,ux=(m.x-a.w.x)/n,uz=(m.z-a.w.z)/n;if(--f.me<=0){f.me=4;f.fists+=9;m.wk.knock(ux*2.4,uz*2.4,1.3,Math.sin(m.wk.yaw)*ux+Math.cos(m.wk.yaw)*uz<0);this.over(f,'lost')}else this.h.nudge(ux*.35,uz*.35)}else if(!m.foot&&far<1.2)this.h.sfx('hit',.18)}if(f.b.t>.45){f.b=null;if(a.rk)for(const k of p.ik)k.w=0}return this.stand(a,m.x,m.z,'arms',dt_)}
    if(far>reach+(f.close?.6:.05)){f.close=0;if(a.rk)for(const k of p.ik)k.w=0;return this.to(a,tx,tz,m.foot?.9:.35,true)}f.close=1;
    if((f.next-=dt_)<0){f.next=f.fists?rnd(1.1,2):rnd(3.5,6);if(f.fists&&m.foot)f.b={k:Math.random()<.25?'push':'fist',t:0,l:Math.random()<.4};else if(f.bully&&m.foot&&f.t>11&&!f.fists){f.fists=1;f.t0=this.time;f.next=.8;this.say(a,JOKES.strike,2)}else if(!m.foot&&Math.random()<.6){f.b={k:'push',t:0};this.say(a,T.come,2.4)}else this.say(a,f.bully?JOKES.bullyon:f.car?JOKES.car:Math.random()<.5?T.come:T.near,2.4)}
    this.arms(a,true);if(a.rk){if(f.fists){if((f.gt=(f.gt??1)-dt_)<0){a.gd=a.gd?0:1;f.gt=a.gd?rnd(.7,1.5):rnd(1.2,2.6)}if(a.gd)this.guard(p,p.ik,1,this.time);else{p.fi=1;this.arm(p,p.ik,.17,1.36,.3,1);this.arm(p,p.ik,-.17,1.32,.34,1)}}else{p.ik[0].w=0;this.arm(p,p.ik,.3,1.5+.09*Math.sin(this.time*11),.38,.9)}}return this.stand(a,m.x,m.z,f.fists?'arms':'talk',dt_)}
  /* the player's answers */
  do(k){if(k[1]===':'){this.h.law.do(k);this.k_='-';return}const f=this.f,m=this.me;if(!f||f.st==='end')return;const a=f.a;if(k==='sorry'){f.asked=(f.asked||0)+1;const p=(f.hurt?.15:.55)+(this.h.S.rep||0)*.05-(f.fists?.35:0)-f.asked*.12+.15-(f.hard||0);if(Math.random()<p)this.over(f,'ok');else{this.say(a,T.no,2.6);f.next=Math.min(f.next,2)}this.h.sfx('tap')}
    else if(k==='pay'){if(!this.h.pay(f.need)){this.h.sfx('no');return}this.over(f,'paid')}
    else if(!this.mb&&m.foot&&m.wk.st==='foot'){this.mb={k:'push',t:0,l:(this.lr=!this.lr)};m.wk.yaw=Math.atan2(a.w.x-m.x,a.w.z-m.z)}}
  mine(dt){const b=this.mb,m=this.me,f=this.f,ik=m.rd.p.ik;if(!b)return;b.t+=dt;if(!m.foot||m.wk.st!=='foot'){this.mb=null;return}if(ik)this.blow(m.rd.p,ik,b);if(!b.done&&b.t>.2){b.done=1;const a=f&&f.a;if(a&&f.st!=='end'&&a.w.st==='foot'){const ex=a.w.x-m.x,ez=a.w.z-m.z,l=hyp(ex,ez)||1;if(l<1.6){this.h.sfx('hit',.35);this.h.buzz(30);if(!f.bully)this.rep(-.15);if(!f.fists)f.t0=this.time;f.fists++;f.next=Math.min(f.next,.9);const u=.5;this.t.F.at(a.w.x,a.w.z);const o={x:a.w.x+ex/l*u,z:a.w.z+ez/l*u};this.t.F.push(o,a.w.y);a.w.x=o.x;a.w.z=o.z;}}}if(b.t>.45){this.mb=null;if(ik)for(const k of ik)k.w=0}}
  over(f,how){if(f.st==='end')return;f.st='end';f.end=how==='won'?4.5:how==='away'?.5:2.2;const a=f.a;if(f.bully&&(how==='away'||how==='call'))this.say(a,[how==='call'?'باشە، باشە، دەڕۆم!':'بڕۆ، ترسنۆک!'],3);else if(T[how])this.say(a,T[how],3);if(how==='ok')this.rep(.25);if(how==='paid')this.rep(.4);if(how==='away'&&!f.bully)this.rep(-.5);this.h.law.over(f,how);this.cool=this.time+7;if(f.cop&&how!=='won'&&how!=='away')f.cop=0;f.how=how;if(a.rk)for(const k of a.p.ik)k.w=0}
  quarrel(dt){const f=this.f,m=this.me;if(!f){this.ui(this.h.law.buttons());return}f.t+=dt;const a=f.a,L=this.t.L;if(!L.includes(a)){this.close(f);return}this.gather(f,dt);
    /* police after a bad accident or when somebody was struck down */
    if(f.cop&&this.time>f.cop){f.cop=0;if(hyp(m.x-a.w.x,m.z-a.w.z)<45){this.h.law.crime(1,'خەڵک پۆلیسیان بانگ کرد')}}
    if(f.st==='end'){this.ui([]);if((f.end-=dt)<0)this.close(f);return}
    if(a.w.st==='down'){this.ui([]);if(hyp(m.x-a.w.x,m.z-a.w.z)>40)this.over(f,'away');return}
    if(f.fists&&!f.mid&&(f.fists>5||this.time-(f.t0||0)>11)){const b=f.W.find(q=>q.near)||f.W[0];if(b){f.mid=1;f.mt=2.4;b.mid=1;this.say(b,T.mid,3)}else if(f.fists>8)this.over(f,'ok')}if(f.mid&&(f.mt-=dt)<0){this.over(f,'mid');return}
    const d=f.d||hyp(m.x-a.w.x,m.z-a.w.z);if(d>28||f.t>8&&d>16&&m.v>5){this.over(f,'away');return}if(f.t>45&&!f.fists){this.over(f,'ok');return}
    this.ui(f.bully?d<6?[['sorry','هێمنی بکەرەوە'],['l:bully','پۆلیس بانگ بکە'],...(m.foot?[['push','پاڵی پێوە بنێ','r']]:[])]:[]:d<6?[['sorry','داوای لێبوردن'],['pay',`${this.h.ku(f.need)} بدە و تەواو`],...(m.foot?[['push','پاڵی پێوە بنێ','r']]:[])]:[])}
  close(f){for(const b of[f.a,...f.W]){b.mid=b.near=0;if(b.act)this.free(b,b===f.a&&f.how==='won')}this.f=null;this.mb=null;this.ui([])}
  /* somebody says hello, or remembers */
  hello(dt,m){if(!m.foot||this.f||(this.hi-=dt)>0)return;this.hi=1;for(const a of this.t.L)if(this.calm(a)&&a.st==='walk'&&!(a.hs>this.time)&&hyp(a.w.x-m.x,a.w.z-m.z)<5){const r=this.h.S.rep||0;a.hs=this.time+90;this.hi=rnd(8,18);const bad=r<-1.2;a.sh=2;this.take(a,()=>{if((a.sh-=dt_)<0){this.free(a);return null}return this.stand(a,m.x,m.z,bad?'arms':'wave',dt_)});this.say(a,bad?T.bad:this.h.talk&&this.h.talk()||T.hello,2.4);break}}
  /* ── taxi ── */
  taxi(dt,m){const r=this.ride;if(r){this.trip(dt,m,r);return}const on=!m.foot&&m.taxi&&!this.f,q=this.hail;if(!on){if(q){if(q.act)this.free(q);this.hail=null}return}
    if(!q){if((this.ht-=dt)<0){this.ht=2*this.h.cr.wary();let b=null,bd=1e9;for(const a of this.t.L){if(!this.calm(a)||a.st!=='walk')continue;const ex=a.w.x-m.x,ez=a.w.z-m.z,l=hyp(ex,ez);if(l<14||l>75)continue;const s=l*(ex*m.fx+ez*m.fz>0?1:2.2);if(s<bd){bd=s;b=a}}if(b){this.hail=b;b.wt=this.time+55;this.take(b,()=>this.wait(b));this.say(b,T.hail,4)}else/* nobody about: someone comes along further on */this.t.spawn({x:m.x+m.fx*34,z:m.z+m.fz*34},true)}return}
    const l=hyp(q.w.x-m.x,q.w.z-m.z);if(!this.t.L.includes(q)||!q.act||l>110||this.time>q.wt){if(q.act)this.free(q);this.hail=null;this.ht=5;return}if(l<60&&!this.say_.some(w=>w.a===q)&&Math.random()<dt*.5)this.say(q,T.hail,3);
    if(m.v<.9&&l<9){q.go=1}else q.go=0}
  wait(a){const m=this.me;if(!a.go){if(!a.cb){a.cb=1;const n=this.t.w.m.nearestRoad(a.w.x,a.w.z),M=this.t.w.m,i=n.i,s=(a.w.x-M.R[i*4])*-M.TZ[i]+(a.w.z-M.R[i*4+1])*M.TX[i]<0?-1:1,o=(n.e.hw+.35)*s;a.kx=M.R[i*4]-M.TZ[i]*o;a.kz=M.R[i*4+1]+M.TX[i]*o}const g=hyp(a.kx-a.w.x,a.kz-a.w.z)<9?this.to(a,a.kx,a.kz,.5):null;return g||this.stand(a,m.x,m.z,'wave',dt_)}
    /* to the right-hand door */const x=m.x-m.lx*(m.hw+.5),z=m.z-m.lz*(m.hw+.5),side=(a.w.x-m.x)*-m.lx+(a.w.z-m.z)*-m.lz,al=(a.w.x-m.x)*m.fx+(a.w.z-m.z)*m.fz;let tx=x,tz=z;if(side<m.hw&&Math.abs(al)<m.hl+.6){const e=al<0?-1:1;tx=m.x+m.fx*e*(m.hl+.9)-m.lx*(side+1.4);tz=m.z+m.fz*e*(m.hl+.9)-m.lz*(side+1.4)}a.gt=(a.gt||0)+dt_;if(hyp(x-a.w.x,z-a.w.z)<.6||a.gt>9&&hyp(m.x-a.w.x,m.z-a.w.z)<m.hl+1.8){this.board(a,m);return null}return this.to(a,tx,tz,.3)}
  board(a,m){this.hail=null;const t=this.t,i=t.L.indexOf(a);if(i<0||!m.car)return;a.act=null;t.L.splice(i,1);const s={...spots(m.car)};s.hip=[-s.hip[0],s.hip[1],s.hip[2]];const pc=Object.create(m.car);pc.sp=s;pc.door=null;Object.defineProperty(pc,'helmet',{value:null});const R=new Rider(t.P,a.p);R.sit(pc);R.ride=()=>{const p=a.p;for(const q of[-1,1])R.put(q<0?R.L:R.R,s.hip[0]+q*.13,s.hip[1]+.12,s.hip[2]-.42,.9);p.hy*=.9;p.hp=0};a.seat=1;this.h.sfx('open');setTimeout(()=>this.h.sfx('close'),350);
    const D=this.h.dest(m.x,m.z);this.ride={a,R,car:m.car,D,hap:1,t:0,v:m.v,dm:m.dmg,re:0,sy:0,on:0};this.say(a,T.in,5,D[0]);this.h.nav(D);this.ride.len=this.h.left()||600;this.ride.max=this.ride.len/5.5+45}
  /* after the car has been moved */
  pose(dt){const r=this.ride;if(r&&r.R.car)r.R.update(dt)}
  trip(dt,m,r){const a=r.a;if(m.foot||m.car!==r.car||m.dead){this.off(m,r,m.foot&&!m.dead);if(!m.dead){this.h.cr.finish('taxi',.1,0,{who:r.D[0],left:1});this.rep(-.1)}return}r.t+=dt;r.sy-=dt;const acc=Math.abs(m.v-r.v)/Math.max(dt,.004);r.v=m.v;r.ac=lerp(r.ac||0,acc,Math.min(1,dt*6));let bad=0;if(r.ac>8.5)bad=dt*.22;if(m.v>25)bad=dt*.05;if(m.dmg>r.dm+.004){bad+=.12+(m.dmg-r.dm);r.dm=m.dmg}r.hap=clamp(r.hap-bad,0,1);if(bad&&r.sy<0){r.sy=6;r.ch=14;this.say(a,T.soft,2.6)}/* a calm ride: he tells something */if((r.ch=(r.ch||13)-dt)<0){r.ch=rnd(17,28);if(r.hap>.5&&m.v>2&&!r.on)this.say(a,T.chat,3)}
    if(!this.h.has(r.D)&&(r.re-=dt)<0){r.re=4;this.h.nav(r.D)}
    if(r.hap<.15&&m.v<1){this.say(a,T.nopay,4);this.off(m,r,1);this.h.cr.finish('taxi',.15,0,{who:r.D[0],parts:[['لێخوڕینی ئارام',r.hap]]});this.rep(-.3);return}
    const d=hyp(r.D[1]-m.x,r.D[2]-m.z),l=this.h.left();if(d<30||l!==null&&l<22){if(!r.on){r.on=1;this.h.toast('گەیشتیت','بوەستە با دابەزێت')}if(m.v<.7){const late=clamp(1-(r.t-r.max)/r.max,.6,1),tm=(late-.6)/.4;this.h.cr.finish('taxi',.7*r.hap+.3*tm,(20+r.len/1000*45)*1.1,{who:r.D[0],parts:[['لێخوڕینی ئارام',r.hap],['لە کاتی خۆیدا',tm]]});this.say(a,T.bye,3);this.off(m,r,1);const S=this.h.S;S.taxi=(S.taxi||0)+1;this.rep(r.hap>.5?.15:-.1)}}else r.on=0}
  off(m,r,out){this.ride=null;this.ht=6;this.h.endNav();const a=r.a,t=this.t,p=a.p;r.R.stand();p.ik=p.mod=p.after=null;a.seat=0;if(!out||t.L.length>60){t.P.del(p);return}const o={x:m.x-m.lx*(m.hw+.75),z:m.z-m.lz*(m.hw+.75)};t.F.at(o.x,o.z);t.F.push(o,m.y);a.w=new Walker(t.P,p,{clear(){},L:{},R:{},F:{},G:{}},t.F);a.w.snd=(n,v)=>{if(n!=='step')t.snd(n,v,a)};a.w.put(o.x,m.y,o.z,Math.atan2(-m.lx,-m.lz));a.act=null;a.cb=a.gt=a.go=0;a.st='walk';a.next=30;t.join(a);t.L.push(a);this.h.sfx('open');setTimeout(()=>this.h.sfx('close'),500)}
  reset(){if(this.ride)this.off(this.me||{},this.ride,0);this.f=this.hail=this.mb=null;this.say_=[];this.ui([]);this.cool=this.time+3}
  update(dt,me){dt_=dt;this.time+=dt;this.me=me;this.cars(dt,me);this.quarrel(dt);this.mine(dt);this.taxi(dt,me);this.hello(dt,me);this.market(dt,me);this.words(dt)}
}
let dt_=.016;

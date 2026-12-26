// Order in the town: drivers who get out after a crash and want their damage paid, policemen who come after whoever runs away from it, and now and then
// somebody who makes trouble (two who fight, one who picks a quarrel, a thief) and whom the player can calm, hold or leave to the police.
// The policemen have no weapons: they run after whoever does not stop, take hold of him and pull him to the ground. h: what main.js lends (see LAW there); the words and the fists are those of js/social.js.
import * as T3 from './three.module.min.js';
import {clamp} from './gfx.js';
import './words.js';
import {EXTRA,WOMEN,ALT,more} from './jokes.js';
const rnd=(a,b)=>a+Math.random()*(b-a),pick=a=>a[Math.random()*a.length|0],hyp=Math.hypot,fa=n=>String(Math.round(n)).replace(/\d/g,d=>'٠١٢٣٤٥٦٧٨٩'[d]);
const W={car:['سەیارەکەمت شکاند!','ئەوە چیت کرد؟ سەیارەکەم!','کوێر نیت؟ پارەی چاککردنەوەکەی دەدەیت!'],own:['ئەوە سەیارەی منە! چیت لێ کرد؟','وەرە پارەی چاککردنەوەکەی بدە!'],mine:['ببورە، هەڵەی من بوو. ئەمە پارەی زیانەکەت'],stop:['پۆلیس! ڕاوەستە!','ڕاوەستە! مەجووڵێ!'],talk:['سزاکەت بدە، یان لەگەڵمان وەرە','بۆچی ڕات کرد؟ سزاکەت بدە'],arr:['تۆ دەستگیر کرایت'],row:['تۆ بووی!','نا، تۆ بووی!','پارەکەم بدەرەوە!','بڕۆ لێرە!','بەس درۆ بکە!'],peace:['باشە، لەبەر خاتری تۆ','ڕاست دەکەیت، بەسە'],fail:['تۆ خۆت تێکەڵ مەکە!','قسەی تۆ نابیستم!'],bully:['بۆ سەیری من دەکەیت؟','هۆ! لێرە بڕۆ!','پارەت پێیە؟ بیهێنە!'],thief:['دز! دز! بیگرن!','جزدانەکەمی دزی! بیگرن!'],got:['باشە، باشە! بەرم بدە!'],take:['لەگەڵمان وەرە!'],warn:['ڕاوەستە! دەستگیرت دەکەم!','دوا جارە! ڕاوەستە!'],hands:['دەستت بەرز بکەرەوە!'],sur:['باشە، باشە! دێم لەگەڵت!','خۆم بەدەستەوە دەدەم!'],run:['ناتوانن بمگرن!','ڕاکەن!'],thx:['دەستت خۆش بێت!','زۆر سوپاس!']};
more(W,{car:'hitcar',own:'hitown',mine:'mine',row:'row',peace:'peace',fail:'fail',bully:'bully',thief:'thief',got:'got',sur:'sur',run:'run'});for(const k of['stop','talk','arr','take','warn','hands'])W[k]=[...W[k],...EXTRA[k]];ALT.set(W.car,WOMEN.car);ALT.set(W.own,WOMEN.car);
export class Law{
  constructor(h){this.h=h;this.time=0;this.w=0;this.U=[];this.ac=null;this.ev=null;this.nx=rnd(80,130);this.lost=0;this.talk=null;this.pv=0;this.km=0;this.cool=0;this.bars_=new Map();this.el=document.getElementById('law')}
  get busy(){return!!(this.w||this.ac||this.ev&&this.ev.st)}
  trust(d){const C=this.h.cr.C;C.trust=clamp(C.trust+d,0,100)}
  /* ── a crash ── t: the other car, dv: how hard, m/s */
  bump(t,dv){const me=this.me;if(!me||me.foot||me.fly||!this.city||dv<.9)return;const mine=this.pv>1.2;if(mine)this.km=0;
    if(t.k==='police'&&!t.car){if(mine&&dv>1.3&&this.time>this.cool){this.cool=this.time+6;this.crime(1,'لە ئۆتۆمبێلی پۆلیست دا')}return}
    const A=this.ac;if(A){if(A.t===t&&!A.a)A.dv=Math.max(A.dv,dv);return}if(dv<1.4||t.car||t.empty||this.h.soc.f||!mine&&t.pk)return;this.ac={t,dv,mine,w:0,pk:t.pk};t.ask=1;if(mine)this.trust(-clamp(dv*.35,.5,4))}
  need(A){return Math.round(clamp(40+A.dv*22,60,450)/10)*10}
  crash(dt){const A=this.ac,me=this.me,h=this.h,s=h.soc;if(!A)return;A.w+=dt;const n=A.n||A.t,d=hyp(me.x-(n.x),me.z-(n.z)),off=()=>{this.ac=null;A.t.ask=0};
    if(A.st==='back'){const a=A.a;if(!h.town.L.includes(a)||!h.has(A.n)||A.w>16||a.w.st==='down'){if(a.act)s.free(a);off();return}if(A.home){h.drive(A.n,a);off()}return}
    if(A.st==='talk'){if(!s.f&&(A.mine||A.said>0&&(A.said-=dt)<=0)){const how=A.f&&A.f.how;if(!A.n||how==='won'||!h.town.L.includes(A.a)){off();return}A.st='back';A.w=0;const a=A.a,q=A.n;s.take(a,()=>{const S=2.1*0+q.hw+.55,x=q.x+q.hz*S,z=q.z-q.hx*S,g=s.to(a,x,z,.45);if(!g)A.home=1;return g||s.stand(a,q.x,q.z,'idle',this.dt)})}else if(A.n&&!h.has(A.n)){this.crime(1,'ئۆتۆمبێلی کەسێکت برد');off()}return}
    /* before the other one is out: driving off counts as running away */
    if(!h.on(n)&&!A.n){off();return}if(d>55){if(A.a&&A.a.act)s.free(A.a);if(A.mine&&A.dv>2.2)this.crime(1,'لە ڕووداوەکە ڕات کرد');off();return}if(A.w<1)return;
    if(!A.a){if(A.w>9){off();return}if(!A.pk){if(n.v.v>.8){n.v.in.br=.8;return}if((n.v.up??1)<.6){off();return}const o=h.out(n);A.n=o.n;A.a=o.a;if(!A.a)off();return}
      const x=n.x+n.hz*4.5-n.hx*3,z=n.z-n.hx*4.5-n.hz*3;A.a=h.person(x,z,Math.atan2(n.x-x,n.z-z));if(!A.a)off();return}
    if(A.a.st==='out')return;if(!h.town.L.includes(A.a)){off();return}
    if(!A.mine){A.st='talk';A.said=0;const a=A.a;let say=0;s.take(a,()=>{const m=this.me,g=s.to(a,m.x+m.lx*(m.foot?0:m.hw+.8),m.z+m.lz*(m.foot?0:m.hw+.8),m.foot?1.3:.5);if(g&&!say)return g;if(!say){say=1;A.said=3;s.say(a,W.mine,4);const c=Math.round(clamp(A.dv*18,30,250)/10)*10;h.earn(c);h.sfx('coin');h.toast('زیانەکەت درایەوە','+'+h.ku(c))}return s.stand(a,m.x,m.z,'talk',this.dt)});return}
    if(s.f){if(A.w>20)off();return}A.st='talk';s.begin(A.a,A.pk?W.own:W.car,{need:this.need(A),car:1,hard:clamp(A.dv*.06,.1,.5)});A.f=s.f}
  /* the end of any quarrel, told by social.js */
  over(f,how){if(f.bully){if(how==='away'||how==='ok'){this.trust(2);this.h.toast('ئارام مایتەوە','دەستپاکی +'+fa(2))}else if(how==='won'||how==='mid')this.h.toast('شەڕەکە تەواو بوو');return}
    if(how==='away'&&(f.car||f.hurt))this.crime(f.hurt?2:1,'لە ڕووداوەکە ڕات کرد');else if(how==='won')this.crime(1,'کەسێکت خستە زەوی');else if(how==='paid'&&f.car)this.trust(1)}
  /* ── wanted ── */
  crime(n,why){const me=this.me;if(!me||me.dead||this.off)return;if(!this.city){this.h.fine(60*n);return}if(me.fly)return;const o=this.w;this.w=Math.min(3,this.w+n);this.lost=0;this.trust(-3*n);this.h.toast(why||'پۆلیس بەدواتەوەیە','پۆلیس بەدواتدا دێت');this.h.sfx('siren',.5);if(!o)this.ut=1.5;this.draw()}
  /* switched off on the page for trying things out: nothing the player does brings the police */
  get off(){const S=this.h.S;return!!(S.test&&S.tst.cop===false)}
  get price(){return[0,80,180,350][this.w]}
  /* the player has struck a policeman: no more talking for a while */
  alarm(t){this.hos=Math.max(this.hos||0,this.time+t);this.giv=0;this.talk=null}
  /* the traffic policeman who is attacked joins in */
  join_(a){if(a.cop||a.w.dead)return;this.h.soc.take(a,null);a.cop=a.keep=a.solo=1;a.sd=1;a.clip=null;const u={job:'me'};a.act=()=>{if(!this.w){a.solo=a.cop=a.keep=0;a.clip='police';this.h.soc.free(a);return null}return this.officer(a,u)}}
  draw(){const e=this.el;if(e.hidden!==!this.w)e.hidden=!this.w;const t='★'.repeat(this.w)+'☆'.repeat(3-this.w);if(this.w&&e.dataset.w!==t){e.dataset.w=t;e.firstElementChild.textContent=t}}
  unit(job){const g=job==='ev'?this.ev:this.me,t=g&&this.h.cop(g.x,g.z);if(!t)return null;const u={t,job,st:'drive',O:[],rt:0,left:999,gone:0};t.law=1+(job==='me'?this.w:1);t.halt=0;this.U.push(u);return u}
  letGo(u,quick){for(const a of u.O)if(this.h.town.L.includes(a)){if(quick||!this.h.on(u.t))this.leave(a,u);else{const q=u.t,s=this.h.soc;s.arms(a,false);a.act=()=>{const g=s.to(a,q.x+q.hz*(q.hw+.5)*a.sd,q.z-q.hx*(q.hw+.5)*a.sd,.5);a.gt=(a.gt||0)+this.dt;if(!g||a.gt>12){this.leave(a,u);return null}return g}}}u.end=1;if(quick||!u.O.length)this.free(u)}
  leave(a,u){const i=u.O.indexOf(a);if(i>=0)u.O.splice(i,1);a.act=null;a.keep=0;this.h.soc.arms(a,false);this.h.town.drop(a);if(u.end&&!u.O.length)this.free(u)}
  free(u){const i=this.U.indexOf(u);if(i<0)return;this.U.splice(i,1);const t=u.t;t.law=t.halt=0;t.rt=null;t.hold=0}
  clear(quick){this.w=0;this.hos=0;this.talk=null;this.lost=0;for(const u of[...this.U])if(u.job==='me')this.letGo(u,quick);this.draw()}
  out(u){const t=u.t,h=this.h;u.st='out';h.sfx('open');for(const sd of[1,-1]){const x=t.x+(t.hz*sd)*(t.hw+.55),z=t.z-(t.hx*sd)*(t.hw+.55),a=h.officer(x,z,Math.atan2(t.hx,t.hz));if(!a)continue;a.sd=sd;a.cop=a.keep=1;u.O.push(a);a.act=()=>this.officer(a,u);if(sd>0)h.soc.say(a,u.job==='ev'?W.take:W.stop,2.4)}if(!u.O.length){u.st='drive';u.gone+=1}else if(u.job==='ev'&&this.ev){const q=this.ev.k==='thief'&&this.ev.th;if(q&&!q.res&&q.act)this.yield(q)}}
  /* gives himself up: stands still with his hands in the air */
  yield(q){const s=this.h.soc;q.res=0;s.say(q,W.sur,3);q.act=()=>{s.arms(q,true);if(q.rk){s.arm(q.p,q.p.ik,.3,1.82,.12,1);s.arm(q.p,q.p.ik,-.3,1.82,.12,1)}const u=this.U.find(u=>u.job==='ev'),o=u&&u.O[0];return s.stand(q,o?o.w.x:q.w.x+Math.sin(q.w.yaw),o?o.w.z:q.w.z+Math.cos(q.w.yaw),'idle',this.dt)}}
  /* somebody runs: a shout, and once he is near enough a leap that brings him down. true: it happened just now */
  seize(a,w,d,up=false){if(!a.wn){a.wn=1;this.h.soc.say(a,W.warn,2.6)}if(d>1.45||w.st!=='foot'||(a.sz||0)>this.time)return false;a.sz=this.time+7;const x=(w.x-a.w.x)/(d||1),z=(w.z-a.w.z)/(d||1);if(up)/* in the middle of a fight: a blow, no fall */this.h.soc.h.wound(.05);else w.knock(x*1.8,z*1.8,.8,Math.sin(w.yaw)*x+Math.cos(w.yaw)*z<0);this.h.sfx('hit',.3);return true}
  officer(a,u){const s=this.h.soc,m=this.me;if(u.job==='ev')return this.fetch(a,u);
    /* does the player stop, or does he run for it? */const D=hyp(m.x-a.w.x,m.z-a.w.z),hs=this.hos>this.time&&!m.dead,rn=hs||!this.talk&&!m.dead&&D>2.4&&m.v>2.2&&!(this.giv>this.time);a.rs=clamp((a.rs||0)+(rn?this.dt:-this.dt*1.6),0,4.5);if(m.foot&&!m.dead&&(hs||a.rs>(this.w>1?1.1:3)&&m.v>1.6)&&this.seize(a,m.wk,D,hs)){this.hos=0;this.h.shake()}
    let tx=m.x,tz=m.z,near=1.15;if(!m.foot){near=.45;tx=m.x+m.lx*(m.hw+.7)*1+m.fx*(a.sd<0?1.2:0);tz=m.z+m.lz*(m.hw+.7)+m.fz*(a.sd<0?1.2:0);const sd=(a.w.x-m.x)*m.lx+(a.w.z-m.z)*m.lz,al=(a.w.x-m.x)*m.fx+(a.w.z-m.z)*m.fz;if(sd<m.hw*.6&&Math.abs(al)<m.hl+.5){const e=al<0?-1:1;tx=m.x+m.fx*e*(m.hl+.9)+m.lx*Math.min(sd+1.5,m.hw+.8);tz=m.z+m.fz*e*(m.hl+.9)+m.lz*Math.min(sd+1.5,m.hw+.8)}}
    const d=hyp(m.x-a.w.x,m.z-a.w.z);a.d=d;const g=s.to(a,tx,tz,this.talk?near+.5:near,true);if(g&&!(a.close&&d<(m.foot?1.9:m.hw+1.5))){a.close=0;return g}a.close=1;if(!this.talk&&m.v<1.4&&!(this.hos>this.time)){this.talk={t:0,a};s.say(a,this.w>2?W.arr:W.talk,4)}return s.stand(a,m.x,m.z,this.talk&&this.talk.a===a?'talk':'arms',this.dt)}
  wanted(dt){const me=this.me,h=this.h;if(!this.w)return;if(me.dead){this.clear(true);return}
    const mine=this.U.filter(u=>u.job==='me'&&!u.end);if((this.ut-=dt)<0){this.ut=2;if(mine.length<Math.min(this.w,3))this.unit('me')}let near=1e9;for(const u of mine){near=Math.min(near,hyp(u.t.x-me.x,u.t.z-me.z));for(const a of u.O)near=Math.min(near,hyp(a.w.x-me.x,a.w.z-me.z))}
    const T=this.talk;if(T){T.t+=dt;if(!T.a||!h.town.L.includes(T.a)||T.a.d>5||me.v>4){this.talk=null;if(me.v>3||T.a&&T.a.d>5)if(this.time>this.cool){this.cool=this.time+9;this.crime(1,'لە پۆلیس ڕات کرد')}}else if(T.t>(this.w>2?2.6:12)){this.jail();return}}
    this.lost=near>95?this.lost+dt:Math.max(0,this.lost-dt*2);if(this.lost>18+8*this.w){this.clear();h.toast('پۆلیس شوێنتی بزر کرد','بەڵام خەڵک لەبیریان ناچێت');h.soc.rep(-.5)}}
  jail(){const h=this.h,c=Math.min(h.S.coins,Math.round(this.price*1.4/10)*10);this.trust(-4);this.clear(true);this.end();h.jail(c)}
  units(dt){const h=this.h,me=this.me;for(const u of[...this.U]){const t=u.t;if(u.end){if(!h.on(t)||(u.gone+=dt)>14){for(const a of[...u.O])this.leave(a,u);this.free(u)}continue}if(!h.on(t)||t.wreck>9||u.gone>=2){for(const a of[...u.O])this.leave(a,u);this.free(u);continue}
      if(t.wreck)continue;const g=u.job==='ev'?this.ev:me;if(!g){this.letGo(u);continue}t.law=1+(u.job==='me'?this.w:1);const D=hyp(t.x-g.x,t.z-g.z),slow=u.job==='ev'||me.v<(me.foot?9:2.6);
      if(u.st==='drive'){if((u.rt-=dt)<0){u.rt=1.1;u.left=h.chase(t,g.x,g.z)??u.left}t.halt=D<24&&slow&&(u.left<16||D<13)||u.left<7;if(t.halt&&t.sp<.4&&slow&&D<48)this.out(u);if((u.si=(u.si||0)-dt)<0){u.si=1.15;if(D<150)h.sfx('siren',.5*(1-D/150)**1.4)}}
      else{t.halt=1;if(u.job==='me'){const far=u.O.length?Math.min(...u.O.map(a=>hyp(a.w.x-me.x,a.w.z-me.z))):99;if(!me.foot&&me.v>5&&far>9||far>42){for(const a of[...u.O])this.leave(a,u);u.O=[];u.st='drive';t.halt=0;u.rt=0;h.sfx('close')}}}}}
  /* ── trouble in the town ── */
  begin(){const me=this.me,h=this.h,r=Math.random();if(me.foot&&r<.36&&me.v<4){const a=h.town.L.find(a=>h.soc.calm(a)&&!'w'.includes(a.k[0])&&hyp(a.w.x-me.x,a.w.z-me.z)<26);if(a){h.soc.begin(a,W.bully,{bully:1,need:20,next:7});return true}}
    this.start(r<.7?'row':'thief')}
  start(k){const h=this.h,q=h.spot(38,60);if(!q)return false;const[x,z,tx,tz]=q,E=this.ev={k,x,z,t:0,L:[],st:0,v:[]},add=(k,X,Z,tox,toz)=>{const a=h.person(X,Z,Math.atan2(tox-X,toz-Z),k);if(a){a.keep=1;a.ev=1;E.L.push(a)}return a};
    if(k==='row'){const a=add(1,x+tx*.55,z+tz*.55,x,z),b=add(1,x-tx*.55,z-tz*.55,x,z);if(!a||!b){this.end();return false}a.o=b;b.o=a;for(const q of[a,b]){q.nb=rnd(.5,2.5);q.act=()=>this.scuffle(q)}for(let i=0;i<4;i++){const e=i*1.57+rnd(.4,1.1),c=add(0,x+Math.cos(e)*2.6,z+Math.sin(e)*2.6,x,z);if(c){const cl=pick(['look','arms','phone','talk']);c.act=()=>h.soc.stand(c,E.x,E.z,cl,this.dt)}}h.toast('دوو کەس شەڕ دەکەن','نزیکی تۆن، بڕۆ لایان')}
    else{const a=add(1,x,z,x+tx,z+tz),b=add(0,x-tx*3,z-tz*3,x,z);if(!a||!b){this.end();return false}E.th=a;E.vi=b;a.st='flee';a.t=999;h.town.join(a);b.act=()=>h.soc.stand(b,a.w.x,a.w.z,'wave',this.dt);h.soc.say(b,W.thief,5);h.toast('دزێک هەڵدێت!','بە پێ دوای بکەوە و بیگرە')}
    h.sfx('horn',.2);return true}
  /* on demand, from the page for trying things out */
  try(k){const h=this.h,me=this.me;if(!me||!this.city)return;if(k==='cop'){if(this.off){h.toast('پۆلیس داخراوە','لە تاقیکردنەوەکان بیکەرەوە');return}this.crime(1,'تاقیکردنەوە');return}if(h.soc.f||this.ev||this.w){h.toast('سەرەتا ئەوەی ئێستا تەواو بکە');return}if(k==='bully'){const a=h.person(me.x+me.fx*7,me.z+me.fz*7,0,1);if(a)h.soc.begin(a,W.bully,{bully:1,need:20,next:7})}else if(!this.start(k))h.toast('لێرە شوێن نییە','کەمێک بڕۆ و دووبارە تاقی بکەرەوە')}
  scuffle(a){const s=this.h.soc,E=this.ev,o=a.o,p=a.p;if(!E||!this.h.town.L.includes(o)){s.free(a);return null}if(E.st==='calm')return s.stand(a,this.me.x,this.me.z,'talk',this.dt);if(E.st==='held'){s.arms(a,false);return s.stand(a,o.w.x,o.w.z,'idle',this.dt)}
    if(o.w.st==='foot'){const g=s.to(a,o.w.x,o.w.z,1.15);if(g)return g}s.arms(a,true);if(a.rk){if(a.b){a.b.t+=this.dt;s.blow(p,p.ik,a.b);if(!a.b.done&&a.b.t>.2){a.b.done=1;this.h.town.snd('hit',.2,a)}if(a.b.t>.45){a.b=null;a.nb=rnd(1.1,2.8);for(const k of p.ik)k.w=0}}else{s.arm(p,p.ik,.17,1.36,.3,1);s.arm(p,p.ik,-.17,1.32,.34,1);if((a.nb-=this.dt)<0){a.b={k:Math.random()<.6?'push':'fist',t:0,l:Math.random()<.4};if(Math.random()<.5)s.say(a,W.row,2.2)}}}return s.stand(a,o.w.x,o.w.z,'arms',this.dt)}
  /* the police take somebody along */
  fetch(a,u){const E=this.ev,s=this.h.soc;if(!E){return null}const L=E.k==='thief'?[E.th]:E.L.slice(0,2),gone=q=>!q||q.tk||!this.h.town.L.includes(q);let q=L[a.sd>0?0:L.length-1];if(gone(q)){E.done=1;return null}if(a.q!==q){a.q=q;a.got=0}
    if(q.res){const d=hyp(q.w.x-a.w.x,q.w.z-a.w.z);if(q.w.st==='down'||d<1.4)this.yield(q);else if(this.seize(a,q.w,d))this.yield(q)}const g=s.to(a,q.w.x,q.w.z,.9,true);if(g&&!a.got)return g;if(!a.got){a.got=1;s.arms(q,false);q.act=()=>s.to(q,u.t.x+u.t.hz*(u.t.hw+.5)*a.sd,u.t.z-u.t.hx*(u.t.hw+.5)*a.sd,.6)||(E.done=1,null)}if(E.done)return s.stand(a,q.w.x,q.w.z,'idle',this.dt);return s.to(a,q.w.x,q.w.z,1.1)}
  end(){const E=this.ev;if(!E)return;this.ev=null;this.h.endNav(E.D);for(const a of E.L)if(this.h.town.L.includes(a)){a.keep=a.ev=a.res=0;a.o=null;if(E.done&&(a===E.th||E.k==='row'&&E.L.indexOf(a)<2)){a.act=null;this.h.soc.arms(a,false);this.h.town.drop(a)}else{this.h.soc.free(a);a.t=0}}for(const u of[...this.U])if(u.job==='ev'&&!u.end)this.letGo(u);this.nx=rnd(170,300)}
  trouble(dt){const h=this.h,me=this.me,E=this.ev;if(!E){if((this.nx-=dt)<0){this.nx=25;if(!this.w&&!this.ac&&!h.busy()&&!me.fly&&!me.dead)if(this.begin())this.nx=rnd(170,300)}return}
    E.t+=dt;if(E.done||this.w){this.end();return}for(const a of E.L.slice(0,2))if(!h.town.L.includes(a)){this.end();return}const a=E.L[0];for(const q of E.L)if(q.res&&!q.act&&q.w.st==='foot'){q.st='flee';q.t=999}if(E.call){E.x=a.w.x;E.z=a.w.z}if(E.k==='thief'&&!E.st){E.x=a.w.x;E.z=a.w.z}E.d=hyp(me.x-E.x,me.z-E.z);
    if(E.call){if((E.call+=dt)>(E.k==='row'||E.th&&!E.th.res?70:120))this.end();return}
    if(E.t>(E.st?240:E.k==='row'?150:80)||E.d>150){if(E.k==='thief')h.toast('دزەکە هەڵات');this.end();return}
    if(E.k==='thief'){if(a.act&&!E.st)a.act=null;if(!E.st){a.st=a.w.st==='down'?a.st:'flee';a.t=999;if(E.d<(me.foot?1.7:3.6)&&me.v<(me.foot?9:3)||a.w.st==='down'){E.st='got';h.soc.say(a,W.got,4);h.sfx('check');a.act=()=>h.soc.stand(a,this.me.x,this.me.z,'idle',this.dt)}}}}
  buttons(){const E=this.ev,me=this.me;if(!me)return[];if(this.talk&&this.w)return this.w>2?[]:[['l:pay',this.h.ku(this.price)+' سزا بدە'],['l:go','لەگەڵیان بڕۆ','r']];if(this.w)return!(this.giv>this.time)&&this.U.some(u=>u.job==='me'&&!u.end&&u.O.some(a=>hyp(a.w.x-me.x,a.w.z-me.z)<32))?[['l:give','خۆت بدە بە دەستەوە']]:[];if(!E||E.call||this.h.cr.sk)return[];
    if(E.k==='row'&&me.foot&&E.d<5.5&&E.st!=='calm')return[['l:mid','ناوبژییان بکە'],['l:call','پۆلیس بانگ بکە']];if(E.k==='thief'&&!E.st&&E.d<45)return[['l:call','پۆلیس بانگ بکە']];if(E.k==='thief'&&E.st==='got'&&E.d<6)return[['l:call','بیدە بە پۆلیس'],['l:let','لێی خۆش بە']];return[]}
  do(k){const h=this.h,E=this.ev,s=h.soc;k=k.slice(2);if(k==='pay'){if(!this.talk)return;if(!h.pay(this.price))return h.toast('پارەت بەش ناکات','دەبێت لەگەڵیان بڕۆیت');s.say(this.talk.a,['باشە. جارێکی تر ئاگات لە خۆت بێت'],4);this.trust(2);this.clear()}
    else if(k==='go')this.jail();else if(k==='bully'){const f=s.f;if(!f||f.st==='end')return;s.over(f,'call');this.trust(2);h.toast('پۆلیس ئاگادار کرایەوە','شەڕفرۆشەکە ڕۆیشت · دەستپاکی +'+fa(2))}
    else if(k==='nav'&&E){const D=['ئاژاوەکە',E.x,E.z];if(h.nav(D))E.D=D}
    else if(k==='give'){this.hos=0;this.giv=this.time+12;h.toast('ڕاوەستە','مەجووڵێ تا پۆلیسەکان دێنە لات')}
    
    else if(!E)return;else if(k==='call'){if(E.k==='thief'&&!E.st)E.th.res=1;E.call=.01;E.st='held';const u=this.unit('ev'),q=E.k==='thief'?.95:.6;h.cr.finish('help',q,E.k==='thief'?130:70,{who:E.k==='thief'?'گرتنی دزێک':'بانگکردنی پۆلیس'});s.rep(.3);if(!u)E.done=1}
    else if(k==='let'){h.cr.finish('help',.85,60,{who:'شتەکەت بۆ خاوەنەکەی گەڕاندەوە'});s.say(E.vi,W.thx,4);s.rep(.3);this.end()}
    else if(k==='mid'){E.st='calm';E.sc=E.sc||[];s.say(E.L[0],W.row,2);h.cr.fine('بە هێمنی قسەیان لەگەڵ بکە',E.sc.length,v=>{E.sc.push(v);if(this.ev!==E)return;if(v<.5&&E.sc.length>1&&!E.no){E.no=1;const a=E.L[0];this.end();s.say(a,W.fail,3);s.begin(a,W.fail,{bully:1,need:20,next:3});return}if(E.sc.length<2){E.st=0;s.say(E.L[1],v>.6?W.peace:W.fail,3);h.toast(v>.6?'خەریکن هێمن دەبنەوە':'هێشتا توڕەن','جارێکی تر قسەیان لەگەڵ بکە');return}const q=E.sc.reduce((a,b)=>a+b)/E.sc.length;for(const a of E.L.slice(0,2))s.say(a,W.peace,4);h.cr.finish('help',q,120,{who:'ناوبژیکردن',parts:[['قسەی خۆش',q]]});s.rep(.5);this.end()})}}
  row(){const E=this.ev;return E&&!E.call?[['',E.k==='row'?'دوو کەس شەڕ دەکەن':'دزێک هەڵدێت',E.k==='row'?'بڕۆ لایان و ناوبژییان بکە، یان پۆلیس بانگ بکە':'بیگرە و بیدە بە پۆلیس',[['l:nav','ڕێگام پیشان بدە']]]]:[]}
  /* ── the lamps on the roof ── */
  bars(){const h=this.h,on=this.time*5%2<1;for(const[t,g]of this.bars_)if(!h.on(t)||!h.cops().includes(t)){h.scene.remove(g);this.bars_.delete(t)}
    for(const t of h.cops()){let g=this.bars_.get(t);if(!g){const B=(x,w,c,e)=>{const m=new T3.Mesh(Law.G||(Law.G=new T3.BoxGeometry(1,1,1)),new T3.MeshStandardMaterial({color:c,emissive:c,emissiveIntensity:e,roughness:.35}));m.scale.set(w,.11,.2);m.position.x=x;return m};g=new T3.Group();g.add(B(-.3,.5,0x1030ff,.25),B(.3,.5,0xff1410,.25),B(0,.12,0xd8dade,0));g.children[2].scale.y=.09;h.scene.add(g);this.bars_.set(t,g)}
      const c=t.G.userData.s.cab,R=c.roof.reduce((a,b)=>b[1]>a[1]?b:a);g.position.set(0,R[1]+.075,R[0]).applyQuaternion(t.o.quaternion).add(t.o.position);g.quaternion.copy(t.o.quaternion);const l=!!t.law;g.children[0].material.emissiveIntensity=l&&on?5:.25;g.children[1].material.emissiveIntensity=l&&!on?5:.25}}
  reset(){if(this.ac)this.ac.t.ask=0;this.ac=null;for(const u of[...this.U]){u.O=[];this.free(u)}this.ev=null;this.talk=null;this.w=0;this.lost=0;this.draw();this.nx=Math.max(this.nx,60)}
  update(dt,me,city){this.dt=dt;this.time+=dt;this.me=me;this.city=city;if(!city){if(this.busy||this.U.length)this.reset();this.bars();return}
    this.crash(dt);this.wanted(dt);this.units(dt);this.trouble(dt);this.bars();
    /* calm driving is worth something */if(!me.foot&&!me.fly&&!this.w){this.km+=me.v*dt;if(this.km>3000){this.km=0;this.trust(1);this.h.earn(40);this.h.toast('٣ کیلۆمەتر بێ ڕووداو','شۆفێری باش +'+this.h.ku(40))}}this.pv=me.foot?0:me.v}
}

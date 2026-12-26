// The herd: sheep and goats are led to the pasture and back, a wolf may come, a dog keeps watch; and the animal market with prices that change from day to day.
// Part of S.ranch (js/ranch.js). h: what main.js lends (see HRD there).
import {clamp} from './gfx.js';
import {KIND,COAT} from './fauna.js';
import {TRADER} from './words2.js';
const fa=n=>String(Math.round(n)).replace(/\d/g,d=>'٠١٢٣٤٥٦٧٨٩'[d]),hyp=Math.hypot,rnd=(a,b)=>a+Math.random()*(b-a),pick=a=>a[Math.random()*a.length|0],ang=a=>Math.atan2(Math.sin(a),Math.cos(a)),P2={x:0,z:0};
export const PAST=[-107,-804],GRAZE=60,HOME=[-206.5,-862.5];
const TR={sheep:['مەڕ',220,8],goat:['بزن',180,8],cow:['مانگا',600,6],calf:['گوێلک',350,0],hen:['مریشک',40,20]};
/* one animal that follows somebody; also used for the lost cow of the story */
export class Beast{
  constructor(h,k,x,z,coat,sc=1){this.h=h;this.k=k;this.K=KIND[k];this.x=x;this.z=z;this.y=h.foot(x,z);this.yaw=rnd(0,6.28);this.v=0;this.t=0;this.of=[rnd(-1,1),rnd(0,1)];this.a=h.add(k,x,this.y,z,this.yaw,coat,sc)}
  del(){if(this.a)this.h.del(this.a);this.a=null}
  /* walk towards a point; near: how close is close enough */
  to(dt,x,z,near,fast){const a=this.a;if(!a)return;const dx=x-this.x,dz=z-this.z,d=hyp(dx,dz),K=this.K;let want=d>near?clamp((d-near)*.9,K.w*.7,fast?K.u*.8:K.w*3.2):0;if(want)a.pose=null;const e=ang(Math.atan2(dx,dz)-this.yaw);if(want){this.yaw=ang(this.yaw+clamp(e,-3.2*dt,3.2*dt));if(Math.abs(e)>1)want*=.4}this.v+=(want-this.v)*Math.min(1,dt*4);if(this.v<.03)this.v=0;
    if(this.v){const s=this.v*dt;P2.x=this.x+Math.sin(this.yaw)*s;P2.z=this.z+Math.cos(this.yaw)*s;this.h.push(P2,this.y,K);const m=hyp(P2.x-this.x,P2.z-this.z);this.st=m<s*.3&&d>near+3?(this.st||0)+dt:0;this.x=P2.x;this.z=P2.z;this.y+=(this.h.foot(this.x,this.z)-this.y)*Math.min(1,dt*12)}
    a.x=this.x;a.y=this.y;a.z=this.z;a.yaw=this.yaw;a.v=this.v;return d}
  /* stuck behind a wall or far behind: it finds its own way when nobody looks */
  jump(x,z,far){if(hyp(x-this.x,z-this.z)>far||this.st>2.5){const s=this.h.free(x,z);if(!s)return;this.x=s[0];this.z=s[1];this.y=this.h.foot(...s);this.st=0}}
}
export class Herd{
  constructor(h){this.h=h;this.out=0;this.L=[];this.dog=null;this.wolf=null;this.men=[];this.deal=1;this.dt_=0}
  get R(){return this.h.ranch()}
  /* the barn: in the public game the player's own */
  get H(){return this.h.base()||HOME}
  get n(){const R=this.R;return R?(R.sheep||0)+(R.goat||0):0}
  start(){const R=this.R,h=this.h;if(this.out||!this.n)return;this.out=1;h.again();const p=(i)=>h.free(this.H[0]+Math.cos(i*2.4)*3.5,this.H[1]+Math.sin(i*2.4)*3.5)||this.H;for(let i=0;i<R.sheep;i++)this.L.push(new Beast(h,'sheep',...p(i),COAT.sheep[i%4]));for(let i=0;i<(R.goat||0);i++)this.L.push(new Beast(h,'goat',...p(i+R.sheep),COAT.goat[i%COAT.goat.length]));if(R.dog)this.dog=new Beast(h,'dog',...p(20),COAT.dog[0],1.1);this.g=0;this.w=rnd(14,34);h.toast('مێگەلەکە بەدواتەوەیە','بە پێ بیانبە بۆ لەوەڕگاکە');this.D=['لەوەڕگا',...PAST];h.nav(this.D)}
  end(say){for(const b of this.L)b.del();this.L=[];for(const k of['dog','wolf'])if(this[k]){this[k].del();this[k]=null}this.out=0;if(this.D){this.h.endNav(this.D);this.D=null}this.h.again();if(say)this.h.toast(...say)}
  home(){const R=this.R,h=this.h,n=Date.now();R.fed.cow=Math.max(R.fed.cow,n)+12*6e4;R.wool-=4*6e4;let s='خورییان زووتر پێدەگات';if(Math.random()<.35&&this.n>1){const g=(R.goat||0)>1&&(R.sheep<2||Math.random()<.5)?'goat':R.sheep>1?'sheep':null;if(g&&R[g]<TR[g][2]){R[g]++;s=g==='goat'?'کارێک لە دایک بوو!':'بەرخێک لە دایک بوو!'}}h.xp(20);h.count('graze',1);h.sfx('check');this.end(['مێگەلەکە تێر گەڕایەوە',s]);h.save()}
  walk(dt,me){const h=this.h;if(!me.city||h.dead()||hyp(me.x-this.H[0],me.z-this.H[1])>Math.max(420,hyp(this.H[0]-PAST[0],this.H[1]-PAST[1])*.7+200)||h.inside()){this.end(['مێگەلەکە خۆی گەڕایەوە','لێت دوور کەوتنەوە']);return null}
    const past=hyp(me.x-PAST[0],me.z-PAST[1])<24,s=Math.sin(me.yaw_||0),c=Math.cos(me.yaw_||0);if(me.v>.4){this.hx=lerp_(this.hx,me.x-(this.lx??me.x),dt);this.hz=lerp_(this.hz,me.z-(this.lz??me.z),dt)}this.lx=me.x;this.lz=me.z;const l=hyp(this.hx||0,this.hz||0)||1,ux=(this.hx||0)/l,uz=(this.hz||1)/l;
    if(this.out===1&&past){this.out=2;this.g=0;if(this.D)h.endNav(this.D);this.D=null;h.toast('دەلەوەڕێن','چاوت لێیان بێت، گورگ لەم ناوەدایە')}
    let i=0;for(const b of this.L){i++;if(this.out===2){b.t-=dt;if(b.run>0){b.run-=dt;b.to(dt,b.fx,b.fz,.5,1);continue}if(b.t<0||!b.gx){b.t=rnd(6,16);const a=rnd(0,6.28),r=Math.sqrt(Math.random())*11;b.gx=PAST[0]+Math.cos(a)*r;b.gz=PAST[1]+Math.sin(a)*r}b.jump(b.gx,b.gz,60);if(b.to(dt,b.gx,b.gz,.7)<1&&b.v<.1&&b.a)b.a.pose='graze'}
      else{const k=2.2+(i>>1)*.85,q=(i%2?1:-1)*(.6+b.of[1]*.9),x=me.x-ux*k-uz*q,z=me.z-uz*k+ux*q;b.jump(x,z,26);b.to(dt,x,z,.8,hyp(b.x-me.x,b.z-me.z)>9)}
      if((b.cl=(b.cl??rnd(2,20))-dt)<0){b.cl=rnd(9,30);h.snd(b.k,.45,b.x,b.z,70)}/* they do not walk through each other */for(const o of this.L)if(o!==b){const dx=b.x-o.x,dz=b.z-o.z,d=hyp(dx,dz);if(d<.62&&d>1e-3){b.x+=dx/d*(.62-d)*.3;b.z+=dz/d*(.62-d)*.3}}}
    const D=this.dog,W=this.wolf;if(D){if(W&&!W.off){D.to(dt,W.x,W.z,.9,1);if((D.bk=(D.bk||0)-dt)<0){D.bk=rnd(.4,.8);h.snd('dog',.7,D.x,D.z,120);if(D.a)D.a.nod=-.35}if(hyp(D.x-W.x,D.z-W.z)<5)this.scare(1)}else{const a=this.g*.25;const x=this.out===2?PAST[0]+Math.cos(a)*13:me.x+uz*1.6,z=this.out===2?PAST[1]+Math.sin(a)*13:me.z-ux*1.6;D.jump(x,z,40);D.to(dt,x,z,.7,hyp(D.x-x,D.z-z)>6)}}
    if(this.out===2){this.g+=dt;if(!W&&(this.w-=dt)<0&&this.g<GRAZE-12){this.w=1e9;const a=rnd(0,6.28),q=h.free(PAST[0]+Math.cos(a)*34,PAST[1]+Math.sin(a)*34);if(q){this.wolf=new Beast(h,'dog',...q,['#5c5a55','#2a2826','#8d8a82',3],1.32);h.sfx('no');h.toast('گورگ!',D?'سەگەکەت بەرەو ڕووی ڕادەکات':'خۆت بچۆ لای تا بترسێت')}}
      if(W){if(W.off){W.off-=dt;W.to(dt,W.x+Math.sin(W.ya)*20,W.z+Math.cos(W.ya)*20,1,1);if(W.off<0){W.del();this.wolf=null}}else{let b=null,bd=1e9;for(const q of this.L)if(!(q.run>0)){const d=hyp(q.x-W.x,q.z-W.z);if(d<bd){bd=d;b=q}}if(b)W.to(dt,b.x,b.z,.5,bd<12);if(hyp(me.x-W.x,me.z-W.z)<5.5)this.scare(0);else if(bd<1.6){/* nobody helped: one runs home, and the graze begins anew */for(const q of this.L){q.run=3;const e=Math.atan2(q.x-W.x,q.z-W.z);q.fx=q.x+Math.sin(e)*14;q.fz=q.z+Math.cos(e)*14}this.g=Math.max(0,this.g-25);this.scare(0,1)}}}
      if(this.g>=GRAZE){this.out=3;this.D=['گەوڕەکە',...this.H];h.nav(this.D);h.toast('تێر بوون','بیانبەرەوە بۆ گەوڕەکە')}return[W&&!W.off?'گورگ! بچۆ لای':'دەلەوەڕێن '+fa(this.g/GRAZE*100)+'٪',[['a:end','وازی لێ بهێنە']]]}
    if(this.out===3&&hyp(me.x-this.H[0],me.z-this.H[1])<11){this.home();return null}
    return me.foot?null:['بە پێ بڕۆ، ئاژەڵەکان لە سەیارە دەترسن',[]]}
  scare(dog,got){const W=this.wolf;if(!W||W.off)return;W.off=6;W.ya=Math.atan2(W.x-PAST[0],W.z-PAST[1]);const h=this.h;if(got)h.toast('گورگەکە مێگەلەکەی بڵاو کردەوە','کاتی زیاتری دەوێت');else{h.count('wolf',1);h.sfx('check');h.toast(dog?'سەگەکەت گورگەکەی ڕاونا!':'گورگەکەت ترساند!','')}}
  /* the night: a fox at the coops */
  night(){const R=this.R,h=this.h;if(!R||!(R.hen>2)||Math.random()>.3)return;if(R.dog)return h.toast('سەگەکەت شەو ڕێوییەکەی دەرکرد','مریشکەکانت سەلامەتن');const n=1+(Math.random()<.4);R.hen-=n;h.again();h.toast('ڕێوی '+fa(n)+' مریشکی برد','سەگێکی پاسەوان لە بازاڕی ئاژەڵ بکڕە');h.save()}
  /* ── the market ── */
  price(k){const d=this.h.day(),i=Object.keys(TR).indexOf(k),q=Math.sin(d*12.9898+i*78.233)*43758.5453,f=q-Math.floor(q);return Math.round(TR[k][1]*(.8+.5*f)/5)*5}
  sellv(k){return Math.round(this.price(k)*.9*this.deal/5)*5}
  row(){const R=this.R;if(!R)return[];return[['fair','بازاڕی ئاژەڵ','ئەمڕۆ: '+Object.keys(TR).map(k=>TR[k][0]+' '+this.h.ku(this.price(k))).join(' · '),[],1],['past','لەوەڕاندن',this.n?fa(this.n)+' سەر مەڕ و بزن · سەگی پاسەوان: '+(R.dog?'هەیە':'نییە'):'مەڕ یان بزنت نییە، لە بازاڕی ئاژەڵ بیکڕە',[],1]]}
  do(k){const h=this.h,R=this.R,ku=h.ku,q=k.split(':');if(!R)return;
    if(q[1]==='out')this.start();else if(q[1]==='end')this.end(['مێگەلەکە گەڕایەوە','']);
    else if(q[1]==='tab'){this.sel=!this.sel;h.sfx('tap')}
    else if(q[1]==='hag'){if(this.dt_>0)return;h.fine('مامەڵە: لە کاتی خۆیدا دەست بدە',1,v=>{this.deal=.92+.24*v;this.dt_=60;const p=this.men[0];if(p)h.say(p,TRADER,'بازرگان');h.toast(v>.6?'نرخێکی باشترت وەرگرت':'بازرگانەکە پێکەنی',(this.deal>=1?'+':'−')+fa(Math.abs(this.deal-1)*100)+'٪')})}
    else if(q[1]==='gmilk')h.hands('بزنەکان دەدۆشیت',3,()=>{R.gm=Date.now();const l=R.goat*3;h.put('milk',l);h.count('milk',l);h.xp(6);h.sfx('coin');h.toast('+'+fa(l)+' لیتر شیری بزن','');h.save()});
    else if(q[1]==='buy'){const i=q[2],T_=TR[i];if(i==='dog'){if(R.dog||!h.pay(150))return h.sfx('no');R.dog=1;h.sfx('buy');h.toast('سەگێکی پاسەوانت کڕی','مریشک و مێگەلەکەت دەپارێزێت')}else{if((R[i]||0)>=T_[2]){h.sfx('no');return h.toast('شوێنت نەماوە','')}if(!h.pay(Math.round(this.price(i)/this.deal/5)*5))return h.sfx('no');R[i]=(R[i]||0)+1;if(i==='cow')R.milk[R.cow-1]=Date.now();h.sfx('buy');h.toast(T_[0]+'ێکت کڕی','لە گەوڕەکەتە');h.count('trade',1)}h.again();h.save()}
    else if(q[1]==='sell'){const i=q[2],m=i==='hen'?5:1;if(!((R[i]||0)>=m)||i==='cow'&&R.cow<2)return h.sfx('no');const v=this.sellv(i)*m;R[i]-=m;h.earn(v);h.sfx('coin');h.count('trade',1);h.toast((m>1?fa(m)+' ':'')+TR[i][0]+' فرۆشرا','+'+ku(v));h.again();h.save()}}
  go(id){const h=this.h,D=id==='fair'?['بازاڕی ئاژەڵ',...h.fair()]:['گەوڕەکە',...this.H];h.nav(D);this.aim=D}
  market(dt,me){const h=this.h,[x,z]=h.fair(),d=hyp(me.x-x,me.z-z);if(d<75&&!this.men.length&&me.city){for(const[k,X,Z,a,c]of[['m4',2.6,3.4,.3,'arms'],['k1',-6.2,3.4,2.6,'chat'],['k3',4.1,-1.1,0,'look']]){const w=h.w(X,Z),p=h.person(k,w[0],h.foot(...w),w[1],h.yaw()+a);if(p){h.play(p,c);this.men.push(p)}}}else if((d>95||!me.city)&&this.men.length){for(const p of this.men)h.gone(p);this.men=[]}
    if(d>12.5||h.busy())return null;const R=this.R,ku=h.ku;if(!me.foot)return['بازاڕی ئاژەڵ · دابەزە',[]];if(!this.hi){this.hi=1;if(this.men[0])h.say(this.men[0],TRADER,'بازرگان')}
    const L=this.sel?['sheep','goat','calf','cow','hen'].filter(k=>k==='hen'?R.hen>7:k==='cow'?R.cow>1:R[k]>0).map(k=>['a:sell:'+k,(k==='hen'?'٥ ':'')+TR[k][0]+' · '+ku(this.sellv(k)*(k==='hen'?5:1))]):[...['sheep','goat','cow'].map(k=>['a:buy:'+k,TR[k][0]+' · '+ku(Math.round(this.price(k)/this.deal/5)*5)]),...(R.dog?[]:[['a:buy:dog','سەگی پاسەوان · '+ku(150)]])];return[this.sel?'فرۆشتن':'کڕین',[...L,...(this.dt_>0?[]:[['a:hag','مامەڵە بکە']]),['a:tab',this.sel?'دەمەوێت بکڕم':'دەمەوێت بفرۆشم']]]}
  /* extra buttons at the barn */
  barn(){const R=this.R,L=[];if(!this.out&&this.n)L.push(['a:out','بیانبە بۆ لەوەڕ']);if(R.goat&&Date.now()>(R.gm||0)+5*6e4&&!this.out)L.push(['a:gmilk','بزنەکان بدۆشە']);return L}
  update(dt,me){if(this.dt_>0&&(this.dt_-=dt)<=0)this.deal=1;if(!this.R)return null;if(this.aim&&hyp(me.x-this.aim[1],me.z-this.aim[2])<13){this.h.endNav(this.aim);this.aim=null}const m=this.market(dt,me);if(!m)this.hi=0;if(this.out)return this.walk(dt,me)||m;return m}
}
const lerp_=(a,b,dt)=>(a||0)+(b-(a||0))*Math.min(1,dt*3);

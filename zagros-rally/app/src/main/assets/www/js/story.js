// Stories: things that go from hand to hand through Sirwan while the player follows them. Four of them, with people who are all invented. Kept in S.story {i which, n step, d done}.
// h: what main.js lends (see STO there).
import {T} from './gfx.js';
import {TALE} from './words.js';
import {COW,THIEF,WATER} from './words2.js';
import {Beast} from './herd.js';
const hyp=Math.hypot,fa=n=>String(Math.round(n)).replace(/\d/g,d=>'٠١٢٣٤٥٦٧٨٩'[d]),clamp=(v,a,b)=>Math.min(b,Math.max(a,v)),ang=a=>Math.atan2(Math.sin(a),Math.cos(a));
/* room, id: somebody in a room of js/rooms.js; k, D: a body and a place outside; side: beside the road there; food, egg, pay: what he wants first; by: seconds on the way;
   t: his line (or the number of the step); cow: the lost animal stands here; lead: it has to come along; run: he runs away; fix: work with the hands; pick: [answer, trust, money] */
export const TALES=[
  {id:'radio',n:'ڕادیۆکەی چایخانە',L:TALE,prize:600,end:'چا بەخۆڕایی',S:[
    {who:'مام سالار',room:'tea',id:'old',D:[-241.2,-206.9],go:'بچۆ چایخانە و لەگەڵ مام سالار قسە بکە',yes:'با بیدۆزمەوە'},
    {who:'وەستا کەمال',k:'m2',D:[-290,-308.6],go:'وەستا کەمال لای وەرشەی ماتۆڕەکانە، خواردنێکی بۆ ببە',food:1,yes:'خواردنەکەی بدەرێ'},
    {who:'پورە نەسرین',k:'w2',D:[-196,-706],go:'پورە نەسرین لە کۆڵانەکەی ئێوەیە، چوار هێلکەی بۆ ببە',egg:4,yes:'هێلکەکانی بدەرێ'},
    {who:'مامۆستا ڕەحیم',room:'mosque',id:'imam',D:[-27,-158.3],go:'بچۆ مزگەوتی فیردەوس و لە مامۆستا ڕەحیم بپرسە',yes:'لە ڕادیۆکە بپرسە'},
    {who:'پاسەوانی نەخۆشخانە',k:'m4',D:[540,722],go:'پاسەوانەکە لەبەردەم نەخۆشخانەیە',yes:'ڕادیۆکە وەربگرە'},
    {who:'وەستای ڕادیۆ',k:'k2',D:[-187.8,-156.7],go:'ڕادیۆکە بگەیەنە وەرشەی مۆبایل پێش ئەوەی کات تەواو بێت، بە بێ پێکدادان',by:240,pay:60,yes:'چاکی بکەرەوە'},
    {who:'مام سالار',room:'tea',id:'old',D:[-241.2,-206.9],go:'ڕادیۆکە ببەرەوە بۆ مام سالار',yes:'فەرموو، ڕادیۆکەت'}]},
  {id:'cow',n:'مانگای ونبوو',L:COW,prize:700,end:'',S:[
    {who:'مام حەسەن',k:'k1',side:1,D:[-215,-790],go:'مام حەسەن لە سەر ڕێگای گەوڕەکان چاوەڕێتە',yes:'چی بووە؟',t:0},
    {who:'شوانەکە',k:'k3',D:[-125,-812],go:'شوانەکە لە لەوەڕگایە، لێی بپرسە',yes:'مانگایەکی قاوەییت نەبینیوە؟',t:1},
    {who:'نازداری مانگا',cow:1,D:[-165,-985],go:'لە خوارەوە لای باخەکان بگەڕێ',yes:'گوریسەکەی بگرە'},
    {who:'مام حەسەن',k:'k1',side:1,D:[-215,-790],lead:1,go:'مانگاکە بە پێ بەرەوە بۆ مام حەسەن',yes:'فەرموو، مانگاکەت',t:2}]},
  {id:'thief',n:'دزی بازاڕ',L:THIEF,prize:800,end:'',S:[
    {who:'حاجی مەحمود',k:'m4',D:[-262,-244],go:'حاجی مەحمود لە بازاڕ هاوار دەکات، بچۆ لای',yes:'چی بووە حاجی؟',t:0},
    {who:'چایچی',room:'tea',id:'keep',D:[-241.2,-206.9],go:'لە چایچییەکە بپرسە',yes:'کابرایەکی کراس سوورت بینی؟',t:1},
    {who:'دزەکە',k:'m1',tint:['#a3201c','#2a2d33'],side:1,D:[-95,-360],run:1,go:'کابراکە لەم ناوەیە. بە پێ لێی نزیک ببەوە و بیگرە',yes:'بیگرە',t:2},
    {who:'دزەکە',k:'m1',tint:['#a3201c','#2a2d33'],here:1,D:[-95,-360],go:'بڕیار بدە چی لێ بکەیت',pick:[['لێی خۆش ببە',12,0],['بیدە دەست پۆلیس',2,150]]},
    {who:'حاجی مەحمود',k:'m4',D:[-262,-244],go:'قاسەکە ببەرەوە بۆ حاجی مەحمود',yes:'فەرموو، قاسەکەت',t:3}]},
  {id:'water',n:'ئاوی دوو دراوسێ',L:WATER,prize:650,end:'',S:[
    {who:'پورە گوڵاڵە',k:'w3',side:1,D:[-150,-640],go:'پورە گوڵاڵە لە کۆڵانەکەی توڕەیە، بچۆ لای',yes:'چی بووە پورە؟',t:0},
    {who:'کاک سۆران',k:'m3',side:1,D:[-172,-668],go:'بچۆ لای سۆرانی دراوسێی',yes:'گلەییەکەی پێ بڵێ',t:1},
    {who:'بۆڕییەکە',pipe:1,side:1,D:[-118,-625],go:'بۆڕییە سەرەکییەکە بپشکنە',pay:40,fix:['بۆڕییەکە ببڕە','بۆڕییە نوێیەکە توند بکە'],yes:'بۆڕییەکە بگۆڕە'},
    {who:'پورە گوڵاڵە',k:'w3',side:1,D:[-150,-640],go:'بگەڕێوە لای پورە گوڵاڵە و ڕێکیان بخە',t:2,pick:[['ڕۆژێک بۆ ئەو، ڕۆژێک بۆ تۆ',6,0],['تانکییەکی هاوبەش · لەسەر من',14,-150]]},
    {who:'کاک سۆران',k:'m3',side:1,D:[-172,-668],go:'هەواڵەکە بە سۆران بڵێ',yes:'کێشەکە چارەسەر بوو',t:3}]}];
export class Story{
  constructor(h,TL=TALES,K='y'){/* TL: the stories, K: the letter its buttons begin with */this.h=h;this.TL=TL;this.K=K;this.p=null;this.t=0;this.w=0;this.cow=null}
  get R(){const S=this.h.S,R=S.story=S.story||{n:0,on:0};if(!R.d){R.d={};R.i=0;if(R.n>=TALES[0].S.length)R.d.radio=1}return R}
  get T(){return this.TL[this.R.i]}
  /* called with the prize when the last step is done; the line of a step */
  end(T){const h=this.h;if(T.id==='radio')h.tfree(1);h.count('story',1)}
  line(s){return this.T.id==='radio'?this.R.n:s.t}
  get step(){const T=this.T;return T&&T.S[this.R.n]}
  /* the old radio stands in the tea house again */
  get done(){return!!this.R.d.radio}
  row(){const R=this.R,s=this.step,L=[];if(s)L.push(['story','چیرۆک: '+this.T.n,fa(R.n+1)+' لە '+fa(this.T.S.length)+' · '+s.go,[]]);/* the ones already told, and one new one without its name: what comes later stays a secret */let fresh=0;TALES.forEach((T,i)=>{if(i===R.i&&s)return;const d=R.d[T.id];if(!d&&fresh++)return;L.push(['',d?'چیرۆک: '+T.n:'چیرۆکێکی نوێ',d?'تەواو بوو':'؟؟؟ · '+this.h.ku(T.prize),[['y:go:'+i,d?'دووبارە':'دەستی پێ بکە']]])});return L.map(q=>[...q,7])}
  clean(){const h=this.h;if(this.p){h.gone(this.p);this.p=null}if(this.D){h.endNav(this.D);this.D=null}if(this.cow){this.cow.del();this.cow=null}if(this.pg){h.scene.remove(this.pg);this.pg.geometry.dispose();this.pg.material.dispose();this.pg=null}this.xz=this.at_=null;this.go=0;this.fl=0;this.busy=0;this.mark()}
  /* a golden arrow over the one to talk to */
  mark(p,y=2.02){const h=this.h;if(!p||document.body.classList.contains('dl_')){if(this.mk)this.mk.visible=false;return}if(!this.mk){const g=new T.ConeGeometry(.12,.24,4);g.rotateX(Math.PI);this.mk=new T.Mesh(g,new T.MeshBasicMaterial({color:'#ffc21a'}));h.scene.add(this.mk)}const t=performance.now()/1000;this.mk.visible=true;this.mk.position.set(p.x,p.y+(p.cur==='sit'?1.62:y)+Math.sin(t*3)*.05,p.z);this.mk.rotation.y=t*1.6}
  /* the conversation of a step; then the step goes on as always */
  chat(s){const h=this.h,p=s.room?h.man(s.id):this.p,L=typeof s.talk==='function'?s.talk(this.R):s.talk;this.busy=1;this.mark();if(s.room)h.sit(s.id);h.talk({p:s.phone?null:p||null,who:s.phone||s.who,L,pick:s.pick&&s.pick.map(q=>q[0]+(q[2]<0?' · '+h.ku(-q[2]):''))},i=>{this.busy=0;if(s.room)h.sit();if(this.step!==s)return;if(s.pick)this.do(this.K+':pick'+i);else this.fin(s)},()=>{this.busy=0})}
  fin(s){const h=this.h;if(s.food)h.food();if(s.egg)h.use('egg',s.egg);this.next(s)}
  nav(){const s=this.step;if(!s||s.here||s.is||s.phone)return;const D=['چیرۆک: '+s.who,...this.spot(s)];if(this.h.nav(D)){this.D=D;this.R.on=1}}
  spot(s){if(s.room)return s.D;if(s.here&&this.last)return this.last;if(this.at_!==s){this.at_=s;this.xz=s.side?this.h.side(...s.D):null;this.sd=!!s.side}return this.xz||s.D}
  /* what he needs: '' when the player has it */
  miss(s){const h=this.h;return s.food&&!h.food(1)?'خواردنت پێ نییە، لە مارکێت بیکڕە':s.egg&&!((h.load().egg||0)>=s.egg)?'چوار هێلکەت پێ نییە، لە مارکێت یان کولانەکەت بیهێنە':s.lead&&(!this.cow||hyp(this.cow.x-this.me.x,this.cow.z-this.me.z)>13)?'مانگاکە لەگەڵت نییە':''}
  /* the buttons for one of the people in a room */
  room(id){const s=this.step;return s&&s.room&&s.id===id?[[this.K+':say',s.yes]]:[]}
  do(k){const h=this.h,R=this.R,s=this.step;if(k.startsWith('y:go:')){if(s&&R.on&&!this.sure&&!R.d[this.T.id]){this.sure=1;setTimeout(()=>this.sure=0,5000);h.sfx('no');return h.toast('چیرۆکی «'+this.T.n+'» تەواو نەبووە','بۆ گۆڕین جارێکی تر دایبگرە')}this.clean();R.i=+k.slice(5);R.n=0;R.on=0;h.save();h.toast('چیرۆک: '+this.T.n,this.step.go);this.nav();return}
    if(!s||this.w>0&&!s.room||this.busy)return;const m=this.miss(s);if(m){h.sfx('no');return h.toast('چیرۆک',m)}
    if(k.startsWith(this.K+':pick')){const q=s.pick&&s.pick[+k[6]];if(!q||q[2]<0&&!h.pay(-q[2]))return h.sfx('no');if(s.key)(R.pk=R.pk||{})[s.key]=+k[6];h.trust(q[1]);if(q[2]>0)h.earn(q[2]);return this.next(s)}
    if(k===this.K+':say'&&s.talk)return s.pay&&!h.pay(s.pay)?h.sfx('no'):this.chat(s);
    if(k!==this.K+':say'||s.pick)return;if(s.pay&&!h.pay(s.pay))return h.sfx('no');if(s.fix){this.busy=1;const f=i=>h.fine(s.fix[i],i,()=>h.hands(s.fix[i],2.4,()=>{this.busy=0;if(i+1<s.fix.length){this.busy=1;f(i+1)}else this.next(s)}));return f(0)}
    this.fin(s)}
  next(s){const h=this.h,R=this.R,T=this.T,p=s.room?h.man(s.id):this.p,i=this.line(s);this.w=s.talk?.5:1.4;if(s.box&&this.pg&&this.pg.userData.lid)this.pg.userData.lid.rotation.x=-1.9;if(p&&i!==undefined&&!s.pick)h.say(p,T.L[i],s.who);if(s.cow){this.taken=1}if(s.lead&&this.cow){const c=this.cow;this.cow=null;c.a&&(c.a.pose='graze');setTimeout(()=>c.del(),9000)}h.sfx('check');if(this.D){h.endNav(this.D);this.D=null}this.last=this.p?[this.p.x,this.p.z]:null;const nx=T.S[R.n+1];if(this.p&&nx&&nx.here){/* the same person stays */}else{this.old=this.p?{p:this.p,t:16}:null;this.p=null}
    R.n++;R.on=1;this.go=0;this.fl=0;h.trust(1);this.mark();if(!this.step){R.d[T.id]=1;h.earn(T.prize);h.trust(10);this.end(T);h.again();h.sfx('coin');h.toast('چیرۆکەکە تەواو بوو!','+'+h.ku(T.prize)+(T.end?' · '+T.end:''))}else this.call=2.5;h.save()}
  /* somebody who does not want to be caught: along the road, slower and slower */
  flee(dt,p,me){const h=this.h,f=this.fl||(this.fl={t:0,v:0});f.t+=dt;const d=hyp(me.x-p.x,me.z-p.z);if(!f.on){if(d<15&&me.foot){f.on=1;f.t=0;h.sfx('no',.4);h.toast('ڕای کرد!','بەدوایدا ڕابکە')}else return}
    const V=clamp(5.1-f.t*.11,2.2,5.1),a=h.along(p.x,p.z,p.x-me.x,p.z-me.z);p.yaw+=ang(a-p.yaw)*Math.min(1,dt*7);const o={x:p.x+Math.sin(p.yaw)*V*dt,z:p.z+Math.cos(p.yaw)*V*dt};h.push(o,p.y);p.x=o.x;p.z=o.z;p.y+=(h.foot(p.x,p.z)-p.y)*Math.min(1,dt*12);h.walk(p,V);if(d<1.7&&me.foot){h.play(p,'idle');this.next(this.step)}else if(d>75){/* lost him */h.gone(p);this.p=null;this.fl=0;h.toast('لێت ون بوو','دووبارە بگەڕێوە بۆ شوێنەکە')}}
  update(dt,me){const h=this.h,s=this.step;this.me=me;this.w=Math.max(0,this.w-dt);this.mark(this.busy||!s||!me.city?null:s.room?h.inside()&&h.man(s.id):this.p&&!s.run?this.p:null);const o=this.old;if(o&&(o.t-=dt)<0){h.gone(o.p);this.old=null}if(this.busy)return null;if(!s||!me.city){if(this.p){h.gone(this.p);this.p=null}return null}
    /* he is called */if(s.phone){this.call=0;if(!this.w&&h.calm()&&!h.inside()&&(this.pt=(this.pt||0)+dt)>5){this.pt=0;h.sfx('horn',.25);this.chat(s)}return null}
    if(this.call&&(this.call-=dt)<=0){this.call=0;h.toast('چیرۆک',s.go);if(!h.inside())this.nav();else this.late=1}if(this.late&&!h.inside()){this.late=0;this.nav()}
    /* against the clock */if(s.by){if(!this.go)this.go={t:s.by,d:h.dmg()};const g=this.go;if(!h.inside())g.t-=dt;if(!s.soft&&h.dmg()>g.d+.06||g.t<0||h.dead()){this.go=0;this.R.n--;h.toast(...(s.bad?[s.bad[g.t<0?0:1],s.bad[2]]:[g.t<0?'درەنگ کەوتیت، گۆرانییەکە وەستا':'ڕادیۆکە تەکانی خوارد!','بگەڕێوە لای پاسەوانەکە']));h.sfx('no');if(this.D){h.endNav(this.D);this.D=null}this.nav();h.save();return null}g.d=Math.min(g.d,h.dmg())}
    /* the cow comes along */if(s.lead){if(!this.cow){const q=h.free(me.x+3,me.z+3);if(q&&me.foot)this.cow=new Beast(h,'cow',...q,COWC)}const c=this.cow;if(c&&!h.inside()){c.jump(me.x,me.z,45);c.to(dt,me.x,me.z,2.4,hyp(c.x-me.x,c.z-me.z)>7);if(!me.foot&&me.v>4)return[(s.cown||'نازدار')+' بە پێ دێت، هێواش بە',[]]}}
    if(s.room){if(this.p){h.gone(this.p);this.p=null}/* inside, the arrow over his head shows the way */if(this.D&&h.inside()){h.endNav(this.D);this.D=null}return null}
    const[x,z]=this.spot(s),d=hyp(me.x-x,me.z-z);
    if(s.cow||s.pipe){if(d<90&&s.cow&&!this.cow&&h.ready(x,z)){const q=h.free(x,z);if(q)this.cow=new Beast(h,'cow',...q,COWC)}if(s.cow&&this.cow&&this.cow.a){this.cow.to(0,x,z,99);this.cow.a.pose='graze'}if(s.pipe&&d<90&&!this.pg&&h.ready(x,z))this.pg=s.box?h.box(x,z):h.pipe(x,z);const c=s.cow&&this.cow,e=c?hyp(me.x-c.x,me.z-c.z):d;if(e>3.2||this.w>0||h.inside()||this.busy)return null;if(!me.foot)return[s.who+' · دابەزە',[]];return[s.who,[[this.K+':say',s.yes+(s.pay?' · '+h.ku(s.pay):'')]]]}
    if(d<70&&!this.p&&h.ready(x,z,s.k)){if(!this.xz&&!s.here){this.xz=h.spotAt(x,z);return null}this.p=h.person(s.k,x,h.foot(x,z),z,0);if(this.p){if(s.tint)h.dye(this.p,...s.tint);h.play(this.p,'idle')}}else if(d>95&&this.p&&!this.fl){h.gone(this.p);this.p=null}
    const p=this.p;if(!p)return null;if(s.run){this.flee(dt,p,me);return this.fl&&this.fl.on?['بیگرە!',[]]:null}const pd=hyp(me.x-p.x,me.z-p.z);if(pd>7)return null;const a=Math.atan2(me.x-p.x,me.z-p.z);p.yaw+=ang(a-p.yaw)*Math.min(1,dt*4);if(pd>3||this.w>0||h.inside())return null;if(!me.foot)return[s.who+' · دابەزە',[]];const m=this.miss(s);
    if(s.talk)return[m||s.who,m?[]:[[this.K+':say',s.yes||'قسەی لەگەڵ بکە']]];
    if(s.pick){if(s.t!==undefined&&this.told!==s){this.told=s;h.say(p,this.T.L[s.t],s.who);this.w=2;return null}return[s.who,s.pick.map((q,i)=>[this.K+':pick'+i,q[0]+(q[2]<0?' · '+h.ku(-q[2]):'')])]}return[m||s.who,m?[]:[[this.K+':say',s.yes+(s.pay?' · '+h.ku(s.pay):'')]]]}
}
const COWC=['#6a3a1f','#2a170d','#7a4a2a',0];

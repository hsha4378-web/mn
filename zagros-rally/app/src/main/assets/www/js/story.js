// The story «ڕادیۆکەی چایخانە»: an old radio went from hand to hand through Sirwan; the player follows it. Seven steps with seven people, all invented. Kept in S.story.
// h: what main.js lends (see STO there).
import {TALE} from './words.js';
const hyp=Math.hypot,fa=n=>String(Math.round(n)).replace(/\d/g,d=>'٠١٢٣٤٥٦٧٨٩'[d]);
/* where: a room of js/rooms.js or a place outside; what he wants first: food, eggs, money; by: seconds on the way */
export const STEP=[
  {who:'مام سالار',room:'tea',id:'old',D:[-241.2,-206.9],go:'بچۆ چایخانە و لەگەڵ مام سالار قسە بکە',yes:'با بیدۆزمەوە'},
  {who:'وەستا کەمال',k:'m2',D:[-290,-308.6],go:'وەستا کەمال لای وەرشەی ماتۆڕەکانە، خواردنێکی بۆ ببە',food:1,yes:'خواردنەکەی بدەرێ'},
  {who:'پورە نەسرین',k:'w2',D:[-196,-706],go:'پورە نەسرین لە کۆڵانەکەی ئێوەیە، چوار هێلکەی بۆ ببە',egg:4,yes:'هێلکەکانی بدەرێ'},
  {who:'مامۆستا ڕەحیم',room:'mosque',id:'imam',D:[-27,-158.3],go:'بچۆ مزگەوتی فیردەوس و لە مامۆستا ڕەحیم بپرسە',yes:'لە ڕادیۆکە بپرسە'},
  {who:'پاسەوانی نەخۆشخانە',k:'m4',D:[540,722],go:'پاسەوانەکە لەبەردەم نەخۆشخانەیە',yes:'ڕادیۆکە وەربگرە'},
  {who:'وەستای ڕادیۆ',k:'k2',D:[-187.8,-156.7],go:'ڕادیۆکە بگەیەنە وەرشەی مۆبایل پێش ئەوەی کات تەواو بێت، بە بێ پێکدادان',by:240,pay:60,yes:'چاکی بکەرەوە'},
  {who:'مام سالار',room:'tea',id:'old',D:[-241.2,-206.9],go:'ڕادیۆکە ببەرەوە بۆ مام سالار',yes:'فەرموو، ڕادیۆکەت'}];
const PRIZE=600;
export class Story{
  constructor(h){this.h=h;this.p=null;this.t=0;this.w=0}
  get R(){const S=this.h.S;return S.story=S.story||{n:0,on:0}}
  get step(){return STEP[this.R.n]}
  get done(){return this.R.n>=STEP.length}
  row(){const R=this.R,s=this.step;return[s?['story','چیرۆک: ڕادیۆکەی چایخانە',fa(R.n+1)+' لە '+fa(STEP.length)+' · '+s.go,[]]:['','چیرۆک: ڕادیۆکەی چایخانە','تەواو بوو. ڕادیۆکە لە چایخانەیە و چای تۆ بەخۆڕاییە',[['y:again','دووبارە دەستی پێ بکە']]]].map(q=>[...q,2])}
  nav(){const s=this.step;if(!s)return;const D=['چیرۆک: '+s.who,...this.spot(s)];if(this.h.nav(D)){this.D=D;this.R.on=1}}
  spot(s){if(s.room)return s.D;if(this.at_!==s){this.at_=s;this.xz=null}return this.xz||s.D}
  /* what he needs: '' when the player has it */
  miss(s){const h=this.h;return s.food&&!h.food(1)?'خواردنت پێ نییە، لە مارکێت بیکڕە':s.egg&&!((h.load().egg||0)>=s.egg)?'چوار هێلکەت پێ نییە، لە مارکێت یان کولانەکەت بیهێنە':''}
  /* the buttons for one of the people in a room */
  room(id){const s=this.step;return s&&s.room&&s.id===id?[['y:say',s.yes]]:[]}
  do(k){const h=this.h,R=this.R,s=this.step;if(k==='y:again'){this.h.S.story={n:0,on:0};h.free(0);h.save();return h.toast('چیرۆکەکە لە سەرەتاوە','')}if(k!=='y:say'||!s||this.w>0)return;const m=this.miss(s);if(m){h.sfx('no');return h.toast('چیرۆک',m)}if(s.pay&&!h.pay(s.pay))return h.sfx('no');
    if(s.food)h.food();if(s.egg)h.use('egg',s.egg);const p=s.room?h.man(s.id):this.p;this.w=3;if(p)h.say(p,TALE[R.n],s.who);h.sfx('check');if(this.D){h.endNav(this.D);this.D=null}this.old=this.p?{p:this.p,t:16}:null;this.p=null;R.n++;R.on=1;this.go=0;h.trust(1);
    if(this.done){h.earn(PRIZE);h.trust(10);h.free(1);h.again();h.sfx('coin');h.toast('چیرۆکەکە تەواو بوو!','+'+h.ku(PRIZE)+' · چا بەخۆڕایی')}else this.call=6;h.save()}
  update(dt,me){const h=this.h,s=this.step;this.w=Math.max(0,this.w-dt);const o=this.old;if(o&&(o.t-=dt)<0){h.gone(o.p);this.old=null}if(!s||!me.city){if(this.p){h.gone(this.p);this.p=null}return null}
    if(this.call&&(this.call-=dt)<=0){this.call=0;h.toast('چیرۆک',s.go);if(!h.inside())this.nav();else this.late=1}if(this.late&&!h.inside()){this.late=0;this.nav()}
    /* against the clock */if(s.by){if(!this.go)this.go={t:s.by,d:h.dmg()};const g=this.go;if(!h.inside())g.t-=dt;if(h.dmg()>g.d+.06||g.t<0||h.dead()){this.go=0;this.R.n--;h.toast(g.t<0?'درەنگ کەوتیت، گۆرانییەکە وەستا':'ڕادیۆکە تەکانی خوارد!','بگەڕێوە لای پاسەوانەکە');h.sfx('no');if(this.D){h.endNav(this.D);this.D=null}this.nav();h.save();return null}g.d=Math.min(g.d,h.dmg())}
    if(s.room){if(this.p){h.gone(this.p);this.p=null}return null}
    const[x,z]=this.spot(s),d=hyp(me.x-x,me.z-z);if(d<70&&!this.p&&h.ready(x,z,s.k)){if(!this.xz){this.xz=h.spotAt(x,z);return null}this.p=h.person(s.k,x,h.foot(x,z),z,0);if(this.p)h.play(this.p,'idle')}else if(d>95&&this.p){h.gone(this.p);this.p=null}
    const p=this.p;if(!p||d>7)return null;const a=Math.atan2(me.x-p.x,me.z-p.z);p.yaw+=Math.atan2(Math.sin(a-p.yaw),Math.cos(a-p.yaw))*Math.min(1,dt*4);if(d>3||this.w>0||h.inside())return null;if(!me.foot)return[s.who+' · دابەزە',[]];const m=this.miss(s);return[m||s.who,m?[]:[['y:say',s.yes+(s.pay?' · '+h.ku(s.pay):'')]]]}
}

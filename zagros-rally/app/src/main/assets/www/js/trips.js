// Reasons to see the whole map: goods from town to town, the places worth a visit, and the workshops where a car is put right after a crash. The state is kept in S.trips.
// h: what main.js lends (see TRP there); like in js/jobs.js, whose vehicles and marks are used here as well.
import {clamp} from './gfx.js';
import {YARD} from './yards.js';
const hyp=Math.hypot,fa=n=>String(Math.round(n)).replace(/\d/g,d=>'٠١٢٣٤٥٦٧٨٩'[d]),pick=a=>a[Math.random()*a.length|0],km=d=>{const v=Math.round(d/100);return fa(v/10|0)+(v%10?'٫'+fa(v%10):'')+' کم'};
/* where goods are loaded and unloaded: id, name, x, z, side of the map it needs (1 Halabja, 2 Khurmal) */
export const DEPOT=[['sir','سیروان',-197.7,-157.9,0],['hal','هەڵەبجە',4319.9,8404,1],['khu','خورماڵ',8763,-4993,2],['ahm','ئەحمەداوا',11503.5,-4768.6,2],['ana','عەنەب',6891.3,4999.7,1]];
/* what is sent from a place */
const GOODS={sir:['هەناری سیروان','ماستی مەڕ','گەنمی شارەزوور'],hal:['کەلوپەلی ماڵ','جلوبەرگ','دەرمان بۆ نەخۆشخانە'],khu:['گوێزی خورماڵ','برنجی شارەزوور','سەوزەی تازە'],ahm:['گوێزی ئەحمەداوا','هەنجیری وشک'],ana:['میوەی عەنەب','هەنگوین']};
/* light goods go in the own car, heavy ones in a lorry that is lent */
export const PAY={base:60,m:.032,heavy:1.7,trust:20};
export const fare=(d,heavy)=>Math.round((PAY.base+d*PAY.m)*(heavy?PAY.heavy:1)/5)*5;
/* the places worth a visit: id, name, x, z, how near, reward, one sentence, side of the map */
export const SIGHT=[
  ['mos','مزگەوتی سەلاحەدین',250.9,175.5,45,80,'مزگەوتێکی ناسراوی ناو سیروان',0],['tut','دار تووە گەورەکە',-364.7,-586.6,35,80,'سێبەرێکی گەورە لە سەر کۆڵانەکە',0],['lib','کتێبخانەی گشتیی سیروان',-158,92,40,80,'شوێنی کتێب و خوێندنەوە',0],
  ['mon','مۆنۆمێنتی هەڵەبجە',3047,7537,95,200,'یادگاری شەهیدانی کیمیابارانی ١٦ی ئازاری ١٩٨٨',1],['shw','گۆڕستانی شەهیدانی هەڵەبجە',5220,8600,95,150,'ڕێز و وەفا بۆ شەهیدان',1],['maw','پەیکەری مەولەوی',2920.5,6773.5,45,120,'مەولەوی، شاعیری گەورەی کورد',1],['gmh','مزگەوتی گەورەی هەڵەبجە',4225.5,8512.9,50,100,'لە ناوجەرگەی بازاڕی هەڵەبجە',1],['par','پارک و شاری یاریی هەڵەبجە',5690,9510,120,120,'باخ و یاری بۆ هەموو خێزانێک',1],['uni','زانکۆی هەڵەبجە',7463.9,9081.2,120,120,'لە ڕۆژهەڵاتی شار',1],['tav','تاڤگەی بەرکەورگ',603.9,10751.3,130,250,'ئاو لە بەرزاییەوە دەڕژێتە خوارەوە',1],
  ['qal','قەڵای خورماڵ',9147,-5257,130,150,'گردێکی کۆنی ناو خورماڵ',2],['gmk','مزگەوتی گەورەی خورماڵ',8962.8,-5465.7,50,100,'مزگەوتی سەرەکیی خورماڵ',2],['kan','کانییە گەورەکەی نزیک شیرەمەڕ',6550.5,-7079.9,150,200,'ئاوەکەی دەڕژێتە ناو زەڵم',2],['ahm','ئەحمەداوا',11503.5,-4768.6,130,200,'گوندی ئاو و دار و سێبەر',2]];
const ALLSEEN=1000;
export const SHOPS=['fix1','fix2','fix3'],TOWNOF={fix1:'سیروان',fix2:'هەڵەبجە',fix3:'خورماڵ'};
/* what putting a car right costs in a workshop: less than the mechanic of the phone and much less than at once on the road (main.js repair) */
export const cost=dmg=>dmg<.02?0:Math.ceil(8+dmg*45);
export class Trips{
  constructor(h){this.h=h;this.W=null;this.O=null;this.t=0;this.st=0;this.job=null}
  get R(){const S=this.h.S,R=S.trips=S.trips||{};R.seen=R.seen||{};return R}
  get on(){return!!this.W}
  /* only what lies on the map that is loaded */
  has(s){return this.h.side()>=s}
  depots(){return DEPOT.filter(d=>this.has(d[4]))}
  near(x,z){return this.depots().reduce((a,b)=>hyp(b[2]-x,b[3]-z)<hyp(a[2]-x,a[3]-z)?b:a)}
  /* the town of the others that a race between towns ends in */
  goal(x,z){const n=this.near(x,z),L=this.depots().slice(0,3).filter(d=>d!==n&&hyp(d[2]-x,d[3]-z)>2500),d=pick(L);if(!d)return null;const r=this.h.road(d[2],d[3]);return[r[0],r[1],d[1]]}
  /* ── goods ── */
  offers(){const m=this.h.me(),A=this.near(m.x,m.z);if(!this.O||this.O.a!==A||Date.now()>this.O.t){const L=this.depots().filter(d=>d!==A).sort(()=>Math.random()-.5).slice(0,3).map(B=>{const heavy=Math.random()<.45?1:0,d=hyp(A[2]-B[2],A[3]-B[3]);return{b:B,heavy,n:pick(GOODS[A[0]]),kg:heavy?1500+(Math.random()*20|0)*100:40+(Math.random()*12|0)*10,d,pay:fare(d,heavy)}});if(L.length&&!L.some(o=>!o.heavy)){L[0].heavy=0;L[0].kg=80;L[0].pay=fare(L[0].d,0)}this.O={a:A,L,t:Date.now()+6*60e3}}return this.O.L}
  aim(D){const W=this.W,h=this.h;if(W.D)h.endNav(W.D);W.D=D;W.re=4;W.px=undefined;h.nav(D)}
  take(i){const h=this.h,o=this.offers()[i];if(!o||this.W)return;if(h.busy()){h.sfx('no');return h.toast('ئێستا ناکرێت','سەرەتا کارەکەت تەواو بکە')}const no=h.cr.shut('cargo',PAY.trust);if(no){h.sfx('no');return h.toast('ئەم کارەت پێ نادەن',no)}
    const A=this.O.a;this.O=null;this.W={...o,a:A,st:'to',t:0,re:0,ok:1};const r=h.road(A[2],A[3]);this.aim(['کۆگای '+A[1],r[0],r[1]]);h.sfx('tap');h.toast(o.n+' · '+fa(o.kg)+' کگم','بڕۆ بۆ کۆگای '+A[1])}
  load(){const W=this.W,h=this.h;if(W.heavy){W.old=h.own();h.mount('truck',W.D[1],W.D[2]);W.car=h.car()}else W.car=h.car();const r=h.road(W.b[2],W.b[3]);W.st='go';W.t=0;W.dm=h.dmg();W.v=0;W.ac=0;W.sy=0;this.aim(['کۆگای '+W.b[1],r[0],r[1]]);W.max=(h.left()||W.d*1.3)/(W.heavy?13:17)+60;h.sfx('start');h.toast('بارەکە بار کرا','ببە بۆ '+W.b[1]+' · بە هێواشی، با زیانی پێ نەگات')}
  over(){const W=this.W;if(!W)return null;this.W=null;if(W.D)this.h.endNav(W.D);return W}
  back(W){if(W.old&&!this.h.me().foot&&this.h.car()===W.car){const m=this.h.me();this.h.mount(W.old,m.x,m.z,m.yaw)}}
  quit(){const h=this.h,W=this.over();if(!W)return;if(W.st==='to')return h.toast('وازت لێ هێنا','');h.cr.finish('cargo',.1,0,{who:'کۆگای '+W.b[1],left:1});this.back(W)}
  arrive(){const h=this.h,W=this.over(),late=clamp(1.25-Math.max(0,W.t-W.max)/W.max,0,1);h.cr.finish('cargo',W.ok*.65+late*.35,W.pay,{who:'کۆگای '+W.b[1],id:'cargo',parts:[['بارەکە ساغە',W.ok],['لە کاتی خۆیدا',late]]});this.O=null;this.back(W)}
  cargo(dt,m){const W=this.W,h=this.h;W.t+=dt;/* no short cut: whoever is set down elsewhere has lost the load */if(W.st==='go'&&W.px!==undefined&&hyp(m.x-W.px,m.z-W.pz)>90){h.toast('بارەکەت بەجێهێشت','');this.quit();return null}W.px=m.x;W.pz=m.z;if(!h.nav_(W.D)&&(W.re-=dt)<0){W.re=5;if(hyp(m.x-W.D[1],m.z-W.D[2])>24)h.nav(W.D)}const d=hyp(m.x-W.D[1],m.z-W.D[2]);
    if(W.st==='to'){if(d>22||m.v>3)return null;if(!W.heavy&&(m.foot||m.fly||h.small()))return['بە ئۆتۆمبێل وەرە بۆ بارکردن',[['i:quit','وازی لێ بهێنە']]];return['',[['i:load',W.heavy?'بارهەڵگرەکە وەربگرە':'بارەکە بار بکە'],['i:quit','وازی لێ بهێنە']]]}
    if(m.foot){if(hyp(m.x-W.car.o.position.x,m.z-W.car.o.position.z)>170){h.toast('بارەکەت بەجێهێشت','');this.quit()}return null}
    if(h.car()!==W.car){h.toast('بارەکەت بەجێهێشت','');this.quit();return null}
    if(W.t>W.max*3+240){h.toast('زۆر درەنگ بوو','');this.quit();return null}
    /* only knocks and hard jerks hurt the load, not speed */const a=Math.abs(m.v-W.v)/Math.max(dt,.004);W.v=m.v;W.ac+=(a-W.ac)*Math.min(1,dt*6);W.sy-=dt;let bad=W.ac>13?dt*.15:0;const q=h.dmg();if(q>W.dm+.004)bad+=.06+(q-W.dm)*.9;W.dm=q;if(bad){W.ok=clamp(W.ok-bad,0,1);if(W.sy<0&&bad>.03){W.sy=5;h.toast('بارەکە زیانی پێگەیشت','ساغی '+fa(W.ok*100)+'٪')}}
    return d<22?m.v<1.5?['',[['i:drop','بارەکە داگرە']]]:['لێرە ڕابگرە',[]]:null}
  /* ── places worth a visit ── */
  sights(){return SIGHT.filter(s=>this.has(s[7]))}
  look(m){const R=this.R;for(const s of SIGHT){if(R.seen[s[0]]||!this.has(s[7])||hyp(m.x-s[2],m.z-s[3])>s[4]||m.fly||m.v>17)continue;R.seen[s[0]]=1;const n=SIGHT.filter(q=>R.seen[q[0]]).length;this.h.earn(s[5]);this.h.sfx('coin');this.h.cr.count('sight',1);this.h.toast('📍 '+s[1]+' · +'+this.h.ku(s[5]),s[6]);if(n===SIGHT.length&&!R.all){R.all=1;this.h.earn(ALLSEEN);setTimeout(()=>this.h.toast('🏅 هەموو شوێنەکانت بینی!','+'+this.h.ku(ALLSEEN)),2600)}this.h.save();return}}
  next(){const m=this.h.me(),R=this.R,L=this.sights().filter(s=>!R.seen[s[0]]);return L.length?L.reduce((a,b)=>hyp(b[2]-m.x,b[3]-m.z)<hyp(a[2]-m.x,a[3]-m.z)?b:a):null}
  /* ── the workshops ── */
  shops(){return SHOPS.filter((k,i)=>YARD[k]&&this.has(i))}
  shop(dt,m){const h=this.h,J=this.job;if(J){J.t+=dt;h.hold();if((J.s-=dt)<0){J.s=.55;h.sfx(pick(['step','tap','door']),.7)}if(J.t>=J.T){this.job=null;h.fix();h.toast('ئۆتۆمبێلەکەت وەک نوێیە','دەستخۆش وەستا')}return['وەستاکە کار دەکات '+fa(Math.min(99,J.t/J.T*100))+'٪',[]]}
    if(m.foot||m.fly)return null;for(const k of this.shops()){const p=h.w(k,0,6.5);if(hyp(m.x-p[0],m.z-p[1])>10)continue;if(m.v>2)return null;const c=cost(h.dmg());return c?['وەرشە · زیان '+fa(h.dmg()*100)+'٪',[['i:fix','چاکی بکەرەوە · '+h.ku(c)]]]:['وەرشە · ئۆتۆمبێلەکەت ساغە',[]]}return null}
  /* ── buttons and rows ── */
  do(k){const h=this.h,q=k.split(':');if(q[1]==='take')this.take(+q[2]);else if(q[1]==='quit')this.quit();else if(q[1]==='load'){if(this.W&&this.W.st==='to')this.load()}else if(q[1]==='drop'){if(this.W&&this.W.st==='go')this.arrive()}
    else if(q[1]==='see'){const s=this.next();if(s){const r=h.road(s[2],s[3]);h.nav([s[1],r[0],r[1]])}}
    else if(q[1]==='shop'){const m=h.me(),L=this.shops().map(k=>h.w(k,0,6.5)).sort((a,b)=>hyp(a[0]-m.x,a[1]-m.z)-hyp(b[0]-m.x,b[1]-m.z));if(L[0])h.nav(['وەرشە',...L[0]])}
    else if(q[1]==='fix'){if(this.job||h.me().foot)return;const c=cost(h.dmg());if(!c||!h.pay(c))return h.sfx('no');this.job={t:0,s:0,T:3+h.dmg()*4}}}
  list(){const h=this.h,W=this.W,R=this.R,L=[];if(W)L.push(['','بارگەیاندن بۆ '+W.b[1],W.st==='to'?'بڕۆ بۆ '+W.D[0]:W.n+' · ساغی '+fa(W.ok*100)+'٪',[['i:quit','وازی لێ بهێنە']]]);
    else this.offers().forEach((o,i)=>L.push(['',(o.heavy?'🚚 ':'📦 ')+this.O.a[1]+' ← '+o.b[1],o.n+' · '+fa(o.kg)+' کگم · '+km(o.d)+' · '+h.ku(h.cr.fee('cargo',o.pay))+(o.heavy?' · بارهەڵگرت پێ دەدەن':' · بە ئۆتۆمبێلی خۆت'),[['i:take:'+i,'وەریبگرە']]]));
    const s=this.next(),n=SIGHT.filter(q=>R.seen[q[0]]).length;L.push(['','📍 گەشتیاری · '+fa(n)+' لە '+fa(SIGHT.length),s?'دواتر: '+s[1]+' · +'+h.ku(s[5]):'هەموو شوێنەکانت بینیوە',s?[['i:see','ڕێگا']]:[]]);
    const c=cost(h.dmg());L.push(['','🔧 وەرشەی چاککردنەوە',c?'زیانی ئۆتۆمبێلەکەت '+fa(h.dmg()*100)+'٪ · '+h.ku(c):'ئۆتۆمبێلەکەت ساغە',[['i:shop','ڕێگا']]]);return L}
  /* every frame; [text, buttons] for the box, or null */
  update(dt,m,city){if(!city){this.over();this.job=null;return null}if(m.dead){this.job=null;if(this.W)this.W.st==='to'?this.over():this.quit();return null}if((this.t-=dt)<0){this.t=.5;this.look(m)}if(this.h.hand())return null;return this.W&&this.cargo(dt,m)||this.shop(dt,m)}
}

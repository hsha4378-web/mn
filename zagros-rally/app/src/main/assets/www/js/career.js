// How well the player works: every job for somebody else gets a mark (0 to 100 %), the marks make up how far people trust the player, and trust decides who still calls.
// Also here: levels of the four trades, three small tasks a day, what people of the town ask for, and the needle that has to be stopped in the green for fine work.
// h: what main.js lends (see CR there). The state is kept in S.career.
import {friday} from './fun.js';
import {T,clamp} from './gfx.js';
const MIN=60e3,hyp=Math.hypot,fa=n=>String(Math.round(n)).replace(/\d/g,d=>'٠١٢٣٤٥٦٧٨٩'[d]),pick=a=>a[Math.random()*a.length|0],$=i=>document.getElementById(i);
export const TRADE={farm:'جووتیار',ranch:'ئاژەڵدار',taxi:'شۆفێری تەکسی',cam:'کامێرای چاودێری',help:'یارمەتیدانی خەڵک',bus:'شۆفێری پاس',post:'گەیاندن',amb:'ئەمبولانس',bake:'نانەوا',cargo:'بارهەڵگری نێوان شارەکان'};
const GIFT={farm:[[3,'گاسنی پانتر'],[5,'گاسنی زۆر پانتر']],ranch:[[3,'شیری زیاتر'],[5,'خوری زیاتر']],taxi:[[3,'نەفەری زیاتر']],cam:[[3,'دەستی ئارامتر']],help:[],bus:[],post:[],amb:[],bake:[],cargo:[]};
const TASK=[['taxi',2,'٢ نەفەر بە تەکسی بگەیەنە',120],['plough',1,'زەویی دراوسێیەک بە جوانی بکێڵە',130],['cam',1,'کامێرایەک بە جوانی دابنێ',120],['help',1,'داواکاریی کەسێک جێبەجێ بکە',110],['milk',24,'٢٤ لیتر شیر بدۆشە',90],['egg',12,'١٢ هێلکە کۆبکەرەوە',80],['gran',36,'٣٦ کیلۆ هەنار لێبکەرەوە',80],['crop',1,'بەرهەمی کێڵگەیەک دروێنە بکە',120],['sell',300,'بە ٣٠٠ بەرهەم لە بازاڕ بفرۆشە',100],['good',1,'کارێک بە ٩٥٪ یان باشتر تەواو بکە',140]];
TASK.push(['bus',1,'گەشتێکی پاس بە باشی تەواو بکە',120],['post',1,'کارتۆنەکان بە ساغی بگەیەنە',110],['amb',1,'نەخۆشێک بگەیەنە نەخۆشخانە',140]);
const SAY=[[.95,['دەستت خۆش بێت، کارێکی زۆر جوانە!','لە تۆ باشترم نەبینیوە، هەر بانگت دەکەمەوە']],[.8,['دەستخۆش، باش بوو','کارەکە باشە، سوپاس']],[.5,['خراپ نەبوو، بەڵام دەبوو باشتر بێت','بەشێکی بە دڵم نەبوو']],[.3,['ئەمە ئەو کارە نییە کە ڕێککەوتین','پارەی تەواوت نادەمێ']],[-1,['کارەکەت بە نیوەچڵی جێهێشت!','جارێکی تر بانگت ناکەمەوە']]];
/* what is paid for a job of quality q */
TASK.push(['graze',1,'مێگەلەکەت بلەوەڕێنە',130],['wish',1,'داوایەکی خێزانەکەت جێبەجێ بکە',110],['mate',1,'ئارامی هاوڕێت ببە بۆ شوێنێک',100],['meal',1,'لەگەڵ خێزانەکەت نان بخۆ',80],['shop',150,'لە دوکانەکەت ١٥٠ بفرۆشە',120],['fix',2,'دوو بەشی سەیارەیەک چاک بکەرەوە',140]);
/* new ones only at the end: the tasks of today are kept by their number */TASK.push(['bake',1,'نانی باش بۆ نانەواخانە بکە',100],['pig',1,'کۆترەکانت بفڕێنە و بانگیان بکەرەوە',70]);
export const share=q=>q>=.95?1.15:q>=.8?q:q>=.5?q*.7:q>=.3?q*.35:0;
export class Career{
  constructor(h){this.h=h;if(h.pub)delete TRADE.cam;this.sk=null;this.nx=100;this.t=0;this.rep_=$('rep');this.gg=$('gg');this.gb=this.gg.querySelector('b');this.gg.onpointerdown=e=>{e.preventDefault();e.stopPropagation();this.stop()};this.rep_.onclick=()=>{if(this.rep_.className==='op')this.hide();else{this.rep_.className='op';this.hd=9}}}
  get C(){const S=this.h.S,C=S.career=S.career||{};if(C.trust===undefined)Object.assign(C,{trust:70,xp:{},q:{},n:{},log:[],ban:{}});return C}
  /* ── levels ── */
  lv(k){return Math.min(10,Math.floor((1+Math.sqrt(1+8*(this.C.xp[k]||0)/60))/2))}
  /* how far to the next level, 0 to 1 */
  far(k){const l=this.lv(k),x=this.C.xp[k]||0,a=30*l*(l-1),b=30*l*(l+1);return l>=10?1:clamp((x-a)/(b-a),0,1)}
  xp(k,n){const a=this.lv(k);this.C.xp[k]=(this.C.xp[k]||0)+n;const b=this.lv(k);if(b>a){const g=GIFT[k].find(g=>g[0]===b);this.h.sfx('check');this.h.toast(TRADE[k]+': پلەی '+fa(b),g?g[1]:'پارەی زیاتر وەردەگریت')}}
  bonus(k){return 1+.05*(this.lv(k)-1)}
  /* ── trust ── */
  get trust(){return this.C.trust}
  word(t=this.trust){return t>=85?'هەموو کەس متمانەت پێ دەکات':t>=60?'خەڵک متمانەت پێ دەکەن':t>=40?'خەڵک دوودڵن':'کەم کەس کارت پێ دەدات'}
  /* why somebody does not give work now: '' when they do */
  shut(id,need=0){const b=this.C.ban[id],n=Date.now();if(b>n)return'ڕازی نەبوو، بانگت ناکات · '+fa(Math.ceil((b-n)/MIN))+' خولەک';return this.trust<need?'دەستپاکی '+fa(need)+'٪ی دەوێت':''}
  /* longer waits when people have heard bad things */
  wary(){const t=this.trust;return(t<40?6:t<60?2.2:1)*(this.lv('taxi')>=3?.7:1)}
  fee(k,base){return Math.round(base*this.bonus(k)*(this.trust<40?.6:1)/5)*5}
  /* a job is over. k: trade, q: quality 0..1, base: full pay, o: {who, id, left, parts: [[label, 0..1]]} */
  finish(k,q,base,o={}){const C=this.C,h=this.h;q=clamp(q,0,1);const t0=C.trust,pay=Math.round(this.fee(k,base)*share(q)/5)*5*(friday()?2:1);C.trust=clamp(t0+(q*100-t0)*.16-(o.left?6:0),0,100);C.n[k]=(C.n[k]||0)+1;C.q[k]=C.n[k]===1?q:C.q[k]*.7+q*.3;
    if(o.id&&q<.8)C.ban[o.id]=Date.now()+(q<.3?40:q<.5?25:10)*MIN;if(pay)h.earn(pay);C.log.unshift([k,o.who||'',+q.toFixed(2),pay]);C.log.length=Math.min(C.log.length,10);if(!o.left)this.xp(k,Math.round(8+32*q));
    if(q>=.8)this.count(k==='farm'?'plough':k,1);if(q>=.95)this.count('good',1);h.sfx(q>=.8?'check':q>=.5?'coin':'no');this.show(k,q,pay,t0,o);h.done(o.who,o.left?0:q);h.save();return pay}
  show(k,q,pay,t0,o){const s=pick(SAY.find(s=>q>=s[0])[1]),d=Math.round(this.trust)-Math.round(t0),c=q>=.8?'#2fbf62':q>=.5?'#ffc21a':'#ff5a4a';/* one thin line under the top edge; a tap on it shows the rest */this.rep_.className='';this.rep_.innerHTML=`<div class="mi"><b style="color:${c}">${fa(q*100)}٪</b><em>${pay?'+'+this.h.ku(pay):'پارەی نەدا'}</em>${d?`<span>دەستپاکی <b style="color:${d>0?'#2fbf62':'#ff5a4a'}">${d>0?'+':'−'}${fa(Math.abs(d))}</b></span>`:''}</div><div class="mo">${(o.parts||[]).map(([n,v])=>`<p><span>${n}</span><i><u style="width:${clamp(v,0,1)*100}%"></u></i><span>${fa(clamp(v,0,1)*100)}٪</span></p>`).join('')}<footer>${o.who||TRADE[k]}: «${s}»</footer></div>`;this.rep_.hidden=false;document.body.classList.add('rp');this.hd=3.5}
  hide(){this.rep_.hidden=true;document.body.classList.remove('rp');this.hd=0}
  /* said no before anything was begun: only a small loss */
  skip(){const C=this.C;C.trust=clamp(C.trust-3,0,100);this.h.toast('وازت لێ هێنا','دەستپاکی −'+fa(3));this.h.save()}
  /* ── the tasks of the day ── */
  day(){const C=this.C,d=new Date(),k=d.getFullYear()*400+d.getMonth()*32+d.getDate();if(C.day!==k||this.h.pub&&C.task.some(t=>TASK[t[0]][0]==='cam')){C.day=k;let s=k*7919%9973;const P=[...TASK.keys()].filter(i=>this.h.may(TASK[i][0]));C.task=[];for(let i=0;i<3;i++){s=(s*137+71)%9973;C.task.push([P.splice(s%P.length,1)[0],0,0])}}return C.task}
  count(k,n){this.h.goal(k,n);for(const t of this.day()){const D=TASK[t[0]];if(D[0]!==k||t[2])continue;t[1]=Math.min(D[1],t[1]+n);if(t[1]>=D[1]){t[2]=1;this.h.earn(D[3]);this.h.toast('ئەرکی ڕۆژ تەواو بوو','+'+this.h.ku(D[3]));this.h.sfx('coin');if(this.day().every(t=>t[2])){const C=this.C,y=C.sd===C.day?C.sn:(C.sn=(C.sd&&C.day-C.sd<2?C.sn||0:0)+1);C.sd=C.day;const v=100+50*Math.min(5,y);this.h.earn(v);this.h.toast('هەر سێ ئەرکەکەی ئەمڕۆ تەواون!','+'+this.h.ku(v)+(y>1?' · '+fa(y)+' ڕۆژ لەسەر یەک':''))}}}}
  /* ── fine work: stop the needle in the green ── */
  fine(t,step,done){this.sk={t,n:0,a:Math.random()*6,w:(2.5+step*.55)*(this.lv('cam')>=3?.75:1),done};this.dial(1)}
  dial(on){this.gg.hidden=!on;document.body.classList.toggle('gg',!!on)}
  stop(){const s=this.sk;if(!s||s.n<.25)return;/* the same finger that asked for it */const v=clamp(1-(Math.abs(Math.sin(s.a))-.2)/.8,0,1);this.sk=null;this.dial(0);this.h.sfx(v>.9?'coin':'tap');this.h.toast(v>.95?'زۆر ڕێک!':v>.7?'باشە':'لارە');s.done(v)}
  cancel(){if(this.sk){this.sk=null;this.dial(0)}}
  /* ── what people ask for ── */
  call(me){const h=this.h,r=Math.random();let D=null;if(this.trust<40)return;
    if(r<.45){let n=0,g=null;h.cars(me,450,(x,z,yaw)=>{const d=hyp(x-me.x,z-me.z);if(d>110&&Math.random()<1/++n)g=[x,z,yaw]});if(g){const s=Math.sin(g[2]),c=Math.cos(g[2]);D={k:'tyre',x:g[0]+c*1.7-s*1.1,z:g[1]-s*1.7-c*1.1,cx:g[0],cz:g[1],n:'کەسێک تایەی سیارەکەی تەقیوە',b:130,m:5}}}
    if(!D){let n=0,g=null;h.gates(me,450,(x,z)=>{const d=hyp(x-me.x,z-me.z);if(d>110){const w=h.w(x,z);if(Math.random()<w/(n+=w))g=[x,z]}});if(!g)return;D=this.goods(g)}
    this.put(D)}
  /* this house wants something now (js/folk.js) */
  order(x,z,mul){const D=this.goods([x,z]);D.b=Math.round(D.b*mul/5)*5;this.put(D)}
  goods(g){const h=this.h,k=pick(['milk','egg','milk','egg','gran']),a=k==='milk'?12:k==='egg'?10:24,w=k==='milk'?'لیتر شیر':k==='egg'?'هێلکە':'کیلۆ هەنار',p=h.road(...g),q=Math.atan2(p[0]-g[0],p[1]-g[1]);return{k:'goods',g:k,a,w,x:g[0]+Math.sin(q)*1.1,z:g[1]+Math.cos(q)*1.1,cx:p[0],cz:p[1],n:(h.who(...g)||'ماڵێک')+' '+fa(a)+' '+w+'ی دەوێت',b:Math.round(a*h.price(k)*1.9/5)*5+30,m:14}}
  put(D){const h=this.h;D.t=0;D.st=0;D.sc=[];this.ask=D;h.sfx('horn',.25);h.toast(D.n,'لە لیستەکە (☰) «کارەکانم» دابگرە');this.dot()}
  /* the spare wheel, a jack and a warning triangle beside the car */
  things(A){const g=new T.Group(),mk=(c,q,o={})=>{const m=new T.Mesh(q,new T.MeshStandardMaterial({color:c,roughness:o.r??.8,metalness:o.m??0}));m.castShadow=true;g.add(m);return m},y=(x,z)=>this.h.ground(x,z),dx=A.x-A.cx,dz=A.z-A.cz,l=hyp(dx,dz)||1,ux=dx/l,uz=dz/l,x=A.cx+ux*1.35-uz*.8,z=A.cz+uz*1.35+ux*.8,Y=y(x,z);
    mk(0x151617,new T.TorusGeometry(.24,.09,10,26).rotateX(Math.PI/2).translate(x,Y+.09,z));mk(0xb4b9bd,new T.CylinderGeometry(.17,.17,.1,20).translate(x,Y+.09,z),{r:.35,m:.8});mk(0xb3261c,new T.BoxGeometry(.34,.1,.12).translate(A.cx+ux*1.15,Y+.06,A.cz+uz*1.15),{r:.5,m:.4});
    const tx=A.x-uz*4.5,tz=A.z+ux*4.5,ty=y(tx,tz),t=mk(0xe0251b,new T.TorusGeometry(.26,.035,4,3).rotateZ(Math.PI/2),{r:.4});t.position.set(tx,ty+.17,tz);t.rotation.y=Math.atan2(uz,-ux);this.h.scene.add(g);return g}
  dot(){for(const i of['bf','mo'])$(i).classList.toggle('dot',!!(this.ask&&!this.ask.on))}
  take(){const A=this.ask;if(!A||A.on)return;const D=['داواکارییەکە',A.x,A.z];if(!this.h.nav(D))return;A.on=1;A.D=D;A.t=0;this.dot()}
  drop(bad){const A=this.ask;if(!A)return;this.ask=null;if(A.D)this.h.endNav(A.D);if(A.p)this.h.free(A.p);if(A.o){this.h.scene.remove(A.o);A.o.traverse(q=>{if(q.geometry){q.geometry.dispose();q.material.dispose()}})}this.dot();this.nx=100+Math.random()*120;if(this.sk){this.sk=null;this.dial(0)}if(bad&&A.on&&!A.sc.length)this.skip();else if(bad&&A.on)this.finish('help',A.k==='tyre'&&A.sc.length?A.sc.reduce((a,b)=>a+b)/9:0,A.b,{who:A.n,left:1,parts:[['بەشی تەواوکراو',A.sc.length/3]]})}
  end(){const A=this.ask,late=clamp(1-(A.t-A.m*30)/(A.m*30),0,1);let q,parts;if(A.k==='tyre'){const s=A.sc.reduce((a,b)=>a+b)/3;q=s*.8+late*.2;parts=[['وردیی کار',s],['لە کاتی خۆیدا',late]]}else{const L=this.h.load(),n=Math.min(A.a,Math.floor(L[A.g]||0));this.h.use(A.g,n);const s=n/A.a;q=s*(.75+.25*late);parts=[['بڕی پێویست',s],['لە کاتی خۆیدا',late]]}const o={who:A.n,parts},b=A.b;this.drop();this.finish('help',q,b,o)}
  do(k){const A=this.ask;if(k==='c:stop')this.stop();else if(k==='c:take')this.take();else if(k==='c:no')this.drop(1);else if(k==='c:fix'&&A&&!this.sk){const S=['بزمارەکان دەکەیتەوە','تایەکە دەگۆڕیت','بزمارەکان توند دەکەیت'];this.fine(['بزمارەکان بکەرەوە','تایەکە ڕێک دابنێ','بزمارەکان توند بکە'][A.st],A.st,v=>this.h.hands(S[A.st],2.4,()=>{A.sc.push(v);if(++A.st>=3)this.end()},[A.cx,A.cz]))}else if(k==='c:give'&&A)this.h.hands('بەرهەمەکە دەدەیتێ',1.6,()=>this.end(),[A.x,A.z])}
  /* the box under the top of the screen, or null */
  box(me){if(this.sk)return[this.sk.t+': لە سەوزەکەدا دوگمەکە دابگرە',[]];const A=this.ask;if(!A||!A.on||hyp(me.x-A.x,me.z-A.z)>(me.foot?4.5:22))return null;if(!me.foot)return['دابەزە بۆ یارمەتیدان',[]];if(A.k==='tyre')return['',[['c:fix',['بزمارەکان بکەرەوە','تایەکە بگۆڕە','بزمارەکان توند بکە'][A.st]+' '+fa(A.st+1)+'/٣']]];const n=Math.min(A.a,Math.floor(this.h.load()[A.g]||0));return n?[n<A.a?'تەنها '+fa(n)+' لە '+fa(A.a)+'ت پێیە':'',[['c:give','بیدەرێ · '+fa(n)]]]:['پێویستە '+fa(A.a)+' '+A.w+' بهێنیت',[]]}
  update(dt,me){if(this.hd>0&&(this.hd-=dt)<=0)this.hide();if(this.sk){const s=this.sk;s.a+=dt*s.w;s.n+=dt;const q=Math.sin(s.a);this.gb.style.transform=`rotate(${180+q*120}deg)`;this.gg.classList.toggle('in',Math.abs(q)<.22);if(!me.foot){this.sk=null;this.dial(0)}}
    const A=this.ask;if(!me.city){if(A)this.drop();return}
    if(!A){if((this.nx-=dt)<0){this.nx=45;if(!me.busy)this.call(me)}return}A.t+=dt;if(!A.on){if(A.t>100)this.drop();return}
    if(A.t>A.m*60){this.h.toast('زۆر درەنگ بوو','کەسەکە چیتر چاوەڕێ ناکات');this.drop(1);return}
    const d=hyp(me.x-A.x,me.z-A.z);if(d<70&&(!A.p||!this.h.alive(A.p)))A.p=this.h.person(A.x,A.z,Math.atan2(A.cx-A.x,A.cz-A.z));if(d<70&&A.k==='tyre'&&!A.o)A.o=this.things(A);if(d<12&&!A.hi&&A.p){A.hi=1;this.h.say(A.p,A.k==='tyre'?'سڵاو! تایەکەم تەقیوە، یارمەتیم دەدەیت؟':'سڵاو، چاوەڕێت بووم')}}
  /* ── the page «پێشکەوتنم» ── */
  html(){const C=this.C,ku=this.h.ku,t=C.trust,c=t>=60?'#2fbf62':t>=40?'#ffc21a':'#ff5a4a',bar=(v,c)=>`<i><u style="width:${clamp(v,0,1)*100}%;${c?'background:'+c:''}"></u></i>`;
    return`<section class="trus"><b style="color:${c}">${fa(t)}٪</b><div><strong>ڕێژەی دەستپاکی</strong>${bar(t/100,c)}<span>${this.word()}</span></div></section><h3>ئەرکەکانی ئەمڕۆ</h3>${this.day().map(([i,n,ok])=>`<p class="${ok?'ok':''}"><span>${TASK[i][2]}</span>${bar(n/TASK[i][1])}<b>${ok?'تەواو':fa(n)+'/'+fa(TASK[i][1])}</b><em>${ku(TASK[i][3])}</em></p>`).join('')}${this.h.goals()}<h3>پلەکانم</h3>${Object.keys(TRADE).map(k=>{const l=this.lv(k),g=GIFT[k].find(g=>g[0]>l);return`<p><span>${TRADE[k]}<small>${g?'پلەی '+fa(g[0])+': '+g[1]:'هەر پلەیەک +٥٪ پارە'}</small></span>${bar(this.far(k))}<b>پلەی ${fa(l)}</b><em>${C.n[k]?'کاری جوان '+fa(C.q[k]*100)+'٪':'—'}</em></p>`}).join('')}<h3>دوا کارەکان</h3>${C.log.length?C.log.filter(q=>TRADE[q[0]]).map(([k,w,q,p])=>`<p><span>${TRADE[k]}<small>${w}</small></span>${bar(q,q>=.8?'#2fbf62':q>=.5?'#ffc21a':'#ff5a4a')}<b>${fa(q*100)}٪</b><em>${p?'+'+ku(p):'بێ پارە'}</em></p>`).join(''):'<p><span>هێشتا کارت بۆ کەس نەکردووە</span></p>'}`}
  /* rows for the panel of jobs */
  row(){const A=this.ask;return A?[['',A.on?'داواکارییەکەت':'داواکارییەکی نوێ',A.n+' · '+this.h.ku(this.fee('help',A.b)),A.on?[['c:no','وازی لێ بهێنە']]:[['c:take','وەریبگرە']]]]:[]}
}

// The phone, and the people who know the player: contacts to call, calls that come in, shopkeepers who remember a face, and those who remember a blow.
// The people here are invented. h: what main.js lends (see PH there). The state is kept in S.phone.
import {clamp} from './gfx.js';
const MIN=60e3,$=i=>document.getElementById(i),pick=a=>a[Math.random()*a.length|0],hyp=Math.hypot,fa=n=>String(Math.round(n)).replace(/\d/g,d=>'٠١٢٣٤٥٦٧٨٩'[d]);
const I={call:'<svg viewBox="0 0 24 24"><path d="M6.500 3.500l3 .5 1.500 4-2 1.800a13 13 0 0 0 5.200 5.200l1.800-2 4 1.500.5 3c0 1.700-1.300 3-3 3C10 20 4 14 3.500 6.500c0-1.700 1.300-3 3-3z"/></svg>',no:'<svg viewBox="0 0 24 24"><path d="M5.500 5.500l13 13M18.500 5.500l-13 13"/></svg>'};
/* id: [name, colour, what for] */
const WHO={mum:['دایکم','#c2477f','نانی گەرم و هەواڵی ماڵەوە'],azad:['ئازادی هاوڕێم','#2f7fd1','پارەی قەرز و هەواڵی بازاڕ'],taxi:['تەکسی کوردستان','#e0a400','بە پیادە لە هەر کوێ بیت'],fix:['وەستای سەیارە','#6b7480','دێتە شوێنەکەت'],work:['دەلالی کار','#2a9d5c','کاری نوێت بۆ دەدۆزێتەوە']};
const HI=[['بەخێربێیت!','فەرموو!','سڵاو!'],['دیسان تۆ! چۆنی؟','بەخێربێیتەوە!'],['سڵاو برام، دڵت خۆشە؟','ئەها، ئەوە هاتیت! چۆنی؟'],['ئازیزم! چایەکت بۆ تێبکەم؟','بەخێربێیت هاوڕێ، ماڵی خۆتە!']];
const RING={mum:[['کوڕم، نانم ئامادە کردووە، کەی دێیتەوە؟','باشە، بەڕێوەم'],['ماوەیەکە نەهاتوویتەتەوە، ژەمێکم بۆ هەڵگرتوویت','سوپاس دایە']],azad:[['سڵاو! بیستم کارەکانت باشن، دەستت خۆش!','سوپاس برام'],['ئەمڕۆ بازاڕ قەرەباڵغە، ئاگات لە پۆلیس و هاتوچۆ بێت','باشە']]};
export class Phone{
  constructor(h){this.h=h;this.t=0;this.nx=150;this.c=null;this.kt=0;this.e=$('ring');this.l=$('phl');
    this.e.onpointerdown=e=>{const b=e.target.closest('button');if(b){e.preventDefault();e.stopPropagation();this.pick(b.dataset.k==='y')}};
    this.l.onclick=e=>{const b=e.target.closest('button');if(b)this.do(b.dataset.k)}}
  get D(){const S=this.h.S,D=S.phone=S.phone||{};D.at=D.at||{};D.know=D.know||{};D.debt=D.debt|0;return D}
  /* may this be asked again? minutes since the last time */
  ago(k,m){return Date.now()-(this.D.at[k]||0)>m*MIN}
  wait(k,m){return'دوای '+fa(Math.max(1,Math.ceil(m-(Date.now()-this.D.at[k])/MIN)))+' خولەک'}
  /* people one has worked well for stay in the list */
  clients(){const L=[],C=this.h.S.career;for(const[k,who,q]of C&&C.log||[])if(who&&who.length<48&&k!=='help'&&q>=.8&&!L.includes(who)&&L.length<4)L.push(who);return L}
  /* ── the list ── */
  html(){const D=this.D,ku=this.h.ku,row=([n,c,s],B)=>`<div><i style="background:${c}">${n[0]}</i><p><b>${n}</b><span>${s}</span></p>${B.map(([k,t,x])=>`<button data-k="${k}" class="${x||''}">${t}</button>`).join('')}</div>`,w=(k,m,b)=>this.ago(k,m)?[b]:[['',this.wait(k,m),'off']];
    return row(WHO.mum,w('mum',12,['mum','پەیوەندی']))+row(D.debt?[WHO.azad[0],WHO.azad[1],'قەرزت لایە: '+ku(D.debt)]:WHO.azad,D.debt?[['back','بیدەرەوە · '+ku(D.debt)]]:w('azad',20,['lend','قەرز · '+ku(100)]))
      +row(WHO.taxi,[...(this.h.house()?[['t:home','ماڵەوە · '+ku(20)]]:[]),['t:shop',(this.h.pub?'بازاڕ':'دوکانەکەم')+' · '+ku(20)]])+row(WHO.fix,[['fix','چاککردنەوە · '+ku(60)]])+row(WHO.work,w('work',4,['work','کار هەیە؟']))
      +this.clients().map(n=>row([n,'#7a5cc0','پێشتر کارت بۆ کردووە'],w('cl',6,['cl','پەیوەندی']))).join('')}
  open(){this.l.innerHTML=this.html()+this.h.doors.html();this.h.doors.fill(this.l)}
  do(k){const h=this.h,D=this.D,now=Date.now();if(!k)return h.sfx('no');if(k.startsWith('hn:'))return h.door(k.slice(3,5),+k.slice(6));const done=(a,b)=>{h.save();h.back();h.toast(a,b)};
    if(k==='mum'&&!h.house())done('دایکم: کوڕم، سەرەتا ماڵێک بۆ خۆت دیاری بکە','لە بەردەم ماڵێک بوەستە و «بکە بە ماڵم» دابگرە');else if(k==='mum'){D.at.mum=now;h.meal(1);h.home();done('دایکم: وەرەوە، نانت بۆ دادەنێم','ژەمێکی خواردن لە ماڵەوە')}
    else if(k==='lend'){D.at.azad=now;D.debt=100;D.due=now+10*MIN;h.earn(100);h.sfx('coin');done('ئازاد: قابیلی نییە برام','قەرز +'+h.ku(100))}
    else if(k==='back'){if(!h.pay(D.debt))return h.sfx('no');D.debt=0;D.late=0;h.trust(2);h.sfx('buy');done('ئازاد: دەستت خۆش بێت','قەرزەکەت دایەوە')}
    else if(k[0]==='t'){if(!h.me.foot)return done('تۆ لەناو ئۆتۆمبێلیت','تەکسی بۆ پیادەیە');if(h.busy())return done('ئێستا ناکرێت','سەرەتا کارەکەت تەواو بکە');if(!h.pay(20))return h.sfx('no');h.sfx('close');done('تەکسییەکە گەیشت','');h.ride(k.slice(2))}
    else if(k==='fix'){if(!h.dmg())return done('وەستا: ئۆتۆمبێلەکەت هیچی نییە','');if(!h.pay(60))return h.sfx('no');h.fix();done('وەستاکە چاکی کردەوە','')}
    else if(k==='work'||k==='cl'){const C=h.cr;if(C.ask)return done('کارێکت لەبەردەستە','لە «کارەکانم» سەیری بکە');if(C.trust<40)return done('کەس متمانەت پێ ناکات','دەستپاکیت بەرز بکەرەوە');D.at[k]=now;C.call(h.me);done(C.ask?'کارێک هەیە: '+C.ask.n:'ئێستا کار نییە',C.ask?'لە «کارەکانم» وەریبگرە':'دواتر تەلەفۆن بکەرەوە')}}
  /* ── somebody rings ── */
  ring(id,text,yes,f){this.c={id,text,yes,f,t:0,st:0};const[n,c]=WHO[id];this.e.innerHTML=`<i style="background:${c}">${n[0]}</i><p><b>${n}</b><span>تەلەفۆن دەکات…</span></p><button data-k="y" class="y" aria-label="وەڵام">${I.call}</button><button data-k="n" class="n" aria-label="دایبخە">${I.no}</button>`;this.e.hidden=false}
  pick(y){const c=this.c;if(!c)return;if(!y){this.hang();this.h.sfx('tap');return}if(c.st)return this.hang(1);c.st=1;c.t=0;this.h.sfx('tap');this.e.querySelector('span').textContent=c.text;this.e.querySelector('.n').hidden=!c.f;this.e.querySelector('.y').outerHTML=`<button data-k="y" class="w">${c.yes}</button>`}
  hang(ok){const c=this.c;this.c=null;this.e.hidden=true;if(ok&&c&&c.f)c.f()}
  next(){const D=this.D,h=this.h;if(D.debt&&Date.now()>D.due){D.due=Date.now()+8*MIN;D.late=(D.late|0)+1;if(D.late>2)h.trust(-3);return this.ring('azad','برام، ئەگەر دەتوانیت پارەکەم بدەرەوە','بیدەرەوە · '+h.ku(D.debt),()=>this.do('back'))}
    const id=h.house()&&Math.random()<.55?'mum':'azad',i=Math.random()*2|0,[t,y]=RING[id][i];this.ring(id,t,y,id==='mum'&&this.ago('mum',12)?()=>{D.at.mum=Date.now();h.meal(1);if(!i)h.home();h.save();h.toast('ژەمێکی خواردن لە ماڵەوە','')}:null)}
  /* ── faces ── */
  /* he was struck: he does not forget it soon */
  wrong(a){const id=a.spot;if(!id)return;const K=this.D.know[id]=this.D.know[id]||{n:0,t:0};K.b=Date.now()+20*MIN;K.n=0}
  /* what somebody in the street says who has heard of the player */
  talk(){const C=this.h.S.career,l=C&&C.log&&C.log[0];if(!l||Math.random()<.5)return null;return l[2]>=.8?['بیستم کارێکی جوانت کردووە، دەستت خۆش!','هەموو باسی کارەکەت دەکەن!']:l[2]<.4?['ئەوە ئەو کەسەیە کارەکەی بە نیوەچڵی جێهێشت']:null}
  faces(m){if(!m.foot||m.v>2.5)return;const s=this.h.soc;if(s.f)return;let b=null,bd=2.7;for(const a of this.h.town.L){if(a.st!=='spot'||!a.spot||a.act||a.kid||typeof a.spot!=='string'||a.spot==='ask')continue;const d=hyp(a.w.x-m.x,a.w.z-m.z);if(d<bd&&Math.abs(a.w.y-m.y)<1.4){bd=d;b=a}}
    if(!b||b.hs>this.t)return;b.hs=this.t+60;const D=this.D,id=b.spot,K=D.know[id]=D.know[id]||{n:0,t:0},now=Date.now();if(K.b>now){s.say(b,['تۆم لە بیرە! لێم دوور بکەوەرەوە!','جارێکی تر لێرە نەتبینم!'],3);return}
    if(now-K.t>2*MIN){K.t=now;K.n=Math.min(K.n+1,99)}const l=K.n>7?3:K.n>3?2:K.n>1?1:0;s.say(b,HI[l],3);if(l===3&&!(K.c>now)){K.c=now+15*MIN;this.h.heal(.12);this.h.toast('چایەکت خواردەوە','خاوەن شوێنەکە دەتناسێت')}
    const L=Object.keys(D.know);if(L.length>160){L.sort((a,b)=>D.know[a].t-D.know[b].t);for(const k of L.slice(0,40))delete D.know[k]}this.h.save()}
  update(dt,m){this.t+=dt;if((this.kt-=dt)<0){this.kt=.4;this.faces(m)}const c=this.c;if(c){c.t+=dt;if(!c.st&&(c.rt=(c.rt||0)-dt)<0){c.rt=2.4;this.h.sfx('ring',.6);this.h.buzz([180,90,180])}if(c.t>(c.st?9:13)){this.hang();if(!c.st)this.h.toast('پەیوەندییەکی وەڵامنەدراو',WHO[c.id][0])}return}
    if((this.nx-=dt)<0){if(this.h.busy()||m.v>14){this.nx=20;return}this.nx=260+Math.random()*240;this.next()}}
  stop(){this.c=null;this.e.hidden=true}
}

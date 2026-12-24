// Livestock, shopping and the camera shop: the cattle barn and the coops of the family, feed, milk, eggs, wool, young ones; what can be bought in the shops of the
// bazaar; and the work of the shop for security cameras: go to a house, mount the camera at its gate, look through it.
// h: what main.js lends (see RAN there). The state is kept in S.ranch; hunger, milk and eggs go by the clock. Nothing dies: hungry animals only give nothing.
import {T,clamp,lerp} from './gfx.js';
import {Build} from './cars.js';
const PLACE={sirwan:{barn:[-206.5,-862.5,16],herd:[[-198.5,-861.4],[-199.4,-866.8],[-202.4,-858.1],[-207,-868],[-213.5,-861],[-210,-857.5],[-203,-869.5],[-215.5,-864]],fold:[-208.5,-863.5],
  coops:[[-195.2,-776.9],[-200.2,-788.1],[-204.4,-797.7],[-211.4,-811.8],[-214.6,-820.7]],cam:[-196.28,-150.59,-2.653],week:[-199.31,-148.98,-2.653]}};
const MIN=60e3,FED=12*MIN,MILKT=5*MIN,EGGT=2.5*MIN,WOOLT=8*MIN,LITRES=12,hyp=Math.hypot;
export const GOODS={milk:{n:'شیر',u:'لیتر',pay:1.6},egg:{n:'هێلکە',u:'دانە',pay:1.5},wool:{n:'خوری',u:'کیلۆ',pay:9}};
/* [price, name] */
const BUY={cow:[600,'مانگایەک'],sheep:[220,'مەڕێک'],hen:[40,'مریشکێک'],hay:[30,'ئالیک'],grain:[20,'دان'],milker:[450,'ئامێری شیردۆشین'],hatch:[300,'ئامێری جووجکەهەڵهێنان'],lamp:[120,'گڵۆپی کولانە'],food:[10,'خواردن'],cams:[60,'کامێرا']},
  MAX={cow:6,sheep:8,hen:20},CALF=350,JOB=160,fa=n=>String(Math.round(n)).replace(/\d/g,d=>'٠١٢٣٤٥٦٧٨٩'[d]),pick=a=>a[Math.random()*a.length|0];
/* shops: a piece of the name on the board, what is sold there */
const SHOP=[['مسعود',['hen','grain'],'مریشک فرۆشی مسعود'],['یاسین',['milker','hatch','lamp','cams'],'ئەلیکترۆنی یاسین'],['هەفتە بازاڕی سیروان',['food'],'هەفتە بازاڕی سیروان'],['کشتوکاڵی',['hay','grain','sheep','cow'],'پێداویستی کشتوکاڵی']];
const COL={white:0xe9ebe8,steel:0xa9b0b5,hay:0xb89a4c,straw:0xd2b768,blue:0x2a62a8,water:0x4c86a6,dark:0x24272a,egg:0xf1e3cf,red:0xc0281e};
const mk=(c,g,o={})=>new T.Mesh(g,new T.MeshStandardMaterial({color:COL[c],roughness:o.r??.8,metalness:o.m??0,...(o.e?{emissive:COL[c],emissiveIntensity:o.e}:{})})),B3=(w,h,d,x=0,y=0,z=0)=>new T.BoxGeometry(w,h,d).translate(x,y,z);
const drop=o=>{o.parent&&o.parent.remove(o);o.traverse(q=>{if(q.geometry){q.geometry.dispose();q.material.dispose()}})};
export class Ranch{
  constructor(h){this.h=h;this.w=null;this.look=0;this.cams=[];this.tm=0;this.veil=document.getElementById('cctv')}
  open(map){if(map===this.map)return;if(this.map)this.shut();this.map=map;this.D=PLACE[map]||null;if(!this.D)return;const S=this.h.S,n=Date.now(),R=S.ranch=S.ranch||{};const d={cow:3,sheep:0,hen:8,hay:3,grain:3,food:0,cams:2,calf:0,fc:0,done:0,fed:{cow:n+4*MIN,hen:n+4*MIN},dry:n+4*MIN,milk:[],wool:n,egg:n,put:[]};for(const k in d)if(R[k]===undefined)R[k]=d[k];this.R=R;this.fresh=1}
  shut(){for(const o of['g_','e_'])if(this[o]){drop(this[o]);this[o]=null}for(const c of this.cams)drop(c.o);this.cams=[];if(this.work)this.h.endNav(this.work.D);this.work=null;this.view=0;this.veil.hidden=true;this.job=null;this.SH=null}
  /* what the animals of js/zoo.js should be there: [kind, x, z, how many, radius] by place */
  herd(){if(!this.D||!this.R)return null;const D=this.D,R=this.R,L=D.herd.slice(0,R.cow).map(p=>['cows',p[0],p[1],1,1.1]);if(R.sheep)L.push(['fold',...D.fold,R.sheep,5]);if(R.calf)L.push(['calf',D.barn[0]+2,D.barn[1]+1,R.calf,4]);D.coops.forEach((c,i)=>{const n=Math.floor((R.hen+i)/D.coops.length);if(n)L.push(['flock',c[0],c[1],n])});return L}
  /* ── state by the clock ── */
  fed(k){return this.R.fed[k==='hen'?'hen':'cow']>Date.now()&&(k==='hen'||this.R.dry>Date.now())}
  milkOf(i){const t=this.R.milk[i]||0;return clamp((Date.now()-t)/MILKT,0,1)}
  eggs(){const R=this.R;return Math.min(R.hen*2,Math.floor((Date.now()-R.egg)/EGGT*R.hen*(R.lamp?1.35:1)*.5))}
  wool(){return this.R.sheep?clamp((Date.now()-this.R.wool)/WOOLT,0,1):0}
  /* hungry animals stand still: their clocks are pushed on */
  clock(dt){if((this.ck=(this.ck||0)+dt)<1)return;const s=this.ck*1000,R=this.R;this.ck=0;if(!this.fed('cow')){R.milk=Array.from({length:R.cow},(_,i)=>Math.min(Date.now(),(R.milk[i]||Date.now()-MILKT)+s));R.wool=Math.min(Date.now(),R.wool+s)}if(!this.fed('hen'))R.egg=Math.min(Date.now(),R.egg+s);
    if(R.hatch_&&Date.now()>R.hatch_){R.hatch_=0;const n=Math.min(6,MAX.hen-R.hen);if(n>0){R.hen+=n;this.again();this.h.toast(fa(n)+' جووجکە هەڵهاتن','مریشکەکانت زیادیان کرد');this.h.save()}}}
  again(){this.h.zoo();this.look=1}
  /* ── things to see: a water trough and churns at the barn, trays with eggs at the coops ── */
  show(me){const D=this.D,nb=hyp(me.x-D.barn[0],me.z-D.barn[1])<130,nc=D.coops.some(c=>hyp(me.x-c[0],me.z-c[1])<90),G=this.h.ground;
    if(nb&&!this.g_){const p=this.place(D.barn[0]-5,D.barn[1]+2,9,.9);if(p){const g=this.g_=new T.Group();g.position.set(p[0],G(p[0],p[1]),p[1]);g.rotation.y=-.75;const tr=new T.Group();for(const a of[[1.9,.45,.07,0,.32,-.32],[1.9,.45,.07,0,.32,.32],[.07,.45,.7,-.92,.32,0],[.07,.45,.7,.92,.32,0],[1.9,.06,.7,0,.12,0]])tr.add(mk('steel',B3(...a),{r:.45,m:.5}));for(const x of[-.7,.7])tr.add(mk('dark',B3(.08,.14,.6,x,.05,0)));const wa=mk('water',B3(1.78,.02,.58),{r:.08,m:.1});tr.add(wa);g.add(tr);g.wa=wa;
        g.ch=[];for(let i=0;i<4;i++){const c=new T.Group();c.add(mk('steel',new T.CylinderGeometry(.17,.19,.5,14).translate(0,.25,0),{r:.35,m:.7}),mk('steel',new T.CylinderGeometry(.1,.17,.1,14).translate(0,.55,0),{r:.35,m:.7}),mk('steel',new T.CylinderGeometry(.13,.13,.05,14).translate(0,.625,0),{r:.3,m:.7}));c.position.set(1.35+i%2*.45,0,-.3+(i>>1)*.45);g.add(c);g.ch.push(c)}
        g.ba=[];for(let i=0;i<8;i++){const b=mk('hay',B3(.9,.4,.48));b.position.set(-1.9-(i%2)*.0-(i>>2)*0,.2+(i>>1)*.41,(i%2)*.52-.26);b.rotation.y=(i>>1)%2*.06;b.castShadow=true;g.add(b);g.ba.push(b)}g.traverse(o=>{if(o.isMesh){o.castShadow=true;o.receiveShadow=true}});this.h.scene.add(g);this.look=1}}
    else if(!nb&&this.g_){drop(this.g_);this.g_=null}
    if(nc&&!this.e_){const g=this.e_=new T.Group();g.T=[];D.coops.forEach((c,i)=>{const p=this.place(c[0],c[1],2.5,.35)||c,q=new T.Group();q.position.set(p[0],G(p[0],p[1]),p[1]);q.add(mk('straw',new T.CylinderGeometry(.36,.28,.12,16).translate(0,.07,0)));q.E=[];for(let j=0;j<9;j++){const e=mk('egg',new T.SphereGeometry(.038,10,8).scale(1,1.25,1),{r:.45}),a=j*2.4,r=.07*Math.sqrt(j)+.02;e.position.set(Math.cos(a)*r,.16,Math.sin(a)*r);q.add(e);q.E.push(e)}const bowl=mk('red',new T.CylinderGeometry(.22,.17,.09,16).translate(.75,.05,.1)),gr=mk('straw',new T.CylinderGeometry(.19,.19,.02,16).translate(.75,.095,.1));q.add(bowl,gr);q.gr=gr;q.traverse(o=>{if(o.isMesh)o.castShadow=o.receiveShadow=true});g.add(q);g.T.push(q)});this.h.scene.add(g);this.look=1}
    else if(!nc&&this.e_){drop(this.e_);this.e_=null}
    if(this.look||(this.lk=(this.lk||0)+1)>120){this.look=0;this.lk=0;const R=this.R,l=clamp((R.dry-Date.now())/FED,0,1);if(this.g_){const g=this.g_;g.wa.position.y=.17+l*.32;g.wa.visible=l>0;const m=(this.h.load().milk||0)/12;g.ch.forEach((c,i)=>c.visible=i<Math.max(1,Math.ceil(m)));g.ba.forEach((b,i)=>b.visible=i<R.hay)}if(this.e_){const n=this.eggs()/this.D.coops.length;this.e_.T.forEach(q=>{q.E.forEach((e,j)=>e.visible=j<Math.ceil(n));q.gr.visible=this.fed('hen')})}}}
  /* a free place on the ground near x, z; the same one every time */
  place(x,z,R,r){for(let i=0;i<60;i++){const a=i*2.399,d=R*Math.sqrt(i/60),X=x+Math.cos(a)*d,Z=z+Math.sin(a)*d;if(this.h.free(X,Z,r)&&!this.D.herd.some(p=>hyp(p[0]-X,p[1]-Z)<1.8))return[X,Z]}return null}
  /* ── work with the hands: stay where you are until it is done ── */
  begin(t,T_,done,way='low',at){if(at)this.h.face(Math.atan2(at[0]-this.me.x,at[1]-this.me.z));this.job={t,T:T_,a:0,x:this.me.x,z:this.me.z,done,way};this.h.sfx('tap')}
  hands(dt){const j=this.job,p=this.h.body(),C=this.h.soc;if(!j)return;j.a+=dt;if(!this.me.foot||hyp(this.me.x-j.x,this.me.z-j.z)>1.1){this.job=null;this.rest();return}const ik=p.ik;if(ik){const s=Math.sin(j.a*6),c=Math.cos(j.a*6),y=j.way==='low'?.78:1.52;C.arm(p,ik,.15,y+.09*s,.44+.03*c,1);C.arm(p,ik,-.15,y-.09*s,.44-.03*c,1);this.arm=1}if((j.sn=(j.sn||0)-dt)<0){j.sn=.55;this.h.sfx('step',.3)}if(j.a>=j.T){this.job=null;this.rest();j.done();this.look=1;this.h.save()}}
  rest(){const ik=this.h.body().ik;if(ik&&this.arm)for(const k of ik)k.w=0;this.arm=0}
  /* ── buying ── */
  cost(k,far){return Math.round(BUY[k][0]*(far?1.2:1)/5)*5}
  full(k){const R=this.R;return MAX[k]&&R[k]>=MAX[k]||(k==='milker'||k==='hatch'||k==='lamp')&&R[k]}
  buy(k,far){const R=this.R,h=this.h;if(this.full(k)){h.sfx('no');h.toast('شوێنت نەماوە یان هەتە');return}if(!h.pay(this.cost(k,far))){h.sfx('no');return}R[k]=(R[k]||0)+(k==='hay'||k==='grain'||k==='cams'?2:1);if(k==='cow')R.milk[R.cow-1]=Date.now();if(k==='cow'||k==='sheep'||k==='hen')this.again();h.save();h.toast(BUY[k][1]+(k==='hay'||k==='grain'||k==='cams'?' ×٢':'')+' کڕدرا',k==='cow'||k==='sheep'?'لە گەوڕەکەتە':k==='hen'?'لە کولانەکەیە':k==='food'?'لە پانێڵە سەوزەکەوە دەیخۆیت':'');this.look=1}
  eat(){const R=this.R;if(!R.food||this.h.hp()>.97)return this.h.toast(R.food?'برسی نیت':'خواردنت پێ نییە');R.food--;this.h.heal(.35);this.h.sfx('heal');this.h.save()}
  /* ── which shop is this? the boards tell ── */
  shop(me){if((this.sT=(this.sT||0)-1)<0||!this.SH){this.sT=60;this.SH=[];{const w=this.D.week;this.SH.push([w[0]-Math.sin(w[2])*4,w[1]-Math.cos(w[2])*4,w[2],SHOP[2]])}for(const o of this.h.tiles())for(const q of o.nl||[]){const s=SHOP.find(s=>String(q[6]).includes(s[0]));if(s)this.SH.push([q[0],q[2],q[3],s])}}let b=null,bd=6;for(const q of this.SH){const x=q[0]+Math.sin(q[2])*1.6,z=q[1]+Math.cos(q[2])*1.6,d=hyp(x-me.x,z-me.z);if(d<bd){bd=d;b=q[3]}}return b}
  /* ── the camera shop ── */
  order(){const h=this.h,no=h.cr.shut('cam',35);if(no){h.sfx('no');h.toast('ئێستا کەس داواکاری ناکات',no);return}const c=this.D.cam;let g=null,n=0;h.gates({x:c[0],z:c[1]},420,(x,z)=>{const d=hyp(x-c[0],z-c[1]);if(d>90&&d<420&&!this.R.put.some(p=>hyp(p[0]-x,p[1]-z)<6)&&Math.random()<1/++n)g=[x,z]});if(!g){h.toast('ئێستا داواکاری نییە');return}const D=['ماڵی کڕیارەکە',g[0],g[1]];if(!h.nav(D))return;this.work={g,D,st:0,t:0,sc:[]};h.toast('داواکارییەکی نوێ','کامێراکە ببە بۆ ماڵی کڕیارەکە')}
  pay_(){return this.h.cr.fee('cam',JOB)}
  /* given up, or too late */
  leave(){const W=this.work;if(!W)return;this.work=null;this.h.endNav(W.D);if(!W.st)return this.h.cr.skip();this.h.cr.finish('cam',W.sc.reduce((a,b)=>a+b,0)/9,JOB,{who:'ماڵی کڕیارەکە',left:1,parts:[['بەشی تەواوکراو',W.st/3]]})}
  mount(){const W=this.work,R=this.R,h=this.h;R.cams--;R.done++;const yaw=Math.atan2(this.me.x-W.g[0]||.01,this.me.z-W.g[1]||.01),n=h.road(W.g[0],W.g[1]),a=Math.atan2(n[0]-W.g[0],n[1]-W.g[1]),s=Math.sin(a),c=Math.cos(a),p=[+(W.g[0]-s*.55+c*1.75).toFixed(2),+(W.g[1]-c*.55-s*1.75).toFixed(2),+a.toFixed(3),0];const sc=W.sc.reduce((a,b)=>a+b,0)/3,tm=clamp(1.4-W.t/420,0,1);/* a camera that was put up carelessly hangs askew */p[3]=+((1-sc)*.7).toFixed(2);R.put.push(p);if(R.put.length>24)R.put.shift();h.rep(sc>.5?.3:-.3);h.endNav(W.D);this.work=null;this.last=p;this.seen=12;h.cr.finish('cam',sc*.8+tm*.2,JOB,{who:'ماڵی کڕیارەکە',parts:[['ڕێکیی کامێرا',sc],['لە کاتی خۆیدا',tm]]})}
  /* those that hang: near the player only */
  hung(me){const L=this.R.put;for(let i=this.cams.length-1;i>=0;i--){const c=this.cams[i];if(!L.includes(c.p)||hyp(c.p[0]-me.x,c.p[1]-me.z)>110){drop(c.o);this.cams.splice(i,1)}}for(const p of L)if(!this.cams.some(c=>c.p===p)&&hyp(p[0]-me.x,p[1]-me.z)<95){const o=new T.Group(),y=this.h.ground(p[0],p[1]);o.add(mk('steel',new T.CylinderGeometry(.035,.045,3.1,10).translate(0,1.5,0),{r:.4,m:.6}),mk('white',B3(.06,.06,.3,0,2.95,.14),{r:.4}));const b=new T.Group();b.add(mk('white',B3(.13,.12,.34),{r:.35}),mk('white',B3(.16,.015,.4,0,.075,.02),{r:.35}),mk('dark',new T.CylinderGeometry(.045,.045,.03,16).rotateX(Math.PI/2).translate(0,0,.18),{r:.1}),mk('red',new T.SphereGeometry(.012,8,6).translate(.04,-.035,.175),{e:3}));b.position.set(0,2.93,.34);b.rotation.set(.3,0,p[3]||0);o.add(b,mk('dark',B3(.22,.28,.12,0,1.5,.06)));o.position.set(p[0],y,p[1]);o.rotation.y=p[2];o.traverse(q=>{if(q.isMesh)q.castShadow=true});this.h.scene.add(o);this.cams.push({p,o})}}
  /* through the eye of the camera (called after the game has set its own) */
  through(cam,dt){if(!(this.view>0))return false;this.view-=dt;const p=this.last;if(this.view<=0||!p){this.view=0;this.veil.hidden=true;return false}const y=this.h.ground(p[0],p[1])+2.95,s=Math.sin(p[2]+Math.sin(this.view*.6)*.35),c=Math.cos(p[2]+Math.sin(this.view*.6)*.35);cam.position.set(p[0]+Math.sin(p[2])*.75,y,p[1]+Math.cos(p[2])*.75);cam.lookAt(cam.position.x+s*6,y-2.2,cam.position.z+c*6);cam.updateMatrixWorld();return true}
  /* ── the panel ── */
  list(){if(!this.D)return[];const R=this.R,ku=this.h.ku,n=Array.from({length:R.cow},(_,i)=>this.milkOf(i)).filter(q=>q>=1).length,far=k=>['r:far:'+k,BUY[k][1]+' · '+ku(this.cost(k,1))];return[
    ['barn','گەوڕەکە',`${fa(R.cow)} مانگا، ${fa(R.calf)} گوێلک، ${fa(R.sheep)} مەڕ · ${this.fed('cow')?fa(n)+' مانگا شیری هەیە':'برسین یان تینوون'} · ئالیک ${fa(R.hay)}`,[far('hay'),...(R.calf?[['r:calf','گوێلک بفرۆشە · '+ku(CALF)]]:[])]],
    ['coop','مریشکەکان',`${fa(R.hen)} مریشک · ${this.fed('hen')?fa(this.eggs())+' هێلکە ئامادەیە':'برسین'} · دان ${fa(R.grain)}${R.hatch_?' · هێلکەکان هەڵدێن':''}`,[far('grain')]],
    ['cam','دوکانی کامێرا',`${this.work?'داواکارییەکت هەیە':'داواکاری لە دوکانەکە وەربگرە'} · ${fa(R.cams)} کامێرا · ${fa(R.done)} دانراوە`,[]],
    ['','جانتا',`${fa(R.food)} خواردن`,R.food?[['r:eat','شتێک بخۆ']]:[]]]}
  go(id){const D=this.D,h=this.h,c=id==='barn'?['گەوڕەکە',D.barn[0],D.barn[1]]:id==='coop'?['کولانەی مریشکەکان',D.coops[2][0],D.coops[2][1]]:['دوکانەکەت',D.cam[0],D.cam[1]];h.nav(c);this.aim=c}
  do(k){const R=this.R,h=this.h,q=k.split(':'),a=this.at||{};if(!R)return;
    if(q[1]==='buy')this.buy(q[2]);else if(q[1]==='far')this.buy(q[2],1);else if(q[1]==='eat')this.eat();
    else if(q[1]==='calf'){if(R.calf){R.calf--;h.earn(CALF);h.sfx('coin');this.again();h.toast('گوێلکەکە فرۆشرا','+'+h.ku(CALF));h.save()}}
    else if(this.job)return;
    else if(q[1]==='hay'){if(R.hay<=0){h.sfx('no');return h.toast('ئالیکت نەماوە','لە پانێڵە سەوزەکەوە بیکڕە')}this.begin('ئالیکیان دەدەیتێ',2.6,()=>{R.hay--;const w=this.fed('cow');R.fed.cow=Date.now()+FED;if(++R.fc>=4&&R.cow>1&&R.calf<2){R.fc=0;R.calf++;this.again();h.toast('گوێلکێک لە دایک بوو!','پیرۆزە')}else h.toast('ئاژەڵەکان دەخۆن')})}
    else if(q[1]==='water')this.begin('ئاوەکە پڕ دەکەیتەوە',2.4,()=>{R.dry=Date.now()+FED;h.toast('ئاوەکە پڕ کرایەوە')});
    else if(q[1]==='milk'){const i=a.cow;if(!(i>=0))return;if(a.b){a.b.t=12;a.b.v=0}const f=()=>{const L=R.milker?Array.from({length:R.cow},(_,j)=>j).filter(j=>this.milkOf(j)>=1):[i];for(const j of L)R.milk[j]=Date.now();const l=Math.round(L.length*LITRES*(h.cr.lv('ranch')>=3?1.25:1));h.put('milk',l);h.cr.count('milk',l);h.cr.xp('ranch',8);h.sfx('coin');h.toast('+'+fa(l)+' لیتر شیر','بیبە بۆ بازاڕ و بیفرۆشە')};this.begin('شیر دەدۆشیت',R.milker?2.5:4,f,'low',a.b&&[a.b.x,a.b.z])}
    else if(q[1]==='wool')this.begin('خورییەکە دەبڕیتەوە',4,()=>{R.wool=Date.now();const l=R.sheep*(h.cr.lv('ranch')>=5?3:2);h.put('wool',l);h.cr.xp('ranch',12);h.sfx('coin');h.toast('+'+fa(l)+' کیلۆ خوری')});
    else if(q[1]==='egg')this.begin('هێلکە کۆ دەکەیتەوە',2,()=>{const n=this.eggs();R.egg=Date.now();h.put('egg',n);h.cr.count('egg',n);h.cr.xp('ranch',6);h.sfx('coin');h.toast('+'+fa(n)+' هێلکە')});
    else if(q[1]==='grain'){if(R.grain<=0){h.sfx('no');return h.toast('دانت نەماوە','لە مسعود یان لە پانێڵەکەوە بیکڕە')}this.begin('دانیان دەدەیتێ',1.8,()=>{R.grain--;R.fed.hen=Date.now()+FED;h.toast('مریشکەکان دەخۆن')})}
    else if(q[1]==='hatch')this.begin('هێلکەکان دادەنێیت',2,()=>{if(this.eggs()<6)return;R.egg=Date.now();R.hatch_=Date.now()+4*MIN;h.toast('هێلکەکان لە ئامێرەکەدان','دوای ٤ خولەک هەڵدێن')});
    else if(q[1]==='order')this.order();else if(q[1]==='cancel'){this.leave()}
    else if(q[1]==='mount'){const W=this.work;if(!W)return;if(R.cams<=0){h.sfx('no');return h.toast('کامێرات نەماوە','لە یاسین بیکڕە')}const S=['پایەکە دادەنێیت','وایەرەکە ڕادەکێشیت','کامێراکە دەبەستیتەوە'];h.cr.fine(['پایەکە ڕێک دابنێ','وایەرەکە ڕابکێشە','کامێراکە ڕاست بکەرەوە'][W.st],W.st,v=>this.begin(S[W.st],2.4,()=>{W.sc.push(v);if(++W.st>=3)this.mount();else h.sfx('door')},W.st===1?'low':'high',W.g))}
    else if(q[1]==='view'&&this.last){this.view=7;this.veil.hidden=false;h.sfx('tap')}}
  /* returns [text, buttons] for the box below the top of the screen */
  update(dt,me){this.me=me;if(!this.D)return null;const cr=this.h.cr;const R=this.R,D=this.D,h=this.h;this.clock(dt);if(this.fresh){this.fresh=0;this.again()}if((this.tm-=dt)<0){this.tm=.4;this.show(me);this.hung(me)}if(this.work&&(this.work.t+=dt)>900){h.toast('زۆر درەنگ بوو','کڕیارەکە چیتر چاوەڕێ ناکات');this.leave()}if(this.seen>0)this.seen-=dt;
    if(this.aim&&hyp(me.x-this.aim[1],me.z-this.aim[2])<14){h.endNav(this.aim);this.aim=null}
    if(this.job){const j=this.job;this.hands(dt);return[j.t+' '+fa(Math.min(100,j.a/j.T*100))+'٪',[]]}
    this.at={};if(this.view>0)return['',[]];const bx=cr.box(me);if(bx)return bx;const W=this.work;
    if(W&&hyp(me.x-W.g[0],me.z-W.g[1])<(me.foot?5:26))return me.foot?['',[['r:mount',['پایەکە دابنێ','وایەرەکە ڕابکێشە','کامێراکە ببەستەوە'][W.st]]]]:['دابەزە و کامێراکە دابنێ',[]];
    if(this.seen>0&&me.foot)return['',[['r:view','لە کامێراکەوە ببینە']]];
    if(me.fly)return null;const nb=hyp(me.x-D.barn[0],me.z-D.barn[1])<D.barn[2];
    if(nb&&me.foot){let c=-1,b=2.6;for(const q of h.beasts())if(q.k==='cow'&&q.g.k==='cows'){const d=hyp(q.x-me.x,q.z-me.z);if(d<b){const i=D.herd.findIndex(p=>p[0]===q.g.x&&p[1]===q.g.z);if(i>=0&&i<R.cow){b=d;c=i;this.at.b=q}}}const L=[];this.at.cow=c;if(R.fed.cow<Date.now()+2*MIN)L.push(['r:hay','ئالیکیان بدەرێ ('+fa(R.hay)+')']);if(R.dry<Date.now()+2*MIN)L.push(['r:water','ئاویان بدەرێ']);if(c>=0&&this.milkOf(c)>=1&&this.fed('cow'))L.push(['r:milk',R.milker?'هەموویان بدۆشە':'شیری بدۆشە']);if(this.wool()>=1&&this.fed('cow'))L.push(['r:wool','خوری ببڕەوە']);
      return[L.length?'':c>=0?'شیری ئەم مانگایە '+fa(this.milkOf(c)*100)+'٪':'بڕۆ لای مانگایەک بۆ دۆشین',L]}
    if(nb)return['گەوڕەکە: دابەزە بۆ کارکردن',[]];
    if(me.foot&&D.coops.some(c=>hyp(me.x-c[0],me.z-c[1])<6.5)){const n=this.eggs(),L=[];if(R.fed.hen<Date.now()+2*MIN)L.push(['r:grain','دانیان بدەرێ ('+fa(R.grain)+')']);if(n)L.push(['r:egg','هێلکە کۆبکەرەوە · '+fa(n)]);if(R.hatch&&!R.hatch_&&n>=6&&R.hen<MAX.hen)L.push(['r:hatch','بۆ جووجکە دایبنێ']);return[L.length?'':'مریشکەکان دەخۆن، دوایی هێلکە دەکەن',L]}
    if(!me.foot)return null;const cx=D.cam[0]+Math.sin(D.cam[2])*1,cz=D.cam[1]+Math.cos(D.cam[2])*1;
    if(hyp(me.x-cx,me.z-cz)<3.6)return W?['داواکارییەکت هەیە',[['r:cancel','وازی لێ بهێنە']]]:['',[['r:order','داواکاری وەربگرە · '+h.ku(this.pay_())]]];
    const s=this.shop(me);if(s&&me.y<h.ground(me.x,me.z)+2)return[s[2],s[1].filter(k=>!this.full(k)).map(k=>['r:buy:'+k,BUY[k][1]+' · '+h.ku(this.cost(k))])];return null}
}

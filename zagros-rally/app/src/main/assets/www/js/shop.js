// The player's own shop in the bazaar: rented or bought, with a name of his own. Goods are bought and put on the shelves, produce of the farm is sold as well, he sets the prices;
// customers come while he stands in it, and by the clock as soon as somebody works there. Kept in S.shop. h: what main.js lends (see SHP there).
import {T,clamp} from './gfx.js';
import {CUST} from './words.js';
import {RIVAL,DEBT} from './words2.js';
import {SHELF} from './rooms.js';
const fa=n=>String(Math.round(n)).replace(/\d/g,d=>'٠١٢٣٤٥٦٧٨٩'[d]),hyp=Math.hypot,pick=a=>a[Math.random()*a.length|0],rnd=(a,b)=>a+Math.random()*(b-a);
export const RENT=200,BUY=3000,HIRE=400,CAP=40;const MIN=6e4,LATE=9*MIN;
/* name, what one costs, what it sells for, how many come at a time, how many fit, how many one customer takes, unit */
export const WARE={bread:['نان',1,1.8,20,120,[1,5],''],cola:['ساردەمەنی',.8,1.5,24,144,[1,4],''],sweet:['شیرینی',2,3.6,12,72,[1,3],''],tea:['چا و شەکر',5,8,10,50,[1,1],''],rice:['برنج',12,17.5,5,30,[1,1],'کیسە']};
/* produce of one's own: worth more here than in the market, but it goes little by little */
const MORE=1.6,KG=[3,10],OWNCAP=2500;
export const SPOT={at:[-316.05,-278.25],n:[.883,-.469],door:[-317.5,-277.5],w:2.6};
const NAMES=['کاک ڕێبوار','کاک شوان','مام ئەحمەد','کاک هێرش','کاک دیار','مام قادر','کاک سەردار','کاک بەختیار'];
/* below this share of trust nobody buys (the first aim of the story) */const SHUN=40,SHUNS=['تۆ نەوەی یوسفی دز نیت؟ من هیچ لە تۆ ناکڕم.','من لە نەوەی دز شت ناکڕم.','ببوورە، باوەڕم پێت نییە. دەچم بۆ دوکانێکی تر.'];
export class Shop{
  constructor(h,o={}){this.h=h;/* a second one: other letters for its buttons, another place, no rent */this.id=o.id||'shop';this.K=o.K||'s';this.SP=o.spot||(()=>SPOT);this.price_=o.buy||BUY;this.only=!!o.id;this.nv=80;this.ct=6;this.c=null;this.tk=0;this.sig=null}
  get R(){const S=this.h.S,R=S[this.id]=S[this.id]||{};R.st=R.st||{};R.own=R.own||{};R.m=R.m||1;R.cash=R.cash||0;R.t=R.t||Date.now();return R}
  get open(){return!!this.R.have}
  name(){return this.R.n||(this.only?'دوکانی گەڕەک':'دوکانەکەم')}
  goods(){const R=this.R;return[...Object.keys(WARE).filter(k=>R.st[k]>0).map(k=>[k,0]),...Object.keys(R.own).filter(k=>R.own[k]>0).map(k=>[k,1])]}
  /* what one of it costs the customer now */
  each(k,own){return(own?this.h.price(k)*MORE:WARE[k][2])*this.R.m}
  label(k,own){return own?this.h.nameOf(k):WARE[k][0]}
  /* customers a minute: dear goods keep them away, trust and light bring them */
  /* in the first chapter of the story nobody buys from the grandson of a thief */get shun(){const R=this.h.S.saga;return!!(R&&R.low&&!R.d.saga&&this.h.trust()<SHUN)}
  rate(){const h=this.h;if(this.shun)return 0;return 5*Math.exp(-2.2*(this.R.m-1))*clamp(.5+h.trust()/110,.6,1.4)*(h.dark()?.5:1)*h.flow()*(this.only?.8:1)*(this.R.rv&&this.R.m>.9?.5:1)}
  /* one customer: takes something of what there is. gives [what, how many, sum] */
  one(q=1){const R=this.R,L=this.goods();if(!L.length)return null;const[k,own]=pick(L),B=own?R.own:R.st,[a,b]=own?KG:WARE[k][5],n=Math.min(B[k],Math.round(rnd(a,b)));const v=n*this.each(k,own)*q;return{k,own,n,v}}
  take(o){const R=this.R,B=o.own?R.own:R.st;B[o.k]-=o.n;if(!(B[o.k]>0))delete B[o.k];const v=o.v*(R.have==='rent'?.85:1);this.h.count('shop',v);return v}
  /* the time that has passed with somebody at work, also while the game was away */
  clock(){const R=this.R,n=Date.now(),m=Math.min(CAP,(n-R.t)/6e4);R.t=n;if(!R.have||!R.man)return;R.fr=(R.fr||0)+m*this.rate();let v=0;while(R.fr>=1){R.fr--;const o=this.one();if(!o){R.fr=0;break}v+=this.take(o)}R.cash+=v*.9}
  /* ── before the door: a board with the name, the shutter up when it is his ── */
  board(me){const SPOT=this.SP(),near=hyp(me.x-SPOT.door[0],me.z-SPOT.door[1])<140,R=this.R,k=near?(R.have?this.name():'')+(R.have||'')+'|':'';if(k===this.sig)return;this.sig=k;if(this.g){this.h.scene.remove(this.g);this.g.traverse(o=>{if(o.geometry)o.geometry.dispose();for(const m of[].concat(o.material||[])){if(m.map)m.map.dispose();m.dispose()}});this.g=null}if(!near)return;
    const g=this.g=new T.Group(),c=document.createElement('canvas'),w=SPOT.w;c.width=512;c.height=128;const x=c.getContext('2d'),mine=!!R.have;x.fillStyle=mine?'#0f6b4f':'#f3f0e6';x.fillRect(0,0,512,128);x.strokeStyle=mine?'#e9c65b':'#b23a2c';x.lineWidth=8;x.strokeRect(8,8,496,112);x.fillStyle=mine?'#fff':'#b23a2c';x.textAlign='center';x.textBaseline='middle';x.direction='rtl';const t=mine?this.name():'دوکان بۆ کرێ و فرۆشتن';let f=64;do x.font=`700 ${f}px Vazirmatn,sans-serif`;while(x.measureText(t).width>460&&(f-=4)>20);x.fillText(t,256,68);
    const tx=new T.CanvasTexture(c);tx.colorSpace=T.SRGBColorSpace;tx.anisotropy=4;const add=(geo,m)=>{const q=new T.Mesh(geo,m);q.castShadow=q.receiveShadow=true;g.add(q);return q},M=(col,e=0)=>new T.MeshStandardMaterial({color:col,roughness:.7,...(e?{emissive:col,emissiveIntensity:e}:{})}),B=(col,X,Y,Z,W,H,D,e)=>add(new T.BoxGeometry(W,H,D).translate(X,Y+H/2,Z),M(col,e));
    add(new T.BoxGeometry(w,.64,.08).translate(0,2.72,.4),[M('#444'),M('#444'),M('#444'),M('#444'),new T.MeshStandardMaterial({map:tx,roughness:.5,emissive:'#fff',emissiveMap:tx,emissiveIntensity:.18}),M('#444')]);
    if(mine){/* shelves behind the open shutter, crates before it */B('#2b2620',0,0,.05,w-.3,2.6,.05);B('#e9e2d0',0,.02,.09,w-.4,2.45,.03,.25);const P=['#c23b2e','#e0a326','#3d7f4d','#2f6da8','#d8d2c2','#a5522c'];for(let r=0;r<4;r++){B('#7a5a3a',0,.55+r*.5,.16,w-.4,.04,.2);let i=0;for(let X=-w/2+.32;X<w/2-.25;X+=.17)B(P[(i++*7+r*3)%6],X,.59+r*.5,.17,.13,.2+((i*5+r)%4)*.05,.13)}
      [['#c8362a',-.75],['#d98a1f',0],['#4d8a36',.75]].forEach(([col,X])=>{B('#8a6340',X,0,.72,.62,.42,.46);const m=M(col);for(let i=0;i<12;i++)add(new T.SphereGeometry(.075,10,8).translate(X-.21+i%4*.14,.46,.56+(i>>2)*.15),m)})}
    const y=this.h.ground(...SPOT.door);g.position.set(SPOT.door[0]+SPOT.n[0]*.12,y,SPOT.door[1]+SPOT.n[1]*.12);g.rotation.y=Math.atan2(SPOT.n[0],SPOT.n[1]);this.h.scene.add(g)}
  /* ── rows of «کارەکانم» ── */
  list(){const h=this.h,ku=h.ku,R=this.R;this.clock();if(!R.have&&this.only)return h.first()?[[this.id,'لقی دووەم','دوکانێکی بچووک لە گەڕەکەکە: داهاتی دووەم',[['b:buy','بیکڕە · '+ku(this.price_)]]]]:[];if(!R.have)return[['shop','دوکانێک لە بازاڕ','بۆ خۆت بیگرە: کاڵا و بەرهەمی کێڵگەکەت تێدا بفرۆشە',[['s:rent','بە کرێ · '+ku(RENT)],['s:buy','بیکڕە · '+ku(BUY)]]]];
    const G=this.goods();return[[this.id,this.name(),(R.man?'کرێکارێک کاری تێدا دەکات':'تەنها کاتێک خۆت لەوێیت کراوەیە')+' · '+(G.length?G.slice(0,4).map(([k,o])=>this.label(k,o)+' '+fa((o?R.own:R.st)[k])).join('، '):'ڕەفەکان بەتاڵن'),[...(R.cash>=1?[['s:cash','داهات · '+ku(R.cash)]]:[]),['s:name','ناوەکەی'],...(R.have==='rent'?[['s:buy','بیکڕە · '+ku(BUY)]]:[])]],...this.more()].map(q=>[q[0],q[1],q[2],this.keys(q[3])])}
  keys(L){return this.only?L.map(q=>[q[0].replace(/^s:/,'b:').replace('h:shop','h:shop2'),q[1]]):L}
  /* orders from houses, money lent, the shop next door */
  more(){const R=this.R,ku=this.h.ku,L=[],D=R.debt||[],v=D.reduce((a,q)=>a+q[1],0),A=this.A;if(A)L.push([A.on?'':'','گەیاندن بۆ ماڵان',A.who+' · '+A.t+' · '+ku(A.v),A.on?[['s:nosend','وازی لێ بهێنە']]:[['s:send','بیبە بۆیان']]]);if(D.length){const l=D.find(q=>Date.now()>q[2]+LATE);L.push(['','دەفتەری قەرز',fa(D.length)+' کەس · '+ku(v)+(l?' · '+l[0]+' درەنگی کردووە':''),l&&!this.C?[['s:claim','بچۆ داوای بکەوە']]:[]])}if(R.rv)L.push(['','دوکانی ڕکابەر','نرخەکانی شکاندووە و کڕیارەکانت دەبات',[['s:tea','بانگی بکە بۆ چا · '+ku(30)],['s:cheap','منیش هەرزانی دەکەم']]]);return L}
  do(k){const h=this.h,R=this.R,ku=h.ku;k=k.slice(2);this.clock();
    if(this.extra(k))return;
    if(k==='rent'||k==='buy'){if(R.have==='own'||R.have===k||!h.pay(k==='buy'?this.price_:RENT))return h.sfx('no');const was=R.have;R.have=k==='buy'?'own':'rent';h.sfx('buy');h.toast(k==='buy'?'پیرۆزە! دوکانەکە هی خۆتە':'پیرۆزە! دوکانەکەت گرت',was?'لەمەودوا کرێ نادەیت':k==='buy'?'بچۆ ژوورەوە و ڕەفەکان پڕ بکە':'١٥٪ی داهاتەکە کرێیە. بچۆ ژوورەوە و ڕەفەکان پڕ بکە');h.save()}
    else if(k==='cash'){const v=Math.floor(R.cash);if(v<1)return;R.cash-=v;h.earn(v);h.sfx('coin');h.toast('داهاتی دوکانەکەت','+'+ku(v));h.save()}
    else if(k==='name')h.ask('ناوی دوکانەکەت',R.n||'',v=>{if(v)R.n=v;else delete R.n;h.save();h.toast(this.name(),'ناوی دوکانەکەت')});
    else if(k==='up'||k==='dn'){R.m=clamp(Math.round((R.m+(k==='up'?.1:-.1))*10)/10,.8,1.8);h.sfx('tap');h.save()}
    else if(k==='man'){if(R.man||!h.pay(HIRE))return h.sfx('no');R.man=1;R.t=Date.now();h.again();h.sfx('buy');h.toast('کرێکارێکت گرت','کاتێک لێرە نیت ئەو دەفرۆشێت و ١٠٪ وەردەگرێت');h.save()}
    else if(k.startsWith('st:')){const id=k.slice(3),q=WARE[id];if(!q)return;const c=Math.round(q[1]*q[3]);if((R.st[id]||0)+q[3]>q[4]){h.sfx('no');return h.toast('ڕەفەکە پڕە','')}if(!h.pay(c))return h.sfx('no');R.st[id]=(R.st[id]||0)+q[3];h.sfx('buy');h.again();h.save()}
    else if(k==='farm'){const L=h.load();let n=0;for(const i of Object.keys(L)){const t=Math.min(L[i],OWNCAP-(R.own[i]||0));if(!(t>0))continue;R.own[i]=(R.own[i]||0)+t;h.use(i,t);n+=t}if(!n)return h.sfx('no');h.sfx('check');h.toast('بەرهەمەکەت خرایە سەر ڕەفە','لێرە گرانتر دەفرۆشرێت، بەڵام کەم کەم');h.again();h.save()}
    else if(k==='sell'||k==='less'){const c=this.c;if(!c||c.st!==1)return;const o=c.o;if(k==='sell'&&c.hag&&Math.random()<.5)return this.off(false);if(k==='less')o.v*=.85;const v=this.take(o);h.earn(v);h.sfx('coin');h.toast(this.label(o.k,o.own)+' × '+fa(o.n),'+'+ku(v));if(k==='less'&&c.hag)h.trust(.3);this.off(true);h.save()}}
  extra(k){const h=this.h,R=this.R,ku=h.ku,A=this.A;
    if(k==='owe'){const c=this.c;if(!c||c.st!==1||!c.owe)return 1;const v=Math.round(this.take(c.o)*1.1);(R.debt=R.debt||[]).push([c.nm,v,Date.now()+rnd(4,8)*MIN,Math.random()<.25?1:0]);if(R.debt.length>12)R.debt.shift();h.trust(1);h.sfx('check');h.toast('لە دەفتەرەکە نووسرا',c.nm+' · '+ku(v));this.off(true);h.save();return 1}
    if(k==='send'){if(!A||A.on)return 1;const B=R.st;if((B[A.k]||0)<A.n){h.sfx('no');h.toast('ئەوەندەت لە ڕەفە نەماوە',WARE[A.k][0]);return 1}const D=[A.who,A.x,A.z];if(!h.nav(D))return 1;B[A.k]-=A.n;if(!(B[A.k]>0))delete B[A.k];A.on=1;A.D=D;A.s=0;h.sfx('door');h.again();h.save();return 1}
    if(k==='nosend'){this.nosend(1);return 1}
    if(k==='gave'){if(!A||!A.on)return 1;h.hands('کاڵاکە دەدەیتێ',1.6,()=>{const q=this.A;if(!q)return;const late=q.s>q.m,v=Math.round(q.v*(late?.7:1));h.earn(v);h.count('shop',v);h.count('send',1);h.trust(late?0:1);h.sfx('coin');h.toast(late?'درەنگ بوو، کەمتریان دا':'سوپاس، زوو گەیشت!','+'+ku(v));h.endNav(q.D);if(q.p)h.gone(q.p);this.A=null;h.save()});return 1}
    if(k==='claim'){const l=(R.debt||[]).find(q=>Date.now()>q[2]+LATE);if(!l||this.C)return 1;const g=h.house(500);if(!g)return 1;const D=[l[0],g[0],g[1]];if(h.nav(D))this.C={l,D,x:g[0],z:g[1]};return 1}
    if(k==='take'){const C=this.C;if(!C)return 1;R.debt=R.debt.filter(q=>q!==C.l);if(C.p){h.say(C.p,DEBT[1],C.l[0]);this.bye={p:C.p,t:7}}h.earn(C.l[1]);h.sfx('coin');h.toast(C.l[0]+' قەرزەکەی دایەوە','+'+ku(C.l[1]));h.endNav(C.D);this.C=null;h.save();return 1}
    if(k==='tea'){if(!R.rv||!h.pay(30)){h.sfx('no');return 1}R.rv=0;this.nv=900;h.trust(2);h.sfx('check');h.toast('ئاشت بوونەوە','«باشە باشە، چاکە تۆ خۆش بوو»');h.save();return 1}
    if(k==='cheap'){R.m=.9;h.toast('نرخەکانت ١٠٪ هەرزانتر بوون','کڕیارەکان گەڕانەوە');h.sfx('tap');h.save();return 1}
    return 0}
  nosend(bad){const A=this.A,h=this.h;if(!A)return;this.A=null;if(A.on){this.R.st[A.k]=(this.R.st[A.k]||0)+A.n;h.endNav(A.D);if(bad)h.trust(-2)}if(A.p)h.gone(A.p)}
  /* what happens around the shop as time goes by */
  life(dt,me){const h=this.h,R=this.R,n=Date.now();if(this.bye&&(this.bye.t-=dt)<0){h.gone(this.bye.p);this.bye=null}if(!R.have)return null;
    if((this.lt=(this.lt||0)-dt)<0){this.lt=3;const D=R.debt||[],q=D.find(q=>n>q[2]&&(!q[3]||n>q[2]+3*LATE)&&(!this.C||this.C.l!==q));if(q){R.debt=D.filter(o=>o!==q);R.cash+=q[1];h.toast(q[0]+' قەرزەکەی دایەوە',h.ku(q[1])+' لە کاسەی دوکانە');h.save()}
      if(!this.only&&R.rv&&n>R.rv)R.rv=0;if(R.rv&&R.m<=.9&&Math.random()<.02){R.rv=0;h.toast('ڕکابەرەکە کۆڵی دا','نرخەکانی بەرز کردەوە')}}
    if(!me.busy&&!h.inside()&&(this.nv-=dt)<0){this.nv=rnd(170,300);if(!this.only&&!R.rv&&Math.random()<.28){R.rv=n+7*MIN;h.sfx('no',.5);h.toast('ڕکابەرەکەت نرخەکانی شکاند!','«لەمڕۆوە نانی من نیوەنرخە!» · لە کارەکانم وەڵامی بدەرەوە')}else if(!this.A){const L=Object.keys(WARE).filter(k=>R.st[k]>=3),g=L.length&&h.house(700);if(g){const k=pick(L),a=Math.min(R.st[k],k==='rice'?1+(Math.random()*2|0):3+(Math.random()*5|0));this.A={k,n:a,x:g[0],z:g[1],who:g[2]||'ماڵێک',t:fa(a)+' '+(WARE[k][6]?WARE[k][6]+' ':'')+WARE[k][0],v:Math.round(a*this.each(k)*1.25+15),s:0,m:150+hyp(g[0]-me.x,g[1]-me.z)*.35};h.sfx('horn',.2);h.toast(this.A.who+' داواکارییان هەیە',this.A.t+' · لە کارەکانم')}}}
    const A=this.A;if(A){A.s+=dt;if(!A.on&&A.s>160){this.A=null}else if(A.on){const d=hyp(me.x-A.x,me.z-A.z);if(A.s>A.m*4){this.nosend(1);h.toast('زۆر درەنگ بوو','داواکارییەکەیان هەڵوەشاندەوە')}else{if(d<60&&!A.p)A.p=h.person(pick(['m1','m3','k1']),A.x,h.foot(A.x,A.z),A.z,Math.atan2(me.x-A.x,me.z-A.z));if(d<(me.foot?4:16)&&!h.inside())return me.foot?[A.who,this.keys([['s:gave','بیدەرێ · '+A.t]])]:['دابەزە و کاڵاکە بدەرێ',[]]}}}
    const C=this.C;if(C){const d=hyp(me.x-C.x,me.z-C.z);if(d<60&&!C.p){C.p=h.person('m2',C.x,h.foot(C.x,C.z),C.z,Math.atan2(me.x-C.x,me.z-C.z))}if(d<(me.foot?4:16)&&!h.inside())return me.foot?[C.l[0],this.keys([['s:take','قەرزەکەم · '+h.ku(C.l[1])]])]:['دابەزە',[]]}
    return null}
  off(ok){const c=this.c;c.st=2;c.t=0;this.h.say(c.p,ok?CUST.ok:CUST.no)}
  /* ── somebody comes in while the player is there. o: the corner of the room ── */
  inside(dt,o,dp){const h=this.h,c=this.c;this.o=o;if(!c){if((this.ct-=dt*(this.shun?.6:this.rate()/5))>0)return;this.ct=rnd(5,10);const q=this.one();if(!q)return;const p=h.person(pick(['m1','m2','m3','m4','k1','k2','k3']),o[0]+.2,o[1],o[2]+dp/2-.7,Math.PI);if(!p)return;this.c={p,o:q,st:0,t:0,hag:this.R.m>=1&&Math.random()<.4};if(!this.c.hag&&q.v>4&&Math.random()<.28){this.c.owe=1;this.c.nm=pick(NAMES)}h.sfx('open');return}
    c.t+=dt;const p=c.p,to=(x,z)=>{const X=o[0]+x-p.x,Z=o[2]+z-p.z,d=hyp(X,Z);if(d<.12){h.play(p,'idle');return true}const a=Math.atan2(X,Z);p.yaw+=Math.atan2(Math.sin(a-p.yaw),Math.cos(a-p.yaw))*Math.min(1,dt*7);const v=Math.min(1.25,d/dt);p.x+=X/d*v*dt;p.z+=Z/d*v*dt;h.walk(p,v);return false};
    if(c.st===0){if(to(.2,.35)||c.t>8){c.st=1;c.t=0;p.yaw=Math.PI;if(this.shun){/* he sees who it is and goes */c.st=2;h.say(p,SHUNS);h.toast('کڕیارەکە هیچی نەکڕی','دەستپاکیت بگەیەنە '+fa(SHUN)+'٪');return}h.say(p,c.owe?DEBT[0]:c.hag?CUST.haggle:CUST.ask,c.nm)}}
    else if(c.st===1){if(c.t>24)this.off(false)}
    else if(c.t>1.2&&to(.2,dp/2-.7)||c.t>10){h.gone(p);this.c=null;h.sfx('close',.4)}}
  quit(){if(this.c){this.h.gone(this.c.p);this.c=null}this.ct=4}
  /* the box while standing at one of the places of the room */
  at(k){const q=this.at_(k);return[q[0],this.keys(q[1])]}
  at_(k){const R=this.R,h=this.h,ku=h.ku,c=this.c;
    if(k&&k.startsWith('sh_')){const id=k.slice(3),q=WARE[id];return[q[0]+': '+fa(R.st[id]||0),[['s:st:'+id,'+'+fa(q[3])+' بکڕە · '+ku(q[1]*q[3])]]]}
    if(k==='farm'){const n=Object.keys(R.own).map(i=>h.nameOf(i)+' '+fa(R.own[i])).join('، '),L=Object.keys(h.load()).length;return[n||'بەرهەمی کێڵگەکەت',L?[['s:farm','بەرهەمەکەم لێرە دابنێ']]:[]]}
    if(k==='till'){if(c&&c.st===1){const o=c.o;return[this.label(o.k,o.own)+' × '+fa(o.n)+(c.hag?' · داشکاندن دەوێت':c.owe?' · بە قەرز دەیەوێت':''),[['s:sell','بیفرۆشە · '+ku(o.v)],...(c.hag?[['s:less','بە داشکاندن · '+ku(o.v*.85)]]:[]),...(c.owe?[['s:owe','بە قەرز بینووسە']]:[])]]}
      return['نرخەکان: '+(R.m===1?'ئاسایی':R.m>1?fa((R.m-1)*100)+'٪ گرانتر':fa((1-R.m)*100)+'٪ هەرزانتر'),[['s:dn','هەرزانتر'],['s:up','گرانتر'],...(R.man?[]:[['s:man','کرێکار بگرە · '+ku(HIRE)]]),...(R.cash>=1?[['s:cash','داهات · '+ku(R.cash)]]:[])]]}
    return[c&&c.st===1?'کڕیارێک لەبەردەم مێزەکەیە':this.goods().length?'':'ڕەفەکان بەتاڵن، لایان بوەستە و پڕیان بکە',[]]}
  door(){const q=this.door_();return[q[0],this.keys(q[1])]}
  door_(){const R=this.R,ku=this.h.ku;if(!R.have&&this.only)return['دوکانی گەڕەک بۆ فرۆشتن',[['s:buy','بیکڕە · '+ku(this.price_)]]];return R.have?[this.name(),[['h:shop','بچۆ ژوورەوە'],...(R.cash>=1?[['s:cash','داهات · '+ku(R.cash)]]:[])]]:['دوکان بۆ کرێ و فرۆشتن',[['s:rent','بە کرێ · '+ku(RENT)],['s:buy','بیکڕە · '+ku(BUY)]]]}
  update(dt,me){this.board(me);if((this.tk-=dt)<0){this.tk=5;this.clock()}return this.life(dt,me)}
}

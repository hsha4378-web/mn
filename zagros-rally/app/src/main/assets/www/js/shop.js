// The player's own shop in the bazaar: rented or bought, with a name of his own. Goods are bought and put on the shelves, produce of the farm is sold as well, he sets the prices;
// customers come while he stands in it, and by the clock as soon as somebody works there. Kept in S.shop. h: what main.js lends (see SHP there).
import {T,clamp} from './gfx.js';
import {CUST} from './words.js';
import {SHELF} from './rooms.js';
const fa=n=>String(Math.round(n)).replace(/\d/g,d=>'٠١٢٣٤٥٦٧٨٩'[d]),hyp=Math.hypot,pick=a=>a[Math.random()*a.length|0],rnd=(a,b)=>a+Math.random()*(b-a);
export const RENT=200,BUY=3000,HIRE=400,CAP=40;
/* name, what one costs, what it sells for, how many come at a time, how many fit, how many one customer takes, unit */
export const WARE={bread:['نان',1,1.8,20,120,[1,5],''],cola:['ساردەمەنی',.8,1.5,24,144,[1,4],''],sweet:['شیرینی',2,3.6,12,72,[1,3],''],tea:['چا و شەکر',5,8,10,50,[1,1],''],rice:['برنج',12,17.5,5,30,[1,1],'کیسە']};
/* produce of one's own: worth more here than in the market, but it goes little by little */
const MORE=1.6,KG=[3,10],OWNCAP=2500;
export const SPOT={at:[-316.05,-278.25],n:[.883,-.469],door:[-317.5,-277.5],w:2.6};
export class Shop{
  constructor(h){this.h=h;this.ct=6;this.c=null;this.tk=0;this.sig=null}
  get R(){const S=this.h.S,R=S.shop=S.shop||{};R.st=R.st||{};R.own=R.own||{};R.m=R.m||1;R.cash=R.cash||0;R.t=R.t||Date.now();return R}
  get open(){return!!this.R.have}
  name(){return this.R.n||'دوکانەکەم'}
  goods(){const R=this.R;return[...Object.keys(WARE).filter(k=>R.st[k]>0).map(k=>[k,0]),...Object.keys(R.own).filter(k=>R.own[k]>0).map(k=>[k,1])]}
  /* what one of it costs the customer now */
  each(k,own){return(own?this.h.price(k)*MORE:WARE[k][2])*this.R.m}
  label(k,own){return own?this.h.nameOf(k):WARE[k][0]}
  /* customers a minute: dear goods keep them away, trust and light bring them */
  rate(){const h=this.h;return 5*Math.exp(-2.2*(this.R.m-1))*clamp(.5+h.trust()/110,.6,1.4)*(h.dark()?.5:1)*h.flow()}
  /* one customer: takes something of what there is. gives [what, how many, sum] */
  one(q=1){const R=this.R,L=this.goods();if(!L.length)return null;const[k,own]=pick(L),B=own?R.own:R.st,[a,b]=own?KG:WARE[k][5],n=Math.min(B[k],Math.round(rnd(a,b)));const v=n*this.each(k,own)*q;return{k,own,n,v}}
  take(o){const R=this.R,B=o.own?R.own:R.st;B[o.k]-=o.n;if(!(B[o.k]>0))delete B[o.k];const v=o.v*(R.have==='rent'?.85:1);this.h.count('shop',v);return v}
  /* the time that has passed with somebody at work, also while the game was away */
  clock(){const R=this.R,n=Date.now(),m=Math.min(CAP,(n-R.t)/6e4);R.t=n;if(!R.have||!R.man)return;R.fr=(R.fr||0)+m*this.rate();let v=0;while(R.fr>=1){R.fr--;const o=this.one();if(!o){R.fr=0;break}v+=this.take(o)}R.cash+=v*.9}
  /* ── before the door: a board with the name, the shutter up when it is his ── */
  board(me){const near=hyp(me.x-SPOT.door[0],me.z-SPOT.door[1])<140,R=this.R,k=near?(R.have?this.name():'')+(R.have||'')+'|':'';if(k===this.sig)return;this.sig=k;if(this.g){this.h.scene.remove(this.g);this.g.traverse(o=>{if(o.geometry)o.geometry.dispose();for(const m of[].concat(o.material||[])){if(m.map)m.map.dispose();m.dispose()}});this.g=null}if(!near)return;
    const g=this.g=new T.Group(),c=document.createElement('canvas'),w=SPOT.w;c.width=512;c.height=128;const x=c.getContext('2d'),mine=!!R.have;x.fillStyle=mine?'#0f6b4f':'#f3f0e6';x.fillRect(0,0,512,128);x.strokeStyle=mine?'#e9c65b':'#b23a2c';x.lineWidth=8;x.strokeRect(8,8,496,112);x.fillStyle=mine?'#fff':'#b23a2c';x.textAlign='center';x.textBaseline='middle';x.direction='rtl';const t=mine?this.name():'دوکان بۆ کرێ و فرۆشتن';let f=64;do x.font=`700 ${f}px Vazirmatn,sans-serif`;while(x.measureText(t).width>460&&(f-=4)>20);x.fillText(t,256,68);
    const tx=new T.CanvasTexture(c);tx.colorSpace=T.SRGBColorSpace;tx.anisotropy=4;const add=(geo,m)=>{const q=new T.Mesh(geo,m);q.castShadow=q.receiveShadow=true;g.add(q);return q},M=(col,e=0)=>new T.MeshStandardMaterial({color:col,roughness:.7,...(e?{emissive:col,emissiveIntensity:e}:{})}),B=(col,X,Y,Z,W,H,D,e)=>add(new T.BoxGeometry(W,H,D).translate(X,Y+H/2,Z),M(col,e));
    add(new T.BoxGeometry(w,.64,.08).translate(0,2.72,.4),[M('#444'),M('#444'),M('#444'),M('#444'),new T.MeshStandardMaterial({map:tx,roughness:.5,emissive:'#fff',emissiveMap:tx,emissiveIntensity:.18}),M('#444')]);
    if(mine){/* shelves behind the open shutter, crates before it */B('#2b2620',0,0,.05,w-.3,2.6,.05);B('#e9e2d0',0,.02,.09,w-.4,2.45,.03,.25);const P=['#c23b2e','#e0a326','#3d7f4d','#2f6da8','#d8d2c2','#a5522c'];for(let r=0;r<4;r++){B('#7a5a3a',0,.55+r*.5,.16,w-.4,.04,.2);let i=0;for(let X=-w/2+.32;X<w/2-.25;X+=.17)B(P[(i++*7+r*3)%6],X,.59+r*.5,.17,.13,.2+((i*5+r)%4)*.05,.13)}
      [['#c8362a',-.75],['#d98a1f',0],['#4d8a36',.75]].forEach(([col,X])=>{B('#8a6340',X,0,.72,.62,.42,.46);const m=M(col);for(let i=0;i<12;i++)add(new T.SphereGeometry(.075,10,8).translate(X-.21+i%4*.14,.46,.56+(i>>2)*.15),m)})}
    const y=this.h.ground(...SPOT.door);g.position.set(SPOT.door[0]+SPOT.n[0]*.12,y,SPOT.door[1]+SPOT.n[1]*.12);g.rotation.y=Math.atan2(SPOT.n[0],SPOT.n[1]);this.h.scene.add(g)}
  /* ── rows of «کارەکانم» ── */
  list(){const h=this.h,ku=h.ku,R=this.R;this.clock();if(!R.have)return[['shop','دوکانێک لە بازاڕ','بۆ خۆت بیگرە: کاڵا و بەرهەمی کێڵگەکەت تێدا بفرۆشە',[['s:rent','بە کرێ · '+ku(RENT)],['s:buy','بیکڕە · '+ku(BUY)]]]];
    const G=this.goods();return[['shop',this.name(),(R.man?'کرێکارێک کاری تێدا دەکات':'تەنها کاتێک خۆت لەوێیت کراوەیە')+' · '+(G.length?G.slice(0,4).map(([k,o])=>this.label(k,o)+' '+fa((o?R.own:R.st)[k])).join('، '):'ڕەفەکان بەتاڵن'),[...(R.cash>=1?[['s:cash','داهات · '+ku(R.cash)]]:[]),['s:name','ناوەکەی'],...(R.have==='rent'?[['s:buy','بیکڕە · '+ku(BUY)]]:[])]]]}
  do(k){const h=this.h,R=this.R,ku=h.ku;k=k.slice(2);this.clock();
    if(k==='rent'||k==='buy'){if(R.have==='own'||R.have===k||!h.pay(k==='buy'?BUY:RENT))return h.sfx('no');const was=R.have;R.have=k==='buy'?'own':'rent';h.sfx('buy');h.toast(k==='buy'?'پیرۆزە! دوکانەکە هی خۆتە':'پیرۆزە! دوکانەکەت گرت',was?'لەمەودوا کرێ نادەیت':k==='buy'?'بچۆ ژوورەوە و ڕەفەکان پڕ بکە':'١٥٪ی داهاتەکە کرێیە. بچۆ ژوورەوە و ڕەفەکان پڕ بکە');h.save()}
    else if(k==='cash'){const v=Math.floor(R.cash);if(v<1)return;R.cash-=v;h.earn(v);h.sfx('coin');h.toast('داهاتی دوکانەکەت','+'+ku(v));h.save()}
    else if(k==='name')h.ask('ناوی دوکانەکەت',R.n||'',v=>{if(v)R.n=v;else delete R.n;h.save();h.toast(this.name(),'ناوی دوکانەکەت')});
    else if(k==='up'||k==='dn'){R.m=clamp(Math.round((R.m+(k==='up'?.1:-.1))*10)/10,.8,1.8);h.sfx('tap');h.save()}
    else if(k==='man'){if(R.man||!h.pay(HIRE))return h.sfx('no');R.man=1;R.t=Date.now();h.again();h.sfx('buy');h.toast('کرێکارێکت گرت','کاتێک لێرە نیت ئەو دەفرۆشێت و ١٠٪ وەردەگرێت');h.save()}
    else if(k.startsWith('st:')){const id=k.slice(3),q=WARE[id];if(!q)return;const c=Math.round(q[1]*q[3]);if((R.st[id]||0)+q[3]>q[4]){h.sfx('no');return h.toast('ڕەفەکە پڕە','')}if(!h.pay(c))return h.sfx('no');R.st[id]=(R.st[id]||0)+q[3];h.sfx('buy');h.again();h.save()}
    else if(k==='farm'){const L=h.load();let n=0;for(const i of Object.keys(L)){const t=Math.min(L[i],OWNCAP-(R.own[i]||0));if(!(t>0))continue;R.own[i]=(R.own[i]||0)+t;h.use(i,t);n+=t}if(!n)return h.sfx('no');h.sfx('check');h.toast('بەرهەمەکەت خرایە سەر ڕەفە','لێرە گرانتر دەفرۆشرێت، بەڵام کەم کەم');h.again();h.save()}
    else if(k==='sell'||k==='less'){const c=this.c;if(!c||c.st!==1)return;const o=c.o;if(k==='sell'&&c.hag&&Math.random()<.5)return this.off(false);if(k==='less')o.v*=.85;const v=this.take(o);h.earn(v);h.sfx('coin');h.toast(this.label(o.k,o.own)+' × '+fa(o.n),'+'+ku(v));if(k==='less'&&c.hag)h.trust(.3);this.off(true);h.save()}}
  off(ok){const c=this.c;c.st=2;c.t=0;this.h.say(c.p,ok?CUST.ok:CUST.no)}
  /* ── somebody comes in while the player is there. o: the corner of the room ── */
  inside(dt,o,dp){const h=this.h,c=this.c;this.o=o;if(!c){if((this.ct-=dt*this.rate()/5)>0)return;this.ct=rnd(5,10);const q=this.one();if(!q)return;const p=h.person(pick(['m1','m2','m3','m4','k1','k2','k3']),o[0]+.2,o[1],o[2]+dp/2-.7,Math.PI);if(!p)return;this.c={p,o:q,st:0,t:0,hag:this.R.m>=1&&Math.random()<.4};h.sfx('open');return}
    c.t+=dt;const p=c.p,to=(x,z)=>{const X=o[0]+x-p.x,Z=o[2]+z-p.z,d=hyp(X,Z);if(d<.12){h.play(p,'idle');return true}const a=Math.atan2(X,Z);p.yaw+=Math.atan2(Math.sin(a-p.yaw),Math.cos(a-p.yaw))*Math.min(1,dt*7);const v=Math.min(1.25,d/dt);p.x+=X/d*v*dt;p.z+=Z/d*v*dt;h.walk(p,v);return false};
    if(c.st===0){if(to(.2,.35)||c.t>8){c.st=1;c.t=0;p.yaw=Math.PI;h.say(p,c.hag?CUST.haggle:CUST.ask)}}
    else if(c.st===1){if(c.t>24)this.off(false)}
    else if(c.t>1.2&&to(.2,dp/2-.7)||c.t>10){h.gone(p);this.c=null;h.sfx('close',.4)}}
  quit(){if(this.c){this.h.gone(this.c.p);this.c=null}this.ct=4}
  /* the box while standing at one of the places of the room */
  at(k){const R=this.R,h=this.h,ku=h.ku,c=this.c;
    if(k&&k.startsWith('sh_')){const id=k.slice(3),q=WARE[id];return[q[0]+': '+fa(R.st[id]||0),[['s:st:'+id,'+'+fa(q[3])+' بکڕە · '+ku(q[1]*q[3])]]]}
    if(k==='farm'){const n=Object.keys(R.own).map(i=>h.nameOf(i)+' '+fa(R.own[i])).join('، '),L=Object.keys(h.load()).length;return[n||'بەرهەمی کێڵگەکەت',L?[['s:farm','بەرهەمەکەم لێرە دابنێ']]:[]]}
    if(k==='till'){if(c&&c.st===1){const o=c.o;return[this.label(o.k,o.own)+' × '+fa(o.n)+(c.hag?' · داشکاندن دەوێت':''),[['s:sell','بیفرۆشە · '+ku(o.v)],...(c.hag?[['s:less','بە داشکاندن · '+ku(o.v*.85)]]:[])]]}
      return['نرخەکان: '+(R.m===1?'ئاسایی':R.m>1?fa((R.m-1)*100)+'٪ گرانتر':fa((1-R.m)*100)+'٪ هەرزانتر'),[['s:dn','هەرزانتر'],['s:up','گرانتر'],...(R.man?[]:[['s:man','کرێکار بگرە · '+ku(HIRE)]]),...(R.cash>=1?[['s:cash','داهات · '+ku(R.cash)]]:[])]]}
    return[c&&c.st===1?'کڕیارێک لەبەردەم مێزەکەیە':this.goods().length?'':'ڕەفەکان بەتاڵن، لایان بوەستە و پڕیان بکە',[]]}
  door(){const R=this.R,ku=this.h.ku;return R.have?[this.name(),[['h:shop','بچۆ ژوورەوە'],...(R.cash>=1?[['s:cash','داهات · '+ku(R.cash)]]:[])]]:['دوکان بۆ کرێ و فرۆشتن',[['s:rent','بە کرێ · '+ku(RENT)],['s:buy','بیکڕە · '+ku(BUY)]]]}
  update(dt,me){this.board(me);if((this.tk-=dt)<0){this.tk=5;this.clock()}}
}

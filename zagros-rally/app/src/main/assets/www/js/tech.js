// Machines that make the work on the farm easier, dearer ones do more: a wide plough, a strong tractor, sprinklers that open by themselves, a tractor that
// steers itself, a milking plant, a machine that gathers the eggs, a feeder. Bought in the panel «کارەکانم»; kept in S.tech.
// Everything goes on by the clock, also while the game is closed, until the store is full, the feed is used up or there is no money for seed.
// h: what main.js lends (see TECH there).
import {T,clamp} from './gfx.js';
import {Build} from './cars.js';
import {CROP,HALF,ENOUGH,GO} from './farm.js';
const fa=n=>String(Math.round(n)).replace(/\d/g,d=>'٠١٢٣٤٥٦٧٨٩'[d]),hyp=Math.hypot,PI=Math.PI;
/* [price, name, what it does] */
export const ITEM={big:[900,'گاسنی گەورە','گاسن و تۆوچێن و دروێنەی پانتر: بە کەمتر لە نیوەی کات زەوییەکە تەواو دەبێت'],trac:[2500,'تراکتۆری بەهێز','بزوێنەری دوو ئەوەندە بەهێز: ٢٠ کم/ک لە کاتی کێڵاندا'],
  pump:[1200,'ئاودانی خۆکار','کە زەوییەکە تینووی بوو، خۆی ئاوی دەدات'],robot:[4000,'تراکتۆری خۆکار','بێ شۆفێر خۆی جووت دەکات، تۆو دەکات و دروێنە دەکات. پارەی تۆوەکە لە تۆ وەردەگرێت'],
  feed:[1000,'ئالیکدەری خۆکار','خۆی ئالیک و ئاو و دان دەدات، تا ئالیک و دانت مابێت'],milk:[1800,'مانگادۆشی خۆکار','مانگاکان خۆی دەدۆشێت و شیرەکە لە تانکییەک کۆ دەکاتەوە. تەنها بڕۆ هەڵیبگرە'],eggs:[900,'کۆکەرەوەی هێلکە','هێلکەکان خۆی لە سندوقێک کۆ دەکاتەوە']};
const STORE=6000,TANK=600,BOX=300,LONG=12*3600e3,PACK=10;
/* how it drives over a field: to and fro in rows, with half circles at the ends. d = metres from the start; gives place and direction */
export function path(f,hw){const lon=f.l>=f.w,L=(lon?f.l:f.w)+4,W=lon?f.w:f.l,n=Math.max(2,Math.ceil((W-.4)/(2*hw-.35))),st=(W-2*hw+.3)/(n-1),r=st/2,seg=L+PI*r,all=n*seg-PI*r,x0=lon?f.X:f.Z,z0=lon?f.Z:f.X;
  return{all,at(d){d=clamp(d,0,all-.01);const i=Math.min(n-1,Math.floor(d/seg)),e=d-i*seg,up=i%2?-1:1;let u=hw-.15+i*st,v,du=0,dv=up;if(e<=L)v=up>0?e:L-e;else{const a=(e-L)/r;u+=r-r*Math.cos(a);v=up>0?L+r*Math.sin(a):-r*Math.sin(a);du=Math.sin(a);dv=up*Math.cos(a)}
    /* the tools hang behind: the row begins 1 m before the field and ends well past it */const q=up>0||e>L?0:0,X=x0+u,Z=z0+v+q;return lon?[X,Z,du,dv]:[Z,X,dv,du]}}}
export class Tech{
  constructor(h){this.h=h;this.R={};this.sv=0}
  get s(){const S=this.h.S;return S.tech||(S.tech={})}
  has(k){return !!this.s[k]}
  get hf(){return this.has('big')?HALF*1.7:HALF}
  get speed(){return this.has('trac')?5.4:3.6}
  buy(k){const h=this.h,I=ITEM[k];if(!I||this.has(k))return;if(!h.pay(I[0])){h.sfx('no');return}this.s[k]=1;this.s.t=Date.now();if(k==='robot')this.s.on=1;h.sfx('check');h.toast(I[1]+' کڕدرا',k==='robot'?'خۆی دەست بە کار دەکات':k==='trac'?'جاری داهاتوو کە تراکتۆر بهێنیت':'پیرۆزە!');h.fresh(k);h.save()}
  /* ── the panel ── */
  list(){const ku=this.h.ku,R=this.h.ran();return Object.entries(ITEM).map(([k,[c,n,t]])=>{const o=this.has(k),X=o?[]:[['t:buy:'+k,'بیکڕە · '+ku(c)]];let s=t;if(o)s='کڕیوتە ✓ · '+(k==='milk'&&R?'لە تانکییەکەدا '+fa(R.tank||0)+' لیتر':k==='eggs'&&R?'لە سندوقەکەدا '+fa(R.box||0)+' هێلکە':k==='feed'&&R?'ئالیک '+fa(R.hay)+' · دان '+fa(R.grain):k==='robot'?this.s.on?'کار دەکات':'وەستاوە':'کار دەکات');
    if(o&&k==='robot')X.push(['t:on',this.s.on?'ڕایبگرە':'با کار بکات']);if(o&&k==='feed')X.push(['t:pack:hay','١٠ ئالیک · '+ku(this.h.cost('hay')*PACK/2)],['t:pack:grain','١٠ دان · '+ku(this.h.cost('grain')*PACK/2)]);return['',n,s,X,5]})}
  /* buttons for an own field in the panel: what the driverless tractor should sow */
  crops(f){if(!this.has('robot')||!f.mine)return[];return[['t:crop:'+f.id,'تۆو: '+CROP[this.crop(f)].n+' ⟳']]}
  crop(f){return CROP[f.o.ac]?f.o.ac:'wheat'}
  do(k){const q=k.split(':'),h=this.h;if(q[1]==='buy')this.buy(q[2]);else if(q[1]==='on'){this.s.on=this.s.on?0:1;h.sfx('tap');h.save()}
    else if(q[1]==='crop'){const f=h.farm().get(q[2]);if(f){const L=Object.keys(CROP);f.o.ac=q[3]||L[(L.indexOf(this.crop(f))+1)%L.length];h.sfx('tap');h.save()}}
    else if(q[1]==='pack'){const R=h.ran();if(!R||!h.pay(Math.round(h.cost(q[2])*PACK/2))){h.sfx('no');return}R[q[2]]+=PACK;h.sfx('coin');h.save()}}
  /* ── by the clock ── */
  full(){const L=this.h.S.farm&&this.h.S.farm.load;return!!L&&L.kg>=STORE}
  works(f){return this.has('robot')&&!!this.s.on&&f.mine}
  /* seed is bought by itself; false = no money */
  sow(f,quiet){const k=this.crop(f),c=CROP[k].cost;if(!this.h.rich()&&this.h.S.coins<c){if(!quiet&&!(this.poor>Date.now())){this.poor=Date.now()+3e5;this.h.toast('تراکتۆری خۆکار وەستا','پارەی تۆوت نییە')}return false}if(!this.h.pay(c))return false;f.o.k=k;f.step(GO.SOW);return true}
  /* what went on while nobody looked, from the time a to the time b */
  catch(a,b){a=Math.max(a,b-LONG);const F=this.h.farm();let kg=0;for(const f of F.F){if(!f.mine)continue;const o=f.o;let t=a;for(let i=0;i<400&&t<b;i++){const s=o.st;
      if(s===GO.PLOUGH||s===GO.SOW||s===GO.RIPE){if(!this.works(f)||s===GO.RIPE&&this.full())break;t+=path(f,this.hf).all/this.speed*1000;if(t>b)break;if(s===GO.PLOUGH)f.step(GO.CHOOSE);else if(s===GO.SOW)f.step(GO.DRY);else kg+=F.reap(f)}
      else if(s===GO.CHOOSE){if(!this.works(f)||!this.sow(f,1))break}
      else if(s===GO.DRY||s===GO.THIRST){if(!this.has('pump'))break;t+=8000;o.t=t;f.pour=0;f.step(s===GO.DRY?GO.GROW:GO.GROW2)}
      else{if(!CROP[o.k])break;const e=o.t+CROP[o.k].grow*1000;if(e>b)break;t=Math.max(t,e);f.step(s===GO.GROW?GO.THIRST:GO.RIPE)}}o.rd=0;f.look=1}
    return kg}
  farm(dt,me){const n=Date.now(),F=this.h.farm();if(!F.D)return;const s=this.s;if(this.has('robot')||this.has('pump')){if(s.t&&n-s.t>25e3){const kg=this.catch(s.t,n);if(kg)this.h.toast('تراکتۆری خۆکار کاری کردووە',fa(kg)+' کیلۆ بەرهەم ئامادەیە بۆ بازاڕ');this.h.save()}s.t=n}
    for(const f of F.F){if(!f.own)continue;const o=f.o;if(f.mine&&this.has('pump')&&(o.st===GO.DRY||o.st===GO.THIRST)&&!f.pour)f.pour=.01;this.heads(f,dt);this.drive(f,dt,me)}}
  /* the driverless tractor */
  drive(f,dt,me){const o=f.o,job=o.st===GO.PLOUGH||o.st===GO.SOW||o.st===GO.RIPE,on=this.works(f)&&(job||o.st===GO.CHOOSE)&&!(o.st===GO.RIPE&&this.full());let r=this.R[f.id];
    if(on&&o.st===GO.CHOOSE){f.wt=(f.wt||0)+dt;if(f.wt>2.5){f.wt=0;this.sow(f)}}
    const p=f.pth&&f.pth.h===this.hf?f.pth:f.pth=Object.assign(path(f,this.hf),{h:this.hf});if(f.rs!==o.st){if(f.rs!==undefined)o.rd=0;f.rs=o.st}
    if(on&&job){const a=p.at(o.rd||0),near=hyp(a[0]+a[2]*2.5-me.x,a[1]+a[3]*2.5-me.z)<(me.foot?3.2:5);f.halt=near;if(!near){const e=Math.min(p.all,(o.rd||0)+this.speed*Math.min(dt,.25));for(let d=o.rd||0;d<e;d+=.7){const q=p.at(d);f.work(q[0]-q[2]*3.1,q[1]-q[3]*3.1,q[2],q[3],this.hf)}o.rd=e;this.h.farm().sv=1;if(r&&Math.random()<dt*16){const q=p.at(e);this.h.dust(q[0]-q[2]*3.3+(Math.random()-.5)*4,this.h.ground(q[0],q[1])+.2,q[1]-q[3]*3.3)}if(e>=p.all-.02||f.c>=f.n*.985){o.rd=0;this.h.farm().done(f)}}}
    /* on the screen: only near the player */
    const see=!!f.m&&this.works(f);if(see&&!r)r=this.R[f.id]=this.h.robot();if(!see){if(r){this.h.scrap(r);delete this.R[f.id]}return}
    const k=job&&on?['plough','','seeder'][o.st]||(o.st===GO.RIPE?'reaper':''):'';if(r.k!==k||r.b!==this.has('big')){r.b=this.has('big');r.k=k;if(r.tl){r.o.remove(r.tl);this.h.bin(r.tl)}r.tl=k?this.h.tool(k,r.b):null;if(r.tl)r.o.add(r.tl)}
    const q=p.at(o.rd||0),G=this.h.ground,y=Math.atan2(-q[2],-q[3]),c=Math.cos(y),s=Math.sin(y),fr=G(q[0]+q[2]*1.2,q[1]+q[3]*1.2),bk=G(q[0]-q[2]*1.2,q[1]-q[3]*1.2),le=G(q[0]-c*.8,q[1]+s*.8),ri=G(q[0]+c*.8,q[1]-s*.8);r.o.position.set(q[0],(fr+bk)/2+.04,q[1]);r.o.rotation.set(Math.atan2(fr-bk,2.4),y,Math.atan2(ri-le,1.6),'YXZ');
    const w=on&&job&&!f.halt?this.speed*dt:0;for(const e of r.w){const R=.5/(e.rr||1);e.m.rotation.x-=w/R}if(r.lamp){r.lt=(r.lt||0)+dt;r.lamp.material.emissiveIntensity=on&&job&&(r.lt*2.2%1)<.5?6:.2}
    if(r.tl)r.tl.position.y=0}
  /* sprinkler heads and their water */
  heads(f,dt){const see=!!f.m&&this.has('pump')&&f.mine;if(see&&!f.hd){const g=f.hd=new T.Group(),a=new Build(),b=new Build();f.hp=[];const lon=f.l>=f.w;/* along both long sides, out of the way of the plough */for(let i=0;i<3;i++)for(const e of[-1,1]){const u=(i+.5)/3,x=lon?f.X+(e<0?-.9:f.w+.9):f.X+u*f.w,z=lon?f.Z+u*f.l:f.Z+(e<0?-.9:f.l+.9),y=this.h.ground(x,z);a.box(.07,2.7,.07,x-f.x,y+1.3,z-f.z);b.box(.34,.12,.12,x-f.x,y+2.68,z-f.z);f.hp.push([x,y+2.72,z,Math.atan2(f.x-x,f.z-z)])}
      const tx=f.X-1.6,tz=f.Z+f.l*.5,ty=this.h.ground(tx,tz);a.box(1.1,.1,.6,tx-f.x,ty+.05,tz-f.z);b.geo(new T.CylinderGeometry(.24,.24,.62,18).rotateX(PI/2).translate(tx-f.x,ty+.42,tz-f.z),0);a.geo(new T.CylinderGeometry(.19,.27,.2,18).rotateX(PI/2).translate(tx-f.x,ty+.42,tz-f.z+.4),0);for(let i=0;i<5;i++)a.box(.5,.02,.5,tx-f.x,ty+.3+i*.06,tz-f.z-.06);a.geo(new T.CylinderGeometry(.06,.06,.9,12).translate(tx-f.x,ty+.75,tz-f.z+.42),0);a.geo(new T.CylinderGeometry(.06,.06,1.3,12).rotateZ(PI/2).translate(tx-f.x+.6,ty+.1,tz-f.z+.42),0);b.box(.3,.4,.16,tx-f.x-.42,ty+1.1,tz-f.z-.2);a.box(.05,1,.05,tx-f.x-.42,ty+.5,tz-f.z-.2);for(const[q,c]of[[a,0x8d9498],[b,0x1d5fa8]]){const m=new T.Mesh(q.done(),new T.MeshStandardMaterial({color:c,roughness:.5,metalness:.3}));m.castShadow=true;g.add(m)}g.position.set(f.x,0,f.z);this.h.scene.add(g)}
    else if(!see&&f.hd){this.h.bin(f.hd);f.hd=null}
    if(f.hd&&f.pour&&f.hp)for(const[x,y,z,w]of f.hp)for(let i=0;i<2;i++)if(Math.random()<dt*26){const a=w+Math.sin(f.pour*26+i*.5)*1.2+(Math.random()-.5)*.3,v=4+Math.random()*7;this.h.mist(x+Math.sin(a)*.2,y,z+Math.cos(a)*.2,Math.sin(a)*v,1.8+Math.random(),Math.cos(a)*v)}}
  shut(){for(const k in this.R)this.h.scrap(this.R[k]);this.R={};const F=this.h.farm();for(const f of F.F)if(f.hd){this.h.bin(f.hd);f.hd=null}}
  /* ── the animals: js/ranch.js asks once a second, before its own clocks. Times that lie back are made up for ── */
  ranch(R,n,{FED,MILKT,EGGT,LITRES}){const up=k=>{const t=R.fed[k==='hay'?'cow':'hen'];if(t>n||R[k]<=0)return;const a=Math.min(R[k],Math.ceil((n-t+1)/FED),Math.ceil(LONG/FED));R[k]-=a;R.fed[k==='hay'?'cow':'hen']=Math.min(t+a*FED,n+FED);if(!R[k])this.h.toast(k==='hay'?'ئالیک نەما':'دان نەما','لە «کارەکانم»، بەشی ئامێر، بیکڕە')};
    if(this.has('feed')){up('hay');up('grain');if(R.dry<n+FED/4)R.dry=n+FED}
    if(this.has('milk')){const e=Math.min(n,R.fed.cow,R.dry);R.tank=R.tank||0;for(let i=0;i<R.cow;i++){const t=R.milk[i]||(R.milk[i]=n-MILKT),k=Math.floor((e-t)/MILKT+1e-6),a=Math.min(k,Math.floor((TANK-R.tank)/LITRES));if(a>0){R.tank+=a*LITRES;R.milk[i]=a<k?e-MILKT:t+a*MILKT}}}
    if(this.has('eggs')){const e=Math.min(n,R.fed.hen);R.box=R.box||0;const k=Math.floor((e-R.egg)/EGGT*R.hen*(R.lamp?1.35:1)*.5);if(k>=Math.max(2,R.hen/2)&&R.box<BOX){R.box=Math.min(BOX,R.box+k);R.egg=e}}}
}

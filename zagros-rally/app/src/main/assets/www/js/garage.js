// The own workshop: old, broken cars are bought cheaply, their engine, body, wheels and paint are put right one after the other, and they are sold, or kept. Kept in S.work.
// h: what main.js lends (see GAR there).
import {clamp} from './gfx.js';
const fa=n=>String(Math.round(n)).replace(/\d/g,d=>'٠١٢٣٤٥٦٧٨٩'[d]),hyp=Math.hypot,rnd=(a,b)=>a+Math.random()*(b-a),pick=a=>a[Math.random()*a.length|0];
export const RENT=1800;
/* worth of a car in perfect order */
const VAL={old:950,hatch:1150,sedan:1450,ute:1700,pick:1850,jeep:2300,coupe:2900,suv:3200},NM={old:'سەیارەی کۆن',hatch:'هاچباک',sedan:'سیدان',ute:'پیکابی بچووک',pick:'پیکاب',jeep:'جێپ',coupe:'کوپێ',suv:'چوارتایە'};
const COLS=[['سپی','#e9ecef'],['ڕەش','#16181d'],['سوور','#b3141f'],['شین','#0b4fb3'],['سەوز','#0c6a43'],['زەرد','#e0a200'],['زیوی','#a9afb5'],['قاوەیی','#5a3a26']],DULL=['#8c8a80','#6f5a4a','#5f6a70','#7a4438','#59694f','#a39a84'];
/* [name, what its parts cost of the worth, how much of the worth it is, words while working] */
const JOB={en:['مەکینەکە',.07,.3,'مەکینەکە چاک دەکەیتەوە'],bo:['لاشەکە',.05,.25,'لاشەکە ڕێک دەکەیتەوە'],wh:['تایەکان',.06,.12,'تایەکان دەگۆڕیت']};
export class Garage{
  constructor(h){this.h=h;this.car=null;this.pt=-1;this.near=0}
  get R(){const S=this.h.S;return S.work=S.work||{}}
  offers(){const R=this.R,n=Date.now();if(!R.q||n>(R.qt||0)){const K=Object.keys(VAL);R.q=[];for(let i=0;i<3;i++){const k=K.splice(Math.random()*K.length|0,1)[0];R.q.push([k,Math.round(VAL[k]*rnd(.27,.4)/10)*10,pick(DULL),Math.random()*1e6|0])}R.qt=n+8*60e3}return R.q}
  /* what it is worth now */
  worth(c=this.R.c){let v=.36;for(const k in JOB)v+=JOB[k][2]*(c[k]||0);if(c.pa)v+=.1;return Math.round(VAL[c.k]*v*(c.pa?1.02:1)/10)*10}
  /* ── the car in the workshop ── */
  show(){const c=this.R.c,k=c?[c.k,c.col,c.bo?1:0,c.wh?1:0].join():'';if(k===this.sig)return;this.sig=k;if(this.car){this.h.unmake(this.car,this.solid);this.car=null}if(!c)return;const[x,z]=this.h.w(.5,.7),Y=this.h.y();const a=this.car=this.h.make(c.k,c.col,x,Y+.08,z,this.h.yaw()+Math.PI);this.solid=a.solid;if(!c.bo){/* dents, the same ones every time */let s=c.sd;const r=()=>(s=(s*16807+11)%2147483647)/2147483647,[W,L]=a.size;for(let i=0;i<5;i++){const e=r()<.5?-1:1,q=r()<.5;this.h.dent(a,q?{x:e*W,y:.55+r()*.3,z:(r()*2-1)*L*.7}:{x:(r()*2-1)*W*.7,y:.6,z:e*L},q?{x:-e,y:0,z:0}:{x:0,y:0,z:-e},.12+r()*.14,.45+r()*.3)}a.u.uHurt.value=.55}if(!c.wh)a.o.position.y-=.05}
  list(){const R=this.R,ku=this.h.ku;if(!R.have)return[['work','وەرشەیەکی سەیارە','سەیارەی کۆن بکڕە، چاکی بکەرەوە و بە قازانج بیفرۆشە',[['v:have','بیکڕە · '+ku(RENT)]],2]];const c=R.c;return[['work','وەرشەکەم',c?NM[c.k]+' · نرخی ئێستا '+ku(this.worth())+' · '+(this.left(c).length?'ماوە: '+this.left(c).join('، '):'ئامادەیە بۆ فرۆشتن'):'وەرشەکە بەتاڵە'+(R.n?' · '+fa(R.n)+' سەیارەت فرۆشتووە':''),c?[]:this.offers().map((q,i)=>['v:buy'+i,NM[q[0]]+'ی شکاو · '+ku(q[1])]),2]]}
  left(c){return[...Object.keys(JOB).filter(k=>!c[k]).map(k=>JOB[k][0]),...(c.pa?[]:['بۆیە'])]}
  do(k){const h=this.h,R=this.R,ku=h.ku,c=R.c;k=k.slice(2);
    if(k==='have'){if(R.have||!h.pay(RENT))return h.sfx('no');R.have=1;h.sfx('buy');h.toast('وەرشەکە هی خۆتە!','سەیارەیەکی کۆن هەڵبژێرە');h.save()}
    else if(k.startsWith('buy')){const q=this.offers()[+k[3]];if(!R.have||c||!q||!h.pay(q[1]))return h.sfx('no');R.c={k:q[0],col:q[2],sd:q[3]+1,by:q[1]};R.q.splice(+k[3],1);h.sfx('buy');h.toast(NM[q[0]]+' کڕدرا','هێنرایە وەرشەکەت. مەکینە، لاشە، تایە و بۆیەی پێویستە');h.save()}
    else if(!c)return;
    else if(k==='paint'){this.pt=0;h.sfx('tap')}
    else if(k==='next'){this.pt=(this.pt+1)%COLS.length;h.sfx('tap')}
    else if(k==='spray'){const p=Math.round(VAL[c.k]*.05/5)*5;if(!h.pay(p))return h.sfx('no');const q=COLS[this.pt];this.pt=-1;h.hands('بۆیەی دەکەیت',4,()=>{c.col=q[1];c.pa=1;h.sfx('check');h.toast('بۆیەی '+q[0]+' کرا','نرخی ئێستا '+ku(this.worth()));h.save()})}
    else if(JOB[k]&&!c[k]){const J=JOB[k];if(!h.pay(Math.round(VAL[c.k]*J[1]/5)*5))return h.sfx('no');const f=n=>h.fine(J[0]+(n?' توند بکە':' ڕێک بخە'),n,v=>h.hands(J[3],2.6,()=>{c.t_=(c.t_||0)+v/2;if(!n)return f(1);c[k]=clamp(.55+.5*c.t_,.55,1);delete c.t_;h.sfx('check');h.toast(J[0]+' چاک بووەوە · '+fa(c[k]*100)+'٪','نرخی ئێستا '+ku(this.worth()));h.count('fix',1);h.save()}));delete c.t_;f(0)}
    else if(k==='sell'){const v=Math.round(this.worth()*(c.of||(c.of=rnd(.95,1.1)))/10)*10,g=v-c.by;R.c=null;R.n=(R.n||0)+1;h.earn(v);h.sfx('coin');h.count('cars',1);h.toast(NM[c.k]+' فرۆشرا','+'+ku(v)+(g>0?' · '+ku(g)+' زیاتر لە نرخی کڕین':''));h.save()}
    else if(k==='keep'){h.keep(c.k,c.col);R.c=null;h.sfx('check');h.toast('سەیارەکە هی خۆتە','لە گەراجەکە دەیبینیت');h.save()}}
  box(me){const R=this.R,ku=this.h.ku,c=R.c;if(!R.have)return['وەرشە بۆ فرۆشتن',[['v:have','بیکڕە · '+ku(RENT)]]];if(!me.foot)return['وەرشەکەم · دابەزە',[]];
    if(!c)return['سەیارەیەکی کۆن بکڕە',this.offers().map((q,i)=>['v:buy'+i,NM[q[0]]+' · '+ku(q[1])])];if(this.pt>=0)return['ڕەنگ: '+COLS[this.pt][0],[['v:next','ڕەنگێکی تر'],['v:spray','بۆیەی بکە · '+ku(VAL[c.k]*.05)]]];
    const L=Object.keys(JOB).filter(k=>!c[k]).map(k=>['v:'+k,JOB[k][0]+' · '+ku(Math.round(VAL[c.k]*JOB[k][1]/5)*5)]);if(!c.pa)L.push(['v:paint','بۆیە']);if(L.length<3)L.push(['v:sell','بیفرۆشە · '+ku(this.worth()*(c.of||1))]);if(!L.some(q=>JOB[q[0].slice(2)])&&c.pa)L.push(['v:keep','بۆ خۆم']);return[NM[c.k]+' · نرخ '+ku(this.worth()),L]}
  update(dt,me){const[x,z]=this.h.w(0,0),d=hyp(me.x-x,me.z-z);if(d<120)this.show();else if(this.car){this.h.unmake(this.car,this.solid);this.car=null;this.sig=null}if(d>(me.foot?6.5:13)||me.fly||this.h.busy()){if(d>9)this.pt=-1;return null}return this.box(me)}
}

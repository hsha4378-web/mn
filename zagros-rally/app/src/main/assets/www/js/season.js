// The year of Sirwan: four seasons of three days each. They colour grass and trees, decide how often it rains or snows, how fast the fields grow, and how hot or cold it is.
// Kept in S.sea. h: what main.js lends (see SEA there).
import {T,THEMES,clamp} from './gfx.js';
import {SKY} from './words.js';
import {GO} from './farm.js';
export const LONG=3,SEASON=['بەهار','هاوین','پاییز','زستان'];
const fa=n=>String(Math.round(n)).replace(/\d/g,d=>'٠١٢٣٤٥٦٧٨٩'[d]),pick=a=>a[Math.random()*a.length|0],C=h=>new T.Color(h);
/* grass in two shades, leaves, how green; how often it rains, how often it snows; growth of the fields; degrees in the morning, at noon, in the evening, at night */
const Y=[{ga:'#47642a',gb:'#7f8f42',leaf:'#46702c',gr:.66,rain:.22,snow:0,grow:1.3,deg:[13,23,18,9]},{ga:'#6f6a35',gb:'#a48f56',leaf:'#4a6829',gr:.45,rain:.01,snow:0,grow:1,deg:[28,43,36,27]},{ga:'#73683a',gb:'#a28247',leaf:'#a06a26',gr:.42,rain:.2,snow:0,grow:.85,deg:[12,22,16,9]},{ga:'#676a49',gb:'#857d5c',leaf:'#6e6638',gr:.3,rain:.2,snow:.26,grow:.55,deg:[1,8,3,-3]}];
const DRY=2.6*60;
export class Season{
  constructor(h){this.h=h;this.k=-1;this.t=0;this.dry=0;this.base=[0,1].map(i=>({...THEMES[i]}))}
  get R(){const S=this.h.S;return S.sea=S.sea||{d:0}}
  get s(){return(this.R.d/LONG|0)%4}
  get y(){return Y[this.s]}
  deg(){const h=this.h,d=this.y.deg[h.ph()];return Math.round(h.snow()>.5?Math.min(-1,d-6):h.wet()>.6?d-5:d)}
  /* the colours of the themes are changed in place, so that everything that reads them follows */
  apply(paint){if(this.k===this.s)return;this.k=this.s;const y=this.y;for(let i=0;i<2;i++){const t=THEMES[i],m=i?0:.35,b=this.base[i];for(const k of['ga','gb','leaf'])t[k]=C(y[k]).lerp(b[k],this.s?m*.5:1);t.gr=this.s?y.gr*(i?1:.7):b.gr}for(const i of[2,3,5])THEMES[i].leaf=C(y.leaf).multiplyScalar(i===3?.9:.75);if(paint)this.h.paint()}
  /* a new day */
  day(){const s=this.s;this.R.d++;this.apply(1);if(s!==this.s)this.h.toast(SEASON[this.s]+' هات',['هەموو شتێک سەوز دەبێت','گەرمایە، ئاوت لەبیر نەچێت','گەڵاکان دەوەرن','ئاگات لە جادەی خلیسک بێت'][this.s]);this.h.save()}
  turn(){this.R.d=(this.R.d/LONG|0)*LONG+LONG;this.apply(1);this.h.save();this.h.toast(SEASON[this.s],'')}
  do(k){if(k==='w:turn')this.turn()}
  /* what the next part of the day looks like: a theme */
  next(ph,high){if(ph===3)return Math.random()<this.y.rain*1.4?5:2;const r=Math.random(),y=this.y;return r<y.snow&&high?4:r<y.snow+y.rain?3:[1,1,0][ph]}
  /* what people in the street say about it */
  talk(){const f=this.h.feast&&this.h.feast();if(f)return f;if(Math.random()<.45)return null;const h=this.h,d=this.deg();return h.dark()?SKY.cut:h.snow()>.5?SKY.snow:h.wet()>.6?SKY.rain:d>=36?SKY.heat:this.s===2?SKY.fall:null}
  row(){return[['','کەشوهەوا',SEASON[this.s]+'، ڕۆژی '+fa(this.R.d%LONG+1)+' لە '+fa(LONG)+' · '+(this.deg()<0?'−':'')+fa(Math.abs(this.deg()))+' پلە'+(this.y.grow!==1?' · کێڵگەکان '+(this.y.grow>1?'خێراتر':'هێواشتر')+' گەورە دەبن':''),[['w:turn','وەرزی دواتر']],2]]}
  drink(){this.dry=0;this.said=0}
  update(dt,me){this.apply(0);const h=this.h;
    /* thirst: only on foot in the heat */if(me.foot&&!h.inside()&&!h.dead()&&this.deg()>=36&&h.wet()<.3){this.dry+=dt*(me.v>3?2:1);if(this.dry>DRY){if(!this.said){this.said=1;h.toast('تینووتە','چا یان ساردییەک بخۆرەوە، یان بڕۆ ماڵەوە')}if(h.hp()>.45)h.hurt(dt*.004)}}else if(this.dry>0)this.dry=Math.max(0,this.dry-dt*.5);if(this.dry<DRY*.6)this.said=0;
    if((this.t+=dt)<1)return;const s=this.t*1000;this.t=0;const g=this.y.grow-1,rain=h.wet()>.7&&h.snow()<.5;let n=0;for(const f of h.farm().F||[]){const o=f.o;if(o.st===GO.GROW||o.st===GO.GROW2)o.t-=g*s;else if(rain&&f.own&&(o.st===GO.DRY||o.st===GO.THIRST)){f.pour=0;o.t=Date.now();f.step(o.st===GO.DRY?GO.GROW:GO.GROW2);f.wet=1;n++}}if(n){h.toast('باران کێڵگەکەتی ئاودا','ئەمجارە بەخۆڕایی بوو');h.save()}}
}

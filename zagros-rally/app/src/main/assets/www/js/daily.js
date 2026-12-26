// Life at home: the light goes out in the whole town now and then, water comes in the morning only and is kept in a tank on the roof, and things break and have to be mended.
// Kept in S.daily. h: what main.js lends (see DLY there).
import {clamp} from './gfx.js';
const fa=n=>String(Math.round(n)).replace(/\d/g,d=>'٠١٢٣٤٥٦٧٨٩'[d]),rnd=(a,b)=>a+Math.random()*(b-a),pick=a=>a[Math.random()*a.length|0];
export const GEN=600,TANKER=30,WORKER=40;
const BAD={pipe:['بۆرییەکی ئاو تەقیوە','تانکییەکە زوو بەتاڵ دەبێت'],fuse:['فیوزی کارەبا سووتاوە','ماڵەکەت بێ کارەبایە'],roof:['بان دڵۆپ دەکات','پێویستە پینەی بکەیت']};
export class Daily{
  constructor(h){this.h=h;this.cut=0;this.nx=rnd(420,700);this.bx=rnd(500,800);this.k=0}
  get R(){const S=this.h.S,R=S.daily=S.daily||{};if(R.tank===undefined)R.tank=80;return R}
  /* no light in the town / at home */
  get out(){return this.cut>0}
  get home(){const R=this.R;return R.bad==='fuse'||this.out&&!R.gen}
  row(){if(!this.h.house())return[];const h=this.h,R=this.R,ku=h.ku,b=BAD[R.bad];return[['house',b?b[0]:'ئاو و کارەبای ماڵەوە',(b?b[1]+' · ':'')+'ئاوی تانکی '+fa(R.tank)+'٪ · '+(R.bad==='fuse'?'کارەبا نییە':this.out?(R.gen?'مۆلیدەکەت کار دەکات':'کارەبا بڕاوە'):'کارەبا هەیە'),[...(b?[['e:man','وەستا بنێرە · '+ku(WORKER)]]:[]),...(R.tank<70?[['e:water','تەنکەری ئاو · '+ku(TANKER)]]:[]),...(R.gen?[]:[['e:gen','مۆلیدە · '+ku(GEN)]])],2]]}
  do(k){const h=this.h,R=this.R;k=k.slice(2);const mend=()=>{const b=BAD[R.bad];R.bad=null;this.bx=rnd(700,1200);h.sfx('check');h.toast('چاک کرایەوە',b?b[0]:'');h.save()};
    if(k==='man'){if(!R.bad||!h.pay(WORKER))return h.sfx('no');mend()}else if(k==='self'){if(R.bad)h.hands('خۆت چاکی دەکەیتەوە',5,()=>{if(R.bad){mend();h.xp()}})}
    else if(k==='water'){if(!h.pay(TANKER))return h.sfx('no');R.tank=100;h.sfx('buy');h.toast('تانکییەکە پڕ کرا','');h.save()}
    else if(k==='gen'){if(R.gen||!h.pay(GEN))return h.sfx('no');R.gen=1;h.sfx('buy');h.toast('مۆلیدەت کڕی','کە کارەبا بڕا، ماڵ و دوکانەکەت ڕووناک دەمێننەوە');h.save()}}
  use(n){this.R.tank=Math.max(0,this.R.tank-n)}
  /* the spot at home where it is broken */
  at(){const b=BAD[this.R.bad];return b?[b[0],[['e:self','خۆت چاکی بکە'],['e:man','وەستا · '+this.h.ku(WORKER)]]]:['ئاوی تانکی: '+fa(this.R.tank)+'٪',this.R.tank<70?[['e:water','تەنکەری ئاو · '+this.h.ku(TANKER)]]:[]]}
  update(dt){const R=this.R,h=this.h;this.k=clamp(this.k+(this.out?dt:-dt)*2,0,1);
    if(this.cut>0){if((this.cut-=dt)<=0){this.cut=0;this.nx=rnd(420,800);h.sfx('switch');h.toast('کارەبا هاتەوە','')}}else if((this.nx-=dt)<0){this.cut=rnd(70,130);h.sfx('switch');h.toast('کارەبا بڕا',R.gen?'مۆلیدەکەت خۆی داگیرسا':'')}
    /* water and faults belong to a house */if(!h.house())return;if(h.ph()===0&&R.bad!=='pipe')R.tank=Math.min(100,R.tank+dt*.35);else{const t=R.tank;R.tank=Math.max(0,t-dt*(R.bad==='pipe'?.3:.04));if(t>=15&&R.tank<15)h.toast('ئاوی ماڵەوە کەمە','بەیانی دێتەوە، یان تەنکەرێک بکڕە')}
    if(!R.bad&&(this.bx-=dt*(h.wet()>.6?2:1))<0){R.bad=h.wet()>.6?'roof':pick(['pipe','fuse']);h.sfx('horn',.2);h.toast('لە ماڵەوە: '+BAD[R.bad][0],BAD[R.bad][1]);h.save()}}
}

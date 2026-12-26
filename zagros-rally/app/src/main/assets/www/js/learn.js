// The first minute of a new player: six small steps, one line at a time, and the button in question glows. h: what main.js lends.
const STEP=[['bg','پەنجەت لەسەر «گاز» ڕابگرە و کەمێک بڕۆ'],['bb','ئێستا بە «وەستان» بوەستە'],['ex','دەست لە «دابەزە» بدە'],['','پەنجەت لە لای چەپی شاشە ڕابکێشە و بڕۆ'],['fe','بگەڕێوە لای ئۆتۆمبێلەکەت و «سوار ببە»'],['mo','دەست لە ≡ بدە و «کارەکانم» بکەرەوە: پارە لەوێیە']];
export const PRIZE=100;
export class Learn{
  constructor(h){this.h=h;this.i=-1;this.d=0;this.el=h.el;this.el.querySelector('button').onclick=()=>this.end(false)}
  get on(){return this.i>=0}
  /* only for somebody who has hardly driven yet */
  auto(){const S=this.h.S;if(this.on)return true;if(S.lrn||S.odo>1500||this.h.fly()||this.h.game())return false;this.begin();return true}
  begin(){this.go(this.h.foot()?3:0)}
  go(i){this.glow(false);this.i=i;this.d=0;this.L=null;const q=STEP[i];this.el.hidden=false;this.el.querySelector('p').textContent=q[1];this.el.querySelector('small').textContent=this.h.ku(i+1)+' / '+this.h.ku(STEP.length);this.glow(true)}
  glow(v){const q=STEP[this.i];document.querySelectorAll('.lrn').forEach(e=>e.classList.remove('lrn'));if(v&&q&&q[0]){const e=document.getElementById(q[0]);if(e)e.classList.add('lrn')}}
  next(){this.h.sfx('check');this.i+1<STEP.length?this.go(this.i+1):this.end(true)}
  /* the list of jobs has been opened */
  jobs(){if(this.i===5)this.next()}
  end(done){if(!this.on)return;this.glow(false);this.i=-1;this.el.hidden=true;const S=this.h.S,first=!S.lrn;S.lrn=done?2:S.lrn||1;if(done){if(first||S.lrp!==1){if(!S.lrp){S.lrp=1;this.h.pay(PRIZE);this.h.toast('ئافەرین! فێربوویت','+'+this.h.ku(PRIZE)+' کۆین')}else this.h.toast('ئافەرین!','')}else this.h.toast('ئافەرین!','')}this.h.save()}
  step(){if(!this.on)return;const h=this.h,g=h.game()===2;/* not over the news of a round */if(this.el.hidden!==g){this.el.hidden=g;this.glow(!g)}if(g)return;const P=h.pos(),f=h.foot(),v=h.v(),L=this.L;this.L={x:P.x,z:P.z};if(L){const d=Math.hypot(P.x-L.x,P.z-L.z);if(d<5)this.d+=d}
    const i=this.i;if(i===0?!f&&this.d>35:i===1?!f&&v<.6:i===2?f:i===3?f&&this.d>10:i===4?!f:false)this.next();else if(i<2&&f)this.go(3)}
}

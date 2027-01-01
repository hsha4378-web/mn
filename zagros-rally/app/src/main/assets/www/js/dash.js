// What the driver holds: a steering wheel under the left thumb, two pedals, the gear lever, lamps, signals and the horn.
import {clamp} from './gfx.js';
const $=i=>document.getElementById(i);
/* the wheel on the screen goes this far to each side, radians */
export const TURN=2.55;
const GEARS=['P','R','N','D'],NAMES={P:'وەستاو',R:'دواوە',N:'بەتاڵ',D:'پێشەوە'};
export class Dash{
  /* o = {inp: the pressed keys, on(what, value): something was switched} */
  constructor(o){this.inp=o.inp;this.on=o.on;this.a=0;this.w=0;this.held=false;this.g='D';this.sig=0;this.arm=0;this.lamp=0;this.own=new Map();this.lit=false;this.t=0;this.wheel();this.pedals();this.lever();
    for(const[i,v]of[['il',-1],['ih',2],['ir',1]])$(i).addEventListener('pointerdown',e=>{/* works with another finger on the wheel or the pedal */e.preventDefault();this.sig=this.sig===v?0:v;this.arm=0;this.t=0;this.on('sig',this.sig)});
    $('lt').addEventListener('click',()=>this.on('lamp'))}
  /* ── the wheel: turned round its middle; its hub is the horn ── */
  wheel(){const e=$('wh');let id=null,px=0,py=0,hub=false;const at=ev=>{const r=e.getBoundingClientRect();return[ev.clientX-r.left-r.width/2,ev.clientY-r.top-r.height/2,r.width/2]};
    const grab=()=>{this.held=true;const s=Math.abs(this.w)**(1/1.12)*TURN;this.a=this.w<0?-s:s;e.classList.add('on')},horn=v=>{e.classList.toggle('hn',v);this.on('horn',v)};
    e.addEventListener('pointerdown',ev=>{ev.preventDefault();if(id!==null)return;id=ev.pointerId;try{e.setPointerCapture(id)}catch(q){}const[x,y,R]=at(ev);px=x;py=y;hub=Math.hypot(x,y)<R*.36;hub?horn(true):grab()});
    e.addEventListener('pointermove',ev=>{if(ev.pointerId!==id)return;const[x,y,R]=at(ev);if(hub){if(Math.hypot(x-px,y-py)<R*.2)return;hub=false;horn(false);grab();px=x;py=y;return}
      /* close to the middle a small movement would be a big angle: there it counts by its length */const m=R*.42,l=Math.hypot(px,py),c=px*y-py*x,d=px*x+py*y;this.a=clamp(this.a+(l>m?Math.atan2(c,d):clamp(c/(m*m),-.6,.6)),-TURN,TURN);px=x;py=y});
    const up=ev=>{if(ev.pointerId!==id)return;id=null;if(hub)horn(false);hub=false;this.held=false;e.classList.remove('on')};for(const n of['pointerup','pointercancel','lostpointercapture'])e.addEventListener(n,up);
    this.drop=()=>{if(hub)horn(false);id=null;hub=false;this.held=false;e.classList.remove('on')}}
  /* how far the wheel is turned by the thumb, −1…1 */
  get turn(){const k=this.a/TURN;return Math.sign(k)*Math.abs(k)**1.12}
  /* ── pedals: the thumb may slide from one to the other ── */
  pedals(){const L=[['bb','b'],['bg','g']].map(([i,k])=>({e:$(i),k}));const show=()=>{for(const p of L){let on=0;for(const k of this.own.values())if(k===p.k)on=1;if(on||p.on)this.inp[p.k]=on;if(p.on!==on){p.on=on;p.e.classList.toggle('on',!!on)}}};this.show=show;
    for(const p of L){p.e.addEventListener('pointerdown',ev=>{ev.preventDefault();try{p.e.setPointerCapture(ev.pointerId)}catch(q){}this.own.set(ev.pointerId,p.k);show()});
      p.e.addEventListener('pointermove',ev=>{const k=this.own.get(ev.pointerId);if(!k)return;/* it stays with its pedal as long as it is on it: with the round buttons one stands above the other, and a thumb on the lower one must not count for both */const on=(q,m,t)=>{const r=q.e.getBoundingClientRect();return ev.clientX>r.left-m&&ev.clientX<r.right+m&&ev.clientY>r.top-t&&ev.clientY<r.bottom+t};if(on(L.find(q=>q.k===k),6,8))return;const q=L.find(q=>q.k!==k&&on(q,4,30));if(q){this.own.set(ev.pointerId,q.k);show()}});
      }/* only the finger itself lets go of the pedal, wherever it is lifted: a capture that the browser takes away meant a pedal that came up by itself */for(const n of['pointerup','pointercancel'])addEventListener(n,ev=>{if(this.own.delete(ev.pointerId))show()},true)}
  /* ── the lever: tap a letter or pull the knob ── */
  lever(){const e=$('gl');let id=null;const at=ev=>{const r=e.getBoundingClientRect();this.shift(GEARS[clamp(Math.floor((ev.clientY-r.top)/r.height*4),0,3)])};
    e.addEventListener('pointerdown',ev=>{ev.preventDefault();id=ev.pointerId;try{e.setPointerCapture(id)}catch(q){}at(ev)});e.addEventListener('pointermove',ev=>{if(ev.pointerId===id)at(ev)});for(const n of['pointerup','pointercancel','lostpointercapture'])e.addEventListener(n,ev=>{if(ev.pointerId===id)id=null})}
  shift(g,quiet){if(g===this.g)return;this.g=g;$('gl').dataset.g=g;$('gn').textContent=NAMES[g];if(!quiet)this.on('gear',g)}
  /* draw the eye to the lever */
  hint(){const e=$('gl');e.classList.remove('hi');void e.offsetWidth;e.classList.add('hi')}
  /* let go of everything */
  free(){this.drop();this.own.clear();this.show();this.a=0}
  setLamp(v){this.lamp=v;const e=$('lt');e.classList.toggle('lo',v===1);e.classList.toggle('hi',v===2)}
  reset(){this.sig=0;this.arm=0;this.w=0;this.a=0;this.shift('D',true)}
  /* w = where the wheels of the car are turned to, −1…1. Signals go out by themselves after the bend, as in a car */
  update(dt,w){this.w=w;if(this.sig===1||this.sig===-1){const s=w*this.sig;if(s>.32)this.arm=1;else if(this.arm&&s<.07){this.sig=0;this.arm=0}}
    const k=this.sig?((this.t+=dt)%.72<.4?1:0):0;if(k!==this.k){this.k=k;if(this.sig)this.on('tick',k)}const b=k*this.sig;if(this.b!==b){this.b=b;$('il').classList.toggle('on',b===-1||b===2);$('ir').classList.toggle('on',b===1||b===2);$('ih').classList.toggle('on',b===2)}
    const a=(this.held?this.a:Math.sign(w)*Math.abs(w)**(1/1.12)*TURN)*57.2958;if(this.ra===undefined||Math.abs(a-this.ra)>.25){this.ra=a;$('whg').setAttribute('transform',`rotate(${a.toFixed(1)})`)}}
  /* which lamps are lit now: −1 left, 1 right, 2 both */
  get blink(){return this.k?this.sig:0}
}

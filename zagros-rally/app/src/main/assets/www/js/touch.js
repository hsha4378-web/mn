// The buttons on foot: where they are and how big (moved by the player, kept in S.lay), and turning the view by turning the phone.
import {clamp} from './gfx.js';
const $=i=>document.getElementById(i),IDS=['fa','fa2','fz','fj','fc','fp','fl','fr','fs','fb','sl','fe','st'];
/* [x, y] = middle in parts of the screen, k = size */
export class Layout{
  constructor(h){this.h=h;this.e=document.createElement('style');document.head.append(this.e);this.sel=null;const E=$('edit');let id=null,dx=0,dy=0;
    E.addEventListener('pointerdown',e=>{if(e.target.closest('button'))return;e.preventDefault();let b=null,bd=1e9;for(const i of IDS){const r=$(i).getBoundingClientRect();if(!r.width)continue;const x=r.x+r.width/2,y=r.y+r.height/2,q=Math.hypot(Math.max(0,Math.abs(e.clientX-x)-r.width/2),Math.max(0,Math.abs(e.clientY-y)-r.height/2)),d=q*100+Math.hypot(e.clientX-x,e.clientY-y);if(q<14&&d<bd){bd=d;b=i;dx=e.clientX-x;dy=e.clientY-y}}this.pick(b);if(b){id=e.pointerId;E.setPointerCapture(id)}});
    E.addEventListener('pointermove',e=>{if(e.pointerId!==id||!this.sel)return;const o=this.at(this.sel);this.h.S.lay[this.sel]=[+clamp((e.clientX-dx)/innerWidth,.03,.97).toFixed(4),+clamp((e.clientY-dy)/innerHeight,.05,.95).toFixed(4),o[2]];this.apply()});
    for(const n of['pointerup','pointercancel'])E.addEventListener(n,()=>id=null);
    $('ed+').onclick=()=>this.size(.1);$('ed-').onclick=()=>this.size(-.1);$('ed0').onclick=()=>{this.h.S.lay={};this.apply()};$('edx').onclick=()=>this.close();this.apply()}
  at(i){const L=this.h.S.lay=this.h.S.lay||{};if(L[i])return L[i];const r=$(i).getBoundingClientRect();return[(r.x+r.width/2)/innerWidth,(r.y+r.height/2)/innerHeight,1]}
  size(d){if(!this.sel)return;const o=this.at(this.sel);this.h.S.lay[this.sel]=[o[0],o[1],+clamp(o[2]+d,.6,1.8).toFixed(2)];this.apply()}
  pick(b){if(this.sel)$(this.sel).classList.remove('sel');this.sel=b;if(b)$(b).classList.add('sel');$('edn').textContent=b?'':'دوگمەیەک هەڵبژێرە و ڕایبکێشە'}
  apply(){const L=this.h.S.lay||{};this.e.textContent=IDS.filter(i=>L[i]).map(i=>`.foot #${i}{left:${L[i][0]*100}%!important;top:${L[i][1]*100}%!important;right:auto!important;bottom:auto!important;transform:translate(-50%,-50%) scale(${L[i][2]})!important}`).join('')}
  open(){this.was=document.body.classList.contains('foot');document.body.classList.add('foot','edit');$('edit').hidden=false;this.pick(null)}
  close(){this.pick(null);document.body.classList.remove('edit');if(!this.was)document.body.classList.remove('foot');$('edit').hidden=true;this.h.done()}
}
/* turning the phone turns the view: the change of its attitude between two readings, about the upright and the level line of the screen */
export class Gyro{
  constructor(){this.q=null;this.u=this.r=0;this.on=false;addEventListener('deviceorientation',e=>this.read(e))}
  read(e){if(!this.on||e.alpha==null){this.q=null;return}const k=Math.PI/360,a=e.alpha*k,b=e.beta*k,g=e.gamma*k,ca=Math.cos(a),sa=Math.sin(a),cb=Math.cos(b),sb=Math.sin(b),cg=Math.cos(g),sg=Math.sin(g),
      q=[ca*sb*cg-sa*cb*sg,ca*cb*sg+sa*sb*cg,sa*cb*cg+ca*sb*sg,ca*cb*cg-sa*sb*sg],p=this.q;this.q=q;if(!p)return;
    /* p⁻¹·q: the turn in the phone's own axes */const x=p[3]*q[0]-p[0]*q[3]-p[1]*q[2]+p[2]*q[1],y=p[3]*q[1]-p[1]*q[3]-p[2]*q[0]+p[0]*q[2],w=p[3]*q[3]+p[0]*q[0]+p[1]*q[1]+p[2]*q[2],s=w<0?-2:2,X=x*s,Y=y*s;if(Math.hypot(X,Y)>.6)return;
    const A=((screen.orientation?screen.orientation.angle:window.orientation||0)+360)%360,[up,rt]=A===90?[X,-Y]:A===270?[-X,Y]:A===180?[-Y,-X]:[Y,X];this.u+=up;this.r+=rt}
  /* what is still to be turned, spread over a few pictures so that it does not jerk: [left, up] */
  take(dt){const k=1-Math.exp(-dt*28),u=this.u*k,r=this.r*k;this.u-=u;this.r-=r;return[u,r]}
}

// The buttons on foot: where they are and how big (moved by the player, kept in S.lay).
import {clamp} from './gfx.js';
const $=i=>document.getElementById(i),IDS=['fa','fa2','fj','fr','fe','st'];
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

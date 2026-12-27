/* What the owner of the game decides about a player (the coin app, src/coins): players/<uid> {mail, name, coins, ver}, written by the game of the player and read only by the owner;
   control/<uid> {ban, mute: until when, why, t}, written only by the owner and read by that player. h: what main.js lends. What was read last also holds while there is no internet. */
import {txt} from './city.js';
export const EVER=4102444800000;
const K='zr-ctl',LOOK=12e4,TELL=27e4,fa=n=>String(n).replace(/\d/g,d=>'٠١٢٣٤٥٦٧٨٩'[d]),two=n=>String(n).padStart(2,'0'),num=v=>Number.isFinite(+v)?+v:0;
export const until=t=>{if(t>=EVER)return'بۆ هەمیشە';const d=new Date(t);return'تا '+fa(d.getDate()+'/'+(d.getMonth()+1)+'/'+d.getFullYear())+' کاتژمێر '+fa(two(d.getHours())+':'+two(d.getMinutes()))};
export class Guard{
  constructor(h){this.h=h;this.lt=this.tt=0;this.off=0;this.m=false;this.b=0;try{this.c=JSON.parse(localStorage.getItem(K))}catch(e){}if(!this.c||typeof this.c!=='object')this.c={}}
  get mine(){const s=this.h.cloud.s;return!!s&&!!s.uid&&this.c.id===s.uid}
  get ban(){return this.mine&&num(this.c.ban)>this.h.cloud.now()?num(this.c.ban):0}
  get mute(){return this.mine&&num(this.c.mute)>this.h.cloud.now()?num(this.c.mute):0}
  /* shows what holds now */
  apply(){const b=this.ban,m=this.mute;if(!!m!==this.m){this.m=!!m;this.h.muted(m)}if(b!==this.b){this.b=b;this.h.banned(b,txt(this.c.why,80))}}
  async look(){const C=this.h.cloud,id=await C.id(),q=await C.read('control/'+id);this.c={id,ban:q?num(q.ban):0,mute:q?num(q.mute):0,why:q?String(q.why||''):''};try{localStorage.setItem(K,JSON.stringify(this.c))}catch(e){}this.apply()}
  async tell(){const C=this.h.cloud,id=await C.id();this.tt=Date.now();await C.set('players/'+id,{mail:C.mail,name:this.h.name(),coins:Math.max(0,Math.min(1e12,Math.floor(num(this.h.coins())))),ver:this.h.ver})}
  /* called every few seconds; now: at once */
  async update(now){this.apply();const t=Date.now(),C=this.h.cloud;if(!C.mail||document.hidden||this.busy||!now&&t<this.off||!now&&t-this.lt<(this.b?6e4:LOOK))return;this.busy=1;this.lt=t;
    try{await this.h.collect();await this.look();if(now||t-this.tt>TELL||this.dirty){this.dirty=0;await this.tell()}}catch(e){/* the rules in the data base are still the old ones */if(e.cloud==='deny')this.off=t+9e5}this.busy=0}
}

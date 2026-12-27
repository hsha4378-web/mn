/* Friends: two players who have met in a room add each other, see later who is playing, go to him or call him. Over Firestore (js/cloud.js, firestore.rules):
   friends/<a_b> {a, b, an, bn, by: who asked, ok, ca, cb: the call of each side, "<room> <time>"}, a before b; people/<uid> {name, room}: written every few minutes by the one who plays, read only by his friends. */
import {txt} from './city.js';
const LIVE=33e4,CALL=18e4,BEAT=15e4,LOOK=6e4;export const MOST=50;
export class Friends{
  constructor(h){this.h=h;this.L=[];this.off=false;this.told=new Set;this.bt=this.lt=0;this.room=''}
  get me(){return this.h.cloud.s&&this.h.cloud.s.uid||''}
  pair(o){const m=this.me;return m<o?[m+'_'+o,'a']:[o+'_'+m,'b']}
  of(o){return this.L.find(f=>f.id===o)}
  get asks(){return this.L.filter(f=>!f.ok&&!f.mine)}
  get live(){return this.L.filter(f=>f.ok&&f.on)}
  /* I am here, and in this room */
  async beat(room=this.h.room()){if(!this.h.cloud.mail)return;this.bt=Date.now();this.room=room;try{const id=await this.h.cloud.id();await this.h.cloud.set('people/'+id,{name:this.h.name(),room});this.off=false}catch(e){if(e.cloud==='deny')this.off=true;throw e}}
  async load(){const C=this.h.cloud;if(!C.mail||this.off)return;this.lt=Date.now();const id=await C.id();let R;try{R=(await Promise.all([C.where('friends','a',id),C.where('friends','b',id)])).flat()}catch(e){if(e.cloud==='deny')this.off=true;throw e}
    const now=C.now(),was=this.L;this.L=R.map(q=>{const a=q.a===id,[room,t]=String((a?q.cb:q.ca)||'').split(' ');return{id:String(a?q.b:q.a),name:txt(a?q.bn:q.an)||'یاریزان',ok:q.ok===1,mine:q.by===id,call:/^\d{5}$/.test(room)&&Math.abs(now-t)<CALL?room:'',ct:t}});
    await Promise.all(this.L.filter(f=>f.ok).slice(0,MOST).map(async f=>{try{const p=await C.read('people/'+f.id);if(p&&now-p.at<LIVE){f.on=true;f.room=/^\d{5}$/.test(p.room)?p.room:'';}if(p)f.name=txt(p.name)||f.name}catch(e){}}));
    for(const f of this.L){if(!f.ok&&!f.mine&&!this.told.has(f.id)){this.told.add(f.id);this.h.asked(f)}if(f.ok&&f.mine){const o=was.find(q=>q.id===f.id);if(o&&!o.ok)this.h.taken(f)}
      const k=f.id+f.ct;if(f.call&&f.ok&&!this.told.has(k)&&f.call!==this.h.room()){this.told.add(k);this.h.called(f)}}
    this.h.change()}
  /* '' when it went out, or why not */
  async ask(o,name){const C=this.h.cloud,id=await C.id();if(!o||o===id)return'ئەمە خۆتیت';const f=this.of(o);if(f&&f.ok)return'پێشتر هاوڕێن';if(f&&!f.mine)return this.accept(f);if(f)return'داواکەت پێشتر نێردراوە';if(this.L.length>=MOST)return'لیستی هاوڕێکانت پڕە';
    const[k,s]=this.pair(o),n=this.h.name(),N=txt(name)||'یاریزان';try{await C.set('friends/'+k,{a:s==='a'?id:o,b:s==='a'?o:id,an:s==='a'?n:N,bn:s==='a'?N:n,by:id,ok:0,ca:'',cb:''})}catch(e){if(e.cloud!=='deny')throw e;/* he was faster, or the list is not open yet */await this.load();const q=this.of(o);if(q&&!q.ok&&!q.mine)return this.accept(q);if(q)return'';throw e}
    this.L.push({id:o,name:N,ok:false,mine:true,call:''});this.h.change();return''}
  async accept(f){const[k,s]=this.pair(f.id);await this.h.cloud.set('friends/'+k,{ok:1,[s+'n']:this.h.name()},true);f.ok=true;this.h.change();this.load().catch(()=>{});return''}
  async drop(f){if(!await this.h.cloud.del('friends/'+this.pair(f.id)[0]))throw{cloud:'net'};this.L=this.L.filter(q=>q!==f);this.h.change()}
  async call(f,room){const[k,s]=this.pair(f.id);await this.h.cloud.set('friends/'+k,{['c'+s]:room+' '+this.h.cloud.now()},true)}
  /* by the code which every player has for inviting (js/city.js) */
  async code(c){c=String(c).toUpperCase().replace(/[^A-Z0-9]/g,'');if(c.length!==6)return'کۆدەکە ٦ پیتە';const q=await this.h.cloud.read('codes/'+c);if(!q)return'ئەم کۆدە نییە';return this.ask(String(q.uid),q.name)}
  update(){if(document.hidden||!this.h.cloud.mail||this.busy)return;const t=Date.now(),r=this.h.room();if(this.off&&t-this.bt<9e5)return;
    if(t-this.bt>BEAT||r!==this.room){this.busy=1;this.beat(r).catch(()=>{}).finally(()=>this.busy=0)}else if(t-this.lt>LOOK){this.busy=1;this.load().catch(()=>{}).finally(()=>this.busy=0)}}
}

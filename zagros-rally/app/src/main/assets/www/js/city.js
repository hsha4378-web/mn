// What ties the players of the public game together, over Firestore (js/cloud.js, firestore.rules): the game kept under the Gmail, whose house is whose, the market between
// players, inviting friends; and the things a player buys for his yard and puts where he likes. Kept in S.sv, S.inv, S.mk, S.deco, S.dst. h: what main.js lends.
import {PK} from './props.js';
import {SIZE,SMALL,build,out} from './stead.js';
const fa=n=>String(Math.round(n)).replace(/\d/g,d=>'٠١٢٣٤٥٦٧٨٩'[d]),hyp=Math.hypot,AB='ABCDEFGHJKMNPQRSTVWXYZ23456789',num=v=>Number.isFinite(+v)?+v:0;
export const txt=(s,n=14)=>String(s||'').replace(/[\u0000-\u001f\u200b-\u200f\u202a-\u202e\u2066-\u2069<>&"]/g,'').trim().slice(0,n);
export const INVITE=500,FRIENDS=20,STALLS=8,DECO=40;
/* name, price, prop or tree, scale, colour, [half width, half depth, height] of what is solid */
export const THINGS={
  flower:['گوڵ',40,'flwr',1,[.66,.05,.05]],flower2:['گوڵی زەرد',40,'flwr',1,[.70,.45,.04]],pot:['گوڵدان',60,'pot',1.2],
  rose:['بنە دەوەن',80,'@bush',.55],fruit:['داری میوە',200,'@fruit',.9,,[.12,.12,1.6]],oak:['داری سێبەر',250,'@oak',.6,,[.15,.15,1.8]],poplar:['سپیدار',180,'@poplar',.6,,[.12,.12,1.8]],
  chair:['کورسی',50,'chair',1,[.70,.70,.68]],table:['مێز',90,'table',1,[.70,.70,.68],[.4,.4,.72]],bench:['کورسی درێژ',120,'bench',1,,[.8,.25,.45]],divan:['قەنەفە',220,'divan',1,,[.92,.38,.45]],
  oven:['تەنوور',300,'oven',1,,[.55,.55,.8]],swing:['جۆلانە',600,'swing',1,,[1.95,.1,.1]],slide:['خلیسکێنە',700,'slide',1,,[.75,.75,1.4]],hoop:['تۆپی سەبەتە',350,'hoop',1,,[.1,.1,3]],goal:['گۆڵ',300,'goal',1,,[1.55,.1,.3]],toycar:['ئۆتۆمبێلی منداڵ',150,'toycar',1,[.62,.05,.04],[.28,.45,.4]]};
export class City{
  constructor(h){this.h=h;this.H=new Map();this.at=0;this.seen=new Map();this.S_=[];this.busy=false;this.up=0;this.sum='';this.t=0;this.kept=0;this.deny=false}
  get S(){return this.h.S}
  get me(){return this.h.cloud.s&&this.h.cloud.s.uid||''}
  get name(){return txt(this.S.nname)||'یاریزان'}
  get on(){return this.h.pub&&!!this.h.cloud.mail}
  /* ── the game kept under the Gmail: saves/<uid> {d: everything, n: which one, wel} ── */
  get dev(){try{let d=localStorage.getItem('zr-dev');if(!d)localStorage.setItem('zr-dev',d=String(crypto.getRandomValues(new Uint32Array(2)).join('')));return d}catch(e){return'x'}}
  text(){const o={...this.S};delete o.sv;return JSON.stringify(o)}
  fresh(){const S=this.S;return!(S.home&&S.home.at)&&(S.coins||0)<=2000&&(S.odo||0)<400&&!(S.own||[]).some(k=>k!=='old')}
  /* at the start and after signing in. 'ok': go on; 'gone': the kept game is being opened; 'ask': the player chooses; '': could not be asked */
  async check(){if(!this.on)return'';const S=this.S;let q;this.tried=Date.now();try{const id=await this.h.cloud.id();q=await this.h.cloud.read('saves/'+id,['n','t','wel','w'])}catch(e){this.deny=e.cloud==='deny';return this.deny?'ok':''}
    this.deny=false;const id=this.me,sv=S.sv,alien=sv&&sv.id&&sv.id!==id;if(!q){if(alien){this.h.other({id,n:0});return'gone'}S.sv={id,n:0};this.ok=1;return'ok'}
    const n=num(q.n);if(!alien&&q.wel&&!S.wel)S.wel=+q.wel;if(sv&&!alien&&(sv.n>=n||q.w===this.dev)){sv.n=Math.max(sv.n,n);this.ok=1;return'ok'}
    if(alien||this.fresh())return await this.fetch()?'gone':'';return new Promise(r=>this.h.ask(num(q.t),async old=>{if(old)return r(await this.fetch()?'gone':'');S.sv={id,n};this.ok=1;this.h.save();this.keep(true);r('ok')}))}
  async fetch(){try{const q=await this.h.cloud.read('saves/'+this.me);const o=q&&JSON.parse(q.d);if(!o||typeof o!=='object')return false;o.sv={id:this.me,n:num(q.n)};this.h.swap(o);return true}catch(e){return false}}
  /* writes it down; only when something has changed, and not over a newer one from another phone */
  async keep(now){if(!this.on||!this.ok||this.up)return false;const S=this.S,t=Date.now();if(!now&&t-this.kept<150e3)return false;const d=this.text();if(d===this.sum)return true;if(d.length>4e5)return false;this.up=1;let r=false;
    try{const id=await this.h.cloud.id();if(!S.sv||S.sv.id!==id)S.sv={id,n:0};const n=S.sv.n+1;await this.h.cloud.set('saves/'+id,{d,n,t,wel:S.wel|0,w:this.dev});S.sv.n=n;this.sum=d;this.kept=t;this.h.save();r=true}catch(e){this.deny=e.cloud==='deny';if(this.deny&&!this.old_){this.old_=1;/* another phone has written since */this.ok=0;this.up=0;this.kept=t;const st=await this.check();if(st==='ok')this.old_=0;return false}this.kept=t}this.up=0;return r}
  /* ── whose house: homes/<number> {uid, name, t, d: what stands in the yard} ── */
  who(n){const q=this.H.get(+n);return q?q.name:''}
  taken(n){const q=this.H.get(+n);return!!q&&q.uid!==this.me}
  async homes(force){if(!this.on||this.hb||!force&&Date.now()-this.at<18e5)return;this.hb=1;this.at=Date.now();try{await this.h.cloud.id();const M=new Map();let p='';for(let i=0;i<5;i++){const L=await this.h.cloud.list('homes','?pageSize=300'+p);for(const q of L)if(/^\d+$/.test(q.id))M.set(+q.id,{uid:String(q.uid),name:txt(q.name)||'یاریزان',d:this.yard(q.d)});if(!L.next)break;p='&pageToken='+encodeURIComponent(L.next)}this.H=M;this.got=1;this.todo=1;this.h.names()}catch(e){this.got=0}this.hb=0}
  /* the list and this game agree about the player's own house */
  async mine(){const n=this.h.house(),me=this.me;for(const[k,q]of this.H)if(q.uid===me&&k!==n){await this.h.cloud.del('homes/'+k);this.H.delete(k)}if(!n)return true;const q=this.H.get(n);if(q&&q.uid!==me){this.h.lost(n);return false}const d=this.pack();if(!q||q.name!==this.name||q.raw!==d&&JSON.stringify(q.d)!==JSON.stringify(this.yard(d))){const r=await this.claim(n);if(r===false)this.h.lost(n);return r}return true}
  name_(){this.claim(this.h.house())}
  /* true: it is his now; false: somebody was faster; null: could not be asked */
  async claim(n){if(!this.on||!n)return null;const C=this.h.cloud,d=this.pack();try{const id=await C.id();await C.set('homes/'+n,{uid:id,name:this.name,t:Date.now(),d});for(const[k,q]of this.H)if(q.uid===id&&k!==n){await C.del('homes/'+k);this.H.delete(k)}this.H.set(n,{uid:id,name:this.name,d:this.yard(d),raw:d});this.h.names();return true}
    catch(e){if(e.cloud!=='deny')return null;try{const q=await C.read('homes/'+n);if(q&&q.uid!==this.me){this.H.set(n,{uid:String(q.uid),name:txt(q.name)||'یاریزان',d:this.yard(q.d)});this.h.names();return false}}catch(e){}return null}}
  /* what others see in the yard: things, barn, coop */
  pack(){const S=this.S,R=S.ranch||{},r=v=>Math.round(v*100)/100;return JSON.stringify({t:(S.deco||[]).slice(0,DECO).map(q=>[q[0],...q.slice(1).map(r)]),b:R.ba||0,c:R.co||0}).slice(0,4000)}
  yard(d){try{const o=JSON.parse(d||'{}'),ok=(q,n)=>Array.isArray(q)&&q.length>=n&&q.slice(n===5?1:0).every(Number.isFinite);return{t:(Array.isArray(o.t)?o.t:[]).filter(q=>ok(q,5)&&THINGS[q[0]]).slice(0,DECO),b:ok(o.b,6)?o.b:0,c:ok(o.c,6)?o.c:0}}catch(e){return{t:[],b:0,c:0}}}
  /* ── the market: market/<id> {uid, name, k, n, p, b: who bought it} ── */
  goods(){const L=[],l=this.h.load();for(const k in l)if(l[k]>=1)L.push([k,this.h.nameOf(k),Math.floor(l[k]),this.h.price(k)]);for(const k of['hen','goat','sheep','cow']){const n=(this.S.ranch||{})[k]|0;if(n>0)L.push([k+'!',this.h.beast(k)[0],n,this.h.beast(k)[1]*.8])}return L}
  label(q){const a=/!$/.test(q.k),nm=a?(this.h.beast(q.k.slice(0,-1))||[])[0]:this.h.nameOf(q.k);return nm&&nm+' × '+fa(q.n)}
  has(k,n){return/!$/.test(k)?((this.S.ranch||{})[k.slice(0,-1)]|0)>=n:(this.h.load()[k]||0)>=n}
  give(k,n){if(/!$/.test(k))this.h.animal(k.slice(0,-1),n);else if(n>0)this.h.put(k,n);else this.h.use(k,-n)}
  async open(){const L=await this.h.cloud.where('market','b','');return L.filter(q=>q.uid!==this.me&&this.fair(q)).sort((a,b)=>num(b.t)-num(a.t))}
  fair(q){return num(q.n)>=1&&num(q.n)<=5000&&num(q.p)>=1&&num(q.p)<=1e5&&/^\w+!?$/.test(q.k)&&!!this.label(q)}
  async own(){return(await this.h.cloud.where('market','uid',await this.h.cloud.id())).filter(q=>this.fair(q))}
  async sell(k,n,p,has){if(has>=STALLS)return'زۆرترین '+fa(STALLS)+' شت دەتوانیت دابنێیت';n=Math.floor(n);p=Math.floor(p);const g=this.goods().find(g=>g[0]===k);/* coins are also sold for money: no price beyond all measure */if(g&&p>Math.max(20,n*g[3]*5))return'نرخەکە زۆر بەرزە، زۆرترین '+fa(Math.max(20,n*g[3]*5));if(!(n>=1&&n<=5000&&p>=1&&p<=1e5)||!this.has(k,n))return'ژمارە یان نرخەکە هەڵەیە';const C=this.h.cloud,id=await C.id();let a='';for(const x of crypto.getRandomValues(new Uint8Array(12)))a+=AB[x%AB.length];this.give(k,-n);try{await C.set('market/'+a,{uid:id,name:this.name,k,n,p,t:Date.now(),b:'',bn:''})}catch(e){this.give(k,n);throw e}this.S.mk=(this.S.mk||0)+1;this.h.save();return''}
  async buy(q){const C=this.h.cloud;if(/!$/.test(q.k)&&!this.h.room(q.k.slice(0,-1),num(q.n)))return'جێگەت نییە بۆ ئەوەندە ئاژەڵ';if(!this.h.can(num(q.p)))return'پارەت بەش ناکات';const id=await C.id();try{await C.set('market/'+q.id,{uid:q.uid,name:q.name,k:q.k,n:num(q.n),p:num(q.p),t:num(q.t),b:id,bn:this.name})}catch(e){if(e.cloud==='deny')return'کەسێکی تر پێش تۆ کڕی';throw e}if(!this.h.spend(num(q.p)))return'';this.give(q.k,num(q.n));this.h.save();return''}
  /* what was sold while he was away pays by itself */
  async sold(){if(!this.on||!this.S.mk)return;try{const L=await this.own();this.S.mk=L.length;for(const q of L)if(q.b){const n=await this.take(q);if(n>0){this.h.coin();this.h.toast('+'+fa(n)+' کۆین',(txt(q.bn)||'یاریزانێک')+' '+this.label(q)+'ی کڕی')}}}catch(e){}}
  /* the seller takes it back, or the money when it was sold meanwhile */
  async take(q){const C=this.h.cloud,[o,at]=await C.look('market/'+q.id);if(!o)return 0;if(!await C.del('market/'+q.id,at))throw{cloud:'net'};if(o.b){this.h.earn(num(o.p));this.h.save();return num(o.p)}this.give(o.k,num(o.n));this.h.save();return-1}
  /* ── friends: codes/<code> {uid, name}, invited/<who came> {by, name} ── */
  get inv(){const S=this.S,I=S.inv=S.inv||{};I.paid=I.paid||{};return I}
  async code(){const I=this.inv,C=this.h.cloud,id=await C.id();if(I.code&&I.id===id)return I.code;for(let i=0;i<4;i++){let a='';for(const x of crypto.getRandomValues(new Uint8Array(6)))a+=AB[x%AB.length];try{await C.set('codes/'+a,{uid:id,name:this.name});I.code=a;I.id=id;this.h.save();return a}catch(e){if(e.cloud!=='deny'||i===3)throw e}}}
  async enter(a){const C=this.h.cloud,id=await C.id();a=String(a).toUpperCase().replace(/[^A-Z0-9]/g,'');if(a.length!==6)return'کۆدەکە ٦ پیتە';const q=await C.read('codes/'+a);if(!q)return'ئەم کۆدە نییە';if(q.uid===id)return'ئەمە کۆدی خۆتە';try{await C.set('invited/'+id,{by:q.uid,c:a,name:this.name})}catch(e){if(e.cloud==='deny'){this.inv.by=1;this.h.save();return'پێشتر کۆدێکت بەکارهێناوە'}throw e}this.inv.by=1;this.h.earn(INVITE);this.h.save();return''}
  /* friends who have come since: [all, newly paid] */
  async friends(){const I=this.inv,L=await this.h.cloud.where('invited','by',await this.h.cloud.id());let n=0;for(const q of L)if(!I.paid[q.id]&&Object.keys(I.paid).length<FRIENDS){I.paid[q.id]=1;n+=INVITE}if(n){this.h.earn(n);this.h.save()}return[L.map(q=>txt(q.name)||'یاریزان'),n]}
  /* ── things for the yard ── S.deco: [what, x, y, z, yaw]; S.dst: bought and not standing */
  get deco(){return this.S.deco=this.S.deco||[]}
  get store(){return this.S.dst=this.S.dst||{}}
  buyThing(k){const q=THINGS[k];if(!q||!this.h.spend(q[1]))return false;this.store[k]=(this.store[k]||0)+1;this.h.save();return true}
  /* before the player's feet, turned towards him; '' or why not */
  place(k){const h=this.h,q=THINGS[k],m=h.at();if(!(this.store[k]>0))return'';if(!m||!m.foot)return'بە پێ بڕۆ بۆ شوێنەکە';if(this.deco.length>=DECO)return'زۆرترین '+fa(DECO)+' شت دادەنرێت';const why=h.no(m.x,m.z);if(why)return why;/* its whole width and depth is to fit, not only what is solid */const[x0,x1,z0,z1]=q[2][0]==='@'?[-.3,.3,-.3,.3]:h.box(q[2]),nu=Math.max(1,Math.ceil((x1-x0)/.5)),nv=Math.max(1,Math.ceil((z1-z0)/.5));
    for(let j=0;j<32;j++){const a=m.yaw+[0,.5,-.5,1,-1,1.6,-1.6,2.4][j%8],l=z1+.6+(j>>3)*.5,x=m.x+Math.sin(a)*l,z=m.z+Math.cos(a)*l,yaw=Math.atan2(m.x-x,m.z-z),c=Math.cos(yaw),s=Math.sin(yaw);let ok=1,Y=-1e9,lo=1e9;for(let i=0;ok&&i<=nu;i++)for(let e=0;e<=nv;e++){const u=x0+(x1-x0)*i/nu,v=z0+(z1-z0)*e/nv,X=x+c*u+s*v,Z=z-s*u+c*v,y=h.lot(X,Z)!==h.lot(m.x,m.z)||h.no(X,Z)||this.on_(X,Z)?null:h.fit(X,Z,m.y,.12);if(y===null){ok=0;break}Y=Math.max(Y,y);lo=Math.min(lo,y)}if(!ok||Y-lo>.5||this.deco.some(p=>hyp(p[1]-x,p[3]-z)<.35))continue;
      const y=lo+(Y-lo)*.3;this.deco.push([k,+x.toFixed(2),+y.toFixed(2),+z.toFixed(2),+yaw.toFixed(2)]);if(!--this.store[k])delete this.store[k];this.changed();return'!'}return'لێرە جێگەی نابێتەوە، چەند هەنگاوێک بڕۆ'}
  /* does a thing of his stand there already? */
  on_(x,z){return this.deco.some(p=>{const q=THINGS[p[0]],b=q[2][0]==='@'?[-.2,.2,-.2,.2]:this.h.box(q[2]),c=Math.cos(p[4]),s=Math.sin(p[4]),X=x-p[1],Z=z-p[3],u=c*X-s*Z,v=s*X+c*Z;return u>b[0]-.05&&u<b[1]+.05&&v>b[2]-.05&&v<b[3]+.05})}
  /* the thing nearest to the player */
  near(R=3.8){const m=this.h.at();if(!m||!m.foot)return-1;let b=R,n=-1;this.deco.forEach((q,i)=>{const d=hyp(q[1]-m.x,q[3]-m.z);if(d<b){b=d;n=i}});return n}
  pick(i){const q=this.deco[i];if(!q)return;this.deco.splice(i,1);this.store[q[0]]=(this.store[q[0]]||0)+1;this.changed()}
  changed(){this.h.save();this.sig=null;this.dirty=Date.now()}
  /* draws what stands near: his own things, and the yards of the other players */
  draw(x,z){const L=[...this.deco.map(q=>[q,1])],Y=[];const n0=this.h.house();for(const[n,q]of this.H){if(n===n0||q.uid===this.me)continue;const g=this.h.gate(n);if(!g||hyp(g[0]-x,g[1]-z)>170)continue;for(const t of q.d.t)if(hyp(t[1]-g[0],t[3]-g[1])<90)L.push([t,0]);for(const k of['b','c'])if(q.d[k]&&hyp(q.d[k][0]-g[0],q.d[k][1]-g[1])<90)Y.push([k==='b'?'ba':'co',q.d[k]])}
    const N=L.filter(([q])=>hyp(q[1]-x,q[3]-z)<190),s=JSON.stringify([N.map(q=>q[0]),Y]);if(s===this.sig)return;this.sig=s;const P=[],Tr=[];for(const o of this.S_)this.h.unsolid(o);this.S_=[];for(const[q]of N){const[k,X,y,Z,w]=q,[,,p,sc,col,so]=THINGS[k];if(p[0]==='@')Tr.push([X,y-.04,Z,sc,w,p.slice(1)]);else{const e=v=>Math.round(255*Math.min(1,Math.max(0,v)));const C=col||[1,1,1];P.push(PK[p],X,y,Z,w,sc,sc,sc,e(C[0])<<16|e(C[1])<<8|e(C[2]),.5)}if(so){const c=Math.cos(w),n=Math.sin(w);this.S_.push(this.h.solid([[X,Z,so[0],so[1],c,n,y-.1,y+so[2]]],w))}}
    for(const[k,b]of this.seen)if(!Y.some(o=>o[0]+o[1].join()===k)){this.h.drop(b);this.seen.delete(k)}for(const[k,o]of Y){const i=k+o.join();if(this.seen.has(i))continue;const b=build(k,o[5],Math.min(2,Math.abs(o[4])));b.g.position.set(o[0],o[3],o[1]);b.g.rotation.y=o[2];this.h.scene.add(b.g);const c=Math.cos(o[2]),n=Math.sin(o[2]);b.t=this.h.solid(b.S.map(q=>[...out(o,q[0],q[1]),q[2],q[3],c,n,o[3]+q[4],o[3]+q[5]]),o[2]);this.seen.set(i,b)}
    this.h.show(new Float64Array(P),Tr)}
  update(dt,x,z){if((this.t-=dt)>0)return;this.t=.6;if(!this.h.pub&&!this.deco.length&&!this.sig)return;this.draw(x,z);if(!this.on)return;const t=Date.now();if(!this.ok){if(!this.deny&&t-(this.tried||0)>6e4)this.h.again();return}if(!this.at||this.got)this.homes();if(this.todo&&this.h.ready()&&this.h.home()){this.todo=0;this.mine().catch(()=>{})}if(t-(this.mt||(this.mt=t))>6e5){this.mt=t;this.sold()}this.keep();/* the yard is told to the others a while after the last change */if(this.dirty&&Date.now()-this.dirty>2e4){this.dirty=0;if(this.at&&this.h.house())this.claim(this.h.house())}}
}

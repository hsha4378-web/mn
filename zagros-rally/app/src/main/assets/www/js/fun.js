// What brings a player back: a present for every day, three tasks a day, the list of the best players, and things the friends in a room can see:
// a light under the car, a sign before the name, a house of one's own with the name over it. Kept in S.fun.
import {T} from './gfx.js';
import {HATS,GLS,OUTS} from './wear.js';
const fa=n=>String(Math.round(n)).replace(/\d/g,d=>'٠١٢٣٤٥٦٧٨٩'[d]),num=v=>Number.isFinite(v)?v:0;
export const GIFTS=[50,75,100,125,150,200,300],HOUSE=5000;
export const GLOW=[null,['#ff2d3c','سوور',500],['#2d9bff','شین',500],['#35ff7a','سەوز',500],['#b84dff','مۆر',750],['#ffc21a','زێڕی',1500]];
export const BADGE=['',['⭐',500],['🦅',1000],['🔥',1500],['👑',3000]];
const TASKS=[['drive','٣ کم بە ئۆتۆمبێل بڕۆ',3000,80],['walk','٤٠٠ م بە پێ بڕۆ',400,60],['trip','بگەرە ٢ ناونیشان لە نەخشە',2,100],['online','گەمەیەکی ئۆنلاین لەگەڵ هاوڕێ بکە',1,120],['fast','بە خێرایی ١٢٠ کم/ک بڕۆ',120,70]];
/* one bigger task a week, from Friday to Friday; on Fridays everything pays twice */
const WEEK=[['drive','٣٠ کم بە ئۆتۆمبێل بڕۆ',30000,500],['trip','بگەرە ١٠ ناونیشان لە نەخشە',10,500],['online','٥ گەمەی ئۆنلاین لەگەڵ هاوڕێ بکە',5,600],['walk','٣ کم بە پێ بڕۆ',3000,500],['haul','٢ جار لەگەڵ هاوڕێ بار بگەیەنن',2,600]];
export const friday=()=>new Date().getDay()===5,PLATE=1000;
/* what can be said in a room without the microphone */
export const SAYS=['سڵاو 👋','وەرە ئێرە','چاوەڕێم بکە','بەدوامدا وەرە','با پێشبڕکێ بکەین','دەستت خۆش بێت 👏','ببوورە','😂😂'];
const txt=(s,n)=>String(s||'').replace(/[\u0000-\u001f\u200b-\u200f\u202a-\u202e\u2066-\u2069<>]/g,'').trim().slice(0,n);
const today=()=>{const d=new Date;return d.getFullYear()+'-'+(d.getMonth()+1)+'-'+d.getDate()},dayNo=()=>{const d=new Date;return Math.floor((d-d.getTimezoneOffset()*6e4)/864e5)};
export class Fun{
  constructor(h){this.h=h;this.last=null;this.trips=null;this.tex=null;this.own=null;this.sign=null;this.sv=0}
  get F(){const S=this.h.S,F=S.fun=S.fun||{};F.have=F.have||{};F.glow=F.glow|0;F.badge=F.badge|0;F.wins=F.wins|0;F.top=num(F.top);if(F.day!==today()){F.day=today();F.paid=0;const n=dayNo();F.tasks=[0,1,2].map(i=>({k:TASKS[(n+i*2)%TASKS.length][0],v:0,got:0}))}const w=Math.floor((dayNo()-1)/7);if(F.wk!==w){F.wk=w;F.wt={k:WEEK[(w%WEEK.length+WEEK.length)%WEEK.length][0],v:0,got:0}}for(const k of['hat','gls','out'])F[k]=F[k]|0;F.plate=F.plate||'';F.team=F.team||'';return F}
  /* ── the present of the day ── */
  get gift(){const F=this.F,n=dayNo(),streak=F.gday===n?F.streak:F.gday===n-1?F.streak+1:1;return{ready:F.gday!==n&&!(F.gday>n),streak,n:GIFTS[Math.min(streak,7)-1]}}
  take(){const g=this.gift,F=this.F;if(!g.ready)return 0;F.gday=dayNo();F.streak=g.streak;this.h.pay(g.n);return g.n}
  /* ── the tasks ── */
  rows(){return this.F.tasks.map((t,i)=>{const q=TASKS.find(a=>a[0]===t.k);return{i,text:q[1],v:Math.min(t.v,q[2]),of:q[2],n:q[3],done:t.v>=q[2],got:t.got}})}
  week(){const t=this.F.wt,q=WEEK.find(a=>a[0]===t.k)||WEEK[0];return{i:'w',text:q[1],v:Math.min(t.v,q[2]),of:q[2],n:q[3],done:t.v>=q[2],got:t.got}}
  claim(i){const t=i==='w'?this.week():this.rows()[i];if(!t||!t.done||t.got)return 0;(i==='w'?this.F.wt:this.F.tasks[i]).got=1;this.h.pay(t.n);return t.n}
  add(k,v,max){const W=this.F.wt;if(W.k===k){const q=WEEK.find(a=>a[0]===k),was=W.v;W.v+=v;if(was<q[2]&&W.v>=q[2])this.h.toast('ئەرکی هەفتە تەواو بوو','خەڵاتەکەت وەربگرە لە «ئەرک و خەڵات»')}for(const t of this.F.tasks)if(t.k===k){const q=TASKS.find(a=>a[0]===k),was=t.v;t.v=max?Math.max(t.v,v):t.v+v;if(was<q[2]&&t.v>=q[2])this.h.toast('ئەرک تەواو بوو','خەڵاتەکەت وەربگرە لە «ئەرک و خەڵات»')}}
  /* paid rounds a day are few: coins are also sold for money */
  reward(n,won,cap){const F=this.F;this.add('online',1);if(won)F.wins++;if(!n||F.paid>=cap){this.h.save();return 0}F.paid++;if(friday())n*=2;this.h.pay(n);return n}
  step(dt){const h=this.h,P=h.pos(),L=this.last,S=h.S;this.last={x:P.x,z:P.z,foot:h.foot()};if(this.trips===null)this.trips=S.trips|0;if(S.trips>this.trips)this.add('trip',S.trips-this.trips);this.trips=S.trips|0;
    if(L&&L.foot===this.last.foot){const d=Math.hypot(P.x-L.x,P.z-L.z);if(d<8)this.add(L.foot?'walk':'drive',d)}
    const v=h.speed();if(v>0){this.add('fast',v,true);if(v>this.F.top)this.F.top=Math.round(v)}if((this.sv+=dt)>15){this.sv=0;h.save()}}
  /* ── what the friends see ── */
  look(){const F=this.F;return{gl:F.glow,bd:F.badge,h:F.house||null,ht:F.hat,gs:F.gls,ou:F.out,pl:F.plate,tm:F.team,ms:this.ms|0}}
  clean(m){const h=Array.isArray(m.h)&&m.h.length===2&&m.h.every(Number.isFinite)?[m.h[0],m.h[1]]:null;return{gl:GLOW[m.gl|0]?m.gl|0:0,bd:BADGE[m.bd|0]?m.bd|0:0,h,ht:HATS[m.ht|0]?m.ht|0:0,gs:GLS[m.gs|0]?m.gs|0:0,ou:OUTS[m.ou|0]?m.ou|0:0,pl:txt(m.pl,8),tm:txt(m.tm,12),ms:Math.max(0,num(m.ms)|0)}}
  /* a ready message: its number and a counter in one, it travels with the news of where one is */
  say(i){if(!SAYS[i])return;this.mn=((this.mn||0)+1)%1e6;this.ms=this.mn*10+i+1}
  said(ms){return SAYS[ms%10-1]||''}
  plate(s){s=txt(s,8);const F=this.F;if(s===F.plate)return true;if(s&&!this.h.spend(PLATE))return false;F.plate=s;this.h.save();return true}
  team(s){this.F.team=txt(s,12);this.h.save()}
  badge(i){return BADGE[i]?BADGE[i][0]+' ':''}
  buy(kind,i){const F=this.F,id=kind+i,L={g:GLOW,b:BADGE,h:HATS,s:GLS,o:OUTS}[kind],q=L[i],key={g:'glow',b:'badge',h:'hat',s:'gls',o:'out'}[kind];if(!i){F[key]=0;this.h.save();return true}if(!q)return false;if(!F.have[id]){if(!this.h.spend(q[q.length-1]))return false;F.have[id]=1}F[key]=i;this.h.save();return true}
  claimHouse(){const F=this.F,P=this.h.pos();if(!this.h.spend(HOUSE))return false;F.house=[Math.round(P.x*10)/10,Math.round(P.z*10)/10];this.h.save();return true}
  /* a soft ring of light on the ground under a car */
  under(car,i){const q=GLOW[i];if(!car)return;let m=car.glowM;if(!q){if(m)m.visible=false;return}
    if(!m){if(!this.tex){const c=document.createElement('canvas');c.width=c.height=64;const x=c.getContext('2d'),g=x.createRadialGradient(32,32,4,32,32,32);g.addColorStop(0,'#fff');g.addColorStop(.55,'#fffc');g.addColorStop(1,'#fff0');x.fillStyle=g;x.fillRect(0,0,64,64);this.tex=new T.CanvasTexture(c)}
      m=car.glowM=new T.Mesh(new T.PlaneGeometry(3.8,6.4).rotateX(-Math.PI/2),new T.MeshBasicMaterial({map:this.tex,transparent:true,depthWrite:false,opacity:.8}));m.position.y=.09;car.o.add(m)}
    m.visible=true;m.material.color.set(q[0])}
}

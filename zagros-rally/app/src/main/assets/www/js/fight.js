// What the player can do to others on foot: strike, throw a stone, take the pistol of a policeman who is down and shoot with it. Whoever loses all his strength is dead;
// js/law.js answers. Children can neither be aimed at nor hurt. h: soc, town, law, guns, stones, lf (js/life.js), S, body, screen, see, view() = yaw of the view, ready(), save, toast, sfx, buzz, pay in.
import {T,clamp} from './gfx.js';
import {BN} from './people.js';
import {ARM,SC,fits,Carry,gunIcon} from './arms.js';
const rnd=(a,b)=>a+Math.random()*(b-a),hyp=Math.hypot,pick=a=>a[Math.random()*a.length|0],$=i=>document.getElementById(i),fa=n=>String(Math.round(n)).replace(/\d/g,d=>'٠١٢٣٤٥٦٧٨٩'[d]);
const W={ouch:['ئای!','چی دەکەیت؟!','بەسە!','یارمەتیم بدەن!'],back:['ئێستا پیشانت دەدەم!','تۆ لێم دەدەیت؟!'],cop:['ڕاوەستە! تۆ دەستگیر کرایت!','هێرشی کردە سەر پۆلیس!']};
const DV=new T.Vector3();
const START={pistol:60,ak:90};
/* the way of a bullet against an upright box [x,z,hx,hz,c,s,y0,y1]: the distance, or 1e9 */
const box=(q,o,d)=>{const ox=o.x-q[0],oz=o.z-q[1],c=q[4]>1.5?1:q[4],s=q[4]>1.5?0:q[5];let a=0,b=1e9;const sl=(p,v,l,h)=>{if(Math.abs(v)<1e-7){if(p<l||p>h)b=-1;return}let m=(l-p)/v,n=(h-p)/v;if(m>n)[m,n]=[n,m];if(m>a)a=m;if(n<b)b=n};sl(c*ox-s*oz,c*d.x-s*d.z,-q[2],q[2]);sl(s*ox+c*oz,s*d.x+c*d.z,-q[3],q[3]);sl(o.y,d.y,q[6],q[7]);return b<a?1e9:a};
/* a bullet against a limb from a to b as thick as r */
const limb=(o,d,a,b,r)=>{const ux=b[0]-a[0],uy=b[1]-a[1],uz=b[2]-a[2],wx=o.x-a[0],wy=o.y-a[1],wz=o.z-a[2],B=d.x*ux+d.y*uy+d.z*uz,C=ux*ux+uy*uy+uz*uz,D=d.x*wx+d.y*wy+d.z*wz,E=ux*wx+uy*wy+uz*wz,k=C-B*B;let u=k<1e-7?0:clamp((E-B*D)/k,0,1);const t=Math.max(0,B*u-D),x=wx+d.x*t-ux*u,y=wy+d.y*t-uy*u,z=wz+d.z*t-uz*u;return x*x+y*y+z*z<r*r?t:1e9};
const ZN={head:'سەر',chest:'سنگ',arm:'دەست',leg:'قاچ'};
export class Fight{
  constructor(h){this.h=h;this.time=0;this.b=null;this.cd=0;this.loot=[];this.D=[];this.cc=-99;this.k_='';this.mag={};this.i=0;this.ads=0;this.e=0;this.zf=1;this.re=0;this.lt=-9;this.sp=0;this.C=new Carry(h.guns.h.scene);
    const on=(id,f)=>$(id).addEventListener('pointerdown',e=>{e.preventDefault();e.stopPropagation();f(e)});on('fs',()=>this.stone());on('fl',()=>this.load());on('fc',()=>this.low(1));on('fp',()=>this.low(2));for(const i of[1,2])on('w'+i,()=>this.draw(this.i===i||!this.A.sl[i-1]?0:i));on('fb',()=>{});$('fb').onclick=()=>h.bag();this.hold=0;
    /* a finger that fires (left or right) or aims also turns the view */const drag=(i,dn,up)=>{const e=$(i);let id=null,X=0,Y=0;on(i,q=>{id=q.pointerId;X=q.clientX;Y=q.clientY;try{e.setPointerCapture(id)}catch(z){}dn()});e.addEventListener('pointermove',q=>{if(q.pointerId!==id)return;h.turn(q.clientX-X,q.clientY-Y);X=q.clientX;Y=q.clientY});for(const n of['pointerup','pointercancel','lostpointercapture'])e.addEventListener(n,()=>{if(id===null)return;id=null;up&&up()})};
    for(const[i,k]of[['fa',1],['fa2',2]])drag(i,()=>{this.hold|=k;this.out?this.shoot():this.strike()},()=>this.hold&=~k);drag('fz',()=>this.zoom())}
  /* S.arm: own = bullets by weapon, sl = the two that are carried at hand */
  get A(){const S=this.h.S;if(!S.arm){S.arm={own:{...START},sl:['pistol','ak']};if(S.gun)S.arm.own.pistol+=S.gun;S.gun=null;this.sv=1}if(!S.arm.att){S.arm.att={dot:1,x4:1};S.arm.sc={}}return S.arm}
  /* the scope on weapon k ('' = the iron sights) */
  sc(k){const w=ARM[k];if(!w)return'';if(w.sc)return k==='svd'?'x4':'x8';const q=this.A.sc&&this.A.sc[k];return q&&fits(k).includes(q)?q:''}
  get opt(){return this.sc(this.cur)}
  get cur(){return this.i?this.A.sl[this.i-1]||null:null}
  get W(){return ARM[this.cur]}
  get out(){return!!this.cur}
  get n(){return this.cur?this.A.own[this.cur]|0:0}
  mg(k){const o=this.A.own[k]|0;if(this.mag[k]===undefined)this.mag[k]=Math.min(ARM[k].m,o);return Math.min(this.mag[k],o)}
  get armed(){return this.A.sl.some(k=>k)}
  /* how fast the finger turns the view */
  get sens(){return this.ads?clamp(this.fov/58,.16,1)*.85:1}
  get mag_(){const q=SC[this.opt];return!!(q&&q.x)}
  get fov(){if(!this.ads||!this.W)return 0;return this.scope?(this.W.sc?this.W.z:SC[this.opt].z)*this.zf:(this.mag_?46:this.opt?42:36)*this.zf}
  /* looking through a glass that magnifies */
  get scope(){return!!(this.ads&&this.W&&this.mag_&&this.ok&&this.e>.92)}
  /* the player looks where he aims */
  get face(){return this.ok&&this.out&&(this.ads||this.hold||this.time-this.lt<1.4||!this.me.wk.sprint)?this.h.view()+Math.PI:null}
  get up(){return this.ads||this.hold||this.time-this.lt<1.3}
  pinch(k){if(this.ads)this.zf=clamp(this.zf/k,this.mag_?.6:.65,this.mag_?1.8:1.15)}
  cop(a){return!!a.cop||a.clip==='police'}
  can(a){return!a.kid&&a.st!=='out'&&!a.seat&&!(a.w.dead)}
  /* the one in front of the player: near the middle of the view, nothing in between (for the fist and the stone) */
  find(r,ang,down){const m=this.me,y=this.h.view(),vx=-Math.sin(y),vz=-Math.cos(y);let b=null,bs=1e9;for(const a of this.h.town.L){if(!this.can(a)||!down&&a.w.st==='down')continue;const x=a.w.x-m.x,z=a.w.z-m.z,d=hyp(x,z);if(d>r||d<.05||Math.abs(a.w.y-m.y)>4)continue;const e=Math.acos(clamp((x*vx+z*vz)/d,-1,1));if(e>ang&&d>1.3)continue;const s=d*(1+e*3)+(a.w.st==='down'?r*.4:0);if(s<bs&&(d<2||this.h.see(m,a.w))){bs=s;b=a}}return b}
  free_(){const m=this.me;return m&&m.foot&&!m.dead&&m.wk.st==='foot'&&this.h.ready()}
  face_(a){const m=this.me,y=a?Math.atan2(a.w.x-m.x,a.w.z-m.z):this.h.view()+Math.PI;if(m.wk.v<.6||a)m.wk.yaw=y;return y}
  strike(){if(!this.free_()||this.b||this.cd>0)return;this.me.wk.stn=0;const a=this.find(1.75,1.2,true);if(a)this.face_(a);this.b={k:'fist',t:0,l:this.lr=!this.lr,a,low:a&&a.w.st==='down'}}
  stone(){if(!this.free_()||this.b||this.cd>0)return;this.me.wk.stn=0;if(this.out)this.draw(0);const a=this.find(20,.6);this.face_(a);this.b={k:'stone',t:0,a}}
  /* 1 crouch, 2 lie down; the same again: up */
  low(k){if(!this.free_())return;const w=this.me.wk;if(w.air)return;w.stn=w.stn===k?0:k;w.sprint=false;this.h.sfx('brush',.5);this.ui()}
  draw(i){this.i=i;this.ads=0;this.zf=1;this.re=0;this.C.aim=0;this.cd=Math.max(this.cd,.25);this.h.sfx('tap');if(i)this.h.level();else this.rest();this.ui()}
  zoom(){if(!this.out||!this.free_()||this.re>0)return;this.ads=this.ads?0:1;this.zf=1;this.h.sfx('tap');this.ui()}
  rest(){const rd=this.me&&this.me.rd;if(rd)rd.clear()}
  load(){const w=this.W;if(!w||this.re>0||this.mg(this.cur)>=Math.min(w.m,this.n))return false;this.re=w.t;this.ra=this.ads;this.ads=0;this.h.sfx('load');return true}
  shoot(){const w=this.W,k=this.cur;if(!w||!this.free_()||this.cd>0||this.b||this.re>0)return;if(!this.mg(k)){if(!this.load()){this.h.sfx('tap');this.cd=.4;this.h.toast('فیشەکت نەما','لە جانتاکە فیشەک بکڕە یان چەکێکی تر هەڵبگرە')}return}
    const m=this.me,h=this.h,L=h.law,c=h.cam();this.lt=this.time;m.wk.yaw=h.view()+Math.PI;this.cd=w.r;this.A.own[k]--;this.mag[k]=this.mg(k)-(this.mg(k)>this.A.own[k]?0:1);this.sv=1;this.C.rc=Math.min(1.6,this.C.rc+(w.p>1||w.sc?1.5:.7));h.kick(w.k*(this.ads?.7:1),(Math.random()-.5)*w.k*.7);h.guns.bang(this.C.o,this.C.d,k,this.ads?2:1);h.soc.h.shake(w.p>1||w.sc?.3:.1);h.buzz(w.a?18:40);if(!w.rk&&k!=='rev')h.shell(this.C.m[k]);L.alarm(14);
    if(w.rk){this.sv=1;const f=c.getWorldDirection(DV),o={x:c.position.x+f.x*2.6,y:c.position.y+f.y*2.6,z:c.position.z+f.z*2.6};h.rocket(this.C.o,this.trace(o,f,w.L));if(!L.w)this.crime(1,'تەقەت کرد');this.ui();if(this.n)this.load();return}
    const f=c.getWorldDirection(DV),o={x:c.position.x,y:c.position.y,z:c.position.z},skip=this.scope?.4:Math.max(.2,(m.x-o.x)*f.x+(m.y+1.4-o.y)*f.y+(m.z-o.z)*f.z);o.x+=f.x*skip;o.y+=f.y*skip;o.z+=f.z*skip;
    const sd=w.s*(this.ads?1:w.p>1?1.25:2.4)*(1+m.wk.v*.35)*[1,.7,.45][m.wk.stn]+this.sp;this.sp=Math.min(.05,this.sp+w.k*.35);const H=new Map();let car=null,cn=0,end=null;
    for(let i=0;i<w.p;i++){const a=Math.random()*6.283,e=Math.sqrt(Math.random())*sd,rx=-f.z,rz=f.x,l=hyp(rx,rz)||1,d={x:f.x+rx/l*Math.cos(a)*e-f.x*f.y/l*Math.sin(a)*e,y:f.y+l*Math.sin(a)*e,z:f.z+rz/l*Math.cos(a)*e-f.z*f.y/l*Math.sin(a)*e},R=this.trace(o,d,w.L,w.p>1);if(!end||R.a)end=R;
      if(R.a){const q=H.get(R.a)||{n:0,z:R.zone,d};q.n++;if(R.zone==='head'||q.z==='leg'||q.z==='arm')q.z=R.zone;H.set(R.a,q)}else if(R.car){car=R;cn++}else if(R.hit&&i<4){h.puff(R.x,R.y,R.z);h.hole(o,d,R)}}
    if(end)h.tracer(this.C.o,end);
    for(const[a,q]of H){const l=hyp(q.d.x,q.d.z)||1;this.mark(q.z);this.hurt(a,w.d*q.n,q.d.x/l,q.d.z/l,'shot',q.z)}if(car){this.mark('');h.carHit(car.car,w.c*cn,car)}if(!H.size&&!L.w)this.crime(1,'تەقەت کرد');this.ui();if(!this.mg(k)&&this.n)this.load()}
  /* what is hit first: a wall, the ground, a car or somebody, and where on the body */
  trace(o,d,L,near){const h=this.h,at=t=>({x:o.x+d.x*t,y:o.y+d.y*t,z:o.z+d.z*t});let T_=L,hit=false;
    for(let s=0;s<L;s+=6){const p=at(s),r=h.ray(p.x,p.y,p.z,d.x,d.y,d.z,6);if(r<5.98){T_=s+r;hit=true;break}let g=0;for(let q=2;q<=6;q+=2){const e=at(s+q);if(h.ground(e.x,e.z)>e.y){T_=s+q-1;g=1;break}}if(g){hit=true;break}}
    let R={hit};for(const c of h.cars()){if(!c.on||Math.abs(c.x-o.x)>L||Math.abs(c.z-o.z)>L)continue;const x=c.x-o.x,z=c.z-o.z,al=x*d.x+z*d.z;if(al<-8||Math.abs(x*d.z-z*d.x)>c.hl+1)continue;for(const b of h.carBox(c)){const t=box(b,o,d);if(t<T_+.35){T_=t;R={car:c,hit:true}}}}
    const P=h.town.P,X=[];for(const a of h.town.L){if(!this.can(a))continue;const x=a.w.x-o.x,z=a.w.z-o.z,al=x*d.x+z*d.z;if(al<-1.5||al>T_+1.5||Math.abs(x*d.z-z*d.x)>1.4)continue;P.pose(a.p,0);const j=b=>P.at(b,[]),hd=j(BN.head);let best=1e9,zn='';const tr=(p,q,r,n)=>{const t=limb(o,d,p,q,r);if(t<best-(n==='chest'?.12:0)){best=t;zn=n}},nk=j(BN.neck),ux=hd[0]-nk[0],uy=hd[1]-nk[1],uz=hd[2]-nk[2],l=hyp(ux,uy,uz)||1;
      tr([hd[0]+ux/l*.03,hd[1]+uy/l*.03,hd[2]+uz/l*.03],[hd[0]+ux/l*.13,hd[1]+uy/l*.13,hd[2]+uz/l*.13],.125,'head');tr(j(BN.pelvis),nk,.19,'chest');for(const[p,q,s]of[[BN.tl,BN.cl,BN.fl],[BN.tr,BN.cr,BN.fr]]){tr(j(p),j(q),.095,'leg');tr(j(q),j(s),.075,'leg')}for(const[p,q,s]of[[BN.ual,BN.lal,BN.hal],[BN.uar,BN.lar,BN.har]]){tr(j(p),j(q),.065,'arm');tr(j(q),j(s),.06,'arm')}
      if(best<T_){T_=best;R={a,zone:zn,hit:true}}}
    return Object.assign(R,at(T_),{d:T_})}
  mark(z){const e=$('hm');e.className=z==='head'?'on hd':'on';e.dataset.z=ZN[z]||'';this.hm=.45;void e.offsetWidth}
  crime(n,t){if(this.time-this.cc<4&&n<2)return;this.cc=this.time;this.h.law.crime(n,t)}
  /* somebody is hit; how: fist, stone, shot, blast; zone: head kills, chest fells and wounds, leg makes him limp, arm spoils his aim */
  hurt(a,v,ux,uz,how,zone){if(!this.can(a))return;const h=this.h,s=h.soc,w=a.w,cop=this.cop(a),f=s.f,gun=how==='shot'||how==='blast';if(zone==='head')v=99;else if(zone==='leg'||zone==='arm')v*=zone==='leg'?.45:.35;a.hp=(a.hp??(cop?7:5))-v;h.sfx('hit',gun?.4:.35);h.buzz(25);if(how!=='fist'||a.hp<3)h.lf.spray(w.x,w.y+(w.st==='down'?.3:({head:1.62,leg:.6})[zone]||1.2),w.z,ux*1.6,.5,uz*1.6,gun?14:5,h.now());h.town.P.stain(a.p,clamp(1-a.hp/(cop?7:5),0,.8));
    if(s.hail===a)s.hail=null;if(a.hp<=0){this.kill(a,ux,uz,cop);return}s.say(a,W.ouch,1.8);
    if(w.st==='foot'){if(a.spot&&!a.act){s.take(a,null)}const fr=Math.sin(w.yaw)*ux+Math.cos(w.yaw)*uz<0;if(zone==='leg'){w.limp=1;w.stay=.4}else if(gun&&zone!=='arm'){w.slow=1;w.stay=rnd(4,8)}if(zone==='arm'&&a.hp>0){a.fc=Math.max(a.fc||0,2.6);if(cop)h.guns.down(a)}if(gun&&zone!=='arm'||a.hp<=2&&!gun){if(a.rk)for(const k of a.p.ik)k.w=0;const e=zone==='leg'?.7:how==='blast'?4:1.6;w.knock(ux*e,uz*e,how==='blast'?4:1,fr)}else{h.town.F.at(w.x,w.z);const o={x:w.x+ux*.2,z:w.z+uz*.2};h.town.F.push(o,w.y);w.x=o.x;w.z=o.z}}
    if(cop){h.law.alarm(20);h.law.join_(a);if(!(a.hc>this.time)){a.hc=this.time+9;this.h.law.crime(2,'لە پۆلیسێکت دا');s.say(a,W.cop,2.6)}return}
    if(a.gang)return;/* his quarrel with the player */if(f&&f.a===a){if(!f.fists)f.t0=s.time;f.fists++;f.next=Math.min(f.next,.9);if(w.st==='down'){f.cop=f.cop||s.time+rnd(6,10);s.over(f,'won')}return}
    const E=h.law.ev;if(E&&E.L.includes(a))return;s.rep(-.3);if(w.st==='down'){this.crime(1,gun?'تەقەت لە کەسێک کرد':'کەسێکت خستە زەوی');return}
    if(a.act&&!s.calm(a))return;if(!f&&how==='fist'&&a.k[0]!=='w'&&Math.random()<.55){s.begin(a,W.back,{fists:1,need:60});s.f.t0=s.time;s.f.next=.6}else{s.take(a,null);s.free(a,true);a.t=9;if(how!=='fist'||Math.random()<.5)this.crime(1,'لە کەسێکت دا')}}
  /* a car goes up */
  blast(x,y,z,r){for(const a of[...this.h.town.L]){if(!this.can(a))continue;const X=a.w.x-x,Z=a.w.z-z,d=hyp(X,Z);if(d<r&&Math.abs(a.w.y-y)<5)this.hurt(a,9*(1-d/r)+.5,X/(d||1),Z/(d||1),'blast')}}
  kill(a,ux,uz,cop){const h=this.h,s=h.soc,L=h.law,w=a.w,f=s.f;if(f&&(f.a===a||f.W.includes(a))){f.how='';s.close(f)}if(L.ev&&L.ev.L.includes(a))L.end();L.fallen(a);if(a.mate||a.spot)s.take(a,null);s.arms(a,false);a.act=a.sa=a.g=a.b=null;a.gang=a.law=a.res=a.keep=a.ev=0;a.st='dead';w.st==='down'||w.knock(ux*2.2,uz*2.2,1.2,Math.sin(w.yaw)*ux+Math.cos(w.yaw)*uz<0);w.dead=true;a.dt_=this.time;this.D.push(a);s.say_=s.say_.filter(q=>q.a!==a);
    if(cop){const G=h.guns.drop(a);if(G)this.loot.push({G,k:G.k,x:0,z:0,a,t:0});a.cop=0;a.clip=null;L.kills=(L.kills||0)+1;L.crime(3,'پۆلیسێکت کوشت');L.alarm(40);h.toast('پۆلیسێکت کوشت','چەکەکەی لە تەنیشتیەتی')}else{L.kills=(L.kills||0)+1;s.rep(-1);L.crime(2,'کەسێکت کوشت')}
    for(const b of h.town.L)if(s.calm(b)&&!this.cop(b)&&!b.ev&&hyp(b.w.x-w.x,b.w.z-w.z)<18){s.take(b,null);s.free(b,true);b.t=6}}
  /* a pistol on the ground, or the pockets of somebody who is down */
  near_(){const m=this.me;if(!m||!this.free_())return null;for(const q of this.loot)if(q.x&&hyp(q.x-m.x,q.z-m.z)<2)return['gun',q];for(const a of this.h.town.L)if(a.w.st==='down'&&!a.rob&&!a.kid&&hyp(a.w.x-m.x,a.w.z-m.z)<1.7)return['rob',a];return null}
  buttons(){const q=this.near_();return q?[q[0]==='gun'?['l:pick',ARM[q[1].k].n+' هەڵبگرە']:['l:rob','گیرفانی بگەڕێ']]:[]}
  do(k){const q=this.near_(),h=this.h;if(!q)return;if(q[0]==='gun'&&k==='pick'){const o=q[1];h.guns.scrap(o.G);this.loot.splice(this.loot.indexOf(o),1);this.add(o.k,ARM[o.k].m)}
    else if(q[0]==='rob'){const a=q[1],c=Math.round(rnd(1,7))*10;a.rob=1;h.soc.h.earn(c);h.sfx('coin');h.toast('+'+h.ku(c),'پارەی ناو گیرفانی');if(!a.w.dead)this.crime(1,'دزیت لە کەسێک کرد');h.law.trust(-2)}}
  /* a weapon or bullets for one; it goes to the hands if one of the two places is free */
  add(k,n){const A=this.A,has=A.own[k]!==undefined;A.own[k]=(A.own[k]|0)+n;this.sv=1;this.h.sfx('check');this.h.toast(ARM[k].n,(has?'+ فیشەک: ':'فیشەک: ')+fa(n));if(!has&&!A.sl.includes(k)){const i=A.sl.findIndex(q=>!q);if(i>=0||A.sl.length<2)A.sl[i>=0?i:A.sl.length]=k}this.ui()}
  /* k goes to place i (0, 1); what was there goes into the bag */
  put(k,i){const A=this.A,j=A.sl.indexOf(k);if(j>=0)A.sl[j]=j===i?null:A.sl[i]||null;if(j!==i)A.sl[i]=k;this.i=0;this.ads=0;this.re=0;this.rest();this.sv=1;this.ui()}
  /* the bag: two = at hand, bag = the rest, shop = what he does not have; [key, name, bullets, price, price of a magazine] */
  list(){const A=this.A,q=k=>{const w=ARM[k];return{k,n:w.n,b:A.own[k]|0,m:w.m,$:w.$,a:w.$a,sc:this.sc(k),fit:fits(k).map(i=>({i,n:SC[i].s,$:A.att[i]?0:SC[i].$})),own_:w.sc}},K=Object.keys(ARM);return{two:[0,1].map(i=>A.sl[i]&&A.own[A.sl[i]]!==undefined?q(A.sl[i]):null),bag:K.filter(k=>A.own[k]!==undefined&&!A.sl.includes(k)).map(q),shop:K.filter(k=>A.own[k]===undefined).map(q)}}
  /* what C carries, at once (the bag is open) */
  dress(){const o=Object.keys(this.A.own).length>0;this.C.fx=0;this.C.set(this.me.rd.p,this.cur,this.A.sl.find((k,i)=>k&&i!==this.i-1),o);for(const k of this.A.sl)if(k)this.C.fit(k,ARM[k].sc?'':this.sc(k))}
  press(c){const[q,k,i]=c.split(':'),w=ARM[k];if(q==='sc'){const A=this.A;if(i&&!A.att[i]){if(!this.h.buy(SC[i].$)){this.h.sfx('no');this.h.toast('پارەت بەش ناکات',this.h.ku(SC[i].$));return}A.att[i]=1;this.h.sfx('buy')}else this.h.sfx('tap');A.sc[k]=i||'';this.C.fit(k,this.sc(k));this.h.save();return}if(q==='s0'||q==='s1')this.put(k,+q[1]);else if(q==='o')this.put(k,this.A.sl.indexOf(k));else{const p=q==='a'?w.$a:w.$;if(!this.h.buy(p)){this.h.sfx('no');this.h.toast('پارەت بەش ناکات',this.h.ku(p));return}this.h.sfx('buy');this.add(k,q==='a'?w.m:w.m*2)}this.h.save()}
  /* arrested or dead: the two at hand are gone, what is in the bag stays */
  disarm(){const A=this.A;if(!this.armed)return;for(const k of A.sl)if(k){delete A.own[k];delete this.mag[k]}A.sl=[null,null];this.i=0;this.ads=0;this.re=0;this.rest();this.sv=1;this.ui()}
  ui(){const A=this.A,st=this.me?this.me.wk.stn:0,k=[this.i,A.sl.join('/'),A.sl.map(q=>q?this.mg(q)+'/'+A.own[q]:'').join(),this.ads,this.re>0,st].join();if(k===this.k_)return;this.k_=k;const o=this.out;$('fz').hidden=$('fl').hidden=!o;$('fs').hidden=o;$('fz').classList.toggle('on',!!this.ads);$('fl').classList.toggle('on',this.re>0);$('fc').classList.toggle('on',st===1);$('fp').classList.toggle('on',st===2);
    for(const i of[1,2]){const e=$('w'+i),g=A.sl[i-1];e.classList.toggle('on',this.i===i);if(e.g_!==g){e.g_=g;e.firstElementChild.getContext('2d').clearRect(0,0,220,72);if(g)gunIcon(e.firstElementChild,g);e.children[1].textContent=g?ARM[g].n:'بەتاڵ'}e.lastElementChild.innerHTML=g?(this.re>0&&this.i===i?'…':fa(this.mg(g)))+'<i>/'+fa((A.own[g]|0)-this.mg(g))+'</i>':''}
    for(const i of['fa','fa2']){$(i).classList.toggle('gun',o);$(i).setAttribute('aria-label',o?'تەقە':'لێبدە')}}
  update(dt,me){this.me=me;this.time+=dt;this.cd-=dt;const h=this.h,b=this.b,p=me.rd.p,ik=p.ik,s=h.soc,G=h.guns,C=this.C;this.ui();
    if(this.sv&&(this.st_=(this.st_||0)-dt)<0){this.st_=2;this.sv=0;h.save()}if(me.dead)this.disarm();
    const ok=this.ok=this.free_();$('fk').hidden=!(me.foot&&h.ready());C.gone=!me.foot;C.set(p,this.cur,this.A.sl.find((k,i)=>k&&i!==this.i-1),Object.keys(this.A.own).length>0);for(const k of this.A.sl)if(k)C.fit(k,ARM[k].sc?'':this.sc(k));
    if(!ok){if(b)this.b=null;this.ads=0;if(this.out&&!this.off){this.off=1;if(!me.dead&&me.wk.st!=='climb')this.rest()}}else this.off=0;
    me.wk.busy=ok&&(this.out||!!b);this.sp*=Math.exp(-dt*5);if(this.re>0&&(this.re-=dt)<=0){this.re=0;if(this.ra){this.ads=1;this.ra=0}this.mag[this.cur]=Math.min(this.W.m,this.n)}
    me.wk.face=this.face;const sc=this.scope;if(sc!==this.sc_){this.sc_=sc;$('scp').hidden=!sc;$('scp').className=this.opt}const dt_=ok&&this.ads&&this.opt==='dot'&&this.e>.8;if($('rdt').hidden===dt_)$('rdt').hidden=!dt_;
    if(ok&&ik&&b){b.t+=dt;const a=b.a;if(b.k==='stone'){const u=clamp(b.t/.3,0,1),f=clamp((b.t-.3)/.16,0,1),l=clamp((b.t-.55)/.2,0,1);s.arm(p,ik,.3-.16*f,1.32+.42*u-.42*f*f,.1-.32*u+.86*f,Math.min(1,u*2)*(1-l));if(!b.done&&b.t>.38){b.done=1;const y=me.wk.yaw,q=a&&this.can(a)&&h.town.L.includes(a)?{x:a.w.x,y:a.w.y,z:a.w.z,vx:Math.sin(a.w.yaw)*a.w.v,vz:Math.cos(a.w.yaw)*a.w.v}:{x:me.x+Math.sin(y)*14,y:me.y,z:me.z+Math.cos(y)*14,vx:0,vz:0};h.stones.fly({w:me.wk,p,g:a||0,mine:1},q,hyp(q.x-me.x,q.z-me.z))}if(b.t>.75){this.b=null;this.rest();this.cd=.25}}
      else{if(b.low){const r=Math.sin(clamp(b.t/.42,0,1)*Math.PI);s.arm(p,ik,b.l?-.12:.12,1-.25*r,.25+.4*r,Math.min(1,r*2))}else s.blow(p,ik,b);if(!b.done&&b.t>.2){b.done=1;if(a&&this.can(a)&&h.town.L.includes(a)){const x=a.w.x-me.x,z=a.w.z-me.z,d=hyp(x,z)||1;if(d<1.8)this.hurt(a,1,x/d,z/d,'fist')}else h.sfx('jump',.5)}if(b.t>.45){this.b=null;this.rest()}}}
    else if(ok&&ik&&this.out){C.dry=this.cur==='rpg'&&!this.mg(this.cur)&&!(this.re>0&&this.re<this.W.t*.5);C.hands(me.rd,p,p.yaw,-h.pitch(),dt,this.up?1:0,this.re>0?1-this.re/this.W.t:0);if(this.hold&&this.W.a&&this.cd<=0)this.shoot()}
    /* the cross in the middle: it opens with every shot */const e=$('aim'),on=ok&&this.out&&!this.ads;if(e.hidden===on)e.hidden=!on;if(on){const g=(5+(this.W.s*(this.ads?1:2.4)*(1+me.wk.v*.35)*[1,.7,.45][me.wk.stn]+this.sp)*420)|0;if(g!==this.g_){this.g_=g;e.style.setProperty('--g',g+'px')}}if(this.hm>0&&(this.hm-=dt)<=0)$('hm').className='';
    for(let i=this.loot.length-1;i>=0;i--){const o=this.loot[i];o.t+=dt;if(!o.x&&o.t>.7){const w=o.a.w;o.x=w.x+.55;o.z=w.z+.35;o.G.position.set(o.x,h.ground(o.x,o.z)+.03,o.z);o.G.rotation.set(0,rnd(0,6),Math.PI/2)}if(o.t>240||hyp(o.G.position.x-me.x,o.G.position.z-me.z)>130){G.scrap(o.G);this.loot.splice(i,1)}}
    /* blood under the dead; after a while they are taken away */for(let i=this.D.length-1;i>=0;i--){const a=this.D[i];if(!h.town.L.includes(a)){this.D.splice(i,1);continue}if(!a.pl&&a.w.rest>.1){a.pl=1;h.lf.mark(a.w.x,a.w.z,a.w.y,.15,0,1.1,.26)}const d=hyp(a.w.x-me.x,a.w.z-me.z);if((this.time-a.dt_>70||this.D.length>6)&&d>30||this.time-a.dt_>240){h.town.drop(a);this.D.splice(i,1)}}}
}

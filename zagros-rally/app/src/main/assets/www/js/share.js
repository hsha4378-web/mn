/* One world for all who play together: the same cars in the traffic, the same people in the streets, the same vehicles left standing.
   Every car and person belongs to one phone, the one that made it. That phone moves it and tells the others five times a second (NET 'w'), only what is near them; there it is a "ghost" (t.gh, a.gh)
   which follows the news. Whoever touches a ghost (drives into it, talks to it, gets in) takes it over: the number of the owner's change (gv) goes up, and the higher number counts.
   When the owner is far away, or gone, one who is near takes over too. What stands at a fixed place (parked cars, sellers, animals) comes from the place itself and is alike anyway. Everything that arrives is checked. */
const hyp=Math.hypot,num=v=>Number.isFinite(v),ang=a=>Math.atan2(Math.sin(a),Math.cos(a)),r1=v=>Math.round(v*10)/10,r2=v=>Math.round(v*100)/100,clamp=(v,a,b)=>Math.min(b,Math.max(a,v));
export const seeded=s=>{s|=0;return()=>{s=s+0x6D2B79F5|0;let t=Math.imul(s^s>>>15,1|s);t=t+Math.imul(t^t>>>7,61|t)^t;return((t^t>>>14)>>>0)/4294967296}};
export const hash=(...L)=>{let h=2166136261;for(const c of L.join('_'))h=Math.imul(h^c.charCodeAt(0),16777619);return h^h>>>13};
export const newId=()=>1+Math.random()*2147483000|0;
const CAR=340,MAN=112,EACH=200,HEX=/^#[0-9a-f]{6}$/i;
export class Share{
  /* h: net(), tr, town, P, time(), kinds(k), slot(k,col,x,y,z), free(t), wreck(t,v), adopt(t), hidden(x,z), weak(), wd (ids of parked cars that are gone → time), pk, car(k,col), solid(q,dt), unsolid(q), wheels, scene, foot(), hitMe */
  constructor(h){this.h=h;this.G=new Map;this.left=[];this.x=new Map;this.at=0;this.on=false}
  id(t){if(!t.gid){t.gid=newId();t.gv=0}return t.gid}
  /* a car that is a player's own from now on */
  taken(t){if(t.gid)this.x.set(t.gid,performance.now())}
  /* who gives way when two have the same: the one who made the room counts first, then the lower name */
  first(p){const n=this.h.net();return!n.host&&(p.id===n.hostId||p.id<n.me)}
  near(R){const n=this.h.net(),P=this.h.P;return n&&n.on?n.list().filter(p=>p.s&&hyp(p.x-P.x,p.z-P.z)<R):[]}
  /* is another one here who makes the things that are there only once (the bus)? */
  led(){return this.on&&this.near(400).some(p=>p.wt&&this.first(p))}
  /* as many as the weakest phone nearby can bear: the same number for all */
  cap(i,n){this.wn=this.wn||[16,16];this.wn[i]=n;if(this.on)for(const p of this.near(i?130:400))if(p.wn)n=Math.min(n,p.wn[i]);return n}
  /* is one of the others so near that nothing may appear there out of nothing? */
  seen(x,z,d){if(!this.on)return false;for(const p of this.h.net().list())if(p.s&&hyp(p.x-x,p.z-z)<d)return true;return false}
  /* ——— telling ——— */
  tell(q,now){const h=this.h,P=h.P,C=[],F=[],L=[],K=[],near=hyp(q.x-P.x,q.z-P.z)<700,T=h.time();
    if(near){for(const t of h.tr){if(!t.on||t.gh)continue;const d=hyp(t.x-q.x,t.z-q.z);if(d>CAR)continue;if(t.car){if(L.length<5&&d<260){const o=t.car.o,r=o.quaternion;L.push([this.id(t),t.car.k,'#'+t.car.u.uCol.value.getHexString(),r2(o.position.x),r2(o.position.y),r2(o.position.z),r2(r.x),r2(r.y),r2(r.z),r2(r.w)])}continue}
        if(t.pk&&!t.wreck)continue;const busy=t.halt||t.ask||t.law||t.rt||t.hold>T,i=t.u.uInd.value,e=[this.id(t),t.gv|0,t.k,'#'+t.u.uCol.value.getHexString(),r2(t.x),r2(t.y),r2(t.z),r2(Math.atan2(-t.hx,-t.hz)),r1(t.wreck?t.v.v:t.sp),(t.u.uBrake.value?1:0)|(i>0?2:0)|(i<0?4:0)|(t.empty||t.pk?8:0)|(!busy&&!t.wreck&&d<200&&hyp(t.x-P.x,t.z-P.z)>300?16:0)|(t.wreck?32:0),r2(t.v?t.v.dmg:0)];if(t.wreck){const r=t.o.quaternion;e.push(r2(r.x),r2(r.y),r2(r.z),r2(r.w))}C.push(e)}
      for(const a of h.town.L){if(a.gh||a.st==='out'||a.r||a.seat||a.p.vis===false)continue;const p=a.p,w=a.w,d=hyp(p.x-q.x,p.z-q.z);if(d>MAN)continue;const dn=w.st==='down';F.push([this.id(a),a.gv|0,p.k,p.sd|0,r2(p.x),r2(p.y),r2(p.z),r2(p.yaw),r2(w.v||0),p.cur||'go',(a.sit?1:0)|(a.act||a.keep?2:0)|(dn?4:0)|(!a.act&&!a.keep&&!dn&&d<60&&hyp(p.x-P.x,p.z-P.z)>(a.kp?50:100)?8:0)|(a.pri?16:0),a.spot&&a.st==='spot'?String(a.spot):'',a.kp|0,dn&&w.a?r2(w.a.t):0])}
      for(const[id,t]of h.wd)if(T-t<150&&K.length<30)K.push([id,Math.max(0,Math.round(T-t))])}
    const X=[...this.x.keys()].slice(-8);h.net().world(q,{T:Math.round(h.clock()*10)/10,n:this.wn||[16,16],C,F:F.slice(0,70),L,K,X})}
  /* ——— hearing ——— */
  got(p,m){if(!p||!p.s||p.off===undefined||!num(m.T))return;const now=performance.now(),at=clamp(m.T+p.off,now-2000,now+50),h=this.h,T=h.time(),A=v=>Array.isArray(v)?v:[];p.wt=now;if(Array.isArray(m.n)&&m.n.length===2&&m.n.every(num))p.wn=[clamp(m.n[0]|0,4,20),clamp(m.n[1]|0,5,40)];
    for(const id of A(m.X)){const t=this.G.get(id);if(t&&t.gid===id&&t.on&&!t.car&&t.v!==h.veh())h.free(t)}
    for(const e of A(m.C).slice(0,30))if(Array.isArray(e)&&this.ok(e,[0,1,4,5,6,7,8,9,10])&&h.kinds(e[2])&&HEX.test(e[3]))this.carIn(p,e,at,now);
    for(const e of A(m.F).slice(0,70))if(Array.isArray(e)&&this.ok(e,[0,1,3,4,5,6,7,8,10,12,13])&&typeof e[2]==='string'&&typeof e[9]==='string'&&typeof e[11]==='string')this.manIn(p,e,at,now);
    for(const e of A(m.K).slice(0,30))if(Array.isArray(e)&&typeof e[0]==='string'&&num(e[1])){const id=e[0].slice(0,40),s=T-clamp(e[1],0,150);if(!(h.wd.get(id)>=s-2)){h.wd.set(id,s);const t=h.pk.find(t=>t.on&&t.id===id&&!t.wreck&&!t.car);if(t&&t.v!==h.veh())h.free(t)}}
    /* what he left standing somewhere */const W=new Set;for(const e of A(m.L).slice(0,5))if(Array.isArray(e)&&this.ok(e,[0,3,4,5,6,7,8,9])&&HEX.test(e[2])&&typeof e[1]==='string'){const id=e[0];W.add(id);let q=this.left.find(q=>q.id===id);if(q&&q.kk!==e[1]){this.unleave(q);q=null}if(!q){if(this.left.length>12)continue;const c=h.car(e[1],e[2]);q={id,p,kk:e[1],car:c,v:0,q:[0,0,0,1],yaw:0};this.left.push(q)}q.p=p;q.x=e[3];q.y=e[4];q.z=e[5];const l=hyp(e[6],e[7],e[8],e[9])||1;q.q=[e[6]/l,e[7]/l,e[8]/l,e[9]/l];q.yaw=Math.atan2(2*(q.q[0]*q.q[2]+q.q[3]*q.q[1]),1-2*(q.q[0]**2+q.q[1]**2))}
    for(const q of[...this.left])if(q.p===p&&!W.has(q.id))this.unleave(q)}
  ok(e,L){for(const i of L)if(!num(e[i]))return false;return true}
  unleave(q){this.h.unsolid(q);this.h.scene.remove(q.car.o);q.car.dispose();this.left=this.left.filter(o=>o!==q)}
  /* is this news about o worth more than what is known? */
  newer(p,o,v){if(!o.gh)return v>o.gv||v===o.gv&&this.first(p);if(o.gh.p===p)return true;return v>o.gv||!o.gh.p.open}
  carIn(p,e,at,now){const h=this.h,P=h.P,id=e[0];let t=this.G.get(id);if(t&&(t.gid!==id||!t.on))t=null;const d=hyp(e[4]-P.x,e[6]-P.z);if(t){if(t.car||t.v===h.veh()||!this.newer(p,t,e[1]))return;if(!t.gh){if(t.pk){h.free(t);t=null}else h.still(t)}}
    if(!t){if(d>CAR)return;t=h.slot(e[2],e[3],e[4],e[5],e[6],e[7]);if(!t)return;t.gid=id;this.G.set(id,t)}
    if(!t.gh||t.gh.p!==p)t.gh={p,S:[]};t.gv=e[1];const g=t.gh;g.t=now;g.fl=e[9];g.dmg=clamp(e[10],0,1);const S=g.S;if(S.length&&at<=S[S.length-1].at)return;let q=null;if(e[9]&32&&this.ok(e,[11,12,13,14])){const l=hyp(e[11],e[12],e[13],e[14])||1;q=[e[11]/l,e[12]/l,e[13]/l,e[14]/l]}S.push({at,x:e[4],y:e[5],z:e[6],yaw:e[7],v:clamp(e[8],0,60),q});if(S.length>5)S.shift();if(e[9]&16&&d<220)this.takeCar(t)}
  manIn(p,e,at,now){const h=this.h,P=h.P,W=h.town,id=e[0],sp=e[11].slice(0,48),d=hyp(e[4]-P.x,e[6]-P.z);let a=this.G.get(id);if(a&&!W.L.includes(a))a=null;if(a){if(!this.newer(p,a,e[1]))return;if(!a.gh&&a.act&&!(e[10]&2)){a.gv=e[1]+1;return}}
    if(!a){if(d>(h.weak()?70:MAN)||W.L.length>(h.weak()?34:70)||!W.on)return;if(sp){const b=W.L.find(b=>b.spot===sp);if(b){if(b.gh||b.act||!this.first(p))return;W.drop(b)}}
      if(!W.P.t[h.who(e[2])])return;a=W.add(h.who(e[2]),e[4],e[5],e[6],e[7],e[3]|0);if(!a)return;a.gid=id;this.G.set(id,a);if(sp){a.spot=sp;W.used.add(sp);a.p.sc=1;a.home=[e[4],e[5],e[6],e[7]]}}
    if(!a.gh||a.gh.p!==p){this.loose(a);a.gh={p,S:[]}}const g=a.gh;a.gv=e[1];g.t=now;a.st=g.st=sp?'spot':'walk';if(!sp&&a.spot){W.used.delete(a.spot);a.spot=null}a.sit=e[10]&1;a.kp=sp?e[12]|0:0;a.pri=!!(e[10]&16);a.busy=!!(e[10]&2);g.fl=e[10];g.ct=clamp(e[13],0,9);g.clip=W.P.clip[e[9]]?e[9]:'go';const S=g.S;if(S.length&&at<=S[S.length-1].at)return;S.push({at,x:e[4],y:e[5],z:e[6],yaw:e[7],v:clamp(e[8],0,8)});if(S.length>5)S.shift();if(e[10]&8&&d<70)this.takeMan(a)}
  loose(a){if(a.mate){a.mate.mate=null;a.mate.t=0;a.mate=null}a.act=null;a.tr=null;a.dt=0;if(a.w.st==='down')a.w.st='foot';a.e=null}
  /* ——— taking over ——— */
  takeCar(t){t.gh=null;t.gv=(t.gv|0)+1;return this.h.adopt(t)}
  takeMan(a){const g=a.gh;a.gh=null;a.busy=false;a.gv=(a.gv|0)+1;if(g.fl&4&&g.dn){a.w.st='foot'}a.e=null;if(!a.spot&&a.st==='walk'&&!(a.w.v>.2)&&a.p.cur!=='go'){a.st='wait';a.t=4}else if(a.spot)a.clip=a.p.cur;a.next=20}
  /* where it was a moment ago */
  pos(g){const S=g.S,n=S.length;if(!n)return null;const t=performance.now()-(g.p.dl||150)-150,o=g.o||(g.o={});let i=n-1;while(i>0&&S[i].at>t)i--;const a=S[i],b=S[i+1];if(!b||t<=a.at){const e=b?0:clamp((t-a.at)/1000,0,.3);o.x=a.x+(g.vx||0)*e;o.z=a.z+(g.vz||0)*e;o.y=a.y;o.yaw=a.yaw;o.v=a.v;o.q=a.q;return o}
    const h=b.at-a.at,u=(t-a.at)/h;if(hyp(b.x-a.x,b.z-a.z)>25){Object.assign(o,b);g.vx=g.vz=0;return o}g.vx=(b.x-a.x)/h*1000;g.vz=(b.z-a.z)/h*1000;o.x=a.x+(b.x-a.x)*u;o.y=a.y+(b.y-a.y)*u;o.z=a.z+(b.z-a.z)*u;o.yaw=a.yaw+ang(b.yaw-a.yaw)*u;o.v=a.v+(b.v-a.v)*u;o.q=u>.5?b.q:a.q;return o}
  /* a person of another phone; false = from now on mine */
  man(a,dt,c){const g=a.gh,w=a.w,p=a.p,P=this.h.town.P;if(a.busy&&w.st!=='down')a.act=null,a.dt=0;let mine=a.act||a.dt>0||a.st!==g.st||w.st==='down'&&!g.dn;if(!mine&&!g.dn)for(const v of c.cars)if(v.me&&v.sp>1.6){const ex=w.x-v.x,ez=w.z-v.z;if(Math.abs(ex*v.hx+ez*v.hz)<v.hl+.4+v.sp*.04&&Math.abs(-ex*v.hz+ez*v.hx)<v.hw+.3&&Math.abs(w.y-v.y)<1.6)mine=true}if(mine){this.takeMan(a);return false}
    const q=this.pos(g);if(!q)return true;w.x=q.x;w.y=q.y;w.z=q.z;w.yaw=q.yaw;w.v=q.v;w.sy=0;p.lean=0;if(g.fl&4){if(!g.dn){g.dn=1;w.st='down'}const l=P.play(p,g.clip==='upb'?'upb':'up',.18,{t:g.ct,sp:0});l.t+=(g.ct-l.t)*Math.min(1,dt*8)}else{if(g.dn){g.dn=0;w.st='foot'}if(g.clip==='go'||q.v>.12){p.fd=.18;P.go(p,q.v)}else if(p.cur!==g.clip)P.play(p,g.clip,.3)}w.show(dt);p.hy*=1-Math.min(1,dt*3);return true}
  /* a car of another phone; false = from now on mine */
  car(t){const g=t.gh,T=this.h.time();if((t.halt||t.ask||t.law||t.rt||t.hold>T)&&!(g.fl&32))return!this.takeCar(t);const q=this.pos(g);if(!q)return true;t.x=q.x;t.y=q.y;t.z=q.z;t.sp=q.v;t.hx=-Math.sin(q.yaw);t.hz=-Math.cos(q.yaw);t.empty=!!(g.fl&8);t.wreck=g.fl&32?Math.max(.01,t.wreck||0):0;const u=t.u;u.uBrake.value=g.fl&1;u.uInd.value=g.fl&2?1:g.fl&4?-1:0;u.uHurt.value=g.dmg;const o=t.o;o.position.set(t.x,t.y,t.z);if(q.q)o.quaternion.set(...q.q);else this.h.lie(t);const r=o.quaternion;t.v.v=t.wreck?q.v:0;t.v.up=1;t.v.b.setTranslation(o.position,false);t.v.b.setRotation({x:r.x,y:r.y,z:r.z,w:r.w},false);return true}
  /* ——— every frame ——— */
  update(dt){const n=this.h.net(),h=this.h,on=!!(n&&n.on),now=performance.now();if(!on){if(!this.on)return;this.on=false;for(const t of h.tr)if(t.on&&t.gh)this.takeCar(t);for(const a of[...h.town.L])if(a.gh)a.busy?h.town.drop(a):this.takeMan(a);for(const q of[...this.left])this.unleave(q);this.G.clear();return}
    this.on=true;for(const q of this.left){q.car.o.position.set(q.x,q.y,q.z);q.car.o.quaternion.set(...q.q);h.solid(q,dt)}
    if(now-this.at<EACH)return;this.at=now;for(const[k,t]of this.x)if(now-t>3000)this.x.delete(k);
    for(const t of h.tr)if(t.on&&!t.gh&&!t.car)this.G.set(this.id(t),t);for(const a of h.town.L)if(!a.gh)this.G.set(this.id(a),a);if(this.G.size>400)for(const[k,o]of this.G)if(o.gid!==k||!(o.on||h.town.L.includes(o)))this.G.delete(k);
    for(const p of n.list())if(p.s)this.tell(p,now);
    /* what the owner no longer speaks of is gone; if the owner himself is silent, one of the others goes on with it */
    const lost=g=>now-g.t<800?0:g.p.open&&now-(g.p.wt||0)<700?1:now-g.t>1600?2:0;
    for(const t of h.tr)if(t.on&&t.gh){const l=lost(t.gh);if(l===1||l&&hyp(t.x-h.P.x,t.z-h.P.z)>200)h.free(t);else if(l)this.takeCar(t)}
    for(const a of[...h.town.L])if(a.gh){const l=lost(a.gh),d=hyp(a.w.x-h.P.x,a.w.z-h.P.z);if(l===1||l&&(a.busy||d>90)||d>140)h.town.drop(a);else if(l)this.takeMan(a)}for(const q of[...this.left])if(!q.p.open)this.unleave(q);
    /* two crowds in one place are too many: the one who gives way takes his own away where nobody looks */
    if(this.near(400).some(p=>p.wn&&this.first(p))){const L=h.tr.filter(t=>t.on&&!t.pk&&!t.pt&&!t.wreck);if(L.length>this.cap(0,this.wn[0])){const t=L.filter(t=>!t.gh&&!t.car&&!t.halt&&!t.ask&&!t.law&&!t.rt&&!(t.hold>h.time())&&!this.seen(t.x,t.z,45)&&h.hidden(t.x,t.z)).sort((a,b)=>hyp(b.x-h.P.x,b.z-h.P.z)-hyp(a.x-h.P.x,a.z-h.P.z))[0];if(t)h.free(t)}}
    if(this.near(130).some(p=>p.wn&&this.first(p))){const W=h.town,L=W.L.filter(a=>!a.kp);if(L.length>this.cap(1,this.wn[1])+2){const a=L.find(a=>!a.gh&&!a.act&&!a.keep&&a.st!=='out'&&!a.seat&&!this.seen(a.w.x,a.w.z,14)&&h.hidden(a.w.x,a.w.z));if(a)W.drop(a)}}}
}

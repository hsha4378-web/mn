// The people of the town: they walk along the streets, stop, talk and sit, step out of the way of cars, and get up again when knocked down.
import {clamp,lerp,smooth} from './gfx.js';
import {Walker,RAD} from './walk.js';
import {Rider} from './rider.js';
const rnd=(a,b)=>a+Math.random()*(b-a),pick=a=>a[Math.random()*a.length|0],ang=a=>Math.atan2(Math.sin(a),Math.cos(a));
export const MEN=['m1','m2','m3','m4','m5','k1','k2','k3'],WOMEN=['w1','w2','w3','w4'],KIDS=['b1','b2','g1'],ALLP=[...MEN,...WOMEN,...KIDS];
const TOP=['#e8e6df','#2b3550','#6b2a2a','#3d5a45','#8a8f98','#1f2226','#b9a27a','#4a6f96','#7a4b2a','#c8ccd2','#55306b','#a33a34'],BOT=['#23262c','#3a4356','#5a4c3c','#7d7464','#2d3a33','#474a50','#8b7f6a'];
const O={},stub={clear(){},L:{},R:{},F:{},G:{}},rare={k1:1,k2:1,k3:1,m4:1,m5:1};
export class Town{
  constructor(P,F,w){this.P=P;this.F=F;this.w=w;this.L=[];this.t=0;this.snd=()=>{};this.n=0;this.used=new Set()}
  clear(){for(const a of this.L){if(a.r)a.r.stand();this.P.del(a.p)}this.L=[];this.used.clear()}
  drop(a){const i=this.L.indexOf(a);if(i<0)return;if(a.r&&a.r.car)return;this.L.splice(i,1);this.P.del(a.p);if(a.spot)this.used.delete(a.spot);if(a.mate){a.mate.mate=null;a.mate=null}}
  body(k,x,y,z,yaw){const P=this.P;k=k||pick(Math.random()<.85?MEN:WOMEN);if(!P.t[k]){const L=Object.keys(P.t).filter(k=>!KIDS.includes(k));k=pick(L)}const kid=KIDS.includes(k),c=rare[k]||kid?[]:Math.random()<.72?[pick(TOP),pick(BOT)]:[];const p=P.add(k,x,y,z,yaw,...c);if(!p)return null;p.gait=WOMEN.includes(k)?['walkw','jog','run']:k==='m4'?['slow','jog','run']:Math.random()<.45?['walk2','jog','run']:['walk','jog','run'];return p}
  add(k,x,y,z,yaw){const p=this.body(k,x,y,z,yaw);if(!p)return null;const a={p,k,w:new Walker(this.P,p,stub,this.F),st:'walk',t:0,sp:k==='m4'?rnd(.75,.95):rnd(1.05,1.5),of:rnd(.35,.72),next:rnd(6,40),stuck:0,kid:KIDS.includes(k),lx:x,lz:z};a.w.snd=(n,v)=>{if(n!=='step')this.snd(n,v,a)};a.w.put(x,y,z,yaw);this.L.push(a);return a}
  /* somebody who has just got out of a car */
  leave(car,k,done,dr){const p=dr?dr.p:this.body(k,0,0,0,0);if(!p){done&&done();return null}const r=dr||new Rider(this.P,p),a={p,k:p.k,st:'out',t:0,sp:1.4,of:.5,next:60,stuck:0,r};r.gy=(x,z,y)=>{this.F.at(x,z);return this.F.floor(x,z,y,.7)};r.sit(car);a.w=new Walker(this.P,p,stub,this.F);a.w.snd=(n,v)=>{if(n!=='step')this.snd(n,v,a)};r.leave(()=>{a.r=null;p.ik=null;p.mod=null;p.after=null;const w=a.w;w.x=p.x;w.y=p.y;w.z=p.z;w.yaw=p.yaw;w.F.at(p.x,p.z);a.st='walk';this.join(a);a.sp=1.7;done&&done()},(n)=>this.snd(n,.7,a));this.L.push(a);return a}
  /* start along the nearest street, on the nearer side */
  join(a){const m=this.w.m,n=m.nearestRoad(a.w.x,a.w.z);a.e=n.e;a.s=n.s;m.along(n.e,n.s,O);a.q=(a.w.x-O.x)*-O.tz+(a.w.z-O.z)*O.tx<0?-1:1;a.dir=Math.random()<.5?1:-1}
  goal(a){const m=this.w.m,e=a.e;m.along(e,a.s,O);const of=(m.paved(O.i)?e.hw+m.walk(e)*a.of:Math.max(.5,e.hw-.2-a.of*.6))*a.q,w=m.bzw(O.x,O.z,-O.tz*a.q,O.tx*a.q,(a.of-.53)*1.5);if(w){a.tx=w[0];a.tz=w[1]}else{a.tx=O.x-O.tz*of;a.tz=O.z+O.tx*of}a.gx=O.tx*a.dir;a.gz=O.tz*a.dir}
  /* a short cut on foot, through gates and yards: from point to point, then on along the street */
  trail(a){const t=a.tr,P=t.P;let q=P[t.i];if(Math.hypot(q[0]+t.o-a.w.x,q[1]-a.w.z)<.9){t.i+=t.d;q=P[t.i];if(!q){a.tr=null;this.join(a);this.goal(a);return}}const l=Math.hypot(q[0]+t.o-a.w.x,q[1]-a.w.z)||1;a.tx=q[0]+t.o;a.tz=q[1];a.gx=(a.tx-a.w.x)/l;a.gz=(a.tz-a.w.z)/l}
  onTrail(c,near){const W=this.w.m.city&&this.w.m.city.walks;if(!W||!W.length||Math.random()>.3)return false;for(const P of W){const i=Math.random()*(P.length-1)|0,u=Math.random(),x=lerp(P[i][0],P[i+1][0],u),z=lerp(P[i][1],P[i+1][1],u),d=Math.hypot(x-c.x,z-c.z);if(d>95||d<(near?6:30)||this.L.filter(a=>a.tr&&a.tr.P===P).length>4)continue;this.F.at(x,z);const y=this.w.m.foot(x,z,1e4),D=Math.random()<.5?1:-1,q=P[D>0?i+1:i],a=this.add(pick(Math.random()<.74?MEN:WOMEN),x,y,z,Math.atan2(q[0]-x,q[1]-z));if(a){a.tr={P,i:D>0?i+1:i,d:D,o:rnd(-.35,.35)};this.join(a)}return true}return false}
  turn(a){const m=this.w.m,n=a.dir>0?a.e.b:a.e.a,L=m.N[n].e.filter(i=>i!==a.e.i&&m.E[i].k<4&&m.E[i].len>14);if(!L.length){a.dir=-a.dir;return}let b=null,bd=1e9;for(const i of L){const e=m.E[i],dir=e.a===n?1:-1,s=dir>0?Math.min(m.N[n].hw+2,e.len*.4):e.len-Math.min(m.N[n].hw+2,e.len*.4);m.along(e,s,O);for(const q of[-1,1]){const of=(e.hw+.6)*q,d=Math.hypot(O.x-O.tz*of-a.w.x,O.z+O.tx*of-a.w.z)*(.6+Math.random());if(d<bd){bd=d;b={e,dir,s,q}}}}a.e=b.e;a.dir=b.dir;a.s=b.s;a.q=b.q}
  /* a place on a pavement at some distance */
  spawn(c,near){if(this.onTrail(c,near))return;const m=this.w.m,a0=Math.random()*6.283,d=near?rnd(9,90):rnd(48,105);let x=c.x+Math.cos(a0)*d,z=c.z+Math.sin(a0)*d;/* in the bazaar most of them are there for the shops */if(m.bz(c.x,c.z)>.3&&Math.random()<.7){const s=Math.random()<.5?-d:d,o=Math.random()<.5?-9:9;x=c.x+.4695*s+.8829*o;z=c.z+.8829*s-.4695*o}const n=m.nearestRoad(x,z);if(!n||n.d>26||n.e.k>3||n.e.len<18||m.urban(x,z)<.42)return;m.along(n.e,clamp(n.s,3,n.e.len-3),O);const q=Math.random()<.5?-1:1,e=n.e,pv=m.paved(O.i),of=(pv?e.hw+m.walk(e)*.5:e.hw-.4)*q,W_=m.bzw(O.x,O.z,-O.tz*q,O.tx*q,0),X=W_?W_[0]:O.x-O.tz*of,Z=W_?W_[1]:O.z+O.tx*of,D=Math.hypot(X-c.x,Z-c.z);if(D<(near?7:36)||D>125)return;for(const b of this.L)if(Math.hypot(b.p.x-X,b.p.z-Z)<5)return;
    this.F.at(X,Z);const o={x:X,z:Z},y=m.foot(X,Z,1e4);this.F.push(o,y);const man=Math.random()<.74,k=pick(man?MEN:WOMEN),yaw=Math.atan2(O.tx,O.tz);const A=this.add(k,o.x,y,o.z,Math.random()<.5?yaw:yaw+Math.PI);if(!A)return;A.e=e;A.s=clamp(n.s,3,e.len-3);A.q=q;A.dir=Math.abs(ang(A.w.yaw-yaw))<1?1:-1;
    /* two who know each other */
    if(Math.random()<.24&&(pv||e.k<2)){const nx=O.tx*.92,nz=O.tz*.92,B=this.add(pick(man?MEN:WOMEN),o.x+nx,y,o.z+nz,0);if(B){B.e=e;B.s=A.s;B.q=q;B.dir=-A.dir;A.mate=B;B.mate=A;A.st=B.st='talk';A.t=B.t=rnd(25,90);A.w.yaw=Math.atan2(nx,nz);B.w.yaw=Math.atan2(-nx,-nz);this.P.play(A.p,'talk',0);this.P.play(B.p,Math.random()<.6?'listen':'chat',0)}}}
  /* places where something is going on: [x,y,z,yaw,kind] from the map */
  spots(c,N){/* first the places that live from their people (kind + 20: garden, bus stop), then the others */this.spot_(c,N,true);this.spot_(c,N,false)}
  spot_(c,N,pri){if(this.late&&!pri)return;let n=0;for(const o of this.w.tiles.values()){const S=o.r.sp;if(!S||!S.length||c.x<o.r.X-90||c.z<o.r.Z-90||c.x>o.r.X+346||c.z>o.r.Z+346)continue;for(let i=0;i<S.length;i+=5){const d=Math.hypot(S[i]-c.x,S[i+2]-c.z);if(d>95||d<(c.first?6:pri?14:26)||S[i+4]>20!==pri||pri&&d>60)continue;const id=o.r.key+'_'+i;if(this.used.has(id)||this.skip(id))continue;if(this.L.length>=N||++n>3)return;const kd=S[i+4]%20,K=KIND[kd]||KIND[1],a=this.add(pick(K.who),S[i],S[i+1],S[i+2],S[i+3]);if(!a)return;a.st='spot';a.pri=pri;a.spot=id;a.clip=pick(K.clip);a.sit=K.sit;this.used.add(id);a.w.y=S[i+1];a.home=[S[i],S[i+1],S[i+2],S[i+3]];this.P.play(a.p,a.clip,0);a.p.sc=1}}}
  /* somebody sounds a horn: whoever is on the road in front steps aside and looks round */
  honk(x,z,fx,fz,hw){for(const a of this.L){const w=a.w;if(w.st!=='foot'||a.st==='out'||a.sit&&a.st==='spot')continue;const ex=w.x-x,ez=w.z-z,f=ex*fx+ez*fz,s=-ex*fz+ez*fx;if(f<0||f>26||Math.abs(s)>hw+1.5+f*.03)continue;const q=s<0?-1:1;a.dodge=[-fz*q,fx*q];a.dt=.35+(hw+1.3-Math.abs(s))*.28+Math.random()*.2;if(a.st!=='walk'){a.st='flee';a.t=1.4;if(a.mate){a.mate.st='flee';a.mate.t=1.4;a.mate.mate=null;a.mate=null}}}}
  skip(id){let h=0;for(let i=0;i<id.length;i++)h=h*31+id.charCodeAt(i)|0;return(((h^h>>>13)*1274126177>>>0)%100)/100>this.crowd}
  /* c = {x,z,y,yaw,q,night,wet,cars:[{x,z,hx,hz,sp,hw,hl,me}],me:{x,z}|null} */
  update(dt,c){
    const P=this.P,F=this.F,m=this.w.m;this.t+=dt;const bz=m.bz(c.x,c.z),N=Math.round([9,17,27,38][c.q]*(m.city?1+.95*bz:.5)*(c.many||1-c.night*.55)*(1-c.wet*.5));this.N=N;this.late=c.ph===3;this.crowd=c.ph===undefined?lerp(.75,.25,Math.max(c.night,c.wet)):Math.min([.75,.5,.97,.3][c.ph],1-.7*c.wet);
    /* the day is over: whoever stood about goes home */if(this.late&&!c.first)for(const a of[...this.L])if(a.st==='spot'&&!a.act&&a.spot&&!a.pri&&Math.random()<dt*.25){const d=Math.hypot(a.w.x-c.x,a.w.z-c.z);if(a.sit){if(d>40)this.drop(a)}else{this.used.delete(a.spot);a.spot=null;a.st='walk';a.next=30}}
    if(c.first||(this.sp_=(this.sp_||0)-dt)<0){this.sp_=.35;for(let i=0;i<(c.first?46:1);i++){if(this.L.length<N)this.spots(c,Math.round(N*(.55-.04*bz)));if(this.L.length<N)this.spawn(c,c.first)}}
    for(let i=this.L.length-1;i>=0;i--){const a=this.L[i],w=a.w,p=a.p;if(a.st==='out'){a.r.update(dt);continue}const d=Math.hypot(w.x-c.x,w.z-c.z);if(d>(a.keep?175:135)||this.L.length>N+4&&d>70&&w.st!=='down'&&!a.keep){this.drop(a);continue}
      if(w.st==='down'){w.step(dt,0,0,0);a.lx=1e9;if(w.st==='foot'&&!a.act){a.st='flee';a.t=rnd(3,6);a.away=null;if(a.spot){this.used.delete(a.spot);a.spot=null}if(!a.e)this.join(a)}continue}
      /* cars: step aside in time, or be thrown */
      let dz_=null;for(const v of c.cars){const ex=w.x-v.x,ez=w.z-v.z;if(Math.abs(ex)+Math.abs(ez)>46||v.sp<1.6)continue;const f=ex*v.hx+ez*v.hz,s=-ex*v.hz+ez*v.hx;if(Math.abs(f)<v.hl+.25&&Math.abs(s)<v.hw+.2&&Math.abs(w.y-v.y)<1.6){if(v.sp>2.6){const fr=Math.sin(w.yaw)*v.hx+Math.cos(w.yaw)*v.hz<0;a.p.sc=1;w.st='foot';w.knock(v.hx*v.sp*.72-v.hz*Math.sign(s)*1.2,v.hz*v.sp*.72+v.hx*Math.sign(s)*1.2,1.5+Math.min(v.sp,24)*.13,fr);if(a.mate){a.mate.st='flee';a.mate.t=4;a.mate.mate=null;a.mate=null}if(v.hit)v.hit(a,v.sp);dz_=null}break}
        const T=(f-v.hl)/v.sp;if(f>0&&T<(v.me?1.35:1.1)&&Math.abs(s)<v.hw+.55){const q=s<0?-1:1;dz_=[-v.hz*q,v.hx*q]}}
      if(w.st==='down')continue;
      if(dz_&&!(a.sit&&a.st==='spot')){a.dodge=dz_;a.dt=.55;if(a.st==='talk'||a.st==='wait'||a.st==='spot'){a.st='flee';a.t=1.6;if(a.mate){a.mate.st='flee';a.mate.t=1.6;a.mate.mate=null;a.mate=null}}}
      let dx=0,dz=0,mg=0,run=false;
      /* js/social.js has a plan for this one */const pl=a.act&&!(a.dt>0)?a.act():0;if(!this.L.includes(a))continue;if(pl===null){w.v=0;p.fn_=1;w.show(dt);continue}
      if(pl){dx=pl[0];dz=pl[1];mg=pl[2];run=pl[3]}
      else if(a.dt>0){a.dt-=dt;dx=a.dodge[0];dz=a.dodge[1];mg=1;run=true}
      else if(a.st==='talk'||a.st==='wait'||a.st==='spot'){a.t-=dt;p.fn_=1;w.v=0;
        if(a.st==='spot'){if(c.me&&!a.sit&&d<4){const e=ang(Math.atan2(c.me.x-w.x,c.me.z-w.z)-w.yaw);p.hy+=(clamp(e,-1.1,1.1)*(Math.abs(e)<1.9?1:0)-p.hy)*Math.min(1,dt*4)}else p.hy*=1-Math.min(1,dt*3);w.show(dt);continue}
        if(a.t<0||a.st==='talk'&&!a.mate){a.st='walk';a.next=rnd(14,50);if(a.mate){a.mate.mate=null;a.mate.st='walk';a.mate=null}}else{if(a.st==='talk'&&Math.random()<dt*.12&&a.mate){const s=a.p.cur==='talk';P.play(a.p,s?'listen':'talk',.5);P.play(a.mate.p,s?'talk':'listen',.5)}w.show(dt);continue}}
      else{if(!a.e)this.join(a);const fl=a.st==='flee';if(fl){a.t-=dt;if(a.t<0){a.st='walk'}}if(a.tr)this.trail(a);else this.goal(a);let ex=a.tx-w.x,ez=a.tz-w.z,l=Math.hypot(ex,ez);const sp=fl?3.1:a.sp;if(!a.tr){if(l<2.2)a.s+=a.dir*Math.max(sp*1.05,.4)*dt;const lim=m.N[a.dir>0?a.e.b:a.e.a].hw+1.2,rem=a.dir>0?a.e.len-a.s:a.s;if(rem<Math.min(lim,a.e.len*.35))this.turn(a);}
        if(l>.05){dx=ex/l;dz=ez/l}mg=fl?.85:.08+.54*clamp((sp-.7)/.95,0,1);if(l<.5&&!fl)mg*=smooth(.05,.5,l);
        /* round the player and other people */
        for(const b of c.me?[c.me,...this.L]:this.L){if(b===a||b===a.mate)continue;const bx=(b.w?b.w.x:b.x)-w.x,bz=(b.w?b.w.z:b.z)-w.z,q=bx*bx+bz*bz;if(q>2.2||q<1e-4)continue;const f=bx*dx+bz*dz;if(f<=0)continue;const s=-bx*dz+bz*dx,k=(1.5-Math.sqrt(q))*.9*(s>0?-1:1);dx+=-dz*k;dz+=dx*k}const n=Math.hypot(dx,dz)||1;dx/=n;dz/=n;
        if((a.next-=dt)<0&&!fl){a.next=rnd(18,60);if(Math.random()<.6&&d<100){a.st='wait';a.t=rnd(4,13);P.play(p,pick(['look','phone','idle','arms','phone','drink']),.4);w.v=0;continue}}
        /* something in the way: try the other shoulder, then turn round */
        if((a.stuck+=dt)>1){const q=Math.hypot(w.x-a.lx,w.z-a.lz);a.stuck=0;a.lx=w.x;a.lz=w.z;if(q<.3){a.of=a.of>.55?rnd(.12,.35):rnd(.6,.95);if(++a.bad>2){a.bad=0;a.dir=-a.dir;if(a.tr)a.tr.d=-a.tr.d}}else a.bad=0}}
      if(d<42||a.dt>0)w.step(dt,dx,dz,mg,run);
      else{/* far away: without bumping into things */const sp=mg>.62?3:mg<.09?0:lerp(.7,1.65,(mg-.08)/.54),e=ang(Math.atan2(dx,dz)-w.yaw);w.yaw+=clamp(e,-6*dt,6*dt);w.v=sp;w.x+=Math.sin(w.yaw)*sp*dt;w.z+=Math.cos(w.yaw)*sp*dt;if((a.fy=(a.fy||0)+1)%3===0)w.y=m.foot(w.x,w.z,w.y+1);p.fd=.18;P.go(p,sp);w.show(dt)}
      p.hy*=1-Math.min(1,dt*3)}}
}
/* what goes on at each kind of place */
const KIND={1:{who:MEN,clip:['look','phone','idle','arms']},2:{who:['m1','m2','m3','m4','m5','k1','k2','k3'],clip:['sit','chat'],sit:1},3:{who:['m3','m4','m5'],clip:['sweep']},4:{who:[...MEN,...WOMEN],clip:['floor'],sit:1},5:{who:['m2'],clip:['police','idle']},6:{who:KIDS,clip:['hop','wave','kick']},7:{who:['m4','k1','k2','k3','m5'],clip:['talk','listen','chat']},8:{who:[...KIDS,...WOMEN],clip:['idle','look','wave']}};

// The day of the town: morning, noon, evening, night. Shops pull their shutters down, people go home and come out again, a bus calls at its stop.
// h: what main.js lends (see DAY there). The tiles tell where shutters and yard gates are (r.sh, r.gt from bazaar.js and homes.js).
import {T,clamp,patch} from './gfx.js';
import {MEN,WOMEN} from './town.js';
export const PART=['بەیانی','نیوەڕۆ','ئێوارە','شەو'],CROWD=[1,.6,1.25,.35];
const STOPS={sirwan:[-501.64,-678.37]},pick=a=>a[Math.random()*a.length|0],hyp=Math.hypot,MAX=240,DWELL=11;
export class Day{
  constructor(h){this.h=h;this.k=0;this.t=0;this.ct=0;this.gt_=0;this.next=8;this.off=[];this.on=[]}
  get ph(){return this.h.th.ph|0}
  /* does this shop stand closed now? v: 0 … 1, its own number; from 1 on it never closes (tea houses, food, pharmacies) */
  shut(v){return v<1&&(this.ph===3?v>.1:this.ph===1?v<.28:false)}
  /* ── shutters ── */
  make(){const g=new T.PlaneGeometry(1,1).translate(0,-.5,0),m=patch(new T.MeshStandardMaterial({roughness:.55,metalness:.35}),{key:'shut2',head:'float shR,shS;',color:'{float s=fract(vWp.y*9.),n=texture2D(tN,vWp.xy*.6+vWp.zz*.4).b,b=texture2D(tN,vec2(vWp.x+vWp.z,vWp.y)*.13).r,d=texture2D(tN,vec2((vWp.x+vWp.z)*1.7,vWp.y*.09)).g;shS=s;/* rust creeps up from below and runs down in streaks, dust lies in the grooves */shR=.8*smoothstep(.60,.80,b*.7+d*.3+vOp.y*-.14)*smoothstep(.3,.6,n+.12);float f=smoothstep(60.,18.,length(cameraPosition-vWp));diffuseColor.rgb*=mix(.93,.70+.44*smoothstep(0.,.5,s)*smoothstep(1.,.75,s),f)*(.84+.26*n);diffuseColor.rgb=mix(diffuseColor.rgb,vec3(.15,.062,.026)*(.6+.8*n),shR*.8);diffuseColor.rgb=mix(diffuseColor.rgb,vec3(.27,.225,.17),.4*smoothstep(-.8,-1.,vOp.y));/* the bar at the foot */if(vOp.y<-.965)diffuseColor.rgb*=.45;}',rough:'roughnessFactor=mix(roughnessFactor,.95,shR);metalnessFactor*=1.-shR;',normal:'{float f=smoothstep(45.,12.,length(cameraPosition-vWp));normal=normalize(normal+(viewMatrix*vec4(0.,cos(shS*6.2832)*.55*f,0.,0.)).xyz);}'});this.m=new T.InstancedMesh(g,m,MAX);this.m.frustumCulled=false;this.m.receiveShadow=true;this.m.count=0;this.m.visible=false;this.m.setColorAt(0,new T.Color('#fff'));this.h.scene.add(this.m)}
  shutters(dt,me){const want=this.ph===3||this.ph===1?1:0,k0=this.k;if(this.map!==me.map){this.map=me.map;this.L=null;this.ct=0}
    /* those that hang now are the ones of the part of the day that is ending until they are up */if(want&&this.was!==this.ph&&this.k>0&&this.was!==undefined)this.k=Math.max(0,this.k-dt/2.5);else{if(want)this.was=this.ph;this.k=clamp(this.k+(want?dt:-dt)/3,0,1)}
    if((this.ct-=dt)<0){this.ct=.7;if(this.k>0||want){const L=[],W=this.was===undefined?this.ph:this.was;for(const o of this.h.tiles()){const S=o.r.sh;if(!S||me.x<o.r.X-130||me.z<o.r.Z-130||me.x>o.r.X+386||me.z>o.r.Z+386)continue;for(let i=0;i<S.length;i+=7){const v=S[i+6];if(!(v<1&&(W===3?v>.1:v<.28)))continue;const d=hyp(S[i]-me.x,S[i+2]-me.z);if(d<130)L.push([d,S,i])}}L.sort((a,b)=>a[0]-b[0]);L.length=Math.min(L.length,MAX);this.L=L;this.new=1}}
    if(this.k===k0&&!this.new)return;this.new=0;if(!this.m){if(!this.L||!this.L.length)return;this.make()}const m=this.m,M=new T.Matrix4(),C=new T.Color(),L=this.k>0&&this.L||[],q=this.k*this.k*(3-2*this.k),COL=['#8f9599','#6f7f8c','#a39a86','#5d6f62','#8a8f98','#7d6a5a'];m.count=L.length;m.visible=!!L.length;L.forEach(([,S,i],n)=>{M.makeRotationY(S[i+3]).scale(new T.Vector3(S[i+4],Math.max(.01,S[i+5]*q),1));M.setPosition(S[i],S[i+1]+S[i+5],S[i+2]);m.setMatrixAt(n,M);m.setColorAt(n,C.set(COL[S[i+6]*97%COL.length|0]))});m.instanceMatrix.needsUpdate=true;if(m.instanceColor)m.instanceColor.needsUpdate=true}
  /* ── going home at noon and in the evening, coming out again ── */
  gates(me,R,f){for(const o of this.h.tiles()){const S=o.r.gt;if(!S||me.x<o.r.X-R||me.z<o.r.Z-R||me.x>o.r.X+256+R||me.z>o.r.Z+256+R)continue;for(let i=0;i<S.length;i+=2)if(f(S[i],S[i+1]))return}}
  homes(dt,me){if((this.gt_-=dt)>0)return;this.gt_=.6;const W=this.h.town,S=this.h.soc,home=this.ph===1||this.ph===3;
    if(home){for(const a of W.L){if(a.st!=='walk'||!S.calm(a)||a.home_>this.t)continue;let g=null,b=10;this.gates({x:a.w.x,z:a.w.z},12,(x,z)=>{const d=hyp(x-a.w.x,z-a.w.z);if(d<b){b=d;g=[x,z]}});if(!g)continue;a.home_=this.t+14;if(Math.random()>.4)continue;let n=0;S.take(a,()=>{const q=S.to(a,g[0],g[1],.45);if((n+=1/60)>14){S.free(a);return null}if(!q){W.drop(a);return null}return q});break}}
    else if(W.L.length<(W.N||0)&&Math.random()<.4){let g=null,n=0;this.gates(me,60,(x,z)=>{const d=hyp(x-me.x,z-me.z);if(d>22&&d<60&&Math.random()<1/++n)g=[x,z]});if(g)W.add(pick(Math.random()<.65?MEN:WOMEN),g[0],this.h.foot(g[0],g[1]),g[1],Math.random()*6.28)}}
  /* ── the bus ── */
  stop(me){const s=STOPS[me.map];if(!s||!me.city)return null;const m=this.h.map();if(this.sm!==m){this.sm=m;let b=1e9,k=-1;for(let i=0;i<m.EI.length;i++)if(m.E[m.EI[i]].k===4){const d=hyp(m.R[i*4]-s[0],m.R[i*4+1]-s[1]);if(d<b){b=d;k=i}}
      this.S=null;if(b<20){const e=m.E[m.EI[k]],sd=m.RS[k],side=(s[0]-m.R[k*4])*-m.TZ[k]+(s[1]-m.R[k*4+1])*m.TX[k],dir=e.one?1:side>0?1:-1,st=clamp(sd,8,e.len-8);
        /* the way it comes: back along the main road */const way=[];let q=e,l=dir>0?st:e.len-st,d=dir;while(l<190&&way.length<14){const n=d>0?q.a:q.b,p=m.N[n].e.map(i=>m.E[i]).find(p=>p!==q&&p.k===4&&!way.includes(p)&&(!p.one||p.b===n));if(!p)break;d=p.b===n?1:-1;q=p;way.unshift(p);l+=p.len}this.S={e,s:st,dir,x:s[0],z:s[1],way,d0:d,q}}}return this.S}
  call(dt,me){const S=this.stop(me);if(!S)return;for(let i=this.off.length-1;i>=0;i--)if(this.off[i][1]<this.t){this.h.town.used.delete(this.off[i][0]);this.off.splice(i,1)}
    const d=hyp(S.x-me.x,S.z-me.z);if(d>260||this.ph===3){this.next=Math.max(this.next,3);return}if(this.b&&this.b.on&&this.b.rt)return;this.b=null;if((this.next-=dt)>0)return;this.next=4;
    const e=S.way[0]||S.e,s=S.d0>0?Math.min(12,e.len*.3):e.len-Math.min(12,e.len*.3),t=this.h.bus(e,s,S.d0,[...S.way.slice(1),...(S.way.length?[S.e]:[])]);if(t){this.b=t;t.dw=0;t.done=0;this.next=60+Math.random()*40}}
  /* how fast the bus may go now (called by the traffic) */
  slow(t,dt){const S=this.S;if(!S||t.done||t.e!==S.e||t.c||t.dir!==S.dir)return 99;const r=(S.s-t.s)*t.dir;if(r<-2){t.done=1;return 99}if(r>.9||t.sp>.5&&!t.dw)return Math.sqrt(3*Math.max(0,r-.3))+(r>1?.5:0);if(!t.dw){this.doors(t);this.h.sfx('door')}t.dw+=dt;if(t.dw>1.2&&t.out===2||t.dw>3&&t.out===1){t.out--;const p=this.door(t),a=this.h.town.add(pick(MEN),p[0],this.h.foot(p[0],p[1]),p[1],Math.atan2(p[2],p[3]));if(a)a.sp=1.4}
    if(t.dw>DWELL||t.dw>5&&!this.on.some(a=>a.act&&this.h.town.L.includes(a))){t.done=1;for(const a of this.on)if(a.act&&this.h.town.L.includes(a))this.h.soc.free(a);this.on=[];return 99}return 0}
  door(t){const rx=-t.hz,rz=t.hx,o=t.hw+.55,f=t.hl*.3;return[t.x+rx*o+t.hx*f,t.z+rz*o+t.hz*f,rx,rz]}
  /* those who wait get in */
  doors(t){const S=this.S,W=this.h.town,C=this.h.soc;t.out=2;this.on=[];for(const a of[...W.L])if(a.st==='spot'&&!a.act&&hyp(a.w.x-S.x,a.w.z-S.z)<7&&this.on.length<4){const id=a.spot;C.take(a,()=>{const p=this.door(t),q=C.to(a,p[0],p[1],.5,true);if(!q){W.drop(a);this.h.sfx('step');return null}return q});if(id){W.used.add(id);this.off.push([id,this.t+75])}this.on.push(a)}}
  update(dt,me){this.t+=dt;this.shutters(dt,me);if(me.city&&this.h.town.on){this.homes(dt,me);this.call(dt,me)}}
}

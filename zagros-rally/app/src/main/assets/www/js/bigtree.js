// Single big old trees that stand by themselves (tools/sirwan/fix41.py: city.bigtree = [x, z, turn, height, radius of the crown]): a spreading mulberry
// with a thick trunk and real shade. Grown once like the others in js/plants.js, but too wide to be one of them made larger.
import {T} from './gfx.js';
import {Grow,LEAF,LEAFR} from './plants.js';
const TRUNK=.46,GA=2.39996,add=(a,b,k=1)=>[a[0]+b[0]*k,a[1]+b[1]*k,a[2]+b[2]*k];
/* an umbrella: a short thick trunk that forks low, long limbs that rise, lie down and hang at their ends, leaves in a wide dome over them.
   H height, R radius of the crown; l 1 = the coarse form for far away */
function grow(H,R,l){const g=new Grow(7,l),r=g.r,fork=2.05,eave=2.75,top=H-.5,cy=eave+.6,ry=top-cy;g.ctr=[0,cy+ry*.3,0];g.rad=[R,ry*.95,R];
  /* how far the crown reaches in direction a: not a perfect circle */const reach=a=>R*(.9+.07*Math.sin(a*3+1)+.05*Math.sin(a*5+2.4));
  /* height of the dome over a point at share q of the reach */const dome=q=>cy+ry*Math.sqrt(Math.max(0,1-q*q));
  g.stem([[0,-.35,0],[.05,.5,.03],[.1,1.2,-.05],[.04,fork,.02]],[TRUNK*1.25,TRUNK,TRUNK*.9,TRUNK*.95],l?7:14,.55);
  const nb=l?6:9;for(let i=0;i<nb;i++){const a=i*GA+.4,L=reach(a)*(i%3===2?.5:.82),up=i%3===2?.86:.6,c=Math.cos(a),s=Math.sin(a),e=dome(L/reach(a)),b=[.04+c*.1,fork-.25,.02+s*.1],p=(f,y)=>[c*L*f-s*.35*Math.sin(f*5+i),y,s*L*f+c*.35*Math.sin(f*5+i)];
    const P=[b,p(.16,fork+.75),p(.42,fork+(e-fork)*up),p(.72,fork+(e-fork)*(up+.12)),p(1,e-1.05)],r0=TRUNK*(.52+r()*.14);g.stem(P,[r0,r0*.82,r0*.6,r0*.38,r0*.12],l?4:7);
    if(!l)for(let k=0;k<5;k++){const j=1+(k>>1),f=k%2?.75:.3,o=add(P[j],add(P[j+1],P[j],-1),f),w=a+(k%2?1:-1)*(.55+r()*.5),u=1.5+r()*1.4,q=add(o,[Math.cos(w)*u,.55+r()*.5,Math.sin(w)*u]),h=Math.hypot(q[0],q[2])/reach(Math.atan2(q[2],q[0]));q[1]=Math.min(q[1],dome(Math.min(h,.97))-.5);g.stem([o,add(add(o,add(q,o,-1),.5),[0,.12,0]),q],[r0*.34,r0*.22,r0*.07],4)}}
  /* leaves: the shell of the dome, its hanging rim, and a loose filling below so that one sees green and not sky from under it */
  const N=l?300:1500,S=l?2.25:1.15;for(let i=0;i<N;i++){const a=i*GA,f=(i+.5)/N,k=i%6,Q=reach(a),lump=.90+.13*Math.sin(a*4+f*9)*Math.sin(f*23+a*2);let q,y,d;
    if(k===0){q=.90+r()*.10;y=cy-r()*(cy-eave+.15);d=[Math.cos(a)*.6,-.35-r()*.5,Math.sin(a)*.6]}
    else if(k===1){q=Math.sqrt(f)*.9;y=cy+(dome(q)-cy)*(.35+r()*.3);d=[Math.cos(a)*.7,.25-r()*.5,Math.sin(a)*.7]}
    else{q=Math.sqrt(f)*.985;y=cy+(dome(q)-cy)*lump-.25;d=[Math.cos(a)*(.35+q)+(r()-.5)*.7,1.15-q+(r()-.5)*.5,Math.sin(a)*(.35+q)+(r()-.5)*.7]}
    const s=S*(.8+r()*.45);g.card([Math.cos(a)*Q*q,y,Math.sin(a)*Q*q],d,s,s,LEAFR.round,undefined,{dr:.4,lo:.42})}
  return g.done()}
export class BigTrees{
  constructor(h){this.h=h;this.B=[];this.t=0}
  rows(m){return m&&m.city&&m.city.bigtree||[]}
  build(m,o){const G=new T.LOD(),y=m.ground(o[0],o[1]);for(const[l,d]of[[0,0],[1,75]]){const e=new T.InstancedMesh(grow(o[3],o[4],l),LEAF,1);e.setMatrixAt(0,new T.Matrix4().makeRotationY(o[2]).setPosition(o[0],y,o[1]));e.setColorAt(0,new T.Color(.9,1,.78));e.castShadow=e.receiveShadow=true;e.frustumCulled=false;G.addLevel(e,d)}
    /* the instance carries the place (the wind in the leaves reads it there), the group stays at zero and is told its level here */G.autoUpdate=false;return G}
  /* the trunk goes into the tile, so that people, cars and animals all know it */
  tile(o,m){const r=o.r;for(const p of this.rows(m)){if(p[0]<r.X||p[1]<r.Z||p[0]>=r.X+256||p[1]>=r.Z+256)continue;const y=m.ground(p[0],p[1]),w=TRUNK*.85,S=[p[0],p[1],w,w,1,0,y-.4,y+2.7];if(r.cl)r.cl.push([p[0],y+1.15,p[1],w,1.55,w,1,0,0]);const n=r.fs?r.fs.length:0,a=new(r.fs?r.fs.constructor:Float32Array)(n+8);if(n)a.set(r.fs);a.set(S,n);r.fs=a;o.fg=null}}
  drop(i){const G=this.B[i];if(!G)return;this.h.scene.remove(G);for(const l of G.levels){l.object.geometry.dispose();l.object.dispose()}this.B[i]=null}
  update(dt,m,x,z){if((this.t-=dt)>0)return;this.t=.4;if(this.m!==m){this.B.forEach((_,i)=>this.drop(i));this.B=[];this.m=m}
    this.rows(m).forEach((o,i)=>{const d=Math.hypot(x-o[0],z-o[1]);if(d<650&&!this.B[i])this.h.scene.add(this.B[i]=this.build(m,o));else if(d>750)this.drop(i);const G=this.B[i];if(G){const f=d>(this.h.low()?40:75)?1:0;G.levels.forEach((l,j)=>l.object.visible=j===f)}})}
}

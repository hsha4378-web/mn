// The big rides of the amusement city of Halabja, all of them moving: the great wheel with its twenty cabins, the roller coaster, the flying chairs and the
// swinging ship. js/places.js leaves these kinds to this file and only makes them solid in the tile (tools/halabja/big.py: rides = [kind, x, z, turn]).
import {T} from './gfx.js';
const TAU=Math.PI*2,V=(x,y,z)=>new T.Vector3(x,y,z),UP=V(0,1,0);
export const FARE=5;
const NAME={bigwheel:'چەرخە گەورەکە',coaster:'شەمەندەفەری خێرا',chairs:'کورسییە فڕیوەکان',ship:'کەشتییەکە'};
/* where one gets in: across, along, how near */
const GATE={bigwheel:[0,5.2,9.5],coaster:[-22,-1,8],chairs:[0,0,9.5],ship:[0,0,9.5]};
export const BIGRIDES={bigwheel:1,coaster:1,chairs:1,ship:1};
const paint=(g,c)=>{const n=g.attributes.position.count,a=new Float32Array(n*3);for(let i=0;i<n;i++)a.set(c,i*3);g.setAttribute('color',new T.BufferAttribute(a,3));g.deleteAttribute('uv');return g.index?g.toNonIndexed():g};
/* one piece out of many painted ones */const mergeGeometries=L=>{const n=L.reduce((s,g)=>s+g.attributes.position.count,0),g=new T.BufferGeometry();for(const k of['position','normal','color']){const a=new Float32Array(n*3);let o=0;for(const q of L){a.set(q.attributes[k].array,o);o+=q.attributes[k].array.length}g.setAttribute(k,new T.BufferAttribute(a,3))}return g};
const RED=[.58,.04,.03],ORG=[.78,.30,.03],YEL=[.80,.58,.05],BLU=[.04,.18,.52],WHT=[.80,.80,.78],STL=[.42,.44,.46],GRN=[.05,.36,.14],COL=[RED,YEL,BLU,ORG,GRN,WHT];
const beam=(a,b,r,c,n=6)=>{const d=b.clone().sub(a),g=new T.CylinderGeometry(r,r,d.length(),n,1,true);g.applyQuaternion(new T.Quaternion().setFromUnitVectors(UP,d.normalize()));g.translate((a.x+b.x)/2,(a.y+b.y)/2,(a.z+b.z)/2);return paint(g,c)};
const box=(x,y,z,w,h,d,c)=>{const g=new T.BoxGeometry(w,h,d);g.translate(x,y,z);return paint(g,c)};
/* the track of the coaster: a long way up, then down over two humps and round; x along, z across */
const TRACK=new T.CatmullRomCurve3([[-19,1.6,-6],[-10,4.5,-7],[0,9,-7],[10,13.2,-6.5],[18,14,-2],[19,11,4],[12,3.2,7],[4,7.6,6.5],[-4,2.6,6],[-11,5.6,6.5],[-19,3.4,5],[-23,2,0]].map(p=>V(...p)),true,'centripetal');
export class Rides{
  constructor(h){this.h=h;this.on=null;this.v=0;this.R=[];this.t=0;this.k=0;this.M=new T.MeshStandardMaterial({vertexColors:true,roughness:.45,metalness:.15,side:T.DoubleSide});
    /* lamps along the spokes and the rim: they only shine when it is dark */this.N=new T.MeshBasicMaterial({color:0x9a7cff,transparent:true,depthWrite:false});}
  mesh(L,m=this.M,cast=true){const g=mergeGeometries(L);L.forEach(q=>q.dispose());const e=new T.Mesh(g,m);e.castShadow=cast;e.receiveShadow=cast;return e}
  cabins(g,n){g.computeBoundingSphere();const e=new T.InstancedMesh(g,this.M,n);e.castShadow=true;e.frustumCulled=false;return e}
  bigwheel(G){const C=15.2,R=12.6,L=[],S=[],P=(a,r,z)=>V(Math.cos(a)*r,Math.sin(a)*r,z);
    for(const z of[-1.3,1.3])for(const s of[-1,1])L.push(beam(V(s*6.2,0,z*2.6),V(0,C,z*1.15),.24,WHT,8),beam(V(s*3.4,C*.45,z*1.98),V(0,C*.45,z*1.98),.09,WHT));for(const s of[-1,1])L.push(beam(V(0,C,-1.9),V(0,C,1.9),.38,RED,12));L.push(box(0,.25,0,15,.5,9,STL),box(0,.9,5.2,4,.12,2,ORG));G.add(this.mesh(L));
    const W=new T.Group();W.position.y=C;const B=[];for(const z of[-1,1]){for(let i=0;i<40;i++){const a=i/40*TAU,b=(i+1)/40*TAU;B.push(beam(P(a,R,z),P(b,R,z),.1,i&1?ORG:YEL),beam(P(a,R*.72,z),P(b,R*.72,z),.05,WHT,4))}for(let i=0;i<20;i++){const a=i/20*TAU;if(i%2===0){B.push(beam(P(0,0,z),P(a,R,z),.075,WHT));S.push(beam(P(a,.6,z*1.09),P(a,R*.98,z*1.09),.06,WHT,4))}else B.push(beam(P(a,R*.72,z),P(a,R,z),.05,WHT,4))}}
    for(let i=0;i<20;i++){const a=i/20*TAU;B.push(beam(P(a,R,-1),P(a,R,1),.07,STL))}W.add(this.mesh(B),this.mesh(S,this.N,false));G.add(W);
    const c=[box(0,-1.75,0,1.5,.75,1.5,WHT),box(0,-.42,0,1.7,.14,1.7,ORG)];for(const x of[-.68,.68])for(const z of[-.68,.68])c.push(beam(V(x,-1.4,z),V(x,-.45,z),.04,STL,4));c.push(beam(V(0,-.4,0),V(0,0,0),.05,STL,4));const I=this.cabins(mergeGeometries(c),20),m=new T.Matrix4();G.add(I);
    const o_=this.now;let sel=0,A0=0;/* the cabin at the bottom, once round */o_.go=()=>{sel=0;let b=9;for(let i=0;i<20;i++){const y=Math.sin(A0+i/20*TAU);if(y<b){b=y;sel=i}}};o_.end=TAU/.13;o_.seat=M=>{const a=A0+sel/20*TAU;return M.makeTranslation(Math.cos(a)*R,C+Math.sin(a)*R-.98,.35)};
    return t=>{const a0=A0=t*.13;W.rotation.z=a0;for(let i=0;i<20;i++){const a=a0+i/20*TAU;I.setMatrixAt(i,m.makeTranslation(Math.cos(a)*R,C+Math.sin(a)*R,0))}I.instanceMatrix.needsUpdate=true}}
  coaster(G){const L=[],n=150,Q=TRACK.getSpacedPoints(n),side=i=>{const d=TRACK.getTangentAt((i%n)/n);return V(-d.z,0,d.x).normalize().multiplyScalar(.55)};
    for(let i=0;i<n;i++){const a=side(i),b=side(i+1);for(const s of[-1,1])L.push(beam(Q[i].clone().addScaledVector(a,s),Q[i+1].clone().addScaledVector(b,s),.075,YEL,5));L.push(beam(Q[i].clone().sub(a),Q[i].clone().add(a),.05,RED,4));L.push(beam(Q[i].clone().add(V(0,-.45,0)),Q[i+1].clone().add(V(0,-.45,0)),.12,RED,5));
      if(i%6===0){const p=Q[i],w=a.clone().multiplyScalar(1.2+p.y*.12);for(const s of[-1,1])L.push(beam(p.clone().add(V(0,-.45,0)),V(p.x+w.x*s,-.6,p.z+w.z*s),.11,WHT,6));if(p.y>6)L.push(beam(V(p.x+w.x*.5,p.y*.5,p.z+w.z*.5),V(p.x-w.x*.5,p.y*.5,p.z-w.z*.5),.06,WHT,4))}}
    /* the platform where people get in */L.push(box(-22,.6,-3,5,1.2,3,STL),box(-22,3.9,-3,6,.16,4,BLU));for(const x of[-24.4,-19.6])L.push(beam(V(x,1.2,-4.2),V(x,3.9,-4.2),.08,WHT));G.add(this.mesh(L));
    const c=[box(0,.35,0,1.1,.4,1.9,RED),box(0,.75,-.75,1,.7,.16,YEL),box(0,.6,.85,.9,.35,.2,YEL),box(0,.7,.05,.95,.5,.12,BLU)],I=this.cabins(mergeGeometries(c),5),m=new T.Matrix4(),q=new T.Quaternion(),one=V(1,1,1),len=TRACK.getLength();G.add(I);let s=0;const X=V(),Z=V(),Y=V(),p=V();
    const o_=this.now,sm=new T.Matrix4();let go=0;/* the front car: waits a moment at the platform, then once round */o_.go=()=>{s=len*.985;go=2.2;o_.lap=s+len};o_.end=90;o_.over=()=>s>=o_.lap;o_.seat=M=>M.copy(sm).multiply(o_.up||(o_.up=new T.Matrix4().makeTranslation(0,1.38,.1)));
    return(t,dt)=>{if(go>0&&this.on&&this.on.o===o_){go-=dt;dt=0}const s0=s;TRACK.getPointAt((s/len)%1,p);const up=TRACK.getTangentAt((s/len)%1,Z).y>0&&s/len%1<.42;s+=dt*(up?2.6:Math.sqrt(Math.max(9,19*(15.2-p.y))));for(let i=0;i<5;i++){const u=(((s-i*2.15)/len)%1+1)%1;TRACK.getPointAt(u,p);TRACK.getTangentAt(u,Z);X.crossVectors(UP,Z).normalize();Y.crossVectors(Z,X);m.makeBasis(X,Y,Z);q.setFromRotationMatrix(m);I.setMatrixAt(i,m.compose(p,q,one));if(!i)sm.copy(m)}if(this.on&&this.on.o===o_&&dt>0)this.v=(s-s0)/dt;I.instanceMatrix.needsUpdate=true}}
  chairs(G){const H=7.2,L=[box(0,.2,0,3,.4,3,STL),beam(V(0,0,0),V(0,H,0),.42,RED,14)],g=new T.CylinderGeometry(5.2,5.4,.3,24);g.translate(0,.12,0);L.push(paint(g,[.44,.42,.38]));G.add(this.mesh(L));const W=new T.Group();W.position.y=H;const t1=new T.ConeGeometry(4,1.3,20);t1.translate(0,.9,0);const t2=new T.CylinderGeometry(4,3.6,.5,20);W.add(this.mesh([paint(t1,YEL),paint(t2,BLU)]));G.add(W);
    const c=[box(0,-4,0,.5,.07,.45,ORG),box(0,-3.72,-.22,.5,.5,.06,ORG)];for(const x of[-.24,.24])c.push(beam(V(x,-4,0),V(x*.4,0,0),.018,STL,3));const I=this.cabins(mergeGeometries(c),16),m=new T.Matrix4(),q=new T.Quaternion(),e=new T.Euler(0,0,0,'YXZ'),one=V(1,1,1),p=V();G.add(I);
    /* it turns for a while, slows down, stands still so that others can get in, and starts again */let a0=0,v=0;const o_=this.now,sm=new T.Matrix4(),tw=new T.Matrix4().makeRotationY(Math.PI/2).setPosition(0,-3.05,0);o_.go=()=>{o_.k0=this.k;v=0};o_.end=46;o_.seat=M=>M.copy(sm).multiply(tw);return(t,dt)=>{const u=t%50;v+=((u<36?1.5:0)-v)*Math.min(1,dt*.35);a0+=v*dt;W.rotation.y=a0;const o=v*v*.33;for(let i=0;i<16;i++){const a=a0+i/16*TAU;p.set(Math.sin(a)*3.7,H-.1,Math.cos(a)*3.7);e.set(-o,a,0);I.setMatrixAt(i,m.compose(p,q.setFromEuler(e),one));if(!i)sm.copy(m)}if(this.on&&this.on.o===o_)this.v=v*4;I.instanceMatrix.needsUpdate=true}}
  ship(G){const H=8.4,L=[box(0,.2,0,11,.4,5,STL)];for(const z of[-2.2,2.2])for(const s of[-1,1])L.push(beam(V(s*4.2,0,z*1.15),V(0,H,z),.2,WHT,8));L.push(beam(V(0,H,-2.4),V(0,H,2.4),.24,RED,10));G.add(this.mesh(L));const W=new T.Group();W.position.y=H;const B=[];for(const z of[-1.3,1.3])for(const s of[-1,1])B.push(beam(V(0,0,z),V(s*3,-5.6,z),.09,YEL));
    for(let i=0;i<9;i++){const x=(i-4)*1.05,y=-6.3+x*x*.075,w=2.6-Math.abs(i-4)*.32;B.push(box(x,y,0,1.12,1,w,i&1?RED:ORG),box(x,y+.6,0,.3,.55,w*.9,BLU))}for(const s of[-1,1])B.push(beam(V(s*4.6,-5,0),V(s*5.7,-3.4,0),.14,YEL));W.add(this.mesh(B));G.add(W);const o_=this.now,st=new T.Matrix4().makeRotationY(Math.PI/2).setPosition(-3.5,-4.15,0),ro=new T.Matrix4(),up=new T.Matrix4().makeTranslation(0,H,0);o_.go=()=>{o_.k0=this.k};o_.end=32;o_.seat=M=>M.copy(up).multiply(ro.makeRotationZ(W.rotation.z)).multiply(st);return t=>{const u=t%44,a=u<30?Math.min(1,u/9)*Math.min(1,(30-u)/6):0;W.rotation.z=Math.sin(t*1.25)*.95*a}}
  drop(o){this.h.scene.remove(o.G);o.G.traverse(e=>{if(e.geometry)e.geometry.dispose();if(e.isInstancedMesh)e.dispose()})}
  update(dt,m,x,z){if(this.m!==m){this.R.forEach(o=>o.G&&this.drop(o));this.m=m;this.R=[];for(const q of m&&m.city&&m.city.places||[])for(const r of q.rides||[])if(BIGRIDES[r[0]])this.R.push({r})}
    if(!this.R.length)return;this.k+=dt;const n=this.h.night();this.N.opacity=Math.min(1,n*1.6);this.N.visible=n>.05;
    for(const o of this.R){const[k,X,Z,a]=o.r,d=Math.hypot(x-X,z-Z);if(!o.G&&d<720){o.G=new T.Group();this.now=o;o.k0=0;o.f=this[k](o.G);o.G.position.set(X,m.ground(X,Z),Z);o.G.rotation.y=a||0;this.h.scene.add(o.G);o.f(this.k-o.k0,0)}else if(o.G&&d>820){this.drop(o);o.G=null;continue}
      /* far away they stand still */if(o.G&&d<(this.h.low()?160:320))o.f(this.k-o.k0,Math.min(dt,.05))}
    const n_=this.on;if(n_){n_.t+=Math.min(dt,.05);if(!n_.o.G||Math.hypot(x-n_.x,z-n_.z)>6)this.off(true);else if(n_.t>n_.o.end||n_.o.over&&n_.o.over())this.off()}}
  /* ── the player rides along ── h.veil(f): in the dark f is done; h.pay, h.toast, h.count, h.look(): [turn, up] of the eyes */
  /* the ride he stands at */
  at(x,z){for(const o of this.R){if(!o.G)continue;const[k,X,Z,a=0]=o.r,c=Math.cos(a),s=Math.sin(a),[u,v,r]=GATE[k];if(Math.hypot(x-X-c*u-s*v,z-Z+s*u-c*v)<r||Math.hypot(x-X,z-Z)<r*.8)return o}return null}
  row(x,z,foot){if(this.on)return[NAME[this.on.o.r[0]],[['x:off','دابەزە']]];if(!foot||!this.R.length)return null;const o=this.at(x,z);return o?[NAME[o.r[0]],[['x:on','سوار ببە · '+this.h.ku(FARE)]]]:null}
  do(k,x,z){const h=this.h;if(this.w)return;if(k==='x:off')return this.off();const o=this.at(x,z);if(!o||this.on)return;if(!h.pay(FARE))return h.sfx('no');this.w=1;h.sfx('door');h.veil(()=>{this.w=0;o.go();this.v=0;this.on={o,t:0,x,z,l:h.look()};h.count('ride',1)})}
  /* quick: he is somewhere else already */
  off(quick){const h=this.h;if(!this.on||this.w)return;if(quick){this.on=null;this.v=0;return}this.w=1;h.veil(()=>{this.w=0;this.on=null;this.v=0;h.sfx('check')})}
  /* through his eyes */
  view(cam){const n=this.on,o=n.o,M=this.M_||(this.M_=new T.Matrix4()),Q=this.Q_||(this.Q_=new T.Quaternion()),E=this.E_||(this.E_=new T.Euler(0,0,0,'YXZ')),l=this.h.look();o.seat(M);o.G.updateMatrixWorld();M.premultiply(o.G.matrixWorld);cam.position.setFromMatrixPosition(M);cam.quaternion.setFromRotationMatrix(M);/* a camera looks along -z */E.set(-(l[1]-n.l[1])-.06,Math.PI+l[0]-n.l[0],0);cam.quaternion.multiply(Q.setFromEuler(E))}

}

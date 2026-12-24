// The pistols of the policemen: at the hip, or in both hands when they aim; the shot, its flash, and people who run from the noise.
// h: soc, town, scene, sfx, me() = the player, smoke(x,y,z).
import {T} from './gfx.js';
import {BN} from './people.js';
import {gunMesh,muzzle} from './arms.js';
const hyp=Math.hypot;
export class Guns{
  constructor(h){this.h=h;this.M=new Map();this.fl=[];
    const c=document.createElement('canvas');c.width=c.height=64;{const x=c.getContext('2d'),q=(r,a)=>{const g=x.createRadialGradient(32,32,0,32,32,r);g.addColorStop(0,`rgba(255,244,205,${a})`);g.addColorStop(.35,`rgba(255,180,70,${a*.75})`);g.addColorStop(1,'rgba(255,110,20,0)');x.fillStyle=g};x.translate(32,32);for(let i=0;i<5;i++){x.save();x.rotate(i*1.2566);x.scale(1,.2);x.translate(-32,-32);q(31,.95);x.fillRect(0,0,64,64);x.restore()}x.translate(-32,-32);q(17,1);x.fillRect(0,0,64,64)}
    this.f=new T.Sprite(new T.SpriteMaterial({map:new T.CanvasTexture(c),color:new T.Color(2.4,2.1,1.7),blending:T.AdditiveBlending,transparent:true,depthWrite:false}));this.f.visible=false;h.scene.add(this.f);this.ft=0}
  give(a,k='pistol'){if(this.M.has(a))return;const G=gunMesh(k,1),lg=k!=='pistol';this.h.scene.add(G);this.M.set(a,G);
    a.p.hold=(p,P)=>{const s=Math.sin(p.yaw),c=Math.cos(p.yaw),q=P.at(a.am?BN.har:BN.pelvis);if(a.am)G.position.set(q[0]+s*(a.up?.05:.12)+c*.03,q[1]+(a.up?.1:.045),q[2]+c*(a.up?.05:.12)-s*.03);else if(lg){G.position.set(q[0]-s*.17+c*.1,q[1]+.12,q[2]-c*.17-s*.1);G.rotation.set(-1.1,p.yaw+Math.PI/2,0);return}else G.position.set(q[0]-c*.185,q[1]-.04,q[2]+s*.185);G.rotation.set(a.am?-(a.up||0):Math.PI/2,p.yaw,0)}}
  /* out of somebody's hand: the mesh stays in the scene */
  drop(a){const G=this.M.get(a);if(!G)return null;this.M.delete(a);if(a.p)a.p.hold=null;G.visible=true;return G}
  scrap(G){this.h.scene.remove(G)}
  take(a){const G=this.drop(a);if(G)this.scrap(G)}
  /* stand and point it at a place; up: into the air */
  aim(a,x,z,dt,up){const s=this.h.soc,p=a.p;a.am=1;a.up=up?1.1:0;s.arms(a,true);if(a.rk){const y=up?1.78:1.42,f=up?.3:.46;s.arm(p,p.ik,.05,y,f,1);s.arm(p,p.ik,-.05,y-.04,f-.03,1)}return s.stand(a,x,z,'idle',dt)}
  down(a){if(!a.am)return;a.am=a.up=0;this.h.soc.arms(a,false)}
  shot(a){const G=this.M.get(a),h=this.h;if(!G)return;this.bang(new T.Vector3(0,.03,muzzle[G.k]+.03).applyEuler(G.rotation).add(G.position),null,G.k)}
  /* the flash, the smoke and the noise at the end of a barrel */
  bang(q,dir,k,own){const h=this.h,o=this.f.position.copy(q);if(dir)o.addScaledVector(dir,.05);this.f.visible=true;this.f.scale.setScalar((k==='pistol'||k==='rev'?.3:.46)*(.8+Math.random()*.4)*(own===2?.5:1));this.f.material.rotation=Math.random()*3;this.ft=.05;h.smoke(o.x,o.y,o.z);const m=h.me(),d=own?0:hyp(m.x-o.x,m.z-o.z);h.sfx(k==='shot'||k==='sniper'||k==='svd'||k==='rpg'||k==='rev'?'shot2':k==='ak'||k==='m4'||k==='bkc'?'shot1':'shot',1/(1+d*.03));if(this.time_>performance.now())return;this.time_=performance.now()+350;
    /* whoever has nothing to do with it runs */for(const b of h.town.L)if(h.soc.calm(b)&&!b.cop&&!b.ev&&hyp(b.w.x-o.x,b.w.z-o.z)<30){h.soc.take(b,null);h.soc.free(b,true);b.t=5}}
  update(dt){/* the traffic policeman has one as well */for(const a of this.h.town.L)if(a.clip==='police'&&!this.M.has(a)&&!a.w.dead)this.give(a);if(this.ft>0&&(this.ft-=dt)<=0)this.f.visible=false;for(const[a,G]of this.M){if(!a.self&&!this.h.town.L.includes(a)){this.h.scene.remove(G);a.p.hold=null;this.M.delete(a)}else G.visible=a.p.vis!==false}}
}

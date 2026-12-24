// The pistols of the policemen: at the hip, or in both hands when they aim; the shot, its flash, and people who run from the noise.
// h: soc, town, scene, sfx, me() = the player, smoke(x,y,z).
import {T} from './gfx.js';
import {BN} from './people.js';
const hyp=Math.hypot;
export class Guns{
  constructor(h){this.h=h;this.M=new Map();this.fl=[];const d=new T.MeshStandardMaterial({color:0x17181a,roughness:.42,metalness:.55}),g=new T.MeshStandardMaterial({color:0x241f1c,roughness:.8}),b=(x,y,z,Y,Z)=>new T.BoxGeometry(x,y,z).translate(0,Y,Z);this.P=[[b(.026,.034,.18,.03,.045),d],[b(.022,.02,.13,.006,.045),d],[b(.026,.105,.044,-.045,-.022),g],[b(.007,.012,.008,.052,-.036),d],[b(.005,.01,.008,.052,.128),d]];
    this.f=new T.Mesh(new T.OctahedronGeometry(.07,0),new T.MeshBasicMaterial({color:0xffd27a,transparent:true,opacity:.95}));this.f.visible=false;h.scene.add(this.f);this.ft=0}
  give(a){if(this.M.has(a))return;const G=new T.Group();for(const[q,m]of this.P){const o=new T.Mesh(q,m);o.castShadow=true;G.add(o)}G.rotation.order='YXZ';this.h.scene.add(G);this.M.set(a,G);
    a.p.hold=(p,P)=>{const s=Math.sin(p.yaw),c=Math.cos(p.yaw),q=P.at(a.am?BN.har:BN.pelvis);if(a.am)G.position.set(q[0]+s*(a.up?.05:.12)+c*.03,q[1]+(a.up?.1:.045),q[2]+c*(a.up?.05:.12)-s*.03);else G.position.set(q[0]-c*.185,q[1]-.04,q[2]+s*.185);G.rotation.set(a.am?-(a.up||0):Math.PI/2,p.yaw,0)}}
  /* out of somebody's hand: the mesh stays in the scene */
  drop(a){const G=this.M.get(a);if(!G)return null;this.M.delete(a);if(a.p)a.p.hold=null;G.visible=true;return G}
  scrap(G){this.h.scene.remove(G)}
  take(a){const G=this.drop(a);if(G)this.scrap(G)}
  /* stand and point it at a place; up: into the air */
  aim(a,x,z,dt,up){const s=this.h.soc,p=a.p;a.am=1;a.up=up?1.1:0;s.arms(a,true);if(a.rk){const y=up?1.78:1.42,f=up?.3:.46;s.arm(p,p.ik,.05,y,f,1);s.arm(p,p.ik,-.05,y-.04,f-.03,1)}return s.stand(a,x,z,'idle',dt)}
  down(a){if(!a.am)return;a.am=a.up=0;this.h.soc.arms(a,false)}
  shot(a){const G=this.M.get(a),h=this.h;if(!G)return;const o=this.f.position.set(0,.03,.17).applyEuler(G.rotation).add(G.position);this.f.visible=true;this.f.rotation.set(Math.random()*3,Math.random()*3,0);this.ft=.06;h.smoke(o.x,o.y,o.z);const m=h.me(),d=hyp(m.x-o.x,m.z-o.z);h.sfx('shot',1/(1+d*.03));
    /* whoever has nothing to do with it runs */for(const b of h.town.L)if(h.soc.calm(b)&&!b.cop&&!b.ev&&hyp(b.w.x-o.x,b.w.z-o.z)<30){h.soc.take(b,null);h.soc.free(b,true);b.t=5}}
  update(dt){/* the traffic policeman has one as well */for(const a of this.h.town.L)if(a.clip==='police'&&!this.M.has(a)&&!a.w.dead)this.give(a);if(this.ft>0&&(this.ft-=dt)<=0)this.f.visible=false;for(const[a,G]of this.M){if(!a.self&&!this.h.town.L.includes(a)){this.h.scene.remove(G);a.p.hold=null;this.M.delete(a)}else G.visible=a.p.vis!==false}}
}

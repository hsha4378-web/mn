// Small buildings that belong to the player or came later: the shop of the quarter, the own workshop, the animal market. Each stands on a free piece of ground.
// Their walls are handed to the tile they stand on, so that people, cars and cameras find them like every other wall. h: what main.js lends (see YRD there).
import {T} from './gfx.js';
import {Kit} from './house.js';
const hyp=Math.hypot;
/* where: [x, z]; the front looks at the nearest road */
export const YARD={shop2:{at:[-19,-487]},work:{at:[-389,-582]},fair:{at:[-577,-242]}};
const roof=(F,w,d,y,c)=>{/* corrugated sheets that fall to the back */for(let i=0,n=Math.round(w/.22);i<n;i++)F.g(i%2?c:'#8d9498',new T.BoxGeometry(w/n+.004,i%2?.05:.03,d).rotateX(-.06).translate(-w/2+(i+.5)*w/n,y,0))};
const MAKE={
  shop2(F){const w=5.2,d=4.2,h=3.1;F.b('#8f8a80',0,-.6,0,w+1,.68,d+2.2);F.b('#d8c9a8',0,.08,-.05,w,h,d-.1,1);F.b('#efe7d5',0,.08,.0,w+.02,.45,d+.02);F.b('#7a6a50',0,h+.05,0,w+.3,.22,d+.5);F.b('#cfc3a4',0,h+.27,0,w+.1,.3,d+.1);
    for(const s of[-1,1]){F.b('#b7ab91',s*(w/2-.14),.08,d/2,.28,h,.1);F.b('#5c6b70',s*(w/2+.03),1.1,-.4,.05,1.1,1.3);F.b('*#9fc4d6',s*(w/2+.045),1.18,-.4,.04,.94,1.14)}
    F.b('#dfe3e2',1.9,2.05,-d/2-.18,.8,.55,.34);F.b('#3a3d40',1.9,2.12,-d/2-.36,.44,.4,.02);
    /* a bench, water bottles, a lamp */F.b('#7a5636',-2.05,.42,d/2+.55,1,.06,.36,1);for(const s of[-.4,.4])F.b('#4c3726',-2.05+s,.08,d/2+.55,.06,.36,.3);for(let i=0;i<4;i++)F.g('#7fb6d6',new T.CylinderGeometry(.13,.13,.4,14).translate(1.85+i%2*.29,.29,d/2+.35+(i>>1)*.29));F.g('*#ffe9b0',new T.SphereGeometry(.09,12,8).translate(0,h-.02,d/2+.3));F.b('#33363a',0,h+.06,d/2+.16,.03,.03,.3)},
  work(F,s){const w=7.4,d=7,h=3.5;F.b('#7f7c76',0,-.7,0,w+.8,.76,d+2.4);F.b('#b9b1a0',0,.05,-d/2+.1,w,h-.25,.2,1);F.b('#b9b1a0',-w/2+.1,.05,-.6,.2,h-.2,d-1.3,1);F.b('#8c867a',0,.05,-d/2+.22,w-.2,1.1,.04);
    for(const z of[-d/2+.3,0,d/2-.15])F.b('#3f5560',w/2-.1,.05,z,.13,h-.1,.13,1);F.b('#3f5560',-w/2+.12,.05,d/2-.15,.13,h-.1,.13,1);F.b('#3f5560',0,h-.12,d/2-.15,w,.16,.12);roof(F,w+.6,d+.8,h+.12,'#a7b0b4');
    /* the bench with vice, drawers, tools on the wall, tyres, an engine on a stand, drums */F.b('#5d4329',-1.6,.8,-d/2+.6,3.2,.08,.75,1);for(const x of[-3.05,-.2])F.b('#46525a',x,.05,-d/2+.6,.1,.76,.6);F.b('#b3271c',1.1,.05,-d/2+.55,.9,1.15,.55,1);for(let i=0;i<5;i++)F.b('#d8dcdd',1.1,.17+i*.2,-d/2+.83,.7,.03,.02);F.b('#2f4f73',-2.6,.88,-d/2+.55,.2,.2,.32);F.b('#6c757b',-2.6,1.05,-d/2+.68,.24,.1,.12);
    F.b('#6b4f33',-1.6,1.35,-d/2+.23,2.8,1.1,.04);for(let i=0;i<13;i++)F.b(['#c9ced1','#8a9196','#c23a2a','#d9a020'][i%4],-2.85+i*.21,1.55+(i%3)*.05,-d/2+.27,.05,.3+(i*7%4)*.1,.03);
    for(let i=0;i<4;i++)F.g('#17181a',new T.TorusGeometry(.24,.1,8,20).rotateX(Math.PI/2).translate(2.65,.17+i*.21,-d/2+.65));F.S.push([2.65,-d/2+.65,.34,.34,0,.9]);for(let i=0;i<2;i++){F.g(i?'#1f5f8f':'#a8432a',new T.CylinderGeometry(.29,.29,.88,20).translate(-w/2+.6,.5,1.1+i*.68));F.S.push([-w/2+.6,1.1+i*.68,.28,.28,0,.95])}
    F.b('*#fff1cc',-1.6,h-.3,0,1.3,.05,.16);F.b('*#fff1cc',1.6,h-.3,0,1.3,.05,.16);if(s)F.sign=[0,h+.42,d/2+.1,3.6,.66]},
  fair(F){const post=(x,z)=>F.b('#6b4e33',x,-.3,z,.11,1.55,.11),rail=(x0,z0,x1,z1)=>{const l=hyp(x1-x0,z1-z0),a=x0===x1;for(const y of[.35,.72,1.08])F.b('#85643f',(x0+x1)/2,y,(z0+z1)/2,a?.05:l,.09,a?l:.05);F.S.push([(x0+x1)/2,(z0+z1)/2,a?.06:l/2,a?l/2:.06,0,1.2])},pen=(x,z,w,d)=>{for(const s of[-1,1])for(const q of[-1,0,1]){post(x+s*w/2,z+q*d/2);if(!q)post(x,z+s*d/2)}rail(x-w/2,z-d/2,x+w/2,z-d/2);rail(x-w/2,z-d/2,x-w/2,z+d/2);rail(x+w/2,z-d/2,x+w/2,z+d/2);rail(x-w/2,z+d/2,x+w/2,z+d/2)};
    pen(-7.5,-5,6,6);pen(0,-5,6,6);pen(7.5,-5,6,6);
    /* the trough, hay, scales, an awning with tea */F.b('#8a9297',-7.5,.02,-7.1,2.4,.42,.6);F.b('#5d8fae',-7.5,.4,-7.1,2.2,.03,.46);for(let i=0;i<7;i++)F.b(i%2?'#b89a4c':'#c4a85a',9.2+(i%2)*.0,.0+(i>>1)*.4,1.4+(i%2)*.6,.95,.4,.55,i<2);F.b('#4c5a62',4.6,.02,2,1.5,.12,1.2);F.b('#4c5a62',4.6,.1,1.45,.08,1.2,.08);F.g('#e8e4d6',new T.CylinderGeometry(.3,.3,.08,20).rotateX(Math.PI/2).translate(4.6,1.4,1.5));F.b('#b3271c',4.6,1.38,1.56,.03,.22,.01);
    for(const x of[-9,-5])for(const z of[1.2,4])F.b('#6b4e33',x,-.2,z,.1,2.6,.1,1);for(let i=0;i<8;i++)F.b(i%2?'#b23a2c':'#e9e2d2',-9+i*.58-.0,2.4,2.6,.58,.05,3.4);F.b('#7a5636',-7,.7,2.2,1.4,.06,.8,1);for(const s of[-1,1])F.b('#4c3726',-7+s*.6,0,2.2,.07,.7,.6);F.g('#c08a3a',new T.CylinderGeometry(.13,.16,.36,16).translate(-7.3,.94,2.2));for(let i=0;i<4;i++)F.g('#b5562a',new T.CylinderGeometry(.03,.025,.09,10).translate(-6.9+i*.14,.8,2.15));F.sign=[-7,2.95,4.35,3.4,.62]}};
export class Yards{
  constructor(h){this.h=h;this.o={};this.t=0}
  /* place and turn, the same every time */
  spot(k){const Y=YARD[k];if(!Y.yaw&&Y.yaw!==0){const r=this.h.road(...Y.at);Y.yaw=Math.atan2(r[0]-Y.at[0],r[1]-Y.at[1]);Y.c=Math.cos(Y.yaw);Y.s=Math.sin(Y.yaw);Y.r=r}return Y}
  w(k,x,z){const Y=this.spot(k);return[Y.at[0]+Y.c*x+Y.s*z,Y.at[1]-Y.s*x+Y.c*z]}
  y(k){const Y=this.spot(k);if(Y.y===undefined){let y=-1e9;for(const x of[-2.5,0,2.5])for(const z of[-2,0,2])y=Math.max(y,this.h.ground(...this.w(k,x,z)));Y.y=y}return Y.y}
  kit(k,sign){const F=new Kit();MAKE[k](F,sign);return F}
  /* the walls go into the tile when it is made (world.js onTile) */
  tile(o){const r=o.r;for(const k in YARD){const Y=this.spot(k);if(Y.at[0]<r.X||Y.at[1]<r.Z||Y.at[0]>=r.X+256||Y.at[1]>=r.Z+256)continue;const F=this.kit(k),y=this.y(k),S=[];for(const q of F.S){const[x,z]=this.w(k,q[0],q[1]);S.push(x,z,q[2],q[3],Y.c,Y.s,y+q[4],y+q[5]);if(r.cl)r.cl.push([x,y+(q[4]+q[5])/2,z,q[2],(q[5]-q[4])/2,q[3],Y.c,Y.s,0])}for(const L of F.m.values())for(const g of L)g.dispose();const a=new(r.fs?r.fs.constructor:Float32Array)((r.fs?r.fs.length:0)+S.length);if(r.fs)a.set(r.fs);a.set(S,r.fs?r.fs.length:0);r.fs=a;o.fg=null}}
  board(g,s,t,c='#23465e'){const e=document.createElement('canvas');e.width=1024;e.height=192;const x=e.getContext('2d');x.fillStyle=c;x.fillRect(0,0,1024,192);x.strokeStyle='#e9c65b';x.lineWidth=10;x.strokeRect(12,12,1000,168);x.fillStyle='#fff';x.textAlign='center';x.textBaseline='middle';x.direction='rtl';let f=104;do x.font=`700 ${f}px Vazirmatn,sans-serif`;while(x.measureText(t).width>940&&(f-=4)>30);x.fillText(t,512,104);const m=new T.CanvasTexture(e);m.colorSpace=T.SRGBColorSpace;m.anisotropy=4;const q=new T.Mesh(new T.BoxGeometry(s[3],s[4],.07).translate(s[0],s[1],s[2]),new T.MeshStandardMaterial({map:m,roughness:.55,emissive:'#fff',emissiveMap:m,emissiveIntensity:.15}));q.castShadow=true;g.add(q)}
  drop(k){const g=this.o[k];if(!g)return;this.h.scene.remove(g);g.traverse(o=>{if(o.geometry){o.geometry.dispose();if(o.material.map)o.material.map.dispose();o.material.dispose()}});delete this.o[k]}
  update(dt,me){if((this.t-=dt)>0)return;this.t=.5;for(const k in YARD){const Y=this.spot(k),d=hyp(me.x-Y.at[0],me.z-Y.at[1]),t=me.city?this.h.title(k):null,g=this.o[k];if(g&&(d>230||t!==g.tt||!me.city))this.drop(k);if(!this.o[k]&&d<200&&me.city){const F=this.kit(k,1),G=this.o[k]=new T.Group();G.tt=t;F.done(G);if(F.sign&&t)this.board(G,F.sign,t);G.position.set(Y.at[0],this.y(k),Y.at[1]);G.rotation.y=Y.yaw;this.h.scene.add(G)}}}
}

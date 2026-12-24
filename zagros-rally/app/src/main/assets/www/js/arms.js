// The weapons of the game: what each does, how it looks (one mesh each, no real make), and how the player carries them:
// one in the hands, the other on the back or at the hip, the rest in the bag on his back.
import {T,clamp} from './gfx.js';
import {BN} from './people.js';
/* n name, d harm at the chest, c harm to a car, r seconds between shots, m magazine, a goes on while held, s spread in radians, z view when aiming, L length of reach, k kick, p pellets, q long, $ price, $a price of a magazine */
export const ARM={
  pistol:{n:'دەمانچە',d:2.4,c:9,r:.24,m:12,s:.012,z:40,L:70,k:.02,p:1,$:300,$a:20,t:1.1},
  smg:{n:'ڕەشاشی بچووک',d:1.5,c:6,r:.085,m:30,a:1,s:.022,z:40,L:80,k:.011,p:1,q:1,$:900,$a:40,t:1.5},
  shot:{n:'ساچمەزەن',d:1.1,c:5,r:.85,m:6,s:.045,z:42,L:38,k:.055,p:8,q:1,$:800,$a:35,t:2.2},
  ak:{n:'کڵاشینکۆف',d:2.8,c:13,r:.11,m:30,a:1,s:.013,z:32,L:140,k:.017,p:1,q:1,$:1500,$a:60,t:1.9},
  sniper:{n:'قەناس',d:6,c:38,r:1.25,m:5,s:.0008,z:11,L:260,k:.06,p:1,q:1,sc:1,$:2400,$a:70,t:2.6},
  rev:{n:'ڕیڤۆڵڤەر',d:4.4,c:16,r:.48,m:6,s:.008,z:38,L:80,k:.045,p:1,$:500,$a:25,t:2},
  m4:{n:'ئێم ٤',d:2.5,c:11,r:.085,m:30,a:1,s:.009,z:30,L:150,k:.012,p:1,q:1,$:1700,$a:60,t:1.7},
  bkc:{n:'بی کەی سی',d:3,c:15,r:.09,m:100,a:1,s:.02,z:38,L:150,k:.016,p:1,q:1,$:2800,$a:150,t:4},
  svd:{n:'دراگۆنۆف',d:4.8,c:24,r:.36,m:10,s:.0014,z:16,L:230,k:.035,p:1,q:1,sc:1,$:2200,$a:70,t:2.2},
  rpg:{n:'ئاربیجی',d:0,c:0,r:1,m:1,s:.004,z:36,L:200,k:.07,p:1,q:1,rk:1,$:3000,$a:150,t:2.8}};
const ST=[.028,.03,.034],BK=[.012,.012,.014],WD=[.2,.085,.035],AL=[.09,.095,.1],GRN=[.06,.075,.04];
/* parts: [x,y,z size, X,Y,Z middle, colour, turn about x]; the origin is where the right hand holds it, +z is forwards */
const B={
  pistol:[[.026,.034,.18,0,.03,.045,ST],[.022,.02,.13,0,.006,.045,BK],[.026,.105,.044,0,-.045,-.022,BK,.16],[.007,.012,.008,0,.052,-.036,BK],[.005,.01,.008,0,.052,.128,BK],[.006,.03,.045,0,-.02,.022,BK]],
  smg:[[.042,.07,.26,0,.035,.06,ST],[.018,.018,.14,0,.045,.25,BK],[.03,.1,.045,0,-.045,0,BK,.2],[.024,.17,.036,0,-.07,.13,ST,-.08],[.012,.012,.2,.016,.045,-.16,BK],[.012,.012,.2,-.016,.045,-.16,BK],[.04,.1,.02,0,.015,-.26,BK],[.008,.03,.01,0,.085,.18,BK],[.02,.02,.03,0,.082,-.04,BK]],
  shot:[[.036,.06,.24,0,.03,.03,ST],[.024,.024,.56,0,.048,.4,BK],[.024,.024,.46,0,.02,.36,ST],[.044,.044,.17,0,.018,.34,WD],[.034,.09,.05,0,-.035,-.06,WD,.5],[.036,.085,.3,0,-.01,-.23,WD,.13],[.038,.125,.02,0,-.03,-.385,BK],[.006,.012,.01,0,.066,.67,AL]],
  ak:[[.038,.06,.27,0,.03,.03,ST],[.034,.02,.25,0,.068,.02,ST],[.03,.1,.04,0,-.05,-.03,WD,.25],[.016,.016,.42,0,.04,.42,BK],[.042,.05,.19,0,.032,.26,WD],[.022,.022,.2,0,.07,.28,ST],[.026,.09,.05,0,-.035,.1,ST,-.15],[.026,.09,.05,0,-.11,.125,ST,-.4],[.026,.07,.05,0,-.175,.165,ST,-.65],[.034,.075,.25,0,.005,-.23,WD,.12],[.036,.11,.02,0,-.012,-.355,BK],[.008,.045,.012,0,.075,.58,BK],[.02,.022,.04,0,.088,.13,BK]],
  sniper:[[.04,.055,.3,0,.03,.04,ST],[.02,.02,.66,0,.044,.5,BK],[.03,.03,.07,0,.044,.85,ST],[.048,.05,.42,0,.005,.2,AL],[.032,.1,.045,0,-.045,-.05,AL,.3],[.04,.1,.3,0,-.004,-.25,AL,.06],[.044,.13,.02,0,-.012,-.41,BK],[.04,.04,.24,0,.108,.02,BK],[.052,.052,.05,0,.108,.155,ST],[.046,.046,.04,0,.108,-.11,ST],[.014,.04,.02,0,.075,.09,ST],[.014,.04,.02,0,.075,-.05,ST],[.028,.06,.08,0,-.03,.07,ST],[.012,.012,.2,.05,-.03,.42,ST,.5],[.012,.012,.2,-.05,-.03,.42,ST,.5]],
  rev:[[.024,.04,.09,0,.03,.0,AL],[.016,.02,.13,0,.045,.1,AL],[.012,.014,.11,0,.024,.1,AL],[.042,.042,.05,0,.026,.015,ST],[.028,.1,.042,0,-.045,-.035,WD,.3],[.006,.014,.01,0,.06,.155,ST],[.006,.03,.045,0,-.015,.015,ST]],
  m4:[[.036,.055,.25,0,.035,.03,BK],[.015,.015,.38,0,.045,.42,BK],[.044,.048,.22,0,.042,.26,ST],[.028,.1,.038,0,-.045,-.04,BK,.3],[.024,.13,.05,0,-.055,.075,ST,-.12],[.03,.03,.14,0,.04,-.16,BK],[.034,.1,.11,0,.015,-.26,BK],[.016,.05,.012,0,.085,.4,BK],[.03,.035,.1,0,.085,.0,ST],[.012,.012,.03,0,.045,.62,ST]],
  bkc:[[.046,.075,.34,0,.03,.03,ST],[.02,.02,.56,0,.045,.48,BK],[.03,.012,.26,0,.085,.3,BK],[.014,.014,.34,0,.015,.38,BK],[.03,.1,.04,0,-.05,-.05,WD,.25],[.09,.11,.12,.02,-.07,.1,GRN],[.036,.09,.24,0,.0,-.25,WD,.1],[.04,.12,.02,0,-.01,-.375,BK],[.01,.01,.24,.045,-.03,.56,ST,.6],[.01,.01,.24,-.045,-.03,.56,ST,.6],[.034,.034,.05,0,.045,.76,ST]],
  svd:[[.036,.055,.3,0,.03,.03,ST],[.016,.016,.5,0,.042,.5,BK],[.04,.045,.24,0,.034,.3,WD],[.028,.09,.04,0,-.045,-.05,WD,.3],[.026,.09,.07,0,-.03,.09,ST,-.1],[.03,.03,.26,0,.012,-.2,WD],[.03,.03,.22,0,-.06,-.23,WD,.25],[.034,.13,.03,0,-.03,-.34,WD],[.034,.034,.26,0,.1,-.01,BK],[.044,.044,.05,0,.1,.13,ST],[.012,.04,.03,0,.07,.0,ST],[.024,.024,.06,0,.042,.76,ST]],
  rpg:[[.05,.05,.86,0,.06,-.05,GRN],[.062,.062,.24,0,.06,-.02,WD],[.085,.085,.06,0,.06,-.49,GRN],[.026,.1,.04,0,-.03,-.02,WD,.2],[.026,.09,.035,0,-.03,.16,WD,.1],[.05,.05,.1,0,.06,.42,GRN],[.088,.088,.14,0,.06,.52,GRN],[.056,.056,.08,0,.06,.62,GRN],[.026,.026,.06,0,.06,.68,ST],[.02,.06,.08,-.04,.12,.05,BK]],
  rocket:[[.05,.05,.1,0,0,0,GRN],[.088,.088,.14,0,0,.1,GRN],[.05,.05,.08,0,0,.2,GRN],[.02,.02,.4,0,0,-.22,ST],[.16,.006,.08,0,0,-.4,ST],[.006,.16,.08,0,0,-.4,ST]]};
const build=L=>{const P=[],N=[],C=[],I=[];for(const[x,y,z,X,Y,Z,c,r]of L){const g=new T.BoxGeometry(x,y,z);if(r)g.rotateX(r);g.translate(X,Y,Z);const p=g.attributes.position.array,n=g.attributes.normal.array,o=P.length/3;P.push(...p);N.push(...n);for(let i=0;i<p.length/3;i++)C.push(...c);for(const i of g.index.array)I.push(i+o);g.dispose()}const G=new T.BufferGeometry();G.setAttribute('position',new T.Float32BufferAttribute(P,3));G.setAttribute('normal',new T.Float32BufferAttribute(N,3));G.setAttribute('color',new T.Float32BufferAttribute(C,3));G.setIndex(I);return G};
const GEO={};let MT=null,MB=null;
export const muzzle={pistol:.15,smg:.33,shot:.7,ak:.65,sniper:.9,rev:.18,m4:.65,bkc:.8,svd:.8,rpg:.72};
export function gunMesh(k){MT=MT||new T.MeshStandardMaterial({vertexColors:true,roughness:.42,metalness:.45});const o=new T.Mesh(GEO[k]=GEO[k]||build(B[k]),MT);o.castShadow=true;o.rotation.order='YXZ';o.k=k;return o}
const GR=[.045,.055,.035],GD=[.028,.032,.022],SR=[.02,.02,.02];
const bag=()=>{MB=MB||new T.MeshStandardMaterial({vertexColors:true,roughness:.92});const o=new T.Mesh(GEO.bag=GEO.bag||build([[.3,.4,.13,0,0,-.065,GR],[.26,.34,.05,0,-.01,-.145,GR],[.22,.16,.05,0,-.09,-.185,GD],[.27,.07,.16,0,.19,-.07,GD,.12],[.05,.17,.09,.17,-.08,-.07,GD],[.05,.17,.09,-.17,-.08,-.07,GD],[.04,.34,.02,.11,.02,.01,SR],[.04,.34,.02,-.11,.02,.01,SR],[.025,.3,.012,.07,.02,-.175,SR],[.025,.3,.012,-.07,.02,-.175,SR]]),MB);o.castShadow=true;return o};
const V=new T.Vector3(),Q=new T.Quaternion(),Q2=new T.Quaternion(),E=new T.Euler(0,0,0,'YXZ'),UP=new T.Vector3(0,1,0);
/* what hangs on the player. f = the fight (js/fight.js) */
export class Carry{
  constructor(scene){this.s=scene;this.m={};this.p=null;this.bag=null;this.aim=0;this.pit=0;this.rc=0;this.low=1;this.o=new T.Vector3();this.d=new T.Vector3()}
  get(k){let o=this.m[k];if(!o){o=this.m[k]=gunMesh(k);this.s.add(o)}return o}
  /* cur in the hands, oth on the back; the rest is out of sight */
  set(p,cur,oth,has){if(this.p!==p){if(this.p)this.p.hold=null;this.p=p;if(p)p.hold=(p,P)=>this.hang(p,P)}this.cur=cur;this.oth=oth;this.has=has;if(cur)this.get(cur);if(oth)this.get(oth);if(has&&!this.bag){this.bag=bag();this.s.add(this.bag)}}
  hang(p,P){const vis=p.vis!==false&&!this.gone;for(const k in this.m)this.m[k].visible=vis&&(k===this.cur||k===this.oth);if(this.bag)this.bag.visible=vis&&this.has&&!p.nohead;
    const g=P.gq,on=(o,b,x,y,z,ax,ay,az)=>{const q=P.at(b);Q.set(g[b*4],g[b*4+1],g[b*4+2],g[b*4+3]);V.set(x,y,z).applyQuaternion(Q);o.position.set(q[0]+V.x,q[1]+V.y,q[2]+V.z);o.quaternion.copy(Q).multiply(Q2.setFromEuler(E.set(ax,ay,az,'YXZ')))};
    if(this.bag&&this.has)on(this.bag,BN.chest,0,-.02,-.1,0,0,0);
    if(this.oth){const o=this.m[this.oth];ARM[this.oth].q?on(o,BN.chest,-.07,-.06,this.has?-.33:-.17,-1.15,Math.PI/2,0):on(o,BN.pelvis,-.19,-.02,.02,Math.PI/2,0,0)}
    if(this.cur){const o=this.m[this.cur],q=P.at(BN.har),y=this.yaw,b=this.pit;const c=Math.cos(b),fx=Math.sin(y)*c,fz=Math.cos(y)*c,fy=Math.sin(b);o.position.set(q[0]+fx*.085,q[1]+fy*.085+.03*c,q[2]+fz*.085);o.rotation.set(-b,y,0);o.updateMatrixWorld();this.o.set(0,.045,muzzle[this.cur]).applyMatrix4(o.matrixWorld);this.d.set(fx,fy,fz)}}
  /* both hands on the weapon. u: 0 held low … 1 at the eye; pitch upwards; re = 0…1 while the magazine is changed */
  hands(rd,p,yaw,pitch,dt,up,re){const w=ARM[this.cur],k1=1-Math.exp(-dt*13);this.aim+=(up-this.aim)*k1;this.rc*=Math.exp(-dt*11);const u=Math.max(this.aim,p.pr||0),L=w.q,r=Math.sin(clamp(re,0,1)*Math.PI);
    /* a long one is held low across the body, a pistol points at the ground */this.pit=pitch*u-(1-u)*(L?.5:.9)-r*.35+this.rc*.07;this.yaw=yaw+(1-u)*(L?.55:.12)+r*.25;
    const b=this.pit,s=Math.sin(p.yaw),c=Math.cos(p.yaw),cr=p.cr||0,pr=p.pr||0,X=L?.115:.03,Y=(1.4+(u-1)*(L?.24:.3)*(1-pr)-r*.06-cr*.5)*(1-pr)+pr*.22,F=(L?.2:.44-.2*(1-u))-this.rc*.045+cr*.2+pr*.62*2,px=p.x-c*X+s*F*.5,py=p.y+Y+Math.sin(pitch*u)*.2,pz=p.z+s*X+c*F*.5;
    const cb=Math.cos(b),fx=Math.sin(this.yaw)*cb,fz=Math.cos(this.yaw)*cb,fy=Math.sin(b),put=(k,f,sx,h,q)=>{k.p[0]=px+fx*f-Math.cos(this.yaw)*sx;k.p[1]=py+fy*f+h;k.p[2]=pz+fz*f+Math.sin(this.yaw)*sx;k.d[0]=-c*q*.7;k.d[1]=-1;k.d[2]=s*q*.7;k.w=1;k.n=0;k.g=.95};
    const f0=F*.5;put(rd.R,f0,0,0,1);const fw=L?({smg:.2,shot:.3,ak:.24,sniper:.3,m4:.25,bkc:.2,svd:.27,rpg:.17})[this.cur]:.0;put(rd.L,f0+fw-r*.16,L?-.035:-.055,(L?-.035:-.03)-r*.1,-1);
    Q.setFromEuler(E.set(-b,this.yaw,0,'YXZ'));rd.fq.copy(Q).multiply(Q2.setFromAxisAngle(UP,Math.PI));rd.hand(rd.R,[-.12,-.25,-1],[-1,.1,.1]);if(L)rd.hand(rd.L,[.55,.35,-.8],[.25,1,-.1]);else rd.hand(rd.L,[.3,-.2,-1],[1,.15,0])}
}
/* a side view of a weapon for the bag */
export function gunIcon(c,k){const g=c.getContext('2d'),L=B[k],sh=!ARM[k].q,Z0=sh?-.16:-.5,W=sh?.42:1.44,s=c.width/W,X=z=>c.width-(z-Z0)*s,Y=y=>c.height*(sh?.4:.42)-y*s;for(const[,y,z,,yy,zz,q,r]of L){g.save();g.translate(X(zz),Y(yy));g.rotate(r||0);const v=q.map(e=>Math.round(255*Math.min(1,Math.sqrt(e)*1.5+.16)));g.fillStyle=`rgb(${v})`;g.fillRect(-z*s/2,-y*s/2,z*s,y*s);g.restore()}}

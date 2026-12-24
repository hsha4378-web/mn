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
/* scopes that can be put on: n name, z view, $ price; x = it magnifies, the eye looks through the glass */
export const SC={dot:{n:'ڕێد دۆت',s:'دۆت',z:40,$:150},x2:{n:'سکۆبی ×٢',s:'×٢',z:24,x:2,$:300},x4:{n:'سکۆبی ×٤',s:'×٤',z:13,x:4,$:600},x8:{n:'سکۆبی ×٨',s:'×٨',z:7,x:8,$:1200}};
/* iron sights: height of the line of sight, where the notch and the post are, the top of the weapon under the post, how far the eye is behind the notch, where a scope sits */
const IR={pistol:[.066,-.036,.125,.046,.4,.03],rev:[.076,-.03,.155,.055,.42,.0],smg:[.1,-.04,.18,.07,.27,.07],shot:[.086,.1,.67,.06,.34,.07],ak:[.106,.13,.58,.048,.33,.06],m4:[.108,-.03,.4,.064,.25,.05],bkc:[.114,.02,.7,.055,.3,.1],rpg:[.128,.06,.36,.085,.3,.1]};
/* which scopes fit */export const fits=k=>ARM[k].sc||ARM[k].rk?[]:ARM[k].q?['dot','x2','x4','x8']:['dot'];
const ST=[.028,.03,.034],BK=[.012,.012,.014],WD=[.2,.085,.035],AL=[.09,.095,.1],GRN=[.06,.075,.04];
/* parts: [x,y,z size, X,Y,Z middle, colour, turn about x]; the origin is where the right hand holds it, +z is forwards */
const B={
  pistol:[[.026,.034,.18,0,.03,.045,ST],[.022,.02,.13,0,.006,.045,BK],[.026,.105,.044,0,-.045,-.022,BK,.16],[.006,.03,.045,0,-.02,.022,BK]],
  smg:[[.042,.07,.26,0,.035,.06,ST],[.018,.018,.14,0,.045,.25,BK],[.03,.1,.045,0,-.045,0,BK,.2],[.024,.17,.036,0,-.07,.13,ST,-.08],[.012,.012,.2,.016,.045,-.16,BK],[.012,.012,.2,-.016,.045,-.16,BK],[.04,.1,.02,0,.015,-.26,BK]],
  shot:[[.036,.06,.24,0,.03,.03,ST],[.024,.024,.56,0,.048,.4,BK],[.024,.024,.46,0,.02,.36,ST],[.044,.044,.17,0,.018,.34,WD],[.034,.09,.05,0,-.035,-.06,WD,.5],[.036,.085,.3,0,-.01,-.23,WD,.13],[.038,.125,.02,0,-.03,-.385,BK]],
  ak:[[.038,.06,.27,0,.03,.03,ST],[.03,.022,.25,0,.067,.02,ST],[.032,.006,.008,0,.077,-.06,BK],[.032,.006,.008,0,.077,-.02,BK],[.032,.006,.008,0,.077,.02,BK],[.032,.006,.008,0,.077,.06,BK],[.03,.1,.04,0,-.05,-.03,WD,.25],[.016,.016,.42,0,.04,.42,BK],[.042,.05,.19,0,.032,.26,WD],[.022,.022,.2,0,.07,.28,ST],[.026,.09,.05,0,-.035,.1,ST,-.15],[.026,.09,.05,0,-.11,.125,ST,-.4],[.026,.07,.05,0,-.175,.165,ST,-.65],[.034,.075,.25,0,.005,-.23,WD,.12],[.036,.11,.02,0,-.012,-.355,BK]],
  sniper:[[.04,.055,.3,0,.03,.04,ST],[.02,.02,.66,0,.044,.5,BK],[.03,.03,.07,0,.044,.85,ST],[.048,.05,.42,0,.005,.2,AL],[.032,.1,.045,0,-.045,-.05,AL,.3],[.04,.1,.3,0,-.004,-.25,AL,.06],[.044,.13,.02,0,-.012,-.41,BK],[.04,.04,.24,0,.108,.02,BK],[.052,.052,.05,0,.108,.155,ST],[.046,.046,.04,0,.108,-.11,ST],[.014,.04,.02,0,.075,.09,ST],[.014,.04,.02,0,.075,-.05,ST],[.028,.06,.08,0,-.03,.07,ST],[.012,.012,.2,.05,-.03,.42,ST,.5],[.012,.012,.2,-.05,-.03,.42,ST,.5]],
  rev:[[.024,.04,.09,0,.03,.0,AL],[.016,.02,.13,0,.045,.1,AL],[.012,.014,.11,0,.024,.1,AL],[.042,.042,.05,0,.026,.015,ST],[.028,.1,.042,0,-.045,-.035,WD,.3],[.006,.03,.045,0,-.015,.015,ST]],
  m4:[[.036,.055,.25,0,.035,.03,BK],[.015,.015,.38,0,.045,.42,BK],[.044,.048,.22,0,.042,.26,ST],[.028,.1,.038,0,-.045,-.04,BK,.3],[.024,.13,.05,0,-.055,.075,ST,-.12],[.03,.03,.14,0,.04,-.16,BK],[.034,.1,.11,0,.015,-.26,BK],[.022,.012,.3,0,.066,.08,BK],[.024,.02,.03,0,.05,.4,BK],[.012,.012,.03,0,.045,.62,ST]],
  bkc:[[.046,.075,.34,0,.03,.03,ST],[.02,.02,.56,0,.045,.48,BK],[.03,.012,.26,0,.085,.3,BK],[.014,.014,.34,0,.015,.38,BK],[.03,.1,.04,0,-.05,-.05,WD,.25],[.09,.11,.12,.02,-.07,.1,GRN],[.036,.09,.24,0,.0,-.25,WD,.1],[.04,.12,.02,0,-.01,-.375,BK],[.01,.01,.24,.045,-.03,.56,ST,.6],[.01,.01,.24,-.045,-.03,.56,ST,.6],[.034,.034,.05,0,.045,.76,ST]],
  svd:[[.036,.055,.3,0,.03,.03,ST],[.016,.016,.5,0,.042,.5,BK],[.04,.045,.24,0,.034,.3,WD],[.028,.09,.04,0,-.045,-.05,WD,.3],[.026,.09,.07,0,-.03,.09,ST,-.1],[.03,.03,.26,0,.012,-.2,WD],[.03,.03,.22,0,-.06,-.23,WD,.25],[.034,.13,.03,0,-.03,-.34,WD],[.034,.034,.26,0,.1,-.01,BK],[.044,.044,.05,0,.1,.13,ST],[.012,.04,.03,0,.07,.0,ST],[.024,.024,.06,0,.042,.76,ST]],
  rpg:[[.05,.05,.86,0,.06,-.05,GRN],[.062,.062,.24,0,.06,-.02,WD],[.085,.085,.06,0,.06,-.49,GRN],[.026,.1,.04,0,-.03,-.02,WD,.2],[.026,.09,.035,0,-.03,.16,WD,.1],[.05,.05,.1,0,.06,.42,GRN],[.088,.088,.14,0,.06,.52,GRN],[.056,.056,.08,0,.06,.62,GRN],[.026,.026,.06,0,.06,.68,ST],[.014,.03,.05,-.036,.1,.05,BK]],
  rocket:[[.05,.05,.1,0,0,0,GRN],[.088,.088,.14,0,0,.1,GRN],[.05,.05,.08,0,0,.2,GRN],[.02,.02,.4,0,0,-.22,ST],[.16,.006,.08,0,0,-.4,ST],[.006,.16,.08,0,0,-.4,ST]]};
for(const k in IR){const[y,a,b,t]=IR[k],L=b-a>.25,f=L?.0085:.0055,g=L?.021:.014;B[k].push([.036,.008,.012,0,y-.017,a,BK],[.011,.018,.009,.0125,y-.008,a,BK],[.011,.018,.009,-.0125,y-.008,a,BK],[f,.026,.004,0,y-.013,b,AL],[f,.007,.003,0,y-.0035,b-.003,[.95,.1,.03]],[.004,.03,.008,g,y-.004,b,BK],[.004,.03,.008,-g,y-.004,b,BK],[g*2+.004,.005,.01,0,y-.0185,b,BK],[.01,Math.max(.006,y-.016-t),.012,0,(y-.016+t)/2,b,BK]);if(y-.016-t>.004&&k!=='m4')B[k].push([.016,.012,.02,0,y-.022,a,ST])}
/* the scopes, by themselves; the middle of the glass is at y .03 */
const SB={dot:[[.03,.012,.075,0,-.004,0,BK],[.004,.05,.03,.024,.028,.0,BK],[.004,.05,.03,-.024,.028,.0,BK],[.052,.004,.03,0,.054,.0,BK],[.012,.012,.02,.03,.006,-.02,ST]],
  x2:[[.024,.014,.05,0,-.001,0,BK],[.044,.044,.11,0,.03,0,BK],[.048,.048,.02,0,.03,.05,ST],[.012,.018,.016,0,.057,0,ST]],
  x4:[[.02,.016,.03,0,.0,.05,ST],[.02,.016,.03,0,.0,-.05,ST],[.034,.034,.2,0,.03,0,BK],[.05,.05,.06,0,.03,.12,BK],[.044,.044,.05,0,.03,-.11,BK],[.016,.016,.022,0,.053,0,ST],[.02,.014,.014,.024,.03,0,ST]],
  x8:[[.02,.016,.03,0,.0,.06,ST],[.02,.016,.03,0,.0,-.06,ST],[.036,.036,.26,0,.03,0,BK],[.06,.06,.1,0,.03,.17,BK],[.048,.048,.07,0,.03,-.15,BK],[.02,.02,.026,0,.055,0,ST],[.026,.016,.016,.026,.03,0,ST]]};
/* boxes with bevelled, lighter edges; what is as wide as high and long is a tube */
const build=L=>{const P=[],N=[],C=[],v=new T.Vector3(),n=new T.Vector3(),e1=new T.Vector3(),e2=new T.Vector3(),X_=new T.Vector3(1,0,0);
  for(const[x,y,z,X,Y,Z,c,r]of L){const add=(q,m,k)=>{v.set(...q);n.set(...m);if(r){v.applyAxisAngle(X_,r);n.applyAxisAngle(X_,r)}P.push(v.x+X,v.y+Y,v.z+Z);N.push(n.x,n.y,n.z);C.push(c[0]*k,c[1]*k,c[2]*k)};
    if(x===y&&z>x*.45){const M=16,R=x/2;for(let i=0;i<M;i++){const a=i/M*6.28319,b=(i+1)/M*6.28319,p=[Math.cos(a),Math.sin(a)],q=[Math.cos(b),Math.sin(b)],A=[p[0]*R,p[1]*R,-z/2],B_=[q[0]*R,q[1]*R,-z/2],C_=[q[0]*R,q[1]*R,z/2],D=[p[0]*R,p[1]*R,z/2],na=[p[0],p[1],0],nb=[q[0],q[1],0];for(const[u,w]of[[A,na],[B_,nb],[C_,nb],[A,na],[C_,nb],[D,na]])add(u,w,1);for(const u of[[0,0,z/2],D,C_])add(u,[0,0,1],.6);for(const u of[[0,0,-z/2],B_,A])add(u,[0,0,-1],.6)}continue}
    const d=[x,y,z],a=d.indexOf(Math.max(...d)),u=(a+1)%3,w=(a+2)%3,U=d[u]/2,W=d[w]/2,H=d[a]/2,b=Math.min(Math.min(U,W)*.42,.03),O=[[U,W-b],[U-b,W],[b-U,W],[-U,W-b],[-U,b-W],[b-U,-W],[U-b,-W],[U,b-W]],pt=(o,h)=>{const q=[0,0,0];q[u]=o[0];q[w]=o[1];q[a]=h;return q};
    for(let i=0;i<8;i++){const p=O[i],q=O[(i+1)%8],m=[0,0,0],l=Math.hypot(q[1]-p[1],q[0]-p[0])||1;m[u]=(q[1]-p[1])/l;m[w]=-(q[0]-p[0])/l;for(const g of[pt(p,-H),pt(q,-H),pt(q,H),pt(p,-H),pt(q,H),pt(p,H)])add(g,m,i%2?1:1.7)}
    for(const h of[1,-1]){const m=[0,0,0];m[a]=h;for(let i=1;i<7;i++)for(const o of h>0?[0,i,i+1]:[0,i+1,i])add(pt(O[o],H*h),m,.9)}}
  const G=new T.BufferGeometry();G.setAttribute('position',new T.Float32BufferAttribute(P,3));G.setAttribute('normal',new T.Float32BufferAttribute(N,3));G.setAttribute('color',new T.Float32BufferAttribute(C,3));return G};
const GEO={};let MT=null,MB=null;
export const muzzle={pistol:.15,smg:.33,shot:.7,ak:.65,sniper:.9,rev:.18,m4:.65,bkc:.8,svd:.8,rpg:.72};
/* steel shines, wood has a grain and is dull */
const mat=()=>{if(MT)return MT;MT=new T.MeshStandardMaterial({vertexColors:true,roughness:.4,metalness:.6,side:T.DoubleSide});MT.onBeforeCompile=q=>{q.vertexShader=q.vertexShader.replace('#include <common>','#include <common>\nvarying vec3 vGp;').replace('#include <begin_vertex>','#include <begin_vertex>\nvGp=position;');
  q.fragmentShader=q.fragmentShader.replace('#include <common>','#include <common>\nvarying vec3 vGp;float gWd;').replace('#include <color_fragment>','#include <color_fragment>\ngWd=smoothstep(1.7,2.6,vColor.r/max(vColor.b,.001));{float g=sin(vGp.y*430.+sin(vGp.z*21.)*3.+sin(vGp.x*260.)*1.3+sin(vGp.z*67.)*.7);diffuseColor.rgb*=mix(1.,.82+.22*g,gWd);}').replace('#include <roughnessmap_fragment>','float roughnessFactor=mix(.36,.62,gWd);').replace('#include <metalnessmap_fragment>','float metalnessFactor=mix(.62,0.,gWd);')};return MT};
/* ---- the finer models, made with Blender (tools/blender): arms.bin has the weapons, the scopes and the hands that hold them */
const FI={},META={},SKIN={value:new T.Color(.52,.27,.17)},RW=[-.0135,-.05,-.1],HP=[.038,-.078,-.092];let MF=null,ICON=null;
const TONE={"m1":[0.625,0.289,0.148],"k1":[0.482,0.227,0.111],"m3":[0.5,0.251,0.136],"k2":[0.567,0.298,0.154],"m5":[0.488,0.231,0.114],"k3":[0.5,0.251,0.136],"m4":[0.659,0.369,0.201],"m2":[0.494,0.231,0.117],"w1":[0.586,0.359,0.223],"w2":[0.567,0.302,0.173],"w3":[0.659,0.369,0.239],"w4":[0.589,0.307,0.167]};
export const tone=k=>SKIN.value.setRGB(...(TONE[k]||TONE.m1));
const fine=()=>{if(MF)return MF;MF=new T.MeshStandardMaterial({roughness:.5,metalness:0});MF.onBeforeCompile=q=>{q.uniforms.uSkin=SKIN;q.vertexShader='attribute vec4 aC;varying vec4 vC;varying vec3 vGp;\n'+q.vertexShader.replace('#include <begin_vertex>','#include <begin_vertex>\nvGp=position;vC=aC;');
  q.fragmentShader=`varying vec4 vC;varying vec3 vGp;uniform vec3 uSkin;float gR,gM;
float h3(vec3 p){p=fract(p*.1031);p+=dot(p,p.zyx+31.32);return fract((p.x+p.y)*p.z);}
float n3(vec3 p){vec3 i=floor(p),f=fract(p);f=f*f*(3.-2.*f);return mix(mix(mix(h3(i),h3(i+vec3(1,0,0)),f.x),mix(h3(i+vec3(0,1,0)),h3(i+vec3(1,1,0)),f.x),f.y),mix(mix(h3(i+vec3(0,0,1)),h3(i+vec3(1,0,1)),f.x),mix(h3(i+vec3(0,1,1)),h3(i+vec3(1,1,1)),f.x),f.y),f.z);}
`+q.fragmentShader.replace('#include <color_fragment>',`{float m=floor(vC.a*12.75+.5);vec3 c=pow(vC.rgb,vec3(2.2))*1.27,p=vGp+9.;gR=.5;gM=0.;
if(m<.5){float a=n3(p*vec3(700.,700.,90.)),b=n3(p*60.);c*=.88+.24*a;gR=.3+.16*b+.1*a;gM=.72;}
else if(m<1.5){c*=.86+.28*n3(p*1500.);gR=.62;}
else if(m<2.5){float w=n3(p*vec3(90.,60.,7.)),g=n3(vec3(p.x*260.,p.y*260.+w*9.,p.z*16.)),f=n3(vec3(p.xy*900.,p.z*60.));c*=mix(vec3(.62,.55,.5),vec3(1.22,1.2,1.12),smoothstep(.2,.8,g))*(.88+.24*f);gR=.36+.2*g;}
else if(m<3.5){c*=.92+.16*n3(p*vec3(900.,900.,120.));gR=.24+.12*n3(p*80.);gM=.9;}
else if(m<4.5){c*=.86+.28*n3(p*300.);gR=.66;}
else if(m<5.5){c*=uSkin*(.93+.14*n3(p*130.));c.r*=1.+.06*n3(p*45.);c*=.95+.1*n3(p*1400.);gR=.52+.1*n3(p*900.);}
else if(m<6.5){c*=uSkin*vec3(1.22,1.38,1.6);gR=.3;}
else if(m<7.5){gR=.5;}else if(m<8.5){gR=.05;gM=.9;}else{gR=.28;gM=.9;}
diffuseColor.rgb=c;}`).replace('#include <roughnessmap_fragment>','float roughnessFactor=gR;').replace('#include <metalnessmap_fragment>','float metalnessFactor=gM;')};MF.customProgramCacheKey=()=>'armsF';return MF};
export async function loadArms(){try{const r=await fetch('arms.bin');if(!r.ok)return;const A=await r.arrayBuffer(),n=new DataView(A).getUint32(0,true),h=JSON.parse(new TextDecoder().decode(new Uint8Array(A,4,n))),D=new DataView(A,4+n);
    for(const k in h){const F={};for(const g in h[k].g){const[o,v,x,c]=h[k].g[g],P=new Float32Array(v*3),N=new Int8Array(v*3),C=new Uint8Array(v*4);for(let i=0;i<v;i++){const q=o+i*16;for(let j=0;j<3;j++){P[i*3+j]=D.getInt16(q+j*2,true)/30000;N[i*3+j]=D.getInt8(q+8+j)}for(let j=0;j<4;j++)C[i*4+j]=D.getUint8(q+12+j)}
        const G=new T.BufferGeometry();G.setAttribute('position',new T.BufferAttribute(P,3));G.setAttribute('normal',new T.BufferAttribute(N,3,true));G.setAttribute('aC',new T.BufferAttribute(C,4,true));G.setIndex(new T.BufferAttribute(new Uint16Array(A,4+n+x,c),1));F[g]=G}
      FI[k]=F;META[k]=h[k];const m=h[k],sc=m.sc?m.sc[0]:0;if(m.ir)IR[k]=[m.ir[0],m.ir[1],m.ir[2],0,m.ir[3],sc];else if(m.ey)IR[k]=[m.ey,sc,.2,0,.24,sc];if(m.mz)muzzle[k]=m.mz}
    const I=new Image();I.onload=()=>ICON=I;I.src='arms.webp'}catch(e){console.warn('arms',e.message)}}
const part=(k,g)=>{const o=new T.Mesh(FI[k][g],fine());o.receiveShadow=true;return o};
export function scopeMesh(k){if(FI[k]){const o=part(k,'body');o.castShadow=true;return o}mat();const o=new T.Mesh(GEO['s'+k]=GEO['s'+k]||build(SB[k]),MT);o.castShadow=true;return o}
/* low = the plain one, for those far away */
export function gunMesh(k,low){let o;if(k==='rocket'&&FI.rpg){o=new T.Group();const q=part('rpg','mag');q.position.set(0,-.062,-.5);o.add(q);o.k=k;return o}
  if(FI[k]&&!low){o=part(k,'body');if(FI[k].mag)o.add(o.mg=part(k,'mag'))}else{mat();o=new T.Mesh(GEO[k]=GEO[k]||build(B[k]),MT)}o.castShadow=true;o.rotation.order='YXZ';o.k=k;return o}
const GR=[.045,.055,.035],GD=[.028,.032,.022],SR=[.02,.02,.02];
const bag=()=>{MB=MB||new T.MeshStandardMaterial({vertexColors:true,roughness:.92});const o=new T.Mesh(GEO.bag=GEO.bag||build([[.3,.4,.13,0,0,-.065,GR],[.26,.34,.05,0,-.01,-.145,GR],[.22,.16,.05,0,-.09,-.185,GD],[.27,.07,.16,0,.19,-.07,GD,.12],[.05,.17,.09,.17,-.08,-.07,GD],[.05,.17,.09,-.17,-.08,-.07,GD],[.04,.34,.02,.11,.02,.01,SR],[.04,.34,.02,-.11,.02,.01,SR],[.025,.3,.012,.07,.02,-.175,SR],[.025,.3,.012,-.07,.02,-.175,SR]]),MB);o.castShadow=true;return o};
const V=new T.Vector3(),Q=new T.Quaternion(),Q2=new T.Quaternion(),E=new T.Euler(0,0,0,'YXZ'),UP=new T.Vector3(0,1,0),W2=new T.Vector3(),W3=new T.Vector3(),FW={smg:.2,shot:.3,ak:.24,sniper:.3,m4:.25,bkc:.2,svd:.27,rpg:.17};
/* what hangs on the player. f = the fight (js/fight.js) */
export class Carry{
  constructor(scene){this.s=scene;this.m={};this.p=null;this.bag=null;this.aim=0;this.pit=0;this.rc=0;this.low=1;this.o=new T.Vector3();this.d=new T.Vector3()}
  get(k){let o=this.m[k];if(!o){o=this.m[k]=gunMesh(k);this.s.add(o)}return o}
  /* cur in the hands, oth on the back; the rest is out of sight */
  set(p,cur,oth,has){if(this.p!==p){if(this.p){this.p.hold=null;this.p.nohand=0}this.p=p;if(p)p.hold=(p,P)=>this.hang(p,P)}this.cur=cur;this.oth=oth;this.has=has;if(cur)this.get(cur);if(oth)this.get(oth);if(has&&!this.bag){this.bag=bag();this.s.add(this.bag)}}
  /* the scope that sits on a weapon */
  fit(k,sc){const o=this.get(k);if(o.sc===sc)return;o.sc=sc;if(o.sm){o.remove(o.sm);o.sm=null}if(sc){o.sm=scopeMesh(sc);const q=IR[k];o.sm.position.set(0,q[0]+(FI[sc]?-.008:.012),q[5]);o.add(o.sm)}}
  /* aiming with the eye behind the sights: the weapon hangs on the view, the hands follow it. e = 0…1 how far it is raised, sw = how much it sways */
  eye(cam,rd,p,e,sw,t){const k=this.cur,o=this.m[k],q=IR[k];if(!q){this.fx=0;return}const dot=o.sc==='dot'||o.sm,y=dot?q[0]+(FI[o.sc]?.022:.042):q[0],z=dot?q[5]:q[1],D=(dot?META[k]?META[k].p?.44:.3:ARM[k].q?.24:.4:q[4])-this.rc*.028,u=1-e;Q.copy(cam.quaternion).multiply(Q2.setFromAxisAngle(UP,Math.PI));
    const s=.0016+sw*.007,wx=Math.sin(t*1.3)*s+Math.sin(t*9.2)*sw*.004,wy=Math.sin(t*2.1)*s*.8-Math.abs(Math.sin(t*9.2))*sw*.005;const f=V.set(0,0,1).applyQuaternion(Q),up=W2.set(0,1,0).applyQuaternion(Q),lf=W3.set(1,0,0).applyQuaternion(Q);
    o.position.copy(cam.position).addScaledVector(f,D-z).addScaledVector(up,-y+wy*u-u*.09-this.rc*.002).addScaledVector(lf,wx*u-u*.07);if(sw>.02)o.position.addScaledVector(up,wy*.4).addScaledVector(lf,wx*.4);
    o.quaternion.copy(Q).multiply(Q2.setFromEuler(E.set(-this.rc*.006+u*.12,u*.1,0,'YXZ')));this.fx=1;o.updateMatrixWorld(true);
    const s1=Math.sin(p.yaw),c1=Math.cos(p.yaw),L=ARM[k].q,put=(h,a,b,c,d)=>{h.p[0]=o.position.x+f.x*a+up.x*b+lf.x*c;h.p[1]=o.position.y+f.y*a+up.y*b+lf.y*c;h.p[2]=o.position.z+f.z*a+up.z*b+lf.z*c;h.d[0]=-c1*d*.7;h.d[1]=-1;h.d[2]=s1*d*.7;h.w=1;h.n=0;h.g=.95};
    if(this.fine_()){const at=(h,w,d)=>{V.set(...w).applyQuaternion(o.quaternion).add(o.position);h.p[0]=V.x;h.p[1]=V.y;h.p[2]=V.z;h.d[0]=-c1*d*.7;h.d[1]=-1;h.d[2]=s1*d*.7;h.w=1;h.n=0;h.g=.95};at(rd.R,RW,1);at(rd.L,this.lw(0),-1);return}
    put(rd.R,-.085,-.045,-.008,1);if(L)put(rd.L,(FW[k]||.2)-.07,-.075,.03,-1);else put(rd.L,-.095,-.125,.02,-1);rd.fq.copy(cam.quaternion);rd.hand(rd.R,[-.12,-.25,-1],[-1,.1,.1]);if(L)rd.hand(rd.L,[.55,.35,-.8],[.25,1,-.1]);else rd.hand(rd.L,[.3,-.2,-1],[1,.15,0])}
  /* the fine hands on the weapon: which of the left ones, and where its wrist is; r = how far it is with the magazine */
  fine_(){return!!(this.cur&&FI[this.cur]&&FI.hr)}
  lw(r){const m=META[this.cur];if(!m.l)return[HP[0],HP[1]-r*.13,HP[2]-r*.02];return[.032,-.043+m.l[0]-r*.12,-.072+m.l[1]+r*(.09-m.l[1])]}
  grasp(p){const on=this.fine_()&&!this.gone,o=on?this.m[this.cur]:null;p.nohand=on?1:0;if(this.pg&&this.pg!==o&&this.pg.mg){this.pg.mg.position.set(0,0,0);this.pg.mg.visible=true}this.pg=o;if(!on){if(this.HR)this.HR.visible=this.HL.visible=this.HP.visible=false;return}
    if(!this.HR){this.HR=part('hr','body');this.HL=part('hl','body');this.HP=part('hp','body')}tone(p.k);if(this.HR.parent!==o)o.add(this.HR,this.HL,this.HP);const m=META[this.cur],r=this.rl||0,w=this.lw(r);this.HR.visible=true;this.HL.visible=!!m.l;this.HP.visible=!m.l;
    if(m.l)this.HL.position.set(0,w[1]+.043,w[2]+.072);else this.HP.position.set(0,w[1]-HP[1],w[2]-HP[2]);if(o.mg){const q=this.cur==='rpg';o.mg.position.set(0,q?0:-r*.15,q?r*.3:0);o.mg.visible=!(q&&this.dry)}}
  hang(p,P){this.grasp(p);const vis=p.vis!==false&&!this.gone;for(const k in this.m)this.m[k].visible=vis&&(k===this.cur||k===this.oth&&!p.nohead);if(this.bag)this.bag.visible=vis&&this.has&&!p.nohead;
    const g=P.gq,on=(o,b,x,y,z,ax,ay,az)=>{const q=P.at(b);Q.set(g[b*4],g[b*4+1],g[b*4+2],g[b*4+3]);V.set(x,y,z).applyQuaternion(Q);o.position.set(q[0]+V.x,q[1]+V.y,q[2]+V.z);o.quaternion.copy(Q).multiply(Q2.setFromEuler(E.set(ax,ay,az,'YXZ')))};
    if(this.bag&&this.has)on(this.bag,BN.chest,0,-.02,-.1,0,0,0);
    if(this.oth){const o=this.m[this.oth];ARM[this.oth].q?on(o,BN.chest,-.07,-.06,this.has?-.33:-.17,-1.15,Math.PI/2,0):on(o,BN.pelvis,-.19,-.02,.02,Math.PI/2,0,0)}
    if(this.cur&&this.fx){const o=this.m[this.cur];this.o.set(0,.045,muzzle[this.cur]).applyMatrix4(o.matrixWorld);this.d.set(0,0,1).applyQuaternion(o.quaternion)}
    else if(this.cur){const o=this.m[this.cur],q=P.at(BN.har),y=this.yaw,b=this.pit;const c=Math.cos(b),fx=Math.sin(y)*c,fz=Math.cos(y)*c,fy=Math.sin(b);o.rotation.set(-b,y,0);if(this.fine_()){V.set(...RW).applyQuaternion(o.quaternion);o.position.set(q[0]-V.x,q[1]-V.y,q[2]-V.z)}else o.position.set(q[0]+fx*.085,q[1]+fy*.085+.03*c,q[2]+fz*.085);o.updateMatrixWorld();this.o.set(0,.045,muzzle[this.cur]).applyMatrix4(o.matrixWorld);this.d.set(fx,fy,fz)}}
  /* both hands on the weapon. u: 0 held low … 1 at the eye; pitch upwards; re = 0…1 while the magazine is changed */
  hands(rd,p,yaw,pitch,dt,up,re){const w=ARM[this.cur],k1=1-Math.exp(-dt*13);this.aim+=(up-this.aim)*k1;this.rc*=Math.exp(-dt*11);const u=Math.max(this.aim,p.pr||0),L=w.q,r=Math.sin(clamp(re,0,1)*Math.PI);
    /* a long one is held low across the body, a pistol points at the ground */this.pit=pitch*u-(1-u)*(L?.5:.9)-r*.35+this.rc*.07;this.yaw=yaw+(1-u)*(L?.55:.12)+r*.25;
    const b=this.pit,s=Math.sin(p.yaw),c=Math.cos(p.yaw),cr=p.cr||0,pr=p.pr||0,X=L?.115:.03,Y=(1.4+(u-1)*(L?.24:.3)*(1-pr)-r*.06-cr*.5)*(1-pr)+pr*.22,F=(L?.2:.44-.2*(1-u))-this.rc*.045+cr*.2+pr*.62*2,px=p.x-c*X+s*F*.5,py=p.y+Y+Math.sin(pitch*u)*.2,pz=p.z+s*X+c*F*.5;
    const cb=Math.cos(b),fx=Math.sin(this.yaw)*cb,fz=Math.cos(this.yaw)*cb,fy=Math.sin(b),put=(k,f,sx,h,q)=>{k.p[0]=px+fx*f-Math.cos(this.yaw)*sx;k.p[1]=py+fy*f+h;k.p[2]=pz+fz*f+Math.sin(this.yaw)*sx;k.d[0]=-c*q*.7;k.d[1]=-1;k.d[2]=s*q*.7;k.w=1;k.n=0;k.g=.95};
    const f0=F*.5;this.rl=r;put(rd.R,f0,0,0,1);if(this.fine_()){Q.setFromEuler(E.set(-b,this.yaw,0,'YXZ'));const w=this.lw(r);V.set(w[0]-RW[0],w[1]-RW[1],w[2]-RW[2]).applyQuaternion(Q);const R=rd.R,L_=rd.L;for(let i=0;i<3;i++)L_.p[i]=R.p[i]+V.getComponent(i);L_.d[0]=c*.7;L_.d[1]=-1;L_.d[2]=-s*.7;L_.w=1;L_.n=0;L_.g=.95;return}
    const fw=L?FW[this.cur]:.0;put(rd.L,f0+fw-r*.16,L?-.035:-.055,(L?-.035:-.03)-r*.1,-1);
    Q.setFromEuler(E.set(-b,this.yaw,0,'YXZ'));rd.fq.copy(Q).multiply(Q2.setFromAxisAngle(UP,Math.PI));rd.hand(rd.R,[-.12,-.25,-1],[-1,.1,.1]);if(L)rd.hand(rd.L,[.55,.35,-.8],[.25,1,-.1]);else rd.hand(rd.L,[.3,-.2,-1],[1,.15,0])}
}
/* a side view of a weapon for the bag */
const IC=['ak','m4','smg','shot','bkc','svd','sniper','rpg','pistol','rev'];
export function gunIcon(c,k){const g=c.getContext('2d'),i=IC.indexOf(k);if(ICON&&i>=0){const h=ICON.height/IC.length,w=ICON.width,s=Math.min(c.width/w,c.height/h);g.drawImage(ICON,0,i*h,w,h,(c.width-w*s)/2,(c.height-h*s)/2,w*s,h*s);return}const L=B[k],sh=!ARM[k].q,Z0=sh?-.16:-.5,W=sh?.42:1.44,s=c.width/W,X=z=>c.width-(z-Z0)*s,Y=y=>c.height*(sh?.4:.42)-y*s;for(const[,y,z,,yy,zz,q,r]of L){g.save();g.translate(X(zz),Y(yy));g.rotate(r||0);const v=q.map(e=>Math.round(255*Math.min(1,Math.sqrt(e)*1.5+.16)));g.fillStyle=`rgb(${v})`;g.fillRect(-z*s/2,-y*s/2,z*s,y*s);g.restore()}}

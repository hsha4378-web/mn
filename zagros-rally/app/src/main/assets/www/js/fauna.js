// The animals of the town: sheep, goats, cows, donkeys, dogs, cats, hens and pigeons. Their bodies come from tools/fauna.mjs; walking, grazing, sitting, pecking and flying are worked out here, bone by bone.
import * as T from './three.module.min.js';
import {patch,clamp,lerp,smooth,hash} from './gfx.js';
import {Feet} from './walk.js';
const NB=20,ROW=80,W=NB*3+3,F32=Float32Array,PI=Math.PI,TAU=PI*2,{sin,cos,abs,min,max,hypot,atan2,exp,sqrt,floor}=Math;
const rnd=(a,b)=>a+Math.random()*(b-a),pick=a=>a[Math.random()*a.length|0],ang=a=>atan2(sin(a),cos(a)),at_=(a,r)=>a[floor(r*a.length)%a.length];
/* kind: q = four legs; r = how wide, h = how high, m = weight in kg, w = walking, u = running, f = how near somebody may come */
const KIND={sheep:{q:1,r:.24,h:.9,m:55,w:.62,u:5,f:3.2,wool:1},goat:{q:1,r:.2,h:.95,m:45,w:.7,u:5.4,f:2.8},cow:{q:1,r:.36,h:1.4,m:420,w:.75,u:4,f:1.7},donkey:{q:1,r:.26,h:1.2,m:170,w:.8,u:5,f:1.7},horse:{q:1,r:.32,h:1.55,m:430,w:.95,u:8,f:2.2},dog:{q:1,r:.16,h:.65,m:28,w:1.05,u:7.5,f:1.5},cat:{q:1,r:.09,h:.3,m:4,w:.55,u:7,f:3.4},hen:{r:.1,h:.36,m:2,w:.32,u:2.9,f:2.3,feather:1},cock:{r:.11,h:.45,m:3,w:.36,u:3.1,f:2.1,feather:1},pigeon:{r:.06,h:.2,m:.4,w:.2,u:.9,f:3,feather:1},pigeonF:{r:.1,h:.1,m:.4,w:9,u:12,f:0,feather:1},/* game (hunt.bin, js/hunt.js) */hare:{q:1,r:.06,h:.3,m:3,w:.5,u:9,f:3},keklik:{r:.06,h:.26,m:.5,w:.4,u:3,f:3,feather:1},duck:{r:.07,h:.3,m:1.1,w:.25,u:1.2,f:2,feather:1}};
/* coats: [main, second, third, pattern] — 0 plain, 1 patches of the third, 2 tabby, 3 dark back, 4 barred, 5 patches of the second, 6 two bars on the wing, 7 a dark cross on the back */
const COAT={
 sheep:[['#d8cdb8','#2a1c15','#c9bba2',0],['#cdbfa6','#3d2719','#5a3f2b',0],['#e0d7c5','#54361f','#d6cab4',0],['#d3c7b1','#1b1512','#2a201a',0],['#3a2c24','#17120f','#231a15',0],['#d8cdb8','#8c6b4a','#d0c3ab',0]],
 goat:[['#2a221b','#3a2c21','#2a221b',0],['#2e231b','#c4b9a8','#2e231b',0],['#4a321f','#7a5a3c','#241a13',3],['#2a211a','#2a211a','#d6cec0',1],['#7a5533','#c4b9a8','#3a2718',0],['#251e19','#bfb3a0','#251e19',0]],
 cow:[['#1a1614','#1a1614','#e6e0d5',1],['#5f331b','#24140c','#5f331b',0],['#8a5c33','#3a2415','#8a5c33',0],['#b18e60','#4a3322','#b18e60',0],['#4a2716','#1f120b','#ded5c6',1]],
 donkey:[['#7f766c','#2c2621','#cfc7b9',7],['#5d534b','#1d1815','#c4baaa',7],['#917f6a','#3a2f26','#d6ccbb',7]],
 horse:[['#5a2c15','#17100c','#1d1410',0],['#7a3f1f','#8a5530','#6b371b',0],['#2a1d16','#120d0a','#1a120e',0],['#a9a49b','#5d5852','#5a544d',0]],
 dog:[['#b3956a','#1d1713','#c9b48f',0],['#8c6a42','#2a1d14','#d9cdb8',3],['#1f1a17','#1f1a17','#d9d2c6',0],['#ddd3c2','#8a6440','#ddd3c2',5],['#6b4a2c','#33231a','#a98b62',0],['#cdbd9f','#a88657','#dfd5c4',0]],
 cat:[['#8a7a66','#2a211a','#b8a88f',2],['#bb7634','#8a4e1c','#ead9bf',2],['#181412','#181412','#181412',0],['#e8e2d6','#2a221d','#e8e2d6',5],['#e8e2d6','#b0702f','#e8e2d6',5],['#77716a','#332e2a','#e0dace',2]],
 hen:[['#8b4b22','#a8662c','#3a2013',0],['#2a201a','#3a2b1f','#17120f',0],['#ded7c9','#e8e2d5','#cfc6b5',0],['#b0752f','#c58d42','#4a2f18',4],['#5a5550','#8a847b','#2a2725',4]],
 cock:[['#4a1a10','#b9661d','#0e1a18',0],['#1a1412','#c08a35','#101715',0],['#7a3514','#d08a2c','#142220',0]],
 pigeon:[['#8b939c','#39474a','#23272c',6],['#8b939c','#39474a','#23272c',6],['#6a7078','#2f3b40','#1c1f23',4],['#e8e6e0','#e2dfd8','#d8d4cb',0],['#e8e6e0','#7a4a34','#7a4a34',1],['#8f5f45','#6a4434','#5a3a2b',0],['#3a3f46','#2a3438','#1a1d21',0]],
 sparrow:[['#8d6d4c','#5f4a38','#3a2a1e',4],['#9a7a58','#6e5844','#453223',4]]};
COAT.pigeonF=COAT.pigeon;COAT.hare=COAT.keklik=COAT.duck=[['#8f7452','#3a2b1f','#d9ccb4',0]];
/* how a body is held: [down·leg, forward·leg, hips pitch, chest pitch, neck, head, neck longer, fore foot forward, up, turn, hind foot forward, up, turn, tail, tail end, tail round the body] */
const NP=16,PZ=(...a)=>{const p=new F32(NP);p.set(a);return p},DOWN=PZ(0,0,0,0,.2,.2,1,.2,0,.4,-.2,0,.4,0,0);
const POSE={
 dog:{sit:PZ(-.62,.1,-.66,-.62,-.12,.06,1,-.02,0,0,.5,.01,-1.2,-.4,-.3,.4),lie:PZ(-.54,.02,-.05,.02,-.1,.02,1,.62,.03,-1.45,.31,.08,-1.4,-.62,-.2,.7),sleep:PZ(-.56,.02,-.03,.06,.86,.16,1,.62,.03,-1.45,.31,.08,-1.4,-.65,-.2,1.1),sniff:PZ(-.03,0,.1,.12,1.0,.35,1.05,.05,0,0,0,0,0,.1,.1),bark:PZ(0,-.02,-.05,-.05,-.28,-.3,1,0,0,0,0,0,0,.5,-.1),down:DOWN},
 cat:{sit:PZ(-.66,.12,-.86,-.8,-.2,.08,1,-.12,0,0,.52,.01,-1.24,.4,-.5,1.1),lie:PZ(-.58,.02,-.03,.02,-.06,.02,1,.5,.02,-1.45,.27,.1,-1.3,-.4,-.08,1.0),sleep:PZ(-.6,.02,-.02,.05,.78,.1,.95,.45,.02,-1.45,.27,.1,-1.3,-.4,-.08,1.5),sniff:PZ(-.12,0,.1,.1,.8,.3,1,.05,0,0,0,0,0,.2,.3),bark:PZ(0,0,0,0,-.2,-.25,1,0,0,0,0,0,0,-.3,-.4),down:DOWN},
 sheep:{graze:PZ(-.06,0,.09,.17,1.72,1.0,1.36,.2,0,-.05),lie:PZ(-.5,0,-.02,.02,-.05,.02,1,-.15,.07,1.75,.447,.03,-1.4),down:DOWN},
 goat:{graze:PZ(-.05,0,.07,.13,1.6,1.0,1.3,.2,0,-.05),lie:PZ(-.6,0,-.02,.02,-.05,.02,1,-.2,.07,1.75,.473,.03,-1.4),down:DOWN},
 cow:{graze:PZ(-.04,0,.06,.11,1.46,.9,1.32,.14,0,-.05),lie:PZ(-.52,0,-.02,.02,-.02,.02,1,-.12,.07,1.72,.474,.035,-1.4,-.1,.5,.5),down:DOWN}};
POSE.hare={lie:PZ(-.5,0,-.1,.12,-.3,-.1,.9,.1,0,-.2,.25,.02,.1),down:DOWN};
POSE.horse={...POSE.cow,graze:PZ(-.05,0,.06,.12,1.62,.72,1.3,.16,0,-.05)};
POSE.donkey={...POSE.cow,graze:PZ(-.04,0,.05,.1,1.38,.75,1.22,.14,0,-.05)};
/* small matrices: o = yaw · pitch · roll */
function R3(o,y,p,r){const a=cos(y),b=sin(y),c=cos(p),d=sin(p),e=cos(r),f=sin(r);o[0]=a*e+b*d*f;o[1]=-a*f+b*d*e;o[2]=b*c;o[3]=c*f;o[4]=c*e;o[5]=-d;o[6]=-b*e+a*d*f;o[7]=b*f+a*d*e;o[8]=a*c;return o}
const mul=(o,k,a,b,j)=>{for(let r=0;r<3;r++)for(let c=0;c<3;c++)o[k+r*3+c]=a[r*3]*b[j+c]+a[r*3+1]*b[j+3+c]+a[r*3+2]*b[j+6+c]};
const ap=(m,k,x,y,z,o)=>{o[0]=m[k]*x+m[k+1]*y+m[k+2]*z;o[1]=m[k+3]*x+m[k+4]*y+m[k+5]*z;o[2]=m[k+6]*x+m[k+7]*y+m[k+8]*z;return o};
const mA=new F32(9),mB=new F32(9),v=[0,0,0];

export class Fauna{
  constructor(g){this.g=g;this.t={};this.list=[];this.free=[];for(let i=ROW-1;i>=0;i--)this.free.push(i);this.d=new F32(W*ROW*4);const x=this.x=new T.DataTexture(this.d,W,ROW,T.RGBAFormat,T.FloatType);x.minFilter=x.magFilter=T.NearestFilter;x.generateMipmaps=false;
    this.root=new T.Group();this.root.matrixAutoUpdate=false;g.scene.add(this.root);this.o={x:0,y:0,z:0};this.G=new F32(NB*9);this.X=new F32(NB*3);this.fr=new T.Frustum();this.fm=new T.Matrix4();this.sp=new T.Sphere();this.near=[2.5,4.5,7,11];this.mid=[12,20,30,44];this.time=0}
  async load(url='fauna.bin'){
    const r=await fetch(url);if(!r.ok)throw new Error(url);const a=await r.arrayBuffer(),n=new DataView(a).getUint32(0,true),h=JSON.parse(new TextDecoder().decode(new Uint8Array(a,4,n)));
    const skin=`attribute vec4 aP,aC,aE,aB,aW;attribute float aR;uniform highp sampler2D tB;uniform vec3 uLo,uSc;vec4 r0,r1,r2;
void bones(){int y=int(aR+.5);r0=r1=r2=vec4(0.);for(int i=0;i<4;i++){float w=aW[i];if(w>0.){int x=int(aB[i]+.5)*3;r0+=w*texelFetch(tB,ivec2(x,y),0);r1+=w*texelFetch(tB,ivec2(x+1,y),0);r2+=w*texelFetch(tB,ivec2(x+2,y),0);}}}
`,vary='varying vec4 vC,vE;varying vec3 vR,vRn;flat varying vec4 vA,vBb,vCc;\n';
    for(const k in h.k){const e=h.k[k],K=KIND[k],b=4+n,A=(t,q,l)=>new t(a,b+q,l),t=this.t[k]={k,K,par:e.par,J:new F32(e.J.flat()),nb:e.par.length,ft:e.ft,tall:e.tall,lod:[]};
      const u={tB:{value:this.x},uLo:{value:new T.Vector3(...e.lo)},uSc:{value:new T.Vector3(...e.sc)},uKd:{value:new T.Vector4(K.wool?1:0,K.feather?1:0,1/K.h,k==='pigeon'||k==='pigeonF'?1:0)}};
      const m=patch(new T.MeshStandardMaterial({roughness:.8,metalness:0,side:k==='pigeonF'?T.DoubleSide:T.FrontSide}),{key:'fauna'+(k==='pigeonF'?2:1),vhead:skin+vary,vpos:'{vec3 q=uLo+aP.xyz*uSc;vec4 v=vec4(q,1.);transformed=vec3(dot(r0,v),dot(r1,v),dot(r2,v));int y=int(aR+.5);vA=texelFetch(tB,ivec2(60,y),0);vBb=texelFetch(tB,ivec2(61,y),0);vCc=texelFetch(tB,ivec2(62,y),0);vC=aC;vE=aE;vR=q;vRn=normal;}',
        head:vary+`uniform vec4 uKd;float hA=0.,hW=0.;vec3 hU=vec3(0.);
/* the bumps of hair and wool: a normal map laid over the body along its own directions */
vec3 nmap(vec3 p,vec3 n,vec2 uv,vec2 du,vec2 dv,float k){vec2 m=(texture2D(tNor,uv,.4).xy-.5)*2.*k;vec3 a=dFdx(p),b=dFdy(p),c=cross(b,n),d=cross(n,a),t=c*du.x+d*dv.x,u=c*du.y+d*dv.y;float q=max(dot(t,t),dot(u,u));q=q>0.?inversesqrt(q):0.;return normalize(n-(t*m.x+u*m.y)*q);}
`,
        color:`{vec3 q=vR*uKd.z,A=vA.rgb,B=vBb.rgb,C=vCc.rgb;float pt=vA.w,sd=vBb.w,fx=clamp(vC.a,0.,1.),up=normalize(vRn).y;
 float big=texture2D(tN,vec2(q.z*.42+sd,q.y*.42+q.x*.31+sd*3.1)).g,mid=texture2D(tN,q.zy*vec2(.9,1.1)+q.x*.7+sd).b,legs=smoothstep(.62,.4,q.y);
 if(pt>.5&&pt<1.5)A=mix(A,C,smoothstep(.5,.54,big+(mid-.5)*.1));
 else if(pt>1.5&&pt<2.5){/* tabby: bands down the sides, rings on legs and tail */float w=texture2D(tN,q.zy*.35+sd).g-.5,s=sin((mix(q.z*31.+q.y*2.,q.y*42.,legs)+w*7.)+(mid-.5)*1.6)*.5+.5,spine=smoothstep(.16,.05,abs(q.x))*step(.72,q.y);A*=mix(1.,.36,max(smoothstep(.55,.8,s)*(1.-.55*legs),spine*.8)*smoothstep(-.8,.1,up)*(1.-vE.y));}
 else if(pt>2.5&&pt<3.5)A=mix(A,B,smoothstep(.1,.75,up+(mid-.5)*.5)*.85);
 else if(pt>3.5&&pt<4.5){float s=sin(q.z*95.+q.y*60.+(mid-.5)*9.)*.5+.5;A*=mix(.62,1.1,s);C*=mix(.7,1.2,s);}
 else if(pt>4.5&&pt<5.5)A=mix(A,B,smoothstep(.53,.57,big+(mid-.5)*.1));
 else if(pt>5.5&&pt<6.5){float w=smoothstep(.024,.03,abs(vR.x))*step(vR.y,.14),z=vR.z-(vR.y-.11)*.45;A=mix(A,C,w*(smoothstep(.006,.004,abs(z+.052))+smoothstep(.006,.004,abs(z+.082))));}
 else if(pt>6.5){/* the donkey's cross */float back=smoothstep(.02,.012,abs(vR.x)+(mid-.5)*.008)*smoothstep(.3,.6,up)*step(vR.z,.5),sh=smoothstep(.024,.014,abs(vR.z-.3-(vR.y-.9)*.12)+(mid-.5)*.012)*smoothstep(.72,.82,vR.y);A=mix(A,B,max(back,sh)*.85);A=mix(A,C,smoothstep(.62,.5,vR.y)*smoothstep(.2,-.5,up)*.7);}
 float wool=uKd.x*clamp(1.-vE.x-vE.y,0.,1.)*(1.-fx),far=clamp(1.-length(vViewPosition)*.05,0.,1.);
 /* hair, wool and feathers up close */
 vec2 hu=mix(vec2(q.z*1.1,q.y*8.+q.x*6.),vec2(q.y*1.1,q.z*8.+q.x*6.),legs);float hh=texture2D(tN,hu*.33,.5).b;hU=vec3(hu,0.);hA=mix(.28,.12,fx);
 if(wool>.3){float t=smoothstep(.5,.8,abs(up));vec2 u=mix(vR.zy,vR.zx+.14,step(.5,t));hh=mix(texture2D(tN,u*3.1,.6).b,texture2D(tN,u*2.6,.4).g,.5);hW=wool;hA=0.;}
 else if(uKd.y>.5){vec2 f=vec2(atan(vR.x,abs(q.y-.55)*.4+.01)*3.4,-vR.z*uKd.z*28.);f.x+=step(1.,mod(f.y,2.))*.5;vec2 c=fract(f)-vec2(.5,.0);float s=length(c*vec2(1.65,.86));hh=mix(hh,1.-smoothstep(.5,.93,s)*.8,.5*(1.-smoothstep(.0,.6,fwidth(f.y))));hA=.16;}
 hA*=(1.-fx)*far;
 vec3 c=mix(mix(A,B,clamp(vE.x,0.,1.)),C,clamp(vE.y,0.,1.));
 if(uKd.w>.5&&vE.x>.3){/* the shining neck of a pigeon */float v=dot(normalize(vNormal),normalize(vViewPosition));c+=(mix(vec3(.015,.11,.075),vec3(.10,.035,.12),smoothstep(.35,.85,v+(mid-.5)*.5)))*smoothstep(.3,.8,vE.x)*step(B.r,.2)*.7;}
 c*=(.76+.48*mix(.5,hh,far))*(.9+.22*mid);if(wool>.3)c=mix(c,c*vec3(.72,.64,.52),smoothstep(.55,.9,mid)*.5*smoothstep(.75,.35,q.y)*wool);
 /* dust on feet and belly */c=mix(c,vec3(.30,.235,.165),smoothstep(.32,.02,q.y)*.35*(1.-uKd.y));
 c=mix(c,vC.rgb*vC.rgb,fx);float rim=pow(1.-clamp(dot(normalize(vNormal),normalize(vViewPosition)),0.,1.),3.);c*=1.+rim*.75*(1.-fx);
 diffuseColor.rgb=c*mix(1.,vE.w,.8);}`,
        rough:'roughnessFactor=mix(uKd.y>.5?.62:.84,mix(.7,.07,vE.z),clamp(vC.a,0.,1.));',
        normal:`{float k=1.;
#if NUM_DIR_LIGHTS>0
/* where the sun only grazes the skin the hairs must not catch it */k=smoothstep(.02,.5,abs(dot(normal,directionalLights[0].direction)));
#endif
if(hA>.01)normal=nmap(-vViewPosition,normal,hU.xy,dFdx(hU.xy),dFdy(hU.xy),hA*k);if(hW>.01){float t=smoothstep(.5,.8,abs(normalize(vRn).y)),w=hW*.9*(.35+.65*k);vec2 u=vR.zy*2.6,x=dFdx(u),y=dFdy(u);vec3 a=nmap(-vViewPosition,normal,u,x,y,w);u=vR.zx*2.6+.37;x=dFdx(u);y=dFdy(u);normal=normalize(mix(a,nmap(-vViewPosition,normal,u,x,y,w),t));}}`});
      m.userData.u=u;const base=m.onBeforeCompile;m.onBeforeCompile=s=>{base(s);s.vertexShader=s.vertexShader.replace('#include <beginnormal_vertex>','bones();vec3 objectNormal=normalize(vec3(dot(r0.xyz,normal),dot(r1.xyz,normal),dot(r2.xyz,normal)));')};
      const dm=new T.MeshDepthMaterial({depthPacking:T.RGBADepthPacking,side:T.DoubleSide});dm.onBeforeCompile=s=>{Object.assign(s.uniforms,u);s.vertexShader=skin+s.vertexShader.replace('#include <begin_vertex>','bones();vec3 transformed;{vec4 v=vec4(uLo+aP.xyz*uSc,1.);transformed=vec3(dot(r0,v),dot(r1,v),dot(r2,v));}')};dm.customProgramCacheKey=()=>'faunaD';
      e.lod.forEach((l,i)=>{const G=new T.InstancedBufferGeometry(),p=new T.BufferAttribute(A(Uint16Array,l.p,l.v*4),4,true);G.setAttribute('position',p);G.setAttribute('aP',p);G.setAttribute('normal',new T.BufferAttribute(A(Int8Array,l.n,l.v*4),4,true));for(const[q,o]of[['aC',l.c],['aE',l.e],['aW',l.w]])G.setAttribute(q,new T.BufferAttribute(A(Uint8Array,o,l.v*4),4,true));G.setAttribute('aB',new T.BufferAttribute(A(Uint8Array,l.b,l.v*4),4));G.setIndex(new T.BufferAttribute(A(Uint16Array,l.x,l.i),1));
        const r=new T.InstancedBufferAttribute(new F32(ROW),1);r.setUsage(T.DynamicDrawUsage);G.setAttribute('aR',r);G.instanceCount=0;const o=new T.Mesh(G,m);o.customDepthMaterial=dm;o.castShadow=i<2;o.receiveShadow=true;o.frustumCulled=false;o.matrixAutoUpdate=false;o.visible=false;this.root.add(o);t.lod.push({e:o,G,r,n:0})});
      const J=t.J;t.L=K.q?J[1]:J[4*3+1];/* what the legs are made of */t.leg=(K.q?[[6,0],[12,0],[9,1],[15,1]]:[[4,0],[7,0]]).map(([b,hind])=>{const P=i=>[J[(b+i)*3+2],J[(b+i)*3+1]],a=P(0),c=P(1),d=P(2),f=K.q?[t.ft[hind][2],t.ft[hind][1]]:null;return{b,hind,a,c,d,f,l1:hypot(c[0]-a[0],c[1]-a[1]),l2:hypot(d[0]-c[0],d[1]-c[1]),t1:atan2(c[0]-a[0],c[1]-a[1]),t2:atan2(d[0]-c[0],d[1]-c[1]),side:Math.sign((c[0]-a[0])*(d[1]-a[1])-(c[1]-a[1])*(d[0]-a[0]))||1,x:J[b*3]}})}
    this.ok=true}
  add(k,x,y,z,yaw=0,coat,sc=1){const t=this.t[k];if(!t)return null;const i=this.free.pop();if(i===undefined)return null;const a={k,t,i,x,y,z,yaw,sc,v:0,ph:Math.random(),p:new F32(NP),pose:null,ps:4.5,hy:0,hp:0,ty:0,tp:0,sf:0,sr:0,roll:0,pit:0,wag:0,flap:0,wf:0,brk:0,fq:6.2,piv:0,nod:0,tilt:0,sw:Math.random()*99,ear:0,vis:true,turn:0};a.p[6]=1;this.coat(a,coat||pick(COAT[k]),Math.random());this.list.push(a);return a}
  coat(a,c,sd){const o=(a.i*W+60)*4,C=new T.Color();a.ct=c;for(let i=0;i<3;i++){C.set(c[i]);const q=.92+.16*((sd*(7+i*5))%1);this.d.set([C.r*q,C.g*q,C.b*q,i===0?c[3]:i===1?sd:0],o+i*4)}}
  del(a){const i=this.list.indexOf(a);if(i>=0){this.list.splice(i,1);this.free.push(a.i)}}
  /* change the body (a pigeon that opens its wings is another mesh) */
  swap(a,k){if(a.k===k)return;a.k=k;a.t=this.t[k];a.p.fill(0);a.p[6]=1}
  bone(b,x,y,z,yw,p,r){const X=this.X;X[b*3]=x;X[b*3+1]=y;X[b*3+2]=z;R3(mA,yw,p,r);this.G.set(mA,b*9)}
  /* bone c hangs on bone p and has a turn of its own */
  kid(c,p,J,yw,pt,rl,str=1){const X=this.X,G=this.G;ap(G,p*9,(J[c*3]-J[p*3])*str,(J[c*3+1]-J[p*3+1])*str,(J[c*3+2]-J[p*3+2])*str,v);X[c*3]=X[p*3]+v[0];X[c*3+1]=X[p*3+1]+v[1];X[c*3+2]=X[p*3+2]+v[2];R3(mA,yw,pt,rl);G.set(mA,c*9)}
  /* two bones and a foot in the plane of the body: hip at (z,y), foot at (fz,fy), the foot itself turned by f */
  limb(q,hx,hz,hy,fz,fy,f){const X=this.X,b=q.b;let cz=fz,cy=fy;if(q.f){const dz=q.f[0]-q.d[0],dy=q.f[1]-q.d[1],c=cos(f),s=sin(f);cz-=dz*c+dy*s;cy-=dy*c-dz*s}let dz=cz-hz,dy=cy-hy,d=hypot(dz,dy)||1e-5;const m=clamp(d,abs(q.l1-q.l2)*1.02+1e-4,(q.l1+q.l2)*.9985);dz/=d;dy/=d;d=m;const ca=clamp((q.l1*q.l1+d*d-q.l2*q.l2)/(2*q.l1*d),-1,1),h=q.l1*sqrt(1-ca*ca)*q.side,ez=hz+dz*q.l1*ca+dy*h,ey=hy+dy*q.l1*ca-dz*h,kz=hz+dz*d,ky=hy+dy*d;
    this.bone(b,hx,hy,hz,0,atan2(ez-hz,ey-hy)-q.t1,0);this.bone(b+1,hx,ey,ez,0,atan2(kz-ez,ky-ey)-q.t2,0);this.bone(b+2,hx,ky,kz,0,f,0)}
  pose4(a,dt){const t=a.t,J=t.J,L=t.L,p=a.p,G=this.G,X=this.X,PS=POSE[t.k],tg=a.pose&&PS&&PS[a.pose]||null,k=1-exp(-dt*a.ps);for(let i=0;i<NP;i++)p[i]+=((tg?tg[i]:i===6?1:0)-p[i])*k;
    const w0=sqrt(9.81*L),r=a.v/w0,tr=smooth(.5,.8,r),ga=smooth(1.35,1.75,r),am=clamp(r/.2,0,1),S=L*(1.3+1.05*r)*max(am,.05),duty=lerp(lerp(.65,.46,tr),.34,ga);a.ph=(a.ph+a.v*dt/S)%1;const ph=a.ph,off=[lerp(lerp(.25,.5,tr),.5,ga),lerp(lerp(.75,1,tr),.62,ga),0,lerp(.5,.12,ga)],lift=L*lerp(lerp(.11,.17,tr),.26,ga)*am;
    const t1=this.time+a.sw,br=sin(t1*1.7)*.004*L*(1-am),bob=am*(L*lerp(lerp(-.008*cos(ph*4*PI),.022*sin(ph*4*PI+1),tr),.055*sin(ph*TAU+2.2),ga)),gp=ga*.1*sin(ph*TAU+.6),fl=ga*.24*sin(ph*TAU-.9);
    const zl=J[3*1+2]-J[2],len=(t.ft[0][2]-t.ft[1][2]),slope=atan2(a.sf-a.sr,len),mid=(a.sf+a.sr)/2;
    const pp=p[2]-slope+gp-fl*.45,pc=p[3]-slope+gp+fl*.55,ty=clamp(a.turn*.12,-.3,.3)*clamp(am+.2,0,1);
    /* hips, chest */this.bone(0,0,J[1]+p[0]*L+mid+bob+br+(a.sr-mid)*.9,J[2]+p[1]*L,-ty*.5,pp,am*(1-ga)*.03*sin(ph*TAU));this.kid(1,0,J,ty*.5,pc,-am*(1-ga)*.03*sin(ph*TAU));
    /* neck and head keep still while the body moves; they look where the animal looks */const nb=am*(1-ga)*.035*sin(ph*4*PI+.8),hy=a.hy;this.kid(2,1,J,hy*.5+ty,p[4]+a.hp*.45+nb-slope*.3-gp*.4,0,1);this.kid(3,2,J,hy+ty,p[5]+a.hp-nb*.5+(a.nod||0),(a.tilt||0),p[6]);
    const wg=a.wag,s1=sin(t1*(wg>.3?13:1.3)),s2=sin(t1*(wg>.3?13:1.3)-.9);this.kid(4,0,J,s1*(wg*.55+.08)+p[15]*.45,p[13]+pp*.4+a.tp-ga*.7,0);this.kid(5,4,J,s2*(wg*.8+.16)+s1*.1+p[15],p[13]*.5+p[14]+a.tp*1.3-ga*.9,0);
    if(t.nb>18){const e=a.ear;this.kid(18,3,J,hy+ty,p[5]+a.hp-nb*.5,.05*s1-e*.5-ga*.5);this.kid(19,3,J,hy+ty,p[5]+a.hp-nb*.5,-.05*s1+e*.35+ga*.5)}
    for(let i=0;i<4;i++){const q=t.leg[i],b=q.b,B=q.hind?0:1;ap(G,B*9,J[b*3]-J[B*3],J[b*3+1]-J[B*3+1],J[b*3+2]-J[B*3+2],v);const hx=X[B*3]+v[0],hyy=X[B*3+1]+v[1],hz=X[B*3+2]+v[2],o=q.hind?10:7;let u=(ph+off[i])%1,z,y=0,f;const F=q.f;if(u<duty){u/=duty;z=S*duty*(.5-u)*(am>0?1:0);f=atan2(-z,L)*(q.hind?.9:1.0)+(q.hind?.25:.12)*smooth(.7,1,u)*am}else{u=(u-duty)/(1-duty);const e=u*u*(3-2*u);z=S*duty*(e-.5);y=lift*sin(PI*u)**.9*(q.hind?.85:1);f=atan2(-z,L)+sin(PI*u)*lerp(q.hind?.45:.95,q.hind?.8:1.5,ga)*am}
      /* feet of an animal that rests lie where the pose wants them */this.limb(q,hx,hz,hyy,F[0]+z*am+p[o]*L,F[1]+y+p[o+1]*L+(q.hind?a.sr:a.sf),f*am+p[o+2])}}
  pose2(a,dt){const t=a.t,J=t.J,L=t.L,p=a.p,G=this.G,X=this.X,fly=t.k==='pigeonF',k=1-exp(-dt*a.ps*1.6);
    /* 0 down, 1 body pitch, 2 neck, 3 head, 4 wings open, 5 legs forward */const tg=a.pose==='peck'?[-.1,.56,2.1,1.2,0,0]:a.pose==='crow'?[.02,-.3,-.35,-.75,0,0]:a.pose==='perch'?[-.42,-.08,.05,.05,0,0]:a.pose==='rest'?[-.72,0,-.1,.02,0,0]:[0,0,0,0,0,0];for(let i=0;i<6;i++)p[i]+=(tg[i]-p[i])*k;
    if(fly){const w=a.wf,fq=sin(a.ph*TAU),lg=sin(a.ph*TAU-1.1),gl=1-w,up=w*(.12+.78*fq)+gl*(.2+.03*sin(this.time*2+a.sw)),el=w*(-.12+.62*lg-.1)+gl*-.16;a.ph=(a.ph+dt*(a.fq||6.2)*(w>.02?1:0))%1;this.bone(0,0,.012*-fq*w,0,0,0,0);this.kid(1,0,J,a.hy*.4,0,0);this.kid(2,1,J,a.hy,-a.pit*.6,-a.roll*.7);this.kid(3,0,J,0,-.06-.1*a.brk,0);for(const b of[4,5,6,7,8,9])this.kid(b,b===4||b===7?0:b-1,J,0,0,0);const sw=w*.18*cos(a.ph*TAU);this.kid(10,0,J,-sw,-.06*fq*w,up);this.kid(11,10,J,-sw-.1*(1-fq)*w,-.12*lg*w,up+el);this.kid(12,0,J,sw,-.06*fq*w,-up);this.kid(13,12,J,sw+.1*(1-fq)*w,-.12*lg*w,-up-el);return}
    const w0=sqrt(9.81*L),r=a.v/w0,am=clamp(r/.12,0,1),run=smooth(1,1.8,r),S=L*(1.5+1.5*r)*max(am,.08),duty=lerp(.62,.42,run);a.ph=(a.ph+a.v*dt/S)%1;const ph=a.ph,t1=this.time+a.sw,sway=am*(1-run)*.05*sin(ph*TAU),bob=am*L*.05*sin(ph*4*PI+1);
    this.bone(0,sway*L*.25,J[1]+p[0]*L+bob+sin(t1*2)*.003*L*(1-am),J[2],sway*.4,p[1]-run*.12,sway*.7);
    /* the head stays behind and is thrown forward with every step */let u=(ph*2)%1,hz=u<.62?.5-u/.62:(u-.62)/.38-.5;hz*=S*.5*.62*am*(1-run*.7);const N=p[2]+a.hp*.5+run*.25;ap(G,0,J[3]-J[0],J[4]-J[1],J[5]-J[2],v);this.bone(1,X[0]+v[0],X[1]+v[1],X[2]+v[2]+hz*.4,a.hy*.5,N-hz*3,0);this.kid(2,1,J,a.hy,p[3]+a.hp,a.tilt||0);X[8]+=hz*.6;
    this.kid(3,0,J,0,p[1]*.8+a.tp,0);const fl=a.flap,ws=fl>0?(.55+.6*sin(this.time*38+a.sw))*fl:0;for(const[b,q]of[[10,1],[12,-1]]){this.kid(b,0,J,-q*fl*.5,p[1],q*ws);this.kid(b+1,b,J,-q*fl*.8,p[1],q*ws*1.1)}
    for(let i=0;i<2;i++){const q=t.leg[i],b=q.b;ap(G,0,J[b*3]-J[0],J[b*3+1]-J[1],J[b*3+2]-J[2],v);const hx=X[0]+v[0],hyy=X[1]+v[1],hz=X[2]+v[2];let u=(ph+i*.5)%1,z,y=0,f=0;if(u<duty){u/=duty;z=S*duty*(.5-u);f=smooth(.75,1,u)*.5*am}else{u=(u-duty)/(1-duty);z=S*duty*(u*u*(3-2*u)-.5);y=L*.3*sin(PI*u)*am;f=sin(PI*u)*.9*am}this.limb(q,hx,hz,hyy,q.d[0]+z*am+p[5]*L,q.d[1]+y,f)}}
  write(a){const t=a.t,J=t.J,D=this.d,G=this.G,X=this.X,o=this.o,s=a.sc;/* what sits on its back: how high, how much it nods */if(a.back){const p=X[1]-J[1],q=X[4]-J[4];a.back[1]=1.42*s+(p+q)/2*s;a.back[3]=-Math.atan2(q-p,J[5]-J[2]);ap(G,27,0,-.16,.36,v);a.back[4]=(X[9]+v[0])*s;a.back[5]=(X[10]+v[1])*s;a.back[6]=(X[11]+v[2])*s}R3(mB,a.yaw,a.pit,a.roll);const cy=a.piv||0;let k=a.i*W*4;for(let b=0;b<t.nb;b++){mul(mA,0,mB,G,b*9);ap(mB,0,X[b*3]*s,X[b*3+1]*s-cy,X[b*3+2]*s,v);const x=a.x+v[0]-o.x,y=a.y+cy+v[1]-o.y,z=a.z+v[2]-o.z,j=J[b*3],l=J[b*3+1],e=J[b*3+2];for(let r=0;r<3;r++){const A=mA[r*3]*s,B=mA[r*3+1]*s,C=mA[r*3+2]*s;D[k++]=A;D[k++]=B;D[k++]=C;D[k++]=(r===0?x:r===1?y:z)-(A*j+B*l+C*e)}}}
  draw(dt,cam,q=2){if(!this.ok)return;this.time+=dt;const c=cam.position,o=this.o;o.x=Math.round(c.x/32)*32;o.y=Math.round(c.y/32)*32;o.z=Math.round(c.z/32)*32;this.root.matrix.makeTranslation(o.x,o.y,o.z);this.root.matrixWorldNeedsUpdate=true;this.fr.setFromProjectionMatrix(this.fm.multiplyMatrices(cam.projectionMatrix,cam.matrixWorldInverse));for(const k in this.t)for(const l of this.t[k].lod)l.n=0;let any=false;
    for(const a of this.list){if(!a.vis)continue;const h=a.t.K.h*a.sc,d=hypot(a.x-c.x,a.y+h*.5-c.y,a.z-c.z);a.d=d;a.sk=(a.sk||0)+dt;a.fn=(a.fn||0)+1;this.sp.center.set(a.x,a.y+h*.5,a.z);this.sp.radius=d<22?h*2.2+1:h*1.3;const see=this.fr.intersectsSphere(this.sp),D=d/h;if(D>330||!see&&d>6)continue;if(D>90&&a.fn<2&&a.rx===o.x&&a.rz===o.z&&a.ry===o.y){}else{a.rx=o.x;a.ry=o.y;a.rz=o.z;const s=min(a.sk,.1);a.t.K.q?this.pose4(a,s):this.pose2(a,s);a.sk=0;a.fn=0;this.write(a)}
      const f=.8/h,L=a.t.lod[d*f<this.near[q]?0:d*f<this.mid[q]?1:2];if(L.n<ROW)L.r.array[L.n++]=a.i;any=true}
    for(const k in this.t)for(const l of this.t[k].lod){l.G.instanceCount=l.n;l.e.visible=l.n>0;if(l.n)l.r.needsUpdate=true}if(any)this.x.needsUpdate=true}
}
export {KIND,COAT,POSE};

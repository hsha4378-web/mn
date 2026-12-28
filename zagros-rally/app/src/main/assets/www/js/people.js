// People: measured bodies moved by recorded human motion. All of them are drawn with a few calls; their bones travel in one small picture.
import * as T from './three.module.min.js';
import {patch,clamp,lerp} from './gfx.js';
const SHD=.17;
const NB=24,ROW=160,W=NB*3+3,F32=Float32Array;
export const BN={pelvis:0,spine:1,chest:3,neck:4,head:5,ual:7,lal:8,hal:9,uar:11,lar:12,har:13,tl:14,cl:15,fl:16,bl:17,tr:18,cr:19,fr:20,br:21,gl:22,gr:23};
/* q = a·b */
const qm=(o,k,a,i,b,j)=>{const x=a[i],y=a[i+1],z=a[i+2],w=a[i+3],X=b[j],Y=b[j+1],Z=b[j+2],V=b[j+3];o[k]=w*X+x*V+y*Z-z*Y;o[k+1]=w*Y-x*Z+y*V+z*X;o[k+2]=w*Z+x*Y-y*X+z*V;o[k+3]=w*V-x*X-y*Y-z*Z};
const rot=(q,k,x,y,z,o)=>{const a=q[k],b=q[k+1],c=q[k+2],w=q[k+3],u=2*(b*z-c*y),v=2*(c*x-a*z),t=2*(a*y-b*x);o[0]=x+w*u+b*t-c*v;o[1]=y+w*v+c*u-a*t;o[2]=z+w*t+a*v-b*u;return o};
const v3=[0,0,0],v4=[0,0,0],tq=new F32(4),t2=new F32(4);
/* shortest turn from direction a to direction b (not normalised) */
function arc(ax,ay,az,bx,by,bz,o){const l=Math.hypot(ax,ay,az)*Math.hypot(bx,by,bz)||1;let w=l+ax*bx+ay*by+az*bz,x=ay*bz-az*by,y=az*bx-ax*bz,z=ax*by-ay*bx;if(w<1e-6*l){w=0;x=-az;y=0;z=ax}const n=Math.hypot(x,y,z,w)||1;o[0]=x/n;o[1]=y/n;o[2]=z/n;o[3]=w/n;return o}

export class People{
  constructor(g){this.g=g;this.t={};this.list=[];this.free=[];for(let i=ROW-1;i>=0;i--)this.free.push(i);this.d=new F32(W*ROW*4);const x=this.x=new T.DataTexture(this.d,W,ROW,T.RGBAFormat,T.FloatType);x.minFilter=x.magFilter=T.NearestFilter;x.generateMipmaps=false;
    this.root=new T.Group();this.root.matrixAutoUpdate=false;g.scene.add(this.root);this.o={x:0,y:0,z:0};this.acc=new F32(NB*4);this.accR=new F32(3);this.gq=new F32(NB*4);this.gp=new F32(NB*3);this.fr=new T.Frustum();this.fm=new T.Matrix4();this.sp=new T.Sphere();
    const gl=g.r.getContext();this.astc=!!gl.getExtension('WEBGL_compressed_texture_astc');this.near=[5,8,11,14];this.mid=[14,20,28,36]}
  async load(names,base='people/'){
    const buf=async f=>{const r=await fetch(base+f);if(!r.ok)throw new Error(f);return r.arrayBuffer()};if(this.clip){await Promise.all(names.map(async k=>this.make(k,await buf(k+'.bin'),base)));return}const a=await buf('anim.bin'),n=new DataView(a).getUint32(0,true),h=JSON.parse(new TextDecoder().decode(new Uint8Array(a,4,n)));this.par=h.parent;this.clip={};
    for(const c of h.clips){const p=new Int16Array(a,4+n+c.o,c.f*3),q=new Int16Array(a,4+n+c.o+c.f*6,c.f*NB*4),P=new F32(p.length),Qd=new F32(q.length);for(let i=0;i<p.length;i++)P[i]=p[i]/8000;for(let i=0;i<q.length;i++)Qd[i]=q[i]/32767;const k=this.clip[c.n]={n:c.n,f:c.f,d:c.d,s:c.s,l:c.l,P,Q:Qd};/* the ground these cover is added by whoever plays them */if(['jump','leap','up','upb','kick'].includes(c.n)){k.M=new F32(c.f*2);for(let i=0;i<c.f;i++){k.M[i*2]=P[i*3];k.M[i*2+1]=P[i*3+2];P[i*3]=P[i*3+2]=0;if(c.n==='jump'||c.n==='leap')P[i*3+1]=clamp(P[i*3+1],-.14,.04);if(c.n==='leap'){const a=.062,x=Qd[i*NB*4],y=Qd[i*NB*4+1],z=Qd[i*NB*4+2],w=Qd[i*NB*4+3],s=Math.sin(a),q=Math.cos(a);Qd[i*NB*4]=q*x-s*y;Qd[i*NB*4+1]=q*y+s*x;Qd[i*NB*4+2]=q*z+s*w;Qd[i*NB*4+3]=q*w-s*z}}}}
    await Promise.all(names.map(async k=>this.make(k,await buf(k+'.bin'),base)))}
  make(k,a,base){
    const n=new DataView(a).getUint32(0,true),h=JSON.parse(new TextDecoder().decode(new Uint8Array(a,4,n))),o=4+n,A=(t,q,l)=>new t(a,o+q,l),t={k,h:h.h,lum:h.lum,J:new F32(h.j.flat()),E:new F32(h.e.flat()),lod:[]};t.u=null;t.leg=t.J[BN.tl*3+1]-t.J[BN.fl*3+1];
    const tex=(m,s)=>{if(this.astc){const L=h.tex[m].map(([w,H,q,l])=>({data:A(Uint8Array,q,l),width:w,height:H})),x=new T.CompressedTexture(L,L[0].width,L[0].height,m==='a'?T.RGBA_ASTC_6x6_Format:T.RGBA_ASTC_8x8_Format);x.minFilter=T.LinearMipmapLinearFilter;x.magFilter=T.LinearFilter;x.anisotropy=4;if(s)x.colorSpace=T.SRGBColorSpace;x.needsUpdate=true;return x}
      const x=new T.TextureLoader().load(base+k+'_'+m+'.webp');x.flipY=false;x.anisotropy=4;if(s)x.colorSpace=T.SRGBColorSpace;return x};
    const map=tex('a',1),nm=tex('n',0),u={tB:{value:this.x},tNm:{value:nm},uLo:{value:new T.Vector3(...h.lo)},uSc:{value:new T.Vector3(...h.sc)},uLum:{value:new T.Vector2(...h.lum)},uHt:{value:h.h}};
    const skin=`attribute vec4 aP,aB,aW;attribute float aR;uniform highp sampler2D tB;uniform vec3 uLo,uSc;flat varying float vT,vB;flat varying vec4 vC;flat varying vec3 vQ;varying vec3 vR;vec4 r0,r1,r2;
void bones(){int y=int(aR+.5);r0=r1=r2=vec4(0.);for(int i=0;i<4;i++){float w=aW[i];if(w>0.){int x=int(aB[i]+.5)*3;r0+=w*texelFetch(tB,ivec2(x,y),0);r1+=w*texelFetch(tB,ivec2(x+1,y),0);r2+=w*texelFetch(tB,ivec2(x+2,y),0);}}}
`,put='bones();{vec4 v=vec4(uLo+aP.xyz*uSc,1.);transformed=vec3(dot(r0,v),dot(r1,v),dot(r2,v));}';
    const m=patch(new T.MeshStandardMaterial({map,roughness:1,metalness:0,side:T.DoubleSide,alphaTest:.42,alphaToCoverage:true}),{key:'people',vhead:skin,vpos:'{vec4 v=vec4(uLo+aP.xyz*uSc,1.);transformed=vec3(dot(r0,v),dot(r1,v),dot(r2,v));vT=aP.w;vC=texelFetch(tB,ivec2(72+(aP.w>1.5?1:0),int(aR+.5)),0);{vec4 e=texelFetch(tB,ivec2(74,int(aR+.5)),0);vB=e.x;vQ=e.yzw;}vR=v.xyz;}',
      head:'uniform sampler2D tNm;uniform vec2 uLum;uniform float uHt;flat varying float vT,vB;flat varying vec4 vC;flat varying vec3 vQ;varying vec3 vR;vec3 nmr;float gBl=0.,gSk=0.;',
      color:'nmr=texture2D(tNm,vMapUv).xyz;/* close by: light soaks a little way into skin, cloth is brighter where it is seen from the side */float nr=smoothstep(9.,4.,vViewPosition.z);if(vT<.5){gSk=nr;if(nr>0.){float po=texture2D(tN,vR.xy*7.+vR.z*5.).b-.5;diffuseColor.rgb*=1.+po*.1*nr;nmr.z=clamp(nmr.z+po*.25*nr,0.,1.);}}else if(vT<2.5&&nr>0.){float s=1.-abs(dot(normalize(vNormal),normalize(vViewPosition)));diffuseColor.rgb*=1.+.55*s*s*s*nr;}/* strands: never so small a picture that its neighbours run in */if(vT>2.5){vec2 z=vec2(textureSize(map,0)),a=dFdx(vMapUv)*z,b=dFdy(vMapUv)*z;float l=.5*log2(max(max(dot(a,a),dot(b,b)),1e-6));diffuseColor=textureLod(map,vMapUv,clamp(l,0.,1.5));nmr.xy=mix(nmr.xy,vec2(.5),smoothstep(.5,2.,l));nmr.z=.6;}else if(vT>.5&&vC.a>0.){float l=dot(pow(diffuseColor.rgb,vec3(.4545)),vec3(.2126,.7152,.0722))/max(vT>1.5?uLum.y:uLum.x,.02);diffuseColor.rgb=mix(diffuseColor.rgb,vC.rgb*clamp(pow(l,1.7),0.,3.),vC.a);/* woven stripes or checks of the shirt */if(vT<1.5&&vQ.z>.5){vec2 g=vR.xy*vec2(1.,1.)*(vQ.z>1.5?26.:34.),w=fwidth(g)*1.2+.05;float a=smoothstep(.3-w.x,.3+w.x,abs(fract(g.x)-.5)),b=vQ.z>1.5?smoothstep(.3-w.y,.3+w.y,abs(fract(g.y)-.5)):0.,k=clamp(1.6-max(w.x,w.y)*2.2,0.,1.);diffuseColor.rgb*=1.+k*(vQ.z>1.5?(a+b)*.32-.18:a*.55-.2);}}/* each has a skin and a hair of his own */if(vT<.5)diffuseColor.rgb*=1.+vQ.x*vec3(.2,.27,.33);if(vQ.y>.01&&(vT>2.5||vT<.5&&vR.y>uHt*.9&&vR.z<.03)){float l=dot(diffuseColor.rgb,vec3(.3,.6,.1)),q=vT>2.5?1.:smoothstep(.1,.03,l);diffuseColor.rgb=mix(diffuseColor.rgb,vec3(.42,.41,.39)*(.45+l*5.),vQ.y*q);}/* stains: most on forehead, knees, elbows, hands */if(vB>.01){vec3 q=vR;float n=texture2D(tN,q.xy*.75+q.zz*vec2(.31,.17)).g*.62+texture2D(tN,q.zy*1.9+q.xx*vec2(.4,.23)).b*.38,w=.19*exp(-(q.y-1.61)/.09*(q.y-1.61)/.09)*step(0.,q.z)+.15*exp(-(q.y-.5)/.08*(q.y-.5)/.08)+.13*smoothstep(.3,.55,abs(q.x))+.06*exp(-(q.y-1.2)/.15*(q.y-1.2)/.15),a=1.02-pow(vB,.45)*(.19+w);gBl=smoothstep(a,a+.06,n+.12);diffuseColor.rgb=mix(diffuseColor.rgb,vec3(.115,.0035,.005),gBl*.94);}',
      rough:'roughnessFactor=mix(nmr.z,.36,gBl);',
      normal:'{vec2 e=(nmr.xy*2.-1.)*vec2(1.,-1.);vec3 p=-vViewPosition,q0=dFdx(p),q1=dFdy(p);vec2 s0=dFdx(vMapUv),s1=dFdy(vMapUv);vec3 a=cross(q1,normal),b=cross(normal,q0),t=a*s0.x+b*s1.x,c=a*s0.y+b*s1.y;float d=max(dot(t,t),dot(c,c)),k=d==0.?0.:inversesqrt(d);normal=normalize(t*e.x*k+c*e.y*k+normal*sqrt(max(1.-dot(e,e),.05)));}',
      emis:'#ifdef USE_ALPHATEST\n#endif'});m.userData.u=t.u=u;const base0=m.onBeforeCompile;m.onBeforeCompile=s=>{base0(s);s.fragmentShader=s.fragmentShader.replace('#include <lights_physical_pars_fragment>',T.ShaderChunk.lights_physical_pars_fragment.replace('vec3 irradiance = dotNL * directLight.color;','vec3 wS=vec3(.42,.16,.08)*gSk,irradiance=max((dot(geometryNormal,directLight.direction)+wS)/(1.+wS),vec3(0.))*directLight.color;'));s.vertexShader=s.vertexShader.replace('#include <beginnormal_vertex>','bones();vec3 objectNormal=normalize(vec3(dot(r0.xyz,normal),dot(r1.xyz,normal),dot(r2.xyz,normal)));')};
    const dm=new T.MeshDepthMaterial({depthPacking:T.RGBADepthPacking,side:T.DoubleSide});dm.onBeforeCompile=s=>{Object.assign(s.uniforms,u);s.vertexShader=skin.replace(/flat varying[^;]*;/g,'')+s.vertexShader.replace('#include <begin_vertex>','vec3 transformed=vec3(0.);'+put)};dm.customProgramCacheKey=()=>'peopleD';
    for(const l of h.lod){const G=new T.InstancedBufferGeometry(),P=A(Uint16Array,l.p,l.v*4),N=A(Int8Array,l.n,l.v*4);for(let i=0;i<l.v;i++)P[i*4+3]=N[i*4+3];const p=new T.BufferAttribute(P,4);G.setAttribute('position',p);G.setAttribute('aP',p);G.setAttribute('normal',new T.BufferAttribute(N,4,true));G.setAttribute('uv',new T.BufferAttribute(A(Uint16Array,l.uv,l.v*2),2,true));G.setAttribute('aB',new T.BufferAttribute(A(Uint8Array,l.b,l.v*4),4));G.setAttribute('aW',new T.BufferAttribute(A(Uint8Array,l.w,l.v*4),4,true));G.setIndex(new T.BufferAttribute(A(Uint16Array,l.x,l.i),1));
      const r=new T.InstancedBufferAttribute(new F32(ROW),1);r.setUsage(T.DynamicDrawUsage);G.setAttribute('aR',r);G.instanceCount=0;const e=new T.Mesh(G,m);e.customDepthMaterial=dm;e.castShadow=true;e.receiveShadow=true;e.frustumCulled=false;e.matrixAutoUpdate=false;e.visible=false;this.root.add(e);t.lod.push({e,G,r,n:0})}
    this.t[k]=t}
  /* a new person; c1, c2 = colours for upper and lower clothes, or nothing to keep the real ones */
  add(k,x=0,y=0,z=0,yaw=0,c1,c2){const i=this.free.pop();if(i===undefined)return null;const p={k,t:this.t[k],i,x,y,z,yaw,vis:true,L:[{c:this.clip.idle,t:Math.random()*9,w:1,to:1}],sc:1,lean:0,hy:0,hp:0,tilt:null,ik:null,sh:1};this.tint(p,c1,c2);this.d.fill(0,(i*W+NB*3+2)*4,(i*W+NB*3+3)*4);p.br=Math.random()*6;this.list.push(p);return p}
  /* blood on skin and clothes, 0…1 */
  stain(p,v){this.d[(p.i*W+NB*3+2)*4]=v}
  /* small differences between people who share a body: skin, grey hair, cloth, height, bearing */
  vary(p,old=0){const o=(p.i*W+NB*3+2)*4,R=Math.random,C=this.d[(p.i*W+NB*3)*4+3]>0;this.d[o+1]=(R()+R()-1)*.95;this.d[o+2]=R()<.22+old*.6?.25+R()*.65:0;this.d[o+3]=C&&R()<.42?R()<.5?1:2:0;p.sc=.955+R()*.085;p.po=(R()-.35)*.07;return p}
  tint(p,c1,c2){const o=(p.i*W+NB*3)*4,C=new T.Color();for(const[q,c]of[[0,c1],[4,c2]]){if(c){C.set(c);this.d.set([C.r,C.g,C.b,1],o+q)}else this.d.fill(0,o+q,o+q+4)}}
  del(p){const i=this.list.indexOf(p);if(i>=0){this.list.splice(i,1);this.free.push(p.i)}}
  /* fade to another clip */
  play(p,n,fade=.25,o={}){const c=this.clip[n];let a=p.L.find(l=>l.c===c&&!o.again);if(!a){a={c,t:o.t??(c.l?Math.random()*c.d:0),w:0,to:1,sp:1};p.L.push(a)}for(const l of p.L)l.to=l===a?1:0;a.sp=o.sp??1;p.fd=fade;p.cur=n;if(fade<=0)for(const l of p.L)l.w=l.to;return a}
  /* standing, walking and running by speed; the steps fit the ground covered */
  go(p,v,set=p.gait||(p.gait=['walk','jog','run'])){const k=p.t.leg,c=this.clip,sp=n=>c[n].s*k/c[n].d,a=sp(set[0]),b=sp(set[1]),r=sp(set[2]),w=[0,0,0,0];
    /* never two gaits at once for longer than a step: half walking and half running has no foot on the ground */const x1=a*1.62,x2=Math.max(x1*1.12,b*.78),x3=b*1.18,x4=Math.max(x3*1.1,r*1.12);
    if(v<.1)w[0]=1;else if(v<.32){const t=(v-.1)/.22;w[0]=1-t;w[1]=t}else if(v<x1)w[1]=1;else if(v<x2){const t=(v-x1)/(x2-x1);w[1]=1-t;w[2]=t}else if(v<x3)w[2]=1;else if(v<x4){const t=(v-x3)/(x4-x3);w[2]=1-t;w[3]=t}else w[3]=1;
    const n=[p.rest||'idle',...set];p.ph=p.ph||0;p.fd=.18;p.cur='go';for(const l of p.L)l.to=0;let S=0,Wt=0;for(let i=0;i<4;i++){if(w[i]<=0&&!p.L.some(l=>l.c===c[n[i]]))continue;let l=p.L.find(l=>l.c===c[n[i]]);if(!l)p.L.push(l={c:c[n[i]],t:i?0:Math.random()*c[n[i]].d,w:0});l.to=w[i];l.sync=i>0;if(i){S+=c[n[i]].s*k*w[i];Wt+=w[i]}}let str=Wt?S/Wt:c[set[0]].s*k,nat=0;for(let i=1;i<4;i++)nat+=w[i]*[0,a,b,r][i];/* faster means longer steps as well as quicker ones, slower shorter ones */p.wp=nat?clamp(Math.sqrt(v/nat),.62,1.42)*(p.wv||(p.wv=.96+Math.random()*.08)):1;p.str=str*p.wp;p.v=v}
  /* pose of one person → world positions and turns of the bones */
  pose(p,dt){
    const A=this.acc,R=this.accR,L=p.L;A.fill(0);R[0]=R[1]=R[2]=0;let tw=0;if(p.v&&p.str)p.ph=(p.ph+p.v*dt/p.str)%1;
    for(let i=L.length-1;i>=0;i--){const l=L[i],f=p.fd>0?dt/p.fd:1;l.w=l.w<l.to?Math.min(l.to,l.w+f):Math.max(l.to,l.w-f);if(l.w<=0&&l.to<=0){L.splice(i,1);continue}if(l.sync)l.t=p.ph*l.c.d;else l.t+=dt*(l.sp??1);tw+=l.w}
    if(!L.length){L.push({c:this.clip.idle,t:0,w:1,to:1});tw=1}
    for(const l of L){const c=l.c,w=l.w/tw;if(c.l)l.t=(l.t%c.d+c.d)%c.d;else l.t=Math.min(l.t,c.d);const x=c.l?l.t/c.d*c.f:l.t/c.d*(c.f-1),i=Math.min(Math.floor(x),c.f-1),j=c.l?(i+1)%c.f:Math.min(i+1,c.f-1),u=x-i,a=w*(1-u),b=w*u,I=i*NB*4,K=j*NB*4,q=c.Q;
      for(let k=0;k<NB*4;k+=4){const x0=q[I+k],y0=q[I+k+1],z0=q[I+k+2],w0=q[I+k+3],x1=q[K+k],y1=q[K+k+1],z1=q[K+k+2],w1=q[K+k+3],s=x0*x1+y0*y1+z0*z1+w0*w1<0?-b:b,X=x0*a+x1*s,Y=y0*a+y1*s,Z=z0*a+z1*s,V=w0*a+w1*s,g=X*A[k]+Y*A[k+1]+Z*A[k+2]+V*A[k+3]<0?-1:1;A[k]+=X*g;A[k+1]+=Y*g;A[k+2]+=Z*g;A[k+3]+=V*g}
      for(let k=0;k<3;k++)R[k]+=c.P[i*3+k]*a+c.P[j*3+k]*b}
    for(let k=0;k<NB*4;k+=4){const n=1/Math.hypot(A[k],A[k+1],A[k+2],A[k+3]);A[k]*=n;A[k+1]*=n;A[k+2]*=n;A[k+3]*=n}
    /* shoulders hang: collar bones down, the arms keep their direction */
    for(const[b,g]of[[6,-SHD],[10,SHD]])for(const[k,h]of[[b*4,g],[b*4+4,-g]]){const s=Math.sin(h/2),c=Math.cos(h/2),x=A[k],y=A[k+1],z=A[k+2],w=A[k+3];A[k]=c*x-s*y;A[k+1]=c*y+s*x;A[k+2]=c*z+s*w;A[k+3]=c*w-s*z}
    if(p.mod)p.mod(p,A,R,dt);
    /* tw: the legs go another way than the chest looks; sp: the back bends forwards (+) or backwards */
    if(p.tw){const h=p.tw/2,s=Math.sin(h),c=Math.cos(h);for(const[i,k]of[[0,s],[4,-s]]){const x=A[i],y=A[i+1],z=A[i+2],w=A[i+3];A[i]=c*x+k*z;A[i+1]=c*y+k*w;A[i+2]=c*z-k*x;A[i+3]=c*w-k*y}}
    /* ct: the chest turns with a blow, the head stays; it goes back by itself */if(p.ct){const e=p.ct;for(const[i,q]of[[4,e/3],[8,e/3],[12,e/3],[16,-e*.8]]){const s=Math.sin(q/2),c=Math.cos(q/2),x=A[i],y=A[i+1],z=A[i+2],w=A[i+3];A[i]=c*x+s*z;A[i+1]=c*y+s*w;A[i+2]=c*z-s*x;A[i+3]=c*w-s*y}if(dt>0){p.ct*=Math.exp(-dt*9);if(Math.abs(p.ct)<.01)p.ct=0}}
    /* everybody breathes, and holds himself in his own way */if(dt>0)p.br=(p.br+dt*(p.v>3?3.4:1.5))%6.2832;const sp_=(p.sp||0)+(p.q?0:(p.po||0)+Math.sin(p.br)*.014);if(sp_)for(const i of[4,8,12]){const h=sp_/6,s=Math.sin(h),c=Math.cos(h),x=A[i],y=A[i+1],z=A[i+2],w=A[i+3];A[i]=c*x+s*w;A[i+1]=c*y-s*z;A[i+2]=c*z+s*y;A[i+3]=c*w-s*x}
    /* fi: the hands close to fists; opens again by itself */if(p.fi>.02){for(const i of[88,92]){const n=Math.hypot(A[i],A[i+1],A[i+2])||1,h=lerp(.3,.98,p.fi),s=Math.sin(h)/n;A[i]*=s;A[i+1]*=s;A[i+2]*=s;A[i+3]=Math.cos(h)}if(dt>0)p.fi*=Math.exp(-dt*5)}
    /* head and neck look around a little on their own */
    if(p.hy||p.hp){for(const[b,s]of[[BN.neck,.4],[BN.head,.6]]){const y=p.hy*s/2,x=p.hp*s/2;tq[0]=Math.sin(x)*Math.cos(y);tq[1]=Math.cos(x)*Math.sin(y);tq[2]=-Math.sin(x)*Math.sin(y);tq[3]=Math.cos(x)*Math.cos(y);t2.set(A.subarray(b*4,b*4+4));qm(A,b*4,tq,0,t2,0)}}
    const G=this.gq,X=this.gp,J=p.t.J,par=this.par,lg=p.t.leg;
    /* turn of the whole body: heading, or the full turn of a seat or a fall */
    if(p.q)tq.set(p.q);else{tq[0]=0;tq[1]=Math.sin(p.yaw/2);tq[2]=0;tq[3]=Math.cos(p.yaw/2);if(p.lean){t2[0]=0;t2[1]=0;t2[2]=Math.sin(p.lean/2);t2[3]=Math.cos(p.lean/2);const c=[...tq];qm(tq,0,c,0,t2,0)}}
    qm(G,0,tq,0,A,0);rot(tq,0,J[0]+R[0]*lg,J[1]+R[1]*lg,J[2]+R[2]*lg,v3);X[0]=p.x+v3[0];X[1]=p.y+v3[1];X[2]=p.z+v3[2];
    for(let b=1;b<NB;b++){const a=par[b];qm(G,b*4,G,a*4,A,b*4);rot(G,a*4,J[b*3]-J[a*3],J[b*3+1]-J[a*3+1],J[b*3+2]-J[a*3+2],v3);X[b*3]=X[a*3]+v3[0];X[b*3+1]=X[a*3+1]+v3[1];X[b*3+2]=X[a*3+2]+v3[2]}
    if(p.cur==='go'&&!p.q&&dt>=0&&(p.me||p.d<26))this.legs(p,dt);else p.ft=null;
    if(p.ik)for(const k of p.ik)if(k.w>0)this.reach(p,k)}
  /* the legs of somebody who walks: steps as long as the speed asks for, a foot that is down stays where it is until it is lifted, and each stands on its own piece of ground (a kerb, a slope) */
  legs(p,dt){const G=this.gq,X=this.gp,J=p.t.J,fx=Math.sin(p.yaw),fz=Math.cos(p.yaw),F=p.ft||(p.ft=[14,18].map(b=>({b,x:0,z:0,ex:0,ez:0,on:0,g:0,k:{b,p:[0,0,0],d:[0,0,0],w:1,q:null}}))),W=(p.wp||1)*1,mv=p.v>.1,near=(p.me||p.d<16)&&this.gnd;let dn=0;
    for(const f of F){const a=(f.b+2)*3,t=a+3,o=mv?((X[a]-X[0])*fx+(X[a+2]-X[2])*fz)*(W-1):0,ax=X[a]+fx*o,az=X[a+2]+fz*o,ah=X[a+1]-p.y-J[a+1],th=X[t+1]-p.y-J[t+1],toe=th<=ah+.015,px=toe?X[t]+fx*o:ax,pz=toe?X[t+2]+fz*o:az,dw=Math.min(ah,th)<(p.v>3?.045:.03);
      if(dt>0){if(dw){if(f.on!==(toe?2:1)){f.on=toe?2:1;f.x=px+f.ex;f.z=pz+f.ez}f.ex=f.x-px;f.ez=f.z-pz;const l=Math.hypot(f.ex,f.ez),m=mv?.14:.1;if(l>m){f.ex*=m/l;f.ez*=m/l;f.x=px+f.ex;f.z=pz+f.ez;if(l>1)f.ex=f.ez=f.on=0}}else{f.on=0;const e=Math.exp(-dt*13);f.ex*=e;f.ez*=e}
        let g=near?this.gnd(px+f.ex,pz+f.ez,p.y)-p.y:0;if(!(Math.abs(g)<.34))g=0;f.g+=(g-f.g)*Math.min(1,dt*(dw?16:9))}
      f.k.p[0]=ax+f.ex;f.k.p[1]=X[a+1]+f.g;f.k.p[2]=az+f.ez;dn=Math.min(dn,f.g)}
    dn*=.85;if(dn<-.003)for(let b=0;b<NB;b++)X[b*3+1]+=dn;
    for(const f of F){const h=f.b*3,n=h+3,a=h+6,k=f.k;if(Math.abs(k.p[0]-X[a])+Math.abs(k.p[1]-X[a+1])+Math.abs(k.p[2]-X[a+2])<.004)continue;k.d[0]=X[n]-(X[h]+X[a])/2+fx*.06;k.d[1]=X[n+1]-(X[h+1]+X[a+1])/2;k.d[2]=X[n+2]-(X[h+2]+X[a+2])/2+fz*.06;k.q=k.Q||(k.Q=[0,0,0,1]);const q=(f.b+2)*4;for(let i=0;i<4;i++)k.q[i]=G[q+i];const sc=p.sc;for(let i=0;i<3;i++){const c=[p.x,p.y,p.z][i];k.p[i]=c+(k.p[i]-c)*sc}this.reach(p,k)}}
  /* bend an arm or a leg so that its end comes to k.p; k.b = first bone, k.d = side to which elbow or knee points */
  reach(p,k){const G=this.gq,X=this.gp,J=p.t.J,a=k.b,b=a+1,c=a+2,w=k.w,S=[X[a*3],X[a*3+1],X[a*3+2]],H=[X[c*3],X[c*3+1],X[c*3+2]],E=[X[b*3],X[b*3+1],X[b*3+2]],z=1/p.sc,t=[lerp(H[0],p.x+(k.p[0]-p.x)*z,w),lerp(H[1],p.y+(k.p[1]-p.y)*z,w),lerp(H[2],p.z+(k.p[2]-p.z)*z,w)],l1=Math.hypot(J[b*3]-J[a*3],J[b*3+1]-J[a*3+1],J[b*3+2]-J[a*3+2]),l2=Math.hypot(J[c*3]-J[b*3],J[c*3+1]-J[b*3+1],J[c*3+2]-J[b*3+2]);
    let dx=t[0]-S[0],dy=t[1]-S[1],dz=t[2]-S[2],d=Math.hypot(dx,dy,dz)||1e-4;const m=clamp(d,Math.abs(l1-l2)+.01,(l1+l2)*.995);dx/=d;dy/=d;dz/=d;d=m;const ca=clamp((l1*l1+d*d-l2*l2)/(2*l1*d),-1,1),h=l1*Math.sqrt(1-ca*ca);
    let px=lerp(E[0]-S[0],k.d[0],w),py=lerp(E[1]-S[1],k.d[1],w),pz=lerp(E[2]-S[2],k.d[2],w);const f=px*dx+py*dy+pz*dz;px-=f*dx;py-=f*dy;pz-=f*dz;const n=Math.hypot(px,py,pz)||1;px/=n;py/=n;pz/=n;
    const e=[S[0]+dx*l1*ca+px*h,S[1]+dy*l1*ca+py*h,S[2]+dz*l1*ca+pz*h],T_=[S[0]+dx*d,S[1]+dy*d,S[2]+dz*d];
    const turn=(b0,q)=>{t2.set(G.subarray(b0*4,b0*4+4));qm(G,b0*4,q,0,t2,0)};
    arc(E[0]-S[0],E[1]-S[1],E[2]-S[2],e[0]-S[0],e[1]-S[1],e[2]-S[2],tq);turn(a,tq);const s1=[...tq];rot(s1,0,H[0]-E[0],H[1]-E[1],H[2]-E[2],v3);turn(b,s1);turn(c,s1);arc(v3[0],v3[1],v3[2],T_[0]-e[0],T_[1]-e[1],T_[2]-e[2],tq);turn(b,tq);turn(c,tq);
    if(k.q){/* the hand itself */const Q=G.subarray(c*4,c*4+4),s=Q[0]*k.q[0]+Q[1]*k.q[1]+Q[2]*k.q[2]+Q[3]*k.q[3]<0?-w:w;for(let i=0;i<4;i++)Q[i]=Q[i]*(1-w)+k.q[i]*s;const l=1/Math.hypot(...Q);for(let i=0;i<4;i++)Q[i]*=l}
    X.set(e,b*3);X.set(T_,c*3);for(let q=0;q<NB;q++)if(this.par[q]===c){const A=this.acc;qm(G,q*4,G,c*4,A,q*4);rot(G,c*4,J[q*3]-J[c*3],J[q*3+1]-J[c*3+1],J[q*3+2]-J[c*3+2],v3);for(let i=0;i<3;i++)X[q*3+i]=X[c*3+i]+v3[i]}}
  write(p){const G=this.gq,X=this.gp,J=p.t.J,D=this.d,o=this.o;let k=p.i*W*4;for(let b=0;b<NB;b++){const x=G[b*4],y=G[b*4+1],z=G[b*4+2],w=G[b*4+3],a=J[b*3],c=J[b*3+1],e=J[b*3+2],nh=p.nohand&&(b===9||b===13||b>21),hd=p.nohead&&(b===4||b===5),s=nh||hd?1e-3:p.sc,m0=1-2*(y*y+z*z),m1=2*(x*y-z*w),m2=2*(x*z+y*w),m3=2*(x*y+z*w),m4=1-2*(x*x+z*z),m5=2*(y*z-x*w),m6=2*(x*z-y*w),m7=2*(y*z+x*w),m8=1-2*(x*x+y*y),S_=p.sc,j=nh?b===22?9:b===23?13:b:hd?4:b,X0=p.x+(X[j*3]-p.x)*S_-o.x,Y0=p.y+(X[j*3+1]-p.y)*S_-o.y,Z0=p.z+(X[j*3+2]-p.z)*S_-o.z;
      D[k++]=m0*s;D[k++]=m1*s;D[k++]=m2*s;D[k++]=X0-(m0*a+m1*c+m2*e)*s;D[k++]=m3*s;D[k++]=m4*s;D[k++]=m5*s;D[k++]=Y0-(m3*a+m4*c+m5*e)*s;D[k++]=m6*s;D[k++]=m7*s;D[k++]=m8*s;D[k++]=Z0-(m6*a+m7*c+m8*e)*s}}
  /* where a bone is after pose(): for hats, balls, hands */
  at(b,o=[]){o[0]=this.gp[b*3];o[1]=this.gp[b*3+1];o[2]=this.gp[b*3+2];return o}
  update(dt,cam,q=2){
    const c=cam.position,o=this.o;o.x=Math.round(c.x/32)*32;o.y=Math.round(c.y/32)*32;o.z=Math.round(c.z/32)*32;this.root.matrix.makeTranslation(o.x,o.y,o.z);this.root.matrixWorldNeedsUpdate=true;
    this.fr.setFromProjectionMatrix(this.fm.multiplyMatrices(cam.projectionMatrix,cam.matrixWorldInverse));for(const k in this.t)for(const l of this.t[k].lod)l.n=0;let any=false;
    for(const p of this.list){if(!p.vis)continue;const d=Math.hypot(p.x-c.x,p.y+1-c.y,p.z-c.z);p.d=d;this.sp.center.set(p.x,p.y+.9,p.z);this.sp.radius=d<30?5:1.6;const see=this.fr.intersectsSphere(this.sp);
      /* far or unseen people are moved less often */p.sk=(p.sk||0)+dt;p.fn=(p.fn||0)+1;/* the origin has moved: everybody anew */const mv=p.ox!==o.x||p.oz!==o.z||p.oy!==o.y;if(!p.me&&!mv&&(!see&&d>8&&p.fn<8||p.fn<(d>70?4:d>42?3:d>20&&this.list.length>40?2:1)))continue_(p);else{this.pose(p,p.sk);p.sk=0;p.fn=0;p.ox=o.x;p.oy=o.y;p.oz=o.z;if(p.after)p.after(p,this);if(p.hold)p.hold(p,this);if(this.wear)this.wear.set(p,this);this.write(p)}
      if(!see)continue;const L=p.t.lod[p.me?0:d<this.near[q]?0:d<this.mid[q]?1:2];if(L.n<ROW)L.r.array[L.n++]=p.i;any=true}
    for(const k in this.t)for(const l of this.t[k].lod){l.G.instanceCount=l.n;l.e.visible=l.n>0;if(l.n){l.r.needsUpdate=true}}if(any)this.x.needsUpdate=true;if(this.wear)this.wear.update(this)}
}
const continue_=()=>{};

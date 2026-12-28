// Very fine heads for people close by: skin with pores and single hairs, cards for hair and beard, lashes, wet eyes that look about and blink.
// Made by tools/heads.py. They take the place of the head of the common body (people.js) while somebody is near. Only strong phones load them;
// the others never fetch a byte. P: the People they belong to.
import * as T from './three.module.min.js';
import {patch,U} from './gfx.js';
const HB=5,KEEP=6,U8=Uint8Array,U16=Uint16Array,I8=Int8Array,I16=Int16Array,F32=Float32Array;
/* tuft pictures by kind of card: straight, curly, beard, brow → [first, how many, left edge step, top, height] */
const TUFT=[[0,6,.125,0,.5],[6,2,.125,0,.5],[0,4,.0625,.5,.25],[4,4,.0625,.5,.25]];
const open=a=>{const n=new DataView(a).getUint32(0,true),h=JSON.parse(new TextDecoder().decode(new U8(a,4,n)));return{h,A:(C,o,l)=>new C(a,4+n+o,l)}};
const HEAD=`attribute vec4 aB,aW,aM;attribute vec3 aBl,aMo;attribute float aR;uniform highp sampler2D tB;uniform vec2 uMs;flat varying vec4 vC;flat varying vec3 vQ;flat varying float vB,vK;varying vec4 vM;varying vec3 vR;varying vec2 vE;vec4 r0,r1,r2;vec3 rp;
float hsh(float a){return fract(sin(a*12.9898+4.1)*43758.5453);}
void bones(){int y=int(aR+.1);r0=r1=r2=vec4(0.);for(int i=0;i<4;i++){float w=aW[i];if(w>0.){int x=int(aB[i]+.5)*3;r0+=w*texelFetch(tB,ivec2(x,y),0);r1+=w*texelFetch(tB,ivec2(x+1,y),0);r2+=w*texelFetch(tB,ivec2(x+2,y),0);}}
 float s=floor(aR+.1),t=uTime*.27+hsh(s)*7.,q=fract(t),n=hsh(floor(t)+s*3.7)*.7,b=smoothstep(0.,.018,q-n)*smoothstep(.055,.022,q-n);
 /* the mouth of somebody who speaks */float m=0.;if(aR-s>.2){float w=uTime*1.7+s;m=clamp(.5+.5*sin(uTime*11.+s),0.,1.)*(.35+.65*hsh(floor(uTime*5.)+s))*smoothstep(.15,.4,fract(w*.31))*.2;}
 rp=position+aBl*uMs.x*b+aMo*uMs.y*m;}
`;
export class Heads{
  constructor(P,base='heads/'){this.P=P;this.base=base;this.t=new Map();this.on=false;this.busy=false;this.n=0;P.HD=this}
  /* what all heads have in common */
  async start(){if(this.S)return this.S;return this.S=(async()=>{const a=open(await this.get('all.bin')),h=a.h,x=await this.pic('hair.webp',0);x.wrapS=x.wrapT=T.ClampToEdgeWrapping;return{...a,h,hair:x}})()}
  async get(f){const r=await fetch(this.base+f);if(!r.ok)throw new Error(f);return r.arrayBuffer()}
  async pic(f,s){const b=await(await fetch(this.base+f)).blob(),i=await createImageBitmap(b,{premultiplyAlpha:'none',colorSpaceConversion:'none'}),x=new T.Texture(i);x.flipY=false;x.anisotropy=8;x.minFilter=T.LinearMipmapLinearFilter;if(s)x.colorSpace=T.SRGBColorSpace;x.needsUpdate=true;return x}
  /* somebody of kind k is near: his fine head, or null while it is still on its way */
  want(k){const o=this.t.get(k);if(o){o.at=this.n;return o.e?o:null}if(this.busy||this.bad)return null;/* all places taken by people who are here right now */if(this.t.size>=KEEP){let k0=null,a=1e9;for(const[q,e]of this.t)if(e.at<a){a=e.at;k0=q}if(this.n-a<240)return null;this.drop(k0,this.t.get(k0))}this.busy=true;const q={at:this.n};this.t.set(k,q);
    (async()=>{const S=await this.start(),[b,m]=await Promise.all([this.get(k+'.bin'),this.pic(k+'.webp',1)]);const t0=performance.now();this.build(q,k,S,open(b),m);this.ms=performance.now()-t0;/* the picture goes to the graphics chip before it is needed */this.P.g.r.initTexture(m);this.P.g.r.initTexture(S.hair)})().catch(e=>{console.warn('head',k,e.message);this.t.delete(k);this.bad=(this.bad_=(this.bad_||0)+1)>3}).finally(()=>{this.busy=false});return null}
  /* only KEEP kinds stay in memory */
  drop(k,o){this.t.delete(k);if(!o.e)return;this.P.root.remove(o.e);o.G.dispose();o.map.image.close&&o.map.image.close();o.map.dispose();o.e.material.dispose()}
  clear(){for(const[k,o]of[...this.t])if(o.e)this.drop(k,o)}
  build(q,k,S,B,map){
    const s=S.h,h=B.h,lo=h.lo,sc=h.sc,co=(o,n)=>{const a=B.A(U16,o,n*3),r=new F32(n*3);for(let i=0;i<n;i++)for(let c=0;c<3;c++)r[i*3+c]=lo[c]+a[c*n+i]*sc[c];return r},P0=co(h.p,s.nv),L0=co(h.l,s.nl);
    /* faces of the skin that are seen, and smooth normals from all of them */
    const vi=S.A(U16,s.vi,s.nu),uv=S.A(U16,s.uv,s.nu*2),ix=S.A(U16,s.ix,s.nt*3),bits=B.A(U8,h.f,Math.ceil(s.nt/2/8)),N0=new F32(s.nv*3),Q=s.nt/2,tri=[];
    for(let i=0;i<s.nt;i++){const a=vi[ix[i*3]]*3,b=vi[ix[i*3+1]]*3,c=vi[ix[i*3+2]]*3,ux=P0[b]-P0[a],uy=P0[b+1]-P0[a+1],uz=P0[b+2]-P0[a+2],wx=P0[c]-P0[a],wy=P0[c+1]-P0[a+1],wz=P0[c+2]-P0[a+2],n=[uy*wz-uz*wy,uz*wx-ux*wz,ux*wy-uy*wx];for(const v of[a,b,c])for(let j=0;j<3;j++)N0[v+j]+=n[j];const f=i%Q;if(bits[f>>3]>>(7-(f&7))&1)tri.push(ix[i*3],ix[i*3+1],ix[i*3+2])}
    const RG=24,SG=11,EV=(SG+1)*(RG+1),nc=h.nc,V=s.nu+s.nlu+2*EV+nc*8,p=new F32(V*3),n=new I8(V*4),u=new U16(V*2),b=new U8(V*4),w=new U8(V*4),m=new U8(V*4),bl=new I16(V*4),mo=new I16(V*4);let o=0;
    const nn=(i,x,y,z)=>{const l=127/(Math.hypot(x,y,z)||1);n[i*4]=x*l;n[i*4+1]=y*l;n[i*4+2]=z*l},M=k=>S.A(I16,s[k][0],(k==='lbl'?s.nl:s.nv)*3),MB=M('bl'),MO=M('mo'),ML=M('lbl'),sb=S.A(U8,s.b,s.nv*4),sw=S.A(U8,s.w,s.nv*4),ao=S.A(U8,s.ao,s.nv),sh=S.A(U8,s.sh,s.nv);
    for(let i=0;i<s.nu;i++,o++){const v=vi[i];for(let c=0;c<3;c++){p[o*3+c]=P0[v*3+c];bl[o*4+c]=MB[c*s.nv+v];mo[o*4+c]=MO[c*s.nv+v]}nn(o,N0[v*3],N0[v*3+1],N0[v*3+2]);u[o*2]=uv[i];u[o*2+1]=uv[s.nu+i];for(let c=0;c<4;c++){b[o*4+c]=sb[v*4+c];w[o*4+c]=sw[v*4+c]}m[o*4]=0;m[o*4+1]=ao[v];m[o*4+2]=sh[v]}
    /* lashes: they go with the lid */
    const l0=o,lv=S.A(U16,s.lvi,s.nlu),lu=S.A(U16,s.luv,s.nlu*2),li=S.A(U16,s.lix,s.nli),r=s.lbl[1]/s.bl[1];for(let i=0;i<s.nlu;i++,o++){const v=lv[i];for(let c=0;c<3;c++){p[o*3+c]=L0[v*3+c];bl[o*4+c]=Math.max(-32767,Math.min(32767,ML[c*s.nl+v]*r))}n[o*4+2]=127;u[o*2]=32768+lu[i]*.5;u[o*2+1]=32768+lu[s.nlu+i]*.25;b[o*4]=HB;w[o*4]=255;m[o*4]=3;m[o*4+1]=255;m[o*4+2]=60}for(let i=0;i<li.length;i++)tri.push(l0+li[i]);
    /* eyes: a ball with the cornea standing out of it */
    for(const[x,y,z,R]of h.eyes){const e0=o;for(let i=0;i<=SG;i++)for(let j=0;j<=RG;j++,o++){const a=i/SG*1.45,t=j/RG*Math.PI*2,sx=Math.sin(a)*Math.cos(t),sy=Math.sin(a)*Math.sin(t),cz=Math.cos(a),q=Math.sin(a),c=q<.46?(1-(q/.46)**2)*.10:0;p[o*3]=x+sx*R*.985;p[o*3+1]=y+sy*R*.985;p[o*3+2]=z+(cz+c)*R*.985;nn(o,sx*(q<.46?1.25:1),sy*(q<.46?1.25:1),cz);u[o*2]=(sx*.5+.5)*65535;u[o*2+1]=(.5-sy*.5)*65535;b[o*4]=HB;w[o*4]=255;m[o*4]=1;m[o*4+1]=255}
      for(let i=0;i<SG;i++)for(let j=0;j<RG;j++){const a=e0+i*(RG+1)+j,c=a+RG+1;tri.push(a,c,c+1,a,c+1,a+1)}}
    /* hair: one strip per lock */
    if(nc){const cr=B.A(U16,h.cr,nc*3),cs=B.A(I8,h.cs,nc*9),cn=B.A(I8,h.cn,nc*6),cw=B.A(U8,h.cw,nc*4);for(let i=0;i<nc;i++){const c0=o,kd=cw[nc+i],ru=cw[2*nc+i],wd=cw[i]*.0002,T_=TUFT[kd],q=(T_[0]+ru%T_[1])*T_[2],fl=ru&64,U0=q+T_[2]*(fl?.96:.04),U1=q+T_[2]*(fl?.04:.96),S_=[cn[i],cn[nc+i],cn[2*nc+i]],N_=[cn[3*nc+i],cn[4*nc+i],cn[5*nc+i]],c=[0,1,2].map(a=>lo[a]+cr[a*nc+i]*sc[a]);
        for(let j=0;j<4;j++){if(j)for(let a=0;a<3;a++)c[a]+=cs[(a*1+(j-1)*3)*nc+i]*h.q;for(const e of[-1,1]){const f=e*wd*.5*(1-j*.09)/127;for(let a=0;a<3;a++)p[o*3+a]=c[a]+S_[a]*f;nn(o,N_[0]+S_[0]*e*.35,N_[1]+S_[1]*e*.35,N_[2]+S_[2]*e*.35);u[o*2]=(e<0?U0:U1)*65535;u[o*2+1]=(T_[3]+T_[4]*(1-(.004+.992*j/3)))*65535;b[o*4]=HB;w[o*4]=255;m[o*4]=2;m[o*4+1]=kd>1?205+j*16:120+j*45;m[o*4+2]=cw[3*nc+i];m[o*4+3]=kd>1?kd===3?0:120:255;o++}}
        for(let j=0;j<3;j++){const a=c0+j*2;tri.push(a,a+1,a+3,a,a+3,a+2)}}}
    const G=new T.InstancedBufferGeometry(),at=(k,a,z,N)=>G.setAttribute(k,new T.BufferAttribute(a,z,N));at('position',p,3);at('normal',n,4,true);at('uv',u,2,true);at('aB',b,4);at('aW',w,4,true);at('aM',m,4);at('aBl',bl,4,true);at('aMo',mo,4,true);G.setIndex(new T.BufferAttribute(V<65536?new U16(tri):new Uint32Array(tri),1));
    const R=new T.InstancedBufferAttribute(new F32(24),1);R.setUsage(T.DynamicDrawUsage);G.setAttribute('aR',R);G.instanceCount=0;
    const c=new T.Color(h.hair),mt=this.mat(map,{tB:{value:this.P.x},tH:{value:S.hair},uMs:{value:new T.Vector2(s.bl[1]*32767,s.mo[1]*32767)},uHc:{value:new T.Vector4(c.r,c.g,c.b,h.grey||0)}}),e=new T.Mesh(G,mt);e.receiveShadow=true;e.frustumCulled=false;e.matrixAutoUpdate=false;e.visible=false;this.P.root.add(e);Object.assign(q,{e,G,R,map,n:0});
    /* the common body leaves its own head away for these people */this.P.t[k].hide.value=[0,1,2,3].map(i=>h.rect[i]?new T.Vector4(...h.rect[i]):new T.Vector4(2,2,2,2))}
  mat(map,u){const m=patch(new T.MeshStandardMaterial({map,roughness:1,metalness:0,side:T.DoubleSide,alphaTest:.35,alphaToCoverage:true}),{key:'heads',vhead:HEAD,vpos:'{vec4 v=vec4(rp,1.);transformed=vec3(dot(r0,v),dot(r1,v),dot(r2,v));int y=int(aR+.1);vC=vec4(0.);{vec4 e=texelFetch(tB,ivec2(74,y),0);vB=e.x;vQ=e.yzw;}vK=aM.x;vM=aM/255.;vR=v.xyz;float s=floor(aR+.1),g=floor(uTime*.7+hsh(s)*9.);vec2 e0=vec2(hsh(g+s),hsh(g*1.7+s))-.5,e1=vec2(hsh(g-1.+s),hsh(g*1.7-1.7+s))-.5;vE=mix(e1,e0,smoothstep(0.,.06,fract(uTime*.7+hsh(s)*9.)))*vec2(.13,.05);}',
      head:'uniform sampler2D tH;uniform vec4 uHc;flat varying vec4 vC;flat varying vec3 vQ;flat varying float vB,vK;varying vec4 vM;varying vec3 vR;varying vec2 vE;float hR=.6,gBl=0.,gSk=0.;vec2 hB=vec2(0.);',
      color:`float px=length(fwidth(vMapUv))*1024.;if(vK<.5){vec3 t=diffuseColor.rgb;vec2 d=vec2(1.2/1024.,0.);float l0=dot(t,vec3(.3,.55,.15));hB=vec2(dot(texture2D(map,vMapUv+d.xy).rgb,vec3(.3,.55,.15))-l0,dot(texture2D(map,vMapUv+d.yx).rgb,vec3(.3,.55,.15))-l0)/max(l0,.06)*smoothstep(2.6,.7,px);
  gSk=1.;t*=1.+vQ.x*vec3(.2,.27,.33);float A=vM.y;t*=mix(vec3(1.),pow(vec3(A),vec3(.75,1.05,1.15)),.62);float n=texture2D(tN,vMapUv*37.).b;hR=mix(.62,.36,vM.z)+(n-.5)*.16;/* seen from within: the hollow of the mouth */if(!gl_FrontFacing){t=vec3(.022,.006,.005);gSk=0.;hR=1.;}diffuseColor.rgb=t;}
 else if(vK<1.5){/* the eye */vec2 q=(vMapUv-.5)*2.,g=q-vE;float r=length(g);vec3 e=texture2D(tH,vec2(.125,.875)+clamp(g*.5,-.5,.5)*vec2(.25,.25)*.985).rgb;e*=e;float I=smoothstep(.47,.43,r);e=mix(e*vec3(.80,.74,.70),mix(vec3(dot(e,vec3(.5,.35,.15)))*vec3(1.5,.86,.42),e,.12)*vec3(1.25),I);e*=mix(1.,.72+.5*smoothstep(.25,-.35,g.y*-1.),I);
  /* the lids throw a shadow on it */float o=smoothstep(.62,.12,-q.y)*smoothstep(1.02,.55,abs(q.x));e*=mix(.28,1.,o);diffuseColor.rgb=e;hR=mix(.16,.04,I);}
 else if(vK<2.5){float l=.5*log2(max(px*px*.5,1e-6));vec3 h=texture2D(tH,vMapUv,-.7).rgb;diffuseColor.a=min(1.,h.g*(1.+max(l,0.)*.35));vec3 c=mix(mix(uHc.rgb,vec3(.50,.48,.45),uHc.a*.42),vec3(.50,.48,.45),step(1.-uHc.a*.9,fract(vM.z*37.3+h.r*1.7))*step(.01,uHc.a));if(vQ.y>.01)c=mix(c,vec3(.42,.41,.39),vQ.y*step(fract(vM.z*51.7),.35+vQ.y*.65));diffuseColor.rgb=c*(.35+1.35*h.r)*vM.z*1.55*vM.y;hR=.46;hB=vec2((h.r-.6)*.5,0.);}
 else{diffuseColor=vec4(.012,.009,.008,texture2D(tH,vMapUv,-.5).g);hR=.7;}
 if(vB>.01&&(vK<.5||vK>1.5)){vec3 q=vR;float n=texture2D(tN,q.xy*.75+q.zz*vec2(.31,.17)).g*.62+texture2D(tN,q.zy*1.9+q.xx*vec2(.4,.23)).b*.38,w=.19*exp(-(q.y-1.61)/.09*(q.y-1.61)/.09)*step(0.,q.z),a=1.02-pow(vB,.45)*(.19+w);gBl=smoothstep(a,a+.06,n+.12);diffuseColor.rgb=mix(diffuseColor.rgb,vec3(.115,.0035,.005),gBl*.94);}`,
      rough:'roughnessFactor=mix(hR,.36,gBl);',
      normal:'if(vK<.5||vK>1.5&&vK<2.5){vec3 p=-vViewPosition,q0=dFdx(p),q1=dFdy(p);vec2 s0=dFdx(vMapUv),s1=dFdy(vMapUv);vec3 a=cross(q1,normal),b=cross(normal,q0),t=a*s0.x+b*s1.x,c=a*s0.y+b*s1.y;float d=max(dot(t,t),dot(c,c)),k=d==0.?0.:inversesqrt(d);vec2 e=clamp(hB*(vK<.5?-1.5:1.2),-.6,.6);normal=normalize(normal+t*e.x*k+c*e.y*k);}'});
    const base=m.onBeforeCompile;m.onBeforeCompile=s=>{base(s);Object.assign(s.uniforms,u);s.vertexShader=s.vertexShader.replace('#include <beginnormal_vertex>','bones();vec3 objectNormal=normalize(vec3(dot(r0.xyz,normal),dot(r1.xyz,normal),dot(r2.xyz,normal)));');
      s.fragmentShader=s.fragmentShader.replace('#include <lights_physical_pars_fragment>',T.ShaderChunk.lights_physical_pars_fragment.replace('vec3 irradiance = dotNL * directLight.color;','vec3 wS=vec3(.44,.17,.08)*gSk,irradiance=max((dot(geometryNormal,directLight.direction)+wS)/(1.+wS),vec3(0.))*directLight.color;'))};return m}
  /* the picture begins: nobody counted yet. ok: may fine heads be drawn at all */
  begin(ok){this.on=ok;this.n++;for(const o of this.t.values())o.n=0;if(!ok&&this.t.size&&!this.busy&&(this.off=(this.off||0)+1)>600)this.clear();else if(ok)this.off=0}
  /* p is drawn: true when his fine head is shown */
  put(p,row){const o=this.want(p.k);if(!o||o.n>=24)return false;o.R.array[o.n++]=row+(p.cur==='talk'||p.say>0?.25:0);return true}
  end(){for(const o of this.t.values())if(o.e){o.G.instanceCount=o.n;o.e.visible=o.n>0;if(o.n)o.R.needsUpdate=true}}
}

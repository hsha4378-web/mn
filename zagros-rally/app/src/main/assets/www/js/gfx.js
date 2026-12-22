// Renderer, sky, light themes and the post-processing chain.
import * as T from './three.module.min.js';

export const clamp=(v,a,b)=>v<a?a:v>b?b:v, lerp=(a,b,t)=>a+(b-a)*t, smooth=(a,b,v)=>{const t=clamp((v-a)/(b-a),0,1);return t*t*(3-2*t)};
export const hash=n=>{let x=Math.imul(n|0,374761393)+668265263|0;x=Math.imul(x^x>>>13,1274126177);return((x^x>>>16)>>>0)/4294967296};
const h2=(x,y,s)=>hash(Math.imul(x,73856093)^Math.imul(y,19349663)^s*83492791);
export function noise2(x,y,s=0){const i=Math.floor(x),j=Math.floor(y);let u=x-i,v=y-j;u=u*u*(3-2*u);v=v*v*(3-2*v);
  return lerp(lerp(h2(i,j,s),h2(i+1,j,s),u),lerp(h2(i,j+1,s),h2(i+1,j+1,s),u),v)*2-1}
export const noise1=(x,s=0)=>noise2(x,s*17.3+.5,s);

/* ── tileable noise: r,g,b = fbm at three scales, plus a matching normal map ── */
function makeNoise(){
  const N=256,ch=[[4,1],[16,2],[48,3]].map(([p0,seed])=>{
    const a=new Float32Array(N*N);let amp=1,tot=0,p=p0;
    for(let o=0;o<4&&p<=N/2;o++){for(let y=0;y<N;y++)for(let x=0;x<N;x++){const fx=x/N*p,fy=y/N*p,i=Math.floor(fx),j=Math.floor(fy);let u=fx-i,v=fy-j;u=u*u*(3-2*u);v=v*v*(3-2*v);const g=(a,b)=>h2(a%p,b%p,seed*10+o);a[y*N+x]+=amp*lerp(lerp(g(i,j),g(i+1,j),u),lerp(g(i,j+1),g(i+1,j+1),u),v)}tot+=amp;amp*=.5;p*=2}
    let lo=9,hi=0;for(const v of a){lo=Math.min(lo,v);hi=Math.max(hi,v)}return a.map(v=>(v-lo)/(hi-lo))});
  const d=new Uint8Array(N*N*4),n=new Uint8Array(N*N*4);
  for(let y=0;y<N;y++)for(let x=0;x<N;x++){const k=y*N+x,c=ch[1],gx=c[y*N+(x+1)%N]-c[y*N+(x+N-1)%N],gy=c[((y+1)%N)*N+x]-c[((y+N-1)%N)*N+x];
    for(let q=0;q<3;q++)d[k*4+q]=ch[q][k]*255;d[k*4+3]=255;const l=Math.hypot(gx*5,gy*5,1);n[k*4]=(gx*5/l*.5+.5)*255;n[k*4+1]=(gy*5/l*.5+.5)*255;n[k*4+2]=(1/l*.5+.5)*255;n[k*4+3]=255}
  const mk=a=>{const t=new T.DataTexture(a,N,N);t.wrapS=t.wrapT=T.RepeatWrapping;t.magFilter=T.LinearFilter;t.minFilter=T.LinearMipmapLinearFilter;t.generateMipmaps=true;t.anisotropy=4;t.needsUpdate=true;return t};
  return[mk(d),mk(n)];
}
export const [NOISE,NORMAL]=makeNoise();

/* ── themes ── */
const C=h=>new T.Color(h);
export const THEMES=[
 {k:'sunset',n:'خۆرئاوابوون',top:'#28457f',mid:'#e98a5a',hor:'#ffbf7d',fog:'#e59a72',sunC:'#ffc48c',az:.42,el:.13,sun:4.2,env:1.3,gr:0.3,fogD:.00026,night:0,wet:0,snow:0,ga:'#6b7436',gb:'#a08a45',leaf:'#6d7434',cloud:.55,cl:'#ffb08a',exp:1.4},
 {k:'day',n:'ڕۆژی بەهار',top:'#1c5fc0',mid:'#6fb2ea',hor:'#cfe6f5',fog:'#b3d3e8',sunC:'#fff1d6',az:-.9,el:.72,sun:4.6,env:1.08,gr:0.62,fogD:.00017,night:0,wet:0,snow:0,ga:'#47642a',gb:'#8a8f48',leaf:'#46702c',cloud:.5,cl:'#ffffff',exp:1.12},
 {k:'night',n:'شەو',top:'#030611',mid:'#0c1830',hor:'#22304e',fog:'#131c30',sunC:'#8fb0ff',az:.5,el:.5,sun:.7,env:.85,gr:0.4,fogD:.00034,night:1,wet:0,snow:0,ga:'#35502a',gb:'#5b6236',leaf:'#365b2c',cloud:.25,cl:'#2c3a5c',exp:2.1},
 {k:'rain',n:'باران',top:'#2f3b48',mid:'#5a6a77',hor:'#93a1a9',fog:'#7b8a94',sunC:'#cfdbe6',az:.8,el:.6,sun:1.0,env:.9,gr:0.6,fogD:.0009,night:.55,wet:1,snow:0,ga:'#3c6330',gb:'#647040',leaf:'#3d6b30',cloud:1,cl:'#8b98a3',exp:1.9},
 {k:'snow',n:'بەفر',top:'#5c8fc4',mid:'#a7c6e2',hor:'#eadfe0',fog:'#cfd9e6',sunC:'#ffe6cc',az:-.5,el:.3,sun:3.4,env:1.0,gr:0.15,fogD:.0005,night:0,wet:.35,snow:1,ga:'#6d6a4c',gb:'#8e8560',leaf:'#4a6a4a',cloud:.7,cl:'#fff4f0',exp:1.0}];
for(const t of THEMES){for(const k of['top','mid','hor','fog','sunC','ga','gb','leaf','cl'])t[k]=C(t[k]);t.dir=new T.Vector3(Math.sin(t.az)*Math.cos(t.el),Math.sin(t.el),-Math.cos(t.az)*Math.cos(t.el))}

/* uniforms shared by every patched material */
export const U={tN:{value:NOISE},tNor:{value:NORMAL},uTime:{value:0},uNight:{value:0},uWet:{value:0},uSnow:{value:0},uGA:{value:C('#fff')},uGB:{value:C('#fff')},uLeaf:{value:C('#fff')},uTwo:{value:0},uTun:{value:0},uGreen:{value:.5},
 uTop:{value:C('#000')},uMid:{value:C('#000')},uHor:{value:C('#000')},uFog:{value:C('#000')},uSunC:{value:C('#fff')},uSunD:{value:new T.Vector3(0,1,0)},uCloud:{value:.5},uCl:{value:C('#fff')},uSunS:{value:1}};
export function patch(m,{head='',vert='',color='',rough='',normal='',emis='',out='',vhead='',vpos='',key}){
  m.onBeforeCompile=s=>{
    Object.assign(s.uniforms,U,m.userData.u||{});
    s.vertexShader='varying vec3 vWp,vOp,vOn;\nuniform float uTime;\n'+vhead+s.vertexShader.replace('#include <begin_vertex>','#include <begin_vertex>\nvOp=position;vOn=normal;\n'+vpos)
      .replace('#include <project_vertex>','#include <project_vertex>\n{vec4 q=vec4(transformed,1.);\n#ifdef USE_INSTANCING\nq=instanceMatrix*q;\n#endif\nvWp=(modelMatrix*q).xyz;}\n'+vert);
    s.fragmentShader='varying vec3 vWp,vOp,vOn;\nuniform sampler2D tN,tNor;uniform float uTime,uNight,uWet,uSnow,uTwo,uTun,uGreen;uniform vec3 uGA,uGB,uLeaf;\n'+head+'\n'+s.fragmentShader
      .replace('#include <color_fragment>','#include <color_fragment>\n'+color).replace('#include <metalnessmap_fragment>','#include <metalnessmap_fragment>\n'+rough)
      .replace('#include <normal_fragment_maps>','#include <normal_fragment_maps>\n'+normal).replace('#include <emissivemap_fragment>','#include <emissivemap_fragment>\n'+emis)
      .replace('#include <opaque_fragment>',out+'\n#include <opaque_fragment>');
  };
  m.customProgramCacheKey=()=>key;return m;
}

/* ── sky ── */
const SKYF=`varying vec3 vD;uniform sampler2D tN;uniform vec3 uTop,uMid,uHor,uFog,uSunC,uSunD,uCl;uniform float uCloud,uTime,uNight,uSunS,uEnv;
float hs(vec3 p){p=fract(p*.3183+.1);p*=17.;return fract(p.x*p.y*p.z*(p.x+p.y+p.z));}
void main(){vec3 d=normalize(vD);float y=max(d.y,0.);
 vec3 c=mix(uHor,uMid,smoothstep(0.,.22,y));c=mix(c,uTop,smoothstep(.12,.75,y));
 float sd=max(dot(d,uSunD),0.);
 c+=uSunC*(pow(sd,6.)*.16+pow(sd,48.)*.38)*uSunS;
 float st=0.;if(uNight>.8&&uEnv<.5){vec3 q=floor(d*230.);float r=hs(q);st=smoothstep(.996,1.,r)*smoothstep(.42,.05,length(fract(d*230.)-.5))*2.*(.6+.4*sin(uTime*2.+r*900.))*smoothstep(.05,.3,y);c+=st*vec3(1.4,1.5,1.8);}
 if(d.y>0.){vec2 p=d.xz/(d.y+.12);float a=texture2D(tN,p*.055+uTime*.0012).r,b=texture2D(tN,p*.16-uTime*.001).r,e=texture2D(tN,p*.4).g;
  float f=a*.6+b*.3+e*.16;float k=smoothstep(.86-uCloud*.5,1.12-uCloud*.42,f)*smoothstep(.015,.16,d.y);
  float a2=texture2D(tN,p*.055+uTime*.0012+uSunD.xz*.02).r;float lit=clamp(.62+(a-a2)*3.2,0.,1.3);
  vec3 cc=mix(uTop*.55+uHor*.28,uCl,lit)+uSunC*pow(sd,10.)*.55*uSunS*(1.2-k);c=mix(c,cc,k*.92);}
 float disc=smoothstep(.9992,.9996,sd);if(uNight>.8)disc=smoothstep(.99965,.9998,sd)*.6;
 c+=uSunC*disc*mix(14.,3.,uEnv)*uSunS;
 c=mix(uFog,c,smoothstep(-.015,.07,d.y));
 if(uEnv>.5&&d.y<0.)c=mix(uFog*.55,uFog*.25,smoothstep(0.,-.4,d.y));
 if(uEnv>.5){float g=dot(c,vec3(.3,.5,.2));c=mix(vec3(g),c,.42)*1.25;}
 gl_FragColor=vec4(c,1.);}`;
const skyMat=env=>new T.ShaderMaterial({side:T.BackSide,depthWrite:false,fog:false,toneMapped:false,uniforms:{...U,uEnv:{value:env}},vertexShader:'varying vec3 vD;void main(){vD=position;gl_Position=projectionMatrix*modelViewMatrix*vec4(position,1.);}',fragmentShader:SKYF});

/* ── renderer ── */
export class Gfx{
  constructor(canvas){
    const r=this.r=new T.WebGLRenderer({canvas,antialias:false,powerPreference:'high-performance',stencil:false});
    r.outputColorSpace=T.LinearSRGBColorSpace;r.toneMapping=T.NoToneMapping;r.shadowMap.enabled=true;r.shadowMap.type=T.PCFSoftShadowMap;r.info.autoReset=false;
    this.scene=new T.Scene();this.scene.fog=new T.FogExp2(0xffffff,.001);
    this.cam=new T.PerspectiveCamera(62,1,.35,24000);
    this.sky=new T.Mesh(new T.SphereGeometry(9000,48,24),skyMat(0));this.sky.frustumCulled=false;this.sky.renderOrder=-10;this.scene.add(this.sky);
    const l=this.sun=new T.DirectionalLight(0xffffff,3);l.castShadow=true;l.shadow.bias=-.0004;l.shadow.normalBias=.05;const s=l.shadow.camera;s.left=-52;s.right=52;s.top=52;s.bottom=-52;s.near=10;s.far=620;this.scene.add(l,l.target);
    const h=this.spot=new T.SpotLight(0xfff0d8,0,150,.5,.65,1.1);this.scene.add(h,h.target);
    this.scene.environmentIntensity=1;
    /* one environment map per theme, made up front so that a change never stutters */
    const pm=new T.PMREMGenerator(r),es=new T.Scene();es.add(new T.Mesh(new T.SphereGeometry(100,48,24),skyMat(1)));
    this.envs=THEMES.map(t=>{this.setU(t);return pm.fromScene(es,0,.1,1000).texture});
    this.q=1;this.scale=1;this.post();this.theme(0);
  }
  setU(t){U.uTop.value.copy(t.top);U.uMid.value.copy(t.mid);U.uHor.value.copy(t.hor);U.uFog.value.copy(t.fog);U.uSunC.value.copy(t.sunC);U.uSunD.value.copy(t.dir);U.uCloud.value=t.cloud;U.uCl.value.copy(t.cl);U.uNight.value=t.night;U.uSunS.value=t.night>.8?.25:t.wet>.5?.12:1;U.uWet.value=t.wet;U.uSnow.value=t.snow;U.uGreen.value=t.gr;U.uGA.value.copy(t.ga);U.uGB.value.copy(t.gb);U.uLeaf.value.copy(t.leaf)}
  theme(i){const t=this.t=THEMES[i];this.ti=i;this.setU(t);this.scene.environment=this.envs[i];this.scene.fog.color.copy(t.fog);this.scene.fog.density=t.fogD;this.sun.color.copy(t.sunC);this.sun.intensity=t.sun;this.spot.intensity=t.night>.8?260:t.night>.3?90:0;this.cu.uExp.value=t.exp}
  /* t in 0…1 between two themes; the reflections swap half-way */
  blend(a,b,t){const A=THEMES[a],B=THEMES[b],m=this._m||(this._m={dir:new T.Vector3()});for(const k in A){const v=A[k];if(typeof v==='number')m[k]=lerp(v,B[k],t);else if(v.isColor)m[k]=(m[k]||new T.Color()).copy(v).lerp(B[k],t)}m.dir.copy(A.dir).lerp(B.dir,t).normalize();m.k=B.k;m.n=B.n;this.t=m;this.ti=b;this.setU(m);this.scene.environment=this.envs[t<.5?a:b];this.scene.fog.color.copy(m.fog);this.scene.fog.density=m.fogD;this.sun.color.copy(m.sunC);this.sun.intensity=m.sun;m.dip=1-.35*Math.sin(Math.PI*t)}
  post(){
    const q=new T.PlaneGeometry(2,2),v='varying vec2 v;void main(){v=uv;gl_Position=vec4(position.xy,0.,1.);}',mk=(u,f)=>new T.ShaderMaterial({uniforms:u,vertexShader:v,fragmentShader:'varying vec2 v;\n'+f,depthTest:false,depthWrite:false,toneMapped:false});
    this.oc=new T.OrthographicCamera(-1,1,1,-1,0,1);this.quad=new T.Mesh(q);this.quad.frustumCulled=false;this.qs=new T.Scene();this.qs.add(this.quad);
    this.mB=mk({t:{value:null},p:{value:new T.Vector2()}},`uniform sampler2D t;uniform vec2 p;void main(){vec3 c=vec3(0.);for(int x=-1;x<=1;x+=2)for(int y=-1;y<=1;y+=2)c+=min(texture2D(t,v+vec2(x,y)*p).rgb,vec3(12.));c*=.25;float l=max(c.r,max(c.g,c.b));gl_FragColor=vec4(c*smoothstep(.95,2.2,l),1.);}`);
    this.mG=mk({t:{value:null},d:{value:new T.Vector2()}},`uniform sampler2D t;uniform vec2 d;void main(){vec3 c=texture2D(t,v).rgb*.227;c+=(texture2D(t,v+d*1.385).rgb+texture2D(t,v-d*1.385).rgb)*.316;c+=(texture2D(t,v+d*3.231).rgb+texture2D(t,v-d*3.231).rgb)*.0703;gl_FragColor=vec4(c,1.);}`);
    this.cu={t:{value:null},b1:{value:null},b2:{value:null},uExp:{value:1},uBlur:{value:0},uBloom:{value:1},uFlash:{value:0},uSat:{value:1.08},uTime:U.uTime,uAsp:{value:1},uWarm:{value:0}};
    this.mC=mk(this.cu,`uniform sampler2D t,b1,b2;uniform float uExp,uBlur,uBloom,uFlash,uSat,uTime,uAsp;
vec3 aces(vec3 x){const mat3 a=mat3(.59719,.076,.0284,.35458,.90834,.13383,.04823,.01566,.83777),b=mat3(1.60475,-.10208,-.00327,-.53108,1.10813,-.07276,-.07367,-.00605,1.07602);x=a*x;x=(x*(x+.0245786)-.000090537)/(x*(.983729*x+.4329510)+.238081);return clamp(b*x,0.,1.);}
void main(){vec2 d=v-vec2(.5,.52);float r=length(d*vec2(1.,.8));vec3 c;
 if(uBlur>.01){c=vec3(0.);float w=smoothstep(.12,.62,r)*uBlur*.085;for(int i=0;i<7;i++)c+=texture2D(t,v-d*w*float(i)/6.*2.).rgb;c/=7.;}
 else c=texture2D(t,v).rgb;
 c+=(texture2D(b1,v).rgb*.55+texture2D(b2,v).rgb*.6)*uBloom;
 c*=uExp*(1.-smoothstep(.32,.85,r)*.42);c=aces(c*1.35);
 float l=dot(c,vec3(.2126,.7152,.0722));c=max(mix(vec3(l),c,uSat),0.);c=mix(c,c*c*(3.-2.*c),.12);
 c=mix(c,vec3(1.),uFlash);
 c=mix(c*12.92,1.055*pow(c,vec3(1./2.4))-.055,step(.0031308,c));
 c+=(fract(sin(dot(v+fract(uTime),vec2(12.9898,78.233)))*43758.5453)-.5)*.012;gl_FragColor=vec4(c,1.);}`);
  }
  size(w,h,dpr){
    this.w=w;this.h=h;this.dpr=dpr;const r=this.r;r.setPixelRatio(1);
    const W=Math.max(2,Math.round(w*dpr*this.scale)),H=Math.max(2,Math.round(h*dpr*this.scale));r.setSize(W,H,false);this.cam.aspect=w/h;this.cam.updateProjectionMatrix();this.cu.uAsp.value=w/h;
    for(const k of['rt','a1','a2','c1','c2'])this[k]&&this[k].dispose();
    const o={type:T.HalfFloatType,depthBuffer:false};this.rt=new T.WebGLRenderTarget(W,H,{type:T.HalfFloatType,samples:[0,2,4][this.q]});
    const a=[W>>2||1,H>>2||1],b=[W>>4||1,H>>4||1];this.a1=new T.WebGLRenderTarget(...a,o);this.a2=new T.WebGLRenderTarget(...a,o);this.c1=new T.WebGLRenderTarget(...b,o);this.c2=new T.WebGLRenderTarget(...b,o);
  }
  quality(q){this.q=q;const s=[1024,1536,2048][q],m=this.sun.shadow;if(m.mapSize.x!==s){m.mapSize.set(s,s);if(m.map){m.map.dispose();m.map=null}}this.cu.uBloom.value=1;if(this.w)this.size(this.w,this.h,this.dpr)}
  pass(m,to){this.quad.material=m;this.r.setRenderTarget(to);this.r.render(this.qs,this.oc)}
  render(){
    const r=this.r;r.info.reset();this.sky.position.copy(this.cam.position);
    r.setRenderTarget(this.rt);r.render(this.scene,this.cam);
    const sh=r.shadowMap.enabled;r.shadowMap.autoUpdate=false;
    this.mB.uniforms.t.value=this.rt.texture;this.mB.uniforms.p.value.set(1/this.rt.width,1/this.rt.height);this.pass(this.mB,this.a1);
    const g=(s,d,x,y)=>{this.mG.uniforms.t.value=s.texture;this.mG.uniforms.d.value.set(x/d.width,y/d.height);this.pass(this.mG,d)};
    g(this.a1,this.a2,1,0);g(this.a2,this.a1,0,1);g(this.a1,this.c1,.5,.5);g(this.c1,this.c2,1.4,0);g(this.c2,this.c1,0,1.4);g(this.c1,this.c2,2.4,0);g(this.c2,this.c1,0,2.4);
    this.cu.t.value=this.rt.texture;this.cu.b1.value=this.a1.texture;this.cu.b2.value=this.c1.texture;this.pass(this.mC,null);r.shadowMap.autoUpdate=true;
  }
}
export {T};

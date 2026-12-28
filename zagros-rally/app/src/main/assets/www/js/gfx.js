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
 {k:'sunset',n:'خۆرئاوابوون',top:'#28457f',mid:'#e98a5a',hor:'#ffbf7d',fog:'#e59a72',sunC:'#ffc48c',az:.42,el:.17,sun:4.9,env:1.75,gr:0.3,fogD:.00026,night:0,wet:0,snow:0,ga:'#6b7436',gb:'#a08a45',leaf:'#6d7434',cloud:.55,cl:'#ffb08a',exp:1.4},
 {k:'day',n:'ڕۆژ',top:'#1c5fc0',mid:'#6fb2ea',hor:'#cfe6f5',fog:'#b3d3e8',sunC:'#fff1d6',az:-.9,el:.74,sun:5.1,env:.98,gr:0.62,fogD:.00017,night:0,wet:0,snow:0,ga:'#47642a',gb:'#8a8f48',leaf:'#46702c',cloud:.5,cl:'#ffffff',exp:1.12},
 {k:'night',n:'شەو',top:'#030611',mid:'#0c1830',hor:'#22304e',fog:'#131c30',sunC:'#8fb0ff',az:3.64,el:.5,sun:1.0,env:1.25,gr:0.4,fogD:.00034,night:1,wet:0,snow:0,ga:'#35502a',gb:'#5b6236',leaf:'#365b2c',cloud:.25,cl:'#2c3a5c',exp:2.1},
 {k:'rain',n:'باران',top:'#2f3b48',mid:'#5a6a77',hor:'#93a1a9',fog:'#7b8a94',sunC:'#cfdbe6',az:2.6,el:.6,sun:1.0,env:.9,gr:0.6,fogD:.0009,night:.55,wet:1,snow:0,ga:'#3c6330',gb:'#647040',leaf:'#3d6b30',cloud:1,cl:'#8b98a3',exp:1.9},
 {k:'snow',n:'بەفر',top:'#5c8fc4',mid:'#a7c6e2',hor:'#eadfe0',fog:'#cfd9e6',sunC:'#ffe6cc',az:2.5,el:.3,sun:3.4,env:1.0,gr:0.15,fogD:.0005,night:0,wet:.35,snow:1,ga:'#6d6a4c',gb:'#8e8560',leaf:'#4a6a4a',cloud:.7,cl:'#fff4f0',exp:1.0},
 /* a wet night: dark blue above, the warm light of lamps and shops on the street */{k:'wetnight',n:'شەوی باراناوی',top:'#04070f',mid:'#0d1626',hor:'#241f22',fog:'#1b1a20',sunC:'#8fa6d8',az:3.64,el:.5,sun:.45,env:.95,gr:0.45,fogD:.0014,night:1,wet:1,snow:0,ga:'#2c4627',gb:'#4d5531',leaf:'#2f5128',cloud:1,cl:'#232c40',exp:2.1}];
for(const t of THEMES){for(const k of['top','mid','hor','fog','sunC','ga','gb','leaf','cl'])t[k]=C(t[k]);t.dir=new T.Vector3(Math.sin(t.az)*Math.cos(t.el),Math.sin(t.el),-Math.cos(t.az)*Math.cos(t.el))}
/* where the sun of a spring day stands over Sirwan (35.3° north) at hour h; x east, z south */
export const sunAt=(h,o)=>{const H=(h-12)*Math.PI/12,a=.578,b=.816,c=.985,s=.17,k=Math.cos(H);return o.set(-c*Math.sin(H),a*s+b*c*k,-(b*s-a*c*k)).normalize()};
sunAt(17.7,THEMES[0].dir);sunAt(10,THEMES[1].dir);
const LOWSUN=C('#ff8d4a'),azim=d=>Math.atan2(d.x,-d.z);
/* the light of the day: noon (k 0) and golden hour (k 1) by the height of the sun; just before it sets it turns red and weak */
function daylight(m,k){const A=THEMES[1],B=THEMES[0];for(const q in A){const v=A[q];if(typeof v==='number')m[q]=lerp(v,B[q],k);else if(v.isColor)m[q]=(m[q]||new T.Color()).copy(v).lerp(B[q],q==='top'||q==='mid'?k*k*k:k)/* the blue stays longest overhead */}const l=1-smooth(.05,.15,m.dir.y);m.sunC.lerp(LOWSUN,l*.6);m.sun*=1-.45*l;m.exp*=1+.28*l;if(m.dir.y<.06){m.dir.y=.06;m.dir.normalize()}return m}

/* uniforms shared by every patched material */
export const U={/* 1: a lighter ground and street (slow or warm phone), without a new shader */uLt:{value:0},uBz:{value:0},tN:{value:NOISE},tNor:{value:NORMAL},uTime:{value:0},uNight:{value:0},uWet:{value:0},uSnow:{value:0},uGA:{value:C('#fff')},uGB:{value:C('#fff')},uLeaf:{value:C('#fff')},uTwo:{value:0},uTun:{value:0},uGreen:{value:.5},uFade:{value:1.2},
 uTop:{value:C('#000')},uMid:{value:C('#000')},uHor:{value:C('#000')},uFog:{value:C('#000')},uSunC:{value:C('#fff')},uSunD:{value:new T.Vector3(0,1,0)},uCloud:{value:.5},uCl:{value:C('#fff')},uSunS:{value:1},tRef:{value:null},uRef:{value:0},tMir:{value:null},uMir:{value:0},tSky:{value:null},uSk:{value:0},uSkR:{value:0},uLm:{value:null},uLmR:{value:new T.Vector4()},uLi:{value:new T.Vector2()}};
/* clouds taken from a photograph of the sky; every theme gives them its own colours */
export async function loadSky(){if(U.tSky.value)return;try{const b=await createImageBitmap(await(await fetch('mat/sky.webp')).blob(),{colorSpaceConversion:'none',premultiplyAlpha:'none'}),t=new T.Texture(b);t.flipY=false;t.wrapS=T.RepeatWrapping;t.minFilter=t.magFilter=T.LinearFilter;t.generateMipmaps=false;t.needsUpdate=true;U.tSky.value=t;U.uSk.value=1}catch(e){}}
/* the first directional light takes its shadow from a sharp map near the player and, past its edge, from a wide one that belongs to the second */
/* the edge of a shadow is worked out from 4 looks into its picture instead of 17 or 25 when shadow.radius is 0 (lighter picture, see reach() in main.js) */
{const k='shadowmap_pars_fragment',a=T.ShaderChunk[k],b=a.replace(/bool frustumTest = inFrustum && shadowCoord\.z <= 1\.0;\s*if \( frustumTest \) \{/,m=>m.replace('if ( frustumTest )','if(frustumTest&&shadowRadius<.5){vec2 ts=1./shadowMapSize,uv=shadowCoord.xy,f=fract(uv*shadowMapSize+.5);uv-=f*ts;shadow=mix(mix(texture2DCompare(shadowMap,uv,shadowCoord.z),texture2DCompare(shadowMap,uv+vec2(ts.x,0.),shadowCoord.z),f.x),mix(texture2DCompare(shadowMap,uv+vec2(0.,ts.y),shadowCoord.z),texture2DCompare(shadowMap,uv+ts,shadowCoord.z),f.x),f.y);}else if ( frustumTest )'));if(a===b)console.warn('shadow filter');T.ShaderChunk[k]=b}
{const k='lights_fragment_begin',a=T.ShaderChunk[k],b=a.replace(/directLight\.color \*= \( directLight\.visible && receiveShadow \) \? getShadow\( directionalShadowMap[^;]*;/,m=>`
		#if UNROLLED_LOOP_INDEX == 0 && NUM_DIR_LIGHT_SHADOWS > 1
		/* a wall that the sun only grazes would show the steps of the map */{float up=smoothstep(.2,.6,abs(inverseTransformDirection(geometryNormal,viewMatrix).y));directLight.color*=smoothstep(mix(.1,.01,up),mix(.34,.1,up),dot(geometryNormal,directLight.direction));}
		if(receiveShadow){vec3 nc=vDirectionalShadowCoord[0].xyz;vec2 ne=abs(nc.xy-.5);float nf=smoothstep(.42,.49,max(ne.x,ne.y)),sn=1.,sf=1.;
			if(nf<1.)sn=getShadow(directionalShadowMap[0],directionalLightShadow.shadowMapSize,directionalLightShadow.shadowIntensity,directionalLightShadow.shadowBias,directionalLightShadow.shadowRadius,vDirectionalShadowCoord[0]);
			if(nf>0.){DirectionalLightShadow q=directionalLightShadows[1];sf=getShadow(directionalShadowMap[1],q.shadowMapSize,q.shadowIntensity,q.shadowBias,q.shadowRadius,vDirectionalShadowCoord[1]);}
			directLight.color*=mix(sn,sf,nf);}
		#ifdef CLD
		directLight.color*=gCl;
		#endif
		#elif UNROLLED_LOOP_INDEX == 0
		${m}
		#ifdef CLD
		directLight.color*=gCl;
		#endif
		#endif`);if(a===b)console.warn('shadow chunk');T.ShaderChunk[k]=b}
/* a face seen edge-on can come out far beyond its own colours: nothing is darker than black or brighter than a lamp */
/* and a value that is no number at all (some phones keep it through min and max) must never reach the picture: the bloom would spread it over the whole screen and turn it black */
/* a value that is no number: a quiet colour in its place (that of the haze), never a black hole */const BAD=(c,f='vec3(0.)')=>`{uvec3 z_=floatBitsToUint(${c})&uvec3(0x7f800000u);if(z_.x==0x7f800000u||z_.y==0x7f800000u||z_.z==0x7f800000u)${c}=${f};}`;
T.ShaderChunk.opaque_fragment='#ifdef USE_FOG\n'+BAD('outgoingLight','fogColor')+'\n#else\n'+BAD('outgoingLight','vec3(.05)')+'\n#endif'+'\n'+T.ShaderChunk.opaque_fragment.replace('vec4( outgoingLight,','vec4( min( max( outgoingLight, vec3( 0. ) ), vec3( 40. ) ),');
/* after dark the open shops of the bazaar throw their light on everything before them: along the main road (u), on both sides of it (v), not above the canopies */
const BZL=`uniform float uBz;uniform sampler2D uLm;uniform vec4 uLmR;uniform vec2 uLi;float gBz=1.;
/* every street lamp of the town, painted into one map: how bright (its root) and how high the ground lies there */
vec3 lmp(vec3 p,float ny){vec2 q=(p.xz-uLmR.xy)*uLmR.zw;if(q.x<=0.||q.y<=0.||q.x>=1.||q.y>=1.)return vec3(0.);vec2 t=textureLod(uLm,q,0.).rg;float h=p.y-uLi.y-t.g*63.75;return vec3(1.,.82,.56)*(t.r*t.r*uLi.x*(.5+.5*max(ny,0.))*smoothstep(8.4,5.4,h));}
vec3 bz0(vec3 p,float ny){float X=p.x+310.,Z=p.z+260.,u=.4695*X+.8829*Z,v=.8829*X-.4695*Z,a=smoothstep(-158.,-140.,u)*smoothstep(254.,238.,u);if(a<=0.||v<-16.||v>52.)return vec3(0.);
 float y0=35.9+3.*smoothstep(-120.,140.,u)+.5*smoothstep(150.,260.,u)+(v>17.?.3:0.),n=(v-33.)/5.8,s=(v-2.4)/5.8,k=.55+.75*texture2D(tN,vec2(u*.0187+(v>17.?.5:0.),.37)).g;
 return vec3(1.,.79,.53)*max(exp(-n*n),exp(-s*s)*smoothstep(154.,146.,u)+exp(-s*s)*.6*smoothstep(192.,200.,u))*a*k*(.6+.4*ny)*exp(-1.2*max(0.,p.y-y0-2.9))*uBz;}
vec3 bzl(vec3 p,float ny){return bz0(p,ny)+(uLi.x>0.?lmp(p,ny):vec3(0.));}
`;
/* clouds draw slowly over the land and dim the sun, never the light of the sky */
const CLOUDS=`if(uNight<.5){float n=texture2D(tN,vWp.xz*.00085+uTime*vec2(.0052,.0021)).r*.8+texture2D(tN,vWp.xz*.0041+uTime*vec2(.0052,.0021)*3.).g*.2;gCl=1.-.52*smoothstep(.53,.68,n)*smoothstep(.0,.35,uCloud)*smoothstep(1.,.75,uCloud)*(1.-uTun);}
`;
/* haze takes the colour of the sun when one looks towards it */
{const k='fog_fragment',a=T.ShaderChunk[k],b=a.replace('gl_FragColor.rgb = mix( gl_FragColor.rgb, fogColor, fogFactor );',`
	#ifdef CLD
	{float q=max(dot(normalize(vWp-cameraPosition),uSunD),0.);gl_FragColor.rgb=mix(gl_FragColor.rgb,mix(fogColor,fogColor*.55+uSunC*.62,q*q*q*q*.55*(1.-uNight)*(1.-smoothstep(.7,1.,uCloud))),fogFactor);}
	#else
	gl_FragColor.rgb = mix( gl_FragColor.rgb, fogColor, fogFactor );
	#endif`);if(a===b)console.warn('fog chunk');T.ShaderChunk[k]=b}
/* leaves and grass: where the picture is drawn with several samples a pixel, their edges are smooth instead of cut */
export const A2C=new Set();
export function patch(m,{head='',vert='',color='',rough='',normal='',emis='',spec='',ao='',out='',vhead='',vpos='',key}){
  m.onBeforeCompile=s=>{
    Object.assign(s.uniforms,U,m.userData.u||{});
    s.vertexShader='varying vec3 vWp,vOp,vOn;\nuniform float uTime;\n'+vhead+s.vertexShader.replace('#include <begin_vertex>','#include <begin_vertex>\nvOp=position;vOn=normal;\n'+vpos)
      .replace('#include <project_vertex>','#include <project_vertex>\n{vec4 q=vec4(transformed,1.);\n#ifdef USE_INSTANCING\nq=instanceMatrix*q;\n#endif\nvWp=(modelMatrix*q).xyz;}\n'+vert);
    s.fragmentShader='#define CLD\nfloat gCl=1.;uniform float uCloud;uniform vec3 uSunC,uSunD;varying vec3 vWp,vOp,vOn;\nuniform sampler2D tN,tNor;uniform float uTime,uNight,uWet,uSnow,uTwo,uTun,uGreen,uLt;uniform vec3 uGA,uGB,uLeaf;\n'+BZL+head+'\n'+s.fragmentShader
      .replace('#include <color_fragment>','#include <color_fragment>\n'+CLOUDS+color).replace('#include <metalnessmap_fragment>','#include <metalnessmap_fragment>\n'+rough)
      .replace('#include <normal_fragment_maps>','#include <normal_fragment_maps>\n'+normal).replace('#include <emissivemap_fragment>','#include <emissivemap_fragment>\n'+emis+'\nif(uBz>0.)totalEmissiveRadiance+=gBz*diffuseColor.rgb*bzl(vWp,inverseTransformDirection(normal,viewMatrix).y);\n')
      .replace('#include <lights_physical_fragment>','#include <lights_physical_fragment>\n'+spec).replace('#include <aomap_fragment>','#include <aomap_fragment>\n'+ao).replace('#include <opaque_fragment>',out+'\n#include <opaque_fragment>');
  };
  m.customProgramCacheKey=()=>key;return m;
}

/* ── sky ── */
const SKYF=`varying vec3 vD;uniform sampler2D tN;uniform vec3 uTop,uMid,uHor,uFog,uSunC,uSunD,uCl;uniform float uCloud,uTime,uNight,uSunS,uEnv,uSk,uSkR,uWet,uSnow;uniform sampler2D tSky;
float hs(vec3 p){p=fract(p*.3183+.1);p*=17.;return fract(p.x*p.y*p.z*(p.x+p.y+p.z));}
void main(){vec3 d=normalize(vD);float y=max(d.y,0.);
 vec3 c=mix(uHor,uMid,smoothstep(0.,.22,y));c=mix(c,uTop,smoothstep(.12,.75,y));
 float sd=max(dot(d,uSunD),0.);
 c+=uSunC*(pow(sd,6.)*.16+pow(sd,48.)*.38)*uSunS;
 float st=0.;if(uNight>.8&&uEnv<.5){vec3 q=floor(d*230.);float r=hs(q);st=smoothstep(.996,1.,r)*smoothstep(.42,.05,length(fract(d*230.)-.5))*2.*(.6+.4*sin(uTime*2.+r*900.))*smoothstep(.05,.3,y);c+=st*vec3(1.4,1.5,1.8);}
 if(d.y>0.&&uSk>.5&&uEnv<.5&&uWet<.75){/* photographed clouds */vec2 q=vec2(atan(d.x,-d.z)*.1591549+uSkR+uTime*.00012,1.-asin(min(d.y,1.))*.6366198);vec3 s=texture2D(tSky,q).rgb;float e=texture2D(tN,q*vec2(46.,14.)).b-.5;
  float k=clamp(s.r+e*.34*s.r*(1.-s.r)*4.*.6,0.,1.)*clamp(.45+uCloud,0.,1.);float lit=clamp((s.g-.18)*1.32+(s.b-.5)*.42+e*.05,0.,1.25);vec3 cc=mix(uTop*.42+uMid*.22+uHor*.26,uCl*1.04,lit)+uSunC*pow(sd,10.)*.5*uSunS*(1.25-k)*lit;c=mix(c,cc,k*.97);}
 else if(d.y>0.){vec2 p=d.xz/(d.y+.12);float a=texture2D(tN,p*.055+uTime*.0012).r,b=texture2D(tN,p*.16-uTime*.001).r,e=texture2D(tN,p*.4).g;
  float f=a*.6+b*.3+e*.16;float k=smoothstep(.86-uCloud*.5,1.12-uCloud*.42,f)*smoothstep(.015,.16,d.y);
  float a2=texture2D(tN,p*.055+uTime*.0012+uSunD.xz*.02).r;float lit=clamp(.62+(a-a2)*3.2,0.,1.3);
  vec3 cc=mix(uTop*.55+uHor*.28,uCl,lit)+uSunC*pow(sd,10.)*.55*uSunS*(1.2-k);c=mix(c,cc,k*.92);}
 float disc=smoothstep(.9992,.9996,sd);if(uNight>.8)disc=smoothstep(.99965,.9998,sd)*.6;
 c+=uSunC*disc*mix(14.,3.,uEnv)*uSunS;
 c=mix(uFog,c,smoothstep(-.015,.07,d.y));
 if(uEnv>.5){float g=dot(c,vec3(.3,.5,.2));c=mix(vec3(g),c,.36)*1.25;}
 /* sunlit earth and walls throw warm light back into the shade */if(uEnv>.5&&d.y<0.){float g=dot(uFog,vec3(.3,.5,.2)),k=(1.-uNight)*(1.-uWet*.7)*(1.-uSnow);c=mix(uFog*.55,mix(uFog*.45,g*vec3(.74,.61,.45),k),smoothstep(0.,-.25,d.y));}
 gl_FragColor=vec4(c,1.);}`;
const skyMat=env=>new T.ShaderMaterial({side:T.BackSide,depthWrite:false,fog:false,toneMapped:false,uniforms:{...U,uEnv:{value:env}},vertexShader:'varying vec3 vD;void main(){vD=position;gl_Position=projectionMatrix*modelViewMatrix*vec4(position,1.);}',fragmentShader:SKYF});

/* ── what stands behind something else is not drawn ──
   three.js leaves out what lies outside the view; most of the rest (two of three things in an alley) is hidden by walls, houses and hills. The graphics chip is asked now and then whether a thing gave a single dot (occlusion query);
   if not, it is left out until the camera or the thing itself has moved, the nearer the sooner. Turning the head changes nothing about what hides what. It still casts its shadow. */
const OV=new T.Vector3();
export const OCC={use:false,cull:false,draw:false,f:0,gl:null,P:[],Q:[],cam:new T.Vector3(),hid:0,all:0,hidL:0,allL:0,
  begin(gl,cam){this.gl=gl;this.f++;this.hidL=this.hid;this.allL=this.all;this.hid=this.all=0;this.cam.setFromMatrixPosition(cam.matrixWorld);const P=this.P;let k=0;
    while(k<P.length&&gl.getQueryParameter(P[k].q,gl.QUERY_RESULT_AVAILABLE)){const e=P[k++],s=e.s;s.hid=!gl.getQueryParameter(e.q,gl.QUERY_RESULT);this.Q.push(e.q);s.p=null;s.next=this.f+5+(this.f*7+k*3)%5}
    if(k)P.splice(0,k);this.cull=this.draw=this.use},
  end(){this.cull=this.draw=false},
  see(o){let s=o._oc;if(!s){if(Array.isArray(o.material))return true;s=o._oc={hid:false,next:0,ask:false,p:null,f:0,x:1e9,y:0,z:0,ox:0,oz:0,d:0,inst:!!o.isInstancedMesh};
      const a=o.onBeforeRender,b=o.onAfterRender,C=this;o.onBeforeRender=function(...v){a.apply(this,v);if(s.ask&&C.draw&&!s.p){s.ask=false;const gl=C.gl,q=C.Q.pop()||gl.createQuery(),w=C.cam;gl.beginQuery(gl.ANY_SAMPLES_PASSED_CONSERVATIVE,q);s.p=q;s.on=true;s.f=C.f;s.x=w.x;s.y=w.y;s.z=w.z;const e=this.matrixWorld.elements;s.ox=e[12];s.oz=e[14]}};
      o.onAfterRender=function(...v){if(s.on){s.on=false;C.gl.endQuery(C.gl.ANY_SAMPLES_PASSED_CONSERVATIVE);C.P.push({q:s.p,s})}b.apply(this,v)};
      }
    this.all++;if(!s.hid){if(this.f>=s.next&&!s.p){s.ask=true;this.far(o,s)}return true}
    const w=this.cam,e=o.matrixWorld.elements,m=Math.abs(w.x-s.x)+Math.abs(w.y-s.y)+Math.abs(w.z-s.z);if(m<Math.max(.4,s.d*.02)&&Math.abs(e[12]-s.ox)+Math.abs(e[14]-s.oz)<.25&&this.f-s.f<(s.inst?6:40)){this.hid++;return false}
    if(!s.p){s.ask=true;this.far(o,s)}return true},
  /* how far its nearest side is */
  far(o,s){const b=o.boundingSphere||o.geometry.boundingSphere;if(!b){s.d=0;return}OV.copy(b.center).applyMatrix4(o.matrixWorld);s.d=Math.max(0,OV.distanceTo(this.cam)-b.radius*o.matrixWorld.getMaxScaleOnAxis())}};
{const F=T.Frustum.prototype,f0=F.intersectsObject;F.intersectsObject=function(o){return f0.call(this,o)&&(!OCC.cull||OCC.see(o))}}
/* ── renderer ── */
const BE=new T.Euler(-.045,Math.PI,0,'YXZ'),BACK=new T.Quaternion().setFromEuler(BE);
export class Gfx{
  constructor(canvas){
    const r=this.r=new T.WebGLRenderer({canvas,antialias:false,powerPreference:'high-performance',stencil:false});
    r.outputColorSpace=T.LinearSRGBColorSpace;r.toneMapping=T.NoToneMapping;r.shadowMap.enabled=true;r.shadowMap.type=T.PCFSoftShadowMap;r.info.autoReset=false;
    /* shadows: the wide far picture leaves out crates, chairs and whatever else is too small to be seen in it (Gfx.small) */
    {const M=r.shadowMap,f0=M.render.bind(M),A=[null];M.render=(L,sc,cam)=>{OCC.cull=false;if(!M.autoUpdate&&!M.needsUpdate)return;const f=this.far,k=L.indexOf(f);/* a phone that is slow draws the shadows in every other frame while nothing moves fast */if(this.lean&&(this.calm||this.slow)&&k>=0&&!f.shadow.needsUpdate&&this.sun.shadow.map&&(this.weak?(this.sn=((this.sn|0)+1)%3):(this.sn=!this.sn)))return;if(k<0||!f.shadow.needsUpdate&&!f.shadow.autoUpdate)return this.slim(f0,L,sc,cam,.6,this.lean);f.shadow.needsUpdate=false;const n=L.filter(l=>l!==f);if(n.length)this.slim(f0,n,sc,cam,.6,this.lean);if(!f.castShadow)return;/* the one before stays until this is drawn */f.shadow.needsUpdate=true;M.needsUpdate=true;A[0]=f;this.slim(f0,A,sc,cam,this.lean?2.4:1.3,true);M.needsUpdate=false}}
    this.scene=new T.Scene();this.scene.fog=new T.FogExp2(0xffffff,.001);
    this.cam=new T.PerspectiveCamera(62,1,.35,24000);
    this.sky=new T.Mesh(new T.SphereGeometry(9000,48,24),skyMat(0));this.sky.frustumCulled=false;this.sky.renderOrder=-10;this.scene.add(this.sky);
    const l=this.sun=new T.DirectionalLight(0xffffff,3);l.castShadow=true;l.shadow.bias=-.0004;l.shadow.normalBias=.05;const s=l.shadow.camera;s.left=-52;s.right=52;s.top=52;s.bottom=-52;s.near=10;s.far=620;this.scene.add(l,l.target);
    const f=this.far=new T.DirectionalLight(0xffffff,0);f.castShadow=true;f.visible=false;f.shadow.bias=-.0012;f.shadow.normalBias=.35;f.shadow.autoUpdate=false;f.shadow.camera.near=10;f.shadow.camera.far=900;this.scene.add(f,f.target);this.fp=new T.Vector4(1e9,0,0,0);this.fd=new T.Vector3();
    const cr=this.cr=new T.WebGLCubeRenderTarget(192,{type:T.HalfFloatType,generateMipmaps:false});this.cc=new T.CubeCamera(.4,24000,cr);this.cc.coordinateSystem=T.WebGLCoordinateSystem;this.cc.updateCoordinateSystem();this.cf=0;this.cr0=new T.WebGLCubeRenderTarget(4,{type:T.HalfFloatType,generateMipmaps:false});U.tRef.value=cr.texture;
    const h=this.spot=new T.SpotLight(0xfff0d8,0,150,.5,.65,1.1);this.scene.add(h,h.target);
    this.scene.environmentIntensity=1;
    /* one environment map per theme, made up front so that a change never stutters */
    const pm=new T.PMREMGenerator(r),es=new T.Scene();es.add(new T.Mesh(new T.SphereGeometry(100,48,24),skyMat(1)));
    this.envs=THEMES.map(t=>{if(t.k==='wetnight')return null;this.setU(t);return pm.fromScene(es,0,.1,1000).texture});
    /* and three between noon and golden hour; turned with the sun */this.envA=THEMES.map(t=>azim(t.dir));/* a wet night borrows the light of the clear one: no more memory */this.envs[5]=this.envs[2];this.envA[5]=this.envA[2];this.dayE=[.25,.5,.75].map(k=>{const m={dir:sunAt(12+5.7*(.55+.45*k),new T.Vector3())};this.setU(daylight(m,k));return[pm.fromScene(es,0,.1,1000).texture,azim(m.dir)]});this.dayE.unshift([this.envs[1],this.envA[1]]);this.dayE.push([this.envs[0],this.envA[0]]);this.hr=null;this.lk={dir:new T.Vector3(),k:'day',n:''};
    this.q=1;this.scale=1;this.post();if(window.IOS_)this.envSee();this.theme(0);
  }
  /* iPhone: some graphics drivers leave the light of the sky (environment maps) black. Three grey plates, to the side, up and down, tell; then a light from above and below takes its place */
  envSee(){const r=this.r,sc=new T.Scene(),t=new T.WebGLRenderTarget(4,4),c=new T.PerspectiveCamera(40,1,.1,10),m=new T.MeshStandardMaterial({color:0xffffff,roughness:.9}),q=new T.Mesh(new T.PlaneGeometry(9,9),m),a=new Uint8Array(4),V=[];sc.environment=this.envs[1];sc.add(q);
    for(const d of[[1,0,0],[0,0,1],[0,1,.01],[0,-1,.01]]){q.lookAt(...d);q.updateMatrixWorld();c.position.set(...d);c.lookAt(0,0,0);c.updateMatrixWorld();r.setRenderTarget(t);r.render(sc,c);r.readRenderTargetPixels(t,1,1,1,1,a);V.push([...a].slice(0,3))}
    r.setRenderTarget(null);t.dispose();m.dispose();q.geometry.dispose();this.seen=V;if(Math.min(...V.map(v=>v[0]+v[1]+v[2]))<60)this.hemi(true)}
  hemi(on){if(on&&!this.hl){this.hl=new T.HemisphereLight(0xffffff,0xffffff,0);this.scene.add(this.hl)}if(this.hl){this.hl.visible=on;this.scene.environmentIntensity=on?0:1}}
  /* the same colours as the lower part of SKYF for the environment */
  hemiUp(){const h=this.hl;if(!h||!h.visible)return;const a=U.uTop.value,b=U.uMid.value,c=U.uHor.value,f=U.uFog.value,g=(o,x,y,z)=>{const l=x*.3+y*.5+z*.2;o.setRGB(lerp(l,x,.36)*1.25,lerp(l,y,.36)*1.25,lerp(l,z,.36)*1.25)};g(h.color,a.r*.35+b.r*.35+c.r*.3,a.g*.35+b.g*.35+c.g*.3,a.b*.35+b.b*.35+c.b*.3);const l=(f.r*.3+f.g*.5+f.b*.2)*.8;h.groundColor.setRGB(l*.74,l*.66,l*.56);h.intensity=Math.PI}
  setU(t){U.uTop.value.copy(t.top);U.uMid.value.copy(t.mid);U.uHor.value.copy(t.hor);U.uFog.value.copy(t.fog);U.uSunC.value.copy(t.sunC);U.uSunD.value.copy(t.dir);U.uSkR.value=.5949-Math.atan2(t.dir.x,-t.dir.z)*.1591549;U.uCloud.value=t.cloud;U.uCl.value.copy(t.cl);U.uNight.value=t.night;U.uSunS.value=t.night>.8?.25:t.wet>.5?.12:1;U.uWet.value=t.wet;U.uSnow.value=t.snow;U.uGreen.value=t.gr;U.uGA.value.copy(t.ga);U.uGB.value.copy(t.gb);U.uLeaf.value.copy(t.leaf)}
  /* theme i as it looks now: with an hour set (hr) the dry day follows the sun */
  src(i){if(this.hr===null||i>1)return THEMES[i];const m=this.lk;sunAt(this.hr,m.dir);const k=m.gold=1-smooth(.16,.42,m.dir.y);return daylight(m,k)}
  env(i,d){const e=this.hr===null||i>1?[this.envs[i],this.envA[i]]:this.dayE[Math.round(this.lk.gold*4)];this.scene.environment=e[0];this.scene.environmentRotation.y=e[1]-azim(d)}
  theme(i){const t=this.t=this.src(i);this.ti=i;this.setU(t);this.env(i,t.dir);this.scene.fog.color.copy(t.fog);this.scene.fog.density=t.fogD;this.sun.color.copy(t.sunC);this.sun.intensity=t.sun;this.spot.intensity=t.night>.8?260:t.night>.3?90:0;this.cu.uExp.value=t.exp}
  /* t in 0…1 between two themes; the reflections swap half-way */
  blend(a,b,t){const A=this.src(a),B=this.src(b),m=this._m||(this._m={dir:new T.Vector3()});for(const k in A){const v=A[k];if(typeof v==='number')m[k]=lerp(v,B[k],t);else if(v.isColor)m[k]=(m[k]||new T.Color()).copy(v).lerp(B[k],t)}m.dir.copy(A.dir).lerp(B.dir,t);m.dir.y=Math.max(m.dir.y,.12);m.dir.normalize();/* sun and moon change places behind the twilight */m.sun*=1-.85*4*t*(1-t)*smooth(.7,0,A.dir.dot(B.dir));m.k=B.k;m.n=B.n;this.t=m;this.ti=b;this.setU(m);this.env(t<.5?a:b,m.dir);this.scene.fog.color.copy(m.fog);this.scene.fog.density=m.fogD;this.sun.color.copy(m.sunC);this.sun.intensity=m.sun;m.dip=1-.35*Math.sin(Math.PI*t)}
  post(){
    const q=new T.PlaneGeometry(2,2),v='varying vec2 v;void main(){v=uv;gl_Position=vec4(position.xy,0.,1.);}',mk=(u,f)=>new T.ShaderMaterial({uniforms:u,vertexShader:v,fragmentShader:'varying vec2 v;\n'+f,depthTest:false,depthWrite:false,toneMapped:false});
    this.oc=new T.OrthographicCamera(-1,1,1,-1,0,1);this.quad=new T.Mesh(q);this.quad.frustumCulled=false;this.qs=new T.Scene();this.qs.add(this.quad);
    this.mB=mk({t:{value:null},p:{value:new T.Vector2()}},`uniform sampler2D t;uniform vec2 p;void main(){vec3 c=vec3(0.);float w=0.;/* a single bright point counts for little */for(int x=-1;x<=1;x+=2)for(int y=-1;y<=1;y+=2){vec3 q=texture2D(t,v+vec2(x,y)*p).rgb;${BAD('q')}q=min(max(q,vec3(0.)),vec3(12.));float k=1./(1.+max(q.r,max(q.g,q.b)));c+=q*k;w+=k;}c/=w;float l=max(c.r,max(c.g,c.b));gl_FragColor=vec4(c*smoothstep(.95,2.2,l),1.);}`);
    this.mG=mk({t:{value:null},d:{value:new T.Vector2()}},`uniform sampler2D t;uniform vec2 d;void main(){vec3 c=texture2D(t,v).rgb*.227;c+=(texture2D(t,v+d*1.385).rgb+texture2D(t,v-d*1.385).rgb)*.316;c+=(texture2D(t,v+d*3.231).rgb+texture2D(t,v-d*3.231).rgb)*.0703;gl_FragColor=vec4(c,1.);}`);
    this.cu={t:{value:null},b1:{value:null},b2:{value:null},uExp:{value:1},uBlur:{value:0},uBloom:{value:1},uFlash:{value:0},uSat:{value:1.08},uTime:U.uTime,uAsp:{value:1},uWarm:{value:0},ao:{value:null},sh:{value:null},uAO:{value:0},uSh:{value:0},uSharp:{value:0},rf:{value:null},uRf:{value:0},uPx:{value:new T.Vector2()},uSunC:U.uSunC,uFogK:{value:0}};
    /* FXAA on the finished picture: smooths what multisampling cannot (cables, leaves, glints) */
    this.mF=mk({t:{value:null},p:{value:new T.Vector2()}},`uniform sampler2D t;uniform vec2 p;float L(vec3 c){return dot(c,vec3(.299,.587,.114));}
void main(){vec3 m=texture2D(t,v).rgb;float M=L(m),a=L(texture2D(t,v+vec2(-.5,-.5)*p).rgb),b=L(texture2D(t,v+vec2(.5,-.5)*p).rgb),c=L(texture2D(t,v+vec2(-.5,.5)*p).rgb),e=L(texture2D(t,v+vec2(.5,.5)*p).rgb),lo=min(M,min(min(a,b),min(c,e))),hi=max(M,max(max(a,b),max(c,e)));
 if(hi-lo<max(.045,hi*.11)){gl_FragColor=vec4(m,1.);return;}
 vec2 d=vec2((c+e)-(a+b),(a+c)-(b+e));float k=1./(min(abs(d.x),abs(d.y))+max((a+b+c+e)*.03125,.0078));d=clamp(d*k,-6.,6.)*p;
 vec3 q=.5*(texture2D(t,v+d*(-1./6.)).rgb+texture2D(t,v+d*(1./6.)).rgb),w=q*.5+.25*(texture2D(t,v-d*.5).rgb+texture2D(t,v+d*.5).rgb);float l=L(w);gl_FragColor=vec4(l<lo||l>hi?q:w,1.);}`);
    /* contact shadows from the depth picture, at half size */
    this.mA=mk({d:{value:null},p:{value:new T.Vector2()},k:{value:new T.Vector4()}},`uniform sampler2D d;uniform vec2 p;uniform vec4 k;
float lz(vec2 u){float z=texture2D(d,u).r;return k.z*k.w/(k.w-z*(k.w-k.z));}/* always the middle of a pixel, or slanted walls get stripes */vec3 P(vec2 u){u=(floor(u/p)+.5)*p;float z=lz(u);return vec3((u*2.-1.)*k.xy*z,-z);}
void main(){vec2 m0=(floor(v/p+.25)+.5)*p;vec3 c=P(m0);float z=-c.z;if(z>320.){gl_FragColor=vec4(1.,z,0.,1.);return;}
 vec3 l=c-P(m0-vec2(p.x,0.)),r=P(m0+vec2(p.x,0.))-c,b=c-P(m0-vec2(0.,p.y)),t=P(m0+vec2(0.,p.y))-c;vec3 n=normalize(cross(abs(l.z)<abs(r.z)?l:r,abs(b.z)<abs(t.z)?b:t));
 float R=min(.8+z*.03,4.5),s=min(R/(z*k.y)*.5,.16),g=fract(52.9829189*fract(dot(gl_FragCoord.xy,vec2(.06711056,.00583715))))*6.2832,o=0.;
 for(int i=0;i<12;i++){float f=(float(i)+.5)/12.,a=g+float(i)*2.3999;vec2 u=m0+vec2(cos(a)*k.y/k.x,sin(a))*s*f;vec3 w=P(u)-c;float q=dot(w,w);o+=max(0.,dot(w,n)-.015-z*.0022)/(q+.02*R)*smoothstep(R*R*1.4,0.,q)*(.4+f)*R;}
 o=1.-min(o*.115,.85);gl_FragColor=vec4(mix(o,1.,smoothstep(170.,320.,z)),z,0.,1.);}`);
    this.mAB=mk({t:{value:null},p:{value:new T.Vector2()}},`uniform sampler2D t;uniform vec2 p;void main(){float z=texture2D(t,v).g,s=0.,w=0.;for(int x=-2;x<2;x++)for(int y=-2;y<2;y++){vec2 q=texture2D(t,v+(vec2(x,y)+.5)*p).rg;float k=max(.02,1.-abs(q.g-z)/(.25+z*.03));s+=q.r*k;w+=k;}gl_FragColor=vec4(s/w,z,0.,1.);}`);
    /* light shafts: how much open sky lies between a pixel and the sun */
    this.mS=mk({d:{value:null},s:{value:new T.Vector2()},a:{value:1}},`uniform sampler2D d;uniform vec2 s;uniform float a;void main(){vec2 q=(s-v)*.85/20.,u=v+q*fract(sin(dot(v,vec2(12.9,78.2)))*43758.5);float o=0.;for(int i=0;i<20;i++){vec2 e=(u-s)*vec2(a,1.);o+=step(.99999,texture2D(d,clamp(u,0.,1.)).r)*exp(-dot(e,e)*9.);u+=q;}gl_FragColor=vec4(vec3(o/20.),1.);}`);
    /* what a wet street mirrors: from every wet level dot a ray goes on over the depth picture until it meets something that is on the screen; half size, only with rain (Gfx.wetOn) */
    this.mR=mk({d:{value:null},t:{value:null},tN:U.tN,uTime:U.uTime,p:{value:new T.Vector2()},k:{value:new T.Vector4()},V:{value:new T.Matrix4()},W:{value:new T.Matrix4()}},`uniform sampler2D d,t,tN;uniform vec2 p;uniform vec4 k;uniform mat4 V,W;uniform float uTime;
float lz(vec2 u){float z=texture2D(d,u).r;return k.z*k.w/(k.w-z*(k.w-k.z));}vec3 P(vec2 u){u=(floor(u/p)+.5)*p;float z=lz(u);return vec3((u*2.-1.)*k.xy*z,-z);}
void main(){gl_FragColor=vec4(0.);vec2 m=(floor(v/p+.25)+.5)*p;vec3 c=P(m);float z=-c.z;if(z>150.)return;
 vec3 l=c-P(m-vec2(p.x,0.)),r=P(m+vec2(p.x,0.))-c,b=c-P(m-vec2(0.,p.y)),e=P(m+vec2(0.,p.y))-c,n=normalize(cross(abs(l.z)<abs(r.z)?l:r,abs(b.z)<abs(e.z)?b:e)),N=mat3(W)*n;
 float up=smoothstep(.93,.985,N.y);if(up<=0.)return;vec3 w=(W*vec4(c,1.)).xyz;
 float a=texture2D(tN,w.xz*.031).r,g=texture2D(tN,w.xz*.21).g,pud=smoothstep(.4,.62,a*.7+g*.4),h=.55+.45*pud;
 vec2 q=(texture2D(tN,w.xz*.9+uTime*.35).rg-texture2D(tN,w.zx*1.3-uTime*.27).gr)*mix(.05,.014,pud)*smoothstep(60.,8.,z);
 vec3 U=normalize(mat3(V)*normalize(vec3(q.x,1.,q.y))),i=normalize(c),R=reflect(i,U);float F=.13+.87*pow(1.-clamp(-dot(i,U),0.,1.),3.);if(F*h*up<.02||R.z>.2)return;
 float j=fract(52.9829189*fract(dot(gl_FragCoord.xy,vec2(.06711056,.00583715)))),s=.25+z*.012,o=s*j+.05;vec3 A=c+R*o;vec2 u=v;float hit=0.;
 for(int x=0;x<20;x++){vec3 B=c+R*o;if(B.z>-k.z)return;u=B.xy/(-B.z*k.xy)*.5+.5;if(u.x<0.||u.x>1.||u.y<0.||u.y>1.)return;float D=-B.z-lz(u);if(D>0.&&D<s*1.8+.5){vec3 H=B;for(int y=0;y<4;y++){vec3 M=(A+H)*.5;vec2 f=M.xy/(-M.z*k.xy)*.5+.5;if(-M.z-lz(f)>0.)H=M;else A=M;}u=H.xy/(-H.z*k.xy)*.5+.5;hit=1.;break;}A=B;s*=1.24;o+=s;}
 if(hit<.5)return;vec3 C=texture2D(t,u).rgb;${BAD('C')}C=min(max(C,vec3(0.)),vec3(9.));vec2 f=smoothstep(vec2(0.),vec2(.09),u)*smoothstep(vec2(0.),vec2(.09),1.-u);float K=F*h*up*f.x*f.y*smoothstep(150.,90.,z);gl_FragColor=vec4(C*K,K);}`);
    /* drawn out downwards, as light on water is */
    this.mRB=mk({t:{value:null},p:{value:new T.Vector2()}},`uniform sampler2D t;uniform vec2 p;void main(){vec4 c=vec4(0.);float w=0.;for(int i=-4;i<=4;i++){float f=float(i),g=exp(-f*f*.12);for(int j=0;j<2;j++){vec4 q=texture2D(t,v+vec2((float(j)-.5)*1.5,f*2.4+float(j))*p);${BAD('q.rgb')}c+=q*g;w+=g;}}gl_FragColor=c/w;}`);
    this.mC=mk(this.cu,`uniform sampler2D t,b1,b2,ao,sh;uniform sampler2D rf;uniform float uAO,uSh,uSharp,uRf;uniform vec2 uPx;uniform vec3 uSunC;uniform float uExp,uBlur,uBloom,uFlash,uSat,uTime,uAsp;
vec3 aces(vec3 x){const mat3 a=mat3(.59719,.076,.0284,.35458,.90834,.13383,.04823,.01566,.83777),b=mat3(1.60475,-.10208,-.00327,-.53108,1.10813,-.07276,-.07367,-.00605,1.07602);x=a*x;x=(x*(x+.0245786)-.000090537)/(x*(.983729*x+.4329510)+.238081);return clamp(b*x,0.,1.);}
/* a dot that is no number is left out and what stands beside it takes its place: in the blur of high speed a single one would else grow into a black patch */
vec4 S(vec2 u){vec3 q=texture2D(t,u).rgb;uvec3 z=floatBitsToUint(q)&uvec3(0x7f800000u);return z.x==0x7f800000u||z.y==0x7f800000u||z.z==0x7f800000u?vec4(0.):vec4(q,1.);}
void main(){vec2 d=v-vec2(.5,.52);float r=length(d*vec2(1.,.8));vec3 c;vec4 m=S(v);if(m.a<.5)for(int i=1;i<5&&m.a<.5;i++){vec2 e=uPx*float(i*i);m=S(v+vec2(e.x,0.))+S(v-vec2(e.x,0.))+S(v+vec2(0.,e.y))+S(v-vec2(0.,e.y));m/=max(m.a,1.);}
 if(uBlur>.01){vec4 q=m;float w=smoothstep(.12,.62,r)*uBlur*.085;for(int i=1;i<7;i++)q+=S(v-d*w*float(i)/6.*2.);c=q.rgb/max(q.a,1.);}
 else c=m.rgb;
 if(uSharp>0.){vec4 a_=S(v+vec2(uPx.x,0.)),b_=S(v-vec2(uPx.x,0.)),e_=S(v+vec2(0.,uPx.y)),f_=S(v-vec2(0.,uPx.y));vec3 a=a_.a>0.?a_.rgb:c,b=b_.a>0.?b_.rgb:c,e=e_.a>0.?e_.rgb:c,f=f_.a>0.?f_.rgb:c;vec3 lo=min(c,min(min(a,b),min(e,f))),hi=max(c,max(max(a,b),max(e,f)));c=clamp(c+(c-(a+b+e+f)*.25)*uSharp,lo,hi);}
 if(uAO>0.){vec3 o=texture2D(ao,v).rrr;${BAD('o')}if(o.x>0.)c*=mix(1.,o.x,uAO);}
 if(uRf>0.){vec4 o=texture2D(rf,v);${BAD('o.rgb')}c=c*(1.-.5*clamp(o.a,0.,1.))+max(o.rgb,vec3(0.))*uRf;}
 if(uSh>0.){vec3 o=texture2D(sh,v).rrr;${BAD('o')}c+=uSunC*o*uSh;}
 vec3 bl=(texture2D(b1,v).rgb*.55+texture2D(b2,v).rgb*.6)*uBloom;${BAD('bl')}${BAD('c')}c=max(c,vec3(0.))+max(bl,vec3(0.));
 c*=uExp*(1.-smoothstep(.34,.9,r)*.34);c=aces(c*1.35);
 float l=dot(c,vec3(.2126,.7152,.0722));c=max(mix(vec3(l),c,uSat),0.);c=mix(c,c*c*(3.-2.*c),.12);/* cool shadows, warm light */c*=mix(vec3(1.0,1.,.99),vec3(1.018,1.,.972),smoothstep(.05,.62,l));
 c=mix(c,vec3(1.),uFlash);
 c=mix(c*12.92,1.055*pow(c,vec3(1./2.4))-.055,step(.0031308,c));
 c+=(fract(sin(dot(v+fract(uTime),vec2(12.9898,78.233)))*43758.5453)-.5)*.012;gl_FragColor=vec4(c,1.);}`);
  }
  /* wide shadow map: drawn again only after some travel, or when the sun has moved */
  farShadow(x,y,z,dir,t,v=0){const f=this.far;if(!f.visible)return;const p=this.fp,s=f.shadow;if(Math.hypot(p.x-x,p.z-z)<18+Math.min(42,Math.max(0,v-14)*1.1)&&t-p.w<6&&t>=p.w&&this.fd.dot(dir)>.9997)return;p.set(x,y,z,t);this.fd.copy(dir);f.target.position.set(x,y,z);f.position.copy(f.target.position).addScaledVector(dir,450);s.needsUpdate=true}
  /* what the car paint mirrors: one side of a small cube each frame */
  /* what the mirrors show: one wide picture to the back, taken from the tail of the car */
  rear(car,hl,h,tip,...hide){const r=this.r;BACK.setFromEuler(BE.set(tip,Math.PI,0));if(!this.mt){this.mt=new T.WebGLRenderTarget(512,160,{type:T.HalfFloatType,samples:2});this.mi=new T.PerspectiveCamera(20,3.2,.25,6000)}const c=this.mi,on=hide.map(h=>h&&h.visible);c.position.set(0,h,hl+.12).applyQuaternion(car.quaternion).add(car.position);c.quaternion.copy(car.quaternion).multiply(BACK);c.updateMatrixWorld();U.uMir.value=0;U.tMir.value=null;car.visible=false;for(const h of hide)if(h)h.visible=false;const a=r.shadowMap.autoUpdate;r.shadowMap.autoUpdate=false;this.sky.position.copy(c.position);r.setRenderTarget(this.mt);r.render(this.scene,c);r.shadowMap.autoUpdate=a;car.visible=true;hide.forEach((h,k)=>{if(h)h.visible=on[k]});U.tMir.value=this.mt.texture;U.uMir.value=1}
  reflect(car,...hide){const r=this.r,c=this.cc,on=hide.map(h=>h&&h.visible),i=this.cf%6;c.position.copy(car.position);c.position.y+=.9;c.updateMatrixWorld();/* a picture cannot be read while it is drawn */U.tRef.value=this.cr0.texture;car.visible=false;for(const h of hide)if(h)h.visible=false;const a=r.shadowMap.autoUpdate;r.shadowMap.autoUpdate=false;this.sky.position.copy(c.position);r.setRenderTarget(this.cr,i);r.render(this.scene,c.children[i]);r.shadowMap.autoUpdate=a;U.tRef.value=this.cr.texture;car.visible=true;hide.forEach((h,k)=>{if(h)h.visible=on[k]});if(++this.cf>=6)U.uRef.value=1}
  size(w,h,dpr){
    this.w=w;this.h=h;this.dpr=dpr;const r=this.r;r.setPixelRatio(1);
    const W=Math.max(2,Math.round(w*dpr*this.scale)),H=Math.max(2,Math.round(h*dpr*this.scale));/* the canvas keeps its size, only the picture before it gets fewer dots */const X=Math.max(2,Math.round(w*dpr)),Y=Math.max(2,Math.round(h*dpr)),cv=r.domElement;if(cv.width!==X||cv.height!==Y)r.setSize(X,Y,false);this.cam.aspect=w/h;this.cam.updateProjectionMatrix();this.cu.uAsp.value=w/h;
    for(const k of['rt','a1','a2','c1','c2','o1','o2','s1','f1','r1','r2'])if(this[k]){this[k].dispose();this[k].depthTexture&&this[k].depthTexture.dispose();this[k]=null}
    const o={type:T.HalfFloatType,depthBuffer:false};this.rt=new T.WebGLRenderTarget(W,H,{type:T.HalfFloatType,samples:this.ease>5?0:this.lean&&this.q>2?2:[0,2,2,4][this.q]});const hq=this.hq=this.q>1;if(hq){const dt=this.rt.depthTexture=new T.DepthTexture(W,H,T.UnsignedIntType);dt.minFilter=dt.magFilter=T.NearestFilter;const u=[W>>1||1,H>>1||1],n={type:T.HalfFloatType,depthBuffer:false};this.o1=new T.WebGLRenderTarget(...u,{...n,minFilter:T.NearestFilter,magFilter:T.NearestFilter});this.o2=new T.WebGLRenderTarget(...u,n);this.s1=new T.WebGLRenderTarget(W>>2||1,H>>2||1,n)}this.cu.uPx.value.set(1/W,1/H);this.cu.uSharp.value=[.25,.35,.45,.5][this.q];
    if(this.rt.samples<4||this.scale<1)this.f1=new T.WebGLRenderTarget(W,H,{depthBuffer:false});
    const a=[W>>2||1,H>>2||1],b=[W>>4||1,H>>4||1];this.a1=new T.WebGLRenderTarget(...a,o);this.a2=new T.WebGLRenderTarget(...a,o);this.c1=new T.WebGLRenderTarget(...b,o);this.c2=new T.WebGLRenderTarget(...b,o);
  }
  quality(q){this.q=q;const s=[1024,1536,2048,this.ease>0?2048:3072][q],m=this.sun.shadow,f=this.far,fs=f.shadow;f.visible=q>1;this.fp.x=1e9;{const b=q>2?230:150,e=fs.camera,z=q>2?2048:1024;e.left=-b;e.right=b;e.top=b;e.bottom=-b;e.updateProjectionMatrix();if(fs.mapSize.x!==z){fs.mapSize.set(z,z);if(fs.map){fs.map.dispose();fs.map=null}}}if(m.mapSize.x!==s){m.mapSize.set(s,s);if(m.map){m.map.dispose();m.map=null}}this.cu.uBloom.value=1;if(this.w)this.size(this.w,this.h,this.dpr)}
  /* the brightest spot of three lines through the finished picture, 0…255: right after render() only */
  bright(){const gl=this.r.getContext(),W=gl.drawingBufferWidth,H=gl.drawingBufferHeight,n=W*4,a=this._br&&this._br.length===n?this._br:(this._br=new Uint8Array(n));let b=0;this.r.setRenderTarget(null);for(const q of[.3,.55,.85]){gl.readPixels(0,H*q|0,W,1,gl.RGBA,gl.UNSIGNED_BYTE,a);for(let i=0;i<n;i+=4)b=Math.max(b,Math.min(255,(a[i]+a[i+1]+a[i+2])/3))}return b}
  /* the same without making anybody wait: asked for in one frame, read some frames later when the graphics chip has got that far. null: not there yet */
  brightAsk(){const gl=this.r.getContext(),W=gl.drawingBufferWidth,H=gl.drawingBufferHeight,n=W*4;this.r.setRenderTarget(null);if(!this.pb)this.pb=gl.createBuffer();gl.bindBuffer(gl.PIXEL_PACK_BUFFER,this.pb);gl.bufferData(gl.PIXEL_PACK_BUFFER,n*3,gl.STREAM_READ);[.3,.55,.85].forEach((q,i)=>gl.readPixels(0,H*q|0,W,1,gl.RGBA,gl.UNSIGNED_BYTE,i*n));gl.bindBuffer(gl.PIXEL_PACK_BUFFER,null);if(this.pf)gl.deleteSync(this.pf);this.pf=gl.fenceSync(gl.SYNC_GPU_COMMANDS_COMPLETE,0);this.pn=n*3}
  brightGet(){const gl=this.r.getContext(),f=this.pf;if(!f)return 255;const s=gl.clientWaitSync(f,0,0);if(s===gl.TIMEOUT_EXPIRED)return null;gl.deleteSync(f);this.pf=null;if(s===gl.WAIT_FAILED)return 255;const n=this.pn,a=this._br&&this._br.length===n?this._br:(this._br=new Uint8Array(n));gl.bindBuffer(gl.PIXEL_PACK_BUFFER,this.pb);gl.getBufferSubData(gl.PIXEL_PACK_BUFFER,0,a);gl.bindBuffer(gl.PIXEL_PACK_BUFFER,null);let b=0,k=0;for(let i=0;i<n;i+=4){const l=(a[i]+a[i+1]+a[i+2])/3;if(l<9)k++;b=Math.max(b,l)}/* how much of it is black */this.dark=k*4/n;return b}
  /* what stood in each step of a black picture, for the log */
  probe(){const o={},px=(k,t)=>{if(!t)return;try{const a=new Uint16Array(4);this.r.readRenderTargetPixels(t,t.width>>1,t.height>>1,1,1,a);o[k]=[...a].map(v=>v.toString(16)).join('.')}catch(e){o[k]='?'}};for(const k of['rt','a1','c1','o2','s1'])px(k,this[k]);for(const k in this.cu){const v=this.cu[k].value;if(typeof v==='number')o[k]=+v.toFixed(3)}const c=this.cam;o.cam=[...c.position.toArray(),c.fov,c.near].map(v=>+v.toFixed(1)).join(' ');o.q=c.quaternion.toArray().map(v=>+v.toFixed(2)).join(' ');return JSON.stringify(o)}
  /* draws shadows without the instanced things whose shape is smaller than R metres */
  slim(f,L,sc,cam,R,on){if(!on)return f(L,sc,cam);const H=this._h||(this._h=[]);H.length=0;sc.traverseVisible(o=>{if(o.isInstancedMesh&&o.castShadow&&o.count){const g=o.geometry;if(!g.boundingSphere)g.computeBoundingSphere();if(g.boundingSphere.radius<R){o.castShadow=false;H.push(o)}}});f(L,sc,cam);for(const o of H)o.castShadow=true}
  pass(m,to){this.quad.material=m;this.r.setRenderTarget(to);this.r.render(this.qs,this.oc)}
  render(){
    {/* never switched off again: that meant new shaders and a picture that stood still for a third of a second */const on=this.a2c=this.a2c||this.rt.samples>1;for(const m of A2C)if(m.alphaToCoverage!==on){m.alphaToCoverage=on;m.needsUpdate=true}}
    const r=this.r;r.info.reset();if(this.hl)this.hemiUp();this.sky.position.copy(this.cam.position);
    OCC.use=this.occ;OCC.begin(r.getContext(),this.cam);r.setRenderTarget(this.rt);r.render(this.scene,this.cam);OCC.end();
    const sh=r.shadowMap.enabled;r.shadowMap.autoUpdate=false;
    this.mB.uniforms.t.value=this.rt.texture;this.mB.uniforms.p.value.set(1/this.rt.width,1/this.rt.height);this.pass(this.mB,this.a1);
    const g=(s,d,x,y)=>{this.mG.uniforms.t.value=s.texture;this.mG.uniforms.d.value.set(x/d.width,y/d.height);this.pass(this.mG,d)};
    g(this.a1,this.a2,1,0);g(this.a2,this.a1,0,1);g(this.a1,this.c1,.5,.5);g(this.c1,this.c2,1.4,0);g(this.c2,this.c1,0,1.4);g(this.c1,this.c2,2.4,0);g(this.c2,this.c1,0,2.4);
    if(this.hq){const d=this.rt.depthTexture,c=this.cam,th=Math.tan(c.fov*Math.PI/360)/c.zoom,A=this.mA.uniforms,S=this.mS.uniforms;A.d.value=S.d.value=d;A.p.value.set(1/this.rt.width,1/this.rt.height);A.k.value.set(th*c.aspect,th,c.near,c.far);this.pass(this.mA,this.o1);this.mAB.uniforms.t.value=this.o1.texture;this.mAB.uniforms.p.value.set(1/this.o1.width,1/this.o1.height);this.pass(this.mAB,this.o2);this.cu.ao.value=this.o2.texture;this.cu.uAO.value=.92;
      const v=this._v||(this._v=new T.Vector3());v.copy(U.uSunD.value).multiplyScalar(5000).add(c.position).project(c);const e=Math.max(Math.abs(v.x),Math.abs(v.y)),k=v.z<1?(1-smooth(1,1.6,e))*U.uSunS.value:0;this.cu.uSh.value=k*(U.uNight.value>.5?.1:.42);if(k>.01){S.s.value.set(v.x*.5+.5,v.y*.5+.5);S.a.value=c.aspect;this.pass(this.mS,this.s1);this.cu.sh.value=this.s1.texture}else this.cu.uSh.value=0;
      /* the wet street: only where there is power to spare */const on=this.wetOn&&!this.lean&&U.uWet.value>.5&&U.uSnow.value<.3;this.cu.uRf.value=on?smooth(.5,.95,U.uWet.value)*(1+.6*U.uNight.value):0;if(on){if(!this.r1){const n={type:T.HalfFloatType,depthBuffer:false};this.r1=new T.WebGLRenderTarget(this.o1.width,this.o1.height,n);this.r2=new T.WebGLRenderTarget(this.o1.width,this.o1.height,n)}const R=this.mR.uniforms;R.d.value=d;R.t.value=this.rt.texture;R.p.value.copy(A.p.value);R.k.value.copy(A.k.value);R.V.value.copy(c.matrixWorldInverse);R.W.value.copy(c.matrixWorld);this.pass(this.mR,this.r1);this.mRB.uniforms.t.value=this.r1.texture;this.mRB.uniforms.p.value.set(1/this.r1.width,1/this.r1.height);this.pass(this.mRB,this.r2);this.cu.rf.value=this.r2.texture}}else{this.cu.uAO.value=this.cu.uSh.value=this.cu.uRf.value=0}
    this.cu.t.value=this.rt.texture;this.cu.b1.value=this.a1.texture;this.cu.b2.value=this.c1.texture;if(this.f1){this.pass(this.mC,this.f1);this.mF.uniforms.t.value=this.f1.texture;this.mF.uniforms.p.value.copy(this.cu.uPx.value);this.pass(this.mF,null)}else this.pass(this.mC,null);r.shadowMap.autoUpdate=true;
  }
}
export {T};

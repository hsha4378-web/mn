// The surfaces of the town: photographed and made materials in two texture arrays, and the one material that draws every built thing with them.
import * as T from './three.module.min.js';
import {U,patch} from './gfx.js';
export const ML={asphalt:0,oldasphalt:1,plaster:2,paint:3,block:4,stone:5,ybrick:6,render:7,paving:8,paver:9,tiles:10,corr:11,metal:12,rust:13,wood:14,soil:15,gravel:16,grass:17,weeds:18,field:19,rock:20,roof:21,marble:22,ctile:23,cloth:24,planks:25,bark:26,fruit:27,leafy:28,goods:29,garment:30,tarp:31};
/* metres that one picture covers, how rough, how metallic, how deep */
const LP=[[2,1,0,1],[3.2,1,0,1],[3,1,0,1],[2.6,1,0,.7],[2,1,0,1],[2.4,1,0,1],[1.5,1,0,1],[1.7,1,0,.9],[2.2,1,0,1],[1.6,1,0,1],[1.6,.8,0,1],[1.25,1,.35,1],[1.8,1,.25,.7],[1.5,1,.15,1],[1.5,.9,0,1],[3.4,1,0,1],[3,1,0,1.1],[3.2,1,0,1],[3,1,0,1],[4,1,0,1],[7,1,0,1.2],[4.5,1,0,.9],[2.4,1,0,.6],[1.6,1,0,.6],[.9,1,0,.8],[1.3,1,0,.7],[1.1,1,0,1.2],[.6,.7,0,1],[.8,1,0,1],[1.6,.8,0,1],[1.6,1,0,1],[3,.8,0,1]];
const L4=[];for(let i=0;i<32;i++){const q=LP[i]||LP[2];L4.push(new T.Vector4(1/q[0],q[1],q[2],q[3]))}
/* the average colour of every picture: ground and roads take their colour from the map and only the pattern from here */
const AV=[[.054,.054,.051],[.092,.09,.083],[.297,.277,.218],[.621,.621,.62],[.229,.23,.228],[.522,.454,.356],[.544,.442,.304],[.3,.294,.272],[.226,.207,.183],[.258,.25,.229],[.399,.382,.343],[.531,.531,.53],[.598,.597,.595],[.215,.106,.053],[.4,.373,.326],[.231,.184,.126],[.275,.232,.182],[.241,.236,.105],[.119,.107,.063],[.147,.123,.095],[.249,.197,.149],[.318,.296,.259],[.658,.646,.618],[.203,.417,.469],[.62,.62,.62],[.447,.327,.203],[.127,.104,.063],[.542,.544,.54],[.102,.234,.049],[.24,.214,.179],[.267,.221,.196],[.605,.602,.593]].map(a=>new T.Vector3(...a));while(AV.length<32)AV.push(new T.Vector3(.5,.5,.5));
export const SIGNS={value:null};
Object.assign(U,{tA:{value:null},tB:{value:null},uL:{value:L4},uM:{value:AV},tS:SIGNS,tBd:{value:null}});
export async function loadMats(g){if(U.tA.value)return;const gl=g.r.getContext(),fin=(x,s)=>{x.wrapS=x.wrapT=T.RepeatWrapping;x.magFilter=T.LinearFilter;x.minFilter=T.LinearMipmapLinearFilter;x.anisotropy=Math.min(8,g.r.capabilities.getMaxAnisotropy());if(s)x.colorSpace=T.SRGBColorSpace;x.needsUpdate=true;return x};
  const astc=gl.getExtension('WEBGL_compressed_texture_astc')&&!window.NOASTC,boards=(async()=>{let t;if(astc){const a=await(await fetch('mat/boards.bin')).arrayBuffer(),n=new DataView(a).getUint32(0,true),h=JSON.parse(new TextDecoder().decode(new Uint8Array(a,4,n))),M=[];let o=4+n;for(let l=0,w=h.w,e=h.h;l<h.levels;l++,w=Math.max(1,w>>1),e=Math.max(1,e>>1)){const b=Math.ceil(w/h.block)*Math.ceil(e/h.block)*16;M.push({data:new Uint8Array(a,o,b),width:w,height:e});o+=b}t=new T.CompressedTexture(M,h.w,h.h,T.RGBA_ASTC_6x6_Format)}
    else{t=new T.Texture(await createImageBitmap(await(await fetch('mat/boards.webp')).blob(),{imageOrientation:'flipY',colorSpaceConversion:'none'}));t.flipY=false;t.generateMipmaps=true}U.tBd.value=fin(t,1)})();
  if(astc){const a=await(await fetch('mat/mat.bin')).arrayBuffer(),n=new DataView(a).getUint32(0,true),h=JSON.parse(new TextDecoder().decode(new Uint8Array(a,4,n)));let o=4+n;
    for(const k of['tA','tB']){const M=[];for(let l=0,s=h.size;l<h.levels;l++,s=Math.max(1,s>>1)){const b=Math.ceil(s/h.block)**2*16*h.n;M.push({data:new Uint8Array(a,o,b),width:s,height:s});o+=b}U[k].value=fin(new T.CompressedArrayTexture(M,h.size,h.size,h.n,T.RGBA_ASTC_6x6_Format),k==='tA')}}
  else await Promise.all([['tA','a'],['tB','n']].map(async([k,f])=>{const b=await createImageBitmap(await(await fetch('mat/'+f+'.webp')).blob(),{colorSpaceConversion:'none'}),c=document.createElement('canvas'),S=256,n=32,D=new Uint8Array(S*S*4*n);c.width=b.width;c.height=b.height;const x=c.getContext('2d',{willReadFrequently:true});x.drawImage(b,0,0);for(let i=0;i<n;i++)D.set(x.getImageData(i%7*S,(i/7|0)*S,S,S).data,i*S*S*4);const t=new T.DataArrayTexture(D,S,S,n);t.format=T.RGBAFormat;t.generateMipmaps=true;U[k].value=fin(t,k==='tA')}));await boards}

/* pieces of shader that ground and roads use as well */
export const ARR=`uniform highp sampler2DArray tA,tB;uniform vec4 uL[32];uniform vec3 uM[32];
/* pattern of a layer around 1 */
vec3 pat(float l,vec2 q,vec2 dx,vec2 dy){return textureGrad(tA,vec3(q,l),dx,dy).rgb/uM[int(l)];}
mat3 frame(vec3 N,vec3 p,vec2 uv){vec3 a=dFdx(p),b=dFdy(p);vec2 s=dFdx(uv),t=dFdy(uv);vec3 c=cross(b,N),d=cross(N,a),X=c*s.x+d*t.x,Y=c*s.y+d*t.y;float k=max(dot(X,X),dot(Y,Y));k=k>0.?inversesqrt(k):0.;return mat3(X*k,Y*k,N);}
`;
/* vertex: aU metres along the face, aC tint and layer, aX kind, dirt, seed, use the colour of the instance */
export const BUILT=patch(new T.MeshStandardMaterial({roughness:.9,metalness:0,envMapIntensity:1}),{key:'built',
 vhead:`attribute vec2 aU;attribute vec4 aC,aX;varying vec2 vU;flat varying vec4 vC,vX;varying float vHt;
#ifdef USE_INSTANCING
attribute vec4 iC;
#endif
`,
 vpos:`vU=aU;vC=aC;vX=aX;vHt=aU.y;
#ifdef USE_INSTANCING
if(aX.w>.5){vC.rgb=aX.w>.75?iC.rgb:iC.rgb*(.55+.45*aC.rgb);}vX.z=fract(aX.z+iC.a);
#endif`,
 head:ARR+`uniform sampler2D tS,tBd;varying vec2 vU;flat varying vec4 vC,vX;varying float vHt;vec3 gN;float gR,gM,gE;mat3 gF;vec3 gEm;
float h1(float a){return fract(sin(a*91.7+3.1)*43758.5453);}`,
 color:`{int L=int(vC.a*255.+.5),K=int(vX.x*255.+.5);vec4 lp=uL[L];vec3 wn=normalize(vOn);float ds=length(cameraPosition-vWp);gEm=vec3(0.);gM=lp.z;gN=vec3(0.,0.,1.);gE=1.;
 vec3 Nv=normalize(vNormal);
#ifdef DOUBLE_SIDED
 Nv*=gl_FrontFacing?1.:-1.;
#endif
 gF=frame(Nv,-vViewPosition,vU);
 if(K==0||K==5||K==6){vec2 uv=vU*lp.x;vec3 c=texture(tA,vec3(uv,float(L))).rgb,q=texture(tB,vec3(uv,float(L))).rgb;vec3 tint=vC.rgb*vC.rgb*2.;
  float a=texture2D(tN,vWp.xz*.031+vWp.y*.043).r,b=texture2D(tN,(vWp.xz+vWp.yy)*.21).g;c*=tint*(.80+.27*a+.13*b);
  float d=vX.y;if(d>0.){vec3 dust=vec3(.30,.235,.165);vec3 wN=normalize(inverseTransformDirection(vNormal,viewMatrix));if(abs(wN.y)<.5){/* splashes from the ground, streaks from the top */float s=smoothstep(.95,.05,vHt+(b-.5)*.9+(a-.5)*.5)*.62,t=texture2D(tN,vec2(vU.x*.31,vU.y*.035+vX.z*7.)).g;c=mix(c,c*vec3(.55,.5,.43)+dust*.12,s*d);c*=1.-.42*d*smoothstep(.52,.86,t)*(.45+.55*a);}else c=mix(c,dust*(.75+.5*b),d*.62*smoothstep(.28,.72,a*.6+b*.45));}
  gR=clamp(q.b*lp.y,.05,1.);gN=vec3((q.rg*2.-1.)*lp.w*smoothstep(95.,18.,ds),1.);if(K==5){gM=.85;gR*=.62;}if(K==6){gR=.35;}
  float up=smoothstep(.5,.8,normalize(inverseTransformDirection(vNormal,viewMatrix)).y);c=mix(c,vec3(.8,.84,.9),uSnow*up*.92);c*=1.-.28*uWet*(1.-.4*gM);gR=mix(gR,gR*mix(.62,.35,up),uWet);diffuseColor.rgb=c;}
 else if(K==1){/* a window pane: curtains and a dark room behind it */vec3 vt=normalize(vViewPosition)*gF;vec2 px=vt.xy/max(vt.z,.25);vec2 u=vU,w=u-px*vec2(.09,.0);float s=vX.z*61.,o=h1(s)<.3?.0:.12+.3*h1(s+2.),e=abs(w.x-.5),f=smoothstep(o-.012,o+.012,e);vec3 cl=vC.rgb*vC.rgb;float fold=.62+.38*sin(w.x*75.+sin(w.x*23.+s)*2.);
  vec3 room=vec3(.012,.013,.014)+vec3(.05,.042,.033)*smoothstep(.0,1.,u.y-px.y*.45)*step(.5,h1(s+5.));vec3 c=mix(room,cl*fold*.30,f);diffuseColor.rgb=c*(1.-.4*uSnow*0.);gR=.06;gM=0.;float on=step(.46,h1(s+9.));gEm=mix(vec3(1.,.72,.40),vec3(.80,.90,1.),step(.72,h1(s+4.)))*(f>.5?cl*fold*.95:vec3(.34))*on*smoothstep(.35,.9,uNight)*1.5;}
 else if(K==2){diffuseColor.rgb=vec3(.86);gR=.3;gEm=vC.rgb*vC.rgb*9.*smoothstep(.35,.9,uNight);}
 else if(K==3){/* writing and pictures: names of places are drawn while the game runs, the boards of the bazaar are painted beforehand */vec4 t=vC.g>.5?texture2D(tBd,vU):texture2D(tS,vU);diffuseColor.rgb=t.rgb*(1.-.2*uWet);gR=.42;gBz=.25;gEm=t.rgb*(.03+.35*vC.b*(1.-.6*uNight)+.62*vC.r*smoothstep(.35,.9,uNight));}
 else if(K==4){/* inside a shop */vec2 uv=vU*lp.x;vec3 c=texture(tA,vec3(uv,float(L))).rgb;vec3 tint=vC.rgb*vC.rgb*2.;c*=tint;diffuseColor.rgb=c;gR=.8;gE=.55;gBz=.12;gEm=c*vec3(1.,.93,.80)*(.12+.24*smoothstep(.35,.9,uNight));}
 else if(K==8){/* a net: threads close by, a haze of dots further away */vec2 p=vU/.115,w=fwidth(p),a=abs(fract(p)-.5),l=smoothstep(vec2(.45)-w,vec2(.47)+w,a);float c=mix(max(l.x,l.y),.2,clamp(max(w.x,w.y)*1.8-.25,0.,1.));if(c<=.02+.96*fract(52.9829189*fract(dot(gl_FragCoord.xy,vec2(.06711056,.00583715)))))discard;diffuseColor.rgb=vC.rgb*vC.rgb*1.5;gR=.8;gM=0.;}
 else if(K==7){/* clear glass over a shop front */discard;}
 }`,
 rough:'roughnessFactor=gR;metalnessFactor=gM;',
 normal:'normal=normalize(gF*gN);',
 emis:'totalEmissiveRadiance+=gEm;'});
export const BUILT2=BUILT;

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
export async function loadMats(g){if(U.tA.value)return;const gl=g.r.getContext(),fin=(x,s)=>{x.wrapS=x.wrapT=T.RepeatWrapping;x.magFilter=T.LinearFilter;x.minFilter=T.LinearMipmapLinearFilter;x.anisotropy=Math.min(s?8:4,g.r.capabilities.getMaxAnisotropy());if(s)x.colorSpace=T.SRGBColorSpace;x.needsUpdate=true;return x};
  const astc=gl.getExtension('WEBGL_compressed_texture_astc')&&!window.NOASTC,boards=(async()=>{let t;if(astc){const a=await(await fetch('mat/boards.bin')).arrayBuffer(),n=new DataView(a).getUint32(0,true),h=JSON.parse(new TextDecoder().decode(new Uint8Array(a,4,n))),M=[];let o=4+n;for(let l=0,w=h.w,e=h.h;l<h.levels;l++,w=Math.max(1,w>>1),e=Math.max(1,e>>1)){const b=Math.ceil(w/h.block)*Math.ceil(e/h.block)*16;M.push({data:new Uint8Array(a,o,b),width:w,height:e});o+=b}t=new T.CompressedTexture(M,h.w,h.h,T.RGBA_ASTC_6x6_Format)}
    else{t=new T.Texture(await createImageBitmap(await(await fetch('mat/boards.webp')).blob(),{imageOrientation:'flipY',colorSpaceConversion:'none'}));t.flipY=false;t.generateMipmaps=true}U.tBd.value=fin(t,1)})();
  if(astc){const a=await(await fetch('mat/mat.bin')).arrayBuffer(),n=new DataView(a).getUint32(0,true),h=JSON.parse(new TextDecoder().decode(new Uint8Array(a,4,n)));let o=4+n;
    /* phones with little memory do without the finest picture */const sk=h.size>512&&(navigator.deviceMemory||8)<4?1:0;for(const k of['tA','tB']){const M=[];for(let l=0,s=h.size;l<h.levels;l++,s=Math.max(1,s>>1)){const b=Math.ceil(s/h.block)**2*16*h.n;if(l>=sk)M.push({data:new Uint8Array(a,o,b),width:s,height:s});o+=b}const t=U[k].value=fin(new T.CompressedArrayTexture(M,h.size>>sk,h.size>>sk,h.n,T.RGBA_ASTC_6x6_Format),k==='tA');/* 40 MB that nobody needs once the graphics chip has them */t.onUpdate=()=>{t.onUpdate=null;for(const m of t.mipmaps)m.data=null}}}
  else await Promise.all([['tA','a'],['tB','n']].map(async([k,f])=>{const b=await createImageBitmap(await(await fetch('mat/'+f+'.webp')).blob(),{colorSpaceConversion:'none'}),c=document.createElement('canvas'),S=256,n=32,D=new Uint8Array(S*S*4*n);c.width=b.width;c.height=b.height;const x=c.getContext('2d',{willReadFrequently:true});x.drawImage(b,0,0);for(let i=0;i<n;i++)D.set(x.getImageData(i%7*S,(i/7|0)*S,S,S).data,i*S*S*4);const t=new T.DataArrayTexture(D,S,S,n);t.format=T.RGBAFormat;t.generateMipmaps=true;U[k].value=fin(t,k==='tA')}));await boards}

/* pieces of shader that ground and roads use as well */
export const ARR=`uniform highp sampler2DArray tA,tB;uniform vec4 uL[32];uniform vec3 uM[32];
/* pattern of a layer around 1 */
vec3 pat(float l,vec2 q,vec2 dx,vec2 dy){return textureGrad(tA,vec3(q,l),dx,dy).rgb/uM[int(l)];}
mat3 frame(vec3 N,vec3 p,vec2 uv){vec3 a=dFdx(p),b=dFdy(p);vec2 s=dFdx(uv),t=dFdy(uv);vec3 c=cross(b,N),d=cross(N,a),X=c*s.x+d*t.x,Y=c*s.y+d*t.y;float k=max(dot(X,X),dot(Y,Y));k=k>0.?inversesqrt(k):0.;return mat3(X*k,Y*k,N);}
`;
/* vertex: aU metres along the face, aC tint and layer, aX kind, dirt, seed, use the colour of the instance */
export const BUILT=patch(new T.MeshStandardMaterial({roughness:.9,metalness:0,envMapIntensity:1}),{key:'built',
 vhead:`attribute vec2 aU;attribute vec4 aC,aX,aO;varying vec2 vU;flat varying vec4 vC,vX;varying float vHt,vAo;
#ifdef USE_INSTANCING
attribute vec4 iC;
#endif
`,
 vpos:`vU=aU;vC=aC;vX=aX;vHt=aU.y;vAo=aO.x;
#ifdef USE_INSTANCING
if(aX.w>.5){vC.rgb=aX.w>.75?iC.rgb:iC.rgb*(.55+.45*aC.rgb);}vX.z=fract(aX.z+iC.a);
/* 13: the lamp of a pole, a few are broken; 14: the switch box that only some poles have; 15: a street light */if(aX.x>.049){vec4 w0=modelMatrix*instanceMatrix[3];float q=fract(w0.x*.137+w0.z*.0917);if(aX.x<.053)vX.x=q<.92?.0510:0.;else if(aX.x<.057){vX.x=0.;if(q>.42)transformed=vec3(0.,2.,0.);}}
#endif`,
 head:ARR+`uniform sampler2D tS,tBd;uniform vec3 uTop,uMid,uHor;varying vec2 vU;flat varying vec4 vC,vX;varying float vHt,vAo;vec3 gN;float gR,gM,gE;mat3 gF;vec3 gEm;
float h1(float a){return fract(sin(a*91.7+3.1)*43758.5453);}`,
 color:`{int L=int(vC.a*255.+.5),K=int(vX.x*255.+.5);vec4 lp=uL[L];vec3 wn=normalize(vOn);float ds=length(cameraPosition-vWp);gEm=vec3(0.);gM=lp.z;gN=vec3(0.,0.,1.);gE=1.;
 vec3 Nv=normalize(vNormal);
#ifdef DOUBLE_SIDED
 Nv*=gl_FrontFacing?1.:-1.;
#endif
 gF=frame(Nv,-vViewPosition,vU);
 if(K==0||K==5||K==6){/* dirt sits in the corners */float cav=smoothstep(.12,.75,vAo);vec2 uv=vU*lp.x;vec3 c=texture(tA,vec3(uv,float(L))).rgb,q=texture(tB,vec3(uv,float(L))).rgb;vec3 tint=vC.rgb*vC.rgb*2.;
  float a=texture2D(tN,vWp.xz*.031+vWp.y*.043).r,b=texture2D(tN,(vWp.xz+vWp.yy)*.21).g;bool wl=K==0&&abs(wn.y)<.4&&(L==2||L==3||L==7);/* the picture's own big stains come back every three metres: take them out, keep the grain */if(wl){vec3 lo=textureLod(tA,vec3(uv,float(L)),log2(float(textureSize(tA,0).x))-3.).rgb;c*=mix(vec3(1.),uM[L]/max(lo,vec3(.03)),.85);}c*=tint*(wl?.95+.13*a+.05*b:.80+.27*a+.13*b);float nw=wl&&vX.y>.23?smoothstep(48.,14.,ds):0.,fall=0.;vec2 wq=vec2(vU.x+vX.z*37.,vU.y);
  float d=vX.y;if(d>0.){vec3 dust=vec3(.30,.235,.165);vec3 wN=normalize(inverseTransformDirection(vNormal,viewMatrix));if(abs(wN.y)<.5){/* splashes from the ground, streaks from the top */float s=smoothstep(.95,.05,vHt+(b-.5)*.9+(a-.5)*.5)*.62,t=texture2D(tN,vec2(vU.x*.31,vU.y*.035+vX.z*7.)).g;c=mix(c,c*vec3(.55,.5,.43)+dust*.12,s*d);c*=1.-(wl?.20:.42)*d*smoothstep(.52,.86,t)*(.45+.55*a);
   if(nw>0.){/* years on a plastered wall: thin runs of rain, a mended place, hairline cracks, and near the ground a piece that fell off the blocks */
    float n1=texture2D(tN,wq*vec2(1.9,.055)).b,n2=texture2D(tN,wq*vec2(.23,.31)).g,n3=texture2D(tN,wq*1.45).b;c*=1.-.30*nw*d*smoothstep(.58,.80,n1)*smoothstep(.40,.62,a+.25*(n2-.5));
    vec2 g=wq/vec2(4.3,2.7),id=floor(g),f=fract(g)-.5;float h=h1(id.x*3.1+id.y*5.7+vX.z*19.);if(h>.80){vec2 z=vec2(.10+.16*h1(h*31.),.09+.14*h1(h*57.)),e=smoothstep(z+.012,z-.012,abs(f+(n3-.5)*.035));float k=e.x*e.y*nw;c=mix(c,c*.45+vec3(.23,.225,.21)*(.75+.5*n3),k*.5);}
    float cr=abs(texture2D(tN,wq*.17+.31).g-.5)+(n3-.5)*.006;c*=1.-.45*nw*smoothstep(.0026,.0,cr)*smoothstep(.56,.68,n2)*smoothstep(26.,9.,ds);
    fall=(L==7?nw:0.)*step(.66,h1(vX.z*77.+1.))*smoothstep(.0,.02,n2+(n3-.5)*.16-.56-.34*smoothstep(.15,1.6,vHt)-(1.-d)*.10);
    if(fall>0.){vec2 bu=vU*uL[4].x;vec3 bc=texture(tA,vec3(bu,4.)).rgb*(.80+.4*n3);float rim=smoothstep(.0,.035,n2+(n3-.5)*.16-.56-.34*smoothstep(.15,1.6,vHt)-(1.-d)*.10);c=mix(c,bc*mix(.38,1.,rim),fall);q=mix(q,texture(tB,vec3(bu,4.)).rgb,fall);}}}else c=mix(c,dust*(.75+.5*b),d*.62*smoothstep(.28,.72,a*.6+b*.45));}
  c*=1.-.42*cav;
  gR=clamp(q.b*lp.y+.25*cav,.05,1.);gN=vec3((q.rg*2.-1.)*lp.w*smoothstep(95.,18.,ds),1.);if(K==5){gM=.85;gR*=.62;}if(K==6){gR=.35;}
  float up=smoothstep(.5,.8,normalize(inverseTransformDirection(vNormal,viewMatrix)).y);c=mix(c,vec3(.8,.84,.9),uSnow*up*.92);c*=1.-.28*uWet*(1.-.4*gM);gR=mix(gR,gR*mix(.62,.35,up),uWet);diffuseColor.rgb=c;}
 else if(K==9||K==12){/* a pavement: vU.x metres along the street, vU.y from the kerb to the wall */vec2 uv=vU*lp.x;vec3 c=texture(tA,vec3(uv,float(L))).rgb,q=texture(tB,vec3(uv,float(L))).rgb;bool fr=K==12;float W=fr?99.:vX.y*5.,nr=smoothstep(60.,12.,ds);bool sl=L==8;
  float a=texture2D(tN,vWp.xz*.031).r,b=texture2D(tN,vWp.xz*.21).g,f=texture2D(tN,vWp.xz*1.3).b,m=texture2D(tN,vWp.xz*.083+.37).g;c*=vC.rgb*vC.rgb*2.;c=mix(c,vec3(dot(c,vec3(.3,.55,.15)))*vec3(1.02,1.,.95),.45);
  /* flags of 40 cm in running bond, or cast fields of 1.6 m */vec2 g=sl?vU/vec2(.4,.4):vec2(vU.x/1.6,.5);if(sl)g.x+=.5*step(1.,mod(g.y,2.));vec2 id=floor(g),e=(.5-abs(fract(g)-.5))*(sl?.4:1.6);float ed=sl?min(e.x,e.y):e.x,r=h1(id.x*1.37+id.y*7.31+vX.z*13.),r2=h1(r*9.1+id.x*.7),aa=fwidth(vU.x)+fwidth(vU.y);
  if(!fr)c*=mix(1.,sl?.80+.34*r:.93+.12*r,nr);if(sl&&!fr&&r2>.86)c*=mix(vec3(1.),r2>.95?vec3(.72,.70,.68):vec3(1.12,1.02,.90),nr);
  /* the joints, sunken; here and there something grows in them */if(fr)ed=9.;float j=smoothstep(.009+aa*.6,.003,ed)*nr;vec3 jc=mix(vec3(.10,.088,.07),vec3(.085,.12,.035),smoothstep(.52,.66,m)*smoothstep(.05,.5,uGreen));c=mix(c,jc,j*.8);float gw=smoothstep(.035,.0,ed)*smoothstep(.60,.72,m+.25*(f-.5))*step(.45,f)*smoothstep(.05,.5,uGreen)*nr;c=mix(c,uGA*(.55+.8*f),gw*.75);
  /* broken corners, cracks, old stains, chewing gum of dirt where people walk */float ck=abs(texture2D(tN,vWp.xz*.11+.6).g-.5);float cr=smoothstep(.0065,.0,ck)*smoothstep(.50,.62,a+.3*(m-.5))*nr;c*=1.-.6*cr;float st=smoothstep(.62,.8,b*.7+.3*f);c*=1.-.24*st;c*=1.-.16*smoothstep(.72,.8,texture2D(tN,vWp.xz*.9+.2).b)*nr;
  /* dust gathers at the wall and earth is blown over the edge; the middle is worn lighter */float dw=W-vU.y,mid=fr?.8:smoothstep(.0,.35,vU.y)*smoothstep(.0,.45,dw);c*=.90+.16*mid;vec3 du=vec3(.33,.27,.195)*(.75+.5*f);float dk=smoothstep(.42,.0,dw+(b-.5)*.5+(f-.5)*.22)*.72+smoothstep(.56,.80,a*.65+b*.35)*.45;c=mix(c,du,clamp(dk,0.,.8));float ws=smoothstep(.12,.0,dw+(f-.5)*.16)*smoothstep(.50,.62,m)*smoothstep(.05,.5,uGreen);c=mix(c,uGA*(.5+.8*f),ws*.8);
  gR=clamp(q.b,.45,1.);gN=vec3((q.rg*2.-1.)*lp.w*smoothstep(70.,14.,ds)*.8,1.);{float s=smoothstep(.022,.0,ed)*nr*smoothstep(.02,.004,aa);vec2 dr=(fract(g)-.5);gN.xy+=(sl?(e.x<e.y?vec2(sign(dr.x),0.):vec2(0.,sign(dr.y))):vec2(sign(dr.x),0.))*s*.7;if(sl&&!fr)gN.xy+=(vec2(r,r2)-.5)*.07*nr;}
  /* rain stands in the hollows */float pd=smoothstep(.50,.62,m*.6+a*.4)*uWet*(1.-uSnow);c*=1.-.34*uWet;gR=mix(mix(gR,gR*.45,uWet),.05,pd);gN.xy*=1.-.92*pd;c=mix(c,vec3(.8,.84,.9),uSnow*.92);diffuseColor.rgb=c;}
 else if(K==11){/* paint on kerbstones, worn off by tyres and years */vec2 uv=vU*lp.x;vec3 q=texture(tB,vec3(uv,float(L))).rgb,c=vC.rgb*vC.rgb*1.62;float up=smoothstep(.5,.8,wn.y),nr=smoothstep(60.,14.,ds),f=texture2D(tN,vWp.xz*1.7+vWp.y*1.9).b,b=texture2D(tN,vWp.xz*.33+vWp.y*.4).g,g=texture2D(tN,(vWp.xz+vWp.yx)*4.3).b;float wr=smoothstep(.56,.66,b*.55+f*.35+g*.18+vX.z*.04);c*=.80+.25*f+.1*g;c=mix(c,vec3(.27,.255,.23)*(.75+.5*g),wr*.85*mix(.5,1.,nr));if(up<.5)c*=.72+.28*smoothstep(.05,.3,vHt);else c=mix(c,c*.75+vec3(.05,.042,.03),smoothstep(.45,.7,b));gR=.7;gN=vec3((q.rg*2.-1.)*.5*nr,1.);gN.xy+=(f-.5)*.25*wr*nr;c*=1.-.25*uWet;gR=mix(gR,.3,uWet);c=mix(c,vec3(.8,.84,.9),uSnow*up*.92);diffuseColor.rgb=c;}
 else if(K==10){/* kerbstones of one metre: joints, chipped edges, a dark foot in the gutter and now and then a drain */vec2 uv=vU*lp.x;vec3 c=texture(tA,vec3(uv,float(L))).rgb,q=texture(tB,vec3(uv,float(L))).rgb;c*=vC.rgb*vC.rgb*2.;float up=smoothstep(.5,.8,wn.y),nr=smoothstep(55.,10.,ds),aa=fwidth(vU.x),i=floor(vU.x),x=.5-abs(fract(vU.x)-.5),r=h1(i*.73+vX.z*17.),f=texture2D(tN,vWp.xz*1.3+vWp.y).b,b=texture2D(tN,vWp.xz*.21).g;
  c*=mix(1.,.80+.32*r,nr);c*=1.-.75*smoothstep(.009+aa*.6,.003,x)*nr;float chip=smoothstep(.60,.70,texture2D(tN,vec2(vU.x*.9,vX.z)).b+.25*(b-.5))*nr;c=mix(c,c*vec3(.72,.68,.62),chip*.7);
  if(up<.5){float h=clamp(vU.y/.2,0.,1.);c=mix(c*vec3(.50,.46,.40),c,smoothstep(.05,.75,h+(f-.5)*.5));float dv=mod(vU.x+vX.z*31.,31.);if(dv<.62&&vU.y>.055&&vU.y<.165){float ba=abs(fract(dv/.155)-.5);c=ba>.42?c*.8:vec3(.012);}}else c*=.92+.2*f;
  gR=clamp(q.b,.5,1.);gN=vec3((q.rg*2.-1.)*lp.w*smoothstep(60.,14.,ds),1.);gN.x+=sign(fract(vU.x)-.5)*smoothstep(.03,.0,x)*.6*nr;c*=1.-.3*uWet;gR=mix(gR,gR*.5,uWet);c=mix(c,vec3(.8,.84,.9),uSnow*up*.92);diffuseColor.rgb=c;}
 else if(K==1){/* a window pane: curtains and a dark room behind it */vec3 vt=normalize(vViewPosition)*gF;vec2 px=vt.xy/max(vt.z,.25);vec2 u=vU,w=u-px*vec2(.09,.0);float s=vX.z*61.,o=h1(s)<.3?.0:.12+.3*h1(s+2.),e=abs(w.x-.5),f=smoothstep(o-.012,o+.012,e);vec3 cl=vC.rgb*vC.rgb;float fold=.62+.38*sin(w.x*75.+sin(w.x*23.+s)*2.);
  vec3 room=vec3(.012,.013,.014)+vec3(.05,.042,.033)*smoothstep(.0,1.,u.y-px.y*.45)*step(.5,h1(s+5.));vec3 c=mix(room,cl*fold*.30,f);/* the sky and the houses across the street stand in the glass; every pane sits a little differently, with dust along its edges */
  {vec3 wv=normalize(vWp-cameraPosition),n=normalize(inverseTransformDirection(Nv,viewMatrix));vec2 pn=floor(vU*2.);float h=h1(s+pn.x*3.+pn.y*7.);n=normalize(n+vec3(h-.5,(h1(h*17.)-.5)*.7,h1(h*29.)-.5)*.045+(texture2D(tN,vU*.35+vX.z).rgb-.5)*.03);vec3 R=reflect(wv,n);float fr=.17+.83*pow(1.-clamp(-dot(wv,n),0.,1.),4.),az=atan(R.x,R.z),sk=.045+.075*h1(floor(az*9.+s))+.03*texture2D(tN,vec2(az*.6,.3)).g,up=R.y;
   vec3 sc=mix(uHor,mix(uMid,uTop,smoothstep(.2,.8,up)),smoothstep(.0,.3,up));float cu=smoothstep(.50,.72,texture2D(tN,R.xz/(max(up,.05)+.35)*.16+vec2(uTime*.0006,0.)).r);sc=mix(sc,uHor*1.1+uSunC*.06,cu*.55);vec3 bl=(uHor*.30+uSunC*.05)*(.6+.6*h1(floor(az*9.+s)*1.7));sc=mix(bl,sc,smoothstep(sk-.012,sk+.012,up));
   float sm=.10+.20*smoothstep(.5,.8,texture2D(tN,vU*.8+vX.z*3.).b);vec2 ed=.5-abs(vU-.5);float gd=clamp(smoothstep(.10,.0,min(ed.x,ed.y))*.35+sm*.35,0.,.5);c=mix(c,vec3(.33,.30,.25),gd*.55);gEm+=sc*clamp(fr*1.3+.05,0.,.9)*(1.-.5*gd)*(1.-.35*uSnow);}
  diffuseColor.rgb=c;gR=.09;gM=0.;float on=step(.46,h1(s+9.));gEm+=mix(vec3(1.,.72,.40),vec3(.80,.90,1.),step(.72,h1(s+4.)))*(f>.5?cl*fold*.95:vec3(.34))*on*smoothstep(.35,.9,uNight)*1.5;}
 else if(K==13||K==15){diffuseColor.rgb=vC.rgb*vC.rgb;gR=.25;gEm=vec3(1.,.84,.60)*13.*smoothstep(.35,.9,uNight);}
 else if(K==2){diffuseColor.rgb=vec3(.86);gR=.3;gEm=vC.rgb*vC.rgb*9.*smoothstep(.35,.9,uNight);}
 else if(K==3){/* writing and pictures: names of places are drawn while the game runs, the boards of the bazaar are painted beforehand */vec4 t=vC.g>.5?texture2D(tBd,vU):texture2D(tS,vU);diffuseColor.rgb=t.rgb*(1.-.2*uWet);gR=.42;gBz=.25;gEm=t.rgb*(.03+.35*vC.b*(1.-.6*uNight)+(.72+.5*uWet)*vC.r*smoothstep(.35,.9,uNight));}
 else if(K==4){/* inside a shop */vec2 uv=vU*lp.x;vec3 c=texture(tA,vec3(uv,float(L))).rgb;vec3 tint=vC.rgb*vC.rgb*2.;c*=tint;diffuseColor.rgb=c;gR=.8;gE=.55;gBz=.12;gEm=c*vec3(1.,.93,.80)*(.12+.24*smoothstep(.35,.9,uNight));}
 else if(K==8){/* a net: threads close by, a haze of dots further away */vec2 p=vU/.115,w=fwidth(p),a=abs(fract(p)-.5),l=smoothstep(vec2(.45)-w,vec2(.47)+w,a);float c=mix(max(l.x,l.y),.2,clamp(max(w.x,w.y)*1.8-.25,0.,1.));if(c<=.02+.96*fract(52.9829189*fract(dot(gl_FragCoord.xy,vec2(.06711056,.00583715)))))discard;diffuseColor.rgb=vC.rgb*vC.rgb*1.5;gR=.8;gM=0.;}
 else if(K==7){/* clear glass over a shop front */discard;}
 }`,
 rough:'roughnessFactor=gR;metalnessFactor=gM;',
 normal:'normal=normalize(gF*gN);',
 emis:'totalEmissiveRadiance+=gEm;',
 ao:'{float k=1.-vAo;k*=k*.3+.7;reflectedLight.indirectDiffuse*=k;reflectedLight.indirectSpecular*=k*k;reflectedLight.directDiffuse*=.45+.55*k;}'});
export const BUILT2=BUILT;
/* aO of what has no dark corners of its own: one zero for all points. Left out, an iPhone reads a one instead, and the houses turn black */
export const bare=()=>new T.InstancedBufferAttribute(new Uint8Array(4),4,true,65536);

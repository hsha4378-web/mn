/* The paint, glass, lamps, chrome and tyres of a car the owner has added (js/extra.js): the same light as on the game's own cars (js/cars.js). Every corner of the model carries what it is made of (aR):
   the control app writes it from the names in the GLB (src/coins/www/js/pack.js); for a file from before that it is read from the colours. */
import * as T from './three.module.min.js';
import {patch} from './gfx.js';
export const PART={plain:0,paint:1,chrome:2,glass:3,head:4,tail:5,blink:6,rubber:7,rim:8,mirror:9,rev:10,dark:11};
const HEAD=`varying float vR;uniform samplerCube tRef;uniform float uRef,uLite,uBrake,uInd,uRev;uniform vec4 uSk;float kr,km,kc;vec3 ke;`,
OUT='if(uRef>0.){vec3 rv=inverseTransformDirection(reflect(-geometryViewDir,geometryClearcoatNormal),viewMatrix);outgoingLight+=(min(textureLod(tRef,rv,0.).rgb,vec3(9.))*Fcc-clearcoatSpecularIndirect)*material.clearcoat*uRef;}',
COLOR=`{float r=floor(vR+.5);vec3 c=diffuseColor.rgb,p=vOp;float lm=dot(c,vec3(.3,.59,.11)),nz=texture2D(tN,p.xz*3.+p.y*2.).b;kr=.72;km=0.;kc=0.;ke=vec3(0.);
 if(r<.5){kr=.62+.2*nz;}
 else if(r<1.5){/* paint: grains of metal under a clear coat, a little dust low down */float g=texture2D(tN,p.xz*61.+p.yx*53.).r;c*=.93+.16*g;kr=.3;km=.32;kc=1.;float du=(1.-smoothstep(.12,.62,p.y))*(.35+.65*nz)*.2;c=mix(c,vec3(.25,.2,.14),du);kc*=1.-du;if(!gl_FrontFacing){c*=.25;kc=0.;kr=.8;}}
 else if(r<2.5){c=vec3(.6,.62,.66)*mix(.5,1.,smoothstep(.1,.6,lm));kr=.2;km=.92;kc=.5;}
 else if(r<4.5&&r>3.5){c=mix(vec3(.3),vec3(.75),smoothstep(.1,.7,lm));kr=.1;km=.75;kc=1.;ke=vec3(7.,6.3,5.)*uLite*smoothstep(.1,.5,lm);}
 else if(r<5.5&&r>4.5){c=vec3(.42,.008,.01);kr=.12;kc=1.;ke=vec3(1.,.02,.012)*(uLite*.55+uBrake*3.2);}
 else if(r<6.5&&r>5.5){c=vec3(.62,.2,.012);kr=.12;kc=1.;ke=vec3(3.4,1.15,.05)*(abs(uInd)>1.5||uInd*p.x>.01?1.:0.);}
 else if(r<7.5&&r>6.5){c=vec3(.016,.016,.017)*(.8+.5*nz);kr=.82;}
 else if(r<8.5&&r>7.5){c=mix(c*.6+.01,vec3(.6,.61,.63),smoothstep(.12,.5,lm));kr=mix(.35,.2,smoothstep(.1,.5,lm));km=mix(.5,1.,smoothstep(.1,.5,lm));kc=.45;}
 else if(r<9.5&&r>8.5){c=vec3(.8);kr=.03;km=1.;}
 else if(r<10.5&&r>9.5){c=vec3(.6);kr=.12;kc=1.;ke=vec3(3.)*uRev;}
 else if(r>10.5){c=vec3(.008,.01,.011);kr=.05;km=.1;kc=1.;}
 float sn=uSnow*smoothstep(.72,.95,normalize(vOn).y)*smoothstep(.45,.7,texture2D(tN,p.xz*.8).r)*.5*step(1.,p.y);c=mix(c,vec3(.85,.88,.92),sn);kr=mix(kr,.9,sn);kc*=1.-sn;diffuseColor.rgb=c;}`;
/* q: one line of the model's list of materials; u: the lamps of this very car (uniforms of js/cars.js), box: its measures */
export function skinMat(q,map,u,box){const g=q.o<1,m=new T.MeshPhysicalMaterial({vertexColors:true,clearcoat:1,clearcoatRoughness:.04,roughness:.3,metalness:.3,envMapIntensity:1.15,side:q.s||g?T.DoubleSide:T.FrontSide});if(map)m.map=map;if(q.a)m.alphaTest=.45;
  m.userData.u={uLite:u.uLite,uBrake:u.uBrake,uInd:u.uInd,uRev:u.uRev,uSk:{value:new T.Vector4(box[1]+(box[4]-box[1])*.56,0,0,0)}};
  if(g){m.transparent=true;m.depthWrite=false;m.blending=T.CustomBlending;m.blendSrc=T.OneFactor;m.blendDst=T.OneMinusSrcAlphaFactor;
    return patch(m,{key:'skG'+(map?1:0),vhead:'attribute float aR;varying float vR;\n',vpos:'vR=aR;',head:HEAD,color:'{float f=pow(1.-abs(dot(normalize(vOn),normalize((cameraPosition-vWp)*mat3(1.)))),3.);kr=.04;km=0.;kc=1.;ke=vec3(0.);/* windows are tinted, what covers the lamps is clear */float w=smoothstep(uSk.x-.06,uSk.x+.02,vOp.y);diffuseColor=vec4(mix(vec3(.02),vec3(.012,.017,.016),w),mix(.1,.2+.3*f,w));/* the red and orange lenses */if(vR>4.5&&vR<5.5){diffuseColor=vec4(vec3(.36,.006,.008),.86);ke=vec3(1.,.02,.012)*(uLite*.55+uBrake*3.2);}else if(vR>5.5&&vR<6.5){diffuseColor=vec4(vec3(.5,.16,.01),.8);ke=vec3(3.4,1.15,.05)*(abs(uInd)>1.5||uInd*vOp.x>.01?1.:0.);}}',rough:'roughnessFactor=kr;metalnessFactor=km;',emis:'totalEmissiveRadiance+=ke;',out:OUT})}
  return patch(m,{key:'sk'+(map?1:0)+(q.a?1:0),vhead:'attribute float aR;varying float vR;\n',vpos:'vR=aR;',head:HEAD,color:COLOR,rough:'roughnessFactor=mix(kr,.12,uWet*.4*kc);metalnessFactor=km;',emis:'totalEmissiveRadiance+=ke;',spec:'material.clearcoat*=kc;',out:OUT})}
/* what the corners are made of, for a file that does not say so. cl: four numbers a corner, P: places, I: triangles of one piece; q its material */
export function guess(L,box){const key=(c,i)=>(c[i*4]>>12)*256+(c[i*4+1]>>12)*16+(c[i*4+2]>>12),A=new Map;
  for(const{q,cl,P,I}of L){if(q.t>=0||q.o<1)continue;for(let t=0;t<I.length;t+=3){const a=I[t]*3,b=I[t+1]*3,d=I[t+2]*3,x=P[b]-P[a],y=P[b+1]-P[a+1],z=P[b+2]-P[a+2],u=P[d]-P[a],v=P[d+1]-P[a+1],w=P[d+2]-P[a+2],s=Math.hypot(y*w-z*v,z*u-x*w,x*v-y*u)/2,k=key(cl,I[t]);A.set(k,(A.get(k)||0)+s)}}
  const col=k=>[(k>>8&15)/15,(k>>4&15)/15,(k&15)/15],sat=c=>{const M=Math.max(...c);return M?(M-Math.min(...c))/M:0};let best=-1,bs=0;for(const[k,s]of A){const c=col(k),M=Math.max(...c),v=s*(M<.07?.12:sat(c)>.3?1.6:1);if(v>bs){bs=v;best=k}}
  const z0=box[2],z1=box[5],l=z1-z0,R=PART;for(const e of L){const{q,cl,P}=e,n=P.length/3,r=e.r=new Uint8Array(n);if(q.o<1){r.fill(R.glass);continue}if(q.t>=0){r.fill(e.w>=0?R.plain:R.paint);continue}for(let i=0;i<n;i++){const k=key(cl,i),c=col(k),z=P[i*3+2],M=Math.max(...c),s=sat(c);r[i]=e.w>=0?(M<.12?R.rubber:s>.6?R.plain:R.rim):k===best?R.paint:s>.75&&c[0]>.5&&c[1]<.12&&z>z1-l*.3?R.tail:s>.75&&c[0]>.5&&c[1]>=.12&&c[1]<.5&&c[2]<.12?R.blink:M>.45&&s>.2&&z<z0+l*.3?R.head:M>.42&&s<.15?R.chrome:M<.06?R.rubber:R.plain}}}

// The endless road: track generation, terrain, tunnels, bridges, lake, trees, villages and signs.
import {T,U,patch,clamp,lerp,smooth,hash,noise1,noise2} from './gfx.js';
import {Build} from './cars.js';

const DS=4, CH=128, AHEAD=9, BEHIND=1, UP=new T.Vector3(0,1,0);
export const HALF=8.8, LANES=[-5.4,-1.8,1.8,5.4];
const COL=[-270,-205,-158,-122,-95,-74,-58,-45,-35,-27,-21,-16.5,-13,-10.6,10.6,13,16.5,21,27,35,45,58,74,95,122,158,205,270];
const PLACES=['هەولێر','سلێمانی','دهۆک','هەڵەبجە','ڕەواندز','شەقڵاوە','ئاکرێ','کۆیە','ڕانیە','پێنجوێن','ئامێدی','سۆران','چۆمان','دوکان','زاخۆ','مێرگەسوور'];

/* ── materials ── */
const std=(o,p)=>patch(new T.MeshStandardMaterial(o),p);
const ROAD=std({roughness:.9,metalness:0},{key:'road',vhead:'attribute vec3 aR;varying vec3 vR;\n',vpos:'vR=aR;',head:`varying vec3 vR;float rr;
float bar(float d,float w){float f=fwidth(d);return 1.-smoothstep(w-f*.5,w+f,abs(d));}`,
 color:`{float u=vR.x,s=vR.y;vec2 q=vec2(u,s);float n=texture2D(tN,q*vec2(.09,.0078125*2.)).r,g=texture2D(tN,q*vec2(.5,.5)).b,n2=texture2D(tN,q*.0625).g;
 vec3 c=vec3(.088,.088,.092)*(.72+.45*n+.5*(g-.5));
 float lane=abs(fract(u/3.6+.0)-.5)*3.6;float tr=smoothstep(.45,.0,abs(lane-.78))*step(abs(u),7.3);c*=1.-.24*tr;c*=1.-.2*smoothstep(.2,0.,lane)*step(abs(u),7.3)*n2;
 float crack=smoothstep(.02,.0,abs(texture2D(tN,q*vec2(.05,.03125)).g-.52))*step(.6,n2);c*=1.-.45*crack;
 float wear=.72+.28*smoothstep(.25,.55,g+n*.3);
 float w=bar(abs(u)-7.45,.075);float d=bar(abs(u)-3.6,.065)*smoothstep(0.,.1,.36-abs(fract(s/16.)-.5));float m=uTwo>.5?bar(abs(u)-.13,.06):bar(u,.065)*smoothstep(0.,.1,.36-abs(fract(s/16.)-.5));
 vec3 ye=vec3(.75,.44,.04),wh=vec3(.72);c=mix(c,wh,max(w,d)*wear);c=mix(c,uTwo>.5?ye:wh,m*wear);
 float sh=smoothstep(8.1,9.,abs(u)+n2*.5);c=mix(c,vec3(.12,.1,.075)*(.7+.6*g),sh*.75);
 float ice=uSnow*smoothstep(.42,.72,n2*.55+n*.35+smoothstep(4.,9.5,abs(u))*.5-tr*.25);c=mix(c,vec3(.62,.67,.74),ice*.85);
 float pud=uWet*smoothstep(.36,.6,n*.7+n2*.4);rr=mix(.86-.12*tr,.62,uWet*.8);rr=mix(rr,.06,pud*(1.-uSnow*.6));rr=mix(rr,.5,max(w,d)*.4);c*=1.-.25*uWet*(1.-ice);
 rr=mix(rr,.8,vR.z);c=mix(c,c*1.3,vR.z);
 diffuseColor.rgb=c;}`,
 rough:'roughnessFactor=rr;',
 normal:`{vec2 q=vWp.xz;float a=texture2D(tN,q*.7).b,b=texture2D(tN,q*.7+vec2(.006,0.)).b,c=texture2D(tN,q*.7+vec2(0.,.006)).b;float k=(.35*(1.-uWet*.85));normal=normalize(normal+(viewMatrix*vec4((a-b)*k,0.,(a-c)*k,0.)).xyz);}`,
 emis:`{float s=vR.y,u=vR.x;float l=0.;float z=mod(s,64.);float a=z-16.,b=z-48.;l+=exp(-(a*a)/90.-pow(u+5.5,2.)/34.)+exp(-(b*b)/90.-pow(u-5.5,2.)/34.);
 totalEmissiveRadiance+=diffuseColor.rgb*vec3(1.,.72,.4)*l*5.5*step(.8,uNight)*(1.-vR.z);
 float t=abs(fract(s/8.)-.5);totalEmissiveRadiance+=vR.z*diffuseColor.rgb*vec3(1.,.6,.26)*(2.4+1.6*smoothstep(.5,.0,t));}`,
 out:'outgoingLight=mix(outgoingLight,totalEmissiveRadiance+outgoingLight*.12,vR.z);'});
const LAND=std({roughness:.95,metalness:0},{key:'land',vhead:'attribute float aU;varying float vU;\n',vpos:'vU=aU;',head:'varying float vU;vec3 gN;float gS;',
 color:`{vec3 p=vWp;vec3 N=normalize(vOn);float a=texture2D(tN,p.xz*.006).r,b=texture2D(tN,p.xz*.041).g,e=texture2D(tN,p.xz*.33).b;
 vec2 r2=abs(N.x)>abs(N.z)?p.zy:p.xy;float ra=texture2D(tN,r2*vec2(.02,.045)).g,rb=texture2D(tN,r2*vec2(.11,.2)).b;
 vec3 g=mix(uGA,uGB,smoothstep(.3,.72,a*.65+b*.45));g*=.55+.75*e*.8+.25*b;
 g=mix(g,uGA*.55,smoothstep(.62,.75,b)*.6);
 vec3 rk=mix(vec3(.2,.165,.14),vec3(.42,.36,.3),ra)*(.55+.75*rb);rk*=.93+.07*sin(p.y*.9+ra*14.+b*6.);
 float sl=N.y+(b-.5)*.22;float k=smoothstep(.86,.7,sl);k=max(k,smoothstep(70.,125.,p.y+a*50.)*.75);
 vec3 c=mix(g,rk,k);
 c=mix(vec3(.24,.2,.155)*(.6+.8*e),c,smoothstep(10.5,14.5,vU+b*3.));
 c=mix(vec3(.33,.28,.2)*(.7+.5*e),c,smoothstep(.4,3.2,p.y+b*1.5));
 gS=uSnow*smoothstep(.58,.8,sl+(e-.5)*.15)*smoothstep(-.2,.35,b+e*.4+smoothstep(10.,16.,vU)*.5-.35);gS=max(gS,smoothstep(105.,140.,p.y+a*40.)*smoothstep(.6,.8,sl));
 c=mix(c,vec3(.8,.84,.92)*(.9+.12*e),gS);diffuseColor.rgb=c;}`,
 rough:'roughnessFactor=mix(mix(.95,.6,uWet*.6),.65,gS);',
 normal:`{vec3 p=vWp;vec2 q=abs(vOn.y)>.6?p.xz:(abs(vOn.x)>abs(vOn.z)?p.zy:p.xy);float a=texture2D(tN,q*.09).g,b=texture2D(tN,q*.09+vec2(.012,0.)).g,c=texture2D(tN,q*.09+vec2(0.,.012)).g;float a2=texture2D(tN,q*.5).b,b2=texture2D(tN,q*.5+vec2(.01,0.)).b,c2=texture2D(tN,q*.5+vec2(0.,.01)).b;
 float k=mix(1.3,.35,gS);vec3 w=vec3((a-b)*1.3+(a2-b2)*.45,0.,(a-c)*1.3+(a2-c2)*.45)*k;normal=normalize(normal+(viewMatrix*vec4(w,0.)).xyz);}`});
const WATER=std({roughness:.07,metalness:0,color:0x0a2a33,envMapIntensity:1.05},{key:'water',
 color:'diffuseColor.rgb=mix(vec3(.008,.05,.06),uFogM*.12,.25);',head:'uniform vec3 uFogM;',
 normal:`{vec2 q=vWp.xz;vec3 a=texture2D(tNor,q*.021+uTime*vec2(.008,.004)).xyz-.5,b=texture2D(tNor,q*.007-uTime*vec2(.003,.005)).xyz-.5,c=texture2D(tNor,q*.09+uTime*.014).xyz-.5;float d=length(cameraPosition-vWp);float k=.3/(1.+d*.03);normal=normalize((viewMatrix*vec4((a.x+b.x*1.4+c.x*.5)*k,1.,(a.y+b.y*1.4+c.y*.5)*k,0.)).xyz);}`});
const METAL=std({roughness:.42,metalness:.75,color:0xaeb4ba},{key:'metal',vhead:'attribute vec3 aC;varying vec3 vC;\n',vpos:'vC=aC;',head:'varying vec3 vC;',
 color:'{float n=texture2D(tN,vWp.xz*.4+vWp.y).g;diffuseColor.rgb=abs(vC)*(.75+.4*n);if(uSnow>.5)diffuseColor.rgb=mix(diffuseColor.rgb,vec3(.8,.84,.9),smoothstep(.7,.95,normalize(vOn).y)*.9);}',
 rough:'metalnessFactor=vC.x<0.?0.:.75;roughnessFactor=vC.x<0.?.85:.42;'});
const TREE=std({roughness:.85,metalness:0,side:T.DoubleSide},{key:'tree',vhead:'attribute vec3 aC;varying vec3 vC;varying float vH;\n',
 vpos:`vC=aC;vH=position.y;
#ifdef USE_INSTANCING
{float ph=instanceMatrix[3].x*.13+instanceMatrix[3].z*.17;float k=max(position.y-1.,0.)*.018*step(.5,aC.z);transformed.x+=sin(uTime*1.6+ph+position.y*.6)*k;transformed.z+=cos(uTime*1.3+ph)*k;}
#endif`,
 head:'varying vec3 vC;varying float vH;',
 color:`{if(vC.z>.5){vec3 v=normalize(cameraPosition-vWp),n=normalize(vOn);vec2 lq=vec2(vOp.x+vOp.y*.31,vOp.z+vOp.y*.83);float L=texture2D(tN,lq*.42).b*.6+texture2D(tN,lq.yx*.9).b*.4;float rim=abs(dot(normalize(vNormal),normalize(vViewPosition)));if(L<.66-rim*.62)discard;
  float t=texture2D(tN,vWp.xz*.013).r;vec3 c=mix(uLeaf*vC.x*1.15,mix(uLeaf,uGB,.55),smoothstep(.45,.8,t)*.6);c*=(.35+1.05*L)*(.55+.45*smoothstep(-.7,.8,n.y));
  c=mix(c,vec3(.8,.84,.9),uSnow*smoothstep(.1,.62,n.y+(L-.5)*.7));diffuseColor.rgb=c;}else{float t=texture2D(tN,vOp.xy*.5+vOp.z*.3).b;diffuseColor.rgb=vec3(vC.x,vC.y,vC.y*.8)*(.6+.7*t);if(vC.y>.29)diffuseColor.rgb=mix(diffuseColor.rgb,vec3(.8,.84,.9),uSnow*smoothstep(.4,.8,normalize(vOn).y));}}`});
const HOUSE=std({roughness:.9,metalness:0},{key:'house',vhead:'attribute vec4 aL;attribute vec3 aM;varying vec4 vL;varying vec3 vM;\n',vpos:'vL=aL;vM=aM;',head:'varying vec4 vL;varying vec3 vM;float gW;',
 color:`{vec3 n=normalize(vM);float vI=vL.w;gW=0.;float st=texture2D(tN,vec2(vL.x+vL.z,vL.y)*.35).b;vec3 c=mix(vec3(.5,.36,.24),vec3(.62,.52,.4),vI)*(.6+.6*st);
 if(n.y>.5)c=vec3(.3,.23,.17)*(.7+.5*st);else{float a=abs(n.x)>.5?vL.z:vL.x;vec2 q=vec2(fract(a/2.2)-.5,fract(vL.y/3.)-.5);float cell=fract(sin(floor(a/2.2)*12.9+floor(vL.y/3.)*78.2+vI*40.)*4375.5);
  float f=max(abs(q.x)-.2,abs(q.y)-.24);if(f<.0){c=vec3(.02,.03,.04);gW=step(.35,cell);if(abs(q.x)<.015||abs(q.y+.02)<.012)c=vec3(.18,.1,.06);}else if(f<.045)c=vec3(.14,.3,.4)*(.8+.4*vI);
  if(fract(vL.y/3.)>.955)c*=.45;}
 c=mix(c,vec3(.8,.84,.9),uSnow*smoothstep(.5,.8,n.y));diffuseColor.rgb=c;}`,rough:'roughnessFactor=gW>0.?.2:.9;',emis:'totalEmissiveRadiance+=vec3(1.,.62,.26)*gW*step(.4,uNight)*2.6;'});
const TUBE=new T.ShaderMaterial({side:T.DoubleSide,uniforms:U,vertexShader:'attribute vec2 aQ;varying vec2 q;varying vec3 w;void main(){q=aQ;w=(modelMatrix*vec4(position,1.)).xyz;gl_Position=projectionMatrix*viewMatrix*vec4(w,1.);}',
 fragmentShader:`varying vec2 q;varying vec3 w;uniform sampler2D tN;void main(){float s=q.x,a=q.y;float n=texture2D(tN,vec2(s,a*22.)*.06).g,n2=texture2D(tN,vec2(s,a*22.)*.4).b;
 vec3 c=vec3(.2,.19,.18)*(.6+.55*n+.3*n2);float h=abs(a-.5)*2.;/*1 at the floor*/
 if(h>.62){vec2 t=fract(vec2(s*1.,h*16.));float g=min(min(t.x,1.-t.x),min(t.y,1.-t.y));c=vec3(.5,.49,.46)*(.8+.3*n)*(.72+.28*smoothstep(.02,.06,g));if(abs(h-.72)<.012)c=vec3(.6,.05,.05);if(abs(h-.745)<.006)c=vec3(.75,.5,.05);}
 c*=.86+.14*smoothstep(.0,.03,abs(fract(s/8.)-.5)-.0);
 float z=abs(fract(s/8.)-.5)*8.;float L=exp(-pow((abs(h-.3))*3.2,2.))*(.55+.6*exp(-z*z*.12))+.32;
 vec3 o=c*vec3(1.,.66,.36)*L*1.35;
 float lamp=smoothstep(.02,.012,abs(h-.3))*smoothstep(1.35,1.2,z);o+=lamp*vec3(1.,.72,.38)*9.;gl_FragColor=vec4(o,1.);}`});
const PORT=std({roughness:.85},{key:'port',color:'{float n=texture2D(tN,vOp.xy*.12).g,b=texture2D(tN,vOp.xy*.9).b;vec2 q=vec2(vOp.x/1.7+step(.5,fract(vOp.y/1.6))*.5,vOp.y/.8);vec2 f=abs(fract(q)-.5);diffuseColor.rgb=mix(vec3(.33,.29,.24),vec3(.5,.45,.38),n)*(.65+.5*b)*(1.-.4*smoothstep(.46,.49,max(f.x,f.y)));diffuseColor.rgb=mix(diffuseColor.rgb,vec3(.8,.84,.9),uSnow*smoothstep(.5,.8,normalize(vOn).y));}'});
const LAMPM=std({color:0x3c4249,roughness:.5,metalness:.6},{key:'lamp',emis:'if(vOp.y>7.62&&vOp.y<7.83&&vOp.x>1.35&&normalize(vOn).y<-.4)totalEmissiveRadiance+=vec3(1.,.74,.42)*14.*step(.8,uNight);'});
const PYL=std({color:0xd9d4cb,roughness:.7},{key:'pyl'});

/* ── vegetation geometry ── */
let LOW=0;function blob(b,x,y,z,r,sy,shade,seed){const g=new T.IcosahedronGeometry(1,LOW?0:r>1.3?2:1),p=g.attributes.position,n=g.attributes.normal,o=b.k.length;
  for(let i=0;i<p.count;i++){const a=p.getX(i),c=p.getY(i),d=p.getZ(i),k=1+.3*noise2(a*2+seed,c*2+d*2,3)+.2*noise2(a*5,c*5+d*5,seed);p.setXYZ(i,x+a*k*r,y+c*k*r*sy,z+d*k*r);n.setXYZ(i,a,c,d)}
  b.geo(g,0);for(let i=o;i<b.k.length;i++)b.c.push(shade*(.8+.35*(b.p[i*3+1]-y+r)/(2*r)),1,1)}
function veg(f){const b=new Build();b.c=[];const part=(g,c)=>{const o=b.k.length;b.geo(g,0);for(let i=o;i<b.k.length;i++)b.c.push(...c)};f(b,part);const g=b.done();g.setAttribute('aC',new T.Float32BufferAttribute(b.c,3));g.deleteAttribute('aK');return g}
const cyl=(r0,r1,h,x=0,z=0)=>new T.CylinderGeometry(r1,r0,h,7).translate(x,h/2,z);
const mkVeg=()=>({
 oak:veg((b,p)=>{p(cyl(.28,.16,2.6),[.16,.11,0]);blob(b,0,4.4,0,1.5,.85,1.08,1);for(let i=0;i<7;i++){const a=i/7*6.283;blob(b,Math.cos(a)*1.65,3.35+hash(i+3)*.7,Math.sin(a)*1.65,.95+hash(i)*.4,.8,.82+hash(i+9)*.24,i+2)}for(let i=0;i<4;i++){const a=i/4*6.283+.5;blob(b,Math.cos(a)*.95,5+hash(i+5)*.4,Math.sin(a)*.95,.9,.8,1.08,i+20)}}),
 poplar:veg((b,p)=>{p(cyl(.2,.1,2.5),[.3,.27,0]);for(let i=0;i<9;i++){const t=i/8,r=(.62+.75*Math.sin(Math.min(1,t*1.5+.25)*Math.PI*.62))*(1-t*t*.72);blob(b,Math.sin(i*2.4)*.22,2.2+i*1.12,Math.cos(i*2.4)*.22,r,1.45,.86+t*.35,i+6)}}),
 pine:veg((b,p)=>{p(cyl(.22,.1,2.2),[.17,.11,0]);for(let i=0;i<5;i++){const r=1.9-i*.34,g=new T.ConeGeometry(r,2.2,14,2,true).translate(0,2.3+i*1.25,0),q=g.attributes.position;for(let k=0;k<q.count;k++){const w=1+.16*noise2(q.getX(k)*3+i,q.getZ(k)*3,2);q.setXYZ(k,q.getX(k)*w,q.getY(k)-(Math.hypot(q.getX(k),q.getZ(k))/r)**2*.25,q.getZ(k)*w)}p(g,[.62+i*.06,1,1])}}),
 bush:veg((b,p)=>{blob(b,0,.4,0,.75,.7,.9,9);blob(b,.6,.3,.2,.5,.7,1,10);blob(b,-.5,.3,-.2,.5,.7,.85,11)}),
 rock:veg((b,p)=>{const g=new T.IcosahedronGeometry(1,2),q=g.attributes.position;for(let i=0;i<q.count;i++){const x=q.getX(i),y=q.getY(i),z=q.getZ(i),k=.85+.4*noise2(x*1.3+4,y*1.3+z*1.7,5)+.12*noise2(x*4,y*4+z*4,6);q.setXYZ(i,x*k*1.2,y*k*.8+.2,z*k)}g.computeVertexNormals();p(g,[.34,.3,0])})});
const VEG=mkVeg();LOW=1;const VLO=mkVeg();
const NEAR=300;
const lampG=(()=>{const b=new Build();b.geo(new T.CylinderGeometry(.07,.12,7.8,8).translate(0,3.9,0),0);b.box(2.2,.07,.07,1,7.78,0,0,0,0,.04);b.box(.75,.1,.28,1.85,7.78,0,0);b.box(.4,.5,.4,0,.25,0,0);return b.done()})();

export class World{
  constructor(gfx){
    this.g=gfx;this.sc=gfx.scene;this.root=new T.Group();this.sc.add(this.root);
    WATER.userData.u={uFogM:U.uFog};
    this.water=new T.Mesh(new T.PlaneGeometry(3600,3600,1,1).rotateX(-Math.PI/2),WATER);this.water.receiveShadow=false;this.sc.add(this.water);
    this.far();
  }
  /* distant ranges, drawn as two rings which travel with the camera */
  far(){
    this.ranges=[[1500,330,3],[2500,720,9]].map(([R,H,sd],li)=>{
      const N=260,M=9,b=new Build();b.grid(N+1,M,(r,c)=>{const a=r/N*Math.PI*2,v=c/(M-1),q=(r%N)/N*26;const rid=1-Math.abs(noise2(q*1.0,sd,sd)),r2=1-Math.abs(noise2(q*2.7,sd+4,sd)),n3=noise2(q*7,v*5,sd);const w=smooth(0,1,(r%N)/N*12)*smooth(0,1,(1-(r%N)/N)*12);
        const h=H*(.28+.62*(rid**1.6*.7+r2*.3))*lerp(.75,1,w);const d=R-(1-v)*R*.3+n3*R*.03*(1-v);return[Math.cos(a)*d,-40+h*v**1.25+n3*H*.06*v*(1-v)*4,Math.sin(a)*d]},0);
      const m=new T.ShaderMaterial({side:T.DoubleSide,fog:false,uniforms:{...U,uL:{value:li}},vertexShader:'varying vec3 p,n;void main(){p=position;n=normal;gl_Position=projectionMatrix*modelViewMatrix*vec4(position,1.);}',
       fragmentShader:`varying vec3 p,n;uniform vec3 uFog,uSunC,uSunD,uGA,uGB,uTop,uMid;uniform sampler2D tN;uniform float uL,uSnow,uNight,uSunS;void main(){vec3 N=normalize(n);if(dot(N,-p)<0.)N=-N;N.y=abs(N.y);float a=atan(p.z,p.x)*8.;float t=texture2D(tN,vec2(a,p.y*.004)).g,t2=texture2D(tN,vec2(a*3.,p.y*.012)).b;N=normalize(N+vec3(t2-.5,0.,t-.5)*.9);
       vec3 c=mix(mix(uGA,uGB,t)*.55,vec3(.3,.26,.24),.55+.3*t);float sn=smoothstep(mix(210.,330.,uL)-uSnow*230.,mix(300.,460.,uL)-uSnow*230.,p.y+(t-.5)*170.+N.y*60.);c=mix(c,vec3(.85,.88,.95),sn);
       vec3 l=uSunC*max(dot(N,uSunD),0.)*2.6*mix(uSunS,.1,uNight*.8)+mix(uTop,uMid,.6)*.75;c*=l;float f=mix(.5,.7,uL);f=mix(1.,f,smoothstep(-20.,mix(170.,320.,uL),p.y));gl_FragColor=vec4(mix(c,uFog,f),1.);}`});
      const g=b.done();g.deleteAttribute('aK');const e=new T.Mesh(g,m);e.frustumCulled=false;e.renderOrder=-9+(1-li);this.sc.add(e);return e});
  }
  reset(seed,startTunnel=1100){
    for(const c of this.ch||[])this.drop(c);this.ch=[];this.next=-BEHIND;
    this.seed=seed;let a=seed|0;this.R=()=>{a=a+0x6D2B79F5|0;let t=Math.imul(a^a>>>15,1|a);t=t+Math.imul(t^t>>>7,61|t)^t;return((t^t>>>14)>>>0)/4294967296};
    this.X=[];this.Y=[];this.Z=[];this.H=[];this.K=[];this.feat=[];
    this.gx=0;this.gz=0;this.gy=20;this.gh=0;this.gk=0;this.gr=0;this.tk=0;this.tr=0;this.kEnd=0;this.rEnd=0;this.fNext=startTunnel;this.fi=0;this.org=BEHIND*CH+CH;
    this.ox=null;
  }
  ext(){ // add one 4 m sample
    const i=this.X.length,s=i*DS-this.org,R=this.R;
    this.X.push(this.gx);this.Y.push(this.gy);this.Z.push(this.gz);this.H.push(this.gh);this.K.push(this.gk);
    if(s>=this.fNext-260&&(!this.feat.length||this.feat[this.feat.length-1].s1<s)){
      const tun=this.fi%2===0,s0=Math.ceil(this.fNext/8)*8,len=tun?528:256+Math.floor(R()*3)*64;this.feat.push({t:tun?'tun':'bri',s0,s1:s0+len,id:this.fi++});this.fNext=s0+len+520+R()*620;
    }
    const f=this.feat[this.feat.length-1];let tk,tr;
    if(f&&s>f.s0-30&&s<f.s1+20){if(f.t==='tun'){if(f.k===undefined)f.k=(this.gh>0?-1:1)/345;tk=f.k;tr=0}else{tk=0;tr=0}}
    else{
      if(s>this.kEnd){this.kEnd=s+110+R()*230;const m=(R()*2-1);this.tk=s<140?0:clamp(m*.0034-this.gh*.0032,-.0029,.0029);if(R()<.18)this.tk=0}
      if(s>this.rEnd){this.rEnd=s+130+R()*200;this.tr=clamp((R()*2-1)*.05-(this.gy-24)*.0032,-.055,.055);if(s<120)this.tr=0}
      tk=this.tk;tr=this.tr}
    this.gk+=clamp(tk-this.gk,-.00016,.00016);this.gr+=clamp(tr-this.gr,-.0022,.0022);
    const h=this.gh+this.gk*DS*.5;this.gx+=Math.sin(h)*DS;this.gz-=Math.cos(h)*DS;this.gy+=this.gr*DS;this.gh+=this.gk*DS;
  }
  at(s,o={}){const f=(s+this.org)/DS,i=Math.max(0,Math.floor(f)),t=f-i;while(this.X.length<=i+2)this.ext();const l=a=>a[i]+(a[i+1]-a[i])*t;o.x=l(this.X);o.y=l(this.Y);o.z=l(this.Z);o.h=l(this.H);o.k=l(this.K);o.g=(this.Y[i+1]-this.Y[i])/DS;return o}
  /* world position of (s,u), lifted by y */
  pos(s,u,y,v){const a=this.at(s,this._t||(this._t={}));return v.set(a.x+Math.cos(a.h)*u,a.y+y,a.z+Math.sin(a.h)*u)}
  f(type,s,ramp){let r=0;for(let i=this.feat.length-1;i>=0;i--){const f=this.feat[i];if(f.s1+400<s)break;if(f.t===type)r=Math.max(r,Math.min(smooth(f.s0-ramp,f.s0,s),1-smooth(f.s1,f.s1+ramp,s)))}return r}
  inTun(s){for(let i=this.feat.length-1;i>=0;i--){const f=this.feat[i];if(f.s1<s-300)break;if(f.t==='tun'&&s>=f.s0&&s<=f.s1)return f}return null}
  land(s,u,x,z,ry,tun){
    const a=Math.abs(u),q=noise1(s/430+(u>0?50:0),this.seed%997),sd=u>0?1:-1;
    let amp=q>-.12?18+(q+.12)*120:(q+.12)*62;
    const br=this.f('bri',s,64),tn=this.f('tun',s,130);amp=lerp(amp,62,tn)*(1-.85*this.f('bri',s,190));
    const e=smooth(11,170,a),e2=smooth(13,75,a);
    const rg=1-Math.abs(noise2(x/150,z/150,7)),n1=noise2(x/62,z/62,8),n2=noise2(x/21,z/21,9);
    let h=ry-.35+amp*(e*.8+e2*.2)*(amp>0?.55+rg*.75:1)+e2*n1*(amp>0?13:6)+smooth(12,30,a)*n2*2.4-smooth(10.6,13,a)*(.35);
    if(tn>0)h=Math.max(h,lerp(-99,ry+smooth(10.6,30,a)*21+n2*2,tn));
    if(br>0){const dip=-9+n1*4+smooth(110,260,a)*36*(q>0?1:0);h=lerp(h,Math.min(h,dip),br)}
    if(tun)h=Math.max(h,ry+13.5+n1*3+smooth(8,60,a)*9);
    return Math.max(h,-15);
  }
  build(ci){
    const s0=ci*CH,o=this.at(s0+CH/2,{}),c={ci,g:new T.Group(),geo:[],s0};c.g.position.set(o.x,o.y,o.z);const ox=o.x,oy=o.y,oz=o.z;
    this.at(s0+CH+700,{});const add=(g,m,cast,recv)=>{const e=new T.Mesh(g,m);e.castShadow=!!cast;e.receiveShadow=recv!==false;c.g.add(e);c.geo.push(g);return e};
    const a={},fr=s=>{this.at(s,a);return{x:a.x-ox,y:a.y-oy,z:a.z-oz,c:Math.cos(a.h),s:Math.sin(a.h),ry:a.y,h:a.h}};
    const tuns=this.feat.filter(f=>f.t==='tun'&&f.s1>s0-8&&f.s0<s0+CH+8),bris=this.feat.filter(f=>f.t==='bri'&&f.s1>s0&&f.s0<s0+CH);
    const isT=s=>tuns.some(f=>s>=f.s0&&s<=f.s1);
    /* road */
    {const b=new Build(),R=[],us=[-9.6,-7.4,-3.6,0,3.6,7.4,9.6];
      const rows=33;for(let r=0;r<rows;r++){const s=s0+r*4,q=fr(s);for(const u of us){b.p.push(q.x+q.c*u,q.y,q.z+q.s*u);b.n.push(0,1,0);R.push(u,r*4,isT(s)?1:0)}}
      const w=us.length;for(let r=0;r<rows-1;r++)for(let k=0;k<w-1;k++){const i=r*w+k;b.i.push(i,i+1,i+w,i+1,i+w+1,i+w)}
      const g=new T.BufferGeometry();g.setAttribute('position',new T.Float32BufferAttribute(b.p,3));g.setAttribute('normal',new T.Float32BufferAttribute(b.n,3));g.setAttribute('aR',new T.Float32BufferAttribute(R,3));g.setIndex(b.i);add(g,ROAD)}
    /* terrain */
    {const rows=[];for(let s=s0-8;s<=s0+CH+8;s+=8){const p0=tuns.find(f=>f.s0===s),p1=tuns.find(f=>f.s1===s);if(p0){rows.push([s,0],[s,1])}else if(p1){rows.push([s,1],[s,0])}else rows.push([s,isT(s)?1:0])}
      const W=COL.length,P=[],N=[],A=[],I=[];
      for(const[s,t]of rows){const q=fr(s);for(const u of COL){const x=q.x+q.c*u,z=q.z+q.s*u;P.push(x,this.land(s,u,x+ox,z+oz,q.ry,t)-oy,z);A.push(Math.abs(u))}}
      const n=rows.length;let first=rows.findIndex(r=>r[0]===s0),last=n-1-[...rows].reverse().findIndex(r=>r[0]===s0+CH);
      if(rows[first+1][0]===s0&&0)first++;
      for(let r=0;r<n;r++)for(let k=0;k<W;k++){const g=(i,j)=>{const m=(clamp(i,0,n-1)*W+clamp(j,0,W-1))*3;return m};let r0=r-1,r1=r+1;if(r0>=0&&rows[r0][0]===rows[r][0])r0=r;if(r1<n&&rows[r1][0]===rows[r][0])r1=r;
        const a=g(r1,k),b=g(r0,k),d=g(r,k+1),e=g(r,k-1),x=P[a]-P[b],y=P[a+1]-P[b+1],z=P[a+2]-P[b+2],u=P[d]-P[e],v=P[d+1]-P[e+1],w=P[d+2]-P[e+2];let nx=v*z-w*y,ny=w*x-u*z,nz=u*y-v*x;const l=Math.hypot(nx,ny,nz)||1;const sg=ny<0?-1:1;N.push(nx/l*sg,ny/l*sg,nz/l*sg)}
      for(let r=first;r<last;r++){const jump=rows[r][0]===rows[r+1][0];for(let k=0;k<W-1;k++){if(jump&&COL[k]>-12&&COL[k+1]<12)continue;const i=r*W+k;I.push(i,i+1,i+W,i+1,i+W+1,i+W)}}
      const g=new T.BufferGeometry();g.setAttribute('position',new T.Float32BufferAttribute(P,3));g.setAttribute('normal',new T.Float32BufferAttribute(N,3));g.setAttribute('aU',new T.Float32BufferAttribute(A,1));g.setIndex(I);const e=add(g,LAND,tuns.length>0);if(tuns.length)LAND.shadowSide=T.DoubleSide}
    /* guard rails, bridge parapets */
    {const b=new Build();b.c=[];const strip=(u,prof,col,ok)=>{const n=prof.length;for(let r=0;r<32;r++){const sa=s0+r*4;if(!ok(sa+2))continue;const A=fr(sa),B=fr(sa+4);for(let k=0;k<n-1;k++){const[du,y]=prof[k],[dv,z]=prof[k+1],o=b.k.length;const pt=(q,d,h)=>b.p.push(q.x+q.c*(u+d),q.y+h,q.z+q.s*(u+d));pt(A,du,y);pt(A,dv,z);pt(B,du,y);pt(B,dv,z);let nu=z-y,ny=-(dv-du);const l=Math.hypot(nu,ny);nu/=l;ny/=l;for(let j=0;j<4;j++){b.n.push(A.c*nu,ny,A.s*nu);b.k.push(0);b.c.push(...col)}b.i.push(o,o+1,o+2,o+1,o+3,o+2)}}};
      const notT=s=>!isT(s),onB=s=>bris.some(f=>s>f.s0-26&&s<f.s1+26),st=[.62,.65,.68];
      for(const q of[-1,1]){const P=[[0,.42],[-.07*q,.5],[-.01*q,.58],[-.07*q,.68],[0,.76]];strip(q*9.35,P,st,notT);strip(q*9.36,[...P].reverse(),st,notT)
        const deck=[[q*.35,.32],[q*.35,-1.5],[-q*3,-2.4],[-q*9.7,-2.4]];strip(q*9.6,deck,[-.4,.38,.35],onB);strip(q*9.6,[...deck].reverse(),[-.4,.38,.35],onB);strip(q*9.6,[[-.12,0],[-.12,.32],[.35,.32]],[-.55,.52,.47],onB);strip(q*9.6,[[.35,.32],[-.12,.32],[-.12,0]],[-.55,.52,.47],onB)}
      for(let s=s0+2;s<s0+CH;s+=4){if(!notT(s))continue;const q=fr(s);for(const v of[-1,1]){const o=b.k.length;b.box(.1,.78,.14,q.x+q.c*v*9.45,q.y+.38,q.z+q.s*v*9.45,0,0,-q.h);while(b.c.length<b.k.length*3)b.c.push(.5,.52,.55)}}
      if(b.k.length){const g=b.done();g.deleteAttribute('aK');g.setAttribute('aC',new T.Float32BufferAttribute(b.c,3));const e=add(g,METAL,true);e.material.side=T.DoubleSide}}
    /* tunnels */
    for(const f of tuns){
      const a0=Math.max(f.s0,s0),a1=Math.min(f.s1,s0+CH);
      if(a1>a0){const n=(a1-a0)/4+1,M=25,Q=[],b=new Build();b.grid(n,M,(r,k)=>{const s=a0+r*4,q=fr(s),v=k/(M-1);let u,y;const t=(v-.5)*2;if(Math.abs(t)>.7){u=Math.sign(t)*9.62;y=(1-Math.abs(t))/.3*3.4}else{const w=t/.7*Math.PI/2;u=Math.sin(w)*9.62;y=3.4+Math.cos(w)*4.4}Q.push(s-s0,v);return[q.x+q.c*u,q.y+y,q.z+q.s*u]},0);const g=b.done();g.deleteAttribute('aK');g.setAttribute('aQ',new T.Float32BufferAttribute(Q,2));add(g,TUBE,true,false)}
      for(const[s,d]of[[f.s0,1],[f.s1,-1]])if(s>=s0&&s<s0+CH){
        const sh=new T.Shape();sh.moveTo(-17,-3);sh.lineTo(-17,9);sh.lineTo(-11,14.6);sh.lineTo(11,14.6);sh.lineTo(17,9);sh.lineTo(17,-3);const h=new T.Path();h.moveTo(-9.5,-2);h.lineTo(-9.5,3.4);h.absellipse(0,3.4,9.5,4.35,Math.PI,0,true);h.lineTo(9.5,-2);sh.holes.push(h);
        const g=new T.ExtrudeGeometry(sh,{depth:2.4,bevelEnabled:true,bevelSize:.15,bevelThickness:.15,bevelSegments:1,curveSegments:22}),q=fr(s),e=add(g,PORT,true);e.position.set(q.x,q.y,q.z);e.rotation.y=-q.h+(d>0?0:Math.PI);e.translateZ(-.6);
        const p=add(new T.PlaneGeometry(11,1.5),this.sign('تونێلی زاگرۆس',1),0,false);p.position.copy(e.position);p.position.y+=10.7;p.rotation.y=e.rotation.y;p.translateZ(2.58)}
    }
    /* cable-stayed pylons */
    for(const f of bris)for(const t of[.28,.72]){const s=Math.round(lerp(f.s0,f.s1,t));if(s<s0||s>=s0+CH)continue;const q=fr(s),b=new Build(),v=new T.Vector3(),w=new T.Vector3();
      for(const d of[-1,1]){b.box(1.5,46,2.2,d*8.2,17,0,0,0,0,d*.075);b.box(1.7,16,2.6,d*10.6,-12,0,0)}b.box(12.5,1.6,1.6,0,18,0,0);b.box(9,1.4,1.4,0,33,0,0);
      const G=b.done();G.deleteAttribute('aK');const e=add(G,PYL,true);e.position.set(q.x,q.y,q.z);e.rotation.y=-q.h;
      const c2=new Build(),box=new T.CylinderGeometry(.055,.055,1,5);for(const d of[-1,1])for(let k=1;k<=7;k++)for(const z of[-1,1]){const S=s+z*k*9.5;if(S<f.s0-20||S>f.s1+20)continue;const r=fr(S);v.set(r.x+r.c*d*9.75,r.y+.2,r.z+r.s*d*9.75);w.set(q.x+q.c*d*(10-39*.075-1.1),q.y+24+k*2,q.z+q.s*d*(10-39*.075-1.1));const L=v.distanceTo(w),m=new T.Matrix4().compose(v.clone().add(w).multiplyScalar(.5),new T.Quaternion().setFromUnitVectors(UP,w.sub(v).normalize()),new T.Vector3(1,L,1));c2.geo(box,0,m)}
      const g2=c2.done();g2.deleteAttribute('aK');add(g2,PYL,false,false)}
    this.deco(c,fr,isT,ox,oy,oz);
    this.root.add(c.g);this.ch.push(c);
  }
  deco(c,fr,isT,ox,oy,oz){
    const s0=c.s0,ci=c.ci,L={oak:[],poplar:[],pine:[],bush:[],rock:[],house:[]},M=new T.Matrix4(),Q=new T.Quaternion(),V=new T.Vector3(),S=new T.Vector3(),snowy=0;
    const H=k=>hash(ci*131+k*7+this.seed%9973),put=(t,s,u,sc,sy=1,ro=H(s*3+u)*6.3,dy=0)=>{const q=fr(s),x=q.x+q.c*u,z=q.z+q.s*u,y=this.land(s,u,x+ox,z+oz,q.ry,isT(s)?1:0);if(y<1.2)return false;L[t].push(M.compose(V.set(x,y-oy+dy,z),Q.setFromAxisAngle(UP,ro),S.set(sc,sc*sy,sc)).clone());return true};
    const wood=noise1(ci*.55,this.seed%77+3),kind=['oak','pine','oak','poplar'][Math.floor(H(1)*4)];
    const n=Math.round(46+wood*26);
    for(let i=0;i<n;i++){const s=s0+H(i*5+2)*CH,sd=H(i*5+3)<.5?-1:1,r=H(i*5+4),u=sd*(15.5+r*r*150),t=H(i*5+5);if(this.f('bri',s,20)>0&&Math.abs(u)<60)continue;if(isT(s)&&Math.abs(u)<14)continue;put(t<.72?kind:t<.85?'pine':'oak',s,u,.8+H(i*5+6)*.85,.9+H(i+70)*.3)}
    if(wood<-.05){const sd=H(9)<.5?-1:1;for(let k=0;k<11;k++)put('poplar',s0+6+k*11,sd*(14.5+H(k+300)*1.2),.75+H(k+320)*.3)}
    for(let i=0;i<30;i++){const s=s0+H(i*3+400)*CH;if(this.f('bri',s,20)>0||isT(s))continue;put(i%3?'bush':'rock',s,(H(i*3+401)<.5?-1:1)*(12.6+H(i*3+402)**2*50),.45+H(i*3+403)**2*(i%3?.9:1.7))}
    if(H(20)<.34&&!this.feat.some(f=>f.s1>s0-60&&f.s0<s0+CH+60)){const sd=H(21)<.5?-1:1;for(let r=0;r<4;r++)for(let k=0;k<7-r;k++){const s=s0+22+k*12+r*5+H(r*9+k+500)*3,u=sd*(34+r*12),w=8+H(r*9+k+520)*3,h=r%2?6:3+3*(H(r*9+k+540)>.4),q=fr(s),x=q.x+q.c*u,z=q.z+q.s*u,y=this.land(s,u,x+ox,z+oz,q.ry,0);if(y<2)continue;L.house.push(M.compose(V.set(x,y-oy+h/2-.6,z),Q.setFromAxisAngle(UP,-q.h),S.set(w,h,8)).clone())}}
    for(const k in L){const a=L[k];if(!a.length)continue;const g=k==='house'?houseG(a):VLO[k];if(k==='house'){const e=new T.Mesh(g,HOUSE);e.castShadow=true;e.receiveShadow=true;c.g.add(e);c.geo.push(g);continue}
      const e=new T.InstancedMesh(g,TREE,a.length);a.forEach((m,i)=>e.setMatrixAt(i,m));e.castShadow=false;e.userData.k=k;e.receiveShadow=k==='rock';c.g.add(e);(c.inst||(c.inst=[])).push(e)}
    const lp=[];for(const[z,d]of[[16,-1],[80,-1],[48,1],[112,1]]){const s=s0+z;if(isT(s))continue;const q=fr(s);lp.push(M.compose(V.set(q.x+q.c*d*9.9,q.y,q.z+q.s*d*9.9),Q.setFromAxisAngle(UP,-q.h+(d>0?Math.PI:0)),S.set(1,1,1)).clone())}
    if(lp.length){const e=new T.InstancedMesh(lampG,LAMPM,lp.length);lp.forEach((m,i)=>e.setMatrixAt(i,m));e.castShadow=true;c.g.add(e);(c.inst||(c.inst=[])).push(e)}
    /* road signs */
    if(ci>0&&ci%6===3&&!isT(s0+40)&&!isT(s0+80)){const q=fr(s0+60),b=new Build();b.box(.35,7.6,.35,-10.3,3.8,0,0);b.box(.35,7.6,.35,10.3,3.8,0,0);b.box(20.6,.3,.3,0,7.4,0,0);b.box(20.6,.18,.18,0,6.5,0,0);for(let i=-9;i<=9;i++)b.box(.08,1.1,.08,i*1.1,6.95,0,0,0,0,i%2?.6:-.6);const g=b.done();g.deleteAttribute('aK');const e=new T.Mesh(g,PYL2);e.castShadow=true;e.position.set(q.x,q.y,q.z);e.rotation.y=-q.h;c.g.add(e);c.geo.push(g);
      for(const d of[-1,1]){const i=Math.floor(H(d+40)*PLACES.length),p=new T.PlaneGeometry(6.6,2.6),m=new T.Mesh(p,this.sign(PLACES[i],0,12+Math.floor(H(d+50)*140),d));m.position.copy(e.position);m.position.y+=7.1;m.rotation.y=-q.h;m.translateX(d*4.2);m.translateZ(.24);c.g.add(m);c.geo.push(p)}}
  }
  sign(txt,plain,km,d){this.sg=this.sg||{};const key=txt+plain+km+d;if(this.sg[key])return this.sg[key];const w=plain?704:640,h=plain?96:252,cv=document.createElement('canvas');cv.width=w;cv.height=h;const k=cv.getContext('2d');k.direction='rtl';k.textAlign='center';
    if(plain){k.fillStyle='#2a2622';k.fillRect(0,0,w,h);k.fillStyle='#f0e2c0';k.font='700 60px Marhey,Vazirmatn';k.fillText(txt,w/2,66)}
    else{k.fillStyle='#0b5a35';k.fillRect(0,0,w,h);k.strokeStyle='#fff';k.lineWidth=8;k.strokeRect(12,12,w-24,h-24);k.fillStyle='#fff';k.font='800 88px Vazirmatn';k.textAlign='right';k.fillText(txt,w-46,116);k.font='800 64px Vazirmatn';k.fillText(String(km).replace(/\d/g,x=>'٠١٢٣٤٥٦٧٨٩'[x])+' کم',w-46,208);k.save();k.translate(108,130);k.rotate(d>0?.7:0);k.beginPath();k.moveTo(-15,74);k.lineTo(-15,-14);k.lineTo(-46,-14);k.lineTo(0,-76);k.lineTo(46,-14);k.lineTo(15,-14);k.lineTo(15,74);k.fill();k.restore()}
    const t=new T.CanvasTexture(cv);t.colorSpace=T.SRGBColorSpace;t.anisotropy=8;return this.sg[key]=new T.MeshStandardMaterial({map:t,roughness:.5,emissive:0xffffff,emissiveMap:t,emissiveIntensity:.18})}
  drop(c){this.root.remove(c.g);for(const g of c.geo)g.dispose();for(const i of c.inst||[])i.dispose()}
  update(s,cam,all){
    const last=Math.floor(s/CH)+AHEAD;let n=0;while(this.next<=last&&(all||n<1)){this.build(this.next++);n++}
    while(this.ch.length&&this.ch[0].s0+CH<s-CH*BEHIND)this.drop(this.ch.shift());
    for(const c of this.ch){const nr=c.s0<s+NEAR;if(c.nr!==nr){c.nr=nr;for(const e of c.inst||[])if(e.userData.k){e.geometry=(nr?VEG:VLO)[e.userData.k];e.castShadow=nr&&e.userData.k!=='bush'}}}
    this.water.position.set(Math.round(cam.position.x/60)*60,0,Math.round(cam.position.z/60)*60);for(const r of this.ranges)r.position.set(cam.position.x,0,cam.position.z);
  }
}
const PYL2=new T.MeshStandardMaterial({color:0x8d949b,roughness:.45,metalness:.7});
function houseG(a){const b=new Build(),L=[],N=[];for(const m of a){const s=new T.Vector3(),p=new T.Vector3(),q=new T.Quaternion();m.decompose(p,q,s);m.compose(p,q,new T.Vector3(1,1,1));const id=Math.abs(p.x*7.13+p.z*3.7)%1;
  for(const g of[new T.BoxGeometry(s.x,s.y,s.z),new T.BoxGeometry(s.x+.5,.3,s.z+.5).translate(0,s.y/2+.1,0)]){const r=g.attributes.position,n=g.attributes.normal;for(let i=0;i<r.count;i++){L.push(r.getX(i)+1.1,Math.max(r.getY(i)+s.y/2,0),r.getZ(i)+1.1,id);N.push(n.getX(i),n.getY(i),n.getZ(i))}b.geo(g,0,m)}}
  const g=b.done();g.deleteAttribute('aK');g.setAttribute('aL',new T.Float32BufferAttribute(L,4));g.setAttribute('aM',new T.Float32BufferAttribute(N,3));return g}
export function preload(gfx){return[ROAD,LAND,WATER,METAL,TREE,HOUSE,TUBE,PORT,LAMPM,PYL]}

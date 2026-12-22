// Draws the map: terrain at several levels of detail, roads, towns, forests, rivers and lakes around the player.
import {T,U,patch,clamp,lerp,smooth,hash,noise2} from './gfx.js';
import {Build} from './cars.js';
import {makeMap} from './map.js';
import {BUILT,loadMats,ARR} from './mats.js';
import {Props} from './props.js';
const std=(o,p)=>patch(new T.MeshStandardMaterial(o),p),UP=new T.Vector3(0,1,0);
const MU={tSat:{value:null},tNm:{value:null},tCov:{value:null},tGrn:{value:null},uGrn:{value:new T.Vector4(0,0,0,0)},uMap:{value:new T.Vector4()}};

/* ── ground ── */
const LAND=std({roughness:.95,metalness:0},{key:'land3',vhead:'attribute float aD;varying float vD;\n',vpos:'vD=aD*15.9;',head:ARR+'varying float vD;uniform sampler2D tSat,tNm,tCov,tGrn;uniform vec4 uMap,uGrn;float gS,gR,gF,gRg;vec2 gU;vec3 gD;',
 color:`{vec3 p=vWp;gU=(p.xz-uMap.xy)*uMap.zw;float ds=length(cameraPosition-p),nr=smoothstep(900.,40.,ds);vec4 nm=texture2D(tNm,gU);vec3 cv=texture2D(tCov,gU).rgb;gF=smoothstep(160.,520.,ds);
 vec3 nt=vec3(nm.r*2.-1.,0.,nm.g*2.-1.);nt.y=sqrt(max(1.-dot(nt.xz,nt.xz),.05));vec3 N=normalize(mix(normalize(vOn),nt,gF*.75));
 float a=texture2D(tN,p.xz*.0053).r,b=texture2D(tN,p.xz*.037).g,e=texture2D(tN,p.xz*.31).b,e2=texture2D(tN,p.zx*1.3).b;
 vec3 sat=texture2D(tSat,gU+(vec2(a,b)-.5)*.0004).rgb;float lum=dot(sat,vec3(.3,.55,.15));
 vec3 g=sat*(.78+.44*a)*1.12;
 /* spring: valleys, fields and north slopes turn green */
 float gk=uGreen*smoothstep(.25,.75,a*.5+b*.35+cv.r*.6+cv.b*.35+(1.-smoothstep(.12,.42,lum))*.25);g=mix(g,mix(uGA,uGB,smoothstep(.35,.7,b*.6+e*.4))*(.7+lum*1.1),gk);
 /* gardens and weeds, as the picture shows them */
 float gG=0.;if(uGrn.z>0.){vec2 q=(p.xz-uGrn.xy)*uGrn.zw;if(q.x>0.&&q.x<1.&&q.y>0.&&q.y<1.){gG=smoothstep(.1,.75,texture2D(tGrn,q).r+(e-.5)*.35+(b-.5)*.2);vec3 gc=mix(uGA*vec3(.62,.8,.6),mix(uGA,uGB,.45)*1.05,smoothstep(.3,.75,b*.55+e*.45))*(.72+.5*e2);g=mix(g,gc,gG*.92);}}
 /* fields */
 if(cv.b>.2&&ds<2600.){vec2 q=mat2(.86,.5,-.5,.86)*p.xz/vec2(74.,46.);q.x+=.37*floor(q.y);vec2 id=floor(q),f=fract(q);float r=fract(sin(dot(id,vec2(12.98,78.2)))*43758.5),k=smoothstep(.2,.55,cv.b)*(1.-smoothstep(1700.,2600.,ds));vec3 fc=r<.4?mix(uGA,g,.35)*1.1:r<.75?vec3(.42,.33,.17)*(.7+.5*b):vec3(.2,.135,.085)*(.8+.5*b);
  float ln=.5+.5*sin((r<.5?q.x*74.:q.y*46.)*3.6);fc*=1.-.22*ln*smoothstep(110.,25.,ds);float bd=min(min(f.x,1.-f.x)*74.,min(f.y,1.-f.y)*46.);fc=mix(mix(uGA,vec3(.25,.2,.13),.5),fc,smoothstep(.5,2.2,bd+b));g=mix(g,fc,k*.8);}
 float nk=smoothstep(170.,60.,ds);g*=mix(1.,.52+.62*e+.34*e2,nr*(1.-nk*.8))*(.86+.28*b);
 vec2 r2=abs(N.x)>abs(N.z)?p.zy:p.xy;float ra=texture2D(tN,r2*vec2(.016,.035)).g,rb=texture2D(tN,r2*vec2(.12,.21)).b;
 vec3 rk=mix(sat*.8,mix(vec3(.21,.175,.15),vec3(.46,.4,.335),ra),.62)*(.5+.8*rb);rk*=.9+.1*sin(p.y*1.1+ra*15.+b*6.);
 float sl=N.y+(b-.5)*.16;gR=smoothstep(.86,.7,sl);vec3 c=mix(g,rk,gR);
 c=mix(c,vec3(.3,.262,.212)*(.72+.42*e+.14*a),smoothstep(.25,.7,cv.g)*.72*(1.-gR)*(1.-gG));
 float gv=1.-smoothstep(.6,4.6,vD+b*3.-1.);vec3 grv=mix(sat,vec3(.25,.21,.165),.6)*mix(.55+.55*e+.4*e2,.86+.3*e,nk);c=mix(c,grv,gv);
 /* what lies on the ground, from close by */
 gRg=.95;gD=vec3(0.);vec2 px=dFdx(p.xz),py=dFdy(p.xz);vec2 rx=dFdx(r2),ry=dFdy(r2);if(nk>0.){float gn=max(gG,gk*.9)*(1.-gv*.85)*(1.-gR),lA=gR>.5+(e-.5)*.5?20.:gv+(1.-smoothstep(.1,.5,a))*.35>.5+(e-.5)*.7?16.:cv.b>.42?19.:15.,lB=gn>.58+(b-.5)*.5?17.:18.;vec2 qa=lA>19.5?r2:p.xz,ax=lA>19.5?rx:px,ay=lA>19.5?ry:py;float sA=uL[int(lA)].x,sB=uL[int(lB)].x;
  vec3 A=pat(lA,qa*sA,ax*sA,ay*sA),A2=pat(lA,qa.yx*sA*.29+.37,ax.yx*sA*.29,ay.yx*sA*.29);A=mix(A,A2,.3+.4*smoothstep(12.,60.,ds));vec3 nA=textureGrad(tB,vec3(qa*sA,lA),ax*sA,ay*sA).rgb;float w=0.;
  if(gn>.04){vec3 B=pat(lB,p.xz*sB,px*sB,py*sB),B2=pat(lB,p.zx*sB*.31+.21,px.yx*sB*.31,py.yx*sB*.31);B=mix(B,B2,.25+.4*smoothstep(12.,60.,ds));w=smoothstep(.32,.62,gn+(dot(B,vec3(.33))-1.)*.22-(dot(A,vec3(.33))-1.)*.3+(e2-.5)*.16);vec3 nB=textureGrad(tB,vec3(p.xz*sB,lB),px*sB,py*sB).rgb;A=mix(A,B,w);nA=mix(nA,nB,w);}
  c*=mix(vec3(1.),clamp(A,.25,2.4),nk);gRg=mix(.95,clamp(nA.b*1.05,.5,1.),nk);gD=vec3((nA.rg*2.-1.)*nk*smoothstep(80.,14.,ds),lA>19.5?1.:0.);}
 float line=mix(395.,330.,uSnow);gS=smoothstep(line-55.,line+35.,p.y+(a-.5)*90.+N.z*-30.)*smoothstep(.5,.78,sl+(e-.5)*.1);
 gS=max(gS,uSnow*smoothstep(.55,.8,sl+(e-.5)*.15)*smoothstep(-.1,.4,b+e*.4+smoothstep(0.,7.,vD)*.35-.35+(p.y-80.)*.003));
 c=mix(c,vec3(.8,.84,.92)*(.9+.12*e),gS);c*=1.-.3*uWet*(1.-gS);diffuseColor.rgb=c;}`,
 rough:'roughnessFactor=mix(mix(gRg,.62,uWet*.6),.65,gS);',
 normal:`{vec3 p=vWp;vec2 q=abs(vOn.y)>.6?p.xz:(abs(vOn.x)>abs(vOn.z)?p.zy:p.xy);float a=texture2D(tN,q*.08).g,b=texture2D(tN,q*.08+vec2(.012,0.)).g,c=texture2D(tN,q*.08+vec2(0.,.012)).g,a2=texture2D(tN,q*.47).b,b2=texture2D(tN,q*.47+vec2(.01,0.)).b,c2=texture2D(tN,q*.47+vec2(0.,.01)).b;
 vec4 nm=texture2D(tNm,gU);vec3 nt=vec3(nm.r*2.-1.,0.,nm.g*2.-1.);nt.y=sqrt(max(1.-dot(nt.xz,nt.xz),.05));vec3 wn=normalize(mix(normalize(vOn),nt,gF*.8));
 float k=mix(mix(.9,1.9,gR),.35,gS)*(1.-gF);wn+=vec3((a-b)*1.3+(a2-b2)*.5,0.,(a-c)*1.3+(a2-c2)*.5)*k;if(gD.z<.5)wn+=vec3(gD.x,0.,gD.y)*(1.-gS*.7);else{vec2 g=abs(vOn.x)>abs(vOn.z)?vec2(0.,1.):vec2(1.,0.);wn+=vec3(gD.x*g.x,gD.y,gD.x*g.y)*(1.-gS*.7);}normal=normalize((viewMatrix*vec4(normalize(wn),0.)).xyz);}`});
LAND.userData.u=MU;

/* ── roads: u across, s along, hw half width (+100 in town), dn distance to the next junction ── */
const ROAD=std({roughness:.9,metalness:0,polygonOffset:true,polygonOffsetFactor:-2,polygonOffsetUnits:-2},{key:'road3',vhead:'attribute vec4 aR;attribute float aS;varying float vS;varying vec4 vR;varying float vC;varying vec2 vF;\n',vpos:'{vS=aS;float z=aR.z;vF=vec2(0.);if(z>350.){z-=400.;vF.x=1.;}if(z>150.){z-=200.;vF.y=1.;}vC=z>50.?1.:0.;vR=vec4(aR.xy,z>50.?z-100.:z,aR.w);}',head:ARR+`varying vec4 vR;varying float vC;varying vec2 vF;varying float vS;float rr;vec2 rN;
float bar(float d,float w){float f=fwidth(d);return (1.-smoothstep(w-f*.5,w+f,abs(d)))*min(1.,w*2.5/max(f,.0001));}`,
 color:`{float u=vR.x,s=vR.y,hw=vR.z,dn=vR.w,au=abs(u);vec2 q=vWp.xz;float ds=length(cameraPosition-vWp);float n=texture2D(tN,q*.021).r,g=texture2D(tN,q*.9).b,g2=texture2D(tN,q*3.1).b,n2=texture2D(tN,q*.075).g;
 bool big=hw>7.;float mk=smoothstep(0.,1.5,dn),pl=1.-step(.5,vF.y);
 float nk=smoothstep(150.,50.,ds);vec2 px=dFdx(q),py=dFdy(q);
 /* paved, or trodden soil: broken edges between the two */
 float so=smoothstep(.42,.58,vS+(n2-.5)*.5+(g-.5)*.22);float dirt=0.;
 vec3 c=mix(vec3(.088,.087,.088),vec3(.150,.140,.124),vF.y*.85)*(.78+.40*n);rN=vec2(0.);float rg0=.9;
 {vec3 sc=vec3(.285,.205,.135)*(.80+.34*n+.12*n2);c=mix(c,sc,so);}
 if(nk>0.){float lA=so>.5?(g*.6+n2*.55>.62?16.:15.):(vF.y>.5||n2>.66?1.:0.),sA=uL[int(lA)].x;vec3 A=pat(lA,q*sA,px*sA,py*sA),A2=pat(lA,q.yx*sA*.27+.4,px.yx*sA*.27,py.yx*sA*.27);A=mix(A,A2,.3+.35*smoothstep(10.,60.,ds));c*=mix(vec3(1.),clamp(A,.3,2.2),nk);vec3 nA=textureGrad(tB,vec3(q*sA,lA),px*sA,py*sA).rgb;rN=(nA.rg*2.-1.)*nk*smoothstep(70.,12.,ds)*(so>.5?1.:.8);rg0=mix(.9,clamp(nA.b*1.04,.55,1.),nk);}
 else c*=mix(1.,.62+.42*g+.36*g2,smoothstep(120.,8.,ds));
 /* wheel tracks, patches, cracks */
 float lw=big?3.6:hw*.5+.5;float lane=abs(fract(u/lw+(big?0.:.0))-.5)*lw;float tr=smoothstep(.5,.0,abs(lane-.8))*mk;c*=1.-.2*tr*(1.-so);c*=1.-.22*smoothstep(.25,0.,lane)*n2*mk;c=mix(c,vec3(.25,.18,.12)*(.8+.3*g),tr*so*.35);
 vec2 pc=floor(vec2(u*.55,s*.12));float pr=fract(sin(dot(pc,vec2(41.3,17.7)))*4375.5);c*=1.-.24*step(.93,pr)*mk*(1.-so);
 /* dust gathers along the kerb */dirt=vC*smoothstep(1.5,.0,hw-au+(n2-.5)*1.2+(g-.5)*.6)*(1.-so);c=mix(c,vec3(.27,.22,.165)*(.72+.4*g),dirt*.62);
 float cr=smoothstep(.022,.0,abs(texture2D(tN,q*.034).g-.52))*step(.5,n2)+smoothstep(.02,0.,abs(texture2D(tN,q*.11).r-.5))*step(.7,n2)*.7;c*=1.-.36*cr*smoothstep(.35,.7,g)*(1.-so);
 float wear=(.55+.45*smoothstep(.2,.55,g+n*.35))*(1.-dirt*.7)*(1.-so);vec3 wh=vec3(.7),ye=vec3(.72,.42,.045);
 float ed=bar(au-hw+.55,.07);float ctr=big?max(bar(au-.16,.06),0.):bar(u,.065)*smoothstep(0.,.08,.33-abs(fract(s/12.)-.5));float ln=big?bar(au-3.95,.06)*smoothstep(0.,.08,.33-abs(fract(s/14.)-.5)):0.;
 ed*=pl;ctr*=pl;float paint=max(ed*mk,ln*mk);c=mix(c,wh,paint*wear);c=mix(c,big?ye:wh,ctr*mk*wear);
 float zb=vC*step(-3.6,dn)*step(dn,-.8)*step(au,hw-.7)*(1.-vF.x)*smoothstep(.02,.1,abs(fract(u/1.1)-.5)-.22);c=mix(c,wh,zb*wear);
 float stop=step(-.3,dn)*step(dn,.15)*step(.25,u*1.)*step(au,hw-.6);c=mix(c,wh,stop*wear*vC*pl);
 /* crumbling edge */
 float sh=smoothstep(hw-.55,hw+.05,au+(n2-.5)*.7)*(1.-vC);c=mix(c,vec3(.22,.185,.14)*(.6+.6*g),sh*.85);
 float ice=uSnow*smoothstep(.42,.72,n2*.55+n*.35+smoothstep(hw*.45,hw,au)*.5-tr*.3);c=mix(c,vec3(.62,.67,.74),ice*.85);
 float pud=uWet*smoothstep(.36,.6,n*.7+n2*.4);rr=mix(rg0-.1*tr*(1.-so),.62,uWet*.8);rr=mix(rr,.06,pud*(1.-uSnow*.6));rr=mix(rr,.5,max(paint,zb)*.4);c*=1.-.25*uWet*(1.-ice);diffuseColor.rgb=c;}`,
 rough:'roughnessFactor=rr;',
 normal:`{vec2 q=vWp.xz;float a=texture2D(tN,q*.9).b,b=texture2D(tN,q*.9+vec2(.006,0.)).b,c=texture2D(tN,q*.9+vec2(0.,.006)).b;float k=.4*(1.-uWet*.85);normal=normalize(normal+(viewMatrix*vec4((a-b)*k+rN.x*(1.-uWet*.6),0.,(a-c)*k+rN.y*(1.-uWet*.6),0.)).xyz);}`,
 emis:`if(vC>.5&&vF.y<.5&&uNight>.3){float z=mod(vR.y,68.),a=z-34.,b=min(z,68.-z);float sd=vR.x;float l=exp(-(a*a)/80.-pow(sd+vR.z-2.5,2.)/40.)+exp(-(b*b)/80.-pow(sd-vR.z+2.5,2.)/40.);totalEmissiveRadiance+=diffuseColor.rgb*vec3(1.,.74,.42)*l*5.*smoothstep(.3,.9,uNight);}`});

/* ── buildings: aW = bays, floors, id, kind ── */
/* shop names, painted once the fonts are in */
const shopC=document.createElement('canvas');shopC.width=shopC.height=1024;const shopT=new T.CanvasTexture(shopC);shopT.anisotropy=8;U.tShop={value:shopT};
export function shopNames(){const k=shopC.getContext('2d');k.fillStyle='#000';k.fillRect(0,0,1024,1024);k.fillStyle='#fff';k.textAlign='center';k.textBaseline='middle';k.direction='rtl';['نانەواخانە','دەرمانخانە','چایخانە','چێشتخانەی چیا','جلوبەرگی نەورۆز','مۆبایل سێنتەر','زێڕینگری ژیان','سوپەرمارکێت','کتێبخانەی نالی','سەرتاشخانە','شیرینی هەنار','کەبابی هەولێر','گوڵفرۆشی ڤیان','میوە و سەوزە','پێڵاوی زاگرۆس','ئۆتۆ سێرڤس'].forEach((n,i)=>{let f=74;do k.font=`${i%3?'800':'700'} ${f}px ${i%3?'Vazirmatn':'Marhey'}`;while(k.measureText(n).width>470&&--f>30);k.fillText(n,256+(i%2)*512,(i>>1)*128+66)});shopT.needsUpdate=true}
const townM=(key,h1,h2)=>std({roughness:.9,metalness:0},{key,vhead:'attribute vec4 aW;varying vec4 vW;\n',vpos:'vW=aW;',head:'varying vec4 vW;uniform sampler2D tShop;float gW,gRo,gM;/* metres along the wall */float wU(){vec3 n=normalize(vOn);return abs(n.y)>.5?vWp.x+vWp.z:dot(vWp.xz,normalize(vec2(n.z,-n.x)));}float hh(float a,float b){return fract(sin(a*12.9898+b*78.233)*43758.5453);}',
 color:`{float id=floor(vW.z*997.+.5)/997.,k=floor(vW.w*4.+.5)/4.;vec3 p=vWp;float wu=wU();gW=0.;gRo=.9;gM=0.;float ds=length(cameraPosition-p);float st=texture2D(tN,vec2(wu,p.y)*.17).g,sf=texture2D(tN,vec2(wu,p.y)*.9).b;
 float i5=floor(id*5.);vec3 w=i5<1.?vec3(.6,.5,.37):i5<2.?vec3(.66,.6,.5):i5<3.?vec3(.5,.34,.24):i5<4.?vec3(.7,.66,.6):vec3(.56,.45,.31);w*=.82+.3*hh(id,3.);
 vec3 c=w*(.68+.34*st+.2*(sf-.5));bool tower=false;float kk=k;if(k>9.&&k<11.){tower=true;kk=k-10.;}
 if(kk<.75){vec2 q=vW.xy,f=fract(q),ic=floor(q);bool top=q.y>floor(vW.y+1.)+9.;
  if(kk>.25&&q.y<1.){/* shops */float r=hh(ic.x,id*91.);vec3 s=r<.25?vec3(.5,.06,.05):r<.45?vec3(.04,.2,.42):r<.6?vec3(.05,.3,.16):r<.8?vec3(.6,.42,.06):vec3(.45);
   if(f.y>.76){c=s*.75;vec2 su=vec2((f.x-.5)*1.12+.5,(f.y-.77)/.22);float cell=floor(hh(ic.x+3.,id*53.)*16.);vec2 o=vec2(mod(cell,2.),7.-floor(cell*.5));float tx=su.x>0.&&su.x<1.&&su.y>0.&&su.y<1.?textureGrad(tShop,(su+o)*vec2(.5,.125),dFdx(q)*vec2(.56,.57),dFdy(q)*vec2(.56,.57)).r:0.;c=mix(c,vec3(.9),tx);if(f.y<.78||f.y>.985)c*=.45;gW=.25+tx*.5;}
   else if(abs(f.x-.5)<.44){bool open=hh(ic.x,id*37.)>.35;if(open){vec2 gd=vec2(f.x*13.,f.y*9.),gi=floor(gd),gf=fract(gd);float gh=hh(gi.x+ic.x*17.,gi.y+id*77.);vec3 it=mix(vec3(.4,.12,.07),mix(vec3(.45,.36,.12),vec3(.12,.25,.3),step(.6,gh)),step(.3,gh));float on=step(gf.y,.35+.5*hh(gi.x,gi.y+id*5.))*step(.1,gf.x)*step(.12,gf.y)*step(.1,gh);c=mix(vec3(.035,.038,.04),it*.5,on*smoothstep(45.,18.,ds)+(1.-smoothstep(18.,45.,ds))*0.);c=mix(c,vec3(.09,.075,.055),smoothstep(18.,45.,ds));if(gf.y<.12)c=mix(vec3(.1,.085,.07),c,smoothstep(18.,45.,ds));if(f.x>.62&&f.x<.86)c=mix(c,vec3(.03,.035,.04),.75);gRo=.12;gW=.16+1.5*dot(c,vec3(.33));if(abs(f.x-.62)<.012||abs(f.x-.86)<.012||abs(f.x-.07)<.012||f.y<.05||f.y>.735){c=vec3(.42,.43,.44);gRo=.4;gW=0.;}}else{c=vec3(.33,.35,.36)*(.7+.3*step(.3,fract(f.y*16.)));gRo=.5;gM=.4;}}else c=w*.6;}
  else if(tower){vec2 g=abs(f-.5);c=mix(vec3(.02,.045,.07),vec3(.05,.09,.12),hh(ic.x,ic.y+id*9.));gRo=.08;gM=.5;gW=step(.55,hh(ic.x*3.1+id*50.,ic.y))*.6;if(max(g.x-.45,g.y-.4)>0.){c=vec3(.42,.43,.44);gRo=.4;gW=0.;}}
  else{float r=hh(ic.x+id*31.,ic.y);vec2 hs=hh(id,8.)<.5?vec2(.27,.26):vec2(.2,.31);vec2 g=abs(f-vec2(.5,.52));float d=max(g.x-hs.x,g.y-hs.y);
   if(ic.y<1.&&hh(ic.x,id*17.)<.18){d=max(abs(f.x-.5)-.2,f.y-.68);if(d<0.){c=vec3(.16,.07,.035)*(.7+.5*sf);if(abs(f.x-.5)<.01)c*=.3;}else if(d<.03)c=w*1.25;}
   else if(d<0.){c=vec3(.018,.028,.036);gRo=.07;gW=step(.42,r);if(r>.75)c=mix(c,vec3(.45,.4,.33),.5*step(.5,fract(f.x*1.+.27)));if(abs(g.x)<.013||abs(f.y-.6)<.01||d>-.022){c=vec3(.55,.56,.56);gRo=.4;gW=0.;}}
   else if(d<.05)c=w*1.28*(.8+.2*st);
   if(f.y>.965||f.y<.02)c*=.7;if(hh(ic.x,ic.y*3.+id*7.)>.8&&abs(f.x-.88)<.09&&abs(f.y-.4)<.07){c=vec3(.6)*(.75+.25*step(.5,fract(f.y*40.)));}}
  c*=1.-.35*smoothstep(.35,.0,q.y)*(.5+st);c*=1.-.16*smoothstep(.55,.8,st);}
 else if(kk<1.5){c=mix(vec3(.4,.35,.29),vec3(.5,.47,.42),hh(id,2.))*(.62+.4*st+.25*sf);}
 else if(kk<2.5){float r=hh(id*57.,1.);c=r<.35?vec3(.62,.65,.68):r<.6?vec3(.05,.17,.4):r<.8?vec3(.5,.07,.05):vec3(.62,.6,.55);gM=r<.35?.8:0.;gRo=.32;}
 else if(kk<3.5){c=w*(.7+.3*st);}
 else if(kk<5.5){c=mix(vec3(.02,.25,.32),vec3(.03,.34,.38),step(.5,fract(vW.x*3.)))*(.8+.4*st);if(abs(fract(vW.y*.9)-.5)<.05)c=vec3(.55,.42,.12);gRo=.25;}
 else if(kk<6.5){c=vec3(.3,.31,.32);gRo=.5;}
 else if(kk<7.5){c=vec3(.66,.6,.48)*(.75+.3*st);float b=fract(vW.y*.22);if(b>.86)c=vec3(.03,.27,.33);gRo=.6;}

 else if(kk>12.5){vec2 q=vW.xy;float r=hh(id*91.,kk),big=1.-smoothstep(14.,55.,ds);vec3 P=r<.17?vec3(.05,.2,.11):r<.34?vec3(.05,.13,.27):r<.52?vec3(.2,.1,.05):r<.68?vec3(.3,.31,.32):r<.84?vec3(.52,.48,.38):vec3(.05,.05,.055);
  if(kk<14.5){float b=abs(fract(q.x*7.)-.5);c=vec3(.6,.56,.48);if(q.y>.12&&q.y<.86){/*HOLE1*/if(b>.27)c*=.18;}else c*=1.1;}
  else if(kk<15.5){/* gate */vec2 f=fract(q*vec2(1.,1.)),g=abs(f-.5);c=P*(.85+.3*st);gM=.35;gRo=.42;float fr=max(smoothstep(.455,.47,g.x),smoothstep(.46,.475,g.y));vec2 h=abs(fract(f*vec2(2.,4.))-.5);float em=smoothstep(.36,.4,max(h.x,h.y));c=mix(c,mix(P*1.7+.02,vec3(.55,.4,.12),step(.6,hh(id,4.))),max(fr*.7,em*big*.45));if(abs(q.x-1.)<.012)c*=.2;if(f.y>.76&&f.y<.95&&big>.0){float v=abs(fract(f.x*9.)-.5);c=mix(c,v>.32?P*1.5:vec3(.02),.8*big);}}
  else if(kk<16.5){/* yard wall */float k2=hh(id,6.);if(k2<.45){c=vec3(.36,.355,.34)*(.7+.4*st+.2*(sf-.4));vec2 b=vec2(q.x*2.5+step(1.,mod(q.y*5.,2.))*.5,q.y*5.);vec2 bf=abs(fract(b)-.5);c*=.93+.14*hh(floor(b.x),floor(b.y));c*=1.-.38*max(smoothstep(.465,.49,bf.x),smoothstep(.43,.48,bf.y))*big;}else if(k2<.8){c=w*(.72+.32*st);c*=1.-.3*smoothstep(.5,.0,q.y)*st*1.6;}else{c=vec3(.5,.43,.32)*(.7+.35*st);vec2 b=vec2(q.x*1.6+step(1.,mod(q.y*3.4,2.))*.5,q.y*3.4);vec2 bf=abs(fract(b)-.5);c*=.85+.3*hh(floor(b.x)+id*7.,floor(b.y));c=mix(c,vec3(.62,.6,.56),max(smoothstep(.45,.48,bf.x),smoothstep(.42,.46,bf.y))*big*.7);}}
  else if(kk<17.5){vec2 f=fract(q),g=abs(fract(f*vec2(2.,3.))-.5);vec3 d=r<.4?vec3(.2,.09,.04):r<.7?vec3(.55,.54,.5):vec3(.09,.1,.11);c=d*(.8+.3*sf);c*=1.-.45*smoothstep(.36,.42,max(g.x,g.y))*big;gRo=.45;}
  else if(kk<18.5){c=(hh(id,2.)<.5?vec3(.38,.4,.42):vec3(.08,.2,.34))*(.75+.35*st);c*=.8+.25*sin(q.x*18.);gM=.35;gRo=.45;c=mix(c,vec3(.27,.13,.06),smoothstep(.6,.8,st)*.5);}
  else if(kk<19.5)c=vec3(.36,.34,.31)*(.65+.35*st+.2*(sf-.4));
  else if(kk<20.5){c=mix(vec3(.44,.42,.38),vec3(.45,.36,.28),step(.6,hh(id,9.)))*(.7+.3*st);if(normalize(vOn).y>.5){vec2 b=p.xz*2.5;vec2 bf=abs(fract(b)-.5);c*=.9+.16*hh(floor(b.x),floor(b.y));c*=1.-.28*smoothstep(.455,.485,max(bf.x,bf.y))*big;}gRo=.7;}
  else if(kk<21.5){vec3 a=r<.3?vec3(.45,.05,.05):r<.6?vec3(.05,.17,.4):r<.8?vec3(.05,.27,.13):vec3(.55,.33,.05);c=mix(a,vec3(.68),step(.5,fract(q.x*1.5))*step(.35,hh(id,3.)))*(.8+.25*st);}
  else if(kk<22.5){c=(r<.5?vec3(.35,.22,.1):r<.75?vec3(.05,.2,.4):vec3(.5,.07,.05))*(.75+.3*sf);c*=1.-.5*step(.72,fract(q.y*3.))*big;}
  else if(kk<23.5){float e=texture2D(tN,p.xz*.5).b,e2=texture2D(tN,p.zx*1.9).b;c=mix(vec3(.075,.15,.035),vec3(.17,.21,.06),smoothstep(.35,.75,e*.6+st*.4))*(.55+.55*e2);}
  else if(kk<24.5){float e2=texture2D(tN,p.zx*1.9).b;c=mix(vec3(.05,.17,.045),vec3(.07,.22,.06),step(5.,mod(q.x,10.)))*(.7+.4*e2);c=mix(c,vec3(.2,.17,.09),smoothstep(.62,.8,texture2D(tN,p.xz*.05).g)*.35);}
  else if(kk<25.5){c=vec3(.07,.075,.08);gM=.5;gRo=.45;}
  else if(kk<26.5){c=vec3(.66,.64,.6)*(.82+.22*st);gRo=.6;}
  else if(kk<27.5){c=vec3(.72);/*HOLE2*/}
  else if(kk<28.5){c=vec3(.8);gRo=.2;gW=2.;}
  else if(kk<29.5){c=vec3(.1,.098,.095)*(.7+.35*st+.4*(sf-.3));vec2 b=vec2(fract(q.x/2.3),q.y);if(abs(b.x-.02)<.022&&q.y>4.)c=vec3(.5);}
  else if(kk<30.5){c=vec3(.6,.4,.12);gM=.8;gRo=.25;}
  else if(kk<32.5){c=(kk<31.5?vec3(.62,.63,.64):vec3(.06,.2,.42))*(.8+.25*st);gRo=.4;gM=kk<31.5?.6:0.;c*=.92+.1*sin(p.y*30.)*big;}
  else if(kk<33.5){c=vec3(.6,.61,.62)*(.85+.2*st);gRo=.4;}
  else if(kk<34.5){vec2 f=q-vec2(.38,.5);float d=length(f*vec2(.85,.6));c=vec3(.66,.65,.6)*(.85+.2*st);if(d<.25)c=vec3(.07)*(1.+1.2*step(.5,fract(d*34.))*big);}
  else if(kk<35.5){vec2 b=p.xz*9.,i2=floor(b);float d=length(fract(b)-.5);vec3 a=r<.3?vec3(.5,.06,.03):r<.55?vec3(.6,.25,.03):r<.8?vec3(.15,.3,.05):vec3(.55,.42,.06);c=a*(.6+.7*hh(i2.x,i2.y))*smoothstep(.62,.2,d);}
  else c=vec3(.5,.46,.4)*(.72+.32*st+.2*(sf-.4));}
 else if(kk<11.5&&kk>10.5){c=vec3(.52,.37,.23)*(.66+.36*st+.25*(sf-.4));vec2 bq=vec2((wu)*2.2+step(.5,fract(p.y*2.5))*.5,p.y*5.);vec2 bf=abs(fract(bq)-.5);c*=1.-.25*smoothstep(.42,.49,max(bf.x*.6+.18,bf.y))*smoothstep(60.,12.,ds);vec2 f=fract(vW.xy)-vec2(.5,.5);if(normalize(vOn).y<.5&&vW.y>1.&&abs(f.x)<.16&&f.y<.2+.12*sqrt(max(0.,1.-f.x*f.x*39.))&&f.y>-.22){c=vec3(.025,.02,.018);gW=.8;gRo=.3;}}
 else{c=vec3(.7,.64,.52)*(.74+.3*st);vec2 f=fract(vW.xy)-vec2(.5,.4);if(normalize(vOn).y<.5&&vW.y<2.&&abs(f.x)<.2&&f.y<.2+.2*sqrt(max(0.,1.-f.x*f.x*25.))&&f.y>-.3){c=vec3(.02,.04,.05);gRo=.1;gW=.9;}else if(normalize(vOn).y<.5&&fract(vW.y)>.9)c=vec3(.03,.27,.33);}
 /* plaster grain, rain streaks and dust */
 if(gRo>.6&&gW<=0.){float nr=smoothstep(38.,5.,ds),g3=texture2D(tN,vec2(wu,p.y)*3.7).b,sk=texture2D(tN,vec2(wu*.17,p.y*.03)).r;c*=mix(1.,.8+.4*g3,nr*.8);if(abs(normalize(vOn).y)<.5)c*=1.-.17*smoothstep(.55,.9,sk)*(.4+.6*st);}
 c=mix(c,vec3(.8,.84,.9),uSnow*smoothstep(.5,.8,normalize(vOn).y)*.9);c*=1.-.2*uWet;diffuseColor.rgb=c;}`.replace('/*HOLE1*/',h1).replace('/*HOLE2*/',h2),
 rough:'roughnessFactor=mix(gRo,gRo*.7,uWet);metalnessFactor=gM;',
 normal:`{float ds=length(cameraPosition-vWp);if(gRo>.5&&ds<45.){vec3 n=normalize(vOn);vec2 q=abs(n.y)>.5?vWp.xz:vec2(wU(),vWp.y);float a=texture2D(tN,q*.9).b+.5*texture2D(tN,q*3.7).b,b=texture2D(tN,q*.9+vec2(.008,0.)).b+.5*texture2D(tN,q*3.7+vec2(.008,0.)).b,c=texture2D(tN,q*.9+vec2(0.,.008)).b+.5*texture2D(tN,q*3.7+vec2(0.,.008)).b;vec3 w=abs(n.y)>.5?vec3(a-b,0.,a-c):vec3((a-b)*n.z,a-c,(b-a)*n.x);normal=normalize(normal+(viewMatrix*vec4(w,0.)).xyz*.55*smoothstep(45.,8.,ds));}}`,
 emis:'totalEmissiveRadiance+=mix(vec3(1.,.66,.3),vec3(.8,.9,1.),step(.8,hh(vW.z,5.)))*gW*smoothstep(.35,.9,uNight)*1.05;'});
const TOWN=townM('town','',''),DETAIL=townM('detail','if(b>.27)discard;','if(max(abs(fract(q.x*6.)-.5),abs(fract(q.y*6.)-.5))<.46)discard;');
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
const LAMPM=std({color:0x3c4249,roughness:.5,metalness:.6},{key:'lamp',emis:'if(vOp.y>7.62&&vOp.y<7.83&&vOp.x>1.35&&normalize(vOn).y<-.4)totalEmissiveRadiance+=vec3(1.,.74,.42)*14.*step(.8,uNight);'});
const lampG=(()=>{const b=new Build();b.geo(new T.CylinderGeometry(.07,.12,7.8,8).translate(0,3.9,0),0);b.box(2.2,.07,.07,1,7.78,0,0,0,0,.04);b.box(.75,.1,.28,1.85,7.78,0,0);b.box(.4,.5,.4,0,.25,0,0);return b.done()})();
METAL.side=T.DoubleSide;
/* pre-rendered trees for the distance */
const IMP=new T.ShaderMaterial({uniforms:{...U,...T.UniformsUtils.clone(T.UniformsLib.fog),t:{value:null},uSunI:{value:3},uAmb:{value:1}},fog:true,vertexShader:`attribute vec4 iP;attribute float iK;varying vec2 q;varying float k,h;varying vec3 vWp;
 #include <fog_pars_vertex>
 void main(){vec4 w=modelMatrix*vec4(iP.xyz,1.);vec2 d=normalize(cameraPosition.xz-w.xz);w.xyz+=vec3(d.y,0.,-d.x)*position.x*iP.w*10.+vec3(0.,position.y*iP.w*13.,0.);vWp=w.xyz;q=vec2((position.x+.5+iK)/4.,position.y);k=iK;h=position.y;vec4 mvPosition=viewMatrix*w;gl_Position=projectionMatrix*mvPosition;
 #include <fog_vertex>
 }`,fragmentShader:`varying vec2 q;varying float k,h;varying vec3 vWp;uniform sampler2D t,tN;uniform vec3 uLeaf,uSunC,uTop,uMid,uGB;uniform float uSunI,uAmb,uSnow,uNight;
 #include <fog_pars_fragment>
 void main(){vec4 c=texture2D(t,q);if(c.a<.42)discard;float v=texture2D(tN,vWp.xz*.013).r;vec3 a=mix(uLeaf,mix(uLeaf,uGB,.5),smoothstep(.45,.8,v)*.6)*c.r/max(c.a,.3)*1.5;a=mix(a,vec3(.8,.84,.9),uSnow*smoothstep(.25,.9,h)*.6);
 vec3 l=uSunC*uSunI*.17*(.6+.7*h)+(uTop*.35+uMid*.65)*uAmb*.5;gl_FragColor=vec4(a*l,1.);
 #include <fog_fragment>
 }`});
const poleG=(()=>{const b=new Build();b.geo(new T.CylinderGeometry(.09,.15,8.4,7).translate(0,4.2,0),0);b.box(2.1,.13,.13,0,7.7,0,0);for(const x of[-.95,0,.95])b.box(.07,.2,.07,x,7.86,0,0);return b.done()})(),POLE=new T.MeshStandardMaterial({color:0x4a3524,roughness:.95}),WIRE=new T.LineBasicMaterial({color:0x15171a,transparent:true,opacity:.75}),POST=new T.MeshStandardMaterial({color:0x8d949b,roughness:.45,metalness:.7});
/* real mountains beyond the edge of a full-size map, drawn close to the eye at a small scale so that they never leave the view */
const FAR=new T.ShaderMaterial({uniforms:{...U,uDen:{value:.0002},uAmb:{value:1},uSunI:{value:3}},depthTest:false,depthWrite:false,vertexShader:'attribute vec3 aC;varying vec3 c,n;varying float d,h;void main(){c=aC;n=normal;vec3 r=position-cameraPosition;d=length(r);h=position.y;gl_Position=projectionMatrix*viewMatrix*vec4(cameraPosition+r*.3,1.);}',
 fragmentShader:`varying vec3 c,n;varying float d,h;uniform sampler2D tN;uniform vec3 uSunC,uSunD,uTop,uMid,uFog,uGA;uniform float uDen,uAmb,uSunI,uSnow,uGreen;void main(){vec3 N=normalize(n);float s=max(dot(N,uSunD),0.);vec3 a=c*c*1.15;a=mix(a,uGA*.8,uGreen*.25*(1.-smoothstep(300.,900.,h)));a=mix(a,vec3(.75,.8,.88),max(uSnow*.85,smoothstep(1500.,2100.,h)*.5)*smoothstep(.35,.75,N.y));vec3 l=uSunC*uSunI*s*.32+(uTop*.4+uMid*.6)*uAmb*.55;float x=d*uDen;gl_FragColor=vec4(mix(a*l,uFog,1.-exp(-min(x*x,.35+.18*x))),1.);}`});
const TS=256,KN=['oak','pine','poplar','bush','rock'];

export class World{
  parts(){return{lamp:[lampG,LAMPM],pole:[poleG,POLE]}}
  constructor(gfx){this.g=gfx;this.sc=gfx.scene;this.root=new T.Group();this.sc.add(this.root);this.nodes=new Map();this.tiles=new Map();this.inbox=[];this.pend=new Set();this.R=1000;this.dt=1;this.nr=[235,430];this.near=0;this.dr=190;this.hn=110;this.f=0;WATER.userData.u={uFogM:U.uFog}}
  async load(say,dir=''){
    const get=async(f,k)=>{const r=await fetch('map/'+dir+f);if(!r.ok)throw Error(f);return r[k]()};
    const[meta,h,cover,roads,rivers,src,img]=await Promise.all([get('map.json','json'),get('h.bin','arrayBuffer'),get('cover.bin','arrayBuffer'),get('roads.bin','arrayBuffer'),get('rivers.bin','arrayBuffer'),Promise.all(['js/homes.js','js/map.js'].map(f=>fetch(f).then(r=>r.text()))).then(a=>a.join('\n').replace(/^import .*$/gm,'').replace(/export function/g,'function')),new Promise((y,n)=>{const i=new Image();i.onload=()=>y(i);i.onerror=n;i.src='map/'+dir+'sat.jpg'})]);const houses=meta.city?await get('houses.json','json'):null,far=meta.city?await get('far.bin','arrayBuffer'):null;this.clear();const gi=meta.city&&meta.city.green?await new Promise(y=>{const i=new Image();i.onload=()=>y(i);i.onerror=()=>y(null);i.src='map/'+dir+'green.jpg'}):null;
    this.city=!!meta.city;const Q=new Int16Array(h),{W,H,C}=meta;for(let j=0;j<H;j++){let v=0;for(let i=0;i<W;i++)Q[j*W+i]=v+=Q[j*W+i]}say(.4);
    const D={meta,h:Q,cover:new Uint8Array(cover),roads:new Float32Array(roads),rivers:new Float32Array(rivers),houses};this.houses=houses;this.meta=meta;this.m=makeMap(D);this.img=img;say(.6);
    /* the satellite picture, with the roads drawn in for the far view */
    const cv=document.createElement('canvas'),up=meta.city?4:1;cv.width=W*up;cv.height=H*up;const k=cv.getContext('2d');k.scale(up,up);k.drawImage(img,0,0,W,H);if(houses){for(const h of houses){k.save();k.translate((h[0]-meta.x0)/C,(h[1]-meta.z0)/C);k.rotate(h[2]);k.fillStyle='#8c8274';k.fillRect((h[10]-h[5]/2)/C,(h[7]-h[6]/2)/C,h[5]/C,h[6]/C);k.restore()}}k.lineJoin='round';const R=D.roads;for(const e of this.m.E){k.strokeStyle='rgba(74,72,72,.75)';k.lineWidth=e.hw*2/C;k.beginPath();for(let i=e.o;i<e.o+e.n;i++)k.lineTo((R[i*4]-meta.x0)/C,(R[i*4+1]-meta.z0)/C);k.stroke()}
    const t=MU.tSat.value=new T.CanvasTexture(cv);t.flipY=false;t.colorSpace=T.SRGBColorSpace;t.anisotropy=4;t.wrapS=t.wrapT=T.ClampToEdgeWrapping;
    const nm=new Uint8Array(W*H*4);for(let j=0;j<H;j++)for(let i=0;i<W;i++){const a=j*W+i,x=(Q[j*W+Math.max(i-1,0)]-Q[j*W+Math.min(i+1,W-1)])*.05,z=(Q[Math.max(j-1,0)*W+i]-Q[Math.min(j+1,H-1)*W+i])*.05,l=Math.hypot(x,z,2*C);nm[a*4]=(x/l*.5+.5)*255;nm[a*4+1]=(z/l*.5+.5)*255;nm[a*4+3]=255}
    const cc=new Uint8Array(W/2*H/2*4);for(let i=0;i<W*H/4;i++){cc[i*4]=D.cover[i*3];cc[i*4+1]=D.cover[i*3+1];cc[i*4+2]=D.cover[i*3+2];cc[i*4+3]=255}
    const dt=(a,w,h)=>{const t=new T.DataTexture(a,w,h);t.magFilter=T.LinearFilter;t.minFilter=T.LinearMipmapLinearFilter;t.generateMipmaps=true;t.anisotropy=4;t.needsUpdate=true;return t};MU.tNm.value=dt(nm,W,H);MU.tCov.value=dt(cc,W/2,H/2);this.gn=null;MU.uGrn.value.set(0,0,0,0);if(gi){const B=meta.city.green,c=document.createElement('canvas');c.width=gi.width;c.height=gi.height;const k=c.getContext('2d',{willReadFrequently:true});k.drawImage(gi,0,0);this.gn={d:k.getImageData(0,0,c.width,c.height).data,w:c.width,h:c.height,b:B};const t=MU.tGrn.value=new T.CanvasTexture(c);t.flipY=false;t.anisotropy=4;t.wrapS=t.wrapT=T.ClampToEdgeWrapping;MU.uGrn.value.set(B[0],B[1],1/(B[2]-B[0]),1/(B[3]-B[1]))}MU.uMap.value.set(meta.x0,meta.z0,1/(W*C),1/(H*C));say(.8);
    /* background workers */
    this.wk=[];try{const url=URL.createObjectURL(new Blob([src+';let M;onmessage=e=>{const d=e.data;if(d.D){M=makeMap(d.D);return}const r=d.t===2?M.near2(d.x,d.z,'+TS+'):d.t?M.tile(d.x,d.z,'+TS+'):M.chunk(d.x,d.z,d.s,32);r.key=d.key;const L=[];for(const o of[r,r.b,r.r,r.w,r.l,r.tr,r.c0,r.d0,r.f0,r.n0])if(o)for(const k in o)if(ArrayBuffer.isView(o[k])&&o[k].length)L.push(o[k].buffer);postMessage(r,L)}'],{type:'text/javascript'}));
      for(let i=0;i<2;i++){const w=new Worker(url);w.n=0;w.onmessage=e=>{w.n--;this.inbox.push(e.data)};w.onerror=()=>{this.wk=[];this.pend.clear()};w.postMessage({D});this.wk.push(w)}}catch(e){this.wk=[]}
    for(const l of this.m.lakes){const v=a=>a.map(([x,z])=>new T.Vector2(x-l.b[0],z-l.b[1])),s=v(l.r),hs=l.i.map(v),f=T.ShapeUtils.triangulateShape(s,hs),all=[...s,...hs.flat()],g=new T.BufferGeometry(),p=[],n=[];for(const q of all){p.push(q.x,0,q.y);n.push(0,1,0)}g.setAttribute('position',new T.Float32BufferAttribute(p,3));g.setAttribute('normal',new T.Float32BufferAttribute(n,3));const ix=[];for(const[a,b,c]of f){const A=all[a],B=all[b],C_=all[c],cr=(B.x-A.x)*(C_.y-A.y)-(B.y-A.y)*(C_.x-A.x);cr>0?ix.push(a,c,b):ix.push(a,b,c)}g.setIndex(ix);const e=new T.Mesh(g,WATER);e.position.set(l.b[0],l.h,l.b[1]);this.sc.add(e);this.lk.push(e)}
    if(far)this.mountains(far,meta.city.farR);if(!this.gr){this.bake();this.grassInit()}this.grassMap();if(!this.props){await loadMats(this.g);this.props=new Props(this.sc);this.props.f=this.pf||1}say(1);
  }
  /* forget the map that is loaded now */
  clear(){if(this.props)this.props.clear();for(const[k,o]of[...this.tiles])this.drop(k,o);for(const q of this.nodes.values()){this.root.remove(q.m);q.m.geometry.dispose()}this.nodes.clear();for(const l of this.lk||[]){this.sc.remove(l);l.geometry.dispose()}this.lk=[];for(const w of this.wk||[])w.terminate();this.wk=[];this.inbox=[];this.pend.clear();this.want=null;if(this.fm){this.sc.remove(this.fm);this.fm.geometry.dispose();this.fm=null}for(const k of['tSat','tNm','tCov','tGrn'])if(MU[k].value){MU[k].value.dispose();MU[k].value=null}if(this.gk)this.gk.fill(1e9)}
  mountains(buf,[r0,r1]){const A=256,B=30,H=new Int16Array(buf,0,A*B),C=new Uint8Array(buf,A*B*2),p=[],c=[],I=[];for(let i=0;i<A;i++)for(let j=0;j<B;j++){const r=r0*(r1/r0)**(j/(B-1)),a=i/A*Math.PI*2,k=i*B+j;p.push(Math.sin(a)*r,H[k],-Math.cos(a)*r);c.push(C[k*3]/255,C[k*3+1]/255,C[k*3+2]/255)}for(let j=B-2;j>=0;j--)for(let i=0;i<A;i++){const a=i*B+j,b=((i+1)%A)*B+j;I.push(a,b,a+1,b,b+1,a+1)}
    const g=new T.BufferGeometry();g.setAttribute('position',new T.Float32BufferAttribute(p,3));g.setAttribute('aC',new T.Float32BufferAttribute(c,3));g.setIndex(I);g.computeVertexNormals();FAR.side=T.DoubleSide;this.fm=new T.Mesh(g,FAR);this.fm.frustumCulled=false;this.fm.renderOrder=-9;this.sc.add(this.fm)}
  /* photograph each tree once, for use as a flat picture far away */
  bake(){const r=this.g.r,S=192,rt=new T.WebGLRenderTarget(S*4,S,{type:T.UnsignedByteType,generateMipmaps:true,minFilter:T.LinearMipmapLinearFilter}),sc=new T.Scene(),cam=new T.OrthographicCamera(-5,5,13,0,.1,60);cam.position.set(0,0,30);sc.add(new T.HemisphereLight(0xffffff,0x555555,3));const s=new T.DirectionalLight(0xffffff,2.2);s.position.set(2,5,3);sc.add(s);
    const sv=[U.uLeaf.value.clone(),U.uGB.value.clone(),U.uSnow.value];U.uLeaf.value.set(.5,.5,.5);U.uGB.value.set(.5,.5,.5);U.uSnow.value=0;r.setRenderTarget(rt);r.setClearColor(0,0);r.clear();r.autoClear=false;rt.scissorTest=true;
    KN.slice(0,4).forEach((k,i)=>{const e=new T.Mesh(VEG[k],TREE);sc.add(e);rt.viewport.set(i*S,0,S,S);rt.scissor.set(i*S,0,S,S);r.setRenderTarget(rt);r.render(sc,cam);sc.remove(e)});r.autoClear=true;r.setRenderTarget(null);U.uLeaf.value.copy(sv[0]);U.uGB.value.copy(sv[1]);U.uSnow.value=sv[2];IMP.uniforms.t.value=rt.texture}
  /* ── terrain quadtree ── */
  ask(o){if(this.pend.has(o.key))return;const w=this.wk.length?this.wk[o.t?this.wk.length-1:0]:null;if(w){if(w.n>=(o.t?2:6))return;w.n++;this.pend.add(o.key);w.postMessage(o)}else if(!this.wk.length&&this.budget-->0){const r=o.t===2?this.m.near2(o.x,o.z,TS):o.t?this.m.tile(o.x,o.z,TS):this.m.chunk(o.x,o.z,o.s,32);r.key=o.key;this.inbox.push(r);this.pend.add(o.key)}}
  node(x,z,s){const key=s+'_'+x+'_'+z,n=this.nodes.get(key);if(n){n.f=this.f;return n}this.want.push([Math.hypot(x+s/2-this.px,z+s/2-this.pz)-s*3,{key,x,z,s}]);return null}
  pick(x,z,s){const n=this.node(x,z,s);if(!n)return false;const dx=Math.max(x-this.px,0,this.px-x-s),dz=Math.max(z-this.pz,0,this.pz-z-s),d=Math.hypot(dx,dz);
    if(s>128&&d<s*(s>1000?1.7:1.25)*this.dt){const h=s/2,c=[[x,z],[x+h,z],[x,z+h],[x+h,z+h]].map(([a,b])=>this.node(a,b,h));if(c.every(Boolean)){for(const q of c)this.pick(q.x,q.z,q.s);return true}}
    this.show.push(n);return true}
  addNode(r){const[s,x,z]=r.key.split('_').map(Number),g=new T.BufferGeometry(),ib=new T.InterleavedBuffer(r.A,4);g.setAttribute('position',new T.BufferAttribute(r.P,3));g.setAttribute('normal',new T.InterleavedBufferAttribute(ib,3,0,true));g.setAttribute('aD',new T.InterleavedBufferAttribute(ib,1,3,true));g.setIndex(this.idx||(this.idx=this.index()));const h=(r.hi-r.lo)/2;g.boundingSphere=new T.Sphere(new T.Vector3(s/2,h,s/2),Math.hypot(s*.71,h)+4);
    const m=new T.Mesh(g,LAND);m.position.set(x,r.lo,z);m.receiveShadow=s<=256;m.castShadow=s<=128;m.visible=false;m.matrixAutoUpdate=false;m.updateMatrix();this.root.add(m);this.nodes.set(r.key,{x,z,s,m,f:this.f})}
  index(){const n=32,w=n+1,I=[];for(let j=0;j<n;j++)for(let i=0;i<n;i++){const a=j*w+i;(i+j)%2?I.push(a,a+w,a+1,a+1,a+w,a+w+1):I.push(a,a+w,a+w+1,a,a+w+1,a+1)}let b=w*w;const e=[i=>i,i=>n*w+i,i=>i*w,i=>i*w+n];e.forEach((f,k)=>{for(let i=0;i<n;i++){const a=f(i),c=f(i+1),p=b+i,q=b+i+1;(k===0||k===3)?I.push(a,c,p,c,q,p):I.push(a,p,c,c,p,q)}b+=w});return new T.Uint16BufferAttribute(I,1)}
  /* ── scenery tiles ── */
  /* a mesh of the town, cut into the quarters of its tile */
  bm(q,o,cast){if(!q)return[];const at={position:new T.BufferAttribute(q.p,4),normal:new T.BufferAttribute(q.n,4,true),aU:new T.BufferAttribute(q.u,2),aC:new T.BufferAttribute(q.c,4,true),aX:new T.BufferAttribute(q.x,4,true)},ix=new T.BufferAttribute(q.i,1),L=[],one=!q.q[1]&&!q.q[2]&&!q.q[3];let s=0;q.q.forEach((n,k)=>{if(n){const e=new T.BufferGeometry();for(const a in at)e.setAttribute(a,at[a]);e.setIndex(ix);e.setDrawRange(s,n);const X=one?0:(k&1?.25:-.25)*TS,Z=one?0:(k&2?.25:-.25)*TS,a=q.y[k*2]-q.lo-100,b=q.y[k*2+1]-q.lo-100;e.boundingSphere=new T.Sphere(new T.Vector3(X*160,(a+b)*80,Z*160),((one?TS*.71:TS*.36)+22+(b-a)/2)*160);const m=new T.Mesh(e,BUILT);m.position.set(TS/2,q.lo+100,TS/2);m.scale.setScalar(1/160);m.castShadow=cast;m.receiveShadow=true;m.matrixAutoUpdate=false;m.updateMatrix();o.g.add(m);o.geo.push(e);L[k]=m}s+=n});return L}
  addNear(r){const[a,b]=r.key.slice(1).split('_'),o=this.tiles.get('t'+a+'_'+b);if(!o||o.near2)return;o.near2=this.bm(r.n0,o,true);for(const m of o.near2)if(m)m.visible=false;o.r.pr=r.pr;this.lodN=1;this.props.x=1e9}
  dropNear(o){if(!o.near2)return;for(const m of o.near2)if(m){o.g.remove(m);m.geometry.dispose();o.geo.splice(o.geo.indexOf(m.geometry),1)}o.near2=null;o.r.pr=null;this.props.x=1e9}
  addTile(r){
    const o={r,g:new T.Group(),geo:[],inst:[],lod:-1,f:this.f,near:new T.Group(),mid:new T.Group(),far:new T.Group()},G=o.g;G.position.set(r.X,0,r.Z);G.add(o.near,o.mid,o.far);const M=new T.Matrix4(),Qn=new T.Quaternion(),V=new T.Vector3(),S=new T.Vector3();
    const add=(q,mat,name,cast,recv)=>{if(!q)return;const g=new T.BufferGeometry();if(mat===ROAD)g.setAttribute('aS',new T.BufferAttribute(r.rs||new Float32Array(q.p.length/3),1));g.setAttribute('position',new T.BufferAttribute(q.p,3));g.setAttribute('normal',new T.BufferAttribute(q.n,3));if(name)g.setAttribute(name,new T.BufferAttribute(q.a,q.w));g.setIndex(new T.BufferAttribute(q.i,1));const m=new T.Mesh(g,mat);m.castShadow=cast;m.receiveShadow=recv;G.add(m);o.geo.push(g);return m};
    add(r.r,ROAD,'aR',false,true);o.b=add(r.b,TOWN,'aW',true,true);o.det=[];if(r.d){const q=r.d,at={position:new T.BufferAttribute(q.p,3),normal:new T.BufferAttribute(q.n,3),aW:new T.BufferAttribute(q.a,4)},ix=new T.BufferAttribute(q.i,1);let s=0;q.q.forEach((n,k)=>{if(n){const e=new T.BufferGeometry();for(const a in at)e.setAttribute(a,at[a]);e.setIndex(ix);e.setDrawRange(s,n);const X=(k&1?.75:.25)*TS,Z=(k&2?.75:.25)*TS,y=q.p[q.i[s]*3+1];e.boundingSphere=new T.Sphere(new T.Vector3(X,y,Z),TS*.36+22);const m=new T.Mesh(e,DETAIL);m.receiveShadow=true;m.castShadow=true;m.visible=false;G.add(m);o.geo.push(e);o.det.push({m,x:r.X+X,z:r.Z+Z})}s+=n})}add(r.l,METAL,'aC',true,true);add(r.w,WATER,null,false,false);if(r.f0||r.c0||r.d0){this.bm(r.c0,o,true);o.f0=this.bm(r.f0,o,true);this.bm(r.d0,o,true).forEach((m,k)=>{m.visible=false;o.det.push({m,x:r.X+(k&1?.75:.25)*TS,z:r.Z+(k&2?.75:.25)*TS})})}
    const inst=(geo,mat,n,f,to,cast)=>{if(!n)return;const e=new T.InstancedMesh(geo,mat,n);for(let i=0;i<n;i++){f(i);e.setMatrixAt(i,M.compose(V,Qn,S))}e.castShadow=cast;e.computeBoundingSphere();to.add(e);o.inst.push(e);return e};
    const imp=[],ik=[];KN.forEach((k,ki)=>{const a=r.tr[k],n=a.length/5,f=i=>{V.set(a[i*5],a[i*5+1],a[i*5+2]);Qn.setFromAxisAngle(UP,a[i*5+4]);S.setScalar(a[i*5+3])};inst(VEG[k],TREE,n,f,o.near,k!=='bush');inst(VLO[k],TREE,n,f,o.mid,k!=='bush');if(ki<3)for(let i=0;i<n;i++){imp.push(a[i*5],a[i*5+1],a[i*5+2],a[i*5+3]);ik.push(ki)}});
    if(ik.length){const g=new T.InstancedBufferGeometry();g.index=QG.index;g.setAttribute('position',QG.attributes.position);g.setAttribute('iP',new T.InstancedBufferAttribute(new Float32Array(imp),4));g.setAttribute('iK',new T.InstancedBufferAttribute(new Float32Array(ik),1));g.instanceCount=ik.length;let lo=1e9,hi=-1e9;for(let i=1;i<imp.length;i+=4){lo=Math.min(lo,imp[i]);hi=Math.max(hi,imp[i])}g.boundingSphere=new T.Sphere(new T.Vector3(TS/2,(lo+hi)/2,TS/2),TS*.75+(hi-lo)/2+14);const e=new T.Mesh(g,IMP);o.far.add(e);o.geo.push(g)}
    o.nt=ik.length;S.set(1,1,1);const L=r.lamps;o.lm=inst(lampG,LAMPM,L.length/4,i=>{V.set(L[i*4]-r.X,L[i*4+1],L[i*4+2]-r.Z);Qn.setFromAxisAngle(UP,L[i*4+3]-Math.PI/2)},G,true);
    const P=r.poles,np=P.length/7;o.pm=inst(poleG,POLE,np,i=>{V.set(P[i*7]-r.X,P[i*7+1],P[i*7+2]-r.Z);Qn.setFromAxisAngle(UP,P[i*7+3]+Math.PI/2*0-Math.PI/2)},G,true);
    if(np){const w=[];for(let i=0;i<np;i++){const q=i*7;if(P[q+4]>1e8)continue;const nx=Math.sin(P[q+3]),nz=Math.cos(P[q+3]);for(const s of[-.95,0,.95]){let a=null;for(let k=0;k<=7;k++){const t=k/7,b=[lerp(P[q],P[q+4],t)+nx*s-r.X,lerp(P[q+1],P[q+5],t)+7.95-4*t*(1-t)*1.1,lerp(P[q+2],P[q+6],t)+nz*s-r.Z];if(a)w.push(...a,...b);a=b}}}if(w.length){const g=new T.BufferGeometry();g.setAttribute('position',new T.Float32BufferAttribute(w,3));const e=new T.LineSegments(g,WIRE);G.add(e);o.geo.push(g);o.wire=e}}
    if(r.pw&&r.pw.length){const w=r.pw;for(let i=0;i<w.length;i+=3){w[i]-=r.X;w[i+2]-=r.Z}const g=new T.BufferGeometry();g.setAttribute('position',new T.BufferAttribute(w,3));G.add(new T.LineSegments(g,WIRE));o.geo.push(g)}
    o.sg=[];for(const[x,y,z,a,t]of r.signs){const s=new T.Group(),b=new Build();b.box(.09,2.6,.09,-1,1.3,0,0);b.box(.09,2.6,.09,1,1.3,0,0);b.box(2.7,1.1,.06,0,2.15,.06,0);const g=b.done(),m=new T.Mesh(g,POST);m.castShadow=true;s.add(m);const p=new T.PlaneGeometry(2.62,1.02),e=new T.Mesh(p,this.sign(t));e.position.set(0,2.15,.1);s.add(e);s.position.set(x-r.X,y,z-r.Z);s.rotation.y=a;G.add(s);o.sg.push({s,x,z});o.geo.push(g,p)}
    o.coins=[];for(let i=0;i<r.coins.length;i+=3)o.coins.push({x:r.coins[i],y:r.coins[i+1],z:r.coins[i+2],id:r.key+'_'+i});
    G.traverse(m=>{m.matrixAutoUpdate=false;m.updateMatrix()});this.root.add(G);this.tiles.set(r.key,o);if(this.onTile)this.onTile(o)}
  sign(t){this.sg=this.sg||{};if(this.sg[t])return this.sg[t];const c=document.createElement('canvas');c.width=512;c.height=200;const k=c.getContext('2d');k.direction='rtl';k.textAlign='center';const q=t[0]==='>'?'بەرەو':t[0]==='='?'':'بەخێربێن بۆ',id=t;if(q!=='بەخێربێن بۆ')t=t.slice(1);k.fillStyle=q==='بەرەو'?'#12468c':q?'#0b5a35':'#7a3a10';k.fillRect(0,0,512,200);k.strokeStyle='#fff';k.lineWidth=7;k.strokeRect(10,10,492,180);k.fillStyle='#fff';k.font='500 38px Vazirmatn';k.fillText(q,256,66);let f=84;do k.font=`800 ${f}px Vazirmatn`;while(k.measureText(t).width>450&&(f-=4)>20);k.fillText(t,256,q?154:124);const x=new T.CanvasTexture(c);x.colorSpace=T.SRGBColorSpace;x.anisotropy=8;return this.sg[id]=new T.MeshStandardMaterial({map:x,roughness:.5,emissive:0xffffff,emissiveMap:x,emissiveIntensity:.14})}
  drop(k,o){this.root.remove(o.g);for(const g of o.geo)g.dispose();for(const i of o.inst)i.dispose();this.tiles.delete(k);if(this.offTile)this.offTile(o)}
  /* ── grass around the car ── */
  grassInit(){const N=46,g=new T.BufferGeometry(),p=[],n=[],q=[],I=[];for(let b=0;b<7;b++){const a=b*2.4,r=.05+b*.05,x=Math.cos(a)*r,z=Math.sin(a)*r,w=.028,h=.32+.2*hash(b),lx=Math.cos(a)*.16,lz=Math.sin(a)*.16,o=p.length/3;p.push(x-Math.sin(a)*w,0,z+Math.cos(a)*w,x+Math.sin(a)*w,0,z-Math.cos(a)*w,x+lx*.4,h*.6,z+lz*.4,x+lx,h,z+lz);for(let k=0;k<4;k++)n.push(0,1,0);q.push(0,0,.6,1);I.push(o,o+1,o+2,o,o+2,o+3,o+1,o+3,o+2)}
    g.setAttribute('position',new T.Float32BufferAttribute(p,3));g.setAttribute('normal',new T.Float32BufferAttribute(n,3));g.setAttribute('aH',new T.Float32BufferAttribute(q,1));g.setIndex(I);
    const m=std({roughness:.9,side:T.DoubleSide},{key:'grass',vhead:'attribute float aH;attribute vec3 iC;varying float vH;varying vec3 vC;\n',vpos:'vH=aH;vC=iC;{float ph=instanceMatrix[3].x*.4+instanceMatrix[3].z*.3;transformed.x+=sin(uTime*2.2+ph)*.07*aH;transformed.z+=cos(uTime*1.7+ph)*.05*aH;}',head:'varying float vH;varying vec3 vC;',color:'diffuseColor.rgb=mix(vC*.5,vC*1.5,vH);diffuseColor.rgb=mix(diffuseColor.rgb,vec3(.8,.84,.9),uSnow*vH*.8);',normal:'normal=normalize((viewMatrix*vec4(0.,1.,0.,0.)).xyz);'});
    this.gN=N;this.gr=new T.InstancedMesh(g,m,N*N);this.gc=new T.InstancedBufferAttribute(new Float32Array(N*N*3),3);g.setAttribute('iC',this.gc);this.gr.frustumCulled=false;this.gr.receiveShadow=true;this.gr.castShadow=false;this.gk=new Int32Array(N*N*2).fill(1e9);this.sc.add(this.gr);this.gQ=[]}
  grassMap(){const c=document.createElement('canvas');c.width=512;c.height=464;const k=c.getContext('2d',{willReadFrequently:true});k.drawImage(this.img,0,0,512,464);this.sd=k.getImageData(0,0,512,464).data}
  greenAt(x,z){const g=this.gn;if(!g)return -1;const i=Math.floor((x-g.b[0])/(g.b[2]-g.b[0])*g.w),j=Math.floor((z-g.b[1])/(g.b[3]-g.b[1])*g.h);return i<0||j<0||i>=g.w||j>=g.h?-1:g.d[(j*g.w+i)*4]/255}
  grassUp(){if(!this.gr.visible)return;const N=this.gN,st=1.15,M=new T.Matrix4(),Q=new T.Quaternion(),V=new T.Vector3(),S=new T.Vector3(),cx=Math.floor(this.px/st),cz=Math.floor(this.pz/st),m=this.m,me=this.meta;let left=170,ch=false;
    for(let j=0;j<N&&left>0;j++)for(let i=0;i<N;i++){const gx=cx-N/2+((i-(cx-N/2))%N+N)%N,gz=cz-N/2+((j-(cz-N/2))%N+N)%N,k=j*N+i;if(this.gk[k*2]===gx&&this.gk[k*2+1]===gz)continue;if(left--<=0)break;this.gk[k*2]=gx;this.gk[k*2+1]=gz;const id=m.h2(gx,gz,31),x=(gx+id)*st,z=(gz+m.h2(gx,gz,32))*st,y=m.ground(x,z);let s=.75+m.h2(gx,gz,33)*.9;const d=m.G.i>=0?m.G.d:99,gA=this.greenAt(x,z),cl=gA<0?noise2(x/9,z/9,5):gA*1.5-.6;if(d<(gA>.3?1.2:m.city?4.5:1.9)||m.city&&gA<0&&m.urban(x,z)>.5&&m.h2(gx,gz,34)<.55||m.city&&m.trim(x,z)||cl<-.35||m.G.riv<0||m.cover(x,z,1)>.55&&d<8)s=0;else if(cl<0)s*=.6;V.set(x,y-.03,z);Q.setFromAxisAngle(UP,id*6.28);S.set(s,s*(.7+Math.max(0,cl)),s);this.gr.setMatrixAt(k,M.compose(V,Q,S));
      const p=(Math.min(463,(z-me.z0)/(me.H*me.C)*464|0)*512+Math.min(511,(x-me.x0)/(me.W*me.C)*512|0))*4,L=v=>(v/255)**2.2,gk=Math.max(U.uGreen.value*.95,gA*.95),A=U.uGA.value;this.gc.setXYZ(k,lerp(L(this.sd[p])*1.1,A.r,gk),lerp(L(this.sd[p+1])*1.1,A.g,gk),lerp(L(this.sd[p+2]),A.b,gk));ch=true}
    if(ch){this.gr.instanceMatrix.needsUpdate=true;this.gc.needsUpdate=true}}
  /* ── every frame ── */
  update(x,z,all){
    this.f++;this.px=x;this.pz=z;const far=this.g.sun.intensity;IMP.uniforms.uSunI.value=far;IMP.uniforms.uAmb.value=this.g.scene.environmentIntensity;IMP.uniforms.fogColor.value=this.sc.fog.color;IMP.uniforms.fogDensity.value=this.sc.fog.density;FAR.uniforms.uDen.value=this.sc.fog.density;FAR.uniforms.uSunI.value=far;FAR.uniforms.uAmb.value=this.g.scene.environmentIntensity;
    this.budget=all?999:1;let n=all?999:2;while(this.inbox.length&&n-->0){const r=this.inbox.shift();this.pend.delete(r.key);if(r.P)this.addNode(r);else if(r.key[0]==='n')this.addNear(r);else{r.key='t'+r.tx+'_'+r.tz;if(!this.tiles.has(r.key))this.addTile(r)}}
    if(all||this.f%4===0){this.want=[];this.show=[];const me=this.meta;const nx=Math.round(me.W*me.C/4096);for(let j=0;j<8;j++)for(let i=0;i<nx;i++){const a=me.x0+i*4096,b=me.z0+j*4096;if(b<me.z0+me.H*me.C)this.pick(a,b,4096)}
      for(const q of this.nodes.values())q.m.visible=false;for(const q of this.show)q.m.visible=true;for(const[k,q]of this.nodes)if(this.f-q.f>500&&q.s<4096){this.root.remove(q.m);q.m.geometry.dispose();this.nodes.delete(k)}
      this.want.sort((a,b)=>a[0]-b[0]);for(const[,o]of this.want.slice(0,all?99:8))this.ask(o)}
    if(all||this.f%8===2){const R=this.R,c=Math.ceil(R/TS),tx=Math.floor(x/TS),tz=Math.floor(z/TS),L=[];for(let j=-c;j<=c;j++)for(let i=-c;i<=c;i++){const d=Math.hypot((tx+i+.5)*TS-x,(tz+j+.5)*TS-z);if(d<R+90)L.push([d,tx+i,tz+j])}L.sort((a,b)=>a[0]-b[0]);this.left=this.near=0;for(const[d,a,b]of L){const key='t'+a+'_'+b;if(!this.tiles.has(key)){this.left++;if(d<430)this.near++;this.ask({t:1,key,x:a,z:b})}}
      for(const[k,o]of this.tiles){const d=Math.hypot(o.r.X+TS/2-x,o.r.Z+TS/2-z);if(d>R+420){this.drop(k,o);continue}const hv=o.nt>(this.m.city?45:110),l=d<this.nr[0]*(hv?.0:1)?0:d<this.nr[1]*(hv?.55:1)?1:2;if(l!==o.lod){o.lod=l;o.near.visible=l===0;o.mid.visible=l===1;o.far.visible=l===2;if(o.wire)o.wire.visible=l<2}for(const e of o.det)e.m.visible=Math.hypot(e.x-x,e.z-z)<this.dr;if(this.city)this.homes(o,x,z)}if(this.city&&this.props)this.props.update(x,z,this.tiles)}
    if(this.f%2===0||all)for(let i=0;i<(all?40:1);i++)this.grassUp();
  }
  /* houses: whole walls near by, plain ones further away */
  homes(o,x,z){const r=o.r,dx=Math.max(r.X-x,0,x-r.X-TS),dz=Math.max(r.Z-z,0,z-r.Z-TS),d=Math.hypot(dx,dz);if(!o.near2&&d<this.hn+130){const key='n'+r.tx+'_'+r.tz;this.ask({t:2,key,x:r.tx,z:r.tz});if(d<this.hn)this.left++}else if(o.near2&&d>this.hn+230)this.dropNear(o);
    if(o.f0)for(let k=0;k<4;k++){const f=o.f0[k];if(!f)continue;const X=r.X+(k&1?TS/2:0),Z=r.Z+(k&2?TS/2:0),q=Math.hypot(Math.max(X-x,0,x-X-TS/2),Math.max(Z-z,0,z-Z-TS/2)),n=!!(o.near2&&o.near2[k])&&q<this.hn;f.visible=!n;if(o.near2&&o.near2[k])o.near2[k].visible=n}}
  ready(){return this.want&&!this.want.length&&!this.left&&!this.inbox.length}
}
const QG=new T.PlaneGeometry(1,1).translate(0,.5,0);

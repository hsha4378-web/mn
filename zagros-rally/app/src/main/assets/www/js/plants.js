// Trees, bushes and stones. Each kind is grown once from a few numbers: branches with real bark, leaves cut from a picture. Near ones are
// drawn whole, those further off with fewer leaves, and far away a photograph of the tree stands in for it.
import {T,U,A2C,patch,clamp,lerp,noise2} from './gfx.js';
import {ARR} from './mats.js';
/* places in the picture of leaves, see tools/plants.py */
export const LEAFR={ash:[0,.5,.25,1],round:[.25,.5,.5,1],oak:[.5,.5,.75,1],pine:[.75,.5,1,1],grass:[0,.25,.25,.5],dry:[0,0,.25,.25],flower:[.25,.25,.5,.5],mix:[.25,0,.5,.25],cyp:[.5,0,.75,.5],ole:[.75,0,1,.5]};
const TAU=Math.PI*2,GA=2.39996,SOLID=[6/2048,(512-6)/1024];
const rnd=s=>()=>{s=s+0x6D2B79F5|0;let t=Math.imul(s^s>>>15,1|s);t=t+Math.imul(t^t>>>7,61|t)^t;return((t^t>>>14)>>>0)/4294967296};
const nrm=a=>{const l=Math.hypot(a[0],a[1],a[2])||1;return[a[0]/l,a[1]/l,a[2]/l]},cross=(a,b)=>[a[1]*b[2]-a[2]*b[1],a[2]*b[0]-a[0]*b[2],a[0]*b[1]-a[1]*b[0]],add=(a,b,k=1)=>[a[0]+b[0]*k,a[1]+b[1]*k,a[2]+b[2]*k];
class Grow{
  constructor(seed,lod){this.p=[];this.n=[];this.u=[];this.b=[];this.i=[];this.r=rnd(seed);this.lod=lod;this.ctr=[0,3,0];this.rad=[2,2,2]}
  /* round stem through points P with radii R */
  stem(P,R,sd=8,flare=0){const o=this.p.length/3;let v=0,side=null;for(let k=0;k<P.length;k++){const d=nrm(add(P[Math.min(k+1,P.length-1)],P[Math.max(k-1,0)],-1));let s=side?add(side,d,-(side[0]*d[0]+side[1]*d[1]+side[2]*d[2])):Math.abs(d[1])>.9?[1,0,0]:cross(d,[0,1,0]);s=side=nrm(s);const t=cross(d,s);if(k)v+=Math.hypot(...add(P[k],P[k-1],-1));
      for(let i=0;i<=sd;i++){const a=i/sd*TAU,c=Math.cos(a),e=Math.sin(a),n=[s[0]*c+t[0]*e,s[1]*c+t[1]*e,s[2]*c+t[2]*e],r=R[k]*(1+(k===0?flare*(.7+.5*Math.sin(a*3+1)):0));this.p.push(P[k][0]+n[0]*r,P[k][1]+n[1]*r,P[k][2]+n[2]*r);this.n.push(...n);this.u.push(...SOLID);this.b.push(i/sd*Math.max(.25,TAU*R[0]),v,this.ao(P[k],.62),clamp(P[k][1]-1,0,20))}}
    for(let k=0;k<P.length-1;k++)for(let i=0;i<sd;i++){const a=o+k*(sd+1)+i;this.i.push(a,a+1,a+sd+2,a,a+sd+2,a+sd+1)}}
  ao(p,lo=.34){const q=Math.hypot((p[0]-this.ctr[0])/this.rad[0],(p[1]-this.ctr[1])/this.rad[1],(p[2]-this.ctr[2])/this.rad[2]),h=clamp((p[1]-this.ctr[1]+this.rad[1])/(2*this.rad[1]),0,1);return clamp((lo+(1-lo)*clamp((q-.28)/.75,0,1))*(.72+.32*h),0,1)}
  /* a bunch of leaves from its foot p along d */
  card(p,d,w,h,R,roll=this.r()*TAU,o={}){d=nrm(d);let s=Math.abs(d[1])>.95?[1,0,0]:nrm(cross([0,1,0],d)),t=cross(d,s);const c=Math.cos(roll),e=Math.sin(roll),x=[s[0]*c+t[0]*e,s[1]*c+t[1]*e,s[2]*c+t[2]*e],b0=this.p.length/3,sg=this.lod?1:2,fl=this.r()<.5;let q=p;const m=.004;
    for(let k=0;k<=sg;k++){const f=k/sg,g=[d[0],d[1]-(o.dr??.32)*f*f,d[2]];if(k)q=add(q,nrm(g),h/sg);for(const z of[-1,1]){const v=add(q,x,z*w/2);this.p.push(...v);const n=nrm([(v[0]-this.ctr[0])/this.rad[0],(v[1]-this.ctr[1])/this.rad[1]*.9+.28,(v[2]-this.ctr[2])/this.rad[2]]);this.n.push(...n);const U_=(z<0)!==fl?R[0]+m:R[2]-m;this.u.push(U_,lerp(R[1]+m/2,R[3]-m,f));this.b.push(-99,f,this.ao(v,o.lo),clamp(v[1]-.6,.12,20))}}
    for(let k=0;k<sg;k++){const a=b0+k*2;this.i.push(a,a+1,a+3,a,a+3,a+2)}}
  /* a pomegranate: eight faces and its little crown */
  ball(p,r,t){const o=this.p.length/3,V=[[0,1,0],[1,0,0],[0,0,1],[-1,0,0],[0,0,-1],[0,-1,0]];for(const v of V){this.p.push(p[0]+v[0]*r,p[1]+v[1]*r*(v[1]<0?1.25:1),p[2]+v[2]*r);this.n.push(...v);this.u.push(...SOLID);this.b.push(200,t,.9,1)}for(let k=0;k<4;k++){const a=1+k,b=1+(k+1)%4;this.i.push(o,o+b,o+a,o+5,o+a,o+b)}}
  done(){const g=new T.BufferGeometry();g.setAttribute('position',new T.Float32BufferAttribute(this.p,3));g.setAttribute('normal',new T.Float32BufferAttribute(this.n,3));g.setAttribute('uv',new T.Float32BufferAttribute(this.u,2));g.setAttribute('aB',new T.Float32BufferAttribute(this.b,4));g.setIndex(this.i);g.computeBoundingBox();return g}
}
/* spreading crown: mulberry, plane, oak, fig */
function broad(seed,o){return lod=>{const g=new Grow(seed,lod),r=g.r,{H,clear,rx,cell,tr}=o,ry=(H-clear)/2,cy=clear+ry*1.02,far=lod===1;g.ctr=[0,cy-.1*ry,0];g.rad=[rx,ry*1.05,rx];const lump=(x,y,z)=>.80+.30*noise2(x*1.7+seed,z*1.7+y*2.3,seed);
    const top=[(r()-.5)*.7,H*.70,(r()-.5)*.7],k1=[(r()-.5)*.34,clear*.55,(r()-.5)*.34],k2=[(k1[0]+top[0])*.6,clear,(k1[2]+top[2])*.6];g.stem([[0,-.25,0],[k1[0]*.3,clear*.2,k1[2]*.3],k1,k2,[lerp(k2[0],top[0],.5)+(r()-.5)*.2,lerp(clear,H*.7,.5),lerp(k2[2],top[2],.5)],top],[tr*1.18,tr*.98,tr*.86,tr*.78,tr*.45,tr*.15],far?5:9,.42);
    const nb=far?4:o.nb||7,tips=[];for(let i=0;i<nb;i++){const t=i/(nb-1),az=i*GA+seed,y0=lerp(clear*.92,H*.56,t),b0=[lerp(k2[0],top[0],clamp((y0-clear)/(H*.7-clear),0,1)),y0,lerp(k2[2],top[2],clamp((y0-clear)/(H*.7-clear),0,1))],el=lerp(-.05,.75,t)+r()*.2,dir=[Math.cos(az)*Math.cos(el),Math.sin(el),Math.sin(az)*Math.cos(el)],L=rx*.80*lump(...dir),e=add([0,cy,0],[dir[0]*rx/ (rx),dir[1]*ry/rx,dir[2]],L),m1=[lerp(b0[0],e[0],.38)+(r()-.5)*.2,lerp(b0[1],e[1],.52)+.12*rx*.3,lerp(b0[2],e[2],.38)+(r()-.5)*.2],r0=tr*lerp(.60,.40,t);g.stem([b0,m1,[lerp(m1[0],e[0],.6),lerp(m1[1],e[1],.62),lerp(m1[2],e[2],.6)],e],[r0,r0*.72,r0*.42,r0*.16],far?4:6);tips.push(e);
      if(!far)for(let k=0;k<3;k++){const f=.42+k*.22,s=add(m1,add(e,m1,-1),f),a2=az+(k%2?1:-1)*(.7+r()*.5),q=[Math.cos(a2)*.8,.25+r()*.5,Math.sin(a2)*.8],E=add(s,nrm(q),rx*(.36+r()*.16));g.stem([s,add(add(s,add(E,s,-1),.5),[0,.06,0]),E],[r0*.36,r0*.24,r0*.1],4);tips.push(E)}}
    const N=far?o.nc*.27|0:o.nc,sz=o.size*(far?1.75:1);for(let i=0;i<N;i++){const y=1-(i+.5)/N*1.72,q=Math.sqrt(Math.max(0,1-y*y)),a=i*GA+seed*.7,D=[Math.cos(a)*q,y,Math.sin(a)*q],k=lump(...D),f=(i%5===0?.22:i%5===1?.42:.60)+r()*.12,P=[D[0]*rx*k*f,cy+D[1]*ry*k*f,D[2]*rx*k*f],s=sz*(.82+r()*.42);g.card(P,[D[0]+(r()-.5)*.7,D[1]*.75+.42+(r()-.5)*.5,D[2]+(r()-.5)*.7],s,s,cell,undefined,{dr:o.dr})}
    if(!far)for(const e of tips){const d=nrm(add(e,[0,cy-.4*ry,0],-1)),s=sz*(.75+r()*.3);g.card(add(e,d,-.35*s),[d[0],d[1]+.3,d[2]],s,s,cell,undefined,{dr:o.dr})}
    return g.done()}}
/* tall and narrow: poplar and cypress */
function column(seed,o){return lod=>{const g=new Grow(seed,lod),r=g.r,{H,R,clear,cell,tr}=o,far=lod===1,prof=y=>{const t=clamp((y-clear)/(H-clear),0,1);return R*Math.pow(Math.max(0,Math.sin(Math.PI*Math.pow(t,o.pw||.62)*.985+.05)),.72)*(1-.28*t)};g.ctr=[0,clear+(H-clear)*.46,0];g.rad=[R*1.1,(H-clear)*.58,R*1.1];
    g.stem([[0,-.2,0],[.03,clear*.6,.02],[.05,H*.4,-.04],[0,H*.75,.02],[0,H*.94,0]],[tr*1.15,tr*.9,tr*.6,tr*.28,tr*.08],far?5:8,.3);const N=far?o.nc*.32|0:o.nc,sz=o.size*(far?1.5:1);
    for(let i=0;i<N;i++){const t=Math.pow((i+.5)/N,.86),y=clear+(H-clear)*t*.93-sz*.25,a=i*GA+seed,p=Math.max(.05,prof(y+sz*.5)),f=.12+r()*.34,s=sz*(.75+.4*r())*(1-.42*t*t),D=[Math.cos(a),0,Math.sin(a)];if(!far&&i%6===0&&y>clear)g.stem([[0,y-.35,0],[D[0]*p*.35,y+.15,D[2]*p*.35],[D[0]*p*.6,y+.8,D[2]*p*.6]],[tr*.22,tr*.15,tr*.05],4);
      g.card([D[0]*p*f,Math.max(.05,y),D[2]*p*f],[D[0]*(o.out||.4)+(r()-.5)*.22,1,D[2]*(o.out||.4)+(r()-.5)*.22],s*(o.wd||1),s,cell,undefined,{dr:.05,lo:.42})}
    return g.done()}}
/* pine with whorls of branches */
function pine(seed,o){return lod=>{const g=new Grow(seed,lod),r=g.r,{H,R,tr}=o,far=lod===1,cell=LEAFR.pine,c0=H*.2;g.ctr=[0,H*.5,0];g.rad=[R*.95,H*.52,R*.95];g.stem([[0,-.2,0],[.05,H*.25,0],[-.04,H*.55,.05],[0,H*.95,0]],[tr*1.15,tr*.85,tr*.5,tr*.09],far?5:8,.35);
    const W=far?5:10;for(let k=0;k<W;k++){const t=k/(W-1),y=lerp(c0,H*.90,t),L=R*Math.pow(1-t,.62)*(k===0?.72:1)*(.86+r()*.28)+.22,n=far?4:k<W-2?6:4;for(let i=0;i<n;i++){const a=i/n*TAU+k*1.3+(r()-.5)*.5,l=L*(.8+r()*.32),up=lerp(.06,.62,t),d=nrm([Math.cos(a),up,Math.sin(a)]),b=[0,y,0],e=add(b,d,l*.9);if(!far)g.stem([b,add(add(b,d,l*.5),[0,-.05*l,0]),e],[tr*.26*(1-t*.6),tr*.18*(1-t*.6),tr*.05],4);
        const cs=far?[[.12,1.75]]:l>1.1?[[.16,1.15],[.52,1.15]]:[[.1,1.25]];for(const[f,s0]of cs){const s=(far?Math.max(1.15,l*1.05):Math.max(.8,l*.66))*s0*(.92+r()*.2);g.card(add(b,d,l*f),[d[0]+(r()-.5)*.35,d[1]+.12,d[2]+(r()-.5)*.35],s,s,cell,r()*.9-.45+(i%2?Math.PI/2*(r()<.45?1:0):0),{dr:.1,lo:.4})}}}
    for(let i=0;i<(far?2:4);i++)g.card([0,H*.83,0],[(r()-.5)*.3,1,(r()-.5)*.3],1.15,H*.2,cell,i*.8,{dr:0});return g.done()}}
/* several stems from the ground: pomegranate, fig, garden shrubs */
function shrub(seed,o){return lod=>{const g=new Grow(seed,lod),r=g.r,{H,R,cell}=o,far=lod===1;g.ctr=[0,H*.45,0];g.rad=[R*1.05,H*.62,R*1.05];const st=o.stems||0;if(!far||st)for(let i=0;i<(far?2:st);i++){const a=i/st*TAU+seed,e=[Math.cos(a)*R*.55,H*.68,Math.sin(a)*R*.55];g.stem([[Math.cos(a)*.05,-.1,Math.sin(a)*.05],[Math.cos(a+.4)*R*.2,H*.3,Math.sin(a+.4)*R*.2],e],[o.tr,o.tr*.7,o.tr*.2],far?4:6)}
    /* thousands of shrubs stand side by side in an orchard: there the coarse form keeps more and smaller leaves */const N=far?Math.max(5,o.nc*(o.many?.52:.3)|0):o.nc,sz=o.size*(far?o.many?1.24:1.55:1);for(let i=0;i<N;i++){const y=1-(i+.5)/N*(st?1.55:1.02),q=Math.sqrt(Math.max(0,1-y*y)),a=i*GA+seed,k=.8+.3*r(),f=.22+r()*.36,D=[Math.cos(a)*q,y,Math.sin(a)*q],s=sz*(.8+r()*.4);g.card([D[0]*R*k*f,Math.max(st?.3:-.16*s,H*(st?.56:.10)+D[1]*H*(st?.46:.42)*k*f),D[2]*R*k*f],[D[0]*(o.out||1)+(r()-.5)*.5,D[1]*(st?1:.6)+(st?.3:.6),D[2]*(o.out||1)+(r()-.5)*.5],s,s,cell,undefined,{dr:o.dr??.25})}if(o.pom&&!far)for(let i=0;i<o.pom;i++){const a=i*GA+1,y=.36+.42*r(),q=R*(.72+.22*r())*Math.sqrt(Math.max(.1,1-(y*2-1.05)**2));g.ball([Math.cos(a)*q,H*y,Math.sin(a)*q],.048+.022*r(),r())}return g.done()}}
/* the small trees of an orchard, thousands of them: a short trunk, three branches, a round crown */
function orch(seed,o){return lod=>{const g=new Grow(seed,lod),r=g.r,{H,R,clear,cell,tr}=o,far=lod===1,cy=(H+clear)/2,ry=(H-clear)/2;g.ctr=[0,cy-.1,0];g.rad=[R,ry*1.05,R];g.stem([[0,-.15,0],[.03,clear*.6,-.02],[0,clear,.02],[.02,cy+ry*.2,0]],[tr*1.2,tr,tr*.85,tr*.3],far?4:6,.3);
    if(!far)for(let i=0;i<4;i++){const a=i*GA+seed,e=[Math.cos(a)*R*.62,cy+ry*(.15+.25*r()),Math.sin(a)*R*.62];g.stem([[0,clear*(.7+.1*i),0],[e[0]*.45,lerp(clear,e[1],.55),e[2]*.45],e],[tr*.6,tr*.4,tr*.14],4)}
    const N=far?24:o.nc,sz=o.size*(far?1.42:1);for(let i=0;i<N;i++){const y=1-(i+.5)/N*1.8,q=Math.sqrt(Math.max(0,1-y*y)),a=i*GA+seed,k=.82+.3*r(),f=(i%4===0?.2:.5)+r()*.16,D=[Math.cos(a)*q,y,Math.sin(a)*q],s=sz*(.8+r()*.4);g.card([D[0]*R*k*f,cy+D[1]*ry*k*f,D[2]*R*k*f],[D[0]+(r()-.5)*.6,D[1]*.7+.4+(r()-.5)*.4,D[2]+(r()-.5)*.6],s,s,cell,undefined,{dr:.35})}return g.done()}}
function stone(seed){return lod=>{const g=new T.IcosahedronGeometry(1,lod?1:3),q=g.attributes.position,n=q.count,b=new Float32Array(n*4),u=new Float32Array(n*2);for(let i=0;i<n;i++){const x=q.getX(i),y=q.getY(i),z=q.getZ(i),k=.82+.42*noise2(x*1.3+4,y*1.3+z*1.7,seed)+.14*noise2(x*3.4,y*3.4+z*3.4,seed+1)+.05*noise2(x*9,y*9+z*9,seed+2);q.setXYZ(i,x*k*1.2,y*k*.8+.2,z*k);b[i*4]=99;b[i*4+2]=clamp(.55+y*.5,.3,1);u[i*2]=SOLID[0];u[i*2+1]=SOLID[1]}g.computeVertexNormals();
    /* round the edges off */const N=g.attributes.normal,m=new Map();for(let i=0;i<n;i++){const k=q.getX(i).toFixed(3)+q.getY(i).toFixed(3)+q.getZ(i).toFixed(3),a=m.get(k)||[0,0,0,[]];a[0]+=N.getX(i);a[1]+=N.getY(i);a[2]+=N.getZ(i);a[3].push(i);m.set(k,a)}for(const a of m.values()){const l=nrm(a);for(const i of a[3])N.setXYZ(i,...l)}g.setAttribute('uv',new T.BufferAttribute(u,2));g.setAttribute('aB',new T.BufferAttribute(b,4));g.computeBoundingBox();return g}}
/* every kind: how it grows, how wide and tall its photograph is, its colour */
const F=LEAFR,KIND=[
 {n:'mulberry',f:broad(3,{H:6.5,clear:1.9,rx:2.75,tr:.19,cell:F.round,nc:210,size:1.22,dr:.35}),c:[.92,1.02,.80]},
 {n:'ash',f:broad(8,{H:7.0,clear:2.0,rx:2.6,tr:.17,cell:F.ash,nc:215,size:1.22,dr:.4}),c:[1,1.02,.92]},
 {n:'oak',f:broad(21,{H:6.3,clear:1.8,rx:2.9,tr:.21,cell:F.oak,nc:200,size:1.25,dr:.3}),c:[1,1,.95]},
 {n:'elm',f:broad(34,{H:6.9,clear:2.3,rx:2.3,tr:.16,cell:F.ash,nc:190,size:1.15,dr:.55}),c:[.98,.92,.66]},
 {n:'poplar',f:column(5,{H:12.4,R:1.35,clear:1.5,tr:.17,cell:F.round,nc:120,size:1.55,out:.42}),c:[.98,1.04,.84]},
 {n:'poplar2',f:column(15,{H:11.4,R:1.75,clear:1.9,tr:.18,cell:F.round,nc:120,size:1.6,out:.62,pw:.7}),c:[1.06,1.06,.86]},
 {n:'cypress',f:column(7,{H:9.2,R:1.12,clear:.25,tr:.15,cell:F.cyp,nc:104,size:1.62,out:.34,pw:.5,wd:.92}),c:[.95,1,.92]},
 {n:'pine',f:pine(9,{H:9.4,R:2.6,tr:.2}),c:[1,1,.92]},
 {n:'fruit',f:shrub(11,{H:3.1,R:1.05,cell:F.ash,nc:96,size:.8,stems:4,tr:.055,dr:.5}),c:[1.06,1.06,.8]},
 {n:'bush',f:shrub(12,{H:1.15,R:.95,cell:F.oak,nc:26,size:.86}),c:[.95,1.05,.9]},
 {n:'oleander',f:shrub(13,{H:1.75,R:.85,cell:F.ole,nc:20,size:1.35,out:.62,dr:.12}),c:[1,1,1]},
 {n:'olive',f:broad(41,{H:4.6,clear:1.2,rx:2.0,tr:.17,cell:F.ash,nc:150,size:.9,dr:.35}),c:[.92,.98,1.12]},
 {n:'rock',f:stone(5),c:[1,1,1],st:1},
 /* orchards: pomegranate, and other young fruit trees */
 {n:'pome',f:shrub(17,{H:2.6,R:1.15,cell:F.ash,nc:58,size:.84,stems:4,tr:.05,dr:.45,many:1,pom:15}),c:[.98,1.03,.78],or:1},
 {n:'orch',f:orch(23,{H:3.0,R:1.3,clear:.7,tr:.075,cell:F.round,nc:54,size:.92}),c:[.98,1,.86],or:1}];
const KI={};KIND.forEach((k,i)=>KI[k.n]=i);const OR0=KI.pome;
/* the older names of the map → kinds, with their share */
const SHARE={oak:[[.36,'mulberry'],[.58,'ash'],[.76,'elm'],[.9,'olive'],[1,'oak']],wood:[[.62,'oak'],[.8,'olive'],[1,'ash']],poplar:[[.6,'poplar'],[1,'poplar2']],pine:[[.55,'cypress'],[1,'pine']],bush:[[.66,'bush'],[1,'oleander']],fruit:[[1,'fruit']],ole:[[1,'oleander']],olive:[[1,'olive']],shrub:[[1,'bush']],cyp:[[1,'cypress']],rock:[[1,'rock']]};

export const LEAF=patch(new T.MeshStandardMaterial({roughness:.72,metalness:0,side:T.DoubleSide,alphaTest:.42,envMapIntensity:.9}),{key:'leaf',
 vhead:'attribute vec4 aB;varying vec4 vB;\n',
 vpos:`vB=aB;
#ifdef USE_INSTANCING
{float ph=instanceMatrix[3].x*.13+instanceMatrix[3].z*.17,k=aB.w;if(aB.x<50.){float b=k*.006*min(k,9.);transformed.x+=(sin(uTime*1.3+ph)+.5*sin(uTime*2.9+ph*3.))*b;transformed.z+=cos(uTime*1.1+ph)*b*.8;}
 if(aB.x<-50.){float f=aB.y*.045,q=uTime*4.2+ph*5.+position.x*3.1+position.z*2.3+position.y*1.7;transformed+=vec3(sin(q),sin(q*1.3+1.)*.8,cos(q*.9))*f;}}
#endif`,
 head:ARR+'varying vec4 vB;uniform float uSunI,uBake,uFade;vec3 gBN;',
 color:`/* nothing green right before the lens: it melts away between the camera and what it follows */{float d=distance(cameraPosition,vWp);if(d<uFade&&fract(52.9829189*fract(dot(gl_FragCoord.xy,vec2(.06711056,.00583715))))>smoothstep(uFade*.35,uFade,d))discard;}
 gBN=vec3(0.);if(vB.x<-50.){/* leaves */vec3 th=mix(vec3(1.),uLeaf/vec3(.061,.162,.025),.45);vec3 V=normalize(cameraPosition-vWp),fn=normalize(cross(dFdx(vWp),dFdy(vWp)));if(uBake<.5&&abs(dot(V,fn))<.13+.16*fract(52.9829189*fract(dot(gl_FragCoord.xy,vec2(.06711056,.00583715)))))discard;
  float tw=texture2D(tN,vOp.xz*.11+vOp.y*.07).g,tl=texture2D(tN,vOp.zx*.045+vOp.y*.031).g;diffuseColor.rgb*=th*vB.z*mix(.78,1.12,vB.y)*mix(vec3(.80,.86,.86),vec3(1.22,1.12,.80),smoothstep(.25,.75,tw*.6+tl*.4));diffuseColor.rgb=mix(diffuseColor.rgb,vec3(.8,.84,.9),uSnow*smoothstep(.35,.9,normalize(vOn).y)*vB.z);}
 else{if(vB.x>150.){diffuseColor=vec4(mix(vec3(.62,.045,.03),vec3(.70,.12,.045),vB.y)*(.65+.5*vB.z),1.);}else{float L=vB.x>50.?20.:26.;vec2 q=vB.xy;if(L<21.){vec3 a=abs(vOn);q=a.y>a.x&&a.y>a.z?vOp.xz:a.x>a.z?vOp.zy:vOp.xy;}float s=uL[int(L)].x;vec3 c=texture(tA,vec3(q*s,L)).rgb;vec3 b=texture(tB,vec3(q*s,L)).rgb*2.-1.;gBN=vec3(b.xy,1.);
#ifdef USE_INSTANCING_COLOR
 c*=mix(vec3(1.),vColor,.5);
#endif
 c*=vB.z*(L<21.?1.25:1.2);diffuseColor=vec4(mix(c,vec3(.8,.84,.9),uSnow*smoothstep(.5,.85,normalize(vOn).y)),1.);}}`,
 rough:'roughnessFactor=vB.x<-50.?mix(.88,.5,uWet):vB.x>150.?.45:mix(.92,.6,uWet);',
 normal:`if(vB.x<-50.)normal=normalize(vNormal);else if(gBN.z>.5){vec3 u=normalize(cross(vec3(0.,1.,.01),normalize(vNormal))),v=cross(normalize(vNormal),u);normal=normalize(vNormal+(u*gBN.x+v*gBN.y)*.8);}`,
 spec:'if(vB.x<-50.){material.specularColor*=.4+uWet*.6;material.specularF90=.06+uWet*.3;}',
 emis:`if(vB.x<-50.){/* sunlight that comes through the leaves */vec3 V=normalize(cameraPosition-vWp);float k=pow(max(dot(-V,uSunD),0.),3.)*.55+.07;totalEmissiveRadiance+=diffuseColor.rgb*vec3(1.15,1.2,.55)*uSunC*uSunI*k*vB.z*vB.z*.32;}`,
 out:'outgoingLight=min(outgoingLight,vec3(3.));if(uBake>.5){outgoingLight=uBake<1.5?sqrt(diffuseColor.rgb):normalize(vNormal)*.5+.5;}'});
const LU=LEAF.userData.u={uSunI:{value:3},uBake:{value:0}};
/* a photograph turned towards the eye; the sun still falls on it from its own side */
const IMP=new T.ShaderMaterial({uniforms:{...U,...T.UniformsUtils.clone(T.UniformsLib.fog),t:{value:null},t2:{value:null},uSunI:LU.uSunI,uAmb:{value:1},uDim:{value:KIND.map(()=>new T.Vector2(1,1))},uCut:{value:100},uCutO:{value:40},uBig:{value:1},uEye:{value:new T.Vector3()}},fog:true,vertexShader:`attribute vec4 iP;attribute vec4 iK;varying vec2 q;varying float h;varying vec3 vWp,X,vT;uniform vec2 uDim[${KIND.length}];uniform float uCut,uCutO,uBig;uniform vec3 uEye;
 #include <fog_pars_vertex>
 void main(){vec4 w=modelMatrix*vec4(iP.xyz,1.);vec2 d=normalize(cameraPosition.xz-w.xz);X=vec3(d.y,0.,-d.x);vec2 D=uDim[int(iK.x+.5)];bool orc=iK.x>${OR0}.-.5;if(distance(w.xyz,uEye)<(orc?uCutO:uCut))D=vec2(0.);if(orc)D*=uBig;w.xyz+=X*position.x*iP.w*D.x+vec3(0.,(position.y*1.04-.04)*iP.w*D.y,0.);vWp=w.xyz;float k=iK.x;q=(vec2(mod(k,4.),floor(k/4.))+vec2(position.x+.5,position.y))/4.;h=position.y;vT=iK.yzw;vec4 mvPosition=viewMatrix*w;gl_Position=projectionMatrix*mvPosition;
 #include <fog_vertex>
 }`,fragmentShader:`varying vec2 q;varying float h;varying vec3 vWp,X,vT;uniform sampler2D t,t2,tN;uniform vec3 uLeaf,uSunC,uSunD,uTop,uMid,uGA;uniform float uSunI,uAmb,uSnow,uNight,uTime,uCloud;
 #include <fog_pars_fragment>
 void main(){vec4 c=texture2D(t,q);if(c.a<.45)discard;vec3 m=texture2D(t2,q).rgb/max(c.a,.3)*2.-1.;vec3 Z=normalize(cross(X,vec3(0.,1.,0.)));vec3 n=normalize(X*m.x+vec3(0.,m.y,0.)+Z*m.z);
 vec3 a=c.rgb/max(c.a,.3);a*=a;a*=mix(vec3(1.),uLeaf/vec3(.061,.162,.025),.45)*vT;a=mix(a,vec3(.8,.84,.9),uSnow*smoothstep(.2,.8,n.y)*.8);
 float k=pow(max(dot(normalize(vWp-cameraPosition),uSunD),0.),3.)*.4;/* the same clouds as in gfx.js */float cl=1.;if(uNight<.5){float e=texture2D(tN,vWp.xz*.00085+uTime*vec2(.0052,.0021)).r*.8+texture2D(tN,vWp.xz*.0041+uTime*vec2(.0052,.0021)*3.).g*.2;cl=1.-.52*smoothstep(.53,.68,e)*smoothstep(.0,.35,uCloud)*smoothstep(1.,.75,uCloud);}vec3 l=uSunC*uSunI*cl*(max(dot(n,uSunD),0.)*.36+k*.2)+(uTop*.4+uMid*.6)*uAmb*(.8+.3*n.y)+uGA*.12*uAmb;gl_FragColor=vec4(a*l,1.);
 #include <fog_fragment>
 }`});
const QG=new T.PlaneGeometry(1,1).translate(0,.5,0);

export async function loadPlants(g){if(LEAF.map)return;const gl=g.r.getContext();let x;
  if(gl.getExtension('WEBGL_compressed_texture_astc')&&!window.NOASTC){const a=await(await fetch('mat/plant.bin')).arrayBuffer(),n=new DataView(a).getUint32(0,true),h=JSON.parse(new TextDecoder().decode(new Uint8Array(a,4,n)));const M=h.levels.map(([w,he,o,l])=>({data:new Uint8Array(a,4+n+o,l),width:w,height:he}));x=new T.CompressedTexture(M,M[0].width,M[0].height,T.RGBA_ASTC_6x6_Format);x.minFilter=T.LinearMipmapLinearFilter}
  else{const b=await createImageBitmap(await(await fetch('mat/plant.webp')).blob(),{colorSpaceConversion:'none',premultiplyAlpha:'none'});x=new T.Texture(b);x.flipY=false;x.generateMipmaps=true;x.minFilter=T.LinearMipmapLinearFilter}
  x.magFilter=T.LinearFilter;x.colorSpace=T.SRGBColorSpace;x.anisotropy=8;x.needsUpdate=true;LEAF.map=x;A2C.add(LEAF);LEAF.needsUpdate=true}

const NEAR=170,MID=1100,V3=new T.Vector3(),Q=new T.Quaternion(),S3=new T.Vector3(),M4=new T.Matrix4(),UP=new T.Vector3(0,1,0);
export class Plants{
  constructor(g,root){this.more=null;this.g=g;this.root=root;this.d0=55;this.d1=200;this.at=new T.Vector4(1e9,0,0,0);this.geo=KIND.map(k=>[k.f(0),k.f(1)]);const mk=(geo,n)=>{const e=new T.InstancedMesh(geo,LEAF,n);e.instanceMatrix.setUsage(T.DynamicDrawUsage);e.instanceColor=new T.InstancedBufferAttribute(new Float32Array(n*3).fill(1),3);e.instanceColor.setUsage(T.DynamicDrawUsage);e.count=0;e.frustumCulled=false;e.castShadow=true;e.receiveShadow=true;e.matrixAutoUpdate=false;root.add(e);return e};
    this.near=KIND.map((k,i)=>mk(this.geo[i][0],NEAR));this.mid=KIND.map((k,i)=>{const e=mk(this.geo[i][1],MID);/* the sharp shadow map near the player has no use for trees that are further away */e.onBeforeShadow=(r,o,c,sc)=>{e.kc=e.count;if(sc===g.sun.shadow.camera)e.count=0};e.onAfterShadow=()=>{e.count=e.kc};return e});this.shoot()}
  /* photograph of every kind: colour, and the direction its surface faces */
  shoot(){const r=this.g.r,S=256,mk=()=>new T.WebGLRenderTarget(S*4,S*4,{type:T.UnsignedByteType,generateMipmaps:true,minFilter:T.LinearMipmapLinearFilter,samples:4}),sc=new T.Scene(),cam=new T.OrthographicCamera(-1,1,1,0,.1,80);cam.position.set(0,0,40);const sv=[U.uLeaf.value.clone(),U.uSnow.value,U.uWet.value];U.uLeaf.value.setRGB(.061,.162,.025);U.uSnow.value=U.uWet.value=0;const cc=new T.Color(),ca=r.getClearAlpha();r.getClearColor(cc);r.setClearColor(0,0);const ac=r.autoClear;r.autoClear=false;const at=LEAF.alphaTest;
    for(const[b,k]of[[1,'t'],[2,'t2']]){const rt=mk();LU.uBake.value=b;r.setRenderTarget(rt);r.clear();rt.scissorTest=true;KIND.forEach((K,i)=>{const G=this.geo[i][0],bb=G.boundingBox,w=Math.max(-bb.min.x,bb.max.x,-bb.min.z,bb.max.z)*2.04,h=bb.max.y*1.02;IMP.uniforms.uDim.value[i].set(w,h/1.0);cam.left=-w/2;cam.right=w/2;cam.top=h;cam.bottom=-h*.04;cam.updateProjectionMatrix();const e=new T.Mesh(G,LEAF);sc.add(e);const x=i%4*S,y=(i>>2)*S;rt.viewport.set(x,y,S,S);rt.scissor.set(x,y,S,S);r.setRenderTarget(rt);r.render(sc,cam);sc.remove(e)});IMP.uniforms[k].value=rt.texture}
    LU.uBake.value=0;r.setRenderTarget(null);r.setClearColor(cc,ca);r.autoClear=ac;U.uLeaf.value.copy(sv[0]);U.uSnow.value=sv[1];U.uWet.value=sv[2]}
  /* the trees of a new tile */
  tile(o,TS,town){const tr=o.r.tr,L=[],h=(x,z,s)=>{let a=Math.imul(Math.round(x*20)|0,73856093)^Math.imul(Math.round(z*20)|0,19349663)^Math.imul(s,83492791);a=Math.imul(a^a>>>13,1274126177);return((a^a>>>16)>>>0)/4294967296};
    for(const k in tr){const a=tr[k];for(let i=0;i<a.length;i+=5){const x=a[i],z=a[i+2],u=h(x,z,1),sh=SHARE[k==='oak'&&!town?'wood':k]||SHARE.oak,v=KI[sh.find(s=>u<=s[0])[1]],K=KIND[v],b=.80+.36*h(x,z,2),w=(h(x,z,3)-.5)*.22;L.push([x,a[i+1],z,a[i+3],a[i+4],v,K.c[0]*b*(1+w),K.c[1]*b,K.c[2]*b*(1-w)])}}
    const n=L.length,M=new Float32Array(n*16),C=new Float32Array(n*3),k=new Uint8Array(n),P=new Float32Array(n*4),imp=[],ik=[];L.forEach((l,i)=>{const s=l[3],y=1+(h(l[0],l[2],4)-.5)*.2;M4.compose(V3.set(l[0]+o.r.X,l[1],l[2]+o.r.Z),Q.setFromAxisAngle(UP,l[4]),S3.set(s,s*y,s)).toArray(M,i*16);C.set([l[6],l[7],l[8]],i*3);k[i]=l[5];P.set([l[0]+o.r.X,l[1],l[2]+o.r.Z,s],i*4);if(!KIND[l[5]].st||s>.8){imp.push(l[0],l[1],l[2],s);ik.push(l[5],l[6],l[7],l[8])}});o.pl={n,M,C,k,P};
    if(ik.length){const g=new T.InstancedBufferGeometry();g.index=QG.index;g.setAttribute('position',QG.attributes.position);g.setAttribute('iP',new T.InstancedBufferAttribute(new Float32Array(imp),4));g.setAttribute('iK',new T.InstancedBufferAttribute(new Float32Array(ik),4));g.instanceCount=ik.length/4;let lo=1e9,hi=-1e9;for(let i=1;i<imp.length;i+=4){lo=Math.min(lo,imp[i]);hi=Math.max(hi,imp[i])}g.boundingSphere=new T.Sphere(new T.Vector3(TS/2,(lo+hi)/2,TS/2),TS*.75+(hi-lo)/2+14);const e=new T.Mesh(g,IMP);o.imp=e;o.g.add(e);o.geo.push(g)}
    /* the trees of orchards are kept by squares of 16 m; their photographs lie in random order, so that a part of them is spread evenly */
    const q=o.r.or;if(q&&q.length){const n=q.length/5,nb=TS/16,bn=(i)=>Math.min(nb-1,q[i*5+2]>>4)*nb+Math.min(nb-1,q[i*5]>>4),at=new Uint32Array(nb*nb+1),ix=new Uint32Array(n);for(let i=0;i<n;i++)at[bn(i)+1]++;for(let i=0;i<nb*nb;i++)at[i+1]+=at[i];const c=at.slice();for(let i=0;i<n;i++)ix[c[bn(i)]++]=i;let lo=1e9,hi=-1e9;for(let i=1;i<q.length;i+=5){lo=Math.min(lo,q[i]);hi=Math.max(hi,q[i])}
      const ip=new Float32Array(n*4),kk=new Float32Array(n*4),od=new Uint32Array(n);for(let i=0;i<n;i++)od[i]=i;let sd=n*7+1;for(let i=n-1;i>0;i--){sd=(Math.imul(sd,1103515245)+12345)>>>0;const j=(sd>>>8)%(i+1),t=od[i];od[i]=od[j];od[j]=t}
      const tint=(i,out,p)=>{const K=KIND[OR0+q[i*5+4]],b=.8+.34*h(q[i*5],q[i*5+2],2),w=(h(q[i*5],q[i*5+2],3)-.5)*.2;out[p]=K.c[0]*b*(1+w);out[p+1]=K.c[1]*b;out[p+2]=K.c[2]*b*(1-w)};for(let j=0;j<n;j++){const i=od[j];ip.set([q[i*5],q[i*5+1],q[i*5+2],q[i*5+3]],j*4);kk[j*4]=OR0+q[i*5+4];tint(i,kk,j*4+1)}
      const g=new T.InstancedBufferGeometry();g.index=QG.index;g.setAttribute('position',QG.attributes.position);g.setAttribute('iP',new T.InstancedBufferAttribute(ip,4));g.setAttribute('iK',new T.InstancedBufferAttribute(kk,4));g.instanceCount=n;g.boundingSphere=new T.Sphere(new T.Vector3(TS/2,(lo+hi)/2,TS/2),TS*.72+(hi-lo)/2+4);const e=new T.Mesh(g,IMP);e.big=1;e.onBeforeRender=()=>{IMP.uniforms.uBig.value=e.big;IMP.uniformsNeedUpdate=true};if(o.imp)o.imp.onBeforeRender=()=>{IMP.uniforms.uBig.value=1;IMP.uniformsNeedUpdate=true};o.g.add(e);o.geo.push(g);o.po={n,at,ix,nb,q,tint,e,h}}
    this.at.x=1e9}
  /* the trees players have planted themselves: [x, y, z, scale, yaw, kind] */
  own(L,TS){if(!L.length){if(this.more){this.more=null;this.at.x=1e9}return}const X=L[0][0]-TS/2,Z=L[0][2]-TS/2,tr={};for(const q of L)(tr[q[5]]=tr[q[5]]||[]).push(q[0]-X,q[1],q[2]-Z,q[3],q[4]);const o={r:{X,Z,tr},g:new T.Group(),geo:[]};this.tile(o,TS,true);this.more=o}
  update(tiles,TS){const c=this.g.cam,p=c.position,e=c.matrixWorld.elements,fx=-e[8],fy=-e[9],fz=-e[10],l=Math.hypot(fx,fz)||1,a=Math.atan2(fx,fz),A=this.at;LU.uSunI.value=this.g.sun.intensity;IMP.uniforms.uAmb.value=this.g.scene.environmentIntensity;IMP.uniforms.fogColor.value=this.g.scene.fog.color;IMP.uniforms.fogDensity.value=this.g.scene.fog.density;
    let da=Math.abs(a-A.w);if(da>Math.PI)da=TAU-da;if(Math.hypot(p.x-A.x,p.y-A.y,p.z-A.z)<2.5&&da<.09)return;A.set(p.x,p.y,p.z,a);const D0=this.d0,D1=this.d1,steep=Math.abs(fy)>.75,hf=Math.atan(Math.tan(c.fov*Math.PI/360)*c.aspect)+.24,cs=Math.cos(Math.min(hf,3)),ux=fx/l,uz=fz/l,N=this.near.map(()=>0),M=this.mid.map(()=>0);IMP.uniforms.uCut.value=D1;IMP.uniforms.uEye.value.copy(p);
    for(const o of this.more?[...tiles.values(),this.more]:tiles.values()){const q=o.pl;if(!q||!q.n)continue;const X=o.r.X,Z=o.r.Z,tx=Math.max(X-p.x,0,p.x-X-TS),tz=Math.max(Z-p.z,0,p.z-Z-TS);if(tx*tx+tz*tz>D1*D1)continue;for(let i=0;i<q.n;i++){const dx=q.P[i*4]-p.x,dy=q.P[i*4+1]-p.y,dz=q.P[i*4+2]-p.z,d2=dx*dx+dy*dy+dz*dz;if(d2>D1*D1)continue;const k=q.k[i],s=KIND[k].st?.55:KIND[k].small?.6:1,n0=D0*s;if(d2<n0*n0&&N[k]<NEAR){const m=this.near[k],j=N[k]++;for(let b=0,u=j*16,v=i*16;b<16;b++)m.instanceMatrix.array[u+b]=q.M[v+b];m.instanceColor.array[j*3]=q.C[i*3];m.instanceColor.array[j*3+1]=q.C[i*3+1];m.instanceColor.array[j*3+2]=q.C[i*3+2]}
        else{const dh=Math.sqrt(dx*dx+dz*dz);if(!steep&&dh>12&&(dx*ux+dz*uz)/dh<cs||M[k]>=MID)continue;const m=this.mid[k],j=M[k]++;for(let b=0,u=j*16,v=i*16;b<16;b++)m.instanceMatrix.array[u+b]=q.M[v+b];m.instanceColor.array[j*3]=q.C[i*3];m.instanceColor.array[j*3+1]=q.C[i*3+1];m.instanceColor.array[j*3+2]=q.C[i*3+2]}}}
    /* orchards: whole trees only close by; further off fewer and fewer photographs, each a little larger */
    const DO=D1*.28+6,NO=D0*.42,TC=[0,0,0];IMP.uniforms.uCutO.value=DO;for(const o of tiles.values()){const w=o.po;if(!w)continue;const X=o.r.X,Z=o.r.Z,tx=Math.max(X-p.x,0,p.x-X-TS),tz=Math.max(Z-p.z,0,p.z-Z-TS),dt=Math.hypot(tx,tz,Math.max(0,p.y-w.q[1]-40)),f=dt<D1*.5?1:dt<D1*1.6?.55:dt<D1*3?.3:.16;w.e.geometry.instanceCount=Math.ceil(w.n*f);w.e.big=f===1?1:f>.5?1.16:f>.2?1.36:1.6;if(dt>DO)continue;
      const lx=p.x-X,lz=p.z-Z,nb=w.nb,q=w.q;for(let bz=Math.max(0,Math.floor((lz-DO)/16)),b1=Math.min(nb-1,Math.floor((lz+DO)/16));bz<=b1;bz++)for(let bx=Math.max(0,Math.floor((lx-DO)/16)),a1=Math.min(nb-1,Math.floor((lx+DO)/16));bx<=a1;bx++)for(let u=w.at[bz*nb+bx],ue=w.at[bz*nb+bx+1];u<ue;u++){const i=w.ix[u]*5,dx=q[i]-lx,dy=q[i+1]-p.y,dz=q[i+2]-lz,d2=dx*dx+dy*dy+dz*dz;if(d2>=DO*DO)continue;const dh=Math.sqrt(dx*dx+dz*dz);if(!steep&&dh>6&&(dx*ux+dz*uz)/dh<cs)continue;const k=OR0+q[i+4],nr=d2<NO*NO&&N[k]<NEAR,m=nr?this.near[k]:this.mid[k];if(!nr&&M[k]>=MID)continue;const j=nr?N[k]++:M[k]++,s=q[i+3],y=1+(w.h(q[i],q[i+2],4)-.5)*.24;M4.compose(V3.set(q[i]+X,q[i+1],q[i+2]+Z),Q.setFromAxisAngle(UP,w.h(q[i],q[i+2],5)*TAU),S3.set(s,s*y,s)).toArray(m.instanceMatrix.array,j*16);w.tint(i/5,m.instanceColor.array,j*3)}}
    const up=(e,n)=>{e.count=n;e.visible=n>0;if(n){const a=e.instanceMatrix,b=e.instanceColor;a.clearUpdateRanges();a.addUpdateRange(0,n*16);a.needsUpdate=true;b.clearUpdateRanges();b.addUpdateRange(0,n*3);b.needsUpdate=true}};this.near.forEach((e,i)=>up(e,N[i]));this.mid.forEach((e,i)=>up(e,M[i]));this.nn=N.reduce((a,b)=>a+b,0);this.nm=M.reduce((a,b)=>a+b,0)}
}
export {KIND,IMP,Grow};

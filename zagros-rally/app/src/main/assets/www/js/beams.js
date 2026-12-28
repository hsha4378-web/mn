// The light of street lamps and headlights made visible by rain in the air: soft cones without any lighting work, one draw call for all lamps.
// Weak phones draw none of them. h: scene, tiles() and lit(x,z) of the world.
import {T,U,clamp} from './gfx.js';
const VS=`attribute vec4 aB;varying vec2 q;varying vec3 vN,vV,vW;varying float k;void main(){vec3 p=position;q=uv;vec4 w=
#ifdef USE_INSTANCING
modelMatrix*instanceMatrix*vec4(p,1.);vN=normalize(mat3(modelMatrix)*mat3(instanceMatrix)*normal);
#else
modelMatrix*vec4(p,1.);vN=normalize(mat3(modelMatrix)*normal);
#endif
vW=w.xyz;vV=cameraPosition-w.xyz;float d=length(vV);k=smoothstep(1.5,7.,d)*smoothstep(130.,70.,d);gl_Position=projectionMatrix*viewMatrix*w;}`,
FS=`uniform vec3 uC;uniform float uK,uTime,uP;uniform sampler2D tN;varying vec2 q;varying vec3 vN,vV,vW;varying float k;void main(){float f=abs(dot(normalize(vN),normalize(vV)));float r=.65+.7*texture2D(tN,vec2((vW.x+vW.z)*.11,vW.y*.035+uTime*.55)).g;float a=pow(f,2.6)*pow(q.y,uP)*k*r*uK;gl_FragColor=vec4(uC*a,1.);}`;
const mat=(c,p)=>new T.ShaderMaterial({vertexShader:VS,fragmentShader:FS,transparent:true,depthWrite:false,blending:T.AdditiveBlending,toneMapped:false,uniforms:{uC:{value:new T.Color(c)},uK:{value:0},uP:{value:p},uTime:U.uTime,tN:U.tN}});
const MAX=44,M=new T.Matrix4();
export class Beams{
  constructor(h){this.h=h;this.t=0;/* uv.y is 1 at the lamp and 0 at the ground */const G=new T.CylinderGeometry(.14,3.1,7.3,18,1,true).translate(0,-3.65,0);this.m=new T.InstancedMesh(G,mat('#ffbd6e',1.5),MAX);this.m.frustumCulled=false;this.m.count=0;this.m.renderOrder=6;this.m.visible=false;h.scene.add(this.m);
    const H=new T.CylinderGeometry(.09,1.25,11,16,1,true).translate(0,-5.5,0).rotateX(Math.PI/2);this.hl=[-1,1].map(()=>{const e=new T.Mesh(H,this.hm||(this.hm=mat('#fff0d2',2.2)));e.visible=false;e.renderOrder=6;e.matrixAutoUpdate=false;h.scene.add(e);return e})}
  /* n: how many lamps at most; car: the vehicle whose headlights are on, or null */
  update(dt,x,z,n,car){const w=clamp(U.uWet.value*2-1,0,1)*(1-U.uSnow.value),k=clamp(U.uNight.value*3-2,0,1)*(.22+.78*w),on=n>0&&k>.02;this.m.visible=on;for(const e of this.hl)e.visible=false;if(!on)return;this.m.material.uniforms.uK.value=.3*k;
    if((this.t-=dt)<0){this.t=.5;const L=[],put=(X,Y,Z)=>{const d=Math.hypot(X-x,Z-z);if(d<125)L.push([d,X,Y,Z])};for(const o of this.h.tiles()){const r=o.r;if(!r||r.X===undefined||r.X>x+130||r.X+256<x-130||r.Z>z+130||r.Z+256<z-130)continue;const a=r.lamps||[],p=r.poles||[];for(let i=0;i<a.length;i+=4)put(a[i]+Math.sin(a[i+3])*1.85,a[i+1]+7.7,a[i+2]+Math.cos(a[i+3])*1.85);for(let i=0;i<p.length;i+=7)if(this.h.lit(p[i]-r.X,p[i+2]-r.Z))put(p[i]-Math.sin(p[i+3])*1.66,p[i+1]+7.6,p[i+2]-Math.cos(p[i+3])*1.66)}
      L.sort((a,b)=>a[0]-b[0]);const c=this.m.count=Math.min(L.length,n,MAX);for(let i=0;i<c;i++)this.m.setMatrixAt(i,M.makeTranslation(L[i][1],L[i][2],L[i][3]));this.m.instanceMatrix.needsUpdate=true}
    if(car&&w>.1){this.hm.uniforms.uK.value=.2*k;const u=car.g.userData;this.hl.forEach((e,i)=>{e.matrix.copy(car.o.matrixWorld).multiply(M.makeTranslation((i?1:-1)*u.hw*.72,.1,-u.hl+.05));e.matrixWorld.copy(e.matrix);e.matrixWorldNeedsUpdate=false;e.visible=true})}}
}

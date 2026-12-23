// The person's blood: how much is left, drops and stains, the red edge of the picture, recovering, and the end of the game.
import {T,U,clamp,lerp,smooth,noise2} from './gfx.js';
const R=(a,b)=>a+Math.random()*(b-a),TAU=Math.PI*2,N=84;
/* four kinds of stain in one picture: a pool, a splash, a single drop, a smear */
function splats(){
  const c=document.createElement('canvas');c.width=c.height=512;const k=c.getContext('2d');
  const blob=(x,y,r,n,j,sx=1,sy=1,a=0)=>{const p=[];for(let i=0;i<n;i++){const q=r*(1+R(-j,j)),t=i/n*TAU,u=Math.cos(t)*q*sx,v=Math.sin(t)*q*sy;p.push([x+u*Math.cos(a)-v*Math.sin(a),y+u*Math.sin(a)+v*Math.cos(a)])}k.beginPath();for(let i=0;i<=n;i++){const a=p[i%n],b=p[(i+1)%n],m=[(a[0]+b[0])/2,(a[1]+b[1])/2];i?k.quadraticCurveTo(a[0],a[1],m[0],m[1]):k.moveTo(m[0],m[1])}k.closePath();k.fill()};
  const red=(a=1,d=0)=>`rgba(${104-d*46|0},${7-d*4|0},${10-d*6|0},${a})`;
  for(let v=0;v<4;v++){k.save();k.translate((v&1)*256+128,(v>>1)*256+128);k.beginPath();k.rect(-126,-126,252,252);k.clip();
    if(v===0){k.fillStyle=red(.55);blob(0,0,97,15,.13);k.fillStyle=red(.97);blob(0,0,91,15,.13);const q=k.createRadialGradient(5,7,8,0,0,92);q.addColorStop(0,red(.95,.85));q.addColorStop(.55,red(.75,.6));q.addColorStop(.85,red(.25,.3));q.addColorStop(1,red(0));k.fillStyle=q;blob(0,0,91,15,.1);for(let i=0;i<11;i++){const a=R(0,TAU),d=R(98,120);k.fillStyle=red(.95);blob(Math.cos(a)*d,Math.sin(a)*d,R(1.5,6),7,.15)}}
    if(v===1){k.fillStyle=red(.95);blob(0,0,34,13,.3);k.fillStyle=red(.7,.6);blob(0,2,20,9,.2);for(let i=0;i<64;i++){const a=R(0,TAU),d=30+Math.abs(R(-1,1)*R(0,1))*96,r=lerp(8,1.4,clamp((d-30)/80,0,1))*R(.5,1.25);k.fillStyle=red(R(.8,1));blob(Math.cos(a)*d,Math.sin(a)*d,r,7,.14,1+R(0,1.5)*(d>52?1:0),1,a)}}
    if(v===2){k.fillStyle=red(.96);blob(0,0,70,19,.09);for(let i=0;i<13;i++){const a=i/13*TAU+R(-.1,.1);blob(Math.cos(a)*74,Math.sin(a)*74,R(5,15),7,.2,1.7,.7,a)}k.fillStyle=red(.55,.7);blob(5,7,46,11,.1);for(let i=0;i<6;i++){const a=R(0,TAU),d=R(96,118);k.fillStyle=red(.95);blob(Math.cos(a)*d,Math.sin(a)*d,R(2,5),7,.15)}}
    if(v===3){for(let i=0;i<26;i++){k.fillStyle=red(R(.25,.6));blob(R(-46,46),R(-20,20),R(5,13),9,.25,R(2.5,5),R(.4,.9),R(-.12,.12))}k.fillStyle=red(.9);blob(-58,0,30,11,.22,1.2,.85);for(let i=0;i<9;i++){k.fillStyle=red(.9);blob(R(30,115),R(-28,28),R(1.5,4.5),7,.15,1.6,1)}}
    k.restore()}
  const t=new T.CanvasTexture(c);t.colorSpace=T.SRGBColorSpace;t.anisotropy=4;return t}
/* stains on the ground: the oldest gives way to the newest */
class Stains{
  constructor(g){const G=this.G=new T.BufferGeometry(),I=[],mk=(k,n)=>{const a=new T.BufferAttribute(new Float32Array(N*4*n),n);a.setUsage(T.DynamicDrawUsage);G.setAttribute(k,a);return a};this.p=mk('position',3);this.n=mk('normal',3);this.c=mk('color',4);this.u=mk('uv',2);for(let i=0;i<N;i++)I.push(i*4,i*4+1,i*4+2,i*4,i*4+2,i*4+3);G.setIndex(I);
    const m=this.m=new T.Mesh(G,new T.MeshStandardMaterial({map:splats(),vertexColors:true,transparent:true,depthWrite:false,roughness:.3,metalness:0,polygonOffset:true,polygonOffsetFactor:-5,polygonOffsetUnits:-5}));m.frustumCulled=false;m.receiveShadow=true;m.renderOrder=1;m.visible=false;g.scene.add(m);this.L=[];this.i=0}
  /* x,y,z on the ground, n = its slope, s = size now, s1 = size it grows to */
  add(x,y,z,n,s,v=2,s1=s,rate=.2){if(!this.L.length||Math.hypot(x-this.m.position.x,z-this.m.position.z)>500){this.m.position.set(Math.round(x),0,Math.round(z));this.L.length=0;this.i=0;this.c.array.fill(0);this.c.needsUpdate=true}
    const q={i:this.i,x,y,z,n,s,s1,v,rate,a:R(0,TAU)};this.i=(this.i+1)%N;this.L=this.L.filter(o=>o.i!==q.i);this.L.push(q);this.put(q);this.m.visible=true;return q}
  put(q){const o=this.m.position,[nx,ny,nz]=q.n,c=Math.cos(q.a)*q.s/2,s=Math.sin(q.a)*q.s/2,k=q.i*4,U0=(q.v&1)*.5,V0=.5-(q.v>>1)*.5;/* the square lies in the slope: its height follows from the normal */[[-1,-1],[-1,1],[1,1],[1,-1]].forEach(([a,b],j)=>{const x=a*c-b*s,z=a*s+b*c;this.p.setXYZ(k+j,q.x+x-o.x,q.y+.016-(nx*x+nz*z)/ny,q.z+z-o.z);this.n.setXYZ(k+j,nx,ny,nz);this.c.setXYZW(k+j,1,1,1,1);this.u.setXY(k+j,U0+(a*.496+.5)*.5,V0+(b*.496+.5)*.5)});for(const a of[this.p,this.n,this.c,this.u])a.needsUpdate=true}
  up(dt){for(const q of this.L)if(q.s<q.s1){q.s=Math.min(q.s1,q.s+dt*q.rate*(1.05-q.s/q.s1));this.put(q)}}
  clear(){this.L.length=0;this.i=0;this.m.visible=false;this.c.array.fill(0);this.c.needsUpdate=true}
}
/* the red edge of the picture, painted once: it runs inwards unevenly, with some drops near the corners */
function edge(cv,tex){const k=cv.getContext('2d'),W=cv.width,H=cv.height,w=W/2,h=H/2,c=document.createElement('canvas');c.width=w;c.height=h;const q=c.getContext('2d'),I=q.createImageData(w,h),D=I.data,sd=R(0,90);
  for(let y=0;y<h;y++)for(let x=0;x<w;x++){const u=Math.abs(x/w*2-1),v=Math.abs(y/h*2-1),r=(u**4+v**4)**.25*.72+Math.hypot(u,v)*.28,n=noise2(x*.021,y*.021,sd)*.5+noise2(x*.06,y*.06,sd+1)*.32+noise2(x*.17,y*.17,sd+2)*.18,a=smooth(.60,1.16,r+n*.2),f=smooth(.86,1.02,r+n*.42),i=(y*w+x)*4;D[i]=lerp(140,62,a);D[i+1]=lerp(8,0,a);D[i+2]=lerp(12,3,a);D[i+3]=255*clamp(a*.72+f*.3,0,.97)}
  q.putImageData(I,0,0);k.imageSmoothingEnabled=true;k.drawImage(c,0,0,W,H);
  for(let i=0;i<15;i++){const a=R(0,TAU),x=W/2+Math.sign(Math.cos(a))*Math.abs(Math.cos(a))**.45*W*R(.41,.5),y=H/2+Math.sign(Math.sin(a))*Math.abs(Math.sin(a))**.45*H*R(.38,.5),s=R(26,92),v=[1,1,2,1][i%4];k.save();k.translate(x,y);k.rotate(R(0,TAU));k.globalAlpha=R(.4,.8);k.drawImage(tex,(v&1)*256,(v>>1)*256,256,256,-s/2,-s/2,s,s);k.restore()}}

export class Life{
  /* o: floor(x,z,y) → height of what one stands on, slope(x,z,y) → its normal, drops = the particles that fall */
  constructor(g,o){this.g=g;this.o=o;this.st=new Stains(g);this.el=document.getElementById('hurt');this.drawn=false;this.q=[];this.t=this.d=this.c=0;this.reset()}
  /* unhurt and clean */
  reset(){this.hp=1;this.open=0;this.fl=0;this.dead=0;this.why='';this.last=-99;this.body=0;this.cv=this.pk=0;this.beat=0;this.way=0;this.pool=null;this.dim=1;this.sh=-1}
  /* lose some blood: 1 is all of it */
  take(a,why,time){this.hp=Math.max(0,this.hp-a);this.why=why;this.last=time;this.open=Math.min(1,this.open+a*1.5);this.fl=Math.min(1,this.fl+.28+a*1.5);this.body=Math.min(1,Math.max(this.body,1-this.hp)+a*.35)}
  heal(a){this.hp=Math.min(1,this.hp+a);this.open=0;if(this.hp>.95)this.body=0}
  /* drops thrown from a point; every one leaves its mark where it comes down */
  spray(x,y,z,vx,vy,vz,n,time){const f=lerp(1,.32,U.uNight.value);for(let i=0;i<n;i++){const a=vx+R(-1.5,1.5),b=vy+R(-.4,2.4),c=vz+R(-1.5,1.5),g0=this.o.floor(x+a*.35,z+c*.35,y),h=Math.max(0,y-g0),t=clamp((b+Math.sqrt(b*b+19.6*h))/9.8,.05,1.6);this.o.drops.add(x+R(-.08,.08),y+R(-.1,.1),z+R(-.08,.08),a,b,c,t,R(.022,.05),0,[.36*f,.012*f,.016*f],1,9.8);if(i%2===0||n<6)this.q.push([time+t,x+a*t,z+c*t,g0,R(.05,.15),Math.random()<.3?1:2])}}
  mark(x,z,y,s,v,s1,rate){const h=this.o.floor(x,z,y+.3);if(Math.abs(h-y)>1.2)return null;return this.st.add(x,h,z,this.o.slope(x,z,h),s,v,s1,rate)}
  /* once per frame; who = {foot, me (body), v speed, lie (lies on the ground), at(bone) → [x,y,z]} */
  update(dt,time,who,play){
    for(let i=this.q.length-1;i>=0;i--)if(this.q[i][0]<=time){const[,x,z,y,s,v]=this.q[i];this.q.splice(i,1);this.mark(x,z,y,s,v)}
    this.st.up(dt);this.fl=Math.max(0,this.fl-dt*(this.fl>.5?1.1:.55));
    if(this.open>0&&!this.dead){/* an open wound goes on bleeding for a while */const a=this.open;this.open=Math.max(0,a-dt*.075);this.hp=Math.max(0,this.hp-a*dt*.02);if(this.hp<=0)this.why='bled';if(who.foot&&!who.lie){this.way+=dt*(.55+who.v)*(.35+a);if(this.way>.5){this.way=R(-.2,.15);const p=who.at(Math.random()<.5?9:0);this.spray(p[0],p[1],p[2],who.vx*.8,-.2,who.vz*.8,1,time)}}
      else if(who.foot&&who.lie&&!this.pool&&who.rest>.2&&a>.25){const p=who.at(5);this.pool=this.mark(p[0],p[2],who.me.y,.08,0,.22+a*.3,.12)}}
    if(!who.lie)this.pool=null;
    if(this.dead&&who.foot&&who.rest>.1&&(!this.pool||!this.pool.big)){const p=who.at(3);this.pool=this.mark(p[0],p[2],who.me.y,.15,0,1.25,.26)||{};this.pool.big=1}
    /* the body mends itself slowly: up to six tenths; all of it needs a doctor, medicine or food */
    if(!this.dead&&time-this.last>9&&this.open<=0&&this.hp<who.cap)this.hp=Math.min(who.cap,this.hp+dt*.012);
    if(!this.dead)this.body=Math.max(this.body-dt*.012,clamp((1-this.hp)*1.05-.12,0,1));
    const low=this.dead?0:smooth(.34,.08,this.hp),b=low>0?.5+.5*Math.sin(time*(4.6+low*3)):0;if(low>0&&(this.beat-=dt)<0){this.beat=lerp(1.05,.68,low);play('heart',.35+.65*low)}
    const e=clamp(Math.max(this.fl,low*(.34+.3*b),this.dead?.62:0),0,1);if(e>0&&!this.drawn){this.drawn=true;edge(this.el,this.st.m.material.map.image)}if(Math.abs(e-this.sh)>.004||e===0&&this.sh!==0){this.sh=e;this.el.style.opacity=e.toFixed(3)}
    const u=this.g.cu.uSat,s=this.dead?.1:lerp(1.08,.42,low);u.value+=(s-u.value)*Math.min(1,dt*(this.dead?1.5:3));this.dim+=((this.dead?.74:1)-this.dim)*Math.min(1,dt*1.6)}
}

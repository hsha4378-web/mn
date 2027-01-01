// Easy flying. The stick only says where to go: sideways turns, up climbs, down sinks, letting go flies on straight and level.
// Height, speed and distance from everything below look after themselves. It also flies to a chosen place, circles there, and lands.
const clamp=(v,a,b)=>v<a?a:v>b?b:v,angD=a=>Math.atan2(Math.sin(a),Math.cos(a)),CELL=8,LEN=190;
export class Pilot{
  /* map() = the map, tiles() = scenery that is loaded now */
  constructor(map,tiles){this.map=map;this.tiles=tiles;this.reset()}
  reset(){this.up=0;this.mode='';this.hold=null;this.to=null;this.strip=null;this.ph='';this.t=0;this.cm=-99;this.off=0;this.said=''}
  /* how high the things around (x,z) reach, cell by cell */
  grid(x,z,R){const T=new Map(),put=(a,b,r,y)=>{for(let i=Math.floor((a-r)/CELL);i<=Math.floor((a+r)/CELL);i++)for(let j=Math.floor((b-r)/CELL);j<=Math.floor((b+r)/CELL);j++){const k=i*65536+j,o=T.get(k);if(o===undefined||o<y)T.set(k,y)}};
    for(const o of this.tiles()){const r=o.r;if(!r||r.X>x+R||r.Z>z+R||r.X+256<x-R||r.Z+256<z-R)continue;for(const k of r.cl)if(!k.gone)put(k[0],k[2],Math.hypot(k[3],k[8]?0:k[5]||0)+.6,k[1]+k[4]);const q=r.or;if(q)for(let i=0;i<q.length;i+=5)put(q[i]+r.X,q[i+2]+r.Z,1.2,q[i+1]+3*q[i+3])}return T}
  top(x,z){const v=this.G&&this.G.get(Math.floor(x/CELL)*65536+Math.floor(z/CELL));return v===undefined?-1e9:v}
  /* an open, level piece of ground to land on, with a free way down to it */
  find(p,yaw){const m=this.map(),T=this.grid(p.x,p.z,1500);if(!T.size)return null;const top=(x,z)=>{const v=T.get(Math.floor(x/CELL)*65536+Math.floor(z/CELL));return v===undefined?-1e9:v},have=(x,z)=>this.tiles().some(o=>o.r&&x>=o.r.X&&z>=o.r.Z&&x<o.r.X+256&&z<o.r.Z+256),W=(m.city&&m.city.wires||[]).map(w=>[m.city.pylons[w[0]],m.city.pylons[w[1]]]),cut=(a,b)=>W.some(([c,d])=>{const f=(p,q,r)=>(q[0]-p[0])*(r[1]-p[1])-(q[1]-p[1])*(r[0]-p[0]);return f(a,b,c)*f(a,b,d)<0&&f(c,d,a)*f(c,d,b)<0});
    let best=null,bs=1e9;const L=[];for(let i=0;i<900;i++){const a=i*2.39996,r=130+1050*Math.sqrt(i/900),x=p.x-Math.sin(yaw)*200+Math.cos(a)*r,z=p.z-Math.cos(yaw)*200+Math.sin(a)*r;for(let k=0;k<4;k++)L.push([x,z,i*.7+k*Math.PI/2])}
    for(const[x,z,h]of L){const dx=-Math.sin(h),dz=-Math.cos(h),ix=x-dx*430,iz=z-dz*430,s=Math.hypot(ix-p.x,iz-p.z)+Math.abs(angD(h-yaw))*110;if(s>=bs||x<m.BX[0]+500||z<m.BX[1]+500||x>m.BX[2]-500||z>m.BX[3]-500)continue;let ok=true;
      for(let t=-10;ok&&t<=LEN+20;t+=CELL*.8)for(const u of[-7,0,7])if(top(x+dx*t-dz*u,z+dz*t+dx*u)>-1e8){ok=false;break}if(!ok||!have(x,z)||!have(x+dx*LEN,z+dz*LEN))continue;
      const y0=m.ground(x,z);let y1=y0,sl=0;for(let t=0;ok&&t<=LEN;t+=9){const y=m.ground(x+dx*t,z+dz*t),e=Math.abs(m.ground(x+dx*t-dz*4,z+dz*t+dx*4)-m.ground(x+dx*t+dz*4,z+dz*t-dx*4));if(Math.abs(y-y1)>.75||e>.8||m.water(x+dx*t,z+dz*t)>y-.3)ok=false;sl=y-y0;y1=y}if(!ok||Math.abs(sl)>9)continue;
      for(let t=12;ok&&t<=300;t+=CELL*.8)for(const u of[-6,0,6]){const a=x-dx*t-dz*u,b=z-dz*t+dx*u,g=y0+t*.12-2;if(top(a,b)>g||m.ground(a,b)>g+.6){ok=false;break}}if(!ok||cut([x-dx*330,z-dz*330],[x+dx*(LEN+30),z+dz*(LEN+30)]))continue;bs=s;best={x,z,dx,dz,h,y:y0}}
    return best}
  land(p,yaw){this.mode='land';this.ph='go';this.strip=this.find(p,yaw);this.t=0;this.hold=null;return this.strip}
  go(t){this.mode='to';this.to={x:t[1],z:t[2]};this.hold=null}
  stop(){this.mode='';this.strip=null;this.to=null;this.hold=null}
  /* what the machine is to do now → v.cmd = {w turning rad/s to the left, c climbing m/s, v speed}. st, pi: the stick; returns 'free' when the user took over, 'down' when it has landed */
  step(dt,v,I){const m=this.map(),q=v.b.translation(),l=v.b.linvel(),sp=v.v,R=v.b.rotation(),fx=-2*(R.x*R.z+R.w*R.y),fz=-(1-2*(R.x*R.x+R.y*R.y)),hs=Math.hypot(l.x,l.z),yaw=hs>6?Math.atan2(-l.x,-l.z):Math.atan2(-fx,-fz);let ret='';
    const sx=I.st,sy=Math.abs(I.pi)<.3*Math.abs(sx)+.06?0:I.pi,hand=Math.abs(sx)>.12||Math.abs(sy)>.12;v.ez=true;const J=v.c.jet,vk=v.c.v/(J?190:80),far=J?clamp(sp/60,1,2.6):1;
    if(this.mode&&hand&&!v.onW){this.stop();ret='free'}
    if(v.onW&&this.mode==='land'&&this.ph==='final'){/* rolling out along the strip */const s=this.strip,lat=(q.x-s.x)*-s.dz+(q.z-s.z)*s.dx;I.th=I.n=0;I.br=1;I.st=clamp(angD(yaw-s.h)*1.2-lat*.05,-.6,.6);v.cmd=null;if(sp<.7){this.stop();ret='down'}return ret}
    /* the jet rises straight up from wherever it stands, clear of trees and wires, before it flies off */if(J){if(v.onW&&I.th&&sp<30&&!this.mode)this.up=v.alt+17;else if(this.up&&(!v.onW&&v.alt>this.up||I.br||this.mode))this.up=0;if(this.up){if(!I.th&&v.onW)this.up=0;else{v.cmd={w:0,c:13,v:14,up:true,hov:1};this.hold=null;return ret}}}
    if(v.onW&&!(I.th&&sp>20)){v.cmd=null;this.hold=null;return ret}
    let w=-Math.sign(sx)*Math.pow(Math.abs(sx),1.35)*(J?1.5*v.c.h/1.6*clamp(95/Math.max(sp,60),.62,1):.62*clamp(50/Math.max(sp,40),.6,1)),V=(I.n?(J?225:104):I.th?(J?165:76):I.br?27/vk:J?70:38)*vk,c,clear=11,fin=false;
    const steer=(x,z,k=1.3)=>clamp(angD(Math.atan2(-(x-q.x),-(z-q.z))-yaw)*k,J?-.9:-.5,J?.9:.5);
    if(this.mode==='to'){const o=this.to,D=Math.hypot(q.x-o.x,q.z-o.z),r=210;if(D>r*1.7)w=steer(o.x,o.z);else{/* round and round above the place */const a=Math.atan2(q.z-o.z,q.x-o.x)+.55;w=steer(o.x+Math.cos(a)*r,o.z+Math.sin(a)*r);if(!this.said){this.said='there';ret='there'}}if(this.hold===null)this.hold=Math.max(q.y,m.ground(o.x,o.z)+90);if(!I.th&&D>900)V=J?130:60}
    else if(this.mode==='land'){const s=this.strip;V=32;if(!s){if((this.t-=dt)<-2.5){this.t=0;this.strip=this.find(q,yaw);this.ph='go'}}else{
      const X=q.x-s.x,Z=q.z-s.z,al=X*s.dx+Z*s.dz,la=X*-s.dz+Z*s.dx,er=angD(s.h-yaw);
      if(this.ph==='go'){if(al<-230&&al>-1100&&Math.abs(la)<Math.min(120,-al*.3)&&Math.abs(er)<.7)this.ph='final';else{if(!this.sd)this.sd=la<0?-1:1;const gx=s.x-s.dx*560-s.dz*this.sd*170,gz=s.z-s.dz*560+s.dx*this.sd*170;w=steer(gx,gz);if(Math.hypot(q.x-gx,q.z-gz)<85)this.ph='turn'}this.hold=s.y+48}
      if(this.ph==='turn'||this.ph==='final'){const f=al+clamp(-al*.45,46,120);w=steer(s.x+s.dx*f,s.z+s.dz*f,2);if(this.ph==='turn'){this.hold=s.y+48;if(Math.abs(la)<14&&Math.abs(er)<.25)this.ph='final';else if(al>-240)this.ph='go'}
        if(this.ph==='final'){if(al>-150&&(Math.abs(la)>5||Math.abs(er)>.2)&&v.alt>6||al>LEN*.45){this.ph='go';this.sd=0}else if(al>-330){fin=true;const h=Math.max(0,-al-8)*.12+s.y+1;c=clamp((h-q.y)*1.6-32*.12*(al<-14?1:0),-6.5,2);if(v.alt<4)c=Math.max(c,-Math.max(.55,v.alt*.7));if(al>-8)c=-.8;V=al>-60?28:31}}}}}
    /* what lies on the way within the next seconds, along the bend it is flying */
    if((this.off-=dt)<0){this.off=J?.03:.12;if(!this.G||Math.hypot(this.gx-q.x,this.gz-q.z)>150||(this.ga+=J?.03:.12)>(J?1.5:6)){this.G=this.grid(q.x,q.z,460*far);this.gx=q.x;this.gz=q.z;this.ga=0}const k=clamp((v.tw||0)/Math.max(sp,20),-.02,.02);let x=q.x,z=q.z,y=yaw,cm=-99;clear=I.br&&I.pi<-.15?0:J?20:11;for(let d=0;d<=300*far;d+=18){let h=Math.max(m.ground(x,z),m.water(x,z))+clear;if(clear)for(const u of J?[-13,-7,0,7,13]:[-6,0,6]){const t=this.top(x+Math.cos(y)*u,z-Math.sin(y)*u);if(t>-1e8)h=Math.max(h,t+(J?13:5))}cm=Math.max(cm,(h-q.y)/Math.max(.8,d/Math.max(sp,20)));y+=k*18;x-=Math.sin(y)*18;z-=Math.cos(y)*18}this.cm=cm}
    if(c===undefined){if(sy){c=sy*(J?clamp(sp*.45,14,62):sy>0?12:14);this.hold=null}else{if(this.hold===null)this.hold=q.y+l.y*.5;c=clamp((this.hold-q.y)*1.1,J?-12:-5,J?12:5)}}
    if(!fin){if(this.cm>c){c=Math.min(this.cm,J?75:24);if(this.cm>.5&&!sy&&this.mode!=='land')this.hold=Math.max(this.hold??q.y,q.y)}if(this.cm>(J?45:13))V=Math.min(V,J?70:30);if(q.y-m.ground(q.x,q.z)>(J?900:560))c=Math.min(c,0);if(J&&c<0&&!(I.br&&I.pi<-.15))c=Math.max(c,-Math.max(.6,(v.alt-14)*.8));if(v.alt<9&&c<0)c=Math.max(c,-Math.max(.6,v.alt*.6))}
    if(v.onW||v.alt<3&&I.th)c=Math.max(c,6);v.cmd={w,c,v:V,up:v.onW>0};return ret}
}

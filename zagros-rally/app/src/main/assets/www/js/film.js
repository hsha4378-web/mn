// The short film before the story begins: who the player is and why he comes back. Played with the game's own street, people and light, so it weighs nothing.
// Everything stands beside the road the player is on. h: what main.js lends (see FILM there).
import * as T from './three.module.min.js';
const ease=t=>t*t*(3-2*t),mix=(a,b,t)=>a+(b-a)*t;
/* th: the weather (THEMES in gfx.js); s: how long in seconds; who: [person, ahead, to the side (m), turned (0 looks at the camera's side of the street), speed, clip, colours];
   eye, look: [from, to] as [ahead, side, up]; me: the player himself in the place of the person */
export const SHOTS=[
  {th:2,s:6,t:'بیست ساڵ لەمەوبەر، شەوێک پارەی چل ماڵ لە سیروان ون بوو.',eye:[[-30,-26,34],[8,-14,24]],look:[[30,10,0],[46,8,0]]},
  {th:2,s:6,t:'هەموو خەڵک وتیان: «یوسف دزیویەتی.» یوسف باپیری من بوو.',who:[['k3',12,0,0,0,'idle']],eye:[[7.2,-1.6,1.7],[8.9,-.8,1.62]],look:[[12,0,1.45],[12,0,1.55]]},
  {th:2,s:6,t:'هەمان شەو یوسف ڕۆیشت. کەس نەیزانی بۆ کوێ.',who:[['k3',9,0,Math.PI,1.05]],eye:[[5,-1.3,1.5],[5.6,-1,2.3]],look:[[12,0,1.3],[19,0,1.1]]},
  {th:0,s:6.5,t:'من لە شارێکی تر گەورە بووم. منداڵەکان پێیان دەوتم: «نەوەی دز».',who:[['b1',11,1.5,-.5,0,'idle'],['b2',12.6,-1.3,.9,0,'talk'],['b1',13.2,-.2,.6,0,'talk',['#7a2f2a','#2a2d33']]],eye:[[6.4,.6,1.35],[7.6,.9,1.3]],look:[[12,.3,1],[12,.6,1.05]]},
  {th:1,s:6.5,t:'ئێستا گەورە بووم. پارەیەکی کەمم هەیە و هیچ کارێکم نییە.',who:[['me',22,.4,0,1.25]],eye:[[8,-1.4,1.5],[7,-1,1.6]],look:[[21,.4,1.3],[13,.4,1.4]]},
  {th:1,s:7.5,t:'ڕۆژێک نامەیەکم بۆ هات. باپیرم نووسیبووی: «من دز نیم. ڕاستییەکە لە سیروانە.»',who:[['me',12,.3,.5,0,'idle']],paper:1,eye:[[9.6,-.9,1.75],[10.4,-.5,1.7]],look:[[12,.3,1.45],[12,.3,1.5]]},
  {th:1,s:6.5,t:'بۆیە گەڕامەوە سیروان. بەڵام خەڵک دەڵێن: «باپیریشی هەر دز بوو.»',who:[['m3',15,-1.4,.4,0,'talk'],['k1',16,.4,-.6,0,'talk']],eye:[[9,2.4,1.8],[10.6,1.8,1.7]],look:[[15.5,-.5,1.35],[15.5,-.5,1.4]]},
  {th:1,s:6.5,t:'من کار دەکەم و پیشانیان دەدەم کە من دز نیم. پاشان ڕاستییەکە دەدۆزمەوە.',eye:[[-9,-5,3],[-26,-20,26]],look:[[6,0,1],[40,6,0]]}];
const FADE=.5;
export class Film{
  constructor(h){this.h=h;this.on=false;this.P=[]}
  /* begins at the road under the player; f: what comes after it */
  begin(f){const h=this.h;if(this.on)return;this.on=true;this.f=f;const b=h.base();this.b=b;this.i=-1;this.late=0;this.back=h.theme();const d=this.d=document.createElement('div');d.id='film';d.innerHTML='<i></i><i></i><p dir="rtl"></p><b></b><button>تێپەڕاندن</button>';d.lastChild.onclick=()=>this.end();document.body.append(d);document.body.classList.add('film');this.cut()}
  /* a place of the set: ahead along the road, to its side, up */
  at(q){const b=this.b,x=b.x+b.dx*q[0]-b.dz*q[1],z=b.z+b.dz*q[0]+b.dx*q[1];return[x,(q[2]>9?Math.max(b.y,this.h.foot(x,z)):this.h.foot(x,z))+q[2],z]}
  clear(){for(const p of this.P)this.h.gone(p.p);this.P=[];if(this.pp){this.h.scene.remove(this.pp);this.pp.geometry.dispose();this.pp.material.dispose();this.pp=null}}
  cut(){this.clear();const s=SHOTS[++this.i],h=this.h;if(!s)return this.end();this.t=0;if(h.theme()!==s.th)h.setTheme(s.th);this.d.querySelector('p').textContent=s.t;const a=Math.atan2(-this.b.dx,-this.b.dz);
    for(const[k,f,r,y,v,c,col]of s.who||[]){const[x,Y,z]=this.at([f,r,0]),p=k==='me'?h.self(x,Y,z,a+y):h.person(k,x,Y,z,a+y);if(!p)continue;if(col)h.dye(p,...col);if(c)h.play(p,c);this.P.push({p,v})}
    if(s.paper&&this.P[0]){const p=this.P[0].p,m=this.pp=new T.Mesh(new T.PlaneGeometry(.21,.29),new T.MeshStandardMaterial({color:'#f1e6cc',roughness:.9,side:T.DoubleSide}));m.position.set(p.x+Math.sin(p.yaw)*.36,p.y+1.24,p.z+Math.cos(p.yaw)*.36);m.rotation.set(-.6,p.yaw,0,'YXZ');h.scene.add(m)}}
  /* moves the people and the camera; the picture is black for a moment between two shots */
  update(dt,cam){const s=SHOTS[this.i];/* the people of the next shot may still be on their way: this one stays a little longer */const nx=SHOTS[this.i+1],wait=nx&&(nx.who||[]).some(q=>q[0]!=='me'&&!this.h.has(q[0]))&&this.late<12;if(wait&&this.t+dt>s.s-FADE)this.late+=dt;else this.t+=dt;if(this.t>s.s){this.cut();if(!this.on)return;return this.update(0,cam)}const t=this.t,k=ease(Math.min(1,t/s.s)),h=this.h;
    for(const q of this.P){const p=q.p;if(q.v){p.x+=Math.sin(p.yaw)*q.v*dt;p.z+=Math.cos(p.yaw)*q.v*dt;p.y=h.foot(p.x,p.z);h.walk(p,q.v)}}
    const e=[0,1,2].map(i=>mix(s.eye[0][i],s.eye[1][i],k)),l=[0,1,2].map(i=>mix(s.look[0][i],s.look[1][i],k));cam.position.set(...this.at(e));cam.up.set(0,1,0);cam.lookAt(...this.at(l));cam.fov=e[2]>9?52:44;cam.updateProjectionMatrix();
    this.d.children[3].style.opacity=Math.max(0,1-t/FADE,1-(s.s-t)/FADE)}
  end(){if(!this.on)return;this.on=false;this.clear();this.d.remove();document.body.classList.remove('film');if(this.h.theme()!==this.back)this.h.setTheme(this.back);this.h.done();const f=this.f;this.f=null;if(f)f()}
}

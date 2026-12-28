// What a pilot sees written in the air: the name above every town, and close by above the places inside it.
import {T,clamp,lerp} from './gfx.js';
const V=new T.Vector3(),MAX=14;
/* towns beyond the edge of a full-size map: real direction and distance, metres from its middle */
const FAR={sirwan:[['ھەڵەبجە',4240,7345,2],['خورماڵ',8780,-5021,1],['سەیدسادق',-6527,-11094,1],['بیارە',16096,2995,1],['تەوێڵە',22224,5940,1],['ھەڵەبجەی تازە',-22336,-7123,1],['دەربەندیخان',-23154,15332,1],['پێنجوێن',1088,-41339,1],['عەربەت',-31956,-19274,1],['سلێمانی',-44905,-33576,3]]};
export class Names{
  constructor(el){this.S=[];for(let i=0;i<MAX;i++){const e=document.createElement('div');e.innerHTML='<i></i><b></b><small></small>';el.append(e);this.S.push({e,i:e.children[0],b:e.children[1],s:e.children[2],p:null,o:0,to:0,d:''})}this.t=this.mt=0;this.m=null;this.any=false;this.M=[]}
  /* the instruments keep their places free of names */
  mask(){this.M=[];for(const i of['mini','mset','bc','lt','tb','cn','bl_','hb','fix','ent','loc','plc','nav','st','sp','bn','bb','bg','ex','ld','ap']){const e=document.getElementById(i),r=e&&e.getBoundingClientRect();if(r&&r.width>2)this.M.push([r.left-3,r.top-2,r.right+3,r.bottom+2])}}
  build(m,key){this.m=m;const P=this.P=[],c=!!m.city,H=c?[20,62,80,125]:[24,48,72,98],R=c?[640,3600,5000,7000]:[0,2700,4400,7200],seen=new Set();
    const add=(n,x,z,s)=>{if(!n||seen.has(n))return;seen.add(n);P.push({n,x,z,s,g:m.base(x,z),h:H[s],r:R[s]})};
    for(const t of m.towns)if(t[5]!=='p')add(t[0],t[1],t[2],t[3]);if(c){for(const q of m.city.places||[])add(q.name,q.at[0],q.at[1],0);for(const t of m.towns)if(t[5]==='p'&&t[0]!=='مزگەوت'&&t[0]!=='یاریگا')add(t[0],t[1],t[2],0)}
    for(const[n,x,z,s]of FAR[key]||[])if(!(m.city&&m.city.more&&(n==='ھەڵەبجە'||n==='خورماڵ'&&m.city.more.next)))P.push({n,x,z,s,far:Math.hypot(x,z)});for(const s of this.S){s.p=null;s.o=0;s.e.style.opacity=0}}
  /* where a name stands on the screen: [x, y, size of the letters, y of the ground below it] or null */
  at(p,cam,W,H,out){const c=cam.position,f=H/2/Math.tan(cam.fov*Math.PI/360),u=clamp(H/390,.85,1.7);let x=p.x,z=p.z,y,D;if(p.far){/* on the horizon, in its true direction */const dx=p.x-c.x,dz=p.z-c.z,l=Math.hypot(dx,dz);x=c.x+dx/l*4000;z=c.z+dz/l*4000;y=c.y+175;D=l}else{y=p.g+p.h;D=Math.hypot(x-c.x,y-c.y,z-c.z)}
    V.set(x,y,z).applyMatrix4(cam.matrixWorldInverse);const q=-V.z;if(q<6)return null;V.applyMatrix4(cam.projectionMatrix);if(Math.abs(V.x)>1.15||V.y>1.25||V.y<-1)return null;
    out[0]=(V.x*.5+.5)*W;out[1]=(.5-V.y*.5)*H;out[2]=(p.far?[0,13,16,17][p.s]:clamp([13,24,36,58][p.s]/q*f,[11.5,14.5,18,22][p.s],[19,40,50,66][p.s]))*u;out[4]=D;if(!p.far){V.set(x,p.g+1,z).applyMatrix4(cam.matrixWorldInverse).applyMatrix4(cam.projectionMatrix);out[3]=(.5-V.y*.5)*H}else out[3]=0;return out}
  hid(p,c){/* behind a mountain? */if(p.far)return false;const m=this.m,y=p.g+p.h;for(let k=1;k<16;k++){const t=k/16;if(m.base(lerp(c.x,p.x,t),lerp(c.z,p.z,t))>lerp(c.y,y,t)+3)return true}return false}
  /* on = in the air; num = how a distance is written; goal = the town one is on the way to; mute = a name that is written large on the screen just now */
  update(dt,on,cam,m,key,num,goal,mute){
    if(!on&&!this.any)return;if(this.m!==m)this.build(m,key);cam.updateMatrixWorld();const W=innerWidth,H=innerHeight,c=cam.position;if((this.mt-=dt)<0){this.mt=1;this.mask()}/* as long as the town itself is in the picture its name stays whole inside the edge */const fit=(p,q)=>{const w=(p.w||p.n.length*.46)*q[2]/2+7,x=q[0];if(x<0||x>W)return w;q[0]=clamp(x,w,W-w);return w};
    if((this.t-=dt)<0){this.t=.22;const L=[];if(on)for(const p of this.P){if(p.n===mute)continue;const D=p.far||Math.hypot(p.x-c.x,p.z-c.z);if(!p.far&&D>p.r)continue;const q=this.at(p,cam,W,H,p.a||(p.a=[0,0,0,0,0]));if(q)L.push([p.n===goal?-1:p.far?5e3+D*.12:D/(1+p.s*1.3)+(p.s?0:500),p,q])}
      L.sort((a,b)=>a[0]-b[0]);const box=[],W_=[],ok=new Set();let small=0;for(const[,p,q]of L){if(ok.size>=MAX-3)break;if(!p.s&&small>5)continue;const x0=q[0],w=fit(p,q),h=q[2],b=[q[0]-w,q[1]-h*1.05,q[0]+w,q[1]+16];q[0]=x0;if(x0<-w*.5||x0>W+w*.5||this.M.some(o=>o[0]<b[2]&&o[2]>b[0]&&o[1]<b[3]&&o[3]>b[1])||box.some(o=>o[0]<b[2]&&o[2]>b[0]&&o[1]<b[3]&&o[3]>b[1])||this.hid(p,c))continue;box.push(b);ok.add(p);if(!p.s)small++}
      for(const s of this.S)if(s.p){s.to=ok.has(s.p)?1:0;ok.delete(s.p)}
      for(const p of ok){const s=this.S.find(s=>!s.p);if(!s)break;s.p=p;s.to=1;s.o=0;s.d='';s.b.textContent=p.n;s.e.className='s'+p.s+(p.far?' far':'')+(p.n===goal?' goal':'');if(!p.w)p.w=s.b.offsetWidth/48}}
    this.any=false;const A=this.A||(this.A=[0,0,0,0,0]);for(const s of this.S){const p=s.p;if(!p)continue;const q=on||s.o>0?this.at(p,cam,W,H,A):null;s.o+=clamp((on&&q?s.to:0)-s.o,-dt*3.2,dt*3.2);if(s.o<=.01&&(!s.to||!on||!q)){s.p=null;s.o=0;s.e.style.opacity=0;continue}this.any=true;if(!q)continue;
      const x0=q[0];fit(p,q);const f=p.far?1:clamp((p.r-q[4])/(p.r*.18),0,1)*clamp((q[4]-22)/40,0,1);s.e.style.opacity=(s.o*f*(p.far?.86:1)).toFixed(3);s.e.style.transform=`translate3d(${q[0].toFixed(1)}px,${q[1].toFixed(1)}px,0)`;s.b.style.transform=`translateX(-50%) scale(${(q[2]/48).toFixed(4)})`;const d=num(q[4]);if(d!==s.d){s.d=d;s.s.textContent=d}if(!p.far)s.i.style.transform=`scaleY(${Math.abs(x0-q[0])>3?0:Math.max(0,(q[3]-q[1]-19)/100).toFixed(3)})`}}
}

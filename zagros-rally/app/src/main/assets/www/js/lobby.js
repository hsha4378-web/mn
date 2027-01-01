// The lobby: a hall of its own, not a place of the map. It stands round the car wherever that is parked and everything else of the world is left out of the picture,
// so that the way into the game stays as short as before: the place where the player was is already there.
import {T,U} from './gfx.js';
/* metres: how wide and how high the hall is; the widest machine is looked at from 16 m */
export const HALL={r:21,h:7.5};
const cv=(w,h,f)=>{const c=document.createElement('canvas');c.width=w;c.height=h;f(c.getContext('2d'),w,h);const t=new T.CanvasTexture(c);t.colorSpace=T.SRGBColorSpace;t.anisotropy=4;return t};
export class Lobby{
  constructor(g){this.g=g;this.on=false;this.o=null;this.V=[]}
  build(){const o=this.o=new T.Group(),{r,h}=HALL;
    /* the floor: dark, polished, with the sun of Kurdistan (21 rays) drawn into it in thin gold */
    const floor=cv(1024,1024,(k,w)=>{const m=w/2,G=k.createRadialGradient(m,m,0,m,m,m);G.addColorStop(0,'#4a525e');G.addColorStop(.35,'#2c323b');G.addColorStop(1,'#12151a');k.fillStyle=G;k.fillRect(0,0,w,w);k.strokeStyle='#00000055';k.lineWidth=1.5;for(let i=1;i<12;i++){k.beginPath();k.moveTo(i*w/12,0);k.lineTo(i*w/12,w);k.moveTo(0,i*w/12);k.lineTo(w,i*w/12);k.stroke()}
      k.fillStyle='#c9973a55';k.beginPath();for(let i=0;i<42;i++){const a=i*Math.PI/21,q=w*(i%2?.185:.285);k.lineTo(m+Math.cos(a)*q,m+Math.sin(a)*q)}k.closePath();k.fill();k.strokeStyle='#e9bd5e99';k.lineWidth=3;k.stroke()});
    const f=new T.Mesh(new T.CircleGeometry(r,64).rotateX(-Math.PI/2),new T.MeshStandardMaterial({map:floor,roughness:.38,metalness:.15}));f.receiveShadow=true;
    /* the wall: panels with strips of warm light, three times round */
    const draw=e=>cv(2048,360,(k,w,H)=>{k.fillStyle=e?'#000':'#232a34';k.fillRect(0,0,w,H);const n=8;for(let i=0;i<n;i++){const x=i*w/n,b=w/n;if(!e){const G=k.createLinearGradient(x,0,x+b,0);G.addColorStop(0,'#1b212a');G.addColorStop(.5,'#39424f');G.addColorStop(1,'#1b212a');k.fillStyle=G;k.fillRect(x+10,16,b-20,H-44)}k.fillStyle=e?'#ffb655':'#ffe2b0';k.fillRect(x-3,26,6,H-64)}
      k.fillStyle=e?'#5a3a12':'#b98a3c';k.fillRect(0,H-22,w,5);k.textAlign='center';k.textBaseline='middle';k.direction='ltr';k.font='700 104px Marhey';k.fillStyle=e?'#9fb4cc':'#f4f7fb';k.fillText('MY TOWN',w/8*2.5,H*.42);k.direction='rtl';k.font='700 92px Marhey';k.fillStyle=e?'#c98a2c':'#ffc95e';k.fillText('گەڕانی کوردستان',w/8*6.5,H*.42)});
    const a=draw(0),e=draw(1);for(const t of[a,e]){t.wrapS=T.RepeatWrapping;t.repeat.set(-3,1)}
    const wall=new T.Mesh(new T.CylinderGeometry(r,r,h,64,1,true).translate(0,h/2,0),new T.MeshStandardMaterial({map:a,emissiveMap:e,emissive:0xffffff,emissiveIntensity:1.5,roughness:.7,side:T.BackSide}));
    const top=new T.Mesh(new T.CircleGeometry(r,48).rotateX(Math.PI/2).translate(0,h,0),new T.MeshStandardMaterial({color:'#15191f',roughness:.9})),glow=new T.MeshBasicMaterial({color:new T.Color(2.6,2.3,1.9),toneMapped:false});
    o.add(f,wall,top);for(const q of[5,9.5])o.add(new T.Mesh(new T.RingGeometry(q,q+.35,64).rotateX(Math.PI/2).translate(0,h-.04,0),glow));
    /* a ring of light on the floor round the machine */
    this.ring=new T.Mesh(new T.RingGeometry(.975,1,72).rotateX(-Math.PI/2).translate(0,.012,0),new T.MeshBasicMaterial({color:new T.Color(2.2,1.45,.5),toneMapped:false}));o.add(this.ring);this.g.scene.add(o)}
  /* into the hall or out of it */
  set(on){if(on===this.on)return;this.on=on;if(on&&!this.o)this.build();this.o.visible=on}
  /* x, y, z: the ground under the car; size: half its length */
  at(x,y,z,yaw,size){this.o.position.set(x,y,z);this.o.rotation.y=yaw;const s=Math.max(2.2,size+.75);this.ring.scale.set(s,1,s)}
  /* the light of the hall, whatever hour and weather it is outside */
  light(){const g=this.g,s=g.sun,p=this.o.position;s.color.set('#fff0da');s.intensity=2.6;s.target.position.copy(p);/* the light turns with the hall: it looks the same whichever way the street outside runs */const w=this.o.rotation.y-2.65,c=Math.cos(w),n=Math.sin(w);s.position.set(p.x+70*c+50*n,p.y+285,p.z+50*c-70*n);g.scene.environmentRotation.y=w;g.scene.environment=g.envs[1];g.scene.environmentIntensity=.62;g.scene.fog.density=0;g.far.visible=false;g.spot.intensity=0;U.uWet.value=U.uSnow.value=U.uNight.value=U.uRef.value=/* no sun shining through the wall */U.uSunS.value=0;return 1.15}
  /* draws one picture with only the hall and what belongs in it; keep: those things */
  draw(keep){const g=this.g,V=this.V;V.length=0;for(const c of g.scene.children)if(c.visible&&c!==this.o&&!c.isLight&&!keep.includes(c)){V.push(c);c.visible=false}try{g.render()}finally{for(const c of V)c.visible=true}}
}

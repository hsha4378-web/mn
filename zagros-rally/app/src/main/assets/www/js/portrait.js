// The big board of the martyr Saman at the garden of the bazaar (code 392-387), the same picture on both sides. The frame and its post are built in js/cross.js;
// the picture lies in mat/saman.webp. Without that file the board stays dark.
import {T,U} from './gfx.js';
/* place in the crossing (u, v), turned by F degrees, foot of the board above the ground, size of the picture */
export const BOARD={u:17.2,v:-9.5,f:20,h:3.1,w:3.1,b:4.09};
export class Portrait{
  constructor(h){this.h=h;this.o=null;this.c=null}
  make(m,city){const j=city.junc[0],l=Math.hypot(...j.a),ax=j.a[0]/l,az=j.a[1]/l,B=BOARD,x=j.x+B.u*az+B.v*ax,z=j.z-B.u*ax+B.v*az,G=this.o=new T.Group(),t=new T.TextureLoader().load('mat/saman.webp',()=>{G.visible=this.ok=true});
    t.colorSpace=T.SRGBColorSpace;t.anisotropy=8;const M=this.m=new T.MeshStandardMaterial({map:t,emissiveMap:t,emissive:0xffffff,emissiveIntensity:0,roughness:.55,metalness:0}),g=new T.PlaneGeometry(B.w,B.b);
    for(const s of[1,-1]){const q=new T.Mesh(g,M);q.position.set(0,B.h+.09+B.b/2,s*.155);if(s<0)q.rotation.y=Math.PI;q.receiveShadow=true;G.add(q)}
    G.position.set(x,m.ground(x,z),z);G.rotation.y=Math.atan2(ax,az)+B.f*Math.PI/180;G.visible=false;this.h.scene.add(G)}
  update(m,city,x,z){if(!city||!city.junc||!city.junc[0]){if(this.o)this.o.visible=false;return}if(!this.o)this.make(m,city);const p=this.o.position;this.o.visible=!!this.ok&&Math.hypot(p.x-x,p.z-z)<600;/* the lamps of the crossing light it at night */this.m.emissiveIntensity=.22*U.uNight.value}
}

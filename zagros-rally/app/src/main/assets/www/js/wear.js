// Things on the head: hats and glasses, seen by oneself and by the friends in a room. The size of a head is measured once per body from its own mesh, so that everything fits everybody.
import {T} from './gfx.js';
import {BN} from './people.js';
export const HATS=[null,['جامانە',800],['کڵاوی کوردی',500],['کڵاوی وەرزشی',400],['خوودە',700]],GLS=[null,['چاویلکەی ڕەش',400],['چاویلکەی زێڕین',900]];
/* outfits: colour of the upper part, of the trousers */
export const OUTS=[null,['خاکی','#a48f66','#a48f66',600],['ڕەش','#1c1d20','#1c1d20',600],['شین','#23405f','#23405f',600],['قاوەیی','#5b4030','#5b4030',600],['سپی','#e9e5da','#d9d3c4',900],['سەوزی نەورۆز','#1f6a3c','#e3b93a',1200]];
const M=new Map(),mat=(c,r=.9,m=0,map)=>{const k=c+r+m+(map?'t':'');if(!M.has(k))M.set(k,new T.MeshStandardMaterial({color:map?'#fff':c,roughness:r,metalness:m,map:map||null,side:T.DoubleSide}));return M.get(k)};
/* black and white checks of a jamana, stitches of a cap */
let tJ,tK;const cloth=(w,h,f)=>{const c=document.createElement('canvas');c.width=w;c.height=h;f(c.getContext('2d'));const t=new T.CanvasTexture(c);t.colorSpace=T.SRGBColorSpace;t.wrapS=t.wrapT=T.RepeatWrapping;return t};
const jam=()=>tJ||(tJ=cloth(64,64,k=>{k.fillStyle='#ece9e2';k.fillRect(0,0,64,64);k.strokeStyle='#17181b';k.lineWidth=5;for(let i=-4;i<8;i++){k.beginPath();k.moveTo(i*16,0);k.lineTo(i*16+64,64);k.moveTo(i*16,64);k.lineTo(i*16+64,0);k.stroke()}k.fillStyle='#17181b';k.fillRect(0,0,64,5)}),tJ.repeat.set(7,2),tJ);
const cap=()=>tK||(tK=cloth(128,64,k=>{k.fillStyle='#f0ece0';k.fillRect(0,0,128,64);for(const[y,c]of[[8,'#a3202a'],[30,'#1c1d20'],[52,'#1f6a3c']]){k.fillStyle=c;for(let x=0;x<128;x+=16){k.beginPath();k.moveTo(x+8,y-6);k.lineTo(x+14,y);k.lineTo(x+8,y+6);k.lineTo(x+2,y);k.fill()}}}),tK.repeat.set(3,1),tK);
/* the box of a head in its own bone: [middle of the skull x, z, half width, half depth, top, height] */
function head(t){if(t.hb)return t.hb;const G=t.lod[0].G,P=G.attributes.aP,B=G.attributes.aB,W=G.attributes.aW,u=t.u,lo=u.uLo.value,sc=u.uSc.value,J=[t.J[BN.head*3],t.J[BN.head*3+1],t.J[BN.head*3+2]],a=P.normalized?1/65535:1,Q=[];
  for(let i=0;i<P.count;i++)if(B.array[i*4]===BN.head&&W.array[i*4]>200)Q.push([lo.x+P.array[i*4]*a*sc.x-J[0],lo.y+P.array[i*4+1]*a*sc.y-J[1],lo.z+P.array[i*4+2]*a*sc.z-J[2]]);
  if(Q.length<20)return t.hb=[0,.02,.08,.1,.2,.2];const top=Math.max(...Q.map(q=>q[1])),U=Q.filter(q=>q[1]>top-.09),R=(L,k)=>{const v=L.map(q=>q[k]).sort((x,y)=>x-y);return[v[v.length*.01|0],v[v.length*.99|0]]},[x0,x1]=R(U,0),[z0,z1]=R(U,2),F=Q.filter(q=>q[1]>top-.16&&q[1]<top-.09),f=F.length?R(F,2)[1]:z1;
  return t.hb=[(x0+x1)/2,(z0+z1)/2,(x1-x0)/2,(z1-z0)/2,top,f]}
export class Wear{
  constructor(scene){this.sc=scene;this.L=new Map}
  /* hat and glasses of a person; 0, 0 takes them off */
  put(p,hat,gl){const k=hat+'.'+gl+p.k,o=this.L.get(p);if(o&&o.k===k)return;this.off(p);if(!hat&&!gl)return;
    /* these two wear a turban of their own */if(p.k==='k1'||p.k==='k2')hat=0;const G=new T.Group(),h=head(p.t);if(hat)this.hat(G,hat,h);if(gl)this.glass(G,gl,h);this.sc.add(G);this.L.set(p,{G,k})}
  off(p){const o=this.L.get(p);if(!o)return;this.sc.remove(o.G);o.G.traverse(q=>q.geometry&&q.geometry.dispose());this.L.delete(p)}
  hat(G,i,[cx,cz,hw,hd,top]){const add=(g,m,x=0,y=0,z=0)=>{const e=new T.Mesh(g,m);e.position.set(cx+x,top+y,cz+z);e.castShadow=true;G.add(e);return e},dome=(r,o,m,y,up=.75)=>{const e=add(new T.SphereGeometry(1,24,10,0,7,0,Math.PI/2),m,0,y,0);e.scale.set(hw+r,up,hd+r);return e};
    if(i===1){/* a cloth wound around the head, one end hanging behind */const m=mat('',.95,0,jam());dome(.012,0,m,-.075,.1);for(let n=0;n<3;n++){const e=add(new T.TorusGeometry(1,.17,8,28),m,0,-.075+n*.026,0);e.scale.set(hw+.006-n*.004,hd+.006-n*.004,.16);e.rotation.set(Math.PI/2+.1-n*.1,n%2?.09:-.09,0)}const t=add(new T.BoxGeometry(.075,.2,.012),m,hw*.55,-.16,-hd-.012);t.rotation.set(.12,0,.12)}
    else if(i===2){const m=mat('',.9,0,cap());const c=add(new T.CylinderGeometry(.96,1,.075,28,1,true),m,0,-.032,0);c.scale.set(hw+.01,1,hd+.01);const d=add(new T.SphereGeometry(1,24,6,0,7,0,Math.PI/2),mat('#f0ece0'),0,.004,0);d.scale.set((hw+.01)*.96,.022,(hd+.01)*.96)}
    else if(i===3){const m=mat('#c8102e',.85);dome(.012,0,m,-.075,.1);const b=add(new T.CylinderGeometry(1,1,.008,24,1,false,-Math.PI/2,Math.PI),m,0,-.07,hd*.72);b.scale.set(hw*.95,1,.095);b.rotation.x=.14;add(new T.SphereGeometry(.009,8,6),mat('#f2f2f2'),0,.026,0)}
    else{const m=mat('#f2c21a',.35,.1);dome(.024,0,m,-.075,.118);const b=add(new T.CylinderGeometry(1,1,.01,28),m,0,-.073,.012);b.scale.set(hw+.04,1,hd+.052);const r=add(new T.BoxGeometry(.03,.02,hd*1.7),m,0,.04,0);r.rotation.x=0}}
  glass(G,i,[cx,cz,hw,hd,top,f]){const m=mat(i===1?'#0b0c0e':'#7a5a10',.12,.4),r=mat(i===1?'#141518':'#d8a92a',.3,.7),y=top-.115;for(const s of[-1,1]){const l=new T.Mesh(new T.SphereGeometry(1,16,10),m);l.scale.set(.028,.021,.007);l.position.set(cx+s*.033,y,f+.004);l.rotation.y=s*.16;G.add(l);const a=new T.Mesh(new T.BoxGeometry(.004,.006,hd+.02),r);a.position.set(cx+s*(hw*.98+.002),y+.006,f-hd/2-.012);G.add(a);const e=new T.Mesh(new T.BoxGeometry(Math.max(.01,hw-.052),.006,.004),r);e.position.set(cx+s*(hw+.056)/2,y+.006,f-.006);G.add(e)}const n=new T.Mesh(new T.BoxGeometry(.018,.005,.005),r);n.position.set(cx,y+.004,f+.007);G.add(n)}
  /* one person has been posed: the things go where the head is (called from People.update, the bones are shared by all) */
  set(p,Q){const o=this.L.get(p);if(!o)return;const X=Q.gp,b=BN.head,s=p.sc,g=Q.gq;o.G.position.set(p.x+(X[b*3]-p.x)*s,p.y+(X[b*3+1]-p.y)*s,p.z+(X[b*3+2]-p.z)*s);o.G.quaternion.set(g[b*4],g[b*4+1],g[b*4+2],g[b*4+3]);o.G.scale.setScalar(s)}
  update(Q){for(const[p,o]of this.L){if(!Q.list.includes(p)){this.off(p);continue}o.G.visible=!!p.vis&&!p.nohead&&(p.me||p.d<60)}}
}
